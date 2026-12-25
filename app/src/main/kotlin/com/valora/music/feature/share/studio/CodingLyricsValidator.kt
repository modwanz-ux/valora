package com.valora.music.feature.share.studio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Audio-to-Lyrics Synchronization Validator & Word-Level Timing Sanitizer for VALORA Typography Coding.
 *
 * Ensures word-by-word accuracy against the master audio timeline:
 * - Removes lines outside [0, songDurationMs] and clamps endMs within audio bounds.
 * - Deduplicates accidental duplicate words with near-identical timestamps (< 80ms).
 * - Resolves overlapping timestamps between consecutive words or lines without shifting
 *   subsequent already-valid timestamps.
 * - Clamps unreasonable word durations (< 70ms or > 4500ms) while preserving exact start anchors.
 * - Uses syllable-weighted proportional timing (never naive equal division) when only line-level
 *   LRC/SRT timestamps are available.
 * - Supports per-word manual offset overrides (`"lineIdx:wordIdx" -> deltaMs`) so correcting one
 *   word never disturbs any other word's timestamp.
 */
internal object CodingLyricsValidator {

    data class ValidatedWord(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val lineIndex: Int,
        val wordIndex: Int,
    )

    data class ValidatedLine(
        val originalLineIndex: Int,
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val words: List<ValidatedWord>,
        val hasNativeWordTimestamps: Boolean,
    )

    data class ValidationReport(
        val totalLines: Int,
        val totalWords: Int,
        val wordSyncedLines: Int,
        val fixedOverlaps: Int,
        val removedDuplicates: Int,
        val clampedOutOfRange: Int,
    )

    data class ValidationResult(
        val lines: List<ValidatedLine>,
        val report: ValidationReport,
        val vocabulary: List<String>,
    )

    private val vowelGroupRegex = Regex("[aeiouyàáâãäåèéêëìíîïòóôõöùúûü]+", RegexOption.IGNORE_CASE)

