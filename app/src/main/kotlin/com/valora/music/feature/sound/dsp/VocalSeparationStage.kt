package com.valora.music.feature.sound.dsp

import com.valora.music.feature.sound.InstrumentalSubMode
import com.valora.music.feature.sound.SeparationStatus
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Universal Vocal / Instrumental Separation DSP stage ("Instrumental Mode").
 *
 * Works universally on EVERY audio source decoded by VALORA's playback engine (old catalog,
 * new songs, streaming, local files, uploaded songs) with zero latency, zero lyric drift,
 * and zero modification to original files.
 *
 * Architecture:
 * - 3-band Linkwitz-Riley (LR4) crossover: Low (< 200 Hz), Vocal Mid (200 Hz - 4.8 kHz), High (> 4.8 kHz).
 * - Adaptive Mid/Side Wiener-coherence center estimator in the vocal band:
 *   - INSTRUMENTAL: Preserves 100% of stereo bass/kick (< 200 Hz) + stereo instruments (Side) while
 *     adaptively cancelling center-panned vocals in the vocal band and sibilance in the high band.
 *   - VOCAL_FOCUS: Attenuates bass (< 200 Hz) and wide backing instruments (Side) while isolating and
 *     gently enhancing center-panned vocals (Mid) with natural presence.
 *   - ORIGINAL: Bit-exact passthrough (50 ms click-free crossfade).
 * - Honest Mono / Dual-Mono Compatibility Guard:
 *   Automatically detects mono or dual-mono tracks (where Side energy is negligible) and switches to a
 *   safe frequency-band vocal filter fallback instead of outputting silence, reporting status via [status].
 */
class VocalSeparationStage {
    private var rate = 48_000.0
    private var channels = 2

    private var targetInst = 0.0
    private var mixInst = 0.0
    private var targetVocal = 0.0
    private var mixVocal = 0.0
    private var ramp = 1.0 / 2400.0

    // LR4 crossover (2 cascaded Butterworth biquads) for Mid and Side channels:
    // Low (< 200 Hz) and High (> 4800 Hz); Mid band = signal - Low - High (phase-coherent).
    private val midLp1 = UltraClearStage.Biquad()
    private val midLp2 = UltraClearStage.Biquad()
    private val midHp1 = UltraClearStage.Biquad()
    private val midHp2 = UltraClearStage.Biquad()

    private val sideLp1 = UltraClearStage.Biquad()
    private val sideLp2 = UltraClearStage.Biquad()
    private val sideHp1 = UltraClearStage.Biquad()
    private val sideHp2 = UltraClearStage.Biquad()

    // Vocal presence enhancer (+2.0 dB @ 2.5 kHz) for Vocal Focus
    private val vocalPresence = UltraClearStage.Biquad()
    // Subtle bass compensation (+1.0 dB @ 80 Hz) for Instrumental
    private val instBassBoost = UltraClearStage.Biquad()

    // Adaptive coherence trackers (smooth RMS energies of Mid and Side in the vocal band)
    private var midEnergy = 1e-6
    private var sideEnergy = 1e-6
    private var vocalMask = 0.5
    private var envAtk = 0.0
    private var envRel = 0.0
    private var maskAtk = 0.0
    private var maskRel = 0.0

    // Dual-mono detection accumulator
    private var monoDetectFrames = 0
    private var detectedMono = false

    @Volatile var status: SeparationStatus = SeparationStatus.IDLE
        private set

    fun configure(sampleRate: Int, channelCount: Int) {
        rate = sampleRate.toDouble().coerceAtLeast(8_000.0)
        channels = channelCount.coerceIn(1, 2)
        ramp = 1.0 / (rate * 0.050)
        envAtk = 1.0 - exp(-1.0 / (rate * 0.008))
        envRel = 1.0 - exp(-1.0 / (rate * 0.060))
        maskAtk = 1.0 - exp(-1.0 / (rate * 0.005))
        maskRel = 1.0 - exp(-1.0 / (rate * 0.045))

        midLp1.setLowPass(rate, 200.0, 0.707)
        midLp2.setLowPass(rate, 200.0, 0.707)
        midHp1.setHighPass(rate, 4800.0, 0.707)
        midHp2.setHighPass(rate, 4800.0, 0.707)

        sideLp1.setLowPass(rate, 200.0, 0.707)
        sideLp2.setLowPass(rate, 200.0, 0.707)
        sideHp1.setHighPass(rate, 4800.0, 0.707)
        sideHp2.setHighPass(rate, 4800.0, 0.707)

        vocalPresence.setPeaking(rate, 2500.0, 2.0, 1.0)
        instBassBoost.setLowShelf(rate, 80.0, 1.0, 0.707)
        reset()
    }

    fun reset() {
        midLp1.reset(); midLp2.reset(); midHp1.reset(); midHp2.reset()
        sideLp1.reset(); sideLp2.reset(); sideHp1.reset(); sideHp2.reset()
        vocalPresence.reset(); instBassBoost.reset()
        midEnergy = 1e-6
        sideEnergy = 1e-6
        vocalMask = 0.5
        monoDetectFrames = 0
        detectedMono = channels == 1
        mixInst = targetInst
        mixVocal = targetVocal
        updateStatus()
    }

    fun setMode(enabled: Boolean, subMode: InstrumentalSubMode) {
        if (!enabled || subMode == InstrumentalSubMode.ORIGINAL) {
            targetInst = 0.0
            targetVocal = 0.0
        } else if (subMode == InstrumentalSubMode.INSTRUMENTAL) {
            targetInst = 1.0
            targetVocal = 0.0
        } else {
            targetInst = 0.0
            targetVocal = 1.0
        }
        updateStatus()
    }

