package com.valora.music.feature.share.studio

import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Reference-Accurate Kinetic Typography & Spring 3D Camera Engine (`v47`).
 *
 * Reconstructed directly from the Antigravity Light macOS Desktop IDE reference video:
 * - Authentic JavaScript (`export async function <camelTitle>(memories) { ... }`) AST formatting
 *   for every synced lyric line, with zero negative timestamp offsets and tight vocal sync.
 * - Per-line IDE metadata matching the reference: red breakpoint dots, inline color swatches,
 *   lightbulb icons, wavy amber warning underlines, inline type/status pills (`: Vibe`,
 *   `⚡ BEAT DROP`, `⚠ WARN: Bass Overload`, `Artist · just now`, `✓ RESOLVED`), and live
 *   IntelliSense Hover / Autocomplete popups while typing.
 * - Critically-damped analytical spring camera with intro/outro desktop establishing views,
 *   smooth cursor-tracking macro zoom during vocals, and gentle rhythmic 3D roll sway.
 */
internal class CodingKineticEngine {

    enum class GutterMarker {
        NONE,
        BREAKPOINT_RED,
        COLOR_SWATCH,
        LIGHTBULB,
    }

    enum class InlineBadgeKind {
        NONE,
        TYPE_HINT,
        BEAT_DROP,
        WARN_BASS,
        GIT_BLAME,
        RESOLVED,
    }

    enum class PopupKind {
        NONE,
        HOVER_SIGNATURE,
        AUTOCOMPLETE,
    }

    data class CodeSegment(
        val text: String,
        val role: Int,
        val wordIndex: Int,
        val startMs: Long,
        val endMs: Long,
        val isWarning: Boolean = false,
    )

    data class CodeLine(
        val lineIndex: Int,
        val lineNumber: Int,
        val indentSpaces: Int,
        val startMs: Long,
        val endMs: Long,
        val segments: List<CodeSegment>,
        val gutterMarker: GutterMarker = GutterMarker.NONE,
        val swatchColor: Int = 0xFFEC4899.toInt(),
        val badgeKind: InlineBadgeKind = InlineBadgeKind.NONE,
        val badgeText: String = "",
        val popupKind: PopupKind = PopupKind.NONE,
        val popupTitle: String = "",
        val popupSub: String = "",
        val popupItems: List<String> = emptyList(),
        val isHeaderOrClosing: Boolean = false,
    )

    data class CursorSnapshot(
        val worldX: Float,
        val col: Int,
        val activeWord: String,
        val lineProgress: Float,
    )

    data class CameraState(
        val targetX: Float,
        val targetY: Float,
        val zoom: Float,
        val pitch3D: Float,
        val yaw3D: Float,
        val roll3D: Float,
        val showTerminalPanel: Boolean,
        val terminalReveal: Float,
    )

