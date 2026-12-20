package com.valora.music.feature.sound.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time studio-grade audio clarity enhancement stage ("Ultra Clear Audio").
 *
 * Processing chain (all zero-allocation in 64-bit internal precision):
 * 1. Sub-sonic 28 Hz 2nd-order Butterworth high-pass (cleans rumble/DC without touching bass).
 * 2. Gentle noise-floor expander below -54 dBFS (reduces quiet hiss without cutting reverb tails).
 * 3. 5-band mastering EQ (65 Hz tight bass shelf, 280 Hz mud cut, 2.8 kHz vocal clarity,
 *    6.2 kHz instrument detail, 12.5 kHz studio air shelf).
 * 4. Subtle high-frequency harmonic exciter (> 3.5 kHz) to recover sparkle lost to streaming codecs.
 * 5. Subtle M/S stereo imaging (+10% side above bass) keeping low end centered & tight.
 * 6. Gentle soft-knee RMS dynamic range control (1.8:1 above -14 dBFS) with loudness balance.
 * 7. Soft-knee peak limiter (-0.6 dBFS ceiling) preventing clipping and harshness.
 *
 * Smooth 50 ms dry/wet crossfade ensures click-free toggling and bit-exact bypass when off.
 */
class UltraClearStage {
    private var rate = 48_000.0
    private var channels = 2

    private var target = 0.0
    private var mix = 0.0
    private var ramp = 1.0 / 2400.0

    // 6 biquad filters per channel: HPF28, LowShelf65, MudCut280, Vocal2800, Detail6200, Air12500
    private val filters = Array(2) { Array(6) { Biquad() } }
    // Exciter high-pass filter (> 3.5 kHz) per channel
    private val exciterHp = Array(2) { Biquad() }
    // Bass-mono crossover LP (180 Hz) for M/S side channel
    private val sideHp = Biquad()

    // Noise-floor expander & RMS compressor envelopes
    private var noiseEnv = 0.0
    private var noiseAtk = 0.0
    private var noiseRel = 0.0
    private var rmsSq = 0.0
    private var compAtk = 0.0
    private var compRel = 0.0
    private var compGain = 1.0

    fun configure(sampleRate: Int, channelCount: Int) {
        rate = sampleRate.toDouble().coerceAtLeast(8_000.0)
        channels = channelCount.coerceIn(1, 2)
        ramp = 1.0 / (rate * 0.050)
        noiseAtk = 1.0 - exp(-1.0 / (rate * 0.008))
        noiseRel = 1.0 - exp(-1.0 / (rate * 0.160))
        compAtk = 1.0 - exp(-1.0 / (rate * 0.012))
        compRel = 1.0 - exp(-1.0 / (rate * 0.140))

        for (ch in 0 until 2) {
            filters[ch][0].setHighPass(rate, 28.0, 0.707)
            filters[ch][1].setLowShelf(rate, 65.0, 1.8, 0.707)
            filters[ch][2].setPeaking(rate, 280.0, -1.6, 1.1)
            filters[ch][3].setPeaking(rate, 2800.0, 2.4, 1.0)
            filters[ch][4].setPeaking(rate, 6200.0, 1.6, 1.2)
            filters[ch][5].setHighShelf(rate, 12500.0, 1.8, 0.707)
            exciterHp[ch].setHighPass(rate, 3500.0, 0.707)
        }
        sideHp.setHighPass(rate, 180.0, 0.707)
        reset()
    }

    fun reset() {
        for (ch in 0 until 2) {
            for (f in filters[ch]) f.reset()
            exciterHp[ch].reset()
        }
        sideHp.reset()
        noiseEnv = 0.0
        rmsSq = 0.0
        compGain = 1.0
        mix = target
    }

    fun setEnabled(enabled: Boolean) {
        target = if (enabled) 1.0 else 0.0
    }

    val idle: Boolean
        get() = mix == 0.0 && target == 0.0

