package com.valora.music.feature.share.studio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Deterministic Music & Rhythm Analysis module for Typography Coding (v43 Smooth Calibration).
 *
 * Calibrated specifically for silky-smooth macro camera flow matching the reference aesthetic:
 * - No aggressive per-line camera yo-yo zoom-outs on consecutive lyric lines.
 * - `transitionFactor` rises gently ONLY during genuine instrumental pauses (> 900 ms) so
 *   the camera stays intimately locked on the active line during singing.
 * - Soft, musical beat/groove curves scaled smoothly to song tempo (ballad vs. upbeat).
 */
internal class CodingRhythmAnalyzer {

    data class RhythmFrame(
        /** Soft musical beat pulse [0..1] peaking smoothly on downbeats. */
        val beatPulse: Float,
        /** Smooth continuous sinusoidal groove wave [-1..+1] synchronized to estimated tempo. */
        val grooveWave: Float,
        /** Normalized vocal intensity [0..1] (high while actively singing, low in instrumental gaps). */
        val vocalIntensity: Float,
        /** Phrase energy [0..1] derived from word/syllable density (soft ballad vs. energetic chorus). */
        val phraseEnergy: Float,
        /** True during high-density energetic passages / climax phrases. */
        val isClimax: Boolean,
        /** Gentle pull-back factor [0..1] rising ONLY on genuine instrumental pauses (> 900 ms). */
        val transitionFactor: Float,
        /** Estimated tempo in BPM (clamped to realistic musical range 72..148 BPM). */
        val estimatedBpm: Float,
    )

    private var cachedHash = 0
    private var cachedBpm = 104f
    private var cachedLineEnergies = FloatArray(0)

