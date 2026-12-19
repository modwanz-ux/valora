package com.valora.music.feature.you

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

internal fun DrawScope.drawValoraRing(
    ringId: String,
    center: Offset,
    radius: Float,
    strokePx: Float,
    phase: Float,
) {
    when (ringId) {
        // Tier 1: Bawaan
        "matte_obsidian" -> drawMatteObsidian(center, radius, strokePx, phase)
        "brushed_silver" -> drawBrushedSilver(center, radius, strokePx, phase)
        "frosted_glass" -> drawFrostedGlass(center, radius, strokePx, phase)

        // Tier 2: Biasa
        "champagne_gold" -> drawChampagneGold(center, radius, strokePx, phase)
        "oceanic_pulse" -> drawOceanicPulse(center, radius, strokePx, phase)
        "velvet_crimson" -> drawVelvetCrimson(center, radius, strokePx, phase)
        "emerald_dew" -> drawEmeraldDew(center, radius, strokePx, phase)

        // Tier 3: Langka
        "cyber_neon_circuit" -> drawCyberNeonCircuit(center, radius, strokePx, phase)
        "sakura_drift" -> drawSakuraDrift(center, radius, strokePx, phase)
        "molten_magma" -> drawMoltenMagma(center, radius, strokePx, phase)
        "arctic_frost" -> drawArcticFrost(center, radius, strokePx, phase)
        "amethyst_prism" -> drawAmethystPrism(center, radius, strokePx, phase)

        // Tier 4: Epik
        "solar_eclipse" -> drawSolarEclipse(center, radius, strokePx, phase)
        "void_lightning" -> drawVoidLightning(center, radius, strokePx, phase)
        "golden_laurel_crown" -> drawGoldenLaurelCrown(center, radius, strokePx, phase)
        "bioluminescent_reef" -> drawBioluminescentReef(center, radius, strokePx, phase)
        "liquid_mercury" -> drawLiquidMercury(center, radius, strokePx, phase)

        // Tier 5: Mistik
        "nebula_singularity" -> drawNebulaSingularity(center, radius, strokePx, phase)
        "phoenix_ascension" -> drawPhoenixAscension(center, radius, strokePx, phase)
        "chronos_astrolabe" -> drawChronosAstrolabe(center, radius, strokePx, phase)
        "ethereal_spirit_flame" -> drawEtherealSpiritFlame(center, radius, strokePx, phase)

        // Tier 6: Legenda
        "celestial_sovereign" -> drawCelestialSovereign(center, radius, strokePx, phase)
        "sovereign_dragon_coil" -> drawSovereignDragonCoil(center, radius, strokePx, phase)
        "dimensional_rift" -> drawDimensionalRift(center, radius, strokePx, phase)
        "apex_infinity" -> drawApexInfinity(center, radius, strokePx, phase)

        else -> drawMatteObsidian(center, radius, strokePx, phase)
    }
}

private fun polar(center: Offset, radius: Float, angleRad: Float): Offset =
    Offset(center.x + cos(angleRad) * radius, center.y + sin(angleRad) * radius)

private fun DrawScope.drawStarSparkle(pos: Offset, size: Float, color: Color, alpha: Float) {
    if (alpha <= 0.02f || size <= 0.5f) return
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    drawLine(c, Offset(pos.x - size, pos.y), Offset(pos.x + size, pos.y), strokeWidth = (size * 0.22f).coerceAtLeast(1f), cap = StrokeCap.Round)
    drawLine(c, Offset(pos.x, pos.y - size), Offset(pos.x, pos.y + size), strokeWidth = (size * 0.22f).coerceAtLeast(1f), cap = StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f)), radius = size * 0.24f, center = pos)
}

// =========================================================================
// TINGKATAN 1: BAWAAN
// =========================================================================

/** 1. Matte Obsidian: matte pitch-black ring with dark gray bevel + subtle clockwise white sheen every 8s. */
private fun DrawScope.drawMatteObsidian(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color(0xFF1A1B1F), radius = radius, center = center, style = Stroke(strokePx))
    drawCircle(Color(0xFF3A3D45), radius = radius + strokePx * 0.44f, center = center, style = Stroke(strokePx * 0.22f))
    drawCircle(Color(0xFF2B2D34), radius = radius - strokePx * 0.42f, center = center, style = Stroke(strokePx * 0.18f))

    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.06f to Color.White.copy(alpha = 0.26f),
                0.11f to Color.Transparent,
                1.00f to Color.Transparent,
                center = center,
            ),
            radius = radius,
            center = center,
            style = Stroke(strokePx * 0.72f),
        )
    }
}

