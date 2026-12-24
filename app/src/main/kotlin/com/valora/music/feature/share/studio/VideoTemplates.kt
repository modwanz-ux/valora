package com.valora.music.feature.share.studio

/**
 * Root-level GAYA modes for VALORA Music to Video:
 * Bunga, Anime Cinematic, and Typography Coding.
 */
enum class VideoTemplatePreset(
    val number: Int,
    val label: String,
    val shortDesc: String,
    val thumbTop: Int,
    val thumbMid: Int,
    val thumbBot: Int,
    val accentColor: Int,
    val recommendedFont: StudioFont,
    val recommendedFlower: FlowerStyle?,
    val hasQuoteMark: Boolean = false,
) {
    BUNGA(
        number = 1,
        label = "Bunga",
        shortDesc = "Gaya bunga realistis bercahaya dengan lirik sinkron, latar gelap elegan & efek visual.",
        thumbTop = 0xFF0A0810.toInt(),
        thumbMid = 0xFF1A121C.toInt(),
        thumbBot = 0xFF060609.toInt(),
        accentColor = 0xFFFF9A3C.toInt(),
        recommendedFont = StudioFont.JAKARTA,
        recommendedFlower = FlowerStyle.AMBER_LILY,
    ),
    ANIME_CINEMATIC(
        number = 2,
        label = "Anime Cinematic",
        shortDesc = "Gaya anime sinematik bergerak halus dengan pencahayaan atmosfer, depth, & lirik per-kata.",
        thumbTop = 0xFF040C14.toInt(),
        thumbMid = 0xFF0B1F2E.toInt(),
        thumbBot = 0xFF040910.toInt(),
        accentColor = 0xFF28D0FF.toInt(),
        recommendedFont = StudioFont.OUTFIT,
        recommendedFlower = null,
        hasQuoteMark = true,
    ),
    TYPOGRAPHY_CODING(
        number = 3,
        label = "Typography Coding",
        shortDesc = "Lyrics-to-Code Engine dengan 7 tema (Sakura, Midnight Neon, Matrix, Sunset Retro, Ocean, Mono, Candy), kamera 3D ikut beat, partikel & visualizer.",
        thumbTop = 0xFFC5D5FB.toInt(),
        thumbMid = 0xFFD5D4FA.toInt(),
        thumbBot = 0xFFE2CFF1.toInt(),
        accentColor = 0xFF3B5BDB.toInt(),
        recommendedFont = StudioFont.MONO,
        recommendedFlower = null,
        hasQuoteMark = false,
    ),
    ;

    fun defaultVfxLayers(): List<ActiveVfxLayer> = when (this) {
        BUNGA -> listOf(
            ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA),
        )
        ANIME_CINEMATIC -> listOf(
            ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA)
                .withParam(VfxParam.INTENSITY, 0.72f)
                .withParam(VfxParam.SPEED, 0.42f)
                .withParam(VfxParam.OPACITY, 0.85f),
            ActiveVfxLayer.defaultFor(VfxEffect.NEON_GLOW)
                .withParam(VfxParam.INTENSITY, 0.25f)
                .withParam(VfxParam.OPACITY, 0.32f),
        )
        TYPOGRAPHY_CODING -> emptyList()
    }
}
