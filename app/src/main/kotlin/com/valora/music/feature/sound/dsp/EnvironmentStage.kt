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
 * Acoustic environment presets processed on-device in real time (zero external servers or dependencies).
 */
enum class AcousticEnvironment {
    NONE,
    UNDERWATER,
    BEDROOM,
    BATHROOM,
    CAVE,
}

/**
 * Real-time stereo acoustic environment DSP stage for:
 * - [AcousticEnvironment.UNDERWATER]: steep 4th-order modulated low-pass (~460 Hz), submerged body resonance,
 *   and gentle aquatic stereo chorus drift.
 * - [AcousticEnvironment.BEDROOM]: cozy damped early reflections (soft furnishings), warm low-mid intimacy,
 *   and gentle treble softening.
 * - [AcousticEnvironment.BATHROOM]: bright, reflective ceramic-tile small-room combs + all-passes, subtle
 *   boxy cavity resonance (680 Hz), and crisp upper-mid tile reflections.
 * - [AcousticEnvironment.CAVE]: vast dark multi-tap cavernous stone echoes (115–420 ms) with air-absorption
 *   damping, deep cavern warmth, and wide stereo spread.
 *
 * Uses 45 ms click-free crossfade, zero per-sample allocations, and bit-exact passthrough when idle.
 */
class EnvironmentStage {
    private var rate = 48_000.0
    private var channels = 2

    private var targetEnv = AcousticEnvironment.NONE
    private var activeEnv = AcousticEnvironment.NONE
    private var wetMix = 0.0
    private var ramp = 1.0 / 2160.0

    // --- Underwater DSP ---
    private var uwLfoPhase = 0.0
    private var uwLfoStep = 0.0
    private var uwChorusPhase = 0.0
    private var uwChorusStep = 0.0
    private val uwLp1 = Biquad()
    private val uwLp2 = Biquad()
    private val uwBody = Biquad()
    private val uwSubTrim = Biquad()
    private var uwDelayL = DoubleArray(1)
    private var uwDelayR = DoubleArray(1)
    private var uwDelayIdx = 0

    // --- Bedroom DSP (warm, soft-damped small room) ---
    private val bedWarm = Biquad()
    private val bedHighCut = Biquad()
    private val bedReflLp = OnePoleLp()
    private var bedLineL = DoubleArray(1)
    private var bedLineR = DoubleArray(1)
    private var bedIdx = 0
    private var bedTapsL = IntArray(4)
    private var bedTapsR = IntArray(4)

    // --- Bathroom DSP (bright tiled small-room combs + all-passes) ---
    private val bathBox = Biquad()
    private val bathTileAir = Biquad()
    private val bathLowTrim = Biquad()
    private var bathCombsL = Array(4) { DoubleArray(1) }
    private var bathCombsR = Array(4) { DoubleArray(1) }
    private val bathCombIdxL = IntArray(4)
    private val bathCombIdxR = IntArray(4)
    private val bathCombStoreL = DoubleArray(4)
    private val bathCombStoreR = DoubleArray(4)
    private var bathAllsL = Array(2) { DoubleArray(1) }
    private var bathAllsR = Array(2) { DoubleArray(1) }
    private val bathAllIdxL = IntArray(2)
    private val bathAllIdxR = IntArray(2)

    // --- Cave DSP (vast dark multi-tap stone echoes) ---
    private val caveRumble = Biquad()
    private val caveDark = Biquad()
    private val caveEchoLp = OnePoleLp()
    private var caveLineL = DoubleArray(1)
    private var caveLineR = DoubleArray(1)
    private var caveIdx = 0
    private var caveTapsL = IntArray(4)
    private var caveTapsR = IntArray(4)