/** 2. Brushed Silver: fine metallic silver texture + soft breathing outer glow. */
private fun DrawScope.drawBrushedSilver(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val breath = 0.5f + 0.5f * sin(phase * TWO_PI)
    drawCircle(
        color = Color(0xFFD1D5DB).copy(alpha = 0.08f + 0.14f * breath),
        radius = radius + strokePx * 0.65f,
        center = center,
        style = Stroke(strokePx * 1.4f),
    )
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF71717A), Color(0xFFE4E4E7), Color(0xFF9CA3AF), Color(0xFFF4F4F5), Color(0xFF71717A)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.28f),
        radius = radius + strokePx * 0.35f,
        center = center,
        style = Stroke(strokePx * 0.18f),
    )
}

/** 3. Frosted Glass: glassmorphism translucent ring with frosted white edge + periodic diagonal light reflection. */
private fun DrawScope.drawFrostedGlass(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color.White.copy(alpha = 0.14f), radius = radius, center = center, style = Stroke(strokePx * 1.15f))
    drawCircle(Color.White.copy(alpha = 0.42f), radius = radius + strokePx * 0.45f, center = center, style = Stroke(strokePx * 0.22f))
    drawCircle(Color.White.copy(alpha = 0.22f), radius = radius - strokePx * 0.45f, center = center, style = Stroke(strokePx * 0.18f))

    val diagShift = -radius * 1.6f + phase * radius * 3.2f
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
            start = Offset(center.x + diagShift - strokePx * 3f, center.y + diagShift - strokePx * 3f),
            end = Offset(center.x + diagShift + strokePx * 3f, center.y + diagShift + strokePx * 3f),
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.9f),
    )
}

// =========================================================================
// TINGKATAN 2: BIASA
// =========================================================================

/** 4. Champagne Gold: pale gold ring with two parallel thin lines + micro gold dust pulsing top & bottom. */
private fun DrawScope.drawChampagneGold(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val goldBrush = Brush.sweepGradient(
        listOf(Color(0xFFC5A358), Color(0xFFF3E2B3), Color(0xFFD6B976), Color(0xFFFFF3CF), Color(0xFFC5A358)),
        center = center,
    )
    drawCircle(goldBrush, radius = radius + strokePx * 0.28f, center = center, style = Stroke(strokePx * 0.42f))
    drawCircle(goldBrush, radius = radius - strokePx * 0.28f, center = center, style = Stroke(strokePx * 0.34f))

    // Micro gold dust particles top & bottom
    for (i in 0 until 6) {
        val isTop = i < 3
        val baseAngle = if (isTop) (-PI / 2.0) + (i - 1) * 0.26 else (PI / 2.0) + (i - 4) * 0.26
        val p = (phase + i * 0.17f) % 1f
        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val drift = strokePx * (0.7f + p * 1.5f)
        val pos = polar(center, radius + drift, baseAngle.toFloat())
        drawCircle(Color(0xFFFDE68A).copy(alpha = alpha * 0.85f), radius = strokePx * (0.22f + 0.12f * alpha), center = pos)
    }
}

/** 5. Oceanic Pulse: deep sea blue to bright turquoise rotating gradient + soft outer water ripple. */
private fun DrawScope.drawOceanicPulse(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val rippleR = radius + strokePx * (0.4f + phase * 2.2f)
    val rippleAlpha = ((1f - phase) * 0.42f).coerceIn(0f, 1f)
    drawCircle(Color(0xFF22D3EE).copy(alpha = rippleAlpha), radius = rippleR, center = center, style = Stroke(strokePx * 0.35f))

    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color(0xFF0C4A6E), Color(0xFF0284C7), Color(0xFF22D3EE), Color(0xFF06B6D4), Color(0xFF0C4A6E)),
                center = center,
            ),
            radius = radius,
            center = center,
            style = Stroke(strokePx * 1.05f),
        )
    }
}

/** 6. Velvet Crimson: luxurious maroon ring with thin inner gold line + slow warm red pulse. */
private fun DrawScope.drawVelvetCrimson(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val pulse = 0.5f + 0.5f * sin(phase * TWO_PI)
    drawCircle(
        color = Color(0xFFE11D48).copy(alpha = 0.14f + 0.26f * pulse),
        radius = radius + strokePx * 0.55f,
        center = center,
        style = Stroke(strokePx * (1.2f + 0.7f * pulse)),
    )
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF5F0A1B), Color(0xFF9F1239), Color(0xFFBE123C), Color(0xFF881337), Color(0xFF5F0A1B)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx),
    )
    drawCircle(Color(0xFFF5D07E).copy(alpha = 0.8f), radius = radius - strokePx * 0.42f, center = center, style = Stroke(strokePx * 0.22f))
}

