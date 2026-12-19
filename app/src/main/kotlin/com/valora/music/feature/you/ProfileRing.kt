package com.valora.music.feature.you

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified VALORA Profile Ring rarity system.
 *
 * BIASA   -> SILVER SHINE   -> Shine Loop   (5 hari streak)
 * LANGKA  -> AZURE GLOW     -> Glow Pulse   (10 hari streak)
 * EPIK    -> VIOLET CRYSTAL -> Crystal Flow (21 hari streak)
 * MISTIK  -> MYSTIC AURA    -> Aura Ring    (50 hari streak)
 * LEGENDA -> ROYAL CROWN    -> Royal Shine  (100 hari streak)
 */
@Immutable
enum class ProfileRingTier(
    val id: String,
    val rarityLabel: String,
    val ringName: String,
    val animationName: String,
    val requiredStreakDays: Int,
    val accentColor: Color,
) {
    BAWAAN(
        id = "bawaan",
        rarityLabel = "Bawaan",
        ringName = "Bawaan",
        animationName = "Statis",
        requiredStreakDays = 0,
        accentColor = Color(0xFF9CA3AF),
    ),
    BIASA(
        id = "biasa",
        rarityLabel = "Biasa",
        ringName = "Silver Shine",
        animationName = "Shine Loop",
        requiredStreakDays = 5,
        accentColor = Color(0xFFD1D5DB),
    ),
    LANGKA(
        id = "langka",
        rarityLabel = "Langka",
        ringName = "Azure Glow",
        animationName = "Glow Pulse",
        requiredStreakDays = 10,
        accentColor = Color(0xFF38BDF8),
    ),
    EPIK(
        id = "epik",
        rarityLabel = "Epik",
        ringName = "Violet Crystal",
        animationName = "Crystal Flow",
        requiredStreakDays = 21,
        accentColor = Color(0xFFA855F7),
    ),
    MISTIK(
        id = "mistik",
        rarityLabel = "Mistik",
        ringName = "Mystic Aura",
        animationName = "Aura Ring",
        requiredStreakDays = 50,
        accentColor = Color(0xFFF5D061),
    ),
    LEGENDA(
        id = "legenda",
        rarityLabel = "Legenda",
        ringName = "Royal Crown",
        animationName = "Royal Shine",
        requiredStreakDays = 100,
        accentColor = Color(0xFFFACC15),
    );

    companion object {
        val ALL: List<ProfileRingTier> = entries.toList()
        val REWARD_TIERS: List<ProfileRingTier> = listOf(BIASA, LANGKA, EPIK, MISTIK, LEGENDA)

        fun fromId(id: String?): ProfileRingTier =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BAWAAN
    }
}

/**
 * Single reusable VALORA ProfileRing component for every avatar size across the app
 * (top bar, profile hero, public profile preview, comments/chat, user lists, leaderboards).
 *
 * - True transparent center so the user's profile photo is never occluded.
 * - Proportional stroke, ornaments, and crown scaling across all avatar sizes.
 * - Seamless 0..1 linear phase loop with zero stutter and minimal GPU cost.
 */
@Composable
fun ProfileRing(
    ringId: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    innerBackground: Color = Color(0xFF1F1F23),
    content: @Composable () -> Unit,
) {
    val tier = ProfileRingTier.fromId(ringId)
    val shouldAnimate = animate && tier != ProfileRingTier.BAWAAN

    val phase = if (shouldAnimate) {
        val durationMs = when (tier) {
            ProfileRingTier.BIASA -> 3200
            ProfileRingTier.LANGKA -> 2800
            ProfileRingTier.EPIK -> 3400
            ProfileRingTier.MISTIK -> 4200
            ProfileRingTier.LEGENDA -> 3600
            ProfileRingTier.BAWAAN -> 3000
        }
        val transition = rememberInfiniteTransition(label = "valora_ring_${tier.id}")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        animated
    } else {
        0f
    }

    // Proportional inner avatar inset so the ring frames cleanly around any size (24dp..128dp)
    val ringThickness = (size * 0.068f).coerceIn(2.dp, 5.5.dp)
    val innerGap = (size * 0.032f).coerceIn(1.2.dp, 3.dp)
    val avatarSize = (size - (ringThickness + innerGap) * 2f).coerceAtLeast(12.dp)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        // User avatar / photo centered inside with guaranteed transparent ring center
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(innerBackground),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }

        // Vector animated ring overlay (unclipped so crown & soft aura never crop)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringThickness.toPx()
            val radius = (this.size.minDimension - strokePx) / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            when (tier) {
                ProfileRingTier.BAWAAN -> drawDefaultRing(center, radius, strokePx)
                ProfileRingTier.BIASA -> drawSilverShine(center, radius, strokePx, phase)
                ProfileRingTier.LANGKA -> drawAzureGlow(center, radius, strokePx, phase)
                ProfileRingTier.EPIK -> drawVioletCrystal(center, radius, strokePx, phase)
                ProfileRingTier.MISTIK -> drawMysticAura(center, radius, strokePx, phase)
                ProfileRingTier.LEGENDA -> drawRoyalCrown(center, radius, strokePx, phase)
            }
        }
    }
}