    private fun updateStatus() {
        status = when {
            targetInst == 0.0 && targetVocal == 0.0 -> SeparationStatus.IDLE
            channels == 1 || detectedMono -> SeparationStatus.LIMITED_MONO
            else -> SeparationStatus.ACTIVE_STEREO
        }
    }

    val idle: Boolean
        get() = mixInst == 0.0 && targetInst == 0.0 && mixVocal == 0.0 && targetVocal == 0.0

    fun process(buf: FloatArray, frames: Int) {
        if (idle) return
        val stereo = channels == 2
        var idx = 0

        for (f in 0 until frames) {
            mixInst = approach(mixInst, targetInst)
            mixVocal = approach(mixVocal, targetVocal)
            val activeMix = max(mixInst, mixVocal)
            if (activeMix <= 0.0) {
                idx += channels
                continue
            }

            val dryL = sanitize(buf[idx].toDouble())
            val dryR = if (stereo) sanitize(buf[idx + 1].toDouble()) else dryL

            val mid = (dryL + dryR) * 0.5
            val side = if (stereo) (dryL - dryR) * 0.5 else 0.0

            // 3-band split for Mid
            val midLow = midLp2.tick(midLp1.tick(mid))
            val midHigh = midHp2.tick(midHp1.tick(mid))
            val midVocal = mid - midLow - midHigh

            // 3-band split for Side
            val sideLow = if (stereo) sideLp2.tick(sideLp1.tick(side)) else 0.0
            val sideHigh = if (stereo) sideHp2.tick(sideHp1.tick(side)) else 0.0
            val sideVocal = if (stereo) (side - sideLow - sideHigh) else 0.0

            // Track smoothed Mid vs Side energy in the vocal band
            val mSq = midVocal * midVocal
            val sSq = sideVocal * sideVocal
            midEnergy += (if (mSq > midEnergy) envAtk else envRel) * (mSq - midEnergy)
            sideEnergy += (if (sSq > sideEnergy) envAtk else envRel) * (sSq - sideEnergy)

            // Detect dual-mono tracks (stereo container with identical L/R)
            if (stereo && midEnergy > 1e-6) {
                if (sideEnergy < midEnergy * 0.004) {
                    if (monoDetectFrames < rate.toInt() * 2) monoDetectFrames++
                    if (!detectedMono && monoDetectFrames > (rate * 1.2).toInt()) {
                        detectedMono = true
                        updateStatus()
                    }
                } else {
                    monoDetectFrames = max(0, monoDetectFrames - 4)
                    if (detectedMono && monoDetectFrames == 0) {
                        detectedMono = false
                        updateStatus()
                    }
                }
            }

            // Adaptive center-vocal probability mask (0..1)
            val totalE = midEnergy + sideEnergy + 1e-9
            val rawMask = ((midEnergy - sideEnergy * 0.45) / totalE).coerceIn(0.0, 1.0)
            vocalMask += (if (rawMask > vocalMask) maskAtk else maskRel) * (rawMask - vocalMask)

            var outL = dryL
            var outR = dryR

            if (mixInst > 0.0) {
                val (instL, instR) = if (!stereo || detectedMono) {
                    // Safe mono fallback: attenuate mid vocal band gently while keeping bass + highs intact
                    val m = instBassBoost.tick(midLow) + midVocal * 0.32 + midHigh * 0.85
                    m to m
                } else {
                    // Stereo adaptive separation:
                    // Keep 100% of bass/kick + stereo instruments, suppress center vocals adaptively
                    val suppMidVocal = midVocal * (1.0 - 0.90 * vocalMask)
                    val suppMidHigh = midHigh * (1.0 - 0.55 * vocalMask)
                    val outMid = instBassBoost.tick(midLow) + suppMidVocal + suppMidHigh
                    // Slight stereo restoration (+18% side in vocal band) prevents hollowness
                    val outSide = sideLow + sideVocal * 1.18 + sideHigh * 1.08
                    (outMid + outSide) to (outMid - outSide)
                }
                outL += (instL - outL) * mixInst
                outR += (instR - outR) * mixInst
            }

            if (mixVocal > 0.0) {
                val (vocL, vocR) = if (!stereo || detectedMono) {
                    // Safe mono fallback: isolate vocal band + presence lift, attenuate sub-bass & highs
                    val v = vocalPresence.tick(midVocal) * 1.15 + midLow * 0.14 + midHigh * 0.45
                    v to v
                } else {
                    // Stereo Vocal Focus: isolate center vocal band + natural presence, suppress backing instruments
                    val focusMid = vocalPresence.tick(midVocal) * (0.55 + 0.70 * vocalMask)
                    val outMid = midLow * 0.12 + focusMid + midHigh * 0.55
                    val outSide = sideLow * 0.08 + sideVocal * 0.14 + sideHigh * 0.16
                    (outMid + outSide) to (outMid - outSide)
                }
                outL += (vocL - outL) * mixVocal
                outR += (vocR - outR) * mixVocal
            }

            buf[idx] = softLimit(outL).toFloat()
            if (stereo) buf[idx + 1] = softLimit(outR).toFloat()
            idx += channels
        }
    }

    private fun approach(v: Double, target: Double): Double =
        when {
            v < target -> min(target, v + ramp)
            v > target -> max(target, v - ramp)
            else -> v
        }

    private fun sanitize(x: Double): Double = if (x.isFinite()) x else 0.0

    private fun softLimit(x: Double): Double {
        val a = abs(x)
        if (a <= 0.80) return x
        val y = 0.80 + 0.15 * tanh((a - 0.80) / 0.15)
        return if (x < 0.0) -y else y
    }
}
