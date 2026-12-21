package com.valora.music.feature.share.studio

/**
 * 8 Cinematic Lyric Video Templates / Presets (+ CUSTOM manual mode) for Music to Video.
 * Each preset defines a genuinely distinct visual composition, lighting, typography, lyric
 * transition style, recommended font, and default VFX layer stack.
 */
enum class VideoTemplatePreset(
    val number: String,
    val label: String,
    val shortDesc: String,
    val thumbTop: Int,
    val thumbMid: Int,
    val thumbBot: Int,
    val accentColor: Int,
    val recommendedFont: StudioFont,
    val recommendedFlower: FlowerStyle? = null,
) {
    CUSTOM(
        number = "0",
        label = "Manual / Bebas",
        shortDesc = "Gunakan pengaturan penuh Bunga PNG, Kaset Bulat, atau Apple Playing secara manual.",
        thumbTop = 0xFF1A1D24.toInt(),
        thumbMid = 0xFF252A34.toInt(),
        thumbBot = 0xFF101218.toInt(),
        accentColor = 0xFFFFFFFF.toInt(),
        recommendedFont = StudioFont.JAKARTA,
    ),
    FLOWER_AESTHETIC(
        number = "1",
        label = "Flower Aesthetic",
        shortDesc = "Bunga estetik bercahaya lembut di latar gelap dengan animasi rotasi halus & lirik elegan.",
        thumbTop = 0xFF0A0910.toInt(),
        thumbMid = 0xFF26180E.toInt(),
        thumbBot = 0xFF06070B.toInt(),
        accentColor = 0xFFFFB25E.toInt(),
        recommendedFont = StudioFont.PLAYFAIR,
        recommendedFlower = FlowerStyle.AMBER_LILY,
    ),
    ANIME_CINEMATIC(
        number = "2",
        label = "Anime Cinematic",
        shortDesc = "Malam hujan sinematik dengan siluet anime, lampu jalan cyan-biru, kutipan & lirik per-kata.",
        thumbTop = 0xFF05131E.toInt(),
        thumbMid = 0xFF0D2D42.toInt(),
        thumbBot = 0xFF040910.toInt(),
        accentColor = 0xFF42D4FF.toInt(),
        recommendedFont = StudioFont.OUTFIT,
    ),
    MINIMALIST_DARK(
        number = "3",
        label = "Minimalist Dark",
        shortDesc = "Desain editorial hitam pekat, garis aksen tipis, progres bar sinematik & teks putih tajam.",
        thumbTop = 0xFF090A0D.toInt(),
        thumbMid = 0xFF151820.toInt(),
        thumbBot = 0xFF050608.toInt(),
        accentColor = 0xFFE8ECF4.toInt(),
        recommendedFont = StudioFont.SPACE,
    ),
    BLUE_DREAM(
        number = "4",
        label = "Blue Dream",
        shortDesc = "Nuansa biru malam dreamy dengan aurora lembut, orb cahaya, partikel & aura sampul.",
        thumbTop = 0xFF061530.toInt(),
        thumbMid = 0xFF11346E.toInt(),
        thumbBot = 0xFF050B1C.toInt(),
        accentColor = 0xFF70B8FF.toInt(),
        recommendedFont = StudioFont.FIGTREE,
    ),
    ROMANTIC(
        number = "5",
        label = "Romantic",
        shortDesc = "Suasana romantis rose-gold hangat dengan bunga peony, kelopak melayang & cahaya lembut.",
        thumbTop = 0xFF240D1A.toInt(),
        thumbMid = 0xFF4F1D36.toInt(),
        thumbBot = 0xFF13070E.toInt(),
        accentColor = 0xFFFF96C5.toInt(),
        recommendedFont = StudioFont.SERIF,
        recommendedFlower = FlowerStyle.PINK_PEONY,
    ),
    NATURE_AESTHETIC(
        number = "6",
        label = "Nature Aesthetic",
        shortDesc = "Pemandangan malam pegunungan berlapis, cahaya bulan lembut, kabut lembah & kunang-kunang.",
        thumbTop = 0xFF0A1D24.toInt(),
        thumbMid = 0xFF183C3B.toInt(),
        thumbBot = 0xFF071112.toInt(),
        accentColor = 0xFF9CE8B8.toInt(),
        recommendedFont = StudioFont.JOST,
    ),
    NEON_GLOW(
        number = "7",
        label = "Neon Glow",
        shortDesc = "Latar gelap modern dengan grid cahaya halus, aura magenta-cyan & teks lirik berpendar neon.",
        thumbTop = 0xFF130826.toInt(),
        thumbMid = 0xFF320E4F.toInt(),
        thumbBot = 0xFF090818.toInt(),
        accentColor = 0xFFFF46D8.toInt(),
        recommendedFont = StudioFont.BLACK,
    ),
    ELEGANT_LYRICS(
        number = "8",
        label = "Elegant Lyrics",
        shortDesc = "Tipografi editorial mewah di atas sampul blur gelap, bingkai klasik emas-putih & transisi halus.",
        thumbTop = 0xFF1B1712.toInt(),
        thumbMid = 0xFF332B21.toInt(),
        thumbBot = 0xFF0D0B09.toInt(),
        accentColor = 0xFFF2D29B.toInt(),
        recommendedFont = StudioFont.PLAYFAIR,
    ),
    ;

    fun defaultVfxLayers(): List<ActiveVfxLayer> = when (this) {
        CUSTOM -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA))
        FLOWER_AESTHETIC -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.GOLDEN_DUST))
        ANIME_CINEMATIC -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA))
        MINIMALIST_DARK -> emptyList()
        BLUE_DREAM -> listOf(
            ActiveVfxLayer.defaultFor(VfxEffect.AURORA_LIGHTS),
            ActiveVfxLayer.defaultFor(VfxEffect.FLOATING_SPARKLES),
        )
        ROMANTIC -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.KELOPAK_BUNGA))
        NATURE_AESTHETIC -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.FIREFLIES))
        NEON_GLOW -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.NEON_GLOW))
        ELEGANT_LYRICS -> listOf(ActiveVfxLayer.defaultFor(VfxEffect.SOFT_GLOW))
    }
}