private fun DrawScope.drawDefaultRing(center: Offset, radius: Float, strokePx: Float) {
    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = radius,
        center = center,
        style = Stroke(width = (strokePx * 0.65f).coerceAtLeast(1.2f)),
    )
}

/**
 * 1. SILVER SHINE — BIASA (Animasi: Shine Loop)
 * Clean, thin, symmetrical brushed metallic silver circle with a smooth white specular reflection looping around.
 */
private fun DrawScope.drawSilverShine(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val thinStroke = strokePx * 0.85f
    // Metallic brushed silver base
    val baseBrush = Brush.sweepGradient(
        0.00f to Color(0xFF8B929E),
        0.22f to Color(0xFFE5E9F0),
        0.48f to Color(0xFF717885),
        0.74f to Color(0xFFD5DAE3),
        1.00f to Color(0xFF8B929E),
        center = center,
    )
    drawCircle(brush = baseBrush, radius = radius, center = center, style = Stroke(width = thinStroke))

    // Subtle crisp inner highlight
    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = radius - thinStroke * 0.45f,
        center = center,
        style = Stroke(width = (thinStroke * 0.22f).coerceAtLeast(0.8f)),
    )

    // Shine Loop: smooth white reflection gliding seamlessly around the rim
    val angleDeg = phase * 360f
    rotate(degrees = angleDeg, pivot = center) {
        val shineBrush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.08f to Color.White.copy(alpha = 0.12f),
            0.14f to Color.White.copy(alpha = 0.92f),
            0.20f to Color.White.copy(alpha = 0.12f),
            0.28f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        )
        drawCircle(
            brush = shineBrush,
            radius = radius,
            center = center,
            style = Stroke(width = thinStroke * 1.08f, cap = StrokeCap.Round),
        )
    }
}

/**
 * 2. AZURE GLOW — LANGKA (Animasi: Glow Pulse)
 * Electric-blue metallic ring with subtle geometric diamond accents and a calm, pulsing cyan glow.
 */
private fun DrawScope.drawAzureGlow(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val pulse = 0.5f + 0.5f * sin(phase * 2.0 * PI).toFloat()

    // Soft, non-blinding pulsing cyan aura
    drawCircle(
        color = Color(0xFF22D3EE).copy(alpha = 0.10f + 0.16f * pulse),
        radius = radius + strokePx * (0.28f + 0.16f * pulse),
        center = center,
        style = Stroke(width = strokePx * (1.8f + 0.45f * pulse)),
    )

    // Electric blue metallic body
    val bodyBrush = Brush.sweepGradient(
        0.00f to Color(0xFF0284C7),
        0.25f to Color(0xFF38BDF8),
        0.50f to Color(0xFF1D4ED8),
        0.75f to Color(0xFF22D3EE),
        1.00f to Color(0xFF0284C7),
        center = center,
    )
    drawCircle(brush = bodyBrush, radius = radius, center = center, style = Stroke(width = strokePx))

    // Delicate breathing cyan inner sheen
    drawCircle(
        color = Color(0xFFBAE6FD).copy(alpha = 0.25f + 0.35f * pulse),
        radius = radius,
        center = center,
        style = Stroke(width = (strokePx * 0.32f).coerceAtLeast(1f)),
    )

    // 4 refined geometric crystal facets (top, right, bottom, left)
    val facetSize = (strokePx * 0.78f).coerceIn(2.2f, 6.2f)
    val angles = floatArrayOf(-90f, 0f, 90f, 180f)
    for (deg in angles) {
        val rad = deg * (PI / 180.0)
        val pt = Offset(
            center.x + radius * cos(rad).toFloat(),
            center.y + radius * sin(rad).toFloat(),
        )
        drawDiamond(
            center = pt,
            halfW = facetSize * 0.72f,
            halfH = facetSize,
            fill = Color(0xFF7DD3FC).copy(alpha = 0.72f + 0.28f * pulse),
            stroke = Color(0xFFE0F2FE).copy(alpha = 0.65f),
        )
    }
}

