package com.valora.music.feature.share.studio

import android.graphics.Color

/**
 * Independent renderer pipeline for each of the 3 reference animations.
 * None of the three pipelines share visual tricks or bleed configuration into another.
 */
enum class LyricRendererKind {
    /** Karaoke: Multi-line critically-damped scroll + 20ms cascade + soft DST_OUT karaoke sweep. */
    REF1_APPLE_SWEEP_LIST,

    /** Fade: Single-slot stationary clean fade-in -> solid crisp white hold -> clean fade-out. */
    REF2_CLEAN_SINGLE_FADE,

    /** Luminous: Tight vertical aperture window + simultaneous upward slot-glide + luminous white bloom. */
    REF3_GLOW_APERTURE_SCROLL,
}

enum class LyricEasing {
    CRITICALLY_DAMPED,
    CUBIC_OUT,
    CUBIC_IN_OUT,
    QUINTIC_OUT,
}

/**
 * Self-contained, immutable animation configuration for a single reference preset.
 * Changing or selecting one reference can never mutate or contaminate the other two.
 */
data class LyricAnimationSpec(
    val id: String,
    val index: Int,
    val label: String,
    val subtitle: String,
    val rendererKind: LyricRendererKind,
    // Timeline & transition timing
    val animInDurationMs: Long,
    val animOutDurationMs: Long,
    val transitionDurationMs: Long,
    val delayMs: Long = 0L,
    val minGapBeforeNextMs: Long = 0L,
    // Easing & scroll physics
    val easing: LyricEasing,
    val omega: Float = 9.0f,
    val waveDelayMs: Float = 0f,
    val edgeWidthFactor: Float = 0.56f,
    // Position & aperture geometry
    val positionAnchorFrac: Float = 0.30f,
    val apertureHeightFactor: Float = 0f,
    val enterShiftYFactor: Float = 0f,
    // Opacity & scale
    val activeOpacity: Float = 1.0f,
    val unsungOpacity: Float = 0.40f,
    val inactiveBaseOpacity: Float = 0.56f,
    val inactiveStepOpacity: Float = 0.09f,
    val inactiveMinOpacity: Float = 0.18f,
    val activeScale: Float = 1.0f,
    val inactiveScale: Float = 0.94f,
    // Color, glow / bloom & shadow
    val textColor: Int = Color.WHITE,
    val glowColor: Int = Color.BLACK,
    val glowRadiusFactor: Float = 1.0f,
    val glowAlpha: Float = 0.68f,
    val doublePassBloom: Boolean = false,
    // Typography & line spacing
    val letterSpacingExtra: Float = 0.006f,
    val lineSpacingMult: Float = 1.18f,
)

/**
 * Exactly 3 independent lyric animation presets replicating Karaoke, 2, and 3.
 */
object LyricAnimations {

    /**
     * KARAOKE (Karaoke — VALORA / Apple Music BetterLyrics):
     * - Multi-line vertical list with soft top (13%) and bottom (86%) viewport fade.
     * - Critically-damped scroll glide (omega = 9.0) with 20ms cascade wave on upcoming lines.
     * - Left-to-right soft DST_OUT karaoke sweep (edge = 0.56 * textSize) synced to word timestamps.
     * - Inactive lines gently scaled (0.94) and dimmed (0.56 -> 0.18).
     */
    val KARAOKE = LyricAnimationSpec(
        id = "karaoke",
        index = 1,
        label = "Karaoke",
        subtitle = "Multi-baris · Karaoke Sweep & Glide",
        rendererKind = LyricRendererKind.REF1_APPLE_SWEEP_LIST,
        animInDurationMs = 260L,
        animOutDurationMs = 260L,
        transitionDurationMs = 260L,
        delayMs = 0L,
        minGapBeforeNextMs = 0L,
        easing = LyricEasing.CRITICALLY_DAMPED,
        omega = 9.0f,
        waveDelayMs = 20f,
        edgeWidthFactor = 0.56f,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 0f,
        enterShiftYFactor = 0f,
        activeOpacity = 1.0f,
        unsungOpacity = 0.40f,
        inactiveBaseOpacity = 0.56f,
        inactiveStepOpacity = 0.09f,
        inactiveMinOpacity = 0.18f,
        activeScale = 1.0f,
        inactiveScale = 0.94f,
        textColor = Color.WHITE,
        glowColor = Color.BLACK,
        glowRadiusFactor = 1.0f,
        glowAlpha = 0.68f,
        doublePassBloom = false,
        letterSpacingExtra = 0.006f,
        lineSpacingMult = 1.18f,
    )