/** 7. Emerald Dew: clear emerald gem ring + bright green dewdrop gliding smoothly around. */
private fun DrawScope.drawEmeraldDew(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF065F46), Color(0xFF10B981), Color(0xFF34D399), Color(0xFF047857), Color(0xFF065F46)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx),
    )
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.07f to Color(0xFF6EE7B7).copy(alpha = 0.7f),
                0.12f to Color(0xFFD1FAE5),
                0.15f to Color.Transparent,
                1.00f to Color.Transparent,
                center = center,
            ),
            radius = radius,
            center = center,
            style = Stroke(strokePx * 0.85f),
        )
    }
    val dewAngle = phase * TWO_PI + 0.75f
    val dewPos = polar(center, radius, dewAngle)
    drawCircle(Color(0xFF6EE7B7).copy(alpha = 0.45f), radius = strokePx * 0.95f, center = dewPos)
    drawCircle(Color(0xFFECFDF5), radius = strokePx * 0.42f, center = dewPos)
}

// =========================================================================
// TINGKATAN 3: LANGKA
// =========================================================================

/** 8. Cyber Neon Circuit: electric blue & magenta lines with micro-circuit ticks + fast data pulses. */
private fun DrawScope.drawCyberNeonCircuit(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color(0xFF00E5FF).copy(alpha = 0.16f), radius = radius + strokePx * 0.4f, center = center, style = Stroke(strokePx * 1.4f))
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF00E5FF), Color(0xFF3B82F6), Color(0xFFEC4899), Color(0xFF00E5FF)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.72f),
    )
    // Micro circuit nodes outside the ring
    for (i in 0 until 8) {
        val a = (i * 45f) * (PI / 180.0).toFloat()
        val p1 = polar(center, radius + strokePx * 0.45f, a)
        val p2 = polar(center, radius + strokePx * 1.15f, a)
        val col = if (i % 2 == 0) Color(0xFF00E5FF) else Color(0xFFF472B6)
        drawLine(col.copy(alpha = 0.7f), p1, p2, strokeWidth = strokePx * 0.24f, cap = StrokeCap.Round)
        drawCircle(col, radius = strokePx * 0.22f, center = p2)
    }
    // Fast data stream arcs
    val fastDeg = (phase * 720f) % 360f
    drawArc(
        color = Color(0xFFE0F2FE),
        startAngle = fastDeg,
        sweepAngle = 34f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(strokePx * 0.9f, cap = StrokeCap.Round),
    )
    drawArc(
        color = Color(0xFFF472B6),
        startAngle = (fastDeg + 180f) % 360f,
        sweepAngle = 28f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(strokePx * 0.8f, cap = StrokeCap.Round),
    )
}

/** 9. Sakura Drift: pale pink frame + bottom-left twig ornament + drifting fading sakura petals. */
private fun DrawScope.drawSakuraDrift(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFFFBCFE8), Color(0xFFF472B6), Color(0xFFFCE7F3), Color(0xFFF9A8D4), Color(0xFFFBCFE8)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.95f),
    )
    // Small twig ornament at bottom-left (~135 deg)
    val twigBase = polar(center, radius + strokePx * 0.1f, (138f * PI / 180f).toFloat())
    val twigTip = polar(center, radius + strokePx * 1.6f, (152f * PI / 180f).toFloat())
    drawLine(Color(0xFF7C4A4A), twigBase, twigTip, strokeWidth = strokePx * 0.36f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFF9A8D4), radius = strokePx * 0.52f, center = twigTip)
    drawCircle(Color(0xFFFCE7F3), radius = strokePx * 0.24f, center = twigTip)

    // Drifting sakura petals moving outward and fading
    for (i in 0 until 6) {
        val p = (phase + i * 0.165f) % 1f
        val angle = (120f + i * 52f + p * 26f) * (PI / 180f).toFloat()
        val dist = radius + strokePx * (0.5f + p * 2.6f)
        val pos = polar(center, dist, angle)
        val alpha = (sin(p * PI).toFloat() * 0.92f).coerceIn(0f, 1f)
        rotate(degrees = p * 140f + i * 30f, pivot = pos) {
            drawOval(
                color = Color(0xFFFBCFE8).copy(alpha = alpha),
                topLeft = Offset(pos.x - strokePx * 0.55f, pos.y - strokePx * 0.30f),
                size = Size(strokePx * 1.1f, strokePx * 0.60f),
            )
        }
    }
}

/** 10. Molten Magma: cracked obsidian stone with glowing orange lava cracks + rising ember sparks. */
private fun DrawScope.drawMoltenMagma(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val glow = 0.55f + 0.45f * sin(phase * TWO_PI)
    drawCircle(Color(0xFFEA580C).copy(alpha = 0.18f + 0.20f * glow), radius = radius + strokePx * 0.5f, center = center, style = Stroke(strokePx * 1.5f))
    drawCircle(Color(0xFF1F1614), radius = radius, center = center, style = Stroke(strokePx * 1.15f))

    // Lava cracks along ring
    for (i in 0 until 8) {
        val startDeg = i * 45f + 6f
        val localGlow = 0.45f + 0.55f * sin((phase + i * 0.13f) * TWO_PI)
        drawArc(
            color = Color(0xFFFF6B00).copy(alpha = localGlow.coerceIn(0.25f, 1f)),
            startAngle = startDeg,
            sweepAngle = 22f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(strokePx * 0.42f, cap = StrokeCap.Round),
        )
    }

    // Rising ember sparks
    for (i in 0 until 5) {
        val p = (phase + i * 0.21f) % 1f
        val xOff = (i - 2) * (radius * 0.42f)
        val startY = center.y - radius * 0.3f
        val pos = Offset(center.x + xOff + sin(p * TWO_PI) * strokePx * 0.5f, startY - p * radius * 0.85f)
        val distFromCenter = kotlin.math.hypot((pos.x - center.x).toDouble(), (pos.y - center.y).toDouble()).toFloat()
        if (distFromCenter > radius + strokePx * 0.2f) {
            val a = (1f - p) * 0.9f
            drawCircle(Color(0xFFFBBF24).copy(alpha = a), radius = strokePx * 0.32f, center = pos)
        }
    }
}