/**
 * 3. VIOLET CRYSTAL — EPIK (Animasi: Crystal Flow)
 * Premium violet metallic ring with flowing edge light and one signature cut-crystal ornament at the top.
 */
private fun DrawScope.drawVioletCrystal(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    // Subtle violet ambient rim
    drawCircle(
        color = Color(0xFFA855F7).copy(alpha = 0.18f),
        radius = radius,
        center = center,
        style = Stroke(width = strokePx * 1.65f),
    )

    // Deep amethyst metallic base
    val baseBrush = Brush.sweepGradient(
        0.00f to Color(0xFF5B21B6),
        0.28f to Color(0xFF9333EA),
        0.55f to Color(0xFF4C1D95),
        0.82f to Color(0xFFA855F7),
        1.00f to Color(0xFF5B21B6),
        center = center,
    )
    drawCircle(brush = baseBrush, radius = radius, center = center, style = Stroke(width = strokePx))

    // Crystal Flow: luminous violet ribbon gliding along the edge
    val flowDeg = phase * 360f
    rotate(degrees = flowDeg, pivot = center) {
        val flowBrush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.12f to Color(0xFFC084FC).copy(alpha = 0.25f),
            0.22f to Color(0xFFF3E8FF).copy(alpha = 0.92f),
            0.32f to Color(0xFFC084FC).copy(alpha = 0.25f),
            0.44f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        )
        drawCircle(
            brush = flowBrush,
            radius = radius,
            center = center,
            style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round),
        )
    }

    // Signature single top crystal ornament
    val gemCenter = Offset(center.x, center.y - radius)
    val gemH = (strokePx * 1.45f).coerceIn(4f, 11f)
    val gemW = gemH * 0.72f
    drawDiamond(
        center = gemCenter,
        halfW = gemW,
        halfH = gemH,
        fill = Color(0xFFA855F7),
        stroke = Color(0xFFF3E8FF),
    )
    // Inner bright facet
    drawDiamond(
        center = Offset(gemCenter.x - gemW * 0.12f, gemCenter.y - gemH * 0.14f),
        halfW = gemW * 0.42f,
        halfH = gemH * 0.45f,
        fill = Color(0xFFE9D5FF).copy(alpha = 0.85f),
        stroke = Color.Transparent,
    )

    // Occasional crisp crystal glint when the flowing light passes the top gem
    val distToTop = kotlin.math.abs(((phase - 0.55f + 1.5f) % 1f) - 0.5f)
    val glint = (1f - (distToTop / 0.14f)).coerceIn(0f, 1f)
    if (glint > 0.05f) {
        drawFourPointStar(
            center = Offset(gemCenter.x + gemW * 0.45f, gemCenter.y - gemH * 0.45f),
            radius = gemH * (0.55f + 0.45f * glint),
            color = Color(0xFFFAF5FF).copy(alpha = glint * 0.95f),
        )
    }
}

/**
 * 4. MYSTIC AURA — MISTIK (Animasi: Aura Ring)
 * Luxurious gold & royal-purple metallic ring with rotating subtle aura and delicate orbiting stardust particles.
 */
