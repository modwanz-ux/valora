package com.valora.music.feature.share.studio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

enum class SongSection(
    val label: String,
    val energyMult: Float,
) {
    INTRO("intro", 0.55f),
    VERSE("verse", 0.78f),
    PRE_CHORUS("pre-chorus", 0.96f),
    CHORUS("chorus", 1.28f),
    BRIDGE("bridge", 0.90f),
    INSTRUMENTAL("instrumental", 0.64f),
    OUTRO("outro", 0.50f),
}

/**
 * Deterministic Music, Beat & Song Section Analyzer for VALORA Typography Coding.
 *
 * Estimates BPM, beat/downbeat pulses, continuous groove wave, vocal intensity, phrase energy,
 * and song sections (intro, verse, pre-chorus, chorus, bridge, instrumental, outro) from synced
 * lyric cadence & repetition so verses stay calmer while choruses/drops hit harder.
 */
internal class CodingRhythmAnalyzer {

    data class RhythmFrame(
        /** Beat pulse [0..1] peaking smoothly on every beat. */
        val beatPulse: Float,
        /** Stronger downbeat pulse [0..1] peaking on bar 1 of every 4 beats. */
        val downbeatPulse: Float,
        /** Integer beat counter since phase origin (useful for deterministic spawns). */
        val beatIndex: Int,
        /** True when the current beat is a bar downbeat (every 4th beat). */
        val isDownbeat: Boolean,
        /** Smooth continuous sinusoidal groove wave [-1..+1] synchronized to estimated tempo. */
        val grooveWave: Float,
        /** Normalized vocal intensity [0..1] (high while actively singing, low in instrumental gaps). */
        val vocalIntensity: Float,
        /** Phrase energy [0..1] derived from word/syllable density (soft ballad vs. energetic chorus). */
        val phraseEnergy: Float,
        /** True during high-density energetic passages / chorus drops. */
        val isClimax: Boolean,
        /** Classified musical section at the current playback time. */
        val section: SongSection,
        /** Energy multiplier for the current section (calmer verse, punchier chorus). */
        val sectionEnergyMult: Float,
        /** Gentle pull-back factor [0..1] rising during genuine instrumental pauses (> 900 ms) or intro. */
        val transitionFactor: Float,
        /** Estimated tempo in BPM (clamped to realistic musical range 76..144 BPM). */
        val estimatedBpm: Float,
    )

    private var cachedHash = 0
    private var cachedBpm = 104f
    private var cachedLineEnergies = FloatArray(0)
    private var cachedLineSections: Array<SongSection> = emptyArray()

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

        val phaseOriginMs = lines.firstOrNull()?.startMs ?: 0L
        val relMs = (songPosMs - phaseOriginMs).coerceAtLeast(0L).toFloat()
        val beatFloat = relMs / beatPeriodMs
        val beatIndex = beatFloat.toInt()
        val beatCycle = beatFloat - beatIndex // [0..1)
        val isDownbeat = (beatIndex % 4 == 0)

        // Smooth rounded attack instead of harsh spike so motion never jerks
        val attackBlend = min(1f, beatCycle / 0.07f)
        val rawBeatPulse = attackBlend * exp(-beatCycle * 4.5f)
        val barCycle = ((beatFloat / 4f) - (beatIndex / 4)).coerceIn(0f, 1f)
        val barAttack = min(1f, barCycle / 0.02f)
        val rawDownbeatPulse = barAttack * exp(-barCycle * 9.5f)
        val grooveWave = sin(beatFloat * (2.0 * PI)).toFloat()

