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
    private val rainTextureCache = ConcurrentHashMap<Int, Bitmap>()
    private val rainBlurCache = ConcurrentHashMap<Int, Bitmap>()

    /** Loads and caches one of the 3 real macro/DSLR rain photography WebP overlays. */
    private fun loadRainTexture(context: Context, resId: Int): Bitmap? {
        rainTextureCache[resId]?.let { if (!it.isRecycled) return it }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull() ?: return null
        rainTextureCache[resId] = bmp
        return bmp
    }

    /** Loads and caches a softly defocused version of a real rain photography texture for Blur & Glow. */
    private fun loadRainBlurTexture(context: Context, resId: Int): Bitmap? {
        rainBlurCache[resId]?.let { if (!it.isRecycled) return it }
        val base = loadRainTexture(context, resId) ?: return null
        val blurred = runCatching { Gfx.blurred(base, 14f, keepSize = false) }.getOrNull() ?: base
        rainBlurCache[resId] = blurred
        return blurred
    }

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
                    kotlin.math.abs(prev.appleBgBlur - newConfig.appleBgBlur) > 0.02f
                ) {
                    blurredBg = buildBlurredBg(newConfig)
                }
            }
        }

        // Deterministic starfield for Bunga PNG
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

        // Reusable pixel buffers for true Snell's-law optical refraction (zero per-frame GC)
        private var srcPixels: IntArray = IntArray(0)
        private var dstPixels: IntArray = IntArray(0)
        private var outBuffer: Bitmap? = null
        private var rainBlurBuffer: Bitmap? = null
        private var blurPixels: IntArray = IntArray(0)
        private var blurW: Int = 0
        private var blurH: Int = 0

        // 28 non-uniform gravity raindrops & streams: [xFrac, speed, phase, rScale, meanderFreq, meanderAmp, trailLen, focalDepth, periodSec]
        private val opticalDrops = Array(28) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 43758.5453123
                return (v - floor(v)).toFloat()
            }
            val sizeRoll = hash(i * 57.23 + 2.6)
            // Natural power-law size distribution: more small/medium drops, fewer heavy hero teardrops
            val rScale = 0.50f + sizeRoll * sizeRoll * 1.45f
            floatArrayOf(
                0.03f + hash(i * 19.37 + 1.4) * 0.94f,
                (0.046f + hash(i * 31.17 + 4.8) * 0.092f) * (0.72f + rScale * 0.38f),
                hash(i * 43.91 + 7.2),
                rScale,
                2.2f + hash(i * 71.53 + 6.1) * 5.2f,
                0.006f + hash(i * 83.19 + 3.9) * 0.017f,
                0.18f + hash(i * 97.41 + 8.3) * 0.42f,
                hash(i * 113.7 + 4.1), // focalDepth (0=sharp, 1=soft DoF)
                7.1f + hash(i * 131.9 + 9.5) * 9.3f, // prime-like varied period (no robotic sync)
            )
        }

        // Reusable per-frame arrays for zero-GC drop merging & absorption physics
        private val dropBaseX = FloatArray(28)
        private val dropCx = FloatArray(28)
        private val dropCy = FloatArray(28)
        private val dropRx = FloatArray(28)
        private val dropRy = FloatArray(28)
        private val dropTrailLen = FloatArray(28)
        private val dropAbsorbed = IntArray(28)

        // 110 varied micro/small/medium/hero clinging droplets on glass: [xFrac, yFrac, rScale, aspect, focalDepth]
        private val microBeads = Array(110) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 28461.9123
                return (v - floor(v)).toFloat()
            }
            val sz = hash(i * 59.37 + 27.8)
            // Rich macro-to-micro contrast matching real window rain & glass beads
            val rScale = if (i % 13 == 0) {
                1.15f + sz * 0.85f
            } else {
                0.24f + sz * sz * 1.12f
            }
            floatArrayOf(
                0.02f + hash(i * 17.13 + 9.2) * 0.96f,
                0.03f + hash(i * 37.81 + 19.4) * 0.94f,
                rScale,
                0.98f + hash(i * 79.29 + 13.5) * 0.34f,
                hash(i * 101.3 + 5.7), // focalDepth for realistic camera DoF
            )
        }

        // 180 deterministic 3D-parallax snow particles: [x0, y0, depth(0..1), sizeScale, speedScale, phase, driftFreq, rotSpeed, kind]
        private val snowSeeds = Array(180) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 43758.5453123
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                hash(i * 19.31 + 3.7),
                hash(i * 41.17 + 11.3),
                hash(i * 63.73 + 21.9),
                0.55f + hash(i * 83.41 + 7.1) * 0.95f,
                0.62f + hash(i * 97.13 + 17.5) * 0.78f,
                hash(i * 113.59 + 5.9),
                0.8f + hash(i * 131.27 + 29.1) * 2.2f,
                (hash(i * 149.83 + 13.7) - 0.5f) * 2.4f,
                hash(i * 173.47 + 41.2),
            )
        }

        private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val snowCrystalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        private val screenMode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        private val addMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val rainGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val tileDst = RectF()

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

        private fun ensurePixelBuffers(w: Int, h: Int): Bitmap {
            val needed = w * h
            if (srcPixels.size != needed) {
                srcPixels = IntArray(needed)
                dstPixels = IntArray(needed)
            }
            val curOut = outBuffer
            if (curOut != null && !curOut.isRecycled && curOut.width == w && curOut.height == h) {
                return curOut
            }
            val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBuffer = created
            return created
        }

        private fun drawBaseScene(canvas: Canvas, w: Int, h: Int, tMs: Float, includeText: Boolean) {
            when (config.visualStyle) {
                VideoVisualStyle.FLOWER_PNG -> drawFlowerFrame(canvas, w, h, tMs, includeText)
                VideoVisualStyle.VINYL_DISC -> drawVinylFrame(canvas, w, h, tMs, includeText)
                VideoVisualStyle.APPLE_PLAYING -> drawApplePlayingFrame(canvas, w, h, tMs, includeText)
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
            }
        }

        override fun draw(canvas: Canvas, tMs: Float) {
            synchronized(renderLock) {
                if (released) return
                val w = canvas.width
                val h = canvas.height
                if (w <= 0 || h <= 0) return

                val tSec = tMs / 1000f
                val rainActive = config.enableRaindrops && config.rainOpacity > 0.01f && config.rainIntensity > 0.01f
                val snowActive = config.enableSnow && config.snowOpacity > 0.01f

                if (!rainActive) {
                    drawBaseScene(canvas, w, h, tMs, includeText = true)
                } else {
                    // Pass 1: Render scene backdrop, artwork & glass card, then apply photorealistic optical rain refraction
                    val (buf, bufCanvas) = ensureFxBuffer(w, h)
                    if (released || buf.isRecycled) return
                    drawBaseScene(bufCanvas, w, h, tMs, includeText = false)
                    drawRealOpticalRain(canvas, buf, w, h, tSec)
                    // Pass 2: Render razor-sharp title, artist & lyrics above rain/fog so text is NEVER blurry
                    drawForegroundTypography(canvas, w, h, tMs)
                }

                if (snowActive) {
                    drawSnowOverlay(canvas, w, h, tSec)
                }
            }
        }

        private fun rainAccentColor(): Int =
            if (config.visualStyle == VideoVisualStyle.FLOWER_PNG) config.flower.glowColor else coverAccent

        /** Continuous natural rain progression mapped cleanly from 0..100% Kecepatan slider. */
        private fun rainProgress(phase: Float, speed: Float, tSec: Float, spanSec: Float): Float {
            if (speed <= 0.001f) return phase
            val u = (phase + tSec * speed / spanSec) % 1f
            return if (u < 0f) u + 1f else u
        }

        /** Zero-allocation bilinear channel sampler (shift: 16=R, 8=G, 0=B) for silky glass optics & RGB dispersion. */
        private fun sampleBilinearChannel(src: IntArray, w: Int, h: Int, sx: Float, sy: Float, shift: Int): Float {
            val cx = sx.coerceIn(0f, (w - 1).toFloat() - 0.001f)
            val cy = sy.coerceIn(0f, (h - 1).toFloat() - 0.001f)
            val x0 = cx.toInt()
            val y0 = cy.toInt()
            val x1 = (x0 + 1).coerceAtMost(w - 1)
            val y1 = (y0 + 1).coerceAtMost(h - 1)
            val fx = cx - x0
            val fy = cy - y0
            val r0 = y0 * w
            val r1 = y1 * w
            val c00 = (src[r0 + x0] ushr shift) and 0xFF
            val c10 = (src[r0 + x1] ushr shift) and 0xFF
            val c01 = (src[r1 + x0] ushr shift) and 0xFF
            val c11 = (src[r1 + x1] ushr shift) and 0xFF
            val top = c00 + (c10 - c00) * fx
            val bot = c01 + (c11 - c01) * fx
            return top + (bot - top) * fy
        }

        /** Multi-octave erratic glass-friction path (organic S-curves + micro-kinks, never a robotic sine wave). */
        private fun meanderX(
            baseX: Float,
            yNorm: Float,
            freq: Float,
            ampPx: Float,
            seedIdx: Int,
            slantPx: Float = 0f,
        ): Float {
            val sd = seedIdx.toFloat()
            val a = yNorm * (freq * 1.45f) + sd * 1.91f
            val b = yNorm * (freq * 3.85f) + sd * 4.37f
            val c = yNorm * (freq * 8.10f) + sd * 7.13f
            val d = yNorm * (freq * 14.5f) + sd * 2.71f
            val w1 = sin(a) * 0.54f + sin(a * 1.63f + 0.8f) * 0.30f
            val w2 = sin(b + sin(a * 2.1f) * 0.9f) * 0.32f
            val w3 = sin(c) * 0.11f + sin(d) * 0.04f
            return baseX + (w1 + w2 + w3) * ampPx + (yNorm - 0.5f) * slantPx
        }

        /**
         * Photorealistic normal-mapped optical glass water droplet:
         * - Organic multi-harmonic asymmetric surface-tension silhouette (never mathematical ovals)
         * - Bilinear Snell's-law water-dome refraction with subtle RGB chromatic dispersion
         * - 3D contact shadow, deep Total Internal Reflection (TIR) shadow crescent,
         *   razor-sharp bright inner caustic meniscus crescent, and Blinn-Phong studio specular pinpoint
         */
        private fun refractDropletPixels(
            src: IntArray,
            dst: IntArray,
            w: Int,
            h: Int,
            cx: Float,
            cy: Float,
            rx: Float,
            ry: Float,
            seedIdx: Int,
            opacity: Float,
            glowAmt: Float,
            refractScale: Float,
            blurSrc: IntArray?,
            blurW: Int,
            blurH: Int,
            blurMix: Float,
            dofSoftness: Float = 0f,
            tintColor: Int = 0,
            tintStrength: Float = 0f,
            inverted: Boolean = false,
            teardropPinch: Float = 0f,
            meniscusBoost: Float = 0f,
        ) {
            if (rx < 1.5f || ry < 1.5f) return
            val pad = max(rx, ry) * 1.42f + 2.5f
            val x0 = (cx - pad).toInt().coerceIn(0, w - 1)
            val x1 = (cx + pad).toInt().coerceIn(0, w - 1)
            val y0 = (cy - pad).toInt().coerceIn(0, h - 1)
            val y1 = (cy + pad).toInt().coerceIn(0, h - 1)
            if (x0 >= x1 || y0 >= y1) return

            val invRx = 1f / rx
            val invRy = 1f / ry
            val refractX = rx * refractScale
            val refractY = ry * refractScale
            val hasTint = tintStrength > 0.01f && tintColor != 0
            val tR = if (hasTint) ((tintColor ushr 16) and 0xFF).toFloat() else 255f
            val tG = if (hasTint) ((tintColor ushr 8) and 0xFF).toFloat() else 255f
            val tB = if (hasTint) (tintColor and 0xFF).toFloat() else 255f
            val gravSign = if (inverted) -1f else 1f
            val p1 = seedIdx * 2.13f + 0.7f
            val p2 = seedIdx * 4.71f + 1.9f
            val p3 = seedIdx * 7.39f + 3.1f

            for (py in y0..y1) {
                val dy = (py - cy) * invRy
                // Gravity-weighted sag + authentic pinched teardrop upper neck when teardropPinch > 0
                val baseSag = 1f + dy * (0.24f + teardropPinch * 0.42f) * gravSign
                val upperPinch = if (teardropPinch > 0.01f && dy * gravSign < 0f) {
                    val topFrac = (-dy * gravSign).coerceIn(0f, 1f)
                    (1f - topFrac * topFrac * 0.68f * teardropPinch).coerceAtLeast(0.14f)
                } else 1f
                val sagWidth = (baseSag * upperPinch).coerceAtLeast(0.14f)
                val rowOff = py * w
                for (px in x0..x1) {
                    val dx = ((px - cx) * invRx) / sagWidth
                    val ang = kotlin.math.atan2(dy, dx)
                    val wobbleScale = 1f - teardropPinch * 0.55f
                    val wobble = 1f + wobbleScale * (
                        0.10f * cos(2f * ang + p1) +
                        0.07f * sin(3f * ang + p2) +
                        0.04f * cos(5f * ang + p3)
                    )
                    val nx = dx / wobble
                    val ny = dy / wobble
                    val r2 = nx * nx + ny * ny
                    if (r2 >= 1.24f) continue

                    val dIdx = rowOff + px
                    // Soft 3D contact shadow on glass just below-right of the water dome
                    if (r2 >= 1f) {
                        if (ny * gravSign > -0.10f && nx > -0.22f) {
                            val sr = sqrt(r2)
                            val sh = (1f - (sr - 1f) / 0.14f).coerceIn(0f, 1f) * 0.48f * opacity
                            if (sh > 0.01f) {
                                val dp = dst[dIdx]
                                val keep = 1f - sh
                                val dr = (((dp ushr 16) and 0xFF) * keep).toInt()
                                val dg = (((dp ushr 8) and 0xFF) * keep).toInt()
                                val db = ((dp and 0xFF) * keep).toInt()
                                dst[dIdx] = (0xFF shl 24) or (dr shl 16) or (dg shl 8) or db
                            }
                        }
                        continue
                    }

                    val r = sqrt(r2)
                    val nz = sqrt((1f - r2).coerceAtLeast(0.001f))
                    val feather = 0.12f + dofSoftness * 0.26f
                    val edgeAlpha = ((1f - r) / feather).coerceIn(0f, 1f) * opacity
                    if (edgeAlpha <= 0.01f) continue

                    // True Snell's-law convex lens refraction with subtle RGB chromatic dispersion
                    val bend = (1f - nz * 0.35f) * (1.18f + r2 * 0.88f)
                    val dxRef = nx * refractX * bend
                    val dyRef = ny * refractY * bend
                    var rIn = sampleBilinearChannel(src, w, h, px - dxRef * 1.04f, py - dyRef * 1.04f, 16)
                    var gIn = sampleBilinearChannel(src, w, h, px - dxRef, py - dyRef, 8)
                    var bIn = sampleBilinearChannel(src, w, h, px - dxRef * 0.96f, py - dyRef * 0.96f, 0)

                    if (blurSrc != null && blurW > 0 && blurH > 0 && blurMix > 0.02f) {
                        val bxS = ((px - dxRef) * blurW / w).roundToInt().coerceIn(0, blurW - 1)
                        val byS = ((py - dyRef) * blurH / h).roundToInt().coerceIn(0, blurH - 1)
                        val bp = blurSrc[byS * blurW + bxS]
                        rIn += (((bp ushr 16) and 0xFF) - rIn) * blurMix
                        gIn += (((bp ushr 8) and 0xFF) - gIn) * blurMix
                        bIn += ((bp and 0xFF) - bIn) * blurMix
                    }

                    val luma = (rIn * 0.299f + gIn * 0.587f + bIn * 0.114f) / 255f
                    // Ambient light coupling: glossy specular visibility even on deep dark glass
                    val lightCoupling = 0.34f + luma * 0.66f

                    // 1) Deep dark Total Internal Reflection (TIR) interior & upper-right glass rim
                    val tirDir = ((-ny * 0.72f * gravSign + nx * 0.55f) + 0.22f).coerceIn(0f, 1f)
                    val tirRim = ((r - 0.30f) / 0.70f).coerceIn(0f, 1f)
                    val darkMult = (1f - tirRim * tirDir * (0.85f - dofSoftness * 0.18f)) *
                        (1f - meniscusBoost * 0.26f * (1f - r * 0.5f))

                    // 2) Luminous refractive caustic crescent along lower-left inner meniscus (matches macro rain photos)
                    val cBand = (1f - kotlin.math.abs(r - 0.82f) / (0.21f + dofSoftness * 0.10f)).coerceIn(0f, 1f)
                    val cArc = (ny * 0.84f * gravSign - nx * 0.44f).coerceIn(0f, 1f)
                    val causticBase = 165f * lightCoupling + meniscusBoost * 95f + glowAmt * 45f
                    val causticGlint = (cBand * cBand) * (cArc * cArc) * causticBase

                    // 3) Crisp camera-accurate Blinn-Phong specular window catchlight on upper-left/right
                    val specDx = nx + 0.34f
                    val specDy = ny + 0.36f * gravSign
                    val specD2 = specDx * specDx + specDy * specDy
                    val specRad = 0.052f + dofSoftness * 0.042f + teardropPinch * 0.025f
                    val spec = if (specD2 < specRad) {
                        val sp = 1f - specD2 / specRad
                        sp * sp * sp * (165f * lightCoupling + meniscusBoost * 65f + glowAmt * 48f) * (1f - dofSoftness * 0.32f)
                    } else 0f

                    // 3b) Secondary delicate upper-right rim reflection (authentic glass lens double reflection)
                    val r2Band = (1f - kotlin.math.abs(r - 0.78f) / 0.16f).coerceIn(0f, 1f)
                    val r2Arc = (-ny * 0.75f * gravSign + nx * 0.65f).coerceIn(0f, 1f)
                    val rimGlint = (r2Band * r2Band) * (r2Arc * r2Arc * r2Arc) * (58f * lightCoupling + meniscusBoost * 42f)

                    // 4) Crisp dark outer contact ring where water meets glass
                    val outerRim = 1f - ((r - 0.85f) / 0.15f).coerceIn(0f, 1f) * (0.55f + meniscusBoost * 0.22f)

                    var rOutF = rIn * darkMult * outerRim + causticGlint + spec + rimGlint
                    var gOutF = gIn * darkMult * outerRim + causticGlint + spec + rimGlint
                    var bOutF = bIn * darkMult * outerRim + causticGlint + spec + rimGlint

                    if (hasTint) {
                        val tAmt = (cBand * cArc * 0.55f + tirRim * 0.35f + (if (spec > 1f) 0.30f else 0f)) *
                            tintStrength * (0.55f + glowAmt * 0.65f)
                        val tScale = (tAmt * 0.62f).coerceIn(0f, 0.72f)
                        rOutF += tR * tScale
                        gOutF += tG * tScale
                        bOutF += tB * tScale
                    }

                    val rOut = rOutF.roundToInt().coerceIn(0, 255)
                    val gOut = gOutF.roundToInt().coerceIn(0, 255)
                    val bOut = bOutF.roundToInt().coerceIn(0, 255)

                    if (edgeAlpha >= 0.98f) {
                        dst[dIdx] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                    } else {
                        val dp = dst[dIdx]
                        val dr = (dp ushr 16) and 0xFF
                        val dg = (dp ushr 8) and 0xFF
                        val db = dp and 0xFF
                        val mr = (dr + (rOut - dr) * edgeAlpha).roundToInt().coerceIn(0, 255)
                        val mg = (dg + (gOut - dg) * edgeAlpha).roundToInt().coerceIn(0, 255)
                        val mb = (db + (bOut - db) * edgeAlpha).roundToInt().coerceIn(0, 255)
                        dst[dIdx] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                    }
                }
            }
        }

        /**
         * Photorealistic sinuous glass rivulet with organic pinch-and-swell thickness,
         * bilinear cylindrical Snell refraction, RGB dispersion, deep dark glass trough,
         * and razor-sharp pure-white specular highlight ridge.
         */
        private fun refractWetTrailPixels(
            src: IntArray,
            dst: IntArray,
            w: Int,
            h: Int,
            baseX: Float,
            headY: Float,
            trailLen: Float,
            maxHalfW: Float,
            freq: Float,
            ampPx: Float,
            seedIdx: Int,
            opacity: Float,
            glowAmt: Float,
            slantPx: Float = 0f,
            tintColor: Int = 0,
            tintStrength: Float = 0f,
            inverted: Boolean = false,
        ) {
            if (maxHalfW < 1.1f || trailLen < 3f) return
            val yStart = if (!inverted) (headY - trailLen).toInt().coerceIn(0, h - 1) else headY.toInt().coerceIn(0, h - 1)
            val yEnd = if (!inverted) headY.toInt().coerceIn(0, h - 1) else (headY + trailLen).toInt().coerceIn(0, h - 1)
            if (yStart >= yEnd) return
            val hf = h.toFloat()
            val hasTint = tintStrength > 0.01f && tintColor != 0
            val tR = if (hasTint) ((tintColor ushr 16) and 0xFF).toFloat() else 255f
            val tG = if (hasTint) ((tintColor ushr 8) and 0xFF).toFloat() else 255f
            val tB = if (hasTint) (tintColor and 0xFF).toFloat() else 255f
            val sd = seedIdx.toFloat()

            for (py in yStart..yEnd) {
                val fracFromHead = (kotlin.math.abs(headY - py) / trailLen).coerceIn(0f, 1f)
                val fade = (1f - fracFromHead * fracFromHead * 0.78f) * opacity
                if (fade <= 0.02f) continue

                // Organic pinch-and-swell surface tension width along the glass stream
                val pinch = (0.62f + 0.36f * sin(py * 0.038f + sd * 3.1f) + 0.20f * sin(py * 0.105f + sd * 1.7f))
                    .coerceIn(0.38f, 1.32f)
                val halfW = (maxHalfW * (1f - fracFromHead * 0.65f) * pinch).coerceAtLeast(1.75f)
                val cx = meanderX(baseX, py / hf, freq, ampPx, seedIdx, slantPx)
                val x0 = (cx - halfW - 2f).toInt().coerceIn(0, w - 1)
                val x1 = (cx + halfW + 2f).toInt().coerceIn(0, w - 1)
                val invHw = 1f / halfW
                val rowOff = py * w

                for (px in x0..x1) {
                    val nx = (px - cx) * invHw
                    val absNx = kotlin.math.abs(nx)
                    if (absNx >= 1.20f) continue

                    val dIdx = rowOff + px
                    // Subtle contact shadow outside right edge of stream
                    if (absNx >= 1f) {
                        if (nx > 0f) {
                            val sh = ((1.20f - nx) / 0.20f) * 0.36f * fade
                            val dp = dst[dIdx]
                            val keep = 1f - sh
                            val dr = (((dp ushr 16) and 0xFF) * keep).toInt()
                            val dg = (((dp ushr 8) and 0xFF) * keep).toInt()
                            val db = ((dp and 0xFF) * keep).toInt()
                            dst[dIdx] = (0xFF shl 24) or (dr shl 16) or (dg shl 8) or db
                        }
                        continue
                    }

                    val nz = sqrt((1f - nx * nx).coerceAtLeast(0.001f))
                    val edgeAA = ((1f - absNx) / 0.26f).coerceIn(0f, 1f) * fade

                    // Strong cylindrical glass-ridge refraction with subtle RGB dispersion
                    val shift = nx * halfW * 2.95f * (1f - nz * 0.25f)
                    val shiftY = (1f - absNx) * halfW * 0.65f
                    val rIn = sampleBilinearChannel(src, w, h, px - shift * 1.06f, py - shiftY, 16)
                    val gIn = sampleBilinearChannel(src, w, h, px - shift, py - shiftY, 8)
                    val bIn = sampleBilinearChannel(src, w, h, px - shift * 0.94f, py - shiftY, 0)
                    val luma = (rIn * 0.299f + gIn * 0.587f + bIn * 0.114f) / 255f

                    // High-contrast 3D glass bevel: deep dark TIR trough on right, crisp pure-white highlight ridge on left
                    val darkTrough = 1f - (nx + 0.05f).coerceIn(0f, 1f) * (nx + 0.05f).coerceIn(0f, 1f) * 0.82f
                    val caustic = 1f + (-nx - 0.10f).coerceIn(0f, 1f) * (0.52f + luma * 0.52f + glowAmt * 0.28f)
                    val specCore = (1f - kotlin.math.abs(nx + 0.56f) / 0.30f).coerceIn(0f, 1f)
                    val spec = (specCore * specCore * specCore) * (22f + luma * 185f + glowAmt * 38f)
                    val rim2Core = (1f - kotlin.math.abs(nx - 0.80f) / 0.20f).coerceIn(0f, 1f)
                    val rim2 = (rim2Core * rim2Core) * (8f + luma * 52f + glowAmt * 18f)

                    var rOutF = rIn * darkTrough * caustic + spec + rim2
                    var gOutF = gIn * darkTrough * caustic + spec + rim2
                    var bOutF = bIn * darkTrough * caustic + spec + rim2
                    if (hasTint) {
                        val tScale = (1f - absNx) * tintStrength * (0.30f + glowAmt * 0.35f)
                        rOutF += tR * tScale
                        gOutF += tG * tScale
                        bOutF += tB * tScale
                    }

                    val rOut = rOutF.roundToInt().coerceIn(0, 255)
                    val gOut = gOutF.roundToInt().coerceIn(0, 255)
                    val bOut = bOutF.roundToInt().coerceIn(0, 255)

                    val dp = dst[dIdx]
                    val dr = (dp ushr 16) and 0xFF
                    val dg = (dp ushr 8) and 0xFF
                    val db = dp and 0xFF
                    val mr = (dr + (rOut - dr) * edgeAA).roundToInt().coerceIn(0, 255)
                    val mg = (dg + (gOut - dg) * edgeAA).roundToInt().coerceIn(0, 255)
                    val mb = (db + (bOut - db) * edgeAA).roundToInt().coerceIn(0, 255)
                    dst[dIdx] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                }
            }
        }

        /** Soft photographic bokeh lights painted onto the glass buffer so water droplets physically refract them. */
        private fun drawRainAtmosphereBokeh(
            bufCanvas: Canvas,
            w: Int,
            h: Int,
            style: RainAnimationStyle,
            opacity: Float,
            glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val atmStrength = (opacity * (0.45f + glowAmt * 0.55f)).coerceIn(0f, 1f)

            when (style) {
                RainAnimationStyle.HUJAN_DI_KACA -> {
                    // Night glass dark veil + warm amber, crimson red & cool cyan-white city bokeh (Ref 1)
                    paint.color = Gfx.withAlpha(0xFF040A12.toInt(), (0.20f * opacity).coerceIn(0f, 0.28f))
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    val orbs = arrayOf(
                        floatArrayOf(0.28f, 0.42f, 0.075f, 0xFFE8F6D8.toInt().toFloat()),
                        floatArrayOf(0.36f, 0.54f, 0.085f, 0xFFFF3B2F.toInt().toFloat()),
                        floatArrayOf(0.45f, 0.48f, 0.095f, 0xFFFF5E3A.toInt().toFloat()),
                        floatArrayOf(0.64f, 0.34f, 0.110f, 0xFFD0ECFF.toInt().toFloat()),
                        floatArrayOf(0.75f, 0.36f, 0.120f, 0xFFFFC978.toInt().toFloat()),
                        floatArrayOf(0.60f, 0.56f, 0.090f, 0xFFFFD699.toInt().toFloat()),
                        floatArrayOf(0.84f, 0.55f, 0.105f, 0xFFE6F4FF.toInt().toFloat()),
                        floatArrayOf(0.70f, 0.72f, 0.130f, 0xFF8BB8D8.toInt().toFloat()),
                    )
                    val colors = intArrayOf(
                        0xFFE8F6D8.toInt(), 0xFFFF3B2F.toInt(), 0xFFFF6A3D.toInt(), 0xFFD0ECFF.toInt(),
                        0xFFFFC978.toInt(), 0xFFFFD699.toInt(), 0xFFE6F4FF.toInt(), 0xFF8BB8D8.toInt(),
                    )
                    for (idx in orbs.indices) {
                        val ox = orbs[idx][0] * wf
                        val oy = orbs[idx][1] * hf
                        val orad = orbs[idx][2] * unit * 1.45f
                        val c = colors[idx]
                        paint.shader = RadialGradient(
                            ox, oy, orad,
                            intArrayOf(Gfx.withAlpha(c, 0.34f * atmStrength), Gfx.withAlpha(c, 0.14f * atmStrength), Color.TRANSPARENT),
                            floatArrayOf(0f, 0.58f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                        bufCanvas.drawCircle(ox, oy, orad, paint)
                    }
                    paint.shader = null
                }
                RainAnimationStyle.BUTIRAN_AIR -> {
                    // Deep dark blue-black studio glass tone for high-contrast macro water beads (Ref 2)
                    paint.shader = LinearGradient(
                        0f, 0f, wf, hf,
                        Gfx.withAlpha(0xFF071920.toInt(), 0.30f * opacity),
                        Gfx.withAlpha(0xFF050E14.toInt(), 0.36f * opacity),
                        Shader.TileMode.CLAMP,
                    )
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null
                }
                RainAnimationStyle.ALIRAN_AIR_KACA -> {
                    // Cool icy blue & bright white vertical glass reflections (Ref 3)
                    paint.shader = LinearGradient(
                        0f, 0f, wf, 0f,
                        intArrayOf(
                            Gfx.withAlpha(0xFF0B2538.toInt(), 0.22f * opacity),
                            Gfx.withAlpha(0xFF9AD6FF.toInt(), 0.24f * atmStrength),
                            Gfx.withAlpha(0xFF0A2030.toInt(), 0.20f * opacity),
                            Gfx.withAlpha(0xFFD8F0FF.toInt(), 0.26f * atmStrength),
                            Gfx.withAlpha(0xFF0B2538.toInt(), 0.22f * opacity),
                        ),
                        floatArrayOf(0f, 0.26f, 0.50f, 0.74f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null
                }
                RainAnimationStyle.TETESAN_MENGALIR -> {
                    // Cool photographic silver-slate window light sheen (Ref 4)
                    paint.shader = RadialGradient(
                        wf * 0.54f, hf * 0.42f, unit * 0.95f,
                        intArrayOf(
                            Gfx.withAlpha(0xFFC8D6E2.toInt(), 0.18f * atmStrength),
                            Gfx.withAlpha(0xFF283440.toInt(), 0.14f * opacity),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, 0.58f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null
                }
                RainAnimationStyle.KACA_BASAH -> {
                    // Warm golden lower-left light blending into cool blue-white misty upper-right (Ref 5)
                    paint.shader = LinearGradient(
                        0f, hf, wf, 0f,
                        intArrayOf(
                            Gfx.withAlpha(0xFFFFB240.toInt(), 0.30f * atmStrength),
                            Gfx.withAlpha(0xFFE0D2C2.toInt(), 0.14f * atmStrength),
                            Gfx.withAlpha(0xFFC8E4FA.toInt(), 0.26f * atmStrength),
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null
                }
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> {
                    // Cinematic rainy night glass with red, amber, teal-blue & white bokeh (Ref 6)
                    paint.color = Gfx.withAlpha(0xFF03080F.toInt(), (0.24f * opacity).coerceIn(0f, 0.32f))
                    bufCanvas.drawRect(0f, 0f, wf, hf, paint)
                    val bokehPos = arrayOf(
                        floatArrayOf(0.16f, 0.36f, 0.13f),
                        floatArrayOf(0.26f, 0.52f, 0.15f),
                        floatArrayOf(0.38f, 0.18f, 0.11f),
                        floatArrayOf(0.46f, 0.28f, 0.12f),
                        floatArrayOf(0.58f, 0.22f, 0.11f),
                        floatArrayOf(0.54f, 0.66f, 0.16f),
                        floatArrayOf(0.68f, 0.34f, 0.10f),
                        floatArrayOf(0.14f, 0.72f, 0.14f),
                    )
                    val bokehCol = intArrayOf(
                        0xFFE6FAFF.toInt(), 0xFF42C4C8.toInt(), 0xFFFF3824.toInt(), 0xFFFF5A28.toInt(),
                        0xFF2CB8A8.toInt(), 0xFFFFBE44.toInt(), 0xFFFF4B24.toInt(), 0xFF2A9DB0.toInt(),
                    )
                    for (idx in bokehPos.indices) {
                        val ox = bokehPos[idx][0] * wf
                        val oy = bokehPos[idx][1] * hf
                        val orad = bokehPos[idx][2] * unit * 1.45f
                        val c = bokehCol[idx]
                        paint.shader = RadialGradient(
                            ox, oy, orad,
                            intArrayOf(Gfx.withAlpha(c, 0.38f * atmStrength), Gfx.withAlpha(c, 0.15f * atmStrength), Color.TRANSPARENT),
                            floatArrayOf(0f, 0.55f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                        bufCanvas.drawCircle(ox, oy, orad, paint)
                    }
                    paint.shader = null
                }
            }
        }

        private fun prepareBlurBuffer(baseBmp: Bitmap, w: Int, h: Int, effectiveBlur: Float): IntArray? {
            if (effectiveBlur <= 0.03f) return null
            val bW = (w / 4).coerceAtLeast(32)
            val bH = (h / 4).coerceAtLeast(32)
            val scaled = runCatching { Bitmap.createScaledBitmap(baseBmp, bW, bH, true) }.getOrNull() ?: return null
            val blurredSmall = runCatching {
                Gfx.blurred(scaled, (2.5f + effectiveBlur * 8.5f), keepSize = true)
            }.getOrNull() ?: scaled
            var result: IntArray? = null
            if (blurredSmall.width == bW && blurredSmall.height == bH) {
                if (blurPixels.size != bW * bH) blurPixels = IntArray(bW * bH)
                blurredSmall.getPixels(blurPixels, 0, bW, 0, 0, bW, bH)
                blurW = bW
                blurH = bH
                result = blurPixels
            }
            if (blurredSmall !== scaled) runCatching { blurredSmall.recycle() }
            if (scaled !== baseBmp) runCatching { scaled.recycle() }
            return result
        }

        private fun drawRealOpticalRain(canvas: Canvas, baseBmp: Bitmap, w: Int, h: Int, tSec: Float) {
            val intensity = config.rainIntensity.coerceIn(0f, 1f)
            val speedPct = config.rainSpeed.coerceIn(0f, 1f)
            val sizePct = config.rainSize.coerceIn(0f, 1f)
            val opacity = config.rainOpacity.coerceIn(0f, 1f)
            val blurAmt = config.rainBlur.coerceIn(0f, 1f)
            val glowAmt = config.rainGlow.coerceIn(0f, 1f)

            if (intensity <= 0.01f || opacity <= 0.01f) {
                canvas.drawBitmap(baseBmp, 0f, 0f, null)
                return
            }

            // Paint style-specific atmospheric bokeh/glass lighting onto baseBmp so droplets physically refract it
            if (!baseBmp.isRecycled && baseBmp.isMutable) {
                drawRainAtmosphereBokeh(Canvas(baseBmp), w, h, config.rainStyle, opacity, glowAmt)
            }

            val outBmp = ensurePixelBuffers(w, h)
            if (released || baseBmp.isRecycled || outBmp.isRecycled) return
            baseBmp.getPixels(srcPixels, 0, w, 0, 0, w, h)
            System.arraycopy(srcPixels, 0, dstPixels, 0, srcPixels.size)

            when (config.rainStyle) {
                RainAnimationStyle.HUJAN_DI_KACA ->
                    drawRainOnGlass(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
                RainAnimationStyle.BUTIRAN_AIR ->
                    drawWaterDroplets(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
                RainAnimationStyle.ALIRAN_AIR_KACA ->
                    drawGlassWaterTrails(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
                RainAnimationStyle.TETESAN_MENGALIR ->
                    drawDrippingWater(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
                RainAnimationStyle.KACA_BASAH ->
                    drawWetGlassEffect(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN ->
                    drawRainStreaks(baseBmp, w, h, tSec, intensity, speedPct, sizePct, opacity, blurAmt, glowAmt)
            }

            if (released || outBmp.isRecycled) return
            outBmp.setPixels(dstPixels, 0, w, 0, 0, w, h)
            canvas.drawBitmap(outBmp, 0f, 0f, null)
        }

        /**
         * 1. HUJAN DI KACA (Rain on Glass — Ref 1):
         * Night glass with varied clinging droplets refracting blurred city bokeh + slow irregular sliding drops.
         */
        private fun drawRainOnGlass(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val speedFactor = speedPct * 2.1f
            val sizeFactor = 0.45f + sizePct * 1.15f
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, (0.12f + blurAmt * 0.88f).coerceIn(0f, 1f))

            val dropCount = (14 * intensity).roundToInt().coerceIn(2, 14)
            for (i in 0 until dropCount) {
                val d = opticalDrops[i]
                val bx = d[0] * wf
                val uRaw = rainProgress(d[2], speedFactor * d[1] * 9.5f, tSec, d[8])
                val gravEase = uRaw * (0.80f + 0.20f * uRaw)
                val stickSlip = (gravEase + 0.036f * sin(uRaw * 16.4f + i * 2.1f) + 0.014f * sin(uRaw * 33.7f + i * 3.7f)).coerceIn(0f, 1.06f)
                val yNorm = stickSlip * 1.24f - 0.12f
                val cy = yNorm * hf
                val ampPx = d[5] * unit * 1.15f
                val cx = meanderX(bx, yNorm, d[4], ampPx, i)
                val rx = unit * 0.0112f * d[3] * sizeFactor
                val ry = rx * (1.24f + speedPct * 0.28f)
                dropBaseX[i] = bx; dropCx[i] = cx; dropCy[i] = cy; dropRx[i] = rx; dropRy[i] = ry
                dropTrailLen[i] = hf * d[6] * 0.82f; dropAbsorbed[i] = 0
            }

            // Dense irregular clinging droplets across the dark glass
            val targetBeads = (microBeads.size * (0.35f + intensity * 0.65f)).roundToInt().coerceIn(18, microBeads.size)
            for (i in 0 until targetBeads) {
                val b = microBeads[i]
                var bx = b[0] * wf
                var by = b[1] * hf
                val br = unit * 0.0068f * b[2] * sizeFactor
                var absorbed = false
                for (di in 0 until dropCount) {
                    val dcy = dropCy[di]
                    if (by <= dcy + dropRy[di] * 0.6f && by >= dcy - dropTrailLen[di] * 0.90f) {
                        val d = opticalDrops[di]
                        val tx = meanderX(dropBaseX[di], by / hf, d[4], d[5] * unit * 1.15f, di)
                        if (kotlin.math.abs(bx - tx) < dropRx[di] * 1.25f + br * 0.5f) {
                            absorbed = true; dropAbsorbed[di]++; break
                        }
                    } else if (by > dcy && by < dcy + dropRy[di] * 2.1f) {
                        val dx = dropCx[di] - bx; val dy = dcy - by
                        val dist = hypot(dx, dy)
                        val mergeR = (dropRx[di] + br) * 1.5f
                        if (dist < mergeR && dist > 1f) {
                            val pull = (1f - dist / mergeR) * 0.35f
                            bx += dx * pull; by += dy * pull
                        }
                    }
                }
                if (absorbed) continue
                val dofSoft = (b[4] * (0.20f + blurAmt * 0.55f)).coerceIn(0f, 0.80f)
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = bx, cy = by, rx = br, ry = br * b[3],
                    seedIdx = i + 11, opacity = opacity * (0.94f - dofSoft * 0.18f),
                    glowAmt = glowAmt, refractScale = 2.75f * (0.95f - dofSoft * 0.15f),
                    blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.45f + b[4] * 0.30f).coerceIn(0f, 0.80f),
                    dofSoftness = dofSoft, meniscusBoost = 0.72f,
                )
            }

            // Slow irregular sliding drops with subtle wet wakes
            for (i in 0 until dropCount) {
                val d = opticalDrops[i]
                val swell = (1f + dropAbsorbed[i] * 0.08f).coerceAtMost(1.38f)
                val rx = dropRx[i] * swell; val ry = dropRy[i] * swell
                val cy = dropCy[i]
                if (dropTrailLen[i] >= 6f) {
                    refractWetTrailPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        baseX = dropBaseX[i], headY = cy - ry * 0.40f, trailLen = dropTrailLen[i],
                        maxHalfW = rx * 0.34f, freq = d[4], ampPx = d[5] * unit * 1.15f,
                        seedIdx = i, opacity = opacity * 0.78f, glowAmt = glowAmt,
                    )
                }
                if (cy in -ry..(hf + ry)) {
                    refractDropletPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        cx = dropCx[i], cy = cy, rx = rx, ry = ry,
                        seedIdx = i + 23, opacity = opacity, glowAmt = glowAmt,
                        refractScale = 2.85f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                        blurMix = (blurAmt * 0.35f).coerceIn(0f, 0.65f),
                        dofSoftness = d[7] * 0.25f, teardropPinch = 0.28f, meniscusBoost = 0.75f,
                    )
                }
            }
        }

        /**
         * 2. BUTIRAN AIR (Water Droplets — Ref 2):
         * High-contrast macro round water beads on dark blue-black glass with bold white crescent rim & deep center.
         */
        private fun drawWaterDroplets(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val sizeFactor = 0.50f + sizePct * 1.15f
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, blurAmt)

            // 1. Clusters of varied tiny, medium & large clinging macro beads (zero falling streaks)
            val targetBeads = (microBeads.size * (0.45f + intensity * 0.55f)).roundToInt().coerceIn(24, microBeads.size)
            for (i in 0 until targetBeads) {
                val b = microBeads[i]
                val microShift = sin(tSec * (0.35f + speedPct * 1.2f) + i * 1.7f) * unit * 0.0012f * speedPct
                val bx = b[0] * wf + microShift
                val by = b[1] * hf + (if (speedPct > 0.02f) ((tSec * speedPct * 0.004f * (i % 4)) % 0.03f) * hf else 0f)
                // Dramatic macro size hierarchy matching Ref 2
                val macroBoost = when {
                    i % 19 == 0 -> 2.15f
                    i % 7 == 0 -> 1.42f
                    else -> 0.85f
                }
                val br = unit * 0.0082f * b[2] * sizeFactor * macroBoost
                val dofSoft = (b[4] * (0.10f + blurAmt * 0.45f)).coerceIn(0f, 0.55f)
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = bx, cy = by, rx = br, ry = br * (0.96f + (b[3] - 1f) * 0.35f),
                    seedIdx = i + 31, opacity = opacity, glowAmt = glowAmt + 0.15f,
                    refractScale = 3.05f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.30f).coerceIn(0f, 0.55f),
                    dofSoftness = dofSoft, tintColor = 0xFFD8F0F8.toInt(), tintStrength = 0.18f,
                    meniscusBoost = 1.0f,
                )
            }

            // 2. Signature hero macro beads (like the prominent large glass spheres in Ref 2)
            val heroSpecs = arrayOf(
                floatArrayOf(0.76f, 0.31f, 0.046f),
                floatArrayOf(0.60f, 0.46f, 0.032f),
                floatArrayOf(0.44f, 0.62f, 0.029f),
                floatArrayOf(0.19f, 0.22f, 0.027f),
                floatArrayOf(0.76f, 0.80f, 0.031f),
            )
            val heroCount = (heroSpecs.size * (0.4f + intensity * 0.6f)).roundToInt().coerceIn(2, heroSpecs.size)
            for (hIdx in 0 until heroCount) {
                val hs = heroSpecs[hIdx]
                val breath = 1f + sin(tSec * (0.5f + speedPct * 1.4f) + hIdx * 2.3f) * 0.025f
                val br = unit * hs[2] * sizeFactor * breath
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = hs[0] * wf, cy = hs[1] * hf, rx = br, ry = br * 1.03f,
                    seedIdx = 200 + hIdx * 7, opacity = opacity, glowAmt = glowAmt + 0.22f,
                    refractScale = 3.20f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.22f).coerceIn(0f, 0.45f),
                    dofSoftness = 0.04f, tintColor = 0xFFE2F6FF.toInt(), tintStrength = 0.22f,
                    meniscusBoost = 1.0f,
                )
            }
        }

        /**
         * 3. ALIRAN AIR DI KACA (Glass Water Trails — Ref 3):
         * Dense curtain of wavy vertical glass water streams with branching/merging rivulets & icy blue-white reflections.
         */
        private fun drawGlassWaterTrails(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val speedFactor = (0.35f + speedPct * 2.4f)
            val sizeFactor = 0.48f + sizePct * 1.05f
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, (0.08f + blurAmt * 0.70f).coerceIn(0f, 1f))

            val streamCount = (opticalDrops.size * (0.45f + intensity * 0.55f)).roundToInt().coerceIn(10, opticalDrops.size)
            for (i in 0 until streamCount) {
                val d = opticalDrops[i]
                val bx = d[0] * wf
                val uRaw = rainProgress(d[2], speedFactor * d[1] * 11.5f, tSec, d[8] * 0.85f)
                val headY = (uRaw * 1.45f + 0.20f) * hf
                val streamLen = hf * (0.78f + d[6] * 0.95f)
                val ampPx = d[5] * unit * 1.75f
                val halfW = unit * 0.0085f * (0.65f + d[3] * 0.75f) * sizeFactor

                // Main embossed organic water rivulet with icy blue-white reflections
                refractWetTrailPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    baseX = bx, headY = headY.coerceAtMost(hf * 1.15f), trailLen = streamLen,
                    maxHalfW = halfW, freq = d[4] * 1.18f, ampPx = ampPx,
                    seedIdx = i, opacity = opacity * 0.95f, glowAmt = glowAmt + 0.12f,
                    tintColor = 0xFFA8DCFF.toInt(), tintStrength = 0.24f,
                )

                // Branching tributary merging into main stream (every 3rd stream)
                if (i % 3 == 0) {
                    val branchHead = (headY - streamLen * 0.28f).coerceIn(hf * 0.15f, hf)
                    val slantDir = if (i % 2 == 0) 1f else -1f
                    refractWetTrailPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        baseX = bx + slantDir * unit * 0.032f, headY = branchHead, trailLen = streamLen * 0.42f,
                        maxHalfW = halfW * 0.62f, freq = d[4] * 1.35f, ampPx = ampPx * 0.85f,
                        seedIdx = i + 41, opacity = opacity * 0.82f, glowAmt = glowAmt,
                        slantPx = -slantDir * unit * 0.064f,
                        tintColor = 0xFFC8ECFF.toInt(), tintStrength = 0.20f,
                    )
                }

                // Flowing water bulge riding down the stream
                val dropY = (uRaw * 1.18f - 0.08f) * hf
                if (dropY in -halfW..(hf + halfW)) {
                    val cx = meanderX(bx, dropY / hf, d[4] * 1.18f, ampPx, i)
                    refractDropletPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        cx = cx, cy = dropY, rx = halfW * 1.35f, ry = halfW * 2.15f,
                        seedIdx = i + 53, opacity = opacity * 0.92f, glowAmt = glowAmt + 0.10f,
                        refractScale = 2.75f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                        blurMix = (blurAmt * 0.35f).coerceIn(0f, 0.60f),
                        tintColor = 0xFFB8E2FF.toInt(), tintStrength = 0.18f, teardropPinch = 0.45f,
                    )
                }
            }

            // Wet surface beads clinging between the flowing channels
            val sideBeads = (36 * intensity).roundToInt().coerceIn(8, 36)
            for (i in 0 until sideBeads) {
                val b = microBeads[i]
                val br = unit * 0.0052f * b[2] * sizeFactor
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = b[0] * wf, cy = b[1] * hf, rx = br, ry = br * 1.32f,
                    seedIdx = i + 91, opacity = opacity * 0.76f, glowAmt = glowAmt,
                    refractScale = 2.45f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.35f).coerceIn(0f, 0.55f),
                    tintColor = 0xFFC0E8FF.toInt(), tintStrength = 0.16f,
                )
            }
        }

        /**
         * 4. TETESAN AIR MENGALIR (Dripping Water — Ref 4):
         * One prominent gravity-heavy hero teardrop with pinched upper tail, subtle organic morphing,
         * satellite apex bead, faint vertical wakes & scattered small surrounding droplets.
         */
        private fun drawDrippingWater(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val sizeFactor = 0.55f + sizePct * 0.95f
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, (0.06f + blurAmt * 0.70f).coerceIn(0f, 1f))

            // 1. Scattered small & tiny surrounding clinging droplets (like Ref 4 edges)
            val surroundCount = (44 * (0.4f + intensity * 0.6f)).roundToInt().coerceIn(14, 44)
            for (i in 0 until surroundCount) {
                val b = microBeads[i]
                val bx = b[0] * wf
                val by = b[1] * hf
                // Keep clear breathing room around the central hero teardrop
                val distC = hypot((bx - wf * 0.50f) / unit, (by - hf * 0.48f) / unit)
                if (distC < 0.14f) continue
                val br = unit * 0.0058f * b[2] * sizeFactor
                val dofSoft = (b[4] * (0.22f + blurAmt * 0.50f)).coerceIn(0f, 0.75f)
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = bx, cy = by, rx = br, ry = br * b[3],
                    seedIdx = i + 61, opacity = opacity * (0.90f - dofSoft * 0.22f),
                    glowAmt = glowAmt, refractScale = 2.65f,
                    blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.35f + b[4] * 0.25f).coerceIn(0f, 0.70f),
                    dofSoftness = dofSoft, meniscusBoost = 0.68f,
                )
            }

            // 2. Hero large hanging/gliding teardrop with organic morphing & pinched top tail (Ref 4 centerpiece)
            val heroCycle = rainProgress(0.32f, (0.18f + speedPct * 1.45f) * 0.36f, tSec, 14.5f)
            val stickSlip = (heroCycle + 0.025f * sin(heroCycle * 12.6f)).coerceIn(0f, 1f)
            val heroY = (0.24f + stickSlip * 0.54f) * hf
            val heroX = wf * 0.50f + sin(heroCycle * 6.28f) * unit * 0.018f
            val morph = 1f + sin(tSec * (1.2f + speedPct * 2.2f)) * 0.045f
            val heroRx = unit * 0.088f * sizeFactor * (2f - morph)
            val heroRy = heroRx * 1.44f * morph

            // Faint vertical wet wake behind the sliding hero teardrop
            refractWetTrailPixels(
                src = srcPixels, dst = dstPixels, w = w, h = h,
                baseX = heroX, headY = heroY - heroRy * 0.72f, trailLen = hf * 0.34f,
                maxHalfW = heroRx * 0.14f, freq = 2.4f, ampPx = unit * 0.008f,
                seedIdx = 7, opacity = opacity * 0.48f, glowAmt = glowAmt,
            )

            // Main hero teardrop
            refractDropletPixels(
                src = srcPixels, dst = dstPixels, w = w, h = h,
                cx = heroX, cy = heroY, rx = heroRx, ry = heroRy,
                seedIdx = 77, opacity = opacity, glowAmt = glowAmt + 0.14f,
                refractScale = 3.10f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                blurMix = (blurAmt * 0.20f).coerceIn(0f, 0.40f),
                dofSoftness = 0.03f, tintColor = 0xFFDCECF8.toInt(), tintStrength = 0.15f,
                teardropPinch = 0.94f, meniscusBoost = 0.85f,
            )

            // Signature tiny pinched satellite droplet right at the top tip of the hero teardrop (Ref 4)
            val apexY = heroY - heroRy * 1.04f
            val satR = heroRx * 0.11f
            if (apexY in 0f..hf && satR >= 1.8f) {
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = heroX, cy = apexY, rx = satR, ry = satR * 1.08f,
                    seedIdx = 78, opacity = opacity * 0.95f, glowAmt = glowAmt + 0.10f,
                    refractScale = 2.80f, blurSrc = null, blurW = 0, blurH = 0, blurMix = 0f,
                    meniscusBoost = 0.85f,
                )
            }

            // One smaller secondary teardrop off to the side
            val secU = rainProgress(0.68f, (0.20f + speedPct * 1.6f) * 0.42f, tSec, 11.2f)
            val secY = (0.15f + secU * 0.74f) * hf
            val secX = wf * 0.82f + sin(secU * 5.2f) * unit * 0.012f
            val secR = unit * 0.022f * sizeFactor
            refractDropletPixels(
                src = srcPixels, dst = dstPixels, w = w, h = h,
                cx = secX, cy = secY, rx = secR, ry = secR * 1.32f,
                seedIdx = 79, opacity = opacity * 0.92f, glowAmt = glowAmt,
                refractScale = 2.85f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                blurMix = (blurAmt * 0.25f).coerceIn(0f, 0.45f),
                teardropPinch = 0.72f, meniscusBoost = 0.78f,
            )
        }

        /**
         * 5. EFEK KACA BASAH (Wet Glass Effect — Ref 5):
         * Misty humid condensation film with warm golden + cool blue-white light, dense variably-focused
         * micro-condensation beads & crystal-clear vertical wiped tracks.
         */
        private fun drawWetGlassEffect(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val effectiveBlur = (0.34f + blurAmt * 0.66f).coerceIn(0f, 1f)
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, effectiveBlur)

            // 1. Humid foggy condensation veil with fine organic moisture grain
            if (blurSrcArr != null && blurW > 0 && blurH > 0) {
                val wetMix = (0.24f + effectiveBlur * 0.42f) * opacity
                val mistLift = (7f * opacity * (0.45f + glowAmt * 0.55f)).roundToInt()
                for (py in 0 until h) {
                    val by = (py * blurH / h).coerceIn(0, blurH - 1)
                    val rowOff = py * w
                    val bRowOff = by * blurW
                    for (px in 0 until w) {
                        val bx = (px * blurW / w).coerceIn(0, blurW - 1)
                        val k = rowOff + px
                        // Subtle micro-condensation texture hash (never flat uniform blur)
                        val grain = (((px * 73 + py * 151) and 15) - 7) * 0.55f * opacity
                        val sp = srcPixels[k]
                        val bp = blurSrcArr[bRowOff + bx]
                        val sr = (sp ushr 16) and 0xFF; val sg = (sp ushr 8) and 0xFF; val sb = sp and 0xFF
                        val br = (bp ushr 16) and 0xFF; val bg = (bp ushr 8) and 0xFF; val bb = bp and 0xFF
                        val mr = (sr + (br - sr) * wetMix + mistLift + grain).roundToInt().coerceIn(0, 255)
                        val mg = (sg + (bg - sg) * wetMix + mistLift + grain).roundToInt().coerceIn(0, 255)
                        val mb = (sb + (bb - sb) * wetMix + mistLift + grain + 1f).roundToInt().coerceIn(0, 255)
                        dstPixels[k] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                    }
                }
            }

            // 2. Crystal-clear wiped vertical tracks carved through the condensation by slow heavy drops (Ref 5)
            val speedFactor = speedPct * 1.8f
            val sizeFactor = 0.44f + sizePct * 1.05f
            val wipeCount = (6 * (0.4f + intensity * 0.6f)).roundToInt().coerceIn(2, 6)
            for (i in 0 until wipeCount) {
                val d = opticalDrops[i * 3 % opticalDrops.size]
                val bx = (0.18f + i * 0.14f + (d[0] - 0.5f) * 0.08f).coerceIn(0.08f, 0.92f) * wf
                val uRaw = rainProgress(d[2], speedFactor * d[1] * 7.5f, tSec, d[8] * 1.25f)
                val cy = (uRaw * 1.18f - 0.06f) * hf
                val trailLen = hf * (0.45f + d[6] * 0.55f)
                val ampPx = d[5] * unit * 0.72f
                val rx = unit * 0.0115f * d[3] * sizeFactor
                val wipeHalfW = (rx * 1.32f).coerceAtLeast(4f)
                val wy0 = (cy - trailLen).toInt().coerceIn(0, h - 1)
                val wy1 = cy.toInt().coerceIn(0, h - 1)
                for (py in wy0..wy1) {
                    val wx = meanderX(bx, py / hf, d[4], ampPx, i)
                    val wx0 = (wx - wipeHalfW).toInt().coerceIn(0, w - 1)
                    val wx1 = (wx + wipeHalfW).toInt().coerceIn(0, w - 1)
                    val rowOff = py * w
                    for (px in wx0..wx1) {
                        val dNorm = kotlin.math.abs(px - wx) / wipeHalfW
                        val clearAmt = (1f - dNorm * dNorm).coerceIn(0f, 1f) * 0.90f
                        val k = rowOff + px
                        val sp = srcPixels[k]; val dp = dstPixels[k]
                        val mr = (((dp ushr 16) and 0xFF) + (((sp ushr 16) and 0xFF) - ((dp ushr 16) and 0xFF)) * clearAmt).roundToInt()
                        val mg = (((dp ushr 8) and 0xFF) + (((sp ushr 8) and 0xFF) - ((dp ushr 8) and 0xFF)) * clearAmt).roundToInt()
                        val mb = ((dp and 0xFF) + ((sp and 0xFF) - (dp and 0xFF)) * clearAmt).roundToInt()
                        dstPixels[k] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                    }
                }
                // Lead drop at bottom of wiped track
                val cx = meanderX(bx, (cy / hf).coerceIn(0f, 1f), d[4], ampPx, i)
                if (cy in -rx..(hf + rx)) {
                    refractDropletPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        cx = cx, cy = cy, rx = rx, ry = rx * 1.30f,
                        seedIdx = i + 120, opacity = opacity * 0.92f, glowAmt = glowAmt,
                        refractScale = 2.35f, blurSrc = null, blurW = 0, blurH = 0, blurMix = 0f,
                        teardropPinch = 0.36f, meniscusBoost = 0.55f,
                    )
                }
            }

            // 3. Dense variably-focused condensation micro-beads across the humid glass
            val targetBeads = (microBeads.size * (0.50f + intensity * 0.50f)).roundToInt().coerceIn(40, microBeads.size)
            for (i in 0 until targetBeads) {
                val b = microBeads[i]
                // Denser near lower-half like Ref 5 condensation gradient
                val br = unit * 0.0046f * b[2] * sizeFactor * (0.78f + b[1] * 0.42f)
                val dofSoft = (b[4] * (0.28f + blurAmt * 0.52f)).coerceIn(0f, 0.82f)
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = b[0] * wf, cy = b[1] * hf, rx = br, ry = br * b[3],
                    seedIdx = i + 140, opacity = opacity * (0.86f - dofSoft * 0.28f),
                    glowAmt = glowAmt, refractScale = 2.15f,
                    blurSrc = null, blurW = 0, blurH = 0, blurMix = 0f,
                    dofSoftness = dofSoft, meniscusBoost = 0.42f,
                )
            }
        }

        /**
         * 6. JEJAK ALIRAN HUJAN (Rain Streaks — Ref 6):
         * Long slender organic vertical rain trails on dark rainy-night glass with red/amber/teal/white bokeh
         * and glittering micro-beads clinging along every wet streak.
         */
        private fun drawRainStreaks(
            baseBmp: Bitmap, w: Int, h: Int, tSec: Float,
            intensity: Float, speedPct: Float, sizePct: Float, opacity: Float, blurAmt: Float, glowAmt: Float,
        ) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val speedFactor = (0.25f + speedPct * 2.5f)
            val sizeFactor = 0.40f + sizePct * 1.05f
            val blurSrcArr = prepareBlurBuffer(baseBmp, w, h, (0.10f + blurAmt * 0.80f).coerceIn(0f, 1f))

            val streakCount = (opticalDrops.size * (0.45f + intensity * 0.55f)).roundToInt().coerceIn(10, opticalDrops.size)
            for (i in 0 until streakCount) {
                val d = opticalDrops[i]
                val bx = d[0] * wf
                val uRaw = rainProgress(d[2], speedFactor * d[1] * 12.0f, tSec, d[8])
                val gravEase = uRaw * (0.82f + 0.18f * uRaw)
                val stickSlip = (gravEase + 0.032f * sin(uRaw * 18.2f + i * 2.3f)).coerceIn(0f, 1.08f)
                val headY = (stickSlip * 1.32f - 0.04f) * hf
                val trailLen = hf * (0.65f + d[6] * 1.15f)
                val ampPx = d[5] * unit * 1.05f
                val rx = unit * 0.0068f * d[3] * sizeFactor
                val ry = rx * 1.38f

                // Long slender crooked vertical rain streak catching bokeh glints
                refractWetTrailPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    baseX = bx, headY = headY, trailLen = trailLen,
                    maxHalfW = (rx * 0.42f).coerceAtLeast(1.45f),
                    freq = d[4] * 1.45f, ampPx = ampPx,
                    seedIdx = i + 17, opacity = opacity * 0.94f, glowAmt = glowAmt + 0.16f,
                )

                // 6 tiny glittering micro-beads clinging directly along the wet streak (Ref 6)
                for (mb in 1..6) {
                    val by = headY - (ry + trailLen * (mb * 0.135f))
                    if (by in 0f..hf) {
                        val tbx = meanderX(bx, by / hf, d[4] * 1.45f, ampPx, i + 17)
                        val br = (rx * (0.46f - mb * 0.035f)).coerceAtLeast(1.6f)
                        refractDropletPixels(
                            src = srcPixels, dst = dstPixels, w = w, h = h,
                            cx = tbx, cy = by, rx = br, ry = br * 1.24f,
                            seedIdx = i * 7 + mb, opacity = opacity * (0.88f - mb * 0.08f).coerceAtLeast(0.32f),
                            glowAmt = glowAmt + 0.12f, refractScale = 2.60f,
                            blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                            blurMix = (blurAmt * 0.35f).coerceIn(0f, 0.65f),
                            meniscusBoost = 0.62f,
                        )
                    }
                }

                // Sliding lead raindrop at bottom of streak
                if (headY in -ry..(hf + ry)) {
                    val cx = meanderX(bx, (headY / hf).coerceIn(0f, 1f), d[4] * 1.45f, ampPx, i + 17)
                    refractDropletPixels(
                        src = srcPixels, dst = dstPixels, w = w, h = h,
                        cx = cx, cy = headY, rx = rx * 1.15f, ry = ry * 1.18f,
                        seedIdx = i + 89, opacity = opacity, glowAmt = glowAmt + 0.14f,
                        refractScale = 2.85f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                        blurMix = (blurAmt * 0.30f).coerceIn(0f, 0.55f),
                        teardropPinch = 0.34f, meniscusBoost = 0.72f,
                    )
                }
            }

            // Scattered fine ambient night droplets between streaks
            val ambientBeads = (32 * intensity).roundToInt().coerceIn(8, 32)
            for (i in 0 until ambientBeads) {
                val b = microBeads[i]
                val br = unit * 0.0042f * b[2] * sizeFactor
                refractDropletPixels(
                    src = srcPixels, dst = dstPixels, w = w, h = h,
                    cx = b[0] * wf, cy = b[1] * hf, rx = br, ry = br * 1.15f,
                    seedIdx = i + 170, opacity = opacity * 0.72f, glowAmt = glowAmt,
                    refractScale = 2.40f, blurSrc = blurSrcArr, blurW = blurW, blurH = blurH,
                    blurMix = (blurAmt * 0.40f).coerceIn(0f, 0.65f),
                    dofSoftness = b[4] * 0.35f,
                )
            }
        }

        /**
         * Cinematic 25-style Snow overlay with 3D depth parallax, rotating 6-arm ice crystals,
         * diamond sparkles, foreground bokeh, drifting mist, and 5 manual controls
         * (Intensity, Speed, Size, Opacity, Blur).
         */
        private fun drawSnowOverlay(canvas: Canvas, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val style = config.snowStyle

            val intensity = config.snowIntensity.coerceIn(0.10f, 1.0f)
            val speed = (config.snowSpeed * style.speedMul).coerceIn(0.10f, 3.5f)
            val sizeCtrl = (config.snowSize * style.sizeMul).coerceIn(0.25f, 3.2f)
            val opacity = config.snowOpacity.coerceIn(0f, 1f)
            val blurCtrl = config.snowBlur.coerceIn(0f, 1f)

            // 1. Optional atmospheric drifting mist / frosted glass layer
            if (style.mistAlpha > 0.01f) {
                val mistA = (style.mistAlpha * opacity * (0.55f + intensity * 0.45f)).coerceIn(0f, 0.42f)
                for (band in 0..1) {
                    val bx = wf * (0.25f + band * 0.50f) + sin(tSec * (0.25f + band * 0.12f) + band * 2.1f) * wf * 0.14f
                    val by = hf * (0.35f + band * 0.35f) + cos(tSec * 0.20f + band) * hf * 0.08f
                    val mr = max(wf, hf) * (0.48f + band * 0.12f)
                    snowPaint.shader = RadialGradient(
                        bx, by, mr,
                        intArrayOf(Gfx.withAlpha(style.tintA, mistA), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(bx, by, mr, snowPaint)
                }
                snowPaint.shader = null
            }

            // Frosted edge vignette for FROST_GLASS
            if (style == SnowStyle.FROST_GLASS) {
                val frostA = (0.26f * opacity * intensity).coerceIn(0f, 0.35f)
                snowPaint.shader = RadialGradient(
                    wf * 0.5f, hf * 0.5f, hypot(wf, hf) * 0.58f,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Gfx.withAlpha(style.tintB, frostA)),
                    floatArrayOf(0f, 0.62f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, snowPaint)
                snowPaint.shader = null
            }

            // Musical light pulse for BERDENYUT_CAHAYA
            val pulseMul = if (style == SnowStyle.BERDENYUT_CAHAYA) {
                0.72f + (sin(tSec * 4.8f) * 0.5f + 0.5f) * 0.48f
            } else 1.0f

            // 2. Render 3D parallax snow particles (far -> mid -> near foreground)
            val count = (snowSeeds.size * (0.22f + intensity * 0.78f) * style.countMul)
                .roundToInt()
                .coerceIn(14, snowSeeds.size)

            for (i in 0 until count) {
                val s = snowSeeds[i]
                val x0 = s[0]
                val y0 = s[1]
                val depth = s[2] // 0 = far, 1 = close foreground
                val pSize = s[3]
                val pSpeed = s[4]
                val phase = s[5]
                val driftFreq = s[6]
                val rotSpeed = s[7]
                val kind = s[8]

                val depthSpeed = 0.45f + depth * 0.95f
                val depthSize = 0.48f + depth * 1.15f

                // Compute position based on style motion physics
                val px: Float
                val py: Float
                when (style) {
                    SnowStyle.MENGAMBANG -> {
                        val fy = (y0 + tSec * speed * pSpeed * 0.045f) % 1.16f
                        py = (fy - 0.08f) * hf + sin(tSec * driftFreq * 0.7f + phase * 6.283f) * unit * 0.028f
                        px = ((x0 + sin(tSec * driftFreq * 0.45f + phase * 6.283f) * 0.06f) % 1f + 1f) % 1f * wf
                    }
                    SnowStyle.MELAYANG_MELINGKAR -> {
                        val fy = (y0 + tSec * speed * pSpeed * depthSpeed * 0.085f) % 1.16f
                        val ang = tSec * (0.75f + pSpeed * 0.6f) + phase * 6.283f
                        val orbitR = unit * (0.025f + depth * 0.045f)
                        py = (fy - 0.08f) * hf + sin(ang) * orbitR * 0.45f
                        px = ((x0 * wf + cos(ang) * orbitR) % wf + wf) % wf
                    }
                    else -> {
                        val fallProgress = (y0 + tSec * speed * pSpeed * depthSpeed * 0.11f) % 1.18f
                        py = (fallProgress - 0.09f) * hf
                        val windShift = style.wind * tSec * speed * (0.06f + depth * 0.07f)
                        val sway = sin(tSec * driftFreq + phase * 6.283f) * (0.018f + style.wind * 0.025f) * wf
                        val rawX = ((x0 + windShift) % 1.16f + 1.16f) % 1.16f - 0.08f
                        px = rawX * wf + sway
                    }
                }

                if (px < -unit * 0.10f || px > wf + unit * 0.10f || py < -unit * 0.10f || py > hf + unit * 0.10f) continue

                // Select particle tint
                val baseColor = when {
                    style == SnowStyle.AURORA -> when (i % 3) {
                        0 -> 0xFF34D399.toInt()
                        1 -> 0xFF38BDF8.toInt()
                        else -> 0xFFC084FC.toInt()
                    }
                    i % 3 == 0 -> style.tintB
                    else -> style.tintA
                }

                val isBokeh = depth > 0.78f && kind < (style.bokehRatio + blurCtrl * 0.28f)
                val isCrystal = !isBokeh && kind < style.crystalRatio
                val baseR = unit * 0.0044f * pSize * sizeCtrl * depthSize
                val radius = if (isBokeh) baseR * (2.2f + blurCtrl * 1.4f) else baseR

                // Twinkle modulation for sparkle styles
                val twinkle = if (style.sparkle > 0.05f) {
                    val tw = sin(tSec * (2.8f + pSpeed * 2.5f) + phase * 18.8f) * 0.5f + 0.5f
                    0.55f + tw * tw * 0.65f
                } else 1.0f

                val pAlpha = (opacity * (0.38f + depth * 0.58f) * pulseMul * twinkle).coerceIn(0.05f, 1.0f)

                if (isBokeh) {
                    val bokehA = (pAlpha * (0.32f + (1f - blurCtrl) * 0.18f)).coerceIn(0.06f, 0.52f)
                    snowPaint.shader = RadialGradient(
                        px, py, radius.coerceAtLeast(2f),
                        intArrayOf(
                            Gfx.withAlpha(baseColor, bokehA),
                            Gfx.withAlpha(baseColor, bokehA * 0.55f),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, 0.62f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(px, py, radius, snowPaint)
                    snowPaint.shader = null
                } else if (isCrystal && radius >= 2.2f) {
                    // Optional soft luminous halo behind crystal
                    if (style.glowBoost > 0.15f || blurCtrl > 0.15f) {
                        val haloR = radius * (2.1f + blurCtrl * 1.3f)
                        val haloA = (pAlpha * (0.18f + style.glowBoost * 0.25f)).coerceIn(0.04f, 0.45f)
                        snowPaint.shader = RadialGradient(
                            px, py, haloR,
                            intArrayOf(Gfx.withAlpha(baseColor, haloA), Color.TRANSPARENT),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                        canvas.drawCircle(px, py, haloR, snowPaint)
                        snowPaint.shader = null
                    }
                    // Rotating 6-arm ice crystal snowflake
                    val rot = tSec * rotSpeed + phase * 6.283f
                    snowCrystalPaint.color = Gfx.withAlpha(baseColor, pAlpha * 0.92f)
                    snowCrystalPaint.strokeWidth = max(1.0f, radius * 0.20f)
                    for (arm in 0 until 6) {
                        val a = rot + arm * (PI.toFloat() / 3f)
                        val ca = cos(a)
                        val sa = sin(a)
                        val ex = px + ca * radius
                        val ey = py + sa * radius
                        canvas.drawLine(px, py, ex, ey, snowCrystalPaint)
                        if (radius >= 5.0f) {
                            val mx = px + ca * radius * 0.58f
                            val my = py + sa * radius * 0.58f
                            val brLen = radius * 0.34f
                            val a1 = a + 0.58f
                            val a2 = a - 0.58f
                            canvas.drawLine(mx, my, mx + cos(a1) * brLen, my + sin(a1) * brLen, snowCrystalPaint)
                            canvas.drawLine(mx, my, mx + cos(a2) * brLen, my + sin(a2) * brLen, snowCrystalPaint)
                        }
                    }
                } else {
                    // Soft luminous snow particle with blur-controlled softness
                    val softR = (radius * (1.35f + blurCtrl * 1.55f + style.glowBoost * 0.45f)).coerceAtLeast(1.8f)
                    val coreStop = (0.48f - blurCtrl * 0.34f).coerceIn(0.10f, 0.55f)
                    snowPaint.shader = RadialGradient(
                        px, py, softR,
                        intArrayOf(
                            Gfx.withAlpha(baseColor, pAlpha),
                            Gfx.withAlpha(baseColor, pAlpha * (0.45f + style.glowBoost * 0.30f)),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, coreStop, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(px, py, softR, snowPaint)
                    snowPaint.shader = null
                }

                // 4-point diamond/star glint for sparkle styles (Bercahaya, Kristal Berlian, Bintang Mini, Perak, Heavenly)
                if (style.sparkle > 0.30f && twinkle > 0.92f && i % 2 == 0) {
                    val glintR = radius * (1.8f + style.sparkle * 1.4f)
                    snowCrystalPaint.color = Gfx.withAlpha(Color.WHITE, (pAlpha * 0.95f).coerceIn(0f, 1f))
                    snowCrystalPaint.strokeWidth = max(1.0f, radius * 0.16f)
                    canvas.drawLine(px - glintR, py, px + glintR, py, snowCrystalPaint)
                    canvas.drawLine(px, py - glintR, px, py + glintR, snowCrystalPaint)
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

            // Minimalist dark studio backdrop with soft accent glow
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, wf, hf, 0xFF0A0B0F.toInt(), 0xFF14161D.toInt(), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)

            val textRight = config.textSide == VideoTextSide.RIGHT
            val discCx = (if (textRight) wf * 0.27f else wf * 0.73f) + waveOffsetX(tSec, wf * 0.012f)
            val discCy = hf * 0.50f + waveOffsetY(tSec, hf * 0.015f)
            val discR = hf * 0.34f

            // Accent halo behind vinyl
            val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    discCx,
                    discCy,
                    discR * 1.35f,
                    intArrayOf(Gfx.withAlpha(coverAccent, 0.32f), Color.TRANSPARENT),
                    floatArrayOf(0.35f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawCircle(discCx, discCy, discR * 1.35f, halo)

            // Vinyl disc body
            canvas.save()
            canvas.translate(discCx, discCy)
            canvas.rotate((tSec * 28f) % 360f)

            val vinylPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF101216.toInt() }
            canvas.drawCircle(0f, 0f, discR, vinylPaint)

            // Grooves
            val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, discR * 0.005f)
                color = 0x22FFFFFF
            }
            for (g in 1..12) {
                val gr = discR * (0.50f + g * 0.038f)
                canvas.drawCircle(0f, 0f, gr, groovePaint)
            }

            // Specular highlight arc
            val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(-discR, -discR, discR, discR, intArrayOf(0x00FFFFFF, 0x24FFFFFF, 0x00FFFFFF), floatArrayOf(0.25f, 0.5f, 0.75f), Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(0f, 0f, discR, sheen)

            // Circular album art center label
            val artR = discR * 0.48f
            val artRect = RectF(-artR, -artR, artR, artR)
            val clipPath = Path().apply { addCircle(0f, 0f, artR, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clipPath)
            val coverSnap = coverBmp
            if (coverSnap != null && !coverSnap.isRecycled) {
                Gfx.drawCrop(canvas, coverSnap, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } else {
                canvas.drawCircle(0f, 0f, artR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coverAccent })
            }
            canvas.restore()

            // Center spindle hole
            canvas.drawCircle(0f, 0f, discR * 0.065f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0B0F.toInt() })
            canvas.drawCircle(
                0f,
                0f,
                discR * 0.065f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, discR * 0.01f)
                    color = 0x55FFFFFF
                },
            )
            canvas.restore()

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

            // Synced lyric line for current song timestamp
            val songPosMs = (if (config.fullSong) 0L else config.startMs) + tMs.toLong()
            val activeIdx = findActiveLineIndex(songPosMs)
            val activeText = syncedLines.getOrNull(activeIdx)?.text.orEmpty()
            val nextText = syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()

            if (activeText.isNotBlank()) {
                val lyricPaint = TextPaint(sharpFlags).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = hf * 0.058f
                    setShadowLayer(6f, 0f, 2.5f, 0xA8000000.toInt())
                }
                val layout = buildStaticLayout(activeText, lyricPaint, blockW, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(blockX, titleY + hf * 0.10f)
                layout.draw(canvas)
                canvas.restore()

                if (nextText.isNotBlank()) {
                    val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0x66FFFFFF
                        typeface = lyricFace
                        textSize = hf * 0.036f
                    }
                    val nextLayout = buildStaticLayout(nextText, nextPaint, blockW, Layout.Alignment.ALIGN_NORMAL)
                    canvas.save()
                    canvas.translate(blockX, titleY + hf * 0.10f + layout.height + hf * 0.025f)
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

            // Smooth Scrolling Lyrics viewport
            val lyricTop = divY + cardH * 0.014f
            val lyricBoxH = cardH * 0.104f
            val activeIdx = findActiveLineIndex(songPosMs).coerceIn(0, syncedLines.lastIndex)
            val activeLine = syncedLines[activeIdx]
            val elapsedMs = (songPosMs - activeLine.startMs).coerceAtLeast(0L).toFloat()
            // Fluid Apple Music cubic ease-out scroll transition over 480ms
            val u = (elapsedMs / 480f).coerceIn(0f, 1f)
            val ease = 1f - (1f - u) * (1f - u) * (1f - u)

            val lineGap = cardH * 0.008f
            val activePaint = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                typeface = lyricFace
                textSize = wf * 0.035f
                setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
            }
            val dimPaint = TextPaint(sharpFlags).apply {
                color = 0x8CFFFFFF.toInt()
                typeface = lyricFace
                textSize = wf * 0.027f
            }

            // Pre-build layouts for (activeIdx - 1)..(activeIdx + 2)
            val startIdx = (activeIdx - 1).coerceAtLeast(0)
            val endIdx = (activeIdx + 2).coerceAtMost(syncedLines.lastIndex)
            val layouts = ArrayList<Pair<Int, StaticLayout>>(4)
            var prevHeight = 0f
            for (idx in startIdx..endIdx) {
                val txt = syncedLines[idx].text.trim()
                if (txt.isEmpty()) continue
                val p = if (idx == activeIdx) activePaint else dimPaint
                val lay = buildStaticLayout(txt, p, contentW.toInt().coerceAtLeast(80), Layout.Alignment.ALIGN_NORMAL)
                if (idx == activeIdx - 1) prevHeight = lay.height + lineGap
                layouts.add(idx to lay)
            }

            // Smooth vertical glide offset: starts at previous line's position (ease=0) and glides cleanly to active line (ease=1)
            val scrollShiftY = if (activeIdx > 0) prevHeight * (1f - ease) else 0f

            canvas.save()
            canvas.clipRect(contentL - 4f, lyricTop - 2f, contentR + 4f, lyricTop + lyricBoxH)

            var curY = lyricTop - (if (activeIdx > 0) prevHeight else 0f) + scrollShiftY
            for ((idx, lay) in layouts) {
                val lineAlpha = when (idx - activeIdx) {
                    -1 -> (0.85f * (1f - ease) + 0.14f * ease).coerceIn(0f, 1f)
                    0 -> (0.55f + 0.45f * ease).coerceIn(0f, 1f)
                    1 -> (0.42f + 0.14f * ease).coerceIn(0f, 1f)
                    else -> (0.22f * ease).coerceIn(0f, 1f)
                }
                val paint = lay.paint
                paint.alpha = (lineAlpha * 255f).roundToInt().coerceIn(0, 255)
                if (curY + lay.height >= lyricTop - 4f && curY <= lyricTop + lyricBoxH + 4f) {
                    canvas.save()
                    canvas.translate(contentL, curY)
                    lay.draw(canvas)
                    canvas.restore()
                }
                curY += lay.height + lineGap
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
            canvas.drawText("VALORA", if (centeredBrand) wf * 0.5f else leftX, y, p)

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
                outBuffer = null
                rainBlurBuffer = null
                srcPixels = IntArray(0)
                dstPixels = IntArray(0)
                blurPixels = IntArray(0)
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
}
