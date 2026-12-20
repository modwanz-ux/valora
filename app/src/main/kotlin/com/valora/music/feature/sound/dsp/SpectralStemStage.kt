package com.valora.music.feature.sound.dsp

import com.valora.music.feature.sound.stem.StemManager
import com.valora.music.feature.sound.stem.StemTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-precision Non-AI On-Device 6-Stem Spectral Separator & Mixer:
 * VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER.
 *
 * Uses zero-allocation 2048-point STFT Overlap-Add (50% COLA sqrt-Hann window, ~21.5 Hz bin resolution)
 * combining three classical signal-processing engines in the complex time-frequency domain:
 * 1. Per-bin Complex Stereo Coherence / Azimuth Panning (ADRess-style) to isolate center Vocals from stereo instruments.
 * 2. Real-time Per-bin HPSS (Harmonic-Percussive Source Separation via 7-frame temporal vs spectral persistence) to isolate Drums.
 * 3. Spectral-Spatial Harmonic Decomposition with exact partition-of-unity weighting (transparent when all 6 stems = 100%).
 *
 * Runs 100% on-device without any AI model or external server, on every song (streaming, cached, or local).
 */
class SpectralStemStage {
    companion object {
        private const val N = 2048
        private const val HALF = N / 2
        private const val BINS = HALF + 1 // 1025 bins
        private const val HOP = HALF // 50% overlap (exact COLA with sqrt-Hann analysis/synthesis)
        private const val HPSS_FRAMES = 7
    }

    private var sampleRate = 44100
    private var channels = 2

    // Precomputed COLA sqrt-Hann window & FFT twiddle tables (zero allocation in audio loop)
    private val window = FloatArray(N)
    private val bitRev = IntArray(N)
    private val cosTable = FloatArray(HALF)
    private val sinTable = FloatArray(HALF)

    // Analysis / Overlap-Add ring buffers
    private val inL = FloatArray(N)
    private val inR = FloatArray(N)
    private val outAccumL = FloatArray(N)
    private val outAccumR = FloatArray(N)
    private val readyOutL = FloatArray(HOP)
    private val readyOutR = FloatArray(HOP)
    private var inPos = 0
    private var outReadPos = HOP // starts empty until first hop processed
    private var primed = false

    // FFT work buffers (real & imag for Left and Right)
    private val reL = FloatArray(N)
    private val imL = FloatArray(N)
    private val reR = FloatArray(N)
    private val imR = FloatArray(N)

    // HPSS 7-frame temporal magnitude ring buffer + per-frame scratch
    private val magHistory = Array(HPSS_FRAMES) { FloatArray(BINS) }
    private var histIdx = 0
    private val curMag = FloatArray(BINS)
    private val tempSort = FloatArray(HPSS_FRAMES)

    // Precomputed frequency-bin curves (updated on configure)
    private val binFreq = FloatArray(BINS)
    private val vocalBandCurve = FloatArray(BINS)
    private val bassBandCurve = FloatArray(BINS)
    private val guitarBandCurve = FloatArray(BINS)
    private val pianoBandCurve = FloatArray(BINS)
    private val otherBandCurve = FloatArray(BINS)

    // Smoothed gains (for click-free Solo, Auto Solo, Mute, Master Volume, and slider drags)
    private var gVocals = 1f
    private var gDrums = 1f
    private var gGuitar = 1f
    private var gBass = 1f
    private var gPiano = 1f
    private var gOther = 1f
    private var gMaster = 1f
    private var wetMix = 0f // 0 = bit-exact bypass, 1 = full spectral mixer

