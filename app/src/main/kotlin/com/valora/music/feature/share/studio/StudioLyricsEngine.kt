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
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure timeline-deterministic Android Canvas lyrics animation engine for Music to Video.
 *
 * Rebuilt from the ground up with 3 completely isolated, independent render pipelines:
 * - [LyricRendererKind.REF1_APPLE_SWEEP_LIST]: Video Referensi 1 (multi-line critically-damped
 *   glide, 20ms cascade wave, soft DST_OUT word-synced karaoke sweep).
 * - [LyricRendererKind.REF2_CLEAN_SINGLE_FADE]: Video Referensi 2 (single stationary slot,
 *   clean 220ms fade-in, crisp solid white hold, clean 200ms fade-out with anti-collision gap).
 * - [LyricRendererKind.REF3_GLOW_APERTURE_SCROLL]: Video Referensi 3 (tight vertical aperture
 *   window with top/bottom soft fade mask, simultaneous 380ms upward slot-glide of outgoing &
 *   incoming lines, and radiant double-pass luminous white outer glow).
 *
 * Architectural guarantees:
 * - Zero frame-to-frame animation state: every property (position, opacity, scale, sweep, glow)
 *   is a pure deterministic function of [songPosMs]. Seek, pause, resume, song switch, and MP4
 *   export produce pixel-identical frames at every timestamp.
 * - Zero per-frame StaticLayout allocations: bounded layout cache keyed by content hash, width,
 *   text size, typeface, alignment, and spacing.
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

    /**
     * Explicit per-line timeline window guaranteeing synchronized entry, hold, exit,
     * and zero overlap/collision when adjacent lines are close together.
     */
    private data class LyricTimelineWindow(
        val inStartMs: Long,
        val inEndMs: Long,
        val outStartMs: Long,
        val outEndMs: Long,
    )

    private var cache: MeasuredCache? = null

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

    // Reference 1 soft leading sweep mask (DST_OUT)
    private val sweepEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private var cachedEdgePx = -1f

    // Reference 1 full viewport vertical fade mask (DST_IN)
    private val viewportMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var cachedMaskHeight = -1f
    private var cachedTopFadeFrac = -1f
    private var cachedBotFadeFrac = -1f

    // Reference 3 tight vertical aperture fade mask (DST_IN)
    private val apertureMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var cachedApertureTop = -1f
    private var cachedApertureBottom = -1f

    // Reusable 8-segment buffer for Reference 1 deterministic critically-damped scroll glide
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

        when (preset.rendererKind) {
            LyricRendererKind.REF1_APPLE_SWEEP_LIST -> {
                drawReference1AppleSweep(
                    canvas = canvas,
                    lines = lines,
                    measured = measured,
                    songPosMs = songPosMs,
                    left = left,
                    top = top,
                    maxWidth = maxWidth,
                    viewportH = viewportH,
                    textSizePx = textSizePx,
                    alignment = alignment,
                    anchorFrac = anchorFrac,
                    topFadeFrac = topFadeFrac,
                    bottomFadeFrac = bottomFadeFrac,
                    shadowRadiusPx = shadowRadiusPx,
                    preset = preset,
                )
            }

            LyricRendererKind.REF2_CLEAN_SINGLE_FADE -> {
                drawReference2CleanSingleFade(
                    canvas = canvas,
                    lines = lines,
                    measured = measured,
                    songPosMs = songPosMs,
                    left = left,
                    top = top,
                    maxWidth = maxWidth,
                    viewportH = viewportH,
                    textSizePx = textSizePx,
                    shadowRadiusPx = shadowRadiusPx,
                    preset = preset,
                )
            }

            LyricRendererKind.REF3_GLOW_APERTURE_SCROLL -> {
                drawReference3GlowApertureScroll(
                    canvas = canvas,
                    lines = lines,
                    measured = measured,
                    songPosMs = songPosMs,
                    left = left,
                    top = top,
                    maxWidth = maxWidth,
                    viewportH = viewportH,
                    textSizePx = textSizePx,
                    shadowRadiusPx = shadowRadiusPx,
                    preset = preset,
                )
            }
        }
    }

    // =========================================================================
    // PIPELINE 1 — REFERENSI 1 (Apple Music / VALORA Reference 1 Sweep & Glide)
    // =========================================================================
    private fun drawReference1AppleSweep(
        canvas: Canvas,
        lines: List<SyncedLyricLine>,
        measured: MeasuredCache,
        songPosMs: Long,
        left: Float,
        top: Float,
        maxWidth: Float,
        viewportH: Float,
        textSizePx: Float,
        alignment: Layout.Alignment,
        anchorFrac: Float,
        topFadeFrac: Float,
        bottomFadeFrac: Float,
        shadowRadiusPx: Float,
        preset: LyricAnimationSpec,
    ) {
        val layouts = measured.layouts
        val tops = measured.tops
        val heights = measured.heights
        val rowPad = measured.rowPadPx

        val hasWordTiming = lines.any { it.words.isNotEmpty() }
        val scrollLeadMs = if (hasWordTiming) 0L else 220L

        val anchorIdx = findAnchorIndex(lines, songPosMs, scrollLeadMs).coerceIn(0, lines.lastIndex)
        val omega = preset.omega.coerceIn(5.0f, 18.0f)
        val effectiveAnchor = preset.positionAnchorFrac.coerceIn(0.15f, 0.85f)
        buildGlideTrajectory(lines, tops, heights, viewportH, effectiveAnchor, anchorIdx, scrollLeadMs, omega)

        val edgePx = (textSizePx * preset.edgeWidthFactor).coerceIn(4f, 52f)
        val wordOffsetPx = edgePx * 0.50f
        ensureEdgeShader(edgePx)
        ensureViewportMask(viewportH, topFadeFrac, bottomFadeFrac)

        val padX = max(edgePx, textSizePx * 0.7f)
        val layerSave = canvas.saveLayer(left - padX, top, left + maxWidth + padX, top + viewportH, null)
        canvas.translate(left, top)
        canvas.clipRect(-padX, 0f, maxWidth + padX, viewportH)

        val pivotX = when (alignment) {
            Layout.Alignment.ALIGN_CENTER -> maxWidth * 0.5f
            Layout.Alignment.ALIGN_OPPOSITE -> maxWidth
            else -> 0f
        }

        val minRow = (anchorIdx - 6).coerceAtLeast(0)
        val maxRow = (anchorIdx + 8).coerceAtMost(lines.lastIndex)

        for (i in minRow..maxRow) {
            val line = lines[i]
            val layout = layouts[i]
            val rowTop = tops[i]
            val rowH = heights[i]

            val waveDelayMs = if (i > anchorIdx && preset.waveDelayMs > 0f) {
                val distPx = (rowTop - tops[anchorIdx]).coerceAtLeast(0f)
                ((distPx / measured.waveRefPx) * preset.waveDelayMs).coerceIn(0f, 240f).toLong()
            } else {
                0L
            }

            val scrollY = evaluateGlide(songPosMs - waveDelayMs, omega)
            val drawY = rowTop - scrollY
            if (drawY + rowH < -rowPad * 2f || drawY > viewportH + rowPad * 2f) continue

            val activeWeight = computeRef1ActiveWeight(lines, i, anchorIdx, songPosMs, preset.transitionDurationMs.toFloat())
            val dist = abs(i - anchorIdx).coerceAtMost(5)
            val restAlpha = max(
                preset.inactiveBaseOpacity - preset.inactiveStepOpacity * max(dist, 1),
                preset.inactiveMinOpacity,
            )
            val rowAlpha = lerp(restAlpha, preset.activeOpacity, activeWeight).coerceIn(0.02f, 1.0f)
            val rowScale = lerp(preset.inactiveScale, preset.activeScale, activeWeight)
            val isSungNow = i == anchorIdx && songPosMs >= line.startMs && songPosMs <= line.endMs + 260L

            canvas.save()
            canvas.translate(0f, drawY + rowPad)
            if (abs(rowScale - 1f) > 0.0005f) {
                canvas.scale(rowScale, rowScale, pivotX, layout.height * 0.5f)
            }

            if (isSungNow) {
                val along = computeAlongPx(line, layout, songPosMs, edgePx, wordOffsetPx)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = Gfx.withAlpha(preset.textColor, rowAlpha),
                    dimColor = Gfx.withAlpha(preset.textColor, rowAlpha * preset.unsungOpacity),
                    edgePx = edgePx,
                    shadowRadiusPx = shadowRadiusPx * preset.glowRadiusFactor,
                    glowColor = preset.glowColor,
                    glowAlpha = preset.glowAlpha,
                    rowAlpha = rowAlpha,
                )
            } else {
                val tp = layout.paint
                tp.color = Gfx.withAlpha(preset.textColor, rowAlpha)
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

        canvas.drawRect(-padX, 0f, maxWidth + padX, viewportH, viewportMaskPaint)
        canvas.restoreToCount(layerSave)
    }

    // =========================================================================
    // PIPELINE 2 — REFERENSI 2 (Video Referensi 2: Clean Single-Slot Fade)
    // =========================================================================
    private fun drawReference2CleanSingleFade(
        canvas: Canvas,
        lines: List<SyncedLyricLine>,
        measured: MeasuredCache,
        songPosMs: Long,
        left: Float,
        top: Float,
        maxWidth: Float,
        viewportH: Float,
        textSizePx: Float,
        shadowRadiusPx: Float,
        preset: LyricAnimationSpec,
    ) {
        val activeIdx = findStrictActiveLineIndex(lines, songPosMs, preset.delayMs)
        if (activeIdx < 0) return

        val window = computeSingleSlotTimeline(lines, activeIdx, preset)
        if (songPosMs < window.inStartMs || songPosMs > window.outEndMs) return

        val inDur = (window.inEndMs - window.inStartMs).coerceAtLeast(1L).toFloat()
        val outDur = (window.outEndMs - window.outStartMs).coerceAtLeast(1L).toFloat()

        val inT = ((songPosMs - window.inStartMs).toFloat() / inDur).coerceIn(0f, 1f)
        val outT = if (songPosMs <= window.outStartMs) {
            0f
        } else {
            ((songPosMs - window.outStartMs).toFloat() / outDur).coerceIn(0f, 1f)
        }

        val inAlpha = easeCubicOut(inT)
        val outAlpha = 1f - easeCubicInOut(outT)
        val alpha = (inAlpha * outAlpha * preset.activeOpacity).coerceIn(0f, 1f)
        if (alpha <= 0.005f) return

        val layout = measured.layouts[activeIdx]
        val slotCenterY = top + viewportH * preset.positionAnchorFrac
        // Imperceptible micro-settle on fade-in, 100% stationary during hold & fade-out
        val microShiftY = (1f - inAlpha) * textSizePx * preset.enterShiftYFactor
        val drawY = slotCenterY - layout.height * 0.5f + microShiftY

        val tp = layout.paint
        tp.color = Gfx.withAlpha(preset.textColor, alpha)
        val effShadow = shadowRadiusPx * preset.glowRadiusFactor
        if (effShadow > 0.5f) {
            tp.setShadowLayer(
                effShadow,
                0f,
                effShadow * 0.25f,
                Gfx.withAlpha(preset.glowColor, preset.glowAlpha * alpha),
            )
        } else {
            tp.clearShadowLayer()
        }

        canvas.save()
        canvas.clipRect(left - 12f, top, left + maxWidth + 12f, top + viewportH)
        canvas.translate(left, drawY)
        layout.draw(canvas)
        canvas.restore()
    }

    // =========================================================================
    // PIPELINE 3 — REFERENSI 3 (Video Referensi 3: Tight Aperture Scroll + Glow)
    // =========================================================================
    private fun drawReference3GlowApertureScroll(
        canvas: Canvas,
        lines: List<SyncedLyricLine>,
        measured: MeasuredCache,
        songPosMs: Long,
        left: Float,
        top: Float,
        maxWidth: Float,
        viewportH: Float,
        textSizePx: Float,
        shadowRadiusPx: Float,
        preset: LyricAnimationSpec,
    ) {
        val layouts = measured.layouts
        val curIdx = findAnchorIndex(lines, songPosMs, 0L)
        if (curIdx < 0 || curIdx > lines.lastIndex) return
        val curLine = lines[curIdx]

        // Hide completely before first lyric starts or well after last lyric ends
        val transMs = preset.transitionDurationMs.coerceAtLeast(120L)
        if (songPosMs < curLine.startMs - 40L) return
        val lastLineEnd = lines.last().endMs
        val tailFadeOut = if (curIdx == lines.lastIndex && songPosMs > lastLineEnd) {
            1f - easeCubicInOut(((songPosMs - lastLineEnd).toFloat() / transMs).coerceIn(0f, 1f))
        } else {
            1f
        }
        if (tailFadeOut <= 0.005f) return

        val curLayout = layouts[curIdx]
        val prevIdx = curIdx - 1
        val prevLayout = if (prevIdx >= 0) layouts[prevIdx] else null

        val sinceStartMs = (songPosMs - curLine.startMs).coerceAtLeast(0L)
        val rawT = (sinceStartMs.toFloat() / transMs.toFloat()).coerceIn(0f, 1f)
        val scrollEase = easeQuinticOut(rawT)

        // Slot geometry: tight vertical aperture window centered at positionAnchorFrac
        val slotCenterY = viewportH * preset.positionAnchorFrac
        val baseLineH = max(curLayout.height.toFloat(), textSizePx * 1.35f)
        val glideDist = max(baseLineH * preset.enterShiftYFactor, textSizePx * 1.65f)
        val apertureH = max(baseLineH * preset.apertureHeightFactor, textSizePx * 3.15f)
            .coerceAtMost(viewportH * 0.92f)
        val apTop = (slotCenterY - apertureH * 0.5f).coerceAtLeast(0f)
        val apBot = (slotCenterY + apertureH * 0.5f).coerceAtMost(viewportH)

        ensureApertureMask(apTop, apBot)

        val glowPad = max(textSizePx * 0.9f, shadowRadiusPx * preset.glowRadiusFactor * 1.8f)
        val layerSave = canvas.saveLayer(
            left - glowPad,
            top + apTop - 4f,
            left + maxWidth + glowPad,
            top + apBot + 4f,
            null,
        )
        canvas.translate(left, top)
        canvas.clipRect(-glowPad, apTop, maxWidth + glowPad, apBot)

        // 1. Outgoing previous line gliding UP out through the top fade edge
        if (prevLayout != null && rawT < 0.999f) {
            val prevLine = lines[prevIdx]
            // Only animate outgoing line if it wasn't separated by a long instrumental gap
            val gapMs = (curLine.startMs - prevLine.endMs).coerceAtLeast(0L)
            if (gapMs < 1800L) {
                val outY = slotCenterY - prevLayout.height * 0.5f - scrollEase * glideDist
                val outAlpha = (1f - easeCubicInOut(rawT)).coerceIn(0f, 1f) * tailFadeOut
                if (outAlpha > 0.01f) {
                    drawLuminousWhiteLayout(
                        canvas = canvas,
                        layout = prevLayout,
                        drawY = outY,
                        alpha = outAlpha,
                        textSizePx = textSizePx,
                        shadowRadiusPx = shadowRadiusPx,
                        preset = preset,
                    )
                }
            }
        }

        // 2. Incoming / active line gliding UP from the bottom fade edge into the exact center
        val inY = slotCenterY - curLayout.height * 0.5f + (1f - scrollEase) * glideDist
        val inAlpha = (0.15f + 0.85f * easeCubicOut(rawT)).coerceIn(0f, 1f) * tailFadeOut
        if (inAlpha > 0.01f) {
            drawLuminousWhiteLayout(
                canvas = canvas,
                layout = curLayout,
                drawY = inY,
                alpha = inAlpha,
                textSizePx = textSizePx,
                shadowRadiusPx = shadowRadiusPx,
                preset = preset,
            )
        }

        // Apply tight vertical top/bottom aperture fade mask (matches Video Referensi 3 edge clipping)
        canvas.drawRect(-glowPad, apTop, maxWidth + glowPad, apBot, apertureMaskPaint)
        canvas.restoreToCount(layerSave)
    }

    /**
     * Double-pass soft luminous white halo bloom matching Video Referensi 3 (`1000920060.mp4`).
     */
    private fun drawLuminousWhiteLayout(
        canvas: Canvas,
        layout: StaticLayout,
        drawY: Float,
        alpha: Float,
        textSizePx: Float,
        shadowRadiusPx: Float,
        preset: LyricAnimationSpec,
    ) {
        val tp = layout.paint
        val outerRadius = max(textSizePx * 0.34f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(24f)
        val innerRadius = (outerRadius * 0.45f).coerceAtLeast(2.5f)

        canvas.save()
        canvas.translate(0f, drawY)

        if (preset.doublePassBloom) {
            // Pass 1: wide soft luminous white outer bloom
            tp.color = Gfx.withAlpha(preset.textColor, alpha * 0.42f)
            tp.setShadowLayer(
                outerRadius,
                0f,
                0f,
                Gfx.withAlpha(preset.glowColor, preset.glowAlpha * alpha * 0.78f),
            )
            layout.draw(canvas)
        }

        // Pass 2: crisp pure white core with tight inner glow
        tp.color = Gfx.withAlpha(preset.textColor, alpha)
        tp.setShadowLayer(
            innerRadius,
            0f,
            0f,
            Gfx.withAlpha(preset.glowColor, preset.glowAlpha * alpha * 0.90f),
        )
        layout.draw(canvas)
        canvas.restore()
    }

    // =========================================================================
    // TIMELINE & SYNC HELPERS (Single Source of Truth)
    // =========================================================================

    private fun computeSingleSlotTimeline(
        lines: List<SyncedLyricLine>,
        index: Int,
        preset: LyricAnimationSpec,
    ): LyricTimelineWindow {
        val line = lines[index]
        val start = line.startMs + preset.delayMs
        val rawEnd = line.endMs.coerceAtLeast(start + 240L)
        val nextStart = if (index < lines.lastIndex) lines[index + 1].startMs + preset.delayMs else Long.MAX_VALUE
        // Anti-collision clamping: ensure outgoing fade finishes cleanly before next line starts
        val maxAllowedEnd = if (nextStart < Long.MAX_VALUE) {
            (nextStart - preset.minGapBeforeNextMs).coerceAtLeast(start + 160L)
        } else {
            rawEnd
        }
        val outEnd = min(rawEnd, maxAllowedEnd).coerceAtLeast(start + 160L)
        val totalDur = (outEnd - start).coerceAtLeast(160L)
        val inDur = min(preset.animInDurationMs, (totalDur * 0.38f).toLong().coerceAtLeast(60L))
        val outDur = min(preset.animOutDurationMs, (totalDur * 0.36f).toLong().coerceAtLeast(60L))
        val inEnd = start + inDur
        val outStart = (outEnd - outDur).coerceAtLeast(inEnd)
        return LyricTimelineWindow(
            inStartMs = start,
            inEndMs = inEnd,
            outStartMs = outStart,
            outEndMs = outEnd,
        )
    }

    private fun findStrictActiveLineIndex(
        lines: List<SyncedLyricLine>,
        songPosMs: Long,
        delayMs: Long,
    ): Int {
        var active = -1
        for (i in lines.indices) {
            val s = lines[i].startMs + delayMs
            if (songPosMs >= s) {
                active = i
            } else {
                break
            }
        }
        return active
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
            val l = layout.getLineLeft(vl)
            val r = layout.getLineRight(vl)
            val t = layout.getLineTop(vl).toFloat()
            val b = layout.getLineBottom(vl).toFloat()
            val len = (r - l) + edgePx

            if (along >= cum + len) {
                canvas.save()
                canvas.clipRect(-edgePx, t - padY * 0.5f, w + edgePx, b + padY * 0.5f)
                layout.draw(canvas)
                canvas.restore()
                cum += len
                continue
            }

            val x = l + (along - cum)
            canvas.save()
            canvas.clipRect(-edgePx, t - padY * 0.5f, x, b + padY * 0.5f)
            layout.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate(x - edgePx, t - padY * 0.5f)
            canvas.drawRect(0f, 0f, edgePx, (b - t) + padY, sweepEdgePaint)
            canvas.restore()
            break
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
        if (lines.isEmpty()) return -1
        val queryMs = songPosMs + leadMs
        var best = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= queryMs) {
                best = i
            } else {
                break
            }
        }
        return if (best < 0) 0 else best
    }

    private fun computeRef1ActiveWeight(
        lines: List<SyncedLyricLine>,
        index: Int,
        anchorIdx: Int,
        songPosMs: Long,
        transMs: Float,
    ): Float {
        val line = lines[index]
        val safeTrans = transMs.coerceAtLeast(80f)
        if (index == anchorIdx) {
            if (songPosMs < line.startMs) {
                val pre = ((songPosMs - (line.startMs - safeTrans.toLong())).toFloat() / safeTrans).coerceIn(0f, 1f)
                return smoothstep01(pre) * 0.35f
            }
            val sinceStart = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
            return smoothstep01((sinceStart / safeTrans).coerceIn(0f, 1f))
        }
        if (index == anchorIdx - 1) {
            val nextStart = lines[anchorIdx].startMs
            val sinceNext = (songPosMs - nextStart).coerceAtLeast(0L).toFloat()
            return 1f - smoothstep01((sinceNext / safeTrans).coerceIn(0f, 1f))
        }
        return 0f
    }

    private fun buildGlideTrajectory(
        lines: List<SyncedLyricLine>,
        tops: FloatArray,
        heights: FloatArray,
        viewportH: Float,
        anchorFrac: Float,
        anchorIdx: Int,
        leadMs: Long,
        omega: Float,
    ) {
        val firstIdx = (anchorIdx - (MAX_SEGMENTS - 1)).coerceAtLeast(0)
        segCount = 0

        fun targetFor(idx: Int): Float = (tops[idx] + heights[idx] * 0.5f) - viewportH * anchorFrac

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
            hash = 31 * hash + lines[i].endMs.toInt()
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

    private fun ensureApertureMask(apTop: Float, apBot: Float) {
        if (abs(cachedApertureTop - apTop) < 0.5f && abs(cachedApertureBottom - apBot) < 0.5f) return
        cachedApertureTop = apTop
        cachedApertureBottom = apBot
        apertureMaskPaint.shader = LinearGradient(
            0f,
            apTop,
            0f,
            apBot,
            intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
            floatArrayOf(0f, 0.28f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun smoothstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun easeCubicOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv
    }

    private fun easeCubicInOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    private fun easeQuinticOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv * inv * inv * inv
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        private const val MAX_SEGMENTS = 8
    }
}
