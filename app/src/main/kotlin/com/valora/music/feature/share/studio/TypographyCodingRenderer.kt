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
import android.text.TextUtils
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dedicated, completely self-contained rendering engine for the "Typography Coding" GAYA mode.
 *
 * Visual architecture modeled directly on the Hyprland / Neovim / Kitty / btop++ / Rust TUI
 * reference aesthetic (16:9 dark coding desktop):
 * - Top minimal Waybar status strip (workspace pills, active file, PipeWire audio tag)
 * - Main Hero Coding Editor window (tabs, breadcrumbs, line numbers, active line highlight,
 *   dimmed contextual code scaffolding, deterministic timestamp-synced word/character typing
 *   with blinking cursor `|`, multi-color syntax highlighting, active word glow & wavy diagnostic
 *   accent, and Neovim statusline footer)
 * - Top-Right `valora_player` Rust TUI Now Playing panel (customizable album artwork scale &
 *   position, song title, artist, lossless audio telemetry, live progress bar)
 * - Bottom-Right `btop++` segmented LED dot-matrix audio spectrum visualizer (cyan -> green ->
 *   amber cells driven deterministically by song timestamp & lyric vocal energy) + process rows
 *
 * Guarantees:
 * - 100% deterministic function of [songPosMs]: Live Preview and Full HD MP4 export produce
 *   identical frames at every timestamp with zero drift, flicker, or frame-to-frame state bleed.
 * - Completely isolated from Bunga & Anime Cinematic engines.
 */
internal class TypographyCodingRenderer {

    private data class WordSpan(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val syntaxRole: Int,
        val emphatic: Boolean,
    )

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = TextPaint(sharpFlags)
    private val monoUiPaint = TextPaint(sharpFlags)
    private val rectTmp = RectF()
    private val clipPath = Path()

