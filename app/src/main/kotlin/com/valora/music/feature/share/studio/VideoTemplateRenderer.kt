package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.max
import kotlin.math.min

/**
 * Focused typography renderer for Anime Cinematic mode (word-by-word lyric reveal + quote mark + artist/title).
 * All legacy unused presets have been permanently removed at the root level.
 */
internal object VideoTemplateRenderer {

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
        val currentText = activeLine?.text?.takeIf { it.isNotBlank() } ?: title.ifBlank { "VALORA" }
        val nextText = syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()

        val lineStartMs = activeLine?.startMs ?: clipStartMs
        val lineEndMs = activeLine?.endMs ?: (lineStartMs + 3_200L)
        val lineDurMs = (lineEndMs - lineStartMs).coerceIn(900L, 6_000L)
        val lineProgress = ((songPosMs - lineStartMs).toFloat() / lineDurMs.toFloat()).coerceIn(0f, 1f)

        val textX = if (textRight) wf * 0.50f else wf * 0.085f
        val maxW = (wf * 0.43f).toInt().coerceAtLeast(120)
        val accentColor = config.animeStyle.rimColor

        // Subtle glowing quote mark `"` above lyrics
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gfx.withAlpha(accentColor, 0.72f)
            typeface = uiBold
            textSize = hf * 0.068f
            setShadowLayer(hf * 0.012f, 0f, 0f, Gfx.withAlpha(config.animeStyle.accentColor, 0.55f))
        }
        canvas.drawText("\u201C", textX, hf * 0.415f, quotePaint)

        // Word-by-word progressive reveal matching the Anime Cinematic reference
        val words = currentText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val revealCount = if (words.size <= 1) {
            words.size
        } else {
            val frac = ((lineProgress / 0.72f).coerceIn(0f, 1f) * words.size).toInt().coerceAtLeast(1)
            min(words.size, frac)
        }
        val shownText = if (words.isEmpty()) currentText else words.take(revealCount).joinToString(" ")

        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = lyricFace
            textSize = hf * 0.056f
            letterSpacing = 0.015f
            setShadowLayer(hf * 0.018f, 0f, hf * 0.004f, Gfx.withAlpha(config.animeStyle.accentColor, 0.55f))
        }
        val layout = buildStaticLayout(shownText, lyricPaint, maxW, Layout.Alignment.ALIGN_NORMAL)
        val lyricTopY = hf * 0.455f
        canvas.save()
        canvas.translate(textX, lyricTopY)
        layout.draw(canvas)
        canvas.restore()

        // Optional next lyric preview line (subtle translucent)
        var metaBaseY = max(lyricTopY + layout.height + hf * 0.048f, hf * 0.72f)
        if (nextText.isNotBlank()) {
            val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x70E2F1FF
                typeface = uiMed
                textSize = hf * 0.025f
                setShadowLayer(4f, 0f, 1f, 0x66000000)
            }
            val nextEllip = ellipsize(nextText, nextPaint, maxW.toFloat())
            canvas.drawText(nextEllip, textX, lyricTopY + layout.height + hf * 0.042f, nextPaint)
            metaBaseY = max(metaBaseY, lyricTopY + layout.height + hf * 0.095f)
        }

        // Artist + optional verified badge + "- Title"
        val artistStr = artist.ifBlank { "VALORA" }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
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

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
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

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(align)
            .setLineSpacing(0f, 1.16f)
            .setIncludePad(false)
            .build()
}
