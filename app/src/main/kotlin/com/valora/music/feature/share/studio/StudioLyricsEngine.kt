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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure timeline-deterministic Android Canvas lyrics animation engine for Music to Video.
 *
 * Built with 5 completely isolated, independent render pipelines — one per reference video:
 * - [LyricRendererKind.REF1_CLEAN_FADE]: Referensi 1 (1000920108.mp4) — Single centered stationary
 *   line, clean 200ms fade-in, solid crisp white hold, clean 180ms fade-out with anti-collision gap.
 * - [LyricRendererKind.REF2_WORD_GLOW_REVEAL]: Referensi 2 (1000920112.mp4) — Single centered line,
 *   word-by-word progressive reveal from hidden with soft warm-blush glow transitioning to crisp
 *   luminous pure white, then clean line fade-out.
 * - [LyricRendererKind.REF3_WORD_ACCENT_POP]: Referensi 3 (1000920113.mp4) — Left-aligned compact
 *   block, word-by-word pop-in from hidden where the active spoken word illuminates in vivid red
 *   glow (#FF4554) before settling to white, exiting with an upward ghost-blur dissolve.
 * - [LyricRendererKind.REF4_WORD_KINETIC_SHEEN]: Referensi 4 (1000920114.mp4) — Centered block,
 *   word-by-word kinetic horizontal slide + scale-in from hidden with a diagonal glossy specular
 *   shimmer sweep across the revealed phrase, then clean fade-out.
 * - [LyricRendererKind.REF5_APERTURE_LUMINOUS_SCROLL]: Referensi 5 (1000920060.mp4) — Tight
 *   vertical aperture window with top/bottom soft fade mask, simultaneous 380ms Quintic Ease-Out
 *   upward slot-glide of outgoing & incoming lines, and double-pass luminous white outer bloom.
 *
 * Architectural guarantees:
 * - Zero frame-to-frame animation state: every property (position, opacity, scale, color, glow,
 *   shimmer) is a pure deterministic function of [songPosMs]. Seek, pause, resume, preset switch,
 *   and MP4 export produce identical frames at every timestamp.
 * - Zero cross-preset contamination: switching presets immediately isolates layout, alignment,
 *   spacing, and render path via [CacheKey] and independent pipeline methods.
 */
internal class StudioLyricsEngine {

    private data class WordToken(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val x: Float,
        val baselineY: Float,
        val width: Float,
        val centerY: Float,
    )

    private class MeasuredCache(
        val key: CacheKey,
        val layouts: Array<StaticLayout>,
        val wordTokens: Array<Array<WordToken>>,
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
     * Explicit per-line timeline window guaranteeing synchronized Start Time, Animation In,
     * Hold, Animation Out, End Time, and zero overlap/collision between adjacent lines.
     */
    private data class LyricTimelineWindow(
        val inStartMs: Long,
        val inEndMs: Long,
        val outStartMs: Long,
        val outEndMs: Long,
    )

    private var cache: MeasuredCache? = null

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG

    // Reusable TextPaint for per-word rendering (zero per-frame allocations)
    private val wordPaint = TextPaint(sharpFlags)

    // Referensi 5 tight vertical aperture fade mask (DST_IN)
    private val apertureMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var cachedApertureTop = -1f
    private var cachedApertureBottom = -1f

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
        anchorFrac: Float = 0.50f,
        topFadeFrac: Float = 0.16f,
        bottomFadeFrac: Float = 0.84f,
        shadowRadiusPx: Float = 6f,
        preset: LyricAnimationSpec = LyricAnimations.default,
    ) {
        if (lines.isEmpty()) return
        val viewportH = bottom - top
        if (viewportH <= 8f || maxWidth <= 24f) return

        val widthInt = maxWidth.roundToInt().coerceAtLeast(32)
        val effectiveAlignment = preset.preferredAlignment
        val measured = ensureMeasured(
            lines = lines,
            maxWidthPx = widthInt,
            textSizePx = textSizePx,
            typeface = typeface,
            alignment = effectiveAlignment,
            letterSpacingExtra = preset.letterSpacingExtra,
            lineSpacingMult = preset.lineSpacingMult,
        )

        when (preset.rendererKind) {
            LyricRendererKind.REF1_CLEAN_FADE -> drawRef1CleanFade(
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

            LyricRendererKind.REF2_WORD_GLOW_REVEAL -> drawRef2WordGlowReveal(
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

            LyricRendererKind.REF3_WORD_ACCENT_POP -> drawRef3WordAccentPop(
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

            LyricRendererKind.REF4_WORD_KINETIC_SHEEN -> drawRef4WordKineticSheen(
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

            LyricRendererKind.REF5_APERTURE_LUMINOUS_SCROLL -> drawRef5ApertureLuminousScroll(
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

    // =========================================================================
    // PIPELINE 1 — REFERENSI 1 (1000920108.mp4: Clean Stationary Single Fade)
    // =========================================================================
    private fun drawRef1CleanFade(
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
        val drawY = slotCenterY - layout.height * 0.5f

        val tp = layout.paint
        tp.shader = null
        tp.color = Gfx.withAlpha(preset.textColor, alpha)
        val effShadow = max(textSizePx * 0.12f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(14f)
        if (effShadow > 0.5f) {
            tp.setShadowLayer(
                effShadow,
                0f,
                effShadow * 0.18f,
                Gfx.withAlpha(preset.glowColor, preset.glowAlpha * alpha),
            )
        } else {
            tp.clearShadowLayer()
        }

        canvas.save()
        canvas.clipRect(left - 16f, top, left + maxWidth + 16f, top + viewportH)
        canvas.translate(left, drawY)
        layout.draw(canvas)
        canvas.restore()
    }

    // =========================================================================
    // PIPELINE 2 — REFERENSI 2 (1000920112.mp4: Word-by-Word Warm Blush -> White Glow)
    // =========================================================================
    private fun drawRef2WordGlowReveal(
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

        val outDur = (window.outEndMs - window.outStartMs).coerceAtLeast(1L).toFloat()
        val outT = if (songPosMs <= window.outStartMs) {
            0f
        } else {
            ((songPosMs - window.outStartMs).toFloat() / outDur).coerceIn(0f, 1f)
        }
        val lineOutAlpha = (1f - easeCubicInOut(outT)) * preset.activeOpacity
        if (lineOutAlpha <= 0.005f) return

        val layout = measured.layouts[activeIdx]
        val tokens = measured.wordTokens[activeIdx]
        val slotCenterY = top + viewportH * preset.positionAnchorFrac
        val drawY = slotCenterY - layout.height * 0.5f

        canvas.save()
        canvas.clipRect(left - textSizePx * 0.5f, top, left + maxWidth + textSizePx * 0.5f, top + viewportH)
        canvas.translate(left, drawY)

        if (tokens.isEmpty()) {
            val tp = layout.paint
            tp.shader = null
            tp.color = Gfx.withAlpha(preset.textColor, lineOutAlpha)
            tp.setShadowLayer(
                (shadowRadiusPx * preset.glowRadiusFactor).coerceIn(2f, 18f),
                0f,
                0f,
                Gfx.withAlpha(preset.glowColor, preset.glowAlpha * lineOutAlpha),
            )
            layout.draw(canvas)
            canvas.restore()
            return
        }

        wordPaint.set(layout.paint)
        wordPaint.flags = sharpFlags
        wordPaint.shader = null

        val revealLimitMs = (window.outStartMs - 60L).coerceAtLeast(window.inStartMs + 80L)
        val rawSpanMs = (tokens.last().startMs - tokens.first().startMs).coerceAtLeast(1L)
        val maxAllowedSpanMs = (revealLimitMs - window.inStartMs).coerceAtLeast(80L)
        val timeScale = if (rawSpanMs > maxAllowedSpanMs) maxAllowedSpanMs.toFloat() / rawSpanMs.toFloat() else 1f

        val baseGlowR = max(textSizePx * 0.22f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(20f)

        for (k in tokens.indices) {
            val tok = tokens[k]
            val tokStart = window.inStartMs + ((tok.startMs - tokens.first().startMs).coerceAtLeast(0L) * timeScale).toLong()
            if (songPosMs < tokStart) continue // Strictly hidden before its timestamp

            val elapsed = (songPosMs - tokStart).toFloat()
            val fadeT = (elapsed / preset.animInDurationMs.toFloat().coerceAtLeast(80f)).coerceIn(0f, 1f)
            val fadeEase = easeCubicOut(fadeT)

            // Warm blush/rose tint during entry -> settles to crisp luminous pure white
            val tintT = (elapsed / preset.transitionDurationMs.toFloat().coerceAtLeast(100f)).coerceIn(0f, 1f)
            val tintEase = easeCubicOut(tintT)
            val blendedColor = blendRgb(preset.accentColor, preset.textColor, tintEase)
            val blendedGlow = blendRgb(preset.accentColor, preset.glowColor, tintEase)

            val wordAlpha = (fadeEase * lineOutAlpha).coerceIn(0f, 1f)
            if (wordAlpha <= 0.005f) continue

            val microScale = lerp(preset.enterScale, preset.activeScale, fadeEase)
            val microShiftY = (1f - fadeEase) * textSizePx * preset.enterShiftYFactor

            wordPaint.color = Gfx.withAlpha(blendedColor, wordAlpha)
            wordPaint.setShadowLayer(
                baseGlowR * (0.75f + 0.25f * (1f - tintEase)),
                0f,
                0f,
                Gfx.withAlpha(blendedGlow, preset.glowAlpha * wordAlpha),
            )

            canvas.save()
            if (abs(microShiftY) > 0.05f) {
                canvas.translate(0f, microShiftY)
            }
            if (abs(microScale - 1f) > 0.0005f) {
                canvas.scale(microScale, microScale, tok.x + tok.width * 0.5f, tok.centerY)
            }
            canvas.drawText(tok.text, tok.x, tok.baselineY, wordPaint)
            canvas.restore()
        }

        canvas.restore()
    }

    // =========================================================================
    // PIPELINE 3 — REFERENSI 3 (1000920113.mp4: Word Pop-In + Red Active Accent + Ghost Exit)
    // =========================================================================
    private fun drawRef3WordAccentPop(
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

        val outDur = (window.outEndMs - window.outStartMs).coerceAtLeast(1L).toFloat()
        val outT = if (songPosMs <= window.outStartMs) {
            0f
        } else {
            ((songPosMs - window.outStartMs).toFloat() / outDur).coerceIn(0f, 1f)
        }
        val outEase = easeCubicInOut(outT)
        val lineOutAlpha = (1f - outEase) * preset.activeOpacity
        if (lineOutAlpha <= 0.005f) return

        val layout = measured.layouts[activeIdx]
        val tokens = measured.wordTokens[activeIdx]
        val slotCenterY = top + viewportH * preset.positionAnchorFrac
        val exitShiftY = outEase * textSizePx * preset.exitShiftYFactor
        val drawY = slotCenterY - layout.height * 0.5f + exitShiftY

        canvas.save()
        canvas.clipRect(left - textSizePx * 0.45f, top, left + maxWidth + textSizePx * 0.45f, top + viewportH)
        canvas.translate(left, drawY)

        if (tokens.isEmpty()) {
            val tp = layout.paint
            tp.shader = null
            tp.color = Gfx.withAlpha(preset.textColor, lineOutAlpha)
            layout.draw(canvas)
            canvas.restore()
            return
        }

        wordPaint.set(layout.paint)
        wordPaint.flags = sharpFlags
        wordPaint.shader = null

        val revealLimitMs = (window.outStartMs - 50L).coerceAtLeast(window.inStartMs + 80L)
        val rawSpanMs = (tokens.last().startMs - tokens.first().startMs).coerceAtLeast(1L)
        val maxAllowedSpanMs = (revealLimitMs - window.inStartMs).coerceAtLeast(80L)
        val timeScale = if (rawSpanMs > maxAllowedSpanMs) maxAllowedSpanMs.toFloat() / rawSpanMs.toFloat() else 1f

        val scaledStarts = LongArray(tokens.size) { idx ->
            window.inStartMs + ((tokens[idx].startMs - tokens.first().startMs).coerceAtLeast(0L) * timeScale).toLong()
        }

        val activeGlowR = max(textSizePx * 0.26f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(22f)
        val settleShadowR = max(textSizePx * 0.10f, shadowRadiusPx * 0.65f).coerceAtMost(10f)

        for (k in tokens.indices) {
            val tok = tokens[k]
            val tokStart = scaledStarts[k]
            if (songPosMs < tokStart) continue // Strictly hidden before its timestamp

            val nextStart = if (k < tokens.lastIndex) {
                scaledStarts[k + 1]
            } else {
                min(tokStart + max(240L, tok.endMs - tok.startMs), window.outStartMs)
            }

            val elapsed = (songPosMs - tokStart).toFloat()
            val enterT = (elapsed / preset.animInDurationMs.toFloat().coerceAtLeast(60f)).coerceIn(0f, 1f)
            val enterEase = easeQuadOut(enterT)

            // Vivid red highlight while this word is the active spoken word -> cools smoothly to crisp white
            val cooldownStart = nextStart
            val redStrength = if (songPosMs < cooldownStart) {
                1f
            } else {
                val coolElapsed = (songPosMs - cooldownStart).toFloat()
                1f - easeCubicOut((coolElapsed / preset.transitionDurationMs.toFloat().coerceAtLeast(80f)).coerceIn(0f, 1f))
            }.coerceIn(0f, 1f)

            val wordColor = blendRgb(preset.textColor, preset.accentColor, redStrength)
            val wordAlpha = (enterEase * lineOutAlpha).coerceIn(0f, 1f)
            if (wordAlpha <= 0.005f) continue

            val scale = lerp(preset.enterScale, preset.activeScale, enterEase)
            val enterY = (1f - enterEase) * textSizePx * preset.enterShiftYFactor

            canvas.save()
            if (abs(enterY) > 0.05f) {
                canvas.translate(0f, enterY)
            }
            if (abs(scale - 1f) > 0.0005f) {
                canvas.scale(scale, scale, tok.x + tok.width * 0.5f, tok.centerY)
            }

            // Soft upward ghost-blur pass during phrase exit (matches 1000920113.mp4 dissolve)
            if (preset.exitGhostBlur && outT > 0.02f) {
                val ghostAlpha = (wordAlpha * 0.34f * outT).coerceIn(0f, 0.34f)
                val ghostOffset = -textSizePx * 0.16f * outEase
                wordPaint.color = Gfx.withAlpha(wordColor, ghostAlpha)
                wordPaint.setShadowLayer(
                    activeGlowR * (0.6f + 0.6f * outEase),
                    0f,
                    0f,
                    Gfx.withAlpha(wordColor, ghostAlpha * 0.9f),
                )
                canvas.drawText(tok.text, tok.x, tok.baselineY + ghostOffset, wordPaint)
            }

            wordPaint.color = Gfx.withAlpha(wordColor, wordAlpha)
            if (redStrength > 0.04f) {
                wordPaint.setShadowLayer(
                    activeGlowR * (0.55f + 0.45f * redStrength),
                    0f,
                    0f,
                    Gfx.withAlpha(preset.glowColor, preset.glowAlpha * redStrength * wordAlpha),
                )
            } else {
                wordPaint.setShadowLayer(
                    settleShadowR,
                    0f,
                    settleShadowR * 0.22f,
                    Gfx.withAlpha(Color.BLACK, 0.50f * wordAlpha),
                )
            }
            canvas.drawText(tok.text, tok.x, tok.baselineY, wordPaint)
            canvas.restore()
        }

        canvas.restore()
    }

    // =========================================================================
    // PIPELINE 4 — REFERENSI 4 (1000920114.mp4: Kinetic Word Slide + Glossy Shimmer)
    // =========================================================================
    private fun drawRef4WordKineticSheen(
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

        val outDur = (window.outEndMs - window.outStartMs).coerceAtLeast(1L).toFloat()
        val outT = if (songPosMs <= window.outStartMs) {
            0f
        } else {
            ((songPosMs - window.outStartMs).toFloat() / outDur).coerceIn(0f, 1f)
        }
        val lineOutAlpha = (1f - easeCubicInOut(outT)) * preset.activeOpacity
        if (lineOutAlpha <= 0.005f) return

        val layout = measured.layouts[activeIdx]
        val tokens = measured.wordTokens[activeIdx]
        val slotCenterY = top + viewportH * preset.positionAnchorFrac
        val drawY = slotCenterY - layout.height * 0.5f

        canvas.save()
        canvas.clipRect(left - textSizePx * 0.55f, top, left + maxWidth + textSizePx * 0.55f, top + viewportH)
        canvas.translate(left, drawY)

        if (tokens.isEmpty()) {
            val tp = layout.paint
            tp.shader = null
            tp.color = Gfx.withAlpha(preset.textColor, lineOutAlpha)
            layout.draw(canvas)
            canvas.restore()
            return
        }

        wordPaint.set(layout.paint)
        wordPaint.flags = sharpFlags

        val revealLimitMs = (window.outStartMs - 50L).coerceAtLeast(window.inStartMs + 80L)
        val rawSpanMs = (tokens.last().startMs - tokens.first().startMs).coerceAtLeast(1L)
        val maxAllowedSpanMs = (revealLimitMs - window.inStartMs).coerceAtLeast(80L)
        val timeScale = if (rawSpanMs > maxAllowedSpanMs) maxAllowedSpanMs.toFloat() / rawSpanMs.toFloat() else 1f

        // Deterministic glossy diagonal specular sheen sweeping cleanly across the phrase
        val phraseDur = (window.outEndMs - window.inStartMs).coerceAtLeast(250L).toFloat()
        val phraseProgress = ((songPosMs - window.inStartMs).toFloat() / phraseDur).coerceIn(0f, 1f)
        val sheenBandWidth = max(maxWidth * 0.24f, textSizePx * 2.8f)
        val sheenCenterX = lerp(-sheenBandWidth, maxWidth + sheenBandWidth, phraseProgress)

        val baseGlowR = max(textSizePx * 0.16f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(16f)

        for (k in tokens.indices) {
            val tok = tokens[k]
            val tokStart = window.inStartMs + ((tok.startMs - tokens.first().startMs).coerceAtLeast(0L) * timeScale).toLong()
            if (songPosMs < tokStart) continue // Strictly hidden before its timestamp

            val elapsed = (songPosMs - tokStart).toFloat()
            val enterT = (elapsed / preset.animInDurationMs.toFloat().coerceAtLeast(70f)).coerceIn(0f, 1f)
            val enterEase = easeCubicOut(enterT)

            val wordAlpha = (enterEase * lineOutAlpha).coerceIn(0f, 1f)
            if (wordAlpha <= 0.005f) continue

            val shiftX = (1f - enterEase) * textSizePx * preset.enterShiftXFactor
            val scale = lerp(preset.enterScale, preset.activeScale, enterEase)

            // Glossy diagonal specular highlight shader when shimmer is enabled
            if (preset.shimmerEnabled && tok.width > 4f) {
                val baseSilver = Gfx.withAlpha(0xFFE4E9F2.toInt(), wordAlpha)
                val pureSpec = Gfx.withAlpha(Color.WHITE, wordAlpha)
                val dx = sheenBandWidth * 0.55f
                val diagSlope = textSizePx * 0.35f
                wordPaint.shader = LinearGradient(
                    sheenCenterX - dx,
                    tok.baselineY - textSizePx - diagSlope,
                    sheenCenterX + dx,
                    tok.baselineY + diagSlope,
                    intArrayOf(baseSilver, pureSpec, pureSpec, baseSilver),
                    floatArrayOf(0f, 0.42f, 0.58f, 1f),
                    Shader.TileMode.CLAMP,
                )
            } else {
                wordPaint.shader = null
                wordPaint.color = Gfx.withAlpha(preset.textColor, wordAlpha)
            }

            // Subtle specular bloom boost when the sheen band passes over this word
            val wordMidX = tok.x + tok.width * 0.5f
            val distToSheen = abs(wordMidX - sheenCenterX)
            val sheenBoost = (1f - (distToSheen / sheenBandWidth).coerceIn(0f, 1f))

            wordPaint.setShadowLayer(
                baseGlowR * (0.65f + 0.55f * sheenBoost),
                0f,
                baseGlowR * 0.12f * (1f - sheenBoost),
                Gfx.withAlpha(
                    if (sheenBoost > 0.25f) preset.glowColor else Color.BLACK,
                    (if (sheenBoost > 0.25f) preset.glowAlpha * sheenBoost else 0.45f) * wordAlpha,
                ),
            )

            canvas.save()
            if (abs(shiftX) > 0.05f) {
                canvas.translate(shiftX, 0f)
            }
            if (abs(scale - 1f) > 0.0005f) {
                canvas.scale(scale, scale, tok.x + tok.width * 0.5f, tok.centerY)
            }
            canvas.drawText(tok.text, tok.x, tok.baselineY, wordPaint)
            canvas.restore()
        }

        wordPaint.shader = null
        canvas.restore()
    }

    // =========================================================================
    // PIPELINE 5 — REFERENSI 5 (1000920060.mp4: Tight Aperture Scroll + Luminous Bloom)
    // =========================================================================
    private fun drawRef5ApertureLuminousScroll(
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

        canvas.drawRect(-glowPad, apTop, maxWidth + glowPad, apBot, apertureMaskPaint)
        canvas.restoreToCount(layerSave)
    }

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
        tp.shader = null
        val outerRadius = max(textSizePx * 0.34f, shadowRadiusPx * preset.glowRadiusFactor).coerceAtMost(24f)
        val innerRadius = (outerRadius * 0.45f).coerceAtLeast(2.5f)

        canvas.save()
        canvas.translate(0f, drawY)

        if (preset.doublePassBloom) {
            tp.color = Gfx.withAlpha(preset.textColor, alpha * 0.42f)
            tp.setShadowLayer(
                outerRadius,
                0f,
                0f,
                Gfx.withAlpha(preset.glowColor, preset.glowAlpha * alpha * 0.78f),
            )
            layout.draw(canvas)
        }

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
    // TIMELINE, MEASUREMENT & SYNC HELPERS (Single Source of Truth)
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

        val wordTokens = Array(lines.size) { i ->
            buildWordTokens(lines[i], layouts[i], layouts[i].paint)
        }

        return MeasuredCache(key, layouts, wordTokens).also { cache = it }
    }

    private fun buildWordTokens(
        line: SyncedLyricLine,
        layout: StaticLayout,
        tp: TextPaint,
    ): Array<WordToken> {
        val text = line.text
        if (text.isBlank() || layout.lineCount == 0) return emptyArray()

        val result = ArrayList<WordToken>(16)

        fun appendToken(cStartRaw: Int, cEndRaw: Int, startMs: Long, endMs: Long) {
            var sIdx = cStartRaw.coerceIn(0, text.length)
            var eIdx = cEndRaw.coerceIn(sIdx, text.length)
            while (sIdx < eIdx && text[sIdx].isWhitespace()) sIdx++
            while (eIdx > sIdx && text[eIdx - 1].isWhitespace()) eIdx--
            if (sIdx >= eIdx) return

            var cur = sIdx
            val safeDur = (endMs - startMs).coerceAtLeast(80L)
            val totalChars = (eIdx - sIdx).coerceAtLeast(1).toFloat()
            while (cur < eIdx) {
                val visLine = layout.getLineForOffset(cur)
                val lineEnd = layout.getLineEnd(visLine).coerceAtMost(eIdx)
                val segEnd = if (lineEnd > cur) lineEnd else eIdx
                val segStr = text.substring(cur, segEnd).trimEnd()
                if (segStr.isNotEmpty()) {
                    val x = layout.getPrimaryHorizontal(cur)
                    val baselineY = layout.getLineBaseline(visLine).toFloat()
                    val centerY = (layout.getLineTop(visLine) + layout.getLineBottom(visLine)) * 0.5f
                    val w = tp.measureText(segStr)
                    val f0 = (cur - sIdx) / totalChars
                    val f1 = (segEnd - sIdx) / totalChars
                    val segStartMs = startMs + (safeDur * f0).toLong()
                    val segEndMs = (startMs + (safeDur * f1).toLong()).coerceAtLeast(segStartMs + 60L)
                    result.add(WordToken(segStr, segStartMs, segEndMs, x, baselineY, w, centerY))
                }
                cur = segEnd
            }
        }

        if (line.words.isNotEmpty()) {
            for (w in line.words) {
                appendToken(w.charStart, w.charEnd, w.startMs, w.endMs)
            }
        } else {
            // Smart automatic character-weighted word tokenization for standard LRC lines
            val ranges = ArrayList<IntRange>(12)
            var i = 0
            while (i < text.length) {
                while (i < text.length && text[i].isWhitespace()) i++
                val start = i
                while (i < text.length && !text[i].isWhitespace()) i++
                if (i > start) ranges.add(start until i)
            }
            if (ranges.isNotEmpty()) {
                val lineDur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
                val activeSpan = lineDur * 0.80f
                val weights = FloatArray(ranges.size) { idx ->
                    val len = ranges[idx].last - ranges[idx].first + 1
                    len.toFloat().coerceAtLeast(1f) + 0.85f
                }
                var sumW = 0f
                for (w in weights) sumW += w
                var accW = 0f
                for (idx in ranges.indices) {
                    val r = ranges[idx]
                    val wStart = line.startMs + (activeSpan * (accW / sumW)).toLong()
                    accW += weights[idx]
                    val wEnd = (line.startMs + (activeSpan * (accW / sumW)).toLong()).coerceAtLeast(wStart + 90L)
                    appendToken(r.first, r.last + 1, wStart, wEnd)
                }
            }
        }

        return result.toTypedArray()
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

    private fun blendRgb(colorFrom: Int, colorTo: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(colorFrom) + (Color.red(colorTo) - Color.red(colorFrom)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(colorFrom) + (Color.green(colorTo) - Color.green(colorFrom)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(colorFrom) + (Color.blue(colorTo) - Color.blue(colorFrom)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun easeQuadOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val inv = 1f - x
        return 1f - inv * inv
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
}
