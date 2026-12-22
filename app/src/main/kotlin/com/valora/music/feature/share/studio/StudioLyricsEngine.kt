package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure deterministic Android Canvas lyrics animation engine for Music to Video.
 *
 * Replicates VALORA's main Lyrics screen (Reference 1: LyricsBody + LyricsDraw + LyricsMotion):
 * 1. Continuous left-to-right karaoke ink sweep with soft feathered edge (DST_OUT gradient),
 *    driven by word/syllable timestamps when available (BetterLyrics) or smooth line sweep fallback.
 * 2. Critically-damped multi-line vertical scroll glide (OMEGA = 9 rad/s, halfway ~0.19s,
 *    settled ~0.75s) with 20 ms per-row wave lag for upcoming rows.
 * 3. Exact depth hierarchy (active 1.0 alpha / 1.0 scale, inactive max(0.56 - 0.09*d, 0.18) / 0.94 scale)
 *    with smooth transitions and soft vertical viewport edge fade (13% / 86% DST_IN mask).
 * 4. 100% deterministic function of [songPosMs]: live preview, paused seek, and MP4 export
 *    render pixel-identical frames at every timestamp with zero drift or flicker.
 */
internal class StudioLyricsEngine {

    private class MeasuredCache(
        val key: CacheKey,
        val layouts: Array<StaticLayout>,
        val tops: FloatArray,
        val heights: FloatArray,
        val rowPadPx: Float,
        val waveRefPx: Float,
    )

    private data class CacheKey(
        val lineCount: Int,
        val contentHash: Int,
        val maxWidthPx: Int,
        val textSizeBucket: Int,
        val typeface: Typeface?,
        val alignment: Layout.Alignment,
    )

    private var cache: MeasuredCache? = null

    // Reusable paints & shaders (zero per-frame allocations)
    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val sweepEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private var cachedEdgePx = -1f

    private val viewportMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var cachedMaskHeight = -1f
    private var cachedTopFadeFrac = -1f
    private var cachedBotFadeFrac = -1f

    // Reusable 8-segment buffer for deterministic critically-damped scroll glide
    private val segStartMs = LongArray(MAX_SEGMENTS)
    private val segFrom = FloatArray(MAX_SEGMENTS)
    private val segVel = FloatArray(MAX_SEGMENTS)
    private val segTo = FloatArray(MAX_SEGMENTS)
    private var segCount = 0

