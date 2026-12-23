package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.max

/**
 * Typography & Reference-1 Lyrics Engine renderer for Anime Cinematic mode:
 * - Soft dark text-side readability scrim so lyrics stay crystal-clear over bright bokeh/custom backgrounds.
 * - Powered by [StudioLyricsEngine] (VALORA Reference 1 karaoke sweep + critically-damped scroll glide).
 * - Thread-isolated engine instance via [ThreadLocal] so live preview and background MP4 export never collide.
 * - Fixed, non-jumping artist/title footer & subtle accent hairline below the lyrics viewport.
 */
internal object VideoTemplateRenderer {

    private val threadEngine = object : ThreadLocal<StudioLyricsEngine>() {
        override fun initialValue(): StudioLyricsEngine = StudioLyricsEngine()
    }

    fun drawAnimeCinematicTypography(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        syncedLines: List<SyncedLyricLine>,
        uiBold: Typeface,
        uiMed: Typeface,
        lyricFace: Typeface,
        drawVerifiedBadge: (Canvas, Float, Float, Float) -> Unit,
    ) {
        val textRight = config.textSide == VideoTextSide.RIGHT
        val clipStartMs = if (config.fullSong) 0L else config.startMs
        val songPosMs = clipStartMs + tMs.toLong()

        // Soft readability scrim behind text column (ensures clean contrast without looking like a box)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = if (textRight) {
                LinearGradient(
                    wf * 0.36f, 0f, wf, 0f,
                    intArrayOf(0x00000000, 0x4A05070D, 0x7A05070D),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP,
                )
            } else {
                LinearGradient(
                    wf * 0.64f, 0f, 0f, 0f,
                    intArrayOf(0x00000000, 0x4A05070D, 0x7A05070D),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
        }
        canvas.drawRect(0f, 0f, wf, hf, scrimPaint)

        val textX = if (textRight) wf * 0.49f else wf * 0.075f
        val maxW = (wf * 0.44f).coerceAtLeast(140f)
        val accentColor = config.animeStyle.rimColor
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

        // Reference 1 Lyrics Engine viewport (exact 32% focal anchor, 13%/86% soft edge fade)
        val effectiveLines = if (syncedLines.isNotEmpty()) {
            syncedLines
        } else {
            listOf(SyncedLyricLine(title.ifBlank { "VALORA" }, clipStartMs, clipStartMs + 60_000L))
        }
        val lyricsLeft = textX + config.lyricsOffsetX * wf
        val lyricsTop = hf * 0.13f + config.lyricsOffsetY * hf
        val lyricsBottom = hf * 0.695f + config.lyricsOffsetY * hf

        val engine = threadEngine.get() ?: StudioLyricsEngine().also { threadEngine.set(it) }
        engine.draw(
            canvas = canvas,
            lines = effectiveLines,
            songPosMs = songPosMs,
            left = lyricsLeft,
            top = lyricsTop,
            maxWidth = maxW,
            bottom = lyricsBottom,
            textSizePx = hf * 0.054f,
            typeface = lyricFace,
            alignment = Layout.Alignment.ALIGN_NORMAL,
            anchorFrac = 0.32f,
            topFadeFrac = 0.13f,
            bottomFadeFrac = 0.86f,
            shadowRadiusPx = hf * 0.012f,
            preset = LyricAnimations.byId(config.lyricAnimationId),
        )

        // Rock-solid, non-jumping Artist & Song Title footer with independent manual positioning
        val artistX = textX + config.artistOffsetX * wf
        val artistBaseY = hf * 0.772f + config.artistOffsetY * hf
        val lineY = artistBaseY - hf * 0.057f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gfx.withAlpha(accentColor, 0.55f)
            strokeCap = Paint.Cap.ROUND
            strokeWidth = max(2.2f, hf * 0.0038f)
        }
        canvas.drawLine(artistX, lineY, artistX + wf * 0.036f, lineY, barPaint)

        val artistStr = artist.ifBlank { "VALORA" }
        val artistPaint = TextPaint(sharpFlags).apply {
            color = 0xF5FFFFFF.toInt()
            typeface = uiBold
            textSize = hf * 0.032f
            setShadowLayer(5f, 0f, 1.8f, 0x99000000.toInt())
        }
        val artistEllip = ellipsize(artistStr, artistPaint, maxW * 0.84f)
        canvas.drawText(artistEllip, artistX, artistBaseY, artistPaint)

        if (config.showVerifiedBadge) {
            val artistW = artistPaint.measureText(artistEllip)
            val badgeR = hf * 0.012f
            drawVerifiedBadge(canvas, artistX + artistW + badgeR * 1.6f, artistBaseY - badgeR * 0.65f, badgeR)
        }

        val titleX = textX + config.titleOffsetX * wf
        val titleY = hf * 0.772f + hf * 0.042f + config.titleOffsetY * hf
        val titlePaint = TextPaint(sharpFlags).apply {
            color = 0xB8DCEEFF.toInt()
            typeface = uiMed
            textSize = hf * 0.025f
            setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
        }
        val titleEllip = ellipsize(title.ifBlank { "VALORA" }, titlePaint, maxW)
        canvas.drawText(titleEllip, titleX, titleY, titlePaint)

        // Optional @username / watermark
        val handle = config.username.trim().removePrefix("@")
        if (handle.isNotEmpty() || config.showWatermark) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x88FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.022f
                letterSpacing = 0.05f
            }
            val label = if (handle.isNotEmpty()) "@$handle" else "VALORA"
            canvas.drawText(label, textX, hf * 0.935f, footerPaint)
        }
    }

    private fun ellipsize(text: String, paint: TextPaint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) end--
        return text.substring(0, end).trimEnd() + "…"
    }
}
