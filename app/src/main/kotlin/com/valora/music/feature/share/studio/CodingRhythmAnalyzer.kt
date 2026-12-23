package com.valora.music.feature.share.studio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Deterministic Music & Rhythm Analysis module for Typography Coding.
 *
 * Estimates beat tempo, rhythmic pulse, vocal intensity, phrase energy (calm vs. dense/climax),
 * and instrumental transitions directly from the song's synced lyric cadence and timestamps so
 * both Live Preview and Full HD MP4 export produce frame-identical musical responsiveness.
 */
internal class CodingRhythmAnalyzer {

    data class RhythmFrame(
        /** Sharp percussive beat impulse [0..1] peaking right on each beat downbeat. */
        val beatPulse: Float,
        /** Smooth continuous sinusoidal groove wave [-1..+1] synchronized to estimated tempo. */
        val grooveWave: Float,
        /** Normalized vocal intensity [0..1] (high while actively singing, low in instrumental gaps). */
        val vocalIntensity: Float,
        /** Phrase energy [0..1] derived from word/syllable density (soft verse vs. energetic chorus). */
        val phraseEnergy: Float,
        /** True during high-density energetic passages / climax phrases. */
        val isClimax: Boolean,
        /** Smooth transition factor [0..1] rising during gaps between lines or verses. */
        val transitionFactor: Float,
        /** Estimated tempo in BPM (clamped to realistic musical range 78..152 BPM). */
        val estimatedBpm: Float,
    )

    private var cachedHash = 0
    private var cachedBpm = 112f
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
        val beatPeriodMs = (60_000f / bpm).coerceAtLeast(350f)

        // Phase aligned to first lyric start so beats naturally land on musical bars
        val phaseOriginMs = lines.firstOrNull()?.startMs ?: 0L
        val relMs = (songPosMs - phaseOriginMs).coerceAtLeast(0L).toFloat()
        val beatCycle = (relMs % beatPeriodMs) / beatPeriodMs // [0..1)
        val rawBeatPulse = exp(-beatCycle * 5.8f) // crisp attack, natural musical decay
        val grooveWave = sin((relMs / beatPeriodMs) * (2.0 * PI)).toFloat()

        // Vocal & phrase energy analysis
        val vocalIntensity: Float
        val phraseEnergy: Float
        val transitionFactor: Float

        if (activeIdx in lines.indices) {
            val line = lines[activeIdx]
            val lineDur = (line.endMs - line.startMs).coerceAtLeast(300L).toFloat()
            val posInLine = (songPosMs - line.startMs).toFloat()
            val insideLine = songPosMs in line.startMs..line.endMs

            // Smooth attack & release on vocal intensity
            vocalIntensity = when {
                posInLine < 0f -> 0.15f
                insideLine -> {
                    val attack = (posInLine / min(180f, lineDur * 0.25f)).coerceIn(0f, 1f)
                    val release = ((line.endMs - songPosMs).toFloat() / min(220f, lineDur * 0.25f)).coerceIn(0f, 1f)
                    (0.35f + 0.65f * min(attack, release)).coerceIn(0.25f, 1f)
                }
                else -> {
                    val afterEnd = (songPosMs - line.endMs).toFloat()
                    (0.35f * exp(-afterEnd / 320f)).coerceIn(0.12f, 0.35f)
                }
            }

            phraseEnergy = if (activeIdx < cachedLineEnergies.size) cachedLineEnergies[activeIdx] else 0.55f

            // Transition factor rises smoothly at line boundaries and instrumental pauses
            val nextStart = if (activeIdx < lines.lastIndex) lines[activeIdx + 1].startMs else Long.MAX_VALUE
            val gapAfter = if (nextStart < Long.MAX_VALUE) (nextStart - line.endMs).coerceAtLeast(0L) else 1500L
            val entryPull = (1f - easeCubicOut((posInLine / 340f).coerceIn(0f, 1f))) * 0.85f
            val endLead = if (songPosMs > line.endMs - 220L) {
                val t = ((songPosMs - (line.endMs - 220L)).toFloat() / (220f + min(gapAfter.toFloat(), 450f))).coerceIn(0f, 1f)
                easeCubicOut(t) * if (gapAfter > 500L) 1.0f else 0.65f
            } else {
                0f
            }
            transitionFactor = max(entryPull, endLead).coerceIn(0f, 1f)
        } else {
            vocalIntensity = 0.20f
            phraseEnergy = 0.38f
            transitionFactor = 0.80f
        }

        // Climax detection: dense energetic phrase during active singing
        val isClimax = phraseEnergy >= 0.68f && vocalIntensity >= 0.55f
        val effectiveBeat = (rawBeatPulse * (0.45f + 0.55f * phraseEnergy) * strength).coerceIn(0f, 1.2f)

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
            cachedBpm = 112f
            cachedLineEnergies = FloatArray(0)
            return
        }

        // Estimate natural musical cadence from inter-line intervals & word density
        var wordRateSum = 0f
        var validCount = 0
        val energies = FloatArray(lines.size)
        for (i in lines.indices) {
            val l = lines[i]
            val durSec = ((l.endMs - l.startMs).coerceAtLeast(350L)) / 1000f
            val wordCount = l.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }.coerceAtLeast(1)
            val wps = (wordCount / durSec).coerceIn(0.6f, 6.5f)
            wordRateSum += wps
            validCount++
            // Normalize words-per-second into [0.22..1.0] phrase energy
            energies[i] = ((wps - 1.0f) / 3.4f).coerceIn(0.22f, 1.0f)
        }
        // Smooth adjacent phrase energies so verses/choruses flow organically
        for (i in energies.indices) {
            val prev = if (i > 0) energies[i - 1] else energies[i]
            val next = if (i < energies.lastIndex) energies[i + 1] else energies[i]
            energies[i] = (prev * 0.2f + energies[i] * 0.6f + next * 0.2f).coerceIn(0.22f, 1.0f)
        }
        cachedLineEnergies = energies

        val avgWps = if (validCount > 0) wordRateSum / validCount else 2.4f
        cachedBpm = (82f + avgWps * 14.5f).coerceIn(84f, 148f)
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }
}
