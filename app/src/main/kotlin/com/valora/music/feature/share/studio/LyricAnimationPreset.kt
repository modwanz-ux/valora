package com.valora.music.feature.share.studio

import android.graphics.Color

enum class LyricAnimCategory(val label: String) {
    IPHONE("Gaya iPhone"),
    PREMIUM("Premium"),
}

enum class LyricMotionMode {
    /** Exact VALORA Reference 1 / Apple Music critically-damped glide + 20 ms wave. */
    APPLE_GLIDE,
    /** Springy slight bounce settle on line arrival. */
    ELASTIC_GLIDE,
    /** Ultra-gentle floating glide with subtle vertical breath. */
    SILK_FLOAT,
    /** Crisp fast critically-damped glide (OMEGA = 13.5). */
    SNAP_GLIDE,
    /** Spotlight cinema crossfade with subtle upward lift. */
    CINEMA_FADE,
    /** Active line glides horizontally from right into position. */
    SLIDE_LEFT,
    /** Active line glides horizontally from left into position. */
    SLIDE_RIGHT,
    /** Smooth focal zoom-in on active line. */
    ZOOM_FOCUS,
    /** Rhythmic soft beat bounce during active line. */
    BEAT_BOUNCE,
    /** Crisp hard-edge progressive character sweep. */
    TYPE_REVEAL,
    /** Gentle liquid horizontal sway on active line. */
    WAVE_SWING,
    /** Clean vertical curtain reveal from bottom to top. */
    CURTAIN_RISE,
}

data class LyricAnimationSpec(
    val id: String,
    val index: Int,
    val label: String,
    val category: LyricAnimCategory,
    val motionMode: LyricMotionMode = LyricMotionMode.APPLE_GLIDE,
    val omega: Float = 9.0f,
    val waveDelayMs: Float = 20f,
    val edgeWidthFactor: Float = 0.56f,
    val unsungAlpha: Float = 0.40f,
    val inactiveBaseAlpha: Float = 0.56f,
    val inactiveStepAlpha: Float = 0.09f,
    val inactiveMinAlpha: Float = 0.18f,
    val inactiveScale: Float = 0.94f,
    val activeScaleBoost: Float = 0.0f,
    val sungColor: Int = Color.WHITE,
    val unsungColor: Int = Color.WHITE,
    val glowColor: Int = Color.BLACK,
    val glowRadiusFactor: Float = 1.0f,
    val glowAlpha: Float = 0.68f,
    val accentBar: Boolean = false,
    val shimmer: Boolean = false,
    val letterSpacingExtra: Float = 0.006f,
    val lineSpacingMult: Float = 1.18f,
    val singleFocus: Boolean = false,
)

/**
 * 100 curated lyric animation presets for Music to Video:
 * - 50 Gaya iPhone (IDs iphone_01..iphone_50): Apple Music / VALORA Reference 1 sweep & scroll family.
 * - 50 Premium (IDs premium_01..premium_50): Neon, Cinematic, Kinetic, Luxury & Stage styles.
 */
object LyricAnimations {

