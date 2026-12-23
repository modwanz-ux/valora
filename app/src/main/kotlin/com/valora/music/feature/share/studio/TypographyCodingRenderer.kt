package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dedicated, 100% deterministic cinematic Rust-IDE Typography Coding engine
 * modeled directly on the reference video (1000920167.mp4):
 *
 * - Pitch-black OLED dark studio backdrop with soft radial spotlight vignette
 * - Authentic Rust code formatting of every synced lyric line (`fn slug() -> ... {`,
 *   chained methods `word.method(arg);`, `Type::field.with(Arg);`, indented `.chain("str");`)
 * - Vibrant OLED syntax highlighting (amber/orange, electric purple, emerald teal, sky cyan,
 *   gold parens, and crimson red with wavy error squiggle `~~~~` on dramatic words)
 * - Cinematic macro camera that smoothly zooms in & pans to track the glowing typing cursor `|`,
 *   with subtle macro-lens roll tilt and smooth zoom-out reveals on line breaks showing the editor
 *   tab/breadcrumb, green git diff gutter, and bottom `TERMINAL | OUTPUT | PROBLEMS` (`cargo run`)
 * - Signature glossy vertical mirror reflection directly underneath the active typing line
 * - Adaptive layout for 9:16 Portrait, 1:1 Square, and 16:9 Landscape (identical in Live Preview
 *   and MP4 Export)
 */
internal class TypographyCodingRenderer {

    private data class CodeSegment(
        val text: String,
        val role: Int,
        val startMs: Long,
        val endMs: Long,
        val isError: Boolean = false,
        val isSelectedBox: Boolean = false,
    )

    private data class CodeLine(
        val lineIndex: Int,
        val indentSpaces: Int,
        val startMs: Long,
        val endMs: Long,
        val segments: List<CodeSegment>,
    )

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(sharpFlags)
    private val uiPaint = TextPaint(sharpFlags)
    private val wavyPath = Path()
    private val rectTmp = RectF()

    private var cachedFont: StudioFont? = null
    private var cachedCodeFace: Typeface? = null
    private var cachedMonoBold: Typeface? = null
    private var cachedMonoReg: Typeface? = null

    // Lightweight cache for formatted Rust code lines
    private var cachedLinesHash: Int = 0
    private var cachedCodeLines: List<CodeLine> = emptyList()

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
        val animSpeed = coding.animSpeed.coerceIn(0.45f, 2.0f)
        val tSec = (songPosMs / 1000f) * animSpeed

        ensureTypefaces(context, coding.font)
        val codeFace = cachedCodeFace ?: Typeface.MONOSPACE
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val slug = buildSlug(title)
        val typeName = buildPascalType(artist.ifBlank { title })
        val codeLines = ensureCodeLines(syncedLines, slug)

        // 1. Pure Pitch-Black OLED Backdrop
        canvas.drawColor(0xFF020306.toInt())