    fun validate(
        syncedLines: List<SyncedLyricLine>,
        songDurationMs: Long,
        globalOffsetMs: Long = 0L,
        wordOffsetsMs: Map<String, Long> = emptyMap(),
    ): ValidationResult {
        val safeDurMs = songDurationMs.coerceAtLeast(15_000L)
        if (syncedLines.isEmpty()) {
            return ValidationResult(
                lines = emptyList(),
                report = ValidationReport(0, 0, 0, 0, 0, 0),
                vocabulary = emptyList(),
            )
        }

        val sorted = syncedLines.sortedBy { it.startMs }
        val validatedLines = ArrayList<ValidatedLine>(sorted.size)
        val vocabSet = LinkedHashSet<String>()

        var wordSyncedCount = 0
        var fixedOverlaps = 0
        var removedDuplicates = 0
        var clampedOutOfRange = 0

        for (li in sorted.indices) {
            val src = sorted[li]
            val rawText = src.text.trim()
            if (rawText.isEmpty()) continue

            val shiftedStart = src.startMs + globalOffsetMs
            if (shiftedStart >= safeDurMs - 80L) {
                clampedOutOfRange++
                continue
            }
            val startMs = shiftedStart.coerceIn(100L, safeDurMs - 150L)
            val nextLineStart = sorted.getOrNull(li + 1)?.let { (it.startMs + globalOffsetMs).coerceAtLeast(startMs + 220L) }
                ?: safeDurMs
            var endMs = (src.endMs + globalOffsetMs).coerceAtLeast(startMs + 260L)
            if (endMs > safeDurMs) {
                endMs = safeDurMs
                clampedOutOfRange++
            }
            if (endMs > nextLineStart) {
                endMs = max(startMs + 200L, nextLineStart - 20L)
                fixedOverlaps++
            }

            // Build whole words (merging TTML/Apple syllable spans when present)
            val rawWords = ArrayList<ValidatedWord>()
            val hasNative = src.words.isNotEmpty()
            if (hasNative) {
                wordSyncedCount++
                val text = src.text
                val cur = StringBuilder()
                var wStart = -1L
                var wEnd = -1L
                var lastCe = -1

                fun flushWord() {
                    val tok = cur.toString().trim()
                    if (tok.isNotEmpty() && wStart >= 0L) {
                        val wi = rawWords.size
                        val manualDelta = wordOffsetsMs["$li:$wi"] ?: 0L
                        val s = (wStart + globalOffsetMs + manualDelta).coerceIn(startMs, safeDurMs - 70L)
                        val e = (wEnd + globalOffsetMs + manualDelta).coerceIn(s + 70L, min(safeDurMs, s + 4500L))
                        rawWords.add(ValidatedWord(tok, s, e, li, wi))
                    }
                    cur.setLength(0)
                    wStart = -1L
                    wEnd = -1L
                }

                for (w in src.words) {
                    val cs = w.charStart.coerceIn(0, text.length)
                    val ce = w.charEnd.coerceIn(cs, text.length)
                    val seg = text.substring(cs, ce)
                    val gapHasSpace = lastCe >= 0 && cs > lastCe && text.substring(lastCe, cs).any { it.isWhitespace() }
                    if (gapHasSpace || seg.startsWith(" ")) flushWord()
                    val tSeg = seg.trim()
                    if (tSeg.isNotEmpty()) {
                        if (wStart < 0L) wStart = w.startMs
                        wEnd = max(wEnd, w.endMs)
                        cur.append(tSeg)
                    }
                    if (seg.endsWith(" ")) flushWord()
                    lastCe = ce
                }
                flushWord()
            }

            // Fallback: syllable-weighted proportional word timing (far more natural than equal division)
            if (rawWords.isEmpty()) {
                val parts = rawText.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (parts.isNotEmpty()) {
                    val weights = FloatArray(parts.size) { idx ->
                        val w = parts[idx]
                        val syl = vowelGroupRegex.findAll(w).count().coerceAtLeast(1)
                        val punctPause = if (w.endsWith(",") || w.endsWith(";") || w.endsWith(".")) 0.45f else 0f
                        (syl * 0.72f + w.length * 0.14f + punctPause).coerceAtLeast(0.65f)
                    }
                    val totalWeight = weights.sum().coerceAtLeast(1f)
                    val lineDur = (endMs - startMs).coerceAtLeast(250L).toFloat()
                    var cursor = startMs.toFloat()
                    for (wi in parts.indices) {
                        val manualDelta = wordOffsetsMs["$li:$wi"] ?: 0L
                        val dur = (lineDur * (weights[wi] / totalWeight)).coerceIn(85f, 3800f)
                        val s = (cursor.toLong() + manualDelta).coerceIn(startMs, safeDurMs - 70L)
                        val e = (s + dur.toLong()).coerceIn(s + 70L, min(safeDurMs, s + 4200L))
                        rawWords.add(ValidatedWord(parts[wi], s, e, li, wi))
                        cursor += dur
                    }
                }
            }

            // Deduplicate accidental near-identical consecutive duplicates & resolve word overlaps
            val cleanedWords = ArrayList<ValidatedWord>(rawWords.size)
            for (w in rawWords) {
                val prev = cleanedWords.lastOrNull()
                if (prev != null &&
                    prev.text.equals(w.text, ignoreCase = true) &&
                    abs(w.startMs - prev.startMs) < 80L
                ) {
                    removedDuplicates++
                    continue
                }
                if (prev != null && prev.endMs > w.startMs) {
                    // Trim previous word's end instead of pushing the next word's valid startMs!
                    val trimmedPrevEnd = max(prev.startMs + 60L, w.startMs - 10L)
                    cleanedWords[cleanedWords.lastIndex] = prev.copy(endMs = trimmedPrevEnd)
                    fixedOverlaps++
                }
                cleanedWords.add(w)
                val cleanVocab = w.text.lowercase().replace(Regex("[^a-z0-9_]"), "")
                if (cleanVocab.length >= 2) vocabSet.add(cleanVocab)
            }

            if (cleanedWords.isNotEmpty()) {
                validatedLines.add(
                    ValidatedLine(
                        originalLineIndex = li,
                        text = rawText,
                        startMs = min(startMs, cleanedWords.first().startMs),
                        endMs = max(endMs, cleanedWords.last().endMs),
                        words = cleanedWords,
                        hasNativeWordTimestamps = hasNative,
                    )
                )
            }
        }

        val totalWords = validatedLines.sumOf { it.words.size }
        return ValidationResult(
            lines = validatedLines,
            report = ValidationReport(
                totalLines = validatedLines.size,
                totalWords = totalWords,
                wordSyncedLines = wordSyncedCount,
                fixedOverlaps = fixedOverlaps,
                removedDuplicates = removedDuplicates,
                clampedOutOfRange = clampedOutOfRange,
            ),
            vocabulary = vocabSet.toList(),
        )
    }
}
