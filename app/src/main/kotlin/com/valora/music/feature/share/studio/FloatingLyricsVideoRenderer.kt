package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Deterministic Canvas renderer for VALORA Music to Video — Floating Lyrics overlay.
 *
 * Mirrors the exact visual design & behavior of the system Floating Lyrics overlay
 * (circular album art head + frosted dark-glass 2-line karaoke capsule + smooth marquee +
 * spring-eased line slide transition + subtle organic floating hover + mini progress bar),
 * driven 100% deterministically by `songPosMs = clipStartMs + tMs` so preview and exported
 * MP4 frames stay frame-exact with zero drift.
 */
internal class FloatingLyricsVideoRenderer {

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val activeBasePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val activeFillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }

    private val pillRect = RectF()
    private val avatarRect = RectF()
    private val barTrackRect = RectF()
    private val barFillRect = RectF()
    private val avatarPath = Path()
    private val srcRect = Rect()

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

        // Absolute song position (zero drift on both full song and trimmed clips)
        val clipStartMs = if (config.fullSong) 0L else config.startMs.coerceIn(0L, (songDurationMs - 5_000L).coerceAtLeast(0L))
        val songPosMs = (clipStartMs + tMs.toLong()).coerceAtLeast(0L)
        val tSec = songPosMs / 1000f

        // Resolve active line, karaoke fill fraction, line slide transition, and upcoming line
        val activeIdx = findActiveLine(syncedLines, songPosMs)
        val activeLine: SyncedLyricLine? = syncedLines.getOrNull(activeIdx)
        val nextLine: SyncedLyricLine? = if (activeIdx >= 0) {
            syncedLines.getOrNull(activeIdx + 1)
        } else {
            syncedLines.firstOrNull()
        }

        val line1 = activeLine?.text?.trim().orEmpty().ifBlank { title.ifBlank { "VALORA" } }
        val line2 = nextLine?.text?.trim().orEmpty().ifBlank { if (activeLine == null) artist else "" }

        // Deterministic spring-like slide-in on line transition (0..260ms)
        val lineSlide = if (activeLine != null) {
            val sinceStart = ((songPosMs - activeLine.startMs).coerceAtLeast(0L)) / 1000f
            exp(-11.5f * sinceStart).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Exact karaoke word/character fill fraction
        val fillFrac = computeFillFraction(activeLine, songPosMs)

        // Organic floating vertical micro-motion (smooth, never stiff)
        val floatDy = sin(tSec * 1.65f).toFloat() * 7.5f * u

        val isPortrait = hf >= wf
        val dockRight = config.floatingLyricsDockRight
        val pillW = if (isPortrait) wf * 0.88f else min(wf * 0.56f, 920f * u)
        val pillH = 148f * u
        val avatarD = 136f * u
        val avatarR = avatarD * 0.5f
        val marginX = (wf - pillW) * 0.5f

        // Default graceful upper-middle placement (or user-adjusted via lyricsOffsetY)
        val baseY = hf * (if (isPortrait) 0.16f else 0.72f) + config.lyricsOffsetY * hf * 0.65f
        val topY = (baseY + floatDy).coerceIn(40f * u, hf - pillH - 80f * u)
        val leftX = (marginX + config.lyricsOffsetX * wf * 0.5f).coerceIn(24f * u, wf - pillW - 24f * u)
        val rightX = leftX + pillW
        val cornerR = pillH * 0.5f

        val avatarCx = if (dockRight) rightX - avatarR - 6f * u else leftX + avatarR + 6f * u
        val avatarCy = topY + pillH * 0.5f

        // 1. Soft elevation shadow behind capsule
        pillRect.set(leftX, topY, rightX, topY + pillH)
        shadowPaint.color = Color.argb(92, 0, 0, 0)
        canvas.drawRoundRect(
            pillRect.left,
            pillRect.top + 8f * u,
            pillRect.right,
            pillRect.bottom + 14f * u,
            cornerR,
            cornerR,
            shadowPaint,
        )

        // 2. Frosted dark-glass capsule body
        pillPaint.color = Color.argb(226, 26, 31, 42)
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillPaint)

        // Specular rim
        rimPaint.strokeWidth = 2.2f * u
        rimPaint.color = Color.argb(56, 255, 255, 255)
        canvas.drawRoundRect(pillRect, cornerR, cornerR, rimPaint)

        // 3. 2-Line Karaoke Lyrics inside clipped capsule viewport
        val textLeft = if (dockRight) leftX + 42f * u else leftX + avatarD + 26f * u
        val textRight = if (dockRight) rightX - avatarD - 26f * u else rightX - 42f * u
        val textW = (textRight - textLeft).coerceAtLeast(100f * u)

        activeBasePaint.typeface = uiBold
        activeFillPaint.typeface = uiBold
        nextPaint.typeface = uiMed
        timePaint.typeface = uiMed

        activeBasePaint.textSize = 37f * u
        activeFillPaint.textSize = 37f * u
        nextPaint.textSize = 30f * u

        val slidePx = lineSlide * 34f * u
        val line1Y = topY + 62f * u + slidePx
        val line2Y = topY + 112f * u + slidePx

        canvas.save()
        canvas.clipRect(textLeft, topY + 10f * u, textRight, topY + pillH - 10f * u)

        if (line1.isNotEmpty()) {
            val totalW = activeBasePaint.measureText(line1)
            val fillPx = totalW * fillFrac
            val scrollX = if (totalW > textW) {
                (fillPx - textW * 0.55f).coerceIn(0f, totalW - textW)
            } else {
                0f
            }
            val drawX = textLeft - scrollX

            // Base translucent white pass
            activeBasePaint.color = Color.argb(148, 255, 255, 255)
            canvas.drawText(line1, drawX, line1Y, activeBasePaint)

            // Crisp pure white karaoke highlight pass
            if (fillPx > 1f) {
                canvas.save()
                canvas.clipRect(textLeft, topY, (drawX + fillPx).coerceAtMost(textRight), topY + pillH)
                activeFillPaint.color = Color.WHITE
                canvas.drawText(line1, drawX, line1Y, activeFillPaint)
                canvas.restore()
            }
        }

        if (line2.isNotEmpty()) {
            nextPaint.color = Color.argb(176, 216, 224, 238)
            val ellip = TextUtils.ellipsize(line2, nextPaint, textW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellip, textLeft, line2Y, nextPaint)
        }
        canvas.restore()

        // 4. Circular Album Art Avatar Head
        avatarRect.set(avatarCx - avatarR, avatarCy - avatarR, avatarCx + avatarR, avatarCy + avatarR)
        shadowPaint.color = Color.argb(115, 0, 0, 0)
        canvas.drawCircle(avatarCx, avatarCy + 6f * u, avatarR + 2f * u, shadowPaint)

        canvas.save()
        avatarPath.reset()
        avatarPath.addCircle(avatarCx, avatarCy, avatarR, Path.Direction.CW)
        canvas.clipPath(avatarPath)
        if (coverBmp != null && !coverBmp.isRecycled) {
            srcRect.set(0, 0, coverBmp.width, coverBmp.height)
            canvas.drawBitmap(coverBmp, srcRect, avatarRect, bmpPaint)
        } else {
            pillPaint.color = Color.rgb(46, 52, 68)
            canvas.drawCircle(avatarCx, avatarCy, avatarR, pillPaint)
        }
        canvas.restore()

        rimPaint.strokeWidth = 3f * u
        rimPaint.color = Color.argb(110, 255, 255, 255)
        canvas.drawCircle(avatarCx, avatarCy, avatarR - 1.5f * u, rimPaint)

        // 5. Sleek mini progress bar + live elapsed/total timestamps directly below capsule
        val barY = topY + pillH + 22f * u
        val barLeft = leftX + 26f * u
        val barRight = rightX - 26f * u
        val barH = 7f * u
        val prog = if (songDurationMs > 0L) (songPosMs.toFloat() / songDurationMs.toFloat()).coerceIn(0f, 1f) else 0f

        pillPaint.color = Color.argb(115, 255, 255, 255)
        barTrackRect.set(barLeft, barY, barRight, barY + barH)
        canvas.drawRoundRect(barTrackRect, barH, barH, pillPaint)

        pillPaint.color = Color.argb(242, 255, 255, 255)
        barFillRect.set(barLeft, barY, barLeft + (barRight - barLeft) * prog, barY + barH)
        canvas.drawRoundRect(barFillRect, barH, barH, pillPaint)

        timePaint.textSize = 24f * u
        timePaint.color = Color.argb(228, 255, 255, 255)
        val curStr = formatTime(songPosMs)
        val totStr = formatTime(songDurationMs)
        val ty = barY + barH + 30f * u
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
        // Smooth ease-out curve for natural karaoke sweep
        return 1f - (1f - raw).pow(1.15f)
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format("%d:%02d", m, s)
    }
}
