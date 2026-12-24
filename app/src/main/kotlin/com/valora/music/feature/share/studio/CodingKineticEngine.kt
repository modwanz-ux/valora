package com.valora.music.feature.share.studio

import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Decoupled Kinetic Typography & Critically-Damped Spring Camera Engine (v46 Generative).
 *
 * - Exact Vocal Sync: zero negative timestamp offsets, `0.94f` typing window, `0.95f` LRC line span.
 * - Multi-Language Procedural AST Formatter: transforms lyrics into authentic syntax for any
 *   [CodingGenerativeEngine.CodeLanguage] (Rust, TypeScript, Python, Kotlin, Swift, Go, C++,
 *   Elixir, Zig, GLSL) with per-song structural variation seeded by [seed].
 * - Smooth Critically-Damped Spring Camera: glides smoothly from line N to N+1 with per-song
 *   3D perspective angles and organic breathing from [CodingGenerativeEngine.KineticDna].
 * - Grid-Locked Silk Per-Character Kinetics: crisp monospace alignment (`offsetX = 0f`) with
 *   luminous entrance flare and smooth settle.
 */
internal class CodingKineticEngine {

    data class CodeSegment(
        val text: String,
        val role: Int,
        val wordIndex: Int,
        val startMs: Long,
        val endMs: Long,
        val isError: Boolean = false,
        val isSelectedBox: Boolean = false,
    )

    data class CodeLine(
        val lineIndex: Int,
        val indentSpaces: Int,
        val startMs: Long,
        val endMs: Long,
        val segments: List<CodeSegment>,
    )

    data class CursorSnapshot(
        val worldX: Float,
        val isError: Boolean,
        val jumpTrailDx: Float,
    )

    data class CameraState(
        val targetX: Float,
        val targetY: Float,
        val zoom: Float,
        val pitch3D: Float,
        val yaw3D: Float,
        val roll3D: Float,
    )

    data class GlyphMotion(
        val alpha: Float,
        val offsetX: Float,
        val offsetY: Float,
        val scale: Float,
        val flareMix: Float,
        val isCurrentWord: Boolean,
    )

    private var cachedLinesHash: Int = 0
    private var cachedCodeLines: List<CodeLine> = emptyList()

    // Reusable 8-segment critically-damped spring solver arrays (zero per-frame allocations)
    private val segT = LongArray(MAX_SPRING_SEGS)
    private val segFromY = FloatArray(MAX_SPRING_SEGS)
    private val segVelY = FloatArray(MAX_SPRING_SEGS)
    private val segToY = FloatArray(MAX_SPRING_SEGS)

    fun ensureCodeLines(
        lines: List<SyncedLyricLine>,
        slug: String,
        language: CodingGenerativeEngine.CodeLanguage = CodingGenerativeEngine.CodeLanguage.RUST,
        seed: Long = 0L,
    ): List<CodeLine> {
        var h = 17 * 31 + slug.hashCode()
        h = 31 * h + language.ordinal
        h = 31 * h + (seed xor (seed ushr 32)).toInt()
        for (l in lines) {
            h = 31 * h + l.text.hashCode()
            h = 31 * h + l.startMs.toInt()
            h = 31 * h + l.endMs.toInt()
        }
        if (h == cachedLinesHash && cachedCodeLines.isNotEmpty()) return cachedCodeLines

        val built = if (lines.isEmpty()) {
            listOf(
                CodeLine(
                    lineIndex = 0,
                    indentSpaces = 2,
                    startMs = 0L,
                    endMs = 60_000L,
                    segments = listOf(
                        CodeSegment(slug, ROLE_ORANGE, 0, 0L, 600L),
                        CodeSegment(language.operatorSep, ROLE_CYAN, 0, 600L, 680L),
                        CodeSegment("play", ROLE_PURPLE, 1, 680L, 1200L),
                        CodeSegment("(", ROLE_GOLD, 1, 1200L, 1260L),
                        CodeSegment("\"VALORA\"", ROLE_CYAN, 2, 1260L, 1900L),
                        CodeSegment(")${language.stmtEnd}", ROLE_GOLD, 2, 1900L, 2100L),
                    ),
                ),
            )
        } else {
            val patternOffset = ((seed ushr 8) and 0x7L).toInt()
            lines.mapIndexed { idx, line ->
                formatLyricLineForLanguage(idx, line, language, patternOffset)
            }
        }
        cachedLinesHash = h
        cachedCodeLines = built
        return built
    }

