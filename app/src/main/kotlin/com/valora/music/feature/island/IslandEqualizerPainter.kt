package com.valora.music.feature.island

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Zero-allocation procedural equalizer painter for Dynamic Island & Capsule live preview.
 * Supports all 3 classic shapes (Batang, Gelombang, Titik) plus 17 signature animated shapes.
 */
class IslandEqualizerPainter(private val density: Float) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pathA = Path()
    private val pathB = Path()
    private val pathC = Path()
    private val tmp = RectF()

    private fun dp(v: Float) = v * density

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun clamp01(v: Float) = v.coerceIn(0f, 1f)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp01((x - edge0) / (edge1 - edge0))
        return t * t * (3f - 2f * t)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (Color.alpha(color) * clamp01(alpha)).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun mixWhite(color: Int, factor: Float, alpha: Float): Int {
        val f = clamp01(factor)
        val r = (Color.red(color) + (255 - Color.red(color)) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * f).toInt().coerceIn(0, 255)
        val a = (Color.alpha(color) * clamp01(alpha)).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun mixDark(color: Int, factor: Float, alpha: Float): Int {
        val f = 1f - clamp01(factor)
        val r = (Color.red(color) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * f).toInt().coerceIn(0, 255)
        val a = (Color.alpha(color) * clamp01(alpha)).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    /** Multi-harmonic synthetic beat pulse in 0..1 driven by time + eqLevel. */
    private fun beatPulse(now: Long, level: Float, periodMs: Long = 620L): Float {
        if (level <= 0.001f) return 0.25f
        val t = (now % periodMs) / periodMs.toFloat()
        val punch = (1f - t).pow(2.4f)
        val sub = 0.5f + 0.5f * sin((now % 1860L) / 1860f * TWO_PI)
        return lerp(0.25f, (0.35f + 0.45f * punch + 0.20f * sub).coerceIn(0f, 1f), level)
    }

    /** Synthetic frequency band level (0..1) for index i out of n bands. */
    private fun bandEnergy(i: Int, phase: Float, level: Float): Float {
        val rest = REST[i % REST.size]
        val w1 = abs(sin(phase * (1f + i * 0.19f) + i * 1.27f))
        val w2 = abs(sin(phase * (1.7f - i * 0.11f) + i * 0.73f))
        val moving = 0.18f + 0.82f * (0.65f * w1 + 0.35f * w2)
        return lerp(rest, moving, level).coerceIn(0.14f, 1f)
    }

    fun draw(canvas: Canvas, style: EqStyle, r: RectF, color: Int, now: Long, level: Float, alpha: Float) {
        if (alpha <= 0.001f || r.width() <= 1f || r.height() <= 1f) return
        val phase = (now % 2400L) / 2400f * TWO_PI
        val a = alpha * (0.72f + 0.28f * level)
        fill.shader = null
        stroke.shader = null
        stroke.maskFilter = null
        fill.maskFilter = null
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND

        when (style) {
            EqStyle.BARS -> drawBars(canvas, r, color, phase, level, a)
            EqStyle.DOTS -> drawDots(canvas, r, color, phase, level, a)
            EqStyle.WAVE -> drawWave(canvas, r, color, phase, level, a)
            EqStyle.CHROME_WEAVE -> drawChromeWeave(canvas, r, color, now, level, a)
            EqStyle.ORBIT_RING -> drawOrbitRing(canvas, r, color, now, level, a)
            EqStyle.PRISM_WAVE -> drawPrismWave(canvas, r, color, now, phase, level, a)
            EqStyle.SPARK_BARS -> drawSparkBars(canvas, r, color, now, phase, level, a)
            EqStyle.GLASS_FREQUENCY -> drawGlassFrequency(canvas, r, color, now, phase, level, a)
            EqStyle.RADIAL_SPIN -> drawRadialSpin(canvas, r, color, now, level, a)
            EqStyle.INFINITY_FLOW -> drawInfinityFlow(canvas, r, color, now, level, a)
            EqStyle.LIGHT_BEAM -> drawLightBeam(canvas, r, color, phase, level, a)
            EqStyle.FLOATING_ECHO -> drawFloatingEcho(canvas, r, color, phase, level, a)
            EqStyle.TWIN_FREQUENCY -> drawTwinFrequency(canvas, r, color, now, level, a)
            EqStyle.SPLIT_FREQUENCY -> drawSplitFrequency(canvas, r, color, now, phase, level, a)
            EqStyle.DELTA_BEAT -> drawDeltaBeat(canvas, r, color, now, level, a)
            EqStyle.DROPLET_SYNC -> drawDropletSync(canvas, r, color, now, level, a)
            EqStyle.CHRONO_PULSE -> drawChronoPulse(canvas, r, color, now, level, a)
            EqStyle.DIAMOND_MECHANISM -> drawDiamondMechanism(canvas, r, color, now, level, a)
            EqStyle.VALORA_AETHER -> drawValoraAether(canvas, r, color, now, level, a)
            EqStyle.TRIUNE_MOTION -> drawTriuneMotion(canvas, r, color, now, level, a)
        }
    }

    // ---- Classic 3 -------------------------------------------------------------------------------------------------

    private fun drawBars(canvas: Canvas, r: RectF, color: Int, phase: Float, level: Float, a: Float) {
        fill.color = withAlpha(color, a)
        val bw = max(dp(1.5f), r.width() * 0.11f)
        val pitch = (r.width() - bw) / 4f
        for (i in 0 until 5) {
            val moving = 0.22f + 0.78f * abs(sin(phase * (1f + i * 0.17f) + i * 1.3f))
            val h = max(bw, r.height() * lerp(REST[i], moving, level))
            val x = r.left + i * pitch
            tmp.set(x, r.centerY() - h / 2f, x + bw, r.centerY() + h / 2f)
            canvas.drawRoundRect(tmp, bw / 2f, bw / 2f, fill)
        }
    }

    private fun drawDots(canvas: Canvas, r: RectF, color: Int, phase: Float, level: Float, a: Float) {
        fill.color = withAlpha(color, a)
        val pitch = r.width() / 5f
        for (i in 0 until 5) {
            val moving = 0.25f + 0.75f * abs(sin(phase * (1f + i * 0.17f) + i * 1.3f))
            val k = lerp(REST[i], moving, level)
            val rr = pitch * 0.5f * (0.45f + 0.5f * k)
            val dy = r.height() * 0.22f * level * sin(phase * 2f + i * 1.1f)
            canvas.drawCircle(r.left + pitch * (i + 0.5f), r.centerY() + dy, rr, fill)
        }
    }

    private fun drawWave(canvas: Canvas, r: RectF, color: Int, phase: Float, level: Float, a: Float) {
        val n = 16
        val amp = r.height() * 0.36f * lerp(0.7f, 1f, level)
        val shift = if (level > 0f) phase * level else 0f
        pathA.reset()
        for (i in 0..n) {
            val t = i / n.toFloat()
            val env = sin(PI.toFloat() * t).let { 0.35f + 0.65f * it }
            val y = r.centerY() - amp * env * sin(t * 3.2f * PI.toFloat() - shift * 1.5f + 0.6f)
            val x = r.left + r.width() * t
            if (i == 0) pathA.moveTo(x, y) else pathA.lineTo(x, y)
        }
        stroke.strokeWidth = max(dp(1.6f), r.height() * 0.15f)
        stroke.color = withAlpha(color, a)
        canvas.drawPath(pathA, stroke)
    }

    // ---- 1. Chrome Weave: Dua pita metalik saling menyilang tanpa terputus -----------------------------------------

    private fun drawChromeWeave(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val n = 22
        val scroll = (now % 1800L) / 1800f * TWO_PI * level
        val amp = r.height() * 0.34f * lerp(0.55f, 1f, level)
        val w = max(dp(1.8f), r.height() * 0.14f)

        pathA.reset()
        pathB.reset()
        for (i in 0..n) {
            val t = i / n.toFloat()
            val x = r.left + r.width() * t
            val env = 0.30f + 0.70f * sin(PI.toFloat() * t)
            val waveVal = sin(t * 2.5f * TWO_PI - scroll)
            val y1 = r.centerY() - amp * env * waveVal
            val y2 = r.centerY() + amp * env * waveVal
            if (i == 0) {
                pathA.moveTo(x, y1)
                pathB.moveTo(x, y2)
            } else {
                pathA.lineTo(x, y1)
                pathB.lineTo(x, y2)
            }
        }

        // Back metallic ribbon (darker chrome tone + soft glint)
        stroke.strokeWidth = w * 1.15f
        stroke.color = mixDark(color, 0.30f, a * 0.72f)
        canvas.drawPath(pathB, stroke)
        stroke.strokeWidth = w * 0.42f
        stroke.color = mixWhite(color, 0.65f, a * 0.55f)
        canvas.drawPath(pathB, stroke)

        // Front metallic ribbon (bright brushed chrome + white specular core)
        stroke.strokeWidth = w * 1.25f
        stroke.color = withAlpha(color, a * 0.95f)
        canvas.drawPath(pathA, stroke)
        stroke.strokeWidth = w * 0.48f
        stroke.color = mixWhite(color, 0.88f, a)
        canvas.drawPath(pathA, stroke)
    }

    // ---- 2. Orbit Ring: Spektrum melingkar berdenyut mengikuti bass ------------------------------------------------

    private fun drawOrbitRing(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val maxR = min(r.width(), r.height()) * 0.46f
        val bass = beatPulse(now, level, 580L)
        val baseR = maxR * (0.48f + 0.18f * bass)
        val rot = (now % 4200L) / 4200f * TWO_PI * level

        // Outer bass halo ring
        stroke.strokeWidth = max(dp(0.9f), maxR * 0.12f)
        stroke.color = withAlpha(color, a * (0.24f + 0.26f * bass))
        canvas.drawCircle(cx, cy, maxR * (0.76f + 0.22f * bass), stroke)

        // Main pulsing inner ring
        stroke.strokeWidth = max(dp(1.3f), maxR * 0.18f)
        stroke.color = withAlpha(color, a * 0.95f)
        canvas.drawCircle(cx, cy, baseR, stroke)

        // 12 circular spectrum spikes pulsing outward
        val spokes = 12
        stroke.strokeWidth = max(dp(1.1f), maxR * 0.15f)
        for (i in 0 until spokes) {
            val ang = rot + i * (TWO_PI / spokes)
            val e = 0.25f + 0.75f * abs(sin(rot * 2.5f + i * 0.9f)) * level
            val inner = baseR + maxR * 0.08f
            val outer = (inner + maxR * (0.14f + 0.32f * e * (0.5f + 0.5f * bass))).coerceAtMost(maxR * 1.02f)
            stroke.color = mixWhite(color, 0.35f * e, a * (0.65f + 0.35f * e))
            canvas.drawLine(
                cx + cos(ang) * inner,
                cy + sin(ang) * inner,
                cx + cos(ang) * outer,
                cy + sin(ang) * outer,
                stroke,
            )
        }
    }

    // ---- 3. Prism Wave: Batang geometris berubah tinggi dengan kilauan halus ---------------------------------------

    private fun drawPrismWave(canvas: Canvas, r: RectF, color: Int, now: Long, phase: Float, level: Float, a: Float) {
        val count = 5
        val bw = max(dp(2.2f), r.width() * 0.135f)
        val pitch = (r.width() - bw) / (count - 1).toFloat()
        val shimmerPos = (now % 1600L) / 1600f

        for (i in 0 until count) {
            val e = bandEnergy(i, phase, level)
            val h = max(bw * 1.4f, r.height() * e)
            val left = r.left + i * pitch
            val right = left + bw
            val midX = (left + right) * 0.5f
            val top = r.centerY() - h * 0.5f
            val bottom = r.centerY() + h * 0.5f
            val tip = min(bw * 0.55f, h * 0.28f)

            // Faceted hexagonal prism bar
            pathA.reset()
            pathA.moveTo(midX, top)
            pathA.lineTo(right, top + tip)
            pathA.lineTo(right, bottom - tip)
            pathA.lineTo(midX, bottom)
            pathA.lineTo(left, bottom - tip)
            pathA.lineTo(left, top + tip)
            pathA.close()

            val distShimmer = abs(i / (count - 1).toFloat() - shimmerPos)
            val glint = clamp01(1f - distShimmer * 3.2f) * (0.35f + 0.65f * level)

            fill.color = mixWhite(color, 0.25f + 0.55f * glint, a * 0.88f)
            canvas.drawPath(pathA, fill)

            // Left bright prism facet
            pathB.reset()
            pathB.moveTo(midX, top)
            pathB.lineTo(midX, bottom)
            pathB.lineTo(left, bottom - tip)
            pathB.lineTo(left, top + tip)
            pathB.close()
            fill.color = mixWhite(color, 0.72f * (0.5f + 0.5f * glint), a * 0.55f)
            canvas.drawPath(pathB, fill)
        }
    }

    // ---- 4. Spark Bars: Ujung batang menghasilkan kilauan kecil saat beat ------------------------------------------

    private fun drawSparkBars(canvas: Canvas, r: RectF, color: Int, now: Long, phase: Float, level: Float, a: Float) {
        val count = 5
        val bw = max(dp(1.6f), r.width() * 0.11f)
        val pitch = (r.width() - bw) / (count - 1).toFloat()
        val sparkPhase = (now % 900L) / 900f

        for (i in 0 until count) {
            val e = bandEnergy(i, phase * 1.15f, level)
            val h = max(bw, r.height() * 0.78f * e)
            val x = r.left + i * pitch
            val cx = x + bw * 0.5f
            val bottom = r.bottom - r.height() * 0.06f
            val top = bottom - h

            fill.color = withAlpha(color, a * 0.90f)
            tmp.set(x, top, x + bw, bottom)
            canvas.drawRoundRect(tmp, bw * 0.5f, bw * 0.5f, fill)

            // Tip glow + rising sparks when bar is energetic
            val sparkLife = (sparkPhase + i * 0.23f) % 1f
            val sparkStrength = clamp01((e - 0.32f) * 1.6f) * level
            if (sparkStrength > 0.05f) {
                // Bright tip cap
                fill.color = mixWhite(color, 0.92f, a * sparkStrength)
                canvas.drawCircle(cx, top, bw * 0.62f, fill)

                // Tiny rising spark star above the tip
                val lift = r.height() * 0.24f * sparkLife
                val fade = (1f - sparkLife) * sparkStrength
                val sx = cx + sin(sparkLife * PI.toFloat() * 2f + i) * bw * 0.65f
                val sy = (top - lift).coerceAtLeast(r.top + dp(0.5f))
                fill.color = Color.argb((fade * a * 255).toInt().coerceIn(0, 255), 255, 255, 255)
                canvas.drawCircle(sx, sy, max(dp(0.8f), bw * 0.34f * (1f - sparkLife * 0.4f)), fill)
            }
        }
    }

    // ---- 5. Glass Frequency: Batang transparan memantulkan cahaya saat musik berjalan ------------------------------

    private fun drawGlassFrequency(canvas: Canvas, r: RectF, color: Int, now: Long, phase: Float, level: Float, a: Float) {
        val count = 5
        val bw = max(dp(2.4f), r.width() * 0.14f)
        val pitch = (r.width() - bw) / (count - 1).toFloat()
        val sweep = (now % 2000L) / 2000f

        for (i in 0 until count) {
            val e = bandEnergy(i, phase * 0.92f, level)
            val h = max(bw * 1.2f, r.height() * e)
            val x = r.left + i * pitch
            val top = r.centerY() - h * 0.5f
            val bottom = r.centerY() + h * 0.5f
            val rad = bw * 0.42f
            tmp.set(x, top, x + bw, bottom)

            // Frosted translucent body
            fill.color = withAlpha(color, a * 0.26f)
            canvas.drawRoundRect(tmp, rad, rad, fill)

            // Moving glass reflection glint inside bar
            val barPos = i / (count - 1).toFloat()
            val reflect = clamp01(1f - abs(barPos - sweep) * 2.8f) * (0.35f + 0.65f * level)
            if (reflect > 0.02f) {
                val glintH = h * 0.38f
                val glintY = lerp(top, bottom - glintH, (sweep + i * 0.15f) % 1f)
                fill.color = mixWhite(color, 0.90f, a * 0.55f * reflect)
                tmp.set(x + dp(0.4f), glintY, x + bw - dp(0.4f), glintY + glintH)
                canvas.drawRoundRect(tmp, rad * 0.6f, rad * 0.6f, fill)
            }

            // Crisp luminous glass rim
            tmp.set(x, top, x + bw, bottom)
            stroke.strokeWidth = max(dp(0.85f), bw * 0.22f)
            stroke.color = mixWhite(color, 0.75f, a * (0.68f + 0.30f * reflect))
            canvas.drawRoundRect(tmp, rad, rad, stroke)
        }
    }

    // ---- 6. Radial Spin: Garis radial berputar perlahan sambil bereaksi terhadap musik -----------------------------

    private fun drawRadialSpin(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val maxR = min(r.width(), r.height()) * 0.48f
        val spin = (now % 5200L) / 5200f * TWO_PI * level
        val spokes = 10
        stroke.strokeWidth = max(dp(1.25f), maxR * 0.16f)

        for (i in 0 until spokes) {
            val ang = spin + i * (TWO_PI / spokes)
            val react = 0.28f + 0.72f * abs(sin(spin * 3.0f + i * 1.15f)) * level
            val inner = maxR * 0.22f
            val outer = maxR * lerp(0.62f, 0.48f + 0.52f * react, level)
            stroke.color = mixWhite(color, 0.30f * react, a * (0.58f + 0.42f * react))
            canvas.drawLine(
                cx + cos(ang) * inner,
                cy + sin(ang) * inner,
                cx + cos(ang) * outer,
                cy + sin(ang) * outer,
                stroke,
            )
        }
        fill.color = mixWhite(color, 0.65f, a)
        canvas.drawCircle(cx, cy, maxR * 0.16f, fill)
    }

    // ---- 7. Infinity Flow: Gelombang membentuk aliran simbol infinity yang bergerak mengikuti musik ----------------

    private fun drawInfinityFlow(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rx = r.width() * 0.45f
        val ry = r.height() * 0.42f
        val beat = beatPulse(now, level, 640L)
        val scaleY = lerp(0.80f, 0.85f + 0.22f * beat, level)
        val steps = 36

        pathA.reset()
        for (i in 0..steps) {
            val t = i / steps.toFloat() * TWO_PI
            val sinT = sin(t)
            val cosT = cos(t)
            val denom = 1f + sinT * sinT
            val x = cx + rx * cosT / denom
            val y = cy + ry * scaleY * sinT * cosT * 1.42f / denom
            if (i == 0) pathA.moveTo(x, y) else pathA.lineTo(x, y)
        }
        pathA.close()

        // Base infinity track
        val baseW = max(dp(1.4f), r.height() * 0.13f)
        stroke.strokeWidth = baseW * 1.35f
        stroke.color = withAlpha(color, a * 0.32f)
        canvas.drawPath(pathA, stroke)

        stroke.strokeWidth = baseW * 0.85f
        stroke.color = withAlpha(color, a * 0.80f)
        canvas.drawPath(pathA, stroke)

        // Bright energy comet flowing along the infinity loop
        val headT = (now % 2200L) / 2200f * TWO_PI * level
        val trailSteps = 12
        pathB.reset()
        for (k in 0..trailSteps) {
            val frac = k / trailSteps.toFloat()
            val t = headT - frac * 1.45f
            val sinT = sin(t)
            val cosT = cos(t)
            val denom = 1f + sinT * sinT
            val x = cx + rx * cosT / denom
            val y = cy + ry * scaleY * sinT * cosT * 1.42f / denom
            if (k == 0) pathB.moveTo(x, y) else pathB.lineTo(x, y)
        }
        stroke.strokeWidth = baseW * 1.15f
        stroke.color = mixWhite(color, 0.85f, a)
        canvas.drawPath(pathB, stroke)
    }

    // ---- 8. Light Beam: Pancaran cahaya bergerak naik-turun dengan efek glow tipis ---------------------------------

    private fun drawLightBeam(canvas: Canvas, r: RectF, color: Int, phase: Float, level: Float, a: Float) {
        val count = 4
        val pitch = r.width() / count.toFloat()
        val coreW = max(dp(1.2f), r.width() * 0.07f)

        for (i in 0 until count) {
            val e = bandEnergy(i, phase * 1.05f, level)
            val cx = r.left + pitch * (i + 0.5f)
            val halfH = r.height() * 0.46f * e
            val top = r.centerY() - halfH
            val bottom = r.centerY() + halfH

            // Soft outer halo glow
            stroke.strokeWidth = coreW * 3.2f
            stroke.color = withAlpha(color, a * 0.16f)
            canvas.drawLine(cx, top, cx, bottom, stroke)

            // Mid beam glow
            stroke.strokeWidth = coreW * 1.8f
            stroke.color = withAlpha(color, a * 0.45f)
            canvas.drawLine(cx, top, cx, bottom, stroke)

            // Crisp bright inner laser core
            stroke.strokeWidth = coreW * 0.85f
            stroke.color = mixWhite(color, 0.88f, a)
            canvas.drawLine(cx, top, cx, bottom, stroke)
        }
    }

    // ---- 9. Floating Echo: Titik kecil melayang mengikuti pergerakan batang utama ----------------------------------

    private fun drawFloatingEcho(canvas: Canvas, r: RectF, color: Int, phase: Float, level: Float, a: Float) {
        val count = 5
        val bw = max(dp(1.5f), r.width() * 0.105f)
        val pitch = (r.width() - bw) / (count - 1).toFloat()
        val bottom = r.bottom - r.height() * 0.06f
        val maxBarH = r.height() * 0.66f

        for (i in 0 until count) {
            val e = bandEnergy(i, phase, level)
            val echoE = max(e, bandEnergy(i, phase - 0.55f, level))
            val x = r.left + i * pitch
            val cx = x + bw * 0.5f
            val h = max(bw, maxBarH * e)
            val top = bottom - h

            // Main bar
            fill.color = withAlpha(color, a * 0.88f)
            tmp.set(x, top, x + bw, bottom)
            canvas.drawRoundRect(tmp, bw * 0.5f, bw * 0.5f, fill)

            // Floating echo dot hovering above peak with delayed fall
            val echoY = (bottom - maxBarH * echoE - r.height() * (0.14f + 0.08f * level)).coerceAtLeast(r.top + bw * 0.55f)
            fill.color = mixWhite(color, 0.75f, a * 0.95f)
            canvas.drawCircle(cx, echoY, bw * 0.52f, fill)
        }
    }

    // ---- 10. Twin Frequency: Dua garis sejajar bergerak dengan intensitas berbeda ----------------------------------

    private fun drawTwinFrequency(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val n = 20
        val p1 = (now % 1900L) / 1900f * TWO_PI * level
        val p2 = (now % 1350L) / 1350f * TWO_PI * level
        val amp1 = r.height() * 0.25f * lerp(0.55f, 1f, level)
        val amp2 = r.height() * 0.16f * lerp(0.55f, 1f, level)
        val sep = r.height() * 0.18f

        pathA.reset()
        pathB.reset()
        for (i in 0..n) {
            val t = i / n.toFloat()
            val x = r.left + r.width() * t
            val env = 0.28f + 0.72f * sin(PI.toFloat() * t)
            val yTop = (r.centerY() - sep) - amp1 * env * sin(t * 2.8f * PI.toFloat() - p1)
            val yBot = (r.centerY() + sep) + amp2 * env * sin(t * 4.2f * PI.toFloat() + p2)
            if (i == 0) {
                pathA.moveTo(x, yTop)
                pathB.moveTo(x, yBot)
            } else {
                pathA.lineTo(x, yTop)
                pathB.lineTo(x, yBot)
            }
        }

        val w = max(dp(1.4f), r.height() * 0.125f)
        stroke.strokeWidth = w
        stroke.color = withAlpha(color, a * 0.96f)
        canvas.drawPath(pathA, stroke)

        stroke.strokeWidth = w * 0.85f
        stroke.color = mixWhite(color, 0.50f, a * 0.65f)
        canvas.drawPath(pathB, stroke)
    }

    // ---- 11. Split Frequency: Setiap batang terbagi menjadi beberapa segmen yang aktif bergantian ------------------

    private fun drawSplitFrequency(canvas: Canvas, r: RectF, color: Int, now: Long, phase: Float, level: Float, a: Float) {
        val cols = 5
        val rows = 4
        val bw = max(dp(1.8f), r.width() * 0.125f)
        val pitchX = (r.width() - bw) / (cols - 1).toFloat()
        val gapY = max(dp(1.0f), r.height() * 0.08f)
        val segH = (r.height() - gapY * (rows - 1)) / rows.toFloat()
        val stepTick = ((now / 140L) % rows).toInt()

        for (c in 0 until cols) {
            val e = bandEnergy(c, phase * 1.1f, level)
            val activeCount = (e * rows).toInt().coerceIn(1, rows)
            val x = r.left + c * pitchX
            for (row in 0 until rows) {
                val bottom = r.bottom - row * (segH + gapY)
                val top = bottom - segH
                val isLit = row < activeCount
                val isAlternatingPulse = level > 0.1f && ((row + c + stepTick) % 2 == 0)
                val segAlpha = when {
                    isLit && isAlternatingPulse -> a
                    isLit -> a * 0.68f
                    else -> a * 0.14f
                }
                fill.color = if (isLit && row == activeCount - 1) mixWhite(color, 0.6f, segAlpha) else withAlpha(color, segAlpha)
                tmp.set(x, top, x + bw, bottom)
                canvas.drawRoundRect(tmp, segH * 0.35f, segH * 0.35f, fill)
            }
        }
    }

    // ---- 12. Delta Beat: Geometri segitiga berubah ukuran sesuai intensitas suara ----------------------------------

    private fun drawDeltaBeat(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY() + r.height() * 0.05f
        val maxR = min(r.width(), r.height()) * 0.48f
        val beat = beatPulse(now, level, 560L)
        val outerR = maxR * lerp(0.74f, 0.62f + 0.38f * beat, level)
        val innerR = maxR * lerp(0.38f, 0.28f + 0.34f * (1f - beat * 0.5f), level)

        fun buildTriangle(p: Path, radius: Float, angleOffset: Float) {
            p.reset()
            for (k in 0 until 3) {
                val ang = angleOffset + k * (TWO_PI / 3f)
                val x = cx + cos(ang) * radius
                val y = cy + sin(ang) * radius
                if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
        }

        // Outer glowing delta
        buildTriangle(pathA, outerR, -PI.toFloat() * 0.5f)
        stroke.strokeWidth = max(dp(1.4f), maxR * 0.18f)
        stroke.color = withAlpha(color, a * 0.95f)
        canvas.drawPath(pathA, stroke)

        // Inner pulsing inverted delta
        buildTriangle(pathB, innerR, PI.toFloat() * 0.5f)
        fill.color = mixWhite(color, 0.55f, a * (0.45f + 0.45f * beat))
        canvas.drawPath(pathB, fill)
    }

    // ---- 13. Droplet Sync: Tetesan menyatu dan terpisah berdasarkan intensitas suara -------------------------------

    private fun drawDropletSync(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val beat = beatPulse(now, level, 760L)
        val split = lerp(0.32f, 0.08f + 0.92f * abs(sin((now % 1700L) / 1700f * PI.toFloat())), level)
        val maxSpread = r.width() * 0.33f
        val dropR = min(r.height() * 0.34f, r.width() * 0.17f) * (0.85f + 0.20f * beat)

        val leftX = cx - maxSpread * split
        val rightX = cx + maxSpread * split

        // Liquid bridge connecting droplets when close
        val bridgeStrength = clamp01(1.15f - split * 1.1f)
        if (bridgeStrength > 0.05f) {
            stroke.strokeWidth = dropR * 1.25f * bridgeStrength
            stroke.color = withAlpha(color, a * 0.92f)
            canvas.drawLine(leftX, cy, rightX, cy, stroke)
        }

        // Center core droplet (grows when merged)
        fill.color = withAlpha(color, a * 0.95f)
        canvas.drawCircle(cx, cy, dropR * (0.72f + 0.36f * bridgeStrength), fill)

        // Left & right droplets
        val sideR = dropR * (0.68f + 0.25f * split)
        canvas.drawCircle(leftX, cy, sideR, fill)
        canvas.drawCircle(rightX, cy, sideR, fill)

        // Tiny glossy specular highlights
        fill.color = mixWhite(color, 0.90f, a * 0.72f)
        canvas.drawCircle(leftX - sideR * 0.25f, cy - sideR * 0.25f, sideR * 0.24f, fill)
        canvas.drawCircle(rightX - sideR * 0.25f, cy - sideR * 0.25f, sideR * 0.24f, fill)
    }

    // ---- 14. Chrono Pulse: Dua bidang cahaya bergeser seperti mekanisme jam mewah ----------------------------------

    private fun drawChronoPulse(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rad = min(r.width(), r.height()) * 0.45f
        val beat = beatPulse(now, level, 800L)
        val deg1 = (now % 3600L) / 3600f * 360f * level
        val deg2 = -((now % 2400L) / 2400f * 360f * level) + 180f

        // Subtle horological bezel ring
        stroke.strokeWidth = max(dp(0.8f), rad * 0.10f)
        stroke.color = withAlpha(color, a * 0.25f)
        canvas.drawCircle(cx, cy, rad, stroke)

        // Two counter-sweeping luxury light arcs
        tmp.set(cx - rad * 0.86f, cy - rad * 0.86f, cx + rad * 0.86f, cy + rad * 0.86f)
        stroke.strokeWidth = max(dp(1.6f), rad * 0.22f)
        stroke.color = withAlpha(color, a * 0.95f)
        canvas.drawArc(tmp, deg1, 105f + 25f * beat, false, stroke)

        val innerRad = rad * 0.54f
        tmp.set(cx - innerRad, cy - innerRad, cx + innerRad, cy + innerRad)
        stroke.strokeWidth = max(dp(1.3f), rad * 0.18f)
        stroke.color = mixWhite(color, 0.72f, a * 0.85f)
        canvas.drawArc(tmp, deg2, 115f, false, stroke)

        // Precision center jewel pivot
        fill.color = mixWhite(color, 0.92f, a)
        canvas.drawCircle(cx, cy, rad * (0.14f + 0.05f * beat), fill)
    }

    // ---- 15. Diamond Mechanism: Bingkai berlian berubah perspektif seperti mekanisme mekanis -----------------------

    private fun drawDiamondMechanism(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val rx = r.width() * 0.40f
        val ry = r.height() * 0.46f
        val spin = (now % 3200L) / 3200f * TWO_PI * level
        val beat = beatPulse(now, level, 620L)

        // Pseudo-3D perspective foreshortening along X
        val perspOuter = 0.42f + 0.58f * abs(cos(spin))
        val perspInner = 0.38f + 0.62f * abs(sin(spin * 1.25f))

        fun drawRhombus(p: Path, halfW: Float, halfH: Float) {
            p.reset()
            p.moveTo(cx, cy - halfH)
            p.lineTo(cx + halfW, cy)
            p.lineTo(cx, cy + halfH)
            p.lineTo(cx - halfW, cy)
            p.close()
        }

        // Outer mechanical diamond frame
        drawRhombus(pathA, rx * perspOuter, ry * (0.90f + 0.10f * beat))
        stroke.strokeWidth = max(dp(1.3f), ry * 0.16f)
        stroke.color = withAlpha(color, a * 0.92f)
        canvas.drawPath(pathA, stroke)

        // Counter-rotating inner perspective diamond
        drawRhombus(pathB, rx * 0.62f * perspInner, ry * 0.62f)
        stroke.strokeWidth = max(dp(1.0f), ry * 0.12f)
        stroke.color = mixWhite(color, 0.78f, a * 0.82f)
        canvas.drawPath(pathB, stroke)

        // Vertical axis spine
        stroke.strokeWidth = max(dp(0.8f), ry * 0.09f)
        stroke.color = mixWhite(color, 0.85f, a * 0.55f)
        canvas.drawLine(cx, cy - ry * 0.78f, cx, cy + ry * 0.78f, stroke)
    }

    // ---- 16. VALORA AETHER: V 3D -> 2 pita cahaya mengorbit -> gelombang audio -> menyatu kembali menjadi V --------

    private fun drawValoraAether(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val w = r.width()
        val h = r.height()
        val cycle = if (level > 0.01f) (now % 4800L) / 4800f else 0f
        val beat = beatPulse(now, level, 600L)

        // 4 seamless phases:
        // 0.00..0.22: 3D V emblem
        // 0.22..0.48: V dissolves into 2 orbiting light ribbons
        // 0.48..0.76: ribbons morph into audio waveform
        // 0.76..1.00: waveform converges back into 3D V
        val toOrbit = smoothstep(0.18f, 0.34f, cycle) * (1f - smoothstep(0.46f, 0.60f, cycle))
        val toWave = smoothstep(0.46f, 0.60f, cycle) * (1f - smoothstep(0.74f, 0.88f, cycle))
        val vWeight = clamp01(1f - toOrbit - toWave)

        val segs = 14
        val vHalfW = min(w * 0.36f, h * 0.58f)
        val vTop = cy - h * 0.36f
        val vBot = cy + h * 0.38f
        val strokeW = max(dp(1.5f), h * 0.14f)

        pathA.reset() // Left arm -> Ribbon 1 -> Upper wave
        pathB.reset() // Right arm -> Ribbon 2 -> Lower wave
        pathC.reset() // 3D extruded shadow for V

        val depthOff = max(dp(1.2f), h * 0.09f)
        val orbitAng = cycle * TWO_PI * 3.0f
        val waveScroll = cycle * TWO_PI * 4.0f

        for (i in 0..segs) {
            val t = i / segs.toFloat()

            // Pose 1: 3D V arms (t=0 at top wing, t=1 at bottom apex)
            val vx1 = lerp(cx - vHalfW, cx, t)
            val vy1 = lerp(vTop, vBot, t)
            val vx2 = lerp(cx + vHalfW, cx, t)
            val vy2 = lerp(vTop, vBot, t)

            // Pose 2: Two orbiting light ribbons (3D figure-8 / helix orbit)
            val ang1 = orbitAng + t * PI.toFloat() * 1.45f
            val ang2 = ang1 + PI.toFloat()
            val ox1 = cx + cos(ang1) * w * 0.38f
            val oy1 = cy + sin(ang1 * 2f) * h * 0.32f
            val ox2 = cx + cos(ang2) * w * 0.38f
            val oy2 = cy + sin(ang2 * 2f) * h * 0.32f

            // Pose 3: Flowing audio waveform across full width
            val wx = r.left + w * t
            val env = 0.25f + 0.75f * sin(PI.toFloat() * t)
            val amp = h * (0.28f + 0.12f * beat) * env
            val wy1 = cy - amp * sin(t * 3.0f * PI.toFloat() - waveScroll)
            val wy2 = cy + amp * 0.65f * sin(t * 3.0f * PI.toFloat() - waveScroll + 1.1f)

            val x1 = vx1 * vWeight + ox1 * toOrbit + wx * toWave
            val y1 = vy1 * vWeight + oy1 * toOrbit + wy1 * toWave
            val x2 = vx2 * vWeight + ox2 * toOrbit + wx * toWave
            val y2 = vy2 * vWeight + oy2 * toOrbit + wy2 * toWave

            if (i == 0) {
                pathA.moveTo(x1, y1)
                pathB.moveTo(x2, y2)
                pathC.moveTo(x1 + depthOff, y1 + depthOff * 0.6f)
            } else {
                pathA.lineTo(x1, y1)
                pathB.lineTo(x2, y2)
                pathC.lineTo(x1 + depthOff, y1 + depthOff * 0.6f)
            }
        }

        // 3D metallic depth extrusion when in V pose
        if (vWeight > 0.1f) {
            stroke.strokeWidth = strokeW * 1.25f
            stroke.color = mixDark(color, 0.45f, a * 0.55f * vWeight)
            canvas.drawPath(pathC, stroke)
        }

        // Soft aether glow halo behind both ribbons
        stroke.strokeWidth = strokeW * 2.1f
        stroke.color = withAlpha(color, a * 0.22f)
        canvas.drawPath(pathA, stroke)
        canvas.drawPath(pathB, stroke)

        // Ribbon B (secondary light ribbon)
        stroke.strokeWidth = strokeW * 0.95f
        stroke.color = mixWhite(color, 0.35f, a * 0.85f)
        canvas.drawPath(pathB, stroke)

        // Ribbon A (primary bright ribbon)
        stroke.strokeWidth = strokeW * 1.15f
        stroke.color = withAlpha(color, a)
        canvas.drawPath(pathA, stroke)

        // Bright white core highlight
        stroke.strokeWidth = strokeW * 0.42f
        stroke.color = mixWhite(color, 0.92f, a * 0.90f)
        canvas.drawPath(pathA, stroke)
    }

    // ---- 17. Triune Motion: Tiga elemen melengkung bergerak dengan ritme yang saling terhubung ---------------------

    private fun drawTriuneMotion(canvas: Canvas, r: RectF, color: Int, now: Long, level: Float, a: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val maxR = min(r.width(), r.height()) * 0.46f
        val spin = (now % 3600L) / 3600f * 360f * level
        val breathe = sin((now % 1400L) / 1400f * TWO_PI) * level

        val arcW = max(dp(1.45f), maxR * 0.20f)
        for (k in 0 until 3) {
            val phaseK = sin((now % 1400L) / 1400f * TWO_PI + k * (TWO_PI / 3f)) * level
            val rad = maxR * (0.64f + 0.20f * phaseK + 0.08f * breathe)
            tmp.set(cx - rad, cy - rad, cx + rad, cy + rad)
            stroke.strokeWidth = arcW
            stroke.color = mixWhite(color, 0.22f * k, a * (0.72f + 0.28f * (0.5f + 0.5f * phaseK)))
            val startDeg = spin + k * 120f
            canvas.drawArc(tmp, startDeg, 68f + 16f * (0.5f + 0.5f * phaseK), false, stroke)
        }
    }

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
        private val REST = floatArrayOf(0.32f, 0.62f, 0.92f, 0.54f, 0.36f)
    }
}
