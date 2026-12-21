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
}

enum class VideoTextSide(val label: String) {
    RIGHT("Teks Kanan"),
    LEFT("Teks Kiri"),
}

enum class VideoEditMotion(val label: String) {
    WAVE("Gelombang"),
    SMOOTH("Halus"),
}

/** 6 professional real-rain-on-glass presets with tailored optical physics & default slider values. */
enum class RainAnimationStyle(
    val number: String,
    val label: String,
    val desc: String,
    val defaultIntensity: Float,
    val defaultSpeed: Float,
    val defaultSize: Float,
    val defaultOpacity: Float,
    val defaultBlur: Float,
    val defaultGlow: Float,
) {
    HUJAN_DI_KACA(
        number = "1",
        label = "Hujan di Kaca",
        desc = "Tetesan air di permukaan kaca.",
        defaultIntensity = 0.65f,
        defaultSpeed = 0.30f,
        defaultSize = 0.55f,
        defaultOpacity = 0.75f,
        defaultBlur = 0.20f,
        defaultGlow = 0.15f,
    ),
    BUTIRAN_AIR(
        number = "2",
        label = "Butiran Air",
        desc = "Butiran air menempel di kaca.",
        defaultIntensity = 0.50f,
        defaultSpeed = 0.10f,
        defaultSize = 0.70f,
        defaultOpacity = 0.85f,
        defaultBlur = 0.08f,
        defaultGlow = 0.15f,
    ),
    ALIRAN_AIR_KACA(
        number = "3",
        label = "Aliran Air di Kaca",
        desc = "Air mengalir membentuk garis.",
        defaultIntensity = 0.55f,
        defaultSpeed = 0.35f,
        defaultSize = 0.45f,
        defaultOpacity = 0.80f,
        defaultBlur = 0.12f,
        defaultGlow = 0.18f,
    ),
    TETESAN_MENGALIR(
        number = "4",
        label = "Tetesan Air Mengalir",
        desc = "Tetesan air turun perlahan.",
        defaultIntensity = 0.40f,
        defaultSpeed = 0.20f,
        defaultSize = 0.80f,
        defaultOpacity = 0.90f,
        defaultBlur = 0.05f,
        defaultGlow = 0.15f,
    ),
    KACA_BASAH(
        number = "5",
        label = "Efek Kaca Basah",
        desc = "Efek permukaan kaca yang basah.",
        defaultIntensity = 0.75f,
        defaultSpeed = 0.05f,
        defaultSize = 0.40f,
        defaultOpacity = 0.65f,
        defaultBlur = 0.30f,
        defaultGlow = 0.20f,
    ),
    JEJAK_ALIRAN_HUJAN(
        number = "6",
        label = "Jejak Aliran Hujan",
        desc = "Jejak air memanjang di kaca.",
        defaultIntensity = 0.70f,
        defaultSpeed = 0.45f,
        defaultSize = 0.35f,
        defaultOpacity = 0.75f,
        defaultBlur = 0.15f,
        defaultGlow = 0.25f,
    ),
}

