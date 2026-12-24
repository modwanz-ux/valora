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
 * Full-Rebuild 50-Animation Typography Coding 3D Rendering Pipeline (`v44`).
 *
 * Modular architecture:
 * - [CodingAnimationCatalog]: 50 distinct animation specs (10 VALORA SIGNATURE)
 * - [CodingRhythmAnalyzer]: smooth, yo-yo-free musical rhythm & pause analysis
 * - [CodingKineticEngine]: Rust AST formatting, exact vocal sync, & critically-damped spring camera
 * - [CodingEffectsEngine]: per-character, per-word, particle, holographic, glass, chromatic & NEXUS FX
 * - [TypographyCodingRenderer]: unified Android Canvas 3D renderer for Live Preview & MP4 Export
 */
internal class TypographyCodingRenderer {

    private val rhythmAnalyzer = CodingRhythmAnalyzer()
    private val kineticEngine = CodingKineticEngine()
    private val effectsEngine = CodingEffectsEngine()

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
        val spec = CodingAnimationCatalog.byId(coding.animationId)
        val theme = coding.syntaxTheme
        val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtLeast(0L)

        ensureTypefaces(context, coding.font, coding.fontWeight)
        val codeFace = cachedCodeFace ?: Typeface.MONOSPACE
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val slug = buildSlug(title)
        val typeName = buildPascalType(artist.ifBlank { title })

        // 1. Format synced lyrics into Rust AST code lines
        val codeLines = kineticEngine.ensureCodeLines(syncedLines, slug)
        val activeIdx = kineticEngine.findActiveLineIndex(codeLines, songPosMs)