    val all: List<LyricAnimationSpec> = listOf(
        // =========================================================================
        // 50 GAYA IPHONE (1..50) — Apple Music / Reference 1 Sweep & Glide Family
        // =========================================================================
        LyricAnimationSpec("iphone_01", 1, "Apple Music Klasik", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, edgeWidthFactor = 0.56f),
        LyricAnimationSpec("iphone_02", 2, "iOS 18 Liquid Sweep", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.2f, waveDelayMs = 24f, edgeWidthFactor = 0.84f, activeScaleBoost = 0.015f),
        LyricAnimationSpec("iphone_03", 3, "iOS 17 Soft Feather", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 22f, edgeWidthFactor = 0.72f, unsungAlpha = 0.36f),
        LyricAnimationSpec("iphone_04", 4, "iPhone ProMotion", LyricAnimCategory.IPHONE, LyricMotionMode.SNAP_GLIDE, omega = 13.0f, waveDelayMs = 14f, edgeWidthFactor = 0.48f),
        LyricAnimationSpec("iphone_05", 5, "Apple Sing Karaoke", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.5f, waveDelayMs = 18f, edgeWidthFactor = 0.60f, activeScaleBoost = 0.03f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.35f, glowAlpha = 0.42f),
        LyricAnimationSpec("iphone_06", 6, "Dynamic Spring", LyricAnimCategory.IPHONE, LyricMotionMode.ELASTIC_GLIDE, omega = 9.2f, waveDelayMs = 20f, edgeWidthFactor = 0.58f, activeScaleBoost = 0.02f),
        LyricAnimationSpec("iphone_07", 7, "iOS Silk Float", LyricAnimCategory.IPHONE, LyricMotionMode.SILK_FLOAT, omega = 7.4f, waveDelayMs = 26f, edgeWidthFactor = 0.78f, unsungAlpha = 0.34f),
        LyricAnimationSpec("iphone_08", 8, "Cupertino Focus", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, inactiveBaseAlpha = 0.42f, inactiveMinAlpha = 0.12f, inactiveScale = 0.91f),
        LyricAnimationSpec("iphone_09", 9, "Airy Minimal", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.5f, waveDelayMs = 24f, lineSpacingMult = 1.28f, letterSpacingExtra = 0.014f),
        LyricAnimationSpec("iphone_10", 10, "Compact Studio", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 10.2f, waveDelayMs = 15f, lineSpacingMult = 1.12f, inactiveScale = 0.95f),
        LyricAnimationSpec("iphone_11", 11, "iOS Deep Wave", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 7.8f, waveDelayMs = 34f, edgeWidthFactor = 0.64f),
        LyricAnimationSpec("iphone_12", 12, "Crisp Retina", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 10.5f, waveDelayMs = 16f, edgeWidthFactor = 0.30f, unsungAlpha = 0.44f),
        LyricAnimationSpec("iphone_13", 13, "iOS Soft Halo", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.6f, waveDelayMs = 22f, glowColor = 0xFFE2F1FF.toInt(), glowRadiusFactor = 1.45f, glowAlpha = 0.45f),
        LyricAnimationSpec("iphone_14", 14, "Apple Warm Cream", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 20f, sungColor = 0xFFFFF5E4.toInt(), unsungColor = 0xFFFFE9C7.toInt()),
        LyricAnimationSpec("iphone_15", 15, "Apple Ice Blue", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.2f, waveDelayMs = 20f, sungColor = 0xFFE6F4FF.toInt(), unsungColor = 0xFFB8DCFF.toInt(), glowColor = 0xFF60A5FA.toInt(), glowAlpha = 0.42f),
        LyricAnimationSpec("iphone_16", 16, "iPhone Rose Mist", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.6f, waveDelayMs = 22f, sungColor = 0xFFFFEBF2.toInt(), unsungColor = 0xFFFFC2D9.toInt(), glowColor = 0xFFF472B6.toInt(), glowAlpha = 0.38f),
        LyricAnimationSpec("iphone_17", 17, "iPhone Mint Dew", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, sungColor = 0xFFE8FFF5.toInt(), unsungColor = 0xFFA7F3D0.toInt(), glowColor = 0xFF34D399.toInt(), glowAlpha = 0.36f),
        LyricAnimationSpec("iphone_18", 18, "iPhone Lavender", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.6f, waveDelayMs = 22f, sungColor = 0xFFF3ECFF.toInt(), unsungColor = 0xFFD8B4FE.toInt(), glowColor = 0xFFA78BFA.toInt(), glowAlpha = 0.40f),
        LyricAnimationSpec("iphone_19", 19, "iOS Pure Ghost", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, unsungAlpha = 0.28f, inactiveBaseAlpha = 0.36f, inactiveMinAlpha = 0.10f),
        LyricAnimationSpec("iphone_20", 20, "iOS Bold Presence", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.4f, waveDelayMs = 18f, activeScaleBoost = 0.045f, inactiveScale = 0.90f),
        LyricAnimationSpec("iphone_21", 21, "Apple Elastic Pop", LyricAnimCategory.IPHONE, LyricMotionMode.ELASTIC_GLIDE, omega = 10.5f, waveDelayMs = 16f, activeScaleBoost = 0.035f, edgeWidthFactor = 0.50f),
        LyricAnimationSpec("iphone_22", 22, "iOS Gentle Breath", LyricAnimCategory.IPHONE, LyricMotionMode.SILK_FLOAT, omega = 7.0f, waveDelayMs = 28f, edgeWidthFactor = 0.82f, activeScaleBoost = 0.015f),
        LyricAnimationSpec("iphone_23", 23, "iPhone Night Shift", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.5f, waveDelayMs = 22f, sungColor = 0xFFFFE8C8.toInt(), unsungColor = 0xFFD6B98C.toInt(), unsungAlpha = 0.36f),
        LyricAnimationSpec("iphone_24", 24, "iPhone Midnight", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 22f, sungColor = 0xFFDCEBFF.toInt(), unsungColor = 0xFF93C5FD.toInt(), inactiveBaseAlpha = 0.46f),
        LyricAnimationSpec("iphone_25", 25, "Apple Zero Lag", LyricAnimCategory.IPHONE, LyricMotionMode.SNAP_GLIDE, omega = 15.0f, waveDelayMs = 8f, edgeWidthFactor = 0.42f),
        LyricAnimationSpec("iphone_26", 26, "iOS Soft Cascade", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 7.5f, waveDelayMs = 38f, edgeWidthFactor = 0.68f, inactiveScale = 0.93f),
        LyricAnimationSpec("iphone_27", 27, "Apple Glass Ink", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, edgeWidthFactor = 0.88f, shimmer = true, unsungAlpha = 0.34f),
        LyricAnimationSpec("iphone_28", 28, "iPhone Velvet Glide", LyricAnimCategory.IPHONE, LyricMotionMode.SILK_FLOAT, omega = 6.8f, waveDelayMs = 26f, edgeWidthFactor = 0.74f, inactiveBaseAlpha = 0.48f),
        LyricAnimationSpec("iphone_29", 29, "iOS Beat Sync", LyricAnimCategory.IPHONE, LyricMotionMode.BEAT_BOUNCE, omega = 9.6f, waveDelayMs = 18f, edgeWidthFactor = 0.54f, activeScaleBoost = 0.025f),
        LyricAnimationSpec("iphone_30", 30, "Apple Zoom Focus", LyricAnimCategory.IPHONE, LyricMotionMode.ZOOM_FOCUS, omega = 9.0f, waveDelayMs = 20f, edgeWidthFactor = 0.58f, inactiveScale = 0.90f),
        LyricAnimationSpec("iphone_31", 31, "iOS Slide Whisper", LyricAnimCategory.IPHONE, LyricMotionMode.SLIDE_LEFT, omega = 9.2f, waveDelayMs = 20f, edgeWidthFactor = 0.60f),
        LyricAnimationSpec("iphone_32", 32, "iOS Slide Drift", LyricAnimCategory.IPHONE, LyricMotionMode.SLIDE_RIGHT, omega = 9.2f, waveDelayMs = 20f, edgeWidthFactor = 0.60f),
        LyricAnimationSpec("iphone_33", 33, "Apple Wave Sway", LyricAnimCategory.IPHONE, LyricMotionMode.WAVE_SWING, omega = 8.4f, waveDelayMs = 24f, edgeWidthFactor = 0.66f),
        LyricAnimationSpec("iphone_34", 34, "iPhone Soft Curtain", LyricAnimCategory.IPHONE, LyricMotionMode.CURTAIN_RISE, omega = 9.0f, waveDelayMs = 20f, edgeWidthFactor = 0.56f),
        LyricAnimationSpec("iphone_35", 35, "iOS Studio Mono", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.8f, waveDelayMs = 16f, unsungAlpha = 0.50f, inactiveBaseAlpha = 0.62f, inactiveMinAlpha = 0.24f),
        LyricAnimationSpec("iphone_36", 36, "Apple Deep Focus", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, singleFocus = true, activeScaleBoost = 0.03f),
        LyricAnimationSpec("iphone_37", 37, "iPhone Cloud Nine", LyricAnimCategory.IPHONE, LyricMotionMode.SILK_FLOAT, omega = 7.2f, waveDelayMs = 30f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.36f),
        LyricAnimationSpec("iphone_38", 38, "iOS Silver Sheen", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, sungColor = 0xFFF1F5F9.toInt(), shimmer = true),
        LyricAnimationSpec("iphone_39", 39, "Apple Peach Glow", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 22f, sungColor = 0xFFFFEFE6.toInt(), unsungColor = 0xFFFED7AA.toInt(), glowColor = 0xFFFB923C.toInt(), glowAlpha = 0.36f),
        LyricAnimationSpec("iphone_40", 40, "Apple Sky Breeze", LyricAnimCategory.IPHONE, LyricMotionMode.SILK_FLOAT, omega = 8.0f, waveDelayMs = 24f, sungColor = 0xFFE0F2FE.toInt(), unsungColor = 0xFF7DD3FC.toInt(), glowColor = 0xFF38BDF8.toInt(), glowAlpha = 0.38f),
        LyricAnimationSpec("iphone_41", 41, "iOS Crisp Karaoke", LyricAnimCategory.IPHONE, LyricMotionMode.TYPE_REVEAL, omega = 10.0f, waveDelayMs = 16f, edgeWidthFactor = 0.14f, unsungAlpha = 0.38f),
        LyricAnimationSpec("iphone_42", 42, "iPhone Soft Bounce", LyricAnimCategory.IPHONE, LyricMotionMode.ELASTIC_GLIDE, omega = 8.4f, waveDelayMs = 24f, edgeWidthFactor = 0.68f, activeScaleBoost = 0.025f),
        LyricAnimationSpec("iphone_43", 43, "Apple Cinema Glide", LyricAnimCategory.IPHONE, LyricMotionMode.CINEMA_FADE, omega = 8.2f, waveDelayMs = 24f, edgeWidthFactor = 0.72f),
        LyricAnimationSpec("iphone_44", 44, "iOS Wide Tracking", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 20f, letterSpacingExtra = 0.024f, edgeWidthFactor = 0.62f),
        LyricAnimationSpec("iphone_45", 45, "iPhone Ultra Soft", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 7.6f, waveDelayMs = 26f, edgeWidthFactor = 0.96f, unsungAlpha = 0.32f),
        LyricAnimationSpec("iphone_46", 46, "Apple Spotlight", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, waveDelayMs = 20f, accentBar = true, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.25f, glowAlpha = 0.35f),
        LyricAnimationSpec("iphone_47", 47, "iOS Pulse Glow", LyricAnimCategory.IPHONE, LyricMotionMode.BEAT_BOUNCE, omega = 9.0f, waveDelayMs = 20f, glowColor = 0xFFE0E7FF.toInt(), glowRadiusFactor = 1.4f, glowAlpha = 0.44f),
        LyricAnimationSpec("iphone_48", 48, "iPhone Gold Dust", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.6f, waveDelayMs = 22f, sungColor = 0xFFFFF8DC.toInt(), unsungColor = 0xFFFDE68A.toInt(), shimmer = true),
        LyricAnimationSpec("iphone_49", 49, "Apple Fluid Wave", LyricAnimCategory.IPHONE, LyricMotionMode.WAVE_SWING, omega = 8.8f, waveDelayMs = 28f, edgeWidthFactor = 0.74f, activeScaleBoost = 0.02f),
        LyricAnimationSpec("iphone_50", 50, "iOS Master Edition", LyricAnimCategory.IPHONE, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 22f, edgeWidthFactor = 0.66f, activeScaleBoost = 0.02f, shimmer = true, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.3f, glowAlpha = 0.36f),

        // =========================================================================
        // 50 VERSI PREMIUM (51..100) — Neon, Cinematic, Kinetic, Luxury & Stage
        // =========================================================================
        // Neon & Glow (51..60)
        LyricAnimationSpec("premium_01", 51, "Neon Cyber Cyan", LyricAnimCategory.PREMIUM, LyricMotionMode.SNAP_GLIDE, omega = 12.0f, sungColor = 0xFF67E8F9.toInt(), unsungColor = 0xFF22D3EE.toInt(), glowColor = 0xFF06B6D4.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.85f, accentBar = true),
        LyricAnimationSpec("premium_02", 52, "Magenta Pulse", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 10.5f, sungColor = 0xFFF9A8D4.toInt(), unsungColor = 0xFFF472B6.toInt(), glowColor = 0xFFEC4899.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.82f, activeScaleBoost = 0.03f),
        LyricAnimationSpec("premium_03", 53, "Electric Violet", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 9.5f, sungColor = 0xFFDDD6FE.toInt(), unsungColor = 0xFFA78BFA.toInt(), glowColor = 0xFF8B5CF6.toInt(), glowRadiusFactor = 1.90f, glowAlpha = 0.85f, shimmer = true),
        LyricAnimationSpec("premium_04", 54, "Laser Scanline", LyricAnimCategory.PREMIUM, LyricMotionMode.TYPE_REVEAL, omega = 13.5f, edgeWidthFactor = 0.16f, sungColor = 0xFF38BDF8.toInt(), unsungColor = 0xFF94A3B8.toInt(), glowColor = 0xFF0EA5E9.toInt(), glowRadiusFactor = 1.75f, glowAlpha = 0.85f, accentBar = true),
        LyricAnimationSpec("premium_05", 55, "Plasma Gold", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 9.0f, sungColor = 0xFFFDE68A.toInt(), unsungColor = 0xFFF59E0B.toInt(), glowColor = 0xFFF59E0B.toInt(), glowRadiusFactor = 1.80f, glowAlpha = 0.78f, shimmer = true),
        LyricAnimationSpec("premium_06", 56, "Emerald Matrix", LyricAnimCategory.PREMIUM, LyricMotionMode.TYPE_REVEAL, omega = 12.5f, edgeWidthFactor = 0.22f, sungColor = 0xFF6EE7B7.toInt(), unsungColor = 0xFF10B981.toInt(), glowColor = 0xFF10B981.toInt(), glowRadiusFactor = 1.75f, glowAlpha = 0.80f),
        LyricAnimationSpec("premium_07", 57, "Solar Flare", LyricAnimCategory.PREMIUM, LyricMotionMode.ZOOM_FOCUS, omega = 9.2f, sungColor = 0xFFFED7AA.toInt(), unsungColor = 0xFFFB923C.toInt(), glowColor = 0xFFEA580C.toInt(), glowRadiusFactor = 1.95f, glowAlpha = 0.82f, activeScaleBoost = 0.04f),
        LyricAnimationSpec("premium_08", 58, "Arctic Neon", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 8.0f, sungColor = 0xFFE0F2FE.toInt(), unsungColor = 0xFF38BDF8.toInt(), glowColor = 0xFF0284C7.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.78f, shimmer = true),
        LyricAnimationSpec("premium_09", 59, "Crimson Ember", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 9.8f, sungColor = 0xFFFECACA.toInt(), unsungColor = 0xFFF87171.toInt(), glowColor = 0xFFEF4444.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.82f),
        LyricAnimationSpec("premium_10", 60, "Moonlight Mist", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.2f, sungColor = 0xFFF8FAFC.toInt(), unsungColor = 0xFFCBD5E1.toInt(), glowColor = 0xFF93C5FD.toInt(), glowRadiusFactor = 2.0f, glowAlpha = 0.62f, edgeWidthFactor = 0.88f),

        // Cinematic & Editorial (61..70)
        LyricAnimationSpec("premium_11", 61, "Cinematic Crossfade", LyricAnimCategory.PREMIUM, LyricMotionMode.CINEMA_FADE, omega = 7.6f, singleFocus = true, edgeWidthFactor = 0.76f, activeScaleBoost = 0.025f),
        LyricAnimationSpec("premium_12", 62, "IMAX Rise", LyricAnimCategory.PREMIUM, LyricMotionMode.CURTAIN_RISE, omega = 7.8f, singleFocus = true, letterSpacingExtra = 0.022f, activeScaleBoost = 0.03f),
        LyricAnimationSpec("premium_13", 63, "Film Credits", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 6.5f, waveDelayMs = 30f, letterSpacingExtra = 0.028f, unsungAlpha = 0.45f),
        LyricAnimationSpec("premium_14", 64, "Director Cut", LyricAnimCategory.PREMIUM, LyricMotionMode.CINEMA_FADE, omega = 8.4f, singleFocus = true, accentBar = true, sungColor = 0xFFFFFBEB.toInt()),
        LyricAnimationSpec("premium_15", 65, "Typewriter Pro", LyricAnimCategory.PREMIUM, LyricMotionMode.TYPE_REVEAL, omega = 11.0f, edgeWidthFactor = 0.08f, unsungAlpha = 0.22f, singleFocus = true),
        LyricAnimationSpec("premium_16", 66, "Editorial Slide L", LyricAnimCategory.PREMIUM, LyricMotionMode.SLIDE_LEFT, omega = 9.5f, accentBar = true, inactiveBaseAlpha = 0.44f),
        LyricAnimationSpec("premium_17", 67, "Editorial Slide R", LyricAnimCategory.PREMIUM, LyricMotionMode.SLIDE_RIGHT, omega = 9.5f, accentBar = true, inactiveBaseAlpha = 0.44f),
        LyricAnimationSpec("premium_18", 68, "Cinema Zoom In", LyricAnimCategory.PREMIUM, LyricMotionMode.ZOOM_FOCUS, omega = 8.6f, singleFocus = true, activeScaleBoost = 0.055f),
        LyricAnimationSpec("premium_19", 69, "Noir Contrast", LyricAnimCategory.PREMIUM, LyricMotionMode.SNAP_GLIDE, omega = 13.0f, singleFocus = true, unsungAlpha = 0.20f, edgeWidthFactor = 0.35f),
        LyricAnimationSpec("premium_20", 70, "Curtain Drama", LyricAnimCategory.PREMIUM, LyricMotionMode.CURTAIN_RISE, omega = 8.4f, edgeWidthFactor = 0.64f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.4f, glowAlpha = 0.42f),

        // Kinetic & Rhythm (71..80)
        LyricAnimationSpec("premium_21", 71, "Kinetic Pop", LyricAnimCategory.PREMIUM, LyricMotionMode.ELASTIC_GLIDE, omega = 11.0f, activeScaleBoost = 0.05f, inactiveScale = 0.88f),
        LyricAnimationSpec("premium_22", 72, "Bass Thump", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 12.0f, activeScaleBoost = 0.055f, edgeWidthFactor = 0.40f),
        LyricAnimationSpec("premium_23", 73, "Elastic Spring Pro", LyricAnimCategory.PREMIUM, LyricMotionMode.ELASTIC_GLIDE, omega = 9.0f, waveDelayMs = 26f, activeScaleBoost = 0.04f, shimmer = true),
        LyricAnimationSpec("premium_24", 74, "Ocean Wave", LyricAnimCategory.PREMIUM, LyricMotionMode.WAVE_SWING, omega = 7.4f, waveDelayMs = 34f, edgeWidthFactor = 0.78f, sungColor = 0xFFE0F2FE.toInt()),
        LyricAnimationSpec("premium_25", 75, "Heartbeat Pulse", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 9.4f, sungColor = 0xFFFFE4E6.toInt(), glowColor = 0xFFFB7185.toInt(), glowRadiusFactor = 1.55f, glowAlpha = 0.58f),
        LyricAnimationSpec("premium_26", 76, "Hyper Snap", LyricAnimCategory.PREMIUM, LyricMotionMode.SNAP_GLIDE, omega = 16.0f, waveDelayMs = 6f, edgeWidthFactor = 0.25f, activeScaleBoost = 0.03f),
        LyricAnimationSpec("premium_27", 77, "Pendulum Sway", LyricAnimCategory.PREMIUM, LyricMotionMode.WAVE_SWING, omega = 8.0f, waveDelayMs = 28f, activeScaleBoost = 0.025f),
        LyricAnimationSpec("premium_28", 78, "Kinetic Slide", LyricAnimCategory.PREMIUM, LyricMotionMode.SLIDE_LEFT, omega = 11.5f, activeScaleBoost = 0.035f, edgeWidthFactor = 0.42f),
        LyricAnimationSpec("premium_29", 79, "Velocity Zoom", LyricAnimCategory.PREMIUM, LyricMotionMode.ZOOM_FOCUS, omega = 11.8f, activeScaleBoost = 0.06f, edgeWidthFactor = 0.36f),
        LyricAnimationSpec("premium_30", 80, "Rhythm Cascade", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 8.8f, waveDelayMs = 36f, shimmer = true),

        // Luxury & Aesthetic (81..90)
        LyricAnimationSpec("premium_31", 81, "Champagne Shimmer", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.8f, sungColor = 0xFFFFF7E0.toInt(), unsungColor = 0xFFE6C88C.toInt(), glowColor = 0xFFD97706.toInt(), glowRadiusFactor = 1.5f, glowAlpha = 0.52f, shimmer = true),
        LyricAnimationSpec("premium_32", 82, "Pearl Iridescent", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 8.4f, sungColor = 0xFFFDF2F8.toInt(), unsungColor = 0xFFDDD6FE.toInt(), glowColor = 0xFFC084FC.toInt(), glowRadiusFactor = 1.55f, glowAlpha = 0.50f, shimmer = true),
        LyricAnimationSpec("premium_33", 83, "Obsidian Gold", LyricAnimCategory.PREMIUM, LyricMotionMode.CINEMA_FADE, omega = 8.2f, sungColor = 0xFFFCD34D.toInt(), unsungColor = 0xFFB45309.toInt(), glowColor = 0xFFF59E0B.toInt(), glowRadiusFactor = 1.65f, glowAlpha = 0.65f, accentBar = true, shimmer = true),
        LyricAnimationSpec("premium_34", 84, "Velvet Rose", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.5f, sungColor = 0xFFFCE7F3.toInt(), unsungColor = 0xFFF472B6.toInt(), glowColor = 0xFFDB2777.toInt(), glowRadiusFactor = 1.60f, glowAlpha = 0.58f),
        LyricAnimationSpec("premium_35", 85, "Frosted Crystal", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 8.6f, edgeWidthFactor = 0.90f, sungColor = 0xFFF0F9FF.toInt(), unsungColor = 0xFFBAE6FD.toInt(), glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.70f, glowAlpha = 0.50f, shimmer = true),
        LyricAnimationSpec("premium_36", 86, "Chrome Metallic", LyricAnimCategory.PREMIUM, LyricMotionMode.SNAP_GLIDE, omega = 11.0f, sungColor = 0xFFF8FAFC.toInt(), unsungColor = 0xFF94A3B8.toInt(), shimmer = true, accentBar = true),
        LyricAnimationSpec("premium_37", 87, "Sunset Amber", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.6f, sungColor = 0xFFFFEDD5.toInt(), unsungColor = 0xFFFB923C.toInt(), glowColor = 0xFFF97316.toInt(), glowRadiusFactor = 1.70f, glowAlpha = 0.62f),
        LyricAnimationSpec("premium_38", 88, "Aurora Borealis", LyricAnimCategory.PREMIUM, LyricMotionMode.WAVE_SWING, omega = 7.8f, sungColor = 0xFFA7F3D0.toInt(), unsungColor = 0xFF38BDF8.toInt(), glowColor = 0xFF10B981.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.68f, shimmer = true),
        LyricAnimationSpec("premium_39", 89, "Sakura Drift", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.2f, sungColor = 0xFFFFF1F2.toInt(), unsungColor = 0xFFFDA4AF.toInt(), glowColor = 0xFFFB7185.toInt(), glowRadiusFactor = 1.55f, glowAlpha = 0.52f, edgeWidthFactor = 0.80f),
        LyricAnimationSpec("premium_40", 90, "Midnight Rain", LyricAnimCategory.PREMIUM, LyricMotionMode.CURTAIN_RISE, omega = 7.8f, sungColor = 0xFFDBEAFE.toInt(), unsungColor = 0xFF60A5FA.toInt(), glowColor = 0xFF2563EB.toInt(), glowRadiusFactor = 1.75f, glowAlpha = 0.62f),

        // Artistic & Stage (91..100)
        LyricAnimationSpec("premium_41", 91, "Concert Spotlight", LyricAnimCategory.PREMIUM, LyricMotionMode.ZOOM_FOCUS, omega = 9.0f, singleFocus = true, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.90f, glowAlpha = 0.60f, activeScaleBoost = 0.045f),
        LyricAnimationSpec("premium_42", 92, "Karaoke Stage Pro", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 10.0f, sungColor = 0xFFFEF08A.toInt(), unsungColor = 0xFFFFFFFF.toInt(), unsungAlpha = 0.52f, glowColor = 0xFFEAB308.toInt(), glowRadiusFactor = 1.50f, glowAlpha = 0.60f, accentBar = true),
        LyricAnimationSpec("premium_43", 93, "Studio Monitor", LyricAnimCategory.PREMIUM, LyricMotionMode.TYPE_REVEAL, omega = 12.0f, edgeWidthFactor = 0.12f, accentBar = true, letterSpacingExtra = 0.016f),
        LyricAnimationSpec("premium_44", 94, "Retro CRT Glow", LyricAnimCategory.PREMIUM, LyricMotionMode.TYPE_REVEAL, omega = 11.5f, sungColor = 0xFF86EFAC.toInt(), unsungColor = 0xFF22C55E.toInt(), glowColor = 0xFF16A34A.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.76f, edgeWidthFactor = 0.20f),
        LyricAnimationSpec("premium_45", 95, "Vinyl Groove", LyricAnimCategory.PREMIUM, LyricMotionMode.SILK_FLOAT, omega = 7.6f, sungColor = 0xFFFFF3E0.toInt(), unsungColor = 0xFFD7B899.toInt(), inactiveBaseAlpha = 0.48f, lineSpacingMult = 1.24f),
        LyricAnimationSpec("premium_46", 96, "Strobe Accent", LyricAnimCategory.PREMIUM, LyricMotionMode.BEAT_BOUNCE, omega = 13.0f, accentBar = true, glowColor = 0xFF38BDF8.toInt(), glowRadiusFactor = 1.75f, glowAlpha = 0.72f, activeScaleBoost = 0.04f),
        LyricAnimationSpec("premium_47", 97, "Prism Shift", LyricAnimCategory.PREMIUM, LyricMotionMode.WAVE_SWING, omega = 8.6f, sungColor = 0xFFE0E7FF.toInt(), unsungColor = 0xFFF472B6.toInt(), glowColor = 0xFF818CF8.toInt(), glowRadiusFactor = 1.80f, glowAlpha = 0.68f, shimmer = true),
        LyricAnimationSpec("premium_48", 98, "Horizon Fade", LyricAnimCategory.PREMIUM, LyricMotionMode.CINEMA_FADE, omega = 7.0f, edgeWidthFactor = 0.94f, singleFocus = true, sungColor = 0xFFFFF7ED.toInt(), glowColor = 0xFFFB923C.toInt(), glowRadiusFactor = 1.55f, glowAlpha = 0.45f),
        LyricAnimationSpec("premium_49", 99, "Starlight Spark", LyricAnimCategory.PREMIUM, LyricMotionMode.ELASTIC_GLIDE, omega = 8.8f, sungColor = 0xFFFFFFFF.toInt(), unsungColor = 0xFFBAE6FD.toInt(), glowColor = 0xFF7DD3FC.toInt(), glowRadiusFactor = 1.85f, glowAlpha = 0.66f, shimmer = true),
        LyricAnimationSpec("premium_50", 100, "VALORA Signature", LyricAnimCategory.PREMIUM, LyricMotionMode.APPLE_GLIDE, omega = 8.8f, waveDelayMs = 22f, edgeWidthFactor = 0.68f, sungColor = 0xFFFFFFFF.toInt(), unsungColor = 0xFFCBD5E1.toInt(), glowColor = 0xFF60A5FA.toInt(), glowRadiusFactor = 1.65f, glowAlpha = 0.56f, accentBar = true, shimmer = true, activeScaleBoost = 0.025f),
    )

    val iphonePresets: List<LyricAnimationSpec> = all.filter { it.category == LyricAnimCategory.IPHONE }
    val premiumPresets: List<LyricAnimationSpec> = all.filter { it.category == LyricAnimCategory.PREMIUM }
    val default: LyricAnimationSpec = all.first()

    private val byIdMap: Map<String, LyricAnimationSpec> = all.associateBy { it.id }

    fun byId(id: String): LyricAnimationSpec = byIdMap[id] ?: default
}