    init {
        // Sqrt-Hann window: analysis * synthesis = sin^2(pi * n / N), exact COLA sum = 1.0 at 50% overlap
        for (i in 0 until N) {
            val h = 0.5 * (1.0 - cos(2.0 * PI * i / N))
            window[i] = sqrt(h).toFloat()
        }
        // Bit-reversal indices & twiddles for radix-2 Cooley-Tukey FFT
        val bits = Integer.numberOfTrailingZeros(N)
        for (i in 0 until N) {
            bitRev[i] = Integer.reverse(i) ushr (32 - bits)
        }
        for (i in 0 until HALF) {
            val angle = -2.0 * PI * i / N
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
    }

    fun configure(rate: Int, ch: Int) {
        sampleRate = rate.coerceAtLeast(8000)
        channels = ch.coerceIn(1, 2)
        val hzPerBin = sampleRate.toFloat() / N.toFloat()
        for (k in 0 until BINS) {
            val f = k * hzPerBin
            binFreq[k] = f
            // Smooth spectral priors for each stem register (Hz)
            bassBandCurve[k] = smoothDrop(f, 155f, 235f)
            vocalBandCurve[k] = smoothRise(f, 165f, 260f) * smoothDrop(f, 5200f, 8200f)
            guitarBandCurve[k] = smoothRise(f, 220f, 380f) * smoothDrop(f, 3000f, 4800f)
            pianoBandCurve[k] =
                (smoothRise(f, 120f, 210f) * smoothDrop(f, 1400f, 2400f) * 0.90f) +
                    (smoothRise(f, 2000f, 2800f) * smoothDrop(f, 4500f, 6500f) * 0.55f)
            otherBandCurve[k] = smoothRise(f, 3400f, 5200f) * 0.95f + smoothRise(f, 260f, 600f) * 0.25f
        }
        reset()
    }

    fun reset() {
        inL.fill(0f); inR.fill(0f)
        outAccumL.fill(0f); outAccumR.fill(0f)
        readyOutL.fill(0f); readyOutR.fill(0f)
        for (row in magHistory) row.fill(0f)
        histIdx = 0
        inPos = 0
        outReadPos = HOP
        primed = false
    }

    fun process(buf: FloatArray, frames: Int) {
        val enabled = StemManager.dspEnabled.value
        val mix = StemManager.mixState.value

        val tVocals = if (enabled) mix.effectiveGain(StemTrack.VOCALS) else 1f
        val tDrums = if (enabled) mix.effectiveGain(StemTrack.DRUMS) else 1f
        val tGuitar = if (enabled) mix.effectiveGain(StemTrack.GUITAR) else 1f
        val tBass = if (enabled) mix.effectiveGain(StemTrack.BASS) else 1f
        val tPiano = if (enabled) mix.effectiveGain(StemTrack.PIANO) else 1f
        val tOther = if (enabled) mix.effectiveGain(StemTrack.OTHER) else 1f
        val tMaster = if (enabled) mix.masterVolume else 1f

        val isNeutral =
            !enabled || (
                abs(tVocals - 1f) < 1e-3f &&
                    abs(tDrums - 1f) < 1e-3f &&
                    abs(tGuitar - 1f) < 1e-3f &&
                    abs(tBass - 1f) < 1e-3f &&
                    abs(tPiano - 1f) < 1e-3f &&
                    abs(tOther - 1f) < 1e-3f &&
                    abs(tMaster - 1f) < 1e-3f
                )

        if (isNeutral && wetMix < 1e-3f) {
            gVocals = 1f; gDrums = 1f; gGuitar = 1f; gBass = 1f; gPiano = 1f; gOther = 1f; gMaster = 1f
            wetMix = 0f
            return
        }

        val targetWet = if (isNeutral) 0f else 1f
        val wetStep = 1f / (0.025f * sampleRate).coerceAtLeast(1f)
        val isStereo = channels == 2

        for (f in 0 until frames) {
            val dryL: Float
            val dryR: Float
            if (isStereo) {
                val idx = f * 2
                dryL = buf[idx]
                dryR = buf[idx + 1]
            } else {
                dryL = buf[f]
                dryR = dryL
            }

            // Push into second half of 2048-sample analysis buffer
            inL[HALF + inPos] = dryL
            inR[HALF + inPos] = dryR
            inPos++

            if (inPos >= HOP) {
                // Smooth gains once per hop (~23ms) for glitch-free transitions
                val alpha = 0.55f
                gVocals += (tVocals - gVocals) * alpha
                gDrums += (tDrums - gDrums) * alpha
                gGuitar += (tGuitar - gGuitar) * alpha
                gBass += (tBass - gBass) * alpha
                gPiano += (tPiano - gPiano) * alpha
                gOther += (tOther - gOther) * alpha
                gMaster += (tMaster - gMaster) * alpha

                processSpectralFrame(isStereo)

                // Shift analysis buffer left by HOP
                System.arraycopy(inL, HOP, inL, 0, HALF)
                System.arraycopy(inR, HOP, inR, 0, HALF)
                inPos = 0
                outReadPos = 0
                primed = true
            }

            // Smooth crossfade between dry and spectral output
            if (wetMix < targetWet) wetMix = min(targetWet, wetMix + wetStep)
            else if (wetMix > targetWet) wetMix = max(targetWet, wetMix - wetStep)

            val procL = if (primed && outReadPos < HOP) readyOutL[outReadPos] else dryL
            val procR = if (primed && outReadPos < HOP) readyOutR[outReadPos] else dryR
            if (outReadPos < HOP) outReadPos++

            val w = wetMix
            val invW = 1f - w
            val outL = softLimit(dryL * invW + procL * w)
            val outR = softLimit(dryR * invW + procR * w)

            if (isStereo) {
                val idx = f * 2
                buf[idx] = outL
                buf[idx + 1] = outR
            } else {
                buf[f] = outL
            }
        }
    }

    private fun processSpectralFrame(isStereo: Boolean) {
        // 1. Apply sqrt-Hann analysis window
        for (i in 0 until N) {
            val w = window[i]
            reL[i] = inL[i] * w
            imL[i] = 0f
            if (isStereo) {
                reR[i] = inR[i] * w
                imR[i] = 0f
            }
        }

        // 2. Forward FFT
        fft(reL, imL, inverse = false)
        if (isStereo) fft(reR, imR, inverse = false)

        // 3. Record total magnitude spectrum for 7-frame HPSS median
        val histRow = magHistory[histIdx]
        for (k in 0 until BINS) {
            val mL = sqrt(reL[k] * reL[k] + imL[k] * imL[k])
            val m = if (isStereo) 0.5f * (mL + sqrt(reR[k] * reR[k] + imR[k] * imR[k])) else mL
            curMag[k] = m
            histRow[k] = m
        }
        histIdx = (histIdx + 1) % HPSS_FRAMES

        // 4. Per-bin Spectral + Stereo-Coherence + HPSS 6-Stem Decomposition
        val master = gMaster
        val soloBoostMode = (gVocals + gDrums + gGuitar + gBass + gPiano + gOther) <= 1.25f

        for (k in 0 until BINS) {
            val lr = reL[k]; val li = imL[k]
            val rr = if (isStereo) reR[k] else lr
            val ri = if (isStereo) imR[k] else li

            // A. HPSS: Temporal median (Harmonic) vs Spectral median (Percussive)
            for (h in 0 until HPSS_FRAMES) tempSort[h] = magHistory[h][k]
            val harmonicMed = median7(tempSort)

            val kStart = (k - 3).coerceAtLeast(0)
            val kEnd = (k + 3).coerceAtMost(BINS - 1)
            var count = 0
            for (j in kStart..kEnd) tempSort[count++] = curMag[j]
            while (count < HPSS_FRAMES) tempSort[count++] = curMag[k]
            val percussiveMed = median7(tempSort)

            val h2 = harmonicMed * harmonicMed
            val p2 = percussiveMed * percussiveMed
            val percMask = (p2 / (p2 + h2 * 1.15f + 1e-12f)).coerceIn(0f, 1f)
            val harmMask = 1f - percMask

            // B. Complex Stereo Coherence / Center Panning Mask (per bin!)
            val powL = lr * lr + li * li
            val powR = rr * rr + ri * ri
            val denom = powL + powR + 1e-12f
            val centerMask: Float
            val wideMask: Float
            if (isStereo) {
                val crossRe = lr * rr + li * ri
                val phaseSim = (2f * crossRe / denom).coerceIn(-1f, 1f)
                val levelBal = (2f * sqrt(powL * powR) / denom).coerceIn(0f, 1f)
                val rawCenter = (max(0f, phaseSim) * levelBal)
                // Sharpen center selectivity when soloing/muting vocals
                centerMask = (rawCenter * rawCenter * rawCenter).coerceIn(0f, 1f)
                wideMask = (1f - max(0f, phaseSim)).coerceIn(0f, 1f)
            } else {
                centerMask = 0.72f
                wideMask = 0.28f
            }

            // C. Spectral-Spatial 6-Stem Weights (Partition of Unity: sum == 1.0)
            val wBass = bassBandCurve[k] * (0.35f + 0.65f * harmMask)
            val wDrums = percMask * (0.72f + 0.28f * (1f - bassBandCurve[k] * 0.35f)) +
                bassBandCurve[k] * percMask * 0.65f
            val wVocals = harmMask * vocalBandCurve[k] * centerMask * 1.35f
            val nonCenter = (1f - centerMask * 0.88f).coerceIn(0.05f, 1f)
            val wGuitar = harmMask * guitarBandCurve[k] * nonCenter * (0.65f + 0.35f * (1f - wideMask * 0.4f))
            val wPiano = harmMask * pianoBandCurve[k] * nonCenter * (0.75f + 0.25f * (1f - percMask))
            val wOther = harmMask * (otherBandCurve[k] * nonCenter + wideMask * 0.55f)

            val wSum = wBass + wDrums + wGuitar + wPiano + wVocals + wOther + 1e-9f
            val nBass = wBass / wSum
            val nDrums = wDrums / wSum
            val nVocals = wVocals / wSum
            val nGuitar = wGuitar / wSum
            val nPiano = wPiano / wSum
            val nOther = wOther / wSum

            // Linear weighted spectral gain
            var gain =
                nVocals * gVocals +
                    nDrums * gDrums +
                    nGuitar * gGuitar +
                    nBass * gBass +
                    nPiano * gPiano +
                    nOther * gOther

            // When isolating/soloing a stem, apply gentle Wiener power-sharpening to reduce residual bleed
            if (soloBoostMode && gain < 0.85f) {
                gain = gain * gain
            }

            // Mid/Side vocal rejection reinforcement when VOCALS is muted/low on stereo tracks
            val outLr: Float
            val outLi: Float
            val outRr: Float
            val outRi: Float
            if (isStereo && gVocals < 0.25f && vocalBandCurve[k] > 0.3f && centerMask > 0.55f) {
                // Suppress dead-center Mid while preserving Side stereo instruments
                val mr = 0.5f * (lr + rr)
                val mi = 0.5f * (li + ri)
                val sr = 0.5f * (lr - rr)
                val si = 0.5f * (li - ri)
                val midSuppress = (1f - (1f - gVocals) * centerMask * vocalBandCurve[k] * harmMask * 0.94f).coerceIn(0.04f, 1f)
                val sideGain = (nGuitar * gGuitar + nPiano * gPiano + nOther * gOther + nDrums * gDrums + nBass * gBass) /
                    (1f - nVocals + 1e-6f)
                val mG = gain * midSuppress * master
                val sG = sideGain.coerceIn(0f, 1.15f) * master
                outLr = mr * mG + sr * sG
                outLi = mi * mG + si * sG
                outRr = mr * mG - sr * sG
                outRi = mi * mG - si * sG
            } else {
                val fg = gain * master
                outLr = lr * fg
                outLi = li * fg
                outRr = rr * fg
                outRi = ri * fg
            }

            reL[k] = outLr; imL[k] = outLi
            if (isStereo) {
                reR[k] = outRr; imR[k] = outRi
            }
            if (k in 1 until HALF) {
                val mirror = N - k
                reL[mirror] = outLr; imL[mirror] = -outLi
                if (isStereo) {
                    reR[mirror] = outRr; imR[mirror] = -outRi
                }
            }
        }

        // 5. Inverse FFT + sqrt-Hann synthesis window + Overlap-Add
        fft(reL, imL, inverse = true)
        if (isStereo) fft(reR, imR, inverse = true)

        for (i in 0 until N) {
            val w = window[i]
            outAccumL[i] += reL[i] * w
            if (isStereo) outAccumR[i] += reR[i] * w
        }

        // Emit first HOP samples, shift overlap accumulator left by HOP
        System.arraycopy(outAccumL, 0, readyOutL, 0, HOP)
        System.arraycopy(outAccumL, HOP, outAccumL, 0, HALF)
        outAccumL.fill(0f, HALF, N)

        if (isStereo) {
            System.arraycopy(outAccumR, 0, readyOutR, 0, HOP)
            System.arraycopy(outAccumR, HOP, outAccumR, 0, HALF)
            outAccumR.fill(0f, HALF, N)
        } else {
            System.arraycopy(readyOutL, 0, readyOutR, 0, HOP)
        }
    }

    /** In-place radix-2 Cooley-Tukey FFT / IFFT. */
    private fun fft(re: FloatArray, im: FloatArray, inverse: Boolean) {
        for (i in 0 until N) {
            val j = bitRev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var size = 2
        while (size <= N) {
            val halfSize = size ushr 1
            val tableStep = N / size
            var i = 0
            while (i < N) {
                var k = 0
                for (j in i until i + halfSize) {
                    val c = cosTable[k]
                    val s = if (inverse) -sinTable[k] else sinTable[k]
                    val jh = j + halfSize
                    val tRe = re[jh] * c - im[jh] * s
                    val tIm = re[jh] * s + im[jh] * c
                    re[jh] = re[j] - tRe
                    im[jh] = im[j] - tIm
                    re[j] += tRe
                    im[j] += tIm
                    k += tableStep
                }
                i += size
            }
            size = size shl 1
        }
        if (inverse) {
            val invN = 1f / N.toFloat()
            for (i in 0 until N) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }

    /** Fast insertion-sort median of 7 floats (zero allocation). */
    private fun median7(a: FloatArray): Float {
        for (i in 1 until HPSS_FRAMES) {
            val v = a[i]
            var j = i - 1
            while (j >= 0 && a[j] > v) {
                a[j + 1] = a[j]
                j--
            }
            a[j + 1] = v
        }
        return a[3]
    }

    private fun smoothRise(x: Float, edge0: Float, edge1: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothDrop(x: Float, edge0: Float, edge1: Float): Float = 1f - smoothRise(x, edge0, edge1)

    private fun softLimit(x: Float): Float {
        if (x > 0.98f) return 0.98f + 0.02f * ((x - 0.98f) / (1f + abs(x - 0.98f)))
        if (x < -0.98f) return -0.98f + 0.02f * ((x + 0.98f) / (1f + abs(x + 0.98f)))
        return x
    }
}
