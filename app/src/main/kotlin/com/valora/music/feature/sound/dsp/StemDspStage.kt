package com.valora.music.feature.sound.dsp

import com.valora.music.feature.sound.stem.StemManager
import com.valora.music.feature.sound.stem.StemTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time on-device 6-stem DSP mixer stage for instant adjustment of:
 * VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER on ANY track (streaming, cached, or local)
 * without requiring an external server.
 *
 * Uses a unity-sum phase-coherent 4-band crossover on Mid/Side channels combined with
 * an adaptive center-vocal coherence mask and a dual-envelope percussive transient detector.
 * When all 6 gains equal 1.0 (or when full 6-file AI stem playback is active), smoothly
 * bypasses to bit-exact dry passthrough.
 */
class StemDspStage {
    private var sampleRate = 44100
    private var channels = 2

    // Smoothed gains for click-free slider drags, Mute, and Solo
    private var gVocals = 1.0
    private var gDrums = 1.0
    private var gGuitar = 1.0
    private var gBass = 1.0
    private var gPiano = 1.0
    private var gOther = 1.0
    private var gainCoeff = 0.002

    // 3 crossover frequencies splitting into 4 bands:
    // B0: < 165 Hz (Bass / Kick)
    // B1: 165 - 650 Hz (Low-mid Piano / Guitar body / Vocal chest)
    // B2: 650 - 4200 Hz (Vocals / Guitar presence / Snare)
    // B3: > 4200 Hz (Hi-hat / Sibilance / Air & Other)
    private val midLp1 = BiquadPair()
    private val midHp1 = BiquadPair()
    private val midLp2 = BiquadPair()
    private val midHp2 = BiquadPair()
    private val midLp3 = BiquadPair()
    private val midHp3 = BiquadPair()

    private val sideLp1 = BiquadPair()
    private val sideHp1 = BiquadPair()
    private val sideLp2 = BiquadPair()
    private val sideHp2 = BiquadPair()
    private val sideLp3 = BiquadPair()
    private val sideHp3 = BiquadPair()

    // Adaptive center-vocal coherence envelope trackers
    private var envMidVocal = 1e-6
    private var envSideVocal = 1e-6
    private var vocalEnvCoeff = 0.001

    // Dual-envelope percussive transient detector (fast 3 ms vs slow 65 ms)
    private var fastKickEnv = 1e-6
    private var slowKickEnv = 1e-6
    private var fastPercEnv = 1e-6
    private var slowPercEnv = 1e-6
    private var fastCoeff = 0.01
    private var slowCoeff = 0.0005

    fun configure(rate: Int, ch: Int) {
        sampleRate = rate.coerceAtLeast(8000)
        channels = ch.coerceIn(1, 2)
        val sr = sampleRate.toDouble()
        gainCoeff = 1.0 - exp(-1.0 / (0.035 * sr))
        vocalEnvCoeff = 1.0 - exp(-1.0 / (0.045 * sr))
        fastCoeff = 1.0 - exp(-1.0 / (0.003 * sr))
        slowCoeff = 1.0 - exp(-1.0 / (0.065 * sr))

        midLp1.setLowPass(165.0, sr); midHp1.setHighPass(165.0, sr)
        midLp2.setLowPass(650.0, sr); midHp2.setHighPass(650.0, sr)
        midLp3.setLowPass(4200.0, sr); midHp3.setHighPass(4200.0, sr)

        sideLp1.setLowPass(165.0, sr); sideHp1.setHighPass(165.0, sr)
        sideLp2.setLowPass(650.0, sr); sideHp2.setHighPass(650.0, sr)
        sideLp3.setLowPass(4200.0, sr); sideHp3.setHighPass(4200.0, sr)
        reset()
    }

    fun reset() {
        midLp1.reset(); midHp1.reset(); midLp2.reset(); midHp2.reset(); midLp3.reset(); midHp3.reset()
        sideLp1.reset(); sideHp1.reset(); sideLp2.reset(); sideHp2.reset(); sideLp3.reset(); sideHp3.reset()
        envMidVocal = 1e-6
        envSideVocal = 1e-6
        fastKickEnv = 1e-6
        slowKickEnv = 1e-6
        fastPercEnv = 1e-6
        slowPercEnv = 1e-6
    }

