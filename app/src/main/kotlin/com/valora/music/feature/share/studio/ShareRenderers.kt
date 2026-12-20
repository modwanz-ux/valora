package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

        // Deterministic raindrop tracks (xFrac, speed, phase, radiusScale, driftFreq, trailLen)
        private val slidingDrops = Array(14) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 43758.5453
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.05f + hash(i * 17.31 + 1.7) * 0.90f,
                0.048f + hash(i * 29.73 + 4.3) * 0.072f,
                hash(i * 41.19 + 9.1),
                0.75f + hash(i * 53.47 + 2.9) * 0.85f,
                3.5f + hash(i * 67.83 + 7.4) * 5.0f,
                0.14f + hash(i * 79.13 + 5.2) * 0.24f,
            )
        }

        // Deterministic static glass condensation droplets (xFrac, yFrac, rScale, alpha)
        private val staticDrops = Array(26) { i ->
            fun hash(s: Double): Float {
                val v = sin(s) * 28461.9123
                return (v - floor(v)).toFloat()
            }
            floatArrayOf(
                0.03f + hash(i * 19.13 + 11.2) * 0.94f,
                0.04f + hash(i * 37.91 + 23.4) * 0.92f,
                0.45f + hash(i * 59.37 + 31.8) * 0.95f,
                0.38f + hash(i * 83.29 + 17.5) * 0.45f,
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

            if (config.enableRaindrops) {
                drawRaindropsOverlay(canvas, buf, w, h, tSec)
            }
        }

        private fun drawRippledFrame(canvas: Canvas, src: Bitmap, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val diag = hypot(wf, hf)
            val strength = (0.35f + 0.65f * config.effectIntensity).coerceIn(0.15f, 1.0f)
            val maxAmp = min(wf, hf) * 0.0115f * strength

            // Compute displaced mesh vertices for real optical water ripple
            var idx = 0
            for (row in 0..meshRows) {
                val ny = row.toFloat() / meshRows
                val baseY = ny * hf
                for (col in 0..meshCols) {
                    val nx = col.toFloat() / meshCols
                    val baseX = nx * wf
                    // Keep outer border pinned so there are never black edge gaps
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
                        // Gentle continuous ambient water shimmer
                        dx += sin(ny * 10f + tSec * 1.9f) * maxAmp * 0.24f * edgeWeight
                        dy += cos(nx * 9f + tSec * 1.6f) * maxAmp * 0.24f * edgeWeight
                    }
                    meshVerts[idx++] = (baseX + dx).coerceIn(0f, wf)
                    meshVerts[idx++] = (baseY + dy).coerceIn(0f, hf)
                }
            }

            canvas.drawBitmapMesh(src, meshCols, meshRows, meshVerts, 0, null, 0, meshPaint)

            // Subtle translucent concentric water caustic rings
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

        private fun drawRaindropsOverlay(canvas: Canvas, src: Bitmap, w: Int, h: Int, tSec: Float) {
            val wf = w.toFloat()
            val hf = h.toFloat()
            val unit = min(wf, hf)
            val strength = (0.35f + 0.65f * config.effectIntensity).coerceIn(0.15f, 1.0f)

            val trailBrightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val trailDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }

            // 1. Static clinging micro-droplets on glass
            val staticCount = (staticDrops.size * (0.45f + 0.55f * strength)).roundToInt().coerceIn(8, staticDrops.size)
            for (i in 0 until staticCount) {
                val d = staticDrops[i]
                val dx = d[0] * wf
                val dy = d[1] * hf
                val dr = unit * 0.0038f * d[2] * (0.85f + 0.35f * strength)
                val alpha = d[3] * strength
                drawRefractedDroplet(
                    canvas = canvas,
                    src = src,
                    w = w,
                    h = h,
                    cx = dx,
                    cy = dy,
                    rx = dr,
                    ry = dr * 1.12f,
                    alpha = alpha,
                    highlightPaint = highlightPaint,
                    rimPaint = rimPaint,
                )
            }

            // 2. Sliding hero raindrops with sinuous wet trails (matching reference video)
            val activeCount = (slidingDrops.size * (0.50f + 0.50f * strength)).roundToInt().coerceIn(6, slidingDrops.size)
            val trailPath = Path()
            for (i in 0 until activeCount) {
                val d = slidingDrops[i]
                val baseX = d[0] * wf
                val speed = d[1]
                val phase = d[2]
                val rScale = d[3]
                val driftFreq = d[4]
                val trailFrac = d[5]

                // Slight stick-slip gravity progression so drops feel organic on glass
                val rawP = (phase + tSec * speed) % 1.24f
                val stutter = 0.012f * sin(rawP * 22f + i * 2.1f)
                val yNorm = (rawP + stutter) - 0.12f
                val cy = yNorm * hf
                val wobbleAmp = unit * 0.010f
                val cx = baseX + sin(yNorm * driftFreq * 2f * PI.toFloat() + i * 1.9f) * wobbleAmp

                val rx = unit * 0.0068f * rScale * (0.85f + 0.30f * strength)
                val ry = rx * 1.48f

                // Sinuous wet streak trail behind the sliding raindrop
                val trailLen = hf * trailFrac
                val steps = 16
                trailPath.reset()
                for (s in 0..steps) {
                    val f = s.toFloat() / steps
                    val ty = cy - ry * 0.6f - f * trailLen
                    val tyNorm = ty / hf
                    val tx = baseX + sin(tyNorm * driftFreq * 2f * PI.toFloat() + i * 1.9f) * wobbleAmp
                    if (s == 0) trailPath.moveTo(tx, ty) else trailPath.lineTo(tx, ty)
                }

                val trailW = max(1.2f, rx * 0.42f)
                trailDarkPaint.strokeWidth = trailW * 1.6f
                trailDarkPaint.shader = LinearGradient(
                    cx, cy - ry, cx, cy - ry - trailLen,
                    Gfx.withAlpha(0xFF000000.toInt(), 0.36f * strength),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, trailDarkPaint)

                trailBrightPaint.strokeWidth = trailW * 0.72f
                trailBrightPaint.shader = LinearGradient(
                    cx, cy - ry, cx, cy - ry - trailLen,
                    Gfx.withAlpha(Color.WHITE, 0.42f * strength),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
                canvas.save()
                canvas.translate(-trailW * 0.25f, 0f)
                canvas.drawPath(trailPath, trailBrightPaint)
                canvas.restore()

                // Tiny lingering droplets left along the trail
                for (b in 1..3) {
                    val bf = b * 0.27f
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
                            alpha = (0.72f - b * 0.16f) * strength,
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
                        alpha = 0.92f * strength,
                        highlightPaint = highlightPaint,
                        rimPaint = rimPaint,
                    )
                }
            }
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
            highlightPaint: Paint,
            rimPaint: Paint,
        ) {
            if (rx < 1.2f || alpha <= 0.02f) return

            // Organic teardrop contour (slightly tapered top, plump gravity-weighted bottom)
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

            // Optical lens refraction: sample a slightly offset & zoomed patch of the underlying scene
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

            // Internal caustic brightening near bottom of droplet
            highlightPaint.shader = RadialGradient(
                cx,
                cy + ry * 0.42f,
                max(rx, ry) * 0.95f,
                intArrayOf(
                    Gfx.withAlpha(Color.WHITE, 0.36f * alpha),
                    Gfx.withAlpha(0xFF000000.toInt(), 0.22f * alpha),
                ),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(dropClipPath, highlightPaint)
            highlightPaint.shader = null
            canvas.restore()

            // Crisp dark refraction edge + specular white rim
            rimPaint.strokeWidth = max(1f, rx * 0.16f)
            rimPaint.color = Gfx.withAlpha(0xFF000000.toInt(), 0.48f * alpha)
            canvas.drawPath(dropClipPath, rimPaint)

            rimPaint.strokeWidth = max(0.8f, rx * 0.10f)
            rimPaint.color = Gfx.withAlpha(Color.WHITE, 0.38f * alpha)
            canvas.save()
            canvas.translate(-rx * 0.06f, -ry * 0.06f)
            canvas.drawPath(dropClipPath, rimPaint)
            canvas.restore()

            // Tiny crisp specular highlight glint on top-left
            highlightPaint.color = Gfx.withAlpha(Color.WHITE, 0.78f * alpha)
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

            // Subtle smooth breathing drift (Apple Playing uses smooth motion only)
            val driftY = sin(tSec * 0.7f) * hf * 0.005f

            // 2. Frosted liquid glass player card (centered 9:16)
            val cardW = wf * 0.80f
            val cardH = hf * 0.67f
            val cardL = (wf - cardW) * 0.5f
            val cardT = (hf - cardH) * 0.49f + driftY
            val cardRect = RectF(cardL, cardT, cardL + cardW, cardT + cardH)
            val cardCorner = wf * 0.065f

            val frostAlpha = (0.14f + config.appleCardBlur * 0.28f).coerceIn(0.10f, 0.48f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardL,
                    cardT,
                    cardL,
                    cardT + cardH,
                    intArrayOf(
                        Gfx.withAlpha(Color.WHITE, frostAlpha * 1.15f),
                        Gfx.withAlpha(Color.WHITE, frostAlpha * 0.65f),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardFill)

            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, wf * 0.0025f)
                color = 0x45FFFFFF
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardStroke)

            // Top micro label inside card
            val microPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCFFFFFF.toInt()
                typeface = uiBold
                textSize = wf * 0.025f
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.16f
            }
            canvas.drawText("VALORA", wf * 0.5f, cardT + cardH * 0.062f, microPaint)

            // Large rounded square album art
            val artPad = cardW * 0.085f
            val artSize = cardW - artPad * 2f
            val artL = cardL + artPad
            val artT = cardT + cardH * 0.095f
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

            // Title & artist
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = wf * 0.044f
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xC8FFFFFF.toInt()
                typeface = uiMed
                textSize = wf * 0.032f
            }
            val infoY = artRect.bottom + cardH * 0.068f
            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, artSize), artL, infoY, titlePaint)
            val appleArtistY = infoY + wf * 0.045f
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

            // Live advancing progress bar & timestamps
            val songPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtMost(songDurationMs.coerceAtLeast(1000L))
            val frac = (songPosMs.toFloat() / songDurationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
            val barY = infoY + cardH * 0.095f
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
            val timeY = barY + barH + wf * 0.034f
            canvas.drawText(formatTimeMs(songPosMs), artL, timeY, timePaint)
            timePaint.textAlign = Paint.Align.RIGHT
            val remainMs = (songDurationMs - songPosMs).coerceAtLeast(0L)
            canvas.drawText("-${formatTimeMs(remainMs)}", artL + artSize, timeY, timePaint)

            // Transport controls (Prev, Pause, Next)
            val ctrlY = timeY + cardH * 0.085f
            val ctrlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val btnR = wf * 0.030f
            // Pause bars in center
            val barW = btnR * 0.42f
            val pauseH = btnR * 1.45f
            canvas.drawRoundRect(RectF(wf * 0.5f - barW * 1.55f, ctrlY - pauseH * 0.5f, wf * 0.5f - barW * 0.55f, ctrlY + pauseH * 0.5f), barW * 0.35f, barW * 0.35f, ctrlPaint)
            canvas.drawRoundRect(RectF(wf * 0.5f + barW * 0.55f, ctrlY - pauseH * 0.5f, wf * 0.5f + barW * 1.55f, ctrlY + pauseH * 0.5f), barW * 0.35f, barW * 0.35f, ctrlPaint)

            // Previous & Next triangles
            drawSkipIcon(canvas, wf * 0.5f - cardW * 0.25f, ctrlY, btnR * 0.85f, forward = false, ctrlPaint)
            drawSkipIcon(canvas, wf * 0.5f + cardW * 0.25f, ctrlY, btnR * 0.85f, forward = true, ctrlPaint)

            // Volume bar at bottom of card
            val volY = ctrlY + cardH * 0.095f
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