        // 2. Analyze musical beat, tempo, vocal energy, climax & genuine pauses
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = activeIdx,
            songPosMs = songPosMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )

        // 3. Distinct OLED Atmosphere tailored to each effect's accent & secondary palette
        val bgBase = blendRgb(0xFF020408.toInt(), spec.accentColor, when (spec.category) {
            CodingAnimCategory.ULTRA_PREMIUM -> 0.11f
            CodingAnimCategory.EXPERIMENTAL -> 0.09f
            CodingAnimCategory.CINEMATIC -> 0.07f
            else -> 0.05f
        })
        canvas.drawColor(bgBase)
        val lighting = coding.lightingIntensity.coerceIn(0f, 1.3f)
        if (lighting > 0.02f) {
            val spotCore = blendRgb(0xFF0E1422.toInt(), spec.accentColor, 0.44f)
            val secondaryCore = blendRgb(0xFF060912.toInt(), spec.secondaryColor, 0.24f)
            val spotAlpha = ((0.50f + 0.16f * rhythm.beatPulse + 0.10f * rhythm.vocalIntensity) * lighting).coerceAtMost(0.90f)
            bgPaint.shader = RadialGradient(
                wf * 0.46f,
                hf * 0.48f,
                max(wf, hf) * 0.66f,
                intArrayOf(
                    Gfx.withAlpha(spotCore, spotAlpha),
                    Gfx.withAlpha(secondaryCore, 0.48f * coding.backgroundDim.coerceIn(0.25f, 1.0f)),
                    bgBase,
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
            bgPaint.shader = null
        }

        // World typography metrics (adaptive for 9:16, 1:1, and 16:9)
        val baseFontPx = (minDim * 0.064f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(16f, 88f)
        val lineStepY = (baseFontPx * coding.lineSpacing.coerceIn(1.05f, 1.75f) * 1.24f).coerceAtLeast(baseFontPx * 1.40f)
        val indentUnitPx = baseFontPx * 0.60f

        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        textPaint.letterSpacing = coding.letterSpacing.coerceIn(-0.04f, 0.18f)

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

        val focusScreenX = wf * (0.48f + coding.lyricsOffsetX * 0.72f + coding.panelOffsetX * 0.50f)
        val focusScreenY = hf * (0.52f + coding.lyricsOffsetY * 0.72f + coding.panelOffsetY * 0.50f)

        // 5. Real 3D Perspective Camera Projection modulated by effect's tilt profile
        val tiltMul = spec.defaultCameraTilt.coerceIn(0.0f, 1.4f)
        canvas.save()
        camera3D.save()
        camera3D.setLocation(0f, 0f, -18f)
        camera3D.rotateX(cam.pitch3D * tiltMul)
        camera3D.rotateY(cam.yaw3D * tiltMul)
        camera3D.rotateZ(-(cam.roll3D * tiltMul + coding.cameraRotationDeg * (1f - tiltMul)))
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

        // 6. Editor Top Chrome (Tab `<slug>.rs ●` + Breadcrumb)
        drawEditorTopChrome(
            canvas = canvas,
            left = -baseFontPx * 1.85f,
            topY = headerRowY - lineStepY * 2.35f,
            width = wf * 1.7f,
            baseFontPx = baseFontPx,
            slug = slug,
            specTitle = spec.title,
            monoBold = monoBold,
            monoReg = monoReg,
            theme = theme,
            accent = spec.accentColor,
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
            alpha = if (activeIdx <= 2) 0.86f else 0.34f,
        )

        // 8. Visible Code Lines with 50-Effect Dispatch
        val minVisibleRow = (activeIdx - 6).coerceAtLeast(0)
        val maxVisibleRow = (activeIdx + 1).coerceAtMost(codeLines.lastIndex)
        val activeLineStartMs = if (activeIdx in codeLines.indices) codeLines[activeIdx].startMs else 0L

        for (row in minVisibleRow..maxVisibleRow) {
            val cl = codeLines[row]
            val rowY = row * lineStepY
            val isCurrent = row == activeIdx
            val isFuture = row > activeIdx
            if (isFuture && songPosMs < cl.startMs) continue

            // Dynamic Indentation mode shifts rows in clear staircase nesting levels with guide lines
            val indentDepth = if (spec.lineMode == LineAnimMode.DYNAMIC_INDENT) (row % 4) else 0
            val dynamicIndentShift = indentDepth * baseFontPx * 1.45f
            val lineStartX = cl.indentSpaces * indentUnitPx + dynamicIndentShift
            if (spec.lineMode == LineAnimMode.DYNAMIC_INDENT && indentDepth > 0) {
                for (d in 0 until indentDepth) {
                    val gx = cl.indentSpaces * indentUnitPx + d * baseFontPx * 1.45f + baseFontPx * 0.15f
                    fillPaint.shader = null
                    fillPaint.color = Gfx.withAlpha(
                        if (d % 2 == 0) spec.accentColor else spec.secondaryColor,
                        if (isCurrent) 0.55f else 0.22f,
                    )
                    canvas.drawRect(gx, rowY - baseFontPx * 0.92f, gx + 2.2f, rowY + baseFontPx * 0.30f, fillPaint)
                }
            }

            // Active line borderless atmospheric highlight strip
            if (isCurrent) {
                val barTop = rowY - baseFontPx * 0.96f
                val barBot = rowY + baseFontPx * 0.36f
                val panelAlpha = coding.panelAlpha.coerceIn(0.30f, 1.0f)
                val bandTint = when {
                    spec.wordMode == WordAnimMode.EXECUTE_PULSE -> 0xFF0D2B1E.toInt()
                    spec.lineMode == LineAnimMode.TERMINAL_OUT -> 0xFF082414.toInt()
                    spec.supportsGlass -> blendRgb(0xFF16243B.toInt(), spec.accentColor, 0.32f)
                    spec.supportsHolo -> blendRgb(0xFF1B1433.toInt(), spec.secondaryColor, 0.30f)
                    else -> blendRgb(0xFF101829.toInt(), spec.accentColor, 0.24f)
                }
                fillPaint.shader = LinearGradient(
                    worldLeft, barTop, worldRight, barTop,
                    intArrayOf(
                        Gfx.withAlpha(0xFF060910.toInt(), panelAlpha * 0.65f),
                        Gfx.withAlpha(bandTint, panelAlpha * (0.84f + 0.06f * rhythm.beatPulse)),
                        Gfx.withAlpha(blendRgb(0xFF060910.toInt(), spec.secondaryColor, 0.14f), panelAlpha * 0.58f),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(worldLeft, barTop, worldRight, barBot, fillPaint)
                fillPaint.shader = null
                // Crisp colored top edge accent line so each effect style stands out immediately
                fillPaint.color = Gfx.withAlpha(spec.accentColor, if (spec.supportsGlass || spec.wordMode == WordAnimMode.EXECUTE_PULSE) 0.58f else 0.24f)
                canvas.drawRect(worldLeft, barTop, worldRight, barTop + (if (spec.supportsGlass) 2.2f else 1.2f), fillPaint)
            }

            // Left line numbers & git diff gutter bar
            val gutterX = -baseFontPx * 1.48f
            fillPaint.color = Gfx.withAlpha(if (spec.isSignature) spec.accentColor else theme.greenColor, if (isCurrent) 0.78f else 0.24f)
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
            val gutterLabel = when {
                spec.lineMode == LineAnimMode.TERMINAL_OUT -> ">_"
                spec.wordMode == WordAnimMode.EXECUTE_PULSE && isCurrent -> "▶"
                spec.wordMode == WordAnimMode.DEV_COMMENT -> "//"
                spec.animId == CodingAnimId.VALORA_NEXUS && isCurrent -> "★"
                else -> String.format("%02d", (row + 2).coerceAtMost(99))
            }
            canvas.drawText(gutterLabel, gutterX, rowY - baseFontPx * 0.12f, uiPaint)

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

            if (isCurrent) {
                // Glossy vertical mirror reflection under active line
                drawActiveLineMirrorReflection(
                    canvas, spec, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, coding, theme, rhythm, cursor,
                )

                // Word/Line companion overlays (Autocomplete, Selection Flow, Execution OK, Dev Diary, Split Editor, NEXUS beam)
                effectsEngine.drawLineModeCompanion(
                    canvas = canvas,
                    spec = spec,
                    line = cl,
                    cursorX = cursor.worldX + dynamicIndentShift,
                    lineStartX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    monoReg = monoReg,
                    monoBold = monoBold,
                    coding = coding,
                    rhythm = rhythm,
                    songPosMs = songPosMs,
                    theme = theme,
                )

                // Per-character kinetic active line with full 50-effect FX
                drawEffectCodeLine(
                    canvas, spec, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, rowAlpha, true, coding, theme, rhythm,
                )

                // Glowing continuous typing cursor (when supported by the active animation)
                if (spec.supportsCursor) {
                    drawGlowingTypingCursor(
                        canvas,
                        cursor.copy(worldX = cursor.worldX + dynamicIndentShift),
                        rowY,
                        baseFontPx,
                        coding,
                        rhythm,
                        spec,
                    )
                }
            } else {
                drawEffectCodeLine(
                    canvas, spec, cl, songPosMs, lineStartX, rowY, baseFontPx, codeFace, rowAlpha, false, coding, theme, rhythm,
                )
            }
        }

        // 9. Bottom Cargo Terminal Strip
        val terminalTopY = (max(activeIdx, 0) + 3.10f) * lineStepY
        drawBottomCargoTerminal(
            canvas, -baseFontPx * 1.85f, terminalTopY, wf * 1.75f, baseFontPx,
            slug, (activeIdx + 2).coerceAtLeast(1), rhythm.estimatedBpm.roundToInt(), spec.title, monoBold, monoReg, theme,
        )

        canvas.restore() // end 3D perspective camera transform

        // 9b. Viewport-locked signature HUD overlays so mode differences are unmistakably visible in frame
        when {
            spec.wordMode == WordAnimMode.EXECUTE_PULSE -> {
                val activeLine = if (activeIdx in codeLines.indices) codeLines[activeIdx] else null
                val prog = if (activeLine != null) {
                    ((songPosMs - activeLine.startMs).toFloat() / (activeLine.endMs - activeLine.startMs).coerceAtLeast(300L)).coerceIn(0f, 1f)
                } else 0f
                val pillW = minDim * 0.34f
                val pillH = minDim * 0.068f
                val px = wf - pillW - minDim * 0.045f
                val py = minDim * 0.045f
                fillPaint.shader = null
                fillPaint.color = 0xCC062216.toInt()
                canvas.drawRoundRect(px, py, px + pillW, py + pillH, pillH * 0.5f, pillH * 0.5f, fillPaint)
                fillPaint.color = 0xFF4ADE80.toInt()
                canvas.drawRoundRect(px, py + pillH - 3f, px + pillW * prog, py + pillH, 2f, 2f, fillPaint)
                uiPaint.typeface = monoBold
                uiPaint.textSize = pillH * 0.44f
                uiPaint.color = 0xFF4ADE80.toInt()
                canvas.drawText(if (prog > 0.85f) "✓ EXECUTED OK" else "▶ EXEC ${(prog * 100).roundToInt()}%", px + pillH * 0.38f, py + pillH * 0.64f, uiPaint)
            }
            spec.lineMode == LineAnimMode.INFINITE_SCROLL -> {
                // Smooth moving vertical scroll-track indicator on right edge
                val trackX = wf - minDim * 0.032f
                val trackTop = hf * 0.14f
                val trackH = hf * 0.72f
                fillPaint.shader = null
                fillPaint.color = 0x26FFFFFF
                canvas.drawRoundRect(trackX, trackTop, trackX + 4f, trackTop + trackH, 2f, 2f, fillPaint)
                val scrollFrac = if (codeLines.isNotEmpty()) activeIdx.coerceAtLeast(0).toFloat() / codeLines.lastIndex.coerceAtLeast(1) else 0f
                val thumbH = trackH * 0.22f
                val thumbY = trackTop + (trackH - thumbH) * scrollFrac
                fillPaint.color = spec.accentColor
                canvas.drawRoundRect(trackX - 1f, thumbY, trackX + 5f, thumbY + thumbH, 3f, 3f, fillPaint)
            }
            spec.lineMode == LineAnimMode.DYNAMIC_INDENT -> {
                val badgeX = minDim * 0.045f
                val badgeY = minDim * 0.045f
                uiPaint.typeface = monoBold
                uiPaint.textSize = minDim * 0.030f
                uiPaint.color = Gfx.withAlpha(spec.accentColor, 0.90f)
                canvas.drawText("INDENT LVL ${(activeIdx.coerceAtLeast(0) % 4) + 1}", badgeX, badgeY + minDim * 0.028f, uiPaint)
            }
            spec.animId == CodingAnimId.VALORA_NEXUS -> {
                val badgeX = minDim * 0.045f
                val badgeY = minDim * 0.045f
                uiPaint.typeface = monoBold
                uiPaint.textSize = minDim * 0.028f
                uiPaint.color = 0xFFFACC15.toInt()
                canvas.drawText("★ VALORA NEXUS", badgeX, badgeY + minDim * 0.028f, uiPaint)
            }
        }

        // 10. Subtle Corner Metadata Overlay (respects manual Title/Artist X-Y offsets)
        if (abs(coding.titleOffsetX) > 0.005f || abs(coding.titleOffsetY) > 0.005f ||
            abs(coding.artistOffsetX) > 0.005f || abs(coding.artistOffsetY) > 0.005f
        ) {
            drawFloatingTrackMeta(canvas, wf, hf, minDim, title, artist, coding, monoBold, monoReg)
        }

        // 11. Cinematic Studio Edge Vignette
        drawStudioVignette(canvas, wf, hf, lighting)
    }

    private fun drawEffectCodeLine(
        canvas: Canvas,
        spec: CodingAnimSpec,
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
        textPaint.letterSpacing = coding.letterSpacing.coerceIn(-0.04f, 0.18f)
        val glowStrength = coding.glowIntensity.coerceIn(0f, 1.2f)
        val baseGlowR = (baseFontPx * 0.30f * glowStrength).coerceAtMost(24f)

        var x = startX
        var globalIdx = line.lineIndex * 40
        for (i in line.segments.indices) {
            val seg = line.segments[i]
            if (liveTyping && songPosMs < seg.startMs) break

            val isCurrentSeg = liveTyping && (i == line.segments.lastIndex || songPosMs < line.segments[i + 1].startMs)
            val segBaseColor = resolveSegmentColor(seg, isCurrentSeg, coding, theme)
            val segStartX = x
            val len = seg.text.length
            var visibleWidth = 0f

            for (c in 0 until len) {
                val g = effectsEngine.evaluateSpecialGlyph(
                    spec = spec,
                    seg = seg,
                    charIdx = c,
                    totalChars = len,
                    globalCharIdx = globalIdx++,
                    isCurrentSeg = isCurrentSeg,
                    songPosMs = songPosMs,
                    baseFontPx = baseFontPx,
                    coding = coding,
                    rhythm = rhythm,
                    liveTyping = liveTyping,
                    lineEndMs = line.endMs,
                )
                val chW = textPaint.measureText(seg.text, c, c + 1)
                if (g.alpha <= 0.01f) break

                val glyphAlpha = (g.alpha * rowAlpha).coerceIn(0f, 1f)
                val tinted = g.tintColor?.let { blendRgb(segBaseColor, it, 0.62f) } ?: segBaseColor
                val glyphColor = blendRgb(tinted, Color.WHITE, g.flareMix)

                val cx = x + g.offsetX
                val cy = baselineY + g.offsetY

                // Draw optical extras (ghosts, chromatic RGB split, neon trace, glass pill, particles)
                effectsEngine.drawGlyphOpticalExtras(
                    canvas, spec, seg.text, c, globalIdx, cx, cy, chW, baseFontPx,
                    glyphColor, g, textPaint, coding, rhythm, songPosMs, liveTyping,
                )

                if (g.outlineOnlyMix < 0.92f) {
                    val fillAlpha = (glyphAlpha * (1f - g.outlineOnlyMix * 0.85f)).coerceIn(0f, 1f)
                    textPaint.style = Paint.Style.FILL
                    textPaint.color = Gfx.withAlpha(glyphColor, fillAlpha)
                    if (baseGlowR > 0.7f && fillAlpha > 0.12f) {
                        val gRad = baseGlowR * (if (isCurrentSeg) 1.0f + 0.35f * g.flareMix else 0.65f)
                        val gAlpha = ((if (isCurrentSeg) 0.76f else 0.36f) + 0.22f * g.flareMix) * glowStrength * fillAlpha
                        textPaint.setShadowLayer(
                            (gRad + g.blurPx * 0.6f).coerceAtMost(26f),
                            0f,
                            baseFontPx * 0.04f * coding.shadowIntensity,
                            Gfx.withAlpha(glyphColor, gAlpha.coerceIn(0f, 0.92f)),
                        )
                    } else {
                        textPaint.clearShadowLayer()
                    }

                    val needsTransform = abs(g.scaleX - 1f) > 0.005f || abs(g.scaleY - 1f) > 0.005f ||
                        abs(g.rotationDeg) > 0.2f || g.clipFrac < 0.99f
                    if (needsTransform) {
                        canvas.save()
                        if (g.clipFrac < 0.99f) {
                            val top = cy - baseFontPx * 0.95f
                            val bot = cy + baseFontPx * 0.25f
                            val hClip = (bot - top) * g.clipFrac
                            canvas.clipRect(cx - 4f, bot - hClip, cx + chW + 4f, bot + 4f)
                        }
                        if (abs(g.rotationDeg) > 0.2f) {
                            canvas.rotate(g.rotationDeg, cx + chW * 0.5f, cy - baseFontPx * 0.34f)
                        }
                        if (abs(g.scaleX - 1f) > 0.005f || abs(g.scaleY - 1f) > 0.005f) {
                            canvas.scale(g.scaleX, g.scaleY, cx + chW * 0.5f, cy - baseFontPx * 0.34f)
                        }
                        canvas.drawText(seg.text, c, c + 1, cx, cy, textPaint)
                        canvas.restore()
                    } else {
                        canvas.drawText(seg.text, c, c + 1, cx, cy, textPaint)
                    }
                }

                x += chW
                visibleWidth += chW
            }

            if (seg.isError && visibleWidth > 6f) {
                drawWavyErrorSquiggle(
                    canvas, segStartX, baselineY + baseFontPx * 0.14f, visibleWidth,
                    Gfx.withAlpha(0xFFFF2E4C.toInt(), rowAlpha * 0.92f), baseFontPx,
                )
            }
        }
        textPaint.clearShadowLayer()
    }

    private fun drawActiveLineMirrorReflection(
        canvas: Canvas,
        spec: CodingAnimSpec,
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
        val reflectAlpha = (0.18f + 0.11f * coding.glowIntensity.coerceIn(0f, 1f)).coerceIn(0.10f, 0.30f)
        val mirrorAxisY = baselineY + baseFontPx * 0.28f

        canvas.save()
        canvas.translate(0f, mirrorAxisY)
        canvas.scale(1f, -0.78f)
        canvas.translate(0f, -baselineY)
        drawEffectCodeLine(
            canvas, spec, line, songPosMs, startX, baselineY, baseFontPx, codeFace, reflectAlpha, true, coding, theme, rhythm,
        )
        canvas.restore()

        fillPaint.shader = LinearGradient(
            0f, mirrorAxisY, 0f, mirrorAxisY + baseFontPx * 0.96f,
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
        spec: CodingAnimSpec,
    ) {
        val cursorColor = when {
            cursor.isError -> 0xFFFF3855.toInt()
            spec.animId == CodingAnimId.VALORA_NEXUS -> blendRgb(Color.WHITE, spec.accentColor, 0.35f)
            else -> Color.WHITE
        }
        val pipeW = max(3f, baseFontPx * 0.092f)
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

        val glowStrength = (0.48f + 0.52f * coding.glowIntensity.coerceIn(0f, 1f)) * (1f + 0.20f * rhythm.beatPulse)
        val haloR = baseFontPx * (0.80f + 0.14f * rhythm.beatPulse)
        fillPaint.shader = RadialGradient(
            cursor.worldX + pipeW * 0.5f, (topY + botY) * 0.5f, haloR,
            intArrayOf(Gfx.withAlpha(cursorColor, (0.56f * glowStrength).coerceAtMost(0.86f)), Color.TRANSPARENT),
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

    private fun drawEditorTopChrome(
        canvas: Canvas,
        left: Float,
        topY: Float,
        width: Float,
        baseFontPx: Float,
        slug: String,
        specTitle: String,
        monoBold: Typeface,
        monoReg: Typeface,
        theme: CodingSyntaxTheme,
        accent: Int,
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
        fillPaint.color = accent
        canvas.drawCircle(left + font * 2.2f + tabW, topY + tabH * 0.52f, font * 0.22f, fillPaint)

        val breadY = topY + tabH + font * 1.45f
        uiPaint.typeface = monoReg
        uiPaint.color = 0x709BB0D4
        val prefix = "src  ›  $slug.rs  ›  "
        canvas.drawText(prefix, left + font * 1.4f, breadY, uiPaint)
        val pw = uiPaint.measureText(prefix)
        uiPaint.color = Gfx.withAlpha(theme.stringColor, 0.72f)
        canvas.drawText(specTitle, left + font * 1.4f + pw, breadY, uiPaint)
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
        specTitle: String,
        monoBold: Typeface,
        monoReg: Typeface,
        theme: CodingSyntaxTheme,
    ) {
        val font = baseFontPx * 0.36f
        fillPaint.shader = null
        fillPaint.color = 0xCC06080E.toInt()
        canvas.drawRect(left, topY, left + width, topY + baseFontPx * 3.8f, fillPaint)
        fillPaint.color = 0x1AFFFFFF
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
        canvas.drawText("   Compiling $specTitle (src/$slug.rs:$activeRowNum · ${bpm} BPM)", left + font * 1.4f, cmdY + font * 1.55f, uiPaint)
        uiPaint.color = Gfx.withAlpha(theme.accentPinkColor, 0.72f)
        canvas.drawText("   Running `target/release/$slug` — kinetic sync active", left + font * 1.4f, cmdY + font * 3.0f, uiPaint)
    }

    private fun drawFloatingTrackMeta(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        minDim: Float,
        title: String,
        artist: String,
        coding: TypographyCodingConfig,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        uiPaint.clearShadowLayer()
        uiPaint.typeface = monoBold
        uiPaint.textSize = minDim * 0.036f
        uiPaint.color = 0xE6FFFFFF.toInt()
        canvas.drawText(title.take(28), wf * (0.08f + coding.titleOffsetX * 0.8f), hf * (0.12f + coding.titleOffsetY * 0.8f), uiPaint)
        uiPaint.typeface = monoReg
        uiPaint.textSize = minDim * 0.026f
        uiPaint.color = 0xA694A3B8.toInt()
        canvas.drawText(artist.take(28), wf * (0.08f + coding.artistOffsetX * 0.8f), hf * (0.16f + coding.artistOffsetY * 0.8f), uiPaint)
    }

    private fun drawStudioVignette(canvas: Canvas, wf: Float, hf: Float, lighting: Float) {
        val edgeDark = (0.94f - 0.10f * lighting).coerceIn(0.76f, 0.96f)
        bgPaint.shader = RadialGradient(
            wf * 0.50f, hf * 0.50f, max(wf, hf) * 0.64f,
            intArrayOf(
                Color.TRANSPARENT,
                Gfx.withAlpha(0xFF000000.toInt(), 0.28f),
                Gfx.withAlpha(0xFF000000.toInt(), edgeDark),
            ),
            floatArrayOf(0.28f, 0.66f, 1f),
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
        val spec = CodingAnimationCatalog.byId(coding.animationId)
        val styled = when (spec.category) {
            CodingAnimCategory.ULTRA_PREMIUM -> blendRgb(paletteColor, if (isCurrentSeg) spec.accentColor else spec.secondaryColor, 0.45f)
            CodingAnimCategory.EXPERIMENTAL -> blendRgb(paletteColor, spec.accentColor, 0.35f)
            CodingAnimCategory.CINEMATIC -> blendRgb(paletteColor, spec.accentColor, 0.25f)
            else -> if (isCurrentSeg) blendRgb(paletteColor, spec.accentColor, 0.38f) else paletteColor
        }
        return if (isCurrentSeg && coding.activeWordColor != CodingColorOption.CYAN.argb) {
            coding.activeWordColor
        } else {
            styled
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
            cachedMonoReg = runCatching { Gfx.font(context, "jetbrains_mono", 400, false) }
                .getOrDefault(Typeface.MONOSPACE)
        }
        if (cachedFont != font || cachedFontWeight != weight || cachedCodeFace == null) {
            val w = weight.coerceIn(400, 800)
            cachedCodeFace = when (font) {
                StudioFont.MONO -> runCatching { Gfx.font(context, "jetbrains_mono", w, false) }.getOrDefault(Typeface.MONOSPACE)
                else -> runCatching { Gfx.font(context, font.resName, w, font.italic) }.getOrDefault(cachedMonoBold ?: Typeface.MONOSPACE)
            }
            cachedFont = font
            cachedFontWeight = w
        }
    }

    private fun buildSlug(title: String): String {
        val clean = title.lowercase().replace(Regex("[^a-z0-9\\s]+"), "").trim()
        return clean.split(Regex("\\s+")).take(3).joinToString("_").ifBlank { "valora" }
    }

    private fun buildPascalType(text: String): String {
        val clean = text.replace(Regex("[^A-Za-z0-9\\s]+"), "").trim()
        val parts = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        if (parts.isEmpty()) return "Valora"
        return parts.joinToString("") { it.lowercase().replaceFirstChar { c -> c.uppercaseChar() } }
    }
}