/** 11. Arctic Frost: sharp semi-transparent ice crystals + creeping frost sheen + twinkling glints. */
private fun DrawScope.drawArcticFrost(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color(0xFFBAE6FD).copy(alpha = 0.22f), radius = radius + strokePx * 0.45f, center = center, style = Stroke(strokePx * 1.3f))
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF38BDF8), Color(0xFFE0F2FE), Color(0xFF7DD3FC), Color(0xFFBAE6FD), Color(0xFF38BDF8)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.95f),
    )
    // Sharp ice crystal shards around outer perimeter
    for (i in 0 until 6) {
        val a = (i * 60f - 30f) * (PI / 180f).toFloat()
        val tip = polar(center, radius + strokePx * 1.45f, a)
        val left = polar(center, radius + strokePx * 0.25f, a - 0.11f)
        val right = polar(center, radius + strokePx * 0.25f, a + 0.11f)
        val path = Path().apply { moveTo(left.x, left.y); lineTo(tip.x, tip.y); lineTo(right.x, right.y); close() }
        drawPath(path, Color(0xFFBAE6FD).copy(alpha = 0.65f))
        val twinkle = ((sin((phase * TWO_PI) + i * 1.1f) + 1f) * 0.5f)
        if (twinkle > 0.72f) {
            drawStarSparkle(tip, strokePx * 0.85f, Color(0xFFE0F2FE), (twinkle - 0.72f) * 3.5f)
        }
    }
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0f to Color.Transparent, 0.15f to Color.White.copy(alpha = 0.6f), 0.3f to Color.Transparent, 1f to Color.Transparent,
                center = center,
            ),
            radius = radius,
            center = center,
            style = Stroke(strokePx * 0.7f),
        )
    }
}

/** 12. Amethyst Prism: circular geometric amethyst crystal facets + alternating rainbow prism reflections. */
private fun DrawScope.drawAmethystPrism(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val facets = 12
    val prismColors = listOf(Color(0xFFC084FC), Color(0xFF38BDF8), Color(0xFFF472B6), Color(0xFFA855F7), Color(0xFF818CF8))
    val path = Path()
    for (i in 0..facets) {
        val a = (i * 360f / facets) * (PI / 180f).toFloat()
        val p = polar(center, radius, a)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, Color(0xFF7E22CE), style = Stroke(strokePx * 1.05f, join = StrokeJoin.Miter))

    for (i in 0 until facets) {
        val a1 = (i * 360f / facets) * (PI / 180f).toFloat()
        val a2 = ((i + 1) * 360f / facets) * (PI / 180f).toFloat()
        val shimmer = (0.5f + 0.5f * sin(phase * TWO_PI - i * 0.55f)).coerceIn(0f, 1f)
        val col = prismColors[i % prismColors.size].copy(alpha = 0.25f + 0.75f * shimmer)
        drawLine(col, polar(center, radius, a1), polar(center, radius, a2), strokeWidth = strokePx * 0.65f, cap = StrokeCap.Round)
    }
}

// =========================================================================
// TINGKATAN 4: EPIK
// =========================================================================

/** 13. Solar Eclipse: pitch-black inner ring + counter-clockwise fiery gold-orange corona + top-right diamond ring glare. */
private fun DrawScope.drawSolarEclipse(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    rotate(degrees = -phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color(0xFFEA580C), Color(0xFFFACC15), Color(0xFFFF6B00), Color(0xFFFDE047), Color(0xFFEA580C)),
                center = center,
            ),
            radius = radius + strokePx * 0.45f,
            center = center,
            style = Stroke(strokePx * 1.45f),
        )
    }
    drawCircle(Color(0xFF09090B), radius = radius - strokePx * 0.1f, center = center, style = Stroke(strokePx * 0.85f))

    // Diamond-ring glare at top-right (-45 deg)
    val diamondPos = polar(center, radius + strokePx * 0.2f, (-45f * PI / 180f).toFloat())
    val pulse = 0.75f + 0.25f * sin(phase * TWO_PI * 2f)
    drawCircle(Color(0xFFFDE68A).copy(alpha = 0.42f * pulse), radius = strokePx * 1.8f * pulse, center = diamondPos)
    drawStarSparkle(diamondPos, strokePx * 1.9f * pulse, Color(0xFFFFFBEB), 0.95f)
}