private fun DrawScope.drawMysticAura(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val angleDeg = phase * 360f

    // Rotating ethereal gold-violet aura halo
    rotate(degrees = angleDeg, pivot = center) {
        val auraBrush = Brush.sweepGradient(
            0.00f to Color(0xFF9333EA).copy(alpha = 0.06f),
            0.25f to Color(0xFFF5D061).copy(alpha = 0.34f),
            0.50f to Color(0xFF7C3AED).copy(alpha = 0.32f),
            0.75f to Color(0xFFEAB308).copy(alpha = 0.12f),
            1.00f to Color(0xFF9333EA).copy(alpha = 0.06f),
            center = center,
        )
        drawCircle(
            brush = auraBrush,
            radius = radius + strokePx * 0.36f,
            center = center,
            style = Stroke(width = strokePx * 2.15f),
        )
    }

    // Gold & royal-purple dual metallic ring body
    val ringBrush = Brush.sweepGradient(
        0.00f to Color(0xFFD4AF37),
        0.22f to Color(0xFF7C3AED),
        0.48f to Color(0xFFF5D061),
        0.74f to Color(0xFF6D28D9),
        1.00f to Color(0xFFD4AF37),
        center = center,
    )
    drawCircle(brush = ringBrush, radius = radius, center = center, style = Stroke(width = strokePx))

    // Minimalist inner gold hairline fillet
    drawCircle(
        color = Color(0xFFFEF08A).copy(alpha = 0.42f),
        radius = radius - strokePx * 0.46f,
        center = center,
        style = Stroke(width = (strokePx * 0.22f).coerceAtLeast(0.8f)),
    )

    // 6 ultra-fine, slowly orbiting stardust particles
    val particleCount = 6
    val orbitRadius = radius + strokePx * 0.72f
    val baseParticleSize = (strokePx * 0.28f).coerceIn(1.1f, 2.5f)
    for (i in 0 until particleCount) {
        val offsetPhase = (phase + i.toFloat() / particleCount) % 1f
        val theta = offsetPhase * 2.0 * PI
        val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin((offsetPhase * 4.0 + i) * PI).toFloat())
        val rJitter = orbitRadius + sin(theta * 2.0).toFloat() * strokePx * 0.18f
        val p = Offset(
            center.x + rJitter * cos(theta).toFloat(),
            center.y + rJitter * sin(theta).toFloat(),
        )
        val pColor = if (i % 2 == 0) Color(0xFFFEF08A) else Color(0xFFD8B4FE)
        drawCircle(
            color = pColor.copy(alpha = twinkle * 0.85f),
            radius = baseParticleSize * (0.65f + 0.45f * twinkle),
            center = p,
        )
    }
}

/**
 * 5. ROYAL CROWN — LEGENDA (Animasi: Royal Shine)
 * Exclusive 24K gold ring with ruby accents, seamlessly integrated miniature royal crown on top,
 * sweeping golden shine, soft crown glow, and intermittent star sparkles.
 */
