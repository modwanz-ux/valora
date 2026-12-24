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
import android.graphics.Rect
import android.graphics.RectF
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
 * Reference-Accurate Antigravity Light macOS Desktop IDE Renderer (`v47`).
 *
 * Reconstructs every visual, typographic, layout, and motion detail of the reference video:
 * - Pastel lavender-periwinkle macOS desktop wallpaper (`#C5D5FB -> #E2CFF1`) with soft silk waves.
 * - Floating frosted macOS Menu Bar (`VALORA  File  Edit  Selection  View  Run`).
 * - Floating Music Player Widget (real album cover art or pink-violet music badge, song title,
 *   pink artist name, `Lossless` pill, live 16-bar beat-synced pink equalizer, elapsed/remaining bar).
 * - Floating `zsh — workspace` live runtime card (node watch, BPM lock, audio clock sync).
 * - Pure white (`#FDFDFD`) macOS IDE Window with traffic lights, indigo `VALORA` pill, Explorer
 *   file tree sidebar, `JS <slug>.js •` + `TXT lirik.txt` tabs, breadcrumbs, vibrant light-mode
 *   syntax highlighting, active-line `#EEF2FF` strip + `#3B5BDB` left accent bar, glowing royal-blue
 *   typing caret, red breakpoint dots, inline color swatches, lightbulb, wavy amber underlines,
 *   inline status/type pills (`⚡ BEAT DROP`, `⚠ WARN: Bass Overload`, `✓ RESOLVED`, `: Vibe`),
 *   floating Hover Signature & Autocomplete popups, bottom `TERMINAL` panel on outro, and vibrant
 *   royal-blue status bar (`#2E4AE8 -> #4F46E5`).
 * - Floating frosted-glass macOS Dock with 5 crisp vector icons at the bottom of the desktop.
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
    private val waveBgPath = Path()
    private val clipRectF = RectF()
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRectF = RectF()

    private val camera3D = Camera()
    private val matrix3D = Matrix()

    private var cachedFont: StudioFont? = null
    private var cachedFontWeight: Int = -1
    private var cachedCodeFace: Typeface? = null
    private var cachedSansBold: Typeface? = null
    private var cachedSansReg: Typeface? = null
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
        val sansBold = cachedSansBold ?: Typeface.DEFAULT_BOLD
        val sansReg = cachedSansReg ?: Typeface.SANS_SERIF
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE
        val monoReg = cachedMonoReg ?: Typeface.MONOSPACE

        val safeTitle = title.ifBlank { "VALORA Track" }
        val safeArtist = artist.ifBlank { "VALORA" }
        val slug = buildSlug(safeTitle)
        val fnName = buildCamelIdent(safeTitle)

        // 1. Build JS AST code lines matching reference video
        val codeLines = kineticEngine.ensureCodeLines(syncedLines, safeTitle, safeArtist, songDurationMs)
        val activeIdx = kineticEngine.findActiveLineIndex(codeLines, songPosMs)

        // 2. Analyze musical beat, BPM & vocal energy
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = (activeIdx - 1).coerceAtLeast(-1),
            songPosMs = songPosMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )

        // 3. Pastel Lavender-Periwinkle macOS Desktop Wallpaper (`#C5D5FB -> #D6D4FA -> #E2CFF1`)
        drawPastelDesktopWallpaper(canvas, wf, hf, tSec, coding.lightingIntensity)

        // World typography metrics (adaptive across 9:16, 1:1, 16:9 — never clipped)
        val baseFontPx = (minDim * 0.039f * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(13f, 58f)
        val lineStepY = (baseFontPx * coding.lineSpacing.coerceIn(1.10f, 1.70f) * 1.48f).coerceAtLeast(baseFontPx * 1.66f)
        val indentUnitPx = baseFontPx * 0.62f

        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        textPaint.letterSpacing = 0.01f

        // 4. Live typing cursor & spring 3D camera
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val cursor = if (activeIdx in codeLines.indices) {
            kineticEngine.computeContinuousCursor(codeLines[activeIdx], songPosMs, indentUnitPx, typingBoost, textPaint)
        } else {
            CodingKineticEngine.CursorSnapshot(0f, 1, "", 0f)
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

        val focusScreenX = wf * (0.46f + coding.lyricsOffsetX * 0.70f + coding.panelOffsetX * 0.45f)
        val focusScreenY = hf * (0.50f + coding.lyricsOffsetY * 0.70f + coding.panelOffsetY * 0.45f)

        // 5. Real 3D Perspective Camera Projection (matches reference floating desktop rig)
        canvas.save()
        camera3D.save()
        camera3D.setLocation(0f, 0f, -22f)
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

        // Desktop world geometry anchored relative to code origin (0, 0)
        val sidebarW = baseFontPx * 8.4f
        val gutterW = baseFontPx * 3.1f
        val codeOriginX = 0f
        val ideLeft = codeOriginX - gutterW - sidebarW
        val ideW = max(wf * 1.48f, baseFontPx * 36f)
        val ideRight = ideLeft + ideW

        // Rock-solid fixed IDE window in desktop space; code scrolls smoothly inside via continuous codeScrollY!
        val titleBarH = baseFontPx * 1.45f
        val tabBarH = baseFontPx * 1.25f
        val crumbBarH = baseFontPx * 0.95f
        val statusBarH = baseFontPx * 1.05f
        val codeTopPadding = baseFontPx * 1.15f
        val ideCodeTopY = -codeTopPadding
        val ideTop = ideCodeTopY - crumbBarH - tabBarH - titleBarH
        val isPortrait = hf > wf * 1.1f
        val ideBodyH = if (isPortrait) max(hf * 0.62f, lineStepY * 10.5f) else max(hf * 0.68f, lineStepY * 7.2f)
        val ideBottom = ideCodeTopY + ideBodyH + statusBarH

        val anchorInWindowY = lineStepY * (if (isPortrait) 4.8f else 3.2f)
        val codeScrollY = (cam.smoothCodeY - anchorInWindowY).coerceAtLeast(0f)

        // 6. Floating macOS Menu Bar at top of desktop world
        val widgetGap = baseFontPx * 0.95f
        val widgetH = baseFontPx * 5.6f
        val widgetTop = ideTop - widgetGap - widgetH
        val menuBarH = baseFontPx * 1.05f
        val menuBarTop = widgetTop - baseFontPx * 1.35f - menuBarH

        drawMacMenuBar(canvas, ideLeft + baseFontPx * 1.2f, menuBarTop, ideW - baseFontPx * 2.4f, menuBarH, baseFontPx, sansBold, sansReg)

        // 7. Two Floating Desktop Widgets Above IDE (Music Player + zsh Workspace Terminal)
        val musicW = (baseFontPx * 14.8f).coerceAtMost(ideW * 0.46f)
        val musicLeft = ideLeft + sidebarW + baseFontPx * 0.35f
        drawFloatingMusicWidget(
            canvas = canvas,
            left = musicLeft,
            top = widgetTop,
            width = musicW,
            height = widgetH,
            baseFontPx = baseFontPx,
            title = safeTitle,
            artist = safeArtist,
            songPosMs = songPosMs,
            songDurationMs = songDurationMs.coerceAtLeast(1_000L),
            rhythm = rhythm,
            tSec = tSec,
            coverBmp = coverBmp,
            sansBold = sansBold,
            sansReg = sansReg,
            monoReg = monoReg,
        )

        val zshLeft = musicLeft + musicW + baseFontPx * 1.1f
        val zshW = (ideRight - zshLeft - baseFontPx * 0.8f).coerceAtLeast(musicW * 0.82f)
        drawFloatingZshWidget(
            canvas = canvas,
            left = zshLeft,
            top = widgetTop,
            width = zshW,
            height = widgetH,
            baseFontPx = baseFontPx,
            slug = slug,
            title = safeTitle,
            bpm = rhythm.estimatedBpm,
            monoBold = monoBold,
            monoReg = monoReg,
        )

        // 8. Main Light macOS IDE Window (Pure White `#FDFDFD` with soft shadow & clip)
        drawIdeWindowContainer(
            canvas = canvas,
            left = ideLeft,
            top = ideTop,
            right = ideRight,
            bottom = ideBottom,
            titleBarH = titleBarH,
            tabBarH = tabBarH,
            crumbBarH = crumbBarH,
            statusBarH = statusBarH,
            sidebarW = sidebarW,
            baseFontPx = baseFontPx,
            slug = slug,
            fnName = fnName,
            artist = safeArtist,
            activeRowNum = if (activeIdx in codeLines.indices) codeLines[activeIdx].lineNumber else 1,
            activeCol = cursor.col,
            sansBold = sansBold,
            sansReg = sansReg,
            monoBold = monoBold,
            monoReg = monoReg,
        )

        // 9. Clipped Code Canvas Inside IDE Window (guarantees zero bleed outside window borders)
        val codeClipLeft = ideLeft + sidebarW + 1f
        val codeClipTop = ideCodeTopY
        val codeClipRight = ideRight - 1f
        val terminalPanelH = if (cam.showTerminalPanel) baseFontPx * 5.2f * cam.terminalReveal else 0f
        val codeClipBottom = ideBottom - statusBarH - terminalPanelH

        canvas.save()
        canvas.clipRect(codeClipLeft, codeClipTop, codeClipRight, codeClipBottom)

        val firstVisibleRow = ((codeScrollY / lineStepY).toInt() - 2).coerceAtLeast(0)
        val maxRow = min(codeLines.lastIndex, activeIdx)
        var deferredPopupLine: CodingKineticEngine.CodeLine? = null
        var deferredPopupRowY = 0f

        for (row in firstVisibleRow..maxRow) {
            val cl = codeLines[row]
            val rowY = row * lineStepY - codeScrollY
            val isCurrent = row == activeIdx
            val lineStartX = codeOriginX + cl.indentSpaces * indentUnitPx

            // Active line pale periwinkle highlight strip + royal blue left accent bar
            if (isCurrent) {
                val stripTop = rowY - baseFontPx * 0.92f
                val stripBot = rowY + baseFontPx * 0.42f
                val stripLeft = ideLeft + sidebarW + baseFontPx * 0.35f
                fillPaint.shader = null
        fillPaint.alpha = 255
                fillPaint.color = 0xFFEEF2FF.toInt()
                canvas.drawRoundRect(stripLeft, stripTop, codeClipRight - baseFontPx * 0.4f, stripBot, baseFontPx * 0.18f, baseFontPx * 0.18f, fillPaint)
                fillPaint.color = 0xFF3B5BDB.toInt()
                canvas.drawRoundRect(stripLeft, stripTop + 1f, stripLeft + max(3f, baseFontPx * 0.11f), stripBot - 1f, 3f, 3f, fillPaint)
            }

            // Gutter: Red breakpoint / Lightbulb / Line number / Inline color swatch
            drawIdeGutter(canvas, cl, codeOriginX - gutterW, rowY, isCurrent, baseFontPx, monoBold, monoReg)

            // Code tokens with exact light-mode syntax highlighting
            val lineEndX = drawLightSyntaxCodeLine(
                canvas = canvas,
                line = cl,
                songPosMs = songPosMs,
                startX = lineStartX,
                baselineY = rowY,
                baseFontPx = baseFontPx,
                codeFace = codeFace,
                liveTyping = isCurrent,
                coding = coding,
                rhythm = rhythm,
            )

            // Inline IDE Pill Badge / Type Hint / Git Blame (appears once line finishes or nearly finishes)
            if (cl.badgeKind != CodingKineticEngine.InlineBadgeKind.NONE && cl.badgeText.isNotEmpty()) {
                val showBadge = !isCurrent || cursor.lineProgress > 0.88f
                if (showBadge) {
                    val badgeAlpha = if (!isCurrent) 1f else ((cursor.lineProgress - 0.88f) / 0.12f).coerceIn(0f, 1f)
                    drawInlineIdeBadge(
                        canvas = canvas,
                        kind = cl.badgeKind,
                        text = cl.badgeText,
                        x = lineEndX + baseFontPx * 0.55f,
                        baselineY = rowY,
                        baseFontPx = baseFontPx,
                        alpha = badgeAlpha,
                        sansBold = sansBold,
                        monoReg = monoReg,
                    )
                }
            }

            // Glowing Royal-Blue Caret on Active Line
            if (isCurrent) {
                drawBlueTypingCaret(canvas, cursor.worldX, rowY, baseFontPx, coding.glowIntensity, rhythm, tSec)
                if (cl.popupKind != CodingKineticEngine.PopupKind.NONE && cursor.lineProgress in 0.28f..0.88f) {
                    deferredPopupLine = cl
                    deferredPopupRowY = rowY
                }
            }
        }

        // Floating IntelliSense Hover Signature or Autocomplete Popup (drawn on top of code lines!)
        deferredPopupLine?.let { popLine ->
            val popAlpha = when {
                cursor.lineProgress < 0.36f -> ((cursor.lineProgress - 0.28f) / 0.08f).coerceIn(0f, 1f)
                cursor.lineProgress > 0.80f -> ((0.88f - cursor.lineProgress) / 0.08f).coerceIn(0f, 1f)
                else -> 1f
            }
            if (popAlpha > 0.02f) {
                drawIntelliSensePopup(
                    canvas = canvas,
                    line = popLine,
                    anchorX = cursor.worldX,
                    baselineY = deferredPopupRowY,
                    baseFontPx = baseFontPx,
                    alpha = popAlpha,
                    monoBold = monoBold,
                    monoReg = monoReg,
                    sansReg = sansReg,
                )
            }
        }

        canvas.restore() // end code area clip

        // 10. Integrated Bottom Terminal Panel (slides up cleanly on outro like reference 0:44)
        if (cam.showTerminalPanel && terminalPanelH > 4f) {
            drawIntegratedTerminalPanel(
                canvas = canvas,
                left = ideLeft + sidebarW,
                top = ideBottom - statusBarH - terminalPanelH,
                right = ideRight,
                bottom = ideBottom - statusBarH,
                baseFontPx = baseFontPx,
                slug = slug,
                title = safeTitle,
                artist = safeArtist,
                lyricCount = syncedLines.size.coerceAtLeast(1),
                monoBold = monoBold,
                monoReg = monoReg,
                sansBold = sansBold,
            )
        }

        // 11. Floating Frosted-Glass macOS Dock Below IDE Window
        val dockW = baseFontPx * 13.8f
        val dockH = baseFontPx * 2.55f
        val dockLeft = (ideLeft + ideRight - dockW) * 0.5f
        val dockTop = ideBottom + baseFontPx * 1.45f
        drawMacDock(canvas, dockLeft, dockTop, dockW, dockH, baseFontPx, sansBold, monoBold)

        canvas.restore() // end 3D perspective camera transform
    }

    // =========================================================================
    // 1. PASTEL LAVENDER-PERIWINKLE MACOS DESKTOP WALLPAPER
    // =========================================================================
    private fun drawPastelDesktopWallpaper(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        lighting: Float,
    ) {
        // Hard opaque frame clear + alpha=255 reset so previous frame NEVER ghosts or smears!
        canvas.drawColor(0xFFC5D5FB.toInt())
        bgPaint.color = Color.WHITE
        bgPaint.alpha = 255
        bgPaint.shader = LinearGradient(
            0f, 0f, wf * 0.25f, hf,
            intArrayOf(0xFFC5D5FB.toInt(), 0xFFD5D4FA.toInt(), 0xFFE2CFF1.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        val l = lighting.coerceIn(0.25f, 1.3f)
        // Soft translucent curved silk light arcs across the desktop like macOS Sonoma/Sequoia pastel wallpaper
        for (i in 0 until 2) {
            val yBase = hf * (0.14f + i * 0.72f)
            val drift = sin(tSec * (0.28f + i * 0.12f) + i * 1.8f) * hf * 0.03f
            waveBgPath.reset()
            waveBgPath.moveTo(-20f, yBase + drift)
            waveBgPath.cubicTo(
                wf * 0.30f, yBase - hf * 0.10f + drift,
                wf * 0.68f, yBase + hf * 0.08f - drift,
                wf + 20f, yBase - hf * 0.04f + drift,
            )
            waveBgPath.lineTo(wf + 20f, yBase + hf * 0.16f)
            waveBgPath.lineTo(-20f, yBase + hf * 0.16f)
            waveBgPath.close()
            bgPaint.color = Gfx.withAlpha(Color.WHITE, (0.16f * l).coerceAtMost(0.26f))
            canvas.drawPath(waveBgPath, bgPaint)
        }
    }

    // =========================================================================
    // 2. FLOATING MACOS MENU BAR
    // =========================================================================
    private fun drawMacMenuBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        baseFontPx: Float,
        sansBold: Typeface,
        sansReg: Typeface,
    ) {
        val r = height * 0.42f
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.setShadowLayer(baseFontPx * 0.45f, 0f, baseFontPx * 0.14f, 0x223B4B78)
        fillPaint.color = 0xEEFFFFFF.toInt()
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, fillPaint)
        fillPaint.clearShadowLayer()

        val textY = top + height * 0.66f
        val fontSz = baseFontPx * 0.42f
        uiPaint.clearShadowLayer()
        uiPaint.textSize = fontSz

        var x = left + baseFontPx * 0.75f
        // Apple / brand mark + VALORA bold
        uiPaint.typeface = sansBold
        uiPaint.color = 0xFF1E2433.toInt()
        canvas.drawText("  VALORA", x, textY, uiPaint)
        x += uiPaint.measureText("  VALORA") + baseFontPx * 0.85f

        uiPaint.typeface = sansReg
        uiPaint.color = 0xFF334155.toInt()
        val menus = arrayOf("File", "Edit", "Selection", "View", "Run")
        for (m in menus) {
            canvas.drawText(m, x, textY, uiPaint)
            x += uiPaint.measureText(m) + baseFontPx * 0.65f
        }

        // Right-side status info
        val rightTxt = "Focus   ●  100%   Fri 19:48"
        val rw = uiPaint.measureText(rightTxt)
        uiPaint.color = 0xFF475569.toInt()
        canvas.drawText(rightTxt, left + width - rw - baseFontPx * 0.75f, textY, uiPaint)
    }

    // =========================================================================
    // 3. FLOATING MUSIC PLAYER WIDGET (APPLE MUSIC / VALORA STYLE)
    // =========================================================================
    private fun drawFloatingMusicWidget(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        baseFontPx: Float,
        title: String,
        artist: String,
        songPosMs: Long,
        songDurationMs: Long,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        tSec: Float,
        coverBmp: Bitmap?,
        sansBold: Typeface,
        sansReg: Typeface,
        monoReg: Typeface,
    ) {
        val r = baseFontPx * 0.65f
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.setShadowLayer(baseFontPx * 0.70f, 0f, baseFontPx * 0.25f, 0x2B3B4B78)
        fillPaint.color = 0xF7FFFFFF.toInt()
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, fillPaint)
        fillPaint.clearShadowLayer()

        strokePaint.color = 0x55FFFFFF
        strokePaint.strokeWidth = 1.4f
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, strokePaint)

        // Traffic lights top-left
        val dotR = baseFontPx * 0.16f
        val dotY = top + baseFontPx * 0.62f
        val dotX0 = left + baseFontPx * 0.68f
        fillPaint.color = 0xFFFF5F56.toInt(); canvas.drawCircle(dotX0, dotY, dotR, fillPaint)
        fillPaint.color = 0xFFFFBD2E.toInt(); canvas.drawCircle(dotX0 + dotR * 3.1f, dotY, dotR, fillPaint)
        fillPaint.color = 0xFF27C93F.toInt(); canvas.drawCircle(dotX0 + dotR * 6.2f, dotY, dotR, fillPaint)

        // Top-center brand badge (`VALORA Music`) + top-right `Lossless` pill
        uiPaint.clearShadowLayer()
        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.38f
        uiPaint.color = 0xFFF43F5E.toInt()
        val brandTxt = "♪ VALORA Music"
        val bw = uiPaint.measureText(brandTxt)
        canvas.drawText(brandTxt, left + (width - bw) * 0.5f, dotY + baseFontPx * 0.14f, uiPaint)

        val pillW = baseFontPx * 2.55f
        val pillH = baseFontPx * 0.72f
        val pillL = left + width - pillW - baseFontPx * 0.55f
        val pillT = top + baseFontPx * 0.28f
        fillPaint.color = 0xFFFCE7F3.toInt()
        canvas.drawRoundRect(pillL, pillT, pillL + pillW, pillT + pillH, pillH * 0.45f, pillH * 0.45f, fillPaint)
        uiPaint.textSize = baseFontPx * 0.32f
        uiPaint.color = 0xFFE11D48.toInt()
        canvas.drawText("Lossless", pillL + baseFontPx * 0.36f, pillT + pillH * 0.68f, uiPaint)

        // Album Cover Art (rounded square)
        val artSz = height * 0.48f
        val artL = left + baseFontPx * 0.68f
        val artT = top + baseFontPx * 1.25f
        val artR = baseFontPx * 0.45f
        dstRectF.set(artL, artT, artL + artSz, artT + artSz)
        if (coverBmp != null && !coverBmp.isRecycled) {
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(dstRectF, artR, artR, Path.Direction.CW)
            canvas.clipPath(clipPath)
            srcRect.set(0, 0, coverBmp.width, coverBmp.height)
            canvas.drawBitmap(coverBmp, srcRect, dstRectF, fillPaint)
            canvas.restore()
        } else {
            fillPaint.shader = LinearGradient(
                artL, artT, artL + artSz, artT + artSz,
                intArrayOf(0xFFFF2D55.toInt(), 0xFFA855F7.toInt()),
                null, Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(dstRectF, artR, artR, fillPaint)
            fillPaint.shader = null
        fillPaint.alpha = 255
            uiPaint.typeface = sansBold
            uiPaint.textSize = artSz * 0.52f
            uiPaint.color = Color.WHITE
            canvas.drawText("♫", artL + artSz * 0.26f, artT + artSz * 0.68f, uiPaint)
        }

        // Title & Pink Artist
        val metaX = artL + artSz + baseFontPx * 0.62f
        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.56f
        uiPaint.color = 0xFF111827.toInt()
        canvas.drawText(title.take(22), metaX, artT + baseFontPx * 0.68f, uiPaint)

        uiPaint.typeface = sansReg
        uiPaint.textSize = baseFontPx * 0.42f
        uiPaint.color = 0xFFF43F5E.toInt()
        canvas.drawText(artist.take(24), metaX, artT + baseFontPx * 1.25f, uiPaint)

        // Live 16-bar Pink Audio Visualizer Equalizer
        val eqTop = artT + baseFontPx * 1.65f
        val eqMaxH = baseFontPx * 0.92f
        val barCount = 16
        val barW = max(2.2f, baseFontPx * 0.14f)
        val barGap = baseFontPx * 0.14f
        fillPaint.color = 0xFFF43F5E.toInt()
        for (i in 0 until barCount) {
            val wave = sin(tSec * (6.2f + (i % 5) * 1.1f) + i * 0.72f) * 0.5f + 0.5f
            val amp = (0.24f + wave * 0.52f + rhythm.beatPulse * 0.28f + rhythm.vocalIntensity * 0.18f).coerceIn(0.18f, 1.0f)
            val bh = eqMaxH * amp
            val bx = metaX + i * (barW + barGap)
            if (bx + barW < left + width - baseFontPx * 0.6f) {
                canvas.drawRoundRect(bx, eqTop + (eqMaxH - bh), bx + barW, eqTop + eqMaxH, barW * 0.5f, barW * 0.5f, fillPaint)
            }
        }

        // Progress Bar + Timestamps
        val progY = top + height - baseFontPx * 0.72f
        val progL = left + baseFontPx * 2.15f
        val progR = left + width - baseFontPx * 2.35f
        val frac = (songPosMs.toFloat() / songDurationMs.toFloat()).coerceIn(0f, 1f)
        val barH = max(2.6f, baseFontPx * 0.13f)
        fillPaint.color = 0xFFE2E8F0.toInt()
        canvas.drawRoundRect(progL, progY - barH * 0.5f, progR, progY + barH * 0.5f, barH * 0.5f, barH * 0.5f, fillPaint)
        fillPaint.color = 0xFFF43F5E.toInt()
        canvas.drawRoundRect(progL, progY - barH * 0.5f, progL + (progR - progL) * frac, progY + barH * 0.5f, barH * 0.5f, barH * 0.5f, fillPaint)

        uiPaint.typeface = monoReg
        uiPaint.textSize = baseFontPx * 0.30f
        uiPaint.color = 0xFF94A3B8.toInt()
        canvas.drawText(formatMmSs(songPosMs), left + baseFontPx * 0.68f, progY + baseFontPx * 0.11f, uiPaint)
        canvas.drawText("-${formatMmSs((songDurationMs - songPosMs).coerceAtLeast(0L))}", progR + baseFontPx * 0.32f, progY + baseFontPx * 0.11f, uiPaint)
    }

    // =========================================================================
    // 4. FLOATING `zsh — workspace` LIVE RUNTIME WIDGET
    // =========================================================================
    private fun drawFloatingZshWidget(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        baseFontPx: Float,
        slug: String,
        title: String,
        bpm: Float,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val r = baseFontPx * 0.65f
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.setShadowLayer(baseFontPx * 0.65f, 0f, baseFontPx * 0.22f, 0x263B4B78)
        fillPaint.color = 0xF2F7F9FF.toInt()
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, fillPaint)
        fillPaint.clearShadowLayer()

        val dotR = baseFontPx * 0.15f
        val dotY = top + baseFontPx * 0.60f
        val dotX0 = left + baseFontPx * 0.65f
        fillPaint.color = 0xFFFF5F56.toInt(); canvas.drawCircle(dotX0, dotY, dotR, fillPaint)
        fillPaint.color = 0xFFFFBD2E.toInt(); canvas.drawCircle(dotX0 + dotR * 3.1f, dotY, dotR, fillPaint)
        fillPaint.color = 0xFF27C93F.toInt(); canvas.drawCircle(dotX0 + dotR * 6.2f, dotY, dotR, fillPaint)

        uiPaint.clearShadowLayer()
        uiPaint.typeface = monoReg
        uiPaint.textSize = baseFontPx * 0.34f
        uiPaint.color = 0xFF64748B.toInt()
        val hdr = "zsh — workspace"
        canvas.drawText(hdr, left + (width - uiPaint.measureText(hdr)) * 0.5f, dotY + baseFontPx * 0.12f, uiPaint)

        val x = left + baseFontPx * 0.68f
        var y = top + baseFontPx * 1.65f
        val step = baseFontPx * 0.78f
        uiPaint.textSize = baseFontPx * 0.37f

        uiPaint.typeface = monoBold
        uiPaint.color = 0xFF4F46E5.toInt()
        canvas.drawText("➜ valora ", x, y, uiPaint)
        val pw = uiPaint.measureText("➜ valora ")
        uiPaint.typeface = monoReg
        uiPaint.color = 0xFF1E293B.toInt()
        canvas.drawText("node --watch $slug.js", x + pw, y, uiPaint)

        y += step
        uiPaint.color = 0xFF64748B.toInt()
        canvas.drawText("• BPM lock: ${String.format("%.1f", bpm)} BPM · 60Hz energy baked", x, y, uiPaint)

        y += step
        uiPaint.typeface = monoBold
        uiPaint.color = 0xFF059669.toInt()
        canvas.drawText("✓ Audio clock synced · ${title.take(20)}", x, y, uiPaint)

        y += step
        uiPaint.typeface = monoReg
        uiPaint.color = 0xFF94A3B8.toInt()
        canvas.drawText("› Listening on VALORA Light Runtime...", x, y, uiPaint)
    }

    // =========================================================================
    // 5. MAIN LIGHT MACOS IDE WINDOW CHROME (SIDEBAR, TABS, BREADCRUMBS, STATUS BAR)
    // =========================================================================
    private fun drawIdeWindowContainer(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        titleBarH: Float,
        tabBarH: Float,
        crumbBarH: Float,
        statusBarH: Float,
        sidebarW: Float,
        baseFontPx: Float,
        slug: String,
        fnName: String,
        artist: String,
        activeRowNum: Int,
        activeCol: Int,
        sansBold: Typeface,
        sansReg: Typeface,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val r = baseFontPx * 0.72f
        // Outer white IDE card with soft elevation shadow
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.setShadowLayer(baseFontPx * 1.15f, 0f, baseFontPx * 0.45f, 0x333B4B78)
        fillPaint.color = 0xFFFDFDFD.toInt()
        canvas.drawRoundRect(left, top, right, bottom, r, r, fillPaint)
        fillPaint.clearShadowLayer()

        // Clip internal IDE chrome cleanly to rounded window bounds
        canvas.save()
        clipRectF.set(left, top, right, bottom)
        clipPath.reset()
        clipPath.addRoundRect(clipRectF, r, r, Path.Direction.CW)
        canvas.clipPath(clipPath)

        // Title bar background
        fillPaint.color = 0xFFF8FAFC.toInt()
        canvas.drawRect(left, top, right, top + titleBarH, fillPaint)
        fillPaint.color = 0xFFE2E8F0.toInt()
        canvas.drawRect(left, top + titleBarH - 1f, right, top + titleBarH, fillPaint)

        // Traffic light dots
        val dotR = baseFontPx * 0.18f
        val dotY = top + titleBarH * 0.50f
        val dotX0 = left + baseFontPx * 0.78f
        fillPaint.color = 0xFFFF5F56.toInt(); canvas.drawCircle(dotX0, dotY, dotR, fillPaint)
        fillPaint.color = 0xFFFFBD2E.toInt(); canvas.drawCircle(dotX0 + dotR * 3.2f, dotY, dotR, fillPaint)
        fillPaint.color = 0xFF27C93F.toInt(); canvas.drawCircle(dotX0 + dotR * 6.4f, dotY, dotR, fillPaint)

        // Centered indigo pill `VALORA` + `/ <slug>.js — <Artist>`
        uiPaint.clearShadowLayer()
        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.36f
        val pillTxt = "VALORA"
        val pillW = uiPaint.measureText(pillTxt) + baseFontPx * 0.85f
        val pillH = titleBarH * 0.56f
        val titleMeta = "  /  $slug.js  —  ${artist.take(18)}"
        uiPaint.typeface = sansReg
        val totalTitleW = pillW + uiPaint.measureText(titleMeta)
        val titleStartX = (left + right - totalTitleW) * 0.44f
        val pillT = top + (titleBarH - pillH) * 0.5f

        fillPaint.shader = LinearGradient(
            titleStartX, pillT, titleStartX + pillW, pillT,
            intArrayOf(0xFF3B5BDB.toInt(), 0xFF6D28D9.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(titleStartX, pillT, titleStartX + pillW, pillT + pillH, pillH * 0.42f, pillH * 0.42f, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        uiPaint.typeface = sansBold
        uiPaint.color = Color.WHITE
        canvas.drawText(pillTxt, titleStartX + baseFontPx * 0.42f, pillT + pillH * 0.69f, uiPaint)
        uiPaint.typeface = sansReg
        uiPaint.color = 0xFF475569.toInt()
        canvas.drawText(titleMeta, titleStartX + pillW, pillT + pillH * 0.69f, uiPaint)

        // Left Explorer Sidebar (`#F6F8FC`)
        val sbTop = top + titleBarH
        val sbBot = bottom - statusBarH
        fillPaint.color = 0xFFF6F8FC.toInt()
        canvas.drawRect(left, sbTop, left + sidebarW, sbBot, fillPaint)
        fillPaint.color = 0xFFE2E8F0.toInt()
        canvas.drawRect(left + sidebarW - 1f, sbTop, left + sidebarW, sbBot, fillPaint)

        val sx = left + baseFontPx * 0.65f
        var sy = sbTop + baseFontPx * 1.10f
        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.30f
        uiPaint.color = 0xFF94A3B8.toInt()
        canvas.drawText("EXPLORER", sx, sy, uiPaint)

        uiPaint.typeface = sansReg
        uiPaint.textSize = baseFontPx * 0.36f
        val treeStep = baseFontPx * 0.85f
        val treeItems = listOf(
            "▾ valora" to 0xFF334155.toInt(),
            "▸ assets/audio" to 0xFF475569.toInt(),
            "   ♪ lagu.mp3" to 0xFF64748B.toInt(),
            "   ≡ lirik.txt" to 0xFF64748B.toInt(),
            "▾ src/tracks" to 0xFF334155.toInt(),
        )
        for ((lbl, col) in treeItems) {
            sy += treeStep
            uiPaint.color = col
            canvas.drawText(lbl, sx, sy, uiPaint)
        }
        // Highlighted active file in sidebar
        sy += treeStep
        fillPaint.color = 0xFFE0E7FF.toInt()
        canvas.drawRoundRect(left + baseFontPx * 0.32f, sy - baseFontPx * 0.54f, left + sidebarW - baseFontPx * 0.32f, sy + baseFontPx * 0.24f, baseFontPx * 0.16f, baseFontPx * 0.16f, fillPaint)
        uiPaint.typeface = sansBold
        uiPaint.color = 0xFFD97706.toInt()
        canvas.drawText("JS", sx + baseFontPx * 0.22f, sy, uiPaint)
        uiPaint.typeface = sansBold
        uiPaint.color = 0xFF1D4ED8.toInt()
        canvas.drawText("  $slug.js", sx + baseFontPx * 0.85f, sy, uiPaint)

        // Editor Tab Bar (to the right of sidebar)
        val edL = left + sidebarW
        val tabTop = top + titleBarH
        fillPaint.color = 0xFFF1F5F9.toInt()
        canvas.drawRect(edL, tabTop, right, tabTop + tabBarH, fillPaint)

        val tab1W = baseFontPx * 9.8f
        fillPaint.color = 0xFFFDFDFD.toInt()
        canvas.drawRect(edL, tabTop, edL + tab1W, tabTop + tabBarH, fillPaint)
        fillPaint.color = 0xFF4F46E5.toInt()
        canvas.drawRect(edL, tabTop, edL + tab1W, tabTop + max(2.2f, baseFontPx * 0.08f), fillPaint)

        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.34f
        uiPaint.color = 0xFFD97706.toInt()
        canvas.drawText("JS", edL + baseFontPx * 0.65f, tabTop + tabBarH * 0.66f, uiPaint)
        uiPaint.color = 0xFF1E293B.toInt()
        val tab1Label = "  $slug.js"
        canvas.drawText(tab1Label, edL + baseFontPx * 1.25f, tabTop + tabBarH * 0.66f, uiPaint)
        fillPaint.color = 0xFF3B82F6.toInt()
        canvas.drawCircle(edL + baseFontPx * 1.65f + uiPaint.measureText(tab1Label), tabTop + tabBarH * 0.54f, baseFontPx * 0.12f, fillPaint)

        // Inactive tab `TXT lirik.txt`
        uiPaint.typeface = sansReg
        uiPaint.color = 0xFF64748B.toInt()
        canvas.drawText("TXT  lirik.txt", edL + tab1W + baseFontPx * 0.75f, tabTop + tabBarH * 0.66f, uiPaint)

        // Breadcrumbs row (`src › tracks › <slug>.js › <fnName>()`)
        val crumbTop = tabTop + tabBarH
        fillPaint.color = 0xFFFDFDFD.toInt()
        canvas.drawRect(edL, crumbTop, right, crumbTop + crumbBarH, fillPaint)
        fillPaint.color = 0xFFF1F5F9.toInt()
        canvas.drawRect(edL, crumbTop + crumbBarH - 1f, right, crumbTop + crumbBarH, fillPaint)

        uiPaint.textSize = baseFontPx * 0.33f
        val prefixCrumb = "src  ›  tracks  ›  $slug.js  ›  "
        uiPaint.color = 0xFF94A3B8.toInt()
        canvas.drawText(prefixCrumb, edL + baseFontPx * 0.72f, crumbTop + crumbBarH * 0.68f, uiPaint)
        uiPaint.typeface = sansBold
        uiPaint.color = 0xFF2563EB.toInt()
        canvas.drawText("$fnName()", edL + baseFontPx * 0.72f + uiPaint.measureText(prefixCrumb), crumbTop + crumbBarH * 0.68f, uiPaint)

        // Vibrant Royal-Blue IDE Status Bar (`#2E4AE8 -> #4F46E5`)
        val sbY = bottom - statusBarH
        fillPaint.shader = LinearGradient(
            left, sbY, right, sbY,
            intArrayOf(0xFF2563EB.toInt(), 0xFF3B4AE8.toInt(), 0xFF5B3CE8.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, sbY, right, bottom, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        uiPaint.typeface = monoReg
        uiPaint.textSize = baseFontPx * 0.34f
        uiPaint.color = 0xEEFFFFFF.toInt()
        canvas.drawText("⎇ main   ⊗ 0  ⚠ 0", left + baseFontPx * 0.85f, sbY + statusBarH * 0.66f, uiPaint)
        val rightStatus = "Ln $activeRowNum, Col $activeCol   Spaces: 2   UTF-8   JavaScript"
        val rsw = uiPaint.measureText(rightStatus)
        canvas.drawText(rightStatus, right - rsw - baseFontPx * 0.90f, sbY + statusBarH * 0.66f, uiPaint)

        canvas.restore() // end rounded IDE window clip

        // Thin crisp border around IDE window
        strokePaint.color = 0x66CBD5E1
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(left, top, right, bottom, r, r, strokePaint)
    }

    // =========================================================================
    // 6. GUTTER, LIGHT-MODE SYNTAX HIGHLIGHTING, CARET, BADGES & POPUPS
    // =========================================================================
    private fun drawIdeGutter(
        canvas: Canvas,
        line: CodingKineticEngine.CodeLine,
        gutterLeft: Float,
        rowY: Float,
        isCurrent: Boolean,
        baseFontPx: Float,
        monoBold: Typeface,
        monoReg: Typeface,
    ) {
        val markerX = gutterLeft + baseFontPx * 0.68f
        val markerY = rowY - baseFontPx * 0.28f

        when (line.gutterMarker) {
            CodingKineticEngine.GutterMarker.BREAKPOINT_RED -> {
                fillPaint.shader = null
        fillPaint.alpha = 255
                fillPaint.color = 0xFFEF4444.toInt()
                canvas.drawCircle(markerX, markerY, baseFontPx * 0.17f, fillPaint)
            }
            CodingKineticEngine.GutterMarker.LIGHTBULB -> {
                fillPaint.shader = null
        fillPaint.alpha = 255
                fillPaint.color = 0xFFF59E0B.toInt()
                canvas.drawCircle(markerX, markerY - baseFontPx * 0.04f, baseFontPx * 0.16f, fillPaint)
                fillPaint.color = 0xFF94A3B8.toInt()
                canvas.drawRect(markerX - baseFontPx * 0.08f, markerY + baseFontPx * 0.12f, markerX + baseFontPx * 0.08f, markerY + baseFontPx * 0.20f, fillPaint)
            }
            CodingKineticEngine.GutterMarker.COLOR_SWATCH -> {
                val sw = baseFontPx * 0.42f
                val swX = gutterLeft + baseFontPx * 2.45f
                fillPaint.shader = null
        fillPaint.alpha = 255
                fillPaint.color = line.swatchColor
                canvas.drawRoundRect(swX, rowY - baseFontPx * 0.56f, swX + sw, rowY - baseFontPx * 0.56f + sw, baseFontPx * 0.10f, baseFontPx * 0.10f, fillPaint)
            }
            CodingKineticEngine.GutterMarker.NONE -> Unit
        }

        uiPaint.clearShadowLayer()
        uiPaint.typeface = if (isCurrent) monoBold else monoReg
        uiPaint.textSize = baseFontPx * 0.50f
        uiPaint.color = if (isCurrent) 0xFF2563EB.toInt() else 0xFF94A3B8.toInt()
        canvas.drawText(String.format("%02d", line.lineNumber.coerceAtMost(99)), gutterLeft + baseFontPx * 1.15f, rowY - baseFontPx * 0.08f, uiPaint)
    }

    private fun drawLightSyntaxCodeLine(
        canvas: Canvas,
        line: CodingKineticEngine.CodeLine,
        songPosMs: Long,
        startX: Float,
        baselineY: Float,
        baseFontPx: Float,
        codeFace: Typeface,
        liveTyping: Boolean,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
    ): Float {
        textPaint.typeface = codeFace
        textPaint.textSize = baseFontPx
        textPaint.letterSpacing = 0.01f
        textPaint.clearShadowLayer()

        var x = startX
        for (i in line.segments.indices) {
            val seg = line.segments[i]
            if (liveTyping && songPosMs < seg.startMs) break

            val isCurrentSeg = liveTyping && (i == line.segments.lastIndex || songPosMs < line.segments[i + 1].startMs)
            val baseColor = resolveLightSyntaxColor(seg.role)
            val segStartX = x
            val len = seg.text.length
            var visibleW = 0f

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
                )
                val chW = textPaint.measureText(seg.text, c, c + 1)
                if (g.alpha <= 0.01f) break

                val glyphCol = blendRgb(baseColor, 0xFF3B5BDB.toInt(), g.highlightMix)
                textPaint.color = Gfx.withAlpha(glyphCol, g.alpha)

                val cy = baselineY + g.offsetY
                if (abs(g.scale - 1f) > 0.004f) {
                    canvas.save()
                    canvas.scale(g.scale, g.scale, x + chW * 0.5f, cy - baseFontPx * 0.34f)
                    canvas.drawText(seg.text, c, c + 1, x, cy, textPaint)
                    canvas.restore()
                } else {
                    canvas.drawText(seg.text, c, c + 1, x, cy, textPaint)
                }

                x += chW
                visibleW += chW
            }

            if (seg.isWarning && visibleW > 6f) {
                drawWavyAmberSquiggle(canvas, segStartX, baselineY + baseFontPx * 0.14f, visibleW, baseFontPx)
            }
        }
        return x
    }

    private fun drawBlueTypingCaret(
        canvas: Canvas,
        cursorX: Float,
        baselineY: Float,
        baseFontPx: Float,
        glowIntensity: Float,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        tSec: Float,
    ) {
        val caretW = max(2.6f, baseFontPx * 0.095f)
        val topY = baselineY - baseFontPx * 0.84f
        val botY = baselineY + baseFontPx * 0.22f
        val pulse = 0.82f + 0.18f * (sin(tSec * 7.2f) * 0.5f + 0.5f)
        val glow = glowIntensity.coerceIn(0.15f, 1.15f)

        // Soft lavender-blue caret aura
        val haloR = baseFontPx * (0.68f + 0.12f * rhythm.beatPulse)
        fillPaint.shader = RadialGradient(
            cursorX + caretW * 0.5f, (topY + botY) * 0.5f, haloR,
            intArrayOf(Gfx.withAlpha(0xFF4F46E5.toInt(), 0.34f * glow), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cursorX + caretW * 0.5f, (topY + botY) * 0.5f, haloR, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        fillPaint.color = Gfx.withAlpha(0xFF3B5BDB.toInt(), pulse)
        canvas.drawRoundRect(cursorX + 1.5f, topY, cursorX + 1.5f + caretW, botY, caretW * 0.45f, caretW * 0.45f, fillPaint)
    }

    private fun drawInlineIdeBadge(
        canvas: Canvas,
        kind: CodingKineticEngine.InlineBadgeKind,
        text: String,
        x: Float,
        baselineY: Float,
        baseFontPx: Float,
        alpha: Float,
        sansBold: Typeface,
        monoReg: Typeface,
    ) {
        uiPaint.clearShadowLayer()
        val fontSz = baseFontPx * 0.38f
        uiPaint.textSize = fontSz

        if (kind == CodingKineticEngine.InlineBadgeKind.GIT_BLAME) {
            uiPaint.typeface = Typeface.create(monoReg, Typeface.ITALIC)
            uiPaint.color = Gfx.withAlpha(0xFF94A3B8.toInt(), alpha * 0.88f)
            canvas.drawText(text, x, baselineY - baseFontPx * 0.08f, uiPaint)
            return
        }

        val (bgCol, fgCol) = when (kind) {
            CodingKineticEngine.InlineBadgeKind.BEAT_DROP -> 0xFFFCE7F3.toInt() to 0xFFDB2777.toInt()
            CodingKineticEngine.InlineBadgeKind.WARN_BASS -> 0xFFFEF3C7.toInt() to 0xFFB45309.toInt()
            CodingKineticEngine.InlineBadgeKind.RESOLVED -> 0xFFD1FAE5.toInt() to 0xFF059669.toInt()
            else -> 0xFFF1F5F9.toInt() to 0xFF64748B.toInt()
        }

        uiPaint.typeface = if (kind == CodingKineticEngine.InlineBadgeKind.TYPE_HINT) monoReg else sansBold
        val tw = uiPaint.measureText(text)
        val padX = baseFontPx * 0.36f
        val pillH = baseFontPx * 0.78f
        val pillT = baselineY - baseFontPx * 0.68f

        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.color = Gfx.withAlpha(bgCol, alpha)
        canvas.drawRoundRect(x, pillT, x + tw + padX * 2f, pillT + pillH, pillH * 0.45f, pillH * 0.45f, fillPaint)

        uiPaint.color = Gfx.withAlpha(fgCol, alpha)
        canvas.drawText(text, x + padX, pillT + pillH * 0.70f, uiPaint)
    }

    private fun drawIntelliSensePopup(
        canvas: Canvas,
        line: CodingKineticEngine.CodeLine,
        anchorX: Float,
        baselineY: Float,
        baseFontPx: Float,
        alpha: Float,
        monoBold: Typeface,
        monoReg: Typeface,
        sansReg: Typeface,
    ) {
        val r = baseFontPx * 0.36f
        uiPaint.clearShadowLayer()

        if (line.popupKind == CodingKineticEngine.PopupKind.HOVER_SIGNATURE) {
            // Floating Hover Signature Card above active method call (matches 0:08 of reference!)
            uiPaint.typeface = monoBold
            uiPaint.textSize = baseFontPx * 0.38f
            val w1 = uiPaint.measureText(line.popupTitle)
            uiPaint.typeface = sansReg
            uiPaint.textSize = baseFontPx * 0.35f
            val w2 = uiPaint.measureText(line.popupSub)
            val cardW = max(w1, w2) + baseFontPx * 1.25f
            val cardH = baseFontPx * 1.95f
            val cardL = (anchorX - cardW * 0.25f).coerceAtLeast(baseFontPx * 0.4f)
            val cardT = baselineY - baseFontPx * 3.15f

            fillPaint.shader = null
        fillPaint.alpha = 255
            fillPaint.setShadowLayer(baseFontPx * 0.55f, 0f, baseFontPx * 0.20f, Gfx.withAlpha(0xFF3B4B78.toInt(), 0.22f * alpha))
            fillPaint.color = Gfx.withAlpha(0xFAFFFFFF.toInt(), alpha)
            canvas.drawRoundRect(cardL, cardT, cardL + cardW, cardT + cardH, r, r, fillPaint)
            fillPaint.clearShadowLayer()

            strokePaint.color = Gfx.withAlpha(0xFFCBD5E1.toInt(), alpha * 0.9f)
            strokePaint.strokeWidth = 1.2f
            canvas.drawRoundRect(cardL, cardT, cardL + cardW, cardT + cardH, r, r, strokePaint)

            uiPaint.typeface = monoBold
            uiPaint.textSize = baseFontPx * 0.38f
            uiPaint.color = Gfx.withAlpha(0xFF2563EB.toInt(), alpha)
            canvas.drawText(line.popupTitle, cardL + baseFontPx * 0.55f, cardT + baseFontPx * 0.78f, uiPaint)

            uiPaint.typeface = sansReg
            uiPaint.textSize = baseFontPx * 0.35f
            uiPaint.color = Gfx.withAlpha(0xFF475569.toInt(), alpha)
            canvas.drawText(line.popupSub, cardL + baseFontPx * 0.55f, cardT + baseFontPx * 1.45f, uiPaint)
        } else {
            // Floating Autocomplete Dropdown below cursor (matches 0:18 of reference!)
            val items = line.popupItems.ifEmpty { listOf(line.popupTitle, "beatSync", "audioFlow") }
            val rowH = baseFontPx * 0.92f
            val cardW = baseFontPx * 11.2f
            val cardH = rowH * items.size + baseFontPx * 0.45f
            val cardL = anchorX
            val cardT = baselineY + baseFontPx * 0.45f

            fillPaint.shader = null
        fillPaint.alpha = 255
            fillPaint.setShadowLayer(baseFontPx * 0.60f, 0f, baseFontPx * 0.24f, Gfx.withAlpha(0xFF3B4B78.toInt(), 0.24f * alpha))
            fillPaint.color = Gfx.withAlpha(0xFAFFFFFF.toInt(), alpha)
            canvas.drawRoundRect(cardL, cardT, cardL + cardW, cardT + cardH, r, r, fillPaint)
            fillPaint.clearShadowLayer()

            strokePaint.color = Gfx.withAlpha(0xFFCBD5E1.toInt(), alpha * 0.9f)
            strokePaint.strokeWidth = 1.2f
            canvas.drawRoundRect(cardL, cardT, cardL + cardW, cardT + cardH, r, r, strokePaint)

            items.forEachIndexed { idx, item ->
                val ry = cardT + baseFontPx * 0.22f + idx * rowH
                if (idx == 0) {
                    fillPaint.color = Gfx.withAlpha(0xFFE0E7FF.toInt(), alpha)
                    canvas.drawRoundRect(cardL + baseFontPx * 0.18f, ry, cardL + cardW - baseFontPx * 0.18f, ry + rowH, baseFontPx * 0.20f, baseFontPx * 0.20f, fillPaint)
                }
                // Small purple/blue symbol icon
                fillPaint.color = Gfx.withAlpha(if (idx == 0) 0xFF7C3AED.toInt() else 0xFF3B82F6.toInt(), alpha * 0.22f)
                val icSz = rowH * 0.56f
                val icL = cardL + baseFontPx * 0.44f
                val icT = ry + (rowH - icSz) * 0.5f
                canvas.drawRoundRect(icL, icT, icL + icSz, icT + icSz, icSz * 0.25f, icSz * 0.25f, fillPaint)

                uiPaint.typeface = if (idx == 0) monoBold else monoReg
                uiPaint.textSize = baseFontPx * 0.36f
                uiPaint.color = Gfx.withAlpha(if (idx == 0) 0xFF1E3A8A.toInt() else 0xFF475569.toInt(), alpha)
                canvas.drawText(item, icL + icSz + baseFontPx * 0.36f, ry + rowH * 0.68f, uiPaint)

                if (idx == 0 && line.popupSub.isNotEmpty()) {
                    uiPaint.typeface = monoReg
                    uiPaint.textSize = baseFontPx * 0.32f
                    uiPaint.color = Gfx.withAlpha(0xFF64748B.toInt(), alpha)
                    canvas.drawText(line.popupSub.take(18), cardL + cardW * 0.52f, ry + rowH * 0.68f, uiPaint)
                }
            }
        }
    }

    // =========================================================================
    // 7. INTEGRATED BOTTOM TERMINAL PANEL (OUTRO) & FLOATING MACOS DOCK
    // =========================================================================
    private fun drawIntegratedTerminalPanel(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        baseFontPx: Float,
        slug: String,
        title: String,
        artist: String,
        lyricCount: Int,
        monoBold: Typeface,
        monoReg: Typeface,
        sansBold: Typeface,
    ) {
        canvas.save()
        canvas.clipRect(left, top, right, bottom)
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.color = 0xFFF8FAFC.toInt()
        canvas.drawRect(left, top, right, bottom, fillPaint)
        fillPaint.color = 0xFFE2E8F0.toInt()
        canvas.drawRect(left, top, right, top + 1.4f, fillPaint)

        val x = left + baseFontPx * 0.85f
        val tabY = top + baseFontPx * 0.88f
        uiPaint.clearShadowLayer()
        uiPaint.typeface = sansBold
        uiPaint.textSize = baseFontPx * 0.32f
        uiPaint.color = 0xFF1D4ED8.toInt()
        canvas.drawText("TERMINAL", x, tabY, uiPaint)
        fillPaint.color = 0xFF2563EB.toInt()
        canvas.drawRect(x, tabY + baseFontPx * 0.16f, x + uiPaint.measureText("TERMINAL"), tabY + baseFontPx * 0.24f, fillPaint)

        uiPaint.color = 0xFF94A3B8.toInt()
        canvas.drawText("OUTPUT     DEBUG CONSOLE", x + baseFontPx * 2.65f, tabY, uiPaint)

        uiPaint.textSize = baseFontPx * 0.38f
        val line1Y = top + baseFontPx * 2.05f
        val step = baseFontPx * 0.82f
        uiPaint.typeface = monoBold
        uiPaint.color = 0xFF1E293B.toInt()
        canvas.drawText("❯ node $slug.js", x, line1Y, uiPaint)

        uiPaint.typeface = monoReg
        uiPaint.color = 0xFFDB2777.toInt()
        canvas.drawText("› Now Playing: $title — $artist", x, line1Y + step, uiPaint)

        uiPaint.typeface = monoBold
        uiPaint.color = 0xFF059669.toInt()
        canvas.drawText("✓ All $lyricCount lyric sequences executed cleanly (0 errors)", x, line1Y + step * 2f, uiPaint)
        canvas.restore()
    }

    private fun drawMacDock(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        baseFontPx: Float,
        sansBold: Typeface,
        monoBold: Typeface,
    ) {
        val r = height * 0.36f
        fillPaint.shader = null
        fillPaint.alpha = 255
        fillPaint.setShadowLayer(baseFontPx * 0.75f, 0f, baseFontPx * 0.28f, 0x2B3B4B78)
        fillPaint.color = 0xEBFFFFFF.toInt()
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, fillPaint)
        fillPaint.clearShadowLayer()

        strokePaint.color = 0x77FFFFFF
        strokePaint.strokeWidth = 1.4f
        canvas.drawRoundRect(left, top, left + width, top + height, r, r, strokePaint)

        val iconSz = height * 0.64f
        val gap = (width - iconSz * 5f) / 6f
        val iy = top + (height - iconSz) * 0.44f
        val ir = iconSz * 0.24f

        for (i in 0 until 5) {
            val ix = left + gap + i * (iconSz + gap)
            when (i) {
                0 -> {
                    // Finder (two-tone blue square)
                    fillPaint.color = 0xFF3B82F6.toInt()
                    canvas.drawRoundRect(ix, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    fillPaint.color = 0xFFBFDBFE.toInt()
                    canvas.drawRoundRect(ix + iconSz * 0.50f, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    uiPaint.typeface = sansBold
                    uiPaint.textSize = iconSz * 0.48f
                    uiPaint.color = 0xFF1E3A8A.toInt()
                    canvas.drawText(":)", ix + iconSz * 0.28f, iy + iconSz * 0.66f, uiPaint)
                }
                1 -> {
                    // VALORA / Antigravity (`Λ` indigo chevron on white)
                    fillPaint.color = Color.WHITE
                    canvas.drawRoundRect(ix, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    uiPaint.typeface = sansBold
                    uiPaint.textSize = iconSz * 0.56f
                    uiPaint.color = 0xFF4F46E5.toInt()
                    canvas.drawText("Λ", ix + iconSz * 0.30f, iy + iconSz * 0.70f, uiPaint)
                    // Active dot
                    fillPaint.color = 0xFF334155.toInt()
                    canvas.drawCircle(ix + iconSz * 0.5f, top + height - baseFontPx * 0.18f, baseFontPx * 0.08f, fillPaint)
                }
                2 -> {
                    // Terminal (`>_` dark charcoal)
                    fillPaint.color = 0xFF1E293B.toInt()
                    canvas.drawRoundRect(ix, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    uiPaint.typeface = monoBold
                    uiPaint.textSize = iconSz * 0.46f
                    uiPaint.color = 0xFF38BDF8.toInt()
                    canvas.drawText(">_", ix + iconSz * 0.18f, iy + iconSz * 0.66f, uiPaint)
                }
                3 -> {
                    // Music (vibrant pink-red + white note)
                    fillPaint.color = 0xFFF43F5E.toInt()
                    canvas.drawRoundRect(ix, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    uiPaint.typeface = sansBold
                    uiPaint.textSize = iconSz * 0.54f
                    uiPaint.color = Color.WHITE
                    canvas.drawText("♫", ix + iconSz * 0.24f, iy + iconSz * 0.68f, uiPaint)
                    // Active dot
                    fillPaint.color = 0xFF334155.toInt()
                    canvas.drawCircle(ix + iconSz * 0.5f, top + height - baseFontPx * 0.18f, baseFontPx * 0.08f, fillPaint)
                }
                else -> {
                    // Safari (sky-blue compass circle)
                    fillPaint.color = Color.WHITE
                    canvas.drawRoundRect(ix, iy, ix + iconSz, iy + iconSz, ir, ir, fillPaint)
                    fillPaint.color = 0xFF0EA5E9.toInt()
                    canvas.drawCircle(ix + iconSz * 0.5f, iy + iconSz * 0.5f, iconSz * 0.36f, fillPaint)
                    fillPaint.color = Color.WHITE
                    canvas.drawCircle(ix + iconSz * 0.5f, iy + iconSz * 0.5f, iconSz * 0.09f, fillPaint)
                }
            }
        }
    }

    private fun drawWavyAmberSquiggle(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        baseFontPx: Float,
    ) {
        strokePaint.shader = null
        strokePaint.color = 0xFFD97706.toInt()
        strokePaint.strokeWidth = max(1.6f, baseFontPx * 0.055f)
        val step = max(4.2f, baseFontPx * 0.16f)
        val amp = max(1.6f, baseFontPx * 0.062f)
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

    private fun resolveLightSyntaxColor(role: Int): Int = when (role) {
        CodingKineticEngine.ROLE_KEYWORD -> 0xFF7C3AED.toInt()   // Rich Violet-Purple (`export`, `const`, `let`, `await`, `return`)
        CodingKineticEngine.ROLE_VARIABLE -> 0xFF0D9488.toInt()  // Deep Emerald-Teal (`vibe`, `aura`, `target`, `list`)
        CodingKineticEngine.ROLE_FUNCTION -> 0xFF2563EB.toInt()  // Vivid Royal Blue (`bebas`, `rasa`, `dibayar`, `sakit`)
        CodingKineticEngine.ROLE_STRING -> 0xFFC02669.toInt()    // Deep Crimson-Magenta (`"perawan"`, `"juta"`, `"lagi"`)
        CodingKineticEngine.ROLE_OBJECT -> 0xFFC02669.toInt()    // Deep Crimson-Magenta (`janda`, `andri.fvnky`)
        CodingKineticEngine.ROLE_BRACKET -> 0xFFD97706.toInt()   // Warm Amber-Orange (`(`, `)`, `{`, `}`, `);`)
        else -> 0xFF475569.toInt()                               // Crisp Slate (`=`, `.`, `,`)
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

        cachedSansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        cachedSansReg = Typeface.SANS_SERIF
        cachedMonoBold = if (android.os.Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.MONOSPACE, 700, false)
        } else {
            Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        cachedMonoReg = Typeface.MONOSPACE
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "$m:${String.format("%02d", s)}"
    }

    private fun buildSlug(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "valora_track" }.take(20)

    private fun buildCamelIdent(raw: String): String {
        val parts = raw.split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "valoraTrack"
        return parts.take(4).mapIndexed { i, p ->
            val low = p.lowercase()
            if (i == 0) low else low.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("")
    }

    private fun blendRgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