/** 25 cinematic Snow visual styles with tailored crystals, bokeh, mist, glow, and motion physics. */
enum class SnowStyle(
    val number: String,
    val label: String,
    val desc: String,
    val speedMul: Float = 1.0f,
    val sizeMul: Float = 1.0f,
    val countMul: Float = 1.0f,
    val wind: Float = 0.12f,
    val tintA: Int = 0xFFFFFFFF.toInt(),
    val tintB: Int = 0xFFE2E8F0.toInt(),
    val crystalRatio: Float = 0.35f,
    val sparkle: Float = 0.15f,
    val bokehRatio: Float = 0.10f,
    val mistAlpha: Float = 0f,
    val glowBoost: Float = 0.18f,
) {
    KRISTAL_LEMBUT(
        "01",
        "Salju Kristal Lembut",
        "Tetesan salju kecil berbentuk kristal putih transparan yang turun perlahan dengan sedikit blur.",
        speedMul = 0.75f,
        sizeMul = 0.90f,
        crystalRatio = 0.70f,
    ),
    BERCAHAYA(
        "02",
        "Salju Bercahaya",
        "Partikel salju putih berkilauan turun perlahan dengan kilau tipis seperti berlian.",
        speedMul = 0.80f,
        sparkle = 0.72f,
        glowBoost = 0.55f,
    ),
    SLOW_MOTION(
        "03",
        "Salju Slow Motion",
        "Butiran salju kecil dan sedang melayang turun sangat lambat dengan gerak samping alami.",
        speedMul = 0.34f,
        sizeMul = 1.08f,
        wind = 0.25f,
    ),
    CAHAYA_BULAN(
        "04",
        "Salju di Bawah Cahaya Bulan",
        "Salju putih transparan berjatuhan di bawah pencahayaan biru keperakan.",
        speedMul = 0.82f,
        tintA = 0xFFE0F2FE.toInt(),
        tintB = 0xFF93C5FD.toInt(),
        sparkle = 0.45f,
        glowBoost = 0.35f,
    ),
    KABUT_PUTIH(
        "05",
        "Salju Kabut Putih",
        "Tetesan salju tipis bercampur kabut putih transparan yang bergerak perlahan.",
        speedMul = 0.72f,
        sizeMul = 0.82f,
        mistAlpha = 0.28f,
    ),
    KRISTAL_BERLIAN(
        "06",
        "Salju Kristal Berlian",
        "Butiran kristal mini dengan pantulan cahaya putih dan silver yang elegan.",
        speedMul = 0.85f,
        sizeMul = 0.92f,
        tintA = 0xFFFFFFFF.toInt(),
        tintB = 0xFFCBD5E1.toInt(),
        crystalRatio = 0.85f,
        sparkle = 0.82f,
    ),
    MENGAMBANG(
        "07",
        "Salju Mengambang",
        "Partikel salju kecil melayang dan berputar perlahan di sekitar layar.",
        speedMul = 0.25f,
        sizeMul = 0.86f,
        wind = 0.45f,
        crystalRatio = 0.45f,
    ),
    BOKEH_DREAMY(
        "08",
        "Salju Bokeh Dreamy",
        "Butiran salju bercampur lingkaran cahaya bokeh putih lembut dekat & jauh kamera.",
        speedMul = 0.78f,
        sizeMul = 1.25f,
        bokehRatio = 0.58f,
        glowBoost = 0.48f,
    ),
    TIPIS_MINIMALIS(
        "09",
        "Salju Tipis Minimalis",
        "Tetesan salju putih sangat kecil dengan jumlah sedikit agar teks lirik tetap fokus.",
        speedMul = 0.70f,
        sizeMul = 0.62f,
        countMul = 0.42f,
        crystalRatio = 0.25f,
    ),
    BERKILAU_PERAK(
        "10",
        "Salju Berkilau Perak",
        "Partikel salju silver metalik berjatuhan dengan kilauan lembut profesional.",
        speedMul = 0.86f,
        tintA = 0xFFF1F5F9.toInt(),
        tintB = 0xFF94A3B8.toInt(),
        crystalRatio = 0.55f,
        sparkle = 0.65f,
        glowBoost = 0.36f,
    ),
    ANGIN_MUSIM_DINGIN(
        "11",
        "Salju Angin Musim Dingin",
        "Butiran salju bergerak turun secara diagonal mengikuti hembusan angin lembut.",
        speedMul = 1.18f,
        wind = 0.88f,
        countMul = 1.20f,
    ),
    AURORA(
        "12",
        "Salju Aurora",
        "Partikel salju putih transparan dengan pantulan cahaya biru, ungu, dan hijau aurora.",
        speedMul = 0.82f,
        tintA = 0xFF34D399.toInt(),
        tintB = 0xFFA855F7.toInt(),
        sparkle = 0.40f,
        glowBoost = 0.52f,
    ),
    DEPAN_KAMERA(
        "13",
        "Salju di Depan Kamera",
        "Butiran salju besar dan kecil melewati kamera dengan kedalaman 3D dan blur depan.",
        speedMul = 0.95f,
        sizeMul = 1.38f,
        bokehRatio = 0.48f,
    ),
    KRISTAL_BERPUTAR(
        "14",
        "Salju Kristal Berputar",
        "Setiap butiran berbentuk kristal kecil yang berputar perlahan saat turun.",
        speedMul = 0.78f,
        sizeMul = 1.12f,
        crystalRatio = 0.95f,
    ),
    CAHAYA_PUTIH(
        "15",
        "Salju Cahaya Putih",
        "Tetesan salju bercahaya putih lembut turun seperti serpihan cahaya dengan glow tipis.",
        speedMul = 0.80f,
        tintA = 0xFFFFFFFF.toInt(),
        tintB = 0xFFF8FAFC.toInt(),
        glowBoost = 0.72f,
    ),
    MALAM_ROMANTIS(
        "16",
        "Salju Malam Romantis",
        "Salju putih kecil berjatuhan di latar gelap dengan pencahayaan biru malam romantis.",
        speedMul = 0.74f,
        sizeMul = 0.84f,
        tintA = 0xFFDBEAFE.toInt(),
        tintB = 0xFF60A5FA.toInt(),
        glowBoost = 0.38f,
    ),
    EMBUN_KRISTAL(
        "17",
        "Salju Embun Kristal",
        "Partikel menyerupai kristal es dan embun kecil dengan pantulan cahaya transparan halus.",
        speedMul = 0.72f,
        sizeMul = 0.88f,
        tintA = 0xFFE0F2FE.toInt(),
        tintB = 0xFFFFFFFF.toInt(),
        crystalRatio = 0.65f,
        sparkle = 0.38f,
    ),
    BINTANG_MINI(
        "18",
        "Salju Bintang Mini",
        "Tetesan salju bercampur partikel bintang mini yang berkilau sesekali tanpa mengganggu lirik.",
        speedMul = 0.76f,
        sizeMul = 0.90f,
        sparkle = 0.92f,
        glowBoost = 0.42f,
    ),
    KABUT_SINEMATIK(
        "19",
        "Salju Kabut Sinematik",
        "Salju tipis berjatuhan di depan lapisan kabut bergerak perlahan seperti film romantis.",
        speedMul = 0.76f,
        sizeMul = 0.86f,
        mistAlpha = 0.36f,
        bokehRatio = 0.22f,
    ),
    HUJAN_KRISTAL(
        "20",
        "Salju Hujan Kristal",
        "Partikel kristal putih transparan turun dengan variasi ukuran, kecepatan, & kilau es.",
        speedMul = 1.24f,
        sizeMul = 1.04f,
        countMul = 1.25f,
        crystalRatio = 0.82f,
        sparkle = 0.55f,
    ),
    BERDENYUT_CAHAYA(
        "21",
        "Salju Berdenyut Cahaya",
        "Butiran salju turun perlahan dengan intensitas cahaya yang berdenyut lembut mengikuti musik.",
        speedMul = 0.74f,
        glowBoost = 0.65f,
        sparkle = 0.45f,
    ),
    MELAYANG_MELINGKAR(
        "22",
        "Salju Melayang Melingkar",
        "Partikel salju bergerak turun sambil membentuk pusaran melingkar yang lembut.",
        speedMul = 0.68f,
        sizeMul = 0.95f,
        crystalRatio = 0.50f,
    ),
    FROST_GLASS(
        "23",
        "Salju Frost Glass",
        "Efek kristal es transparan di atas kaca dengan serpihan membesar & blur di depan kamera.",
        speedMul = 0.72f,
        sizeMul = 1.28f,
        tintA = 0xFFE0F2FE.toInt(),
        tintB = 0xFFBAE6FD.toInt(),
        crystalRatio = 0.75f,
        bokehRatio = 0.42f,
        mistAlpha = 0.20f,
    ),
    HEAVENLY_GLOW(
        "24",
        "Salju Heavenly Glow",
        "Butiran salju putih bercahaya dengan pancaran cahaya lembut putih keemasan.",
        speedMul = 0.70f,
        sizeMul = 1.08f,
        tintA = 0xFFFFFBEB.toInt(),
        tintB = 0xFFFDE68A.toInt(),
        glowBoost = 0.80f,
        sparkle = 0.60f,
    ),
    ULTRA_PREMIUM_CINEMATIC(
        "25",
        "Salju Ultra Premium Cinematic",
        "Kombinasi kristal salju, partikel silver, bokeh lembut, kabut tipis, & kedalaman 3D.",
        speedMul = 0.78f,
        sizeMul = 1.12f,
        countMul = 1.28f,
        tintA = 0xFFFFFFFF.toInt(),
        tintB = 0xFFCBD5E1.toInt(),
        crystalRatio = 0.62f,
        sparkle = 0.65f,
        bokehRatio = 0.35f,
        mistAlpha = 0.22f,
        glowBoost = 0.58f,
    ),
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
    val visualStyle: VideoVisualStyle = VideoVisualStyle.FLOWER_PNG,
    val flower: FlowerStyle = FlowerStyle.AMBER_LILY,
    val rotateFlower: Boolean = true,
    val editMotion: VideoEditMotion = VideoEditMotion.WAVE,
    val enableRipple: Boolean = true,
    val enableRaindrops: Boolean = true,
    val rainStyle: RainAnimationStyle = RainAnimationStyle.HUJAN_DI_KACA,
    val rainIntensity: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultIntensity,
    val rainSpeed: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultSpeed,
    val rainSize: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultSize,
    val rainOpacity: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultOpacity,
    val rainBlur: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultBlur,
    val rainGlow: Float = RainAnimationStyle.HUJAN_DI_KACA.defaultGlow,
    val enableSnow: Boolean = false,
    val snowStyle: SnowStyle = SnowStyle.KRISTAL_LEMBUT,
    val snowIntensity: Float = 0.60f,
    val snowSpeed: Float = 1.0f,
    val snowSize: Float = 1.0f,
    val snowOpacity: Float = 0.85f,
    val snowBlur: Float = 0.25f,
    val effectIntensity: Float = 0.55f,
    val appleBgMode: AppleBgMode = AppleBgMode.PRESET,
    val applePreset: SharePreset = SharePreset.OLIVE_SMOKE,
    val appleBgBlur: Float = 0.40f,
    val appleBgDarken: Float = 0.15f,
    val appleCardBlur: Float = 0.50f,
    val fullSong: Boolean = false,
    val startMs: Long = 0L,
    val durationSec: Int = 30,
) {
    fun withRainPreset(preset: RainAnimationStyle): MusicVideoConfig = copy(
        rainStyle = preset,
        rainIntensity = preset.defaultIntensity,
        rainSpeed = preset.defaultSpeed,
        rainSize = preset.defaultSize,
        rainOpacity = preset.defaultOpacity,
        rainBlur = preset.defaultBlur,
        rainGlow = preset.defaultGlow,
    )

    fun clipEndMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (startMs + durationSec * 1000L).coerceAtMost(safeDur)
    }

    fun clipLengthMs(songDurationMs: Long): Long {
        val safeDur = songDurationMs.coerceAtLeast(15_000L)
        return if (fullSong) safeDur else (clipEndMs(safeDur) - startMs).coerceAtLeast(5_000L)
    }
}
