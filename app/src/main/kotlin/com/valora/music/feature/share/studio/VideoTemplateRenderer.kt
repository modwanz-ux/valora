package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.max

/**
 * Studio-grade typography renderer for Anime Cinematic mode:
 * - Soft dark text-side readability scrim so lyrics stay crystal-clear over bright bokeh/custom backgrounds.
 * - Zero-collision 2-phase Soft Cinematic Crossfade (outgoing line dissolves cleanly before incoming peaks).
 * - Dynamically centered lyric stage with fixed, non-jumping artist/title anchor & thin accent hairline.
 * - Bounded StaticLayout cache for silky 30-60fps rendering with minimal CPU overhead.
 */
internal object VideoTemplateRenderer {

    private val layoutCacheLock = Any()
    private val layoutCache = object : LinkedHashMap<String, StaticLayout>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StaticLayout>?): Boolean = size > 28
    }

    private fun smootherstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * x * (x * (x * 6f - 15f) + 10f)
    }

    private fun cachedLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val w = width.coerceAtLeast(1)
        val key = "${paint.textSize.toInt()}|$w|${paint.typeface.hashCode()}|$text"
        synchronized(layoutCacheLock) {
            return layoutCache.getOrPut(key) {
                StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(paint), w)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.24f)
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

        val lineStartMs = activeLine?.startMs ?: clipStartMs
        val lineEndMs = activeLine?.endMs ?: (lineStartMs + 3_500L)
        val lineDurMs = (lineEndMs - lineStartMs).coerceIn(1_000L, 8_000L).toFloat()
        val elapsedMs = (songPosMs - lineStartMs).coerceAtLeast(0L).toFloat()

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
        val maxW = (wf * 0.44f).toInt().coerceAtLeast(140)
        val accentColor = config.animeStyle.rimColor
        val shadowAccent = config.animeStyle.accentColor
        val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

        // Adaptive font size: slightly larger for short punchy lines, gracefully scaled for longer lines
        val lyricSize = when {
            currentText.length <= 24 -> hf * 0.064f
            currentText.length <= 46 -> hf * 0.056f
            else -> hf * 0.048f
        }
        val lyricTemplate = TextPaint(sharpFlags).apply {
            color = Color.WHITE
            typeface = lyricFace
            textSize = lyricSize
            letterSpacing = 0.012f
        }

        val activeLayout = cachedLayout(currentText, lyricTemplate, maxW)

        // Dynamically vertically center the lyric inside a clean golden-ratio stage [0.24..0.67]
        val stageCenterY = hf * 0.455f
        val activeTopY = (stageCenterY - activeLayout.height * 0.5f).coerceIn(hf * 0.25f, hf * 0.54f)

        // Subtle editorial quote mark anchored neatly right above the centered lyric
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gfx.withAlpha(accentColor, 0.68f)
            typeface = uiBold
            textSize = hf * 0.062f
            setShadowLayer(hf * 0.014f, 0f, 0f, Gfx.withAlpha(shadowAccent, 0.48f))
        }
        canvas.drawText("“", textX - wf * 0.004f, activeTopY - hf * 0.018f, quotePaint)

        // 2-Phase Zero-Collision Soft Cinematic Crossfade (520 ms):
        // - Outgoing dissolves completely in [0.00..0.48] while drifting upward
        // - Incoming emerges smoothly in [0.20..1.00] while gently rising & settling in scale
        val crossfadeMs = 520f
        val u = (elapsedMs / crossfadeMs).coerceIn(0f, 1f)
        val driftPx = hf * 0.022f

        // 1. Outgoing previous line (cleanly exits before incoming peaks -> zero messy overlap)
        if (activeIdx > 0 && u < 0.48f && prevText.isNotBlank()) {
            val outT = (u / 0.48f).coerceIn(0f, 1f)
            val outEase = smootherstep01(outT)
            val outAlpha = (1f - outEase).coerceIn(0f, 1f)
            if (outAlpha > 0.01f) {
                val prevSize = when {
                    prevText.length <= 24 -> hf * 0.064f
                    prevText.length <= 46 -> hf * 0.056f
                    else -> hf * 0.048f
                }
                val prevTemplate = TextPaint(sharpFlags).apply {
                    color = Color.WHITE
                    typeface = lyricFace
                    textSize = prevSize
                    letterSpacing = 0.012f
                }
                val prevLayout = cachedLayout(prevText, prevTemplate, maxW)
                val prevTopY = (stageCenterY - prevLayout.height * 0.5f).coerceIn(hf * 0.25f, hf * 0.54f)
                prevLayout.paint.color = Gfx.withAlpha(Color.WHITE, outAlpha)
                prevLayout.paint.setShadowLayer(hf * 0.014f, 0f, hf * 0.004f, Gfx.withAlpha(Color.BLACK, 0.65f * outAlpha))
                val outScale = 1f - 0.016f * outEase
                canvas.save()
                canvas.translate(textX, prevTopY - driftPx * outEase)
                canvas.scale(outScale, outScale, 0f, prevLayout.height * 0.5f)
                prevLayout.draw(canvas)
                canvas.restore()
            }
        }

        // 2. Active incoming lyric (smooth fade-in + gentle upward settle + subtle living breath)
        val inT = if (activeIdx <= 0 && elapsedMs < 50f) 1f else ((u - 0.20f) / 0.80f).coerceIn(0f, 1f)
        val inEase = smootherstep01(inT)
        if (inEase > 0.01f) {
            val holdFrac = (elapsedMs / lineDurMs).coerceIn(0f, 1f)
            val settleScale = (0.978f + 0.022f * inEase) + 0.010f * holdFrac
            activeLayout.paint.color = Gfx.withAlpha(Color.WHITE, inEase)
            activeLayout.paint.setShadowLayer(
                hf * 0.016f,
                0f,
                hf * 0.004f,
                Gfx.withAlpha(Color.BLACK, 0.72f * inEase),
            )
            canvas.save()
            canvas.translate(textX, activeTopY + driftPx * (1f - inEase))
            canvas.scale(settleScale, settleScale, 0f, activeLayout.height * 0.5f)
            activeLayout.draw(canvas)
            canvas.restore()
        }

        // 3. Rock-solid, non-jumping Artist & Song Title footer with subtle accent hairline
        val lineY = hf * 0.715f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Gfx.withAlpha(accentColor, 0.55f)
            strokeCap = Paint.Cap.ROUND
            strokeWidth = max(2.2f, hf * 0.0038f)
        }
        canvas.drawLine(textX, lineY, textX + wf * 0.036f, lineY, barPaint)

        val artistBaseY = hf * 0.772f
        val artistStr = artist.ifBlank { "VALORA" }
        val artistPaint = TextPaint(sharpFlags).apply {
            color = 0xF5FFFFFF.toInt()
            typeface = uiBold
            textSize = hf * 0.032f
            setShadowLayer(5f, 0f, 1.8f, 0x99000000.toInt())
        }
        val artistEllip = ellipsize(artistStr, artistPaint, maxW * 0.84f)
        canvas.drawText(artistEllip, textX, artistBaseY, artistPaint)

        if (config.showVerifiedBadge) {
            val artistW = artistPaint.measureText(artistEllip)
            val badgeR = hf * 0.012f
            drawVerifiedBadge(canvas, textX + artistW + badgeR * 1.6f, artistBaseY - badgeR * 0.65f, badgeR)
        }

        val titlePaint = TextPaint(sharpFlags).apply {
            color = 0xB8DCEEFF.toInt()
            typeface = uiMed
            textSize = hf * 0.025f
            setShadowLayer(4f, 0f, 1.5f, 0x88000000.toInt())
        }
        val titleEllip = ellipsize(title.ifBlank { "VALORA" }, titlePaint, maxW.toFloat())
        canvas.drawText(titleEllip, textX, artistBaseY + hf * 0.042f, titlePaint)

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
