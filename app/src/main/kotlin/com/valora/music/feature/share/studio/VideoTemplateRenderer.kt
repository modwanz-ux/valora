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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * High-craft procedural 16:9 renderer for the 8 Music-to-Video Templates.
 * Split cleanly into Pass 1 (Backdrop + Visual Elements -> receives VFX Studio layers)
 * and Pass 2 (Razor-sharp Foreground Typography with smooth synced lyric transitions).
 */
internal object VideoTemplateRenderer {

    private val bokehSeeds = Array(36) { i ->
        fun h(s: Double): Float {
            val v = sin(s) * 43758.5453123
            return (v - floor(v)).toFloat()
        }
        floatArrayOf(h(i * 17.3 + 2.1), h(i * 39.7 + 8.4), h(i * 67.1 + 4.9), h(i * 91.3 + 11.2))
    }

    // =========================================================================
    // PASS 1: CINEMATIC BACKDROP & VISUAL ELEMENTS (UNDER VFX)
    // =========================================================================
    fun drawTemplateBackdrop(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tMs: Float,
        config: MusicVideoConfig,
        coverBmp: Bitmap?,
        blurredBg: Bitmap?,
        coverAccent: Int,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val tSec = tMs / 1000f
        val textRight = config.textSide == VideoTextSide.RIGHT
        val visualCx = if (textRight) wf * 0.27f else wf * 0.73f
        val visualCy = hf * 0.50f

        when (config.videoTemplate) {
            VideoTemplatePreset.FLOWER_AESTHETIC -> {
                drawGradientBg(canvas, wf, hf, 0xFF05060A.toInt(), 0xFF140D08.toInt())
                drawRadialGlow(canvas, visualCx, visualCy, hf * 0.85f, config.flower.glowColor, 0.24f)
                drawSoftStars(canvas, wf, hf, tSec, 0xFFFFE6C2.toInt(), 0.42f)
                val angle = if (config.rotateFlower) (tSec * 9f) % 360f else 0f
                val waveDx = sin(tSec * 1.1f) * wf * 0.010f
                val waveDy = cos(tSec * 1.35f) * hf * 0.014f
                ShareRenderers.drawFlower(context, canvas, visualCx + waveDx, visualCy + waveDy, hf * 0.36f, config.flower, angle, tSec)
            }

            VideoTemplatePreset.ANIME_CINEMATIC -> {
                // Inspired directly by reference video: moody rainy cyan-teal night street + anime silhouette
                drawGradientBg(canvas, wf, hf, 0xFF040C14.toInt(), 0xFF0A1D29.toInt())
                // Moody atmospheric rainy street bokeh & glowing cyan traffic/street lamps
                val lampX = if (textRight) wf * 0.16f else wf * 0.84f
                val lamp2X = if (textRight) wf * 0.32f else wf * 0.68f
                val polePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x5508141E
                    strokeWidth = max(2f, wf * 0.004f)
                }
                canvas.drawLine(lampX, hf * 0.18f, lampX, hf * 0.95f, polePaint)
                canvas.drawLine(lamp2X, hf * 0.24f, lamp2X, hf * 0.95f, polePaint)

                // Cyan traffic / street lamp glow (signature look from reference)
                val pulse = 0.88f + 0.12f * sin(tSec * 1.4f)
                drawRadialGlow(canvas, lampX, hf * 0.28f, hf * 0.42f, 0xFF1CC8FF.toInt(), 0.38f * pulse)
                drawRadialGlow(canvas, lampX, hf * 0.28f, hf * 0.12f, 0xFFA6F2FF.toInt(), 0.65f * pulse)
                drawRadialGlow(canvas, lamp2X, hf * 0.36f, hf * 0.34f, 0xFF0FA0D8.toInt(), 0.26f)
                // Distant warm amber car headlights bokeh on left/right horizon
                val carX = if (textRight) wf * 0.84f else wf * 0.16f
                drawRadialGlow(canvas, carX, hf * 0.68f, hf * 0.18f, 0xFFFF9B48.toInt(), 0.22f)
                drawRadialGlow(canvas, carX + wf * 0.04f, hf * 0.69f, hf * 0.08f, 0xFFFFE0A8.toInt(), 0.28f)

                // Subtle rain mist horizon
                val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, hf * 0.58f, 0f, hf, Color.TRANSPARENT, 0x88030A10.toInt(), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, hf * 0.58f, wf, hf, mistPaint)

                // Stylized anime character silhouette looking upward into the cyan rain glow
                drawAnimeSilhouette(canvas, wf, hf, tSec, onLeft = textRight)
            }

