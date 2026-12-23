package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import com.valora.music.R
import com.valora.music.feature.share.Gfx

/** Preset gradient backgrounds matching the reference studio (6 presets). */
enum class SharePreset(
    val label: String,
    val topColor: Int,
    val bottomColor: Int,
) {
    OLIVE_SMOKE("Olive Smoke", 0xFF4F5928.toInt(), 0xFF1A1F0E.toInt()),
    MIDNIGHT("Midnight", 0xFF1C359B.toInt(), 0xFF0A1238.toInt()),
    VELVET("Velvet", 0xFFA31D5B.toInt(), 0xFF33091D.toInt()),
    AURORA("Aurora", 0xFF10917E.toInt(), 0xFF0D284D.toInt()),
    EMBER("Ember", 0xFFCC5B14.toInt(), 0xFF381607.toInt()),
    OBSIDIAN("Obsidian", 0xFF282D38.toInt(), 0xFF0C0E13.toInt()),
}

/** 13 lyric fonts mapped directly to VALORA's bundled res/font TTF files (zero new font assets). */
enum class StudioFont(
    val label: String,
    val resName: String,
    val weight: Int,
    val italic: Boolean = false,
) {
    JAKARTA("Tonjong", "plus_jakarta_sans", 700),
    OUTFIT("Outfit", "dm_sans", 700),
    PLAYFAIR("Playfair", "playfair_display", 700),
    SPACE("Space", "space_grotesk", 700),
    JOST("Jost", "jost", 600),
    FIGTREE("Figtree", "figtree", 700),
    BRICOLAGE("Bricolage", "recap_bricolage", 700),
    CAVEAT("Caveat", "caveat", 700),
    BLACK("Black", "rubik", 900),
    KONDENSED("Kondensed", "arimo", 700),
    SERIF("Serif", "newsreader", 600),
    MONO("Mono", "jetbrains_mono", 600),
    TULISAN("Tulisan", "caveat", 600, italic = true),
    ;

    fun typeface(context: Context): Typeface = Gfx.font(context, resName, weight, italic)
}

enum class CardAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("1:1", 1080, 1080),
    PORTRAIT_4_5("4:5", 1080, 1350),
    STORY_9_16("9:16", 1080, 1920),
    ;

    val ratio: Float get() = width.toFloat() / height.toFloat()
}

enum class CardBgMode(val label: String) {
    COVER("Sampul"),
    PRESET("Preset"),
    COVER_BLUR("Sampul Blur"),
    PHOTO("Foto"),
}

enum class CardAlign(val label: String) {
    LEFT("Rata kiri"),
    CENTER("Tengah"),
}

data class LyricCardConfig(
    val aspect: CardAspect = CardAspect.PORTRAIT_4_5,
    val startLine: Int = 0,
    val lineCount: Int = 4,
    val bgMode: CardBgMode = CardBgMode.COVER,
    val preset: SharePreset = SharePreset.OLIVE_SMOKE,
    val bgDarken: Float = 0.30f,
    val font: StudioFont = StudioFont.JAKARTA,
    val align: CardAlign = CardAlign.LEFT,
    val textScale: Float = 1.00f,
    val showHeader: Boolean = true,
    val username: String = "",
)

enum class VideoVisualStyle(
    val label: String,
    val subtitle: String,
    val width: Int,
    val height: Int,
    val aspectBadge: String,
) {
    FLOWER_PNG(
        "Bunga",
        "Bunga realistis bercahaya di latar gelap, teks & lirik di samping.",
        1920,
        1080,
        "16:9",
    ),
    VINYL_DISC(
        "Kaset",
        "Sampul lagu berbentuk piringan yang berputar, minimalis.",
        1920,
        1080,
        "16:9",
    ),
    APPLE_PLAYING(
        "Apple Playing",
        "Player kaca liquid: sampul, lirik sinkron di bawah artis, progres, kontrol & volume. Format 9:16.",
        1080,
        1920,
        "9:16",
    ),
    ANIME(
        "Anime",
        "Animasi Anime Cinematic bergerak halus dengan pencahayaan atmosfer & lirik sinkron.",
        1920,
        1080,
        "16:9",
    ),
    TYPOGRAPHY_CODING(
        "Typography Coding",
        "Editor kode & terminal modern dengan syntax highlighting, efek typing sinkron vokal, panel artwork & audio visualizer.",
        1920,
        1080,
        "16:9",
    ),
}

