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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure deterministic Android Canvas lyrics animation engine for Music to Video.
 *
 * Powers all 100 lyric animation presets (50 Gaya iPhone + 50 Premium) on top of VALORA's
 * Reference 1 karaoke sweep + critically-damped multi-line scroll architecture:
 * - Zero per-frame layout allocations (bounded StaticLayout cache).
 * - 100% deterministic function of [songPosMs]: live preview, paused seek, and MP4 export
 *   produce pixel-identical frames at every timestamp with zero drift or flicker.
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
        val letterSpacingBucket: Int,
        val lineSpacingBucket: Int,
    )

    private var cache: MeasuredCache? = null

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

    private val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    // Reusable 8-segment buffer for deterministic critically-damped scroll glide
    private val segStartMs = LongArray(MAX_SEGMENTS)
    private val segFrom = FloatArray(MAX_SEGMENTS)
    private val segVel = FloatArray(MAX_SEGMENTS)
    private val segTo = FloatArray(MAX_SEGMENTS)
    private var segCount = 0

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
        preset: LyricAnimationSpec = LyricAnimations.default,
    ) {
        if (lines.isEmpty()) return
        val viewportH = (bottom - top)
        if (viewportH <= 8f || maxWidth <= 24f) return

        val widthInt = maxWidth.roundToInt().coerceAtLeast(32)
        val measured = ensureMeasured(
            lines = lines,
            maxWidthPx = widthInt,
            textSizePx = textSizePx,
            typeface = typeface,
            alignment = alignment,
            letterSpacingExtra = preset.letterSpacingExtra,
            lineSpacingMult = preset.lineSpacingMult,
        )
        val layouts = measured.layouts
        val tops = measured.tops
        val heights = measured.heights
        val rowPad = measured.rowPadPx

        val hasWordTiming = lines.any { it.words.isNotEmpty() }
        val scrollLeadMs = if (hasWordTiming) 0L else 220L

        val anchorIdx = findAnchorIndex(lines, songPosMs, scrollLeadMs)
        val clampedAnchor = anchorIdx.coerceIn(0, lines.lastIndex)

        val omega = preset.omega.coerceIn(5.0f, 18.0f)
        buildGlideTrajectory(lines, tops, viewportH, anchorFrac, clampedAnchor, scrollLeadMs, omega)

        val edgePx = (textSizePx * preset.edgeWidthFactor).coerceIn(4f, 52f)
        val wordOffsetPx = edgePx * 0.50f
        ensureEdgeShader(edgePx)
        ensureViewportMask(viewportH, topFadeFrac, bottomFadeFrac)

        val padX = max(edgePx, textSizePx * 0.7f)
        val layerSave = canvas.saveLayer(left - padX, top, left + maxWidth + padX, bottom, null)
        canvas.translate(left, top)
        canvas.clipRect(-padX, 0f, maxWidth + padX, viewportH)

        val pivotX = when (alignment) {
            Layout.Alignment.ALIGN_CENTER -> maxWidth * 0.5f
            Layout.Alignment.ALIGN_OPPOSITE -> maxWidth
            else -> 0f
        }

        val minRow = (clampedAnchor - 6).coerceAtLeast(0)
        val maxRow = (clampedAnchor + 8).coerceAtMost(lines.lastIndex)
        val tSec = songPosMs / 1000f

        for (i in minRow..maxRow) {
            val line = lines[i]
            val layout = layouts[i]
            val rowTop = tops[i]
            val rowH = heights[i]

            val waveDelayMs = if (i > clampedAnchor && preset.waveDelayMs > 0f) {
                val distPx = (rowTop - tops[clampedAnchor]).coerceAtLeast(0f)
                ((distPx / measured.waveRefPx) * preset.waveDelayMs).coerceIn(0f, 240f).toLong()
            } else {
                0L
            }

            val scrollY = evaluateGlide(songPosMs - waveDelayMs, omega)
            var drawY = rowTop - scrollY

            if (drawY + rowH < -rowPad * 2f || drawY > viewportH + rowPad * 2f) continue

            val activeWeight = computeActiveWeight(lines, i, clampedAnchor, songPosMs)
            val dist = abs(i - clampedAnchor).coerceAtMost(5)
            val restAlpha = if (preset.singleFocus) {
                if (dist == 1) 0.16f else 0.04f
            } else {
                max(preset.inactiveBaseAlpha - preset.inactiveStepAlpha * max(dist, 1), preset.inactiveMinAlpha)
            }
            var rowAlpha = lerp(restAlpha, 1.0f, activeWeight).coerceIn(0.02f, 1.0f)
            var rowScale = lerp(preset.inactiveScale, 1.0f + preset.activeScaleBoost, activeWeight)
            var extraTx = 0f
            var extraTy = 0f
            var curtainFrac = 1f

            val isSungNow = i == clampedAnchor && songPosMs >= line.startMs && songPosMs <= line.endMs + 260L
            val sinceStartMs = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
            val enterT = (sinceStartMs / 380f).coerceIn(0f, 1f)
            val enterEase = smoothstep01(enterT)

            // Apply per-preset deterministic motion modulation
            when (preset.motionMode) {
                LyricMotionMode.APPLE_GLIDE, LyricMotionMode.SNAP_GLIDE -> {
                    // Pure Reference 1 critically-damped glide
                }
                LyricMotionMode.ELASTIC_GLIDE -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val dt = sinceStartMs / 1000f
                        val bounce = exp(-7.5f * dt) * sin(14f * dt) * textSizePx * 0.14f
                        extraTy -= bounce
                        rowScale += (exp(-8f * dt) * sin(12f * dt) * 0.028f)
                    }
                }
                LyricMotionMode.SILK_FLOAT -> {
                    extraTy += sin(tSec * 1.45f + i * 0.7f) * textSizePx * 0.055f
                }
                LyricMotionMode.CINEMA_FADE -> {
                    if (i == clampedAnchor) {
                        extraTy += (1f - enterEase) * textSizePx * 0.24f
                        rowAlpha *= (0.35f + 0.65f * enterEase)
                    }
                }
                LyricMotionMode.SLIDE_LEFT -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        extraTx += (1f - enterEase) * textSizePx * 0.62f
                    }
                }
                LyricMotionMode.SLIDE_RIGHT -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        extraTx -= (1f - enterEase) * textSizePx * 0.62f
                    }
                }
                LyricMotionMode.ZOOM_FOCUS -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        rowScale *= lerp(0.88f, 1.0f, enterEase)
                    }
                }
                LyricMotionMode.BEAT_BOUNCE -> {
                    if (isSungNow) {
                        val pulse = abs(sin(tSec * PI.toFloat() * 2.1f))
                        val bump = pulse * pulse * 0.028f * activeWeight
                        rowScale += bump
                        extraTy -= pulse * textSizePx * 0.04f * activeWeight
                    }
                }
                LyricMotionMode.TYPE_REVEAL -> {
                    // Crisp typewriter sweep handled via narrow edgeWidthFactor
                }
                LyricMotionMode.WAVE_SWING -> {
                    if (isSungNow) {
                        extraTx += sin(tSec * 2.1f + i * 0.6f) * textSizePx * 0.10f * activeWeight
                        extraTy += cos(tSec * 1.7f + i * 0.5f) * textSizePx * 0.04f * activeWeight
                    }
                }
                LyricMotionMode.CURTAIN_RISE -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        curtainFrac = (0.18f + 0.82f * enterEase).coerceIn(0f, 1f)
                        extraTy += (1f - enterEase) * textSizePx * 0.18f
                    }
                }
            }

            drawY += extraTy

            canvas.save()
            canvas.translate(extraTx, drawY + rowPad)
            if (curtainFrac < 0.999f) {
                val clipTop = layout.height * (1f - curtainFrac)
                canvas.clipRect(-padX, clipTop - 4f, maxWidth + padX, layout.height + 12f)
            }
            if (abs(rowScale - 1f) > 0.0005f) {
                canvas.scale(rowScale, rowScale, pivotX, layout.height * 0.5f)
            }

            // Optional Premium glowing vertical accent bar next to active line
            if (preset.accentBar && activeWeight > 0.05f && alignment == Layout.Alignment.ALIGN_NORMAL) {
                val barW = max(3f, textSizePx * 0.09f)
                val barX = -barW * 2.4f
                val barCol = if (preset.glowColor != Color.BLACK) preset.glowColor else preset.sungColor
                accentBarPaint.color = Gfx.withAlpha(barCol, activeWeight * 0.92f)
                val barH = layout.height * (0.35f + 0.65f * activeWeight)
                val barTop = (layout.height - barH) * 0.5f
                canvas.drawRoundRect(barX, barTop, barX + barW, barTop + barH, barW * 0.5f, barW * 0.5f, accentBarPaint)
            }

            val effShadow = shadowRadiusPx * preset.glowRadiusFactor
            val effGlowCol = preset.glowColor
            val effGlowAlpha = preset.glowAlpha

            if (isSungNow) {
                val along = computeAlongPx(line, layout, songPosMs, edgePx, wordOffsetPx)
                val fullColor = Gfx.withAlpha(preset.sungColor, rowAlpha)
                val dimColor = Gfx.withAlpha(preset.unsungColor, rowAlpha * preset.unsungAlpha)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = fullColor,
                    dimColor = dimColor,
                    edgePx = edgePx,
                    shadowRadiusPx = effShadow,
                    glowColor = effGlowCol,
                    glowAlpha = effGlowAlpha,
                    rowAlpha = rowAlpha,
                    shimmer = preset.shimmer,
                    tSec = tSec,
                )
            } else {
                val tp = layout.paint
                tp.color = Gfx.withAlpha(preset.unsungColor, rowAlpha)
                if (shadowRadiusPx > 0.5f) {
                    tp.setShadowLayer(
                        shadowRadiusPx * 0.65f,
                        0f,
                        shadowRadiusPx * 0.22f,
                        Gfx.withAlpha(Color.BLACK, 0.42f * rowAlpha),
                    )
                } else {
                    tp.clearShadowLayer()
                }
                layout.draw(canvas)
            }

            canvas.restore()
        }

        // Apply Reference 1 soft vertical fade mask at top (0..13%) and bottom (86..100%)
        canvas.drawRect(-padX, 0f, maxWidth + padX, viewportH, viewportMaskPaint)
        canvas.restoreToCount(layerSave)
    }

    private fun drawSweptLayout(
        canvas: Canvas,
        layout: StaticLayout,
        along: Float,
        fullColor: Int,
        dimColor: Int,
        edgePx: Float,
        shadowRadiusPx: Float,
        glowColor: Int,
        glowAlpha: Float,
        rowAlpha: Float,
        shimmer: Boolean,
        tSec: Float,
    ) {
        val tp = layout.paint
        val total = sweepLength(layout, edgePx)
        val shadowDy = if (glowColor == Color.BLACK) shadowRadiusPx * 0.30f else 0f

        if (along <= 0.5f) {
            tp.color = dimColor
            if (shadowRadiusPx > 0.5f) {
                tp.setShadowLayer(
                    shadowRadiusPx * 0.55f,
                    0f,
                    shadowRadiusPx * 0.20f,
                    Gfx.withAlpha(Color.BLACK, 0.35f * rowAlpha),
                )
            } else {
                tp.clearShadowLayer()
            }
            layout.draw(canvas)
            return
        }

        if (along >= total - 0.5f) {
            tp.color = fullColor
            if (shadowRadiusPx > 0.5f) {
                tp.setShadowLayer(
                    shadowRadiusPx,
                    0f,
                    shadowDy,
                    Gfx.withAlpha(glowColor, glowAlpha * rowAlpha),
                )
            } else {
                tp.clearShadowLayer()
            }
            layout.draw(canvas)
            return
        }

        // Base pass: unsung text in dimmed ink
        tp.color = dimColor
        if (shadowRadiusPx > 0.5f) {
            tp.setShadowLayer(
                shadowRadiusPx * 0.55f,
                0f,
                shadowRadiusPx * 0.20f,
                Gfx.withAlpha(Color.BLACK, 0.35f * rowAlpha),
            )
        } else {
            tp.clearShadowLayer()
        }
        layout.draw(canvas)

        // Swept pass: sung text in full ink clipped per visual line with DST_OUT soft leading edge
        val w = layout.width.toFloat()
        val h = layout.height.toFloat()
        val padY = shadowRadiusPx + 6f
        val sweepSave = canvas.saveLayer(-edgePx, -padY, w + edgePx, h + padY, null)

        tp.color = fullColor
        if (shadowRadiusPx > 0.5f) {
            tp.setShadowLayer(
                shadowRadiusPx,
                0f,
                shadowDy,
                Gfx.withAlpha(glowColor, glowAlpha * rowAlpha),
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

            canvas.save()
            canvas.translate(x - edgePx, top - padY * 0.5f)
            canvas.drawRect(0f, 0f, edgePx, (bottom - top) + padY, sweepEdgePaint)
            canvas.restore()
            break
        }

        // Optional subtle travelling specular shimmer across sung text (Luxury/Premium presets)
        if (shimmer && w > 20f) {
            val bandW = w * 0.28f
            val cycle = ((tSec * 0.55f) % 1f)
            val sx = -bandW + cycle * (w + bandW * 2f)
            shimmerPaint.shader = LinearGradient(
                sx,
                0f,
                sx + bandW,
                0f,
                intArrayOf(Color.TRANSPARENT, 0x55FFFFFF, Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, -padY * 0.5f, w, h + padY * 0.5f, shimmerPaint)
        }

        canvas.restoreToCount(sweepSave)
    }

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
                val pre = ((songPosMs - (line.startMs - transMs.toLong())).toFloat() / transMs).coerceIn(0f, 1f)
                return smoothstep01(pre) * 0.35f
            }
            val sinceStart = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
            return smoothstep01((sinceStart / transMs).coerceIn(0f, 1f))
        }
        if (index == anchorIdx - 1) {
            val nextStart = lines[anchorIdx].startMs
            val sinceNext = (songPosMs - nextStart).coerceAtLeast(0L).toFloat()
            return 1f - smoothstep01((sinceNext / transMs).coerceIn(0f, 1f))
        }
        return 0f
    }

    private fun buildGlideTrajectory(
        lines: List<SyncedLyricLine>,
        tops: FloatArray,
        viewportH: Float,
        anchorFrac: Float,
        anchorIdx: Int,
        leadMs: Long,
        omega: Float,
    ) {
        val firstIdx = (anchorIdx - (MAX_SEGMENTS - 1)).coerceAtLeast(0)
        segCount = 0

        fun targetFor(idx: Int): Float = tops[idx] - viewportH * anchorFrac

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
            val c2 = segVel[prevIdx] + omega * c1
            val decay = exp(-omega * dt)
            val curVal = segTo[prevIdx] + (c1 + c2 * dt) * decay
            val curVel = (c2 - omega * (c1 + c2 * dt)) * decay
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

    private fun evaluateGlide(evalMs: Long, omega: Float): Float {
        if (segCount <= 0) return 0f
        var s = segCount - 1
        while (s > 0 && segStartMs[s] > evalMs) {
            s--
        }
        if (segStartMs[s] > evalMs) return segFrom[s]
        val dt = ((evalMs - segStartMs[s]).coerceAtLeast(0L)) / 1000f
        val c1 = segFrom[s] - segTo[s]
        val c2 = segVel[s] + omega * c1
        return segTo[s] + (c1 + c2 * dt) * exp(-omega * dt)
    }

    private fun ensureMeasured(
        lines: List<SyncedLyricLine>,
        maxWidthPx: Int,
        textSizePx: Float,
        typeface: Typeface,
        alignment: Layout.Alignment,
        letterSpacingExtra: Float,
        lineSpacingMult: Float,
    ): MeasuredCache {
        val textSizeBucket = (textSizePx * 4f).roundToInt()
        val lsBucket = (letterSpacingExtra * 1000f).roundToInt()
        val lineMultBucket = (lineSpacingMult * 100f).roundToInt()
        var hash = 17
        for (i in lines.indices) {
            hash = 31 * hash + lines[i].text.hashCode()
            hash = 31 * hash + lines[i].startMs.toInt()
        }
        val key = CacheKey(lines.size, hash, maxWidthPx, textSizeBucket, typeface, alignment, lsBucket, lineMultBucket)
        cache?.let { if (it.key == key) return it }

        val rowPadPx = (textSizePx * 0.36f).coerceAtLeast(6f)
        val waveRefPx = (textSizePx * 2.7f).coerceAtLeast(36f)
        val layouts = Array(lines.size) { idx ->
            val tp = TextPaint(sharpFlags).apply {
                color = Color.WHITE
                this.typeface = typeface
                textSize = textSizePx
                letterSpacing = letterSpacingExtra
            }
            val text = lines[idx].text
            StaticLayout.Builder.obtain(text, 0, text.length, tp, maxWidthPx)
                .setAlignment(alignment)
                .setLineSpacing(0f, lineSpacingMult)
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
        private const val MAX_SEGMENTS = 8
    }
}
