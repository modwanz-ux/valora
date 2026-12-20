package com.valora.music.feature.sound.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time audio stage for [com.valora.music.feature.sound.SoundStyle.DEEP]:
 * Adds warm sub-bass weight, chest resonance, smooth upper-mid de-harshing,
 * tight mono low-end, and soft-knee peak limiting — paired with -3 semitone pitch
 * in PlaybackParameters for a rich, deep, natural sound on every song.
 */
class DeepStage {
    private var sampleRate = 44100
    private var channels = 2
    private var wet = 0.0
    private var targetWet = 0.0
    private var rampStep = 0.0005

    private val subShelfL = Biquad(); private val subShelfR = Biquad()
    private val chestPeakL = Biquad(); private val chestPeakR = Biquad()
    private val mudTrimL = Biquad(); private val mudTrimR = Biquad()
    private val smoothMidL = Biquad(); private val smoothMidR = Biquad()
    private val warmRollL = Biquad(); private val warmRollR = Biquad()
    private val bassMonoLp = Biquad()

    fun setEnabled(enabled: Boolean) {
        targetWet = if (enabled) 1.0 else 0.0
    }

    fun configure(rate: Int, ch: Int) {
        sampleRate = rate.coerceAtLeast(8000)
        channels = ch.coerceIn(1, 2)
        val sr = sampleRate.toDouble()
        rampStep = 1.0 / (0.045 * sr).coerceAtLeast(1.0)

        // Deep sub-bass & warm baritone vocal shaping
        subShelfL.setLowShelf(72.0, 3.0, 0.75, sr); subShelfR.copyFrom(subShelfL)
        chestPeakL.setPeaking(175.0, 1.8, 1.0, sr); chestPeakR.copyFrom(chestPeakL)
        mudTrimL.setPeaking(340.0, -1.2, 1.2, sr); mudTrimR.copyFrom(mudTrimL)
        smoothMidL.setPeaking(3100.0, -1.8, 1.0, sr); smoothMidR.copyFrom(smoothMidL)
        warmRollL.setHighShelf(9000.0, -2.0, 0.70, sr); warmRollR.copyFrom(warmRollL)
        bassMonoLp.setLowPass(150.0, sr)
        reset()
    }

    fun reset() {
        subShelfL.reset(); subShelfR.reset()
        chestPeakL.reset(); chestPeakR.reset()
        mudTrimL.reset(); mudTrimR.reset()
        smoothMidL.reset(); smoothMidR.reset()
        warmRollL.reset(); warmRollR.reset()
        bassMonoLp.reset()
    }

    fun process(buf: FloatArray, frames: Int) {
        if (wet <= 1e-4 && targetWet <= 1e-4) {
            wet = 0.0
            return
        }
        val stereo = channels == 2
        for (f in 0 until frames) {
            if (wet < targetWet) wet = (wet + rampStep).coerceAtMost(targetWet)
            else if (wet > targetWet) wet = (wet - rampStep).coerceAtLeast(targetWet)

            val dryL: Double
            val dryR: Double
            if (stereo) {
                val i = f * 2
                dryL = buf[i].toDouble()
                dryR = buf[i + 1].toDouble()
            } else {
                dryL = buf[f].toDouble()
                dryR = dryL
            }

            var wL = warmRollL.process(smoothMidL.process(mudTrimL.process(chestPeakL.process(subShelfL.process(dryL)))))
            var wR = if (stereo) {
                warmRollR.process(smoothMidR.process(mudTrimR.process(chestPeakR.process(subShelfR.process(dryR)))))
            } else {
                wL
            }

            if (stereo) {
                val mid = 0.5 * (wL + wR)
                val side = 0.5 * (wL - wR)
                val lowSide = bassMonoLp.process(side)
                val highSide = side - lowSide
                // Keep sub-bass tight in center while giving upper frequencies subtle warmth width
                val shapedSide = lowSide * 0.45 + highSide * 1.08
                wL = mid + shapedSide
                wR = mid - shapedSide
            }

            // Slight makeup trim to prevent bass boost from clipping
            wL *= 0.90
            wR *= 0.90

            val outL = softLimit(dryL * (1.0 - wet) + wL * wet)
            if (stereo) {
                val outR = softLimit(dryR * (1.0 - wet) + wR * wet)
                val i = f * 2
                buf[i] = outL
                buf[i + 1] = outR
            } else {
                buf[f] = outL
            }
        }
    }

    private fun softLimit(x: Double): Float {
        val ceil = 0.933 // -0.6 dBFS
        if (x > ceil) return (ceil + (1.0 - ceil) * ((x - ceil) / (1.0 + abs(x - ceil)))).toFloat()
        if (x < -ceil) return (-ceil - (1.0 - ceil) * ((-x - ceil) / (1.0 + abs(-x - ceil)))).toFloat()
        return x.toFloat()
    }

    private class Biquad {
        var b0 = 1.0; var b1 = 0.0; var b2 = 0.0
        var a1 = 0.0; var a2 = 0.0
        private var z1 = 0.0; private var z2 = 0.0

        fun copyFrom(o: Biquad) {
            b0 = o.b0; b1 = o.b1; b2 = o.b2; a1 = o.a1; a2 = o.a2
        }

        fun reset() { z1 = 0.0; z2 = 0.0 }

        fun setLowPass(fc: Double, sr: Double) {
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0); val alpha = s / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - c) * 0.5) / a0; b1 = (1.0 - c) / a0; b2 = b0
            a1 = (-2.0 * c) / a0; a2 = (1.0 - alpha) / a0
        }

        fun setPeaking(fc: Double, gainDb: Double, q: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0); val alpha = s / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0; b1 = (-2.0 * c) / a0; b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * c) / a0; a2 = (1.0 - alpha / a) / a0
        }

        fun setLowShelf(fc: Double, gainDb: Double, slope: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0)
            val alpha = s / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * c + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * c + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * c - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * c - twoSqrtAAlpha) / a0
        }

        fun setHighShelf(fc: Double, gainDb: Double, slope: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * fc.coerceIn(20.0, sr * 0.45) / sr
            val c = cos(w0); val s = sin(w0)
            val alpha = s / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * c + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * c + twoSqrtAAlpha)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * c - twoSqrtAAlpha)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * c - twoSqrtAAlpha) / a0
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }
}
