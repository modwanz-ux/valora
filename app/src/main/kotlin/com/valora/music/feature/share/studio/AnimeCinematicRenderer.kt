package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import com.valora.music.R
import com.valora.music.feature.share.Gfx
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

enum class AnimeAmbientMotion {
    CITY_BOKEH,
    RAIN_STREAKS,
    SAKURA_PETALS,
    NEON_DRIZZLE,
    PASSING_LIGHTS,
    STARLIGHT_DRIFT,
}

/**
 * 30 curated transparent-background Anime character cutouts (15 Cowok + 15 Cewek).
 * Each character pairs a crisp open-eye RGBA WebP with a pixel-locked closed-eye RGBA WebP
 * rendered via a zero-ghosting vertical upper-eyelid curtain sweep with manual blink speed & interval.
 */
enum class AnimeStyle(
    val openAsset: String,
    val closedAsset: String,
    val isFemale: Boolean,
    val eyeTop: Float,
    val eyeBot: Float,
    val eyeSplitX: Float,
    val leftEyeTop: Float,
    val leftEyeBot: Float,
    val rightEyeTop: Float,
    val rightEyeBot: Float,
    val label: String,
    val subtitle: String,
    val accentColor: Int,
    val rimColor: Int,
    val ambientMotion: AnimeAmbientMotion,
    val lightX: Float,
    val lightY: Float,
) {
    // --- 6 Karakter Awal ---
    DUSK_STREET(
        openAsset = "anime/char_dusk_glasses_open.webp",
        closedAsset = "anime/char_dusk_glasses_closed.webp",
        isFemale = false,
        eyeTop = 0.207f,
        eyeBot = 0.285f,
        eyeSplitX = 0.642f,
        leftEyeTop = 0.211f,
        leftEyeBot = 0.264f,
        rightEyeTop = 0.229f,
        rightEyeBot = 0.281f,
        label = "Dusk Glasses",
        subtitle = "Karakter anime monokrom berkacamata dengan aura putih lembut.",
        accentColor = 0xFFE5E7EB.toInt(),
        rimColor = 0xFFFFF8E7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    CYAN_RAIN(
        openAsset = "anime/char_cyan_hoodie_open.webp",
        closedAsset = "anime/char_cyan_hoodie_closed.webp",
        isFemale = false,
        eyeTop = 0.190f,
        eyeBot = 0.250f,
        eyeSplitX = 0.444f,
        leftEyeTop = 0.196f,
        leftEyeBot = 0.247f,
        rightEyeTop = 0.193f,
        rightEyeBot = 0.244f,
        label = "Cyan Hoodie",
        subtitle = "Karakter hoodie gelap dengan pantulan cahaya biru malam.",
        accentColor = 0xFF38BDF8.toInt(),
        rimColor = 0xFFE0F7FF.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.28f,
        lightY = 0.16f,
    ),
    MOONLIT_SAKURA(
        openAsset = "anime/char_moonlit_girl_open.webp",
        closedAsset = "anime/char_moonlit_girl_closed.webp",
        isFemale = true,
        eyeTop = 0.229f,
        eyeBot = 0.322f,
        eyeSplitX = 0.617f,
        leftEyeTop = 0.239f,
        leftEyeBot = 0.319f,
        rightEyeTop = 0.253f,
        rightEyeBot = 0.308f,
        label = "Moonlit Girl",
        subtitle = "Gadis anime berambut panjang dengan cahaya rembulan lembut.",
        accentColor = 0xFFF472B6.toInt(),
        rimColor = 0xFFFFF1F2.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    NEON_ROOFTOP(
        openAsset = "anime/char_neon_youth_open.webp",
        closedAsset = "anime/char_neon_youth_closed.webp",
        isFemale = false,
        eyeTop = 0.203f,
        eyeBot = 0.264f,
        eyeSplitX = 0.421f,
        leftEyeTop = 0.222f,
        leftEyeBot = 0.261f,
        rightEyeTop = 0.207f,
        rightEyeBot = 0.250f,
        label = "Neon Youth",
        subtitle = "Karakter headphone bergaya malam modern.",
        accentColor = 0xFFE879F9.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.28f,
        lightY = 0.24f,
    ),
    RAINY_TRAIN(
        openAsset = "anime/char_sakura_breeze_open.webp",
        closedAsset = "anime/char_sakura_breeze_closed.webp",
        isFemale = true,
        eyeTop = 0.215f,
        eyeBot = 0.368f,
        eyeSplitX = 0.424f,
        leftEyeTop = 0.236f,
        leftEyeBot = 0.310f,
        rightEyeTop = 0.240f,
        rightEyeBot = 0.293f,
        label = "Sakura Breeze",
        subtitle = "Gadis anime berambut pink lembut bernuansa sakura.",
        accentColor = 0xFFFDA4AF.toInt(),
        rimColor = 0xFFFFF1F2.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.25f,
        lightY = 0.20f,
    ),
    STARRY_HORIZON(
        openAsset = "anime/char_starry_coat_open.webp",
        closedAsset = "anime/char_starry_coat_closed.webp",
        isFemale = false,
        eyeTop = 0.221f,
        eyeBot = 0.275f,
        eyeSplitX = 0.394f,
        leftEyeTop = 0.237f,
        leftEyeBot = 0.275f,
        rightEyeTop = 0.225f,
        rightEyeBot = 0.265f,
        label = "Starry Coat",
        subtitle = "Karakter mantel gelap menatap langit malam berbintang.",
        accentColor = 0xFF818CF8.toInt(),
        rimColor = 0xFFE0E7FF.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.24f,
        lightY = 0.18f,
    ),

    // --- 11 Karakter Cowok Baru ---
    MIDNIGHT_SCARF(
        openAsset = "anime/char_midnight_scarf_open.webp",
        closedAsset = "anime/char_midnight_scarf_closed.webp",
        isFemale = false,
        eyeTop = 0.218f,
        eyeBot = 0.276f,
        eyeSplitX = 0.464f,
        leftEyeTop = 0.232f,
        leftEyeBot = 0.272f,
        rightEyeTop = 0.219f,
        rightEyeBot = 0.257f,
        label = "Midnight Scarf",
        subtitle = "Cowok mantel musim dingin & syal rajut bernuansa sendu.",
        accentColor = 0xFF94A3B8.toInt(),
        rimColor = 0xFFF8FAFC.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.24f,
        lightY = 0.20f,
    ),
    SILVER_RAIN(
        openAsset = "anime/char_silver_rain_open.webp",
        closedAsset = "anime/char_silver_rain_closed.webp",
        isFemale = false,
        eyeTop = 0.176f,
        eyeBot = 0.239f,
        eyeSplitX = 0.457f,
        leftEyeTop = 0.194f,
        leftEyeBot = 0.236f,
        rightEyeTop = 0.178f,
        rightEyeBot = 0.224f,
        label = "Silver Rain",
        subtitle = "Cowok rambut perak & turtleneck hitam elegan.",
        accentColor = 0xFFCBD5E1.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.26f,
        lightY = 0.18f,
    ),
    LOFI_CAP(
        openAsset = "anime/char_lofi_cap_open.webp",
        closedAsset = "anime/char_lofi_cap_closed.webp",
        isFemale = false,
        eyeTop = 0.185f,
        eyeBot = 0.256f,
        eyeSplitX = 0.427f,
        leftEyeTop = 0.203f,
        leftEyeBot = 0.253f,
        rightEyeTop = 0.189f,
        rightEyeBot = 0.239f,
        label = "Lo-Fi Cap",
        subtitle = "Cowok topi terbalik & earphone bergaya santai malam.",
        accentColor = 0xFFFBBF24.toInt(),
        rimColor = 0xFFFEF3C7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.28f,
        lightY = 0.22f,
    ),
    SHADOW_SUIT(
        openAsset = "anime/char_shadow_suit_open.webp",
        closedAsset = "anime/char_shadow_suit_closed.webp",
        isFemale = false,
        eyeTop = 0.175f,
        eyeBot = 0.232f,
        eyeSplitX = 0.398f,
        leftEyeTop = 0.189f,
        leftEyeBot = 0.228f,
        rightEyeTop = 0.178f,
        rightEyeBot = 0.222f,
        label = "Shadow Suit",
        subtitle = "Cowok jas hitam monokrom dramatis dengan dasi longgar.",
        accentColor = 0xFFE2E8F0.toInt(),
        rimColor = 0xFFFFFFFF.toInt(),
        ambientMotion = AnimeAmbientMotion.PASSING_LIGHTS,
        lightX = 0.24f,
        lightY = 0.20f,
    ),
    AMBER_CARDIGAN(
        openAsset = "anime/char_amber_cardigan_open.webp",
        closedAsset = "anime/char_amber_cardigan_closed.webp",
        isFemale = false,
        eyeTop = 0.193f,
        eyeBot = 0.265f,
        eyeSplitX = 0.455f,
        leftEyeTop = 0.210f,
        leftEyeBot = 0.263f,
        rightEyeTop = 0.196f,
        rightEyeBot = 0.247f,
        label = "Amber Cardigan",
        subtitle = "Cowok berkacamata bulat & kardigan hangat yang tenang.",
        accentColor = 0xFFF59E0B.toInt(),
        rimColor = 0xFFFFFBEB.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    CYBER_TECH(
        openAsset = "anime/char_cyber_tech_open.webp",
        closedAsset = "anime/char_cyber_tech_closed.webp",
        isFemale = false,
        eyeTop = 0.196f,
        eyeBot = 0.274f,
        eyeSplitX = 0.451f,
        leftEyeTop = 0.225f,
        leftEyeBot = 0.271f,
        rightEyeTop = 0.196f,
        rightEyeBot = 0.250f,
        label = "Cyber Tech",
        subtitle = "Cowok rambut putih & jaket techwear beraksen cyan.",
        accentColor = 0xFF22D3EE.toInt(),
        rimColor = 0xFFCFFAFE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.28f,
        lightY = 0.20f,
    ),
    GUITAR_BOY(
        openAsset = "anime/char_guitar_boy_open.webp",
        closedAsset = "anime/char_guitar_boy_closed.webp",
        isFemale = false,
        eyeTop = 0.231f,
        eyeBot = 0.299f,
        eyeSplitX = 0.434f,
        leftEyeTop = 0.242f,
        leftEyeBot = 0.296f,
        rightEyeTop = 0.235f,
        rightEyeBot = 0.290f,
        label = "Indie Guitar",
        subtitle = "Cowok kemeja flanel & strap gitar bernuansa akustik.",
        accentColor = 0xFF60A5FA.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    WHITE_HOODIE(
        openAsset = "anime/char_white_hoodie_open.webp",
        closedAsset = "anime/char_white_hoodie_closed.webp",
        isFemale = false,
        eyeTop = 0.171f,
        eyeBot = 0.249f,
        eyeSplitX = 0.408f,
        leftEyeTop = 0.200f,
        leftEyeBot = 0.246f,
        rightEyeTop = 0.175f,
        rightEyeBot = 0.226f,
        label = "White Hoodie",
        subtitle = "Cowok hoodie putih gaya sketsa manga bersih & estetik.",
        accentColor = 0xFFF1F5F9.toInt(),
        rimColor = 0xFFFFFFFF.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.20f,
    ),
    RAINY_GAKURAN(
        openAsset = "anime/char_rainy_gakuran_open.webp",
        closedAsset = "anime/char_rainy_gakuran_closed.webp",
        isFemale = false,
        eyeTop = 0.182f,
        eyeBot = 0.250f,
        eyeSplitX = 0.581f,
        leftEyeTop = 0.185f,
        leftEyeBot = 0.236f,
        rightEyeTop = 0.197f,
        rightEyeBot = 0.247f,
        label = "Rainy Gakuran",
        subtitle = "Cowok seragam gakuran gelap klasik saat hujan malam.",
        accentColor = 0xFF64748B.toInt(),
        rimColor = 0xFFE2E8F0.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.25f,
        lightY = 0.18f,
    ),
    SILENT_PIANIST(
        openAsset = "anime/char_silent_pianist_open.webp",
        closedAsset = "anime/char_silent_pianist_closed.webp",
        isFemale = false,
        eyeTop = 0.186f,
        eyeBot = 0.244f,
        eyeSplitX = 0.560f,
        leftEyeTop = 0.189f,
        leftEyeBot = 0.224f,
        rightEyeTop = 0.203f,
        rightEyeBot = 0.240f,
        label = "Silent Pianist",
        subtitle = "Cowok rompi formal monokrom dengan nuansa melankolis.",
        accentColor = 0xFFD1D5DB.toInt(),
        rimColor = 0xFFF9FAFB.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.26f,
        lightY = 0.20f,
    ),
    AUTUMN_JACKET(
        openAsset = "anime/char_autumn_jacket_open.webp",
        closedAsset = "anime/char_autumn_jacket_closed.webp",
        isFemale = false,
        eyeTop = 0.193f,
        eyeBot = 0.257f,
        eyeSplitX = 0.465f,
        leftEyeTop = 0.200f,
        leftEyeBot = 0.256f,
        rightEyeTop = 0.196f,
        rightEyeBot = 0.251f,
        label = "Autumn Jacket",
        subtitle = "Cowok jaket bomber & headphone di leher yang hangat.",
        accentColor = 0xFFD97706.toInt(),
        rimColor = 0xFFFEF3C7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.22f,
    ),

    // --- 13 Karakter Cewek Baru ---
    TWILIGHT_PONYTAIL(
        openAsset = "anime/char_twilight_ponytail_open.webp",
        closedAsset = "anime/char_twilight_ponytail_closed.webp",
        isFemale = true,
        eyeTop = 0.194f,
        eyeBot = 0.281f,
        eyeSplitX = 0.378f,
        leftEyeTop = 0.221f,
        leftEyeBot = 0.279f,
        rightEyeTop = 0.199f,
        rightEyeBot = 0.265f,
        label = "Twilight Ponytail",
        subtitle = "Cewek kuncir kuda & jaket denim gelap bergaya malam.",
        accentColor = 0xFF60A5FA.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    GLASS_MONOCHROME(
        openAsset = "anime/char_glass_monochrome_open.webp",
        closedAsset = "anime/char_glass_monochrome_closed.webp",
        isFemale = true,
        eyeTop = 0.231f,
        eyeBot = 0.317f,
        eyeSplitX = 0.572f,
        leftEyeTop = 0.235f,
        leftEyeBot = 0.285f,
        rightEyeTop = 0.254f,
        rightEyeBot = 0.312f,
        label = "Glass Monochrome",
        subtitle = "Cewek rambut bob gaya manga monokrom penuh emosi.",
        accentColor = 0xFFE5E7EB.toInt(),
        rimColor = 0xFFFFFFFF.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    LAVENDER_DREAM(
        openAsset = "anime/char_lavender_dream_open.webp",
        closedAsset = "anime/char_lavender_dream_closed.webp",
        isFemale = true,
        eyeTop = 0.231f,
        eyeBot = 0.314f,
        eyeSplitX = 0.466f,
        leftEyeTop = 0.260f,
        leftEyeBot = 0.311f,
        rightEyeTop = 0.235f,
        rightEyeBot = 0.286f,
        label = "Lavender Dream",
        subtitle = "Cewek rambut lavender bergelombang & sweater rajut krem.",
        accentColor = 0xFFC084FC.toInt(),
        rimColor = 0xFFF3E8FF.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    HEADPHONE_GIRL(
        openAsset = "anime/char_headphone_girl_open.webp",
        closedAsset = "anime/char_headphone_girl_closed.webp",
        isFemale = true,
        eyeTop = 0.210f,
        eyeBot = 0.297f,
        eyeSplitX = 0.446f,
        leftEyeTop = 0.229f,
        leftEyeBot = 0.294f,
        rightEyeTop = 0.212f,
        rightEyeBot = 0.276f,
        label = "Headphone Girl",
        subtitle = "Cewek hoodie gelap & headphone menikmati musik malam.",
        accentColor = 0xFF38BDF8.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    CRIMSON_RIBBON(
        openAsset = "anime/char_crimson_ribbon_open.webp",
        closedAsset = "anime/char_crimson_ribbon_closed.webp",
        isFemale = true,
        eyeTop = 0.232f,
        eyeBot = 0.303f,
        eyeSplitX = 0.424f,
        leftEyeTop = 0.254f,
        leftEyeBot = 0.303f,
        rightEyeTop = 0.236f,
        rightEyeBot = 0.285f,
        label = "Crimson Ribbon",
        subtitle = "Cewek pita merah & mantel hitam bergaya gothic elegan.",
        accentColor = 0xFFF43F5E.toInt(),
        rimColor = 0xFFFFE4E6.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.25f,
        lightY = 0.20f,
    ),
    SUNSET_BERET(
        openAsset = "anime/char_sunset_beret_open.webp",
        closedAsset = "anime/char_sunset_beret_closed.webp",
        isFemale = true,
        eyeTop = 0.261f,
        eyeBot = 0.422f,
        eyeSplitX = 0.601f,
        leftEyeTop = 0.265f,
        leftEyeBot = 0.344f,
        rightEyeTop = 0.269f,
        rightEyeBot = 0.350f,
        label = "Sunset Beret",
        subtitle = "Cewek topi baret & trench coat bernuansa senja.",
        accentColor = 0xFFFB923C.toInt(),
        rimColor = 0xFFFFEDD5.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.24f,
    ),
    SNOW_SCARF(
        openAsset = "anime/char_snow_scarf_open.webp",
        closedAsset = "anime/char_snow_scarf_closed.webp",
        isFemale = true,
        eyeTop = 0.218f,
        eyeBot = 0.304f,
        eyeSplitX = 0.597f,
        leftEyeTop = 0.222f,
        leftEyeBot = 0.292f,
        rightEyeTop = 0.233f,
        rightEyeBot = 0.303f,
        label = "Snow Scarf",
        subtitle = "Cewek rambut putih salju & syal hangat musim dingin.",
        accentColor = 0xFFBAE6FD.toInt(),
        rimColor = 0xFFF0F9FF.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    GLASSES_GIRL(
        openAsset = "anime/char_glasses_girl_open.webp",
        closedAsset = "anime/char_glasses_girl_closed.webp",
        isFemale = true,
        eyeTop = 0.244f,
        eyeBot = 0.339f,
        eyeSplitX = 0.454f,
        leftEyeTop = 0.265f,
        leftEyeBot = 0.336f,
        rightEyeTop = 0.249f,
        rightEyeBot = 0.317f,
        label = "Glasses Cafe",
        subtitle = "Cewek kacamata bulat memegang cangkir kopi hangat.",
        accentColor = 0xFFFBBF24.toInt(),
        rimColor = 0xFFFEF3C7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    NEON_BOMBER(
        openAsset = "anime/char_neon_bomber_open.webp",
        closedAsset = "anime/char_neon_bomber_closed.webp",
        isFemale = true,
        eyeTop = 0.169f,
        eyeBot = 0.254f,
        eyeSplitX = 0.556f,
        leftEyeTop = 0.174f,
        leftEyeBot = 0.231f,
        rightEyeTop = 0.199f,
        rightEyeBot = 0.251f,
        label = "Neon Bomber",
        subtitle = "Cewek rambut biru es & jaket bomber streetwear.",
        accentColor = 0xFF22D3EE.toInt(),
        rimColor = 0xFFCFFAFE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.26f,
        lightY = 0.20f,
    ),
    MOONLIGHT_VEIL(
        openAsset = "anime/char_moonlight_veil_open.webp",
        closedAsset = "anime/char_moonlight_veil_closed.webp",
        isFemale = true,
        eyeTop = 0.217f,
        eyeBot = 0.371f,
        eyeSplitX = 0.441f,
        leftEyeTop = 0.231f,
        leftEyeBot = 0.307f,
        rightEyeTop = 0.219f,
        rightEyeBot = 0.290f,
        label = "Moonlight Tears",
        subtitle = "Cewek sketsa monokrom berair mata penuh penghayatan.",
        accentColor = 0xFFE2E8F0.toInt(),
        rimColor = 0xFFFFFFFF.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    COFFEE_SWEATER(
        openAsset = "anime/char_coffee_sweater_open.webp",
        closedAsset = "anime/char_coffee_sweater_closed.webp",
        isFemale = true,
        eyeTop = 0.232f,
        eyeBot = 0.333f,
        eyeSplitX = 0.551f,
        leftEyeTop = 0.256f,
        leftEyeBot = 0.317f,
        rightEyeTop = 0.250f,
        rightEyeBot = 0.331f,
        label = "Coffee Sweater",
        subtitle = "Cewek sweater rajut cokelat memegang cangkir hangat.",
        accentColor = 0xFFD97706.toInt(),
        rimColor = 0xFFFEF3C7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    STARLIGHT_HAORI(
        openAsset = "anime/char_starlight_haori_open.webp",
        closedAsset = "anime/char_starlight_haori_closed.webp",
        isFemale = true,
        eyeTop = 0.215f,
        eyeBot = 0.353f,
        eyeSplitX = 0.585f,
        leftEyeTop = 0.237f,
        leftEyeBot = 0.283f,
        rightEyeTop = 0.229f,
        rightEyeBot = 0.294f,
        label = "Starlight Haori",
        subtitle = "Cewek berhaori motif bunga malam biru elegan.",
        accentColor = 0xFF818CF8.toInt(),
        rimColor = 0xFFE0E7FF.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    DUSK_WOLFCUT(
        openAsset = "anime/char_dusk_wolfcut_open.webp",
        closedAsset = "anime/char_dusk_wolfcut_closed.webp",
        isFemale = true,
        eyeTop = 0.165f,
        eyeBot = 0.292f,
        eyeSplitX = 0.443f,
        leftEyeTop = 0.193f,
        leftEyeBot = 0.247f,
        rightEyeTop = 0.168f,
        rightEyeBot = 0.225f,
        label = "Dusk Wolfcut",
        subtitle = "Cewek rambut wolfcut & kaos oversized gaya street modern.",
        accentColor = 0xFFA78BFA.toInt(),
        rimColor = 0xFFEDE9FE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.26f,
        lightY = 0.20f,
    ),
}

/**
 * Transparent Anime Cutout + Customizable Background renderer used identically by Live Preview & MP4 Export.
 *
 * Layer stack:
 * 1. Customizable Background (Night Street photo, Midnight Blue, Pure Dark, Album Cover, or User Photo/Video)
 *    with manual Zoom, Blur, and Dim controls.
 * 2. Subtle atmospheric bokeh/rain/petals behind the character.
 * 3. Transparent Anime Character (30 built-in dual-sprite cutouts or custom PNG/GIF/WebP) with signature
 *    soft glowing outer silhouette halo, ZERO-GHOSTING vertical eyelid curtain blink with manual interval
 *    & speed controls, plus manual Scale, X/Y Position, Opacity, Glow, and Color Tone.
 */
internal object AnimeCinematicRenderer {

    private val drawableCache = ConcurrentHashMap<Int, Bitmap>()
    private val assetCache = LinkedHashMap<String, Bitmap>(12, 0.75f, true)
    private val assetLock = Any()
    private val thumbCache = ConcurrentHashMap<AnimeStyle, Bitmap>()
    private val glowCache = WeakHashMap<Bitmap, Bitmap>()
    private val glowLock = Any()

    private val particles = Array(48) { i ->
        fun h(s: Double): Float {
            val v = sin(s) * 43758.5453123
            return (v - floor(v)).toFloat()
        }
        floatArrayOf(
            h(i * 17.3 + 2.1),
            h(i * 31.7 + 9.4),
            h(i * 53.9 + 5.7),
            h(i * 79.1 + 13.2),
        )
    }

    fun loadDrawable(context: Context, @DrawableRes resId: Int): Bitmap? {
        drawableCache[resId]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
        if (bmp != null) drawableCache[resId] = bmp
        return bmp
    }

    private fun loadAssetBitmap(context: Context, assetPath: String): Bitmap? {
        synchronized(assetLock) {
            assetCache[assetPath]?.let { cached ->
                if (!cached.isRecycled) return cached
            }
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            context.assets.open(assetPath).use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }.getOrNull() ?: return null

        synchronized(assetLock) {
            assetCache[assetPath] = bmp
            // Keep max 8 full-res character sprites (~4 characters open+closed) in RAM
            while (assetCache.size > 8) {
                val oldestKey = assetCache.entries.firstOrNull()?.key ?: break
                if (oldestKey == assetPath) break
                assetCache.remove(oldestKey)
            }
        }
        return bmp
    }

    /** Lightweight transparent RGBA portrait thumbnail for the 3-column Anime picker grid. */
    fun loadThumbnail(context: Context, style: AnimeStyle): Bitmap? {
        thumbCache[style]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = 2
        }
        val decoded = runCatching {
            context.assets.open(style.openAsset).use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }.getOrNull() ?: return null
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, 150, 200, true)
        }.getOrDefault(decoded)
        if (scaled != decoded && !decoded.isRecycled) decoded.recycle()
        thumbCache[style] = scaled
        return scaled
    }

    /**
     * Builds & caches a software-blurred silhouette halo bitmap from the character's alpha channel.
     */
    private fun getOrBuildGlowBitmap(src: Bitmap): Bitmap? {
        synchronized(glowLock) {
            glowCache[src]?.let { if (!it.isRecycled) return it }
            val pad = 16
            val smallW = (src.width / 3).coerceIn(64, 200)
            val smallH = (src.height / 3).coerceIn(64, 260)
            val outW = smallW + pad * 2
            val outH = smallH + pad * 2
            val alphaSmall = runCatching {
                val scaled = Bitmap.createScaledBitmap(src, smallW, smallH, true)
                val alpha = scaled.extractAlpha()
                if (scaled != src) scaled.recycle()
                alpha
            }.getOrNull() ?: return null

            val glowBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(glowBmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                color = Color.WHITE
                maskFilter = BlurMaskFilter(11f, BlurMaskFilter.Blur.NORMAL)
            }
            c.drawBitmap(alphaSmall, pad.toFloat(), pad.toFloat(), p)
            alphaSmall.recycle()
            glowCache[src] = glowBmp
            return glowBmp
        }
    }

    /**
     * Computes normalized blink closure in [0f..1f] from real-time user settings:
     * - animeBlinkEnabled: on/off
     * - animeBlinkIntervalSec: seconds between blinks (1.2s..10.0s)
     * - animeBlinkDurationMs: total blink duration in ms (80ms..600ms)
     */
    private fun smootherstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * x * (x * (x * 6f - 15f) + 10f)
    }

    private fun computeBlinkProgress(tSec: Float, config: MusicVideoConfig): Float {
        // Priority 1: Slow emotional eye-close mode ("Memejamkan Mata")
        if (config.animeSlowCloseEnabled) {
            val closeSec = config.animeSlowCloseTransitionSec.coerceIn(0.4f, 3.5f)
            val openSec = (closeSec * 1.08f).coerceAtMost(3.8f)
            val holdSec = config.animeSlowCloseHoldSec.coerceIn(0.3f, 6.0f)
            val openPauseSec = config.animeSlowCloseIntervalSec.coerceIn(0.8f, 8.0f)
            val totalCycle = openPauseSec + closeSec + holdSec + openSec
            // Start first slow close gently around 0.8s so user immediately sees the smooth motion
            val leadIn = (openPauseSec * 0.35f).coerceAtMost(0.85f)
            val cycleT = ((tSec % totalCycle) + totalCycle) % totalCycle
            val elapsed = cycleT - leadIn
            if (elapsed < 0f) return 0f
            return when {
                // Slow, silky upper-eyelid descent (0 -> 1)
                elapsed < closeSec -> smootherstep01(elapsed / closeSec)
                // Peaceful closed-eye hold
                elapsed < closeSec + holdSec -> 1f
                // Slow, graceful upper-eyelid opening (1 -> 0)
                elapsed < closeSec + holdSec + openSec -> {
                    val openElapsed = elapsed - closeSec - holdSec
                    smootherstep01(1f - (openElapsed / openSec))
                }
                else -> 0f
            }
        }

        // Priority 2: Standard natural blink ("Kedipan Mata")
        if (!config.animeBlinkEnabled) return 0f
        val interval = config.animeBlinkIntervalSec.coerceIn(1.5f, 10.0f)
        val durSec = (config.animeBlinkDurationMs.coerceIn(180, 1200) / 1000f).coerceAtMost(interval * 0.72f)
        // First blink triggers gently around 0.9s (or 35% of interval) so user sees immediate feedback
        val blinkStart = (interval * 0.35f).coerceAtMost(0.90f)
        val cycleT = ((tSec % interval) + interval) % interval
        val elapsed = cycleT - blinkStart
        if (elapsed < 0f || elapsed > durSec) return 0f

        val u = (elapsed / durSec).coerceIn(0f, 1f)
        return when {
            // Slow, graceful upper-eyelid descent (0 -> 1) with quintic easing
            u < 0.45f -> smootherstep01(u / 0.45f)
            // Soft natural full-closed rest
            u <= 0.54f -> 1f
            // Gentle, slightly slower eyelid opening (1 -> 0) for cinematic feel
            else -> smootherstep01((1f - u) / 0.46f)
        }
    }

    fun drawScene(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tSec: Float,
        config: MusicVideoConfig,
        coverBitmap: Bitmap? = null,
        mediaCache: StudioMediaCache? = null,
        exactExport: Boolean = false,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val tMs = tSec * 1000f
        val style = config.animeStyle
        val eff = config.effectIntensity.coerceIn(0.15f, 1.0f)

        // 1. CUSTOMIZABLE BACKGROUND LAYER
        drawCustomBackground(
            context = context,
            canvas = canvas,
            wf = wf,
            hf = hf,
            tSec = tSec,
            tMs = tMs.toLong(),
            config = config,
            coverBitmap = coverBitmap,
            mediaCache = mediaCache,
            exactExport = exactExport,
        )

        // 2. SUBTLE ATMOSPHERIC DEPTH BEHIND CHARACTER
        drawAtmosphere(canvas, wf, hf, tSec, style, eff * 0.55f)

        // 3. TRANSPARENT ANIME CHARACTER CUTOUT + ZERO-GHOSTING BLINK + OUTER GLOW
        if (!config.customAnimeMediaUri.isNullOrBlank()) {
            val animSeq = AnimatedMediaDecoder.loadCustomUri(context, config.customAnimeMediaUri)
            val customBmp = animSeq?.frameAt(tMs)
            if (customBmp != null && !customBmp.isRecycled) {
                drawTransparentCharacter(
                    canvas = canvas,
                    wf = wf,
                    hf = hf,
                    tSec = tSec,
                    openBmp = customBmp,
                    closedBmp = null,
                    blinkProgress = 0f,
                    config = config,
                    style = style,
                )
            }
            return
        }

        val openBmp = loadAssetBitmap(context, style.openAsset) ?: return
        val blinkProgress = computeBlinkProgress(tSec, config)
        val closedBmp = if (blinkProgress > 0.005f) {
            loadAssetBitmap(context, style.closedAsset)
        } else {
            null
        }
        if (!openBmp.isRecycled) {
            drawTransparentCharacter(
                canvas = canvas,
                wf = wf,
                hf = hf,
                tSec = tSec,
                openBmp = openBmp,
                closedBmp = closedBmp?.takeIf { !it.isRecycled },
                blinkProgress = blinkProgress,
                config = config,
                style = style,
            )
        }
    }

    private fun drawCustomBackground(
        context: Context,
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        tMs: Long,
        config: MusicVideoConfig,
        coverBitmap: Bitmap?,
        mediaCache: StudioMediaCache?,
        exactExport: Boolean,
    ) {
        val customBgBmp: Bitmap? = when {
            !config.animeCustomBgUri.isNullOrBlank() && mediaCache != null -> {
                if (config.animeCustomBgIsVideo) {
                    mediaCache.loadVideoFrame(config.animeCustomBgUri, tMs, exactExport)
                } else {
                    mediaCache.loadImage(config.animeCustomBgUri, 1920)
                }
            }
            config.animeBgPreset == AnimeBgPreset.NIGHT_STREET -> {
                loadDrawable(context, R.drawable.bg_anime_night_street)
            }
            config.animeBgPreset == AnimeBgPreset.ALBUM_COVER -> {
                coverBitmap?.takeIf { !it.isRecycled }
            }
            else -> null
        }

        if (customBgBmp != null && !customBgBmp.isRecycled) {
            val bgToDraw = if (config.animeBgBlur > 0.04f) {
                fastBlurBitmap(customBgBmp, config.animeBgBlur)
            } else {
                customBgBmp
            }
            val srcRatio = bgToDraw.width.toFloat() / bgToDraw.height.toFloat().coerceAtLeast(1f)
            val dstRatio = wf / hf.coerceAtLeast(1f)
            val zoom = config.animeBgZoom.coerceIn(1.0f, 2.0f) * (1.03f + 0.012f * sin(tSec * 0.25f))
            val drawW: Float
            val drawH: Float
            if (srcRatio > dstRatio) {
                drawH = hf * zoom
                drawW = drawH * srcRatio
            } else {
                drawW = wf * zoom
                drawH = drawW / srcRatio
            }
            val driftX = sin(tSec * 0.22f) * wf * 0.008f
            val driftY = cos(tSec * 0.18f) * hf * 0.006f
            val left = (wf - drawW) * 0.5f + driftX
            val top = (hf - drawH) * 0.5f + driftY
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bgToDraw, null, RectF(left, top, left + drawW, top + drawH), bgPaint)
            if (bgToDraw != customBgBmp && !bgToDraw.isRecycled) {
                bgToDraw.recycle()
            }
        } else if (config.animeBgPreset == AnimeBgPreset.MIDNIGHT_BLUE) {
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    0f,
                    hf,
                    intArrayOf(0xFF0C1A36.toInt(), 0xFF071022.toInt(), 0xFF03050A.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, wf, hf, grad)
        } else {
            // PURE_DARK
            canvas.drawColor(0xFF06070A.toInt())
        }

        // User-controlled dim overlay for clean lyric readability
        val dimAlpha = config.animeBgDim.coerceIn(0f, 0.90f)
        if (dimAlpha > 0.01f) {
            canvas.drawColor(Gfx.withAlpha(Color.BLACK, dimAlpha))
        }

        // Soft cinematic vignette
        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                wf * 0.5f,
                hf * 0.45f,
                max(wf, hf) * 0.78f,
                intArrayOf(Color.TRANSPARENT, 0x66000000),
                floatArrayOf(0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, vig)
    }

    private fun drawTransparentCharacter(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        openBmp: Bitmap,
        closedBmp: Bitmap?,
        blinkProgress: Float,
        config: MusicVideoConfig,
        style: AnimeStyle,
    ) {
        val scale = config.animeCharScale.coerceIn(0.45f, 1.55f)
        val aspect = openBmp.width.toFloat() / openBmp.height.toFloat().coerceAtLeast(1f)
        val drawH = hf * 0.96f * scale
        val drawW = drawH * aspect

        val textRight = config.textSide == VideoTextSide.RIGHT
        val defaultCenterX = if (textRight) wf * 0.24f else wf * 0.76f
        val floatY = sin(tSec * 1.15f) * hf * 0.007f
        val swayX = cos(tSec * 0.75f) * wf * 0.003f

        val cx = defaultCenterX + config.animeCharOffsetX * wf + swayX
        val bottomY = hf * 1.03f + config.animeCharOffsetY * hf + floatY
        val left = cx - drawW * 0.5f
        val top = bottomY - drawH
        val dst = RectF(left, top, left + drawW, bottomY)

        val charAlpha = (config.animeCharOpacity.coerceIn(0.20f, 1.0f) * 255f).toInt().coerceIn(0, 255)
        val glowStrength = config.animeCharGlow.coerceIn(0f, 1.0f)

        // Signature soft luminous white/cream outer silhouette aura
        if (glowStrength > 0.02f) {
            val glowBmp = getOrBuildGlowBitmap(openBmp)
            if (glowBmp != null && !glowBmp.isRecycled) {
                val padX = drawW * (16f / ((openBmp.width / 3f).coerceIn(64f, 200f)))
                val padY = drawH * (16f / ((openBmp.height / 3f).coerceIn(64f, 260f)))
                val expand = 0.014f * glowStrength
                val glowRect = RectF(
                    dst.left - padX - drawW * expand,
                    dst.top - padY - drawH * expand,
                    dst.right + padX + drawW * expand,
                    dst.bottom + padY + drawH * expand,
                )
                val pulse = 0.88f + 0.12f * sin(tSec * 1.4f)
                val glowTint = if (config.animeCharTone == AnimeColorTone.COOL_NIGHT) 0xFFBAE6FD.toInt() else style.rimColor
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (225f * glowStrength * pulse * (charAlpha / 255f)).toInt().coerceIn(0, 255)
                    colorFilter = PorterDuffColorFilter(glowTint, PorterDuff.Mode.SRC_IN)
                }
                canvas.drawBitmap(glowBmp, null, glowRect, glowPaint)
                if (glowStrength > 0.35f) {
                    val innerRect = RectF(
                        dst.left - padX * 0.72f,
                        dst.top - padY * 0.72f,
                        dst.right + padX * 0.72f,
                        dst.bottom + padY * 0.72f,
                    )
                    glowPaint.alpha = (165f * glowStrength * (charAlpha / 255f)).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(glowBmp, null, innerRect, glowPaint)
                }
            }
        }

        // Character bitmap with ZERO-GHOSTING vertical upper-eyelid curtain blink
        val charPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = charAlpha
            colorFilter = buildToneFilter(config.animeCharTone)
        }

        // Build smooth, face-protected wind-blown hair mesh (identical verts for open & closed sprites)
        val meshCols = 10
        val meshRows = 14
        val verts = buildHairWindMesh(
            dst = dst,
            tSec = tSec,
            isFemale = style.isFemale,
            eyeTop = style.eyeTop,
            eyeBot = style.eyeBot,
            cols = meshCols,
            rows = meshRows,
        )

        if (closedBmp == null || blinkProgress <= 0.005f) {
            // Fully open eyes with smooth flowing hair
            canvas.drawBitmapMesh(openBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
        } else if (blinkProgress >= 0.995f) {
            // Fully closed eyes (100% opaque, zero double-eye ghosting) with matching hair mesh
            canvas.drawBitmapMesh(closedBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
        } else {
            // Synchronized dual-eye upper-eyelid curtain wipe:
            // Left and right eyes each track their own exact [top..bot] bounds using the same progress p,
            // so tilted/3-4 angle heads ALWAYS close and open BOTH eyes in perfect lockstep (never one-eye wink).
            val p = ((blinkProgress - 0.005f) / 0.99f).coerceIn(0f, 1f)
            val splitX = floor(dst.left + dst.width() * style.eyeSplitX)
            val leftCurtainY = dst.top + dst.height() * (style.leftEyeTop + (style.leftEyeBot - style.leftEyeTop) * p)
            val rightCurtainY = dst.top + dst.height() * (style.rightEyeTop + (style.rightEyeBot - style.rightEyeTop) * p)

            val xMin = dst.left - drawW * 0.06f
            val xMax = dst.right + drawW * 0.06f
            val yMin = dst.top - drawH * 0.04f
            val yMax = dst.bottom + drawH * 0.04f

            // Left half (xMin .. splitX)
            canvas.save()
            canvas.clipRect(xMin, yMin, splitX, leftCurtainY)
            canvas.drawBitmapMesh(closedBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
            canvas.restore()

            canvas.save()
            canvas.clipRect(xMin, leftCurtainY, splitX, yMax)
            canvas.drawBitmapMesh(openBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
            canvas.restore()

            // Right half (splitX .. xMax)
            canvas.save()
            canvas.clipRect(splitX, yMin, xMax, rightCurtainY)
            canvas.drawBitmapMesh(closedBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
            canvas.restore()

            canvas.save()
            canvas.clipRect(splitX, rightCurtainY, xMax, yMax)
            canvas.drawBitmapMesh(openBmp, meshCols, meshRows, verts, 0, null, 0, charPaint)
            canvas.restore()
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Generates a silky, organic wind-blown hair deformation mesh for both Male (Cowok) and Female (Cewek)
     * anime characters while keeping the central face/eyes/mouth box 100% rigid (zero distortion, zero blink ghosting).
     */
    private fun buildHairWindMesh(
        dst: RectF,
        tSec: Float,
        isFemale: Boolean,
        eyeTop: Float,
        eyeBot: Float,
        cols: Int,
        rows: Int,
    ): FloatArray {
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        val w = dst.width()
        val h = dst.height()

        // Smooth breeze gust envelope so wind feels natural & alive, not robotic
        val gust = 0.78f + 0.22f * sin(tSec * 0.85f)
        val faceTop = (eyeTop - 0.04f).coerceAtLeast(0.08f)
        val faceBot = (eyeBot + 0.13f).coerceAtMost(0.54f)

        var idx = 0
        for (r in 0..rows) {
            val v = r.toFloat() / rows.toFloat()
            val baseY = dst.top + v * h

            // Vertical hair envelope differs naturally between long-haired female & shorter-haired male characters
            val hairZoneV = if (isFemale) {
                // Crown + long flowing locks down to mid-torso, tapering cleanly to 0 near bottom
                val topIn = smoothstep(0.00f, 0.06f, v)
                val botOut = 1f - smoothstep(0.56f, 0.80f, v)
                topIn * botOut
            } else {
                // Crown, bangs & neck/collar hair tips, tapering cleanly to 0 across shoulders/chest
                val topIn = smoothstep(0.00f, 0.05f, v)
                val botOut = 1f - smoothstep(0.32f, 0.50f, v)
                topIn * botOut
            }

            // Crown / top-hair breeze (above forehead/eyes)
            val crownZone = 1f - smoothstep(faceTop - 0.03f, faceTop + 0.04f, v)

            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val baseX = dst.left + u * w

                // Rigid central face protection (0.0 inside face/eyes/nose/mouth, 1.0 outside)
                val distFromCenterX = kotlin.math.abs(u - 0.50f)
                val outsideFaceX = smoothstep(0.14f, 0.25f, distFromCenterX)
                val outsideFaceY = 1f - (smoothstep(faceTop - 0.03f, faceTop + 0.02f, v) * (1f - smoothstep(faceBot - 0.03f, faceBot + 0.04f, v)))
                val faceMask = max(outsideFaceX, outsideFaceY).coerceIn(0f, 1f)

                // Combine side/back hair weight + crown hair weight
                val sideHairWeight = hairZoneV * outsideFaceX
                val crownHairWeight = crownZone * (0.45f + 0.55f * outsideFaceX)
                val weight = max(sideHairWeight, crownHairWeight) * faceMask

                // Dual-harmonic traveling wind wave (silky ripple down hair strands)
                val wave1 = sin(tSec * (if (isFemale) 2.25f else 2.55f) - v * (if (isFemale) 5.6f else 4.8f) + u * 1.5f)
                val wave2 = sin(tSec * (if (isFemale) 3.90f else 4.20f) - v * 8.2f - u * 2.1f) * 0.32f
                val ampX = w * (if (isFemale) 0.0155f else 0.0098f) * gust
                val ampY = h * (if (isFemale) 0.0036f else 0.0024f) * gust

                val dx = (wave1 + wave2) * ampX * weight
                val dy = cos(tSec * 2.1f - v * 4.5f + u * 2.2f) * ampY * weight

                verts[idx++] = baseX + dx
                verts[idx++] = baseY + dy
            }
        }
        return verts
    }

    private fun buildToneFilter(tone: AnimeColorTone): ColorMatrixColorFilter? =
        when (tone) {
            AnimeColorTone.ORIGINAL -> null
            AnimeColorTone.MONOCHROME -> ColorMatrixColorFilter(
                ColorMatrix().apply {
                    setSaturation(0f)
                },
            )
            AnimeColorTone.COOL_NIGHT -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0.86f, 0f, 0f, 0f, -6f,
                        0f, 0.94f, 0f, 0f, 2f,
                        0f, 0f, 1.12f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
            AnimeColorTone.WARM_DUSK -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.10f, 0f, 0f, 0f, 10f,
                        0f, 1.00f, 0f, 0f, 2f,
                        0f, 0f, 0.84f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

    private fun fastBlurBitmap(src: Bitmap, amount: Float): Bitmap {
        val factor = (1f - amount.coerceIn(0f, 1f) * 0.88f).coerceIn(0.08f, 0.55f)
        val sw = (src.width * factor).toInt().coerceIn(24, 320)
        val sh = (src.height * factor).toInt().coerceIn(24, 240)
        return runCatching {
            val down = Bitmap.createScaledBitmap(src, sw, sh, true)
            val up = Bitmap.createScaledBitmap(down, (sw * 2).coerceAtMost(640), (sh * 2).coerceAtMost(480), true)
            if (down != src && down != up) down.recycle()
            up
        }.getOrDefault(src)
    }

    private fun drawAtmosphere(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        style: AnimeStyle,
        eff: Float,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style.ambientMotion) {
            AnimeAmbientMotion.CITY_BOKEH -> {
                for (i in 0 until 20) {
                    val p = particles[i]
                    val x = ((p[0] + tSec * (0.008f + p[2] * 0.01f)) % 1.12f - 0.06f) * wf
                    val y = (p[1] + sin(tSec * (0.5f + p[3]) + i) * 0.025f) * hf
                    val r = wf * (0.006f + p[2] * 0.014f)
                    val twinkle = 0.45f + 0.55f * sin(tSec * (1.2f + p[3] * 1.4f) + i * 2.1f)
                    val col = if (i % 3 == 0) style.accentColor else style.rimColor
                    paint.shader = RadialGradient(
                        x, y, r,
                        intArrayOf(Gfx.withAlpha(col, 0.28f * eff * twinkle), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(x, y, r, paint)
                }
            }
            AnimeAmbientMotion.RAIN_STREAKS, AnimeAmbientMotion.NEON_DRIZZLE -> {
                paint.shader = null
                paint.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 28) {
                    val p = particles[i]
                    val speed = 0.55f + p[2] * 0.75f
                    val y = ((p[1] + tSec * speed) % 1.15f - 0.08f) * hf
                    val x = ((p[0] - tSec * speed * 0.14f) % 1.15f + 1.15f) % 1.15f * wf
                    val len = hf * (0.028f + p[3] * 0.036f)
                    paint.strokeWidth = max(1f, wf * (0.0009f + p[2] * 0.0008f))
                    val col = if (style.ambientMotion == AnimeAmbientMotion.NEON_DRIZZLE && i % 4 == 0) {
                        style.accentColor
                    } else {
                        style.rimColor
                    }
                    paint.color = Gfx.withAlpha(col, (0.12f + p[3] * 0.16f) * eff)
                    canvas.drawLine(x, y, x - len * 0.14f, y + len, paint)
                }
            }
            AnimeAmbientMotion.SAKURA_PETALS -> {
                paint.shader = null
                for (i in 0 until 22) {
                    val p = particles[i]
                    val x = ((p[0] + tSec * (0.03f + p[2] * 0.035f) + sin(tSec * 1.3f + i) * 0.02f) % 1.15f - 0.08f) * wf
                    val y = ((p[1] + tSec * (0.045f + p[3] * 0.04f)) % 1.15f - 0.08f) * hf
                    val rx = wf * (0.004f + p[2] * 0.004f)
                    val ry = rx * 0.55f
                    val rot = (tSec * (35f + p[3] * 55f) + i * 37f) % 360f
                    paint.color = Gfx.withAlpha(if (i % 3 == 0) 0xFFFFE4E6.toInt() else style.accentColor, 0.45f * eff)
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(rot)
                    canvas.drawOval(RectF(-rx, -ry, rx, ry), paint)
                    canvas.restore()
                }
            }
            AnimeAmbientMotion.PASSING_LIGHTS -> {
                for (i in 0 until 10) {
                    val p = particles[i]
                    val x = (((p[0] - tSec * (0.20f + p[2] * 0.25f)) % 1.3f + 1.3f) % 1.3f - 0.15f) * wf
                    val y = (0.20f + p[1] * 0.55f) * hf
                    val len = wf * (0.08f + p[3] * 0.10f)
                    val hStreak = hf * (0.006f + p[2] * 0.008f)
                    val col = if (i % 2 == 0) style.accentColor else style.rimColor
                    paint.shader = LinearGradient(
                        x - len, y, x + len, y,
                        intArrayOf(Color.TRANSPARENT, Gfx.withAlpha(col, 0.22f * eff), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRoundRect(RectF(x - len, y - hStreak, x + len, y + hStreak), hStreak, hStreak, paint)
                }
            }
            AnimeAmbientMotion.STARLIGHT_DRIFT -> {
                paint.shader = null
                for (i in 0 until 32) {
                    val p = particles[i]
                    val x = p[0] * wf
                    val y = (p[1] * 0.65f) * hf
                    val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(tSec * (1.5f + p[3] * 2.5f) + i * 4.2f))
                    val r = max(1f, wf * (0.0012f + p[2] * 0.0016f))
                    paint.color = Gfx.withAlpha(if (i % 4 == 0) style.accentColor else Color.WHITE, 0.50f * eff * twinkle)
                    canvas.drawCircle(x, y, r, paint)
                }
            }
        }
    }
}