    fun configure(sampleRate: Int, channelCount: Int) {
        rate = sampleRate.toDouble().coerceAtLeast(8_000.0)
        channels = channelCount.coerceIn(1, 2)
        ramp = 1.0 / (rate * 0.045)

        // Underwater setup
        uwLfoStep = 2.0 * PI * 0.22 / rate
        uwChorusStep = 2.0 * PI * 0.35 / rate
        uwLp1.setLowPass(rate, 460.0, 0.72)
        uwLp2.setLowPass(rate, 460.0, 0.72)
        uwBody.setPeaking(rate, 160.0, 1.1, 2.8)
        uwSubTrim.setHighPass(rate, 38.0, 0.707)
        val uwDelayLen = max(16, (rate * 0.025).toInt())
        uwDelayL = DoubleArray(uwDelayLen)
        uwDelayR = DoubleArray(uwDelayLen)

        // Bedroom setup
        bedWarm.setPeaking(rate, 220.0, 0.9, 1.6)
        bedHighCut.setHighShelf(rate, 5500.0, 0.7, -2.5)
        bedReflLp.configure(rate, 2800.0)
        val bedLen = max(64, (rate * 0.055).toInt())
        bedLineL = DoubleArray(bedLen)
        bedLineR = DoubleArray(bedLen)
        bedTapsL = intArrayOf(ms(8.5), ms(14.2), ms(21.8), ms(31.5))
        bedTapsR = intArrayOf(ms(10.1), ms(16.0), ms(23.7), ms(33.4))

        // Bathroom setup (short tiled combs 18–33 ms, very bright)
        bathBox.setPeaking(rate, 680.0, 2.0, 2.4)
        bathTileAir.setPeaking(rate, 3800.0, 1.0, 2.6)
        bathLowTrim.setLowShelf(rate, 95.0, 0.75, -2.0)
        val combMsL = doubleArrayOf(18.7, 23.3, 28.1, 33.7)
        val combMsR = doubleArrayOf(19.4, 24.1, 29.0, 34.6)
        bathCombsL = Array(4) { DoubleArray(max(8, ms(combMsL[it]))) }
        bathCombsR = Array(4) { DoubleArray(max(8, ms(combMsR[it]))) }
        val allMsL = doubleArrayOf(5.3, 8.9)
        val allMsR = doubleArrayOf(5.8, 9.5)
        bathAllsL = Array(2) { DoubleArray(max(4, ms(allMsL[it]))) }
        bathAllsR = Array(2) { DoubleArray(max(4, ms(allMsR[it]))) }

        // Cave setup (vast stone reflections 115–420 ms)
        caveRumble.setLowShelf(rate, 95.0, 0.75, 2.2)
        caveDark.setHighShelf(rate, 4200.0, 0.7, -3.5)
        caveEchoLp.configure(rate, 1800.0)
        val caveLen = max(128, (rate * 0.55).toInt())
        caveLineL = DoubleArray(caveLen)
        caveLineR = DoubleArray(caveLen)
        caveTapsL = intArrayOf(ms(115.0), ms(188.0), ms(295.0), ms(415.0))
        caveTapsR = intArrayOf(ms(132.0), ms(210.0), ms(318.0), ms(440.0))

        reset()
    }

    fun reset() {
        uwLfoPhase = 0.0
        uwChorusPhase = 0.0
        uwLp1.reset()
        uwLp2.reset()
        uwBody.reset()
        uwSubTrim.reset()
        uwDelayL.fill(0.0)
        uwDelayR.fill(0.0)
        uwDelayIdx = 0

        bedWarm.reset()
        bedHighCut.reset()
        bedReflLp.reset()
        bedLineL.fill(0.0)
        bedLineR.fill(0.0)
        bedIdx = 0

        bathBox.reset()
        bathTileAir.reset()
        bathLowTrim.reset()
        for (c in bathCombsL) c.fill(0.0)
        for (c in bathCombsR) c.fill(0.0)
        bathCombIdxL.fill(0)
        bathCombIdxR.fill(0)
        bathCombStoreL.fill(0.0)
        bathCombStoreR.fill(0.0)
        for (a in bathAllsL) a.fill(0.0)
        for (a in bathAllsR) a.fill(0.0)
        bathAllIdxL.fill(0)
        bathAllIdxR.fill(0)

        caveRumble.reset()
        caveDark.reset()
        caveEchoLp.reset()
        caveLineL.fill(0.0)
        caveLineR.fill(0.0)
        caveIdx = 0

        activeEnv = targetEnv
        wetMix = if (targetEnv == AcousticEnvironment.NONE) 0.0 else 1.0
    }

    fun setEnvironment(env: AcousticEnvironment) {
        targetEnv = env
    }

    val idle: Boolean
        get() = activeEnv == AcousticEnvironment.NONE && targetEnv == AcousticEnvironment.NONE && wetMix == 0.0