    fun process(buf: FloatArray, frames: Int) {
        // When real 6-file AI stem playback is active, main player is muted anyway; keep DSP neutral.
        val aiActive = StemManager.active.value
        val mix = StemManager.mixState.value
        val dspRequested = !aiActive && StemManager.dspEnabled.value

        val tVocals = if (dspRequested) mix.effectiveGain(StemTrack.VOCALS).toDouble() else 1.0
        val tDrums = if (dspRequested) mix.effectiveGain(StemTrack.DRUMS).toDouble() else 1.0
        val tGuitar = if (dspRequested) mix.effectiveGain(StemTrack.GUITAR).toDouble() else 1.0
        val tBass = if (dspRequested) mix.effectiveGain(StemTrack.BASS).toDouble() else 1.0
        val tPiano = if (dspRequested) mix.effectiveGain(StemTrack.PIANO).toDouble() else 1.0
        val tOther = if (dspRequested) mix.effectiveGain(StemTrack.OTHER).toDouble() else 1.0

        val allUnityTarget =
            abs(tVocals - 1.0) < 1e-3 &&
                abs(tDrums - 1.0) < 1e-3 &&
                abs(tGuitar - 1.0) < 1e-3 &&
                abs(tBass - 1.0) < 1e-3 &&
                abs(tPiano - 1.0) < 1e-3 &&
                abs(tOther - 1.0) < 1e-3
        val allUnityCurrent =
            abs(gVocals - 1.0) < 1e-3 &&
                abs(gDrums - 1.0) < 1e-3 &&
                abs(gGuitar - 1.0) < 1e-3 &&
                abs(gBass - 1.0) < 1e-3 &&
                abs(gPiano - 1.0) < 1e-3 &&
                abs(gOther - 1.0) < 1e-3

        if (allUnityTarget && allUnityCurrent) return

        val isStereo = channels == 2
        for (f in 0 until frames) {
            gVocals += (tVocals - gVocals) * gainCoeff
            gDrums += (tDrums - gDrums) * gainCoeff
            gGuitar += (tGuitar - gGuitar) * gainCoeff
            gBass += (tBass - gBass) * gainCoeff
            gPiano += (tPiano - gPiano) * gainCoeff
            gOther += (tOther - gOther) * gainCoeff

            val l: Double
            val r: Double
            if (isStereo) {
                val idx = f * 2
                l = buf[idx].toDouble()
                r = buf[idx + 1].toDouble()
            } else {
                l = buf[f].toDouble()
                r = l
            }

            val mid = 0.5 * (l + r)
            val side = if (isStereo) 0.5 * (l - r) else 0.0

            // 4-band split on Mid
            val mB0 = midLp1.process(mid)
            val mRest1 = midHp1.process(mid)
            val mB1 = midLp2.process(mRest1)
            val mRest2 = midHp2.process(mRest1)
            val mB2 = midLp3.process(mRest2)
            val mB3 = midHp3.process(mRest2)

            // 4-band split on Side
            val sB0 = if (isStereo) sideLp1.process(side) else 0.0
            val sRest1 = if (isStereo) sideHp1.process(side) else 0.0
            val sB1 = if (isStereo) sideLp2.process(sRest1) else 0.0
            val sRest2 = if (isStereo) sideHp2.process(sRest1) else 0.0
            val sB2 = if (isStereo) sideLp3.process(sRest2) else 0.0
            val sB3 = if (isStereo) sideHp3.process(sRest2) else 0.0

            // Center vocal coherence mask (0..1)
            val midV = mB2 * mB2 + 0.35 * mB1 * mB1
            val sideV = sB2 * sB2 + 0.35 * sB1 * sB1
            envMidVocal += (midV - envMidVocal) * vocalEnvCoeff
            envSideVocal += (sideV - envSideVocal) * vocalEnvCoeff
            val vocalMask = if (isStereo) {
                (envMidVocal / (envMidVocal + 1.65 * envSideVocal + 1e-9)).coerceIn(0.15, 0.94)
            } else {
                0.72
            }

            // Dual-envelope transient detector for Kick (B0) and Snare/Hi-hat (B2+B3)
            val kickAbs = abs(mB0)
            fastKickEnv += (kickAbs - fastKickEnv) * fastCoeff
            slowKickEnv += (kickAbs - slowKickEnv) * slowCoeff
            val kickTransient = ((fastKickEnv - slowKickEnv * 1.08) / (fastKickEnv + 1e-6)).coerceIn(0.0, 0.78)

            val percAbs = abs(mB2) * 0.65 + abs(mB3) * 1.15
            fastPercEnv += (percAbs - fastPercEnv) * fastCoeff
            slowPercEnv += (percAbs - slowPercEnv) * slowCoeff
            val percTransient = ((fastPercEnv - slowPercEnv * 1.10) / (fastPercEnv + 1e-6)).coerceIn(0.0, 0.82)

            // Unity-sum weighted reconstruction of Mid bands
            val m0Gain = kickTransient * gDrums + (1.0 - kickTransient) * gBass
            val m1Vocal = vocalMask * 0.42
            val m1Piano = (1.0 - m1Vocal) * 0.52
            val m1Guitar = (1.0 - m1Vocal) * 0.34
            val m1Other = (1.0 - m1Vocal) * 0.14
            val m1Gain = m1Vocal * gVocals + m1Piano * gPiano + m1Guitar * gGuitar + m1Other * gOther

            val m2Drum = percTransient * 0.58
            val m2Rem = 1.0 - m2Drum
            val m2Vocal = m2Rem * vocalMask
            val m2Inst = m2Rem * (1.0 - vocalMask)
            val m2Gain = m2Drum * gDrums + m2Vocal * gVocals + m2Inst * (0.55 * gGuitar + 0.30 * gPiano + 0.15 * gOther)

            val m3Drum = percTransient * 0.68
            val m3Rem = 1.0 - m3Drum
            val m3Vocal = m3Rem * (vocalMask * 0.50)
            val m3Other = m3Rem - m3Vocal
            val m3Gain = m3Drum * gDrums + m3Vocal * gVocals + m3Other * (0.65 * gOther + 0.20 * gPiano + 0.15 * gGuitar)

            val outMid = mB0 * m0Gain + mB1 * m1Gain + mB2 * m2Gain + mB3 * m3Gain

            // Unity-sum weighted reconstruction of Side bands (stereo instruments)
            val outSide = if (isStereo) {
                val s0Gain = 0.75 * gBass + 0.25 * gOther
                val s1Gain = 0.58 * gPiano + 0.30 * gGuitar + 0.12 * gOther
                val s2Drum = percTransient * 0.25
                val s2Rem = 1.0 - s2Drum
                val s2Gain = s2Drum * gDrums + s2Rem * (0.56 * gGuitar + 0.28 * gPiano + 0.16 * gOther)
                val s3Drum = percTransient * 0.42
                val s3Rem = 1.0 - s3Drum
                val s3Gain = s3Drum * gDrums + s3Rem * (0.72 * gOther + 0.18 * gPiano + 0.10 * gGuitar)
                sB0 * s0Gain + sB1 * s1Gain + sB2 * s2Gain + sB3 * s3Gain
            } else {
                0.0
            }

            if (isStereo) {
                val idx = f * 2
                buf[idx] = softClip(outMid + outSide)
                buf[idx + 1] = softClip(outMid - outSide)
            } else {
                buf[f] = softClip(outMid)
            }
        }
    }

