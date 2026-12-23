package com.valora.music.feature.share.studio

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dedicated 50-Animation Kinetic & Optical Effects Engine for VALORA Typography Coding.
 *
 * All effects are pure deterministic functions of [songPosMs], glyph indices, and
 * [CodingRhythmAnalyzer.RhythmFrame] so Live Preview, scrubbing, and Full HD MP4 export stay
 * frame-identical with zero mutable state leaks when switching effects.
 */
internal class CodingEffectsEngine {

    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fxText = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
    private val fxRect = RectF()

    data class GlyphTransform(
        val alpha: Float,
        val offsetX: Float,
        val offsetY: Float,
        val scaleX: Float,
        val scaleY: Float,
        val rotationDeg: Float,
        val flareMix: Float,
        val blurPx: Float,
        val clipFrac: Float,      // 1.0 = unclipped, 0..1 = masked reveal height/width
        val dissolveFrac: Float,  // 0.0 = intact, 0..1 = dissolving into particles
        val assembleFrac: Float,  // 0.0 = assembled, 0..1 = still converging from dots
        val outlineOnlyMix: Float,// 0.0 = filled, 1.0 = laser trace outline
        val tintColor: Int?,
    )

    fun evaluateSpecialGlyph(
        spec: CodingAnimSpec,
        seg: CodingKineticEngine.CodeSegment,
        charIdx: Int,
        totalChars: Int,
        globalCharIdx: Int,
        isCurrentSeg: Boolean,
        songPosMs: Long,
        baseFontPx: Float,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        liveTyping: Boolean,
        lineEndMs: Long,
    ): GlyphTransform {
        val intensity = coding.motionIntensity.coerceIn(0f, 1.5f)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.45f, 2.0f)

        // Base deterministic timing aligned tightly to word timestamps (never racing ahead of vocals)
        val segDur = (seg.endMs - seg.startMs).coerceAtLeast(55L).toFloat()
        val typingBoost = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val extraCharDelay = coding.charDelayMs.coerceIn(0, 120) * charIdx
        val extraWordDelay = coding.wordDelayMs.coerceIn(0, 300) * seg.wordIndex.coerceAtMost(8)
        val typeWindow = (segDur * (0.94f / typingBoost)).coerceIn(32f, segDur)

        val staggerJitter = if (spec.charMode == CharAnimMode.STAGGER_MICRO) {
            ((hash01(globalCharIdx * 17 + seg.wordIndex * 31) - 0.5f) * 0.24f * typeWindow).toLong()
        } else {
            0L
        }

        val charStartMs = if (liveTyping) {
            seg.startMs + extraWordDelay + extraCharDelay + staggerJitter +
                (typeWindow * (charIdx.toFloat() / totalChars.coerceAtLeast(1).toFloat())).toLong()
        } else {
            seg.startMs
        }

        if (liveTyping && songPosMs < charStartMs) {
            return GlyphTransform(0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, null)
        }

        val enterDur = coding.entranceDurationMs.coerceIn(70, 480).toFloat()
        val elapsed = if (liveTyping) (songPosMs - charStartMs).coerceAtLeast(0L).toFloat() else enterDur * 2f
        val rawT = (elapsed / enterDur).coerceIn(0f, 1f)
        val ease = applyEasing(rawT, spec.easing)

        // Exit dissolve window for PARTICLE_DISSOLVE on past lines
        val exitT = if (!liveTyping) {
            val sinceLineEnd = (songPosMs - lineEndMs).coerceAtLeast(0L).toFloat()
            val exitDur = coding.exitDurationMs.coerceIn(160, 750).toFloat()
            easeCubicInOut((sinceLineEnd / exitDur).coerceIn(0f, 1f))
        } else {
            0f
        }

        val lineFloatY = sin(tSec * 1.15f + seg.wordIndex * 0.35f) * baseFontPx * 0.008f * intensity

        var alpha = if (liveTyping) easeCubicOut((elapsed / min(enterDur * 0.72f, 120f)).coerceIn(0f, 1f)) else 1f
        var ox = 0f
        var oy = lineFloatY
        var sx = 1f
        var sy = 1f
        var rot = 0f
        var flare = if (liveTyping) ((1f - ease) * 0.58f + (if (isCurrentSeg) rhythm.beatPulse * 0.14f else 0f)).coerceIn(0f, 0.78f) else 0f
        var blurPx = 0f
        var clipFrac = 1f
        var dissolve = 0f
        var assemble = 0f
        var outlineMix = 0f
        var tint: Int? = null

