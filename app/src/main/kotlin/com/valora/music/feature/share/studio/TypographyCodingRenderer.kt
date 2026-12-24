package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * VALORA Creative Generative Typography Coding Renderer (`v46`).
 *
 * Replaces all static preset catalogs with a unified procedural engine:
 * - [CodingGenerativeEngine]: synthesizes a unique visual world per song (procedural backdrop,
 *   programming language, editor chrome, gutter, cursor, OLED syntax palette, and kinetic DNA)
 *   from song identity, tempo/mood analysis, Indonesian & English lyrics, and album cover color.
 * - [CodingRhythmAnalyzer]: smooth, yo-yo-free musical rhythm & pause analysis.
 * - [CodingKineticEngine]: multi-language AST formatting, exact vocal sync, & spring 3D camera.
 * - [TypographyCodingRenderer]: unified Android Canvas 3D renderer for Live Preview & MP4 Export.
 */
internal class TypographyCodingRenderer {

    private val generativeEngine = CodingGenerativeEngine()
    private val rhythmAnalyzer = CodingRhythmAnalyzer()
    private val kineticEngine = CodingKineticEngine()

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(sharpFlags)
    private val uiPaint = TextPaint(sharpFlags)
    private val wavyPath = Path()

    private val camera3D = Camera()
    private val matrix3D = Matrix()

    private var cachedFont: StudioFont? = null
    private var cachedFontWeight: Int = -1
    private var cachedCodeFace: Typeface? = null
    private var cachedMonoBold: Typeface? = null
    private var cachedMonoReg: Typeface? = null

    fun drawFrame(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        coverBmp: Bitmap?,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val minDim = min(wf, hf)
        val coding = config.codingConfig
        val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtLeast(0L)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.45f, 2.0f)

        ensureTypefaces(context, coding.font, coding.fontWeight)
        val codeFace = cachedCodeFace ?: Typeface.MONOSPACE
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val slug = buildSlug(title)
        val typeName = buildPascalType(artist.ifBlank { title })

