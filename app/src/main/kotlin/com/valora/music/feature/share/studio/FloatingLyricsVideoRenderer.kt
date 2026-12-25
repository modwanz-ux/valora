package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Deterministic Canvas renderer for VALORA Music to Video — Floating Lyrics overlay (v3).
 *
 * Matches Reference Video 2 identically:
 * - Compact frosted translucent slate-glass rounded rectangle (`cornerR = 32 * u`, no harsh border)
 * - Protruding circular album art head taller than the lyrics box, overlapping its docked edge
 * - Dual-weight karaoke highlight (Bold pure white sung vs Regular soft white unsung)
 * - Smooth horizontal marquee with soft left/right edge-fade alpha mask
 * - Deterministic 0-drift sync (`songPosMs = clipStartMs + tMs`) for both preview and MP4 export.
 */
internal class FloatingLyricsVideoRenderer {

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fadeMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val activeUnsungPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val activeSungPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }

    private val boxRect = RectF()
    private val avatarRect = RectF()
    private val barTrackRect = RectF()
    private val barFillRect = RectF()
    private val avatarPath = Path()
    private val srcRect = Rect()

    private var cachedMaskL = -1f
    private var cachedMaskR = -1f
    private var cachedMaskShader: Shader? = null

    fun draw(
        canvas: Canvas,
        w: Int,
        h: Int,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        coverBmp: Bitmap?,
        uiBold: Typeface,
        uiMed: Typeface,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val u = min(wf, hf) / 1080f

        val clipStartMs = if (config.fullSong) 0L else config.startMs.coerceIn(0L, (songDurationMs - 5_000L).coerceAtLeast(0L))
        val songPosMs = (clipStartMs + tMs.toLong()).coerceAtLeast(0L)

        val activeIdx = findActiveLine(syncedLines, songPosMs)
        val activeLine: SyncedLyricLine? = syncedLines.getOrNull(activeIdx)
        val nextLine: SyncedLyricLine? = if (activeIdx >= 0) {
            syncedLines.getOrNull(activeIdx + 1)
        } else {
            syncedLines.firstOrNull()
        }

        val line1 = activeLine?.text?.trim().orEmpty().ifBlank { title.ifBlank { "VALORA" } }
        val line2 = nextLine?.text?.trim().orEmpty().ifBlank { if (activeLine == null) artist else "" }

        val lineSlide = if (activeLine != null) {
            val sinceStart = ((songPosMs - activeLine.startMs).coerceAtLeast(0L)) / 1000f
            exp(-12.5f * sinceStart).coerceIn(0f, 1f)
        } else {
            0f
        }

        val fillFrac = computeFillFraction(activeLine, songPosMs)

        val isPortrait = hf >= wf
        val dockRight = config.floatingLyricsDockRight
        val totalW = if (isPortrait) wf * 0.76f else min(wf * 0.50f, 820f * u)
        val boxH = 132f * u
        val avatarD = 154f * u
        val avatarR = avatarD * 0.5f
        val cornerR = 32f * u

        val defaultLeft = if (dockRight) wf - totalW - 18f * u else 18f * u
        val baseY = hf * (if (isPortrait) 0.16f else 0.74f) + config.lyricsOffsetY * hf * 0.65f
        val avatarCy = baseY.coerceIn(avatarR + 32f * u, hf - avatarR - 86f * u)
        val boxTop = avatarCy - boxH * 0.5f
        val leftBound = (defaultLeft + config.lyricsOffsetX * wf * 0.5f).coerceIn(16f * u, wf - totalW - 16f * u)
        val rightBound = leftBound + totalW

        val avatarCx = if (dockRight) rightBound - avatarR else leftBound + avatarR
        val boxLeft = if (dockRight) leftBound else avatarCx
        val boxRight = if (dockRight) avatarCx else rightBound

        // 1. Soft shadow behind rounded rectangle
        boxRect.set(boxLeft, boxTop, boxRight, boxTop + boxH)
        shadowPaint.color = Color.argb(56, 0, 0, 0)
        canvas.drawRoundRect(
            boxRect.left,
            boxRect.top + 6f * u,
            boxRect.right,
            boxRect.bottom + 12f * u,
            cornerR,
            cornerR,
            shadowPaint,
        )

        // 2. Frosted translucent slate-glass body (no harsh border, matches Reference Video 2)
        boxPaint.color = Color.argb(192, 92, 102, 118)
        canvas.drawRoundRect(boxRect, cornerR, cornerR, boxPaint)

        // 3. 2-Line Karaoke Lyrics with Bold/Regular contrast + soft edge fade mask
        val textLeft = if (dockRight) boxLeft + 32f * u else boxLeft + avatarR + 18f * u
        val textRight = if (dockRight) boxRight - avatarR - 18f * u else boxRight - 32f * u
        val textW = (textRight - textLeft).coerceAtLeast(100f * u)

        activeUnsungPaint.typeface = uiMed
        activeSungPaint.typeface = uiBold
        nextPaint.typeface = uiMed
        timePaint.typeface = uiMed

        activeUnsungPaint.textSize = 36f * u
        activeSungPaint.textSize = 36f * u
        nextPaint.textSize = 30f * u

        val slidePx = lineSlide * 34f * u
        val line1Y = boxTop + 56f * u + slidePx
        val line2Y = boxTop + 104f * u + slidePx

        val layer = canvas.saveLayer(textLeft, boxTop, textRight, boxTop + boxH, null)

        if (line1.isNotEmpty()) {
            val totalTextW = activeSungPaint.measureText(line1)
            val fillPx = totalTextW * fillFrac
            val scrollX = if (totalTextW > textW) {
                (fillPx - textW * 0.52f).coerceIn(0f, totalTextW - textW + 24f * u)
            } else {
                0f
            }
            val drawX = textLeft - scrollX

            // Unsung regular soft white
            activeUnsungPaint.color = Color.argb(192, 245, 248, 255)
            canvas.save()
            canvas.clipRect((drawX + fillPx).coerceAtLeast(textLeft), boxTop, textRight, boxTop + boxH)
            canvas.drawText(line1, drawX, line1Y, activeUnsungPaint)
            canvas.restore()

            // Sung bold pure white
            if (fillPx > 1f) {
                activeSungPaint.color = Color.WHITE
                canvas.save()
                canvas.clipRect(textLeft, boxTop, (drawX + fillPx).coerceAtMost(textRight), boxTop + boxH)
                canvas.drawText(line1, drawX, line1Y, activeSungPaint)
                canvas.restore()
            }
        }

        if (line2.isNotEmpty()) {
            nextPaint.color = Color.argb(182, 234, 240, 248)
            canvas.drawText(line2, textLeft, line2Y, nextPaint)
        }

        if (abs(cachedMaskL - textLeft) > 0.5f || abs(cachedMaskR - textRight) > 0.5f || cachedMaskShader == null) {
            cachedMaskL = textLeft
            cachedMaskR = textRight
            val fadeFrac = (38f * u / textW.coerceAtLeast(1f)).coerceIn(0.03f, 0.20f)
            cachedMaskShader = LinearGradient(
                textLeft,
                0f,
                textRight,
                0f,
                intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, fadeFrac * 0.55f, 1f - fadeFrac, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        fadeMaskPaint.shader = cachedMaskShader
        canvas.drawRect(textLeft, boxTop, textRight, boxTop + boxH, fadeMaskPaint)
        fadeMaskPaint.shader = null
        canvas.restoreToCount(layer)

        // 4. Protruding Circular Album Art Avatar Head (taller than box, no white ring)
        avatarRect.set(avatarCx - avatarR, avatarCy - avatarR, avatarCx + avatarR, avatarCy + avatarR)
        shadowPaint.color = Color.argb(102, 0, 0, 0)
        canvas.drawCircle(avatarCx, avatarCy + 5f * u, avatarR + 1.5f * u, shadowPaint)

        canvas.save()
        avatarPath.reset()
        avatarPath.addCircle(avatarCx, avatarCy, avatarR, Path.Direction.CW)
        canvas.clipPath(avatarPath)
        if (coverBmp != null && !coverBmp.isRecycled) {
            srcRect.set(0, 0, coverBmp.width, coverBmp.height)
            canvas.drawBitmap(coverBmp, srcRect, avatarRect, bmpPaint)
        } else {
            boxPaint.color = Color.rgb(54, 62, 78)
            canvas.drawCircle(avatarCx, avatarCy, avatarR, boxPaint)
        }
        canvas.restore()

        // 5. Sleek mini progress bar + elapsed/total time below capsule
        val barY = avatarCy + avatarR + 20f * u
        val barLeft = leftBound + 20f * u
        val barRight = rightBound - 20f * u
        val barH = 6.5f * u
        val prog = if (songDurationMs > 0L) (songPosMs.toFloat() / songDurationMs.toFloat()).coerceIn(0f, 1f) else 0f

        boxPaint.color = Color.argb(120, 255, 255, 255)
        barTrackRect.set(barLeft, barY, barRight, barY + barH)
        canvas.drawRoundRect(barTrackRect, barH, barH, boxPaint)

        val fillX = barLeft + (barRight - barLeft) * prog
        boxPaint.color = Color.argb(245, 255, 255, 255)
        barFillRect.set(barLeft, barY, fillX, barY + barH)
        canvas.drawRoundRect(barFillRect, barH, barH, boxPaint)
        canvas.drawCircle(fillX, barY + barH * 0.5f, 9f * u, boxPaint)

        timePaint.textSize = 23f * u
        timePaint.color = Color.argb(232, 255, 255, 255)
        val curStr = formatTime(songPosMs)
        val totStr = formatTime(songDurationMs)
        val ty = barY + barH + 28f * u
        canvas.drawText(curStr, barLeft, ty, timePaint)
        val totW = timePaint.measureText(totStr)
        canvas.drawText(totStr, barRight - totW, ty, timePaint)
    }

    private fun findActiveLine(lines: List<SyncedLyricLine>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = -1
        for (i in lines.indices) {
            if (posMs + 90L >= lines[i].startMs) idx = i else break
        }
        return idx
    }

    private fun computeFillFraction(line: SyncedLyricLine?, posMs: Long): Float {
        if (line == null) return 1f
        val text = line.text.trim()
        if (text.isEmpty()) return 1f
        val words = line.words
        if (words.isNotEmpty()) {
            val totalChars = text.length.coerceAtLeast(1).toFloat()
            var filledChars = 0f
            for (w in words) {
                val wStart = w.charStart.coerceIn(0, text.length).toFloat()
                val wEnd = w.charEnd.coerceIn(w.charStart, text.length).toFloat()
                when {
                    posMs >= w.endMs -> filledChars = max(filledChars, wEnd)
                    posMs <= w.startMs -> break
                    else -> {
                        val dur = (w.endMs - w.startMs).coerceAtLeast(40L).toFloat()
                        val wf = ((posMs - w.startMs) / dur).coerceIn(0f, 1f)
                        filledChars = max(filledChars, wStart + (wEnd - wStart) * wf)
                        break
                    }
                }
            }
            return (filledChars / totalChars).coerceIn(0f, 1f)
        }
        val dur = (line.endMs - line.startMs).coerceAtLeast(400L).toFloat()
        val raw = ((posMs - line.startMs).toFloat() / (dur * 0.92f)).coerceIn(0f, 1f)
        return 1f - (1f - raw).pow(1.15f)
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format("%d:%02d", m, s)
    }
}
