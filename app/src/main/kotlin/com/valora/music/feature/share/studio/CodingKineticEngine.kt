package com.valora.music.feature.share.studio

import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Decoupled Kinetic Typography & Critically-Damped Spring Camera Engine for Typography Coding.
 *
 * Solves mechanical/stiff text animation at the root:
 * 1. Analytical Critically-Damped Spring Camera (`camX`, `camY`, `camZoom`, `pitch3D`, `yaw3D`,
 *    `roll3D`): smoothly tracks the continuous sub-pixel typing cursor with physical momentum,
 *    never snapping abruptly between lines.
 * 2. Continuous Sub-Pixel Cursor Tracking: cursor glides smoothly across glyph widths rather than
 *    stepping discretely one character at a time.
 * 3. Per-Character & Per-Word Kinetic Physics: every glyph enters with smooth opacity ramp,
 *    organic directional micro-settle, subtle kinetic scale pop, luminous white-hot flare cooling
 *    into OLED syntax color, and continuous subtle micro-drift so lyrics stay alive on screen.
 * 4. Rust Code AST Formatter: deterministically formats any song's synced lyrics into authentic
 *    Rust method-chain syntax while preserving exact word order and vocal timestamps.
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

    // Reusable 8-segment spring solver arrays (zero per-frame allocations)
    private val segT = LongArray(MAX_SPRING_SEGS)
    private val segFromY = FloatArray(MAX_SPRING_SEGS)
    private val segVelY = FloatArray(MAX_SPRING_SEGS)
    private val segToY = FloatArray(MAX_SPRING_SEGS)
    private val segFromX = FloatArray(MAX_SPRING_SEGS)
    private val segVelX = FloatArray(MAX_SPRING_SEGS)
    private val segToX = FloatArray(MAX_SPRING_SEGS)

    fun ensureCodeLines(lines: List<SyncedLyricLine>, slug: String): List<CodeLine> {
        var h = 17 * 31 + slug.hashCode()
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
                        CodeSegment(".", ROLE_CYAN, 0, 600L, 680L),
                        CodeSegment("play", ROLE_PURPLE, 1, 680L, 1200L),
                        CodeSegment("(", ROLE_GOLD, 1, 1200L, 1260L),
                        CodeSegment("\"VALORA\"", ROLE_CYAN, 2, 1260L, 1900L),
                        CodeSegment(");", ROLE_GOLD, 2, 1900L, 2100L),
                    ),
                ),
            )
        } else {
            lines.mapIndexed { idx, line -> formatLyricLineAsRust(idx, line) }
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
     * Instead of jumping character-by-character, the cursor glides smoothly across each glyph's width.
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
            val segDur = (seg.endMs - seg.startMs).coerceAtLeast(65L).toFloat()
            val elapsed = (songPosMs - seg.startMs).coerceAtLeast(0L).toFloat()
            val typeWindow = (segDur * (0.76f / typingBoost)).coerceIn(36f, segDur)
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
        val jumpTrailDx = if (sinceLineStart < 240f) {
            (1f - easeCubicOut(sinceLineStart / 240f)) * textPaint.textSize * 2.1f
        } else {
            0f
        }
        return CursorSnapshot(worldX = x, isError = isErr, jumpTrailDx = jumpTrailDx)
    }

    /**
     * Analytical critically-damped spring camera solver across line transitions.
     * Guarantees buttery-smooth momentum when panning between lines, zooming out on transitions,
     * and tilting in 3D perspective — with zero frame-to-frame mutable state.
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
    ): CameraState {
        val smoothness = coding.motionSmoothness.coerceIn(0.25f, 1.0f)
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)
        val animSpeed = coding.animSpeed.coerceIn(0.45f, 2.0f)
        val tSec = (songPosMs / 1000f) * animSpeed

        // Critically-damped angular frequency omega: higher smoothness = more graceful inertia
        val omegaY = lerp(12.5f, 5.8f, smoothness)
        val omegaX = lerp(11.0f, 5.2f, smoothness)

        val smoothY: Float
        val smoothAnchorX: Float

        if (activeIdx in codeLines.indices) {
            val firstIdx = (activeIdx - (MAX_SPRING_SEGS - 1)).coerceAtLeast(0)
            var count = 0
            segT[0] = codeLines[firstIdx].startMs
            segFromY[0] = firstIdx * lineStepY
            segVelY[0] = 0f
            segToY[0] = firstIdx * lineStepY

            val firstStartX = codeLines[firstIdx].indentSpaces * indentUnitPx
            segFromX[0] = firstStartX
            segVelX[0] = 0f
            segToX[0] = firstStartX
            count = 1

            for (i in (firstIdx + 1)..activeIdx) {
                val prev = count - 1
                val tMs = codeLines[i].startMs.coerceAtLeast(segT[prev])
                val dt = ((tMs - segT[prev]).coerceAtLeast(0L)) / 1000f

                // Evaluate Y spring at transition timestamp
                val c1Y = segFromY[prev] - segToY[prev]
                val c2Y = segVelY[prev] + omegaY * c1Y
                val decY = exp(-omegaY * dt)
                val curY = segToY[prev] + (c1Y + c2Y * dt) * decY
                val velY = (c2Y - omegaY * (c1Y + c2Y * dt)) * decY

                // Evaluate X spring from end of previous line back to start of new line
                val prevLineEndX = estimateLineEndX(codeLines[i - 1], indentUnitPx, textPaint)
                val curX = prevLineEndX
                val velX = 0f

                if (count < MAX_SPRING_SEGS) {
                    segT[count] = tMs
                    segFromY[count] = curY
                    segVelY[count] = velY
                    segToY[count] = i * lineStepY

                    segFromX[count] = curX
                    segVelX[count] = velX
                    segToX[count] = codeLines[i].indentSpaces * indentUnitPx
                    count++
                }
            }

            val last = count - 1
            val dtNow = ((songPosMs - segT[last]).coerceAtLeast(0L)) / 1000f
            val c1Y = segFromY[last] - segToY[last]
            val c2Y = segVelY[last] + omegaY * c1Y
            smoothY = segToY[last] + (c1Y + c2Y * dtNow) * exp(-omegaY * dtNow)

            // Blend spring return-to-left with continuous live cursor X so camera pans seamlessly!
            val c1X = segFromX[last] - segToX[last]
            val c2X = segVelX[last] + omegaX * c1X
            val returnX = segToX[last] + (c1X + c2X * dtNow) * exp(-omegaX * dtNow)
            val cursorFollowWeight = easeCubicOut((dtNow / lerp(0.18f, 0.42f, smoothness)).coerceIn(0f, 1f))
            val liveLeadX = cursor.worldX - baseFontPx * 0.45f
            smoothAnchorX = lerp(returnX, liveLeadX, cursorFollowWeight)
        } else {
            smoothY = 0f
            smoothAnchorX = indentUnitPx * 2f
        }

        // Aspect-aware cinematic zoom + smooth transition breath + subtle beat punch
        val isPortrait = hf > wf * 1.1f
        val isSquare = abs(wf - hf) < min(wf, hf) * 0.15f
        val baseZoom = when {
            isPortrait -> 1.46f
            isSquare -> 1.26f
            else -> 1.16f
        } * coding.panelScale.coerceIn(0.75f, 1.25f)

        val pullback = rhythm.transitionFactor * (0.30f * intensity.coerceAtMost(1.25f))
        val beatZoomBoost = rhythm.beatPulse * 0.042f * (0.4f + 0.6f * intensity)
        val organicBreath = (0.022f * sin(tSec * 1.12f) + 0.011f * cos(tSec * 1.87f)) * intensity
        val camZoom = (baseZoom * (1f - pullback + beatZoomBoost + organicBreath)).coerceIn(0.66f, 2.35f)

        // Subtle 3D perspective angles (Camera.rotateX / rotateY / rotateZ) matching 1000920167.mp4
        val motionScale = intensity.coerceIn(0f, 1.4f)
        val pitch3D = (7.5f + 2.8f * sin(tSec * 0.55f) - rhythm.transitionFactor * 3.2f) * (0.35f + 0.65f * motionScale)
        val yaw3D = (-6.5f + 3.4f * cos(tSec * 0.43f) + rhythm.grooveWave * 1.4f) * (0.35f + 0.65f * motionScale)
        val roll3D = coding.cameraRotationDeg +
            ((-2.4f + 1.6f * sin(tSec * 0.67f) + 0.7f * cos(tSec * 1.21f)) * (0.35f + 0.65f * motionScale))

        // Relax camera X slightly toward center when zoomed out on transitions
        val relaxedX = lerp(smoothAnchorX, smoothAnchorX * 0.62f + baseFontPx * 2.2f, rhythm.transitionFactor * 0.55f)

        return CameraState(
            targetX = relaxedX,
            targetY = smoothY + rhythm.transitionFactor * lineStepY * 0.18f,
            zoom = camZoom,
            pitch3D = pitch3D.coerceIn(-18f, 18f),
            yaw3D = yaw3D.coerceIn(-18f, 18f),
            roll3D = roll3D.coerceIn(-22f, 22f),
        )
    }

    /**
     * Computes organic per-character kinetic entrance, active-word emphasis, luminous flare,
     * and subtle continuous micro-motion so lyrics feel alive rather than rigidly frozen.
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
    ): GlyphMotion {
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.45f, 2.0f)

        // Subtle continuous non-repeating organic micro-drift so rendered words never look dead
        val phaseSeed = seg.wordIndex * 1.73f + charIndex * 0.41f
        val microFloatY = (sin(tSec * 1.85f + phaseSeed) * 0.014f + cos(tSec * 1.13f + phaseSeed * 1.3f) * 0.008f) *
            baseFontPx * intensity * (0.45f + 0.55f * rhythm.phraseEnergy)

        if (!liveTyping) {
            return GlyphMotion(
                alpha = 1f,
                offsetX = 0f,
                offsetY = microFloatY * 0.45f,
                scale = 1f,
                flareMix = 0f,
                isCurrentWord = false,
            )
        }

        val segDur = (seg.endMs - seg.startMs).coerceAtLeast(65L).toFloat()
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val typeWindow = (segDur * (0.76f / typingBoost)).coerceIn(36f, segDur)
        val charStartMs = seg.startMs + (typeWindow * (charIndex.toFloat() / totalChars.coerceAtLeast(1).toFloat())).toLong()

        if (songPosMs < charStartMs) {
            return GlyphMotion(0f, 0f, 0f, 0.85f, 0f, false)
        }

        val enterDur = coding.entranceDurationMs.coerceIn(60, 320).toFloat()
        val elapsed = (songPosMs - charStartMs).coerceAtLeast(0L).toFloat()
        val rawT = (elapsed / enterDur).coerceIn(0f, 1f)
        val easeOut = easeCubicOut(rawT)

        // Smooth alpha entrance (zero harsh pop)
        val alpha = easeCubicOut((elapsed / min(enterDur * 0.65f, 95f)).coerceIn(0f, 1f))

        // Subtle varied directional micro-settle per word (gentle rise + tiny horizontal settle)
        val dirSign = if (seg.wordIndex % 2 == 0) 1f else -0.65f
        val enterOffsetY = (1f - easeOut) * baseFontPx * 0.14f * intensity
        val enterOffsetX = (1f - easeOut) * baseFontPx * 0.055f * dirSign * intensity

        // Natural kinetic scale with subtle overshoot-like spring bloom + beat pulse on active word
        val popBump = sin(rawT * Math.PI.toFloat()) * 0.075f * intensity
        val beatScale = if (isCurrentSeg) rhythm.beatPulse * 0.045f * (0.5f + 0.5f * intensity) else 0f
        val climaxBoost = if (isCurrentSeg && rhythm.isClimax) 0.025f * intensity else 0f
        val scale = lerp(0.86f, 1.0f, easeOut) + popBump + beatScale + climaxBoost

        // Luminous white-hot entrance flare that cools naturally into the OLED syntax color
        val flareMix = ((1f - easeOut) * 0.58f + (if (isCurrentSeg) rhythm.beatPulse * 0.18f else 0f)).coerceIn(0f, 0.72f)

        return GlyphMotion(
            alpha = alpha,
            offsetX = enterOffsetX,
            offsetY = enterOffsetY + microFloatY,
            scale = scale,
            flareMix = flareMix,
            isCurrentWord = isCurrentSeg,
        )
    }

    /**
     * Smooth depth-faded exit alpha for past lines using user-configurable `exitDurationMs`.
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
        val transT = easeCubicOut(((songPosMs - activeLineStartMs).coerceAtLeast(0L).toFloat() / exitDurationMs.coerceIn(120, 500).toFloat()).coerceIn(0f, 1f))
        val targetAlpha = when (dist) {
            1 -> 0.70f
            2 -> 0.46f
            3 -> 0.28f
            4 -> 0.16f
            else -> 0.08f
        }
        val prevAlpha = when (dist - 1) {
            0 -> 1.0f
            1 -> 0.70f
            2 -> 0.46f
            3 -> 0.28f
            else -> 0.16f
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
    // RUST CODE AST FORMATTER
    // =========================================================================
    private fun formatLyricLineAsRust(index: Int, line: SyncedLyricLine): CodeLine {
        val rawWords = extractTimedWords(line)
        if (rawWords.isEmpty()) {
            return CodeLine(index, 2, line.startMs, line.endMs, emptyList())
        }

        val segs = ArrayList<CodeSegment>(rawWords.size * 2 + 2)
        val pattern = index % 4
        val indent = if (pattern == 3) 4 else 2

        fun cleanIdent(s: String): String = s.lowercase().replace(Regex("[^a-z0-9']+"), "").replace("'", "")
            .ifBlank { "val" }

        fun pascalIdent(s: String): String = cleanIdent(s).replaceFirstChar { it.uppercaseChar() }

        when {
            rawWords.size == 1 -> {
                val w0 = rawWords[0]
                val err = isErrorWord(w0.text)
                segs.add(CodeSegment(cleanIdent(w0.text), if (err) ROLE_RED else ROLE_CYAN, 0, w0.startMs, w0.endMs, isError = err))
                segs.add(CodeSegment("();", ROLE_GOLD, 0, w0.endMs - 30L, w0.endMs))
            }

            rawWords.size == 2 -> {
                val (w0, w1) = rawWords
                val err1 = isErrorWord(w1.text)
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(".", ROLE_PURPLE, 0, w0.endMs - 20L, w1.startMs.coerceAtLeast(w0.endMs)))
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
                segs.add(CodeSegment("();", ROLE_GOLD, 1, w1.endMs - 30L, w1.endMs))
            }

            pattern == 0 -> {
                val w0 = rawWords[0]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(".", ROLE_PURPLE, 0, w0.endMs - 20L, rawWords[1].startMs.coerceAtLeast(w0.endMs)))
                val splitMid = (rawWords.size / 2).coerceIn(1, rawWords.size - 1)
                for (i in 1 until splitMid) {
                    val wi = rawWords[i]
                    val prefix = if (i > 1) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_PURPLE, i, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment("(", ROLE_GOLD, splitMid, rawWords[splitMid].startMs - 20L, rawWords[splitMid].startMs))
                for (i in splitMid until rawWords.size) {
                    val wi = rawWords[i]
                    val prefix = if (i > splitMid) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_TEAL, i, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment(");", ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs - 30L, rawWords.last().endMs))
            }

            pattern == 1 -> {
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_PURPLE, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_GOLD, 1, w1.startMs - 20L, w1.startMs))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_ORANGE, 1, w1.startMs, w1.endMs))
                segs.add(CodeSegment(").", ROLE_GOLD, 1, w1.endMs - 20L, rawWords[2].startMs.coerceAtLeast(w1.endMs)))
                val hasArg = rawWords.size >= 4
                val methodEnd = if (hasArg) rawWords.size - 1 else rawWords.size
                for (i in 2 until methodEnd) {
                    val wi = rawWords[i]
                    val prefix = if (i > 2) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_CYAN, i, wi.startMs, wi.endMs, isError = err))
                }
                if (hasArg) {
                    val last = rawWords.last()
                    val errLast = isErrorWord(last.text)
                    segs.add(CodeSegment("(", ROLE_PURPLE, rawWords.lastIndex, last.startMs - 20L, last.startMs))
                    segs.add(CodeSegment(cleanIdent(last.text), if (errLast) ROLE_RED else ROLE_CYAN, rawWords.lastIndex, last.startMs, last.endMs, isError = errLast))
                    segs.add(CodeSegment(");", ROLE_PURPLE, rawWords.lastIndex, last.endMs - 30L, last.endMs))
                } else {
                    segs.add(CodeSegment("();", ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs - 30L, rawWords.last().endMs))
                }
            }

            pattern == 2 -> {
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(pascalIdent(w0.text), ROLE_TEAL, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("::", ROLE_GOLD, 0, w0.endMs - 20L, w1.startMs.coerceAtLeast(w0.endMs)))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_CYAN, 1, w1.startMs, w1.endMs))
                if (rawWords.size >= 3) {
                    val w2 = rawWords[2]
                    segs.add(CodeSegment(".", ROLE_PURPLE, 2, w1.endMs - 15L, w2.startMs.coerceAtLeast(w1.endMs)))
                    segs.add(CodeSegment(cleanIdent(w2.text), ROLE_PURPLE, 2, w2.startMs, w2.endMs))
                }
                if (rawWords.size >= 4) {
                    segs.add(CodeSegment("(", ROLE_GOLD, 3, rawWords[3].startMs - 15L, rawWords[3].startMs))
                    for (i in 3 until rawWords.size) {
                        val wi = rawWords[i]
                        val err = isErrorWord(wi.text)
                        segs.add(CodeSegment(pascalIdent(wi.text), if (err) ROLE_RED else ROLE_GOLD, i, wi.startMs, wi.endMs, isError = err))
                    }
                    segs.add(CodeSegment(");", ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs - 30L, rawWords.last().endMs))
                } else {
                    segs.add(CodeSegment(";", ROLE_GOLD, rawWords.lastIndex, rawWords.last().endMs - 30L, rawWords.last().endMs))
                }
            }

            else -> {
                val w0 = rawWords[0]
                segs.add(CodeSegment(".", ROLE_GOLD, 0, w0.startMs - 20L, w0.startMs))
                for (i in 0 until rawWords.size - 1) {
                    val wi = rawWords[i]
                    val prefix = if (i > 0) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_CYAN, i, wi.startMs, wi.endMs, isError = err))
                }
                val last = rawWords.last()
                segs.add(CodeSegment("(\"", ROLE_GOLD, rawWords.lastIndex, last.startMs - 20L, last.startMs))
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
                segs.add(CodeSegment("\");", ROLE_GOLD, rawWords.lastIndex, last.endMs - 30L, last.endMs))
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
        val span = dur * 0.88f
        val weights = FloatArray(parts.size) { parts[it].length.toFloat().coerceAtLeast(1f) + 0.8f }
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

    private fun easeTypingCurve(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        // Smooth S-shaped acceleration/deceleration so typing glides naturally instead of robotic linear steps
        return x * x * (3f - 2f * x) * 0.35f + (1f - (1f - x) * (1f - x)) * 0.65f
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
