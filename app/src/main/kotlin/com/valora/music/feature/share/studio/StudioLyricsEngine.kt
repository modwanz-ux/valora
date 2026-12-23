package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure deterministic Android Canvas lyrics animation engine for Music to Video.
 *
 * Powers #1 Gaya iPhone (VALORA Reference 1 / Apple Music sweep & critically-damped glide)
 * plus all 99 reference caption animations from CapCut Keterangan:
 * - Zero per-frame layout allocations (bounded StaticLayout cache).
 * - Exact active-word bounding boxes for pill highlight (Cangkang Kuning), word highlight
 *   (Karaoke 3, Potongan Berwarna, Strob Rentang, Kode Merah), blinking cursor typewriter
 *   (Sedang Mengetik), underline tracking (Garis Bawah), RGB chromatic glitch (Getar Offset,
 *   Glitch Shift, Strobo Chroma), water/rainbow reflection (Di Atas Air, Bayangan Pelangi),
 *   split-slice reveal (Terbuka Terpotong), motion rush (Mesin Motor), gold dust sparkles
 *   (Bubuk Emas Jatuh), and rainbow neon wave (Warna Bergelombang).
 * - 100% deterministic function of [songPosMs]: live preview, paused seek, and MP4 export
 *   produce pixel-identical frames at every timestamp.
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

    private data class ActiveWordSpan(
        val charStart: Int,
        val charEnd: Int,
        val wordIndex: Int,
        val wordCount: Int,
        val wordProgress: Float,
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

    private val fxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }
    private val tempRect = RectF()
    private val starPath = Path()
    private val hsvBuf = FloatArray(3)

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

        val padX = max(edgePx, textSizePx * 0.9f)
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
                if (dist == 1) 0.14f else 0.03f
            } else {
                max(preset.inactiveBaseAlpha - preset.inactiveStepAlpha * max(dist, 1), preset.inactiveMinAlpha)
            }
            var rowAlpha = lerp(restAlpha, 1.0f, activeWeight).coerceIn(0.02f, 1.0f)
            var rowScale = lerp(preset.inactiveScale, 1.0f + preset.activeScaleBoost, activeWeight)
            var extraTx = 0f
            var extraTy = 0f
            var rotDeg = 0f

            val isSungNow = i == clampedAnchor && songPosMs >= line.startMs && songPosMs <= line.endMs + 260L
            val durMs = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
            val sinceStartMs = (songPosMs - line.startMs).coerceAtLeast(0L).toFloat()
            val lineProg = (sinceStartMs / durMs).coerceIn(0f, 1f)
            val enterT = (sinceStartMs / 320f).coerceIn(0f, 1f)
            val enterEase = smoothstep01(enterT)
            val wordSpan = if (isSungNow) resolveActiveWord(line, songPosMs) else null

            // Deterministic per-mode transforms
            when (preset.motionMode) {
                LyricMotionMode.APPLE_IPHONE -> {
                    // Exact VALORA Reference 1 critically-damped glide
                }
                LyricMotionMode.MULTI_LINE_POP -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val lift = (1f - enterEase) * textSizePx * (if (preset.variant == 2) 0.42f else 0.24f)
                        extraTy += lift
                        rowScale *= lerp(0.92f, 1.0f, enterEase)
                    }
                }
                LyricMotionMode.WORD_POP -> {
                    if (isSungNow && wordSpan != null) {
                        val wt = wordSpan.wordProgress
                        val spring = 1f + exp(-7.5f * wt) * sin(13f * wt) * 0.09f
                        rowScale *= spring
                        extraTy -= exp(-6f * wt) * sin(9f * wt) * textSizePx * 0.08f
                    }
                }
                LyricMotionMode.RANDOM_SCATTER -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val seed = ((i * 73 + preset.variant * 31) % 11) - 5
                        extraTx += (1f - enterEase) * seed * textSizePx * 0.08f
                        extraTy += (1f - enterEase) * ((seed % 3) * textSizePx * 0.14f)
                        rotDeg = (1f - enterEase) * seed * 1.1f
                        rowAlpha *= (0.3f + 0.7f * enterEase)
                    }
                }
                LyricMotionMode.DROP_BOUNCE -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val dt = sinceStartMs / 1000f
                        val drop = if (enterT < 1f) (1f - enterEase) * textSizePx * 0.75f else 0f
                        val bounce = exp(-7.5f * dt) * abs(sin(11f * dt)) * textSizePx * 0.18f
                        extraTy -= (drop + bounce)
                    }
                }
                LyricMotionMode.ZOOM_IN_OUT -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        rowScale *= when (preset.variant) {
                            1 -> lerp(1.16f, 0.94f, lineProg) // Menjauh
                            2 -> 1.0f + sin(lineProg * PI.toFloat() * 2f) * 0.075f // Perkecil dan Perbesar
                            3 -> lerp(0.76f, 1.0f, smoothstep01((sinceStartMs / 190f).coerceIn(0f, 1f))) // Terbuka Cepat
                            else -> lerp(0.90f, 1.07f, lineProg) // Memperbesar Perlahan
                        }
                    }
                }
                LyricMotionMode.SLIDE_CROSS -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val dir = when (preset.variant) {
                            1 -> 1f // Gesek ke Kiri II (enters from right)
                            3 -> -1f // Kurva Aliran
                            else -> if (i % 2 == 0) 1f else -1f // Geser Saling Silang
                        }
                        extraTx += dir * (1f - enterEase) * textSizePx * 1.15f
                        if (preset.variant == 3) {
                            extraTy += (1f - enterEase) * (1f - enterEase) * textSizePx * 0.35f
                        }
                    }
                }
                LyricMotionMode.FLOAT_WAVE -> {
                    val spd = when (preset.variant) {
                        1 -> 4.2f // Getaran Melayang
                        3 -> 1.3f // Alur Santai
                        7 -> 2.4f // Makhluk Laut
                        else -> 2.0f
                    }
                    extraTy += sin(tSec * spd + i * 0.8f) * textSizePx * 0.08f * (0.4f + 0.6f * activeWeight)
                    if (preset.variant == 1 || preset.variant == 5 || preset.variant == 7) {
                        extraTx += cos(tSec * (spd * 1.1f) + i * 0.6f) * textSizePx * 0.07f * activeWeight
                    }
                    if (preset.variant == 0 || preset.variant == 4) {
                        extraTy += (1f - enterEase) * textSizePx * 0.32f
                    }
                }
                LyricMotionMode.ROTATE_ROCK -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        rotDeg = when (preset.variant) {
                            0, 1 -> (1f - enterEase) * (if (i % 2 == 0) -10f else 10f) // Berputar / Berputar dan Muncul
                            2 -> sin(tSec * 4.5f) * 3.8f * activeWeight // Jungkat-Jungkit
                            else -> sin(tSec * 3.2f) * 3.0f * activeWeight // Rocker Bersinar
                        }
                    }
                }
                LyricMotionMode.SHAKE_JUMP -> {
                    if (isSungNow) {
                        val beat = abs(sin(tSec * PI.toFloat() * 3.0f))
                        val jolt = if (wordSpan != null) exp(-9f * wordSpan.wordProgress) else 0f
                        extraTy -= (beat * 0.09f + jolt * 0.14f) * textSizePx
                        extraTx += sin(tSec * 34f) * jolt * textSizePx * 0.09f
                        rowScale += jolt * 0.045f
                    }
                }
                LyricMotionMode.STROBE_FLASH -> {
                    if (isSungNow) {
                        val pulse = when (preset.variant) {
                            0 -> if (sin(tSec * 28f) > -0.25f) 1f else 0.42f // Kedipan Cemas
                            1 -> 0.55f + 0.45f * abs(sin(tSec * 12f)) // Bleep Fade
                            2 -> if (enterT < 0.25f) 1.0f else 0.88f + 0.12f * sin(tSec * 18f) // Pixel Flash
                            6 -> if (sin(tSec * 22f) > 0f) 1f else 0.62f // Strobo Neon
                            else -> 0.85f + 0.15f * sin(tSec * 10f)
                        }
                        rowAlpha *= pulse
                    }
                }
                LyricMotionMode.FADE_SWAP -> {
                    if (i == clampedAnchor && songPosMs >= line.startMs) {
                        val fadeIn = if (preset.variant == 1) 1f else smoothstep01((sinceStartMs / 280f).coerceIn(0f, 1f))
                        val remainMs = (line.endMs - songPosMs).coerceAtLeast(0L).toFloat()
                        val fadeOut = if (preset.variant == 1) 1f else smoothstep01((remainMs / 220f).coerceIn(0f, 1f))
                        rowAlpha *= (fadeIn * fadeOut).coerceAtLeast(0.06f)
                    }
                }
                else -> Unit
            }

            drawY += extraTy

            canvas.save()
            canvas.translate(extraTx, drawY + rowPad)
            if (abs(rotDeg) > 0.05f) {
                canvas.rotate(rotDeg, pivotX, layout.height * 0.5f)
            }
            if (abs(rowScale - 1f) > 0.0005f) {
                canvas.scale(rowScale, rowScale, pivotX, layout.height * 0.5f)
            }

            val effShadow = shadowRadiusPx * preset.glowRadiusFactor
            val effGlowCol = preset.glowColor
            val effGlowAlpha = preset.glowAlpha

            if (isSungNow) {
                drawActiveLineByPreset(
                    canvas = canvas,
                    line = line,
                    layout = layout,
                    songPosMs = songPosMs,
                    textSizePx = textSizePx,
                    edgePx = edgePx,
                    wordOffsetPx = wordOffsetPx,
                    rowAlpha = rowAlpha,
                    shadowRadiusPx = effShadow,
                    glowColor = effGlowCol,
                    glowAlpha = effGlowAlpha,
                    tSec = tSec,
                    enterT = enterT,
                    enterEase = enterEase,
                    lineProg = lineProg,
                    wordSpan = wordSpan,
                    preset = preset,
                )
            } else {
                drawInactiveLine(canvas, layout, preset.unsungColor, rowAlpha, shadowRadiusPx)
            }

            canvas.restore()
        }

        // Soft vertical fade mask at top and bottom of lyric viewport
        canvas.drawRect(-padX, 0f, maxWidth + padX, viewportH, viewportMaskPaint)
        canvas.restoreToCount(layerSave)
    }

    private fun drawActiveLineByPreset(
        canvas: Canvas,
        line: SyncedLyricLine,
        layout: StaticLayout,
        songPosMs: Long,
        textSizePx: Float,
        edgePx: Float,
        wordOffsetPx: Float,
        rowAlpha: Float,
        shadowRadiusPx: Float,
        glowColor: Int,
        glowAlpha: Float,
        tSec: Float,
        enterT: Float,
        enterEase: Float,
        lineProg: Float,
        wordSpan: ActiveWordSpan?,
        preset: LyricAnimationSpec,
    ) {
        when (preset.motionMode) {
            LyricMotionMode.APPLE_IPHONE -> {
                val along = computeAlongPx(line, layout, songPosMs, edgePx, wordOffsetPx)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = Gfx.withAlpha(preset.sungColor, rowAlpha),
                    dimColor = Gfx.withAlpha(preset.unsungColor, rowAlpha * preset.unsungAlpha),
                    edgePx = edgePx,
                    shadowRadiusPx = shadowRadiusPx,
                    glowColor = glowColor,
                    glowAlpha = glowAlpha,
                    rowAlpha = rowAlpha,
                    shimmer = false,
                    tSec = tSec,
                )
            }

            LyricMotionMode.TYPEWRITER, LyricMotionMode.TYPEWRITER_CURSOR -> {
                val speedMult = when (preset.variant) {
                    3 -> 1.55f // Pengetikan Kilat
                    2 -> 0.85f // Pengetik Bosan / Mengetik Bantal
                    else -> 1.15f
                }
                val charProg = (lineProg * speedMult).coerceIn(0f, 1f)
                val totalChars = line.text.length.coerceAtLeast(1)
                val typedIdx = (charProg * totalChars).roundToInt().coerceIn(1, totalChars)
                val along = alongOfChar(layout, line.text, typedIdx, 2f)

                // Optional pill highlight background for Mengetik Bantal
                if (preset.motionMode == LyricMotionMode.TYPEWRITER_CURSOR && preset.variant == 2) {
                    val visLine = layout.getLineForOffset((typedIdx - 1).coerceIn(0, totalChars - 1))
                    val lx = layout.getLineLeft(visLine) - textSizePx * 0.16f
                    val rx = (if (typedIdx >= totalChars) layout.getLineRight(visLine) else layout.getPrimaryHorizontal(typedIdx)) + textSizePx * 0.16f
                    val ty = layout.getLineTop(visLine).toFloat()
                    val by = layout.getLineBottom(visLine).toFloat()
                    fxFillPaint.color = Gfx.withAlpha(Color.WHITE, 0.16f * rowAlpha)
                    tempRect.set(lx, ty, rx, by)
                    canvas.drawRoundRect(tempRect, textSizePx * 0.22f, textSizePx * 0.22f, fxFillPaint)
                }

                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = Gfx.withAlpha(preset.sungColor, rowAlpha),
                    dimColor = Color.TRANSPARENT,
                    edgePx = 2f,
                    shadowRadiusPx = shadowRadiusPx,
                    glowColor = glowColor,
                    glowAlpha = glowAlpha,
                    rowAlpha = rowAlpha,
                    shimmer = false,
                    tSec = tSec,
                )

                // Blinking solid white block cursor for Sedang Mengetik / Mesin Ketik Baru / Mengetik Bantal
                if (preset.motionMode == LyricMotionMode.TYPEWRITER_CURSOR) {
                    val blinkOn = ((songPosMs / 280L) % 2L) == 0L || charProg < 0.98f
                    if (blinkOn) {
                        val cIdx = (typedIdx - 1).coerceIn(0, totalChars - 1)
                        val visLine = layout.getLineForOffset(cIdx)
                        val cx = if (typedIdx >= totalChars) layout.getLineRight(visLine) else layout.getPrimaryHorizontal(typedIdx)
                        val cyTop = layout.getLineTop(visLine).toFloat() + textSizePx * 0.10f
                        val cyBot = layout.getLineBottom(visLine).toFloat() - textSizePx * 0.10f
                        val cursorW = max(3f, textSizePx * (if (preset.variant == 0) 0.24f else 0.14f))
                        fxFillPaint.color = Gfx.withAlpha(preset.highlightColor, rowAlpha * 0.95f)
                        tempRect.set(cx + 2f, cyTop, cx + 2f + cursorW, cyBot)
                        canvas.drawRoundRect(tempRect, cursorW * 0.25f, cursorW * 0.25f, fxFillPaint)
                    }
                }
            }

            LyricMotionMode.WORD_HIGHLIGHT -> {
                // Base full line in crisp white
                drawSolidLayout(canvas, layout, Gfx.withAlpha(Color.WHITE, rowAlpha * 0.92f), shadowRadiusPx, Color.BLACK, 0.50f, rowAlpha)
                // Active word highlighted in vivid CapCut color (Yellow / Magenta / Green / Red) + subtle pop
                if (wordSpan != null) {
                    val rect = getWordRect(layout, line.text, wordSpan.charStart, wordSpan.charEnd)
                    if (rect != null) {
                        val pop = 1f + exp(-8f * wordSpan.wordProgress) * sin(12f * wordSpan.wordProgress) * 0.08f
                        canvas.save()
                        canvas.scale(pop, pop, rect.centerX(), rect.centerY())
                        canvas.clipRect(rect.left - 4f, rect.top - 6f, rect.right + 4f, rect.bottom + 6f)
                        drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.highlightColor, rowAlpha), shadowRadiusPx * 1.25f, glowColor, glowAlpha, rowAlpha)
                        canvas.restore()
                    }
                }
            }

            LyricMotionMode.WORD_PILL_BOX -> {
                // Cangkang Kuning: crisp rounded yellow pill box behind the spoken word with dark text inside
                val rect = wordSpan?.let { getWordRect(layout, line.text, it.charStart, it.charEnd) }
                if (rect != null) {
                    val padH = textSizePx * 0.18f
                    val padV = textSizePx * 0.06f
                    fxFillPaint.color = Gfx.withAlpha(preset.highlightColor, rowAlpha)
                    tempRect.set(rect.left - padH, rect.top - padV, rect.right + padH, rect.bottom + padV)
                    canvas.drawRoundRect(tempRect, textSizePx * 0.24f, textSizePx * 0.24f, fxFillPaint)
                }
                // Draw non-active words in white
                drawSolidLayout(canvas, layout, Gfx.withAlpha(Color.WHITE, rowAlpha), shadowRadiusPx, Color.BLACK, 0.45f, rowAlpha)
                // Re-draw active word in bold black inside the yellow pill
                if (rect != null) {
                    canvas.save()
                    canvas.clipRect(rect.left - 3f, rect.top - 4f, rect.right + 3f, rect.bottom + 4f)
                    drawSolidLayout(canvas, layout, Gfx.withAlpha(Color.BLACK, rowAlpha), 0f, Color.TRANSPARENT, 0f, rowAlpha)
                    canvas.restore()
                }
            }

            LyricMotionMode.UNDERLINE_WORD -> {
                // Garis Bawah: crisp white lyrics + glowing animated underline beneath spoken word
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
                val rect = wordSpan?.let { getWordRect(layout, line.text, it.charStart, it.charEnd) }
                if (rect != null) {
                    val barH = max(3f, textSizePx * 0.10f)
                    val prog = smoothstep01((wordSpan.wordProgress * 2.2f).coerceIn(0f, 1f))
                    val barW = (rect.width()) * prog
                    fxFillPaint.color = Gfx.withAlpha(preset.highlightColor, rowAlpha * 0.96f)
                    tempRect.set(rect.left, rect.bottom - barH * 0.5f, rect.left + barW, rect.bottom + barH * 0.5f)
                    canvas.drawRoundRect(tempRect, barH * 0.5f, barH * 0.5f, fxFillPaint)
                }
            }

            LyricMotionMode.RGB_GLITCH -> {
                // Glitch Shift / Getar Offset / Strobo Chroma: Cyan + Red/Orange chromatic split
                val intensity = if (wordSpan != null) exp(-6.5f * wordSpan.wordProgress) else (1f - enterEase)
                val jitter = (0.35f + 0.65f * intensity) * textSizePx * 0.085f
                val jx = jitter * (if (sin(tSec * 29f) >= 0f) 1f else -1f)
                val jy = jitter * 0.35f * cos(tSec * 23f)

                canvas.save()
                canvas.translate(-jx, -jy)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.highlightColor, rowAlpha * 0.85f), shadowRadiusPx * 0.8f, preset.highlightColor, 0.4f, rowAlpha)
                canvas.restore()

                canvas.save()
                canvas.translate(jx, jy)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.glowColor, rowAlpha * 0.85f), shadowRadiusPx * 0.8f, preset.glowColor, 0.4f, rowAlpha)
                canvas.restore()

                drawSolidLayout(canvas, layout, Gfx.withAlpha(Color.WHITE, rowAlpha), shadowRadiusPx, Color.BLACK, 0.45f, rowAlpha)
            }

            LyricMotionMode.SPLIT_SLICE -> {
                // Terbuka Terpotong / Potongan Baris: top & bottom halves slide together horizontally
                val sliceOffset = (1f - enterEase) * textSizePx * 1.1f
                val midY = layout.height * 0.5f
                val baseCol = if (preset.variant == 1) preset.sungColor else Color.WHITE

                canvas.save()
                canvas.clipRect(-textSizePx, -8f, layout.width + textSizePx, midY)
                canvas.translate(-sliceOffset, 0f)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(baseCol, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
                canvas.restore()

                canvas.save()
                canvas.clipRect(-textSizePx, midY, layout.width + textSizePx, layout.height + 8f)
                canvas.translate(sliceOffset, 0f)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(baseCol, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
                canvas.restore()
            }

            LyricMotionMode.WATER_REFLECT -> {
                // Di Atas Air / Bayangan Pelangi: inverted sinusoidal reflection below active line
                val reflColor = if (preset.variant == 1) preset.highlightColor else preset.sungColor
                canvas.save()
                canvas.translate(sin(tSec * 3.8f) * textSizePx * 0.06f, layout.height * 0.92f)
                canvas.scale(1f, -0.52f, 0f, 0f)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(reflColor, rowAlpha * 0.34f), shadowRadiusPx * 1.2f, glowColor, 0.35f, rowAlpha)
                canvas.restore()

                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
            }

            LyricMotionMode.MOTION_RUSH -> {
                // Mesin Motor / Hantaman Pusat / Lompatan Buram: multi-trail speed blur ghosts
                val rush = (1f - enterEase)
                if (rush > 0.02f) {
                    val maxDist = rush * textSizePx * 1.6f
                    for (g in 3 downTo 1) {
                        val frac = g / 3f
                        val gAlpha = rowAlpha * 0.22f * (1f - frac * 0.55f)
                        canvas.save()
                        if (preset.variant == 1) {
                            val sc = 1f + frac * rush * 0.35f
                            canvas.scale(sc, sc, layout.width * 0.5f, layout.height * 0.5f)
                        } else {
                            canvas.translate(-maxDist * frac, 0f)
                        }
                        drawSolidLayout(canvas, layout, Gfx.withAlpha(Color.WHITE, gAlpha), 0f, Color.TRANSPARENT, 0f, gAlpha)
                        canvas.restore()
                    }
                }
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
            }

            LyricMotionMode.ECHO_GHOST -> {
                // Grainy Echo / Pantulan Keluar / Cahaya Bayangan: expanding ghost echoes
                val pulse = if (wordSpan != null) wordSpan.wordProgress else lineProg
                for (g in 2 downTo 1) {
                    val sc = 1f + g * (0.045f + 0.05f * pulse)
                    val gAlpha = rowAlpha * (0.28f / g) * (1f - pulse * 0.55f)
                    canvas.save()
                    canvas.scale(sc, sc, layout.width * 0.5f, layout.height * 0.5f)
                    drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, gAlpha), shadowRadiusPx, glowColor, 0.3f, gAlpha)
                    canvas.restore()
                }
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
            }

            LyricMotionMode.RAINBOW_WAVE -> {
                // Warna Bergelombang: smooth neon rainbow cycling color + matching glow
                hsvBuf[0] = (tSec * 125f) % 360f
                hsvBuf[1] = 0.82f
                hsvBuf[2] = 1.0f
                val rainbow = Color.HSVToColor(hsvBuf)
                drawSolidLayout(canvas, layout, Gfx.withAlpha(rainbow, rowAlpha), shadowRadiusPx * 1.4f, rainbow, 0.72f, rowAlpha)
            }

            LyricMotionMode.SPARKLE_STARS -> {
                // Bintang Graffiti / Bubuk Emas Jatuh / Keajaiban Musik / Dorongan Bintang
                drawSolidLayout(canvas, layout, Gfx.withAlpha(preset.sungColor, rowAlpha), shadowRadiusPx, glowColor, glowAlpha, rowAlpha)
                val rect = wordSpan?.let { getWordRect(layout, line.text, it.charStart, it.charEnd) }
                val baseX = rect?.left ?: 0f
                val baseW = rect?.width()?.coerceAtLeast(textSizePx) ?: layout.width.toFloat()
                val baseY = rect?.centerY() ?: (layout.height * 0.5f)
                val count = if (preset.variant == 2) 10 else 5
                for (p in 0 until count) {
                    val phase = ((tSec * (1.2f + (p % 3) * 0.4f) + p * 0.37f) % 1f)
                    val px = baseX + ((p * 0.23f + sin(p * 2.1f) * 0.15f + 1f) % 1f) * baseW
                    val py = if (preset.variant == 2) {
                        baseY - textSizePx * 0.5f + phase * textSizePx * 1.2f
                    } else {
                        baseY + sin(p * 1.9f + tSec * 2f) * textSizePx * 0.45f
                    }
                    val twinkle = sin(phase * PI.toFloat()).coerceIn(0f, 1f)
                    val r = textSizePx * (if (preset.variant == 2) 0.08f else 0.14f) * (0.5f + 0.7f * twinkle)
                    fxFillPaint.color = Gfx.withAlpha(preset.highlightColor, rowAlpha * twinkle * 0.92f)
                    if (preset.variant == 2) {
                        canvas.drawCircle(px, py, r, fxFillPaint)
                    } else {
                        drawFourPointStar(canvas, px, py, r)
                    }
                }
            }

            LyricMotionMode.SHINE_SWEEP -> {
                // Shine II / Sapu Bentuk / Noda Cahaya / Gerhana Sederhana / Urutan Sinar / Cahaya Berdenyut
                val along = computeAlongPx(line, layout, songPosMs, edgePx, wordOffsetPx)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = Gfx.withAlpha(preset.sungColor, rowAlpha),
                    dimColor = Gfx.withAlpha(preset.unsungColor, rowAlpha * 0.48f),
                    edgePx = edgePx,
                    shadowRadiusPx = shadowRadiusPx * 1.2f,
                    glowColor = glowColor,
                    glowAlpha = glowAlpha,
                    rowAlpha = rowAlpha,
                    shimmer = true,
                    tSec = tSec,
                )
            }

            LyricMotionMode.STROBE_FLASH -> {
                // Includes Pemindaian Merah (variant 7) & Garis Besar Warna (variant 4)
                val dynGlow = if (preset.variant == 4) {
                    hsvBuf[0] = ((tSec * 90f) % 360f)
                    hsvBuf[1] = 0.90f
                    hsvBuf[2] = 1.0f
                    Color.HSVToColor(hsvBuf)
                } else {
                    glowColor
                }
                val dynText = if (preset.variant == 7 && sin(tSec * 14f) > 0.3f) preset.highlightColor else preset.sungColor
                drawSolidLayout(canvas, layout, Gfx.withAlpha(dynText, rowAlpha), shadowRadiusPx, dynGlow, glowAlpha, rowAlpha)
            }

            else -> {
                // WORD_POP, MULTI_LINE_POP, RANDOM_SCATTER, DROP_BOUNCE, ZOOM_IN_OUT, SLIDE_CROSS,
                // FLOAT_WAVE, ROTATE_ROCK, SHAKE_JUMP, FADE_SWAP
                val along = computeAlongPx(line, layout, songPosMs, edgePx * 0.65f, wordOffsetPx * 0.5f)
                drawSweptLayout(
                    canvas = canvas,
                    layout = layout,
                    along = along,
                    fullColor = Gfx.withAlpha(preset.sungColor, rowAlpha),
                    dimColor = Gfx.withAlpha(preset.unsungColor, rowAlpha * 0.55f),
                    edgePx = edgePx * 0.65f,
                    shadowRadiusPx = shadowRadiusPx,
                    glowColor = glowColor,
                    glowAlpha = glowAlpha,
                    rowAlpha = rowAlpha,
                    shimmer = false,
                    tSec = tSec,
                )
            }
        }
    }

    private fun drawInactiveLine(
        canvas: Canvas,
        layout: StaticLayout,
        unsungColor: Int,
        rowAlpha: Float,
        shadowRadiusPx: Float,
    ) {
        val tp = layout.paint
        tp.color = Gfx.withAlpha(unsungColor, rowAlpha)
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

    private fun drawSolidLayout(
        canvas: Canvas,
        layout: StaticLayout,
        color: Int,
        shadowRadiusPx: Float,
        glowColor: Int,
        glowAlpha: Float,
        rowAlpha: Float,
    ) {
        val tp = layout.paint
        tp.color = color
        if (shadowRadiusPx > 0.5f && glowColor != Color.TRANSPARENT) {
            val dy = if (glowColor == Color.BLACK) shadowRadiusPx * 0.28f else 0f
            tp.setShadowLayer(shadowRadiusPx, 0f, dy, Gfx.withAlpha(glowColor, glowAlpha * rowAlpha))
        } else {
            tp.clearShadowLayer()
        }
        layout.draw(canvas)
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val inner = r * 0.30f
        starPath.reset()
        starPath.moveTo(cx, cy - r)
        starPath.lineTo(cx + inner, cy - inner)
        starPath.lineTo(cx + r, cy)
        starPath.lineTo(cx + inner, cy + inner)
        starPath.lineTo(cx, cy + r)
        starPath.lineTo(cx - inner, cy + inner)
        starPath.lineTo(cx - r, cy)
        starPath.lineTo(cx - inner, cy - inner)
        starPath.close()
        canvas.drawPath(starPath, fxFillPaint)
    }

    private fun resolveActiveWord(line: SyncedLyricLine, songPosMs: Long): ActiveWordSpan? {
        val text = line.text
        if (text.isBlank()) return null
        val words = line.words
        if (words.isNotEmpty()) {
            for (k in words.indices) {
                val w = words[k]
                if (songPosMs <= w.endMs || k == words.lastIndex) {
                    val prog = ((songPosMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    return ActiveWordSpan(w.charStart.coerceIn(0, text.length), w.charEnd.coerceIn(0, text.length), k, words.size, prog)
                }
            }
        }
        // Synthesize deterministic even word spans from whitespace if word-level timing isn't present
        var count = 0
        var i = 0
        val n = text.length
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            if (i < n) {
                count++
                while (i < n && !text[i].isWhitespace()) i++
            }
        }
        if (count == 0) return null
        val dur = (line.endMs - line.startMs).coerceAtLeast(350L).toFloat()
        val lineP = ((songPosMs - line.startMs).toFloat() / dur).coerceIn(0f, 0.9999f)
        val scaled = lineP * count
        val targetIdx = scaled.toInt().coerceIn(0, count - 1)
        val wordProg = (scaled - targetIdx).coerceIn(0f, 1f)

        var idx = 0
        i = 0
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            val s = i
            while (i < n && !text[i].isWhitespace()) i++
            if (i > s) {
                if (idx == targetIdx) {
                    return ActiveWordSpan(s, i, targetIdx, count, wordProg)
                }
                idx++
            }
        }
        return null
    }

    private fun getWordRect(layout: StaticLayout, text: String, rawStart: Int, rawEnd: Int): RectF? {
        val len = text.length
        if (len == 0 || layout.lineCount == 0) return null
        val s = rawStart.coerceIn(0, len - 1)
        var e = rawEnd.coerceIn(s + 1, len)
        while (e > s + 1 && text[e - 1].isWhitespace()) e--
        val startLine = layout.getLineForOffset(s)
        val endLine = layout.getLineForOffset((e - 1).coerceIn(0, len - 1))
        val x0 = layout.getPrimaryHorizontal(s)
        val x1 = if (endLine == startLine) {
            if (e >= len) layout.getLineRight(startLine) else layout.getPrimaryHorizontal(e)
        } else {
            layout.getLineRight(startLine)
        }
        val leftX = min(x0, x1)
        val rightX = max(x0, x1).coerceAtLeast(leftX + 4f)
        val topY = layout.getLineTop(startLine).toFloat()
        val botY = layout.getLineBottom(startLine).toFloat()
        return RectF(leftX, topY, rightX, botY)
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
            if (dimColor != Color.TRANSPARENT) {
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
            }
            return
        }

        if (along >= total - 0.5f && !shimmer) {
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
        if (dimColor != Color.TRANSPARENT) {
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
        }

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

            if (edgePx > 3f) {
                canvas.save()
                canvas.translate(x - edgePx, top - padY * 0.5f)
                canvas.drawRect(0f, 0f, edgePx, (bottom - top) + padY, sweepEdgePaint)
                canvas.restore()
            }
            break
        }

        // Travelling bright light beam for Shine II / Sapu Bentuk / Noda Cahaya / Urutan Sinar
        if (shimmer && w > 20f) {
            val bandW = w * 0.34f
            val cycle = ((tSec * 0.72f) % 1f)
            val sx = -bandW + cycle * (w + bandW * 2f)
            shimmerPaint.shader = LinearGradient(
                sx,
                0f,
                sx + bandW,
                0f,
                intArrayOf(Color.TRANSPARENT, 0x99FFFFFF.toInt(), Color.TRANSPARENT),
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