/** Selectable output aspect ratios for Music to Video (Preview & MP4 Export). */
enum class VideoAspectRatio(
    val badge: String,
    val label: String,
    val previewW: Int,
    val previewH: Int,
) {
    LANDSCAPE_16_9("16:9", "16:9 Landscape", 854, 480),
    PORTRAIT_9_16("9:16", "9:16 Portrait", 540, 960),
    SQUARE_1_1("1:1", "1:1 Kotak", 640, 640),
}

enum class VideoTextSide(val label: String) {
    RIGHT("Teks Kanan"),
    LEFT("Teks Kiri"),
}

enum class VideoEditMotion(val label: String) {
    WAVE("Gelombang"),
    SMOOTH("Halus"),
}

enum class AnimeBgPreset(val label: String) {
    NIGHT_STREET("Jalan Malam"),
    MIDNIGHT_BLUE("Biru Malam"),
    PURE_DARK("Gelap Polos"),
    ALBUM_COVER("Sampul Lagu"),
}

enum class AnimeColorTone(val label: String) {
    ORIGINAL("Asli"),
    MONOCHROME("Monokrom"),
    COOL_NIGHT("Biru Malam"),
    WARM_DUSK("Hangat"),
}

enum class AnimeGenderFilter(val label: String) {
    ALL("Semua (30)"),
    MALE("Cowok (15)"),
    FEMALE("Cewek (15)"),
}

enum class AppleBgMode(val label: String) {
    PRESET("Preset"),
    COVER_BLUR("Sampul Blur"),
    PHOTO("Pilih Foto"),
}

/** 10 photorealistic isolated flower assets (512x512 transparent WebP) with matching ambient glow colors. */
enum class FlowerStyle(
    @DrawableRes val drawableRes: Int,
    val glowColor: Int,
    val label: String,
) {
    AMBER_LILY(R.drawable.flower_amber_lily, 0xFFFF9824.toInt(), "Amber Lily"),
    WHITE_LOTUS(R.drawable.flower_white_lotus, 0xFFF4F6FA.toInt(), "White Lotus"),
    RAINBOW_DAHLIA(R.drawable.flower_rainbow_dahlia, 0xFFFF6B9D.toInt(), "Rainbow Dahlia"),
    PINK_PEONY(R.drawable.flower_pink_peony, 0xFFFF7EB3.toInt(), "Pink Peony"),
    SKY_LILY(R.drawable.flower_sky_lily, 0xFF38BDF8.toInt(), "Sky Lily"),
    RED_ROSE(R.drawable.flower_red_rose, 0xFFE11D48.toInt(), "Crimson Rose"),
    PURPLE_ORCHID(R.drawable.flower_purple_orchid, 0xFFA855F7.toInt(), "Purple Orchid"),
    ROYAL_LOTUS(R.drawable.flower_royal_lotus, 0xFF3B82F6.toInt(), "Royal Lotus"),
    EMERALD_LOTUS(R.drawable.flower_emerald_lotus, 0xFF10B981.toInt(), "Emerald Lotus"),
    CREAM_MAGNOLIA(R.drawable.flower_cream_magnolia, 0xFFF5DEB3.toInt(), "Cream Magnolia"),
}

enum class VinylPattern {
    CLASSIC_GROOVE,
    METALLIC_CD,
    TRANSLUCENT_FROST,
    MARBLE_SWIRL,
    SPLATTER_VINYL,
    NEON_RING,
    SPLIT_DUOTONE,
    CASSETTE_REEL,
    PICTURE_DISC,
    SUNBURST_RADIAL,
}

