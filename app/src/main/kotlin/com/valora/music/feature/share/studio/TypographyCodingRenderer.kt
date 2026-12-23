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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-Rebuild 3D Perspective OLED Typography Coding Rendering Pipeline.
 *
 * Cleanly separated architecture:
 * - [CodingRhythmAnalyzer]: beat/tempo/vocal/climax/transition musical analysis
 * - [CodingKineticEngine]: Rust AST formatting, critically-damped spring camera solver,
 *   continuous sub-pixel cursor tracking, and per-character/per-word kinetic physics
 * - [TypographyCodingRenderer]: zero-allocation-hot-path Android Canvas 3D perspective renderer
 *   (`android.graphics.Camera` + `Matrix`) with OLED bloom, glossy mirror reflection, wavy error
 *   squiggles, selection highlight boxes, editor chrome, and bottom `cargo run` terminal.
 */
internal class TypographyCodingRenderer {

    private val rhythmAnalyzer = CodingRhythmAnalyzer()
    private val kineticEngine = CodingKineticEngine()

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(sharpFlags)
    private val uiPaint = TextPaint(sharpFlags)
    private val wavyPath = Path()

    // Reusable 3D perspective camera & matrix (zero per-frame allocations)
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
        val theme = coding.syntaxTheme
        val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtLeast(0L)

        ensureTypefaces(context, coding.font, coding.fontWeight)
        val codeFace = cachedCodeFace ?: Typeface.MONOSPACE
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val slug = buildSlug(title)
        val typeName = buildPascalType(artist.ifBlank { title })

        // 1. Format & sync lyrics into Rust AST code lines
        val codeLines = kineticEngine.ensureCodeLines(syncedLines, slug)
        val activeIdx = kineticEngine.findActiveLineIndex(codeLines, songPosMs)