    fun findActiveLineIndex(codeLines: List<CodeLine>, songPosMs: Long): Int {
        if (codeLines.isEmpty()) return -1
        var best = -1
        for (i in codeLines.indices) {
            if (codeLines[i].startMs <= songPosMs) {
                best = i
            } else {
                break
            }
        }
        return best
    }

    /**
     * Computes the continuous sub-pixel X position of the live typing cursor.
     * Locked tightly to each word's exact timestamp window so typing never races ahead of vocals.
     */
    fun computeContinuousCursor(
        line: CodeLine,
        songPosMs: Long,
        indentUnitPx: Float,
        typingBoost: Float,
        textPaint: TextPaint,
    ): CursorSnapshot {
        var x = line.indentSpaces * indentUnitPx
        var isErr = false
        for (seg in line.segments) {
            if (songPosMs < seg.startMs) break
            val segDur = (seg.endMs - seg.startMs).coerceAtLeast(55L).toFloat()
            val elapsed = (songPosMs - seg.startMs).coerceAtLeast(0L).toFloat()
            val typeWindow = (segDur * (0.94f / typingBoost)).coerceIn(32f, segDur)
            val progress = easeTypingCurve((elapsed / typeWindow).coerceIn(0f, 1f))
            val exactChars = seg.text.length * progress
            val fullCount = exactChars.toInt().coerceIn(0, seg.text.length)
            val fracChar = (exactChars - fullCount).coerceIn(0f, 1f)

            if (fullCount > 0) {
                x += textPaint.measureText(seg.text, 0, fullCount)
            }
            if (fullCount < seg.text.length && fracChar > 0.001f) {
                val nextW = textPaint.measureText(seg.text, fullCount, fullCount + 1)
                x += nextW * fracChar
            }
            isErr = seg.isError
        }

        val sinceLineStart = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
        val jumpTrailDx = if (sinceLineStart < 280f) {
            (1f - easeCubicOut(sinceLineStart / 280f)) * textPaint.textSize * 2.2f
        } else {
            0f
        }
        return CursorSnapshot(worldX = x, isError = isErr, jumpTrailDx = jumpTrailDx)
    }

    /**
     * Smooth, critically-damped analytical spring camera solver across line transitions.
     * Adapts perspective angles, zoom bias, and smoothness to each song's [dna].
     */
    fun solveCamera(
        codeLines: List<CodeLine>,
        activeIdx: Int,
        songPosMs: Long,
        cursor: CursorSnapshot,
        lineStepY: Float,
        indentUnitPx: Float,
        baseFontPx: Float,
        wf: Float,
        hf: Float,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        textPaint: TextPaint,
        dna: CodingGenerativeEngine.KineticDna? = null,
    ): CameraState {
        val dnaSmooth = dna?.smoothness ?: 0.78f
        val smoothness = (coding.motionSmoothness * 0.65f + dnaSmooth * 0.35f).coerceIn(0.25f, 1.0f)
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)
        val animSpeed = coding.animSpeed.coerceIn(0.45f, 2.0f)
        val tSec = (songPosMs / 1000f) * animSpeed

        val omegaY = lerp(9.5f, 4.6f, smoothness)

        val smoothY: Float
        val smoothAnchorX: Float