        when (spec.charMode) {
            CharAnimMode.TYPE_CLEAN -> {
                oy += (1f - ease) * baseFontPx * 0.02f * intensity
            }

            CharAnimMode.TYPE_NATURAL -> {
                oy += (1f - ease) * baseFontPx * 0.028f * intensity
                val bloom = 1f + sin(rawT * PI.toFloat()) * 0.035f * intensity
                sx = bloom
                sy = bloom
            }

            CharAnimMode.FLOW_WAVE -> {
                val wave = sin(tSec * 2.4f - globalCharIdx * 0.42f) * baseFontPx * 0.055f * intensity
                oy += wave + (1f - ease) * baseFontPx * 0.16f * intensity
                val flowScale = 1f + sin(rawT * PI.toFloat()) * 0.06f * intensity
                sx = flowScale
                sy = flowScale
                blurPx = (1f - ease) * baseFontPx * 0.08f * coding.blurIntensity.coerceIn(0f, 1f)
            }

            CharAnimMode.SOFT_FADE_BLUR -> {
                alpha = if (liveTyping) easeCubicInOut(rawT) else 1f
                blurPx = (1f - ease) * baseFontPx * 0.18f * coding.blurIntensity.coerceIn(0.15f, 1.0f)
                oy += (1f - ease) * baseFontPx * 0.045f * intensity
                flare *= 0.65f
            }

            CharAnimMode.SPRING_ELASTIC -> {
                val stretch = sin(rawT * PI.toFloat() * 2.0f) * (1f - rawT) * 0.24f * intensity
                sx = (1f - stretch * 0.65f).coerceIn(0.75f, 1.32f)
                sy = (1f + stretch).coerceIn(0.78f, 1.38f)
                oy += (1f - ease) * baseFontPx * 0.10f * intensity
            }

            CharAnimMode.VERTICAL_CASCADE -> {
                oy += -(1f - ease) * baseFontPx * 0.52f * intensity
                alpha = if (liveTyping) easeCubicOut(min(1f, rawT * 1.4f)) else 1f
            }

            CharAnimMode.ROTATE_Y_ENTRY -> {
                sx = (0.18f + 0.82f * ease).coerceIn(0.15f, 1.05f)
                rot = (1f - ease) * (if (globalCharIdx % 2 == 0) 14f else -14f) * intensity
                oy += (1f - ease) * baseFontPx * 0.06f * intensity
            }

            CharAnimMode.FLIP_GLYPH -> {
                val flip = abs(cos((1f - ease) * PI.toFloat() * 0.5f))
                sy = flip.coerceIn(0.08f, 1.0f)
                alpha = if (liveTyping) (0.25f + 0.75f * flip) else 1f
            }

            CharAnimMode.MASK_REVEAL -> {
                clipFrac = ease
                oy += (1f - ease) * baseFontPx * 0.18f * intensity
                flare *= 0.4f
            }

            CharAnimMode.GHOST_ECHO -> {
                oy += (1f - ease) * baseFontPx * 0.05f * intensity
                blurPx = (1f - ease) * baseFontPx * 0.06f * coding.blurIntensity
            }

            CharAnimMode.GLOSSY_SWEEP -> {
                oy += (1f - ease) * baseFontPx * 0.03f * intensity
                val sheenPhase = (tSec * 1.45f - globalCharIdx * 0.18f) % 3.2f
                val sheen = max(0f, 1f - abs(sheenPhase - 0.6f) / 0.45f)
                flare = max(flare, sheen * 0.72f)
            }

            CharAnimMode.DEPTH_3D -> {
                val depthScale = lerp(1.38f, 1.0f, ease)
                sx = depthScale
                sy = depthScale
                oy += (1f - ease) * baseFontPx * 0.12f * intensity
                alpha = if (liveTyping) easeCubicOut(rawT) else 1f
            }

            CharAnimMode.STAGGER_MICRO -> {
                oy += (1f - ease) * baseFontPx * 0.14f * intensity
                val pop = 1f + sin(rawT * PI.toFloat()) * 0.08f * intensity
                sx = pop
                sy = pop
            }

            CharAnimMode.PARTICLE_DISSOLVE -> {
                oy += (1f - ease) * baseFontPx * 0.04f * intensity
                if (!liveTyping) {
                    dissolve = exitT
                    alpha *= (1f - exitT * 0.85f)
                }
            }

            CharAnimMode.PARTICLE_ASSEMBLE -> {
                assemble = if (liveTyping) (1f - ease) else 0f
                alpha = if (liveTyping) easeCubicInOut(rawT) else 1f
            }

            CharAnimMode.CHROMATIC_SPLIT -> {
                oy += (1f - ease) * baseFontPx * 0.03f * intensity
            }

            CharAnimMode.WAVEFORM_FLOAT -> {
                val audioAmp = (0.35f + 0.65f * rhythm.vocalIntensity) * intensity
                val w = sin(tSec * 5.2f + globalCharIdx * 0.55f) * baseFontPx * 0.08f * audioAmp
                oy += w
                sy = 1f + rhythm.beatPulse * 0.05f * audioAmp
            }

            CharAnimMode.LIQUID_MORPH -> {
                val morph = (1f - ease) * intensity
                sx = 1f + morph * 0.20f
                sy = (1f - morph * 0.16f).coerceAtLeast(0.65f)
                blurPx = morph * baseFontPx * 0.12f * coding.blurIntensity.coerceIn(0.2f, 1.0f)
                oy += morph * baseFontPx * 0.06f
            }

            CharAnimMode.FOCUS_PULL -> {
                val focus = easeCubicOut(rawT)
                blurPx = (1f - focus) * baseFontPx * 0.28f * coding.blurIntensity.coerceIn(0.2f, 1.0f)
                val lensScale = lerp(1.16f, 1.0f, focus)
                sx = lensScale
                sy = lensScale
                alpha = if (liveTyping) (0.15f + 0.85f * focus) else 1f
            }

            CharAnimMode.INVISIBLE_INK -> {
                val ink = easeCubicInOut(rawT)
                alpha = if (liveTyping) ink else 1f
                flare = sin(rawT * PI.toFloat()) * 0.82f
            }

            CharAnimMode.HOLOGRAPHIC -> {
                val hue = ((tSec * 55f + globalCharIdx * 16f) % 360f + 360f) % 360f
                val holoCol = Color.HSVToColor(floatArrayOf(hue, 0.52f, 1.0f))
                tint = blendRgb(Color.WHITE, holoCol, coding.holographicIntensity.coerceIn(0.1f, 1.0f))
                oy += sin(tSec * 1.9f + globalCharIdx * 0.3f) * baseFontPx * 0.02f * intensity
            }

            CharAnimMode.LIQUID_CHROME -> {
                val sweep = sin(tSec * 2.2f - globalCharIdx * 0.36f) * 0.5f + 0.5f
                val chrome = blendRgb(0xFF94A3B8.toInt(), 0xFFFFFFFF.toInt(), sweep)
                tint = chrome
                flare = max(flare, sweep * 0.55f)
            }

            CharAnimMode.NEON_TRACE -> {
                outlineMix = if (liveTyping) (1f - easeCubicInOut(((rawT - 0.35f) / 0.65f).coerceIn(0f, 1f))) else 0f
                flare = max(flare, outlineMix * 0.65f)
            }

            CharAnimMode.PRISM_REFRACT -> {
                val prismHue = ((tSec * 40f + globalCharIdx * 24f) % 360f + 360f) % 360f
                tint = Color.HSVToColor(floatArrayOf(prismHue, 0.44f, 1.0f))
                oy += (1f - ease) * baseFontPx * 0.04f * intensity
            }

            CharAnimMode.STARDUST -> {
                oy += (1f - ease) * baseFontPx * 0.03f * intensity
                flare = max(flare, (1f - ease) * 0.72f)
            }

            CharAnimMode.LIQUID_GLASS -> {
                alpha = (coding.glassTransparency.coerceIn(0.35f, 0.96f) + 0.14f * (1f - ease)).coerceIn(0f, 1f) *
                    (if (liveTyping) easeCubicOut(min(1f, rawT * 1.3f)) else 1f)
                oy += (1f - ease) * baseFontPx * 0.05f * intensity
                val sweep = max(0f, 1f - abs(((tSec * 1.25f - globalCharIdx * 0.14f) % 2.8f) - 0.55f) / 0.40f)
                flare = max(flare, sweep * 0.65f)
            }

            CharAnimMode.LIGHT_PEN -> {
                oy += (1f - ease) * baseFontPx * 0.02f * intensity
                flare = max(flare, (1f - ease) * 0.92f)
            }

            CharAnimMode.INK_FLOW -> {
                val flow = easeCubicInOut(rawT)
                sy = lerp(0.72f, 1.0f, flow)
                oy += (1f - flow) * baseFontPx * 0.08f * intensity
                blurPx = (1f - flow) * baseFontPx * 0.10f * coding.blurIntensity
            }

            CharAnimMode.NEXUS_HYBRID -> {
                val hue = ((tSec * 38f + globalCharIdx * 18f) % 360f + 360f) % 360f
                val holoTint = Color.HSVToColor(floatArrayOf(hue, 0.36f * coding.holographicIntensity.coerceIn(0f, 1f), 1.0f))
                tint = holoTint
                oy += (1f - ease) * baseFontPx * 0.035f * intensity
                val nexusScale = 1f + sin(rawT * PI.toFloat()) * 0.045f * intensity +
                    (if (isCurrentSeg) rhythm.beatPulse * 0.028f else 0f)
                sx = nexusScale
                sy = nexusScale
                flare = max(flare, (1f - ease) * 0.78f + (if (isCurrentSeg) rhythm.beatPulse * 0.22f else 0f))
            }
        }