        // 2. Analyze musical beat, tempo, vocal energy, climax & transitions
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = activeIdx,
            songPosMs = songPosMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )

        // 3. Pitch-Black OLED Backdrop + Beat-Reactive Center Spotlight
        canvas.drawColor(0xFF010205.toInt())
        val lighting = coding.lightingIntensity.coerceIn(0f, 1.3f)
        if (lighting > 0.02f) {
            val spotAlpha = ((0.50f + 0.16f * rhythm.beatPulse + 0.10f * rhythm.vocalIntensity) * lighting).coerceAtMost(0.82f)
            bgPaint.shader = RadialGradient(
                wf * 0.52f,
                hf * 0.50f,
                max(wf, hf) * 0.62f,
                intArrayOf(
                    Gfx.withAlpha(0xFF101728.toInt(), spotAlpha),
                    Gfx.withAlpha(0xFF05070D.toInt(), 0.38f),
                    0xFF000000.toInt(),
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
            bgPaint.shader = null
        }

        // World typography metrics (adaptive for 9:16, 1:1, and 16:9)
        val baseFontPx = (minDim * 0.072f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(18f, 96f)
        val lineStepY = (baseFontPx * coding.lineSpacing.coerceIn(1.05f, 1.75f) * 1.18f).coerceAtLeast(baseFontPx * 1.35f)
        val indentUnitPx = baseFontPx * 0.60f

        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx

        // 4. Compute continuous sub-pixel cursor position & spring-damped 3D camera state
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
        )

        val focusScreenX = wf * (0.54f + coding.lyricsOffsetX * 0.72f + coding.panelOffsetX * 0.50f)
        val focusScreenY = hf * (0.51f + coding.lyricsOffsetY * 0.72f + coding.panelOffsetY * 0.50f)

        // 5. Apply Real 3D Perspective Camera Projection (`android.graphics.Camera`)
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

        val worldLeft = -wf * 0.75f
        val worldRight = wf * 2.8f
        val headerRowY = -lineStepY * 1.15f

        // 6. Editor Top Chrome (Tab `<slug>.rs ●` + Breadcrumb)
        drawEditorTopChrome(
            canvas = canvas,
            left = -baseFontPx * 1.85f,
            topY = headerRowY - lineStepY * 2.35f,
            width = wf * 1.7f,
            baseFontPx = baseFontPx,
            slug = slug,
            monoBold = monoBold,
            monoReg = monoReg,
            theme = theme,
        )

        // 7. Rust Function Header (`fn <slug>() -> <Type> {`)
        drawFunctionHeaderLine(
            canvas = canvas,
            x = 0f,
            baselineY = headerRowY,
            slug = slug,
            typeName = typeName,
            baseFontPx = baseFontPx,
            codeFace = codeFace,
            alpha = if (activeIdx <= 2) 0.86f else 0.36f,
        )

        // 8. Visible Code Lines with Smooth Depth-Faded Exit & Per-Character Kinetic Typing
        val minVisibleRow = (activeIdx - 6).coerceAtLeast(0)
        val maxVisibleRow = (activeIdx + 1).coerceAtMost(codeLines.lastIndex)
        val activeLineStartMs = if (activeIdx in codeLines.indices) codeLines[activeIdx].startMs else 0L

        for (row in minVisibleRow..maxVisibleRow) {
            val cl = codeLines[row]
            val rowY = row * lineStepY
            val isCurrent = row == activeIdx
            val isFuture = row > activeIdx

            if (isFuture && songPosMs < cl.startMs) continue

            // Active line dark-slate spotlight band
            if (isCurrent) {
                val barTop = rowY - baseFontPx * 0.96f
                val barBot = rowY + baseFontPx * 0.36f
                val panelAlpha = coding.panelAlpha.coerceIn(0.35f, 1.0f)
                fillPaint.shader = LinearGradient(
                    worldLeft,
                    barTop,
                    worldRight,
                    barTop,
                    intArrayOf(
                        Gfx.withAlpha(0xFF0C111C.toInt(), panelAlpha * 0.82f),
                        Gfx.withAlpha(0xFF172034.toInt(), panelAlpha * (0.92f + 0.08f * rhythm.beatPulse)),
                        Gfx.withAlpha(0xFF0C111C.toInt(), panelAlpha * 0.68f),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(worldLeft, barTop, worldRight, barBot, fillPaint)
                fillPaint.shader = null

                fillPaint.color = 0x22FFFFFF
                canvas.drawRect(worldLeft, barTop, worldRight, barTop + 1f, fillPaint)
                canvas.drawRect(worldLeft, barBot - 1f, worldRight, barBot, fillPaint)
            }

            // Left line numbers & neon-green git diff gutter bar
            val gutterX = -baseFontPx * 1.48f
            fillPaint.color = Gfx.withAlpha(theme.greenColor, if (isCurrent) 0.78f else 0.24f)
            canvas.drawRect(
                gutterX + baseFontPx * 0.86f,
                rowY - baseFontPx * 0.86f,
                gutterX + baseFontPx * 0.97f,
                rowY + baseFontPx * 0.26f,
                fillPaint,
            )
            uiPaint.typeface = monoReg
            uiPaint.textSize = baseFontPx * 0.46f
            uiPaint.color = if (isCurrent) 0x99CCD8F4.toInt() else 0x387A8BA8
            uiPaint.clearShadowLayer()
            canvas.drawText(String.format("%02d", (row + 2).coerceAtMost(99)), gutterX, rowY - baseFontPx * 0.12f, uiPaint)

            val rowAlpha = if (isCurrent) {
                1.0f
            } else {
                kineticEngine.computePastLineAlpha(
                    row = row,
                    activeIdx = activeIdx,
                    activeLineStartMs = activeLineStartMs,
                    songPosMs = songPosMs,
                    exitDurationMs = coding.exitDurationMs,
                )
            }
            if (rowAlpha <= 0.02f) continue

            val lineStartX = cl.indentSpaces * indentUnitPx

            if (isCurrent) {
                // Glossy vertical mirror reflection directly under the active line
                drawActiveLineMirrorReflection(
                    canvas = canvas,
                    line = cl,
                    songPosMs = songPosMs,
                    startX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    codeFace = codeFace,
                    coding = coding,
                    theme = theme,
                    rhythm = rhythm,
                    cursor = cursor,
                )

                // Per-character kinetic active Rust code line
                drawKineticCodeLine(
                    canvas = canvas,
                    line = cl,
                    songPosMs = songPosMs,
                    startX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    codeFace = codeFace,
                    rowAlpha = rowAlpha,
                    liveTyping = true,
                    coding = coding,
                    theme = theme,
                    rhythm = rhythm,
                )

                // Glowing continuous sub-pixel typing cursor `|` + motion trail
                drawGlowingTypingCursor(
                    canvas = canvas,
                    cursor = cursor,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    coding = coding,
                    rhythm = rhythm,
                )
            } else {
                drawKineticCodeLine(
                    canvas = canvas,
                    line = cl,
                    songPosMs = songPosMs,
                    startX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    codeFace = codeFace,
                    rowAlpha = rowAlpha,
                    liveTyping = false,
                    coding = coding,
                    theme = theme,
                    rhythm = rhythm,
                )
            }
        }

        // 9. Bottom Cargo Terminal Strip (`TERMINAL | OUTPUT | PROBLEMS`, revealed on camera pull-back)
        val terminalTopY = (max(activeIdx, 0) + 2.35f) * lineStepY
        drawBottomCargoTerminal(
            canvas = canvas,
            left = -baseFontPx * 1.85f,
            topY = terminalTopY,
            width = wf * 1.75f,
            baseFontPx = baseFontPx,
            slug = slug,
            activeRowNum = (activeIdx + 2).coerceAtLeast(1),
            bpm = rhythm.estimatedBpm.roundToInt(),
            monoBold = monoBold,
            monoReg = monoReg,
            theme = theme,
        )

        canvas.restore() // end 3D perspective camera transform

        // 10. Cinematic Studio Edge Vignette
        drawStudioVignette(canvas, wf, hf, lighting)
    }

    // =========================================================================
    // PER-CHARACTER KINETIC CODE RENDERING & GLOSSY MIRROR REFLECTION
    // =========================================================================
    private fun drawKineticCodeLine(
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
        theme: CodingSyntaxTheme,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
    ) {
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        val glowStrength = coding.glowIntensity.coerceIn(0f, 1f)
        val baseGlowR = (baseFontPx * 0.30f * glowStrength).coerceAtMost(22f)

        var x = startX
        for (i in line.segments.indices) {
            val seg = line.segments[i]
            if (liveTyping && songPosMs < seg.startMs) break

            val isCurrentSeg = liveTyping && (
                (i == line.segments.lastIndex) ||
                    (songPosMs < line.segments[i + 1].startMs)
                )

            val segBaseColor = resolveSegmentColor(seg, isCurrentSeg, coding, theme)
            val segStartX = x
            val len = seg.text.length

            if (!liveTyping) {
                // Past line: smooth gentle micro-float with subtle depth fade
                val g = kineticEngine.evaluateGlyphMotion(
                    seg = seg,
                    charIndex = 0,
                    totalChars = len,
                    isCurrentSeg = false,
                    songPosMs = songPosMs,
                    baseFontPx = baseFontPx,
                    coding = coding,
                    rhythm = rhythm,
                    liveTyping = false,
                )
                val segW = textPaint.measureText(seg.text)
                if (seg.isSelectedBox && segW > 6f) {
                    fillPaint.shader = null
                    fillPaint.color = Gfx.withAlpha(0xFF1D3B5E.toInt(), rowAlpha * 0.58f)
                    canvas.drawRoundRect(
                        segStartX - 2f,
                        baselineY - baseFontPx * 0.88f + g.offsetY,
                        segStartX + segW + 2f,
                        baselineY + baseFontPx * 0.22f + g.offsetY,
                        4f,
                        4f,
                        fillPaint,
                    )
                }
                textPaint.color = Gfx.withAlpha(segBaseColor, rowAlpha)
                if (baseGlowR > 1.0f && rowAlpha > 0.35f) {
                    textPaint.setShadowLayer(
                        baseGlowR * 0.55f,
                        0f,
                        0f,
                        Gfx.withAlpha(segBaseColor, 0.30f * glowStrength * rowAlpha),
                    )
                } else {
                    textPaint.clearShadowLayer()
                }
                canvas.drawText(seg.text, segStartX, baselineY + g.offsetY, textPaint)
                if (seg.isError && segW > 6f) {
                    drawWavyErrorSquiggle(
                        canvas,
                        segStartX,
                        baselineY + baseFontPx * 0.14f + g.offsetY,
                        segW,
                        Gfx.withAlpha(0xFFFF2E4C.toInt(), rowAlpha * 0.85f),
                        baseFontPx,
                    )
                }
                x += segW
                continue
            }

            // Active typing line: render per-character with smooth kinetic entrance, micro-scale, and luminous flare!
            var visibleWidth = 0f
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
                    liveTyping = true,
                )
                val chW = textPaint.measureText(seg.text, c, c + 1)
                if (g.alpha <= 0.01f) {
                    break
                }

                // Selection highlight box behind active word
                if (c == 0 && seg.isSelectedBox) {
                    val estW = textPaint.measureText(seg.text)
                    fillPaint.shader = null
                    fillPaint.color = Gfx.withAlpha(0xFF1D3B5E.toInt(), rowAlpha * 0.65f * g.alpha)
                    canvas.drawRoundRect(
                        segStartX - 2f,
                        baselineY - baseFontPx * 0.88f,
                        segStartX + estW + 2f,
                        baselineY + baseFontPx * 0.22f,
                        4f,
                        4f,
                        fillPaint,
                    )
                }

                val glyphAlpha = (g.alpha * rowAlpha).coerceIn(0f, 1f)
                val glyphColor = blendRgb(segBaseColor, Color.WHITE, g.flareMix)
                textPaint.color = Gfx.withAlpha(glyphColor, glyphAlpha)

                if (baseGlowR > 0.7f) {
                    val gRad = baseGlowR * (if (isCurrentSeg) 1.0f + 0.35f * g.flareMix else 0.65f + 0.35f * g.flareMix)
                    val gAlpha = ((if (isCurrentSeg) 0.76f else 0.38f) + 0.24f * g.flareMix) * glowStrength * glyphAlpha
                    textPaint.setShadowLayer(gRad.coerceAtMost(26f), 0f, 0f, Gfx.withAlpha(glyphColor, gAlpha.coerceIn(0f, 0.92f)))
                } else {
                    textPaint.clearShadowLayer()
                }

                val cx = x + g.offsetX
                val cy = baselineY + g.offsetY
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
                    canvas,
                    segStartX,
                    baselineY + baseFontPx * 0.14f,
                    visibleWidth,
                    Gfx.withAlpha(0xFFFF2E4C.toInt(), rowAlpha * 0.92f),
                    baseFontPx,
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
        theme: CodingSyntaxTheme,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        cursor: CodingKineticEngine.CursorSnapshot,
    ) {
        val reflectAlpha = (0.20f + 0.12f * coding.glowIntensity.coerceIn(0f, 1f)).coerceIn(0.10f, 0.34f)
        val mirrorAxisY = baselineY + baseFontPx * 0.28f

        canvas.save()
        canvas.translate(0f, mirrorAxisY)
        canvas.scale(1f, -0.78f)
        canvas.translate(0f, -baselineY)

        drawKineticCodeLine(
            canvas = canvas,
            line = line,
            songPosMs = songPosMs,
            startX = startX,
            baselineY = baselineY,
            baseFontPx = baseFontPx,
            codeFace = codeFace,
            rowAlpha = reflectAlpha,
            liveTyping = true,
            coding = coding,
            theme = theme,
            rhythm = rhythm,
        )

        val curCol = if (cursor.isError) 0xFFFF3B56.toInt() else Color.WHITE
        fillPaint.shader = null
        fillPaint.color = Gfx.withAlpha(curCol, reflectAlpha * 0.9f)
        val pipeW = max(2.5f, baseFontPx * 0.088f)
        canvas.drawRect(cursor.worldX + 2f, baselineY - baseFontPx * 0.80f, cursor.worldX + 2f + pipeW, baselineY + baseFontPx * 0.12f, fillPaint)
        canvas.restore()

        fillPaint.shader = LinearGradient(
            0f,
            mirrorAxisY,
            0f,
            mirrorAxisY + baseFontPx * 0.96f,
            intArrayOf(0x26010205, 0xCC010205.toInt(), 0xFF010205.toInt()),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(startX - baseFontPx * 2f, mirrorAxisY, startX + baseFontPx * 38f, mirrorAxisY + baseFontPx * 1.08f, fillPaint)
        fillPaint.shader = null
    }

    private fun drawGlowingTypingCursor(
        canvas: Canvas,
        cursor: CodingKineticEngine.CursorSnapshot,
        baselineY: Float,
        baseFontPx: Float,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
    ) {
        val cursorColor = if (cursor.isError) 0xFFFF3855.toInt() else Color.WHITE
        val pipeW = max(3f, baseFontPx * 0.095f)
        val topY = baselineY - baseFontPx * 0.88f
        val botY = baselineY + baseFontPx * 0.18f

        if (cursor.jumpTrailDx > 2f) {
            fillPaint.shader = null
            for (g in 1..4) {
                val gx = cursor.worldX - cursor.jumpTrailDx * (g * 0.25f)
                val ga = (0.34f - g * 0.075f).coerceAtLeast(0.04f)
                fillPaint.color = Gfx.withAlpha(cursorColor, ga)
                canvas.drawRoundRect(gx, topY, gx + pipeW, botY, pipeW * 0.4f, pipeW * 0.4f, fillPaint)
            }
        }

        val glowStrength = (0.48f + 0.52f * coding.glowIntensity.coerceIn(0f, 1f)) * (1f + 0.22f * rhythm.beatPulse)
        val haloR = baseFontPx * (0.82f + 0.16f * rhythm.beatPulse)
        fillPaint.shader = RadialGradient(
            cursor.worldX + pipeW * 0.5f,
            (topY + botY) * 0.5f,
            haloR,
            intArrayOf(Gfx.withAlpha(cursorColor, (0.56f * glowStrength).coerceAtMost(0.85f)), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cursor.worldX + pipeW * 0.5f, (topY + botY) * 0.5f, haloR, fillPaint)
        fillPaint.shader = null

        fillPaint.color = cursorColor
        canvas.drawRoundRect(cursor.worldX + 2f, topY, cursor.worldX + 2f + pipeW, botY, pipeW * 0.45f, pipeW * 0.45f, fillPaint)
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

    // =========================================================================
    // TOP EDITOR CHROME, FUNCTION HEADER, CARGO TERMINAL & VIGNETTE
    // =========================================================================
    private fun drawEditorTopChrome(
        canvas: Canvas,
        left: Float,
        topY: Float,
        width: Float,
        baseFontPx: Float,
        slug: String,
        monoBold: Typeface,
        monoReg: Typeface,
        theme: CodingSyntaxTheme,
    ) {
        val tabH = baseFontPx * 0.92f
        val font = baseFontPx * 0.40f
        uiPaint.clearShadowLayer()
        uiPaint.textSize = font

        fillPaint.shader = null
        fillPaint.color = 0xAA090C14.toInt()
        canvas.drawRect(left, topY, left + width, topY + tabH, fillPaint)

        uiPaint.typeface = monoBold
        uiPaint.color = 0xCCFFFFFF.toInt()
        val tabLabel = "$slug.rs"
        canvas.drawText(tabLabel, left + font * 1.4f, topY + tabH * 0.65f, uiPaint)
        val tabW = uiPaint.measureText(tabLabel)
        fillPaint.color = 0xFFFACC15.toInt()
        canvas.drawCircle(left + font * 2.2f + tabW, topY + tabH * 0.52f, font * 0.22f, fillPaint)

        val breadY = topY + tabH + font * 1.45f
        uiPaint.typeface = monoReg
        uiPaint.color = 0x709BB0D4
        val prefix = "src  ›  $slug.rs  ›  "
        canvas.drawText(prefix, left + font * 1.4f, breadY, uiPaint)
        val pw = uiPaint.measureText(prefix)
        uiPaint.color = Gfx.withAlpha(theme.stringColor, 0.72f)
        canvas.drawText("fn $slug", left + font * 1.4f + pw, breadY, uiPaint)
    }

    private fun drawFunctionHeaderLine(
        canvas: Canvas,
        x: Float,
        baselineY: Float,
        slug: String,
        typeName: String,
        baseFontPx: Float,
        codeFace: Typeface,
        alpha: Float,
    ) {
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx * 0.96f
        textPaint.clearShadowLayer()
        val parts = listOf(
            "fn " to 0xFFB366FF.toInt(),
            slug to 0xFF38BDF8.toInt(),
            "() " to 0xFFFACC15.toInt(),
            "-> " to 0xFFB366FF.toInt(),
            typeName to 0xFF2CE6A6.toInt(),
            " {" to 0xFFFACC15.toInt(),
        )
        var cx = x
        for ((str, col) in parts) {
            textPaint.color = Gfx.withAlpha(col, alpha)
            canvas.drawText(str, cx, baselineY, textPaint)
            cx += textPaint.measureText(str)
        }
    }

    private fun drawBottomCargoTerminal(
        canvas: Canvas,
        left: Float,
        topY: Float,
        width: Float,
        baseFontPx: Float,
        slug: String,
        activeRowNum: Int,
        bpm: Int,
        monoBold: Typeface,
        monoReg: Typeface,
        theme: CodingSyntaxTheme,
    ) {
        val font = baseFontPx * 0.36f
        fillPaint.shader = null
        fillPaint.color = 0xCC06080E.toInt()
        canvas.drawRect(left, topY, left + width, topY + baseFontPx * 3.8f, fillPaint)
        fillPaint.color = 0x24FFFFFF
        canvas.drawRect(left, topY, left + width, topY + 1.2f, fillPaint)

        uiPaint.clearShadowLayer()
        uiPaint.textSize = font
        uiPaint.typeface = monoBold
        uiPaint.color = 0xCCFFFFFF.toInt()
        canvas.drawText("TERMINAL", left + font * 1.4f, topY + font * 1.6f, uiPaint)
        uiPaint.typeface = monoReg
        uiPaint.color = 0x55FFFFFF
        canvas.drawText("OUTPUT     PROBLEMS", left + font * 8.2f, topY + font * 1.6f, uiPaint)

        val cmdY = topY + font * 3.4f
        uiPaint.color = Gfx.withAlpha(theme.greenColor, 0.74f)
        canvas.drawText("valora/$slug (main*) $ ", left + font * 1.4f, cmdY, uiPaint)
        val promptW = uiPaint.measureText("valora/$slug (main*) $ ")
        uiPaint.color = 0xB8FFFFFF.toInt()
        canvas.drawText("cargo run --release", left + font * 1.4f + promptW, cmdY, uiPaint)

        uiPaint.color = 0x8094A8C8.toInt()
        canvas.drawText("   Compiling $slug v1.0.0 (src/$slug.rs:$activeRowNum · ${bpm} BPM)", left + font * 1.4f, cmdY + font * 1.55f, uiPaint)
        uiPaint.color = Gfx.withAlpha(theme.accentPinkColor, 0.72f)
        canvas.drawText("   Running `target/release/$slug` — kinetic sync active", left + font * 1.4f, cmdY + font * 3.0f, uiPaint)
    }

    private fun drawStudioVignette(canvas: Canvas, wf: Float, hf: Float, lighting: Float) {
        val edgeDark = (0.94f - 0.10f * lighting).coerceIn(0.76f, 0.96f)
        bgPaint.shader = RadialGradient(
            wf * 0.50f,
            hf * 0.50f,
            max(wf, hf) * 0.64f,
            intArrayOf(
                Color.TRANSPARENT,
                Gfx.withAlpha(0xFF000000.toInt(), 0.26f),
                Gfx.withAlpha(0xFF000000.toInt(), edgeDark),
            ),
            floatArrayOf(0.30f, 0.66f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null
    }

    private fun resolveSegmentColor(
        seg: CodingKineticEngine.CodeSegment,
        isCurrentSeg: Boolean,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
    ): Int {
        if (seg.isError) return 0xFFFF2E4C.toInt()
        val paletteColor = when (seg.role) {
            CodingKineticEngine.ROLE_ORANGE -> 0xFFFF9E2C.toInt()
            CodingKineticEngine.ROLE_PURPLE -> theme.purpleColor
            CodingKineticEngine.ROLE_TEAL -> theme.greenColor
            CodingKineticEngine.ROLE_CYAN -> theme.keywordColor
            CodingKineticEngine.ROLE_GOLD -> theme.stringColor
            CodingKineticEngine.ROLE_RED -> 0xFFFF2E4C.toInt()
            else -> coding.textColor
        }
        return if (isCurrentSeg && coding.activeWordColor != CodingColorOption.CYAN.argb) {
            coding.activeWordColor
        } else {
            paletteColor
        }
    }

    private fun blendRgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun ensureTypefaces(context: Context, font: StudioFont, weight: Int) {
        if (cachedMonoBold == null) {
            cachedMonoBold = runCatching { Gfx.font(context, "jetbrains_mono", 700, false) }
                .getOrDefault(Typeface.MONOSPACE)
        }
        if (cachedMonoReg == null) {
            cachedMonoReg = runCatching { Gfx.font(context, "jetbrains_mono", 500, false) }
                .getOrDefault(Typeface.MONOSPACE)
        }
        val safeWeight = weight.coerceIn(400, 800)
        if (cachedFont != font || cachedFontWeight != safeWeight || cachedCodeFace == null) {
            cachedFont = font
            cachedFontWeight = safeWeight
            cachedCodeFace = runCatching { Gfx.font(context, font.resName, safeWeight, font.italic) }
                .getOrDefault(cachedMonoBold ?: Typeface.MONOSPACE)
        }
    }

    private fun buildSlug(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "valora" }.take(18)

    private fun buildPascalType(raw: String): String {
        val first = raw.split(Regex("[^A-Za-z0-9]+")).firstOrNull { it.isNotBlank() } ?: "Sound"
        return first.lowercase().replaceFirstChar { it.uppercaseChar() }.take(14)
    }
}