    private fun softClip(x: Double): Float {
        if (x > 0.98) return (0.98 + 0.02 * ((x - 0.98) / (1.0 + abs(x - 0.98)))).toFloat()
        if (x < -0.98) return (-0.98 + 0.02 * ((x + 0.98) / (1.0 + abs(x + 0.98)))).toFloat()
        return x.toFloat()
    }

    /** 2nd-order Butterworth pair (4th-order Linkwitz-Riley magnitude response). */
    private class BiquadPair {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
        private var a1 = 0.0; private var a2 = 0.0
        private var z1a = 0.0; private var z2a = 0.0
        private var z1b = 0.0; private var z2b = 0.0

        fun setLowPass(fc: Double, sr: Double) {
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0)
            val alpha = s / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - c) * 0.5) / a0
            b1 = (1.0 - c) / a0
            b2 = b0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setHighPass(fc: Double, sr: Double) {
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0)
            val alpha = s / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + c) * 0.5) / a0
            b1 = (-(1.0 + c)) / a0
            b2 = b0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun reset() {
            z1a = 0.0; z2a = 0.0; z1b = 0.0; z2b = 0.0
        }

        fun process(x: Double): Double {
            val y1 = b0 * x + z1a
            z1a = b1 * x - a1 * y1 + z2a
            z2a = b2 * x - a2 * y1
            val y2 = b0 * y1 + z1b
            z1b = b1 * y1 - a1 * y2 + z2b
            z2b = b2 * y1 - a2 * y2
            return y2
        }
    }
}