        return GlyphTransform(
            alpha = (alpha * coding.textOpacity.coerceIn(0.2f, 1.0f)).coerceIn(0f, 1f),
            offsetX = ox,
            offsetY = oy,
            scaleX = sx,
            scaleY = sy,
            rotationDeg = rot,
            flareMix = flare.coerceIn(0f, 0.95f),
            blurPx = blurPx.coerceIn(0f, 18f),
            clipFrac = clipFrac.coerceIn(0f, 1f),
            dissolveFrac = dissolve.coerceIn(0f, 1f),
            assembleFrac = assemble.coerceIn(0f, 1f),
            outlineOnlyMix = outlineMix.coerceIn(0f, 1f),
            tintColor = tint,
        )
    }

    /**
     * Draws secondary optical effects per glyph (ghost echoes, chromatic RGB split, neon trace,
     * liquid glass pill sheen, light-pen spark, stardust/dissolve/assembly particles).
     */
    fun drawGlyphOpticalExtras(
        canvas: Canvas,
        spec: CodingAnimSpec,
        text: String,
        charIdx: Int,
        globalCharIdx: Int,
        cx: Float,
        cy: Float,
        chW: Float,
        baseFontPx: Float,
        baseColor: Int,
        g: GlyphTransform,
        paint: TextPaint,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        songPosMs: Long,
        liveTyping: Boolean,
    ) {
        val partInt = coding.particleIntensity.coerceIn(0f, 1.3f)

        // Ghost trail echoes
        if (spec.charMode == CharAnimMode.GHOST_ECHO && liveTyping && g.alpha > 0.08f) {
            val trailAlpha = g.alpha * 0.28f
            paint.clearShadowLayer()
            for (k in 1..2) {
                paint.color = Gfx.withAlpha(spec.secondaryColor, trailAlpha / k)
                canvas.drawText(text, charIdx, charIdx + 1, cx - k * baseFontPx * 0.14f, cy - k * baseFontPx * 0.03f, paint)
            }
        }

        // Chromatic RGB split (subtle, beat-reactive, never messy)
        if ((spec.charMode == CharAnimMode.CHROMATIC_SPLIT ||
                (spec.charMode == CharAnimMode.NEXUS_HYBRID && rhythm.isClimax)) &&
            g.alpha > 0.15f
        ) {
            val splitPx = baseFontPx * (0.045f + 0.045f * rhythm.beatPulse + 0.05f * g.flareMix)
            paint.clearShadowLayer()
            paint.color = Gfx.withAlpha(0xFFFF2E63.toInt(), g.alpha * 0.42f)
            canvas.drawText(text, charIdx, charIdx + 1, cx - splitPx, cy, paint)
            paint.color = Gfx.withAlpha(0xFF00F0FF.toInt(), g.alpha * 0.42f)
            canvas.drawText(text, charIdx, charIdx + 1, cx + splitPx, cy, paint)
        }

        // Neon trace outline layer
        if (spec.charMode == CharAnimMode.NEON_TRACE || coding.outlineIntensity > 0.05f) {
            val oAlpha = if (spec.charMode == CharAnimMode.NEON_TRACE) {
                max(g.outlineOnlyMix, 0.35f) * g.alpha
            } else {
                coding.outlineIntensity.coerceIn(0f, 1f) * g.alpha * 0.72f
            }
            if (oAlpha > 0.04f) {
                val prevStyle = paint.style
                val prevStroke = paint.strokeWidth
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.2f, baseFontPx * 0.038f)
                paint.color = Gfx.withAlpha(spec.accentColor, oAlpha)
                canvas.drawText(text, charIdx, charIdx + 1, cx, cy, paint)
                paint.style = prevStyle
                paint.strokeWidth = prevStroke
            }
        }

        // Liquid Glass glossy highlight behind glyph
        if (spec.charMode == CharAnimMode.LIQUID_GLASS && g.alpha > 0.1f) {
            fxRect.set(cx - 1.5f, cy - baseFontPx * 0.86f, cx + chW + 1.5f, cy + baseFontPx * 0.18f)
            fxPaint.shader = LinearGradient(
                fxRect.left, fxRect.top, fxRect.right, fxRect.bottom,
                intArrayOf(
                    Gfx.withAlpha(0xFFFFFFFF.toInt(), 0.22f * g.alpha),
                    Gfx.withAlpha(0xFF38BDF8.toInt(), 0.08f * g.alpha),
                    Gfx.withAlpha(0xFFFFFFFF.toInt(), 0.02f * g.alpha),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(fxRect, 4f, 4f, fxPaint)
            fxPaint.shader = null
        }

        // Particle Assembly (converging dots before text solidifies)
        if (spec.charMode == CharAnimMode.PARTICLE_ASSEMBLE && g.assembleFrac > 0.04f && partInt > 0.05f) {
            drawMicroParticles(
                canvas, cx + chW * 0.5f, cy - baseFontPx * 0.34f,
                baseFontPx, globalCharIdx, g.assembleFrac, baseColor,
                spread = baseFontPx * 0.9f, count = 4, alphaMul = partInt,
            )
        }

        // Particle Dissolve (drifting sparks as past line exits)
        if (spec.charMode == CharAnimMode.PARTICLE_DISSOLVE && g.dissolveFrac > 0.04f && partInt > 0.05f) {
            drawMicroParticles(
                canvas, cx + chW * 0.5f, cy - baseFontPx * 0.34f,
                baseFontPx, globalCharIdx + 77, g.dissolveFrac, spec.secondaryColor,
                spread = baseFontPx * 1.15f, count = 5, alphaMul = partInt * (1f - g.dissolveFrac * 0.6f),
            )
        }

        // Stardust / Light Pen / VALORA NEXUS trailing micro-sparks on freshly typed characters
        if ((spec.charMode == CharAnimMode.STARDUST ||
                spec.charMode == CharAnimMode.LIGHT_PEN ||
                spec.charMode == CharAnimMode.NEXUS_HYBRID) &&
            liveTyping && g.flareMix > 0.20f && partInt > 0.05f
        ) {
            val tFrac = (1f - g.flareMix).coerceIn(0f, 1f)
            drawMicroParticles(
                canvas, cx + chW * 0.5f, cy - baseFontPx * 0.40f,
                baseFontPx, globalCharIdx + 13 + ((songPosMs / 160L).toInt() % 3),
                tFrac, blendRgb(spec.accentColor, Color.WHITE, 0.55f),
                spread = baseFontPx * 0.72f, count = 3, alphaMul = partInt * g.flareMix,
            )
        }
    }

    /**
     * Draws mode-specific editor/visual companions (Autocomplete Popup, Code Execution badge,
     * Developer Diary timestamp, Selection Flow sweep, Split Editor companion panel, etc.).
     */
    fun drawLineModeCompanion(
        canvas: Canvas,
        spec: CodingAnimSpec,
        line: CodingKineticEngine.CodeLine,
        cursorX: Float,
        lineStartX: Float,
        baselineY: Float,
        baseFontPx: Float,
        monoReg: Typeface,
        monoBold: Typeface,
        coding: TypographyCodingConfig,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        songPosMs: Long,
        theme: CodingSyntaxTheme,
    ) {
        when (spec.wordMode) {
            WordAnimMode.AUTOCOMPLETE_POPUP -> {
                val activeWord = line.segments.lastOrNull { songPosMs >= it.startMs }?.text ?: "sync"
                val clean = activeWord.trim('.', '(', ')', ';', '"', ':').ifBlank { "lyric" }
                val popX = cursorX - baseFontPx * 0.4f
                val popY = baselineY + baseFontPx * 0.42f
                val popW = baseFontPx * 8.2f
                val popH = baseFontPx * 2.55f
                fxRect.set(popX, popY, popX + popW, popY + popH)
                fxPaint.shader = null
                fxPaint.color = 0xE60B101E.toInt()
                canvas.drawRoundRect(fxRect, 8f, 8f, fxPaint)
                fxStroke.color = Gfx.withAlpha(spec.accentColor, 0.55f)
                fxStroke.strokeWidth = 1.4f
                canvas.drawRoundRect(fxRect, 8f, 8f, fxStroke)

                fxText.typeface = monoBold
                fxText.textSize = baseFontPx * 0.34f
                fxText.color = 0xFF0B101E.toInt()
                fxPaint.color = Gfx.withAlpha(spec.accentColor, 0.25f)
                canvas.drawRoundRect(popX + 4f, popY + 5f, popX + popW - 4f, popY + baseFontPx * 0.88f, 4f, 4f, fxPaint)
                fxText.color = 0xFFFFFFFF.toInt()
                canvas.drawText("fn $clean()", popX + 12f, popY + baseFontPx * 0.62f, fxText)

                fxText.typeface = monoReg
                fxText.color = 0x9994A3B8.toInt()
                canvas.drawText("valora::$clean", popX + 12f, popY + baseFontPx * 1.40f, fxText)
                canvas.drawText("let $clean: Tone", popX + 12f, popY + baseFontPx * 2.12f, fxText)
            }

            WordAnimMode.EXECUTE_PULSE -> {
                val prog = ((songPosMs - line.startMs).toFloat() / (line.endMs - line.startMs).coerceAtLeast(300L)).coerceIn(0f, 1f)
                if (prog > 0.72f) {
                    val badgeAlpha = ((prog - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    val bx = cursorX + baseFontPx * 0.55f
                    val by = baselineY - baseFontPx * 0.68f
                    fxRect.set(bx, by, bx + baseFontPx * 2.7f, by + baseFontPx * 0.72f)
                    fxPaint.color = Gfx.withAlpha(0xFF22C55E.toInt(), 0.22f * badgeAlpha)
                    canvas.drawRoundRect(fxRect, 6f, 6f, fxPaint)
                    fxText.typeface = monoBold
                    fxText.textSize = baseFontPx * 0.34f
                    fxText.color = Gfx.withAlpha(0xFF4ADE80.toInt(), badgeAlpha)
                    canvas.drawText("✓ OK 0ms", bx + 8f, by + baseFontPx * 0.48f, fxText)
                }
            }

            WordAnimMode.SELECTION_SWEEP -> {
                val sw = (cursorX - lineStartX).coerceAtLeast(0f)
                if (sw > 4f) {
                    fxRect.set(lineStartX - 3f, baselineY - baseFontPx * 0.86f, cursorX + 4f, baselineY + baseFontPx * 0.22f)
                    fxPaint.shader = LinearGradient(
                        fxRect.left, 0f, fxRect.right, 0f,
                        intArrayOf(
                            Gfx.withAlpha(spec.accentColor, 0.08f),
                            Gfx.withAlpha(spec.accentColor, 0.26f + 0.08f * rhythm.beatPulse),
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRoundRect(fxRect, 5f, 5f, fxPaint)
                    fxPaint.shader = null
                }
            }

            WordAnimMode.DEV_COMMENT -> {
                fxText.typeface = monoReg
                fxText.textSize = baseFontPx * 0.38f
                fxText.color = 0x8094A3B8.toInt()
                val sec = songPosMs / 1000L
                val stamp = String.format("// [%02d:%02d] note.rs", sec / 60L, sec % 60L)
                canvas.drawText(stamp, lineStartX, baselineY - baseFontPx * 1.08f, fxText)
            }

            WordAnimMode.NEXUS_COMPOSE -> {
                // Subtle luminous energy beam sweeping under the active VALORA NEXUS line
                val beamW = max(baseFontPx * 4f, (cursorX - lineStartX) + baseFontPx * 1.8f)
                fxPaint.shader = LinearGradient(
                    lineStartX - baseFontPx, 0f, lineStartX + beamW, 0f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Gfx.withAlpha(spec.accentColor, 0.55f),
                        Gfx.withAlpha(spec.secondaryColor, 0.65f),
                        Gfx.withAlpha(Color.WHITE, 0.85f),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.32f, 0.68f, 0.90f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(
                    lineStartX - baseFontPx,
                    baselineY + baseFontPx * 0.24f,
                    lineStartX + beamW,
                    baselineY + baseFontPx * 0.29f,
                    fxPaint,
                )
                fxPaint.shader = null
            }

            else -> Unit
        }

        // Split Editor companion pane
        if (spec.lineMode == LineAnimMode.SPLIT_EDITOR) {
            val paneX = lineStartX + baseFontPx * 14f
            fxRect.set(paneX, baselineY - baseFontPx * 2.2f, paneX + baseFontPx * 11f, baselineY + baseFontPx * 1.6f)
            fxPaint.color = 0x990A0F1D.toInt()
            canvas.drawRoundRect(fxRect, 10f, 10f, fxPaint)
            fxStroke.color = Gfx.withAlpha(theme.purpleColor, 0.35f)
            fxStroke.strokeWidth = 1.2f
            canvas.drawRoundRect(fxRect, 10f, 10f, fxStroke)
            fxText.typeface = monoReg
            fxText.textSize = baseFontPx * 0.34f
            fxText.color = 0xAA94A3B8.toInt()
            canvas.drawText("// live sync mirror", paneX + 12f, baselineY - baseFontPx * 1.4f, fxText)
            fxText.color = Gfx.withAlpha(spec.accentColor, 0.85f)
            canvas.drawText("bpm = ${rhythm.estimatedBpm.roundToInt()}", paneX + 12f, baselineY - baseFontPx * 0.5f, fxText)
            canvas.drawText("energy = ${(rhythm.vocalIntensity * 100).roundToInt()}%", paneX + 12f, baselineY + baseFontPx * 0.4f, fxText)
        }
    }

    private fun drawMicroParticles(
        canvas: Canvas,
        originX: Float,
        originY: Float,
        baseFontPx: Float,
        seed: Int,
        progress: Float,
        color: Int,
        spread: Float,
        count: Int,
        alphaMul: Float,
    ) {
        fxPaint.shader = null
        val pAlpha = ((1f - progress) * 0.88f * alphaMul).coerceIn(0f, 1f)
        if (pAlpha <= 0.02f) return
        fxPaint.color = Gfx.withAlpha(color, pAlpha)
        for (i in 0 until count) {
            val angle = hash01(seed * 37 + i * 19) * (2.0 * PI).toFloat()
            val dist = (0.3f + 0.7f * hash01(seed * 53 + i * 11)) * spread * progress
            val px = originX + cos(angle) * dist
            val py = originY + sin(angle) * dist - progress * baseFontPx * 0.25f
            val r = max(1.1f, baseFontPx * (0.042f + 0.03f * hash01(seed + i * 7)) * (1f - progress * 0.4f))
            canvas.drawCircle(px, py, r, fxPaint)
        }
    }

    private fun applyEasing(t: Float, easing: CodingEasing): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            CodingEasing.CUBIC_OUT -> easeCubicOut(x)
            CodingEasing.CUBIC_IN_OUT -> easeCubicInOut(x)
            CodingEasing.QUINT_OUT -> 1f - (1f - x) * (1f - x) * (1f - x) * (1f - x) * (1f - x)
            CodingEasing.SPRING_SOFT -> {
                val inv = 1f - x
                1f - inv * inv * inv * cos(x * PI.toFloat() * 1.15f)
            }
            CodingEasing.SPRING_ELASTIC -> {
                if (x == 0f || x == 1f) x
                else (1f - kotlin.math.exp(-6.5f * x) * cos(x * 11.5f)).coerceIn(0f, 1.25f)
            }
            CodingEasing.LINEAR_SMOOTH -> x * 0.65f + easeCubicInOut(x) * 0.35f
            CodingEasing.EXPONENTIAL_OUT -> if (x >= 1f) 1f else 1f - kotlin.math.exp(-7f * x)
        }
    }

    private fun easeCubicOut(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeCubicInOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - ((-2f * x + 2f).let { it * it * it }) / 2f
    }

    private fun hash01(n: Int): Float {
        var x = n xor (n shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        return (x and 0x7FFFFFFF).toFloat() / Int.MAX_VALUE.toFloat()
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun blendRgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
