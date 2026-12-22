package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import com.valora.music.R
import com.valora.music.feature.share.Gfx
import com.valora.music.feature.share.video.VideoMaker
import java.util.concurrent.ConcurrentHashMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pixel-accurate Canvas renderers shared by live previews and high-resolution PNG / MP4 exports.
 */
object ShareRenderers {

    /** Renders a complete Lyric Card into [canvas] of size [w] x [h]. */
    fun drawLyricCard(
        canvas: Canvas,
        w: Int,
        h: Int,
        context: Context,
        title: String,
        artist: String,
        lines: List<String>,
        coverBmp: Bitmap?,
        blurredCover: Bitmap?,
        photoBmp: Bitmap?,
        config: LyricCardConfig,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val rect = RectF(0f, 0f, wf, hf)

        // 1. Background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        when (config.bgMode) {
            CardBgMode.COVER -> {
                val base = Gfx.vibrant(coverBmp) ?: coverBmp?.let { Gfx.mean(it) } ?: SharePreset.OBSIDIAN.topColor
                val hsl = Gfx.toHsl(base)
                val top = Gfx.hsl(hsl[0], (hsl[1] * 0.72f).coerceIn(0.18f, 0.65f), 0.34f)
                val bot = Gfx.hsl(hsl[0], (hsl[1] * 0.60f).coerceIn(0.15f, 0.55f), 0.16f)
                bgPaint.shader = LinearGradient(0f, 0f, 0f, hf, top, bot, Shader.TileMode.CLAMP)
                canvas.drawRect(rect, bgPaint)
            }

            CardBgMode.PRESET -> {
                bgPaint.shader = LinearGradient(
                    0f,
                    0f,
                    wf * 0.35f,
                    hf,
                    config.preset.topColor,
                    config.preset.bottomColor,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, bgPaint)
            }

            CardBgMode.COVER_BLUR -> {
                val src = blurredCover ?: coverBmp
                if (src != null) {
                    Gfx.drawCrop(canvas, src, rect, bgPaint)
                } else {
                    bgPaint.color = SharePreset.OBSIDIAN.bottomColor
                    canvas.drawRect(rect, bgPaint)
                }
                val scrim = Paint().apply { color = Gfx.withAlpha(Color.BLACK, config.bgDarken.coerceIn(0f, 0.9f)) }
                canvas.drawRect(rect, scrim)
            }

            CardBgMode.PHOTO -> {
                val src = photoBmp ?: coverBmp
                if (src != null) {
                    Gfx.drawCrop(canvas, src, rect, bgPaint)
                } else {
                    bgPaint.color = SharePreset.OBSIDIAN.bottomColor
                    canvas.drawRect(rect, bgPaint)
                }
                val scrim = Paint().apply { color = Gfx.withAlpha(Color.BLACK, config.bgDarken.coerceIn(0f, 0.9f)) }
                canvas.drawRect(rect, scrim)
            }
        }

