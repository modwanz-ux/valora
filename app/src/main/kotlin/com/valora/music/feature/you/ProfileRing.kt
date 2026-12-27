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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * VALORA 6-tier Profile Ring rarity hierarchy.
 * Accent colors differentiate each tier clearly in UI headers and badges.
 */
enum class ProfileRingTier(
    val id: String,
    val label: String,
    val requiredStreakDays: Int,
    val accentColor: Color,
    val badgeSymbol: String,
    val flagshipRingId: String,
) {
    BAWAAN(
        id = "bawaan",
        label = "Bawaan",
        requiredStreakDays = 0,
        accentColor = Color(0xFF9CA3AF),
        badgeSymbol = "•",
        flagshipRingId = "matte_obsidian",
    ),
    BIASA(
        id = "biasa",
        label = "Biasa",
        requiredStreakDays = 5,
        accentColor = Color(0xFF34D399),
        badgeSymbol = "✦",
        flagshipRingId = "champagne_gold",
    ),
    LANGKA(
        id = "langka",
        label = "Langka",
        requiredStreakDays = 10,
        accentColor = Color(0xFF38BDF8),
        badgeSymbol = "◈",
        flagshipRingId = "cyber_neon_circuit",
    ),
    EPIK(
        id = "epik",
        label = "Epik",
        requiredStreakDays = 21,
        accentColor = Color(0xFFA855F7),
        badgeSymbol = "❖",
        flagshipRingId = "solar_eclipse",
    ),
    MISTIK(
        id = "mistik",
        label = "Mistik",
        requiredStreakDays = 50,
        accentColor = Color(0xFFF43F5E),
        badgeSymbol = "✧",
        flagshipRingId = "nebula_singularity",
    ),
    LEGENDA(
        id = "legenda",
        label = "Legenda",
        requiredStreakDays = 100,
        accentColor = Color(0xFFFBBF24),
        badgeSymbol = "♛",
        flagshipRingId = "apex_infinity",
    );

    companion object {
        val ALL: List<ProfileRingTier> = entries.toList()
        val REWARD_TIERS: List<ProfileRingTier> = listOf(BIASA, LANGKA, EPIK, MISTIK, LEGENDA)

        fun fromId(id: String?): ProfileRingTier =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BAWAAN
    }
}

@Immutable
data class ProfileRingSpec(
    val id: String,
    val name: String,
    val tier: ProfileRingTier,
    val durationMs: Int,
    val accentColor: Color,
    val shortDesc: String,
)

/**
 * Complete catalog of 25 premium VALORA Profile Rings across 6 tiers.
 * Legacy/unknown ring IDs safely fall back to [DEFAULT_RING] (`matte_obsidian`).
 */
object ProfileRingCatalog {
    const val DEFAULT_ID = "matte_obsidian"

    val ALL: List<ProfileRingSpec> = listOf(
        // Tingkatan 1: Bawaan (3)
        ProfileRingSpec("matte_obsidian", "Matte Obsidian", ProfileRingTier.BAWAAN, 8000, Color(0xFF9CA3AF), "Kilau halus searah jarum jam"),
        ProfileRingSpec("brushed_silver", "Brushed Silver", ProfileRingTier.BAWAAN, 4200, Color(0xFFD1D5DB), "Breathing glow perak lembut"),
        ProfileRingSpec("frosted_glass", "Frosted Glass", ProfileRingTier.BAWAAN, 5000, Color(0xFFE5E7EB), "Pantulan kaca diagonal"),

        // Tingkatan 2: Biasa (4)
        ProfileRingSpec("champagne_gold", "Champagne Gold", ProfileRingTier.BIASA, 4600, Color(0xFFE5C98B), "Debu emas mikro atas-bawah"),
        ProfileRingSpec("oceanic_pulse", "Oceanic Pulse", ProfileRingTier.BIASA, 4800, Color(0xFF22D3EE), "Rotasi laut & riak air"),
        ProfileRingSpec("velvet_crimson", "Velvet Crimson", ProfileRingTier.BIASA, 3600, Color(0xFFE11D48), "Denyut cahaya merah hangat"),
        ProfileRingSpec("emerald_dew", "Emerald Dew", ProfileRingTier.BIASA, 3400, Color(0xFF10B981), "Embun zamrud meluncur"),

        // Tingkatan 3: Langka (5)
        ProfileRingSpec("cyber_neon_circuit", "Cyber Neon Circuit", ProfileRingTier.LANGKA, 2400, Color(0xFF00E5FF), "Aliran data sirkuit neon"),
        ProfileRingSpec("sakura_drift", "Sakura Drift", ProfileRingTier.LANGKA, 5200, Color(0xFFF9A8D4), "Kelopak sakura melayang"),
        ProfileRingSpec("molten_magma", "Molten Magma", ProfileRingTier.LANGKA, 3400, Color(0xFFF97316), "Lava berpendar & bara naik"),
        ProfileRingSpec("arctic_frost", "Arctic Frost", ProfileRingTier.LANGKA, 4000, Color(0xFF7DD3FC), "Pembekuan & kilau kristal es"),
        ProfileRingSpec("amethyst_prism", "Amethyst Prism", ProfileRingTier.LANGKA, 4400, Color(0xFFC084FC), "Pantulan prisma pelangi"),

        // Tingkatan 4: Epik (5)
        ProfileRingSpec("solar_eclipse", "Solar Eclipse", ProfileRingTier.EPIK, 4200, Color(0xFFFB923C), "Korona api & diamond ring"),
        ProfileRingSpec("void_lightning", "Void Lightning", ProfileRingTier.EPIK, 2200, Color(0xFFA855F7), "Sambaran petir ungu-putih"),
        ProfileRingSpec("golden_laurel_crown", "Golden Laurel Crown", ProfileRingTier.EPIK, 4600, Color(0xFFFACC15), "Daun salam & kilau permata"),
        ProfileRingSpec("bioluminescent_reef", "Bioluminescent Reef", ProfileRingTier.EPIK, 4400, Color(0xFF38BDF8), "Sulur neon & gelembung cahaya"),
        ProfileRingSpec("liquid_mercury", "Liquid Mercury", ProfileRingTier.EPIK, 3800, Color(0xFFE2E8F0), "Logam cair krom organik"),

        // Tingkatan 5: Mistik (4)
        ProfileRingSpec("nebula_singularity", "Nebula Singularity", ProfileRingTier.MISTIK, 5600, Color(0xFFEC4899), "Pusaran awan kosmik & bintang"),
        ProfileRingSpec("phoenix_ascension", "Phoenix Ascension", ProfileRingTier.MISTIK, 3800, Color(0xFFEF4444), "Sayap api mengepak & bara"),
        ProfileRingSpec("chronos_astrolabe", "Chronos Astrolabe", ProfileRingTier.MISTIK, 7200, Color(0xFFD4AF37), "Dua cincin astrolabe berlawanan"),
        ProfileRingSpec("ethereal_spirit_flame", "Ethereal Spirit Flame", ProfileRingTier.MISTIK, 3200, Color(0xFF2DD4BF), "Api spektral & kabut tipis"),

        // Tingkatan 6: Legenda (4)
        ProfileRingSpec("celestial_sovereign", "Celestial Sovereign", ProfileRingTier.LEGENDA, 4800, Color(0xFFFDE68A), "Halo 3D, sayap cahaya & emas"),
        ProfileRingSpec("sovereign_dragon_coil", "Sovereign Dragon Coil", ProfileRingTier.LEGENDA, 4400, Color(0xFFF59E0B), "Naga emas-giok & aura energi"),
        ProfileRingSpec("dimensional_rift", "Dimensional Rift", ProfileRingTier.LEGENDA, 3600, Color(0xFF93C5FD), "Pecahan kaca & distorsi warna"),
        ProfileRingSpec("apex_infinity", "Apex Infinity (The One)", ProfileRingTier.LEGENDA, 4200, Color(0xFFFBBF24), "Pita Möbius holografik & bintang"),
    )