    fun process(buf: FloatArray, frames: Int) {
        if (idle) return
        val stereo = channels == 2
        var idx = 0
        for (f in 0 until frames) {
            mix = approach(mix, target)
            if (mix <= 0.0) {
                idx += channels
                continue
            }

            val dryL = sanitize(buf[idx].toDouble())
            val dryR = if (stereo) sanitize(buf[idx + 1].toDouble()) else dryL

            // 1. Gentle noise-floor expander (-54 dBFS ~ 0.002)
            val instPeak = max(abs(dryL), abs(dryR))
            val nCoef = if (instPeak > noiseEnv) noiseAtk else noiseRel
            noiseEnv += nCoef * (instPeak - noiseEnv)
            val gateGain = if (noiseEnv < NOISE_THRESH) {
                val ratio = (noiseEnv / NOISE_THRESH).coerceIn(0.0, 1.0)
                0.35 + 0.65 * ratio * ratio
            } else {
                1.0
            }

            var l = dryL * gateGain
            var r = dryR * gateGain

            // 2. 5-band studio mastering EQ + sub-sonic HPF
            val fL = filters[0]
            for (k in 0 until 6) l = fL[k].tick(l)
            if (stereo) {
                val fR = filters[1]
                for (k in 0 until 6) r = fR[k].tick(r)
            } else {
                r = l
            }

            // 3. Subtle high-frequency harmonic exciter (restores streaming detail)
            val hiL = exciterHp[0].tick(l)
            l += (tanh(hiL * 2.2) / 2.2 - hiL) * 0.08
            if (stereo) {
                val hiR = exciterHp[1].tick(r)
                r += (tanh(hiR * 2.2) / 2.2 - hiR) * 0.08
            } else {
                r = l
            }

            // 4. Subtle stereo imaging (+10% side above 180 Hz, mono-tight bass)
            if (stereo) {
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5
                val sideHigh = sideHp.tick(side)
                val sideEnhanced = side + sideHigh * 0.10
                l = mid + sideEnhanced
                r = mid - sideEnhanced
            }

            // 5. Gentle RMS dynamic range leveling (threshold -14 dBFS ~ 0.20, ratio 1.8:1)
            val power = 0.5 * (l * l + r * r)
            val cCoef = if (power > rmsSq) compAtk else compRel
            rmsSq += cCoef * (power - rmsSq)
            val rms = sqrt(rmsSq + 1e-12)
            val targetGain = if (rms > COMP_THRESH) {
                (rms / COMP_THRESH).pow(-(1.0 - 1.0 / COMP_RATIO))
            } else {
                1.0
            }
            compGain += 0.02 * (targetGain - compGain)
            val totalGain = compGain * MAKEUP_GAIN
            l *= totalGain
            r *= totalGain

            // 6. Soft-knee peak limiter (-0.6 dBFS ceiling ~ 0.933)
            val wetL = softLimit(l)
            val wetR = if (stereo) softLimit(r) else wetL

            // 7. Click-free dry/wet blend
            buf[idx] = (dryL + (wetL - dryL) * mix).toFloat()
            if (stereo) {
                buf[idx + 1] = (dryR + (wetR - dryR) * mix).toFloat()
            }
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
        if (a <= LIMIT_KNEE) return x
        val head = LIMIT_CEIL - LIMIT_KNEE
        val y = LIMIT_KNEE + head * tanh((a - LIMIT_KNEE) / head)
        return if (x < 0.0) -y else y
    }

    internal class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        fun tick(x: Double): Double {
            val y = b0 * x + z1
            var nz1 = b1 * x - a1 * y + z2
            var nz2 = b2 * x - a2 * y
            if (abs(nz1) < 1e-25) nz1 = 0.0
            if (abs(nz2) < 1e-25) nz2 = 0.0
            z1 = nz1
            z2 = nz2
            return y
        }

        fun setHighPass(fs: Double, freq: Double, q: Double) {
            val f = freq.coerceIn(10.0, fs * 0.45)
            val w0 = 2.0 * PI * f / fs
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + c) * 0.5) / a0
            b1 = -(1.0 + c) / a0
            b2 = ((1.0 + c) * 0.5) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setLowPass(fs: Double, freq: Double, q: Double) {
            val f = freq.coerceIn(10.0, fs * 0.45)
            val w0 = 2.0 * PI * f / fs
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - c) * 0.5) / a0
            b1 = (1.0 - c) / a0
            b2 = ((1.0 - c) * 0.5) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setPeaking(fs: Double, freq: Double, gainDb: Double, q: Double) {
            val f = freq.coerceIn(20.0, fs * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f / fs
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * c) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun setLowShelf(fs: Double, freq: Double, gainDb: Double, q: Double) {
            val f = freq.coerceIn(20.0, fs * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f / fs
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * c + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * c + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * c - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * c - twoSqrtAAlpha) / a0
        }

        fun setHighShelf(fs: Double, freq: Double, gainDb: Double, q: Double) {
            val f = freq.coerceIn(20.0, fs * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f / fs
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * c + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * c + twoSqrtAAlpha)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * c - twoSqrtAAlpha)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * c - twoSqrtAAlpha) / a0
        }
    }

    private companion object {
        const val NOISE_THRESH = 0.0022 // ~ -53 dBFS
        const val COMP_THRESH = 0.20    // ~ -14 dBFS
        const val COMP_RATIO = 1.8
        const val MAKEUP_GAIN = 1.08    // ~ +0.67 dB balanced loudness
        const val LIMIT_KNEE = 0.78
        const val LIMIT_CEIL = 0.933    // -0.6 dBFS true-peak safe ceiling
    }
}