/** 25 curated Kaset / Vinyl disc designs rendered at full resolution for live preview & MP4 export. */
enum class VinylStyle(
    val label: String,
    val pattern: VinylPattern,
    val discBaseColor: Int,
    val discEdgeColor: Int,
    val grooveColor: Int,
    val rimColor: Int,
    val glowColor: Int,
    val bgTopColor: Int,
    val bgBottomColor: Int,
) {
    CLASSIC_BLACK(
        "Hitam Klasik", VinylPattern.CLASSIC_GROOVE,
        0xFF101216.toInt(), 0xFF1A1D24.toInt(), 0x26FFFFFF, 0x44FFFFFF, 0,
        0xFF0A0B0F.toInt(), 0xFF14161D.toInt(),
    ),
    HOLOGRAPHIC_CD(
        "CD Pelangi", VinylPattern.METALLIC_CD,
        0xFFD8DEE9.toInt(), 0xFF94A3B8.toInt(), 0x33FFFFFF, 0x88E2E8F0.toInt(), 0xFF7DD3FC.toInt(),
        0xFF090D16.toInt(), 0xFF141B2B.toInt(),
    ),
    GOLD_PLATINUM(
        "Emas 24K", VinylPattern.METALLIC_CD,
        0xFFEAB308.toInt(), 0xFF854D0E.toInt(), 0x44FEF08A, 0xCCFEF08A.toInt(), 0xFFF59E0B.toInt(),
        0xFF120E07.toInt(), 0xFF1F170A.toInt(),
    ),
    SILVER_CHROME(
        "Perak Krom", VinylPattern.METALLIC_CD,
        0xFFCBD5E1.toInt(), 0xFF475569.toInt(), 0x38FFFFFF, 0x99F8FAFC.toInt(), 0xFFCBD5E1.toInt(),
        0xFF0B0D12.toInt(), 0xFF171B24.toInt(),
    ),
    RUBY_VINYL(
        "Merah Ruby", VinylPattern.TRANSLUCENT_FROST,
        0xFF9F1239.toInt(), 0xFF4C0519.toInt(), 0x30FDA4AF, 0x88FB7185.toInt(), 0xFFE11D48.toInt(),
        0xFF13070B.toInt(), 0xFF210B12.toInt(),
    ),
    SAPPHIRE_BLUE(
        "Biru Safir", VinylPattern.TRANSLUCENT_FROST,
        0xFF1D4ED8.toInt(), 0xFF172554.toInt(), 0x3093C5FD, 0x8860A5FA.toInt(), 0xFF3B82F6.toInt(),
        0xFF070C18.toInt(), 0xFF0D172E.toInt(),
    ),
    EMERALD_JADE(
        "Zamrud Hijau", VinylPattern.TRANSLUCENT_FROST,
        0xFF047857.toInt(), 0xFF022C22.toInt(), 0x306EE7B7, 0x8834D399.toInt(), 0xFF10B981.toInt(),
        0xFF06120E.toInt(), 0xFF0B211A.toInt(),
    ),
    CLEAR_CRYSTAL(
        "Kaca Bening", VinylPattern.TRANSLUCENT_FROST,
        0x66E2E8F0, 0x3394A3B8, 0x40FFFFFF, 0xAAF1F5F9.toInt(), 0xFF94A3B8.toInt(),
        0xFF0B0E14.toInt(), 0xFF161C26.toInt(),
    ),
    SAKURA_ROSE(
        "Sakura Pink", VinylPattern.TRANSLUCENT_FROST,
        0xFFF472B6.toInt(), 0xFF9D174D.toInt(), 0x35FCE7F3, 0x99FBCFE8.toInt(), 0xFFF472B6.toInt(),
        0xFF140910.toInt(), 0xFF24101C.toInt(),
    ),
    LAVENDER_MIST(
        "Ungu Lavender", VinylPattern.SUNBURST_RADIAL,
        0xFFA855F7.toInt(), 0xFF3B0764.toInt(), 0x30E9D5FF, 0x99C084FC.toInt(), 0xFFA855F7.toInt(),
        0xFF0F0818.toInt(), 0xFF1C0E2B.toInt(),
    ),
    VINTAGE_CREAM(
        "Krem Vintage", VinylPattern.CLASSIC_GROOVE,
        0xFFE7DFCF.toInt(), 0xFFC2B297.toInt(), 0x2A3F3220, 0x66786245, 0xFFD6B98C.toInt(),
        0xFF12100C.toInt(), 0xFF1E1A13.toInt(),
    ),
    CYBER_CYAN(
        "Karbon Neon", VinylPattern.NEON_RING,
        0xFF0B111A.toInt(), 0xFF131D2B.toInt(), 0x2222D3EE, 0xFF22D3EE.toInt(), 0xFF06B6D4.toInt(),
        0xFF050B12.toInt(), 0xFF0B1824.toInt(),
    ),
    NEON_MAGENTA(
        "Synthwave Pink", VinylPattern.NEON_RING,
        0xFF120A1A.toInt(), 0xFF1E102B.toInt(), 0x24F472B6, 0xFFEC4899.toInt(), 0xFFEC4899.toInt(),
        0xFF0E0715.toInt(), 0xFF1C0C26.toInt(),
    ),
    NEON_AURORA(
        "Aurora Hijau", VinylPattern.NEON_RING,
        0xFF071412.toInt(), 0xFF0E2420.toInt(), 0x2434D399, 0xFF10B981.toInt(), 0xFF34D399.toInt(),
        0xFF050F0D.toInt(), 0xFF0A1D19.toInt(),
    ),
    SOLAR_AMBER(
        "Api Amber", VinylPattern.NEON_RING,
        0xFF140D07.toInt(), 0xFF24160B.toInt(), 0x24FBBF24, 0xFFF59E0B.toInt(), 0xFFF97316.toInt(),
        0xFF110A05.toInt(), 0xFF1F1208.toInt(),
    ),
    WHITE_MARBLE(
        "Marmer Putih", VinylPattern.MARBLE_SWIRL,
        0xFFF1F5F9.toInt(), 0xFF94A3B8.toInt(), 0x22334155, 0x99FFFFFF.toInt(), 0xFFE2E8F0.toInt(),
        0xFF0C0E12.toInt(), 0xFF171A21.toInt(),
    ),
    GALAXY_NEBULA(
        "Galaksi Nebula", VinylPattern.MARBLE_SWIRL,
        0xFF312E81.toInt(), 0xFF7E22CE.toInt(), 0x28C4B5FD, 0x8838BDF8.toInt(), 0xFF818CF8.toInt(),
        0xFF070614.toInt(), 0xFF130E29.toInt(),
    ),
    OCEAN_SWIRL(
        "Ombak Laut", VinylPattern.MARBLE_SWIRL,
        0xFF0E7490.toInt(), 0xFF155E75.toInt(), 0x2AA5F3FC, 0x8822D3EE.toInt(), 0xFF06B6D4.toInt(),
        0xFF050E14.toInt(), 0xFF091B26.toInt(),
    ),
    SUNSET_BURST(
        "Senja Oranye", VinylPattern.SUNBURST_RADIAL,
        0xFFEA580C.toInt(), 0xFF7F1D1D.toInt(), 0x2EFDBA74, 0x99FB923C.toInt(), 0xFFF97316.toInt(),
        0xFF140A06.toInt(), 0xFF24110A.toInt(),
    ),
    CONFETTI_SPLATTER(
        "Percik Pelangi", VinylPattern.SPLATTER_VINYL,
        0xFFF8FAFC.toInt(), 0xFFCBD5E1.toInt(), 0x201E293B, 0x88E2E8F0.toInt(), 0xFFF472B6.toInt(),
        0xFF0C0D12.toInt(), 0xFF171923.toInt(),
    ),
    STARDUST_BLACK(
        "Bintang Malam", VinylPattern.SPLATTER_VINYL,
        0xFF0B0D14.toInt(), 0xFF151926.toInt(), 0x22FFFFFF, 0x66FDE68A, 0xFFFBBF24.toInt(),
        0xFF07080D.toInt(), 0xFF111421.toInt(),
    ),
    SPLIT_CRIMSON(
        "Split Hitam-Merah", VinylPattern.SPLIT_DUOTONE,
        0xFF111318.toInt(), 0xFFDC2626.toInt(), 0x26FFFFFF, 0x88F87171.toInt(), 0xFFEF4444.toInt(),
        0xFF11080A.toInt(), 0xFF1E0D10.toInt(),
    ),
    SPLIT_VAPOR(
        "Split Biru-Pink", VinylPattern.SPLIT_DUOTONE,
        0xFF38BDF8.toInt(), 0xFFF472B6.toInt(), 0x28FFFFFF, 0x99F8FAFC.toInt(), 0xFFC084FC.toInt(),
        0xFF0B0A16.toInt(), 0xFF171329.toInt(),
    ),
    RETRO_REEL(
        "Reel Pita Retro", VinylPattern.CASSETTE_REEL,
        0xFFD4D8E0.toInt(), 0xFF6B7280.toInt(), 0x301F2937, 0xAAFFFFFF.toInt(), 0xFF9CA3AF.toInt(),
        0xFF0B0C10.toInt(), 0xFF171920.toInt(),
    ),
    PICTURE_DISC(
        "Picture Disc", VinylPattern.PICTURE_DISC,
        0xFF12141A.toInt(), 0xFF1E222D.toInt(), 0x2CFFFFFF, 0x88FFFFFF.toInt(), 0,
        0xFF090B10.toInt(), 0xFF131722.toInt(),
    ),
}