/** 14. Void Lightning: deep purple dark aura + jumping purple-white jagged lightning arcs around ring. */
private fun DrawScope.drawVoidLightning(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color(0xFF581C87).copy(alpha = 0.35f), radius = radius + strokePx * 0.5f, center = center, style = Stroke(strokePx * 1.8f))
    drawCircle(Color(0xFF3B0764), radius = radius, center = center, style = Stroke(strokePx))

    val step = (phase * 10f).toInt()
    for (bolt in 0 until 3) {
        val baseAngle = ((step * 67 + bolt * 120) % 360) * (PI / 180f).toFloat()
        val boltPath = Path()
        for (seg in 0..5) {
            val a = baseAngle + seg * 0.14f
            val jitter = if (seg % 2 == 0) strokePx * 0.65f else -strokePx * 0.35f
            val p = polar(center, radius + jitter, a)
            if (seg == 0) boltPath.moveTo(p.x, p.y) else boltPath.lineTo(p.x, p.y)
        }
        drawPath(boltPath, Color(0xFFC084FC).copy(alpha = 0.75f), style = Stroke(strokePx * 0.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(boltPath, Color.White.copy(alpha = 0.95f), style = Stroke(strokePx * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 15. Golden Laurel Crown: pure gold laurel leaves swaying gently + top white gem with periodic starburst. */
private fun DrawScope.drawGoldenLaurelCrown(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val sway = sin(phase * TWO_PI) * 3.5f
    drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFFB45309), Color(0xFFFDE047), Color(0xFFD97706), Color(0xFFFDE047), Color(0xFFB45309)), center = center),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.7f),
    )
    // Laurel leaves on left & right arcs
    for (side in listOf(-1f, 1f)) {
        for (i in 0 until 6) {
            val deg = (if (side > 0) -65f + i * 24f else 245f - i * 24f) + sway * side * 0.4f
            val rad = deg * (PI / 180f).toFloat()
            val pos = polar(center, radius + strokePx * 0.45f, rad)
            rotate(degrees = deg + (if (side > 0) 35f else -35f), pivot = pos) {
                drawOval(
                    color = if (i % 2 == 0) Color(0xFFFACC15) else Color(0xFFEAB308),
                    topLeft = Offset(pos.x - strokePx * 0.7f, pos.y - strokePx * 0.32f),
                    size = Size(strokePx * 1.4f, strokePx * 0.64f),
                )
            }
        }
    }
    // White gem at top (-90 deg) with periodic starburst
    val topPos = polar(center, radius + strokePx * 0.35f, (-PI / 2.0).toFloat())
    drawCircle(Color(0xFFFDE047), radius = strokePx * 0.8f, center = topPos)
    drawCircle(Color.White, radius = strokePx * 0.52f, center = topPos)
    val burst = ((sin(phase * TWO_PI * 2f) - 0.35f) / 0.65f).coerceIn(0f, 1f)
    drawStarSparkle(topPos, strokePx * 1.9f * burst, Color.White, burst)
}

/** 16. Bioluminescent Reef: neon blue & purple organic tendrils + flowing light + rising glowing bubbles. */
private fun DrawScope.drawBioluminescentReef(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    drawCircle(Color(0xFF0EA5E9).copy(alpha = 0.22f), radius = radius + strokePx * 0.45f, center = center, style = Stroke(strokePx * 1.5f))
    // Braided organic tendrils
    val t1 = Path()
    val t2 = Path()
    val steps = 48
    for (i in 0..steps) {
        val a = (i.toFloat() / steps) * TWO_PI
        val r1 = radius + sin(a * 6f + phase * TWO_PI) * strokePx * 0.42f
        val r2 = radius + sin(a * 6f - phase * TWO_PI + PI.toFloat()) * strokePx * 0.42f
        val p1 = polar(center, r1, a)
        val p2 = polar(center, r2, a)
        if (i == 0) { t1.moveTo(p1.x, p1.y); t2.moveTo(p2.x, p2.y) } else { t1.lineTo(p1.x, p1.y); t2.lineTo(p2.x, p2.y) }
    }
    drawPath(t1, Color(0xFF38BDF8), style = Stroke(strokePx * 0.62f))
    drawPath(t2, Color(0xFFA855F7), style = Stroke(strokePx * 0.55f))

    // Rising glowing bubbles
    for (i in 0 until 5) {
        val p = (phase + i * 0.2f) % 1f
        val a = (-30f - i * 30f) * (PI / 180f).toFloat()
        val pos = polar(center, radius + strokePx * (0.6f + p * 2.4f), a)
        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
        drawCircle(Color(0xFF67E8F9).copy(alpha = alpha * 0.85f), radius = strokePx * 0.34f, center = pos, style = Stroke(strokePx * 0.16f))
    }
}