        if (activeIdx in codeLines.indices) {
            val firstIdx = (activeIdx - (MAX_SPRING_SEGS - 1)).coerceAtLeast(0)
            segT[0] = codeLines[firstIdx].startMs
            segFromY[0] = firstIdx * lineStepY
            segVelY[0] = 0f
            segToY[0] = firstIdx * lineStepY
            var count = 1

            for (i in (firstIdx + 1)..activeIdx) {
                val prev = count - 1
                val tMs = codeLines[i].startMs.coerceAtLeast(segT[prev])
                val dt = ((tMs - segT[prev]).coerceAtLeast(0L)) / 1000f

                val c1Y = segFromY[prev] - segToY[prev]
                val c2Y = segVelY[prev] + omegaY * c1Y
                val decY = exp(-omegaY * dt)
                val curY = segToY[prev] + (c1Y + c2Y * dt) * decY
                val velY = (c2Y - omegaY * (c1Y + c2Y * dt)) * decY

                if (count < MAX_SPRING_SEGS) {
                    segT[count] = tMs
                    segFromY[count] = curY
                    segVelY[count] = velY
                    segToY[count] = i * lineStepY
                    count++
                }
            }

            val last = count - 1
            val dtNow = ((songPosMs - segT[last]).coerceAtLeast(0L)) / 1000f
            val c1Y = segFromY[last] - segToY[last]
            val c2Y = segVelY[last] + omegaY * c1Y
            smoothY = segToY[last] + (c1Y + c2Y * dtNow) * exp(-omegaY * dtNow)

            val activeLine = codeLines[activeIdx]
            val lineStartX = activeLine.indentSpaces * indentUnitPx
            val lookBackPx = baseFontPx * 4.2f
            val targetFollowX = (cursor.worldX - lookBackPx).coerceAtLeast(lineStartX - baseFontPx * 1.1f)

            val returnBlendDur = lerp(0.28f, 0.56f, smoothness)
            val prevStartX = if (activeIdx > 0) {
                val prevLine = codeLines[activeIdx - 1]
                (estimateLineEndX(prevLine, indentUnitPx, textPaint) - lookBackPx)
                    .coerceAtLeast(prevLine.indentSpaces * indentUnitPx - baseFontPx * 1.1f)
            } else {
                lineStartX - baseFontPx * 1.1f
            }
            val blendT = easeCubicInOut((dtNow / returnBlendDur).coerceIn(0f, 1f))
            smoothAnchorX = lerp(prevStartX, targetFollowX, blendT)
        } else {
            smoothY = 0f
            smoothAnchorX = indentUnitPx * 2f - baseFontPx * 0.8f
        }

        val isPortrait = hf > wf * 1.1f
        val isSquare = abs(wf - hf) < min(wf, hf) * 0.15f
        val dnaZoom = dna?.zoomBias ?: 1.0f
        val baseZoom = when {
            isPortrait -> 1.08f
            isSquare -> 1.04f
            else -> 1.02f
        } * coding.panelScale.coerceIn(0.75f, 1.25f) * dnaZoom

        val pullback = rhythm.transitionFactor * (0.14f * intensity.coerceAtMost(1.2f))
        val beatZoomBoost = rhythm.beatPulse * 0.022f * (0.35f + 0.65f * intensity)
        val organicBreath = (0.018f * sin(tSec * 0.85f) + 0.008f * cos(tSec * 1.37f)) * intensity
        val camZoom = (baseZoom * (1f - pullback + beatZoomBoost + organicBreath)).coerceIn(0.74f, 1.85f)

        val motionScale = intensity.coerceIn(0f, 1.35f)
        val basePitch = dna?.pitch3D ?: 8.5f
        val baseYaw = dna?.yaw3D ?: -5.5f
        val baseRoll = dna?.roll3D ?: -3.2f

        val pitch3D = (basePitch + 1.8f * sin(tSec * 0.42f) - rhythm.transitionFactor * 2.0f) * (0.45f + 0.55f * motionScale)
        val yaw3D = (baseYaw + 2.2f * cos(tSec * 0.34f) + rhythm.grooveWave * 0.9f) * (0.45f + 0.55f * motionScale)
        val roll3D = coding.cameraRotationDeg +
            ((baseRoll + 1.1f * sin(tSec * 0.48f) + 0.45f * cos(tSec * 0.92f)) * (0.45f + 0.55f * motionScale))

        val relaxedX = lerp(smoothAnchorX, smoothAnchorX * 0.72f + baseFontPx * 1.2f, rhythm.transitionFactor * 0.42f)