/** Syntax highlighting color themes for Typography Coding (default Tokyo Night matches reference video). */
enum class CodingSyntaxTheme(
    val label: String,
    val keywordColor: Int,
    val stringColor: Int,
    val functionColor: Int,
    val accentPinkColor: Int,
    val greenColor: Int,
    val purpleColor: Int,
    val borderStartColor: Int,
    val borderEndColor: Int,
) {
    TOKYO_NIGHT(
        label = "Tokyo Night",
        keywordColor = 0xFF38BDF8.toInt(),
        stringColor = 0xFFFACC15.toInt(),
        functionColor = 0xFF60A5FA.toInt(),
        accentPinkColor = 0xFFF45D7B.toInt(),
        greenColor = 0xFF4ADE80.toInt(),
        purpleColor = 0xFFC084FC.toInt(),
        borderStartColor = 0xFF38BDF8.toInt(),
        borderEndColor = 0xFFA855F7.toInt(),
    ),
    CATPPUCCIN(
        label = "Catppuccin",
        keywordColor = 0xFF89B4FA.toInt(),
        stringColor = 0xFFF9E2AF.toInt(),
        functionColor = 0xFF74C7EC.toInt(),
        accentPinkColor = 0xFFF38BA8.toInt(),
        greenColor = 0xFFA6E3A1.toInt(),
        purpleColor = 0xFFCBA6F7.toInt(),
        borderStartColor = 0xFF89DCEB.toInt(),
        borderEndColor = 0xFFF5C2E7.toInt(),
    ),
    CYBER_NEON(
        label = "Cyber Cyan",
        keywordColor = 0xFF22D3EE.toInt(),
        stringColor = 0xFFFDE047.toInt(),
        functionColor = 0xFF38BDF8.toInt(),
        accentPinkColor = 0xFFFB7185.toInt(),
        greenColor = 0xFF34D399.toInt(),
        purpleColor = 0xFFE879F9.toInt(),
        borderStartColor = 0xFF22D3EE.toInt(),
        borderEndColor = 0xFFEC4899.toInt(),
    ),
    DRACULA(
        label = "Dracula",
        keywordColor = 0xFF8BE9FD.toInt(),
        stringColor = 0xFFF1FA8C.toInt(),
        functionColor = 0xFF50FA7B.toInt(),
        accentPinkColor = 0xFFFF79C6.toInt(),
        greenColor = 0xFF50FA7B.toInt(),
        purpleColor = 0xFFBD93F9.toInt(),
        borderStartColor = 0xFFBD93F9.toInt(),
        borderEndColor = 0xFFFF79C6.toInt(),
    ),
    GRUVBOX(
        label = "Gruvbox",
        keywordColor = 0xFF83A598.toInt(),
        stringColor = 0xFFFABD2F.toInt(),
        functionColor = 0xFF8EC07C.toInt(),
        accentPinkColor = 0xFFFB4934.toInt(),
        greenColor = 0xFFB8BB26.toInt(),
        purpleColor = 0xFFD3869B.toInt(),
        borderStartColor = 0xFFFABD2F.toInt(),
        borderEndColor = 0xFFFB4934.toInt(),
    ),
}