        // Subtle vignette for text legibility
        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                hf,
                intArrayOf(0x22000000, 0x08000000, 0x38000000),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, vig)

        val padX = wf * 0.085f
        val padTop = hf * (if (config.aspect == CardAspect.STORY_9_16) 0.075f else 0.085f)
        val padBot = hf * 0.065f
        val uiFontBold = Gfx.jakarta(context, 700)
        val uiFontMed = Gfx.jakarta(context, 500)

        // 2. Optional Header (album cover + title + artist)
        var bodyTop = padTop
        if (config.showHeader) {
            val thumbSize = wf * 0.135f
            val thumbRect = RectF(padX, padTop, padX + thumbSize, padTop + thumbSize)
            if (coverBmp != null) {
                val clipPath = Path().apply { addRoundRect(thumbRect, thumbSize * 0.18f, thumbSize * 0.18f, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(clipPath)
                Gfx.drawCrop(canvas, coverBmp, thumbRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
            } else {
                val ph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
                canvas.drawRoundRect(thumbRect, thumbSize * 0.18f, thumbSize * 0.18f, ph)
            }

            val tx = padX + thumbSize + wf * 0.035f
            val maxHeaderW = (wf - tx - padX).toInt().coerceAtLeast(64)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = uiFontBold
                textSize = wf * 0.042f
                setShadowLayer(4f, 0f, 2f, 0x44000000)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCFFFFFF.toInt()
                typeface = uiFontMed
                textSize = wf * 0.032f
            }
            val titleText = ellipsize(title.ifBlank { "VALORA" }, titlePaint, maxHeaderW.toFloat())
            val artistText = ellipsize(artist, artistPaint, maxHeaderW.toFloat())
            val midY = thumbRect.centerY()
            canvas.drawText(titleText, tx, midY - wf * 0.008f, titlePaint)
            if (artistText.isNotBlank()) {
                canvas.drawText(artistText, tx, midY + wf * 0.038f, artistPaint)
            }
            bodyTop = thumbRect.bottom + hf * 0.055f
        }

        // 3. Lyric lines
        val bodyBottom = hf - padBot - wf * 0.06f
        val availH = (bodyBottom - bodyTop).coerceAtLeast(100f)
        val availW = (wf - padX * 2f).toInt().coerceAtLeast(100)

        val chosenLines =
            if (lines.isEmpty()) {
                listOf(title.ifBlank { "VALORA" })
            } else {
                val start = config.startLine.coerceIn(0, (lines.size - 1).coerceAtLeast(0))
                val count = config.lineCount.coerceIn(1, 6)
                lines.drop(start).take(count).ifEmpty { listOf(lines.first()) }
            }
        val lyricText = chosenLines.joinToString("\n")

        val baseSize = wf * (when {
            chosenLines.size <= 2 -> 0.080f
            chosenLines.size <= 4 -> 0.066f
            else -> 0.054f
        }) * config.textScale.coerceIn(0.65f, 1.45f)

        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = config.font.typeface(context)
            textSize = baseSize
            setShadowLayer(8f, 0f, 3f, 0x55000000)
        }
        val align = if (config.align == CardAlign.CENTER) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL

        // Shrink smoothly if text overflows vertical space
        var layout = buildStaticLayout(lyricText, lyricPaint, availW, align)
        var tries = 0
        while (layout.height > availH && tries < 10) {
            lyricPaint.textSize *= 0.88f
            layout = buildStaticLayout(lyricText, lyricPaint, availW, align)
            tries++
        }

        val drawY = bodyTop + (availH - layout.height) * 0.45f
        canvas.save()
        canvas.translate(padX, drawY)
        layout.draw(canvas)
        canvas.restore()

        // 4. Footer: VALORA (left) + optional @username (right)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            typeface = uiFontBold
            textSize = wf * 0.030f
            letterSpacing = 0.06f
        }
        val footerY = hf - padBot * 0.72f
        canvas.drawText("VALORA", padX, footerY, footerPaint)

        val handle = config.username.trim().removePrefix("@")
        if (handle.isNotEmpty()) {
            val uPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = uiFontMed
                textSize = wf * 0.029f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("@$handle", wf - padX, footerY, uPaint)
        }
    }

    private val flowerBitmapCache = ConcurrentHashMap<Int, Bitmap>()
    /** Loads and caches one of the 10 photorealistic isolated flower WebP drawables. */
    fun loadFlowerBitmap(context: Context, style: FlowerStyle): Bitmap? {
        flowerBitmapCache[style.drawableRes]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, style.drawableRes, opts)
        }.getOrNull() ?: return null
        flowerBitmapCache[style.drawableRes] = bmp
        return bmp
    }

    /** Renders a photorealistic glowing flower with soft ambient halo. */
    fun drawFlower(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        style: FlowerStyle,
        angleDeg: Float,
        tSec: Float = 0f,
    ) {
        canvas.save()
        canvas.translate(cx, cy)

        // Breathing warm/luminous ambient halo behind the flower (matching reference glow)
        val pulse = 0.94f + 0.08f * sin(tSec * 1.7f)
        val haloR = radius * 1.48f * pulse
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f,
                0f,
                haloR,
                intArrayOf(
                    Gfx.withAlpha(style.glowColor, 0.34f),
                    Gfx.withAlpha(style.glowColor, 0.14f),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0.18f, 0.56f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(0f, 0f, haloR, glow)

        canvas.rotate(angleDeg)
        val bmp = loadFlowerBitmap(context, style)
        if (bmp != null) {
            val drawR = radius * 1.24f
            val dst = RectF(-drawR, -drawR, drawR, drawR)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, null, dst, bmpPaint)
        }
        canvas.restore()
    }

    /** Draws a crisp blue verified checkmark badge next to an artist name. */
    fun drawVerifiedBadge(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x381DA1F2
        }
        canvas.drawCircle(cx, cy, radius * 1.22f, auraPaint)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1DA1F2.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, circlePaint)

        val checkPath = Path().apply {
            moveTo(cx - radius * 0.42f, cy + radius * 0.02f)
            lineTo(cx - radius * 0.11f, cy + radius * 0.34f)
            lineTo(cx + radius * 0.44f, cy - radius * 0.30f)
        }
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = max(1.6f, radius * 0.24f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(checkPath, checkPaint)
    }

    /**
     * FramePainter used by both live Compose preview AND Media3 Transformer Full HD MP4 export.
     */
    class MusicVideoPainter(
        private val context: Context,
        private val title: String,
        private val artist: String,
        private val songDurationMs: Long,
        private val syncedLines: List<SyncedLyricLine>,
        initialCoverBmp: Bitmap?,
        initialPhotoBmp: Bitmap?,
        initialConfig: MusicVideoConfig,
        private val exactExport: Boolean = false,
    ) : VideoMaker.FramePainter {

        private val renderLock = Any()

        @Volatile
        private var released: Boolean = false

        @Volatile
        private var coverBmp: Bitmap? = initialCoverBmp

        @Volatile
        private var photoBmp: Bitmap? = initialPhotoBmp

        @Volatile
        private var config: MusicVideoConfig = initialConfig

        private val uiBold: Typeface = Gfx.jakarta(context, 700)
        private val uiMed: Typeface = Gfx.jakarta(context, 500)
        private val statusTimeStr: String = runCatching { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }.getOrDefault("17:34")

        @Volatile
        private var lyricFace: Typeface = initialConfig.font.typeface(context)

        @Volatile
        private var blurredBg: Bitmap? = buildBlurredBg(initialConfig)

        @Volatile
        private var coverAccent: Int = computeAccent(initialCoverBmp)

        private fun computeAccent(bmp: Bitmap?): Int =
            if (bmp != null && !bmp.isRecycled) {
                Gfx.vibrant(bmp) ?: Gfx.mean(bmp)
            } else {
                0xFF3A4F7A.toInt()
            }

        private fun buildBlurredBg(cfg: MusicVideoConfig): Bitmap? {
            val cSnap = coverBmp?.takeIf { !it.isRecycled }
            val pSnap = photoBmp?.takeIf { !it.isRecycled }
            val src = when (cfg.appleBgMode) {
                AppleBgMode.PHOTO -> pSnap ?: cSnap
                AppleBgMode.COVER_BLUR -> cSnap
                AppleBgMode.PRESET -> null
            }
            return if (src != null && !src.isRecycled) {
                val r = (cfg.appleBgBlur * 38f).coerceAtLeast(1f)
                if (r > 2f) Gfx.blurred(src, r, keepSize = false) else src
            } else {
                null
            }
        }

        /** Updates cover/photo bitmaps in-place under renderLock so the painter is never torn down mid-frame. */
        fun updateBitmaps(newCover: Bitmap?, newPhoto: Bitmap?) {
            synchronized(renderLock) {
                if (released) return
                val coverChanged = coverBmp !== newCover
                val photoChanged = photoBmp !== newPhoto
                if (!coverChanged && !photoChanged) return
                coverBmp = newCover
                photoBmp = newPhoto
                if (coverChanged) {
                    coverAccent = computeAccent(newCover)
                }
                if (config.appleBgMode != AppleBgMode.PRESET) {
                    blurredBg = buildBlurredBg(config)
                }
            }
        }

        /** Updates visual config in-place under renderLock without reallocating pixel buffers or tearing down the painter. */
        fun updateConfig(newConfig: MusicVideoConfig) {
            synchronized(renderLock) {
                if (released) return
                val prev = config
                config = newConfig
                if (prev.font != newConfig.font) {
                    lyricFace = newConfig.font.typeface(context)
                }
                if (prev.appleBgMode != newConfig.appleBgMode ||
                    prev.videoTemplate != newConfig.videoTemplate ||
                    kotlin.math.abs(prev.appleBgBlur - newConfig.appleBgBlur) > 0.02f
                ) {
                    blurredBg = buildBlurredBg(newConfig)
                }
            }
        }

        // Deterministic starfield for Bunga
        private val stars = Array(70) { idx ->
            val seed1 = sin(idx * 12.9898 + 78.233) * 43758.5453
            val seed2 = sin(idx * 39.3468 + 11.135) * 24634.6345
            val seed3 = sin(idx * 93.9898 + 67.345) * 19534.2341
            floatArrayOf(
                (seed1 - kotlin.math.floor(seed1)).toFloat(),
                (seed2 - kotlin.math.floor(seed2)).toFloat(),
                (seed3 - kotlin.math.floor(seed3)).toFloat(),
            )
        }

        private var fxBuffer: Bitmap? = null
        private var fxCanvas: Canvas? = null
        private val vfxRenderer = VisualEffectsRenderer()
        private val studioMediaCache = StudioMediaCache(context)

        // Lightweight bounded StaticLayout cache (eliminates per-frame text layout allocation jank)
        private val lyricLayoutCache = object : LinkedHashMap<String, StaticLayout>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StaticLayout>?): Boolean = size > 24
        }

        private fun smootherstep01(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return x * x * x * (x * (x * 6f - 15f) + 10f)
        }

        private fun cachedLyricLayout(
            text: String,
            paint: TextPaint,
            width: Int,
            align: Layout.Alignment,
        ): StaticLayout {
            val w = width.coerceAtLeast(1)
            val key = "${paint.textSize.toInt()}|$w|${paint.typeface.hashCode()}|$align|$text"
            return lyricLayoutCache.getOrPut(key) {
                buildStaticLayout(text, TextPaint(paint), w, align)
            }
        }

        private fun ensureFxBuffer(w: Int, h: Int): Pair<Bitmap, Canvas> {
            val cur = fxBuffer
            if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h && fxCanvas != null) {
                cur.eraseColor(Color.TRANSPARENT)
                return cur to fxCanvas!!
            }
            val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(created)
            fxBuffer = created
            fxCanvas = c
            return created to c
        }

        private fun drawBaseScene(canvas: Canvas, w: Int, h: Int, tMs: Float, includeText: Boolean) {
            when (config.visualStyle) {
                VideoVisualStyle.FLOWER_PNG -> drawFlowerFrame(canvas, w, h, tMs, includeText)
                VideoVisualStyle.VINYL_DISC -> drawVinylFrame(canvas, w, h, tMs, includeText)
                VideoVisualStyle.APPLE_PLAYING -> drawApplePlayingFrame(canvas, w, h, tMs, includeText)
                VideoVisualStyle.ANIME -> {
                    AnimeCinematicRenderer.drawScene(
                        context = context,
                        canvas = canvas,
                        w = w,
                        h = h,
                        tSec = tMs / 1000f,
                        config = config,
                        coverBitmap = coverBmp,
                        mediaCache = studioMediaCache,
                        exactExport = exactExport,
                    )
                    if (includeText) {
                        drawForegroundTypography(canvas, w, h, tMs)
                    }
                }
            }
        }

        private fun drawForegroundTypography(canvas: Canvas, w: Int, h: Int, tMs: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f
            when (config.visualStyle) {
                VideoVisualStyle.FLOWER_PNG, VideoVisualStyle.VINYL_DISC -> {
                    val textRight = config.textSide == VideoTextSide.RIGHT
                    drawSideLyricsBlock(canvas, wf, hf, tMs, tSec, textRight)
                    drawWatermarkFooter(canvas, wf, hf, leftX = wf * 0.50f, centeredBrand = false)
                }
                VideoVisualStyle.APPLE_PLAYING -> {
                    drawAppleForegroundText(canvas, w, h, tMs)
                }
                VideoVisualStyle.ANIME -> {
                    VideoTemplateRenderer.drawAnimeCinematicTypography(
                        canvas = canvas,
                        wf = wf,
                        hf = hf,
                        tMs = tMs,
                        config = config,
                        title = title,
                        artist = artist,
                        syncedLines = syncedLines,
                        uiBold = uiBold,
                        uiMed = uiMed,
                        lyricFace = lyricFace,
                        drawVerifiedBadge = { c, bx, by, br -> drawVerifiedBadge(c, bx, by, br) },
                    )
                }
            }
        }

        override fun draw(canvas: Canvas, tMs: Float) {
            synchronized(renderLock) {
                if (released) return
                val w = canvas.width
                val h = canvas.height
                if (w <= 0 || h <= 0) return

                val tSec = tMs / 1000f
                val hasActiveVfx = config.vfxLayers.any {
                    it.enabled && it.get(VfxParam.OPACITY) > 0.01f && it.get(VfxParam.INTENSITY) > 0.01f
                }

                if (!hasActiveVfx) {
                    drawBaseScene(canvas, w, h, tMs, includeText = true)
                } else {
                    // Pass 1: Render scene backdrop, artwork & card, then apply stacked VALORA VFX Studio layers
                    val (buf, bufCanvas) = ensureFxBuffer(w, h)
                    if (released || buf.isRecycled) return
                    drawBaseScene(bufCanvas, w, h, tMs, includeText = false)
                    vfxRenderer.applyLayers(canvas, buf, w, h, tSec, config.vfxLayers)
                    // Pass 2: Render razor-sharp foreground title, artist & lyrics above visual effects
                    drawForegroundTypography(canvas, w, h, tMs)
                }
            }
        }

        private fun drawFlowerFrame(canvas: Canvas, w: Int, h: Int, tMs: Float, includeText: Boolean = true) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f

            val textRight = config.textSide == VideoTextSide.RIGHT
            val visualCx = if (textRight) wf * 0.27f else wf * 0.73f
            val visualCy = hf * 0.50f

            // Cinematic deep studio black gradient with soft flower-tinted atmosphere
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, wf, hf, 0xFF040508.toInt(), 0xFF0A0C12.toInt(), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)

            val ambientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    visualCx,
                    visualCy,
                    hf * 0.85f,
                    intArrayOf(Gfx.withAlpha(config.flower.glowColor, 0.16f), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, wf, hf, ambientPaint)

            // Subtle twinkling bokeh/stars
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (s in stars) {
                val alpha = (0.12f + 0.36f * (0.5f + 0.5f * sin(tSec * (1.2f + s[2] * 2.0f) + s[0] * 12f)))
                starPaint.color = Gfx.withAlpha(Color.WHITE, alpha)
                val r = max(1f, hf * (0.0012f + s[2] * 0.0018f))
                canvas.drawCircle(s[0] * wf, s[1] * hf, r, starPaint)
            }

            val waveDx = waveOffsetX(tSec, wf * 0.014f)
            val waveDy = waveOffsetY(tSec, hf * 0.018f)

            val angle = if (config.rotateFlower) (tSec * 10f) % 360f else 0f
            drawFlower(context, canvas, visualCx + waveDx, visualCy + waveDy, hf * 0.35f, config.flower, angle, tSec)

            if (includeText) {
                drawSideLyricsBlock(
                    canvas = canvas,
                    wf = wf,
                    hf = hf,
                    tMs = tMs,
                    tSec = tSec,
                    textRight = textRight,
                )
                drawWatermarkFooter(canvas, wf, hf, leftX = wf * 0.50f, centeredBrand = false)
            }
        }

        private fun drawVinylFrame(canvas: Canvas, w: Int, h: Int, tMs: Float, includeText: Boolean = true) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f
            val vStyle = config.vinylStyle

            // Minimalist dark studio backdrop tinted subtly to match the chosen Kaset style
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, wf, hf, vStyle.bgTopColor, vStyle.bgBottomColor, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)

            val textRight = config.textSide == VideoTextSide.RIGHT
            val discCx = (if (textRight) wf * 0.27f else wf * 0.73f) + waveOffsetX(tSec, wf * 0.012f)
            val discCy = hf * 0.50f + waveOffsetY(tSec, hf * 0.015f)
            val discR = hf * 0.34f

            drawVinylDisc(
                canvas = canvas,
                cx = discCx,
                cy = discCy,
                discR = discR,
                vinylStyle = vStyle,
                coverBmp = coverBmp,
                coverAccent = coverAccent,
                rotationDeg = (tSec * 28f) % 360f,
            )

            if (includeText) {
                drawSideLyricsBlock(
                    canvas = canvas,
                    wf = wf,
                    hf = hf,
                    tMs = tMs,
                    tSec = tSec,
                    textRight = textRight,
                )
                drawWatermarkFooter(canvas, wf, hf, leftX = wf * 0.50f, centeredBrand = false)
            }
        }

        private fun drawSideLyricsBlock(
            canvas: Canvas,
            wf: Float,
            hf: Float,
            tMs: Float,
            tSec: Float,
            textRight: Boolean,
        ) {
            val blockX = if (textRight) wf * 0.50f else wf * 0.07f
            val blockW = (wf * 0.43f).toInt().coerceAtLeast(120)
            val waveY = waveOffsetY(tSec + 0.35f, hf * 0.014f)

            // Crisp high-contrast song title & artist (SUBPIXEL + LINEAR flags prevent any blur)
            val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
            val titlePaint = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = hf * 0.046f
                setShadowLayer(5f, 0f, 2f, 0x99000000.toInt())
            }
            val artistPaint = TextPaint(sharpFlags).apply {
                color = 0xE6FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.032f
                setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
            }
            val titleY = hf * 0.34f + waveY
            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, blockW.toFloat()), blockX, titleY, titlePaint)
            val artistY = titleY + hf * 0.046f
            val handleText = config.username.trim().removePrefix("@")
            val badgeR = artistPaint.textSize * 0.40f
            val badgeGap = artistPaint.textSize * 0.32f
            val handleW = if (handleText.isNotBlank()) artistPaint.measureText(handleText) + badgeGap else 0f
            val badgeReserve = if (config.showVerifiedBadge) badgeR * 2f + badgeGap * 1.4f else 0f
            val maxArtistW = (blockW.toFloat() - badgeReserve - handleW).coerceAtLeast(hf * 0.14f)
            val drawnArtist = ellipsize(artist, artistPaint, maxArtistW)
            canvas.drawText(drawnArtist, blockX, artistY, artistPaint)
            var cursorX = blockX + artistPaint.measureText(drawnArtist)
            if (config.showVerifiedBadge && drawnArtist.isNotBlank()) {
                val badgeCx = cursorX + badgeGap + badgeR
                val badgeCy = artistY - artistPaint.textSize * 0.33f
                drawVerifiedBadge(canvas, badgeCx, badgeCy, badgeR)
                cursorX = badgeCx + badgeR
            }
            if (handleText.isNotBlank()) {
                val handlePaint = TextPaint(artistPaint).apply {
                    color = 0xD8FFFFFF.toInt()
                }
                val remW = (blockX + blockW - (cursorX + badgeGap)).coerceAtLeast(0f)
                if (remW > artistPaint.textSize * 1.5f) {
                    canvas.drawText(ellipsize(handleText, handlePaint, remW), cursorX + badgeGap, artistY, handlePaint)
                }
            }

            // Studio-Grade 2-Phase Soft Cinematic Crossfade (zero text collision, smooth settle)
            val songPosMs = (if (config.fullSong) 0L else config.startMs) + tMs.toLong()
            val activeIdx = findActiveLineIndex(songPosMs)
            val activeLine = syncedLines.getOrNull(activeIdx)
            val prevText = syncedLines.getOrNull(activeIdx - 1)?.text?.trim().orEmpty()
            val activeText = activeLine?.text?.trim().orEmpty()
            val nextText = syncedLines.getOrNull(activeIdx + 1)?.text?.trim().orEmpty()

            if (activeText.isNotBlank() && activeLine != null) {
                val crossfadeMs = 520f
                val elapsedMs = (songPosMs - activeLine.startMs).coerceAtLeast(0L).toFloat()
                val lineDurMs = (activeLine.endMs - activeLine.startMs).coerceIn(1_000L, 8_000L).toFloat()
                val u = (elapsedMs / crossfadeMs).coerceIn(0f, 1f)
                val baseY = titleY + hf * 0.11f
                val driftPx = hf * 0.020f

                val lyricSize = when {
                    activeText.length <= 24 -> hf * 0.062f
                    activeText.length <= 46 -> hf * 0.056f
                    else -> hf * 0.048f
                }
                val lyricTemplate = TextPaint(sharpFlags).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = lyricSize
                    letterSpacing = 0.01f
                }

                // 1. Outgoing previous line dissolves cleanly before new line peaks
                if (activeIdx > 0 && u < 0.48f && prevText.isNotBlank()) {
                    val outEase = smootherstep01(u / 0.48f)
                    val outAlpha = (1f - outEase).coerceIn(0f, 1f)
                    if (outAlpha > 0.01f) {
                        val prevSize = when {
                            prevText.length <= 24 -> hf * 0.062f
                            prevText.length <= 46 -> hf * 0.056f
                            else -> hf * 0.048f
                        }
                        val prevTemplate = TextPaint(sharpFlags).apply {
                            color = Color.WHITE
                            typeface = lyricFace
                            textSize = prevSize
                            letterSpacing = 0.01f
                        }
                        val prevLayout = cachedLyricLayout(prevText, prevTemplate, blockW, Layout.Alignment.ALIGN_NORMAL)
                        prevLayout.paint.color = Gfx.withAlpha(Color.WHITE, outAlpha)
                        prevLayout.paint.setShadowLayer(6f, 0f, 2.5f, Gfx.withAlpha(Color.BLACK, 0.68f * outAlpha))
                        canvas.save()
                        canvas.translate(blockX, baseY - driftPx * outEase)
                        prevLayout.draw(canvas)
                        canvas.restore()
                    }
                }

                // 2. Active line fades in smoothly with subtle scale settle
                val inT = if (activeIdx == 0 && elapsedMs < 50f) 1f else ((u - 0.20f) / 0.80f).coerceIn(0f, 1f)
                val inEase = smootherstep01(inT)
                val activeLayout = cachedLyricLayout(activeText, lyricTemplate, blockW, Layout.Alignment.ALIGN_NORMAL)
                if (inEase > 0.01f) {
                    val holdFrac = (elapsedMs / lineDurMs).coerceIn(0f, 1f)
                    val scale = (0.980f + 0.020f * inEase) + 0.008f * holdFrac
                    activeLayout.paint.color = Gfx.withAlpha(Color.WHITE, inEase)
                    activeLayout.paint.setShadowLayer(7f, 0f, 2.5f, Gfx.withAlpha(Color.BLACK, 0.72f * inEase))
                    canvas.save()
                    canvas.translate(blockX, baseY + driftPx * (1f - inEase))
                    canvas.scale(scale, scale, 0f, activeLayout.height * 0.5f)
                    activeLayout.draw(canvas)
                    canvas.restore()
                }

                // 3. Subtle upcoming next line softly fades in after active line settles
                if (nextText.isNotBlank()) {
                    val nextTemplate = TextPaint(sharpFlags).apply {
                        color = 0x5EFFFFFF
                        typeface = lyricFace
                        textSize = hf * 0.035f
                    }
                    val nextAlpha = (0.14f + 0.26f * inEase).coerceIn(0f, 0.40f)
                    val nextLayout = cachedLyricLayout(nextText, nextTemplate, blockW, Layout.Alignment.ALIGN_NORMAL)
                    nextLayout.paint.color = Gfx.withAlpha(Color.WHITE, nextAlpha)
                    nextLayout.paint.clearShadowLayer()
                    canvas.save()
                    canvas.translate(blockX, baseY + activeLayout.height + hf * 0.030f + driftPx * 0.35f * (1f - inEase))
                    nextLayout.draw(canvas)
                    canvas.restore()
                }
            }
        }

        private fun drawApplePlayingFrame(canvas: Canvas, w: Int, h: Int, tMs: Float, includeText: Boolean = true) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f
            val rect = RectF(0f, 0f, wf, hf)

            // 1. Deep studio backdrop + subtle overhead spotlight & ground reflection (matching reference)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val bgSnap = blurredBg
            if (config.appleBgMode == AppleBgMode.PRESET || bgSnap == null || bgSnap.isRecycled) {
                canvas.drawColor(0xFF07080B.toInt())
                // Subtle tinted preset atmosphere blended softly into deep obsidian studio dark
                val presetTint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f,
                        0f,
                        0f,
                        hf,
                        Gfx.withAlpha(config.applePreset.topColor, 0.24f),
                        Gfx.withAlpha(config.applePreset.bottomColor, 0.20f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(rect, presetTint)
            } else {
                Gfx.drawCrop(canvas, bgSnap, rect, bgPaint)
            }

            // Darken overlay
            val darkPaint = Paint().apply { color = Gfx.withAlpha(Color.BLACK, (0.28f + config.appleBgDarken * 0.62f).coerceIn(0f, 0.90f)) }
            canvas.drawRect(rect, darkPaint)

            // Soft overhead studio spotlight beam from top-center
            val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    wf * 0.5f,
                    hf * 0.02f,
                    hf * 0.52f,
                    intArrayOf(0x36D8E4F8, 0x12A0B0C8, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(rect, spotPaint)

            // Subtle smooth breathing drift
            val driftY = sin(tSec * 0.7f) * hf * 0.0028f
            val showLyrics = config.showAppleLyrics && syncedLines.isNotEmpty()

            // 2. Main vertical dark frosted-glass panel (exact proportions & thin gray border from reference)
            val cardW = wf * 0.80f
            val cardH = if (showLyrics) hf * 0.785f else hf * 0.705f
            val cardL = (wf - cardW) * 0.5f
            val cardT = (hf - cardH) * 0.50f + driftY
            val cardRect = RectF(cardL, cardT, cardL + cardW, cardT + cardH)
            val cardCorner = wf * 0.054f

            // Soft warm ambient reflection glow on dark tabletop beneath the card
            val floorGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    wf * 0.5f,
                    cardRect.bottom + hf * 0.03f,
                    cardW * 0.72f,
                    intArrayOf(0x28906E4E, 0x0E503B28, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawOval(
                RectF(cardL - cardW * 0.12f, cardRect.bottom - hf * 0.04f, cardRect.right + cardW * 0.12f, cardRect.bottom + hf * 0.12f),
                floorGlow,
            )

            // Crisp soft drop shadow beneath card
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x66000000
                setShadowLayer(wf * 0.040f, 0f, wf * 0.020f, 0x88000000)
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, shadowPaint)

            // Dark translucent glass fill with subtle frosted gradient
            val glassTopA = (0.68f + config.appleCardBlur * 0.20f).coerceIn(0.58f, 0.88f)
            val glassBotA = (0.76f + config.appleCardBlur * 0.16f).coerceIn(0.66f, 0.92f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardL,
                    cardT,
                    cardL,
                    cardT + cardH,
                    intArrayOf(
                        Gfx.withAlpha(0xFF23252B.toInt(), glassTopA),
                        Gfx.withAlpha(0xFF19191D.toInt(), glassBotA),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardFill)

            // Thin translucent gray-white glass border (exact reference look)
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.4f, wf * 0.0022f)
                color = 0x52FFFFFF
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardStroke)

            val padX = cardW * 0.090f
            val contentL = cardL + padX
            val contentW = cardW - padX * 2f
            val contentR = contentL + contentW

            // 3. Top status bar inside the glass panel: Time (left) + Signal, Wi-Fi, Battery (right)
            val statusY = cardT + cardH * 0.062f
            val timeStatusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE8FFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.031f
            }
            canvas.drawText(statusTimeStr, contentL, statusY, timeStatusPaint)
            drawStatusIcons(canvas, rightX = contentR, centerY = statusY - wf * 0.011f, unit = wf * 0.025f)

            // 4. Large rounded square album artwork
            val artSize = contentW
            val artT = statusY + cardH * 0.026f
            val artRect = RectF(contentL, artT, contentL + artSize, artT + artSize)
            val artCorner = artSize * 0.046f
            val artClip = Path().apply { addRoundRect(artRect, artCorner, artCorner, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(artClip)
            val coverSnap = coverBmp
            if (coverSnap != null && !coverSnap.isRecycled) {
                Gfx.drawCrop(canvas, coverSnap, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } else {
                canvas.drawRect(artRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coverAccent })
            }
            canvas.restore()

            // Current song timestamp
            val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtMost(songDurationMs.coerceAtLeast(1000L))
            val titleY = artRect.bottom + cardH * (if (showLyrics) 0.056f else 0.068f)
            val artistY = titleY + wf * 0.046f
            var nextTop = artistY + cardH * 0.036f
            if (showLyrics) {
                val divY = artistY + cardH * 0.016f
                val lyricTop = divY + cardH * 0.014f
                val lyricBoxH = cardH * 0.104f
                nextTop = lyricTop + lyricBoxH + cardH * 0.014f
            }

            if (includeText) {
                drawAppleTitleArtistAndSmoothLyrics(
                    canvas = canvas,
                    wf = wf,
                    cardH = cardH,
                    contentL = contentL,
                    contentR = contentR,
                    contentW = contentW,
                    titleY = titleY,
                    artistY = artistY,
                    showLyrics = showLyrics,
                    songPosMs = songPosMs,
                )
            }

            // 6. Progress bar & elapsed / remaining timestamps
            val frac = (songPosMs.toFloat() / songDurationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
            val barY = nextTop
            val barH = max(4.5f, wf * 0.0092f)
            val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38FFFFFF }
            val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA8FFFFFF.toInt() }
            canvas.drawRoundRect(RectF(contentL, barY, contentR, barY + barH), barH, barH, barTrack)
            val fillW = (contentW * frac).coerceAtLeast(barH)
            canvas.drawRoundRect(RectF(contentL, barY, contentL + fillW, barY + barH), barH, barH, barFill)

            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x9EFFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.024f
            }
            val timeY = barY + barH + wf * 0.036f
            canvas.drawText(formatTimeMs(songPosMs), contentL, timeY, timePaint)
            timePaint.textAlign = Paint.Align.RIGHT
            val remainMs = (songDurationMs - songPosMs).coerceAtLeast(0L)
            canvas.drawText("-${formatTimeMs(remainMs)}", contentR, timeY, timePaint)

            // 7. Centered Dolby Atmos badge directly below progress bar
            val dolbyY = timeY + cardH * (if (showLyrics) 0.030f else 0.036f)
            drawDolbyAtmosBadge(canvas, cx = wf * 0.5f, baselineY = dolbyY, textSizePx = wf * 0.026f)

            // 8. Pure white centered transport controls (Previous <<, Pause ||, Next >>)
            val ctrlY = dolbyY + cardH * (if (showLyrics) 0.056f else 0.068f)
            val whiteCtrlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val btnR = wf * 0.036f
            val pauseBarW = btnR * 0.36f
            val pauseH = btnR * 1.45f
            canvas.drawRoundRect(
                RectF(wf * 0.5f - pauseBarW * 1.55f, ctrlY - pauseH * 0.5f, wf * 0.5f - pauseBarW * 0.55f, ctrlY + pauseH * 0.5f),
                pauseBarW * 0.32f,
                pauseBarW * 0.32f,
                whiteCtrlPaint,
            )
            canvas.drawRoundRect(
                RectF(wf * 0.5f + pauseBarW * 0.55f, ctrlY - pauseH * 0.5f, wf * 0.5f + pauseBarW * 1.55f, ctrlY + pauseH * 0.5f),
                pauseBarW * 0.32f,
                pauseBarW * 0.32f,
                whiteCtrlPaint,
            )
            drawSkipIcon(canvas, wf * 0.5f - contentW * 0.34f, ctrlY, btnR * 0.90f, forward = false, whiteCtrlPaint)
            drawSkipIcon(canvas, wf * 0.5f + contentW * 0.34f, ctrlY, btnR * 0.90f, forward = true, whiteCtrlPaint)

            // 9. Bottom volume slider row: Speaker Low + Horizontal Track & Crisp Small White Thumb + Speaker High
            val volY = (ctrlY + cardH * (if (showLyrics) 0.062f else 0.078f)).coerceAtMost(cardRect.bottom - cardH * 0.048f)
            val spkR = wf * 0.019f
            val spkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFFFFF.toInt() }
            drawSpeakerIcon(canvas, contentL + spkR * 0.9f, volY, spkR, loud = false, paint = spkPaint)
            drawSpeakerIcon(canvas, contentR - spkR * 1.2f, volY, spkR, loud = true, paint = spkPaint)

            val volL = contentL + spkR * 3.0f
            val volR = contentR - spkR * 3.6f
            val volW = (volR - volL).coerceAtLeast(40f)
            val volFrac = 0.68f
            val volBarH = max(4f, wf * 0.0080f)
            canvas.drawRoundRect(RectF(volL, volY - volBarH * 0.5f, volR, volY + volBarH * 0.5f), volBarH, volBarH, barTrack)
            val knobX = volL + volW * volFrac
            canvas.drawRoundRect(RectF(volL, volY - volBarH * 0.5f, knobX, volY + volBarH * 0.5f), volBarH, volBarH, barFill)
            canvas.drawCircle(knobX, volY, wf * 0.0135f, whiteCtrlPaint)
        }

        /** Pass-2 foreground typography for Apple Playing: keeps title, artist & Smooth Scrolling Lyrics 100% razor-sharp above rain/fog. */
        private fun drawAppleForegroundText(canvas: Canvas, w: Int, h: Int, tMs: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f
            val driftY = sin(tSec * 0.7f) * hf * 0.0028f
            val showLyrics = config.showAppleLyrics && syncedLines.isNotEmpty()

            val cardW = wf * 0.80f
            val cardH = if (showLyrics) hf * 0.785f else hf * 0.705f
            val cardL = (wf - cardW) * 0.5f
            val cardT = (hf - cardH) * 0.50f + driftY
            val padX = cardW * 0.090f
            val contentL = cardL + padX
            val contentW = cardW - padX * 2f
            val contentR = contentL + contentW
            val statusY = cardT + cardH * 0.062f
            val artT = statusY + cardH * 0.026f
            val artBottom = artT + contentW
            val titleY = artBottom + cardH * (if (showLyrics) 0.056f else 0.068f)
            val artistY = titleY + wf * 0.046f
            val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtMost(songDurationMs.coerceAtLeast(1000L))

            drawAppleTitleArtistAndSmoothLyrics(
                canvas = canvas,
                wf = wf,
                cardH = cardH,
                contentL = contentL,
                contentR = contentR,
                contentW = contentW,
                titleY = titleY,
                artistY = artistY,
                showLyrics = showLyrics,
                songPosMs = songPosMs,
            )
        }

        /**
         * Crisp high-contrast Apple Playing title, artist, star button & Smooth Scrolling Lyrics
         * (fluid cubic ease-out vertical glide between lines, zero blur on active lyrics).
         */
        private fun drawAppleTitleArtistAndSmoothLyrics(
            canvas: Canvas,
            wf: Float,
            cardH: Float,
            contentL: Float,
            contentR: Float,
            contentW: Float,
            titleY: Float,
            artistY: Float,
            showLyrics: Boolean,
            songPosMs: Long,
        ) {
            val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
            val starBtnR = wf * 0.032f
            val textMaxW = (contentW - starBtnR * 2f - wf * 0.028f).coerceAtLeast(100f)

            val titlePaint = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = wf * 0.044f
                setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
            }
            val artistPaint = TextPaint(sharpFlags).apply {
                color = 0xE2FFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.035f
                setShadowLayer(3f, 0f, 1.2f, 0x77000000.toInt())
            }

            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, textMaxW), contentL, titleY, titlePaint)

            val handleText = config.username.trim().removePrefix("@")
            val badgeR = artistPaint.textSize * 0.35f
            val badgeGap = artistPaint.textSize * 0.26f
            val handleReserve = if (handleText.isNotBlank()) artistPaint.measureText(" · $handleText") else 0f
            val badgeReserve = if (config.showVerifiedBadge) badgeR * 2f + badgeGap * 1.2f else 0f
            val maxArtistW = (textMaxW - badgeReserve - handleReserve).coerceAtLeast(80f)
            val drawnArtist = ellipsize(artist, artistPaint, maxArtistW)
            canvas.drawText(drawnArtist, contentL, artistY, artistPaint)
            var artCursorX = contentL + artistPaint.measureText(drawnArtist)
            if (config.showVerifiedBadge && drawnArtist.isNotBlank()) {
                val bx = artCursorX + badgeGap + badgeR
                val by = artistY - artistPaint.textSize * 0.32f
                drawVerifiedBadge(canvas, bx, by, badgeR)
                artCursorX = bx + badgeR
            }
            if (handleText.isNotBlank()) {
                val remW = (contentL + textMaxW - artCursorX).coerceAtLeast(0f)
                if (remW > artistPaint.textSize * 2f) {
                    canvas.drawText(ellipsize(" · $handleText", artistPaint, remW), artCursorX, artistY, artistPaint)
                }
            }

            // Star favorite button in subtle circular dark glass badge on right
            val starCx = contentR - starBtnR
            val starCy = (titleY + artistY) * 0.5f - wf * 0.012f
            canvas.drawCircle(starCx, starCy, starBtnR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24FFFFFF })
            drawStarOutlineIcon(canvas, starCx, starCy, starBtnR * 0.56f)

            if (!showLyrics || syncedLines.isEmpty()) return

            val divY = artistY + cardH * 0.016f
            canvas.drawLine(
                contentL,
                divY,
                contentR,
                divY,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x22FFFFFF
                    strokeWidth = max(1f, wf * 0.0015f)
                },
            )

            // Soft Cinematic Crossfade Lyrics viewport (smooth & lightweight with cached layouts)
            val lyricTop = divY + cardH * 0.014f
            val lyricBoxH = cardH * 0.104f
            val activeIdx = findActiveLineIndex(songPosMs).coerceIn(0, syncedLines.lastIndex)
            val activeLine = syncedLines[activeIdx]
            val prevText = syncedLines.getOrNull(activeIdx - 1)?.text?.trim().orEmpty()
            val activeText = activeLine.text.trim()
            val nextText = syncedLines.getOrNull(activeIdx + 1)?.text?.trim().orEmpty()

            val elapsedMs = (songPosMs - activeLine.startMs).coerceAtLeast(0L).toFloat()
            val u = (elapsedMs / 520f).coerceIn(0f, 1f)
            val driftY = cardH * 0.014f
            val lineGap = cardH * 0.008f
            val maxWInt = contentW.toInt().coerceAtLeast(80)

            val activeTemplate = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                typeface = lyricFace
                textSize = wf * 0.035f
            }
            val dimTemplate = TextPaint(sharpFlags).apply {
                color = 0x8CFFFFFF.toInt()
                typeface = lyricFace
                textSize = wf * 0.027f
            }

            canvas.save()
            canvas.clipRect(contentL - 4f, lyricTop - 2f, contentR + 4f, lyricTop + lyricBoxH)

            // Outgoing previous line dissolves cleanly before active peaks
            if (activeIdx > 0 && u < 0.48f && prevText.isNotEmpty()) {
                val outEase = smootherstep01(u / 0.48f)
                val outAlpha = (1f - outEase).coerceIn(0f, 1f)
                if (outAlpha > 0.01f) {
                    val prevLay = cachedLyricLayout(prevText, activeTemplate, maxWInt, Layout.Alignment.ALIGN_NORMAL)
                    prevLay.paint.color = Gfx.withAlpha(Color.WHITE, outAlpha)
                    prevLay.paint.setShadowLayer(4f, 0f, 1.5f, Gfx.withAlpha(Color.BLACK, 0.55f * outAlpha))
                    canvas.save()
                    canvas.translate(contentL, lyricTop - driftY * outEase)
                    prevLay.draw(canvas)
                    canvas.restore()
                }
            }

            // Active line gently crossfades in
            val inT = if (activeIdx == 0 && elapsedMs < 50f) 1f else ((u - 0.20f) / 0.80f).coerceIn(0f, 1f)
            val inEase = smootherstep01(inT)
            var activeH = 0f
            if (activeText.isNotEmpty()) {
                val actLay = cachedLyricLayout(activeText, activeTemplate, maxWInt, Layout.Alignment.ALIGN_NORMAL)
                activeH = actLay.height.toFloat()
                if (inEase > 0.01f) {
                    actLay.paint.color = Gfx.withAlpha(Color.WHITE, inEase)
                    actLay.paint.setShadowLayer(4f, 0f, 1.5f, Gfx.withAlpha(Color.BLACK, 0.55f * inEase))
                    canvas.save()
                    canvas.translate(contentL, lyricTop + driftY * (1f - inEase))
                    actLay.draw(canvas)
                    canvas.restore()
                }
            }

            // Upcoming next line softly appears below
            if (nextText.isNotEmpty()) {
                val nextLay = cachedLyricLayout(nextText, dimTemplate, maxWInt, Layout.Alignment.ALIGN_NORMAL)
                val nextAlpha = (0.18f + 0.30f * inEase).coerceIn(0f, 0.48f)
                nextLay.paint.color = Gfx.withAlpha(Color.WHITE, nextAlpha)
                nextLay.paint.clearShadowLayer()
                val nextY = lyricTop + activeH + lineGap + driftY * 0.35f * (1f - inEase)
                if (nextY <= lyricTop + lyricBoxH) {
                    canvas.save()
                    canvas.translate(contentL, nextY)
                    nextLay.draw(canvas)
                    canvas.restore()
                }
            }
            canvas.restore()
        }

        private fun drawStatusIcons(canvas: Canvas, rightX: Float, centerY: Float, unit: Float) {
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEAFFFFFF.toInt() }
            // Battery icon on far right
            val batW = unit * 1.38f
            val batH = unit * 0.72f
            val batR = rightX - unit * 0.14f
            val batL = batR - batW
            val batTop = centerY - batH * 0.5f
            val batStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.4f, unit * 0.09f)
                color = 0xB8FFFFFF.toInt()
            }
            canvas.drawRoundRect(RectF(batL, batTop, batR, batTop + batH), batH * 0.28f, batH * 0.28f, batStroke)
            val innerPad = unit * 0.12f
            canvas.drawRoundRect(
                RectF(batL + innerPad, batTop + innerPad, batR - innerPad, batTop + batH - innerPad),
                batH * 0.14f,
                batH * 0.14f,
                whitePaint,
            )
            // Positive battery nub
            canvas.drawRoundRect(
                RectF(batR + unit * 0.05f, centerY - batH * 0.18f, rightX, centerY + batH * 0.18f),
                unit * 0.06f,
                unit * 0.06f,
                whitePaint,
            )

            // Wi-Fi arcs to the left of battery
            val wifiCx = batL - unit * 0.85f
            val wifiCy = centerY + batH * 0.34f
            val wifiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.4f, unit * 0.11f)
                strokeCap = Paint.Cap.ROUND
                color = 0xEAFFFFFF.toInt()
            }
            for (arcIdx in 1..3) {
                val r = unit * (0.24f * arcIdx)
                canvas.drawArc(RectF(wifiCx - r, wifiCy - r, wifiCx + r, wifiCy + r), 225f, 90f, false, wifiPaint)
            }
            canvas.drawCircle(wifiCx, wifiCy - unit * 0.06f, unit * 0.08f, whitePaint)

            // 4-bar cellular signal to the left of Wi-Fi
            val sigRight = wifiCx - unit * 0.72f
            val barW = unit * 0.16f
            val barGap = unit * 0.10f
            val sigBot = centerY + batH * 0.38f
            for (b in 0..3) {
                val bh = batH * (0.34f + b * 0.20f)
                val x = sigRight - (3 - b) * (barW + barGap) - barW
                canvas.drawRoundRect(RectF(x, sigBot - bh, x + barW, sigBot), barW * 0.4f, barW * 0.4f, whitePaint)
            }
        }

        private fun drawStarOutlineIcon(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val path = Path()
            val innerR = r * 0.44f
            for (i in 0 until 10) {
                val ang = Math.toRadians((-90.0 + i * 36.0)).toFloat()
                val rad = if (i % 2 == 0) r else innerR
                val px = cx + cos(ang) * rad
                val py = cy + sin(ang) * rad
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.6f, r * 0.13f)
                strokeJoin = Paint.Join.ROUND
                color = Color.WHITE
            }
            canvas.drawPath(path, p)
        }

        private fun drawDolbyAtmosBadge(canvas: Canvas, cx: Float, baselineY: Float, textSizePx: Float) {
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xD8FFFFFF.toInt()
                typeface = uiMed
                textSize = textSizePx
                letterSpacing = 0.02f
            }
            val label = "Dolby Atmos"
            val txtW = txtPaint.measureText(label)
            val iconW = textSizePx * 1.18f
            val iconH = textSizePx * 0.78f
            val gap = textSizePx * 0.28f
            val totalW = iconW + gap + txtW
            val startX = cx - totalW * 0.5f
            val iconTop = baselineY - iconH * 0.92f
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt() }

            // Left D (flat left, curved right)
            val halfW = iconW * 0.46f
            val leftD = Path().apply {
                moveTo(startX, iconTop)
                lineTo(startX + halfW * 0.35f, iconTop)
                arcTo(RectF(startX - halfW * 0.15f, iconTop, startX + halfW, iconTop + iconH), -90f, 180f, false)
                lineTo(startX, iconTop + iconH)
                close()
            }
            canvas.drawPath(leftD, iconPaint)

            // Right D (curved left, flat right)
            val rx0 = startX + iconW - halfW
            val rightD = Path().apply {
                moveTo(startX + iconW, iconTop)
                lineTo(startX + iconW, iconTop + iconH)
                lineTo(rx0 + halfW * 0.65f, iconTop + iconH)
                arcTo(RectF(rx0, iconTop, rx0 + halfW * 1.15f, iconTop + iconH), 90f, 180f, false)
                close()
            }
            canvas.drawPath(rightD, iconPaint)

            canvas.drawText(label, startX + iconW + gap, baselineY, txtPaint)
        }

        private fun drawSpeakerIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, loud: Boolean, paint: Paint) {
            val body = Path().apply {
                moveTo(cx - r * 0.85f, cy - r * 0.34f)
                lineTo(cx - r * 0.35f, cy - r * 0.34f)
                lineTo(cx + r * 0.22f, cy - r * 0.82f)
                lineTo(cx + r * 0.22f, cy + r * 0.82f)
                lineTo(cx - r * 0.35f, cy + r * 0.34f)
                lineTo(cx - r * 0.85f, cy + r * 0.34f)
                close()
            }
            canvas.drawPath(body, paint)
            if (loud) {
                val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.6f, r * 0.16f)
                    strokeCap = Paint.Cap.ROUND
                    color = paint.color
                }
                for (wIdx in 1..3) {
                    val wr = r * (0.38f + wIdx * 0.28f)
                    val oval = RectF(cx + r * 0.08f - wr, cy - wr, cx + r * 0.08f + wr, cy + wr)
                    canvas.drawArc(oval, -42f, 84f, false, wavePaint)
                }
            }
        }

        private fun drawSkipIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, forward: Boolean, paint: Paint) {
            val dir = if (forward) 1f else -1f
            val p1 = Path().apply {
                moveTo(cx - dir * r * 0.85f, cy - r * 0.55f)
                lineTo(cx, cy)
                lineTo(cx - dir * r * 0.85f, cy + r * 0.55f)
                close()
            }
            val p2 = Path().apply {
                moveTo(cx, cy - r * 0.55f)
                lineTo(cx + dir * r * 0.85f, cy)
                lineTo(cx, cy + r * 0.55f)
                close()
            }
            canvas.drawPath(p1, paint)
            canvas.drawPath(p2, paint)
        }

        private fun drawWatermarkFooter(canvas: Canvas, wf: Float, hf: Float, leftX: Float, centeredBrand: Boolean) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = uiBold
                textSize = min(wf, hf) * 0.026f
                textAlign = if (centeredBrand) Paint.Align.CENTER else Paint.Align.LEFT
                letterSpacing = 0.08f
            }
            val y = hf * 0.945f
            if (config.showWatermark) {
                canvas.drawText("VALORA", if (centeredBrand) wf * 0.5f else leftX, y, p)
            }

            val handle = config.username.trim().removePrefix("@")
            if (handle.isNotEmpty()) {
                val u = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xAAFFFFFF.toInt()
                    typeface = uiMed
                    textSize = min(wf, hf) * 0.024f
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText("@$handle", wf * 0.94f, y, u)
            }
        }

        private fun waveOffsetX(tSec: Float, amp: Float): Float {
            if (config.editMotion != VideoEditMotion.WAVE) return 0f
            return sin(tSec * 1.15f) * amp * config.effectIntensity
        }

        private fun waveOffsetY(tSec: Float, amp: Float): Float {
            return if (config.editMotion == VideoEditMotion.WAVE) {
                cos(tSec * 1.45f) * amp * config.effectIntensity
            } else {
                sin(tSec * 0.8f) * amp * 0.25f
            }
        }

        private fun findActiveLineIndex(posMs: Long): Int {
            if (syncedLines.isEmpty()) return -1
            var best = 0
            for (i in syncedLines.indices) {
                if (syncedLines[i].startMs <= posMs) best = i else break
            }
            return best
        }

        override fun release() {
            synchronized(renderLock) {
                released = true
                blurredBg = null
                fxBuffer = null
                fxCanvas = null
                vfxRenderer.release()
                studioMediaCache.release()
            }
        }
    }

    fun formatTimeMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "%d:%02d".format(m, s)
    }

    private fun ellipsize(text: String, paint: TextPaint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) end--
        return text.substring(0, end).trimEnd() + "…"
    }

    @Suppress("DEPRECATION")
    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(align)
            .setLineSpacing(0f, 1.16f)
            .setIncludePad(false)
            .build()

    /** Shared studio-quality renderer for all 25 Kaset / Vinyl styles (used in live preview, MP4 export & 5x5 picker). */
    fun drawVinylDisc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        discR: Float,
        vinylStyle: VinylStyle,
        coverBmp: Bitmap?,
        coverAccent: Int,
        rotationDeg: Float,
    ) {
        val activeGlow = if (vinylStyle.glowColor != 0) vinylStyle.glowColor else coverAccent

        // Ambient halo behind disc
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                discR * 1.38f,
                intArrayOf(Gfx.withAlpha(activeGlow, 0.36f), Color.TRANSPARENT),
                floatArrayOf(0.32f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, discR * 1.38f, halo)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)

        val discClip = Path().apply { addCircle(0f, 0f, discR, Path.Direction.CW) }
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (vinylStyle.pattern) {
            VinylPattern.CLASSIC_GROOVE -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(vinylStyle.discBaseColor, vinylStyle.discEdgeColor, vinylStyle.discBaseColor),
                    floatArrayOf(0.25f, 0.78f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
            }
            VinylPattern.METALLIC_CD -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(vinylStyle.discBaseColor, vinylStyle.discEdgeColor),
                    floatArrayOf(0.2f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)

                val sweepColors = when (vinylStyle) {
                    VinylStyle.HOLOGRAPHIC_CD -> intArrayOf(
                        0x6638BDF8, 0x66A855F7, 0x66F472B6, 0x66FACC15,
                        0x6634D399, 0x6638BDF8, 0x66FFFFFF, 0x6638BDF8,
                    )
                    VinylStyle.GOLD_PLATINUM -> intArrayOf(
                        0x66FEF08A, 0x44854D0E, 0x77FFFFFF, 0x44A16207,
                        0x66FDE047, 0x44713F12, 0x77FFFFFF, 0x66FEF08A,
                    )
                    else -> intArrayOf(
                        0x55FFFFFF, 0x33334155, 0x66F8FAFC, 0x331E293B,
                        0x55E2E8F0, 0x33334155, 0x66FFFFFF, 0x55FFFFFF,
                    )
                }
                val iridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = SweepGradient(0f, 0f, sweepColors, null)
                }
                canvas.drawCircle(0f, 0f, discR, iridPaint)
            }
            VinylPattern.TRANSLUCENT_FROST -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(
                        Gfx.withAlpha(vinylStyle.discBaseColor, 0.85f),
                        Gfx.withAlpha(vinylStyle.discEdgeColor, 0.78f),
                        Gfx.withAlpha(vinylStyle.discBaseColor, 0.92f),
                    ),
                    floatArrayOf(0.3f, 0.82f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
                // Inner translucent light ring
                val frostRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, discR * 0.045f)
                    color = 0x26FFFFFF
                }
                canvas.drawCircle(0f, 0f, discR * 0.72f, frostRing)
            }
            VinylPattern.MARBLE_SWIRL -> {
                val c1 = vinylStyle.discBaseColor
                val c2 = vinylStyle.discEdgeColor
                val c3 = activeGlow
                basePaint.shader = SweepGradient(
                    0f, 0f,
                    intArrayOf(c1, c2, c3, c1, c2, c1, c3, c1),
                    null,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
                // Soft swirling radial blend
                val swirlOverlay = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        -discR * 0.18f, -discR * 0.14f, discR * 1.1f,
                        intArrayOf(Gfx.withAlpha(c1, 0.55f), Color.TRANSPARENT, Gfx.withAlpha(c2, 0.45f)),
                        floatArrayOf(0.2f, 0.65f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawCircle(0f, 0f, discR, swirlOverlay)
            }
            VinylPattern.SUNBURST_RADIAL -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(activeGlow, vinylStyle.discBaseColor, vinylStyle.discEdgeColor),
                    floatArrayOf(0.32f, 0.70f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
            }
            VinylPattern.SPLATTER_VINYL -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(vinylStyle.discBaseColor, vinylStyle.discEdgeColor),
                    floatArrayOf(0.3f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
                canvas.save()
                canvas.clipPath(discClip)
                val palette = if (vinylStyle == VinylStyle.CONFETTI_SPLATTER) {
                    intArrayOf(0xFFEC4899.toInt(), 0xFF38BDF8.toInt(), 0xFFFACC15.toInt(), 0xFF34D399.toInt(), 0xFFA855F7.toInt())
                } else {
                    intArrayOf(0xFFFDE68A.toInt(), 0xFFFFFFFF.toInt(), 0xFF93C5FD.toInt(), 0xFFF59E0B.toInt(), 0xFFE2E8F0.toInt())
                }
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val seedBase = vinylStyle.ordinal * 37 + 11
                for (i in 0 until 46) {
                    val a = ((i * 137.508f + seedBase) % 360f) * (PI.toFloat() / 180f)
                    val rr = discR * (0.48f + ((i * 29 + seedBase) % 50) / 100f)
                    val dotR = discR * (if (vinylStyle == VinylStyle.CONFETTI_SPLATTER) (0.018f + (i % 4) * 0.011f) else (0.008f + (i % 3) * 0.006f))
                    dotPaint.color = Gfx.withAlpha(palette[i % palette.size], if (vinylStyle == VinylStyle.CONFETTI_SPLATTER) 0.85f else 0.78f)
                    canvas.drawCircle(cos(a) * rr, sin(a) * rr, dotR, dotPaint)
                }
                canvas.restore()
            }
            VinylPattern.NEON_RING -> {
                basePaint.shader = RadialGradient(
                    0f, 0f, discR,
                    intArrayOf(vinylStyle.discBaseColor, vinylStyle.discEdgeColor),
                    floatArrayOf(0.3f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
                // Glowing dual neon rings
                val neonOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2.2f, discR * 0.026f)
                    color = vinylStyle.rimColor
                }
                val neonGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(5f, discR * 0.065f)
                    color = Gfx.withAlpha(vinylStyle.rimColor, 0.28f)
                }
                canvas.drawCircle(0f, 0f, discR * 0.91f, neonGlow)
                canvas.drawCircle(0f, 0f, discR * 0.91f, neonOuter)
                canvas.drawCircle(0f, 0f, discR * 0.56f, neonGlow)
                neonOuter.strokeWidth = max(1.4f, discR * 0.014f)
                canvas.drawCircle(0f, 0f, discR * 0.56f, neonOuter)
            }
            VinylPattern.SPLIT_DUOTONE -> {
                canvas.save()
                canvas.clipPath(discClip)
                val halfA = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = vinylStyle.discBaseColor }
                val halfB = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = vinylStyle.discEdgeColor }
                canvas.drawRect(-discR, -discR, 0f, discR, halfA)
                canvas.drawRect(0f, -discR, discR, discR, halfB)
                canvas.restore()
            }
            VinylPattern.CASSETTE_REEL -> {
                // Brushed aluminum open-reel tape flange
                basePaint.shader = SweepGradient(
                    0f, 0f,
                    intArrayOf(vinylStyle.discBaseColor, vinylStyle.discEdgeColor, 0xFFE5E7EB.toInt(), vinylStyle.discEdgeColor, vinylStyle.discBaseColor),
                    null,
                )
                canvas.drawCircle(0f, 0f, discR, basePaint)
                // Dark magnetic tape pack peeking through 3 classic reel windows
                val windowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14161D.toInt() }
                val windowRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, discR * 0.012f)
                    color = 0x55FFFFFF
                }
                val innerR = discR * 0.54f
                val outerR = discR * 0.88f
                val outerOval = RectF(-outerR, -outerR, outerR, outerR)
                val innerOval = RectF(-innerR, -innerR, innerR, innerR)
                for (i in 0 until 3) {
                    val startDeg = i * 120f + 16f
                    val sweepDeg = 76f
                    val wPath = Path().apply {
                        arcTo(outerOval, startDeg, sweepDeg, true)
                        arcTo(innerOval, startDeg + sweepDeg, -sweepDeg, false)
                        close()
                    }
                    canvas.drawPath(wPath, windowPaint)
                    canvas.drawPath(wPath, windowRim)
                }
            }
            VinylPattern.PICTURE_DISC -> {
                canvas.save()
                canvas.clipPath(discClip)
                val fullRect = RectF(-discR, -discR, discR, discR)
                if (coverBmp != null && !coverBmp.isRecycled) {
                    Gfx.drawCrop(canvas, coverBmp, fullRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.drawCircle(0f, 0f, discR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24000000 })
                } else {
                    basePaint.shader = SweepGradient(
                        0f, 0f,
                        intArrayOf(coverAccent, 0xFF1E293B.toInt(), activeGlow, coverAccent),
                        null,
                    )
                    canvas.drawCircle(0f, 0f, discR, basePaint)
                }
                canvas.restore()
            }
        }

        // Precision vinyl grooves (subtle on reel & picture disc, crisp on vinyls)
        if (vinylStyle.pattern != VinylPattern.CASSETTE_REEL) {
            val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, discR * 0.005f)
                color = vinylStyle.grooveColor
            }
            for (g in 1..12) {
                val gr = discR * (0.50f + g * 0.038f)
                canvas.drawCircle(0f, 0f, gr, groovePaint)
            }
        }

        // Specular diagonal light sheen
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                -discR, -discR, discR, discR,
                intArrayOf(0x00FFFFFF, 0x2CFFFFFF, 0x00FFFFFF),
                floatArrayOf(0.24f, 0.50f, 0.76f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(0f, 0f, discR, sheen)

        // Outer rim bevel
        canvas.drawCircle(
            0f,
            0f,
            discR - max(1f, discR * 0.008f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.4f, discR * 0.014f)
                color = vinylStyle.rimColor
            },
        )

        // Circular album art center label (except full-bleed Picture Disc which uses a compact center ring)
        val artR = if (vinylStyle.pattern == VinylPattern.PICTURE_DISC) discR * 0.28f else discR * 0.46f
        val artRect = RectF(-artR, -artR, artR, artR)
        val clipPath = Path().apply { addCircle(0f, 0f, artR, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        if (coverBmp != null && !coverBmp.isRecycled) {
            Gfx.drawCrop(canvas, coverBmp, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val fallbackLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    0f, 0f, artR,
                    intArrayOf(activeGlow, vinylStyle.discEdgeColor),
                    floatArrayOf(0.15f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawCircle(0f, 0f, artR, fallbackLabel)
        }
        canvas.restore()

        // Thin ring around center label
        canvas.drawCircle(
            0f,
            0f,
            artR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.2f, discR * 0.009f)
                color = 0x44FFFFFF
            },
        )

        // Center spindle hole
        val holeR = discR * 0.068f
        canvas.drawCircle(0f, 0f, holeR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0B0F.toInt() })
        canvas.drawCircle(
            0f,
            0f,
            holeR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, discR * 0.01f)
                color = 0x66FFFFFF
            },
        )
        canvas.restore()
    }

}