    fun process(buf: FloatArray, frames: Int) {
        if (idle) return
        val stereo = channels == 2
        var i = 0
        for (f in 0 until frames) {
            if (activeEnv != targetEnv) {
                if (wetMix > 0.0) {
                    wetMix = max(0.0, wetMix - ramp)
                } else {
                    clearStateForSwitch()
                    activeEnv = targetEnv
                }
            } else if (activeEnv != AcousticEnvironment.NONE && wetMix < 1.0) {
                wetMix = min(1.0, wetMix + ramp)
            }

            if (activeEnv == AcousticEnvironment.NONE || wetMix == 0.0) {
                i += channels
                continue
            }

            val dryL = buf[i].toDouble()
            val dryR = if (stereo) buf[i + 1].toDouble() else dryL

            val procL: Double
            val procR: Double
            when (activeEnv) {
                AcousticEnvironment.UNDERWATER -> {
                    if ((f and 31) == 0) {
                        uwLfoPhase += uwLfoStep * 32.0
                        if (uwLfoPhase > 2.0 * PI) uwLfoPhase -= 2.0 * PI
                        val cut = 460.0 + 55.0 * sin(uwLfoPhase)
                        uwLp1.updateLowPassCoeffs(rate, cut, 0.72)
                        uwLp2.updateLowPassCoeffs(rate, cut, 0.72)
                    }
                    uwChorusPhase += uwChorusStep
                    if (uwChorusPhase > 2.0 * PI) uwChorusPhase -= 2.0 * PI

                    val sL = uwSubTrim.tickL(dryL)
                    val sR = if (stereo) uwSubTrim.tickR(dryR) else sL
                    var wL = uwBody.tickL(uwLp2.tickL(uwLp1.tickL(sL)))
                    var wR = if (stereo) uwBody.tickR(uwLp2.tickR(uwLp1.tickR(sR))) else wL

                    // Gentle liquid stereo drift
                    val len = uwDelayL.size
                    uwDelayL[uwDelayIdx] = wL
                    uwDelayR[uwDelayIdx] = wR
                    val modL = (0.007 + 0.002 * sin(uwChorusPhase)) * rate
                    val modR = (0.007 + 0.002 * cos(uwChorusPhase)) * rate
                    val cL = readFrac(uwDelayL, uwDelayIdx, modL, len)
                    val cR = readFrac(uwDelayR, uwDelayIdx, modR, len)
                    uwDelayIdx = if (uwDelayIdx + 1 == len) 0 else uwDelayIdx + 1

                    procL = (wL * 0.78 + cL * 0.22) * 1.48
                    procR = (wR * 0.78 + cR * 0.22) * 1.48
                }

                AcousticEnvironment.BEDROOM -> {
                    val eqL = bedHighCut.tickL(bedWarm.tickL(dryL))
                    val eqR = if (stereo) bedHighCut.tickR(bedWarm.tickR(dryR)) else eqL

                    val len = bedLineL.size
                    val rL = (
                        readTap(bedLineL, bedIdx, bedTapsL[0], len) * 0.42 +
                            readTap(bedLineL, bedIdx, bedTapsL[1], len) * 0.30 +
                            readTap(bedLineL, bedIdx, bedTapsL[2], len) * 0.19 +
                            readTap(bedLineL, bedIdx, bedTapsL[3], len) * 0.12
                        )
                    val rR = (
                        readTap(bedLineR, bedIdx, bedTapsR[0], len) * 0.42 +
                            readTap(bedLineR, bedIdx, bedTapsR[1], len) * 0.30 +
                            readTap(bedLineR, bedIdx, bedTapsR[2], len) * 0.19 +
                            readTap(bedLineR, bedIdx, bedTapsR[3], len) * 0.12
                        )
                    val dampL = bedReflLp.tickL(rL)
                    val dampR = if (stereo) bedReflLp.tickR(rR) else dampL

                    bedLineL[bedIdx] = eqL + dampR * 0.28
                    bedLineR[bedIdx] = eqR + dampL * 0.28
                    bedIdx = if (bedIdx + 1 == len) 0 else bedIdx + 1

                    // Cozy intimate stereo width (0.88x side)
                    val mL = eqL * 0.80 + dampL * 0.30
                    val mR = eqR * 0.80 + dampR * 0.30
                    val mid = (mL + mR) * 0.5
                    val side = (mL - mR) * 0.5 * 0.88
                    procL = mid + side
                    procR = mid - side
                }

                AcousticEnvironment.BATHROOM -> {
                    val shapedL = bathTileAir.tickL(bathBox.tickL(bathLowTrim.tickL(dryL)))
                    val shapedR = if (stereo) bathTileAir.tickR(bathBox.tickR(bathLowTrim.tickR(dryR))) else shapedL

                    val inMono = (shapedL + shapedR) * 0.5 * 0.28
                    val wetL = tickBathroomChannel(inMono, bathCombsL, bathCombIdxL, bathCombStoreL, bathAllsL, bathAllIdxL)
                    val wetR = if (stereo) {
                        tickBathroomChannel(inMono, bathCombsR, bathCombIdxR, bathCombStoreR, bathAllsR, bathAllIdxR)
                    } else {
                        wetL
                    }

                    procL = shapedL * 0.66 + wetL * 0.44
                    procR = shapedR * 0.66 + wetR * 0.44
                }

                AcousticEnvironment.CAVE -> {
                    val eqL = caveRumble.tickL(dryL)
                    val eqR = if (stereo) caveRumble.tickR(dryR) else eqL

                    val len = caveLineL.size
                    val eL = (
                        readTap(caveLineL, caveIdx, caveTapsL[0], len) * 0.40 +
                            readTap(caveLineL, caveIdx, caveTapsL[1], len) * 0.30 +
                            readTap(caveLineL, caveIdx, caveTapsL[2], len) * 0.20 +
                            readTap(caveLineL, caveIdx, caveTapsL[3], len) * 0.14
                        )
                    val eR = (
                        readTap(caveLineR, caveIdx, caveTapsR[0], len) * 0.40 +
                            readTap(caveLineR, caveIdx, caveTapsR[1], len) * 0.30 +
                            readTap(caveLineR, caveIdx, caveTapsR[2], len) * 0.20 +
                            readTap(caveLineR, caveIdx, caveTapsR[3], len) * 0.14
                        )
                    val darkL = caveDark.tickL(caveEchoLp.tickL(eL))
                    val darkR = if (stereo) caveDark.tickR(caveEchoLp.tickR(eR)) else darkL

                    // Cross-coupled stone wall feedback
                    caveLineL[caveIdx] = eqL + darkR * 0.46
                    caveLineR[caveIdx] = eqR + darkL * 0.46
                    caveIdx = if (caveIdx + 1 == len) 0 else caveIdx + 1

                    val mixL = eqL * 0.72 + darkL * 0.48
                    val mixR = eqR * 0.72 + darkR * 0.48
                    val mid = (mixL + mixR) * 0.5
                    val side = (mixL - mixR) * 0.5 * 1.15
                    procL = mid + side
                    procR = mid - side
                }

                AcousticEnvironment.NONE -> {
                    procL = dryL
                    procR = dryR
                }
            }

            val outL = dryL + (procL - dryL) * wetMix
            val outR = dryR + (procR - dryR) * wetMix
            buf[i] = softLimit(outL)
            if (stereo) buf[i + 1] = softLimit(outR)
            i += channels
        }
    }