    val DEFAULT_RING: ProfileRingSpec = ALL.first()

    private val byId: Map<String, ProfileRingSpec> = ALL.associateBy { it.id }

    fun byTier(tier: ProfileRingTier): List<ProfileRingSpec> = ALL.filter { it.tier == tier }

    /**
     * Fallback Safety: any legacy/unknown/null ring ID automatically resolves to `matte_obsidian`.
     */
    fun resolve(id: String?): ProfileRingSpec {
        if (id.isNullOrBlank()) return DEFAULT_RING
        return byId[id.trim().lowercase()] ?: DEFAULT_RING
    }
}

/**
 * Single reusable VALORA ProfileRing component for every avatar size across the app.
 *
 * - Default [innerBackground] is [Color.Transparent] so transparent PNG & WebP profile photos
 *   preserve their full alpha transparency without a forced solid circle behind them.
 * - Automatically pauses ring animation when the screen is backgrounded to save CPU/GPU.
 */
@Composable
fun ProfileRing(
    ringId: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    innerBackground: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    val spec = ProfileRingCatalog.resolve(ringId)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var isActive by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    if (animate) {
        DisposableEffect(lifecycle) {
            isActive = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val obs = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isActive = true
                    Lifecycle.Event.ON_STOP -> isActive = false
                    else -> {}
                }
            }
            lifecycle.addObserver(obs)
            onDispose { lifecycle.removeObserver(obs) }
        }
    }

    val phase: Float = if (animate && isActive) {
        val transition = rememberInfiniteTransition(label = "valora_ring_${spec.id}")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = spec.durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        value
    } else {
        0.18f
    }

    val innerGap: Dp = when {
        size >= 96.dp -> 6.dp
        size >= 56.dp -> 4.dp
        else -> 2.5.dp
    }
    val strokeDp: Dp = (size * 0.048f).coerceIn(2.2.dp, 5.2.dp)
    val insetPerSide: Dp = strokeDp + innerGap
    val avatarSize: Dp = (size - insetPerSide * 2).coerceAtLeast(16.dp)

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { clip = false },
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1 (bottom): Circular profile photo (transparent by default so PNG/WebP alpha shows cleanly)
        Box(
            modifier = Modifier
                .zIndex(0f)
                .size(avatarSize)
                .clip(CircleShape)
                .then(if (innerBackground != Color.Transparent) Modifier.background(innerBackground) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }

        // Layer 2 (middle): Overflow-visible, non-interactive ring + outer glow/particles
        Canvas(
            modifier = Modifier
                .zIndex(1f)
                .fillMaxSize()
                .graphicsLayer { clip = false },
        ) {
            val strokePx = strokeDp.toPx()
            val gapPx = innerGap.toPx()
            val avatarRadius = avatarSize.toPx() / 2f
            val ringRadius = avatarRadius + gapPx + strokePx * 0.5f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            drawValoraRing(
                ringId = spec.id,
                center = center,
                radius = ringRadius,
                strokePx = strokePx,
                phase = phase,
            )
        }
    }
}
