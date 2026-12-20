package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Typeface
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

/** 13 lyric fonts mapped directly to VALORA's bundled res/font/*.ttf files (zero new font assets). */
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
        "Bunga berputar pelan di latar angkasa, teks di samping.",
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
        "Hanya player: sampul, progres, kontrol & volume, jalan sesuai lagu. Tanpa lirik. Format 9:16.",
        1080,
        1920,
        "9:16",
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

enum class AppleBgMode(val label: String) {
    PRESET("Preset"),
    COVER_BLUR("Sampul Blur"),
    PHOTO("Pilih Foto"),
}

/** 10 procedural flower palettes matching the 2x5 flower picker grid in the reference video. */
enum class FlowerStyle(
    val outerColor: Int,
    val midColor: Int,
    val innerColor: Int,
    val coreColor: Int,
    val petals: Int,
    val pointed: Boolean,
) {
    WHITE_DAHLIA(0xFFF4F6F8.toInt(), 0xFFD9E1E8.toInt(), 0xFFFFFFFF.toInt(), 0xFFE6C25A.toInt(), 18, true),
    RAINBOW_DAHLIA(0xFFFF6B35.toInt(), 0xFFD9389A.toInt(), 0xFF3E8BFF.toInt(), 0xFFFFD166.toInt(), 20, true),
    PINK_DAHLIA(0xFFE6399B.toInt(), 0xFFFF75C3.toInt(), 0xFFFFC1E3.toInt(), 0xFFFFD166.toInt(), 18, true),
    SKY_DAHLIA(0xFF289DF5.toInt(), 0xFF66C7FF.toInt(), 0xFFC2EBFF.toInt(), 0xFFFFE066.toInt(), 18, true),
    CRIMSON_DAHLIA(0xFFBD1B6B.toInt(), 0xFFEB428B.toInt(), 0xFFFF96C5.toInt(), 0xFFFFC857.toInt(), 16, true),
    PURPLE_ANEMONE(0xFF9C72E8.toInt(), 0xFFC4A8FF.toInt(), 0xFFE3D5FF.toInt(), 0xFF2B1C47.toInt(), 10, false),
    RED_ROSE(0xFF9E0B1C.toInt(), 0xFFD91E36.toInt(), 0xFFFF5964.toInt(), 0xFF660708.toInt(), 14, false),
    ROYAL_BLUE(0xFF1236C4.toInt(), 0xFF2D5BFF.toInt(), 0xFF7AA0FF.toInt(), 0xFF0A1A5E.toInt(), 16, true),
    EMERALD_BLOOM(0xFF067A52.toInt(), 0xFF10B981.toInt(), 0xFF6EE7B7.toInt(), 0xFF053D2B.toInt(), 16, true),
    CREAM_MUM(0xFFE8DFC5.toInt(), 0xFFF7F2E1.toInt(), 0xFFFFFDF7.toInt(), 0xFFD4A745.toInt(), 20, true),
}

data class SyncedLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

data class MusicVideoConfig(
    val username: String = "",
    val textSide: VideoTextSide = VideoTextSide.RIGHT,
    val font: StudioFont = StudioFont.JAKARTA,
    val visualStyle: VideoVisualStyle = VideoVisualStyle.FLOWER_PNG,
    val flower: FlowerStyle = FlowerStyle.RAINBOW_DAHLIA,
    val rotateFlower: Boolean = true,
    val editMotion: VideoEditMotion = VideoEditMotion.WAVE,
    val effectIntensity: Float = 0.40f,
    val appleBgMode: AppleBgMode = AppleBgMode.PRESET,
    val applePreset: SharePreset = SharePreset.OLIVE_SMOKE,
    val appleBgBlur: Float = 0.40f,
    val appleBgDarken: Float = 0.15f,
    val appleCardBlur: Float = 0.50f,
    val fullSong: Boolean = false,
    val startMs: Long = 0L,
    val durationSec: Int = 30,
) {
    fun clipEndMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (startMs + durationSec * 1000L).coerceAtMost(safeDur)
    }

    fun clipLengthMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (clipEndMs(safeDur) - startMs).coerceAtLeast(5_000L)
    }
}