    private fun clearStateForSwitch() {
        uwLp1.reset()
        uwLp2.reset()
        uwBody.reset()
        uwSubTrim.reset()
        uwDelayL.fill(0.0)
        uwDelayR.fill(0.0)
        bedWarm.reset()
        bedHighCut.reset()
        bedReflLp.reset()
        bedLineL.fill(0.0)
        bedLineR.fill(0.0)
        bathBox.reset()
        bathTileAir.reset()
        bathLowTrim.reset()
        for (c in bathCombsL) c.fill(0.0)
        for (c in bathCombsR) c.fill(0.0)
        bathCombStoreL.fill(0.0)
        bathCombStoreR.fill(0.0)
        for (a in bathAllsL) a.fill(0.0)
        for (a in bathAllsR) a.fill(0.0)
        caveRumble.reset()
        caveDark.reset()
        caveEchoLp.reset()
        caveLineL.fill(0.0)
        caveLineR.fill(0.0)
    }

    private fun tickBathroomChannel(
        input: Double,
        combs: Array<DoubleArray>,
        combIdx: IntArray,
        combStore: DoubleArray,
        alls: Array<DoubleArray>,
        allIdx: IntArray,
    ): Double {
        var out = 0.0
        for (k in 0 until 4) {
            val buf = combs[k]
            val idx = combIdx[k]
            val y = buf[idx]
            // Very low damping (0.08) preserves crisp ceramic-tile high reflections
            var store = y * 0.92 + combStore[k] * 0.08
            if (abs(store) < 1e-25) store = 0.0
            combStore[k] = store
            buf[idx] = input + store * 0.78
            combIdx[k] = if (idx + 1 == buf.size) 0 else idx + 1
            out += y
        }
        out *= 0.45
        for (k in 0 until 2) {
            val buf = alls[k]
            val idx = allIdx[k]
            val b = buf[idx]
            val y = -out + b
            var w = out + b * 0.52
            if (abs(w) < 1e-25) w = 0.0
            buf[idx] = w
            allIdx[k] = if (idx + 1 == buf.size) 0 else idx + 1
            out = y
        }
        return out
    }

    private fun ms(millis: Double): Int = max(1, (rate * millis / 1000.0).toInt())