        // 1. Analyze rhythm & tempo first so the generative world adapts to the song's true BPM
        val quickActiveIdx = findRawActiveLineIndex(syncedLines, songPosMs)
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = quickActiveIdx,
            songPosMs = songPosMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )

        // 2. Synthesize this song's unique Creative Generative World (cached per song)
        val world = generativeEngine.resolveWorld(
            title = title,
            artist = artist,
            songDurationMs = songDurationMs,
            syncedLines = syncedLines,
            coverBmp = coverBmp,
            estimatedBpm = rhythm.estimatedBpm,
        )
        val pal = world.palette
        val dna = world.dna

        // 3. Format synced lyrics into this song's procedurally chosen programming language
        val codeLines = kineticEngine.ensureCodeLines(syncedLines, slug, world.language, world.seed)
        val activeIdx = kineticEngine.findActiveLineIndex(codeLines, songPosMs)

        // 4. Render this song's unique animated procedural backdrop
        val lighting = coding.lightingIntensity.coerceIn(0f, 1.35f)
        generativeEngine.drawProceduralBackdrop(canvas, wf, hf, world, rhythm, tSec, lighting)

        // World typography metrics (adaptive for 9:16, 1:1, and 16:9)
        val baseFontPx = (minDim * 0.064f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(16f, 88f)
        val lineStepY = (baseFontPx * coding.lineSpacing.coerceIn(1.05f, 1.75f) * 1.24f).coerceAtLeast(baseFontPx * 1.40f)
        val indentUnitPx = baseFontPx * 0.60f

        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        textPaint.letterSpacing = 0.01f

        // 5. Continuous sub-pixel cursor & spring-damped 3D camera modulated by song DNA
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val cursor = if (activeIdx in codeLines.indices) {
            kineticEngine.computeContinuousCursor(codeLines[activeIdx], songPosMs, indentUnitPx, typingBoost, textPaint)
        } else {
            CodingKineticEngine.CursorSnapshot(indentUnitPx * 2f, false, 0f)
        }

        val cam = kineticEngine.solveCamera(
            codeLines = codeLines,
            activeIdx = activeIdx,
            songPosMs = songPosMs,
            cursor = cursor,
            lineStepY = lineStepY,
            indentUnitPx = indentUnitPx,
            baseFontPx = baseFontPx,
            wf = wf,
            hf = hf,
            coding = coding,
            rhythm = rhythm,
            textPaint = textPaint,
            dna = dna,
        )

        val focusScreenX = wf * (0.48f + coding.lyricsOffsetX * 0.72f + coding.panelOffsetX * 0.50f)
        val focusScreenY = hf * (0.52f + coding.lyricsOffsetY * 0.72f + coding.panelOffsetY * 0.50f)

        // 6. Real 3D Perspective Camera Projection
        canvas.save()
        camera3D.save()
        camera3D.setLocation(0f, 0f, -18f)
        camera3D.rotateX(cam.pitch3D)
        camera3D.rotateY(cam.yaw3D)
        camera3D.rotateZ(-cam.roll3D)
        matrix3D.reset()
        camera3D.getMatrix(matrix3D)
        camera3D.restore()

        matrix3D.preScale(cam.zoom, cam.zoom)
        matrix3D.postTranslate(focusScreenX, focusScreenY)
        canvas.concat(matrix3D)
        canvas.translate(-cam.targetX, -cam.targetY)

        val worldLeft = -wf * 0.80f
        val worldRight = wf * 2.8f
        val headerRowY = -lineStepY * 1.15f

        // 7. Editor Top Chrome tailored to this song's EditorChromeStyle
        drawGenerativeTopChrome(
            canvas = canvas,
            left = -baseFontPx * 1.85f,
            topY = headerRowY - lineStepY * 2.35f,
            width = wf * 1.75f,
            baseFontPx = baseFontPx,
            slug = slug,
            world = world,
            bpm = rhythm.estimatedBpm.roundToInt(),
            monoBold = monoBold,
            monoReg = monoReg,
        )

        // 8. Language-authentic Function Header
        drawLanguageHeaderLine(
            canvas = canvas,
            x = 0f,
            baselineY = headerRowY,
            slug = slug,
            typeName = typeName,
            baseFontPx = baseFontPx,
            codeFace = codeFace,
            world = world,
            alpha = if (activeIdx <= 2) 0.88f else 0.34f,
        )

        // 9. Visible Code Lines with Per-Song Generative Syntax, Gutter, FX & Cursor
        val minVisibleRow = (activeIdx - 6).coerceAtLeast(0)
        val maxVisibleRow = (activeIdx + 1).coerceAtMost(codeLines.lastIndex)
        val activeLineStartMs = if (activeIdx in codeLines.indices) codeLines[activeIdx].startMs else 0L

        for (row in minVisibleRow..maxVisibleRow) {
            val cl = codeLines[row]
            val rowY = row * lineStepY
            val isCurrent = row == activeIdx
            val isFuture = row > activeIdx
            if (isFuture && songPosMs < cl.startMs) continue

            val lineStartX = cl.indentSpaces * indentUnitPx

            // Active line atmospheric highlight strip tinted by song palette
            if (isCurrent) {
                val barTop = rowY - baseFontPx * 0.96f
                val barBot = rowY + baseFontPx * 0.36f
                val panelAlpha = coding.panelAlpha.coerceIn(0.30f, 1.0f)
                fillPaint.shader = LinearGradient(
                    worldLeft, barTop, worldRight, barTop,
                    intArrayOf(
                        Gfx.withAlpha(pal.bgDeep, panelAlpha * 0.55f),
                        Gfx.withAlpha(pal.highlightBand, panelAlpha * (0.86f + 0.08f * rhythm.beatPulse)),
                        Gfx.withAlpha(blendRgb(pal.bgDeep, pal.accentSecondary, 0.14f), panelAlpha * 0.50f),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(worldLeft, barTop, worldRight, barBot, fillPaint)
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.34f + 0.20f * rhythm.beatPulse)
                canvas.drawRect(worldLeft, barTop, worldRight, barTop + 1.5f, fillPaint)
            }

            // Generative Gutter (Decimal 01 / Hex 0x / Tilde Vim / Pipe Bar)
            drawGenerativeGutter(canvas, row, rowY, isCurrent, baseFontPx, world, monoReg)

            val rowAlpha = if (isCurrent) {
                1.0f
            } else {
                kineticEngine.computePastLineAlpha(
                    row = row,
                    activeIdx = activeIdx,
                    activeLineStartMs = activeLineStartMs,
                    songPosMs = songPosMs,
                    exitDurationMs = dna.exitMs,
                )
            }
            if (rowAlpha <= 0.02f) continue

            if (isCurrent) {
                // Optional Glossy OLED Mirror Reflection from song DNA
                if (dna.mirrorReflectionAlpha > 0.02f) {
                    drawActiveLineMirrorReflection(
                        canvas, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, coding, world, rhythm,
                    )
                }

                // Active code line with per-character generative silk kinetics & optical FX
                drawGenerativeCodeLine(
                    canvas, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, rowAlpha, true, coding, world, rhythm,
                )

                // Optional inline developer mood/bpm comment on right side of line
                if (world.showInlineComments && cl.segments.isNotEmpty()) {
                    val lastSegEnd = cl.segments.last().endMs
                    if (songPosMs >= lastSegEnd - 120L) {
                        val cAlpha = ((songPosMs - (lastSegEnd - 120L)) / 240f).coerceIn(0f, 0.58f)
                        uiPaint.typeface = monoReg
                        uiPaint.textSize = baseFontPx * 0.52f
                        uiPaint.color = Gfx.withAlpha(pal.operatorColor, cAlpha)
                        uiPaint.clearShadowLayer()
                        val commentTxt = "  ${world.language.commentPrefix} ${world.mood.moodLabel.lowercase()} · ${rhythm.estimatedBpm.roundToInt()}bpm"
                        canvas.drawText(commentTxt, cursor.worldX + baseFontPx * 0.55f, rowY - baseFontPx * 0.08f, uiPaint)
                    }
                }

                // Generative Typing Cursor (4 distinct styles)
                drawGenerativeCursor(canvas, cursor, rowY, baseFontPx, coding, world, rhythm, tSec)
            } else {
                drawGenerativeCodeLine(
                    canvas, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, rowAlpha, false, coding, world, rhythm,
                )
            }
        }

        // 10. Optional Bottom Terminal / Status Strip tailored to this song's language & chrome
        if (world.showBottomTerminal) {
            val terminalTopY = (max(activeIdx, 0) + 3.05f) * lineStepY
            drawGenerativeBottomTerminal(
                canvas = canvas,
                left = -baseFontPx * 1.85f,
                topY = terminalTopY,
                width = wf * 1.75f,
                baseFontPx = baseFontPx,
                slug = slug,
                activeRowNum = (activeIdx + 2).coerceAtLeast(1),
                bpm = rhythm.estimatedBpm.roundToInt(),
                world = world,
                monoBold = monoBold,
                monoReg = monoReg,
            )
        }

        canvas.restore() // End 3D perspective camera transform

        // 11. Subtle Viewport-Locked Ambient Dust / Floating Hint (varies per song)
        if (dna.stardustStrength > 0.05f && lighting > 0.05f) {
            drawAmbientStardust(canvas, wf, hf, minDim, world, rhythm, tSec, lighting)
        }

        // 12. Cinematic Studio Edge Vignette
        drawStudioVignette(canvas, wf, hf, lighting, pal.bgDeep)
    }

    private fun drawGenerativeCodeLine(
        canvas: Canvas,
        line: CodingKineticEngine.CodeLine,
        songPosMs: Long,
        startX: Float,
        baselineY: Float,
        baseFontPx: Float,
        codeFace: Typeface,
        rowAlpha: Float,
        liveTyping: Boolean,
        coding: TypographyCodingConfig,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
    ) {
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        textPaint.letterSpacing = 0.01f
        val pal = world.palette
        val dna = world.dna
        val glowStrength = coding.glowIntensity.coerceIn(0f, 1.2f)
        val baseGlowR = (baseFontPx * 0.30f * glowStrength).coerceAtMost(24f)

        var x = startX
        for (i in line.segments.indices) {
            val seg = line.segments[i]
            if (liveTyping && songPosMs < seg.startMs) break

            val isCurrentSeg = liveTyping && (i == line.segments.lastIndex || songPosMs < line.segments[i + 1].startMs)
            val segBaseColor = resolveGenerativeSegmentColor(seg, pal)
            val segStartX = x
            val len = seg.text.length
            var visibleWidth = 0f

            // Optional frosted glass pill behind the active singing word
            if (isCurrentSeg && dna.glassPillStrength > 0.05f && seg.text.length >= 2) {
                val segW = textPaint.measureText(seg.text)
                val padX = baseFontPx * 0.16f
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(pal.accentPrimary, dna.glassPillStrength * 0.22f * rowAlpha)
                canvas.drawRoundRect(
                    segStartX - padX,
                    baselineY - baseFontPx * 0.88f,
                    segStartX + segW + padX,
                    baselineY + baseFontPx * 0.22f,
                    baseFontPx * 0.18f,
                    baseFontPx * 0.18f,
                    fillPaint,
                )
            }

            for (c in 0 until len) {
                val g = kineticEngine.evaluateGlyphMotion(
                    seg = seg,
                    charIndex = c,
                    totalChars = len,
                    isCurrentSeg = isCurrentSeg,
                    songPosMs = songPosMs,
                    baseFontPx = baseFontPx,
                    coding = coding,
                    rhythm = rhythm,
                    liveTyping = liveTyping,
                    dna = dna,
                )
                val chW = textPaint.measureText(seg.text, c, c + 1)
                if (g.alpha <= 0.01f) break

                val glyphAlpha = (g.alpha * rowAlpha).coerceIn(0f, 1f)
                val glyphColor = blendRgb(segBaseColor, Color.WHITE, g.flareMix)
                val cx = x + g.offsetX
                val cy = baselineY + g.offsetY

                // Optional Ghost Echo trail on active line
                if (isCurrentSeg && dna.ghostEchoStrength > 0.04f && g.flareMix > 0.05f) {
                    textPaint.clearShadowLayer()
                    textPaint.color = Gfx.withAlpha(pal.accentSecondary, glyphAlpha * dna.ghostEchoStrength * g.flareMix)
                    canvas.drawText(seg.text, c, c + 1, cx - baseFontPx * 0.06f, cy - baseFontPx * 0.05f, textPaint)
                }

                // Optional subtle Chromatic Beat Split on strong beat pulses
                if (isCurrentSeg && dna.chromaticBeatStrength > 0.08f && rhythm.beatPulse > 0.35f) {
                    val splitDx = baseFontPx * 0.032f * rhythm.beatPulse * dna.chromaticBeatStrength
                    textPaint.clearShadowLayer()
                    textPaint.color = Gfx.withAlpha(pal.accentPrimary, glyphAlpha * 0.36f)
                    canvas.drawText(seg.text, c, c + 1, cx - splitDx, cy, textPaint)
                    textPaint.color = Gfx.withAlpha(pal.accentSecondary, glyphAlpha * 0.36f)
                    canvas.drawText(seg.text, c, c + 1, cx + splitDx, cy, textPaint)
                }

                // Main crisp OLED glyph
                textPaint.style = Paint.Style.FILL
                textPaint.color = Gfx.withAlpha(glyphColor, glyphAlpha)
                if (baseGlowR > 0.7f && glyphAlpha > 0.12f) {
                    val gRad = baseGlowR * (if (isCurrentSeg) 1.0f + 0.35f * g.flareMix else 0.62f)
                    val gAlpha = ((if (isCurrentSeg) 0.74f else 0.34f) + 0.22f * g.flareMix) * glowStrength * glyphAlpha
                    textPaint.setShadowLayer(
                        gRad.coerceAtMost(24f),
                        0f,
                        baseFontPx * 0.03f,
                        Gfx.withAlpha(glyphColor, gAlpha.coerceIn(0f, 0.90f)),
                    )
                } else {
                    textPaint.clearShadowLayer()
                }

                if (abs(g.scale - 1f) > 0.004f) {
                    canvas.save()
                    canvas.scale(g.scale, g.scale, cx + chW * 0.5f, cy - baseFontPx * 0.34f)
                    canvas.drawText(seg.text, c, c + 1, cx, cy, textPaint)
                    canvas.restore()
                } else {
                    canvas.drawText(seg.text, c, c + 1, cx, cy, textPaint)
                }

                x += chW
                visibleWidth += chW
            }

            if (seg.isError && visibleWidth > 6f) {
                drawWavyErrorSquiggle(
                    canvas, segStartX, baselineY + baseFontPx * 0.14f, visibleWidth,
                    Gfx.withAlpha(pal.errorColor, rowAlpha * 0.92f), baseFontPx,
                )
            }
        }
        textPaint.clearShadowLayer()
    }

    private fun drawActiveLineMirrorReflection(
        canvas: Canvas,
        line: CodingKineticEngine.CodeLine,
        songPosMs: Long,
        startX: Float,
        baselineY: Float,
        baseFontPx: Float,
        codeFace: Typeface,
        coding: TypographyCodingConfig,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
    ) {
        val reflectAlpha = (world.dna.mirrorReflectionAlpha * (0.75f + 0.35f * coding.glowIntensity.coerceIn(0f, 1f)))
            .coerceIn(0.08f, 0.28f)
        val mirrorAxisY = baselineY + baseFontPx * 0.28f

        canvas.save()
        canvas.translate(0f, mirrorAxisY)
        canvas.scale(1f, -0.78f)
        canvas.translate(0f, -baselineY)
        drawGenerativeCodeLine(
            canvas, line, songPosMs, startX, baselineY, baseFontPx, codeFace, reflectAlpha, true, coding, world, rhythm,
        )
        canvas.restore()

        val fadeCol = world.palette.bgDeep
        fillPaint.shader = LinearGradient(
            0f, mirrorAxisY, 0f, mirrorAxisY + baseFontPx * 0.96f,
            intArrayOf(Gfx.withAlpha(fadeCol, 0.15f), Gfx.withAlpha(fadeCol, 0.80f), fadeCol),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(startX - baseFontPx * 2f, mirrorAxisY, startX + baseFontPx * 38f, mirrorAxisY + baseFontPx * 1.08f, fillPaint)
        fillPaint.shader = null
    }

    private fun drawGenerativeGutter(
        canvas: Canvas,
        row: Int,
        rowY: Float,
        isCurrent: Boolean,
        baseFontPx: Float,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        monoReg: Typeface,
    ) {
        val pal = world.palette
        val gutterX = -baseFontPx * 1.48f

        // Accent gutter bar
        fillPaint.shader = null
        fillPaint.color = Gfx.withAlpha(
            if (isCurrent) pal.accentPrimary else pal.accentSecondary,
            if (isCurrent) 0.84f else 0.22f,
        )
        val barW = if (world.gutter == CodingGenerativeEngine.GutterStyle.PIPE_BAR) baseFontPx * 0.14f else baseFontPx * 0.09f
        canvas.drawRect(
            gutterX + baseFontPx * 0.86f,
            rowY - baseFontPx * 0.86f,
            gutterX + baseFontPx * 0.86f + barW,
            rowY + baseFontPx * 0.26f,
            fillPaint,
        )

        uiPaint.typeface = monoReg
        uiPaint.textSize = baseFontPx * 0.44f
        uiPaint.color = if (isCurrent) Gfx.withAlpha(pal.cursorColor, 0.78f) else 0x387A8BA8
        uiPaint.clearShadowLayer()
        val label = when (world.gutter) {
            CodingGenerativeEngine.GutterStyle.DECIMAL_01 -> String.format("%02d", (row + 2).coerceAtMost(99))
            CodingGenerativeEngine.GutterStyle.HEX_0X -> String.format("0x%02X", (row + 2).coerceAtMost(255))
            CodingGenerativeEngine.GutterStyle.TILDE_VIM -> if (isCurrent) "▶" else "~"
            CodingGenerativeEngine.GutterStyle.PIPE_BAR -> if (isCurrent) "│${row + 1}" else "│"
        }
        canvas.drawText(label, gutterX, rowY - baseFontPx * 0.12f, uiPaint)
    }

    private fun drawGenerativeCursor(
        canvas: Canvas,
        cursor: CodingKineticEngine.CursorSnapshot,
        baselineY: Float,
        baseFontPx: Float,
        coding: TypographyCodingConfig,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        tSec: Float,
    ) {
        val pal = world.palette
        val cursorColor = if (cursor.isError) pal.errorColor else pal.cursorColor
        val topY = baselineY - baseFontPx * 0.88f
        val botY = baselineY + baseFontPx * 0.18f
        val glowStrength = (0.48f + 0.52f * coding.glowIntensity.coerceIn(0f, 1f)) * (1f + 0.20f * rhythm.beatPulse)

        // Halo glow behind cursor
        val haloR = baseFontPx * (0.78f + 0.14f * rhythm.beatPulse)
        fillPaint.shader = RadialGradient(
            cursor.worldX + baseFontPx * 0.10f, (topY + botY) * 0.5f, haloR,
            intArrayOf(Gfx.withAlpha(cursorColor, (0.52f * glowStrength).coerceAtMost(0.84f)), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cursor.worldX + baseFontPx * 0.10f, (topY + botY) * 0.5f, haloR, fillPaint)
        fillPaint.shader = null

        val pulseAlpha = 0.78f + 0.22f * (sin(tSec * 6.5f) * 0.5f + 0.5f)

        when (world.dna.cursorStyle) {
            CodingGenerativeEngine.CursorStyle.GLOW_BAR -> {
                val pipeW = max(3f, baseFontPx * 0.092f)
                if (cursor.jumpTrailDx > 2f) {
                    for (g in 1..4) {
                        val gx = cursor.worldX - cursor.jumpTrailDx * (g * 0.25f)
                        fillPaint.color = Gfx.withAlpha(cursorColor, (0.32f - g * 0.07f).coerceAtLeast(0.04f))
                        canvas.drawRoundRect(gx, topY, gx + pipeW, botY, pipeW * 0.4f, pipeW * 0.4f, fillPaint)
                    }
                }
                fillPaint.color = Gfx.withAlpha(cursorColor, pulseAlpha)
                canvas.drawRoundRect(cursor.worldX + 2f, topY, cursor.worldX + 2f + pipeW, botY, pipeW * 0.45f, pipeW * 0.45f, fillPaint)
            }

            CodingGenerativeEngine.CursorStyle.SOFT_BLOCK -> {
                val blockW = baseFontPx * 0.48f
                fillPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.34f * pulseAlpha)
                canvas.drawRoundRect(cursor.worldX + 2f, topY, cursor.worldX + 2f + blockW, botY, baseFontPx * 0.10f, baseFontPx * 0.10f, fillPaint)
                strokePaint.color = Gfx.withAlpha(cursorColor, 0.88f * pulseAlpha)
                strokePaint.strokeWidth = max(1.6f, baseFontPx * 0.04f)
                canvas.drawRoundRect(cursor.worldX + 2f, topY, cursor.worldX + 2f + blockW, botY, baseFontPx * 0.10f, baseFontPx * 0.10f, strokePaint)
            }

            CodingGenerativeEngine.CursorStyle.NEON_UNDERLINE -> {
                val uW = baseFontPx * 0.54f
                val uH = max(3f, baseFontPx * 0.095f)
                fillPaint.color = Gfx.withAlpha(cursorColor, pulseAlpha)
                canvas.drawRoundRect(cursor.worldX + 2f, botY - uH, cursor.worldX + 2f + uW, botY + 1f, uH * 0.5f, uH * 0.5f, fillPaint)
            }

            CodingGenerativeEngine.CursorStyle.LASER_BEAM -> {
                val pipeW = max(2.6f, baseFontPx * 0.075f)
                // Vertical subtle laser accent extending slightly above & below line
                fillPaint.shader = LinearGradient(
                    cursor.worldX, topY - baseFontPx * 0.45f, cursor.worldX, botY + baseFontPx * 0.45f,
                    intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(pal.accentPrimary, 0.90f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(cursor.worldX + 2f, topY - baseFontPx * 0.45f, cursor.worldX + 2f + pipeW, botY + baseFontPx * 0.45f, fillPaint)
                fillPaint.shader = null
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(cursor.worldX + 2f, topY, cursor.worldX + 2f + pipeW, botY, pipeW * 0.4f, pipeW * 0.4f, fillPaint)
            }
        }
    }

    private fun drawGenerativeTopChrome(
        canvas: Canvas,
        left: Float,
        topY: Float,
        width: Float,
        baseFontPx: Float,
        slug: String,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        bpm: Int,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val pal = world.palette
        val lang = world.language
        val tabH = baseFontPx * 0.96f
        val font = baseFontPx * 0.38f
        uiPaint.clearShadowLayer()
        uiPaint.textSize = font

        when (world.chrome) {
            CodingGenerativeEngine.EditorChromeStyle.MAC_GLASS_WINDOW -> {
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(pal.bgMid, 0.84f)
                canvas.drawRoundRect(left, topY, left + width, topY + tabH, font * 0.7f, font * 0.7f, fillPaint)
                // macOS traffic-light dots
                val dotY = topY + tabH * 0.50f
                val dotR = font * 0.32f
                val dotStart = left + font * 1.4f
                fillPaint.color = 0xFFFF5F56.toInt()
                canvas.drawCircle(dotStart, dotY, dotR, fillPaint)
                fillPaint.color = 0xFFFFBD2E.toInt()
                canvas.drawCircle(dotStart + dotR * 3.1f, dotY, dotR, fillPaint)
                fillPaint.color = 0xFF27C93F.toInt()
                canvas.drawCircle(dotStart + dotR * 6.2f, dotY, dotR, fillPaint)

                uiPaint.typeface = monoBold
                uiPaint.color = 0xDDFFFFFF.toInt()
                canvas.drawText("$slug.${lang.ext}", dotStart + dotR * 10.5f, topY + tabH * 0.65f, uiPaint)
            }

            CodingGenerativeEngine.EditorChromeStyle.VSCODE_TABS -> {
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(pal.bgDeep, 0.88f)
                canvas.drawRect(left, topY, left + width, topY + tabH, fillPaint)
                val activeTabW = font * (slug.length + lang.ext.length + 5.2f)
                fillPaint.color = Gfx.withAlpha(pal.highlightBand, 0.92f)
                canvas.drawRect(left, topY, left + activeTabW, topY + tabH, fillPaint)
                fillPaint.color = pal.accentPrimary
                canvas.drawRect(left, topY, left + activeTabW, topY + 2.4f, fillPaint)

                uiPaint.typeface = monoBold
                uiPaint.color = 0xEEFFFFFF.toInt()
                canvas.drawText("$slug.${lang.ext}", left + font * 1.3f, topY + tabH * 0.65f, uiPaint)

                uiPaint.typeface = monoReg
                uiPaint.color = 0x66B0C4DE
                canvas.drawText("audio.${lang.ext}    lyrics.lrc", left + activeTabW + font * 1.4f, topY + tabH * 0.65f, uiPaint)
            }

            CodingGenerativeEngine.EditorChromeStyle.NEOVIM_STATUSLINE -> {
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(pal.bgMid, 0.85f)
                canvas.drawRect(left, topY, left + width, topY + tabH * 0.88f, fillPaint)
                val badgeW = font * 5.6f
                fillPaint.color = pal.accentPrimary
                canvas.drawRect(left, topY, left + badgeW, topY + tabH * 0.88f, fillPaint)
                uiPaint.typeface = monoBold
                uiPaint.color = pal.bgDeep
                canvas.drawText("INSERT", left + font * 0.85f, topY + tabH * 0.58f, uiPaint)

                uiPaint.color = 0xDDFFFFFF.toInt()
                canvas.drawText("  $slug.${lang.ext}  [utf-8 · ${lang.displayName} · ${bpm}bpm]", left + badgeW + font * 0.6f, topY + tabH * 0.58f, uiPaint)
            }

            CodingGenerativeEngine.EditorChromeStyle.TERMINAL_MINIMAL -> {
                uiPaint.typeface = monoBold
                uiPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.86f)
                canvas.drawText("❯ valora@${slug}", left + font * 1.2f, topY + tabH * 0.64f, uiPaint)
                val pw = uiPaint.measureText("❯ valora@${slug}")
                uiPaint.typeface = monoReg
                uiPaint.color = 0xAAFFFFFF.toInt()
                canvas.drawText("  ${lang.runCmd}", left + font * 1.2f + pw, topY + tabH * 0.64f, uiPaint)
            }

            CodingGenerativeEngine.EditorChromeStyle.BORDERLESS_MACRO_OLED -> {
                uiPaint.typeface = monoReg
                uiPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.65f)
                canvas.drawText("src / $slug.${lang.ext}  ·  ${world.summaryBadge}", left + font * 1.2f, topY + tabH * 0.68f, uiPaint)
            }
        }
    }

    private fun drawLanguageHeaderLine(
        canvas: Canvas,
        x: Float,
        baselineY: Float,
        slug: String,
        typeName: String,
        baseFontPx: Float,
        codeFace: Typeface,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        alpha: Float,
    ) {
        val pal = world.palette
        val lang = world.language
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx * 0.94f
        textPaint.clearShadowLayer()

        val parts: List<Pair<String, Int>> = when (lang) {
            CodingGenerativeEngine.CodeLanguage.PYTHON -> listOf(
                "${lang.fnKeyword} " to pal.keywordColor,
                slug to pal.functionColor,
                "() -> " to pal.operatorColor,
                typeName to pal.typeColor,
                ":" to pal.operatorColor,
            )
            CodingGenerativeEngine.CodeLanguage.ELIXIR -> listOf(
                "${lang.fnKeyword} " to pal.keywordColor,
                slug to pal.functionColor,
                "() " to pal.operatorColor,
                "do" to pal.keywordColor,
            )
            CodingGenerativeEngine.CodeLanguage.GO -> listOf(
                "${lang.fnKeyword} " to pal.keywordColor,
                slug to pal.functionColor,
                "() " to pal.operatorColor,
                typeName to pal.typeColor,
                " {" to pal.operatorColor,
            )
            CodingGenerativeEngine.CodeLanguage.GLSL -> listOf(
                "${lang.fnKeyword} " to pal.typeColor,
                slug to pal.functionColor,
                "(float t) {" to pal.operatorColor,
            )
            else -> listOf(
                "${lang.fnKeyword} " to pal.keywordColor,
                slug to pal.functionColor,
                "() -> " to pal.operatorColor,
                typeName to pal.typeColor,
                " {" to pal.operatorColor,
            )
        }

        var cx = x
        for ((str, col) in parts) {
            textPaint.color = Gfx.withAlpha(col, alpha)
            canvas.drawText(str, cx, baselineY, textPaint)
            cx += textPaint.measureText(str)
        }
    }

    private fun drawGenerativeBottomTerminal(
        canvas: Canvas,
        left: Float,
        topY: Float,
        width: Float,
        baseFontPx: Float,
        slug: String,
        activeRowNum: Int,
        bpm: Int,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val pal = world.palette
        val lang = world.language
        val font = baseFontPx * 0.35f
        fillPaint.shader = null
        fillPaint.color = Gfx.withAlpha(pal.bgDeep, 0.82f)
        canvas.drawRect(left, topY, left + width, topY + baseFontPx * 3.4f, fillPaint)
        fillPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.24f)
        canvas.drawRect(left, topY, left + width, topY + 1.4f, fillPaint)

        uiPaint.clearShadowLayer()
        uiPaint.textSize = font
        uiPaint.typeface = monoBold
        uiPaint.color = 0xCCFFFFFF.toInt()
        canvas.drawText("TERMINAL", left + font * 1.4f, topY + font * 1.5f, uiPaint)
        uiPaint.typeface = monoReg
        uiPaint.color = Gfx.withAlpha(pal.accentPrimary, 0.72f)
        canvas.drawText("   ${world.summaryBadge}   ·   ${bpm} BPM", left + font * 7.8f, topY + font * 1.5f, uiPaint)

        val cmdY = topY + font * 3.2f
        uiPaint.color = Gfx.withAlpha(pal.typeColor, 0.80f)
        val prompt = "valora/$slug $ "
        canvas.drawText(prompt, left + font * 1.4f, cmdY, uiPaint)
        val promptW = uiPaint.measureText(prompt)
        uiPaint.color = 0xB8FFFFFF.toInt()
        canvas.drawText(lang.runCmd, left + font * 1.4f + promptW, cmdY, uiPaint)

        uiPaint.color = 0x8094A8C8.toInt()
        canvas.drawText("   Streaming src/$slug.${lang.ext}:$activeRowNum — generative sync active", left + font * 1.4f, cmdY + font * 1.5f, uiPaint)
    }

    private fun drawAmbientStardust(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        minDim: Float,
        world: CodingGenerativeEngine.GenerativeCodingWorld,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        tSec: Float,
        lighting: Float,
    ) {
        val count = 14
        val strength = world.dna.stardustStrength * lighting
        for (i in 0 until count) {
            val h1 = fract(sin((i + 1) * 12.9898f + (world.seed and 0xFF).toFloat()) * 43758.545f)
            val h2 = fract(sin((i + 1) * 78.233f + ((world.seed ushr 8) and 0xFF).toFloat()) * 24634.634f)
            val px = wf * h1 + sin(tSec * (0.45f + h2 * 0.6f) + i) * minDim * 0.04f
            val py = (hf * h2 - tSec * (14f + h1 * 22f) + hf * 12f) % hf
            val r = max(1.2f, minDim * (0.0024f + h2 * 0.0028f) * (1f + rhythm.beatPulse * 0.25f))
            val alpha = (0.20f + 0.35f * (sin(tSec * 2.0f + i) * 0.5f + 0.5f)) * strength
            fillPaint.shader = null
            fillPaint.color = Gfx.withAlpha(
                if (i % 2 == 0) world.palette.accentPrimary else world.palette.accentSecondary,
                alpha.coerceIn(0f, 0.65f),
            )
            canvas.drawCircle(px, py, r, fillPaint)
        }
    }

    private fun drawWavyErrorSquiggle(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        color: Int,
        baseFontPx: Float,
    ) {
        strokePaint.shader = null
        strokePaint.color = color
        strokePaint.strokeWidth = max(1.6f, baseFontPx * 0.045f)
        val step = max(4.5f, baseFontPx * 0.14f)
        val amp = max(1.6f, baseFontPx * 0.052f)
        wavyPath.reset()
        wavyPath.moveTo(x, y)
        var cx = x
        var up = true
        while (cx < x + width) {
            val nx = min(cx + step, x + width)
            wavyPath.lineTo(nx, if (up) y - amp else y + amp)
            up = !up
            cx = nx
        }
        canvas.drawPath(wavyPath, strokePaint)
    }

    private fun drawStudioVignette(canvas: Canvas, wf: Float, hf: Float, lighting: Float, bgDeep: Int) {
        val edgeDark = (0.86f - 0.12f * lighting).coerceIn(0.64f, 0.90f)
        bgPaint.shader = RadialGradient(
            wf * 0.50f, hf * 0.50f, max(wf, hf) * 0.68f,
            intArrayOf(
                Color.TRANSPARENT,
                Gfx.withAlpha(bgDeep, 0.26f),
                Gfx.withAlpha(0xFF000000.toInt(), edgeDark),
            ),
            floatArrayOf(0.32f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null
    }

    private fun resolveGenerativeSegmentColor(
        seg: CodingKineticEngine.CodeSegment,
        pal: CodingGenerativeEngine.GenerativePalette,
    ): Int = when {
        seg.isError -> pal.errorColor
        seg.role == CodingKineticEngine.ROLE_ORANGE -> pal.stringColor
        seg.role == CodingKineticEngine.ROLE_PURPLE -> pal.keywordColor
        seg.role == CodingKineticEngine.ROLE_TEAL -> pal.typeColor
        seg.role == CodingKineticEngine.ROLE_CYAN -> pal.functionColor
        seg.role == CodingKineticEngine.ROLE_GOLD -> pal.operatorColor
        else -> pal.errorColor
    }

    private fun findRawActiveLineIndex(lines: List<SyncedLyricLine>, songPosMs: Long): Int {
        if (lines.isEmpty()) return -1
        var best = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= songPosMs) best = i else break
        }
        return best
    }

    private fun ensureTypefaces(context: Context, font: StudioFont, weight: Int) {
        if (cachedFont == font && cachedFontWeight == weight && cachedCodeFace != null) return
        cachedFont = font
        cachedFontWeight = weight
        cachedCodeFace = runCatching {
            val base = when {
                font == StudioFont.MONO -> Typeface.MONOSPACE
                font.resName.isNotEmpty() -> {
                    val id = context.resources.getIdentifier(font.resName, "font", context.packageName)
                    if (id != 0) androidx.core.content.res.ResourcesCompat.getFont(context, id) else null
                }
                else -> null
            } ?: Typeface.MONOSPACE
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                Typeface.create(base, weight.coerceIn(300, 900), font.italic)
            } else {
                val style = when {
                    weight >= 600 && font.italic -> Typeface.BOLD_ITALIC
                    weight >= 600 -> Typeface.BOLD
                    font.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                Typeface.create(base, style)
            }
        }.getOrElse { Typeface.MONOSPACE }

        cachedMonoBold = if (android.os.Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.MONOSPACE, 700, false)
        } else {
            Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        cachedMonoReg = Typeface.MONOSPACE
    }

    private fun buildSlug(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "valora_track" }.take(20)

    private fun buildPascalType(raw: String): String {
        val parts = raw.split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "ValoraTrack"
        return parts.take(3).joinToString("") { it.lowercase().replaceFirstChar { ch -> ch.uppercaseChar() } }
    }

    private fun blendRgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun fract(v: Float): Float = v - kotlin.math.floor(v)
}