    data class GlyphMotion(
        val alpha: Float,
        val offsetY: Float,
        val scale: Float,
        val highlightMix: Float,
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
        title: String,
        artist: String,
        songDurationMs: Long,
    ): List<CodeLine> {
        var h = 17 * 31 + title.hashCode()
        h = 31 * h + artist.hashCode()
        h = 31 * h + songDurationMs.toInt()
        for (l in lines) {
            h = 31 * h + l.text.hashCode()
            h = 31 * h + l.startMs.toInt()
            h = 31 * h + l.endMs.toInt()
        }
        if (h == cachedLinesHash && cachedCodeLines.isNotEmpty()) return cachedCodeLines

        val fnName = buildCamelIdent(title.ifBlank { "valoraTrack" })
        val artistObj = buildArtistDotChain(artist)
        val firstLyricStart = lines.firstOrNull()?.startMs ?: 2_600L
        val headerStart = (firstLyricStart - 2_800L).coerceAtLeast(0L)
        val headerEnd = (firstLyricStart - 220L).coerceAtLeast(headerStart + 900L)

        val built = ArrayList<CodeLine>(lines.size + 2)

        // Line 01: `export async function <fnName>(memories) {`
        built.add(buildHeaderLine(fnName, headerStart, headerEnd))

        if (lines.isEmpty()) {
            val fallbackStart = headerEnd + 200L
            built.add(
                CodeLine(
                    lineIndex = 1,
                    lineNumber = 2,
                    indentSpaces = 2,
                    startMs = fallbackStart,
                    endMs = fallbackStart + 3_200L,
                    segments = listOf(
                        CodeSegment("const ", ROLE_KEYWORD, 0, fallbackStart, fallbackStart + 350L),
                        CodeSegment("vibe", ROLE_VARIABLE, 0, fallbackStart + 350L, fallbackStart + 700L),
                        CodeSegment(" = ", ROLE_OPERATOR, 0, fallbackStart + 700L, fallbackStart + 820L),
                        CodeSegment(artistObj, ROLE_OBJECT, 1, fallbackStart + 820L, fallbackStart + 1_450L),
                        CodeSegment(".", ROLE_OPERATOR, 1, fallbackStart + 1_450L, fallbackStart + 1_520L),
                        CodeSegment("play", ROLE_FUNCTION, 1, fallbackStart + 1_520L, fallbackStart + 1_900L),
                        CodeSegment("(", ROLE_BRACKET, 2, fallbackStart + 1_900L, fallbackStart + 1_980L),
                        CodeSegment("\"${title.take(20)}\"", ROLE_STRING, 2, fallbackStart + 1_980L, fallbackStart + 2_900L),
                        CodeSegment(");", ROLE_BRACKET, 2, fallbackStart + 2_900L, fallbackStart + 3_050L),
                    ),
                    gutterMarker = GutterMarker.BREAKPOINT_RED,
                    badgeKind = InlineBadgeKind.TYPE_HINT,
                    badgeText = ": Vibe",
                ),
            )
        } else {
            lines.forEachIndexed { idx, line ->
                built.add(
                    formatLyricLineAsJs(
                        lyricIdx = idx,
                        totalLyrics = lines.size,
                        line = line,
                        artist = artist.ifBlank { "Valora" },
                        artistObj = artistObj,
                    ),
                )
            }
        }

        // Final closing brace line `}` matching reference 0:44
        val lastEnd = built.last().endMs
        val closeStart = (lastEnd + 180L).coerceAtMost((songDurationMs - 900L).coerceAtLeast(lastEnd + 180L))
        built.add(
            CodeLine(
                lineIndex = built.size,
                lineNumber = built.size + 1,
                indentSpaces = 0,
                startMs = closeStart,
                endMs = closeStart + 650L,
                segments = listOf(
                    CodeSegment("}", ROLE_BRACKET, 0, closeStart, closeStart + 320L),
                ),
                isHeaderOrClosing = true,
            ),
        )

        cachedLinesHash = h
        cachedCodeLines = built
        return built
    }

