package com.valora.music.feature.share.studio

import android.graphics.Color
import android.text.Layout

/**
 * 5 completely independent renderer pipelines — one dedicated pipeline per lyric animation preset.
 * Switching between presets never shares mutable state, visual tricks, or configuration.
 */
enum class LyricRendererKind {
    /** Stationary: Single centered stationary line, clean Fade-In / Hold / Fade-Out with subtle contrast halo. */
    REF1_CLEAN_FADE,

    /** Word Reveal: Word-by-word progressive reveal (hidden -> soft warm-rose glow fade-in -> luminous white hold). */
    REF2_WORD_GLOW_REVEAL,

    /** Ghost Exit: Left-aligned compact block, word-by-word pop-in with vivid red active accent -> white + upward ghost fade exit. */
    REF3_WORD_ACCENT_POP,

    /** Glossy: Centered word-by-word kinetic slide/scale-in + diagonal specular glossy sheen sweep. */
    REF4_WORD_KINETIC_SHEEN,

    /** Luminous: Tight vertical aperture window + simultaneous upward slot-glide + double-pass luminous white bloom. */
    REF5_APERTURE_LUMINOUS_SCROLL,
}

enum class LyricEasing {
    CUBIC_OUT,
    CUBIC_IN_OUT,
    QUINTIC_OUT,
    QUAD_OUT,
}

/**
 * Self-contained, immutable animation configuration for a single lyric animation preset.
 * Modifying or selecting one preset can never mutate or affect the other four.
 */
data class LyricAnimationSpec(
    val id: String,
    val index: Int,
    val label: String,
    val subtitle: String,
    val rendererKind: LyricRendererKind,
    // Timeline & sync timing
    val animInDurationMs: Long,
    val animOutDurationMs: Long,
    val transitionDurationMs: Long,
    val delayMs: Long = 0L,
    val minGapBeforeNextMs: Long = 0L,
    // Easing
    val easing: LyricEasing,
    // Position, layout & transform geometry
    val preferredAlignment: Layout.Alignment,
    val positionAnchorFrac: Float = 0.50f,
    val apertureHeightFactor: Float = 0f,
    val enterShiftXFactor: Float = 0f,
    val enterShiftYFactor: Float = 0f,
    val exitShiftYFactor: Float = 0f,
    // Opacity & scale
    val activeOpacity: Float = 1.0f,
    val enterScale: Float = 1.0f,
    val activeScale: Float = 1.0f,
    // Color, accent, blur / glow & shimmer
    val textColor: Int = Color.WHITE,
    val accentColor: Int = Color.WHITE,
    val glowColor: Int = Color.WHITE,
    val glowRadiusFactor: Float = 1.0f,
    val glowAlpha: Float = 0.65f,
    val doublePassBloom: Boolean = false,
    val exitGhostBlur: Boolean = false,
    val shimmerEnabled: Boolean = false,
    // Typography & line spacing
    val letterSpacingExtra: Float = 0.008f,
    val lineSpacingMult: Float = 1.18f,
)

/**
 * Exactly 5 independent lyric animation presets:
 * Stationary, Word Reveal, Ghost Exit, Glossy, and Luminous.
 */
object LyricAnimations {

    /**
     * STATIONARY (formerly Referensi 1):
     * - Single active line (1-2 wrapped lines), centered horizontally, stationary slot.
     * - Clean opacity fade-in (200ms Cubic Ease-Out) -> solid crisp white hold -> clean fade-out (180ms Cubic Ease-In-Out).
     * - Subtle soft white contrast halo, zero word-by-word reveal, zero scrolling list,
     *   clean anti-collision dark gap (45ms) before the next line appears.
     */
    val STATIONARY = LyricAnimationSpec(
        id = "stationary",
        index = 1,
        label = "Stationary",
        subtitle = "Clean Stationary Fade · Satu Baris Halus",
        rendererKind = LyricRendererKind.REF1_CLEAN_FADE,
        animInDurationMs = 200L,
        animOutDurationMs = 180L,
        transitionDurationMs = 200L,
        delayMs = 0L,
        minGapBeforeNextMs = 45L,
        easing = LyricEasing.CUBIC_OUT,
        preferredAlignment = Layout.Alignment.ALIGN_CENTER,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 0f,
        enterShiftXFactor = 0f,
        enterShiftYFactor = 0f,
        exitShiftYFactor = 0f,
        activeOpacity = 1.0f,
        enterScale = 1.0f,
        activeScale = 1.0f,
        textColor = Color.WHITE,
        accentColor = Color.WHITE,
        glowColor = Color.WHITE,
        glowRadiusFactor = 0.72f,
        glowAlpha = 0.38f,
        doublePassBloom = false,
        exitGhostBlur = false,
        shimmerEnabled = false,
        letterSpacingExtra = 0.008f,
        lineSpacingMult = 1.16f,
    )