/** 17. Liquid Mercury: thick reflective liquid chrome + organic morphing mercury edge waves. */
private fun DrawScope.drawLiquidMercury(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val path = Path()
    val steps = 60
    for (i in 0..steps) {
        val a = (i.toFloat() / steps) * TWO_PI
        val wave = sin(a * 3f + phase * TWO_PI) * strokePx * 0.36f + cos(a * 5f - phase * TWO_PI) * strokePx * 0.22f
        val p = polar(center, radius + wave, a)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    rotate(degrees = phase * 360f, pivot = center) {
        drawPath(
            path,
            brush = Brush.sweepGradient(
                listOf(Color(0xFF64748B), Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFFFFFFFF), Color(0xFF475569), Color(0xFF64748B)),
                center = center,
            ),
            style = Stroke(strokePx * 1.25f),
        )
    }
}

// =========================================================================
// TINGKATAN 5: MISTIK
// =========================================================================

/** 18. Nebula Singularity: layered rotating purple/deep-blue/pink cosmic clouds + micro stars drifting outward. */
private fun DrawScope.drawNebulaSingularity(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color(0xFF312E81), Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFF1E3A8A), Color(0xFF312E81)),
                center = center,
            ),
            radius = radius + strokePx * 0.4f,
            center = center,
            style = Stroke(strokePx * 1.7f),
        )
    }
    rotate(degrees = -phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color.Transparent, Color(0xFFF472B6).copy(alpha = 0.65f), Color.Transparent, Color(0xFF60A5FA).copy(alpha = 0.65f), Color.Transparent),
                center = center,
            ),
            radius = radius,
            center = center,
            style = Stroke(strokePx * 0.9f),
        )
    }
    for (i in 0 until 8) {
        val p = (phase + i * 0.125f) % 1f
        val a = (i * 45f + p * 35f) * (PI / 180f).toFloat()
        val pos = polar(center, radius + strokePx * (0.2f + p * 1.9f), a)
        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
        drawCircle(Color.White.copy(alpha = alpha), radius = strokePx * 0.25f, center = pos)
    }
}

/** 19. Phoenix Ascension: curved gold-red fiery wings hugging bottom & sides + flapping motion + rising gold embers. */
private fun DrawScope.drawPhoenixAscension(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val flap = sin(phase * TWO_PI) * 7f
    drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFFDC2626), Color(0xFFF97316), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFFDC2626)), center = center),
        radius = radius,
        center = center,
        style = Stroke(strokePx),
    )
    // Left & right fiery wings curving upward from bottom
    for (side in listOf(-1f, 1f)) {
        for (feather in 0 until 3) {
            val baseDeg = if (side > 0) 68f - feather * 26f else 112f + feather * 26f
            val deg = baseDeg - side * flap * (0.4f + feather * 0.25f)
            val rad = deg * (PI / 180f).toFloat()
            val pStart = polar(center, radius + strokePx * 0.25f, rad)
            val pTip = polar(center, radius + strokePx * (1.5f + feather * 0.55f), rad - side * 0.22f)
            val col = when (feather) {
                0 -> Color(0xFFEF4444)
                1 -> Color(0xFFF97316)
                else -> Color(0xFFFACC15)
            }
            drawLine(col.copy(alpha = 0.88f), pStart, pTip, strokeWidth = strokePx * (0.65f - feather * 0.12f), cap = StrokeCap.Round)
        }
    }
    // Rising gold embers
    for (i in 0 until 5) {
        val p = (phase + i * 0.2f) % 1f
        val a = (-45f - i * 22f) * (PI / 180f).toFloat()
        val pos = polar(center, radius + strokePx * (0.6f + p * 2.2f), a)
        drawCircle(Color(0xFFFDE047).copy(alpha = (1f - p) * 0.9f), radius = strokePx * 0.28f, center = pos)
    }
}

/** 20. Chronos Astrolabe: dual antique brass rings with Roman/astronomical ticks counter-rotating precisely. */
private fun DrawScope.drawChronosAstrolabe(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val brass = Color(0xFFD4AF37)
    val darkBrass = Color(0xFF927122)

    // Inner ring rotating clockwise
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(darkBrass, radius = radius - strokePx * 0.25f, center = center, style = Stroke(strokePx * 0.42f))
        for (i in 0 until 12) {
            val a = (i * 30f) * (PI / 180f).toFloat()
            drawLine(brass, polar(center, radius - strokePx * 0.42f, a), polar(center, radius - strokePx * 0.05f, a), strokeWidth = strokePx * 0.22f)
        }
    }
    // Outer ring rotating counter-clockwise
    rotate(degrees = -phase * 360f, pivot = center) {
        drawCircle(brass, radius = radius + strokePx * 0.42f, center = center, style = Stroke(strokePx * 0.45f))
        for (i in 0 until 8) {
            val a = (i * 45f) * (PI / 180f).toFloat()
            val p1 = polar(center, radius + strokePx * 0.22f, a)
            val p2 = polar(center, radius + strokePx * 0.95f, a)
            drawLine(Color(0xFFFDE68A), p1, p2, strokeWidth = strokePx * 0.22f, cap = StrokeCap.Round)
            if (i % 2 == 0) drawCircle(Color(0xFFFDE68A), radius = strokePx * 0.26f, center = p2)
        }
    }
}

