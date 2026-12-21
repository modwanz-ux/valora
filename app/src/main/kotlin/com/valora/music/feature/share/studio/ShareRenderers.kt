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
        private val coverBmp: Bitmap?,
        private val photoBmp: Bitmap?,
        private val config: MusicVideoConfig,
    ) : VideoMaker.FramePainter {

        private val uiBold: Typeface = Gfx.jakarta(context, 700)
        private val uiMed: Typeface = Gfx.jakarta(context, 500)
        private val lyricFace: Typeface = config.font.typeface(context)

        private val blurredBg: Bitmap? = run {
            val src = when (config.appleBgMode) {
                AppleBgMode.PHOTO -> photoBmp ?: coverBmp
                AppleBgMode.COVER_BLUR -> coverBmp
                AppleBgMode.PRESET -> null
            }
            if (src != null) {
                val r = (config.appleBgBlur * 38f).coerceAtLeast(1f)
                if (r > 2f) Gfx.blurred(src, r, keepSize = false) else src
            } else {
                null
            }
        }

        private val coverAccent: Int = Gfx.vibrant(coverBmp) ?: coverBmp?.let { Gfx.mean(it) } ?: 0xFF3A4F7A.toInt()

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
        private val meshCols = 20
        private val meshRows = 12
        private val meshVerts = FloatArray((meshCols + 1) * (meshRows + 1) * 2)
        private val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // 3 staggered ripple centers (xFrac, yFrac, periodSec, phaseOffset)
        private val rippleSeeds = arrayOf(
            floatArrayOf(0.28f, 0.50f, 3.8f, 0.0f),
            floatArrayOf(0.68f, 0.42f, 4.5f, 1.4f),
            floatArrayOf(0.48f, 0.68f, 5.1f, 2.7f),
        )

        // Reusable pixel buffers for true Snell's-law optical refraction (zero per-frame GC)
        private var srcPixels: IntArray = IntArray(0)
        private var dstPixels: IntArray = IntArray(0)
        private var outBuffer: Bitmap? = null
        private var rainBlurBuffer: Bitmap? = null
        private var blurPixels: IntArray = IntArray(0)

        // 16 deterministic sliding optical raindrops (xFrac, speed, phase, rScale, meanderFreq, meanderAmp, trailLen)
        private val opticalDrops = Array(16) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 43758.5453
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.06f + hash(i * 19.37 + 1.4) * 0.88f,
                0.065f + hash(i * 31.17 + 4.8) * 0.095f,
                hash(i * 43.91 + 7.2),
                0.78f + hash(i * 57.23 + 2.6) * 0.92f,
                2.8f + hash(i * 71.53 + 6.1) * 4.2f,
                0.008f + hash(i * 83.19 + 3.9) * 0.014f,
                0.18f + hash(i * 97.41 + 8.3) * 0.30f,
            )
        }

        // 38 deterministic clinging micro-beads on glass (xFrac, yFrac, rScale, aspect)
        private val microBeads = Array(38) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 28461.9123
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.04f + hash(i * 17.13 + 9.2) * 0.92f,
                0.05f + hash(i * 37.81 + 19.4) * 0.90f,
                0.36f + hash(i * 59.37 + 27.8) * 0.88f,
                1.05f + hash(i * 79.29 + 13.5) * 0.35f,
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
            cur?.let { runCatching { it.recycle() } }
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
            curOut?.let { runCatching { it.recycle() } }
            val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBuffer = created
            return created
        }

        private fun drawBaseScene(canvas: Canvas, w: Int, h: Int, tMs: Float) {
            when (config.visualStyle) {
                VideoVisualStyle.FLOWER_PNG -> drawFlowerFrame(canvas, w, h, tMs)
                VideoVisualStyle.VINYL_DISC -> drawVinylFrame(canvas, w, h, tMs)
                VideoVisualStyle.APPLE_PLAYING -> drawApplePlayingFrame(canvas, w, h, tMs)
            }
        }

        override fun draw(canvas: Canvas, tMs: Float) {
            val w = canvas.width
            val h = canvas.height
            if (w <= 0 || h <= 0) return

            val tSec = tMs / 1000f
            val rainActive = config.enableRaindrops && config.rainOpacity > 0.01f
            val snowActive = config.enableSnow && config.snowOpacity > 0.01f
            val useOffscreen = config.enableRipple || rainActive

            if (!useOffscreen) {
                drawBaseScene(canvas, w, h, tMs)
            } else {
                val (buf, bufCanvas) = ensureFxBuffer(w, h)
                drawBaseScene(bufCanvas, w, h, tMs)

                if (config.enableRipple && !rainActive) {
                    drawRippledFrame(canvas, buf, w, h, tSec)
                } else {
                    val baseForRain: Bitmap = if (config.enableRipple) {
                        val out = ensurePixelBuffers(w, h)
                        val outC = Canvas(out)
                        drawRippledFrame(outC, buf, w, h, tSec)
                        out
                    } else {
                        buf
                    }
                    if (rainActive) {
                        drawRealOpticalRain(canvas, baseForRain, w, h, tSec)
                    } else {
                        canvas.drawBitmap(baseForRain, 0f, 0f, null)
                    }
                }
            }

            if (snowActive) {
                drawSnowOverlay(canvas, w, h, tSec)
            }
        }

        private fun drawRippledFrame(canvas: Canvas, src: Bitmap, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val diag = hypot(wf, hf)
            val strength = (0.35f + 0.65f * config.effectIntensity).coerceIn(0.15f, 1.0f)
            val maxAmp = min(wf, hf) * 0.0115f * strength

            var idx = 0
            for (row in 0..meshRows) {
                val ny = row.toFloat() / meshRows
                val baseY = ny * hf
                for (col in 0..meshCols) {
                    val nx = col.toFloat() / meshCols
                    val baseX = nx * wf
                    val edgeWeight = sin(nx * PI).toFloat() * sin(ny * PI).toFloat()
                    var dx = 0f
                    var dy = 0f
                    if (edgeWeight > 0.01f) {
                        for (seed in rippleSeeds) {
                            val ox = seed[0] * wf
                            val oy = seed[1] * hf
                            val period = seed[2]
                            val cycle = ((tSec + seed[3]) % period) / period
                            val vx = baseX - ox
                            val vy = baseY - oy
                            val dist = hypot(vx, vy).coerceAtLeast(1f)
                            val ringRadius = cycle * diag * 0.62f
                            val delta = dist - ringRadius
                            val band = min(wf, hf) * 0.14f
                            val env = exp(-((delta * delta) / (band * band))).toFloat() * (1f - cycle)
                            val wave = sin(delta / (min(wf, hf) * 0.032f) - tSec * 3.8f) * env
                            val push = wave * maxAmp * edgeWeight
                            dx += (vx / dist) * push
                            dy += (vy / dist) * push
                        }
                        dx += sin(ny * 10f + tSec * 1.9f) * maxAmp * 0.24f * edgeWeight
                        dy += cos(nx * 9f + tSec * 1.6f) * maxAmp * 0.24f * edgeWeight
                    }
                    meshVerts[idx++] = (baseX + dx).coerceIn(0f, wf)
                    meshVerts[idx++] = (baseY + dy).coerceIn(0f, hf)
                }
            }

            canvas.drawBitmapMesh(src, meshCols, meshRows, meshVerts, 0, null, 0, meshPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            for (seed in rippleSeeds) {
                val ox = seed[0] * wf
                val oy = seed[1] * hf
                val period = seed[2]
                val cycle = ((tSec + seed[3]) % period) / period
                val r = cycle * diag * 0.56f
                val fade = (1f - cycle) * (1f - cycle) * 0.20f * strength
                if (fade > 0.01f && r > 6f) {
                    ringPaint.strokeWidth = max(1.2f, min(wf, hf) * 0.0026f)
                    ringPaint.color = Gfx.withAlpha(Color.WHITE, fade)
                    canvas.drawCircle(ox, oy, r, ringPaint)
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
            blurMix: Float,
            tintColor: Int = 0,
            tintStrength: Float = 0f,
            inverted: Boolean = false,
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
                val sagWidth = 1f + dy * 0.24f * gravSign
                val rowOff = py * w
                for (px in x0..x1) {
                    val dx = ((px - cx) * invRx) / sagWidth
                    val ang = kotlin.math.atan2(dy, dx)
                    val wobble = 1f +
                        0.10f * cos(2f * ang + p1) +
                        0.07f * sin(3f * ang + p2) +
                        0.04f * cos(5f * ang + p3)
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
                    val edgeAlpha = ((1f - r) / 0.12f).coerceIn(0f, 1f) * opacity
                    if (edgeAlpha <= 0.01f) continue

                    // True Snell's-law convex lens refraction with subtle RGB chromatic dispersion
                    val bend = (1f - nz * 0.35f) * (1.22f + r2 * 0.92f)
                    val dxRef = nx * refractX * bend
                    val dyRef = ny * refractY * bend
                    var rIn = sampleBilinearChannel(src, w, h, px - dxRef * 1.05f, py - dyRef * 1.05f, 16)
                    var gIn = sampleBilinearChannel(src, w, h, px - dxRef, py - dyRef, 8)
                    var bIn = sampleBilinearChannel(src, w, h, px - dxRef * 0.95f, py - dyRef * 0.95f, 0)

                    if (blurSrc != null && blurMix > 0.02f) {
                        val sxB = (px - dxRef).roundToInt().coerceIn(0, w - 1)
                        val syB = (py - dyRef).roundToInt().coerceIn(0, h - 1)
                        val bp = blurSrc[syB * w + sxB]
                        rIn += (((bp ushr 16) and 0xFF) - rIn) * blurMix
                        gIn += (((bp ushr 8) and 0xFF) - gIn) * blurMix
                        bIn += ((bp and 0xFF) - bIn) * blurMix
                    }

                    val luma = (rIn * 0.299f + gIn * 0.587f + bIn * 0.114f) / 255f

                    // 1) Deep dark Total Internal Reflection (TIR) crescent on upper-right shadow side
                    val tirDir = ((-ny * 0.72f * gravSign + nx * 0.55f) + 0.18f).coerceIn(0f, 1f)
                    val tirRim = ((r - 0.34f) / 0.66f).coerceIn(0f, 1f)
                    val darkMult = 1f - tirRim * tirDir * 0.86f

                    // 2) Signature crisp bright inner caustic crescent along lower-left meniscus
                    val cBand = (1f - kotlin.math.abs(r - 0.80f) / 0.22f).coerceIn(0f, 1f)
                    val cArc = (ny * 0.85f * gravSign - nx * 0.38f).coerceIn(0f, 1f)
                    val causticGlint = (cBand * cBand) * (cArc * cArc) * (135f + luma * 145f + glowAmt * 55f)

                    // 3) Razor-sharp Blinn-Phong studio specular pinpoint on upper-left
                    val specDx = nx + 0.36f
                    val specDy = ny + 0.38f * gravSign
                    val specD2 = specDx * specDx + specDy * specDy
                    val spec = if (specD2 < 0.055f) {
                        val s = 1f - specD2 / 0.055f
                        s * s * s * (92f + luma * 155f + glowAmt * 65f)
                    } else 0f

                    // 4) Subtle dark outer contact outline at very edge of dome
                    val outerRim = 1f - ((r - 0.86f) / 0.14f).coerceIn(0f, 1f) * 0.45f

                    var rOutF = rIn * darkMult * outerRim + causticGlint + spec
                    var gOutF = gIn * darkMult * outerRim + causticGlint + spec
                    var bOutF = bIn * darkMult * outerRim + causticGlint + spec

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
                    val specCore = (1f - kotlin.math.abs(nx + 0.56f) / 0.28f).coerceIn(0f, 1f)
                    val spec = (specCore * specCore * specCore) * (48f + luma * 205f + glowAmt * 65f)
                    val rim2Core = (1f - kotlin.math.abs(nx - 0.80f) / 0.18f).coerceIn(0f, 1f)
                    val rim2 = (rim2Core * rim2Core) * (16f + luma * 62f + glowAmt * 25f)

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

        private fun drawRealOpticalRain(canvas: Canvas, baseBmp: Bitmap, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val style = config.rainStyle

            // 6 exact manual controls (all 0.0..1.0 representing 0%..100%)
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

            // Map 0..100% Kecepatan & Ukuran to realistic optical glass physics
            val speedFactor = speedPct * 2.4f
            val sizeFactor = 0.42f + sizePct * 1.18f

            val outBmp = ensurePixelBuffers(w, h)
            baseBmp.getPixels(srcPixels, 0, w, 0, 0, w, h)
            System.arraycopy(srcPixels, 0, dstPixels, 0, srcPixels.size)

            // Wet glass surface condensation veil for Efek Kaca Basah (or high Blur)
            val isWetGlass = style == RainAnimationStyle.KACA_BASAH
            val effectiveBlur = if (isWetGlass) (0.28f + blurAmt * 0.72f).coerceIn(0f, 1f) else blurAmt
            var blurSrcArr: IntArray? = null
            if (effectiveBlur > 0.06f || isWetGlass) {
                val bSmall = runCatching { Gfx.blurred(baseBmp, 4f + effectiveBlur * 16f, keepSize = true) }.getOrNull()
                if (bSmall != null && bSmall.width == w && bSmall.height == h) {
                    if (blurPixels.size != w * h) blurPixels = IntArray(w * h)
                    bSmall.getPixels(blurPixels, 0, w, 0, 0, w, h)
                    blurSrcArr = blurPixels
                    if (bSmall !== baseBmp) runCatching { bSmall.recycle() }
                }
            }

            if (isWetGlass && blurSrcArr != null) {
                val wetMix = (0.16f + effectiveBlur * 0.34f) * opacity
                val mistLift = (8f * opacity * (0.4f + glowAmt * 0.6f)).roundToInt()
                for (k in dstPixels.indices) {
                    val sp = srcPixels[k]
                    val bp = blurSrcArr[k]
                    val sr = (sp ushr 16) and 0xFF
                    val sg = (sp ushr 8) and 0xFF
                    val sb = sp and 0xFF
                    val br = (bp ushr 16) and 0xFF
                    val bg = (bp ushr 8) and 0xFF
                    val bb = bp and 0xFF
                    val mr = (sr + (br - sr) * wetMix + mistLift).roundToInt().coerceIn(0, 255)
                    val mg = (sg + (bg - sg) * wetMix + mistLift).roundToInt().coerceIn(0, 255)
                    val mb = (sb + (bb - sb) * wetMix + mistLift + 2).roundToInt().coerceIn(0, 255)
                    dstPixels[k] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                }
            }

            val refractStrength = when (style) {
                RainAnimationStyle.BUTIRAN_AIR -> 2.65f
                RainAnimationStyle.TETESAN_MENGALIR -> 2.75f
                RainAnimationStyle.KACA_BASAH -> 2.15f
                else -> 2.45f
            }

            // 1. Clinging organic water beads on glass
            val beadRatio = when (style) {
                RainAnimationStyle.HUJAN_DI_KACA -> 0.85f
                RainAnimationStyle.BUTIRAN_AIR -> 1.00f
                RainAnimationStyle.ALIRAN_AIR_KACA -> 0.35f
                RainAnimationStyle.TETESAN_MENGALIR -> 0.45f
                RainAnimationStyle.KACA_BASAH -> 1.00f
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> 0.45f
            }
            val targetBeads = (microBeads.size * intensity * beadRatio).roundToInt().coerceIn(4, microBeads.size)
            for (i in 0 until targetBeads) {
                val b = microBeads[i]
                val bx = b[0] * wf
                val creep = if (speedFactor > 0.02f) (tSec * speedFactor * 0.004f * (i % 3)) % 0.08f else 0f
                val by = ((b[1] + creep) % 0.96f) * hf
                val beadBoost = when (style) {
                    RainAnimationStyle.BUTIRAN_AIR -> 1.28f
                    RainAnimationStyle.KACA_BASAH -> 0.82f
                    else -> 1.0f
                }
                val br = unit * 0.0058f * b[2] * sizeFactor * beadBoost
                refractDropletPixels(
                    src = srcPixels,
                    dst = dstPixels,
                    w = w,
                    h = h,
                    cx = bx,
                    cy = by,
                    rx = br,
                    ry = br * b[3],
                    seedIdx = i + 7,
                    opacity = opacity * 0.92f,
                    glowAmt = glowAmt,
                    refractScale = refractStrength * 0.92f,
                    blurSrc = if (isWetGlass) null else blurSrcArr,
                    blurMix = if (isWetGlass) 0f else effectiveBlur * 0.75f,
                )
            }

            // Extra fine condensation micro-beads for Efek Kaca Basah & Butiran Air
            if (style == RainAnimationStyle.KACA_BASAH || style == RainAnimationStyle.BUTIRAN_AIR) {
                val extraCount = (36 * intensity).roundToInt().coerceIn(8, 36)
                for (i in 0 until extraCount) {
                    val s = snowSeeds[i]
                    val cx = s[0] * wf
                    val cy = s[1] * hf
                    val br = unit * (if (style == RainAnimationStyle.BUTIRAN_AIR) 0.0064f else 0.0042f) * s[3] * sizeFactor
                    refractDropletPixels(
                        src = srcPixels,
                        dst = dstPixels,
                        w = w,
                        h = h,
                        cx = cx,
                        cy = cy,
                        rx = br,
                        ry = br * 1.12f,
                        seedIdx = i + 61,
                        opacity = opacity * 0.88f,
                        glowAmt = glowAmt,
                        refractScale = refractStrength * 0.90f,
                        blurSrc = if (isWetGlass) null else blurSrcArr,
                        blurMix = if (isWetGlass) 0f else effectiveBlur * 0.65f,
                    )
                }
            }

            // 2. Sliding optical droplets & sinuous glass rivulets tailored per preset
            val dropRatio = when (style) {
                RainAnimationStyle.HUJAN_DI_KACA -> 0.82f
                RainAnimationStyle.BUTIRAN_AIR -> 0.25f
                RainAnimationStyle.ALIRAN_AIR_KACA -> 0.95f
                RainAnimationStyle.TETESAN_MENGALIR -> 0.58f
                RainAnimationStyle.KACA_BASAH -> 0.32f
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> 1.00f
            }
            val dropCount = (opticalDrops.size * intensity * dropRatio).roundToInt().coerceIn(2, opticalDrops.size)

            val trailMul = when (style) {
                RainAnimationStyle.HUJAN_DI_KACA -> 1.05f
                RainAnimationStyle.BUTIRAN_AIR -> 0.16f
                RainAnimationStyle.ALIRAN_AIR_KACA -> 1.95f
                RainAnimationStyle.TETESAN_MENGALIR -> 0.72f
                RainAnimationStyle.KACA_BASAH -> 0.50f
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> 2.35f
            }
            val dropSizeBoost = when (style) {
                RainAnimationStyle.TETESAN_MENGALIR -> 1.24f
                RainAnimationStyle.ALIRAN_AIR_KACA -> 0.86f
                RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> 0.82f
                else -> 1.0f
            }

            for (i in 0 until dropCount) {
                val d = opticalDrops[i]
                val baseX = d[0] * wf
                val dropSpeed = d[1]
                val phase = d[2]
                val rScale = d[3]
                val freq = d[4]
                val ampPx = d[5] * unit * (if (style == RainAnimationStyle.ALIRAN_AIR_KACA) 1.45f else 1.20f)
                val trailFrac = d[6] * trailMul

                val uRaw = rainProgress(phase, speedFactor * dropSpeed * 10.5f, tSec, 9.5f)
                val stickSlip = (uRaw + 0.036f * sin(uRaw * 18.8495f + i * 1.9f) + 0.014f * sin(uRaw * 37.699f + i * 3.3f))
                    .coerceIn(0f, 1.05f)
                val yNorm = stickSlip * 1.24f - 0.12f
                val cy = yNorm * hf
                val cx = meanderX(baseX, yNorm, freq, ampPx, i)

                val rx = unit * 0.0102f * rScale * sizeFactor * dropSizeBoost
                val ry = rx * (1.28f + speedPct * 0.35f)
                val trailLen = hf * trailFrac

                // Sinuous optical glass rivulet behind the drop
                if (trailLen >= 6f && style != RainAnimationStyle.BUTIRAN_AIR) {
                    refractWetTrailPixels(
                        src = srcPixels,
                        dst = dstPixels,
                        w = w,
                        h = h,
                        baseX = baseX,
                        headY = cy - ry * 0.42f,
                        trailLen = trailLen,
                        maxHalfW = rx * (if (style == RainAnimationStyle.ALIRAN_AIR_KACA || style == RainAnimationStyle.JEJAK_ALIRAN_HUJAN) 0.54f else 0.44f),
                        freq = freq,
                        ampPx = ampPx,
                        seedIdx = i,
                        opacity = opacity * 0.94f,
                        glowAmt = glowAmt,
                    )
                }

                // Lingering organic micro-beads along the wet trail
                val trailBeads = when (style) {
                    RainAnimationStyle.BUTIRAN_AIR -> 0
                    RainAnimationStyle.JEJAK_ALIRAN_HUJAN -> 5
                    RainAnimationStyle.ALIRAN_AIR_KACA -> 4
                    else -> 3
                }
                for (mb in 1..trailBeads) {
                    val by = cy - (ry + trailLen * (mb * (0.85f / (trailBeads + 1))))
                    if (by in 0f..hf) {
                        val bx = meanderX(baseX, by / hf, freq, ampPx, i)
                        val br = rx * (0.38f - mb * 0.04f).coerceAtLeast(0.18f)
                        refractDropletPixels(
                            src = srcPixels,
                            dst = dstPixels,
                            w = w,
                            h = h,
                            cx = bx,
                            cy = by,
                            rx = br,
                            ry = br * 1.18f,
                            seedIdx = i * 5 + mb,
                            opacity = opacity * (0.84f - mb * 0.10f).coerceAtLeast(0.30f),
                            glowAmt = glowAmt * 0.80f,
                            refractScale = refractStrength * 0.90f,
                            blurSrc = if (isWetGlass) null else blurSrcArr,
                            blurMix = if (isWetGlass) 0f else effectiveBlur * 0.75f,
                        )
                    }
                }

                // Hero gravity-weighted organic water drop
                if (cy in -ry..(hf + ry)) {
                    refractDropletPixels(
                        src = srcPixels,
                        dst = dstPixels,
                        w = w,
                        h = h,
                        cx = cx,
                        cy = cy,
                        rx = rx,
                        ry = ry,
                        seedIdx = i + 17,
                        opacity = opacity,
                        glowAmt = glowAmt,
                        refractScale = refractStrength,
                        blurSrc = if (isWetGlass) null else blurSrcArr,
                        blurMix = if (isWetGlass) 0f else effectiveBlur * 0.75f,
                    )
                }
            }

            outBmp.setPixels(dstPixels, 0, w, 0, 0, w, h)
            canvas.drawBitmap(outBmp, 0f, 0f, null)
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

        private fun drawFlowerFrame(canvas: Canvas, w: Int, h: Int, tMs: Float) {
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

        private fun drawVinylFrame(canvas: Canvas, w: Int, h: Int, tMs: Float) {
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
            if (coverBmp != null) {
                Gfx.drawCrop(canvas, coverBmp, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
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

            // Song title & artist
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = hf * 0.044f
                setShadowLayer(6f, 0f, 2f, 0x66000000)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.030f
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
                val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = hf * 0.056f
                    setShadowLayer(8f, 0f, 3f, 0x77000000)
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

        private fun drawApplePlayingFrame(canvas: Canvas, w: Int, h: Int, tMs: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val tSec = tMs / 1000f
            val rect = RectF(0f, 0f, wf, hf)

            // 1. Vibrant ambient blurred background (Preset / Sampul Blur / Foto)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (config.appleBgMode == AppleBgMode.PRESET || blurredBg == null) {
                bgPaint.shader = LinearGradient(
                    0f,
                    0f,
                    wf * 0.45f,
                    hf,
                    config.applePreset.topColor,
                    config.applePreset.bottomColor,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, bgPaint)
            } else {
                Gfx.drawCrop(canvas, blurredBg, rect, bgPaint)
            }

            val darkPaint = Paint().apply { color = Gfx.withAlpha(Color.BLACK, config.appleBgDarken.coerceIn(0f, 0.85f)) }
            canvas.drawRect(rect, darkPaint)

            // Subtle smooth breathing drift
            val driftY = sin(tSec * 0.7f) * hf * 0.0035f
            val showLyrics = config.showAppleLyrics && syncedLines.isNotEmpty()

            // 2. Iconic dark smoked frosted-glass iOS Now Playing squircle card (matching reference image 2)
            val cardW = wf * 0.835f
            val cardH = if (showLyrics) hf * 0.79f else hf * 0.735f
            val cardL = (wf - cardW) * 0.5f
            val cardT = (hf - cardH) * 0.49f + driftY
            val cardRect = RectF(cardL, cardT, cardL + cardW, cardT + cardH)
            val cardCorner = wf * 0.092f

            // Soft drop shadow behind card
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55000000
                setShadowLayer(wf * 0.045f, 0f, wf * 0.018f, 0x77000000)
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, shadowPaint)

            // Deep dark smoked obsidian glass fill (higher appleCardBlur = richer frosted tint)
            val darkGlassTop = (0.64f + config.appleCardBlur * 0.22f).coerceIn(0.55f, 0.88f)
            val darkGlassBot = (0.76f + config.appleCardBlur * 0.16f).coerceIn(0.68f, 0.94f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardL,
                    cardT,
                    cardL,
                    cardT + cardH,
                    intArrayOf(
                        Gfx.withAlpha(0xFF14151A.toInt(), darkGlassTop),
                        Gfx.withAlpha(0xFF0E0F13.toInt(), darkGlassBot),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardFill)

            // Delicate translucent glass edge sheen
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.2f, wf * 0.0020f)
                color = 0x26FFFFFF
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardStroke)

            // 3. Large full-width rounded square album art sitting cleanly at top of card
            val artPad = cardW * 0.072f
            val artSize = cardW - artPad * 2f
            val artL = cardL + artPad
            val artT = cardT + artPad
            val artRect = RectF(artL, artT, artL + artSize, artT + artSize)
            val artCorner = artSize * 0.055f
            val artClip = Path().apply { addRoundRect(artRect, artCorner, artCorner, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(artClip)
            if (coverBmp != null) {
                Gfx.drawCrop(canvas, coverBmp, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } else {
                canvas.drawRect(artRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coverAccent })
            }
            canvas.restore()

            // 4. Metadata block: muted device/app label ("VALORA"), bold Title + AirPlay icon on right, Artist + Verified Badge
            val devicePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x8AFFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.026f
            }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = wf * 0.044f
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xC8FFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.034f
            }

            val deviceY = artRect.bottom + cardH * 0.042f
            canvas.drawText("VALORA", artL, deviceY, devicePaint)

            val airplaySize = wf * 0.052f
            val titleMaxW = (artSize - airplaySize - wf * 0.03f).coerceAtLeast(100f)
            val titleY = deviceY + wf * 0.046f
            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, titleMaxW), artL, titleY, titlePaint)

            // Iconic AirPlay / Audio Output icon on the right side aligned with title/artist
            val airplayCx = artL + artSize - airplaySize * 0.45f
            val airplayCy = titleY - wf * 0.008f
            drawAirPlayIcon(canvas, airplayCx, airplayCy, airplaySize * 0.50f)

            val appleArtistY = titleY + wf * 0.044f
            val handleText = config.username.trim().removePrefix("@")
            val badgeR = artistPaint.textSize * 0.36f
            val badgeGap = artistPaint.textSize * 0.28f
            val handleReserve = if (handleText.isNotBlank()) artistPaint.measureText(" — $handleText") else 0f
            val badgeReserve = if (config.showVerifiedBadge) badgeR * 2f + badgeGap * 1.2f else 0f
            val maxArtW = (titleMaxW - badgeReserve - handleReserve).coerceAtLeast(80f)
            val drawnAppleArtist = ellipsize(artist, artistPaint, maxArtW)
            canvas.drawText(drawnAppleArtist, artL, appleArtistY, artistPaint)
            var artCursorX = artL + artistPaint.measureText(drawnAppleArtist)
            if (config.showVerifiedBadge && drawnAppleArtist.isNotBlank()) {
                val bx = artCursorX + badgeGap + badgeR
                val by = appleArtistY - artistPaint.textSize * 0.32f
                drawVerifiedBadge(canvas, bx, by, badgeR)
                artCursorX = bx + badgeR
            }
            if (handleText.isNotBlank()) {
                val remW = (artL + artSize - artCursorX).coerceAtLeast(0f)
                if (remW > artistPaint.textSize * 2f) {
                    canvas.drawText(ellipsize(" — $handleText", artistPaint, remW), artCursorX, appleArtistY, artistPaint)
                }
            }

            // Current song timestamp
            val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtMost(songDurationMs.coerceAtLeast(1000L))

            // 5. Optional synced lyrics block right below artist name
            var nextSectionTop = appleArtistY + cardH * 0.046f
            if (showLyrics) {
                val divY = appleArtistY + cardH * 0.018f
                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x20FFFFFF
                    strokeWidth = max(1f, wf * 0.0016f)
                }
                canvas.drawLine(artL, divY, artL + artSize, divY, divPaint)

                val lyricTop = divY + cardH * 0.016f
                val lyricBoxH = cardH * 0.105f
                val activeIdx = findActiveLineIndex(songPosMs)
                val activeText = syncedLines.getOrNull(activeIdx)?.text.orEmpty()
                val nextText = syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()

                val activeLyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = wf * 0.036f
                }
                val nextLyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x6EFFFFFF
                    typeface = lyricFace
                    textSize = wf * 0.027f
                }

                canvas.save()
                canvas.clipRect(artL - 4f, lyricTop - 4f, artL + artSize + 4f, lyricTop + lyricBoxH)
                if (activeText.isNotBlank()) {
                    val activeLayout = buildStaticLayout(activeText, activeLyricPaint, artSize.toInt(), Layout.Alignment.ALIGN_NORMAL)
                    canvas.save()
                    canvas.translate(artL, lyricTop)
                    activeLayout.draw(canvas)
                    canvas.restore()

                    if (nextText.isNotBlank()) {
                        val nextTop = lyricTop + activeLayout.height + cardH * 0.008f
                        if (nextTop < lyricTop + lyricBoxH - wf * 0.018f) {
                            val nextLayout = buildStaticLayout(nextText, nextLyricPaint, artSize.toInt(), Layout.Alignment.ALIGN_NORMAL)
                            canvas.save()
                            canvas.translate(artL, nextTop)
                            nextLayout.draw(canvas)
                            canvas.restore()
                        }
                    }
                }
                canvas.restore()
                nextSectionTop = lyricTop + lyricBoxH + cardH * 0.018f
            }

            // 6. Sleek iOS progress bar with crisp white elapsed fill + small dot thumb & timestamps
            val frac = (songPosMs.toFloat() / songDurationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
            val barY = nextSectionTop
            val barH = max(4f, wf * 0.0082f)
            val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38FFFFFF }
            val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(artL, barY, artL + artSize, barY + barH), barH, barH, barTrack)
            val fillW = (artSize * frac).coerceAtLeast(barH)
            canvas.drawRoundRect(RectF(artL, barY, artL + fillW, barY + barH), barH, barH, barFill)
            canvas.drawCircle(artL + fillW, barY + barH * 0.5f, barH * 0.95f, barFill)

            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x7AFFFFFF
                typeface = uiMed
                textSize = wf * 0.025f
            }
            val timeY = barY + barH + wf * 0.036f
            canvas.drawText(formatTimeMs(songPosMs), artL, timeY, timePaint)
            timePaint.textAlign = Paint.Align.RIGHT
            val remainMs = (songDurationMs - songPosMs).coerceAtLeast(0L)
            canvas.drawText("-${formatTimeMs(remainMs)}", artL + artSize, timeY, timePaint)

            // 7. Iconic iOS transport controls (muted translucent << and >>, bold pure-white || in center)
            val ctrlY = timeY + cardH * (if (showLyrics) 0.068f else 0.088f)
            val pausePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val skipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5CFFFFFF }
            val btnR = wf * 0.036f
            val barW = btnR * 0.38f
            val pauseH = btnR * 1.48f
            canvas.drawRoundRect(
                RectF(wf * 0.5f - barW * 1.55f, ctrlY - pauseH * 0.5f, wf * 0.5f - barW * 0.55f, ctrlY + pauseH * 0.5f),
                barW * 0.32f,
                barW * 0.32f,
                pausePaint,
            )
            canvas.drawRoundRect(
                RectF(wf * 0.5f + barW * 0.55f, ctrlY - pauseH * 0.5f, wf * 0.5f + barW * 1.55f, ctrlY + pauseH * 0.5f),
                barW * 0.32f,
                barW * 0.32f,
                pausePaint,
            )

            drawSkipIcon(canvas, wf * 0.5f - cardW * 0.255f, ctrlY, btnR * 0.96f, forward = false, skipPaint)
            drawSkipIcon(canvas, wf * 0.5f + cardW * 0.255f, ctrlY, btnR * 0.96f, forward = true, skipPaint)

            // 8. Iconic iOS volume slider row at bottom of card (Speaker Low + White Bar & Round Knob + Speaker High)
            val volCenterY = (ctrlY + cardH * (if (showLyrics) 0.072f else 0.095f)).coerceAtMost(cardRect.bottom - cardH * 0.055f)
            val spkR = wf * 0.022f
            val spkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x62FFFFFF }
            drawSpeakerIcon(canvas, artL + spkR * 0.9f, volCenterY, spkR, loud = false, paint = spkPaint)
            drawSpeakerIcon(canvas, artL + artSize - spkR * 1.2f, volCenterY, spkR, loud = true, paint = spkPaint)

            val volL = artL + spkR * 2.8f
            val volR = artL + artSize - spkR * 3.4f
            val volW = (volR - volL).coerceAtLeast(40f)
            val volFrac = 0.42f
            val volBarH = max(4.5f, wf * 0.0095f)
            canvas.drawRoundRect(
                RectF(volL, volCenterY - volBarH * 0.5f, volR, volCenterY + volBarH * 0.5f),
                volBarH,
                volBarH,
                barTrack,
            )
            val knobX = volL + volW * volFrac
            canvas.drawRoundRect(
                RectF(volL, volCenterY - volBarH * 0.5f, knobX, volCenterY + volBarH * 0.5f),
                volBarH,
                volBarH,
                barFill,
            )
            val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                setShadowLayer(wf * 0.012f, 0f, wf * 0.004f, 0x66000000)
            }
            canvas.drawCircle(knobX, volCenterY, wf * 0.028f, knobPaint)
        }

        private fun drawAirPlayIcon(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, r * 0.14f)
                strokeCap = Paint.Cap.ROUND
                color = Color.WHITE
            }
            for (ring in 1..3) {
                val rad = r * (0.34f + ring * 0.22f)
                val oval = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
                canvas.drawArc(oval, 145f, 250f, false, arcPaint)
            }
            val tri = Path().apply {
                moveTo(cx, cy + r * 0.12f)
                lineTo(cx - r * 0.56f, cy + r * 0.96f)
                lineTo(cx + r * 0.56f, cy + r * 0.96f)
                close()
            }
            canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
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
            val bg = blurredBg
            if (bg != null && bg !== coverBmp && bg !== photoBmp) {
                runCatching { bg.recycle() }
            }
            fxBuffer?.let { runCatching { it.recycle() } }
            fxBuffer = null
            fxCanvas = null
            outBuffer?.let { runCatching { it.recycle() } }
            outBuffer = null
            rainBlurBuffer?.let { runCatching { it.recycle() } }
            rainBlurBuffer = null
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