    /**
     * WORD REVEAL (formerly Referensi 2):
     * - Single centered line, progressive Word-by-Word reveal from completely hidden (alpha = 0).
     * - Each word fades in smoothly (220ms Cubic Ease-Out) starting with a soft warm blush/rose-white
     *   glow tint (#FFD0DC) before settling into crisp luminous pure white with soft outer bloom.
     * - Clean full-line fade-out (180ms) with anti-collision gap (40ms) before the next line.
     */
    val WORD_REVEAL = LyricAnimationSpec(
        id = "word_reveal",
        index = 2,
        label = "Word Reveal",
        subtitle = "Word-by-Word Reveal · Warm Blush ke Putih Glow",
        rendererKind = LyricRendererKind.REF2_WORD_GLOW_REVEAL,
        animInDurationMs = 220L,
        animOutDurationMs = 180L,
        transitionDurationMs = 260L,
        delayMs = 0L,
        minGapBeforeNextMs = 40L,
        easing = LyricEasing.CUBIC_OUT,
        preferredAlignment = Layout.Alignment.ALIGN_CENTER,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 0f,
        enterShiftXFactor = 0f,
        enterShiftYFactor = 0.03f,
        exitShiftYFactor = 0f,
        activeOpacity = 1.0f,
        enterScale = 0.985f,
        activeScale = 1.0f,
        textColor = Color.WHITE,
        accentColor = 0xFFFFD0DC.toInt(),
        glowColor = Color.WHITE,
        glowRadiusFactor = 1.35f,
        glowAlpha = 0.68f,
        doublePassBloom = false,
        exitGhostBlur = false,
        shimmerEnabled = false,
        letterSpacingExtra = 0.010f,
        lineSpacingMult = 1.18f,
    )

    /**
     * GHOST EXIT (formerly Referensi 3):
     * - Left-aligned compact multi-line block (1-3 wrapped lines of current phrase).
     * - Word-by-Word progressive pop-in from hidden: each newly spoken word lights up in vivid
     *   luminous coral-red (#FF4554) with a red glow halo, then settles to crisp pure white as the
     *   next word enters.
     * - At phrase end, the block dissolves cleanly upward with a soft ghost-blur fade-out (210ms).
     */
    val GHOST_EXIT = LyricAnimationSpec(
        id = "ghost_exit",
        index = 3,
        label = "Ghost Exit",
        subtitle = "Word Pop-In · Aksen Merah Aktif & Ghost Exit",
        rendererKind = LyricRendererKind.REF3_WORD_ACCENT_POP,
        animInDurationMs = 135L,
        animOutDurationMs = 210L,
        transitionDurationMs = 160L,
        delayMs = 0L,
        minGapBeforeNextMs = 35L,
        easing = LyricEasing.QUAD_OUT,
        preferredAlignment = Layout.Alignment.ALIGN_NORMAL,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 0f,
        enterShiftXFactor = 0f,
        enterShiftYFactor = 0.04f,
        exitShiftYFactor = -0.34f,
        activeOpacity = 1.0f,
        enterScale = 0.94f,
        activeScale = 1.0f,
        textColor = Color.WHITE,
        accentColor = 0xFFFF4554.toInt(),
        glowColor = 0xFFFF384B.toInt(),
        glowRadiusFactor = 1.45f,
        glowAlpha = 0.78f,
        doublePassBloom = false,
        exitGhostBlur = true,
        shimmerEnabled = false,
        letterSpacingExtra = 0.006f,
        lineSpacingMult = 1.14f,
    )