/** 21. Ethereal Spirit Flame: frameless spectral cyan ghost flames dancing softly + swirling thin mist. */
private fun DrawScope.drawEtherealSpiritFlame(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    // Swirling mist
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color.Transparent, Color(0xFF2DD4BF).copy(alpha = 0.35f), Color.Transparent, Color(0xFF5EEAD4).copy(alpha = 0.3f), Color.Transparent),
                center = center,
            ),
            radius = radius + strokePx * 0.55f,
            center = center,
            style = Stroke(strokePx * 1.9f),
        )
    }
    // Dancing frameless spirit flame tongues
    for (i in 0 until 10) {
        val baseA = (i * 36f) * (PI / 180f).toFloat()
        val wave = sin(phase * TWO_PI + i * 0.9f)
        val flameH = strokePx * (1.0f + 0.7f * ((wave + 1f) * 0.5f))
        val p1 = polar(center, radius, baseA - 0.14f)
        val p2 = polar(center, radius + flameH, baseA + wave * 0.08f)
        val p3 = polar(center, radius, baseA + 0.14f)
        val path = Path().apply { moveTo(p1.x, p1.y); quadraticTo(p2.x, p2.y, p3.x, p3.y) }
        drawPath(path, Color(0xFF5EEAD4).copy(alpha = 0.72f), style = Stroke(strokePx * 0.45f, cap = StrokeCap.Round))
    }
}

// =========================================================================
// TINGKATAN 6: LEGENDA
// =========================================================================

/** 22. Celestial Sovereign: diamond white-gold frame + 3D rotating halo above + thin light wings left/right + orbiting gold particles. */
private fun DrawScope.drawCelestialSovereign(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    // Soft light wings left & right
    for (side in listOf(-1f, 1f)) {
        for (w in 0 until 3) {
            val a = (if (side > 0) -18f + w * 18f else 198f - w * 18f) * (PI / 180f).toFloat()
            val p1 = polar(center, radius + strokePx * 0.35f, a)
            val p2 = polar(center, radius + strokePx * (1.7f - w * 0.25f), a - side * 0.15f)
            drawLine(Color(0xFFFEF3C7).copy(alpha = 0.72f - w * 0.15f), p1, p2, strokeWidth = strokePx * 0.45f, cap = StrokeCap.Round)
        }
    }
    // White-gold diamond ring
    drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFFE5E7EB), Color(0xFFFDE68A), Color(0xFFFFFFFF), Color(0xFFF59E0B), Color(0xFFE5E7EB)), center = center),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 1.1f),
    )
    // 3D rotating halo above top edge
    val haloY = center.y - radius - strokePx * 1.15f
    val haloW = radius * (0.58f + 0.12f * cos(phase * TWO_PI))
    val haloH = strokePx * 0.75f
    drawOval(
        color = Color(0xFFFDE68A).copy(alpha = 0.92f),
        topLeft = Offset(center.x - haloW / 2f, haloY - haloH / 2f),
        size = Size(haloW, haloH),
        style = Stroke(strokePx * 0.35f),
    )
    // Orbiting gold particles
    for (i in 0 until 4) {
        val a = phase * TWO_PI + i * (PI / 2.0).toFloat()
        val pos = polar(center, radius + strokePx * 0.9f, a)
        drawStarSparkle(pos, strokePx * 0.85f, Color(0xFFFDE68A), 0.9f)
    }
}