enum class CodingColorOption(val label: String, val argb: Int) {
    ICE_WHITE("Putih", 0xFFE8EEF8.toInt()),
    CYAN("Cyan", 0xFF38BDF8.toInt()),
    CORAL("Coral", 0xFFF45D7B.toInt()),
    GOLD("Kuning", 0xFFFACC15.toInt()),
    MINT("Hijau", 0xFF4ADE80.toInt()),
    VIOLET("Ungu", 0xFFC084FC.toInt()),
}

/**
 * Independent, self-contained configuration for the Typography Coding GAYA engine.
 * Completely isolated from Bunga & Anime Cinematic settings.
 */
data class TypographyCodingConfig(
    val animationId: String = CodingAnimId.LIVING_CODE.id,
    val favoriteAnimIds: Set<String> = emptySet(),
    val fontSizeScale: Float = 1.0f,
    val font: StudioFont = StudioFont.MONO,
    val fontWeight: Int = 700,
    val letterSpacing: Float = 0.0f,
    val textAlign: CodingTextAlign = CodingTextAlign.LEFT,
    val textColor: Int = CodingColorOption.ICE_WHITE.argb,
    val syntaxTheme: CodingSyntaxTheme = CodingSyntaxTheme.TOKYO_NIGHT,
    val activeWordColor: Int = CodingColorOption.CYAN.argb,
    val glowIntensity: Float = 0.62f,
    val blurIntensity: Float = 0.35f,
    val particleIntensity: Float = 0.60f,
    val shadowIntensity: Float = 0.48f,
    val outlineIntensity: Float = 0.0f,
    val textOpacity: Float = 1.0f,
    val holographicIntensity: Float = 0.68f,
    val glassTransparency: Float = 0.58f,
    val backgroundDim: Float = 0.88f,
    val animSpeed: Float = 1.0f,
    val typingSpeed: Float = 1.0f,
    val motionSmoothness: Float = 0.78f,
    val motionIntensity: Float = 0.88f,
    val cameraRotationDeg: Float = 0.0f,
    val charDelayMs: Int = 0,
    val wordDelayMs: Int = 0,
    val lineDelayMs: Int = 0,
    val entranceDurationMs: Int = 180,
    val exitDurationMs: Int = 340,
    val transitionDurationMs: Int = 360,
    val beatSyncEnabled: Boolean = true,
    val beatSyncStrength: Float = 0.72f,
    val lineSpacing: Float = 1.32f,
    val marginPercent: Float = 0.05f,
    val textWidthScale: Float = 1.0f,
    val lyricsOffsetX: Float = 0.0f,
    val lyricsOffsetY: Float = 0.0f,
    val titleOffsetX: Float = 0.0f,
    val titleOffsetY: Float = 0.0f,
    val artistOffsetX: Float = 0.0f,
    val artistOffsetY: Float = 0.0f,
    val panelScale: Float = 1.0f,
    val panelOffsetX: Float = 0.0f,
    val panelOffsetY: Float = 0.0f,
    val panelAlpha: Float = 0.86f,
    val visualizerIntensity: Float = 1.0f,
    val artworkOffsetX: Float = 0.0f,
    val artworkOffsetY: Float = 0.0f,
    val artworkScale: Float = 1.0f,
    val lightingIntensity: Float = 0.68f,
)