    private fun readTap(line: DoubleArray, writeIdx: Int, delaySamples: Int, len: Int): Double {
        var r = writeIdx - delaySamples
        if (r < 0) r += len
        return line[r]
    }

    private fun readFrac(line: DoubleArray, writeIdx: Int, delaySamples: Double, len: Int): Double {
        val dInt = delaySamples.toInt()
        val frac = delaySamples - dInt
        var i0 = writeIdx - dInt
        if (i0 < 0) i0 += len
        var i1 = i0 - 1
        if (i1 < 0) i1 += len
        return line[i0] + (line[i1] - line[i0]) * frac
    }

    private fun softLimit(x: Double): Float {
        val a = abs(x)
        if (a <= 0.82) return x.toFloat()
        val y = 0.82 + 0.16 * tanh((a - 0.82) / 0.16)
        return (if (x < 0.0) -y else y).toFloat()
    }

    private class OnePoleLp {
        private var coef = 0.5
        private var sL = 0.0
        private var sR = 0.0

        fun configure(rate: Double, freq: Double) {
            coef = 1.0 - exp(-2.0 * PI * freq.coerceIn(40.0, rate * 0.45) / rate)
        }

        fun reset() {
            sL = 0.0
            sR = 0.0
        }

        fun tickL(x: Double): Double {
            sL += coef * (x - sL)
            if (abs(sL) < 1e-25) sL = 0.0
            return sL
        }

        fun tickR(x: Double): Double {
            sR += coef * (x - sR)
            if (abs(sR) < 1e-25) sR = 0.0
            return sR
        }
    }

    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0

        private var z1L = 0.0
        private var z2L = 0.0
        private var z1R = 0.0
        private var z2R = 0.0

        fun reset() {
            z1L = 0.0; z2L = 0.0; z1R = 0.0; z2R = 0.0
        }

        fun tickL(x: Double): Double {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            if (abs(z1L) < 1e-25) z1L = 0.0
            if (abs(z2L) < 1e-25) z2L = 0.0
            return y
        }

        fun tickR(x: Double): Double {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            if (abs(z1R) < 1e-25) z1R = 0.0
            if (abs(z2R) < 1e-25) z2R = 0.0
            return y
        }

        fun setLowPass(rate: Double, freq: Double, q: Double) {
            updateLowPassCoeffs(rate, freq, q)
        }

        fun updateLowPassCoeffs(rate: Double, freq: Double, q: Double) {
            val f = freq.coerceIn(40.0, rate * 0.45)
            val w0 = 2.0 * PI * f / rate
            val c = cos(w0)
            val s = sin(w0)
            val alpha = s / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - c) * 0.5) / a0
            b1 = (1.0 - c) / a0
            b2 = ((1.0 - c) * 0.5) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setHighPass(rate: Double, freq: Double, q: Double) {
            val f = freq.coerceIn(20.0, rate * 0.45)
            val w0 = 2.0 * PI * f / rate
            val c = cos(w0)
            val s = sin(w0)
            val alpha = s / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + c) * 0.5) / a0
            b1 = (-(1.0 + c)) / a0
            b2 = ((1.0 + c) * 0.5) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setPeaking(rate: Double, freq: Double, q: Double, db: Double) {
            val f = freq.coerceIn(20.0, rate * 0.45)
            val a = 10.0.pow(db / 40.0)
            val w0 = 2.0 * PI * f / rate
            val c = cos(w0)
            val s = sin(w0)
            val alpha = s / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * c) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun setLowShelf(rate: Double, freq: Double, slope: Double, db: Double) {
            val f = freq.coerceIn(20.0, rate * 0.45)
            val a = 10.0.pow(db / 40.0)
            val w0 = 2.0 * PI * f / rate
            val c = cos(w0)
            val s = sin(w0)
            val alpha = (s / 2.0) * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtA = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * c + twoSqrtA
            b0 = (a * ((a + 1.0) - (a - 1.0) * c + twoSqrtA)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * c - twoSqrtA)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * c - twoSqrtA) / a0
        }

        fun setHighShelf(rate: Double, freq: Double, slope: Double, db: Double) {
            val f = freq.coerceIn(20.0, rate * 0.45)
            val a = 10.0.pow(db / 40.0)
            val w0 = 2.0 * PI * f / rate
            val c = cos(w0)
            val s = sin(w0)
            val alpha = (s / 2.0) * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtA = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * c + twoSqrtA
            b0 = (a * ((a + 1.0) + (a - 1.0) * c + twoSqrtA)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * c)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * c - twoSqrtA)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * c)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * c - twoSqrtA) / a0
        }
    }
}
