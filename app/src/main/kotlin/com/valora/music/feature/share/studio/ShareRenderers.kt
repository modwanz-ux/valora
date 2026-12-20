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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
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
        private val dropClipPath = Path()
        private val dropSrcRect = Rect()
        private val dropDstRect = RectF()
        private val dropBmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Deterministic sliding glass raindrop tracks (xFrac, speed, phase, radiusScale, driftFreq, trailLen)
        private val slidingDrops = Array(18) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 43758.5453
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.04f + hash(i * 17.31 + 1.7) * 0.92f,
                0.052f + hash(i * 29.73 + 4.3) * 0.088f,
                hash(i * 41.19 + 9.1),
                0.72f + hash(i * 53.47 + 2.9) * 0.92f,
                3.2f + hash(i * 67.83 + 7.4) * 5.2f,
                0.14f + hash(i * 79.13 + 5.2) * 0.28f,
            )
        }

        // Deterministic static glass condensation droplets (xFrac, yFrac, rScale, alpha)
        private val staticDrops = Array(32) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 28461.9123
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.03f + hash(i * 19.13 + 11.2) * 0.94f,
                0.04f + hash(i * 37.91 + 23.4) * 0.92f,
                0.40f + hash(i * 59.37 + 31.8) * 1.05f,
                0.35f + hash(i * 83.29 + 17.5) * 0.50f,
            )
        }

        // Deterministic falling rain streaks across 3 parallax depth planes (xFrac, phase, speed, depth, lengthFactor)
        private val fallingStreaks = Array(68) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 51823.7311
                return (v - floor(v)).toFloat()
            }
            val depth = hash(i * 11.73 + 3.1) // 0=far, 1=near
            floatArrayOf(
                hash(i * 23.41 + 6.7) * 1.18f - 0.09f,
                hash(i * 31.89 + 2.4),
                0.55f + depth * 1.15f + hash(i * 47.13 + 8.9) * 0.25f,
                depth,
                0.70f + depth * 0.90f + hash(i * 59.27 + 4.5) * 0.45f,
            )
        }

        // Deterministic atmospheric bokeh rain orbs (xFrac, phase, speed, rScale, alpha, driftPhase)
        private val bokehOrbs = Array(20) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 63149.2817
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.04f + hash(i * 13.57 + 4.8) * 0.92f,
                hash(i * 29.13 + 7.2),
                0.045f + hash(i * 43.71 + 1.9) * 0.075f,
                0.55f + hash(i * 61.39 + 5.6) * 1.25f,
                0.18f + hash(i * 73.81 + 3.4) * 0.28f,
                hash(i * 89.23 + 9.5) * 6.28f,
            )
        }

        // 3 staggered ripple centers (xFrac, yFrac, periodSec, phaseOffset)
        private val rippleSeeds = arrayOf(
            floatArrayOf(0.28f, 0.50f, 3.8f, 0.0f),
            floatArrayOf(0.68f, 0.42f, 4.5f, 1.4f),
            floatArrayOf(0.48f, 0.68f, 5.1f, 2.7f),
        )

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

            val useFx = config.enableRipple || config.enableRaindrops
            if (!useFx) {
                drawBaseScene(canvas, w, h, tMs)
                return
            }

            val tSec = tMs / 1000f
            val (buf, bufCanvas) = ensureFxBuffer(w, h)
            drawBaseScene(bufCanvas, w, h, tMs)

            if (config.enableRipple) {
                drawRippledFrame(canvas, buf, w, h, tSec)
            } else {
                canvas.drawBitmap(buf, 0f, 0f, null)
            }

            if (config.enableRaindrops && config.rainOpacity > 0.01f) {
                drawRaindropsOverlay(canvas, buf, w, h, tSec)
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
                val fade = (1f - cycle) * (1f - cycle) * 0.22f * strength
                if (fade > 0.01f && r > 6f) {
                    ringPaint.strokeWidth = max(1.2f, min(wf, hf) * 0.0028f)
                    ringPaint.color = Gfx.withAlpha(Color.WHITE, fade)
                    canvas.drawCircle(ox, oy, r, ringPaint)

                    if (r > min(wf, hf) * 0.05f) {
                        ringPaint.strokeWidth = max(1f, min(wf, hf) * 0.0016f)
                        ringPaint.color = Gfx.withAlpha(Color.WHITE, fade * 0.55f)
                        canvas.drawCircle(ox, oy, r * 0.84f, ringPaint)
                    }
                }
            }
        }

        private fun rainAccentColor(): Int =
            if (config.visualStyle == VideoVisualStyle.FLOWER_PNG) config.flower.glowColor else coverAccent

        /** Seamless time progression supporting exact Loop mode or continuous natural flow. */
        private fun rainProgress(phase: Float, speed: Float, tSec: Float, span: Float): Float {
            return if (config.rainLoop) {
                val clipSec = (config.clipLengthMs(songDurationMs) / 1000f).coerceAtLeast(5f)
                val cycles = max(1, (clipSec * speed / span).roundToInt())
                val u = (phase + (tSec / clipSec) * cycles) % 1f
                if (u < 0f) u + 1f else u
            } else {
                val u = (phase + tSec * speed / span) % 1f
                if (u < 0f) u + 1f else u
            }
        }

        private fun drawRaindropsOverlay(canvas: Canvas, src: Bitmap, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val intensity = (0.35f + 0.65f * config.effectIntensity).coerceIn(0.15f, 1.0f)
            val speed = config.rainSpeed.coerceIn(0.2f, 2.5f)
            val blurAmt = config.rainBlur.coerceIn(0f, 1f)
            val motionBlurAmt = config.rainMotionBlur.coerceIn(0f, 1f)
            val opacity = (config.rainOpacity.coerceIn(0f, 1f) * intensity).coerceIn(0f, 1f)
            val glowAmt = config.rainGlow.coerceIn(0f, 1f)
            val accent = rainAccentColor()

            val drawGlass = config.rainStyle == RainAnimationStyle.GLASS_SLIDE || config.rainStyle == RainAnimationStyle.CINEMATIC_STORM
            val drawStreaks = config.rainStyle == RainAnimationStyle.FALLING_RAIN || config.rainStyle == RainAnimationStyle.CINEMATIC_STORM
            val drawBokeh = config.rainStyle == RainAnimationStyle.BOKEH_DRIZZLE || config.rainStyle == RainAnimationStyle.CINEMATIC_STORM

            // Soft out-of-focus bokeh droplets layer
            if (drawBokeh) {
                drawBokehRainLayer(canvas, wf, hf, unit, tSec, speed, blurAmt, opacity, glowAmt, accent)
            }

            // Wind-driven falling rain streaks with directional motion blur & splash ripples
            if (drawStreaks) {
                val streakOpacity = if (config.rainStyle == RainAnimationStyle.CINEMATIC_STORM) opacity * 0.85f else opacity
                drawFallingStreaksLayer(canvas, wf, hf, unit, tSec, speed, blurAmt, motionBlurAmt, streakOpacity, glowAmt, accent)
            }

            // Realistic glass condensation + sinuous sliding refracting Hero raindrops
            if (drawGlass) {
                val glassOpacity = if (config.rainStyle == RainAnimationStyle.CINEMATIC_STORM) opacity * 0.90f else opacity
                drawGlassDropsLayer(canvas, src, w, h, wf, hf, unit, tSec, speed, blurAmt, motionBlurAmt, glassOpacity, glowAmt, accent)
            }
        }

        private fun drawBokehRainLayer(
            canvas: Canvas,
            wf: Float,
            hf: Float,
            unit: Float,
            tSec: Float,
            speed: Float,
            blurAmt: Float,
            opacity: Float,
            glowAmt: Float,
            accent: Int,
        ) {
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val blurRadius = unit * (0.004f + blurAmt * 0.022f)
            if (blurRadius > 0.8f) {
                orbPaint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }
            val count = (bokehOrbs.size * (0.55f + 0.45f * opacity)).roundToInt().coerceIn(8, bokehOrbs.size)
            for (i in 0 until count) {
                val d = bokehOrbs[i]
                val u = rainProgress(d[1], speed * d[2] * 14f, tSec, 12f)
                val cy = (u * 1.24f - 0.12f) * hf
                val cx = d[0] * wf + sin(u * 2f * PI.toFloat() + d[5]) * unit * 0.025f
                val r = unit * (0.012f + d[3] * 0.026f) * (0.75f + 0.70f * blurAmt)
                val fade = sin(u * PI).toFloat().coerceIn(0f, 1f)
                val alpha = d[4] * opacity * fade * (0.65f + 0.90f * glowAmt)
                if (alpha <= 0.01f) continue

                orbPaint.shader = RadialGradient(
                    cx,
                    cy,
                    r,
                    intArrayOf(
                        Gfx.withAlpha(Color.WHITE, (alpha * 0.80f).coerceIn(0f, 0.9f)),
                        Gfx.withAlpha(accent, (alpha * 0.42f).coerceIn(0f, 0.7f)),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx, cy, r, orbPaint)
            }
            orbPaint.shader = null
            orbPaint.maskFilter = null
        }

        private fun drawFallingStreaksLayer(
            canvas: Canvas,
            wf: Float,
            hf: Float,
            unit: Float,
            tSec: Float,
            speed: Float,
            blurAmt: Float,
            motionBlurAmt: Float,
            opacity: Float,
            glowAmt: Float,
            accent: Int,
        ) {
            val windSlope = 0.18f // subtle wind tilt (~10 degrees)
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val blurPx = unit * blurAmt * 0.009f
            if (blurPx > 0.7f) {
                streakPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
            if (glowAmt > 0.05f) {
                glowPaint.maskFilter = BlurMaskFilter(max(1.5f, unit * (0.005f + glowAmt * 0.014f)), BlurMaskFilter.Blur.NORMAL)
            }

            val splashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }

            for (i in fallingStreaks.indices) {
                val d = fallingStreaks[i]
                val depth = d[3] // 0=far, 1=near
                val u = rainProgress(d[1], speed * d[2], tSec, 1.35f)
                val headY = (u * 1.28f - 0.14f) * hf
                val headX = d[0] * wf + headY * windSlope

                val baseLen = hf * (0.032f + depth * 0.070f) * d[4]
                val len = baseLen * (0.45f + motionBlurAmt * 1.85f)
                val tailY = headY - len
                val tailX = headX - len * windSlope

                val alpha = ((0.18f + depth * 0.46f) * opacity).coerceIn(0f, 0.92f)
                val strokeW = max(1f, unit * (0.0011f + depth * 0.0026f) * (1f + blurAmt * 0.45f))

                if (glowAmt > 0.05f && depth > 0.45f) {
                    glowPaint.strokeWidth = strokeW * (2.6f + glowAmt * 2.2f)
                    glowPaint.shader = LinearGradient(
                        headX, headY, tailX, tailY,
                        Gfx.withAlpha(accent, (alpha * glowAmt * 0.55f).coerceIn(0f, 0.65f)),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawLine(headX, headY, tailX, tailY, glowPaint)
                }

                streakPaint.strokeWidth = strokeW
                streakPaint.shader = LinearGradient(
                    headX, headY, tailX, tailY,
                    Gfx.withAlpha(Color.WHITE, alpha),
                    Gfx.withAlpha(Color.WHITE, 0f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawLine(headX, headY, tailX, tailY, streakPaint)

                // Micro-splash ring when near-plane streaks reach the bottom edge
                if (depth > 0.72f && u in 0.84f..0.98f) {
                    val sf = ((u - 0.84f) / 0.14f).coerceIn(0f, 1f)
                    val sr = unit * (0.006f + sf * 0.026f)
                    val sx = (d[0] * wf + hf * 0.96f * windSlope).coerceIn(0f, wf)
                    val sy = hf * (0.88f + (i % 5) * 0.02f)
                    splashPaint.strokeWidth = max(1f, unit * 0.0015f)
                    splashPaint.color = Gfx.withAlpha(Color.WHITE, (1f - sf) * opacity * 0.38f)
                    canvas.drawOval(RectF(sx - sr, sy - sr * 0.32f, sx + sr, sy + sr * 0.32f), splashPaint)
                }
            }
            streakPaint.shader = null
            streakPaint.maskFilter = null
            glowPaint.shader = null
            glowPaint.maskFilter = null
        }

        private fun drawGlassDropsLayer(
            canvas: Canvas,
            src: Bitmap,
            w: Int,
            h: Int,
            wf: Float,
            hf: Float,
            unit: Float,
            tSec: Float,
            speed: Float,
            blurAmt: Float,
            motionBlurAmt: Float,
            opacity: Float,
            glowAmt: Float,
            accent: Int,
        ) {
            val trailBrightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val trailDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            if (glowAmt > 0.04f) {
                glowPaint.maskFilter = BlurMaskFilter(max(2f, unit * (0.006f + glowAmt * 0.018f)), BlurMaskFilter.Blur.NORMAL)
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            val blurMask = if (blurAmt > 0.08f) {
                BlurMaskFilter(max(0.8f, unit * blurAmt * 0.007f), BlurMaskFilter.Blur.NORMAL)
            } else null

            // 1. Static clinging micro-droplets on glass
            val staticCount = (staticDrops.size * (0.45f + 0.55f * opacity)).roundToInt().coerceIn(8, staticDrops.size)
            for (i in 0 until staticCount) {
                val d = staticDrops[i]
                val dx = d[0] * wf
                val dy = d[1] * hf
                val dr = unit * 0.0038f * d[2] * (0.85f + 0.30f * opacity)
                val alpha = d[3] * opacity
                drawRefractedDroplet(
                    canvas = canvas,
                    src = src,
                    w = w,
                    h = h,
                    cx = dx,
                    cy = dy,
                    rx = dr,
                    ry = dr * 1.14f,
                    alpha = alpha,
                    glowAmt = glowAmt * 0.6f,
                    accent = accent,
                    blurMask = blurMask,
                    glowPaint = glowPaint,
                    highlightPaint = highlightPaint,
                    rimPaint = rimPaint,
                )
            }

            // 2. Sliding hero raindrops with sinuous wet trails & motion blur smear
            val activeCount = (slidingDrops.size * (0.50f + 0.50f * opacity)).roundToInt().coerceIn(6, slidingDrops.size)
            val trailPath = Path()
            for (i in 0 until activeCount) {
                val d = slidingDrops[i]
                val baseX = d[0] * wf
                val dropSpeed = d[1]
                val phase = d[2]
                val rScale = d[3]
                val driftFreq = d[4]
                val trailFrac = d[5]

                val u = rainProgress(phase, speed * dropSpeed * 12f, tSec, 11f)
                val stutter = 0.011f * sin(u * 22f + i * 2.1f)
                val yNorm = (u * 1.24f + stutter) - 0.12f
                val cy = yNorm * hf
                val wobbleAmp = unit * 0.011f
                val cx = baseX + sin(yNorm * driftFreq * 2f * PI.toFloat() + i * 1.9f) * wobbleAmp

                val rx = unit * 0.0072f * rScale * (0.85f + 0.25f * opacity)
                val ry = rx * (1.42f + motionBlurAmt * 0.42f)

                // Sinuous wet streak trail scaled by Motion Blur
                val trailLen = hf * trailFrac * (0.45f + motionBlurAmt * 1.35f)
                val steps = 16
                trailPath.reset()
                for (s in 0..steps) {
                    val f = s.toFloat() / steps
                    val ty = cy - ry * 0.55f - f * trailLen
                    val tx = baseX + sin((ty / hf) * driftFreq * 2f * PI.toFloat() + i * 1.9f) * wobbleAmp
                    if (s == 0) trailPath.moveTo(tx, ty) else trailPath.lineTo(tx, ty)
                }

                val trailW = max(1.2f, rx * (0.36f + motionBlurAmt * 0.20f))
                trailDarkPaint.maskFilter = blurMask
                trailDarkPaint.strokeWidth = trailW * 1.7f
                trailDarkPaint.shader = LinearGradient(
                    cx, cy - ry, cx, cy - ry - trailLen,
                    Gfx.withAlpha(0xFF000000.toInt(), 0.36f * opacity),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, trailDarkPaint)

                trailBrightPaint.maskFilter = blurMask
                trailBrightPaint.strokeWidth = trailW * 0.78f
                trailBrightPaint.shader = LinearGradient(
                    cx, cy - ry, cx, cy - ry - trailLen,
                    Gfx.withAlpha(Color.WHITE, 0.46f * opacity),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.save()
                canvas.translate(-trailW * 0.24f, 0f)
                canvas.drawPath(trailPath, trailBrightPaint)
                canvas.restore()

                // Lingering micro-beads along the wet trail
                for (b in 1..3) {
                    val bf = b * 0.26f
                    val by = cy - ry - bf * trailLen
                    if (by in 0f..hf) {
                        val bx = baseX + sin((by / hf) * driftFreq * 2f * PI.toFloat() + i * 1.9f) * wobbleAmp
                        val br = rx * (0.34f - b * 0.05f)
                        drawRefractedDroplet(
                            canvas = canvas,
                            src = src,
                            w = w,
                            h = h,
                            cx = bx,
                            cy = by,
                            rx = br,
                            ry = br * 1.18f,
                            alpha = (0.76f - b * 0.16f) * opacity,
                            glowAmt = glowAmt * 0.45f,
                            accent = accent,
                            blurMask = blurMask,
                            glowPaint = glowPaint,
                            highlightPaint = highlightPaint,
                            rimPaint = rimPaint,
                        )
                    }
                }

                // Hero refracting teardrop head
                if (cy in -ry..(hf + ry)) {
                    drawRefractedDroplet(
                        canvas = canvas,
                        src = src,
                        w = w,
                        h = h,
                        cx = cx,
                        cy = cy,
                        rx = rx,
                        ry = ry,
                        alpha = 0.94f * opacity,
                        glowAmt = glowAmt,
                        accent = accent,
                        blurMask = blurMask,
                        glowPaint = glowPaint,
                        highlightPaint = highlightPaint,
                        rimPaint = rimPaint,
                    )
                }
            }
            trailDarkPaint.shader = null
            trailDarkPaint.maskFilter = null
            trailBrightPaint.shader = null
            trailBrightPaint.maskFilter = null
            glowPaint.maskFilter = null
        }

        private fun drawRefractedDroplet(
            canvas: Canvas,
            src: Bitmap,
            w: Int,
            h: Int,
            cx: Float,
            cy: Float,
            rx: Float,
            ry: Float,
            alpha: Float,
            glowAmt: Float,
            accent: Int,
            blurMask: BlurMaskFilter?,
            glowPaint: Paint,
            highlightPaint: Paint,
            rimPaint: Paint,
        ) {
            if (rx < 1.2f || alpha <= 0.02f) return

            // Soft backlit glow halo tinted by flower/cover accent
            if (glowAmt > 0.04f) {
                glowPaint.color = Gfx.withAlpha(accent, (0.34f * glowAmt * alpha).coerceIn(0f, 0.72f))
                canvas.drawCircle(cx, cy, max(rx, ry) * (1.28f + glowAmt * 0.45f), glowPaint)
            }

            // Organic teardrop contour
            dropClipPath.reset()
            dropClipPath.moveTo(cx, cy - ry)
            dropClipPath.cubicTo(
                cx + rx * 0.85f, cy - ry * 0.45f,
                cx + rx * 1.12f, cy + ry * 0.35f,
                cx, cy + ry,
            )
            dropClipPath.cubicTo(
                cx - rx * 1.12f, cy + ry * 0.35f,
                cx - rx * 0.85f, cy - ry * 0.45f,
                cx, cy - ry,
            )
            dropClipPath.close()

            // Optical lens refraction sampling
            val sampleRx = (rx * 1.75f).roundToInt().coerceAtLeast(2)
            val sampleRy = (ry * 1.75f).roundToInt().coerceAtLeast(2)
            val offY = (ry * 0.55f).roundToInt()
            val sl = (cx.roundToInt() - sampleRx).coerceIn(0, w - 1)
            val st = (cy.roundToInt() - sampleRy - offY).coerceIn(0, h - 1)
            val srRect = (cx.roundToInt() + sampleRx).coerceIn(sl + 1, w)
            val sb = (cy.roundToInt() + sampleRy - offY).coerceIn(st + 1, h)
            dropSrcRect.set(sl, st, srRect, sb)
            dropDstRect.set(cx - rx * 1.05f, cy - ry * 1.05f, cx + rx * 1.05f, cy + ry * 1.05f)

            canvas.save()
            canvas.clipPath(dropClipPath)
            dropBmpPaint.alpha = (255 * alpha.coerceIn(0f, 1f)).roundToInt()
            canvas.drawBitmap(src, dropSrcRect, dropDstRect, dropBmpPaint)

            highlightPaint.shader = RadialGradient(
                cx,
                cy + ry * 0.42f,
                max(rx, ry) * 0.95f,
                intArrayOf(
                    Gfx.withAlpha(Color.WHITE, 0.38f * alpha),
                    Gfx.withAlpha(0xFF000000.toInt(), 0.24f * alpha),
                ),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(dropClipPath, highlightPaint)
            highlightPaint.shader = null
            canvas.restore()

            // Crisp dark refraction edge + bright white specular rim
            rimPaint.maskFilter = blurMask
            rimPaint.strokeWidth = max(1f, rx * 0.16f)
            rimPaint.color = Gfx.withAlpha(0xFF000000.toInt(), 0.48f * alpha)
            canvas.drawPath(dropClipPath, rimPaint)

            rimPaint.strokeWidth = max(0.8f, rx * 0.10f)
            rimPaint.color = Gfx.withAlpha(Color.WHITE, (0.40f + 0.28f * glowAmt) * alpha)
            canvas.save()
            canvas.translate(-rx * 0.06f, -ry * 0.06f)
            canvas.drawPath(dropClipPath, rimPaint)
            canvas.restore()
            rimPaint.maskFilter = null

            // Specular highlight glint on upper-left curve
            highlightPaint.color = Gfx.withAlpha(Color.WHITE, (0.80f + 0.16f * glowAmt).coerceAtMost(1f) * alpha)
            canvas.drawCircle(cx - rx * 0.28f, cy - ry * 0.22f, max(1f, rx * 0.22f), highlightPaint)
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

            // 1. Background (Preset / Sampul Blur / Foto)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (config.appleBgMode == AppleBgMode.PRESET || blurredBg == null) {
                bgPaint.shader = LinearGradient(
                    0f,
                    0f,
                    wf * 0.4f,
                    hf,
                    config.applePreset.topColor,
                    config.applePreset.bottomColor,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, bgPaint)
            } else {
                Gfx.drawCrop(canvas, blurredBg, rect, bgPaint)
            }

            // Darken overlay
            val darkPaint = Paint().apply { color = Gfx.withAlpha(Color.BLACK, config.appleBgDarken.coerceIn(0f, 0.85f)) }
            canvas.drawRect(rect, darkPaint)

            // Subtle smooth breathing drift
            val driftY = sin(tSec * 0.7f) * hf * 0.004f
            val showLyrics = config.showAppleLyrics && syncedLines.isNotEmpty()

            // 2. Frosted liquid glass player card (9:16) with balanced room for synced lyrics
            val cardW = wf * 0.82f
            val cardH = if (showLyrics) hf * 0.75f else hf * 0.67f
            val cardL = (wf - cardW) * 0.5f
            val cardT = (hf - cardH) * (if (showLyrics) 0.46f else 0.49f) + driftY
            val cardRect = RectF(cardL, cardT, cardL + cardW, cardT + cardH)
            val cardCorner = wf * 0.068f

            val frostAlpha = (0.14f + config.appleCardBlur * 0.28f).coerceIn(0.10f, 0.48f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardL,
                    cardT,
                    cardL,
                    cardT + cardH,
                    intArrayOf(
                        Gfx.withAlpha(Color.WHITE, frostAlpha * 1.18f),
                        Gfx.withAlpha(Color.WHITE, frostAlpha * 0.62f),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardFill)

            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, wf * 0.0025f)
                color = 0x4AFFFFFF
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardStroke)

            // Top micro label inside card
            val microPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xD0FFFFFF.toInt()
                typeface = uiBold
                textSize = wf * 0.024f
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.18f
            }
            canvas.drawText("VALORA", wf * 0.5f, cardT + cardH * 0.052f, microPaint)

            // Rounded square album art
            val artPad = cardW * (if (showLyrics) 0.105f else 0.085f)
            val artSize = cardW - artPad * 2f
            val artL = cardL + artPad
            val artT = cardT + cardH * (if (showLyrics) 0.078f else 0.095f)
            val artRect = RectF(artL, artT, artL + artSize, artT + artSize)
            val artCorner = artSize * 0.075f
            val artClip = Path().apply { addRoundRect(artRect, artCorner, artCorner, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(artClip)
            if (coverBmp != null) {
                Gfx.drawCrop(canvas, coverBmp, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } else {
                canvas.drawRect(artRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coverAccent })
            }
            canvas.restore()

            // Title & artist + blue verified badge
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = wf * 0.043f
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCFFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.031f
            }
            val infoY = artRect.bottom + cardH * (if (showLyrics) 0.052f else 0.068f)
            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, artSize), artL, infoY, titlePaint)
            val appleArtistY = infoY + wf * 0.042f
            val badgeR = artistPaint.textSize * 0.40f
            val badgeGap = artistPaint.textSize * 0.30f
            val maxArtW = if (config.showVerifiedBadge) (artSize - badgeR * 2f - badgeGap).coerceAtLeast(80f) else artSize
            val drawnAppleArtist = ellipsize(artist, artistPaint, maxArtW)
            canvas.drawText(drawnAppleArtist, artL, appleArtistY, artistPaint)
            if (config.showVerifiedBadge && drawnAppleArtist.isNotBlank()) {
                val bx = artL + artistPaint.measureText(drawnAppleArtist) + badgeGap + badgeR
                val by = appleArtistY - artistPaint.textSize * 0.33f
                drawVerifiedBadge(canvas, bx, by, badgeR)
            }

            // Current song timestamp
            val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtMost(songDurationMs.coerceAtLeast(1000L))

            // Professional synced lyrics block right below the artist name
            var nextSectionTop = infoY + cardH * 0.095f
            if (showLyrics) {
                val divY = appleArtistY + cardH * 0.022f
                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x26FFFFFF
                    strokeWidth = max(1f, wf * 0.0018f)
                }
                canvas.drawLine(artL, divY, artL + artSize, divY, divPaint)

                val lyricTop = divY + cardH * 0.020f
                val lyricBoxH = cardH * 0.125f
                val activeIdx = findActiveLineIndex(songPosMs)
                val activeText = syncedLines.getOrNull(activeIdx)?.text.orEmpty()
                val nextText = syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()

                val activeLyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = wf * 0.041f
                    setShadowLayer(10f, 0f, 2f, 0x55000000)
                }
                val nextLyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x76FFFFFF
                    typeface = lyricFace
                    textSize = wf * 0.030f
                }

                canvas.save()
                canvas.clipRect(artL - 4f, lyricTop - 6f, artL + artSize + 4f, lyricTop + lyricBoxH)
                if (activeText.isNotBlank()) {
                    val activeLayout = buildStaticLayout(activeText, activeLyricPaint, artSize.toInt(), Layout.Alignment.ALIGN_NORMAL)
                    canvas.save()
                    canvas.translate(artL, lyricTop)
                    activeLayout.draw(canvas)
                    canvas.restore()

                    if (nextText.isNotBlank()) {
                        val nextTop = lyricTop + activeLayout.height + cardH * 0.012f
                        if (nextTop < lyricTop + lyricBoxH - wf * 0.020f) {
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

            // Live advancing progress bar & timestamps
            val frac = (songPosMs.toFloat() / songDurationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
            val barY = nextSectionTop
            val barH = max(4f, wf * 0.0085f)
            val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x45FFFFFF }
            val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(artL, barY, artL + artSize, barY + barH), barH, barH, barTrack)
            canvas.drawRoundRect(RectF(artL, barY, artL + artSize * frac, barY + barH), barH, barH, barFill)

            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.024f
            }
            val timeY = barY + barH + wf * 0.032f
            canvas.drawText(formatTimeMs(songPosMs), artL, timeY, timePaint)
            timePaint.textAlign = Paint.Align.RIGHT
            val remainMs = (songDurationMs - songPosMs).coerceAtLeast(0L)
            canvas.drawText("-${formatTimeMs(remainMs)}", artL + artSize, timeY, timePaint)

            // Transport controls (Prev, Pause, Next)
            val ctrlY = timeY + cardH * (if (showLyrics) 0.064f else 0.085f)
            val ctrlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val btnR = wf * 0.029f
            val barW = btnR * 0.42f
            val pauseH = btnR * 1.45f
            canvas.drawRoundRect(RectF(wf * 0.5f - barW * 1.55f, ctrlY - pauseH * 0.5f, wf * 0.5f - barW * 0.55f, ctrlY + pauseH * 0.5f), barW * 0.35f, barW * 0.35f, ctrlPaint)
            canvas.drawRoundRect(RectF(wf * 0.5f + barW * 0.55f, ctrlY - pauseH * 0.5f, wf * 0.5f + barW * 1.55f, ctrlY + pauseH * 0.5f), barW * 0.35f, barW * 0.35f, ctrlPaint)

            drawSkipIcon(canvas, wf * 0.5f - cardW * 0.25f, ctrlY, btnR * 0.85f, forward = false, ctrlPaint)
            drawSkipIcon(canvas, wf * 0.5f + cardW * 0.25f, ctrlY, btnR * 0.85f, forward = true, ctrlPaint)

            // Volume bar at bottom of card
            val volY = ctrlY + cardH * (if (showLyrics) 0.064f else 0.095f)
            val volPad = artSize * 0.08f
            val volW = artSize - volPad * 2f
            val volL = artL + volPad
            canvas.drawRoundRect(RectF(volL, volY, volL + volW, volY + barH), barH, barH, barTrack)
            canvas.drawRoundRect(RectF(volL, volY, volL + volW * 0.72f, volY + barH), barH, barH, barFill)

            // Footer watermark below card
            drawWatermarkFooter(canvas, wf, hf, leftX = wf * 0.5f, centeredBrand = true)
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