data class SyncedLyricWord(
    val charStart: Int,
    val charEnd: Int,
    val startMs: Long,
    val endMs: Long,
)

data class SyncedLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val words: List<SyncedLyricWord> = emptyList(),
)

data class MusicVideoConfig(
    val username: String = "",
    val showVerifiedBadge: Boolean = true,
    val showAppleLyrics: Boolean = true,
    val textSide: VideoTextSide = VideoTextSide.RIGHT,
    val font: StudioFont = StudioFont.JAKARTA,
    val lyricAnimationId: String = LyricAnimations.default.id,
    // Manual independent position offsets (normalized fraction of video width/height, -0.40..0.40)
    val lyricsOffsetX: Float = 0.0f,
    val lyricsOffsetY: Float = 0.0f,
    val titleOffsetX: Float = 0.0f,
    val titleOffsetY: Float = 0.0f,
    val artistOffsetX: Float = 0.0f,
    val artistOffsetY: Float = 0.0f,
    val videoTemplate: VideoTemplatePreset = VideoTemplatePreset.BUNGA,
    val codingConfig: TypographyCodingConfig = TypographyCodingConfig(),
    val visualStyle: VideoVisualStyle = VideoVisualStyle.FLOWER_PNG,
    val flower: FlowerStyle = FlowerStyle.AMBER_LILY,
    val vinylStyle: VinylStyle = VinylStyle.CLASSIC_BLACK,
    val animeStyle: AnimeStyle = AnimeStyle.DUSK_STREET,
    val customAnimeMediaUri: String? = null,
    val animeBgPreset: AnimeBgPreset = AnimeBgPreset.NIGHT_STREET,
    val animeCustomBgUri: String? = null,
    val animeCustomBgIsVideo: Boolean = false,
    val animeBgDim: Float = 0.42f,
    val animeBgBlur: Float = 0.0f,
    val animeBgZoom: Float = 1.0f,
    val animeCharScale: Float = 1.0f,
    val animeCharOffsetX: Float = 0.0f,
    val animeCharOffsetY: Float = 0.0f,
    val animeCharOpacity: Float = 1.0f,
    val animeCharGlow: Float = 0.72f,
    val animeCharTone: AnimeColorTone = AnimeColorTone.ORIGINAL,
    val animeBlinkEnabled: Boolean = true,
    val animeBlinkIntervalSec: Float = 3.8f,
    val animeBlinkDurationMs: Int = 520,
    val animeSlowCloseEnabled: Boolean = false,
    val animeSlowCloseTransitionSec: Float = 1.4f,
    val animeSlowCloseHoldSec: Float = 2.0f,
    val animeSlowCloseIntervalSec: Float = 3.5f,
    val rotateFlower: Boolean = true,
    val editMotion: VideoEditMotion = VideoEditMotion.WAVE,
    val effectIntensity: Float = 0.55f,
    /** Multi-layer VALORA Visual Effects Studio stack (replaces all legacy rain/snow fields). */
    val vfxLayers: List<ActiveVfxLayer> = listOf(ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA)),
    /** Export resolution & frame rate (no forced watermark). */
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    val exportQuality: VideoExportQuality = VideoExportQuality.FHD_1080P,
    val exportFps: Int = 30,
    val showWatermark: Boolean = false,
    val appleBgMode: AppleBgMode = AppleBgMode.PRESET,
    val applePreset: SharePreset = SharePreset.OLIVE_SMOKE,
    val appleBgBlur: Float = 0.40f,
    val appleBgDarken: Float = 0.15f,
    val appleCardBlur: Float = 0.50f,
    val fullSong: Boolean = false,
    val startMs: Long = 0L,
    val durationSec: Int = 30,
) {
    fun withVideoTemplate(template: VideoTemplatePreset): MusicVideoConfig =
        when (template) {
            VideoTemplatePreset.BUNGA -> copy(
                videoTemplate = VideoTemplatePreset.BUNGA,
                visualStyle = VideoVisualStyle.FLOWER_PNG,
            )
            VideoTemplatePreset.ANIME_CINEMATIC -> copy(
                videoTemplate = VideoTemplatePreset.ANIME_CINEMATIC,
                visualStyle = VideoVisualStyle.ANIME,
                textSide = VideoTextSide.RIGHT,
                font = VideoTemplatePreset.ANIME_CINEMATIC.recommendedFont,
            )
            VideoTemplatePreset.TYPOGRAPHY_CODING -> copy(
                videoTemplate = VideoTemplatePreset.TYPOGRAPHY_CODING,
                visualStyle = VideoVisualStyle.TYPOGRAPHY_CODING,
                vfxLayers = emptyList(),
            )
        }

    fun effectiveAspectRatio(): VideoAspectRatio =
        if (visualStyle == VideoVisualStyle.APPLE_PLAYING) VideoAspectRatio.PORTRAIT_9_16 else aspectRatio

    fun isPortraitMode(): Boolean = effectiveAspectRatio() == VideoAspectRatio.PORTRAIT_9_16

    fun aspectBadge(): String = effectiveAspectRatio().badge

    fun previewWidth(): Int = effectiveAspectRatio().previewW

    fun previewHeight(): Int = effectiveAspectRatio().previewH

    fun exportWidth(): Int = when (effectiveAspectRatio()) {
        VideoAspectRatio.LANDSCAPE_16_9 -> exportQuality.longSide
        VideoAspectRatio.PORTRAIT_9_16 -> exportQuality.shortSide
        VideoAspectRatio.SQUARE_1_1 -> exportQuality.shortSide
    }

    fun exportHeight(): Int = when (effectiveAspectRatio()) {
        VideoAspectRatio.LANDSCAPE_16_9 -> exportQuality.shortSide
        VideoAspectRatio.PORTRAIT_9_16 -> exportQuality.longSide
        VideoAspectRatio.SQUARE_1_1 -> exportQuality.shortSide
    }

    fun clipEndMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (startMs + durationSec * 1000L).coerceAtMost(safeDur)
    }

    fun clipLengthMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (clipEndMs(safeDur) - startMs).coerceAtLeast(5_000L)
    }
}