    /**
     * Renders the Reference 1 multi-line sweeping & gliding lyrics inside [left..left+maxWidth]
     * x [top..bottom] at exact [songPosMs].
     */
    fun draw(
        canvas: Canvas,
        lines: List<SyncedLyricLine>,
        songPosMs: Long,
        left: Float,
        top: Float,
        maxWidth: Float,
        bottom: Float,
        textSizePx: Float,
        typeface: Typeface,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        anchorFrac: Float = 0.30f,
        topFadeFrac: Float = 0.13f,
        bottomFadeFrac: Float = 0.86f,
        shadowRadiusPx: Float = 6f,
    ) {
        if (lines.isEmpty()) return
        val viewportH = (bottom - top)
        if (viewportH <= 8f || maxWidth <= 24f) return

        val widthInt = maxWidth.roundToInt().coerceAtLeast(32)
        val measured = ensureMeasured(lines, widthInt, textSizePx, typeface, alignment)
        val layouts = measured.layouts
        val tops = measured.tops
        val heights = measured.heights
        val rowPad = measured.rowPadPx

        // Determine if word-level timing exists on this track
        val hasWordTiming = lines.any { it.words.isNotEmpty() }
        // Match LyricsBody.kt: line-synced lyrics lead scroll slightly (220 ms) so glide arrives on beat
        val scrollLeadMs = if (hasWordTiming) 0L else 220L

        val anchorIdx = findAnchorIndex(lines, songPosMs, scrollLeadMs)
        val clampedAnchor = anchorIdx.coerceIn(0, lines.lastIndex)

        // Build deterministic critically-damped scroll trajectory up to clampedAnchor
        buildGlideTrajectory(lines, tops, viewportH, anchorFrac, clampedAnchor, scrollLeadMs)

        // Prepare sweep soft edge (14dp @ ~25sp -> ~0.56 * textSize)
        val edgePx = (textSizePx * 0.56f).coerceIn(10f, 46f)
        val wordOffsetPx = edgePx * 0.50f
        ensureEdgeShader(edgePx)
        ensureViewportMask(viewportH, topFadeFrac, bottomFadeFrac)

        // Draw all visible rows inside a single offscreen layer so top/bottom edges fade softly
        val layerSave = canvas.saveLayer(left - edgePx, top, left + maxWidth + edgePx, bottom, null)
        canvas.translate(left, top)
        canvas.clipRect(-edgePx, 0f, maxWidth + edgePx, viewportH)

        val pivotX = when (alignment) {
            Layout.Alignment.ALIGN_CENTER -> maxWidth * 0.5f
            Layout.Alignment.ALIGN_OPPOSITE -> maxWidth
            else -> 0f
        }

        // Only evaluate rows near anchor for O(1) per-frame cost even on 200-line songs
        val minRow = (clampedAnchor - 6).coerceAtLeast(0)
        val maxRow = (clampedAnchor + 8).coerceAtMost(lines.lastIndex)

        for (i in minRow..maxRow) {
            val line = lines[i]
            val layout = layouts[i]
            val rowTop = tops[i]
            val rowH = heights[i]

            // Exact Reference 1 wave delay (20 ms per waveRefPx, capped at 200 ms) for upcoming rows
            val waveDelayMs = if (i > clampedAnchor) {
                val distPx = (rowTop - tops[clampedAnchor]).coerceAtLeast(0f)
                ((distPx / measured.waveRefPx) * 20f).coerceIn(0f, 200f).toLong()
            } else {
                0L
            }

            val scrollY = evaluateGlide(songPosMs - waveDelayMs)
            val drawY = rowTop - scrollY

            // Cull rows completely outside viewport
            if (drawY + rowH < -rowPad || drawY > viewportH + rowPad) continue

            // Exact Reference 1 depth (alpha & scale) with smooth 260 ms transition at boundaries
            val activeWeight = computeActiveWeight(lines, i, clampedAnchor, songPosMs)
            val dist = abs(i - clampedAnchor).coerceAtMost(5)
            val restAlpha = max(0.56f - 0.09f * max(dist, 1), 0.18f)
            val rowAlpha = lerp(restAlpha, 1.0f, activeWeight).coerceIn(0.05f, 1.0f)
            val rowScale = lerp(0.94f, 1.0f, activeWeight)

            val isSungNow = i == clampedAnchor && songPosMs >= line.startMs && songPosMs <= line.endMs + 260L

            canvas.save()
            canvas.translate(0f, drawY + rowPad)
            if (abs(rowScale - 1f) > 0.0005f) {
                canvas.scale(rowScale, rowScale, pivotX, layout.height * 0.5f)
            }

            if (isSungNow) {
                // Active row: exact Reference 1 sweep (40% unsung dim -> 100% crisp sung white)
                val along = computeAlongPx(line, layout, songPosMs, edgePx, wordOffsetPx)
                val fullColor = Gfx.withAlpha(Color.WHITE, rowAlpha)
                val dimColor = Gfx.withAlpha(Color.WHITE, rowAlpha * 0.40f)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = fullColor,
                    dimColor = dimColor,
                    edgePx = edgePx,
                    shadowRadiusPx = shadowRadiusPx,
                    rowAlpha = rowAlpha,
                )
            } else {
                // Inactive (past or upcoming) row: crisp dimmed ink at Reference 1 depth alpha
                val tp = layout.paint
                tp.color = Gfx.withAlpha(Color.WHITE, rowAlpha)
                if (shadowRadiusPx > 0.5f) {
                    tp.setShadowLayer(
                        shadowRadiusPx * 0.7f,
                        0f,
                        shadowRadiusPx * 0.25f,
                        Gfx.withAlpha(Color.BLACK, 0.45f * rowAlpha),
                    )
                } else {
                    tp.clearShadowLayer()
                }
                layout.draw(canvas)
            }

            canvas.restore()
        }

