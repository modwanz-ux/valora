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
    JAKARTA("Jakarta", "plus_jakarta_sans", 700),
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
        "Bunga PNG",
        "Bunga realistis bercahaya di latar gelap, teks & lirik di samping.",
        1920,
        1080,
        "16:9",
    ),
    VINYL_DISC(
        "Kaset Bulat",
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

data class SyncedLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

data class MusicVideoConfig(
    val username: String = "",
    val showVerifiedBadge: Boolean = true,
    val showAppleLyrics: Boolean = true,
    val textSide: VideoTextSide = VideoTextSide.RIGHT,
    val font: StudioFont = StudioFont.JAKARTA,
    val videoTemplate: VideoTemplatePreset = VideoTemplatePreset.BUNGA,
    val visualStyle: VideoVisualStyle = VideoVisualStyle.FLOWER_PNG,
    val flower: FlowerStyle = FlowerStyle.AMBER_LILY,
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
    val animeBlinkIntervalSec: Float = 3.6f,
    val animeBlinkDurationMs: Int = 220,
    val rotateFlower: Boolean = true,
    val editMotion: VideoEditMotion = VideoEditMotion.WAVE,
    val effectIntensity: Float = 0.55f,
    /** Multi-layer VALORA Visual Effects Studio stack (replaces all legacy rain/snow fields). */
    val vfxLayers: List<ActiveVfxLayer> = listOf(ActiveVfxLayer.defaultFor(VfxEffect.HUJAN_DI_KACA)),
    /** Export resolution & frame rate (no forced watermark). */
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
    /** Full manual multi-layer & timeline GAYA Studio project. */
    val gayaProject: GayaProject = GayaProject(),
) {
    fun withVideoTemplate(template: VideoTemplatePreset, clipDurSec: Float = durationSec.toFloat()): MusicVideoConfig =
        when (template) {
            VideoTemplatePreset.BUNGA -> copy(
                videoTemplate = VideoTemplatePreset.BUNGA,
                visualStyle = VideoVisualStyle.FLOWER_PNG,
                gayaProject = gayaProject.copy(enabled = false),
            )
            VideoTemplatePreset.ANIME_CINEMATIC -> copy(
                videoTemplate = VideoTemplatePreset.ANIME_CINEMATIC,
                visualStyle = VideoVisualStyle.ANIME,
                textSide = VideoTextSide.RIGHT,
                font = VideoTemplatePreset.ANIME_CINEMATIC.recommendedFont,
                gayaProject = gayaProject.copy(enabled = false),
            )
        }

    fun isPortraitMode(): Boolean =
        if (gayaProject.enabled) {
            gayaProject.aspectRatio == GayaAspectRatio.RATIO_9_16 || gayaProject.aspectRatio == GayaAspectRatio.RATIO_4_5
        } else {
            visualStyle == VideoVisualStyle.APPLE_PLAYING
        }

    fun aspectBadge(): String =
        if (gayaProject.enabled) gayaProject.aspectRatio.label else visualStyle.aspectBadge

    fun previewWidth(): Int =
        if (gayaProject.enabled) gayaProject.aspectRatio.previewWidth()
        else if (isPortraitMode()) 540 else 854

    fun previewHeight(): Int =
        if (gayaProject.enabled) gayaProject.aspectRatio.previewHeight()
        else if (isPortraitMode()) 960 else 480

    fun exportWidth(): Int =
        if (gayaProject.enabled) gayaProject.aspectRatio.widthFor(exportQuality)
        else if (isPortraitMode()) exportQuality.shortSide else exportQuality.longSide

    fun exportHeight(): Int =
        if (gayaProject.enabled) gayaProject.aspectRatio.heightFor(exportQuality)
        else if (isPortraitMode()) exportQuality.longSide else exportQuality.shortSide

    fun clipEndMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (startMs + durationSec * 1000L).coerceAtMost(safeDur)
    }

    fun clipLengthMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (clipEndMs(safeDur) - startMs).coerceAtLeast(5_000L)
    }
}