    fun findActiveLineIndex(codeLines: List<CodeLine>, songPosMs: Long): Int {
        if (codeLines.isEmpty()) return -1
        var best = 0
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
     * Computes continuous sub-pixel X position of the live blue caret cursor,
     * locked strictly to each word's exact vocal timestamp window.
     */
    fun computeContinuousCursor(
        line: CodeLine,
        songPosMs: Long,
        indentUnitPx: Float,
        typingBoost: Float,
        textPaint: TextPaint,
    ): CursorSnapshot {
        var x = line.indentSpaces * indentUnitPx
        var col = line.indentSpaces + 1
        var activeWord = ""
        var totalChars = 0
        var typedChars = 0f

        for (seg in line.segments) {
            totalChars += seg.text.length
            if (songPosMs < seg.startMs) continue
            val segDur = (seg.endMs - seg.startMs).coerceAtLeast(48L).toFloat()
            val elapsed = (songPosMs - seg.startMs).coerceAtLeast(0L).toFloat()
            val typeWindow = (segDur * (0.94f / typingBoost)).coerceIn(28f, segDur)
            val progress = easeTypingCurve((elapsed / typeWindow).coerceIn(0f, 1f))
            val exactChars = seg.text.length * progress
            val fullCount = exactChars.toInt().coerceIn(0, seg.text.length)
            val fracChar = (exactChars - fullCount).coerceIn(0f, 1f)

            if (fullCount > 0) {
                x += textPaint.measureText(seg.text, 0, fullCount)
            }
            if (fullCount < seg.text.length && fracChar > 0.001f) {
                x += textPaint.measureText(seg.text, fullCount, fullCount + 1) * fracChar
            }
            col += fullCount
            typedChars += exactChars
            if (seg.text.trim().isNotEmpty()) activeWord = seg.text.trim()
        }

        val lineProgress = if (totalChars > 0) (typedChars / totalChars.toFloat()).coerceIn(0f, 1f) else 1f
        return CursorSnapshot(worldX = x, col = col, activeWord = activeWord, lineProgress = lineProgress)
    }

    /**
     * Smooth critically-damped analytical spring camera matching `1000920253.mp4`:
     * - Intro (`activeIdx == 0`) & Outro (`activeIdx == lastIndex`): wider desktop framing
     *   revealing menu bar, Apple Music widget, zsh terminal, IDE window, and macOS Dock.
     * - Active lyric lines: smooth macro zoom (`1.26x–1.46x`) tracking the live blue cursor
     *   with velvety diagonal glide between lines and gentle alternating 3D roll sway.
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

        val omegaY = lerp(9.0f, 4.4f, smoothness)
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
            val lookBackPx = baseFontPx * 5.8f
            val targetFollowX = (cursor.worldX - lookBackPx).coerceAtLeast(lineStartX - baseFontPx * 1.4f)

            val returnBlendDur = lerp(0.32f, 0.58f, smoothness)
            val prevStartX = if (activeIdx > 0) {
                val prevLine = codeLines[activeIdx - 1]
                (estimateLineEndX(prevLine, indentUnitPx, textPaint) - lookBackPx)
                    .coerceAtLeast(prevLine.indentSpaces * indentUnitPx - baseFontPx * 1.4f)
            } else {
                lineStartX - baseFontPx * 1.4f
            }
            val blendT = easeCubicInOut((dtNow / returnBlendDur).coerceIn(0f, 1f))
            smoothAnchorX = lerp(prevStartX, targetFollowX, blendT)
        } else {
            smoothY = 0f
            smoothAnchorX = 0f
        }

        val isIntro = activeIdx <= 0
        val isOutro = codeLines.size >= 3 && activeIdx >= codeLines.lastIndex
        val outroElapsed = if (isOutro) ((songPosMs - codeLines.last().startMs).coerceAtLeast(0L) / 650f).coerceIn(0f, 1f) else 0f
        val outroEase = easeCubicOut(outroElapsed)

        val isPortrait = hf > wf * 1.1f
        val isSquare = abs(wf - hf) < min(wf, hf) * 0.15f

        // Base establishing vs macro zoom matching reference 1000920253.mp4
        val wideZoom = when {
            isPortrait -> 0.86f
            isSquare -> 0.84f
            else -> 0.88f
        }
        val macroZoom = when {
            isPortrait -> 1.24f
            isSquare -> 1.14f
            else -> 1.10f
        }

        // Gentle rhythmic zoom-out peek every 4th line so desktop widgets remain part of the story
        val linePeek = if (!isIntro && !isOutro && activeIdx % 4 == 0) {
            val dtLine = ((songPosMs - codeLines[activeIdx].startMs).coerceAtLeast(0L) / 1000f)
            val env = exp(-dtLine * 1.6f)
            env * 0.16f
        } else {
            0f
        }

        val targetZoom = when {
            isIntro -> lerp(wideZoom, macroZoom * 0.94f, cursor.lineProgress * 0.35f)
            isOutro -> lerp(macroZoom, wideZoom * 0.96f, outroEase)
            else -> macroZoom - linePeek - rhythm.transitionFactor * 0.16f
        } * coding.panelScale.coerceIn(0.75f, 1.25f)

        val beatZoom = rhythm.beatPulse * 0.018f * (0.35f + 0.65f * intensity)
        val breathZoom = (0.014f * sin(tSec * 0.78f)) * intensity
        val camZoom = (targetZoom * (1f + beatZoom + breathZoom)).coerceIn(0.68f, 1.68f)

        // Signature smooth alternating 3D roll sway (matching reference's playful -7°..+7° macOS desktop float)
        val motionScale = intensity.coerceIn(0f, 1.35f)
        val pitch3D = (5.8f + 1.8f * sin(tSec * 0.44f)) * (0.45f + 0.55f * motionScale)
        val yaw3D = (4.2f * cos(tSec * 0.36f) + rhythm.grooveWave * 0.8f) * (0.45f + 0.55f * motionScale)
        val rollWave = 6.2f * sin(tSec * 0.52f + 0.4f) + 1.6f * cos(tSec * 0.29f)
        val roll3D = coding.cameraRotationDeg + (rollWave * (0.45f + 0.55f * motionScale))

        // During intro/outro, keep X centered nicely on the IDE window
        val centeredX = baseFontPx * 5.2f
        val finalTargetX = when {
            isIntro -> lerp(centeredX, smoothAnchorX, cursor.lineProgress * 0.45f)
            isOutro -> lerp(smoothAnchorX, centeredX, outroEase)
            else -> lerp(smoothAnchorX, centeredX, (rhythm.transitionFactor * 0.40f + linePeek * 1.1f).coerceIn(0f, 0.75f))
        }

        val terminalReveal = if (isOutro) outroEase else 0f

        return CameraState(
            targetX = finalTargetX,
            targetY = smoothY,
            zoom = camZoom,
            pitch3D = pitch3D.coerceIn(-14f, 14f),
            yaw3D = yaw3D.coerceIn(-14f, 14f),
            roll3D = roll3D.coerceIn(-18f, 18f),
            showTerminalPanel = isOutro && terminalReveal > 0.02f,
            terminalReveal = terminalReveal,
        )
    }

    /**
     * Crisp, silky per-character typing entrance (zero jitter, zero horizontal displacement).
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
        if (!liveTyping) {
            return GlyphMotion(alpha = 1f, offsetY = 0f, scale = 1f, highlightMix = 0f)
        }

        val segDur = (seg.endMs - seg.startMs).coerceAtLeast(48L).toFloat()
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val typeWindow = (segDur * (0.94f / typingBoost)).coerceIn(28f, segDur)
        val charStartMs = seg.startMs + (typeWindow * (charIndex.toFloat() / totalChars.coerceAtLeast(1).toFloat())).toLong()

        if (songPosMs < charStartMs) {
            return GlyphMotion(0f, 0f, 1f, 0f)
        }

        val enterDur = 140f
        val elapsed = (songPosMs - charStartMs).coerceAtLeast(0L).toFloat()
        val rawT = (elapsed / enterDur).coerceIn(0f, 1f)
        val easeOut = easeCubicOut(rawT)
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)

        val alpha = easeCubicOut((elapsed / 78f).coerceIn(0f, 1f))
        val offsetY = (1f - easeOut) * baseFontPx * 0.022f * intensity
        val scale = 1f + sin(rawT * Math.PI.toFloat()) * 0.028f * intensity +
            (if (isCurrentSeg) rhythm.beatPulse * 0.012f * intensity else 0f)
        val highlightMix = ((1f - easeOut) * 0.28f).coerceIn(0f, 0.35f)

        return GlyphMotion(alpha = alpha, offsetY = offsetY, scale = scale, highlightMix = highlightMix)
    }

    private fun estimateLineEndX(line: CodeLine, indentUnitPx: Float, textPaint: TextPaint): Float {
        var x = line.indentSpaces * indentUnitPx
        for (seg in line.segments) {
            x += textPaint.measureText(seg.text)
        }
        return x
    }

    // =========================================================================
    // AUTHENTIC JAVASCRIPT / ANTIGRAVITY IDE AST FORMATTER
    // =========================================================================
    private fun buildHeaderLine(fnName: String, startMs: Long, endMs: Long): CodeLine {
        val dur = (endMs - startMs).coerceAtLeast(900L)
        val t0 = startMs
        val t1 = t0 + (dur * 0.34f).toLong()
        val t2 = t0 + (dur * 0.72f).toLong()
        val t3 = t0 + (dur * 0.92f).toLong()
        return CodeLine(
            lineIndex = 0,
            lineNumber = 1,
            indentSpaces = 0,
            startMs = startMs,
            endMs = endMs,
            segments = listOf(
                CodeSegment("export async function ", ROLE_KEYWORD, 0, t0, t1),
                CodeSegment(fnName, ROLE_FUNCTION, 1, t1, t2),
                CodeSegment("(", ROLE_BRACKET, 2, t2, t2 + 40L),
                CodeSegment("memories", ROLE_STRING, 2, t2 + 40L, t3),
                CodeSegment(") {", ROLE_BRACKET, 2, t3, endMs),
            ),
            isHeaderOrClosing = true,
        )
    }

    private fun formatLyricLineAsJs(
        lyricIdx: Int,
        totalLyrics: Int,
        line: SyncedLyricLine,
        artist: String,
        artistObj: String,
    ): CodeLine {
        val rawWords = extractTimedWords(line)
        val lineNum = lyricIdx + 2
        if (rawWords.isEmpty()) {
            return CodeLine(lyricIdx + 1, lineNum, 2, line.startMs, line.endMs, emptyList())
        }

        val segs = ArrayList<CodeSegment>(rawWords.size * 2 + 6)
        val isLastLyric = lyricIdx == totalLyrics - 1
        val pattern = if (isLastLyric) 5 else (lyricIdx % 5)

        fun cleanId(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]+"), "").ifBlank { "val" }
        fun cleanStr(s: String): String = s.replace("\"", "").trim()

        val w0 = rawWords[0]
        val restWords = rawWords.drop(1)
        val joinedTail = restWords.joinToString(" ") { cleanStr(it.text) }.ifBlank { cleanStr(w0.text) }

        val varNames = arrayOf("vibe", "aura", "target", "mood", "rate", "feel", "list", "echo", "pulse", "flow")
        val varName = varNames[lyricIdx % varNames.size]

        var popupKind = PopupKind.NONE
        var popupTitle = ""
        var popupSub = ""
        var popupItems: List<String> = emptyList()

        when (pattern) {
            0 -> {
                // `const vibe = word0(word1, "tail");`
                val kwEnd = w0.startMs + ((w0.endMs - w0.startMs).coerceAtLeast(100L) / 4L)
                segs.add(CodeSegment("const ", ROLE_KEYWORD, 0, w0.startMs, kwEnd))
                segs.add(CodeSegment(varName, ROLE_VARIABLE, 0, kwEnd, w0.startMs + 60L))
                segs.add(CodeSegment(" = ", ROLE_OPERATOR, 0, w0.startMs + 60L, w0.startMs + 95L))
                segs.add(CodeSegment(cleanId(w0.text), ROLE_FUNCTION, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_BRACKET, 0, w0.endMs, w0.endMs + 25L))
                if (rawWords.size == 1) {
                    segs.add(CodeSegment("\"${cleanStr(w0.text)}\"", ROLE_STRING, 0, w0.endMs, w0.endMs + 80L))
                } else {
                    for (i in 1 until rawWords.size) {
                        val wi = rawWords[i]
                        val isLast = i == rawWords.lastIndex
                        if (i > 1) {
                            segs.add(CodeSegment(", ", ROLE_OPERATOR, i, wi.startMs, wi.startMs + 22L))
                        }
                        val tokText = if (isLast) "\"${cleanStr(wi.text)}\"" else cleanId(wi.text)
                        val role = if (isLast) ROLE_STRING else ROLE_STRING
                        segs.add(CodeSegment(tokText, role, i, wi.startMs, wi.endMs))
                    }
                }
                segs.add(CodeSegment(");", ROLE_BRACKET, rawWords.lastIndex, rawWords.last().endMs, rawWords.last().endMs + 45L))
            }

            1 -> {
                // `let aura = word0.word1("tail");` + Hover Signature Popup
                val w1 = rawWords.getOrNull(1) ?: w0
                val kwEnd = w0.startMs + 55L
                segs.add(CodeSegment("let ", ROLE_KEYWORD, 0, w0.startMs, kwEnd))
                segs.add(CodeSegment(varName, ROLE_VARIABLE, 0, kwEnd, kwEnd + 45L))
                segs.add(CodeSegment(" = ", ROLE_OPERATOR, 0, kwEnd + 45L, kwEnd + 75L))
                segs.add(CodeSegment(cleanId(w0.text), ROLE_OBJECT, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment(".", ROLE_OPERATOR, 1, w0.endMs, w1.startMs.coerceAtLeast(w0.endMs + 22L)))
                segs.add(CodeSegment(cleanId(w1.text), ROLE_FUNCTION, 1, w1.startMs, w1.endMs))
                segs.add(CodeSegment("(", ROLE_BRACKET, 1, w1.endMs, w1.endMs + 25L))
                val argWords = if (rawWords.size >= 3) rawWords.drop(2) else listOf(w1)
                val argStart = argWords.first().startMs
                val argEnd = argWords.last().endMs
                val argStr = argWords.joinToString(" ") { cleanStr(it.text) }
                segs.add(CodeSegment("\"$argStr\"", ROLE_STRING, rawWords.lastIndex, argStart, argEnd))
                segs.add(CodeSegment(");", ROLE_BRACKET, rawWords.lastIndex, argEnd, argEnd + 45L))

                if (lyricIdx == 1 || lyricIdx % 6 == 1) {
                    popupKind = PopupKind.HOVER_SIGNATURE
                    popupTitle = "(method) ${cleanId(w0.text)}.${cleanId(w1.text)}(mode: \"$argStr\"): Aura"
                    popupSub = "Menyalakan atmosfer beat & sinkronisasi vokal."
                }
            }

            2 -> {
                // `const target = word0("word1-word2");` + Autocomplete Popup
                val kwEnd = w0.startMs + 55L
                segs.add(CodeSegment("const ", ROLE_KEYWORD, 0, w0.startMs, kwEnd))
                segs.add(CodeSegment(varName, ROLE_VARIABLE, 0, kwEnd, kwEnd + 45L))
                segs.add(CodeSegment(" = ", ROLE_OPERATOR, 0, kwEnd + 45L, kwEnd + 75L))
                segs.add(CodeSegment(cleanId(w0.text), ROLE_FUNCTION, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_BRACKET, 0, w0.endMs, w0.endMs + 25L))
                val argWords = if (rawWords.size >= 2) rawWords.drop(1) else listOf(w0)
                val argStr = argWords.joinToString("-") { cleanStr(it.text) }
                segs.add(CodeSegment("\"$argStr\"", ROLE_STRING, rawWords.lastIndex, argWords.first().startMs, argWords.last().endMs))
                segs.add(CodeSegment(");", ROLE_BRACKET, rawWords.lastIndex, argWords.last().endMs, argWords.last().endMs + 45L))

                if (lyricIdx == 4 || lyricIdx % 5 == 2) {
                    popupKind = PopupKind.AUTOCOMPLETE
                    popupTitle = cleanId(w0.text)
                    popupSub = "(who: \"$argStr\")"
                    popupItems = listOf(
                        cleanId(w0.text),
                        buildCamelIdent(joinedTail).take(14),
                        "${varName}Sync",
                    )
                }
            }

            3 -> {
                // `await artist.word0("tail");` (with optional wavy warning underline on accented word)
                val kwEnd = w0.startMs + 60L
                val isWarnLine = lyricIdx % 4 == 3
                segs.add(CodeSegment("await ", ROLE_KEYWORD, 0, w0.startMs, kwEnd))
                segs.add(CodeSegment("$artistObj.", ROLE_OBJECT, 0, kwEnd, w0.startMs + 110L))
                segs.add(CodeSegment(cleanId(w0.text), ROLE_FUNCTION, 0, w0.startMs, w0.endMs, isWarning = isWarnLine))
                segs.add(CodeSegment("(", ROLE_BRACKET, 0, w0.endMs, w0.endMs + 25L))
                val argWords = if (rawWords.size >= 2) rawWords.drop(1) else listOf(w0)
                val argStr = argWords.joinToString(" ") { cleanStr(it.text) }
                segs.add(CodeSegment("\"$argStr\"", ROLE_STRING, rawWords.lastIndex, argWords.first().startMs, argWords.last().endMs))
                segs.add(CodeSegment(");", ROLE_BRACKET, rawWords.lastIndex, argWords.last().endMs, argWords.last().endMs + 45L))
            }

            4 -> {
                // `word0(() => word1("tail"));` (arrow callback syntax like line 10 in reference)
                val w1 = rawWords.getOrNull(1) ?: w0
                segs.add(CodeSegment(cleanId(w0.text), ROLE_FUNCTION, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(() => ", ROLE_BRACKET, 0, w0.endMs, w1.startMs.coerceAtLeast(w0.endMs + 35L)))
                segs.add(CodeSegment(cleanId(w1.text), ROLE_FUNCTION, 1, w1.startMs, w1.endMs))
                segs.add(CodeSegment("(", ROLE_BRACKET, 1, w1.endMs, w1.endMs + 25L))
                val argWords = if (rawWords.size >= 3) rawWords.drop(2) else listOf(w1)
                val argStr = argWords.joinToString(" ") { cleanStr(it.text) }
                segs.add(CodeSegment("\"$argStr\"", ROLE_STRING, rawWords.lastIndex, argWords.first().startMs, argWords.last().endMs))
                segs.add(CodeSegment("));", ROLE_BRACKET, rawWords.lastIndex, argWords.last().endMs, argWords.last().endMs + 45L))
            }

            else -> {
                // Final lyric line: `return artist.word0("tail");` + `✓ RESOLVED`
                val kwEnd = w0.startMs + 60L
                segs.add(CodeSegment("return ", ROLE_KEYWORD, 0, w0.startMs, kwEnd))
                segs.add(CodeSegment("$artistObj.", ROLE_OBJECT, 0, kwEnd, w0.startMs + 110L))
                segs.add(CodeSegment(cleanId(w0.text), ROLE_FUNCTION, 0, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_BRACKET, 0, w0.endMs, w0.endMs + 25L))
                val argWords = if (rawWords.size >= 2) rawWords.drop(1) else listOf(w0)
                val argStr = argWords.joinToString(" ") { cleanStr(it.text) }
                segs.add(CodeSegment("\"$argStr\"", ROLE_STRING, rawWords.lastIndex, argWords.first().startMs, argWords.last().endMs))
                segs.add(CodeSegment(");", ROLE_BRACKET, rawWords.lastIndex, argWords.last().endMs, argWords.last().endMs + 45L))
            }
        }

        // Authentic gutter markers & inline badges matching reference 1000920253.mp4
        val gutterMarker = when {
            lyricIdx == 0 || lyricIdx == 3 || lyricIdx % 8 == 3 -> GutterMarker.BREAKPOINT_RED
            lyricIdx == 6 || lyricIdx % 7 == 6 -> GutterMarker.LIGHTBULB
            lyricIdx == 5 || lyricIdx == 8 || lyricIdx == 9 -> GutterMarker.COLOR_SWATCH
            else -> GutterMarker.NONE
        }
        val swatchColors = intArrayOf(0xFFEC4899.toInt(), 0xFF3B82F6.toInt(), 0xFF7C3AED.toInt(), 0xFFE11D48.toInt())
        val swatchColor = swatchColors[lyricIdx % swatchColors.size]

        val (badgeKind, badgeText) = when {
            isLastLyric -> InlineBadgeKind.RESOLVED to "✓ RESOLVED"
            lyricIdx % 6 == 3 -> InlineBadgeKind.BEAT_DROP to "⚡ BEAT DROP"
            lyricIdx % 7 == 5 -> InlineBadgeKind.WARN_BASS to "⚠ WARN: Bass Overload"
            lyricIdx % 5 == 4 -> InlineBadgeKind.GIT_BLAME to "$artist · just now"
            lyricIdx % 3 == 0 -> InlineBadgeKind.TYPE_HINT to ": ${varName.replaceFirstChar { it.uppercaseChar() }}"
            lyricIdx % 4 == 2 -> InlineBadgeKind.TYPE_HINT to ": Promise<Audio>"
            else -> InlineBadgeKind.NONE to ""
        }

        return CodeLine(
            lineIndex = lyricIdx + 1,
            lineNumber = lineNum,
            indentSpaces = 2,
            startMs = line.startMs,
            endMs = line.endMs.coerceAtLeast(line.startMs + 260L),
            segments = segs,
            gutterMarker = gutterMarker,
            swatchColor = swatchColor,
            badgeKind = badgeKind,
            badgeText = badgeText,
            popupKind = popupKind,
            popupTitle = popupTitle,
            popupSub = popupSub,
            popupItems = popupItems,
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
                    list.add(TimedWord(tok, w.startMs, w.endMs.coerceAtLeast(w.startMs + 75L)))
                }
            }
            if (list.isNotEmpty()) return list
        }
        val parts = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val dur = (line.endMs - line.startMs).coerceAtLeast(340L).toFloat()
        val span = dur * 0.95f
        val weights = FloatArray(parts.size) { parts[it].length.toFloat().coerceAtLeast(1f) + 1.0f }
        var sum = 0f
        for (w in weights) sum += w
        var acc = 0f
        return List(parts.size) { i ->
            val ws = line.startMs + (span * (acc / sum)).toLong()
            acc += weights[i]
            val we = (line.startMs + (span * (acc / sum)).toLong()).coerceAtLeast(ws + 75L)
            TimedWord(parts[i], ws, we)
        }
    }

    private fun buildCamelIdent(raw: String): String {
        val parts = raw.split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "valoraTrack"
        return parts.take(4).mapIndexed { i, p ->
            val low = p.lowercase()
            if (i == 0) low else low.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("")
    }

    private fun buildArtistDotChain(artist: String): String {
        val parts = artist.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "valora"
            parts.size == 1 -> parts[0].take(12)
            else -> "${parts[0].take(8)}.${parts[1].take(8)}"
        }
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

        const val ROLE_KEYWORD = 1
        const val ROLE_VARIABLE = 2
        const val ROLE_FUNCTION = 3
        const val ROLE_STRING = 4
        const val ROLE_OBJECT = 5
        const val ROLE_BRACKET = 6
        const val ROLE_OPERATOR = 7
    }
}