/** 23. Sovereign Dragon Coil: gold & jade dragon coiling around with head at top, glowing eyes, undulating scale glint. */
private fun DrawScope.drawSovereignDragonCoil(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    // Energy aura
    drawCircle(Color(0xFF10B981).copy(alpha = 0.20f), radius = radius + strokePx * 0.5f, center = center, style = Stroke(strokePx * 1.6f))
    // Jade & Gold coiled body
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(Color(0xFF059669), Color(0xFFD97706), Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFF047857), Color(0xFF059669)),
            center = center,
        ),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 1.18f),
    )
    // Undulating scale glint traveling from tail (bottom) to head (top)
    val glintDeg = 90f + phase * 360f
    drawArc(
        color = Color(0xFFFEF08A),
        startAngle = glintDeg,
        sweepAngle = 42f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(strokePx * 0.65f, cap = StrokeCap.Round),
    )
    // Dragon head silhouette at top (-90 deg) with glowing eyes
    val head = polar(center, radius + strokePx * 0.35f, (-PI / 2.0).toFloat())
    val headPath = Path().apply {
        moveTo(head.x, head.y - strokePx * 1.15f)
        lineTo(head.x + strokePx * 1.05f, head.y + strokePx * 0.35f)
        lineTo(head.x, head.y + strokePx * 0.1f)
        lineTo(head.x - strokePx * 1.05f, head.y + strokePx * 0.35f)
        close()
    }
    drawPath(headPath, Color(0xFFF59E0B))
    val eyeGlow = 0.65f + 0.35f * sin(phase * TWO_PI * 2f)
    drawCircle(Color(0xFF6EE7B7).copy(alpha = eyeGlow), radius = strokePx * 0.24f, center = Offset(head.x - strokePx * 0.32f, head.y - strokePx * 0.18f))
    drawCircle(Color(0xFF6EE7B7).copy(alpha = eyeGlow), radius = strokePx * 0.24f, center = Offset(head.x + strokePx * 0.32f, head.y - strokePx * 0.18f))
}

/** 24. Dimensional Rift: space-time tear with floating glass shards + white-blue galaxy glow + pulsing chromatic aberration. */
private fun DrawScope.drawDimensionalRift(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val chroma = sin(phase * TWO_PI * 2f) * strokePx * 0.36f
    // Pulsing RGB chromatic aberration rings
    drawCircle(Color(0xFFEF4444).copy(alpha = 0.45f), radius = radius, center = Offset(center.x - chroma, center.y), style = Stroke(strokePx * 0.7f))
    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.55f), radius = radius, center = Offset(center.x + chroma, center.y), style = Stroke(strokePx * 0.7f))
    drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFFE0F2FE), Color(0xFF6366F1), Color(0xFFFFFFFF), Color(0xFF38BDF8), Color(0xFFE0F2FE)), center = center),
        radius = radius,
        center = center,
        style = Stroke(strokePx * 0.9f),
    )
    // Floating glass shards drifting outward & inward
    for (i in 0 until 6) {
        val a = (i * 60f + 15f) * (PI / 180f).toFloat()
        val drift = strokePx * (0.85f + 0.55f * sin(phase * TWO_PI + i * 1.2f))
        val shardCenter = polar(center, radius + drift, a)
        val shard = Path().apply {
            moveTo(shardCenter.x, shardCenter.y - strokePx * 0.55f)
            lineTo(shardCenter.x + strokePx * 0.42f, shardCenter.y + strokePx * 0.15f)
            lineTo(shardCenter.x - strokePx * 0.35f, shardCenter.y + strokePx * 0.45f)
            close()
        }
        drawPath(shard, Color(0xFFE0F2FE).copy(alpha = 0.78f))
    }
}

/** 25. Apex Infinity (The One): luxury black-gold ring + endless holographic Möbius light ribbon + micro star-flash at peak. */
private fun DrawScope.drawApexInfinity(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    // Luxury black-gold foundation
    drawCircle(Color(0xFF0A0A0D), radius = radius, center = center, style = Stroke(strokePx * 1.25f))
    drawCircle(
        brush = Brush.sweepGradient(listOf(Color(0xFFB45309), Color(0xFFFDE68A), Color(0xFF78350F), Color(0xFFFBBF24), Color(0xFFB45309)), center = center),
        radius = radius + strokePx * 0.48f,
        center = center,
        style = Stroke(strokePx * 0.30f),
    )

    // Endless holographic Möbius light ribbon weaving front-to-back
    val mobius = Path()
    val steps = 64
    for (i in 0..steps) {
        val a = (i.toFloat() / steps) * TWO_PI
        val weave = sin(a * 2f - phase * TWO_PI) * strokePx * 0.58f
        val p = polar(center, radius + weave, a)
        if (i == 0) mobius.moveTo(p.x, p.y) else mobius.lineTo(p.x, p.y)
    }
    mobius.close()
    rotate(degrees = phase * 360f, pivot = center) {
        drawPath(
            mobius,
            brush = Brush.sweepGradient(
                listOf(Color(0xFFFDE68A), Color(0xFF38BDF8), Color(0xFFE879F9), Color(0xFFFBBF24), Color(0xFF6EE7B7), Color(0xFFFDE68A)),
                center = center,
            ),
            style = Stroke(strokePx * 0.68f),
        )
    }

    // Micro star-flash at the top peak (-90 deg) when ribbon crests
    val peakPos = polar(center, radius + strokePx * 0.45f, (-PI / 2.0).toFloat())
    val flash = abs(sin(phase * TWO_PI)).let { if (it > 0.65f) (it - 0.65f) / 0.35f else 0f }
    drawStarSparkle(peakPos, strokePx * 2.0f * (0.4f + 0.6f * flash), Color.White, 0.45f + 0.55f * flash)
}
