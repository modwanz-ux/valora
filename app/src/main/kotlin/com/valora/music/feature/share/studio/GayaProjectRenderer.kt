package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Unified GAYA Multi-Layer & Timeline Renderer.
 * Called identically by both Live Preview and VideoMaker MP4 Export using normalized (0..1) coordinates
 * so position, size, crop, colors, overlays, effects, keyframes, and synced lyrics match 100%.
 */
internal object GayaProjectRenderer {

    private val seeds = Array(64) { i ->
        fun h(s: Double): Float {
            val v = sin(s) * 43758.5453123
            return (v - floor(v)).toFloat()
        }
        floatArrayOf(h(i * 19.7 + 1.3), h(i * 43.1 + 7.2), h(i * 71.9 + 3.8), h(i * 97.3 + 11.5))
    }

    fun drawProject(
        context: Context,
        canvas: Canvas,
        workBmp: Bitmap,
        workCanvas: Canvas,
        w: Int,
        h: Int,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        syncedLines: List<SyncedLyricLine>,
        mediaCache: GayaMediaCache,
        vfxRenderer: VisualEffectsRenderer,
        drawVerifiedBadge: (Canvas, Float, Float, Float) -> Unit,
        exactExport: Boolean = false,
    ) {
        val project = config.gayaProject
        val wf = w.toFloat()
        val hf = h.toFloat()
        val tSec = tMs / 1000f

        workBmp.eraseColor(Color.BLACK)

        // Render every visible layer strictly in Z-order (index 0 = bottom, lastIndex = top)
        for (layer in project.layers) {
            if (!layer.visible) continue
            val envAlpha = layer.timelineEnvelope(tSec)
            if (envAlpha <= 0.005f) continue

            when (layer.kind) {
                GayaLayerKind.BACKGROUND -> {
                    val bg = layer.background ?: continue
                    drawBackgroundLayer(workCanvas, wf, hf, tMs, tSec, layer, bg, envAlpha, mediaCache, exactExport)
                }
                GayaLayerKind.IMAGE_OVERLAY, GayaLayerKind.VIDEO_OVERLAY -> {
                    val ov = layer.overlay ?: continue
                    drawOverlayLayer(workCanvas, wf, hf, tMs, tSec, layer, ov, envAlpha, mediaCache, exactExport)
                }
                GayaLayerKind.LYRICS, GayaLayerKind.ARTIST, GayaLayerKind.TITLE, GayaLayerKind.EXTRA_TEXT -> {
                    val ts = layer.text ?: continue
                    drawTextLayer(
                        context = context,
                        canvas = workCanvas,
                        wf = wf,
                        hf = hf,
                        tMs = tMs,
                        tSec = tSec,
                        config = config,
                        layer = layer,
                        ts = ts,
                        envAlpha = envAlpha,
                        title = title,
                        artist = artist,
                        syncedLines = syncedLines,
                        mediaCache = mediaCache,
                        drawVerifiedBadge = drawVerifiedBadge,
                    )
                }
                GayaLayerKind.CINEMATIC_FX, GayaLayerKind.LIGHTING, GayaLayerKind.PARTICLES -> {
                    val fx = layer.cinematicFx ?: continue
                    drawCinematicFxLayer(workBmp, workCanvas, w, h, tSec, fx, envAlpha, vfxRenderer)
                }
            }
        }

        // Apply any additional VALORA VFX Studio layers stacked by the user
        val activeStudioVfx = config.vfxLayers.filter {
            it.enabled && it.get(VfxParam.OPACITY) > 0.01f && it.get(VfxParam.INTENSITY) > 0.01f
        }
        if (activeStudioVfx.isNotEmpty()) {
            vfxRenderer.applyLayers(canvas, workBmp, w, h, tSec, activeStudioVfx)
        } else {
            canvas.drawBitmap(workBmp, 0f, 0f, null)
        }

        // Optional username & optional watermark (never forced)
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
        val footerY = hf * 0.945f
        val handle = config.username.trim().removePrefix("@")
        if (handle.isNotEmpty()) {
            val uPaint = TextPaint(sharpFlags).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = Gfx.font(context, "plus_jakarta_sans", 500)
                textSize = min(wf, hf) * 0.025f
                textAlign = Paint.Align.RIGHT
                setShadowLayer(4f, 0f, 1f, 0x88000000.toInt())
            }
            canvas.drawText("@$handle", wf * 0.94f, footerY, uPaint)
        }
        if (config.showWatermark) {
            val wPaint = TextPaint(sharpFlags).apply {
                color = 0xAAFFFFFF.toInt()
                typeface = Gfx.font(context, "plus_jakarta_sans", 700)
                textSize = min(wf, hf) * 0.024f
                letterSpacing = 0.08f
            }
            canvas.drawText("VALORA", wf * 0.06f, footerY, wPaint)
        }
    }

    // =========================================================================
    // A. BACKGROUND LAYER (PHOTO / VIDEO / GRADIENT + GRADING + BLUR + MOTION)
    // =========================================================================
    private fun drawBackgroundLayer(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tMs: Float,
        tSec: Float,
        layer: GayaLayer,
        bg: GayaBackgroundConfig,
        envAlpha: Float,
        mediaCache: GayaMediaCache,
        exactExport: Boolean,
    ) {
        val kf = layer.evalKeyframes(tSec, bg.posX, bg.posY, bg.zoom, envAlpha, 0f)
        val bmp: Bitmap? = when (bg.mediaKind) {
            GayaMediaKind.IMAGE -> mediaCache.loadImage(bg.mediaUri, maxDim = 1920)
            GayaMediaKind.VIDEO -> mediaCache.loadVideoFrame(bg.mediaUri, (tMs - layer.startSec * 1000f).toLong().coerceAtLeast(0L), exactExport)
            GayaMediaKind.NONE -> null
        }

        val animZoom = when (bg.animation) {
            GayaAnimation.KEN_BURNS -> 1f + 0.08f * (0.5f + 0.5f * sin(tSec * 0.35f))
            GayaAnimation.ZOOM_IN -> 1f + (tSec * 0.015f).coerceAtMost(0.28f)
            GayaAnimation.ZOOM_OUT -> (1.22f - tSec * 0.014f).coerceAtLeast(1.0f)
            else -> 1f
        }
        val animPanX = when (bg.animation) {
            GayaAnimation.KEN_BURNS -> sin(tSec * 0.25f) * wf * 0.025f
            GayaAnimation.FLOAT_WAVE -> sin(tSec * 0.9f) * wf * 0.018f
            else -> 0f
        }
        val animPanY = when (bg.animation) {
            GayaAnimation.KEN_BURNS -> cos(tSec * 0.22f) * hf * 0.020f
            GayaAnimation.FLOAT_WAVE -> cos(tSec * 1.1f) * hf * 0.018f
            else -> 0f
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (kf.opacity * 255f).roundToInt().coerceIn(0, 255)
            colorFilter = buildGradingFilter(bg.brightness, bg.contrast, bg.saturation, bg.exposure)
        }

        if (bmp != null && !bmp.isRecycled) {
            val drawBmp = if (bg.blur > 0.03f) {
                runCatching { Gfx.blurred(bmp, (bg.blur * 28f).coerceAtLeast(1.5f), keepSize = false) }.getOrNull() ?: bmp
            } else {
                bmp
            }
            val bw = drawBmp.width.toFloat().coerceAtLeast(1f)
            val bh = drawBmp.height.toFloat().coerceAtLeast(1f)
            val baseScale = if (bg.fillCrop) max(wf / bw, hf / bh) else min(wf / bw, hf / bh)
            val finalScale = baseScale * kf.scale.coerceIn(0.3f, 3.5f) * animZoom
            val dw = bw * finalScale
            val dh = bh * finalScale
            val cx = kf.posX * wf + animPanX
            val cy = kf.posY * hf + animPanY
            val dst = RectF(cx - dw * 0.5f, cy - dh * 0.5f, cx + dw * 0.5f, cy + dh * 0.5f)
            canvas.save()
            if (kf.rotationDeg != 0f) canvas.rotate(kf.rotationDeg, cx, cy)
            canvas.drawBitmap(drawBmp, null, dst, paint)
            canvas.restore()
        } else {
            paint.shader = LinearGradient(0f, 0f, wf, hf, bg.colorTop, bg.colorBot, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, wf, hf, paint)
            paint.shader = null
        }
    }

    // =========================================================================
    // B. CUSTOM OVERLAY LAYER (PNG/JPG/WEBP/MP4/MOV + BLEND + MASK + CROP + GLOW)
    // =========================================================================
    private fun drawOverlayLayer(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tMs: Float,
        tSec: Float,
        layer: GayaLayer,
        ov: GayaOverlayConfig,
        envAlpha: Float,
        mediaCache: GayaMediaCache,
        exactExport: Boolean,
    ) {
        val rawBmp: Bitmap? = when (ov.mediaKind) {
            GayaMediaKind.IMAGE -> mediaCache.loadImage(ov.mediaUri, maxDim = 1600)
            GayaMediaKind.VIDEO -> mediaCache.loadVideoFrame(ov.mediaUri, (tMs - layer.startSec * 1000f).toLong().coerceAtLeast(0L), exactExport)
            GayaMediaKind.NONE -> null
        }
        val bmp = rawBmp?.takeIf { !it.isRecycled } ?: return
        val drawBmp = if (ov.blur > 0.03f) {
            runCatching { Gfx.blurred(bmp, (ov.blur * 22f).coerceAtLeast(1.5f), keepSize = false) }.getOrNull() ?: bmp
        } else {
            bmp
        }

        val kf = layer.evalKeyframes(tSec, ov.posX, ov.posY, ov.scale, ov.opacity, ov.rotationDeg)
        val animOffset = evalAnimOffset(tSec, layer, wf, hf)
        val finalOpacity = (kf.opacity * envAlpha).coerceIn(0f, 1f)
        if (finalOpacity <= 0.01f) return

        val cx = kf.posX * wf + animOffset.first
        val cy = kf.posY * hf + animOffset.second
        val targetW = wf * ov.widthFrac * kf.scale * animOffset.third
        val targetH = hf * ov.heightFrac * kf.scale * animOffset.third
        val dst = RectF(cx - targetW * 0.5f, cy - targetH * 0.5f, cx + targetW * 0.5f, cy + targetH * 0.5f)

        // Crop inset on source bitmap
        val inset = ov.cropInset.coerceIn(0f, 0.42f)
        val srcRect = Rect(
            (drawBmp.width * inset).roundToInt(),
            (drawBmp.height * inset).roundToInt(),
            (drawBmp.width * (1f - inset)).roundToInt().coerceAtLeast(1),
            (drawBmp.height * (1f - inset)).roundToInt().coerceAtLeast(1),
        )

        canvas.save()
        if (kf.rotationDeg != 0f) canvas.rotate(kf.rotationDeg, cx, cy)

        // Optional shadow or glow behind overlay
        if (ov.shadow > 0.02f) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Gfx.withAlpha(Color.BLACK, ov.shadow * 0.55f * finalOpacity)
                setShadowLayer(min(wf, hf) * 0.03f * ov.shadow, 0f, min(wf, hf) * 0.014f, Gfx.withAlpha(Color.BLACK, 0.75f * finalOpacity))
            }
            canvas.drawRoundRect(dst, targetW * 0.05f, targetW * 0.05f, sp)
        }
        if (ov.glow > 0.02f) {
            val gr = max(targetW, targetH) * (0.65f + ov.glow * 0.35f)
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, gr, intArrayOf(Gfx.withAlpha(0xFF7CE2FF.toInt(), ov.glow * 0.45f * finalOpacity), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(cx, cy, gr, gp)
        }

        // Masking clip
        when (ov.maskShape) {
            GayaMaskShape.ROUNDED -> {
                val r = min(targetW, targetH) * 0.14f
                canvas.clipPath(Path().apply { addRoundRect(dst, r, r, Path.Direction.CW) })
            }
            GayaMaskShape.CIRCLE -> {
                val r = min(targetW, targetH) * 0.5f
                canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
            }
            else -> Unit
        }

        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (finalOpacity * 255f).roundToInt().coerceIn(0, 255)
            xfermode = toPorterDuff(ov.blendMode)
        }
        canvas.drawBitmap(drawBmp, srcRect, dst, p)

        // Soft edge fade masks
        if (ov.maskShape == GayaMaskShape.TOP_FADE || ov.maskShape == GayaMaskShape.BOTTOM_FADE) {
            val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = if (ov.maskShape == GayaMaskShape.TOP_FADE) {
                    LinearGradient(dst.left, dst.top, dst.left, dst.top + dst.height() * 0.45f, 0xCC000000.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                } else {
                    LinearGradient(dst.left, dst.bottom, dst.left, dst.bottom - dst.height() * 0.45f, 0xCC000000.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
            }
            canvas.drawRect(dst, fp)
        }
        canvas.restore()
    }

    // =========================================================================
    // C. INDEPENDENT TEXT & SYNCED LYRICS LAYERS
    // =========================================================================
    private fun drawTextLayer(
        context: Context,
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tMs: Float,
        tSec: Float,
        config: MusicVideoConfig,
        layer: GayaLayer,
        ts: GayaTextStyle,
        envAlpha: Float,
        title: String,
        artist: String,
        syncedLines: List<SyncedLyricLine>,
        mediaCache: GayaMediaCache,
        drawVerifiedBadge: (Canvas, Float, Float, Float) -> Unit,
    ) {
        val kf = layer.evalKeyframes(tSec, ts.posX, ts.posY, 1.0f, ts.opacity, 0f)
        val finalOpacity = (kf.opacity * envAlpha).coerceIn(0f, 1f)
        if (finalOpacity <= 0.01f) return

        val baseFace = ts.font.typeface(context)
        val resolvedFace = mediaCache.loadCustomFont(ts.customFontUri, baseFace)
        val styledFace = if (ts.bold) Typeface.create(resolvedFace, Typeface.BOLD) else resolvedFace
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
        val textSizePx = hf * ts.sizeNorm * kf.scale
        val blockW = (wf * ts.maxWidthFrac).roundToInt().coerceAtLeast(120)

        val songPosMs = (if (config.fullSong) 0L else config.startMs) + tMs.toLong()
        var textToDraw: String
        var nextLineText = ""
        var lineEnter = 1f

        when (layer.kind) {
            GayaLayerKind.LYRICS -> {
                val activeIdx = findActiveLineIndex(syncedLines, songPosMs)
                val line = syncedLines.getOrNull(activeIdx)
                val fullLine = line?.text.orEmpty()
                if (fullLine.isBlank()) return
                nextLineText = if (ts.showNextLine) syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty() else ""
                val elapsedMs = if (line != null) (songPosMs - line.startMs).coerceAtLeast(0L) else 1000L
                val durMs = if (line != null) (line.endMs - line.startMs).coerceAtLeast(1000L) else 3000L
                val speed = ts.animSpeed.coerceIn(0.3f, 2.5f)
                val u = (elapsedMs / (380f / speed)).coerceIn(0f, 1f)
                lineEnter = u * u * (3f - 2f * u)

                textToDraw = if (ts.animation == GayaAnimation.TYPEWRITER_WORDS) {
                    val words = fullLine.split(" ").filter { it.isNotBlank() }
                    val revFrac = (elapsedMs.toFloat() / ((durMs * 0.72f) / speed).coerceAtLeast(500f)).coerceIn(0.15f, 1f)
                    val count = max(1, (words.size * revFrac + 0.5f).toInt().coerceAtMost(words.size))
                    words.take(count).joinToString(" ")
                } else {
                    fullLine
                }
            }
            GayaLayerKind.ARTIST -> textToDraw = ts.customText.ifBlank { artist.ifBlank { "VALORA" } }
            GayaLayerKind.TITLE -> textToDraw = ts.customText.ifBlank { "- ${title.ifBlank { "Music Video" }}" }
            GayaLayerKind.EXTRA_TEXT -> textToDraw = ts.customText.ifBlank { "Teks Kustom" }
            else -> return
        }

        val slideDx = when (ts.animation) {
            GayaAnimation.SLIDE_LEFT -> (1f - lineEnter) * wf * 0.04f
            GayaAnimation.SLIDE_RIGHT -> -(1f - lineEnter) * wf * 0.04f
            else -> 0f
        }
        val slideDy = when (ts.animation) {
            GayaAnimation.SLIDE_UP, GayaAnimation.TYPEWRITER_WORDS -> (1f - lineEnter) * hf * 0.022f
            GayaAnimation.SLIDE_DOWN -> -(1f - lineEnter) * hf * 0.022f
            GayaAnimation.FLOAT_WAVE -> sin(tSec * 1.4f * ts.animSpeed) * hf * 0.010f
            else -> 0f
        }

        val drawAlpha = (finalOpacity * (0.18f + 0.82f * lineEnter)).coerceIn(0f, 1f)
        val x = kf.posX * wf + slideDx
        val y = kf.posY * hf + slideDy
        val layoutAlign = if (ts.align == CardAlign.CENTER) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL

        canvas.save()
        if (kf.rotationDeg != 0f) canvas.rotate(kf.rotationDeg, x + blockW * 0.5f, y)

        // Optional editorial quote mark above lyrics (reference video look)
        if (layer.kind == GayaLayerKind.LYRICS && ts.showQuoteMark) {
            val qPaint = TextPaint(sharpFlags).apply {
                color = Gfx.withAlpha(ts.color, drawAlpha * 0.72f)
                typeface = styledFace
                textSize = textSizePx * 1.25f
                if (ts.glow > 0.02f) setShadowLayer(10f * ts.glow, 0f, 0f, Gfx.withAlpha(ts.glowColor, 0.8f * drawAlpha))
            }
            canvas.drawText("\"", x, y - textSizePx * 0.15f, qPaint)
        }

        val fillPaint = TextPaint(sharpFlags).apply {
            color = Gfx.withAlpha(ts.color, drawAlpha)
            typeface = styledFace
            textSize = textSizePx
            letterSpacing = ts.letterSpacing
            when {
                ts.glow > 0.05f -> setShadowLayer((6f + ts.glow * 18f), 0f, 1f, Gfx.withAlpha(ts.glowColor, (0.45f + ts.glow * 0.55f) * drawAlpha))
                ts.shadow > 0.05f -> setShadowLayer(ts.shadow * 12f, 0f, 2f + ts.shadow * 3f, Gfx.withAlpha(Color.BLACK, ts.shadow * 0.85f * drawAlpha))
            }
        }

        // Optional stroke pass
        if (ts.strokeWidth > 0.01f) {
            val stPaint = TextPaint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = ts.strokeWidth * textSizePx * 0.16f
                color = Gfx.withAlpha(ts.strokeColor, drawAlpha)
                clearShadowLayer()
            }
            val stLayout = buildStaticLayout(textToDraw, stPaint, blockW, layoutAlign, ts.lineSpacing)
            canvas.save()
            canvas.translate(x, y)
            stLayout.draw(canvas)
            canvas.restore()
        }

        val layout = buildStaticLayout(textToDraw, fillPaint, blockW, layoutAlign, ts.lineSpacing)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()

        // Verified badge next to artist name when enabled
        if (layer.kind == GayaLayerKind.ARTIST && config.showVerifiedBadge && textToDraw.isNotBlank()) {
            val lineW = layout.getLineWidth(0)
            val badgeR = textSizePx * 0.36f
            drawVerifiedBadge(canvas, x + lineW + badgeR * 1.6f, y + textSizePx * 0.55f, badgeR)
        }

        // Optional dimmed next lyric line
        if (nextLineText.isNotBlank()) {
            val nextPaint = TextPaint(sharpFlags).apply {
                color = Gfx.withAlpha(ts.color, drawAlpha * 0.42f)
                typeface = resolvedFace
                textSize = textSizePx * 0.62f
                letterSpacing = ts.letterSpacing
            }
            val nextLayout = buildStaticLayout(nextLineText, nextPaint, blockW, layoutAlign, ts.lineSpacing)
            canvas.save()
            canvas.translate(x, y + layout.height + hf * 0.022f)
            nextLayout.draw(canvas)
            canvas.restore()
        }

        canvas.restore()
    }

    // =========================================================================
    // D. 14 INDEPENDENT MANUAL CINEMATIC EFFECTS
    // =========================================================================
    private fun drawCinematicFxLayer(
        workBmp: Bitmap,
        workCanvas: Canvas,
        w: Int,
        h: Int,
        tSec: Float,
        fx: GayaCinematicFxConfig,
        envAlpha: Float,
        vfxRenderer: VisualEffectsRenderer,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val unit = min(wf, hf)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Gaussian Blur
        fx.get(CinematicFxType.GAUSSIAN_BLUR).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val blurred = runCatching { Gfx.blurred(workBmp, 2f + item.intensity * 18f, keepSize = false) }.getOrNull()
            if (blurred != null) {
                p.alpha = (item.intensity * envAlpha * 200f).roundToInt().coerceIn(0, 255)
                workCanvas.drawBitmap(blurred, null, RectF(0f, 0f, wf, hf), p)
                p.alpha = 255
            }
        }

        // 2. Motion Blur (subtle directional double-echo)
        fx.get(CinematicFxType.MOTION_BLUR).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val shift = unit * 0.016f * item.intensity
            p.alpha = (item.intensity * envAlpha * 75f).roundToInt().coerceIn(0, 120)
            workCanvas.drawBitmap(workBmp, shift, 0f, p)
            workCanvas.drawBitmap(workBmp, -shift, 0f, p)
            p.alpha = 255
        }

        // 3. Color Grading
        fx.get(CinematicFxType.COLOR_GRADING).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            p.color = Gfx.withAlpha(item.color, item.intensity * 0.32f * envAlpha)
            workCanvas.drawRect(0f, 0f, wf, hf, p)
        }

        // 4. Cinematic Lighting (moody key light + rim glow at user posX/posY)
        fx.get(CinematicFxType.CINEMATIC_LIGHTING).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val lx = item.posX * wf
            val ly = item.posY * hf
            val rad = unit * (0.35f + item.size * 0.75f)
            val pulse = 0.90f + 0.10f * sin(tSec * 1.3f)
            p.shader = RadialGradient(
                lx, ly, rad,
                intArrayOf(
                    Gfx.withAlpha(item.color, item.intensity * 0.62f * envAlpha * pulse),
                    Gfx.withAlpha(item.color, item.intensity * 0.22f * envAlpha * pulse),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP,
            )
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            workCanvas.drawCircle(lx, ly, rad, p)
            p.shader = null
            p.xfermode = null
        }

        // 5. Bloom & 6. Glow
        for (t in listOf(CinematicFxType.BLOOM, CinematicFxType.GLOW)) {
            fx.get(t).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
                val gx = item.posX * wf
                val gy = item.posY * hf
                val rad = unit * (0.45f + item.size * 0.85f)
                p.shader = RadialGradient(
                    gx, gy, rad,
                    intArrayOf(Gfx.withAlpha(item.color, item.intensity * 0.42f * envAlpha), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                workCanvas.drawCircle(gx, gy, rad, p)
                p.shader = null
                p.xfermode = null
            }
        }

        // 7. Lens Flare
        fx.get(CinematicFxType.LENS_FLARE).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val fxX = item.posX * wf
            val fxY = item.posY * hf
            val a = item.intensity * envAlpha
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            // Horizontal anamorphic streak
            p.shader = LinearGradient(fxX - wf * 0.45f, fxY, fxX + wf * 0.45f, fxY, intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(item.color, 0.55f * a), Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            val streakH = unit * (0.008f + item.size * 0.018f)
            workCanvas.drawRect(fxX - wf * 0.45f, fxY - streakH, fxX + wf * 0.45f, fxY + streakH, p)
            // Core flare & secondary ghost orbs along diagonal
            for (k in 0..3) {
                val ox = fxX + (wf * 0.5f - fxX) * (k * 0.45f)
                val oy = fxY + (hf * 0.5f - fxY) * (k * 0.45f)
                val r = unit * (0.14f - k * 0.022f) * (0.5f + item.size)
                p.shader = RadialGradient(ox, oy, r.coerceAtLeast(6f), intArrayOf(Gfx.withAlpha(item.color, (0.52f - k * 0.10f) * a), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                workCanvas.drawCircle(ox, oy, r, p)
            }
            p.shader = null
            p.xfermode = null
        }

        // 8. Light Rays
        fx.get(CinematicFxType.LIGHT_RAYS).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val ox = item.posX * wf
            val oy = item.posY * hf
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            for (i in 0 until 5) {
                val spread = (i - 2) * wf * (0.09f + item.size * 0.10f) + sin(tSec * 0.4f + i) * wf * 0.02f
                val rayPath = Path().apply {
                    moveTo(ox, oy)
                    lineTo(ox + spread - wf * 0.05f, hf * 1.05f)
                    lineTo(ox + spread + wf * 0.05f, hf * 1.05f)
                    close()
                }
                p.shader = LinearGradient(ox, oy, ox + spread, hf, Gfx.withAlpha(item.color, item.intensity * 0.24f * envAlpha), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                workCanvas.drawPath(rayPath, p)
            }
            p.shader = null
            p.xfermode = null
        }

        // 9. Bokeh
        fx.get(CinematicFxType.BOKEH).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val count = (12 + item.intensity * 18).roundToInt()
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            for (i in 0 until count) {
                val s = seeds[i % seeds.size]
                val bx = ((s[0] + sin(tSec * 0.18f + s[3] * 6f) * 0.03f) * wf)
                val by = ((s[1] + cos(tSec * 0.15f + s[2] * 6f) * 0.03f) * hf)
                val br = unit * (0.025f + s[2] * 0.065f) * (0.45f + item.size)
                val ba = item.intensity * (0.14f + s[3] * 0.24f) * envAlpha
                p.shader = RadialGradient(bx, by, br, intArrayOf(Gfx.withAlpha(item.color, ba), Gfx.withAlpha(item.color, ba * 0.4f), Color.TRANSPARENT), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
                workCanvas.drawCircle(bx, by, br, p)
            }
            p.shader = null
            p.xfermode = null
        }

        // 10. Fog
        fx.get(CinematicFxType.FOG).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val drift = sin(tSec * 0.35f) * wf * 0.08f
            p.shader = LinearGradient(0f, hf * 0.45f, 0f, hf, Color.TRANSPARENT, Gfx.withAlpha(item.color, item.intensity * 0.55f * envAlpha), Shader.TileMode.CLAMP)
            workCanvas.drawRect(0f, hf * 0.45f, wf, hf, p)
            p.shader = RadialGradient(wf * 0.5f + drift, hf * 0.85f, wf * 0.65f, intArrayOf(Gfx.withAlpha(item.color, item.intensity * 0.35f * envAlpha), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            workCanvas.drawRect(0f, hf * 0.35f, wf, hf, p)
            p.shader = null
        }

        // 11. Particles
        fx.get(CinematicFxType.PARTICLES).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val count = (18 + item.intensity * 42).roundToInt()
            for (i in 0 until count) {
                val s = seeds[i % seeds.size]
                val px = ((s[0] + sin(tSec * (0.5f + s[2]) + s[3] * 8f) * 0.04f + 1f) % 1f) * wf
                val py = ((s[1] - tSec * (0.03f + s[2] * 0.05f) + 10f) % 1f) * hf
                val pr = max(1.2f, unit * (0.002f + s[2] * 0.0045f) * (0.4f + item.size * 1.2f))
                val pa = item.intensity * (0.35f + 0.65f * (0.5f + 0.5f * sin(tSec * 2.4f + i))) * envAlpha
                p.color = Gfx.withAlpha(item.color, pa)
                workCanvas.drawCircle(px, py, pr, p)
            }
        }

        // 12. Rain Effect (delegates to our realistic optical refraction rain engine!)
        fx.get(CinematicFxType.RAIN).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val rainLayer = ActiveVfxLayer(
                effect = VfxEffect.HUJAN_DI_KACA,
                enabled = true,
                params = mapOf(
                    VfxParam.INTENSITY to item.intensity,
                    VfxParam.SPEED to 0.32f,
                    VfxParam.SIZE to item.size,
                    VfxParam.OPACITY to (0.78f * envAlpha).coerceIn(0f, 1f),
                    VfxParam.BLUR to 0.16f,
                    VfxParam.GLOW to 0.18f,
                ),
            )
            vfxRenderer.applyLayers(workCanvas, workBmp, w, h, tSec, listOf(rainLayer))
        }

        // 13. Film Grain
        fx.get(CinematicFxType.FILM_GRAIN).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            val count = (120 + item.intensity * 260).roundToInt()
            val frameSalt = (tSec * 24f).toInt()
            for (i in 0 until count) {
                val s = seeds[(i + frameSalt) % seeds.size]
                val gx = ((s[0] * 13.7f + i * 0.37f + frameSalt * 0.19f) % 1f) * wf
                val gy = ((s[1] * 17.3f + i * 0.53f + frameSalt * 0.29f) % 1f) * hf
                p.color = Gfx.withAlpha(if (i % 2 == 0) Color.WHITE else Color.BLACK, item.intensity * 0.24f * envAlpha)
                workCanvas.drawRect(gx, gy, gx + 2f, gy + 2f, p)
            }
        }

        // 14. Vignette
        fx.get(CinematicFxType.VIGNETTE).takeIf { it.enabled && it.intensity > 0.02f }?.let { item ->
            p.shader = RadialGradient(
                wf * 0.5f, hf * 0.5f, max(wf, hf) * (0.78f - item.size * 0.18f),
                intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(Color.BLACK, item.intensity * 0.85f * envAlpha)),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            workCanvas.drawRect(0f, 0f, wf, hf, p)
            p.shader = null
        }
    }

    // =========================================================================
    // HELPERS
    // =========================================================================
    private fun buildGradingFilter(brightness: Float, contrast: Float, saturation: Float, exposure: Float): ColorMatrixColorFilter? {
        if (kotlin.math.abs(brightness - 0.5f) < 0.02f &&
            kotlin.math.abs(contrast - 0.5f) < 0.02f &&
            kotlin.math.abs(saturation - 0.5f) < 0.02f &&
            kotlin.math.abs(exposure - 0.5f) < 0.02f
        ) return null
        val cm = ColorMatrix()
        val sat = (saturation * 2f).coerceIn(0f, 2f)
        cm.setSaturation(sat)
        val expGain = (0.45f + exposure * 1.10f)
        val c = (0.4f + contrast * 1.2f) * expGain
        val b = (brightness - 0.5f) * 140f + (1f - c) * 128f
        val bc = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, b,
                0f, c, 0f, 0f, b,
                0f, 0f, c, 0f, b,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        cm.postConcat(bc)
        return ColorMatrixColorFilter(cm)
    }

    private fun toPorterDuff(mode: GayaBlendMode): PorterDuffXfermode? = when (mode) {
        GayaBlendMode.NORMAL -> null
        GayaBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        GayaBlendMode.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
        GayaBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        GayaBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        GayaBlendMode.LIGHTEN -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
        GayaBlendMode.DARKEN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
    }

    private fun evalAnimOffset(tSec: Float, layer: GayaLayer, wf: Float, hf: Float): Triple<Float, Float, Float> {
        val d = layer.animDurationSec.coerceAtLeast(0.1f)
        val uIn = ((tSec - layer.startSec) / d).coerceIn(0f, 1f)
        val easeIn = uIn * uIn * (3f - 2f * uIn)
        var dx = 0f; var dy = 0f; var sc = 1f
        when (layer.animIn) {
            GayaAnimation.SLIDE_UP -> dy += (1f - easeIn) * hf * 0.08f
            GayaAnimation.SLIDE_DOWN -> dy -= (1f - easeIn) * hf * 0.08f
            GayaAnimation.SLIDE_LEFT -> dx += (1f - easeIn) * wf * 0.08f
            GayaAnimation.SLIDE_RIGHT -> dx -= (1f - easeIn) * wf * 0.08f
            GayaAnimation.ZOOM_IN -> sc *= (0.78f + 0.22f * easeIn)
            GayaAnimation.ZOOM_OUT -> sc *= (1.22f - 0.22f * easeIn)
            GayaAnimation.FLOAT_WAVE -> dy += sin(tSec * 1.4f) * hf * 0.015f
            else -> Unit
        }
        return Triple(dx, dy, sc)
    }

    private fun findActiveLineIndex(lines: List<SyncedLyricLine>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var best = 0
        for (i in lines.indices) {
            if (lines[i].startMs <= posMs) best = i else break
        }
        return best
    }

    @Suppress("DEPRECATION")
    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment, lineMul: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(align)
            .setLineSpacing(0f, lineMul.coerceIn(0.85f, 2.0f))
            .setIncludePad(false)
            .build()
}