    fun analyze(
        lines: List<SyncedLyricLine>,
        activeIdx: Int,
        songPosMs: Long,
        beatSyncEnabled: Boolean,
        beatSyncStrength: Float,
    ): RhythmFrame {
        ensureSongProfile(lines)

        val strength = if (beatSyncEnabled) beatSyncStrength.coerceIn(0f, 1.3f) else 0f
        val bpm = cachedBpm
        val beatPeriodMs = (60_000f / bpm).coerceAtLeast(380f)

        // Phase aligned to first lyric start so beats naturally land on musical bars
        val phaseOriginMs = lines.firstOrNull()?.startMs ?: 0L
        val relMs = (songPosMs - phaseOriginMs).coerceAtLeast(0L).toFloat()
        val beatCycle = (relMs % beatPeriodMs) / beatPeriodMs // [0..1)
        // Smooth rounded attack instead of harsh spike so motion never jerks
        val attackBlend = min(1f, beatCycle / 0.08f)
        val rawBeatPulse = attackBlend * exp(-beatCycle * 4.4f)
        val grooveWave = sin((relMs / beatPeriodMs) * (2.0 * PI)).toFloat()

        val vocalIntensity: Float
        val phraseEnergy: Float
        val transitionFactor: Float

        if (activeIdx in lines.indices) {
            val line = lines[activeIdx]
            val lineDur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
            val posInLine = (songPosMs - line.startMs).toFloat()
            val insideLine = songPosMs in line.startMs..line.endMs

            vocalIntensity = when {
                posInLine < 0f -> 0.18f
                insideLine -> {
                    val attack = easeCubicOut((posInLine / min(260f, lineDur * 0.28f)).coerceIn(0f, 1f))
                    val release = easeCubicOut(((line.endMs - songPosMs).toFloat() / min(280f, lineDur * 0.28f)).coerceIn(0f, 1f))
                    (0.40f + 0.60f * min(attack, release)).coerceIn(0.28f, 1f)
                }
                else -> {
                    val afterEnd = (songPosMs - line.endMs).toFloat()
                    (0.40f * exp(-afterEnd / 460f)).coerceIn(0.14f, 0.40f)
                }
            }

            phraseEnergy = if (activeIdx < cachedLineEnergies.size) cachedLineEnergies[activeIdx] else 0.50f

            // ONLY pull back gently during genuine instrumental pauses (> 900 ms) or outro.
            // Never whip the camera out between normal consecutive lyric lines!
            val nextStart = if (activeIdx < lines.lastIndex) lines[activeIdx + 1].startMs else Long.MAX_VALUE
            val gapAfter = if (nextStart < Long.MAX_VALUE) (nextStart - line.endMs).coerceAtLeast(0L) else 2400L

            transitionFactor = if (gapAfter > 900L && songPosMs > line.endMs) {
                val intoGap = (songPosMs - line.endMs).toFloat()
                val timeUntilNext = if (nextStart < Long.MAX_VALUE) (nextStart - songPosMs).toFloat() else 9999f
                val rise = easeCubicOut((intoGap / 550f).coerceIn(0f, 1f))
                val settle = easeCubicOut((timeUntilNext / 550f).coerceIn(0f, 1f))
                val gapStrength = ((gapAfter - 900f) / 1400f).coerceIn(0.18f, 0.72f)
                (min(rise, settle) * gapStrength).coerceIn(0f, 0.72f)
            } else {
                0f
            }
        } else {
            // Intro before the very first lyric line: calm, gentle establishing framing
            vocalIntensity = 0.22f
            phraseEnergy = 0.32f
            val firstStart = lines.firstOrNull()?.startMs ?: 0L
            val untilFirst = (firstStart - songPosMs).coerceAtLeast(0L).toFloat()
            transitionFactor = if (firstStart > 0L) {
                easeCubicOut((untilFirst / 900f).coerceIn(0f, 1f)) * 0.65f
            } else {
                0f
            }
        }

        val isClimax = phraseEnergy >= 0.70f && vocalIntensity >= 0.58f
        val effectiveBeat = (rawBeatPulse * (0.40f + 0.60f * phraseEnergy) * strength).coerceIn(0f, 1.0f)

        return RhythmFrame(
            beatPulse = effectiveBeat,
            grooveWave = grooveWave * (0.35f + 0.65f * phraseEnergy) * strength,
            vocalIntensity = vocalIntensity,
            phraseEnergy = phraseEnergy,
            isClimax = isClimax,
            transitionFactor = transitionFactor,
            estimatedBpm = bpm,
        )
    }

    private fun ensureSongProfile(lines: List<SyncedLyricLine>) {
        var h = 19
        for (l in lines) {
            h = 31 * h + l.startMs.toInt()
            h = 31 * h + l.endMs.toInt()
            h = 31 * h + l.text.length
        }
        if (h == cachedHash && cachedLineEnergies.size == lines.size) return
        cachedHash = h

        if (lines.isEmpty()) {
            cachedBpm = 104f
            cachedLineEnergies = FloatArray(0)
            return
        }

        var wordRateSum = 0f
        var validCount = 0
        val energies = FloatArray(lines.size)
        for (i in lines.indices) {
            val l = lines[i]
            val durSec = ((l.endMs - l.startMs).coerceAtLeast(350L)) / 1000f
            val wordCount = l.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }.coerceAtLeast(1)
            val wps = (wordCount / durSec).coerceIn(0.6f, 6.2f)
            wordRateSum += wps
            validCount++
            energies[i] = ((wps - 1.0f) / 3.4f).coerceIn(0.20f, 1.0f)
        }
        for (i in energies.indices) {
            val prev = if (i > 0) energies[i - 1] else energies[i]
            val next = if (i < energies.lastIndex) energies[i + 1] else energies[i]
            energies[i] = (prev * 0.22f + energies[i] * 0.56f + next * 0.22f).coerceIn(0.20f, 1.0f)
        }
        cachedLineEnergies = energies

        val avgWps = if (validCount > 0) wordRateSum / validCount else 2.2f
        cachedBpm = (76f + avgWps * 14.0f).coerceIn(76f, 144f)
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }
}
