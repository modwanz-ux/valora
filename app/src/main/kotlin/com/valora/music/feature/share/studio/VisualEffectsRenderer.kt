package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * VALORA Visual Effects Studio — 100% Free Procedural Canvas & Optical Pixel Engine.
 * Supports all 78 effects across 7 categories with multi-layer stacking, zero-GC pooled buffers,
 * and adaptive quality for smooth real-time preview and Full HD/720p MP4 export.
 */
class VisualEffectsRenderer {
    private var srcPixels = IntArray(0)
    private var dstPixels = IntArray(0)
    private var blurPixels = IntArray(0)
    private var blurW = 0
    private var blurH = 0
    private var outBuffer: Bitmap? = null

    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val addPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val screenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }

    // Reusable pooled deterministic seeds (zero per-frame allocation)
    private fun hash(s: Double): Float {
        val v = sin(s) * 43758.5453123
        return (v - floor(v)).toFloat()
    }

    private val particleSeeds = Array(160) { i ->
        floatArrayOf(
            hash(i * 19.31 + 3.7), // 0: x0
            hash(i * 41.17 + 11.3), // 1: y0
            hash(i * 63.73 + 21.9), // 2: depth 0..1
            0.45f + hash(i * 83.41 + 7.1) * 1.10f, // 3: sizeScale
            0.55f + hash(i * 97.13 + 17.5) * 0.90f, // 4: speedScale
            hash(i * 113.59 + 5.9), // 5: phase
            0.8f + hash(i * 131.27 + 29.1) * 2.4f, // 6: driftFreq
            (hash(i * 149.83 + 13.7) - 0.5f) * 2.8f, // 7: rotSpeed
            hash(i * 173.47 + 41.2), // 8: variant
        )
    }

    private val opticalDrops = Array(26) { i ->
        val sz = hash(i * 57.23 + 2.6)
        val rScale = 0.50f + sz * sz * 1.45f
        floatArrayOf(
            0.03f + hash(i * 19.37 + 1.4) * 0.94f,
            (0.048f + hash(i * 31.17 + 4.8) * 0.090f) * (0.72f + rScale * 0.36f),
            hash(i * 43.91 + 7.2),
            rScale,
            2.2f + hash(i * 71.53 + 6.1) * 5.0f,
            0.006f + hash(i * 83.19 + 3.9) * 0.016f,
            0.18f + hash(i * 97.41 + 8.3) * 0.42f,
            hash(i * 113.7 + 4.1),
            7.1f + hash(i * 131.9 + 9.5) * 8.9f,
        )
    }

    private val microBeads = Array(96) { i ->
        val sz = hash(i * 59.37 + 27.8)
        val rScale = if (i % 13 == 0) 1.15f + sz * 0.85f else 0.24f + sz * sz * 1.12f
        floatArrayOf(
            0.02f + hash(i * 17.13 + 9.2) * 0.96f,
            0.03f + hash(i * 37.81 + 19.4) * 0.94f,
            rScale,
            0.98f + hash(i * 79.29 + 13.5) * 0.34f,
            hash(i * 101.3 + 5.7),
        )
    }

    private fun ensureOutBuffer(w: Int, h: Int): Bitmap {
        val needed = w * h
        if (srcPixels.size != needed) {
            srcPixels = IntArray(needed)
            dstPixels = IntArray(needed)
        }
        val cur = outBuffer
        if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h) return cur
        val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBuffer = created
        return created
    }

    fun release() {
        outBuffer = null
        srcPixels = IntArray(0)
        dstPixels = IntArray(0)
        blurPixels = IntArray(0)
    }

    /** Applies all active VFX layers in user order onto [workBmp] and draws the final result onto [targetCanvas]. */
    fun applyLayers(
        targetCanvas: Canvas,
        workBmp: Bitmap,
        w: Int,
        h: Int,
        tSec: Float,
        layers: List<ActiveVfxLayer>,
    ) {
        if (workBmp.isRecycled || w <= 0 || h <= 0) return
        val workCanvas = Canvas(workBmp)
        val active = layers.filter { it.enabled && it.get(VfxParam.OPACITY) > 0.01f && it.get(VfxParam.INTENSITY) > 0.01f }

        for (layer in active) {
            when (layer.effect.category) {
                VfxCategory.HUJAN -> applyRainLayer(workBmp, workCanvas, w, h, tSec, layer)
                VfxCategory.SALJU -> applySnowLayer(workCanvas, w, h, tSec, layer)
                VfxCategory.AIR -> applyWaterLayer(workBmp, workCanvas, w, h, tSec, layer)
                VfxCategory.CAHAYA -> applyLightLayer(workCanvas, w, h, tSec, layer)
                VfxCategory.PARTIKEL -> applyParticleLayer(workCanvas, w, h, tSec, layer)
                VfxCategory.ALAM -> applyNatureLayer(workCanvas, w, h, tSec, layer)
                VfxCategory.KREATIF -> applyCreativeLayer(workBmp, workCanvas, w, h, tSec, layer)
            }
            applyColorAdjustmentsIfNeeded(workBmp, workCanvas, layer)
        }

        targetCanvas.drawBitmap(workBmp, 0f, 0f, null)
    }

    // =========================================================================
    // COLOR GRADING (Brightness, Contrast, Saturation, Temperature)
    // =========================================================================
    private fun applyColorAdjustmentsIfNeeded(workBmp: Bitmap, workCanvas: Canvas, layer: ActiveVfxLayer) {
        val bright = layer.params[VfxParam.BRIGHTNESS]
        val contrast = layer.params[VfxParam.CONTRAST]
        val sat = layer.params[VfxParam.SATURATION]
        val temp = layer.params[VfxParam.TEMPERATURE]
        val needsGrade = (bright != null && abs(bright - 0.5f) > 0.02f) ||
            (contrast != null && abs(contrast - 0.5f) > 0.02f) ||
            (sat != null && abs(sat - 0.5f) > 0.02f) ||
            (temp != null && abs(temp - 0.5f) > 0.02f)
        if (!needsGrade) return

        val cm = ColorMatrix()
        if (sat != null && abs(sat - 0.5f) > 0.02f) {
            val sMat = ColorMatrix().apply { setSaturation((sat * 2f).coerceIn(0f, 2f)) }
            cm.postConcat(sMat)
        }
        val cVal = if (contrast != null) (0.5f + contrast).coerceIn(0.4f, 1.8f) else 1f
        val bOff = if (bright != null) (bright - 0.5f) * 110f else 0f
        val tShift = if (temp != null) (temp - 0.5f) * 32f else 0f
        val tr = (1f - cVal) * 128f + bOff
        val bcMat = ColorMatrix(
            floatArrayOf(
                cVal, 0f, 0f, 0f, tr + tShift,
                0f, cVal, 0f, 0f, tr + tShift * 0.25f,
                0f, 0f, cVal, 0f, tr - tShift,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        cm.postConcat(bcMat)
        val out = ensureOutBuffer(workBmp.width, workBmp.height)
        val oc = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        oc.drawBitmap(workBmp, 0f, 0f, p)
        workCanvas.drawBitmap(out, 0f, 0f, null)
    }

    // =========================================================================
    // A. HUJAN (12 ULTRA-REALISTIC OPTICAL REFRACTION & WET-GLASS RAIN EFFECTS)
    // =========================================================================
    private fun sampleBilinearChannel(src: IntArray, w: Int, h: Int, sx: Float, sy: Float, shift: Int): Float {
        val cx = sx.coerceIn(0f, (w - 1).toFloat() - 0.001f)
        val cy = sy.coerceIn(0f, (h - 1).toFloat() - 0.001f)
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val fx = cx - x0
        val fy = cy - y0
        val r0 = y0 * w
        val r1 = y1 * w
        val c00 = (src[r0 + x0] ushr shift) and 0xFF
        val c10 = (src[r0 + x1] ushr shift) and 0xFF
        val c01 = (src[r1 + x0] ushr shift) and 0xFF
        val c11 = (src[r1 + x1] ushr shift) and 0xFF
        val top = c00 + (c10 - c00) * fx
        val bot = c01 + (c11 - c01) * fx
        return top + (bot - top) * fy
    }

    /** Fast deterministic spatial hash in [0, 1) for realistic wet-glass micro-grain along rivulets. */
    private fun glassMicroHash(px: Int, py: Int, seed: Int): Float {
        var n = (px * 374761393) xor (py * 668265263) xor (seed * 1442695041)
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0xFFFF) / 65536f
    }

    /** Multi-octave organic glass-friction path (erratic micro-kinks & natural S-drift, never robotic sine). */
    private fun meanderX(baseX: Float, yNorm: Float, freq: Float, ampPx: Float, seedIdx: Int, slantPx: Float = 0f): Float {
        val sd = seedIdx.toFloat()
        val a = yNorm * (freq * 1.35f) + sd * 1.91f
        val b = yNorm * (freq * 3.70f) + sd * 4.37f
        val c = yNorm * (freq * 8.40f) + sd * 7.13f
        val w1 = sin(a) * 0.54f + sin(a * 1.67f + 0.8f) * 0.28f
        val w2 = sin(b + sin(a * 2.1f) * 0.85f) * 0.26f
        val w3 = sin(c) * 0.08f
        return baseX + (w1 + w2 + w3) * ampPx + (yNorm - 0.5f) * slantPx
    }

    /**
     * Natural stick-slip gravity progression:
     * Real raindrops cling to glass, pause/crawl slowly, then surge downward under gravity.
     */
    private fun stickSlipProgress(phase: Float, speed: Float, tSec: Float, spanSec: Float, seedIdx: Int): Float {
        if (speed <= 0.001f) return phase
        val raw = phase + (tSec * speed / spanSec)
        val u = raw - floor(raw)
        val ph = seedIdx * 2.17f
        // Monotonic stick-slip warp (derivative always > 0, alternates slow cling & gravity surge)
        val slip = u + (0.042f * sin(u * 12.566f + ph) + 0.018f * sin(u * 25.132f + ph * 1.7f))
        val clamped = slip - floor(slip)
        return if (clamped < 0f) clamped + 1f else clamped
    }

    private fun prepareBlur(baseBmp: Bitmap, w: Int, h: Int, amt: Float): IntArray? {
        if (amt <= 0.04f) return null
        val bW = (w / 4).coerceAtLeast(32)
        val bH = (h / 4).coerceAtLeast(32)
        val scaled = runCatching { Bitmap.createScaledBitmap(baseBmp, bW, bH, true) }.getOrNull() ?: return null
        val blurred = runCatching { Gfx.blurred(scaled, 2.5f + amt * 8f, keepSize = true) }.getOrNull() ?: scaled
        var res: IntArray? = null
        if (blurred.width == bW && blurred.height == bH) {
            if (blurPixels.size != bW * bH) blurPixels = IntArray(bW * bH)
            blurred.getPixels(blurPixels, 0, bW, 0, 0, bW, bH)
            blurW = bW; blurH = bH; res = blurPixels
        }
        return res
    }

    /**
     * Camera-lens optical liquid water droplet:
     * - 100% transparent refractive interior (2D aspherical lens displacement warping real scene pixels underneath)
     * - Organic surface-tension irregular blob/teardrop silhouette (never fake geometric ovals)
     * - Delicate physical Fresnel rim (subtle 1-2px dark refraction border + soft natural light-matched meniscus)
     * - ZERO artificial painted white dots or cartoon bubbles
     */
    private fun refractDroplet(
        src: IntArray, dst: IntArray, w: Int, h: Int,
        cx: Float, cy: Float, rx: Float, ry: Float, seedIdx: Int,
        opacity: Float, glowAmt: Float, refractScale: Float,
        blurSrc: IntArray?, blurMix: Float, dofSoft: Float = 0f,
        tintColor: Int = 0, tintStrength: Float = 0f,
        teardropPinch: Float = 0f, meniscusBoost: Float = 0f,
    ) {
        if (rx < 2.2f || ry < 2.2f) return
        val pad = max(rx, ry) * 1.38f + 2f
        val x0 = (cx - pad).toInt().coerceIn(0, w - 1)
        val x1 = (cx + pad).toInt().coerceIn(0, w - 1)
        val y0 = (cy - pad).toInt().coerceIn(0, h - 1)
        val y1 = (cy + pad).toInt().coerceIn(0, h - 1)
        if (x0 >= x1 || y0 >= y1) return
        val invRx = 1f / rx; val invRy = 1f / ry
        val rX = rx * refractScale; val rY = ry * refractScale
        val hasTint = tintStrength > 0.01f && tintColor != 0
        val tR = if (hasTint) ((tintColor ushr 16) and 0xFF).toFloat() else 255f
        val tG = if (hasTint) ((tintColor ushr 8) and 0xFF).toFloat() else 255f
        val tB = if (hasTint) (tintColor and 0xFF).toFloat() else 255f
        val p1 = seedIdx * 2.13f + 0.7f
        val p2 = seedIdx * 4.71f + 1.9f
        val p3 = seedIdx * 6.31f + 3.1f

        for (py in y0..y1) {
            val dy = (py - cy) * invRy
            val baseSag = 1f + dy * (0.26f + teardropPinch * 0.44f)
            val upperPinch = if (teardropPinch > 0.01f && dy < 0f) (1f - dy * dy * 0.72f * teardropPinch).coerceAtLeast(0.14f) else 1f
            val sagW = (baseSag * upperPinch).coerceAtLeast(0.14f)
            val rowOff = py * w
            for (px in x0..x1) {
                val dx = ((px - cx) * invRx) / sagW
                val ang = kotlin.math.atan2(dy, dx)
                // Irregular organic liquid surface-tension contour
                val wobble = 1f + (1f - teardropPinch * 0.50f) * (
                    0.12f * cos(2f * ang + p1) +
                    0.08f * sin(3f * ang + p2) +
                    0.04f * cos(5f * ang + p3)
                )
                val nx = dx / wobble; val ny = dy / wobble
                val r2 = nx * nx + ny * ny
                if (r2 >= 1.18f) continue
                val dIdx = rowOff + px
                if (r2 >= 1f) {
                    // Subtle contact shadow directly beneath bottom-right liquid rim
                    if (ny > 0.05f && nx > -0.25f) {
                        val sh = (1f - (sqrt(r2) - 1f) / 0.14f).coerceIn(0f, 1f) * 0.34f * opacity
                        if (sh > 0.01f) {
                            val dp = dst[dIdx]; val keep = 1f - sh
                            dst[dIdx] = (0xFF shl 24) or
                                ((((dp ushr 16) and 0xFF) * keep).toInt() shl 16) or
                                ((((dp ushr 8) and 0xFF) * keep).toInt() shl 8) or
                                (((dp and 0xFF) * keep).toInt())
                        }
                    }
                    continue
                }
                val r = sqrt(r2)
                val nz = sqrt((1f - r2).coerceAtLeast(0.001f))
                val edgeAlpha = ((1f - r) / (0.10f + dofSoft * 0.22f)).coerceIn(0f, 1f) * opacity
                if (edgeAlpha <= 0.01f) continue

                // True spherical liquid lens refraction (pulls/inverts background scene pixels sharply near rim)
                val lensPower = (1.10f + r2 * 1.45f) * (1.0f - nz * 0.28f)
                val dxR = nx * rX * lensPower
                val dyR = ny * rY * lensPower * 1.15f
                var rIn = sampleBilinearChannel(src, w, h, px - dxR * 1.03f, py - dyR * 1.03f, 16)
                var gIn = sampleBilinearChannel(src, w, h, px - dxR, py - dyR, 8)
                var bIn = sampleBilinearChannel(src, w, h, px - dxR * 0.97f, py - dyR * 0.97f, 0)

                if (blurSrc != null && blurW > 0 && blurH > 0 && blurMix > 0.02f) {
                    val bp = blurSrc[((py - dyR) * blurH / h).roundToInt().coerceIn(0, blurH - 1) * blurW + ((px - dxR) * blurW / w).roundToInt().coerceIn(0, blurW - 1)]
                    rIn += (((bp ushr 16) and 0xFF) - rIn) * blurMix
                    gIn += (((bp ushr 8) and 0xFF) - gIn) * blurMix
                    bIn += ((bp and 0xFF) - bIn) * blurMix
                }

                // Natural scene-coupled luminance response (no opaque white blobs!)
                val luma = (rIn * 0.299f + gIn * 0.587f + bIn * 0.114f) / 255f
                val ambientFloor = 0.16f + glowAmt * 0.14f
                val lightResp = ambientFloor + luma * 0.84f

                // Delicate physical dark Fresnel border (1-2px water-to-air boundary)
                val fresnelRim = ((r - 0.78f) / 0.22f).coerceIn(0f, 1f)
                val darkBorder = 1f - fresnelRim * fresnelRim * (0.48f + meniscusBoost * 0.14f)

                // Soft internal TIR shading on upper-left wall (gives true 3D water thickness)
                val tirDir = ((-ny * 0.70f - nx * 0.45f) + 0.15f).coerceIn(0f, 1f)
                val tirShade = 1f - ((r - 0.40f) / 0.60f).coerceIn(0f, 1f) * tirDir * 0.36f

                // Subtle bottom caustic glow (concentrated refracted light, NOT painted white)
                val cBand = (1f - abs(r - 0.84f) / (0.18f + dofSoft * 0.08f)).coerceIn(0f, 1f)
                val cArc = (ny * 0.86f + nx * 0.32f).coerceIn(0f, 1f)
                val caustic = (cBand * cBand) * (cArc * cArc) * (38f * lightResp + meniscusBoost * 24f + glowAmt * 22f)

                // Tiny crisp micro-glint only on upper meniscus (never a big white circle)
                val sDx = nx + 0.36f; val sDy = ny + 0.38f; val sD2 = sDx * sDx + sDy * sDy
                val sRad = 0.022f + dofSoft * 0.014f
                val spec = if (sD2 < sRad) {
                    val sp = 1f - sD2 / sRad
                    sp * sp * sp * (42f * lightResp + meniscusBoost * 22f + glowAmt * 20f) * (1f - dofSoft * 0.4f)
                } else 0f

                // Slight contrast boost inside clear liquid lens (water acts as a clean optical magnifier)
                var rO = (rIn * 1.04f) * darkBorder * tirShade + caustic + spec
                var gO = (gIn * 1.04f) * darkBorder * tirShade + caustic + spec
                var bO = (bIn * 1.05f) * darkBorder * tirShade + caustic + spec * 1.05f

                if (hasTint) {
                    val ts = (cBand * cArc * 0.45f + fresnelRim * 0.28f) * tintStrength * (0.45f + glowAmt * 0.55f)
                    rO += tR * ts * 0.42f; gO += tG * ts * 0.42f; bO += tB * ts * 0.42f
                }

                val rI = rO.roundToInt().coerceIn(0, 255)
                val gI = gO.roundToInt().coerceIn(0, 255)
                val bI = bO.roundToInt().coerceIn(0, 255)
                if (edgeAlpha >= 0.98f) {
                    dst[dIdx] = (0xFF shl 24) or (rI shl 16) or (gI shl 8) or bI
                } else {
                    val dp = dst[dIdx]
                    val dr = (dp ushr 16) and 0xFF; val dg = (dp ushr 8) and 0xFF; val db = dp and 0xFF
                    dst[dIdx] = (0xFF shl 24) or
                        ((dr + (rI - dr) * edgeAlpha).roundToInt().coerceIn(0, 255) shl 16) or
                        ((dg + (gI - dg) * edgeAlpha).roundToInt().coerceIn(0, 255) shl 8) or
                        ((db + (bI - db) * edgeAlpha).roundToInt().coerceIn(0, 255))
                }
            }
        }
    }

    /**
     * Ultra-realistic vertical wet-glass water rivulet & granular micro-bead trail:
     * - Physically warps BOTH X and Y background pixels so horizontal edges/petals/lines visibly bow like real water
     * - Leaves organic speckled micro-droplet wet texture along the channel (matching real camera-on-glass footage)
     * - Zero artificial solid white streaks
     */
    private fun refractTrail(
        src: IntArray, dst: IntArray, w: Int, h: Int,
        baseX: Float, headY: Float, trailLen: Float, maxHalfW: Float,
        freq: Float, ampPx: Float, seedIdx: Int, opacity: Float, glowAmt: Float,
        slantPx: Float = 0f, tintColor: Int = 0, tintStrength: Float = 0f,
    ) {
        if (maxHalfW < 1.4f || trailLen < 6f) return
        val y0 = (headY - trailLen).toInt().coerceIn(0, h - 1)
        val y1 = headY.toInt().coerceIn(0, h - 1)
        if (y0 >= y1) return
        val hf = h.toFloat()
        val hasTint = tintStrength > 0.01f && tintColor != 0
        val tR = if (hasTint) ((tintColor ushr 16) and 0xFF).toFloat() else 255f
        val tG = if (hasTint) ((tintColor ushr 8) and 0xFF).toFloat() else 255f
        val tB = if (hasTint) (tintColor and 0xFF).toFloat() else 255f
        val sd = seedIdx.toFloat()

        for (py in y0..y1) {
            val frac = (abs(headY - py) / trailLen).coerceIn(0f, 1f)
            val fade = (1f - frac * frac * 0.72f) * opacity
            if (fade <= 0.02f) continue
            // Organic necking/beading width variation along the wet rivulet
            val pinch = (0.58f + 0.34f * sin(py * 0.042f + sd * 3.1f) + 0.22f * sin(py * 0.115f + sd * 1.7f)).coerceIn(0.32f, 1.35f)
            val halfW = (maxHalfW * (1f - frac * 0.48f) * pinch).coerceAtLeast(1.8f)
            val cx = meanderX(baseX, py / hf, freq, ampPx, seedIdx, slantPx)
            val x0 = (cx - halfW - 1f).toInt().coerceIn(0, w - 1)
            val x1 = (cx + halfW + 1f).toInt().coerceIn(0, w - 1)
            val invHw = 1f / halfW; val rowOff = py * w
            for (px in x0..x1) {
                val nx = (px - cx) * invHw
                val absNx = abs(nx)
                if (absNx >= 1f) continue
                val dIdx = rowOff + px

                // Fine organic wet-glass micro-bead grain along the channel (characteristic of real window rain)
                val grain = glassMicroHash(px / 2, py / 2, seedIdx + 91)
                val beadMask = if (frac > 0.18f && grain < 0.22f) 0.38f else 1.0f
                val edgeAA = ((1f - absNx) / 0.24f).coerceIn(0f, 1f) * fade * beadMask
                if (edgeAA <= 0.01f) continue

                // True 2D cylindrical water-channel refraction:
                // Horizontal bend + strong vertical upward pull so crossed lines/petals physically curve!
                val centerDepth = (1f - absNx * absNx).coerceAtLeast(0f)
                val shiftX = nx * halfW * 2.35f
                val shiftY = centerDepth * halfW * (2.65f + (grain - 0.5f) * 0.90f)
                val rIn = sampleBilinearChannel(src, w, h, px - shiftX * 1.03f, py - shiftY, 16)
                val gIn = sampleBilinearChannel(src, w, h, px - shiftX, py - shiftY, 8)
                val bIn = sampleBilinearChannel(src, w, h, px - shiftX * 0.97f, py - shiftY, 0)

                val luma = (rIn * 0.299f + gIn * 0.587f + bIn * 0.114f) / 255f
                val rimDark = 1f - ((absNx - 0.68f) / 0.32f).coerceIn(0f, 1f) * 0.34f
                val microSpark = if (grain > 0.86f) (grain - 0.86f) * 145f * (0.25f + luma * 0.75f + glowAmt * 0.30f) else 0f
                val edgeGlint = (1f - abs(nx + 0.62f) / 0.28f).coerceIn(0f, 1f)
                val spec = edgeGlint * edgeGlint * (12f + luma * 36f + glowAmt * 18f) + microSpark

                var rO = rIn * rimDark + spec
                var gO = gIn * rimDark + spec
                var bO = bIn * rimDark + spec * 1.04f
                if (hasTint) {
                    val ts = (1f - absNx) * tintStrength * (0.24f + glowAmt * 0.30f)
                    rO += tR * ts; gO += tG * ts; bO += tB * ts
                }
                val dp = dst[dIdx]
                val dr = (dp ushr 16) and 0xFF; val dg = (dp ushr 8) and 0xFF; val db = dp and 0xFF
                dst[dIdx] = (0xFF shl 24) or
                    ((dr + (rO.roundToInt().coerceIn(0, 255) - dr) * edgeAA).roundToInt().coerceIn(0, 255) shl 16) or
                    ((dg + (gO.roundToInt().coerceIn(0, 255) - dg) * edgeAA).roundToInt().coerceIn(0, 255) shl 8) or
                    ((db + (bO.roundToInt().coerceIn(0, 255) - db) * edgeAA).roundToInt().coerceIn(0, 255))
            }
        }
    }

    private fun applyRainLayer(workBmp: Bitmap, workCanvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val intensity = layer.get(VfxParam.INTENSITY)
        val speedPct = layer.get(VfxParam.SPEED)
        val sizePct = layer.get(VfxParam.SIZE)
        val opacity = layer.get(VfxParam.OPACITY)
        val blurAmt = layer.get(VfxParam.BLUR)
        val glowAmt = layer.get(VfxParam.GLOW)
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)

        // Cinematic / Heavy / Drizzle falling airborne rain curtains
        if (eff == VfxEffect.HUJAN_SINEMATIK || eff == VfxEffect.HUJAN_LEBAT || eff == VfxEffect.GERIMIS_LEMBUT) {
            val density = layer.get(VfxParam.DENSITY)
            val slant = (layer.get(VfxParam.DIRECTION) - 0.5f) * 0.45f
            val count = when (eff) {
                VfxEffect.HUJAN_LEBAT -> (150 * density * intensity).roundToInt().coerceIn(28, 160)
                VfxEffect.GERIMIS_LEMBUT -> (65 * density * intensity).roundToInt().coerceIn(14, 90)
                else -> (105 * density * intensity).roundToInt().coerceIn(22, 130)
            }
            val baseLen = when (eff) {
                VfxEffect.HUJAN_LEBAT -> hf * (0.065f + sizePct * 0.06f)
                VfxEffect.GERIMIS_LEMBUT -> hf * (0.024f + sizePct * 0.025f)
                else -> hf * (0.045f + sizePct * 0.045f)
            }
            for (i in 0 until count) {
                val s = particleSeeds[i % particleSeeds.size]
                val depth = 0.35f + s[2] * 0.65f
                val yNorm = ((s[1] + tSec * (0.55f + speedPct * 2.4f) * s[4] * depth) % 1.25f) - 0.12f
                val xNorm = (s[0] + yNorm * slant + 2f) % 1f
                val x0 = xNorm * wf; val y0 = yNorm * hf
                val len = baseLen * depth * s[3]
                val x1 = x0 + len * slant; val y1 = y0 + len
                strokePaint.strokeWidth = max(1f, unit * (0.0012f + sizePct * 0.0018f) * depth)
                val alpha = (opacity * (0.22f + depth * 0.46f) * (0.65f + glowAmt * 0.35f)).coerceIn(0.04f, 0.82f)
                strokePaint.shader = LinearGradient(x0, y0, x1, y1, Color.TRANSPARENT, Gfx.withAlpha(eff.accentColor, alpha), Shader.TileMode.CLAMP)
                workCanvas.drawLine(x0, y0, x1, y1, strokePaint)
            }
            strokePaint.shader = null
            if (eff == VfxEffect.HUJAN_SINEMATIK) {
                drawPaint.shader = LinearGradient(0f, hf * 0.65f, 0f, hf, Color.TRANSPARENT, Gfx.withAlpha(0xFF4C80A8.toInt(), 0.18f * opacity), Shader.TileMode.CLAMP)
                workCanvas.drawRect(0f, hf * 0.65f, wf, hf, drawPaint)
                drawPaint.shader = null
            }
            return
        }

        // Only add subtle atmospheric lighting for explicitly named neon / night-window styles
        // (Hujan di Kaca, Butiran Air, Aliran Air, Tetesan Mengalir, Kaca Basah, Jejak Aliran stay 100% clean pure glass!)
        val atm = opacity * (0.35f + glowAmt * 0.65f)
        if (eff == VfxEffect.HUJAN_NEON) {
            val neonCols = intArrayOf(0xFF00E5FF.toInt(), 0xFFFF2AD4.toInt(), 0xFF7B42FF.toInt(), 0xFF00FFB8.toInt())
            for (k in neonCols.indices) {
                val ox = (0.18f + k * 0.22f) * wf; val oy = (0.30f + (k % 2) * 0.32f) * hf; val rad = unit * 0.22f
                drawPaint.shader = RadialGradient(ox, oy, rad, intArrayOf(Gfx.withAlpha(neonCols[k], 0.28f * atm), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                workCanvas.drawCircle(ox, oy, rad, drawPaint)
            }
            drawPaint.shader = null
        } else if (eff == VfxEffect.HUJAN_JENDELA_MALAM) {
            val cols = intArrayOf(0xFFFFB860.toInt(), 0xFF9AC8FF.toInt(), 0xFFFF6E4A.toInt())
            for (k in cols.indices) {
                val ox = (0.22f + k * 0.28f) * wf; val oy = (0.32f + (k % 2) * 0.28f) * hf; val rad = unit * 0.20f
                drawPaint.shader = RadialGradient(ox, oy, rad, intArrayOf(Gfx.withAlpha(cols[k], 0.22f * atm), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                workCanvas.drawCircle(ox, oy, rad, drawPaint)
            }
            drawPaint.shader = null
        }

        val outBmp = ensureOutBuffer(w, h)
        workBmp.getPixels(srcPixels, 0, w, 0, 0, w, h)
        System.arraycopy(srcPixels, 0, dstPixels, 0, srcPixels.size)
        val isWet = eff == VfxEffect.EFEK_KACA_BASAH
        val blurArr = prepareBlur(workBmp, w, h, if (isWet) (0.34f + blurAmt * 0.66f) else blurAmt)
        val sizeFactor = 0.55f + sizePct * 1.15f
        val speedFactor = speedPct * 2.25f

        // Subtle misted condensation veil for Efek Kaca Basah
        if (isWet && blurArr != null && blurW > 0 && blurH > 0) {
            val wetMix = (0.24f + blurAmt * 0.42f) * opacity
            val lift = (5f * opacity * (0.4f + glowAmt * 0.6f)).roundToInt()
            for (py in 0 until h) {
                val bRow = (py * blurH / h).coerceIn(0, blurH - 1) * blurW; val row = py * w
                for (px in 0 until w) {
                    val k = row + px; val sp = srcPixels[k]; val bp = blurArr[bRow + (px * blurW / w).coerceIn(0, blurW - 1)]
                    val sr = (sp ushr 16) and 0xFF; val sg = (sp ushr 8) and 0xFF; val sb = sp and 0xFF
                    dstPixels[k] = (0xFF shl 24) or
                        ((sr + (((bp ushr 16) and 0xFF) - sr) * wetMix + lift).roundToInt().coerceIn(0, 255) shl 16) or
                        ((sg + (((bp ushr 8) and 0xFF) - sg) * wetMix + lift).roundToInt().coerceIn(0, 255) shl 8) or
                        ((sb + ((bp and 0xFF) - sb) * wetMix + lift + 1).roundToInt().coerceIn(0, 255))
                }
            }
        }

        val tint = if (eff == VfxEffect.HUJAN_NEON) 0xFF38E8FF.toInt() else 0
        val tintStr = if (eff == VfxEffect.HUJAN_NEON) 0.36f else 0f
        val meniscus = when (eff) {
            VfxEffect.BUTIRAN_AIR, VfxEffect.TETESAN_AIR_MAKRO -> 0.85f
            VfxEffect.HUJAN_DI_KACA, VfxEffect.HUJAN_JENDELA_MALAM, VfxEffect.TETESAN_AIR_MENGALIR -> 0.62f
            else -> 0.40f
        }

        // 1. Clinging organic droplets on glass (properly scaled so real 2D lens refraction is clearly visible!)
        val beadRatio = when (eff) {
            VfxEffect.BUTIRAN_AIR, VfxEffect.EFEK_KACA_BASAH -> 0.95f
            VfxEffect.HUJAN_DI_KACA, VfxEffect.HUJAN_JENDELA_MALAM -> 0.58f
            VfxEffect.TETESAN_AIR_MAKRO -> 0.65f
            VfxEffect.TETESAN_AIR_MENGALIR -> 0.36f
            else -> 0.30f
        }
        val beadCount = (microBeads.size * intensity * beadRatio).roundToInt().coerceIn(8, microBeads.size)
        val macroMul = when (eff) {
            VfxEffect.TETESAN_AIR_MAKRO -> 1.85f
            VfxEffect.BUTIRAN_AIR -> 1.45f
            else -> 1.20f
        }
        for (i in 0 until beadCount) {
            val b = microBeads[i]
            val br = unit * 0.0105f * b[2] * sizeFactor * macroMul
            refractDroplet(
                srcPixels, dstPixels, w, h, b[0] * wf, b[1] * hf, br, br * b[3], i + 11,
                opacity * 0.95f, glowAmt, 2.55f, if (isWet) null else blurArr,
                if (isWet) 0f else blurAmt * 0.35f, b[4] * 0.32f, tint, tintStr, 0f, meniscus,
            )
        }

        // 2. Hero teardrop centerpiece for Tetesan Air Mengalir
        if (eff == VfxEffect.TETESAN_AIR_MENGALIR) {
            val u = stickSlipProgress(0.30f, (0.18f + speedPct * 1.45f) * 0.34f, tSec, 14.5f, 7)
            val heroY = (0.22f + u * 0.58f) * hf
            val heroX = wf * 0.50f + sin(u * 6.28f) * unit * 0.018f
            val morph = 1f + sin(tSec * (1.2f + speedPct * 2f)) * 0.045f
            val hRx = unit * 0.088f * sizeFactor * (2f - morph); val hRy = hRx * 1.45f * morph
            refractTrail(srcPixels, dstPixels, w, h, heroX, heroY - hRy * 0.65f, hf * 0.42f, hRx * 0.22f, 2.4f, unit * 0.010f, 7, opacity * 0.68f, glowAmt)
            refractDroplet(srcPixels, dstPixels, w, h, heroX, heroY, hRx, hRy, 77, opacity, glowAmt + 0.10f, 2.9f, blurArr, blurAmt * 0.2f, 0.03f, 0, 0f, 0.92f, 0.72f)
        } else if (eff != VfxEffect.BUTIRAN_AIR && eff != VfxEffect.TETESAN_AIR_MAKRO) {
            // 3. Long organic wet-glass water rivulets & stick-slip gravity teardrop heads
            val dropCount = when (eff) {
                VfxEffect.ALIRAN_AIR_DI_KACA, VfxEffect.JEJAK_ALIRAN_HUJAN -> (20 * intensity).roundToInt().coerceIn(7, 24)
                VfxEffect.EFEK_KACA_BASAH -> (6 * intensity).roundToInt().coerceIn(2, 6)
                else -> (14 * intensity).roundToInt().coerceIn(5, 18)
            }
            for (i in 0 until dropCount) {
                val d = opticalDrops[i % opticalDrops.size]
                val bx = d[0] * wf
                val u = stickSlipProgress(d[2], (0.22f + speedFactor) * d[1] * 10.0f, tSec, d[8], i)
                val cy = (u * 1.28f - 0.12f) * hf
                val ampPx = d[5] * unit * (if (eff == VfxEffect.ALIRAN_AIR_DI_KACA) 1.55f else 1.15f)
                val cx = meanderX(bx, (cy / hf).coerceIn(0f, 1f), d[4], ampPx, i)
                val rx = unit * 0.0155f * d[3] * sizeFactor
                val trailLen = hf * d[6] * (if (eff == VfxEffect.ALIRAN_AIR_DI_KACA || eff == VfxEffect.JEJAK_ALIRAN_HUJAN) 2.35f else 1.45f)

                if (isWet) {
                    val wipeW = (rx * 1.35f).coerceAtLeast(5f)
                    val wy0 = (cy - trailLen).toInt().coerceIn(0, h - 1); val wy1 = cy.toInt().coerceIn(0, h - 1)
                    for (py in wy0..wy1) {
                        val wx = meanderX(bx, py / hf, d[4], ampPx, i); val row = py * w
                        for (px in (wx - wipeW).toInt().coerceIn(0, w - 1)..(wx + wipeW).toInt().coerceIn(0, w - 1)) {
                            val dn = abs(px - wx) / wipeW; val ca = (1f - dn * dn).coerceIn(0f, 1f) * 0.88f
                            val k = row + px; val sp = srcPixels[k]; val dp = dstPixels[k]
                            dstPixels[k] = (0xFF shl 24) or
                                ((((dp ushr 16) and 0xFF) + (((sp ushr 16) and 0xFF) - ((dp ushr 16) and 0xFF)) * ca).roundToInt() shl 16) or
                                ((((dp ushr 8) and 0xFF) + (((sp ushr 8) and 0xFF) - ((dp ushr 8) and 0xFF)) * ca).roundToInt() shl 8) or
                                (((dp and 0xFF) + ((sp and 0xFF) - (dp and 0xFF)) * ca).roundToInt())
                        }
                    }
                } else {
                    refractTrail(
                        srcPixels, dstPixels, w, h, bx, cy, trailLen,
                        rx * (if (eff == VfxEffect.ALIRAN_AIR_DI_KACA) 0.78f else 0.62f),
                        d[4], ampPx, i, opacity * 0.86f, glowAmt, 0f, tint, tintStr,
                    )
                }
                refractDroplet(
                    srcPixels, dstPixels, w, h, cx, cy, rx, rx * 1.42f, i + 41,
                    opacity, glowAmt, 2.75f, if (isWet) null else blurArr,
                    if (isWet) 0f else blurAmt * 0.25f, d[7] * 0.22f, tint, tintStr, 0.56f, meniscus,
                )
            }
        }

        outBmp.setPixels(dstPixels, 0, w, 0, 0, w, h)
        workCanvas.drawBitmap(outBmp, 0f, 0f, null)
    }

    // =========================================================================
    // B. SALJU (10 PROCEDURAL SNOW & FROST EFFECTS)
    // =========================================================================
    private fun applySnowLayer(canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val opacity = layer.get(VfxParam.OPACITY)

        if (eff == VfxEffect.EMBUN_BEKU_KACA) {
            val spread = 0.25f + layer.get(VfxParam.SPREAD) * 0.50f
            val r = max(wf, hf) * (0.95f - spread * 0.35f)
            drawPaint.shader = RadialGradient(
                wf * 0.5f, hf * 0.5f, r,
                intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(0xFFC8ECFF.toInt(), 0.24f * opacity * intensity), Gfx.withAlpha(0xFFEAF8FF.toInt(), 0.62f * opacity * intensity)),
                floatArrayOf(0.45f, 0.78f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, wf, hf, drawPaint)
            drawPaint.shader = null
            return
        }

        val speed = 0.25f + layer.get(VfxParam.SPEED) * 2.2f
        val sizeCtrl = 0.45f + layer.get(VfxParam.SIZE) * 1.6f
        val density = layer.get(VfxParam.DENSITY)
        val wind = (layer.get(VfxParam.DIRECTION) - 0.5f) * 1.4f
        val blurAmt = layer.get(VfxParam.BLUR)
        val glow = layer.get(VfxParam.GLOW)
        val count = (150 * intensity * (0.4f + density * 0.6f)).roundToInt().coerceIn(22, 160)
        val swirl = if (eff == VfxEffect.SALJU_BERPUTAR) 2.2f else 0.75f
        val isCrystal = eff == VfxEffect.KRISTAL_ES || eff == VfxEffect.SALJU_BERKILAU
        val isBokeh = eff == VfxEffect.SALJU_BOKEH || eff == VfxEffect.BUTIRAN_SALJU_MAKRO

        for (i in 0 until count) {
            val s = particleSeeds[i % particleSeeds.size]
            val depth = 0.25f + s[2] * 0.75f
            val fallRate = (0.045f + speed * 0.085f) * s[4] * (0.4f + depth * 0.8f)
            val yNorm = ((s[1] + tSec * fallRate) % 1.18f) - 0.09f
            val drift = sin(tSec * s[6] * swirl + s[5] * 6.28f) * 0.045f * swirl
            val xNorm = ((s[0] + tSec * wind * 0.07f * depth + drift) % 1f + 1f) % 1f
            val px = xNorm * wf; val py = yNorm * hf
            val r = max(1.4f, unit * (if (isBokeh) 0.011f else 0.0052f) * s[3] * sizeCtrl * (0.4f + depth * 0.9f))
            val tw = if (eff == VfxEffect.SALJU_BERKILAU) (0.55f + 0.45f * sin(tSec * 5f + i)) else 1f
            val a = (opacity * (0.35f + depth * 0.60f) * tw).coerceIn(0.05f, 0.96f)

            if (isCrystal && depth > 0.55f) {
                val rot = tSec * s[7] + s[5] * 6.28f
                strokePaint.color = Gfx.withAlpha(eff.accentColor, a)
                strokePaint.strokeWidth = max(1f, r * 0.16f)
                for (arm in 0 until 3) {
                    val ang = rot + arm * (PI / 3.0).toFloat()
                    val dx = cos(ang) * r * 1.45f; val dy = sin(ang) * r * 1.45f
                    canvas.drawLine(px - dx, py - dy, px + dx, py + dy, strokePaint)
                }
            } else {
                val haloR = r * (1.25f + blurAmt * 1.4f + glow * 0.6f)
                drawPaint.shader = RadialGradient(
                    px, py, haloR,
                    intArrayOf(Gfx.withAlpha(eff.accentColor, a), Gfx.withAlpha(eff.accentColor, a * 0.35f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(px, py, haloR, drawPaint)
            }
        }
        drawPaint.shader = null
    }

    // =========================================================================
    // C. AIR DAN BAWAH AIR (10 PROCEDURAL AQUATIC & LIQUID EFFECTS)
    // =========================================================================
    private fun applyWaterLayer(workBmp: Bitmap, canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val speed = 0.25f + layer.get(VfxParam.SPEED) * 2.0f
        val scale = 0.5f + layer.get(VfxParam.SCALE) * 1.2f
        val opacity = layer.get(VfxParam.OPACITY)
        val glow = layer.get(VfxParam.GLOW)

        when (eff) {
            VfxEffect.UNDERWATER_EFFECT, VfxEffect.CAUSTIC_WATER -> {
                drawPaint.color = Gfx.withAlpha(0xFF043248.toInt(), 0.28f * opacity * intensity)
                canvas.drawRect(0f, 0f, wf, hf, drawPaint)
                // Shimmering caustic web ribbons
                val lines = (12 * intensity).roundToInt().coerceIn(4, 16)
                strokePaint.strokeWidth = max(2f, unit * 0.008f * scale)
                for (i in 0 until lines) {
                    val path = Path()
                    val yBase = (i + 0.5f) / lines * hf
                    for (step in 0..14) {
                        val x = step / 14f * wf
                        val y = yBase + sin(x * 0.012f * scale + tSec * speed * 2.1f + i * 1.3f) * unit * 0.045f +
                            cos(x * 0.025f - tSec * speed * 1.5f + i) * unit * 0.022f
                        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    strokePaint.color = Gfx.withAlpha(0xFF7AF2FF.toInt(), (0.18f + glow * 0.22f) * opacity)
                    canvas.drawPath(path, strokePaint)
                }
            }
            VfxEffect.UNDERWATER_LIGHT_RAYS -> {
                drawPaint.color = Gfx.withAlpha(0xFF042638.toInt(), 0.24f * opacity)
                canvas.drawRect(0f, 0f, wf, hf, drawPaint)
                val rays = 7
                for (i in 0 until rays) {
                    val topX = wf * (0.10f + i * 0.135f) + sin(tSec * speed * 0.8f + i) * wf * 0.03f
                    val spread = wf * (0.06f + scale * 0.05f)
                    val path = Path().apply {
                        moveTo(topX - spread * 0.35f, 0f)
                        lineTo(topX + spread * 0.35f, 0f)
                        lineTo(topX + spread * 1.6f, hf)
                        lineTo(topX - spread * 0.8f, hf)
                        close()
                    }
                    screenPaint.shader = LinearGradient(topX, 0f, topX, hf, Gfx.withAlpha(0xFF88F4FF.toInt(), (0.28f + glow * 0.20f) * opacity * intensity), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawPath(path, screenPaint)
                }
                screenPaint.shader = null
            }
            VfxEffect.FLOATING_BUBBLES, VfxEffect.UNDERWATER_PARTICLES -> {
                val count = (75 * intensity * layer.get(VfxParam.DENSITY)).roundToInt().coerceIn(16, 95)
                val isBubble = eff == VfxEffect.FLOATING_BUBBLES
                for (i in 0 until count) {
                    val s = particleSeeds[i % particleSeeds.size]
                    val yNorm = 1.08f - ((s[1] + tSec * (0.04f + speed * 0.07f) * s[4]) % 1.16f)
                    val xNorm = (s[0] + sin(tSec * s[6] + i) * 0.03f + 1f) % 1f
                    val px = xNorm * wf; val py = yNorm * hf
                    val r = max(2f, unit * (if (isBubble) 0.012f else 0.004f) * s[3] * (0.5f + layer.get(VfxParam.SIZE)))
                    if (isBubble) {
                        strokePaint.color = Gfx.withAlpha(0xFFD8FAFF.toInt(), 0.65f * opacity)
                        strokePaint.strokeWidth = max(1.2f, r * 0.14f)
                        canvas.drawCircle(px, py, r, strokePaint)
                        drawPaint.color = Gfx.withAlpha(Color.WHITE, 0.72f * opacity)
                        canvas.drawCircle(px - r * 0.32f, py - r * 0.32f, r * 0.22f, drawPaint)
                    } else {
                        drawPaint.color = Gfx.withAlpha(0xFFA0F0FF.toInt(), 0.55f * opacity)
                        canvas.drawCircle(px, py, r, drawPaint)
                    }
                }
            }
            VfxEffect.WATER_RIPPLE -> {
                val rings = 5
                for (i in 0 until rings) {
                    val u = ((tSec * speed * 0.22f + i * 0.20f) % 1f)
                    val cx = wf * (0.28f + (i % 3) * 0.22f); val cy = hf * (0.35f + (i % 2) * 0.28f)
                    val rad = u * unit * 0.65f * scale
                    val fade = (1f - u) * (1f - u) * opacity * intensity
                    strokePaint.strokeWidth = max(1.5f, unit * 0.005f * (1f - u * 0.5f))
                    strokePaint.color = Gfx.withAlpha(0xFFC2F0FF.toInt(), fade * 0.65f)
                    canvas.drawCircle(cx, cy, rad, strokePaint)
                }
            }
            else -> {
                // Ocean Waves, Water Surface Reflections, Water Distortion, Liquid Glass (sine wave mesh warp)
                val cols = 16; val rows = 10
                val verts = FloatArray((cols + 1) * (rows + 1) * 2)
                val amp = unit * 0.014f * intensity * scale
                var idx = 0
                for (r in 0..rows) {
                    val ny = r.toFloat() / rows; val by = ny * hf
                    for (c in 0..cols) {
                        val nx = c.toFloat() / cols; val bx = nx * wf
                        val edge = sin(nx * PI).toFloat() * sin(ny * PI).toFloat()
                        val dx = sin(ny * 10f * scale + tSec * speed * 2.4f) * amp * edge
                        val dy = cos(nx * 9f * scale + tSec * speed * 2.0f) * amp * edge
                        verts[idx++] = (bx + dx).coerceIn(0f, wf)
                        verts[idx++] = (by + dy).coerceIn(0f, hf)
                    }
                }
                val out = ensureOutBuffer(w, h)
                Canvas(out).drawBitmapMesh(workBmp, cols, rows, verts, 0, null, 0, drawPaint)
                workBmp.eraseColor(Color.TRANSPARENT)
                canvas.drawBitmap(out, 0f, 0f, null)
                if (eff == VfxEffect.WATER_SURFACE_REFLECTIONS || eff == VfxEffect.OCEAN_WAVES) {
                    drawPaint.shader = LinearGradient(0f, hf * 0.55f, 0f, hf, Color.TRANSPARENT, Gfx.withAlpha(0xFF42B4E8.toInt(), 0.26f * opacity), Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, hf * 0.55f, wf, hf, drawPaint)
                    drawPaint.shader = null
                }
            }
        }
    }

    // =========================================================================
    // D. CAHAYA DAN SINEMATIK (12 CINEMATIC LIGHT, FLARE, AURORA & GLOW EFFECTS)
    // =========================================================================
    private fun applyLightLayer(canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val opacity = layer.get(VfxParam.OPACITY)
        val glow = layer.get(VfxParam.GLOW)
        val spread = 0.45f + layer.get(VfxParam.SPREAD) * 0.90f
        val rot = (layer.get(VfxParam.ROTATION) - 0.5f) * 90f
        val alpha = (opacity * intensity * (0.55f + glow * 0.45f)).coerceIn(0f, 0.95f)

        when (eff) {
            VfxEffect.LENS_FLARE -> {
                val fx = wf * (0.28f + 0.14f * sin(tSec * 0.6f))
                val fy = hf * 0.28f
                val rad = unit * 0.45f * spread
                screenPaint.shader = RadialGradient(fx, fy, rad, intArrayOf(Gfx.withAlpha(Color.WHITE, alpha * 0.85f), Gfx.withAlpha(0xFF66B8FF.toInt(), alpha * 0.35f), Color.TRANSPARENT), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(fx, fy, rad, screenPaint)
                // Horizontal anamorphic streak
                screenPaint.shader = LinearGradient(0f, fy, wf, fy, intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(0xFF88D4FF.toInt(), alpha * 0.72f), Color.TRANSPARENT), floatArrayOf(0.05f, 0.35f, 0.95f), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, fy - unit * 0.012f, wf, fy + unit * 0.012f, screenPaint)
                screenPaint.shader = null
            }
            VfxEffect.LIGHT_LEAKS -> {
                val pulse = 0.75f + 0.25f * sin(tSec * 1.4f)
                screenPaint.shader = RadialGradient(0f, hf * 0.25f, wf * 0.85f * spread, intArrayOf(Gfx.withAlpha(0xFFFF5E20.toInt(), alpha * 0.65f * pulse), Gfx.withAlpha(0xFFFFA838.toInt(), alpha * 0.24f), Color.TRANSPARENT), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, screenPaint)
                screenPaint.shader = null
            }
            VfxEffect.GOD_RAYS, VfxEffect.VOLUMETRIC_LIGHTING -> {
                val rays = 6
                val tint = if (eff == VfxEffect.GOD_RAYS) 0xFFFFE6A0.toInt() else 0xFFD2E4FF.toInt()
                canvas.save()
                canvas.rotate(rot * 0.25f, wf * 0.5f, 0f)
                for (i in 0 until rays) {
                    val x0 = wf * (0.12f + i * 0.16f) + sin(tSec * 0.5f + i) * wf * 0.02f
                    val bw = wf * 0.09f * spread
                    val path = Path().apply {
                        moveTo(x0 - bw * 0.2f, -hf * 0.05f); lineTo(x0 + bw * 0.2f, -hf * 0.05f)
                        lineTo(x0 + bw * 1.8f, hf * 1.05f); lineTo(x0 - bw * 0.9f, hf * 1.05f); close()
                    }
                    screenPaint.shader = LinearGradient(x0, 0f, x0, hf, Gfx.withAlpha(tint, alpha * 0.34f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawPath(path, screenPaint)
                }
                canvas.restore()
                screenPaint.shader = null
            }
            VfxEffect.AURORA_LIGHTS -> {
                val cols = intArrayOf(0xFF28FFA8.toInt(), 0xFF38D4FF.toInt(), 0xFFA454FF.toInt())
                for (band in 0..2) {
                    val path = Path()
                    val baseY = hf * (0.20f + band * 0.11f)
                    path.moveTo(0f, baseY)
                    for (s in 0..12) {
                        val x = s / 12f * wf
                        val y = baseY + sin(x * 0.008f + tSec * (0.6f + band * 0.2f) + band * 2f) * hf * 0.07f
                        path.lineTo(x, y)
                    }
                    path.lineTo(wf, baseY + hf * 0.26f); path.lineTo(0f, baseY + hf * 0.26f); path.close()
                    screenPaint.shader = LinearGradient(0f, baseY - hf * 0.06f, 0f, baseY + hf * 0.26f, intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(cols[band], alpha * 0.42f), Color.TRANSPARENT), floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP)
                    canvas.drawPath(path, screenPaint)
                }
                screenPaint.shader = null
            }
            VfxEffect.PRISM_LIGHT, VfxEffect.RAINBOW_REFLECTIONS -> {
                val rainbow = intArrayOf(0x00FF3B30, Gfx.withAlpha(0xFFFF3B30.toInt(), alpha * 0.40f), Gfx.withAlpha(0xFFFFCC00.toInt(), alpha * 0.38f), Gfx.withAlpha(0xFF34C759.toInt(), alpha * 0.36f), Gfx.withAlpha(0xFF38C8FF.toInt(), alpha * 0.40f), Gfx.withAlpha(0xFFAF52DE.toInt(), alpha * 0.38f), 0x00AF52DE)
                screenPaint.shader = LinearGradient(0f, hf * 0.15f, wf, hf * 0.85f, rainbow, null, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, screenPaint)
                screenPaint.shader = null
            }
            VfxEffect.NEON_GLOW -> {
                strokePaint.strokeWidth = max(6f, unit * 0.035f * spread)
                strokePaint.shader = LinearGradient(0f, 0f, wf, hf, Gfx.withAlpha(0xFF00F0FF.toInt(), alpha * 0.72f), Gfx.withAlpha(0xFFFF2AD4.toInt(), alpha * 0.72f), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, strokePaint)
                strokePaint.shader = null
            }
            VfxEffect.LIGHT_PARTICLES -> {
                applyParticleLayer(canvas, w, h, tSec, layer)
            }
            else -> {
                // Cinematic Light, Soft Glow, Dreamy Light
                val tint = eff.accentColor
                val cx = wf * (0.5f + 0.12f * sin(tSec * 0.4f)); val cy = hf * 0.36f
                val rad = max(wf, hf) * 0.72f * spread
                screenPaint.shader = RadialGradient(cx, cy, rad, intArrayOf(Gfx.withAlpha(tint, alpha * 0.48f), Gfx.withAlpha(tint, alpha * 0.16f), Color.TRANSPARENT), floatArrayOf(0f, 0.50f, 1f), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, screenPaint)
                screenPaint.shader = null
            }
        }
    }

    // =========================================================================
    // E. PARTIKEL DAN ATMOSFER (12 DUST, FIREFLIES, EMBERS, SMOKE, FOG & STARS)
    // =========================================================================
    private fun applyParticleLayer(canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val speed = 0.20f + layer.get(VfxParam.SPEED) * 1.8f
        val opacity = layer.get(VfxParam.OPACITY)
        val density = layer.get(VfxParam.DENSITY)
        val glow = layer.get(VfxParam.GLOW)

        if (eff == VfxEffect.SMOKE || eff == VfxEffect.FOG || eff == VfxEffect.MIST) {
            val puffs = (10 * intensity * (0.5f + density * 0.5f)).roundToInt().coerceIn(4, 12)
            for (i in 0 until puffs) {
                val px = ((i / puffs.toFloat() + tSec * speed * 0.03f * (if (i % 2 == 0) 1f else -0.7f)) % 1.3f - 0.15f) * wf
                val py = hf * (if (eff == VfxEffect.FOG) 0.68f + (i % 3) * 0.10f else 0.25f + (i % 4) * 0.18f)
                val rad = unit * (0.36f + (i % 3) * 0.14f)
                val a = (opacity * intensity * (if (eff == VfxEffect.MIST) 0.22f else 0.30f)).coerceIn(0.04f, 0.52f)
                drawPaint.shader = RadialGradient(px, py, rad, intArrayOf(Gfx.withAlpha(eff.accentColor, a), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(px, py, rad, drawPaint)
            }
            drawPaint.shader = null
            return
        }

        val sizeCtrl = 0.45f + layer.get(VfxParam.SIZE) * 1.4f
        val count = (110 * intensity * (0.35f + density * 0.65f)).roundToInt().coerceIn(18, 130)
        val rises = eff == VfxEffect.GLOWING_EMBERS || eff == VfxEffect.MAGICAL_PARTICLES
        val isStar = eff == VfxEffect.FLOATING_SPARKLES || eff == VfxEffect.STAR_PARTICLES

        for (i in 0 until count) {
            val s = particleSeeds[i % particleSeeds.size]
            val dirY = if (rises) -1f else 0.35f
            val yNorm = ((s[1] + tSec * speed * 0.055f * s[4] * dirY) % 1f + 1f) % 1f
            val xNorm = ((s[0] + sin(tSec * s[6] * 0.7f + s[5] * 6.28f) * 0.045f) % 1f + 1f) % 1f
            val px = xNorm * wf; val py = yNorm * hf
            val pulse = if (eff == VfxEffect.FIREFLIES || isStar) (0.30f + 0.70f * (0.5f + 0.5f * sin(tSec * (2.5f + s[6]) + i))) else 1f
            val r = max(1.4f, unit * 0.0050f * s[3] * sizeCtrl * (0.5f + s[2] * 0.8f))
            val a = (opacity * (0.35f + s[2] * 0.60f) * pulse).coerceIn(0.04f, 0.96f)
            val haloR = r * (1.8f + glow * 1.8f)
            screenPaint.shader = RadialGradient(px, py, haloR, intArrayOf(Gfx.withAlpha(eff.accentColor, a), Gfx.withAlpha(eff.accentColor, a * 0.25f), Color.TRANSPARENT), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(px, py, haloR, screenPaint)
            if (isStar && pulse > 0.7f) {
                strokePaint.color = Gfx.withAlpha(Color.WHITE, a * 0.9f)
                strokePaint.strokeWidth = max(1f, r * 0.28f)
                canvas.drawLine(px - r * 2.2f, py, px + r * 2.2f, py, strokePaint)
                canvas.drawLine(px, py - r * 2.2f, px, py + r * 2.2f, strokePaint)
            }
        }
        screenPaint.shader = null
    }

    // =========================================================================
    // F. ALAM DAN CUACA (10 LIGHTNING, CLOUDS, PETALS, LEAVES, SUNSET & SHOOTING STARS)
    // =========================================================================
    private fun applyNatureLayer(canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val speed = 0.30f + layer.get(VfxParam.SPEED) * 1.8f
        val opacity = layer.get(VfxParam.OPACITY)

        when (eff) {
            VfxEffect.PETIR -> {
                val cycle = (tSec * speed * 0.42f) % 1f
                val flash = when {
                    cycle < 0.06f -> 1f - cycle / 0.06f
                    cycle in 0.10f..0.15f -> 0.7f * (1f - (cycle - 0.10f) / 0.05f)
                    else -> 0f
                }
                if (flash > 0.02f) {
                    screenPaint.color = Gfx.withAlpha(0xFFD8ECFF.toInt(), flash * 0.42f * opacity * intensity)
                    canvas.drawRect(0f, 0f, wf, hf, screenPaint)
                    val boltX = wf * (0.25f + hash(floor(tSec * speed * 0.42).toDouble() * 17.3) * 0.50f)
                    val path = Path().apply {
                        moveTo(boltX, 0f)
                        var cx = boltX; var cy = 0f
                        for (seg in 1..9) {
                            cx += (hash(seg * 13.7 + floor(tSec * 2.0).toDouble()) - 0.5f) * wf * 0.10f
                            cy = seg / 9f * hf * 0.78f
                            lineTo(cx, cy)
                        }
                    }
                    strokePaint.strokeWidth = max(4f, unit * 0.012f)
                    strokePaint.color = Gfx.withAlpha(0xFF78C8FF.toInt(), flash * 0.55f * opacity)
                    canvas.drawPath(path, strokePaint)
                    strokePaint.strokeWidth = max(1.8f, unit * 0.0042f)
                    strokePaint.color = Gfx.withAlpha(Color.WHITE, flash * 0.95f * opacity)
                    canvas.drawPath(path, strokePaint)
                }
            }
            VfxEffect.AWAN_BERGERAK, VfxEffect.KABUT_HUTAN -> {
                applyParticleLayer(canvas, w, h, tSec, layer.copy(effect = if (eff == VfxEffect.KABUT_HUTAN) VfxEffect.FOG else VfxEffect.MIST))
            }
            VfxEffect.MATAHARI_TERBENAM, VfxEffect.CAHAYA_BULAN -> {
                val cTop = if (eff == VfxEffect.MATAHARI_TERBENAM) 0xFFFF6E24.toInt() else 0xFF78B4FF.toInt()
                val cBot = if (eff == VfxEffect.MATAHARI_TERBENAM) 0xFFFFC468.toInt() else 0xFFC8E4FF.toInt()
                screenPaint.shader = LinearGradient(0f, 0f, 0f, hf, Gfx.withAlpha(cTop, 0.36f * opacity * intensity), Gfx.withAlpha(cBot, 0.22f * opacity * intensity), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, screenPaint)
                screenPaint.shader = null
            }
            VfxEffect.BINTANG_BERJATUHAN -> {
                val streaks = (5 * intensity).roundToInt().coerceIn(2, 7)
                for (i in 0 until streaks) {
                    val u = ((tSec * speed * 0.35f + i * 0.23f) % 1f)
                    if (u > 0.45f) continue
                    val prog = u / 0.45f
                    val sx = wf * (0.15f + i * 0.16f) + prog * wf * 0.42f
                    val sy = hf * (0.08f + (i % 3) * 0.14f) + prog * hf * 0.32f
                    val tail = unit * (0.12f + layer.get(VfxParam.SIZE) * 0.12f)
                    strokePaint.strokeWidth = max(1.6f, unit * 0.0035f)
                    strokePaint.shader = LinearGradient(sx - tail, sy - tail * 0.65f, sx, sy, Color.TRANSPARENT, Gfx.withAlpha(Color.WHITE, (1f - prog) * opacity), Shader.TileMode.CLAMP)
                    canvas.drawLine(sx - tail, sy - tail * 0.65f, sx, sy, strokePaint)
                }
                strokePaint.shader = null
            }
            else -> {
                // Falling Petals, Sakura, Autumn Leaves, Wind Leaves
                val count = (42 * intensity * (0.4f + layer.get(VfxParam.DENSITY) * 0.6f)).roundToInt().coerceIn(10, 56)
                val wind = (layer.get(VfxParam.DIRECTION) - 0.5f) * 1.6f
                val sizeCtrl = 0.55f + layer.get(VfxParam.SIZE) * 1.15f
                val palette = when (eff) {
                    VfxEffect.BUNGA_SAKURA -> intArrayOf(0xFFFFC0DC.toInt(), 0xFFFFA0CC.toInt(), 0xFFFFE0EE.toInt())
                    VfxEffect.KELOPAK_BUNGA -> intArrayOf(0xFFFF689E.toInt(), 0xFFFF90B8.toInt(), 0xFFE83878.toInt())
                    VfxEffect.DAUN_MUSIM_GUGUR -> intArrayOf(0xFFE86820.toInt(), 0xFFFF9830.toInt(), 0xFFC43A18.toInt())
                    else -> intArrayOf(0xFF56B864.toInt(), 0xFF78D684.toInt(), 0xFF3E944C.toInt())
                }
                for (i in 0 until count) {
                    val s = particleSeeds[i % particleSeeds.size]
                    val yNorm = ((s[1] + tSec * (0.055f + speed * 0.08f) * s[4]) % 1.2f) - 0.1f
                    val xNorm = ((s[0] + tSec * wind * 0.08f + sin(tSec * s[6] + i) * 0.06f) % 1f + 1f) % 1f
                    val px = xNorm * wf; val py = yNorm * hf
                    val rx = unit * 0.012f * s[3] * sizeCtrl; val ry = rx * 0.56f
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate((tSec * (45f + s[7] * 40f) + i * 37f) % 360f)
                    drawPaint.color = Gfx.withAlpha(palette[i % palette.size], opacity * (0.65f + s[2] * 0.30f))
                    canvas.drawOval(RectF(-rx, -ry, rx, ry), drawPaint)
                    canvas.restore()
                }
            }
        }
    }

    // =========================================================================
    // G. EFEK VISUAL KREATIF (12 GRAIN, VHS, GLITCH, RGB SPLIT, BOKEH, RETRO, KALEIDOSCOPE)
    // =========================================================================
    private fun applyCreativeLayer(workBmp: Bitmap, canvas: Canvas, w: Int, h: Int, tSec: Float, layer: ActiveVfxLayer) {
        val eff = layer.effect
        val wf = w.toFloat(); val hf = h.toFloat(); val unit = min(wf, hf)
        val intensity = layer.get(VfxParam.INTENSITY)
        val opacity = layer.get(VfxParam.OPACITY)
        val dist = layer.get(VfxParam.DISTANCE)

        when (eff) {
            VfxEffect.FILM_GRAIN, VfxEffect.RETRO_FILM, VfxEffect.VINTAGE_CAMERA -> {
                if (eff == VfxEffect.RETRO_FILM || eff == VfxEffect.VINTAGE_CAMERA) {
                    val tint = if (eff == VfxEffect.RETRO_FILM) 0xFFFFB864.toInt() else 0xFFD8B480.toInt()
                    drawPaint.color = Gfx.withAlpha(tint, 0.16f * opacity * intensity)
                    canvas.drawRect(0f, 0f, wf, hf, drawPaint)
                    // Vintage soft vignette
                    drawPaint.shader = RadialGradient(wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.72f, intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(Color.BLACK, 0.48f * opacity * intensity)), floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, 0f, wf, hf, drawPaint)
                    drawPaint.shader = null
                }
                // Fast procedural film grain dots
                val grains = (280 * intensity * opacity).roundToInt().coerceIn(40, 320)
                val frameSeed = (tSec * 24f).toInt()
                for (i in 0 until grains) {
                    val gx = hash(i * 17.31 + frameSeed * 3.17) * wf
                    val gy = hash(i * 41.73 + frameSeed * 7.91) * hf
                    drawPaint.color = Gfx.withAlpha(if (i % 2 == 0) Color.WHITE else Color.BLACK, 0.24f * opacity * intensity)
                    canvas.drawPoint(gx, gy, drawPaint)
                }
            }
            VfxEffect.VHS -> {
                // Scanlines + occasional tracking bar
                drawPaint.color = Gfx.withAlpha(Color.BLACK, 0.18f * opacity * intensity)
                val step = max(4f, hf / 140f)
                var y = 0f
                while (y < hf) {
                    canvas.drawRect(0f, y, wf, y + step * 0.42f, drawPaint)
                    y += step
                }
                val barY = ((tSec * 0.22f) % 1f) * hf
                drawPaint.color = Gfx.withAlpha(Color.WHITE, 0.16f * opacity * intensity)
                canvas.drawRect(0f, barY, wf, barY + hf * 0.018f, drawPaint)
            }
            VfxEffect.GLITCH, VfxEffect.CHROMATIC_ABERRATION, VfxEffect.RGB_SPLIT -> {
                val outBmp = ensureOutBuffer(w, h)
                workBmp.getPixels(srcPixels, 0, w, 0, 0, w, h)
                val shiftPx = ((3f + dist * 16f) * intensity * (if (eff == VfxEffect.GLITCH) (0.5f + 0.5f * sin(tSec * 18f)) else 1f)).roundToInt().coerceIn(1, 24)
                val glitchBand = ((tSec * 6f).toInt() * 97) % max(1, h)
                for (py in 0 until h) {
                    val row = py * w
                    val extra = if (eff == VfxEffect.GLITCH && abs(py - glitchBand) < h / 14) shiftPx * 2 else 0
                    val s = shiftPx + extra
                    for (px in 0 until w) {
                        val rPix = srcPixels[row + (px - s).coerceIn(0, w - 1)]
                        val gPix = srcPixels[row + px]
                        val bPix = srcPixels[row + (px + s).coerceIn(0, w - 1)]
                        dstPixels[row + px] = (0xFF shl 24) or (rPix and 0x00FF0000) or (gPix and 0x0000FF00) or (bPix and 0x000000FF)
                    }
                }
                outBmp.setPixels(dstPixels, 0, w, 0, 0, w, h)
                drawPaint.alpha = (opacity * 255f).roundToInt().coerceIn(0, 255)
                canvas.drawBitmap(outBmp, 0f, 0f, drawPaint)
                drawPaint.alpha = 255
            }
            VfxEffect.BOKEH -> {
                val orbs = (22 * intensity * (0.4f + layer.get(VfxParam.DENSITY) * 0.6f)).roundToInt().coerceIn(6, 28)
                val cols = intArrayOf(0xFFFFD088.toInt(), 0xFFFF88B8.toInt(), 0xFF88D8FF.toInt(), 0xFFFFF4D8.toInt())
                val sz = 0.5f + layer.get(VfxParam.SIZE) * 1.1f
                for (i in 0 until orbs) {
                    val s = particleSeeds[i]
                    val px = ((s[0] + sin(tSec * 0.3f + i) * 0.04f) % 1f + 1f) % 1f * wf
                    val py = ((s[1] + cos(tSec * 0.25f + i) * 0.04f) % 1f + 1f) % 1f * hf
                    val rad = unit * (0.04f + s[3] * 0.045f) * sz
                    val c = cols[i % cols.size]
                    screenPaint.shader = RadialGradient(px, py, rad, intArrayOf(Gfx.withAlpha(c, 0.22f * opacity), Gfx.withAlpha(c, 0.34f * opacity), Color.TRANSPARENT), floatArrayOf(0f, 0.78f, 1f), Shader.TileMode.CLAMP)
                    canvas.drawCircle(px, py, rad, screenPaint)
                }
                screenPaint.shader = null
            }
            VfxEffect.MOTION_BLUR -> {
                val out = ensureOutBuffer(w, h)
                val oc = Canvas(out)
                val dx = (layer.get(VfxParam.DIRECTION) - 0.5f) * unit * 0.04f * intensity
                val dy = unit * 0.015f * intensity
                oc.drawBitmap(workBmp, 0f, 0f, null)
                drawPaint.alpha = (opacity * 75f).roundToInt().coerceIn(10, 110)
                oc.drawBitmap(workBmp, dx, dy, drawPaint)
                oc.drawBitmap(workBmp, -dx, -dy, drawPaint)
                drawPaint.alpha = 255
                canvas.drawBitmap(out, 0f, 0f, null)
            }
            VfxEffect.DEPTH_OF_FIELD -> {
                val blurArr = prepareBlur(workBmp, w, h, (0.30f + layer.get(VfxParam.BLUR) * 0.70f))
                if (blurArr != null && blurW > 0 && blurH > 0) {
                    val out = ensureOutBuffer(w, h)
                    workBmp.getPixels(srcPixels, 0, w, 0, 0, w, h)
                    val spread = 0.25f + layer.get(VfxParam.SPREAD) * 0.45f
                    for (py in 0 until h) {
                        val ny = (py / hf - 0.5f) * 2f; val bRow = (py * blurH / h).coerceIn(0, blurH - 1) * blurW; val row = py * w
                        for (px in 0 until w) {
                            val nx = (px / wf - 0.5f) * 2f
                            val d = hypot(nx, ny)
                            val mix = ((d - spread) / 0.7f).coerceIn(0f, 1f) * opacity * intensity
                            val k = row + px
                            if (mix <= 0.01f) { dstPixels[k] = srcPixels[k]; continue }
                            val sp = srcPixels[k]; val bp = blurArr[bRow + (px * blurW / w).coerceIn(0, blurW - 1)]
                            dstPixels[k] = (0xFF shl 24) or
                                ((((sp ushr 16) and 0xFF) + (((bp ushr 16) and 0xFF) - ((sp ushr 16) and 0xFF)) * mix).roundToInt() shl 16) or
                                ((((sp ushr 8) and 0xFF) + (((bp ushr 8) and 0xFF) - ((sp ushr 8) and 0xFF)) * mix).roundToInt() shl 8) or
                                (((sp and 0xFF) + ((bp and 0xFF) - (sp and 0xFF)) * mix).roundToInt())
                        }
                    }
                    out.setPixels(dstPixels, 0, w, 0, 0, w, h)
                    canvas.drawBitmap(out, 0f, 0f, null)
                }
            }
            VfxEffect.KALEIDOSCOPE -> {
                val out = ensureOutBuffer(w, h)
                val oc = Canvas(out)
                val cx = wf * 0.5f; val cy = hf * 0.5f
                oc.drawBitmap(workBmp, 0f, 0f, null)
                drawPaint.alpha = (opacity * intensity * 125f).roundToInt().coerceIn(20, 160)
                oc.save()
                oc.rotate((tSec * 12f + layer.get(VfxParam.ROTATION) * 180f) % 360f, cx, cy)
                oc.scale(-1f, 1f, cx, cy)
                oc.drawBitmap(workBmp, 0f, 0f, drawPaint)
                oc.restore()
                drawPaint.alpha = 255
                canvas.drawBitmap(out, 0f, 0f, null)
            }
            VfxEffect.GLASS_DISTORTION -> {
                applyWaterLayer(workBmp, canvas, w, h, tSec, layer.copy(effect = VfxEffect.LIQUID_GLASS))
            }
            else -> {}
        }
    }
}