    /**
     * GLOSSY (formerly Referensi 4):
     * - Centered 1-3 wrapped lines of bold display text.
     * - Word-by-Word kinetic entrance from hidden: snappy horizontal slide-in (-0.14em -> 0) + subtle
     *   scale-in (0.91 -> 1.0) + smooth opacity fade-in (150ms Cubic Ease-Out).
     * - Specular diagonal glossy shimmer/sheen sweep passes across the revealed text during hold,
     *   then fades out cleanly (170ms) before the next phrase.
     */
    val GLOSSY = LyricAnimationSpec(
        id = "glossy",
        index = 4,
        label = "Glossy",
        subtitle = "Kinetic Word Slide · Kilau Glossy Shimmer",
        rendererKind = LyricRendererKind.REF4_WORD_KINETIC_SHEEN,
        animInDurationMs = 150L,
        animOutDurationMs = 170L,
        transitionDurationMs = 180L,
        delayMs = 0L,
        minGapBeforeNextMs = 35L,
        easing = LyricEasing.CUBIC_OUT,
        preferredAlignment = Layout.Alignment.ALIGN_CENTER,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 0f,
        enterShiftXFactor = -0.14f,
        enterShiftYFactor = 0f,
        exitShiftYFactor = 0f,
        activeOpacity = 1.0f,
        enterScale = 0.91f,
        activeScale = 1.0f,
        textColor = Color.WHITE,
        accentColor = 0xFFFFFFFF.toInt(),
        glowColor = Color.WHITE,
        glowRadiusFactor = 0.95f,
        glowAlpha = 0.52f,
        doublePassBloom = false,
        exitGhostBlur = false,
        shimmerEnabled = true,
        letterSpacingExtra = 0.010f,
        lineSpacingMult = 1.16f,
    )

    /**
     * LUMINOUS (formerly Referensi 5):
     * - Tight vertical aperture window (~2.30x line height) with soft vertical top/bottom alpha mask.
     * - Only the centered active line is visible at rest; on each transition (380ms Quintic Ease-Out),
     *   the outgoing line glides UP out through the top fade edge while the incoming line glides UP
     *   from the bottom fade edge simultaneously.
     * - Crisp pure white text with radiant double-pass luminous white outer halo bloom.
     */
    val LUMINOUS = LyricAnimationSpec(
        id = "luminous",
        index = 5,
        label = "Luminous",
        subtitle = "Aperture Scroll · Luminous White Bloom",
        rendererKind = LyricRendererKind.REF5_APERTURE_LUMINOUS_SCROLL,
        animInDurationMs = 380L,
        animOutDurationMs = 380L,
        transitionDurationMs = 380L,
        delayMs = 0L,
        minGapBeforeNextMs = 0L,
        easing = LyricEasing.QUINTIC_OUT,
        preferredAlignment = Layout.Alignment.ALIGN_CENTER,
        positionAnchorFrac = 0.50f,
        apertureHeightFactor = 2.30f,
        enterShiftXFactor = 0f,
        enterShiftYFactor = 1.05f,
        exitShiftYFactor = -1.05f,
        activeOpacity = 1.0f,
        enterScale = 1.0f,
        activeScale = 1.0f,
        textColor = Color.WHITE,
        accentColor = Color.WHITE,
        glowColor = Color.WHITE,
        glowRadiusFactor = 2.25f,
        glowAlpha = 0.88f,
        doublePassBloom = true,
        exitGhostBlur = false,
        shimmerEnabled = false,
        letterSpacingExtra = 0.012f,
        lineSpacingMult = 1.18f,
    )

    val all: List<LyricAnimationSpec> = listOf(
        STATIONARY,
        WORD_REVEAL,
        GHOST_EXIT,
        GLOSSY,
        LUMINOUS,
    )

    val default: LyricAnimationSpec = STATIONARY

    fun byId(id: String?): LyricAnimationSpec = when (id) {
        STATIONARY.id, "ref_1", "fade" -> STATIONARY
        WORD_REVEAL.id, "ref_2", "word", "karaoke", "iphone_01" -> WORD_REVEAL
        GHOST_EXIT.id, "ref_3" -> GHOST_EXIT
        GLOSSY.id, "ref_4" -> GLOSSY
        LUMINOUS.id, "ref_5" -> LUMINOUS
        else -> STATIONARY
    }
}