    /**
     * FADE (Fade — Clean Single-Slot Editorial Fade):
     * - Displays ONLY the current active lyric line in a fixed stationary slot (no stacked lines).
     * - Smooth opacity fade-in (220ms, Cubic Ease-Out) with imperceptible micro-settle.
     * - Rock-solid crisp pure white hold (alpha = 1.0, scale = 1.0, zero glow, zero sweep).
     * - Clean opacity fade-out (200ms, Cubic Ease-In-Out) finishing before the next line starts
     *   (zero overlap / zero collision).
     */
    val FADE = LyricAnimationSpec(
        id = "fade",
        index = 2,
        label = "Fade",
        subtitle = "Satu Baris · Clean Fade In/Out",
        rendererKind = LyricRendererKind.REF2_CLEAN_SINGLE_FADE,
        animInDurationMs = 220L,
        animOutDurationMs = 200L,
        transitionDurationMs = 220L,
        delayMs = 0L,
        minGapBeforeNextMs = 45L,
        easing = LyricEasing.CUBIC_OUT,
        omega = 0f,
        waveDelayMs = 0f,
        edgeWidthFactor = 0f,
        positionAnchorFrac = 0.46f,
        apertureHeightFactor = 0f,
        enterShiftYFactor = 0.05f,
        activeOpacity = 1.0f,
        unsungOpacity = 0f,
        inactiveBaseOpacity = 0f,
        inactiveStepOpacity = 0f,
        inactiveMinOpacity = 0f,
        activeScale = 1.0f,
        inactiveScale = 1.0f,
        textColor = Color.WHITE,
        glowColor = Color.BLACK,
        glowRadiusFactor = 0.55f,
        glowAlpha = 0.48f,
        doublePassBloom = false,
        letterSpacingExtra = 0.008f,
        lineSpacingMult = 1.16f,
    )

    /**
     * LUMINOUS (Luminous — Tight Aperture Vertical Scroll + Luminous White Glow):
     * - Tight vertical aperture window (~2.25x line height) with soft vertical top/bottom alpha mask.
     * - Only the centered active line is visible at rest; on each transition (~380ms Quintic Ease-Out),
     *   the outgoing line glides UP out through the top fade edge while the incoming line glides UP
     *   from the bottom fade edge simultaneously.
     * - Crisp uniform white text with a radiant double-pass white outer halo glow (no karaoke sweep).
     */
    val LUMINOUS = LyricAnimationSpec(
        id = "luminous",
        index = 3,
        label = "Luminous",
        subtitle = "Aperture Scroll · Luminous White Glow",
        rendererKind = LyricRendererKind.REF3_GLOW_APERTURE_SCROLL,
        animInDurationMs = 380L,
        animOutDurationMs = 380L,
        transitionDurationMs = 380L,
        delayMs = 0L,
        minGapBeforeNextMs = 0L,
        easing = LyricEasing.QUINTIC_OUT,
        omega = 0f,
        waveDelayMs = 0f,
        edgeWidthFactor = 0f,
        positionAnchorFrac = 0.48f,
        apertureHeightFactor = 2.30f,
        enterShiftYFactor = 1.05f,
        activeOpacity = 1.0f,
        unsungOpacity = 0f,
        inactiveBaseOpacity = 0f,
        inactiveStepOpacity = 0f,
        inactiveMinOpacity = 0f,
        activeScale = 1.0f,
        inactiveScale = 1.0f,
        textColor = Color.WHITE,
        glowColor = Color.WHITE,
        glowRadiusFactor = 2.25f,
        glowAlpha = 0.88f,
        doublePassBloom = true,
        letterSpacingExtra = 0.012f,
        lineSpacingMult = 1.18f,
    )

    val all: List<LyricAnimationSpec> = listOf(KARAOKE, FADE, LUMINOUS)

    val default: LyricAnimationSpec = KARAOKE

    fun byId(id: String?): LyricAnimationSpec = when (id) {
        KARAOKE.id, "ref_1", "iphone_01" -> KARAOKE
        FADE.id, "ref_2" -> FADE
        LUMINOUS.id, "ref_3" -> LUMINOUS
        else -> KARAOKE
    }
}