            VideoTemplatePreset.MINIMALIST_DARK -> {
                drawGradientBg(canvas, wf, hf, 0xFF07080B.toInt(), 0xFF101218.toInt())
                // Subtle architectural studio frame & soft album accent vignette
                drawRadialGlow(canvas, visualCx, visualCy, hf * 0.72f, coverAccent, 0.14f)
                val frameRect = RectF(wf * 0.045f, hf * 0.075f, wf * 0.955f, hf * 0.925f)
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.2f, hf * 0.0018f)
                    color = 0x26FFFFFF
                }
                canvas.drawRoundRect(frameRect, hf * 0.025f, hf * 0.025f, framePaint)

                // Clean square minimalist album cover on visual side
                val artS = hf * 0.44f
                val artRect = RectF(visualCx - artS * 0.5f, visualCy - artS * 0.5f, visualCx + artS * 0.5f, visualCy + artS * 0.5f)
                drawRoundedCover(canvas, coverBmp, coverAccent, artRect, artS * 0.06f)
                val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.2f, hf * 0.002f)
                    color = 0x38FFFFFF
                }
                canvas.drawRoundRect(artRect, artS * 0.06f, artS * 0.06f, borderP)
            }

            VideoTemplatePreset.BLUE_DREAM -> {
                drawGradientBg(canvas, wf, hf, 0xFF040B1F.toInt(), 0xFF0E2B5C.toInt())
                // Dreamy drifting blue-violet light orbs
                val drift = sin(tSec * 0.65f) * wf * 0.04f
                drawRadialGlow(canvas, wf * 0.25f + drift, hf * 0.25f, hf * 0.68f, 0xFF3898FF.toInt(), 0.34f)
                drawRadialGlow(canvas, wf * 0.78f - drift, hf * 0.74f, hf * 0.72f, 0xFF6B52FF.toInt(), 0.28f)
                drawRadialGlow(canvas, visualCx, visualCy, hf * 0.52f, 0xFF7CD8FF.toInt(), 0.30f)
                drawSoftStars(canvas, wf, hf, tSec, 0xFFC2E8FF.toInt(), 0.55f)

                // Soft glowing circular album cover floating gently
                val bobY = sin(tSec * 1.2f) * hf * 0.012f
                val artR = hf * 0.24f
                val artRect = RectF(visualCx - artR, visualCy - artR + bobY, visualCx + artR, visualCy + artR + bobY)
                drawCircularCover(canvas, coverBmp, coverAccent, artRect)
                val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, hf * 0.004f)
                    color = 0x66A8E4FF
                }
                canvas.drawCircle(visualCx, visualCy + bobY, artR * 1.07f, ringP)
            }

            VideoTemplatePreset.ROMANTIC -> {
                drawGradientBg(canvas, wf, hf, 0xFF1A0913.toInt(), 0xFF3A1429.toInt())
                drawRadialGlow(canvas, visualCx, visualCy, hf * 0.80f, 0xFFFF7EB3.toInt(), 0.28f)
                drawRadialGlow(canvas, wf - visualCx, hf * 0.24f, hf * 0.60f, 0xFFFFC288.toInt(), 0.16f)
                drawSoftStars(canvas, wf, hf, tSec, 0xFFFFD6E8.toInt(), 0.45f)
                val angle = if (config.rotateFlower) (tSec * 7f) % 360f else 0f
                val bobY = sin(tSec * 1.05f) * hf * 0.015f
                ShareRenderers.drawFlower(context, canvas, visualCx, visualCy + bobY, hf * 0.36f, FlowerStyle.PINK_PEONY, angle, tSec)
            }

            VideoTemplatePreset.NATURE_AESTHETIC -> {
                // Cinematic night sky + soft full moon + layered mountain silhouettes + valley mist
                drawGradientBg(canvas, wf, hf, 0xFF07161E.toInt(), 0xFF16383B.toInt())
                drawSoftStars(canvas, wf, hf * 0.58f, tSec, 0xFFE6FFF4.toInt(), 0.52f)
                val moonX = if (textRight) wf * 0.24f else wf * 0.76f
                val moonY = hf * 0.28f
                val moonR = hf * 0.095f
                drawRadialGlow(canvas, moonX, moonY, moonR * 4.5f, 0xFFB8F2DC.toInt(), 0.30f)
                canvas.drawCircle(moonX, moonY, moonR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2FFF8.toInt() })
                drawMountainLayer(canvas, wf, hf, baseFrac = 0.66f, ampFrac = 0.16f, phase = 0.4f, color = 0xFF0E292B.toInt())
                drawMountainLayer(canvas, wf, hf, baseFrac = 0.76f, ampFrac = 0.12f, phase = 2.1f, color = 0xFF081B1D.toInt())
                drawMountainLayer(canvas, wf, hf, baseFrac = 0.86f, ampFrac = 0.08f, phase = 4.0f, color = 0xFF040F11.toInt())
                // Valley mist
                val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, hf * 0.62f, 0f, hf, Color.TRANSPARENT, 0x6688D4C2, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, hf * 0.62f, wf, hf, mist)
            }

            VideoTemplatePreset.NEON_GLOW -> {
                drawGradientBg(canvas, wf, hf, 0xFF0B0518.toInt(), 0xFF1B0930.toInt())
                drawRadialGlow(canvas, wf * 0.22f, hf * 0.32f, hf * 0.65f, 0xFFFF28C8.toInt(), 0.32f)
                drawRadialGlow(canvas, wf * 0.78f, hf * 0.68f, hf * 0.65f, 0xFF00E5FF.toInt(), 0.30f)
                // Subtle perspective neon grid along bottom third
                val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x2600E5FF
                    strokeWidth = max(1f, hf * 0.0018f)
                }
                val horizonY = hf * 0.72f
                for (row in 0..6) {
                    val y = horizonY + (row * row) * (hf * 0.0075f)
                    if (y < hf) canvas.drawLine(0f, y, wf, y, gridP)
                }
                for (col in -5..5) {
                    canvas.drawLine(wf * 0.5f + col * wf * 0.055f, horizonY, wf * 0.5f + col * wf * 0.18f, hf, gridP)
                }
                // Glowing neon album frame on visual side
                val artS = hf * 0.44f
                val artRect = RectF(visualCx - artS * 0.5f, visualCy - artS * 0.5f, visualCx + artS * 0.5f, visualCy + artS * 0.5f)
                val neonRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, hf * 0.006f)
                    shader = LinearGradient(artRect.left, artRect.top, artRect.right, artRect.bottom, 0xFFFF38D8.toInt(), 0xFF00F0FF.toInt(), Shader.TileMode.CLAMP)
                }
                canvas.drawRoundRect(artRect, artS * 0.08f, artS * 0.08f, neonRing)
                drawRoundedCover(canvas, coverBmp, coverAccent, artRect, artS * 0.08f)
            }

            VideoTemplatePreset.ELEGANT_LYRICS -> {
                // Dark blurred album cover backdrop + warm gold vignette + classic editorial frame
                val rect = RectF(0f, 0f, wf, hf)
                if (blurredBg != null && !blurredBg.isRecycled) {
                    Gfx.drawCrop(canvas, blurredBg, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.drawRect(rect, Paint().apply { color = 0xAA0A0908.toInt() })
                } else {
                    drawGradientBg(canvas, wf, hf, 0xFF16130F.toInt(), 0xFF0A0908.toInt())
                }
                drawRadialGlow(canvas, wf * 0.5f, hf * 0.5f, hf * 0.90f, 0xFFE8C88C.toInt(), 0.14f)
                val padX = wf * 0.06f
                val padY = hf * 0.09f
                val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.4f, hf * 0.002f)
                    color = 0x48F2D29B
                }
                canvas.drawRect(padX, padY, wf - padX, hf - padY, frame)
                // Small elegant cover thumbnail on visual side
                val artS = hf * 0.36f
                val artRect = RectF(visualCx - artS * 0.5f, visualCy - artS * 0.5f, visualCx + artS * 0.5f, visualCy + artS * 0.5f)
                drawRoundedCover(canvas, coverBmp, coverAccent, artRect, artS * 0.04f)
                canvas.drawRoundRect(artRect, artS * 0.04f, artS * 0.04f, frame)
            }

            VideoTemplatePreset.CUSTOM -> Unit
        }
    }

    // =========================================================================
    // PASS 2: CRISP FOREGROUND TYPOGRAPHY & SMOOTH SYNCED LYRIC TRANSITIONS
    // =========================================================================
    fun drawTemplateTypography(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        uiBold: Typeface,
        uiMed: Typeface,
        lyricFace: Typeface,
        drawVerifiedBadge: (Canvas, Float, Float, Float) -> Unit,
    ) {
        val tSec = tMs / 1000f
        val songPosMs = (if (config.fullSong) 0L else config.startMs) + tMs.toLong()
        val activeIdx = findActiveLineIndex(syncedLines, songPosMs)
        val activeLine = syncedLines.getOrNull(activeIdx)
        val activeText = activeLine?.text.orEmpty()
        val nextText = syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()

        // Smooth transition progress within the active lyric line (fade-in + slight slide-up)
        val elapsedInLineMs = if (activeLine != null) (songPosMs - activeLine.startMs).coerceAtLeast(0L) else 1000L
        val lineDurMs = if (activeLine != null) (activeLine.endMs - activeLine.startMs).coerceAtLeast(1200L) else 3000L
        val enterFrac = (elapsedInLineMs / 360f).coerceIn(0f, 1f)
        val smoothEnter = enterFrac * enterFrac * (3f - 2f * enterFrac)
        val slideUpOffset = (1f - smoothEnter) * hf * 0.022f

        val textRight = config.textSide == VideoTextSide.RIGHT
        val blockX = if (textRight) wf * 0.49f else wf * 0.075f
        val blockW = (wf * 0.44f).toInt().coerceAtLeast(140)
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

        if (config.videoTemplate == VideoTemplatePreset.ANIME_CINEMATIC) {
            // Reference-matched Anime Cinematic layout:
            // Quote mark `"` -> progressive word-by-word glowing lyrics -> Artist + "- Song Title" underneath
            val quoteY = hf * 0.44f
            val quotePaint = TextPaint(sharpFlags).apply {
                color = Gfx.withAlpha(0xFFC2F0FF.toInt(), 0.72f * smoothEnter)
                typeface = uiBold
                textSize = hf * 0.072f
                setShadowLayer(8f, 0f, 0f, 0x8838D8FF.toInt())
            }
            canvas.drawText("\"", blockX, quoteY, quotePaint)

            if (activeText.isNotBlank()) {
                // Progressive word-by-word reveal matching reference video
                val words = activeText.split(" ").filter { it.isNotBlank() }
                val revealFrac = (elapsedInLineMs.toFloat() / (lineDurMs * 0.72f).coerceAtLeast(700f)).coerceIn(0.15f, 1f)
                val visibleCount = max(1, (words.size * revealFrac + 0.5f).toInt().coerceAtMost(words.size))
                val revealedText = words.take(visibleCount).joinToString(" ")

                val lyricPaint = TextPaint(sharpFlags).apply {
                    color = Gfx.withAlpha(Color.WHITE, (0.25f + 0.75f * smoothEnter))
                    typeface = lyricFace
                    textSize = hf * 0.058f
                    setShadowLayer(12f, 0f, 2f, 0xAA10A8E8.toInt())
                }
                val layout = buildStaticLayout(revealedText, lyricPaint, blockW, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(blockX, quoteY + hf * 0.022f + slideUpOffset)
                layout.draw(canvas)
                canvas.restore()
            }

            // Artist + "- Title" credit directly below lyric block (exact reference placement)
            val metaY = hf * 0.76f
            val artistPaint = TextPaint(sharpFlags).apply {
                color = 0xE6FFFFFF.toInt()
                typeface = uiBold
                textSize = hf * 0.032f
                setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
            }
            val titleSubPaint = TextPaint(sharpFlags).apply {
                color = 0xB8C8E8F8.toInt()
                typeface = uiMed
                textSize = hf * 0.029f
                setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
            }
            val drawnArtist = ellipsize(artist.ifBlank { "VALORA" }, artistPaint, blockW.toFloat() * 0.85f)
            canvas.drawText(drawnArtist, blockX, metaY, artistPaint)
            if (config.showVerifiedBadge && drawnArtist.isNotBlank()) {
                val badgeR = artistPaint.textSize * 0.36f
                drawVerifiedBadge(canvas, blockX + artistPaint.measureText(drawnArtist) + badgeR * 1.6f, metaY - artistPaint.textSize * 0.32f, badgeR)
            }
            canvas.drawText(ellipsize("- ${title.ifBlank { "Music Video" }}", titleSubPaint, blockW.toFloat()), blockX, metaY + hf * 0.044f, titleSubPaint)
        } else {
            // Editorial & Cinematic layouts for Presets 1, 3, 4, 5, 6, 7, 8
            val accent = config.videoTemplate.accentColor
            val isNeon = config.videoTemplate == VideoTemplatePreset.NEON_GLOW
            val isElegant = config.videoTemplate == VideoTemplatePreset.ELEGANT_LYRICS

            val titlePaint = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                typeface = uiBold
                textSize = hf * 0.046f
                setShadowLayer(if (isNeon) 14f else 6f, 0f, 2f, if (isNeon) Gfx.withAlpha(accent, 0.85f) else 0x99000000.toInt())
            }
            val artistPaint = TextPaint(sharpFlags).apply {
                color = if (isElegant) 0xE8F2D29B.toInt() else 0xD8FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.031f
                setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
            }

            val titleY = hf * 0.32f
            canvas.drawText(ellipsize(title.ifBlank { "VALORA" }, titlePaint, blockW.toFloat()), blockX, titleY, titlePaint)

            val artistY = titleY + hf * 0.046f
            val drawnArtist = ellipsize(artist, artistPaint, blockW.toFloat() * 0.78f)
            canvas.drawText(drawnArtist, blockX, artistY, artistPaint)
            if (config.showVerifiedBadge && drawnArtist.isNotBlank()) {
                val badgeR = artistPaint.textSize * 0.38f
                drawVerifiedBadge(canvas, blockX + artistPaint.measureText(drawnArtist) + badgeR * 1.6f, artistY - artistPaint.textSize * 0.32f, badgeR)
            }

            // Thin accent divider line under metadata
            val divY = artistY + hf * 0.026f
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Gfx.withAlpha(accent, 0.65f)
                strokeWidth = max(2f, hf * 0.003f)
            }
            canvas.drawLine(blockX, divY, blockX + wf * 0.08f, divY, divPaint)

            if (activeText.isNotBlank()) {
                val lyricPaint = TextPaint(sharpFlags).apply {
                    color = Gfx.withAlpha(Color.WHITE, (0.20f + 0.80f * smoothEnter))
                    typeface = lyricFace
                    textSize = hf * (if (isElegant) 0.056f else 0.058f)
                    setShadowLayer(
                        if (isNeon) 16f else 7f,
                        0f,
                        2f,
                        if (isNeon) Gfx.withAlpha(0xFF00E5FF.toInt(), 0.85f) else 0xAA000000.toInt(),
                    )
                }
                val layout = buildStaticLayout(activeText, lyricPaint, blockW, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(blockX, divY + hf * 0.042f + slideUpOffset)
                layout.draw(canvas)
                canvas.restore()

                if (nextText.isNotBlank()) {
                    val nextPaint = TextPaint(sharpFlags).apply {
                        color = Gfx.withAlpha(Color.WHITE, 0.42f)
                        typeface = lyricFace
                        textSize = hf * 0.035f
                    }
                    val nextLayout = buildStaticLayout(nextText, nextPaint, blockW, Layout.Alignment.ALIGN_NORMAL)
                    canvas.save()
                    canvas.translate(blockX, divY + hf * 0.042f + layout.height + hf * 0.026f)
                    nextLayout.draw(canvas)
                    canvas.restore()
                }
            }

            // Minimalist Dark & Neon Glow sleek progress bar
            if (config.videoTemplate == VideoTemplatePreset.MINIMALIST_DARK || isNeon) {
                val barY = hf * 0.84f
                val barW = blockW.toFloat() * 0.82f
                val prog = (songPosMs.toFloat() / songDurationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x33FFFFFF
                    strokeWidth = max(3f, hf * 0.005f)
                    strokeCap = Paint.Cap.ROUND
                }
                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = max(3f, hf * 0.005f)
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(blockX, barY, blockX + barW, barY, trackP)
                canvas.drawLine(blockX, barY, blockX + barW * prog, barY, fillP)
            }
        }

        // Optional username & optional watermark (never forced)
        val footerY = hf * 0.942f
        val handle = config.username.trim().removePrefix("@")
        if (handle.isNotEmpty()) {
            val uPaint = TextPaint(sharpFlags).apply {
                color = 0xB8FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.026f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("@$handle", wf * 0.94f, footerY, uPaint)
        }
        if (config.showWatermark) {
            val wPaint = TextPaint(sharpFlags).apply {
                color = 0xAAFFFFFF.toInt()
                typeface = uiBold
                textSize = hf * 0.025f
                letterSpacing = 0.08f
            }
            canvas.drawText("VALORA", wf * 0.06f, footerY, wPaint)
        }
    }

    // =========================================================================
    // PROCEDURAL ARTWORK HELPERS
    // =========================================================================
    private fun drawGradientBg(canvas: Canvas, wf: Float, hf: Float, top: Int, bot: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, wf, hf, top, bot, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, wf, hf, p)
    }

    private fun drawRadialGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, alpha: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius.coerceAtLeast(10f),
                intArrayOf(Gfx.withAlpha(color, alpha), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, radius, p)
    }

    private fun drawSoftStars(canvas: Canvas, wf: Float, hf: Float, tSec: Float, color: Int, maxAlpha: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (s in bokehSeeds) {
            val a = maxAlpha * (0.30f + 0.70f * (0.5f + 0.5f * sin(tSec * (1.1f + s[2] * 2.1f) + s[3] * 10f)))
            p.color = Gfx.withAlpha(color, a)
            val r = max(1.2f, hf * (0.0014f + s[2] * 0.0026f))
            canvas.drawCircle(s[0] * wf, s[1] * hf, r, p)
        }
    }

    private fun drawMountainLayer(canvas: Canvas, wf: Float, hf: Float, baseFrac: Float, ampFrac: Float, phase: Float, color: Int) {
        val path = Path().apply {
            moveTo(0f, hf)
            val steps = 36
            for (i in 0..steps) {
                val u = i / steps.toFloat()
                val x = u * wf
                val ridge = sin(u * 5.2f + phase) * 0.55f + sin(u * 11.4f + phase * 1.7f) * 0.30f + cos(u * 19.0f + phase) * 0.15f
                val y = hf * (baseFrac - ridge * ampFrac * 0.5f)
                lineTo(x, y)
            }
            lineTo(wf, hf)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    /** Stylized rainy-night anime side-profile silhouette with soft cyan rim lighting (inspired by reference video). */
    private fun drawAnimeSilhouette(canvas: Canvas, wf: Float, hf: Float, tSec: Float, onLeft: Boolean) {
        val breathe = sin(tSec * 1.1f) * hf * 0.006f
        val cx = if (onLeft) wf * 0.25f else wf * 0.75f
        val baseY = hf * 1.02f + breathe
        val scale = hf * 0.00105f
        val dir = if (onLeft) 1f else -1f

        canvas.save()
        canvas.translate(cx, baseY)
        canvas.scale(dir * scale, scale)

        // Cyan rim halo behind head & shoulders
        drawRadialGlow(canvas, 30f, -430f, 340f, 0xFF34D4FF.toInt(), 0.24f)

        // Shoulders & hooded jacket silhouette
        val body = Path().apply {
            moveTo(-260f, 20f)
            cubicTo(-240f, -150f, -150f, -240f, -65f, -265f)
            lineTo(55f, -260f)
            cubicTo(155f, -225f, 230f, -135f, 250f, 20f)
            close()
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(-180f, -260f, 180f, 0f, 0xFF0A1B26.toInt(), 0xFF173848.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawPath(body, bodyPaint)

        // Neck & side-profile face looking gently upward
        val head = Path().apply {
            moveTo(-42f, -255f)
            lineTo(-36f, -335f)
            cubicTo(-135f, -365f, -165f, -490f, -95f, -575f)
            cubicTo(-15f, -655f, 115f, -625f, 145f, -515f)
            cubicTo(162f, -460f, 152f, -415f, 128f, -385f)
            lineTo(138f, -362f) // nose bridge
            lineTo(116f, -346f) // lips
            cubicTo(98f, -322f, 65f, -315f, 36f, -322f)
            lineTo(42f, -252f)
            close()
        }
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(-140f, -600f, 150f, -320f, 0xFF0E2432.toInt(), 0xFF3C8AA6.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawPath(head, headPaint)

        // Layered windswept anime hair tufts catching cyan moonlight
        val hair = Path().apply {
            moveTo(-125f, -470f)
            cubicTo(-175f, -545f, -105f, -665f, 15f, -665f)
            cubicTo(120f, -665f, 185f, -580f, 165f, -485f)
            lineTo(125f, -518f)
            lineTo(145f, -445f)
            lineTo(92f, -475f)
            lineTo(75f, -405f)
            lineTo(35f, -458f)
            cubicTo(-20f, -445f, -70f, -405f, -95f, -365f)
            cubicTo(-125f, -395f, -145f, -430f, -125f, -470f)
            close()
        }
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(-120f, -640f, 160f, -420f, 0xFF142E3D.toInt(), 0xFF7BE8FF.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawPath(hair, hairPaint)

        // Bright cyan rim-light stroke along face/hair contour
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = 0xAA8CF0FF.toInt()
        }
        canvas.drawPath(head, rimPaint)
        canvas.restore()
    }

    private fun drawRoundedCover(canvas: Canvas, coverBmp: Bitmap?, fallbackColor: Int, rect: RectF, radius: Float) {
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        if (coverBmp != null && !coverBmp.isRecycled) {
            Gfx.drawCrop(canvas, coverBmp, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fallbackColor })
        }
        canvas.restore()
    }

    private fun drawCircularCover(canvas: Canvas, coverBmp: Bitmap?, fallbackColor: Int, rect: RectF) {
        val clip = Path().apply { addOval(rect, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        if (coverBmp != null && !coverBmp.isRecycled) {
            Gfx.drawCrop(canvas, coverBmp, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawOval(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fallbackColor })
        }
        canvas.restore()
    }

    private fun findActiveLineIndex(lines: List<SyncedLyricLine>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var best = 0
        for (i in lines.indices) {
            if (lines[i].startMs <= posMs) best = i else break
        }
        return best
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
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(false)
            .build()
}