private fun DrawScope.drawRoyalCrown(center: Offset, radius: Float, strokePx: Float, phase: Float) {
    val crownPulse = 0.5f + 0.5f * sin(phase * 2.0 * PI).toFloat()

    // Warm golden ambient aura
    drawCircle(
        color = Color(0xFFF59E0B).copy(alpha = 0.14f + 0.10f * crownPulse),
        radius = radius + strokePx * 0.25f,
        center = center,
        style = Stroke(width = strokePx * 1.9f),
    )

    // Realistic 24K metallic gold bezel
    val goldBrush = Brush.sweepGradient(
        0.00f to Color(0xFF92630E),
        0.18f to Color(0xFFFDE047),
        0.36f to Color(0xFFCA8A04),
        0.54f to Color(0xFF78350F),
        0.72f to Color(0xFFFACC15),
        0.88f to Color(0xFFFEF08A),
        1.00f to Color(0xFF92630E),
        center = center,
    )
    drawCircle(brush = goldBrush, radius = radius, center = center, style = Stroke(width = strokePx * 1.08f))

    // Royal Shine: bright golden specular sweep looping seamlessly
    rotate(degrees = phase * 360f, pivot = center) {
        val shineBrush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.10f to Color(0xFFFEF08A).copy(alpha = 0.22f),
            0.17f to Color(0xFFFFFBEB).copy(alpha = 0.95f),
            0.24f to Color(0xFFFEF08A).copy(alpha = 0.22f),
            0.34f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        )
        drawCircle(
            brush = shineBrush,
            radius = radius,
            center = center,
            style = Stroke(width = strokePx * 1.05f, cap = StrokeCap.Round),
        )
    }

    // Subtle ruby accents at left, right, and bottom of the golden bezel
    val rubySize = (strokePx * 0.52f).coerceIn(1.8f, 4.2f)
    val rubyAngles = floatArrayOf(0f, 90f, 180f)
    for (deg in rubyAngles) {
        val rad = deg * (PI / 180.0)
        val pt = Offset(
            center.x + radius * cos(rad).toFloat(),
            center.y + radius * sin(rad).toFloat(),
        )
        drawCircle(color = Color(0xFF7F1D1D), radius = rubySize * 1.25f, center = pt)
        drawCircle(color = Color(0xFFEF4444), radius = rubySize, center = pt)
        drawCircle(
            color = Color(0xFFFECACA).copy(alpha = 0.85f),
            radius = rubySize * 0.35f,
            center = Offset(pt.x - rubySize * 0.25f, pt.y - rubySize * 0.25f),
        )
    }

    // Proportionally integrated miniature Royal Crown perched cleanly on top of the ring
    val crownW = (radius * 0.56f).coerceIn(11f, 34f)
    val crownH = crownW * 0.52f
    val crownBaseY = center.y - radius + strokePx * 0.15f
    val crownTopY = crownBaseY - crownH

    // Soft golden glow behind the crown
    drawCircle(
        brush = Brush.radialGradient(
            listOf(
                Color(0xFFFEF08A).copy(alpha = 0.22f + 0.22f * crownPulse),
                Color.Transparent,
            ),
            center = Offset(center.x, crownBaseY - crownH * 0.45f),
            radius = crownW * 0.85f,
        ),
        radius = crownW * 0.85f,
        center = Offset(center.x, crownBaseY - crownH * 0.45f),
    )

    val crownPath = Path().apply {
        moveTo(center.x - crownW * 0.42f, crownBaseY)
        lineTo(center.x - crownW * 0.50f, crownTopY + crownH * 0.26f)
        lineTo(center.x - crownW * 0.22f, crownBaseY - crownH * 0.38f)
        lineTo(center.x, crownTopY)
        lineTo(center.x + crownW * 0.22f, crownBaseY - crownH * 0.38f)
        lineTo(center.x + crownW * 0.50f, crownTopY + crownH * 0.26f)
        lineTo(center.x + crownW * 0.42f, crownBaseY)
        close()
    }
    drawPath(
        path = crownPath,
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFEF08A), Color(0xFFFACC15), Color(0xFFB45309)),
            startY = crownTopY,
            endY = crownBaseY,
        ),
    )
    drawPath(
        path = crownPath,
        color = Color(0xFFFFFBEB).copy(alpha = 0.72f),
        style = Stroke(width = (strokePx * 0.22f).coerceAtLeast(0.8f), join = StrokeJoin.Round),
    )

    // Tiny golden pearl tips on the 3 crown peaks
    val tipR = (crownW * 0.065f).coerceIn(1.1f, 2.6f)
    drawCircle(Color(0xFFFFFBEB), tipR, Offset(center.x, crownTopY - tipR * 0.4f))
    drawCircle(Color(0xFFFEF08A), tipR * 0.85f, Offset(center.x - crownW * 0.50f, crownTopY + crownH * 0.24f))
    drawCircle(Color(0xFFFEF08A), tipR * 0.85f, Offset(center.x + crownW * 0.50f, crownTopY + crownH * 0.24f))

    // Center crimson ruby jewel inside the crown
    val centerRubyR = (crownH * 0.22f).coerceIn(1.5f, 3.6f)
    val rubyCenter = Offset(center.x, crownBaseY - crownH * 0.28f)
    drawCircle(Color(0xFFDC2626), centerRubyR, rubyCenter)
    drawCircle(
        Color(0xFFFECACA).copy(alpha = 0.85f),
        centerRubyR * 0.36f,
        Offset(rubyCenter.x - centerRubyR * 0.25f, rubyCenter.y - centerRubyR * 0.25f),
    )

    // Intermittent tiny star sparkles around the crown & upper rim
    val sparkleAnchors = listOf(
        Triple(Offset(center.x - crownW * 0.62f, crownTopY + crownH * 0.1f), 0.15f, 0.22f),
        Triple(Offset(center.x + crownW * 0.60f, crownTopY + crownH * 0.25f), 0.52f, 0.22f),
        Triple(Offset(center.x + radius * 0.74f, center.y + radius * 0.68f), 0.82f, 0.20f),
    )
    for ((pt, peakPhase, window) in sparkleAnchors) {
        val d = kotlin.math.abs(((phase - peakPhase + 1.5f) % 1f) - 0.5f)
        val intensity = (1f - d / window).coerceIn(0f, 1f)
        if (intensity > 0.06f) {
            drawFourPointStar(
                center = pt,
                radius = (strokePx * (0.75f + 0.55f * intensity)).coerceIn(2.5f, 8.5f),
                color = Color(0xFFFFFBEB).copy(alpha = intensity * 0.92f),
            )
        }
    }
}

private fun DrawScope.drawDiamond(
    center: Offset,
    halfW: Float,
    halfH: Float,
    fill: Color,
    stroke: Color,
) {
    val path = Path().apply {
        moveTo(center.x, center.y - halfH)
        lineTo(center.x + halfW, center.y)
        lineTo(center.x, center.y + halfH)
        lineTo(center.x - halfW, center.y)
        close()
    }
    drawPath(path = path, color = fill)
    if (stroke.alpha > 0f) {
        drawPath(path = path, color = stroke, style = Stroke(width = 1f))
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color,
) {
    val inner = radius * 0.22f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path = path, color = color)
}