        val lighting = coding.lightingIntensity.coerceIn(0f, 1.3f)
        if (lighting > 0.02f) {
            bgPaint.shader = RadialGradient(
                wf * 0.50f,
                hf * 0.48f,
                max(wf, hf) * 0.62f,
                intArrayOf(
                    Gfx.withAlpha(0xFF0E1320.toInt(), (0.58f * lighting).coerceAtMost(0.75f)),
                    Gfx.withAlpha(0xFF05070C.toInt(), 0.35f),
                    0xFF000000.toInt(),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
            bgPaint.shader = null
        }

        // World typography metrics (proportional to minDim so 9:16, 1:1, and 16:9 all look razor sharp)
        val baseFontPx = (minDim * 0.072f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(18f, 96f)
        val lineStepY = (baseFontPx * coding.lineSpacing.coerceIn(1.05f, 1.75f) * 1.18f).coerceAtLeast(baseFontPx * 1.35f)
        val indentUnitPx = baseFontPx * 0.60f

        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx

        // Determine active line & exact live typing cursor world coordinates
        val activeIdx = findActiveCodeLineIndex(codeLines, songPosMs)
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)

        val headerRowY = -lineStepY * 1.15f
        val activeLineY: Float
        val cursorWorldX: Float
        val cursorIsError: Boolean
        val lineTransitionPullback: Float
        val prevCursorJumpDx: Float

        if (activeIdx in codeLines.indices) {
            val activeLine = codeLines[activeIdx]
            activeLineY = activeIdx * lineStepY
            val cursorInfo = computeCursorWorldX(activeLine, songPosMs, indentUnitPx, typingBoost)
            cursorWorldX = cursorInfo.first
            cursorIsError = cursorInfo.second

            // Smooth zoom-out breath right at line entry / end of line (matches 00:05, 00:11, 00:18, 00:25)
            val sinceLineStart = (songPosMs - activeLine.startMs).coerceAtLeast(0L).toFloat()
            val untilLineEnd = (activeLine.endMs - songPosMs).coerceAtLeast(0L).toFloat()
            val entryPull = (1f - easeCubicOut((sinceLineStart / 340f).coerceIn(0f, 1f)))
            val exitPull = if (untilLineEnd < 240f) (1f - easeCubicOut((untilLineEnd / 240f).coerceIn(0f, 1f))) * 0.72f else 0f
            lineTransitionPullback = max(entryPull, exitPull).coerceIn(0f, 1f)
            prevCursorJumpDx = if (sinceLineStart < 220f) (1f - sinceLineStart / 220f) * baseFontPx * 2.2f else 0f
        } else {
            activeLineY = 0f
            cursorWorldX = indentUnitPx * 2f
            cursorIsError = false
            lineTransitionPullback = 0.65f
            prevCursorJumpDx = 0f
        }

        // Smooth deterministic camera zoom & cursor-tracking pan
        val isPortrait = hf > wf * 1.1f
        val isSquare = abs(wf - hf) < minDim * 0.15f
        val baseZoom = when {
            isPortrait -> 1.48f
            isSquare -> 1.28f
            else -> 1.18f
        } * coding.panelScale.coerceIn(0.75f, 1.20f)

        val pullZoomFactor = 1f - 0.34f * lineTransitionPullback
        val breatheZoom = 1f + 0.028f * sin(tSec * 1.15f)
        val camZoom = (baseZoom * pullZoomFactor * breatheZoom).coerceIn(0.68f, 2.25f)

        // Subtle cinematic macro-lens tilt (-2.8° .. +1.2° organic sway)
        val camTiltDeg = (-1.8f + 1.4f * sin(tSec * 0.62f) + 0.6f * cos(tSec * 1.1f)) * (0.4f + 0.6f * coding.animSpeed.coerceIn(0.5f, 1.5f))

        // Screen anchor point where the live glowing cursor rests (with user manual offsets)
        val focusScreenX = wf * (0.54f + coding.lyricsOffsetX * 0.7f + coding.panelOffsetX * 0.5f)
        val focusScreenY = hf * (0.52f + coding.lyricsOffsetY * 0.7f + coding.panelOffsetY * 0.5f)

        // Smooth camera world target: follows cursor tightly when zoomed in, relaxes slightly on pull-back
        val camTargetX = lerp(cursorWorldX - baseFontPx * 0.6f, cursorWorldX * 0.55f + baseFontPx * 2.5f, lineTransitionPullback * 0.65f)
        val camTargetY = activeLineY + lineTransitionPullback * lineStepY * 0.25f

        canvas.save()
        // Apply cinematic macro camera transform
        canvas.translate(focusScreenX, focusScreenY)
        canvas.rotate(camTiltDeg)
        canvas.scale(camZoom, camZoom)
        canvas.translate(-camTargetX, -camTargetY)

        val worldLeft = -wf * 0.65f
        val worldRight = wf * 2.6f

        // 2. Editor Top Chrome (Tab Bar + Breadcrumb visible on zoom-out / top of file)
        val chromeTopY = headerRowY - lineStepY * 2.35f
        drawEditorTopChrome(
            canvas = canvas,
            left = -baseFontPx * 1.8f,
            topY = chromeTopY,
            width = wf * 1.6f,
            baseFontPx = baseFontPx,
            slug = slug,
            monoBold = monoBold,
            monoReg = monoReg,
            theme = theme,
        )

        // 3. Function Header Line: `fn <slug>() -> <Type> {`
        drawFunctionHeaderLine(
            canvas = canvas,
            x = 0f,
            baselineY = headerRowY,
            slug = slug,
            typeName = typeName,
            baseFontPx = baseFontPx,
            codeFace = codeFace,
            theme = theme,
            alpha = if (activeIdx <= 2) 0.85f else 0.42f,
        )

        // 4. Render Visible Code Lines (past typed lines + active line with mirror reflection)
        val minVisibleRow = (activeIdx - 6).coerceAtLeast(0)
        val maxVisibleRow = (activeIdx + 1).coerceAtMost(codeLines.lastIndex)

        for (row in minVisibleRow..maxVisibleRow) {
            val cl = codeLines[row]
            val rowY = row * lineStepY
            val isCurrent = row == activeIdx
            val isFuture = row > activeIdx

            // Strictly hide future lines until their timestamp (just like 1000920167.mp4!)
            if (isFuture && songPosMs < cl.startMs) continue

            // Subtle dark-slate active line spotlight bar + green git diff gutter bar
            if (isCurrent) {
                val barTop = rowY - baseFontPx * 0.96f
                val barBot = rowY + baseFontPx * 0.34f
                val panelAlpha = coding.panelAlpha.coerceIn(0.35f, 1.0f)
                fillPaint.shader = LinearGradient(
                    worldLeft,
                    barTop,
                    worldRight,
                    barTop,
                    intArrayOf(
                        Gfx.withAlpha(0xFF0E131F.toInt(), panelAlpha * 0.85f),
                        Gfx.withAlpha(0xFF161D2E.toInt(), panelAlpha * 0.95f),
                        Gfx.withAlpha(0xFF0E131F.toInt(), panelAlpha * 0.70f),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(worldLeft, barTop, worldRight, barBot, fillPaint)
                fillPaint.shader = null

                // Faint top/bottom hairline on active line highlight
                fillPaint.color = 0x1EFFFFFF
                canvas.drawRect(worldLeft, barTop, worldRight, barTop + 1f, fillPaint)
                canvas.drawRect(worldLeft, barBot - 1f, worldRight, barBot, fillPaint)
            }

            // Left line-number & green git-added gutter bar (matches 00:12)
            val gutterX = -baseFontPx * 1.45f
            fillPaint.color = Gfx.withAlpha(theme.greenColor, if (isCurrent) 0.72f else 0.25f)
            canvas.drawRect(
                gutterX + baseFontPx * 0.85f,
                rowY - baseFontPx * 0.85f,
                gutterX + baseFontPx * 0.96f,
                rowY + baseFontPx * 0.25f,
                fillPaint,
            )
            uiPaint.typeface = monoReg
            uiPaint.textSize = baseFontPx * 0.46f
            uiPaint.color = if (isCurrent) 0x88C8D4EE.toInt() else 0x3A7A8BA8
            uiPaint.clearShadowLayer()
            canvas.drawText(String.format("%02d", (row + 2).coerceAtMost(99)), gutterX, rowY - baseFontPx * 0.12f, uiPaint)

            val distFromActive = abs(activeIdx - row)
            val rowAlpha = when {
                isCurrent -> 1.0f
                distFromActive == 1 -> 0.72f
                distFromActive == 2 -> 0.48f
                distFromActive == 3 -> 0.30f
                else -> 0.16f
            }

            val lineStartX = cl.indentSpaces * indentUnitPx

            if (isCurrent) {
                // Draw glossy mirror reflection underneath the active typing line FIRST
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
                    typingBoost = typingBoost,
                    cursorWorldX = cursorWorldX,
                    cursorIsError = cursorIsError,
                )

                // Draw crisp active typed Rust line + glowing cursor + wavy error underline
                drawCodeLineSegments(
                    canvas = canvas,
                    line = cl,
                    songPosMs = songPosMs,
                    startX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    codeFace = codeFace,
                    alpha = rowAlpha,
                    liveTyping = true,
                    coding = coding,
                    theme = theme,
                    typingBoost = typingBoost,
                )

                // Glowing vertical typing cursor `|` (white or crimson red on error words) + motion trail
                drawGlowingTypingCursor(
                    canvas = canvas,
                    cursorX = cursorWorldX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    isError = cursorIsError,
                    coding = coding,
                    theme = theme,
                    jumpTrailDx = prevCursorJumpDx,
                )
            } else {
                drawCodeLineSegments(
                    canvas = canvas,
                    line = cl,
                    songPosMs = songPosMs,
                    startX = lineStartX,
                    baselineY = rowY,
                    baseFontPx = baseFontPx,
                    codeFace = codeFace,
                    alpha = rowAlpha,
                    liveTyping = false,
                    coding = coding,
                    theme = theme,
                    typingBoost = typingBoost,
                )
            }
        }

        // 5. Bottom Cargo Terminal Strip (visible on zoom-out transitions, matches 00:25 & 00:31)
        val terminalTopY = (max(activeIdx, 0) + 2.3f) * lineStepY
        drawBottomCargoTerminal(
            canvas = canvas,
            left = -baseFontPx * 1.8f,
            topY = terminalTopY,
            width = wf * 1.65f,
            baseFontPx = baseFontPx,
            slug = slug,
            activeRowNum = (activeIdx + 2).coerceAtLeast(1),
            monoBold = monoBold,
            monoReg = monoReg,
            theme = theme,
        )

        canvas.restore() // end macro camera transform

        // 6. Cinematic Studio Edge Vignette (locks focus onto glowing center code, zero hard edges)
        drawStudioVignette(canvas, wf, hf, lighting)
    }

    // =========================================================================
    // CODE LINE RENDERING & GLOSSY MIRROR REFLECTION
    // =========================================================================
    private fun drawCodeLineSegments(
        canvas: Canvas,
        line: CodeLine,
        songPosMs: Long,
        startX: Float,
        baselineY: Float,
        baseFontPx: Float,
        codeFace: Typeface,
        alpha: Float,
        liveTyping: Boolean,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        typingBoost: Float,
    ) {
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        val glowStrength = coding.glowIntensity.coerceIn(0f, 1f)
        val glowR = (baseFontPx * 0.30f * glowStrength).coerceAtMost(22f)

        var x = startX
        for (i in line.segments.indices) {
            val seg = line.segments[i]
            if (liveTyping && songPosMs < seg.startMs) break

            val visibleText = if (liveTyping) {
                val segDur = (seg.endMs - seg.startMs).coerceAtLeast(65L).toFloat()
                val elapsed = (songPosMs - seg.startMs).coerceAtLeast(0L).toFloat()
                val typeWindow = (segDur * (0.72f / typingBoost)).coerceIn(32f, segDur)
                val frac = (elapsed / typeWindow).coerceIn(0f, 1f)
                val count = max(1, (seg.text.length * frac).roundToInt().coerceIn(1, seg.text.length))
                seg.text.substring(0, count)
            } else {
                seg.text
            }

            val isCurrentSeg = liveTyping && (
                (i == line.segments.lastIndex) ||
                    (songPosMs < line.segments[i + 1].startMs)
                )

            val segColor = resolveSegmentColor(seg, isCurrentSeg, coding, theme)
            val visW = textPaint.measureText(visibleText)

            // Subtle VS Code selection highlight box (like `remember` at 00:28-00:29)
            if (seg.isSelectedBox && visW > 6f) {
                fillPaint.shader = null
                fillPaint.color = Gfx.withAlpha(0xFF1D3B5E.toInt(), alpha * 0.65f)
                canvas.drawRoundRect(
                    x - 2f,
                    baselineY - baseFontPx * 0.88f,
                    x + visW + 2f,
                    baselineY + baseFontPx * 0.22f,
                    4f,
                    4f,
                    fillPaint,
                )
            }

            textPaint.color = Gfx.withAlpha(segColor, alpha)
            if (glowR > 0.8f && (liveTyping || alpha > 0.45f)) {
                val gAlpha = if (isCurrentSeg) 0.78f * glowStrength * alpha else 0.36f * glowStrength * alpha
                textPaint.setShadowLayer(
                    if (isCurrentSeg) glowR else glowR * 0.62f,
                    0f,
                    0f,
                    Gfx.withAlpha(segColor, gAlpha.coerceIn(0f, 0.90f)),
                )
            } else {
                textPaint.clearShadowLayer()
            }

            canvas.drawText(visibleText, x, baselineY, textPaint)

            // Crimson wavy error squiggle underline on dramatic/error tokens (00:04, 00:23, 00:25)
            if (seg.isError && visW > 6f) {
                drawWavyErrorSquiggle(
                    canvas = canvas,
                    x = x,
                    y = baselineY + baseFontPx * 0.14f,
                    width = visW,
                    color = Gfx.withAlpha(0xFFFF2E4C.toInt(), alpha * 0.92f),
                    baseFontPx = baseFontPx,
                )
            }

            x += visW
        }
        textPaint.clearShadowLayer()
    }

    /**
     * Signature vertically-flipped faint OLED mirror reflection directly under the active line
     * (visible throughout 1000920167.mp4 at 00:00-00:30).
     */
    private fun drawActiveLineMirrorReflection(
        canvas: Canvas,
        line: CodeLine,
        songPosMs: Long,
        startX: Float,
        baselineY: Float,
        baseFontPx: Float,
        codeFace: Typeface,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        typingBoost: Float,
        cursorWorldX: Float,
        cursorIsError: Boolean,
    ) {
        val reflectAlpha = (0.20f + 0.10f * coding.glowIntensity.coerceIn(0f, 1f)).coerceIn(0.10f, 0.32f)
        val mirrorAxisY = baselineY + baseFontPx * 0.26f

        canvas.save()
        canvas.translate(0f, mirrorAxisY)
        canvas.scale(1f, -0.78f)
        canvas.translate(0f, -baselineY)

        drawCodeLineSegments(
            canvas = canvas,
            line = line,
            songPosMs = songPosMs,
            startX = startX,
            baselineY = baselineY,
            baseFontPx = baseFontPx,
            codeFace = codeFace,
            alpha = reflectAlpha,
            liveTyping = true,
            coding = coding,
            theme = theme,
            typingBoost = typingBoost,
        )

        // Reflected cursor faint beam
        val curCol = if (cursorIsError) 0xFFFF3B56.toInt() else Color.WHITE
        fillPaint.shader = null
        fillPaint.color = Gfx.withAlpha(curCol, reflectAlpha * 0.9f)
        val pipeW = max(2.5f, baseFontPx * 0.085f)
        canvas.drawRect(cursorWorldX + 2f, baselineY - baseFontPx * 0.80f, cursorWorldX + 2f + pipeW, baselineY + baseFontPx * 0.12f, fillPaint)

        canvas.restore()

        // Soft vertical fade mask over the reflection so it melts cleanly into black
        fillPaint.shader = LinearGradient(
            0f,
            mirrorAxisY,
            0f,
            mirrorAxisY + baseFontPx * 0.95f,
            intArrayOf(0x28020306, 0xCC020306.toInt(), 0xFF020306.toInt()),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(startX - baseFontPx * 2f, mirrorAxisY, startX + baseFontPx * 36f, mirrorAxisY + baseFontPx * 1.05f, fillPaint)
        fillPaint.shader = null
    }

    private fun drawGlowingTypingCursor(
        canvas: Canvas,
        cursorX: Float,
        baselineY: Float,
        baseFontPx: Float,
        isError: Boolean,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        jumpTrailDx: Float,
    ) {
        val cursorColor = if (isError) 0xFFFF3855.toInt() else Color.WHITE
        val pipeW = max(3f, baseFontPx * 0.095f)
        val topY = baselineY - baseFontPx * 0.88f
        val botY = baselineY + baseFontPx * 0.18f

        // Subtle cursor motion-trail ghost echoes on line jump (matches 00:05-00:06)
        if (jumpTrailDx > 2f) {
            fillPaint.shader = null
            for (g in 1..3) {
                val gx = cursorX - jumpTrailDx * (g * 0.32f)
                val ga = (0.32f - g * 0.09f).coerceAtLeast(0.05f)
                fillPaint.color = Gfx.withAlpha(cursorColor, ga)
                canvas.drawRoundRect(gx, topY, gx + pipeW, botY, pipeW * 0.4f, pipeW * 0.4f, fillPaint)
            }
        }

        // Outer OLED cursor bloom
        val glowStrength = (0.45f + 0.55f * coding.glowIntensity.coerceIn(0f, 1f))
        fillPaint.shader = RadialGradient(
            cursorX + pipeW * 0.5f,
            (topY + botY) * 0.5f,
            baseFontPx * 0.85f,
            intArrayOf(Gfx.withAlpha(cursorColor, 0.55f * glowStrength), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cursorX + pipeW * 0.5f, (topY + botY) * 0.5f, baseFontPx * 0.85f, fillPaint)
        fillPaint.shader = null

        // Crisp luminous cursor core
        fillPaint.color = cursorColor
        canvas.drawRoundRect(cursorX + 2f, topY, cursorX + 2f + pipeW, botY, pipeW * 0.45f, pipeW * 0.45f, fillPaint)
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
    // TOP EDITOR CHROME, FUNCTION HEADER & BOTTOM CARGO TERMINAL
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

        // Tab strip background
        fillPaint.shader = null
        fillPaint.color = 0xAA0A0D14.toInt()
        canvas.drawRect(left, topY, left + width, topY + tabH, fillPaint)

        // Active `.rs` tab with amber unsaved dot ● (matches 00:00)
        uiPaint.typeface = monoBold
        uiPaint.color = 0xCCFFFFFF.toInt()
        val tabLabel = "$slug.rs"
        canvas.drawText(tabLabel, left + font * 1.4f, topY + tabH * 0.65f, uiPaint)
        val tabW = uiPaint.measureText(tabLabel)
        fillPaint.color = 0xFFFACC15.toInt()
        canvas.drawCircle(left + font * 2.2f + tabW, topY + tabH * 0.52f, font * 0.22f, fillPaint)

        // Breadcrumb below tab: `src > slug.rs > fn slug`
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
        theme: CodingSyntaxTheme,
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
        monoBold: Typeface,
        monoReg: Typeface,
        theme: CodingSyntaxTheme,
    ) {
        val font = baseFontPx * 0.36f
        fillPaint.shader = null
        fillPaint.color = 0xCC07090F.toInt()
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

        // Terminal lines (`$ cargo run`)
        val cmdY = topY + font * 3.4f
        uiPaint.color = Gfx.withAlpha(theme.greenColor, 0.72f)
        canvas.drawText("valora/$slug (main*) $ ", left + font * 1.4f, cmdY, uiPaint)
        val promptW = uiPaint.measureText("valora/$slug (main*) $ ")
        uiPaint.color = 0xB8FFFFFF.toInt()
        canvas.drawText("cargo run", left + font * 1.4f + promptW, cmdY, uiPaint)

        uiPaint.color = 0x8094A8C8.toInt()
        canvas.drawText("   Compiling $slug v1.0.0 (src/$slug.rs:$activeRowNum)", left + font * 1.4f, cmdY + font * 1.55f, uiPaint)
        uiPaint.color = Gfx.withAlpha(theme.accentPinkColor, 0.70f)
        canvas.drawText("   Running `target/release/$slug` — synced audio stream", left + font * 1.4f, cmdY + font * 3.0f, uiPaint)
    }

    private fun drawStudioVignette(canvas: Canvas, wf: Float, hf: Float, lighting: Float) {
        val edgeDark = (0.94f - 0.10f * lighting).coerceIn(0.75f, 0.96f)
        bgPaint.shader = RadialGradient(
            wf * 0.50f,
            hf * 0.50f,
            max(wf, hf) * 0.64f,
            intArrayOf(
                Color.TRANSPARENT,
                Gfx.withAlpha(0xFF000000.toInt(), 0.25f),
                Gfx.withAlpha(0xFF000000.toInt(), edgeDark),
            ),
            floatArrayOf(0.32f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null
    }

    // =========================================================================
    // LYRIC-TO-RUST CODE FORMATTER (Deterministic & Timestamp-Preserving)
    // =========================================================================
    private fun ensureCodeLines(lines: List<SyncedLyricLine>, slug: String): List<CodeLine> {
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
                        CodeSegment(slug, ROLE_ORANGE, 0L, 600L),
                        CodeSegment(".", ROLE_CYAN, 600L, 700L),
                        CodeSegment("play", ROLE_PURPLE, 700L, 1200L),
                        CodeSegment("(", ROLE_GOLD, 1200L, 1300L),
                        CodeSegment("\"VALORA\"", ROLE_CYAN, 1300L, 2000L),
                        CodeSegment(");", ROLE_GOLD, 2000L, 2200L),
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

        fun pascalIdent(s: String): String {
            val c = cleanIdent(s)
            return c.replaceFirstChar { it.uppercaseChar() }
        }

        when {
            rawWords.size == 1 -> {
                val w0 = rawWords[0]
                val err = isErrorWord(w0.text)
                segs.add(CodeSegment(cleanIdent(w0.text), if (err) ROLE_RED else ROLE_CYAN, w0.startMs, w0.endMs, isError = err))
                segs.add(CodeSegment("();", ROLE_GOLD, w0.endMs - 30L, w0.endMs))
            }

            rawWords.size == 2 -> {
                val (w0, w1) = rawWords
                val err1 = isErrorWord(w1.text)
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, w0.startMs, w0.endMs))
                segs.add(CodeSegment(".", ROLE_PURPLE, w0.endMs - 20L, w1.startMs.coerceAtLeast(w0.endMs)))
                segs.add(
                    CodeSegment(
                        cleanIdent(w1.text),
                        if (err1) ROLE_RED else ROLE_GOLD,
                        w1.startMs,
                        w1.endMs,
                        isError = err1,
                        isSelectedBox = index % 5 == 3 && !err1,
                    ),
                )
                segs.add(CodeSegment("();", ROLE_GOLD, w1.endMs - 30L, w1.endMs))
            }

            pattern == 0 -> {
                // Pattern 0: `word0.word1_word2(word3_word4);` (like `pain.is_never(permanent);`)
                val w0 = rawWords[0]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_ORANGE, w0.startMs, w0.endMs))
                segs.add(CodeSegment(".", ROLE_PURPLE, w0.endMs - 20L, rawWords[1].startMs.coerceAtLeast(w0.endMs)))

                val splitMid = (rawWords.size / 2).coerceIn(1, rawWords.size - 1)
                for (i in 1 until splitMid) {
                    val wi = rawWords[i]
                    val prefix = if (i > 1) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_PURPLE, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment("(", ROLE_GOLD, rawWords[splitMid].startMs - 20L, rawWords[splitMid].startMs))
                for (i in splitMid until rawWords.size) {
                    val wi = rawWords[i]
                    val prefix = if (i > splitMid) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_TEAL, wi.startMs, wi.endMs, isError = err))
                }
                segs.add(CodeSegment(");", ROLE_GOLD, rawWords.last().endMs - 30L, rawWords.last().endMs))
            }

            pattern == 1 -> {
                // Pattern 1: `word0(word1).word2_word3(word4);` (like `but(tonight).its_killing(me);`)
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(cleanIdent(w0.text), ROLE_PURPLE, w0.startMs, w0.endMs))
                segs.add(CodeSegment("(", ROLE_GOLD, w1.startMs - 20L, w1.startMs))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_ORANGE, w1.startMs, w1.endMs))
                segs.add(CodeSegment(").", ROLE_GOLD, w1.endMs - 20L, rawWords[2].startMs.coerceAtLeast(w1.endMs)))