    private var cachedFont: StudioFont? = null
    private var cachedTypeface: Typeface? = null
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
        val coding = config.codingConfig
        val theme = coding.syntaxTheme
        val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtLeast(0L)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.4f, 2.2f)

        ensureTypefaces(context, coding.font)
        val lyricFace = cachedTypeface ?: Typeface.MONOSPACE
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val slug = buildSlug(title)

        // 1. Desktop backdrop & controlled ambient lighting
        drawBackdrop(canvas, wf, hf, theme, coding.lightingIntensity.coerceIn(0f, 1.3f))

        // 2. Top Waybar status strip
        val topBarH = hf * 0.050f
        drawWaybar(canvas, wf, hf, topBarH, slug, songPosMs, theme, monoBold, monoReg)

        // 3. Layout geometry for tiled Hyprland panels (16:9 proportional)
        val marginX = wf * 0.022f
        val gap = wf * 0.015f
        val contentTop = topBarH + hf * 0.018f
        val contentBot = hf * 0.968f
        val contentH = (contentBot - contentTop).coerceAtLeast(hf * 0.5f)
        val totalW = wf - marginX * 2f

        val baseEditorW = totalW * 0.625f
        val baseEditorH = contentH
        val baseEditorCx = marginX + baseEditorW * 0.5f
        val baseEditorCy = contentTop + baseEditorH * 0.5f

        val pScale = coding.panelScale.coerceIn(0.75f, 1.20f)
        val editorW = (baseEditorW * pScale).coerceAtMost(wf * 0.94f)
        val editorH = (baseEditorH * pScale).coerceAtMost(hf * 0.90f)
        val editorLeft = (baseEditorCx - editorW * 0.5f + coding.panelOffsetX * wf)
            .coerceIn(wf * 0.01f, wf - editorW - wf * 0.01f)
        val editorTop = (baseEditorCy - editorH * 0.5f + coding.panelOffsetY * hf)
            .coerceIn(topBarH + 4f, hf - editorH - hf * 0.01f)
        val editorRect = RectF(editorLeft, editorTop, editorLeft + editorW, editorTop + editorH)

        // Right column stacked panels (Now Playing TUI + btop++ Visualizer)
        val rightLeft = marginX + baseEditorW + gap
        val rightW = (wf - marginX - rightLeft).coerceAtLeast(wf * 0.24f)
        val rightGapY = hf * 0.018f
        val playerH = contentH * 0.465f
        val btopH = (contentH - playerH - rightGapY).coerceAtLeast(hf * 0.25f)

        val playerRect = RectF(rightLeft, contentTop, rightLeft + rightW, contentTop + playerH)
        val btopRect = RectF(rightLeft, playerRect.bottom + rightGapY, rightLeft + rightW, contentTop + contentH)

        // Draw right companion panels first so scaled main coding panel stays crisply on top if expanded
        drawPlayerTuiPanel(
            canvas = canvas,
            rect = playerRect,
            wf = wf,
            hf = hf,
            title = title,
            artist = artist,
            songPosMs = songPosMs,
            songDurationMs = songDurationMs,
            coverBmp = coverBmp,
            coding = coding,
            theme = theme,
            monoBold = monoBold,
            monoReg = monoReg,
        )

        val activeIdx = findActiveLineIndex(syncedLines, songPosMs)
        val vocalEnergy = computeVocalEnergy(syncedLines, activeIdx, songPosMs)

        drawBtopVisualizerPanel(
            canvas = canvas,
            rect = btopRect,
            hf = hf,
            tSec = tSec,
            vocalEnergy = vocalEnergy,
            coding = coding,
            theme = theme,
            monoBold = monoBold,
            monoReg = monoReg,
        )

        // Draw Main Coding Editor Panel (Primary Focus)
        drawCodingEditorPanel(
            canvas = canvas,
            rect = editorRect,
            hf = hf,
            slug = slug,
            title = title,
            artist = artist,
            username = config.username,
            songPosMs = songPosMs,
            syncedLines = syncedLines,
            activeIdx = activeIdx,
            coding = coding,
            theme = theme,
            lyricFace = lyricFace,
            monoBold = monoBold,
            monoReg = monoReg,
        )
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
        if (cachedFont != font || cachedTypeface == null) {
            cachedFont = font
            cachedTypeface = runCatching { font.typeface(context) }
                .getOrDefault(cachedMonoBold ?: Typeface.MONOSPACE)
        }
    }

    // =========================================================================
    // 1. BACKDROP & AMBIENT LIGHTING
    // =========================================================================
    private fun drawBackdrop(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        theme: CodingSyntaxTheme,
        lighting: Float,
    ) {
        bgPaint.shader = LinearGradient(
            0f,
            0f,
            wf,
            hf,
            intArrayOf(0xFF070911.toInt(), 0xFF101022.toInt(), 0xFF080A14.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)

        if (lighting > 0.02f) {
            // Subtle top-left cyan/blue ambient glow
            bgPaint.shader = RadialGradient(
                wf * 0.14f,
                hf * 0.12f,
                wf * 0.52f,
                intArrayOf(Gfx.withAlpha(theme.borderStartColor, (0.16f * lighting).coerceAtMost(0.32f)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)

            // Subtle bottom-right magenta/violet ambient glow (matching Hyprland wallpaper edge light)
            bgPaint.shader = RadialGradient(
                wf * 0.88f,
                hf * 0.86f,
                wf * 0.50f,
                intArrayOf(Gfx.withAlpha(theme.borderEndColor, (0.18f * lighting).coerceAtMost(0.35f)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        }
        bgPaint.shader = null
    }

    // =========================================================================
    // 2. TOP WAYBAR STATUS STRIP
    // =========================================================================
    private fun drawWaybar(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        barH: Float,
        slug: String,
        songPosMs: Long,
        theme: CodingSyntaxTheme,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        fillPaint.shader = null
        fillPaint.color = 0xCC0A0D17.toInt()
        canvas.drawRect(0f, 0f, wf, barH, fillPaint)

        fillPaint.color = 0x22FFFFFF
        canvas.drawRect(0f, barH - 1f, wf, barH, fillPaint)

        val cy = barH * 0.5f
        val fontSize = (hf * 0.0175f).coerceAtLeast(9f)
        monoUiPaint.textSize = fontSize
        monoUiPaint.clearShadowLayer()

        // Left: Arch-inspired chevron + workspaces + active window pill
        var x = wf * 0.024f
        monoUiPaint.typeface = monoBold
        monoUiPaint.color = theme.keywordColor
        val iconStr = "▲"
        canvas.drawText(iconStr, x, cy + fontSize * 0.34f, monoUiPaint)
        x += monoUiPaint.measureText(iconStr) + wf * 0.012f

        val wsLabels = arrayOf("1", "2", "3")
        for (i in wsLabels.indices) {
            val isCur = i == 2
            val pillW = fontSize * 1.65f
            val pillH = barH * 0.56f
            rectTmp.set(x, cy - pillH * 0.5f, x + pillW, cy + pillH * 0.5f)
            fillPaint.color = if (isCur) Gfx.withAlpha(theme.keywordColor, 0.24f) else 0x16FFFFFF
            canvas.drawRoundRect(rectTmp, pillH * 0.45f, pillH * 0.45f, fillPaint)
            monoUiPaint.color = if (isCur) theme.keywordColor else 0x88FFFFFF.toInt()
            val tw = monoUiPaint.measureText(wsLabels[i])
            canvas.drawText(wsLabels[i], rectTmp.centerX() - tw * 0.5f, cy + fontSize * 0.34f, monoUiPaint)
            x += pillW + wf * 0.005f
        }

        x += wf * 0.010f
        monoUiPaint.typeface = monoReg
        monoUiPaint.color = 0xBBFFFFFF.toInt()
        canvas.drawText("nvim · $slug.ts", x, cy + fontSize * 0.34f, monoUiPaint)

        // Center: Live lyrics timestamp pill
        val timeStr = ShareRenderers.formatTimeMs(songPosMs)
        val centerText = "● LIVE SYNC · $timeStr"
        monoUiPaint.typeface = monoBold
        val cw = monoUiPaint.measureText(centerText)
        val cpPad = fontSize * 0.85f
        val cpH = barH * 0.58f
        rectTmp.set(wf * 0.5f - cw * 0.5f - cpPad, cy - cpH * 0.5f, wf * 0.5f + cw * 0.5f + cpPad, cy + cpH * 0.5f)
        fillPaint.color = 0x22FFFFFF
        canvas.drawRoundRect(rectTmp, cpH * 0.5f, cpH * 0.5f, fillPaint)
        monoUiPaint.color = theme.greenColor
        canvas.drawText("●", rectTmp.left + cpPad, cy + fontSize * 0.34f, monoUiPaint)
        monoUiPaint.color = 0xE6FFFFFF.toInt()
        val dotW = monoUiPaint.measureText("● ")
        canvas.drawText("LIVE SYNC · $timeStr", rectTmp.left + cpPad + dotW, cy + fontSize * 0.34f, monoUiPaint)

        // Right: PipeWire & theme badge
        monoUiPaint.typeface = monoReg
        val rightText = "PipeWire 48kHz  |  ${theme.label}"
        val rw = monoUiPaint.measureText(rightText)
        monoUiPaint.color = 0xAAFFFFFF.toInt()
        canvas.drawText(rightText, wf - wf * 0.024f - rw, cy + fontSize * 0.34f, monoUiPaint)
    }

    // =========================================================================
    // 3. MAIN CODING EDITOR PANEL (Neovim / Kitty Syntax-Highlighted Lyrics)
    // =========================================================================
    private fun drawCodingEditorPanel(
        canvas: Canvas,
        rect: RectF,
        hf: Float,
        slug: String,
        title: String,
        artist: String,
        username: String,
        songPosMs: Long,
        syncedLines: List<SyncedLyricLine>,
        activeIdx: Int,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        lyricFace: Typeface,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val radius = hf * 0.018f
        drawHyprlandPanelFrame(canvas, rect, radius, coding.panelAlpha, coding.glowIntensity, theme, isPrimary = true)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val tabH = (rect.height() * 0.068f).coerceIn(22f, 52f)
        val breadH = (rect.height() * 0.048f).coerceIn(16f, 36f)
        val statusH = (rect.height() * 0.056f).coerceIn(18f, 42f)

        // A. Editor Tab Bar
        fillPaint.shader = null
        fillPaint.color = 0xAA090C15.toInt()
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + tabH, fillPaint)

        val tabFont = (tabH * 0.40f).coerceAtLeast(9f)
        monoUiPaint.textSize = tabFont
        monoUiPaint.clearShadowLayer()

        val activeTabText = "TS  $slug.ts"
        monoUiPaint.typeface = monoBold
        val activeTabW = (monoUiPaint.measureText(activeTabText) + tabFont * 2.2f).coerceAtMost(rect.width() * 0.44f)
        fillPaint.color = 0xFF131828.toInt()
        canvas.drawRect(rect.left, rect.top, rect.left + activeTabW, rect.top + tabH, fillPaint)
        // Top highlight bar on active tab
        fillPaint.color = theme.keywordColor
        canvas.drawRect(rect.left, rect.top, rect.left + activeTabW, rect.top + max(2f, tabH * 0.07f), fillPaint)

        monoUiPaint.color = theme.keywordColor
        canvas.drawText("TS", rect.left + tabFont * 0.9f, rect.top + tabH * 0.64f, monoUiPaint)
        monoUiPaint.color = 0xF5FFFFFF.toInt()
        val tsW = monoUiPaint.measureText("TS  ")
        val maxFileW = (activeTabW - tsW - tabFont * 1.2f).coerceAtLeast(24f)
        val clippedTabFile = TextUtils.ellipsize("$slug.ts", monoUiPaint, maxFileW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedTabFile, rect.left + tabFont * 0.9f + tsW, rect.top + tabH * 0.64f, monoUiPaint)

        // Inactive tabs (init.lua, hyprland.conf)
        monoUiPaint.typeface = monoReg
        monoUiPaint.color = 0x6EFFFFFF
        var tabX = rect.left + activeTabW + tabFont * 1.1f
        val extraTabs = arrayOf("init.lua", "hyprland.conf")
        for (et in extraTabs) {
            val ew = monoUiPaint.measureText(et)
            if (tabX + ew < rect.right - tabFont) {
                canvas.drawText(et, tabX, rect.top + tabH * 0.64f, monoUiPaint)
                tabX += ew + tabFont * 1.6f
            }
        }

        // B. Breadcrumb Bar
        val breadTop = rect.top + tabH
        fillPaint.color = 0x660D111E.toInt()
        canvas.drawRect(rect.left, breadTop, rect.right, breadTop + breadH, fillPaint)
        fillPaint.color = 0x1AFFFFFF
        canvas.drawRect(rect.left, breadTop + breadH - 1f, rect.right, breadTop + breadH, fillPaint)

        val breadFont = (breadH * 0.44f).coerceAtLeast(8f)
        monoUiPaint.textSize = breadFont
        monoUiPaint.typeface = monoReg
        monoUiPaint.color = 0x80B4C2DE.toInt()
        val artistTag = artist.ifBlank { "valora" }.take(20)
        val breadStr = "src  ›  $slug.ts  ›  ƒ chorus($artistTag)"
        canvas.drawText(
            TextUtils.ellipsize(breadStr, monoUiPaint, rect.width() - breadFont * 2f, TextUtils.TruncateAt.END).toString(),
            rect.left + breadFont * 1.1f,
            breadTop + breadH * 0.66f,
            monoUiPaint,
        )

        // C. Editor Body (Line Gutter + Contextual Code + Synced Typing Lyrics)
        val bodyTop = breadTop + breadH
        val bodyBot = rect.bottom - statusH
        val bodyH = (bodyBot - bodyTop).coerceAtLeast(40f)
        val gutterW = (rect.width() * 0.088f).coerceIn(28f, 68f)
        val codeLeft = rect.left + gutterW + rect.width() * 0.022f
        val codeRight = rect.right - rect.width() * 0.028f
        val codeMaxW = (codeRight - codeLeft).coerceAtLeast(60f)

        // Subtle vertical gutter divider
        fillPaint.color = 0x1AFFFFFF
        canvas.drawRect(rect.left + gutterW, bodyTop, rect.left + gutterW + 1f, bodyBot, fillPaint)

        canvas.save()
        canvas.clipRect(rect.left, bodyTop, rect.right, bodyBot)

        val baseCodeFont = (rect.height() * 0.044f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(11f, 54f)
        val scaffoldFont = (baseCodeFont * 0.66f).coerceIn(9f, 26f)
        val lineStepY = (baseCodeFont * coding.lineSpacing.coerceIn(1.05f, 1.75f)).coerceAtLeast(baseCodeFont * 1.12f)

        // Contextual dimmed code header (lines 01..02)
        val scaffoldY1 = bodyTop + scaffoldFont * 1.65f
        val scaffoldY2 = scaffoldY1 + scaffoldFont * 1.48f
        drawScaffoldCodeLine(
            canvas = canvas,
            gutterLeft = rect.left,
            gutterW = gutterW,
            codeLeft = codeLeft,
            y = scaffoldY1,
            lineNum = "01",
            parts = listOf(
                "import " to theme.purpleColor,
                "{ Story, Audio } " to coding.textColor,
                "from " to theme.purpleColor,
                "'@valora/dsp'" to theme.greenColor,
                ";" to 0x88FFFFFF.toInt(),
            ),
            fontSize = scaffoldFont,
            face = monoReg,
            alpha = 0.42f,
        )
        drawScaffoldCodeLine(
            canvas = canvas,
            gutterLeft = rect.left,
            gutterW = gutterW,
            codeLeft = codeLeft,
            y = scaffoldY2,
            lineNum = "02",
            parts = listOf(
                "export async function " to theme.purpleColor,
                "${slug.take(18)}" to theme.functionColor,
                "(track: " to coding.textColor,
                "Synced" to theme.stringColor,
                ") {" to coding.textColor,
            ),
            fontSize = scaffoldFont,
            face = monoReg,
            alpha = 0.42f,
        )

        // Synced Lyrics Viewport inside Editor Body
        val lyricsAreaTop = scaffoldY2 + scaffoldFont * 1.15f
        val lyricsAreaBot = bodyBot - scaffoldFont * 1.85f
        val lyricsCenterY = (lyricsAreaTop + lyricsAreaBot) * 0.5f + coding.lyricsOffsetY * bodyH
        val lyricsStartX = codeLeft + coding.lyricsOffsetX * codeMaxW

        if (syncedLines.isEmpty()) {
            // Fallback display when track has no synced lyrics
            val fallbackY = lyricsCenterY
            drawActiveLineHighlightBar(canvas, rect.left, rect.right, fallbackY, baseCodeFont, theme)
            textPaint.typeface = lyricFace
            textPaint.textSize = baseCodeFont
            textPaint.color = coding.activeWordColor
            textPaint.clearShadowLayer()
            val msg = "playing(\"${title.take(28)}\");"
            canvas.drawText(
                TextUtils.ellipsize(msg, textPaint, codeMaxW, TextUtils.TruncateAt.END).toString(),
                lyricsStartX,
                fallbackY,
                textPaint,
            )
        } else {
            val safeActiveIdx = activeIdx.coerceIn(0, syncedLines.lastIndex)
            // Show 1 past line, active line centered, and 2 upcoming lines (matching clean hierarchy)
            val startRow = (safeActiveIdx - 1).coerceAtLeast(0)
            val endRow = (safeActiveIdx + 2).coerceAtMost(syncedLines.lastIndex)

            for (row in startRow..endRow) {
                val rel = row - safeActiveIdx
                val baselineY = lyricsCenterY + rel * lineStepY
                if (baselineY < bodyTop - lineStepY || baselineY > bodyBot + lineStepY) continue

                val line = syncedLines[row]
                val lineNumStr = String.format("%02d", (row + 4).coerceAtMost(99))
                val isCurrent = row == safeActiveIdx && songPosMs >= line.startMs - 80L

                if (isCurrent) {
                    drawActiveLineHighlightBar(canvas, rect.left, rect.right, baselineY, baseCodeFont, theme)
                }

                // Gutter line number
                monoUiPaint.typeface = if (isCurrent) monoBold else monoReg
                monoUiPaint.textSize = baseCodeFont * 0.62f
                monoUiPaint.color = if (isCurrent) theme.stringColor else 0x5A8899BB
                monoUiPaint.clearShadowLayer()
                val numW = monoUiPaint.measureText(lineNumStr)
                canvas.drawText(lineNumStr, rect.left + gutterW - numW - gutterW * 0.22f, baselineY - baseCodeFont * 0.06f, monoUiPaint)

                val spans = tokenizeLineWords(line)
                if (isCurrent) {
                    drawActiveCodingLyricLine(
                        canvas = canvas,
                        spans = spans,
                        songPosMs = songPosMs,
                        startX = lyricsStartX,
                        maxW = (codeRight - lyricsStartX).coerceAtLeast(40f),
                        baselineY = baselineY,
                        baseFontSize = baseCodeFont,
                        lyricFace = lyricFace,
                        monoBold = monoBold,
                        coding = coding,
                        theme = theme,
                    )
                } else {
                    val isPast = row < safeActiveIdx
                    drawStaticCodingLyricLine(
                        canvas = canvas,
                        spans = spans,
                        startX = lyricsStartX,
                        maxW = (codeRight - lyricsStartX).coerceAtLeast(40f),
                        baselineY = baselineY,
                        baseFontSize = baseCodeFont * if (isPast) 0.92f else 0.88f,
                        lyricFace = lyricFace,
                        alpha = if (isPast) 0.58f else 0.28f,
                        useSyntaxColors = isPast,
                        coding = coding,
                        theme = theme,
                    )
                }
            }
        }

        // Bottom contextual closing code line
        val closingY = bodyBot - scaffoldFont * 0.65f
        val userTag = username.trim().removePrefix("@").ifBlank { "valora" }
        drawScaffoldCodeLine(
            canvas = canvas,
            gutterLeft = rect.left,
            gutterW = gutterW,
            codeLeft = codeLeft,
            y = closingY,
            lineNum = "··",
            parts = listOf(
                "} " to coding.textColor,
                "// @$userTag · synced" to 0x777E8FB3,
            ),
            fontSize = scaffoldFont,
            face = monoReg,
            alpha = 0.45f,
        )

        canvas.restore() // end body clip

        // D. Neovim Statusline Footer
        val stTop = rect.bottom - statusH
        fillPaint.color = 0xFF0A0D16.toInt()
        canvas.drawRect(rect.left, stTop, rect.right, rect.bottom, fillPaint)
        fillPaint.color = 0x1AFFFFFF
        canvas.drawRect(rect.left, stTop, rect.right, stTop + 1f, fillPaint)

        val stFont = (statusH * 0.42f).coerceAtLeast(8f)
        monoUiPaint.textSize = stFont
        monoUiPaint.clearShadowLayer()

        val isSinging = activeIdx in syncedLines.indices &&
            songPosMs >= syncedLines[activeIdx].startMs &&
            songPosMs <= syncedLines[activeIdx].endMs
        val modeLabel = if (isSinging) "INSERT" else "NORMAL"
        val modeBg = if (isSinging) theme.greenColor else theme.keywordColor

        monoUiPaint.typeface = monoBold
        val modeW = monoUiPaint.measureText(modeLabel) + stFont * 1.5f
        fillPaint.color = modeBg
        canvas.drawRect(rect.left, stTop, rect.left + modeW, rect.bottom, fillPaint)
        monoUiPaint.color = 0xFF090C14.toInt()
        canvas.drawText(modeLabel, rect.left + stFont * 0.75f, stTop + statusH * 0.66f, monoUiPaint)

        // Git branch pill
        val branchStr = " main "
        val branchW = monoUiPaint.measureText(branchStr) + stFont * 0.8f
        fillPaint.color = 0xFF1A2236.toInt()
        canvas.drawRect(rect.left + modeW, stTop, rect.left + modeW + branchW, rect.bottom, fillPaint)
        monoUiPaint.color = theme.keywordColor
        canvas.drawText(branchStr, rect.left + modeW + stFont * 0.4f, stTop + statusH * 0.66f, monoUiPaint)

        // Status text
        monoUiPaint.typeface = monoReg
        monoUiPaint.color = theme.stringColor
        val okText = "✓ $slug · 0 errors"
        canvas.drawText(okText, rect.left + modeW + branchW + stFont * 0.9f, stTop + statusH * 0.66f, monoUiPaint)

        // Right-aligned cursor line info
        val lnInfo = "UTF-8 · TS · Ln ${(activeIdx + 4).coerceAtLeast(1)}"
        val lnW = monoUiPaint.measureText(lnInfo)
        monoUiPaint.color = 0x88B8C6E0.toInt()
        if (rect.right - lnW - stFont > rect.left + modeW + branchW + stFont * 4f) {
            canvas.drawText(lnInfo, rect.right - lnW - stFont * 0.9f, stTop + statusH * 0.66f, monoUiPaint)
        }

        canvas.restore() // end editor rounded clip
    }

    private fun drawActiveCodingLyricLine(
        canvas: Canvas,
        spans: List<WordSpan>,
        songPosMs: Long,
        startX: Float,
        maxW: Float,
        baselineY: Float,
        baseFontSize: Float,
        lyricFace: Typeface,
        monoBold: Typeface,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
    ) {
        if (spans.isEmpty()) return

        // Auto-fit font size so long lyric lines never clip outside the coding editor panel
        textPaint.typeface = lyricFace
        textPaint.textSize = baseFontSize
        val fullLineStr = spans.joinToString(" ") { it.text }
        val fullW = textPaint.measureText(fullLineStr)
        val fitScale = if (fullW > maxW * 0.92f && fullW > 1f) (maxW * 0.92f / fullW).coerceIn(0.58f, 1f) else 1f
        val fontSize = baseFontSize * fitScale
        textPaint.textSize = fontSize
        val spaceW = textPaint.measureText(" ")

        var cursorX = startX
        var pipeX = startX
        var activeWordEndX = startX
        var emphaticWordRect: RectF? = null

        val glowR = (fontSize * 0.34f * coding.glowIntensity.coerceIn(0f, 1f)).coerceAtMost(20f)
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)

        for (i in spans.indices) {
            val sp = spans[i]
            if (songPosMs < sp.startMs) break // Not typed yet — strictly synced to audio timestamp

            val wordDur = (sp.endMs - sp.startMs).coerceAtLeast(90L).toFloat()
            val elapsed = (songPosMs - sp.startMs).coerceAtLeast(0L).toFloat()
            // Typing completes briskly within word window so it never lags behind the vocal
            val typeWindow = (wordDur * (0.68f / typingBoost)).coerceIn(45f, wordDur)
            val charFrac = (elapsed / typeWindow).coerceIn(0f, 1f)
            val visibleChars = max(1, (sp.text.length * charFrac).roundToInt().coerceIn(1, sp.text.length))
            val visibleText = sp.text.substring(0, visibleChars)

            val isCurrentWord = (i == spans.lastIndex && songPosMs <= sp.endMs + 220L) ||
                (i < spans.lastIndex && songPosMs < spans[i + 1].startMs)

            val baseSyntaxColor = colorForSyntaxRole(sp.syntaxRole, coding.textColor, theme)
            val wordColor = if (isCurrentWord) {
                if (sp.emphatic) theme.accentPinkColor else coding.activeWordColor
            } else {
                baseSyntaxColor
            }

            textPaint.color = wordColor
            if (isCurrentWord && glowR > 0.8f) {
                textPaint.setShadowLayer(
                    glowR,
                    0f,
                    0f,
                    Gfx.withAlpha(wordColor, (0.78f * coding.glowIntensity).coerceIn(0f, 0.90f)),
                )
            } else if (glowR > 1.2f) {
                textPaint.setShadowLayer(
                    glowR * 0.45f,
                    0f,
                    0f,
                    Gfx.withAlpha(wordColor, (0.28f * coding.glowIntensity).coerceIn(0f, 0.40f)),
                )
            } else {
                textPaint.clearShadowLayer()
            }

            canvas.drawText(visibleText, cursorX, baselineY, textPaint)
            val visW = textPaint.measureText(visibleText)

            // Subtle wavy diagnostic underline on emphatic words (matching "torture" in 1000920126.mp4)
            if (sp.emphatic && visibleChars == sp.text.length) {
                drawWavyUnderline(canvas, cursorX, baselineY + fontSize * 0.16f, visW, theme.accentPinkColor)
                emphaticWordRect = RectF(cursorX, baselineY - fontSize * 0.85f, cursorX + visW, baselineY + fontSize * 0.22f)
            }

            pipeX = cursorX + visW
            activeWordEndX = pipeX
            cursorX += textPaint.measureText(sp.text) + spaceW
        }

        // Crisp blinking vertical typing cursor `|` at the live typing head
        val blinkPhase = ((songPosMs / 360L) % 2L == 0L) || (songPosMs - spans.first().startMs < 600L)
        if (blinkPhase) {
            fillPaint.shader = null
            fillPaint.color = coding.activeWordColor
            val pipeW = max(2f, fontSize * 0.085f)
            canvas.drawRoundRect(
                pipeX + 2f,
                baselineY - fontSize * 0.86f,
                pipeX + 2f + pipeW,
                baselineY + fontSize * 0.14f,
                pipeW * 0.5f,
                pipeW * 0.5f,
                fillPaint,
            )
        }

        // Optional compact inline diagnostic badge right after emphatic word (if room fits)
        if (emphaticWordRect != null) {
            val badgeText = "ERR: warn"
            monoUiPaint.typeface = monoBold
            monoUiPaint.textSize = fontSize * 0.44f
            monoUiPaint.clearShadowLayer()
            val bw = monoUiPaint.measureText(badgeText) + fontSize * 0.55f
            val bx = activeWordEndX + fontSize * 0.45f
            if (bx + bw < startX + maxW) {
                val bh = fontSize * 0.72f
                rectTmp.set(bx, baselineY - bh * 0.88f, bx + bw, baselineY + bh * 0.12f)
                fillPaint.color = Gfx.withAlpha(theme.accentPinkColor, 0.24f)
                canvas.drawRoundRect(rectTmp, bh * 0.28f, bh * 0.28f, fillPaint)
                monoUiPaint.color = theme.accentPinkColor
                canvas.drawText(badgeText, bx + fontSize * 0.27f, rectTmp.centerY() + monoUiPaint.textSize * 0.34f, monoUiPaint)
            }
        }
    }

    private fun drawStaticCodingLyricLine(
        canvas: Canvas,
        spans: List<WordSpan>,
        startX: Float,
        maxW: Float,
        baselineY: Float,
        baseFontSize: Float,
        lyricFace: Typeface,
        alpha: Float,
        useSyntaxColors: Boolean,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
    ) {
        if (spans.isEmpty()) return
        textPaint.typeface = lyricFace
        textPaint.textSize = baseFontSize
        textPaint.clearShadowLayer()
        val fullLineStr = spans.joinToString(" ") { it.text }
        val fullW = textPaint.measureText(fullLineStr)
        val fitScale = if (fullW > maxW * 0.94f && fullW > 1f) (maxW * 0.94f / fullW).coerceIn(0.60f, 1f) else 1f
        textPaint.textSize = baseFontSize * fitScale
        val spaceW = textPaint.measureText(" ")

        var cx = startX
        for (sp in spans) {
            val col = if (useSyntaxColors) {
                colorForSyntaxRole(sp.syntaxRole, coding.textColor, theme)
            } else {
                coding.textColor
            }
            textPaint.color = Gfx.withAlpha(col, alpha)
            canvas.drawText(sp.text, cx, baselineY, textPaint)
            cx += textPaint.measureText(sp.text) + spaceW
        }
    }

    private fun drawActiveLineHighlightBar(
        canvas: Canvas,
        left: Float,
        right: Float,
        baselineY: Float,
        fontSize: Float,
        theme: CodingSyntaxTheme,
    ) {
        val barTop = baselineY - fontSize * 0.95f
        val barBot = baselineY + fontSize * 0.32f
        fillPaint.shader = LinearGradient(
            left,
            barTop,
            right,
            barTop,
            intArrayOf(
                Gfx.withAlpha(theme.keywordColor, 0.16f),
                Gfx.withAlpha(theme.keywordColor, 0.06f),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, barTop, right, barBot, fillPaint)
        fillPaint.shader = null
        // Crisp 3px left accent indicator on active line
        fillPaint.color = theme.keywordColor
        canvas.drawRect(left, barTop, left + 3f, barBot, fillPaint)
    }

    private fun drawWavyUnderline(canvas: Canvas, x: Float, y: Float, width: Float, color: Int) {
        if (width < 4f) return
        strokePaint.shader = null
        strokePaint.color = color
        strokePaint.strokeWidth = 1.8f
        val step = 5.5f
        val amp = 1.9f
        var cx = x
        var up = true
        val p = Path()
        p.moveTo(x, y)
        while (cx < x + width) {
            val nx = min(cx + step, x + width)
            p.lineTo(nx, if (up) y - amp else y + amp)
            up = !up
            cx = nx
        }
        canvas.drawPath(p, strokePaint)
    }

    private fun drawScaffoldCodeLine(
        canvas: Canvas,
        gutterLeft: Float,
        gutterW: Float,
        codeLeft: Float,
        y: Float,
        lineNum: String,
        parts: List<Pair<String, Int>>,
        fontSize: Float,
        face: Typeface,
        alpha: Float,
    ) {
        monoUiPaint.typeface = face
        monoUiPaint.textSize = fontSize
        monoUiPaint.clearShadowLayer()
        monoUiPaint.color = Gfx.withAlpha(0xFF6B7B9E.toInt(), alpha)
        val nw = monoUiPaint.measureText(lineNum)
        canvas.drawText(lineNum, gutterLeft + gutterW - nw - gutterW * 0.22f, y, monoUiPaint)

        var x = codeLeft
        for ((seg, col) in parts) {
            monoUiPaint.color = Gfx.withAlpha(col, alpha)
            canvas.drawText(seg, x, y, monoUiPaint)
            x += monoUiPaint.measureText(seg)
        }
    }

    // =========================================================================
    // 4. TOP-RIGHT PANEL — `valora_player` Rust TUI Now Playing Card
    // =========================================================================
    private fun drawPlayerTuiPanel(
        canvas: Canvas,
        rect: RectF,
        wf: Float,
        hf: Float,
        title: String,
        artist: String,
        songPosMs: Long,
        songDurationMs: Long,
        coverBmp: Bitmap?,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val radius = hf * 0.016f
        drawHyprlandPanelFrame(canvas, rect, radius, coding.panelAlpha, coding.glowIntensity * 0.85f, theme, isPrimary = false)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val headH = (rect.height() * 0.145f).coerceIn(18f, 36f)
        fillPaint.shader = null
        fillPaint.color = 0xAA0A0E18.toInt()
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + headH, fillPaint)
        fillPaint.color = 0x1AFFFFFF
        canvas.drawRect(rect.left, rect.top + headH - 1f, rect.right, rect.top + headH, fillPaint)

        val headFont = (headH * 0.44f).coerceAtLeast(8f)
        monoUiPaint.textSize = headFont
        monoUiPaint.typeface = monoBold
        monoUiPaint.clearShadowLayer()
        monoUiPaint.color = theme.greenColor
        canvas.drawText("●", rect.left + headFont * 0.9f, rect.top + headH * 0.66f, monoUiPaint)
        monoUiPaint.color = 0xDDFFFFFF.toInt()
        canvas.drawText("valora_player · Rust TUI", rect.left + headFont * 2.0f, rect.top + headH * 0.66f, monoUiPaint)

        val pad = rect.width() * 0.055f
        val innerTop = rect.top + headH + pad * 0.85f
        val innerH = (rect.bottom - innerTop - pad).coerceAtLeast(40f)

        // Customizable Album Artwork (size & X/Y position)
        val baseArtSize = min(rect.width() * 0.34f, innerH * 0.66f)
        val artSize = (baseArtSize * coding.artworkScale.coerceIn(0.65f, 1.40f)).coerceAtMost(min(rect.width() * 0.56f, innerH * 0.84f))
        val artX = (rect.left + pad + coding.artworkOffsetX * rect.width())
            .coerceIn(rect.left + pad * 0.4f, rect.right - artSize - pad * 0.4f)
        val artY = (innerTop + coding.artworkOffsetY * rect.height())
            .coerceIn(rect.top + headH + 4f, rect.bottom - artSize - pad * 0.4f)
        val artRect = RectF(artX, artY, artX + artSize, artY + artSize)
        val artR = artSize * 0.12f

        if (coverBmp != null && !coverBmp.isRecycled) {
            canvas.save()
            val artClip = Path().apply { addRoundRect(artRect, artR, artR, Path.Direction.CW) }
            canvas.clipPath(artClip)
            val srcSize = min(coverBmp.width, coverBmp.height)
            val sx = (coverBmp.width - srcSize) / 2
            val sy = (coverBmp.height - srcSize) / 2
            canvas.drawBitmap(coverBmp, android.graphics.Rect(sx, sy, sx + srcSize, sy + srcSize), artRect, bmpPaint)
            canvas.restore()
        } else {
            fillPaint.color = 0xFF1A2033.toInt()
            canvas.drawRoundRect(artRect, artR, artR, fillPaint)
            monoUiPaint.typeface = monoBold
            monoUiPaint.textSize = artSize * 0.34f
            monoUiPaint.color = theme.keywordColor
            val mono = title.firstOrNull()?.uppercaseChar()?.toString() ?: "V"
            val mw = monoUiPaint.measureText(mono)
            canvas.drawText(mono, artRect.centerX() - mw * 0.5f, artRect.centerY() + monoUiPaint.textSize * 0.35f, monoUiPaint)
        }
        strokePaint.shader = null
        strokePaint.color = Gfx.withAlpha(theme.borderStartColor, 0.45f)
        strokePaint.strokeWidth = 1.2f
        canvas.drawRoundRect(artRect, artR, artR, strokePaint)

        // Track metadata to the right of artwork
        val infoLeft = (rect.left + pad + baseArtSize + pad * 0.75f).coerceAtMost(rect.right - rect.width() * 0.32f)
        val infoMaxW = (rect.right - pad - infoLeft).coerceAtLeast(36f)
        val titleSize = (rect.height() * 0.088f).coerceIn(11f, 28f)
        val artistSize = (titleSize * 0.72f).coerceAtLeast(9f)
        val metaSize = (titleSize * 0.56f).coerceAtLeast(8f)

        monoUiPaint.typeface = monoBold
        monoUiPaint.textSize = titleSize
        monoUiPaint.color = Color.WHITE
        val titleStr = TextUtils.ellipsize(title.ifBlank { "VALORA" }, monoUiPaint, infoMaxW, TextUtils.TruncateAt.END).toString()
        val titleY = innerTop + titleSize * 1.05f
        canvas.drawText(titleStr, infoLeft, titleY, monoUiPaint)

        monoUiPaint.typeface = monoReg
        monoUiPaint.textSize = artistSize
        monoUiPaint.color = theme.accentPinkColor
        val artistStr = TextUtils.ellipsize(artist.ifBlank { "VALORA Music" }, monoUiPaint, infoMaxW, TextUtils.TruncateAt.END).toString()
        val artistY = titleY + artistSize * 1.38f
        canvas.drawText(artistStr, infoLeft, artistY, monoUiPaint)

        monoUiPaint.textSize = metaSize
        monoUiPaint.color = 0x99B4C2DE.toInt()
        val metaY1 = artistY + metaSize * 1.75f
        val metaY2 = metaY1 + metaSize * 1.45f
        canvas.drawText(
            TextUtils.ellipsize("Device: PipeWire 48kHz", monoUiPaint, infoMaxW, TextUtils.TruncateAt.END).toString(),
            infoLeft,
            metaY1,
            monoUiPaint,
        )
        monoUiPaint.color = theme.greenColor
        canvas.drawText(
            TextUtils.ellipsize("State: ▶ Playing · Lossless", monoUiPaint, infoMaxW, TextUtils.TruncateAt.END).toString(),
            infoLeft,
            metaY2,
            monoUiPaint,
        )

        // Bottom live progress bar
        val progY = rect.bottom - pad * 1.15f
        val progH = max(4f, rect.height() * 0.028f)
        val progLeft = rect.left + pad
        val progRight = rect.right - pad
        val progW = (progRight - progLeft).coerceAtLeast(24f)
        val frac = if (songDurationMs > 0L) (songPosMs.toFloat() / songDurationMs.toFloat()).coerceIn(0f, 1f) else 0f

        fillPaint.color = 0x26FFFFFF
        canvas.drawRoundRect(progLeft, progY, progRight, progY + progH, progH * 0.5f, progH * 0.5f, fillPaint)
        fillPaint.shader = LinearGradient(
            progLeft,
            progY,
            progRight,
            progY,
            theme.borderStartColor,
            theme.borderEndColor,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(progLeft, progY, progLeft + progW * frac, progY + progH, progH * 0.5f, progH * 0.5f, fillPaint)
        fillPaint.shader = null

        // Elapsed / Total timestamp above progress bar
        monoUiPaint.textSize = metaSize
        monoUiPaint.color = 0x99FFFFFF.toInt()
        val elapsedStr = ShareRenderers.formatTimeMs(songPosMs)
        val totalStr = ShareRenderers.formatTimeMs(songDurationMs)
        canvas.drawText(elapsedStr, progLeft, progY - metaSize * 0.45f, monoUiPaint)
        val totW = monoUiPaint.measureText(totalStr)
        canvas.drawText(totalStr, progRight - totW, progY - metaSize * 0.45f, monoUiPaint)

        canvas.restore()
    }

    // =========================================================================
    // 5. BOTTOM-RIGHT PANEL — `btop++` Segmented LED Audio Spectrum Visualizer
    // =========================================================================
    private fun drawBtopVisualizerPanel(
        canvas: Canvas,
        rect: RectF,
        hf: Float,
        tSec: Float,
        vocalEnergy: Float,
        coding: TypographyCodingConfig,
        theme: CodingSyntaxTheme,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val radius = hf * 0.016f
        drawHyprlandPanelFrame(canvas, rect, radius, coding.panelAlpha, coding.glowIntensity * 0.85f, theme, isPrimary = false)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val headH = (rect.height() * 0.14f).coerceIn(18f, 34f)
        fillPaint.shader = null
        fillPaint.color = 0xAA0A0E18.toInt()
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + headH, fillPaint)
        fillPaint.color = 0x1AFFFFFF
        canvas.drawRect(rect.left, rect.top + headH - 1f, rect.right, rect.top + headH, fillPaint)

        val headFont = (headH * 0.44f).coerceAtLeast(8f)
        monoUiPaint.textSize = headFont
        monoUiPaint.typeface = monoBold
        monoUiPaint.clearShadowLayer()
        monoUiPaint.color = theme.keywordColor
        canvas.drawText("btop++ · audio 48kHz · cpu 46°C", rect.left + headFont * 0.9f, rect.top + headH * 0.66f, monoUiPaint)

        val pad = rect.width() * 0.055f
        val vizTop = rect.top + headH + pad * 0.7f
        val vizH = (rect.height() - headH - pad * 1.4f) * 0.60f
        val vizBot = vizTop + vizH
        val vizW = (rect.width() - pad * 2f).coerceAtLeast(40f)

        // Segmented LED Dot-Matrix Audio Spectrum (18 columns x 10 rows)
        val cols = 18
        val rows = 10
        val intensity = coding.visualizerIntensity.coerceIn(0f, 1.5f)
        if (intensity > 0.01f && vizH > 20f) {
            val cellGapX = max(2f, vizW * 0.014f)
            val cellGapY = max(2f, vizH * 0.032f)
            val cellW = ((vizW - cellGapX * (cols - 1)) / cols).coerceAtLeast(2f)
            val cellH = ((vizH - cellGapY * (rows - 1)) / rows).coerceAtLeast(2f)
            val cellR = min(cellW, cellH) * 0.28f

            for (c in 0 until cols) {
                // Symmetric bell weighting (peaks near center like btop++/cava in 1000920126.mp4)
                val normPos = (c.toFloat() / (cols - 1).toFloat()) * 2f - 1f
                val bell = 1f - 0.42f * normPos * normPos
                val wave1 = 0.5f + 0.5f * sin(tSec * (5.2f + c * 0.37f) + c * 0.75f)
                val wave2 = 0.5f + 0.5f * cos(tSec * (8.4f - c * 0.21f) + c * 1.35f)
                val beatPulse = 0.65f + 0.35f * sin(tSec * PI.toFloat() * 3.2f)
                val rawLevel = (0.18f + 0.82f * vocalEnergy) * bell * (0.48f * wave1 + 0.32f * wave2 + 0.20f * beatPulse) * intensity
                val litRows = (rawLevel * rows).roundToInt().coerceIn(1, rows)

                val cx = rect.left + pad + c * (cellW + cellGapX)
                for (r in 0 until rows) {
                    val cy = vizBot - (r + 1) * cellH - r * cellGapY
                    if (r < litRows) {
                        val rowFrac = r.toFloat() / (rows - 1).toFloat()
                        fillPaint.color = when {
                            rowFrac < 0.38f -> theme.keywordColor
                            rowFrac < 0.72f -> theme.greenColor
                            else -> theme.stringColor
                        }
                    } else {
                        fillPaint.color = 0x14FFFFFF
                    }
                    canvas.drawRoundRect(cx, cy, cx + cellW, cy + cellH, cellR, cellR, fillPaint)
                }
            }
        }

        // Bottom System Process Telemetry Rows (Hyprland, kitty, valora-dsp)
        val tableTop = vizBot + pad * 0.55f
        val tableFont = (rect.height() * 0.052f).coerceIn(7.5f, 15f)
        monoUiPaint.textSize = tableFont
        monoUiPaint.typeface = monoReg

        val rowStep = tableFont * 1.48f
        val memX = rect.left + rect.width() * 0.56f
        val cpuX = rect.right - pad

        val procRows = arrayOf(
            Triple("Hyprland", "148M", String.format("%.1f%%", 4.2f + 0.8f * sin(tSec * 1.4f))),
            Triple("kitty", "96M", String.format("%.1f%%", 2.1f + 0.6f * cos(tSec * 2.1f))),
            Triple("valora-dsp", "64M", String.format("%.1f%%", 3.5f + 1.4f * vocalEnergy)),
        )
        for (idx in procRows.indices) {
            val ry = tableTop + (idx + 1) * rowStep
            if (ry > rect.bottom - 6f) break
            val (name, mem, cpu) = procRows[idx]
            monoUiPaint.color = if (idx == 2) theme.keywordColor else 0xB0C5D6F0.toInt()
            canvas.drawText(name, rect.left + pad, ry, monoUiPaint)
            monoUiPaint.color = 0x80FFFFFF.toInt()
            canvas.drawText(mem, memX, ry, monoUiPaint)
            monoUiPaint.color = theme.greenColor
            val cw = monoUiPaint.measureText(cpu)
            canvas.drawText(cpu, cpuX - cw, ry, monoUiPaint)
        }

        canvas.restore()
    }

    // =========================================================================
    // SHARED PANEL CHROME & DETERMINISTIC HELPERS
    // =========================================================================
    private fun drawHyprlandPanelFrame(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        panelAlpha: Float,
        glowIntensity: Float,
        theme: CodingSyntaxTheme,
        isPrimary: Boolean,
    ) {
        val alpha = panelAlpha.coerceIn(0.35f, 1.0f)

        // Controlled outer border glow
        if (glowIntensity > 0.05f) {
            strokePaint.shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                Gfx.withAlpha(theme.borderStartColor, 0.35f * glowIntensity),
                Gfx.withAlpha(theme.borderEndColor, 0.35f * glowIntensity),
                Shader.TileMode.CLAMP,
            )
            strokePaint.strokeWidth = if (isPrimary) 5.5f else 3.8f
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
        }

        // Translucent dark terminal surface
        fillPaint.shader = null
        fillPaint.color = Gfx.withAlpha(0xFF0D111C.toInt(), alpha)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Crisp Hyprland gradient border stroke
        strokePaint.shader = LinearGradient(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            Gfx.withAlpha(theme.borderStartColor, if (isPrimary) 0.90f else 0.55f),
            Gfx.withAlpha(theme.borderEndColor, if (isPrimary) 0.85f else 0.50f),
            Shader.TileMode.CLAMP,
        )
        strokePaint.strokeWidth = if (isPrimary) 2.2f else 1.5f
        canvas.drawRoundRect(rect, radius, radius, strokePaint)
        strokePaint.shader = null
    }

    private fun tokenizeLineWords(line: SyncedLyricLine): List<WordSpan> {
        val text = line.text.trim()
        if (text.isEmpty()) return emptyList()

        val result = ArrayList<WordSpan>(12)
        if (line.words.isNotEmpty()) {
            for ((idx, w) in line.words.withIndex()) {
                val s = w.charStart.coerceIn(0, line.text.length)
                val e = w.charEnd.coerceIn(s, line.text.length)
                val token = line.text.substring(s, e).trim()
                if (token.isNotEmpty()) {
                    result.add(
                        WordSpan(
                            text = token,
                            startMs = w.startMs,
                            endMs = w.endMs.coerceAtLeast(w.startMs + 80L),
                            syntaxRole = classifySyntaxRole(token, idx),
                            emphatic = isEmphaticWord(token, idx, line.words.size),
                        ),
                    )
                }
            }
            if (result.isNotEmpty()) return result
        }

        val parts = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val lineDur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
        val activeSpan = lineDur * 0.84f
        val weights = FloatArray(parts.size) { parts[it].length.toFloat().coerceAtLeast(1f) + 0.85f }
        var sumW = 0f
        for (w in weights) sumW += w
        var acc = 0f
        for (idx in parts.indices) {
            val wStart = line.startMs + (activeSpan * (acc / sumW)).toLong()
            acc += weights[idx]
            val wEnd = (line.startMs + (activeSpan * (acc / sumW)).toLong()).coerceAtLeast(wStart + 90L)
            result.add(
                WordSpan(
                    text = parts[idx],
                    startMs = wStart,
                    endMs = wEnd,
                    syntaxRole = classifySyntaxRole(parts[idx], idx),
                    emphatic = isEmphaticWord(parts[idx], idx, parts.size),
                ),
            )
        }
        return result
    }

    private fun classifySyntaxRole(word: String, index: Int): Int {
        val clean = word.lowercase().trim { !it.isLetterOrDigit() }
        return when {
            clean in CONTROL_KEYWORDS -> ROLE_GREEN
            clean in EMOTIONAL_WORDS -> ROLE_PINK
            clean in PRONOUN_KEYWORDS -> ROLE_CYAN
            index == 0 && word.firstOrNull()?.isUpperCase() == true -> ROLE_GOLD
            index % 5 == 4 -> ROLE_PURPLE
            else -> ROLE_TEXT
        }
    }

    private fun isEmphaticWord(word: String, index: Int, total: Int): Boolean {
        val clean = word.lowercase().trim { !it.isLetterOrDigit() }
        return clean in EMOTIONAL_WORDS || (total >= 4 && index == total - 1 && word.length >= 6)
    }

    private fun colorForSyntaxRole(role: Int, baseTextColor: Int, theme: CodingSyntaxTheme): Int = when (role) {
        ROLE_CYAN -> theme.keywordColor
        ROLE_GOLD -> theme.stringColor
        ROLE_PINK -> theme.accentPinkColor
        ROLE_GREEN -> theme.greenColor
        ROLE_PURPLE -> theme.purpleColor
        else -> baseTextColor
    }

    private fun findActiveLineIndex(lines: List<SyncedLyricLine>, songPosMs: Long): Int {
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

    private fun computeVocalEnergy(lines: List<SyncedLyricLine>, activeIdx: Int, songPosMs: Long): Float {
        if (activeIdx !in lines.indices) return 0.35f
        val line = lines[activeIdx]
        return if (songPosMs in line.startMs..line.endMs) 0.92f else 0.42f
    }

    private fun buildSlug(title: String): String {
        val cleaned = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return cleaned.ifBlank { "valora_track" }.take(20)
    }

    companion object {
        private const val ROLE_TEXT = 0
        private const val ROLE_CYAN = 1
        private const val ROLE_GOLD = 2
        private const val ROLE_PINK = 3
        private const val ROLE_GREEN = 4
        private const val ROLE_PURPLE = 5

        private val CONTROL_KEYWORDS = setOf(
            "if", "when", "for", "while", "then", "else", "and", "or", "but", "not", "no",
            "jika", "kalau", "saat", "dan", "atau", "tapi", "tak", "tidak", "bila",
        )
        private val PRONOUN_KEYWORDS = setOf(
            "i", "you", "we", "me", "my", "your", "he", "she", "they", "boys", "girls",
            "aku", "kamu", "kita", "kau", "dia", "mereka",
        )
        private val EMOTIONAL_WORDS = setOf(
            "love", "torture", "flames", "insane", "forever", "heart", "pain", "cry", "night",
            "fire", "broken", "dream", "cinta", "luka", "hati", "rindu", "sakit", "hilang",
            "warn", "reckless", "breathless", "danger", "scream",
        )
    }
}