        return CameraState(
            targetX = relaxedX,
            targetY = smoothY + rhythm.transitionFactor * lineStepY * 0.14f,
            zoom = camZoom,
            pitch3D = pitch3D.coerceIn(-16f, 16f),
            yaw3D = yaw3D.coerceIn(-16f, 16f),
            roll3D = roll3D.coerceIn(-20f, 20f),
        )
    }

    /**
     * Grid-locked silk per-character kinetic motion modulated by the song's generative [dna].
     */
    fun evaluateGlyphMotion(
        seg: CodeSegment,
        charIndex: Int,
        totalChars: Int,
        isCurrentSeg: Boolean,
        songPosMs: Long,
        baseFontPx: Float,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        liveTyping: Boolean,
        dna: CodingGenerativeEngine.KineticDna? = null,
    ): GlyphMotion {
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.45f, 2.0f)
        val floatAmp = dna?.lineFloatAmp ?: 0.008f

        val lineFloatY = sin(tSec * 1.15f + seg.wordIndex * 0.35f) * baseFontPx * floatAmp * intensity

        if (!liveTyping) {
            return GlyphMotion(
                alpha = 1f,
                offsetX = 0f,
                offsetY = lineFloatY * 0.45f,
                scale = 1f,
                flareMix = 0f,
                isCurrentWord = false,
            )
        }

        val segDur = (seg.endMs - seg.startMs).coerceAtLeast(55L).toFloat()
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val typeWindow = (segDur * (0.94f / typingBoost)).coerceIn(32f, segDur)
        val charStartMs = seg.startMs + (typeWindow * (charIndex.toFloat() / totalChars.coerceAtLeast(1).toFloat())).toLong()

        if (songPosMs < charStartMs) {
            return GlyphMotion(0f, 0f, 0f, 1f, 0f, false)
        }

        val enterDur = (dna?.entranceMs ?: 190).coerceIn(100, 340).toFloat()
        val elapsed = (songPosMs - charStartMs).coerceAtLeast(0L).toFloat()
        val rawT = (elapsed / enterDur).coerceIn(0f, 1f)
        val easeOut = easeCubicOut(rawT)

        val alpha = easeCubicOut((elapsed / min(enterDur * 0.72f, 115f)).coerceIn(0f, 1f))
        val settleFactor = dna?.verticalSettleFactor ?: 0.028f
        val enterOffsetY = (1f - easeOut) * baseFontPx * settleFactor * intensity

        val bloomScale = 1f + sin(rawT * Math.PI.toFloat()) * 0.036f * intensity
        val beatScale = if (isCurrentSeg) rhythm.beatPulse * 0.022f * (0.4f + 0.6f * intensity) else 0f
        val climaxBoost = if (isCurrentSeg && rhythm.isClimax) 0.015f * intensity else 0f
        val scale = bloomScale + beatScale + climaxBoost

        val baseFlare = dna?.flareStrength ?: 0.62f
        val flareMix = ((1f - easeOut) * baseFlare + (if (isCurrentSeg) rhythm.beatPulse * 0.14f else 0f)).coerceIn(0f, 0.80f)

        return GlyphMotion(
            alpha = alpha,
            offsetX = 0f,
            offsetY = enterOffsetY + lineFloatY,
            scale = scale,
            flareMix = flareMix,
            isCurrentWord = isCurrentSeg,
        )
    }

    /**
     * Smooth depth-faded exit alpha for past lines using the song's generative `exitDurationMs`.
     */
    fun computePastLineAlpha(
        row: Int,
        activeIdx: Int,
        activeLineStartMs: Long,
        songPosMs: Long,
        exitDurationMs: Int,
    ): Float {
        if (row >= activeIdx) return 1.0f
        val dist = activeIdx - row
        val transT = easeCubicInOut(
            ((songPosMs - activeLineStartMs).coerceAtLeast(0L).toFloat() / exitDurationMs.coerceIn(180, 620).toFloat())
                .coerceIn(0f, 1f),
        )
        val targetAlpha = when (dist) {
            1 -> 0.66f
            2 -> 0.40f
            3 -> 0.22f
            4 -> 0.12f
            else -> 0.05f
        }
        val prevAlpha = when (dist - 1) {
            0 -> 1.0f
            1 -> 0.66f
            2 -> 0.40f
            3 -> 0.22f
            else -> 0.12f
        }
        return lerp(prevAlpha, targetAlpha, transT)
    }

    private fun estimateLineEndX(line: CodeLine, indentUnitPx: Float, textPaint: TextPaint): Float {
        var x = line.indentSpaces * indentUnitPx
        for (seg in line.segments) {
            x += textPaint.measureText(seg.text)
        }
        return x
    }

    // =========================================================================
    // MULTI-LANGUAGE PROCEDURAL AST FORMATTER (STRICT ZERO-SHIFT TIMESTAMPS)
    // =========================================================================
    private fun formatLyricLineForLanguage(
        index: Int,
        line: SyncedLyricLine,
        language: CodingGenerativeEngine.CodeLanguage,
        patternOffset: Int,
    ): CodeLine {
        val rawWords = extractTimedWords(line)
        if (rawWords.isEmpty()) {
            return CodeLine(index, 2, line.startMs, line.endMs, emptyList())
        }

        val segs = ArrayList<CodeSegment>(rawWords.size * 2 + 4)
        val pattern = (index + patternOffset) % 5
        val indent = when {
            pattern == 3 -> 4
            pattern == 4 && index % 2 == 1 -> 4
            else -> 2
        }

        val useCamel = language == CodingGenerativeEngine.CodeLanguage.TYPESCRIPT ||
            language == CodingGenerativeEngine.CodeLanguage.KOTLIN ||
            language == CodingGenerativeEngine.CodeLanguage.SWIFT ||
            language == CodingGenerativeEngine.CodeLanguage.GO ||
            language == CodingGenerativeEngine.CodeLanguage.GLSL

        fun cleanIdent(s: String): String = s.lowercase().replace(Regex("[^a-z0-9']+"), "").replace("'", "")
            .ifBlank { "val" }

        fun pascalIdent(s: String): String = cleanIdent(s).replaceFirstChar { it.uppercaseChar() }

        fun joinWord(s: String, isFirst: Boolean): String = when {
            isFirst -> cleanIdent(s)
            useCamel -> pascalIdent(s)
            else -> "_" + cleanIdent(s)
        }

        val op = language.operatorSep
        val end = language.stmtEnd
        val endCall = "()$end"
        val closeCall = ")$end"
        val closeStrCall = "\")$end"
        val chainDot = if (language == CodingGenerativeEngine.CodeLanguage.ELIXIR) " |> " else "."

        when {
            rawWords.size == 1 -> {
                val w0 = rawWords[0]
                val err = isErrorWord(w0.text)
                segs.add(CodeSegment(cleanIdent(w0.text), if (err) ROLE_RED else ROLE_CYAN, 0, w0.startMs, w0.endMs, isError = err))
                segs.add(CodeSegment(endCall, ROLE_GOLD, 0, w0.endMs, w0.endMs + 40L))
            }

            rawWords.size == 2 -> {
                val (w0, w1) = rawWords
                val err1 = isErrorWord(w1.text)
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(op, ROLE_PURPLE, 0, w0.endMs, w1.startMs.coerceAtLeast(w0.endMs + 25L)))
                segs.add(
                    CodeSegment(
                        cleanIdent(w1.text),
                        if (err1) ROLE_RED else ROLE_GOLD,
                        1,
                        w1.startMs,
                        w1.endMs,
                        isError = err1,
                        isSelectedBox = index % 5 == 3 && !err1,
                    ),
                )
                segs.add(CodeSegment(endCall, ROLE_GOLD, 1, w1.endMs, w1.endMs + 40L))
            }

            pattern == 0 -> {
                val w0 = rawWords[0]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(chainDot, ROLE_PURPLE, 0, w0.endMs, rawWords[1].startMs.coerceAtLeast(w0.endMs + 25L)))
                val splitMid = (rawWords.size / 2).coerceIn(1, rawWords.size - 1)
                for (i in 1 until splitMid) {
                    val wi = rawWords[i]
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(joinWord(wi.text, i == 1), if (err) ROLE_RED else ROLE_PURPLE, i, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment("(", ROLE_GOLD, splitMid, rawWords[splitMid].startMs, rawWords[splitMid].startMs + 25L))
                for (i in splitMid until rawWords.size) {
                    val wi = rawWords[i]
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(joinWord(wi.text, i == splitMid), if (err) ROLE_RED else ROLE_TEAL, i, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment(closeCall, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
            }

            pattern == 1 -> {
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_PURPLE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_GOLD, 1, w1.startMs, w1.startMs + 25L))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_ORANGE, 1, w1.startMs, w1.endMs))
                segs.add(CodeSegment(")$chainDot", ROLE_GOLD, 1, w1.endMs, rawWords[2].startMs.coerceAtLeast(w1.endMs + 25L)))
                val hasArg = rawWords.size >= 4
                val methodEnd = if (hasArg) rawWords.size - 1 else rawWords.size
                for (i in 2 until methodEnd) {
                    val wi = rawWords[i]
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(joinWord(wi.text, i == 2), if (err) ROLE_RED else ROLE_CYAN, i, wi.startMs, wi.endMs, isError = err))
                }
                if (hasArg) {
                    val last = rawWords.last()
                    val errLast = isErrorWord(last.text)
                    segs.add(CodeSegment("(", ROLE_PURPLE, rawWords.lastIndex, last.startMs, last.startMs + 25L))
                    segs.add(CodeSegment(cleanIdent(last.text), if (errLast) ROLE_RED else ROLE_CYAN, rawWords.lastIndex, last.startMs, last.endMs, isError = errLast))
                    segs.add(CodeSegment(closeCall, ROLE_PURPLE, rawWords.lastIndex, last.endMs, last.endMs + 40L))
                } else {
                    segs.add(CodeSegment(endCall, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
                }
            }

            pattern == 2 -> {
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(pascalIdent(w0.text), ROLE_TEAL, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(op, ROLE_GOLD, 0, w0.endMs, w1.startMs.coerceAtLeast(w0.endMs + 25L)))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_CYAN, 1, w1.startMs, w1.endMs))
                if (rawWords.size >= 3) {
                    val w2 = rawWords[2]
                    segs.add(CodeSegment(chainDot, ROLE_PURPLE, 2, w1.endMs, w2.startMs.coerceAtLeast(w1.endMs + 25L)))
                    segs.add(CodeSegment(cleanIdent(w2.text), ROLE_PURPLE, 2, w2.startMs, w2.endMs))
                }
                if (rawWords.size >= 4) {
                    segs.add(CodeSegment("(", ROLE_GOLD, 3, rawWords[3].startMs, rawWords[3].startMs + 25L))
                    for (i in 3 until rawWords.size) {
                        val wi = rawWords[i]
                        val err = isErrorWord(wi.text)
                        segs.add(CodeSegment(pascalIdent(wi.text), if (err) ROLE_RED else ROLE_GOLD, i, wi.startMs, wi.endMs, isError = err))
                    }
                    segs.add(CodeSegment(closeCall, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
                } else if (end.isNotEmpty()) {
                    segs.add(CodeSegment(end, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
                }
            }

            pattern == 3 -> {
                val w0 = rawWords[0]
                segs.add(CodeSegment(chainDot, ROLE_GOLD, 0, w0.startMs, w0.startMs + 25L))
                for (i in 0 until rawWords.size - 1) {
                    val wi = rawWords[i]
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(joinWord(wi.text, i == 0), if (err) ROLE_RED else ROLE_CYAN, i, wi.startMs, wi.endMs, isError = err))
                }
                val last = rawWords.last()
                segs.add(CodeSegment("(\"", ROLE_GOLD, rawWords.lastIndex, last.startMs, last.startMs + 25L))
                segs.add(
                    CodeSegment(
                        pascalIdent(last.text),
                        ROLE_TEAL,
                        rawWords.lastIndex,
                        last.startMs,
                        last.endMs,
                        isSelectedBox = index % 3 == 0,
                    ),
                )
                segs.add(CodeSegment(closeStrCall, ROLE_GOLD, rawWords.lastIndex, last.endMs, last.endMs + 40L))
            }

            else -> {
                // Variable binding / assignment style unique per language (`const x = ...`, `let x = ...`, `val x = ...`)
                val bindKw = when (language) {
                    CodingGenerativeEngine.CodeLanguage.RUST, CodingGenerativeEngine.CodeLanguage.SWIFT -> "let "
                    CodingGenerativeEngine.CodeLanguage.TYPESCRIPT, CodingGenerativeEngine.CodeLanguage.ZIG -> "const "
                    CodingGenerativeEngine.CodeLanguage.KOTLIN -> "val "
                    CodingGenerativeEngine.CodeLanguage.CPP -> "auto "
                    CodingGenerativeEngine.CodeLanguage.GLSL -> "vec3 "
                    else -> ""
                }
                val assignOp = if (language == CodingGenerativeEngine.CodeLanguage.GO) " := " else " = "
                val w0 = rawWords[0]
                if (bindKw.isNotEmpty()) {
                    segs.add(CodeSegment(bindKw, ROLE_PURPLE, 0, w0.startMs, w0.startMs + 28L))
                }
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(assignOp, ROLE_GOLD, 0, w0.endMs, rawWords[1].startMs.coerceAtLeast(w0.endMs + 25L)))
                val w1 = rawWords[1]
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_CYAN, 1, w1.startMs, w1.endMs))
                if (rawWords.size >= 3) {
                    segs.add(CodeSegment("(", ROLE_GOLD, 2, rawWords[2].startMs, rawWords[2].startMs + 25L))
                    for (i in 2 until rawWords.size) {
                        val wi = rawWords[i]
                        val err = isErrorWord(wi.text)
                        segs.add(CodeSegment(joinWord(wi.text, i == 2), if (err) ROLE_RED else ROLE_TEAL, i, wi.startMs, wi.endMs, isError = err))
                    }
                    segs.add(CodeSegment(closeCall, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
                } else if (end.isNotEmpty()) {
                    segs.add(CodeSegment(end, ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 40L))
                }
            }
        }

        return CodeLine(
            lineIndex = index,
            indentSpaces = indent,
            startMs = line.startMs,
            endMs = line.endMs.coerceAtLeast(line.startMs + 250L),
            segments = segs,
        )
    }

    private data class TimedWord(val text: String, val startMs: Long, val endMs: Long)

    private fun extractTimedWords(line: SyncedLyricLine): List<TimedWord> {
        if (line.words.isNotEmpty()) {
            val list = ArrayList<TimedWord>(line.words.size)
            for (w in line.words) {
                val s = w.charStart.coerceIn(0, line.text.length)
                val e = w.charEnd.coerceIn(s, line.text.length)
                val tok = line.text.substring(s, e).trim()
                if (tok.isNotEmpty()) {
                    list.add(TimedWord(tok, w.startMs, w.endMs.coerceAtLeast(w.startMs + 80L)))
                }
            }
            if (list.isNotEmpty()) return list
        }
        val parts = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val dur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
        val span = dur * 0.95f
        val weights = FloatArray(parts.size) { parts[it].length.toFloat().coerceAtLeast(1f) + 1.0f }
        var sum = 0f
        for (w in weights) sum += w
        var acc = 0f
        return List(parts.size) { i ->
            val ws = line.startMs + (span * (acc / sum)).toLong()
            acc += weights[i]
            val we = (line.startMs + (span * (acc / sum)).toLong()).coerceAtLeast(ws + 80L)
            TimedWord(parts[i], ws, we)
        }
    }

    private fun isErrorWord(word: String): Boolean {
        val c = word.lowercase().trim { !it.isLetterOrDigit() }
        return c in ERROR_WORDS
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }

    private fun easeCubicInOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) {
            4f * x * x * x
        } else {
            val inv = -2f * x + 2f
            1f - (inv * inv * inv) / 2f
        }
    }

    private fun easeTypingCurve(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val smoothstep = x * x * (3f - 2f * x)
        val softOut = 1f - (1f - x) * (1f - x)
        return smoothstep * 0.58f + softOut * 0.42f
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        private const val MAX_SPRING_SEGS = 8

        const val ROLE_ORANGE = 1
        const val ROLE_PURPLE = 2
        const val ROLE_TEAL = 3
        const val ROLE_CYAN = 4
        const val ROLE_GOLD = 5
        const val ROLE_RED = 6

        private val ERROR_WORDS = setOf(
            "killing", "kill", "pain", "torture", "passed", "red", "rosered", "blood", "cry",
            "hurt", "broken", "die", "dead", "burn", "flames", "insane", "wrong", "hate",
            "luka", "sakit", "hancur", "hilang", "pergi", "tangis", "mati", "benci",
        )
    }
}