        val vocalIntensity: Float
        val phraseEnergy: Float
        val transitionFactor: Float
        val section: SongSection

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
                    (0.42f + 0.58f * min(attack, release)).coerceIn(0.28f, 1f)
                }
                else -> {
                    val afterEnd = (songPosMs - line.endMs).toFloat()
                    (0.40f * exp(-afterEnd / 460f)).coerceIn(0.14f, 0.40f)
                }
            }

            phraseEnergy = if (activeIdx < cachedLineEnergies.size) cachedLineEnergies[activeIdx] else 0.50f
            val baseSection = if (activeIdx < cachedLineSections.size) cachedLineSections[activeIdx] else SongSection.VERSE

            val nextStart = if (activeIdx < lines.lastIndex) lines[activeIdx + 1].startMs else Long.MAX_VALUE
            val gapAfter = if (nextStart < Long.MAX_VALUE) (nextStart - line.endMs).coerceAtLeast(0L) else 2400L

            if (activeIdx == lines.lastIndex && songPosMs > line.endMs + 400L) {
                section = SongSection.OUTRO
                transitionFactor = easeCubicOut(((songPosMs - line.endMs - 400f) / 800f).coerceIn(0f, 1f)) * 0.72f
            } else if (gapAfter > 1100L && songPosMs > line.endMs) {
                section = SongSection.INSTRUMENTAL
                val intoGap = (songPosMs - line.endMs).toFloat()
                val timeUntilNext = if (nextStart < Long.MAX_VALUE) (nextStart - songPosMs).toFloat() else 9999f
                val rise = easeCubicOut((intoGap / 550f).coerceIn(0f, 1f))
                val settle = easeCubicOut((timeUntilNext / 550f).coerceIn(0f, 1f))
                val gapStrength = ((gapAfter - 900f) / 1400f).coerceIn(0.18f, 0.72f)
                transitionFactor = (min(rise, settle) * gapStrength).coerceIn(0f, 0.72f)
            } else {
                section = baseSection
                transitionFactor = 0f
            }
        } else {
            // Intro before the very first lyric line
            vocalIntensity = 0.22f
            phraseEnergy = 0.30f
            section = SongSection.INTRO
            val firstStart = lines.firstOrNull()?.startMs ?: 0L
            val untilFirst = (firstStart - songPosMs).coerceAtLeast(0L).toFloat()
            transitionFactor = if (firstStart > 0L) {
                easeCubicOut((untilFirst / 900f).coerceIn(0f, 1f)) * 0.65f
            } else {
                0f
            }
        }

        val secMult = section.energyMult
        val isClimax = section == SongSection.CHORUS || (phraseEnergy >= 0.70f && vocalIntensity >= 0.58f)
        val effectiveBeat = (rawBeatPulse * (0.40f + 0.60f * phraseEnergy) * secMult * strength).coerceIn(0f, 1.0f)
        val effectiveDownbeat = (rawDownbeatPulse * (0.45f + 0.55f * phraseEnergy) * secMult * strength).coerceIn(0f, 1.0f)

        return RhythmFrame(
            beatPulse = effectiveBeat,
            downbeatPulse = effectiveDownbeat,
            beatIndex = beatIndex,
            isDownbeat = isDownbeat,
            grooveWave = grooveWave * (0.35f + 0.65f * phraseEnergy) * secMult * strength,
            vocalIntensity = vocalIntensity,
            phraseEnergy = phraseEnergy,
            isClimax = isClimax,
            section = section,
            sectionEnergyMult = secMult,
            transitionFactor = transitionFactor,
            estimatedBpm = bpm,
        )
    }

    fun sectionForLine(lines: List<SyncedLyricLine>, lineIdx: Int): SongSection {
        ensureSongProfile(lines)
        return if (lineIdx in cachedLineSections.indices) cachedLineSections[lineIdx] else SongSection.VERSE
    }

    fun estimatedBpm(lines: List<SyncedLyricLine>): Float {
        ensureSongProfile(lines)
        return cachedBpm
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
            cachedLineSections = emptyArray()
            return
        }

        var wordRateSum = 0f
        var validCount = 0
        val energies = FloatArray(lines.size)
        val normalizedTexts = Array(lines.size) { i ->
            lines[i].text.lowercase().replace(Regex("[^a-z0-9\\s]"), "").trim()
        }
        val freqMap = HashMap<String, Int>()
        for (nt in normalizedTexts) {
            if (nt.length >= 6) freqMap[nt] = (freqMap[nt] ?: 0) + 1
        }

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

        val avgEnergy = energies.average().toFloat()
        val sections = Array(lines.size) { SongSection.VERSE }
        val n = lines.size
        for (i in lines.indices) {
            val frac = if (n > 1) i.toFloat() / (n - 1).toFloat() else 0.5f
            val repeated = (freqMap[normalizedTexts[i]] ?: 0) >= 2
            val highEnergy = energies[i] >= (avgEnergy + 0.08f).coerceAtMost(0.76f)
            sections[i] = when {
                n >= 6 && i >= n - 2 && energies[i] <= avgEnergy -> SongSection.OUTRO
                repeated || highEnergy -> SongSection.CHORUS
                frac in 0.65f..0.82f && energies[i] < avgEnergy -> SongSection.BRIDGE
                i + 1 < n && (energies[i + 1] >= avgEnergy + 0.10f || (freqMap[normalizedTexts[i + 1]] ?: 0) >= 2) -> SongSection.PRE_CHORUS
                else -> SongSection.VERSE
            }
        }
        cachedLineSections = sections

        val avgWps = if (validCount > 0) wordRateSum / validCount else 2.2f
        cachedBpm = (76f + avgWps * 14.0f).coerceIn(76f, 144f)
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }
}