        // Apply Reference 1 soft vertical fade mask at top (0..13%) and bottom (86..100%)
        canvas.drawRect(-edgePx, 0f, maxWidth + edgePx, viewportH, viewportMaskPaint)
        canvas.restoreToCount(layerSave)
    }

    /**
     * Exact Android Canvas port of `SweepPainter.drawAlong` from `LyricsDraw.kt`.
     */
    private fun drawSweptLayout(
        canvas: Canvas,
        layout: StaticLayout,
        along: Float,
        fullColor: Int,
        dimColor: Int,
        edgePx: Float,
        shadowRadiusPx: Float,
        rowAlpha: Float,
    ) {
        val tp = layout.paint
        val total = sweepLength(layout, edgePx)

        // 1. Completely unsung
        if (along <= 0.5f) {
            tp.color = dimColor
            if (shadowRadiusPx > 0.5f) {
                tp.setShadowLayer(
                    shadowRadiusPx * 0.65f,
                    0f,
                    shadowRadiusPx * 0.22f,
                    Gfx.withAlpha(Color.BLACK, 0.35f * rowAlpha),
                )
            } else {
                tp.clearShadowLayer()
            }
            layout.draw(canvas)
            return
        }

        // 2. Completely sung
        if (along >= total - 0.5f) {
            tp.color = fullColor
            if (shadowRadiusPx > 0.5f) {
                tp.setShadowLayer(
                    shadowRadiusPx,
                    0f,
                    shadowRadiusPx * 0.30f,
                    Gfx.withAlpha(Color.BLACK, 0.65f * rowAlpha),
                )
            } else {
                tp.clearShadowLayer()
            }
            layout.draw(canvas)
            return
        }

        // 3. Base pass: unsung text in 40% dim ink
        tp.color = dimColor
        if (shadowRadiusPx > 0.5f) {
            tp.setShadowLayer(
                shadowRadiusPx * 0.65f,
                0f,
                shadowRadiusPx * 0.22f,
                Gfx.withAlpha(Color.BLACK, 0.35f * rowAlpha),
            )
        } else {
            tp.clearShadowLayer()
        }
        layout.draw(canvas)

        // 4. Swept pass: full white ink clipped per visual line with DST_OUT soft leading edge
        val w = layout.width.toFloat()
        val h = layout.height.toFloat()
        val padY = shadowRadiusPx + 4f
        val sweepSave = canvas.saveLayer(-edgePx, -padY, w + edgePx, h + padY, null)

        tp.color = fullColor
        if (shadowRadiusPx > 0.5f) {
            tp.setShadowLayer(
                shadowRadiusPx,
                0f,
                shadowRadiusPx * 0.30f,
                Gfx.withAlpha(Color.BLACK, 0.68f * rowAlpha),
            )
        } else {
            tp.clearShadowLayer()
        }

        var cum = 0f
        val lineCount = layout.lineCount
        for (vl in 0 until lineCount) {
            val left = layout.getLineLeft(vl)
            val right = layout.getLineRight(vl)
            val top = layout.getLineTop(vl).toFloat()
            val bottom = layout.getLineBottom(vl).toFloat()
            val len = (right - left) + edgePx

            if (along >= cum + len) {
                canvas.save()
                canvas.clipRect(-edgePx, top - padY * 0.5f, w + edgePx, bottom + padY * 0.5f)
                layout.draw(canvas)
                canvas.restore()
                cum += len
                continue
            }

            val x = left + (along - cum)
            canvas.save()
            canvas.clipRect(-edgePx, top - padY * 0.5f, x, bottom + padY * 0.5f)
            layout.draw(canvas)
            canvas.restore()

            // Soft feathered gradient edge (full ink at x - edgePx fading to transparent at x)
            canvas.save()
            canvas.translate(x - edgePx, top - padY * 0.5f)
            canvas.drawRect(0f, 0f, edgePx, (bottom - top) + padY, sweepEdgePaint)
            canvas.restore()
            break
        }

        canvas.restoreToCount(sweepSave)
    }

    /**
     * Exact port of `LyricsBodyModel.along(...)` from `LyricsBody.kt`.
     */
    private fun computeAlongPx(
        line: SyncedLyricLine,
        layout: StaticLayout,
        songPosMs: Long,
        edgePx: Float,
        wordOffsetPx: Float,
    ): Float {
        val total = sweepLength(layout, edgePx)
        val text = line.text
        val words = line.words

        if (words.isEmpty()) {
            val dur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
            val p = ((songPosMs - line.startMs).toFloat() / dur).coerceIn(0f, 1f)
            return p * total
        }

        val firstStart = words.first().startMs
        val lastEnd = words.last().endMs
        if (songPosMs <= firstStart) return 0f
        if (songPosMs >= lastEnd) return total

        fun startOf(k: Int): Float =
            if (k == 0) 0f else alongOfChar(layout, text, words[k].charStart, edgePx) + wordOffsetPx

        fun endOf(k: Int): Float {
            if (k == words.lastIndex) return total
            var e = words[k].charEnd.coerceIn(0, text.length)
            while (e > words[k].charStart && text[e - 1].isWhitespace()) e--
            return alongOfChar(layout, text, e, edgePx) + wordOffsetPx
        }

        for (k in words.indices) {
            val w = words[k]
            if (songPosMs < w.startMs) {
                if (k == 0) return 0f
                val a = endOf(k - 1)
                val b = startOf(k)
                val prevEnd = words[k - 1].endMs
                val f = ((songPosMs - prevEnd).toFloat() / (w.startMs - prevEnd).coerceAtLeast(1L)).coerceIn(0f, 1f)
                return (a + (b - a) * f).coerceIn(0f, total)
            }
            if (songPosMs < w.endMs) {
                val f = ((songPosMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                val a = startOf(k)
                return (a + (endOf(k) - a) * f).coerceIn(0f, total)
            }
        }
        return total
    }

    private fun sweepLength(layout: StaticLayout, edgePx: Float): Float {
        var sum = 0f
        for (vl in 0 until layout.lineCount) {
            sum += (layout.getLineRight(vl) - layout.getLineLeft(vl)) + edgePx
        }
        return sum.coerceAtLeast(edgePx)
    }

    private fun alongOfChar(layout: StaticLayout, text: String, ci: Int, edgePx: Float): Float {
        val len = text.length
        if (len == 0 || layout.lineCount == 0) return 0f
        val c = ci.coerceIn(0, len)
        val targetLine = if (c >= len) layout.lineCount - 1 else layout.getLineForOffset(c)
        var sum = 0f
        for (vl in 0 until targetLine) {
            sum += (layout.getLineRight(vl) - layout.getLineLeft(vl)) + edgePx
        }
        val x = if (c >= len) layout.getLineRight(targetLine) else layout.getPrimaryHorizontal(c)
        return sum + (x - layout.getLineLeft(targetLine)).coerceAtLeast(0f)
    }

    private fun findAnchorIndex(lines: List<SyncedLyricLine>, songPosMs: Long, leadMs: Long): Int {
        if (lines.isEmpty()) return 0
        val queryMs = songPosMs + leadMs
        var best = 0
        for (i in lines.indices) {
            if (lines[i].startMs <= queryMs) {
                best = i
            } else {
                break
            }
        }
        return best
    }

    /**
     * Smoothly blends row [index] between inactive (0f) and active (1f) over 260 ms
     * so scale and alpha never snap abruptly on line change.
     */
    private fun computeActiveWeight(
        lines: List<SyncedLyricLine>,
        index: Int,
        anchorIdx: Int,
        songPosMs: Long,
    ): Float {
        val line = lines[index]
        val transMs = 260f
        if (index == anchorIdx) {
            if (songPosMs < line.startMs) {
                // Before the first line starts, stay softly dimmed until vocal begins
                val pre = ((songPosMs - (line.startMs - transMs.toLong())).toFloat() / transMs).coerceIn(0f, 1f)
                return smoothstep01(pre) * 0.35f
            }
            val sinceStart = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
            return smoothstep01((sinceStart / transMs).coerceIn(0f, 1f))
        }
        // Outgoing previous line smoothly steps back over 260 ms after next line begins
        if (index == anchorIdx - 1) {
            val nextStart = lines[anchorIdx].startMs
            val sinceNext = (songPosMs - nextStart).coerceAtLeast(0L).toFloat()
            return 1f - smoothstep01((sinceNext / transMs).coerceIn(0f, 1f))
        }
        return 0f
    }

    /**
     * Deterministic critically-damped glide trajectory (`OMEGA = 9f`, exact match to `ScrollGlide`).
     * Simulates at most the last [MAX_SEGMENTS] line transitions up to [anchorIdx].
     */
    private fun buildGlideTrajectory(
        lines: List<SyncedLyricLine>,
        tops: FloatArray,
        viewportH: Float,
        anchorFrac: Float,
        anchorIdx: Int,
        leadMs: Long,
    ) {
        val firstIdx = (anchorIdx - (MAX_SEGMENTS - 1)).coerceAtLeast(0)
        segCount = 0

        fun targetFor(idx: Int): Float = tops[idx] - viewportH * anchorFrac

        // Initial settled segment at firstIdx
        val initTarget = targetFor(firstIdx)
        val initStart = (lines[firstIdx].startMs - leadMs).coerceAtLeast(0L)
        segStartMs[0] = if (firstIdx == 0) 0L else initStart
        segFrom[0] = initTarget
        segVel[0] = 0f
        segTo[0] = initTarget
        segCount = 1

        for (i in (firstIdx + 1)..anchorIdx) {
            val tMs = (lines[i].startMs - leadMs).coerceAtLeast(segStartMs[segCount - 1])
            val prevIdx = segCount - 1
            val dt = ((tMs - segStartMs[prevIdx]).coerceAtLeast(0L)) / 1000f
            val c1 = segFrom[prevIdx] - segTo[prevIdx]
            val c2 = segVel[prevIdx] + OMEGA * c1
            val decay = exp(-OMEGA * dt)
            val curVal = segTo[prevIdx] + (c1 + c2 * dt) * decay
            val curVel = (c2 - OMEGA * (c1 + c2 * dt)) * decay
            val nextTarget = targetFor(i)

            if (segCount < MAX_SEGMENTS) {
                segStartMs[segCount] = tMs
                segFrom[segCount] = curVal
                segVel[segCount] = curVel
                segTo[segCount] = nextTarget
                segCount++
            }
        }
    }

    private fun evaluateGlide(evalMs: Long): Float {
        if (segCount <= 0) return 0f
        var s = segCount - 1
        while (s > 0 && segStartMs[s] > evalMs) {
            s--
        }
        if (segStartMs[s] > evalMs) return segFrom[s]
        val dt = ((evalMs - segStartMs[s]).coerceAtLeast(0L)) / 1000f
        val c1 = segFrom[s] - segTo[s]
        val c2 = segVel[s] + OMEGA * c1
        return segTo[s] + (c1 + c2 * dt) * exp(-OMEGA * dt)
    }

    private fun ensureMeasured(
        lines: List<SyncedLyricLine>,
        maxWidthPx: Int,
        textSizePx: Float,
        typeface: Typeface,
        alignment: Layout.Alignment,
    ): MeasuredCache {
        val textSizeBucket = (textSizePx * 4f).roundToInt()
        var hash = 17
        for (i in lines.indices) {
            hash = 31 * hash + lines[i].text.hashCode()
            hash = 31 * hash + lines[i].startMs.toInt()
        }
        val key = CacheKey(lines.size, hash, maxWidthPx, textSizeBucket, typeface, alignment)
        cache?.let { if (it.key == key) return it }

        val rowPadPx = (textSizePx * 0.36f).coerceAtLeast(6f)
        val waveRefPx = (textSizePx * 2.7f).coerceAtLeast(36f)
        val layouts = Array(lines.size) { idx ->
            val tp = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                this.typeface = typeface
                textSize = textSizePx
                letterSpacing = 0.006f
            }
            val text = lines[idx].text
            StaticLayout.Builder.obtain(text, 0, text.length, tp, maxWidthPx)
                .setAlignment(alignment)
                .setLineSpacing(0f, 1.18f)
                .setIncludePad(false)
                .build()
        }

        val tops = FloatArray(lines.size)
        val heights = FloatArray(lines.size)
        var y = 0f
        for (i in lines.indices) {
            tops[i] = y
            val h = layouts[i].height.toFloat() + rowPadPx * 2f
            heights[i] = h
            y += h
        }

        return MeasuredCache(key, layouts, tops, heights, rowPadPx, waveRefPx).also { cache = it }
    }

    private fun ensureEdgeShader(edgePx: Float) {
        if (abs(cachedEdgePx - edgePx) < 0.25f) return
        cachedEdgePx = edgePx
        sweepEdgePaint.shader = LinearGradient(
            0f,
            0f,
            edgePx,
            0f,
            Color.TRANSPARENT,
            Color.BLACK,
            Shader.TileMode.CLAMP,
        )
    }

    private fun ensureViewportMask(viewportH: Float, topFadeFrac: Float, bottomFadeFrac: Float) {
        if (abs(cachedMaskHeight - viewportH) < 0.5f &&
            abs(cachedTopFadeFrac - topFadeFrac) < 0.005f &&
            abs(cachedBotFadeFrac - bottomFadeFrac) < 0.005f
        ) {
            return
        }
        cachedMaskHeight = viewportH
        cachedTopFadeFrac = topFadeFrac
        cachedBotFadeFrac = bottomFadeFrac
        viewportMaskPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            viewportH,
            intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
            floatArrayOf(0f, topFadeFrac.coerceIn(0.02f, 0.30f), bottomFadeFrac.coerceIn(0.70f, 0.98f), 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun smoothstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        /** Exact critically-damped frequency from VALORA ScrollGlide (halfway ~0.19s, settled ~0.75s). */
        private const val OMEGA = 9.0f
        private const val MAX_SEGMENTS = 8
    }
}