                val hasArg = rawWords.size >= 4
                val methodEnd = if (hasArg) rawWords.size - 1 else rawWords.size
                for (i in 2 until methodEnd) {
                    val wi = rawWords[i]
                    val prefix = if (i > 2) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_CYAN, wi.startMs, wi.endMs, isError = err))
                }
                if (hasArg) {
                    val last = rawWords.last()
                    val errLast = isErrorWord(last.text)
                    segs.add(CodeSegment("(", ROLE_PURPLE, last.startMs - 20L, last.startMs))
                    segs.add(CodeSegment(cleanIdent(last.text), if (errLast) ROLE_RED else ROLE_CYAN, last.startMs, last.endMs, isError = errLast))
                    segs.add(CodeSegment(");", ROLE_PURPLE, last.endMs - 30L, last.endMs))
                } else {
                    segs.add(CodeSegment("();", ROLE_GOLD, rawWords.last().endMs - 30L, rawWords.last().endMs))
                }
            }

            pattern == 2 -> {
                // Pattern 2: `Word0::word1.word2(Word3);` (like `Perfect::house.with(RoseRed);`)
                val w0 = rawWords[0]
                val w1 = rawWords[1]
                segs.add(CodeSegment(pascalIdent(w0.text), ROLE_TEAL, w0.startMs, w0.endMs))
                segs.add(CodeSegment("::", ROLE_GOLD, w0.endMs - 20L, w1.startMs.coerceAtLeast(w0.endMs)))
                segs.add(CodeSegment(cleanIdent(w1.text), ROLE_CYAN, w1.startMs, w1.endMs))
                if (rawWords.size >= 3) {
                    val w2 = rawWords[2]
                    segs.add(CodeSegment(".", ROLE_PURPLE, w1.endMs - 15L, w2.startMs.coerceAtLeast(w1.endMs)))
                    segs.add(CodeSegment(cleanIdent(w2.text), ROLE_PURPLE, w2.startMs, w2.endMs))
                }
                if (rawWords.size >= 4) {
                    segs.add(CodeSegment("(", ROLE_GOLD, rawWords[3].startMs - 15L, rawWords[3].startMs))
                    for (i in 3 until rawWords.size) {
                        val wi = rawWords[i]
                        val err = isErrorWord(wi.text)
                        segs.add(CodeSegment(pascalIdent(wi.text), if (err) ROLE_RED else ROLE_GOLD, wi.startMs, wi.endMs, isError = err))
                    }
                    segs.add(CodeSegment(");", ROLE_GOLD, rawWords.last().endMs - 30L, rawWords.last().endMs))
                } else {
                    segs.add(CodeSegment(";", ROLE_GOLD, rawWords.last().endMs - 30L, rawWords.last().endMs))
                }
            }

            else -> {
                // Pattern 3: `    .word0_word1("Word2");` (like `.lonely("December");`)
                val w0 = rawWords[0]
                segs.add(CodeSegment(".", ROLE_GOLD, w0.startMs - 20L, w0.startMs))
                for (i in 0 until rawWords.size - 1) {
                    val wi = rawWords[i]
                    val prefix = if (i > 0) "_" else ""
                    val err = isErrorWord(wi.text)
                    segs.add(CodeSegment(prefix + cleanIdent(wi.text), if (err) ROLE_RED else ROLE_CYAN, wi.startMs, wi.endMs, isError = err))
                }
                val last = rawWords.last()
                segs.add(CodeSegment("(\"", ROLE_GOLD, last.startMs - 20L, last.startMs))
                segs.add(
                    CodeSegment(
                        pascalIdent(last.text),
                        ROLE_TEAL,
                        last.startMs,
                        last.endMs,
                        isSelectedBox = index % 3 == 0,
                    ),
                )
                segs.add(CodeSegment("\");", ROLE_GOLD, last.endMs - 30L, last.endMs))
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

    private fun computeCursorWorldX(
        line: CodeLine,
        songPosMs: Long,
        indentUnitPx: Float,
        typingBoost: Float,
    ): Pair<Float, Boolean> {
        var x = line.indentSpaces * indentUnitPx
        var err = false
        for (seg in line.segments) {
            if (songPosMs < seg.startMs) break
            val segDur = (seg.endMs - seg.startMs).coerceAtLeast(65L).toFloat()
            val elapsed = (songPosMs - seg.startMs).coerceAtLeast(0L).toFloat()
            val typeWindow = (segDur * (0.72f / typingBoost)).coerceIn(32f, segDur)
            val frac = (elapsed / typeWindow).coerceIn(0f, 1f)
            val count = max(1, (seg.text.length * frac).roundToInt().coerceIn(1, seg.text.length))
            val vis = seg.text.substring(0, count)
            x += textPaint.measureText(vis)
            err = seg.isError
        }
        return x to err
    }

    private fun resolveSegmentColor(
        seg: CodeSegment,
        isCurrentSeg: Boolean,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
    ): Int {
        if (seg.isError) return 0xFFFF2E4C.toInt()
        val paletteColor = when (seg.role) {
            ROLE_ORANGE -> 0xFFFF9E2C.toInt()
            ROLE_PURPLE -> theme.purpleColor
            ROLE_TEAL -> theme.greenColor
            ROLE_CYAN -> theme.keywordColor
            ROLE_GOLD -> theme.stringColor
            ROLE_RED -> 0xFFFF2E4C.toInt()
            else -> coding.textColor
        }
        return if (isCurrentSeg && coding.activeWordColor != CodingColorOption.CYAN.argb) {
            coding.activeWordColor
        } else {
            paletteColor
        }
    }

    private fun ensureTypefaces(context: Context, font: StudioFont) {
        if (cachedMonoBold == null) {
            cachedMonoBold = runCatching { Gfx.font(context, "jetbrains_mono", 700, false) }
                .getOrDefault(Typeface.MONOSPACE)
        }
        if (cachedMonoReg == null) {
            cachedMonoReg = runCatching { Gfx.font(context, "jetbrains_mono", 500, false) }
                .getOrDefault(Typeface.MONOSPACE)
        }
        if (cachedFont != font || cachedCodeFace == null) {
            cachedFont = font
            cachedCodeFace = runCatching { font.typeface(context) }
                .getOrDefault(cachedMonoBold ?: Typeface.MONOSPACE)
        }
    }

    private fun findActiveCodeLineIndex(lines: List<CodeLine>, songPosMs: Long): Int {
        if (lines.isEmpty()) return -1
        var best = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= songPosMs) {
                best = i
            } else {
                break
            }
        }
        return best
    }

    private fun isErrorWord(word: String): Boolean {
        val c = word.lowercase().trim { !it.isLetterOrDigit() }
        return c in ERROR_WORDS
    }

    private fun buildSlug(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "valora" }.take(18)

    private fun buildPascalType(raw: String): String {
        val first = raw.split(Regex("[^A-Za-z0-9]+")).firstOrNull { it.isNotBlank() } ?: "Sound"
        return first.lowercase().replaceFirstChar { it.uppercaseChar() }.take(14)
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        private const val ROLE_ORANGE = 1
        private const val ROLE_PURPLE = 2
        private const val ROLE_TEAL = 3
        private const val ROLE_CYAN = 4
        private const val ROLE_GOLD = 5
        private const val ROLE_RED = 6

        private val ERROR_WORDS = setOf(
            "killing", "kill", "pain", "torture", "passed", "red", "rosered", "blood", "cry",
            "hurt", "broken", "die", "dead", "burn", "flames", "insane", "wrong", "hate",
            "luka", "sakit", "hancur", "hilang", "pergi", "tangis", "mati", "benci",
        )
    }
}
