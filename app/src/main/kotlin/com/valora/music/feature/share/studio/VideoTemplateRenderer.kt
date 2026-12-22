package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.max

/**
 * Focused typography renderer for Anime Cinematic mode using lightweight Soft Cinematic Crossfade
 * with bounded StaticLayout caching (zero per-frame regex/layout churn).
 */
internal object VideoTemplateRenderer {

    private val layoutCacheLock = Any()
    private val layoutCache = object : LinkedHashMap<String, StaticLayout>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StaticLayout>?): Boolean = size > 24
    }

    private fun cachedLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val w = width.coerceAtLeast(1)
        val key = "${paint.textSize.toInt()}|$w|${paint.typeface.hashCode()}|$text"
        synchronized(layoutCacheLock) {
            return layoutCache.getOrPut(key) {
                StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(paint), w)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.16f)
                    .setIncludePad(false)
                    .build()
            }
        }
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
        val activeIdx = findActiveIndex(syncedLines, songPosMs)
        val activeLine = syncedLines.getOrNull(activeIdx)
        val prevText = syncedLines.getOrNull(activeIdx - 1)?.text?.trim().orEmpty()
        val currentText = activeLine?.text?.trim()?.takeIf { it.isNotBlank() } ?: title.ifBlank { "VALORA" }
        val nextText = syncedLines.getOrNull(activeIdx + 1)?.text?.trim().orEmpty()

        val lineStartMs = activeLine?.startMs ?: clipStartMs
        val elapsedMs = (songPosMs - lineStartMs).coerceAtLeast(0L).toFloat()
        val crossfadeMs = 460f
        val u = (elapsedMs / crossfadeMs).coerceIn(0f, 1f)
        val ease = u * u * (3f - 2f * u)

        val textX = if (textRight) wf * 0.50f else wf * 0.085f
        val maxW = (wf * 0.43f).toInt().coerceAtLeast(120)
        val accentColor = config.animeStyle.rimColor
        val shadowAccent = config.animeStyle.accentColor
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

        // Subtle glowing quote mark `“` above lyrics
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gfx.withAlpha(accentColor, 0.72f)
            typeface = uiBold
            textSize = hf * 0.068f
            setShadowLayer(hf * 0.012f, 0f, 0f, Gfx.withAlpha(shadowAccent, 0.55f))
        }
        canvas.drawText("“", textX, hf * 0.415f, quotePaint)

        // Soft Cinematic Crossfade lyrics
        val lyricTemplate = TextPaint(sharpFlags).apply {
            color = Color.WHITE
            typeface = lyricFace
            textSize = hf * 0.056f
            letterSpacing = 0.015f
        }
        val lyricTopY = hf * 0.455f
        val driftPx = hf * 0.014f

        // 1. Outgoing previous lyric softly dissolves upward
        if (activeIdx > 0 && u < 0.995f && prevText.isNotBlank()) {
            val outAlpha = ((1f - ease) * (1f - ease)).coerceIn(0f, 1f)
            if (outAlpha > 0.01f) {
                val prevLayout = cachedLayout(prevText, lyricTemplate, maxW)
                prevLayout.paint.color = Gfx.withAlpha(Color.WHITE, outAlpha)
                prevLayout.paint.setShadowLayer(hf * 0.018f, 0f, hf * 0.004f, Gfx.withAlpha(shadowAccent, 0.55f * outAlpha))
                canvas.save()
                canvas.translate(textX, lyricTopY - driftPx * ease)
                prevLayout.draw(canvas)
                canvas.restore()
            }
        }

        // 2. Active lyric gently crossfades in
        val inAlpha = (if (activeIdx <= 0 && elapsedMs < 40f) 1f else ease).coerceIn(0f, 1f)
        val activeLayout = cachedLayout(currentText, lyricTemplate, maxW)
        if (inAlpha > 0.01f) {
            activeLayout.paint.color = Gfx.withAlpha(Color.WHITE, inAlpha)
            activeLayout.paint.setShadowLayer(hf * 0.018f, 0f, hf * 0.004f, Gfx.withAlpha(shadowAccent, 0.55f * inAlpha))
            canvas.save()
            canvas.translate(textX, lyricTopY + driftPx * (1f - ease))
            activeLayout.draw(canvas)
            canvas.restore()
        }

        // 3. Optional next lyric preview line (softly fades in below)
        var metaBaseY = max(lyricTopY + activeLayout.height + hf * 0.048f, hf * 0.72f)
        if (nextText.isNotBlank()) {
            val nextAlpha = (0.20f + 0.24f * ease).coerceIn(0f, 0.44f)
            val nextPaint = TextPaint(sharpFlags).apply {
                color = Gfx.withAlpha(0xFFE2F1FF.toInt(), nextAlpha)
                typeface = uiMed
                textSize = hf * 0.025f
                setShadowLayer(4f, 0f, 1f, Gfx.withAlpha(Color.BLACK, 0.40f * nextAlpha))
            }
            val nextEllip = ellipsize(nextText, nextPaint, maxW.toFloat())
            canvas.drawText(nextEllip, textX, lyricTopY + activeLayout.height + hf * 0.042f + driftPx * 0.35f * (1f - ease), nextPaint)
            metaBaseY = max(metaBaseY, lyricTopY + activeLayout.height + hf * 0.095f)
        }

        // Artist + optional verified badge + "- Title"
        val artistStr = artist.ifBlank { "VALORA" }
        val artistPaint = TextPaint(sharpFlags).apply {
            color = 0xEEFFFFFF.toInt()
            typeface = uiBold
            textSize = hf * 0.030f
            setShadowLayer(6f, 0f, 2f, 0x88000000.toInt())
        }
        val artistEllip = ellipsize(artistStr, artistPaint, maxW * 0.85f)
        canvas.drawText(artistEllip, textX, metaBaseY, artistPaint)

        if (config.showVerifiedBadge) {
            val artistW = artistPaint.measureText(artistEllip)
            val badgeR = hf * 0.0115f
            drawVerifiedBadge(canvas, textX + artistW + badgeR * 1.55f, metaBaseY - badgeR * 0.65f, badgeR)
        }

        val titlePaint = TextPaint(sharpFlags).apply {
            color = 0xB8DCEEFF.toInt()
            typeface = uiMed
            textSize = hf * 0.025f
            setShadowLayer(5f, 0f, 2f, 0x88000000.toInt())
        }
        val titleEllip = ellipsize("- ${title.ifBlank { "VALORA" }}", titlePaint, maxW.toFloat())
        canvas.drawText(titleEllip, textX, metaBaseY + hf * 0.038f, titlePaint)

        // Optional @username / watermark
        val handle = config.username.trim().removePrefix("@")
        if (handle.isNotEmpty() || config.showWatermark) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x90FFFFFF.toInt()
                typeface = uiMed
                textSize = hf * 0.022f
                letterSpacing = 0.05f
            }
            val label = if (handle.isNotEmpty()) "@$handle" else "VALORA"
            canvas.drawText(label, textX, hf * 0.935f, footerPaint)
        }
    }

    private fun findActiveIndex(lines: List<SyncedLyricLine>, posMs: Long): Int {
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
}
