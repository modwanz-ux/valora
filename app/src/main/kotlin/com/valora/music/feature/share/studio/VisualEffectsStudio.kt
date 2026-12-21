package com.valora.music.feature.share.studio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * VALORA Visual Effects Studio — 100% Free CapCut-Style Video Effects Catalog,
 * 18 Manual Adjustment Parameters, Multi-Layer Stack & Local Preset/Favorite Persistence.
 */

enum class VfxCategory(val id: String, val label: String) {
    HUJAN("hujan", "Hujan"),
    SALJU("salju", "Salju"),
    AIR("air", "Air & Bawah Air"),
    CAHAYA("cahaya", "Cahaya & Sinematik"),
    PARTIKEL("partikel", "Partikel & Atmosfer"),
    ALAM("alam", "Alam & Cuaca"),
    KREATIF("kreatif", "Kreatif"),
}

enum class VfxParam(val id: String, val label: String, val defaultVal: Float = 0.50f) {
    INTENSITY("intensity", "Intensitas", 0.65f),
    SPEED("speed", "Kecepatan", 0.35f),
    SIZE("size", "Ukuran", 0.55f),
    OPACITY("opacity", "Opacity", 0.78f),
    BLUR("blur", "Blur", 0.20f),
    GLOW("glow", "Glow", 0.20f),
    DENSITY("density", "Density", 0.60f),
    DIRECTION("direction", "Direction", 0.50f),
    ROTATION("rotation", "Rotation", 0.25f),
    DISTANCE("distance", "Distance", 0.45f),
    BRIGHTNESS("brightness", "Brightness", 0.50f),
    CONTRAST("contrast", "Contrast", 0.50f),
    SATURATION("saturation", "Saturation", 0.50f),
    TEMPERATURE("temperature", "Temperature", 0.50f),
    COLOR("color", "Color", 0.55f),
    SCALE("scale", "Scale", 0.50f),
    SPREAD("spread", "Spread", 0.50f),
    SHARPNESS("sharpness", "Sharpness", 0.50f),
}

enum class VideoExportQuality(val label: String, val shortSide: Int, val longSide: Int) {
    HD_720P("720p", 720, 1280),
    FHD_1080P("1080p", 1080, 1920),
}

private val RAIN_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.OPACITY, VfxParam.BLUR, VfxParam.GLOW,
)
private val RAIN_DIR_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.DIRECTION, VfxParam.BLUR, VfxParam.GLOW,
)
private val SNOW_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.DIRECTION, VfxParam.BLUR,
)
private val WATER_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SCALE, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.COLOR, VfxParam.BLUR,
)
private val LIGHT_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.SPREAD, VfxParam.ROTATION, VfxParam.TEMPERATURE, VfxParam.COLOR, VfxParam.BRIGHTNESS,
)
private val PARTICLE_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.DENSITY, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.SPREAD, VfxParam.DIRECTION,
)
private val NATURE_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.DENSITY, VfxParam.OPACITY, VfxParam.DIRECTION, VfxParam.ROTATION, VfxParam.TEMPERATURE,
)
private val CREATIVE_PARAMS = listOf(
    VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DISTANCE, VfxParam.BLUR, VfxParam.BRIGHTNESS, VfxParam.CONTRAST, VfxParam.SATURATION, VfxParam.SHARPNESS,
)

enum class VfxEffect(
    val id: String,
    val label: String,
    val category: VfxCategory,
    val thumbTop: Int,
    val thumbBot: Int,
    val accentColor: Int,
    val supportedParams: List<VfxParam>,
    val defaults: Map<VfxParam, Float> = emptyMap(),
) {
    // A. HUJAN (12)
    HUJAN_DI_KACA(
        "hujan_di_kaca", "Hujan di Kaca", VfxCategory.HUJAN,
        0xFF0A1624.toInt(), 0xFF1F364C.toInt(), 0xFF9CD6FF.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.65f, VfxParam.SPEED to 0.30f, VfxParam.SIZE to 0.55f, VfxParam.OPACITY to 0.75f, VfxParam.BLUR to 0.20f, VfxParam.GLOW to 0.15f),
    ),
    BUTIRAN_AIR(
        "butiran_air", "Butiran Air", VfxCategory.HUJAN,
        0xFF071A22.toInt(), 0xFF102C36.toInt(), 0xFFD8F4FF.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.50f, VfxParam.SPEED to 0.10f, VfxParam.SIZE to 0.70f, VfxParam.OPACITY to 0.85f, VfxParam.BLUR to 0.08f, VfxParam.GLOW to 0.15f),
    ),
    ALIRAN_AIR_DI_KACA(
        "aliran_air_kaca", "Aliran Air di Kaca", VfxCategory.HUJAN,
        0xFF0B253A.toInt(), 0xFF3E7CA6.toInt(), 0xFFAEE2FF.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.55f, VfxParam.SPEED to 0.35f, VfxParam.SIZE to 0.45f, VfxParam.OPACITY to 0.80f, VfxParam.BLUR to 0.12f, VfxParam.GLOW to 0.18f),
    ),
    TETESAN_AIR_MENGALIR(
        "tetesan_air_mengalir", "Tetesan Air Mengalir", VfxCategory.HUJAN,
        0xFF1E2B36.toInt(), 0xFF475B6C.toInt(), 0xFFE2F2FF.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.40f, VfxParam.SPEED to 0.20f, VfxParam.SIZE to 0.80f, VfxParam.OPACITY to 0.90f, VfxParam.BLUR to 0.05f, VfxParam.GLOW to 0.15f),
    ),
    EFEK_KACA_BASAH(
        "efek_kaca_basah", "Efek Kaca Basah", VfxCategory.HUJAN,
        0xFF8C6942.toInt(), 0xFF5D7890.toInt(), 0xFFFFD89C.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.75f, VfxParam.SPEED to 0.05f, VfxParam.SIZE to 0.40f, VfxParam.OPACITY to 0.65f, VfxParam.BLUR to 0.30f, VfxParam.GLOW to 0.20f),
    ),
    JEJAK_ALIRAN_HUJAN(
        "jejak_aliran_hujan", "Jejak Aliran Hujan", VfxCategory.HUJAN,
        0xFF0A141E.toInt(), 0xFF3A1D1B.toInt(), 0xFFFF8854.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.70f, VfxParam.SPEED to 0.45f, VfxParam.SIZE to 0.35f, VfxParam.OPACITY to 0.75f, VfxParam.BLUR to 0.15f, VfxParam.GLOW to 0.25f),
    ),
    HUJAN_SINEMATIK(
        "hujan_sinematik", "Hujan Sinematik", VfxCategory.HUJAN,
        0xFF09131F.toInt(), 0xFF1A314A.toInt(), 0xFF7EC8FF.toInt(), RAIN_DIR_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.68f, VfxParam.SPEED to 0.55f, VfxParam.SIZE to 0.50f, VfxParam.OPACITY to 0.78f, VfxParam.DENSITY to 0.65f, VfxParam.DIRECTION to 0.58f, VfxParam.BLUR to 0.18f, VfxParam.GLOW to 0.22f),
    ),
    HUJAN_LEBAT(
        "hujan_lebat", "Hujan Lebat", VfxCategory.HUJAN,
        0xFF071018.toInt(), 0xFF1B2B3A.toInt(), 0xFFB8DCFF.toInt(), RAIN_DIR_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.90f, VfxParam.SPEED to 0.80f, VfxParam.SIZE to 0.55f, VfxParam.OPACITY to 0.82f, VfxParam.DENSITY to 0.90f, VfxParam.DIRECTION to 0.62f, VfxParam.BLUR to 0.22f, VfxParam.GLOW to 0.12f),
    ),
    GERIMIS_LEMBUT(
        "gerimis_lembut", "Gerimis Lembut", VfxCategory.HUJAN,
        0xFF121C26.toInt(), 0xFF283A4B.toInt(), 0xFFCBE4F8.toInt(), RAIN_DIR_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.38f, VfxParam.SPEED to 0.25f, VfxParam.SIZE to 0.30f, VfxParam.OPACITY to 0.65f, VfxParam.DENSITY to 0.45f, VfxParam.DIRECTION to 0.52f, VfxParam.BLUR to 0.12f, VfxParam.GLOW to 0.10f),
    ),
    TETESAN_AIR_MAKRO(
        "tetesan_air_makro", "Tetesan Air Makro", VfxCategory.HUJAN,
        0xFF081822.toInt(), 0xFF1C3C4C.toInt(), 0xFFE8FAFF.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.55f, VfxParam.SPEED to 0.12f, VfxParam.SIZE to 0.92f, VfxParam.OPACITY to 0.92f, VfxParam.BLUR to 0.14f, VfxParam.GLOW to 0.20f),
    ),
    HUJAN_NEON(
        "hujan_neon", "Hujan Pantulan Neon", VfxCategory.HUJAN,
        0xFF130B2E.toInt(), 0xFF34104A.toInt(), 0xFF38E8FF.toInt(), RAIN_DIR_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.72f, VfxParam.SPEED to 0.42f, VfxParam.SIZE to 0.52f, VfxParam.OPACITY to 0.82f, VfxParam.DENSITY to 0.68f, VfxParam.DIRECTION to 0.55f, VfxParam.BLUR to 0.16f, VfxParam.GLOW to 0.62f),
    ),
    HUJAN_JENDELA_MALAM(
        "hujan_jendela_malam", "Hujan Jendela Malam", VfxCategory.HUJAN,
        0xFF050A14.toInt(), 0xFF1E1722.toInt(), 0xFFFFB45C.toInt(), RAIN_PARAMS,
        mapOf(VfxParam.INTENSITY to 0.70f, VfxParam.SPEED to 0.28f, VfxParam.SIZE to 0.60f, VfxParam.OPACITY to 0.84f, VfxParam.BLUR to 0.24f, VfxParam.GLOW to 0.34f),
    ),

    // B. SALJU (10)
    SALJU_LEMBUT("salju_lembut", "Salju Lembut", VfxCategory.SALJU, 0xFF132030.toInt(), 0xFF283D54.toInt(), 0xFFF4FAFF.toInt(), SNOW_PARAMS, mapOf(VfxParam.INTENSITY to 0.55f, VfxParam.SPEED to 0.30f, VfxParam.SIZE to 0.45f, VfxParam.OPACITY to 0.80f, VfxParam.DENSITY to 0.55f, VfxParam.DIRECTION to 0.52f, VfxParam.BLUR to 0.20f)),
    SALJU_LEBAT("salju_lebat", "Salju Lebat", VfxCategory.SALJU, 0xFF0E1A28.toInt(), 0xFF263B52.toInt(), 0xFFFFFFFF.toInt(), SNOW_PARAMS, mapOf(VfxParam.INTENSITY to 0.88f, VfxParam.SPEED to 0.72f, VfxParam.SIZE to 0.60f, VfxParam.OPACITY to 0.88f, VfxParam.DENSITY to 0.90f, VfxParam.DIRECTION to 0.68f, VfxParam.BLUR to 0.25f)),
    BUTIRAN_SALJU_MAKRO("butiran_salju_makro", "Butiran Salju Makro", VfxCategory.SALJU, 0xFF112233.toInt(), 0xFF2D4B66.toInt(), 0xFFEAF6FF.toInt(), SNOW_PARAMS, mapOf(VfxParam.INTENSITY to 0.60f, VfxParam.SPEED to 0.24f, VfxParam.SIZE to 0.88f, VfxParam.OPACITY to 0.85f, VfxParam.DENSITY to 0.45f, VfxParam.DIRECTION to 0.50f, VfxParam.BLUR to 0.32f)),
    SALJU_BERKILAU("salju_berkilau", "Salju Berkilau", VfxCategory.SALJU, 0xFF141C30.toInt(), 0xFF2E3C60.toInt(), 0xFFD8F0FF.toInt(), SNOW_PARAMS + VfxParam.GLOW, mapOf(VfxParam.INTENSITY to 0.65f, VfxParam.SPEED to 0.35f, VfxParam.SIZE to 0.50f, VfxParam.OPACITY to 0.88f, VfxParam.DENSITY to 0.62f, VfxParam.DIRECTION to 0.50f, VfxParam.BLUR to 0.14f, VfxParam.GLOW to 0.55f)),
    SALJU_BERPUTAR("salju_berputar", "Salju Berputar", VfxCategory.SALJU, 0xFF0E1826.toInt(), 0xFF21374F.toInt(), 0xFFD0ECFF.toInt(), SNOW_PARAMS + VfxParam.ROTATION, mapOf(VfxParam.INTENSITY to 0.72f, VfxParam.SPEED to 0.58f, VfxParam.SIZE to 0.52f, VfxParam.OPACITY to 0.82f, VfxParam.DENSITY to 0.72f, VfxParam.DIRECTION to 0.62f, VfxParam.BLUR to 0.20f, VfxParam.ROTATION to 0.65f)),
    SALJU_SINEMATIK("salju_sinematik", "Salju Sinematik", VfxCategory.SALJU, 0xFF0B1420.toInt(), 0xFF1E3248.toInt(), 0xFFE2F2FF.toInt(), SNOW_PARAMS + VfxParam.GLOW, mapOf(VfxParam.INTENSITY to 0.70f, VfxParam.SPEED to 0.38f, VfxParam.SIZE to 0.65f, VfxParam.OPACITY to 0.85f, VfxParam.DENSITY to 0.65f, VfxParam.DIRECTION to 0.56f, VfxParam.BLUR to 0.28f, VfxParam.GLOW to 0.30f)),
    SALJU_BOKEH("salju_bokeh", "Salju Efek Bokeh", VfxCategory.SALJU, 0xFF121828.toInt(), 0xFF2D3A58.toInt(), 0xFFFFFFFF.toInt(), SNOW_PARAMS + VfxParam.GLOW, mapOf(VfxParam.INTENSITY to 0.65f, VfxParam.SPEED to 0.28f, VfxParam.SIZE to 0.82f, VfxParam.OPACITY to 0.78f, VfxParam.DENSITY to 0.55f, VfxParam.DIRECTION to 0.50f, VfxParam.BLUR to 0.55f, VfxParam.GLOW to 0.45f)),
    SALJU_MELAYANG("salju_melayang", "Salju Melayang", VfxCategory.SALJU, 0xFF101C2A.toInt(), 0xFF24384E.toInt(), 0xFFE8F4FF.toInt(), SNOW_PARAMS, mapOf(VfxParam.INTENSITY to 0.52f, VfxParam.SPEED to 0.16f, VfxParam.SIZE to 0.48f, VfxParam.OPACITY to 0.76f, VfxParam.DENSITY to 0.50f, VfxParam.DIRECTION to 0.46f, VfxParam.BLUR to 0.22f)),
    KRISTAL_ES("kristal_es", "Kristal Es", VfxCategory.SALJU, 0xFF0C2236.toInt(), 0xFF225072.toInt(), 0xFFA4EAFF.toInt(), SNOW_PARAMS + VfxParam.ROTATION, mapOf(VfxParam.INTENSITY to 0.68f, VfxParam.SPEED to 0.32f, VfxParam.SIZE to 0.64f, VfxParam.OPACITY to 0.86f, VfxParam.DENSITY to 0.58f, VfxParam.DIRECTION to 0.50f, VfxParam.BLUR to 0.10f, VfxParam.ROTATION to 0.55f)),
    EMBUN_BEKU_KACA("embun_beku_kaca", "Embun Beku di Kaca", VfxCategory.SALJU, 0xFF193044.toInt(), 0xFF446E8C.toInt(), 0xFFD4F2FF.toInt(), listOf(VfxParam.INTENSITY, VfxParam.OPACITY, VfxParam.BLUR, VfxParam.SPREAD, VfxParam.GLOW), mapOf(VfxParam.INTENSITY to 0.70f, VfxParam.OPACITY to 0.76f, VfxParam.BLUR to 0.30f, VfxParam.SPREAD to 0.60f, VfxParam.GLOW to 0.28f)),

    // C. AIR DAN BAWAH AIR (10)
    UNDERWATER_EFFECT("underwater_effect", "Underwater Effect", VfxCategory.AIR, 0xFF042436.toInt(), 0xFF0C5876.toInt(), 0xFF3AD8F5.toInt(), WATER_PARAMS),
    UNDERWATER_LIGHT_RAYS("underwater_rays", "Underwater Light Rays", VfxCategory.AIR, 0xFF052B40.toInt(), 0xFF126E8C.toInt(), 0xFF78EEFF.toInt(), WATER_PARAMS + VfxParam.DIRECTION),
    CAUSTIC_WATER("caustic_water", "Caustic Reflections", VfxCategory.AIR, 0xFF073248.toInt(), 0xFF1A7C9E.toInt(), 0xFF98F5FF.toInt(), WATER_PARAMS),
    FLOATING_BUBBLES("floating_bubbles", "Floating Bubbles", VfxCategory.AIR, 0xFF082A3E.toInt(), 0xFF165678.toInt(), 0xFFC2F6FF.toInt(), PARTICLE_PARAMS),
    UNDERWATER_PARTICLES("underwater_particles", "Underwater Particles", VfxCategory.AIR, 0xFF041D2E.toInt(), 0xFF0D4460.toInt(), 0xFF88E4F8.toInt(), PARTICLE_PARAMS),
    WATER_SURFACE_REFLECTIONS("water_surface", "Water Reflections", VfxCategory.AIR, 0xFF0A2438.toInt(), 0xFF20587A.toInt(), 0xFFAADFFF.toInt(), WATER_PARAMS),
    OCEAN_WAVES("ocean_waves", "Ocean Waves", VfxCategory.AIR, 0xFF062034.toInt(), 0xFF165072.toInt(), 0xFF70CCF0.toInt(), WATER_PARAMS + VfxParam.DIRECTION),
    WATER_DISTORTION("water_distortion", "Water Distortion", VfxCategory.AIR, 0xFF0B2234.toInt(), 0xFF224D6B.toInt(), 0xFF88D4F5.toInt(), WATER_PARAMS),
    WATER_RIPPLE("water_ripple", "Water Ripple", VfxCategory.AIR, 0xFF082032.toInt(), 0xFF1A4E6E.toInt(), 0xFF92DCFA.toInt(), WATER_PARAMS + VfxParam.DISTANCE),
    LIQUID_GLASS("liquid_glass", "Liquid Glass", VfxCategory.AIR, 0xFF162230.toInt(), 0xFF3A5268.toInt(), 0xFFDCEEFF.toInt(), WATER_PARAMS + VfxParam.SHARPNESS),

    // D. CAHAYA DAN SINEMATIK (12)
    CINEMATIC_LIGHT("cinematic_light", "Cinematic Light", VfxCategory.CAHAYA, 0xFF2A1A10.toInt(), 0xFF6B4222.toInt(), 0xFFFFCA80.toInt(), LIGHT_PARAMS),
    SOFT_GLOW("soft_glow", "Soft Glow", VfxCategory.CAHAYA, 0xFF26202A.toInt(), 0xFF5A4E64.toInt(), 0xFFFFEED8.toInt(), LIGHT_PARAMS),
    LENS_FLARE("lens_flare", "Lens Flare", VfxCategory.CAHAYA, 0xFF181C2E.toInt(), 0xFF425482.toInt(), 0xFF9CD4FF.toInt(), LIGHT_PARAMS + VfxParam.DISTANCE),
    LIGHT_LEAKS("light_leaks", "Light Leaks", VfxCategory.CAHAYA, 0xFF3A1410.toInt(), 0xFF943C18.toInt(), 0xFFFF7A38.toInt(), LIGHT_PARAMS),
    GOD_RAYS("god_rays", "God Rays", VfxCategory.CAHAYA, 0xFF242014.toInt(), 0xFF665830.toInt(), 0xFFFFE6A0.toInt(), LIGHT_PARAMS + VfxParam.DIRECTION),
    VOLUMETRIC_LIGHTING("volumetric_light", "Volumetric Lighting", VfxCategory.CAHAYA, 0xFF161C28.toInt(), 0xFF3C4D6B.toInt(), 0xFFD2E4FF.toInt(), LIGHT_PARAMS + VfxParam.DIRECTION),
    NEON_GLOW("neon_glow", "Neon Glow", VfxCategory.CAHAYA, 0xFF1C0A34.toInt(), 0xFF52126E.toInt(), 0xFFFF42D8.toInt(), LIGHT_PARAMS),
    AURORA_LIGHTS("aurora_lights", "Aurora Lights", VfxCategory.CAHAYA, 0xFF082228.toInt(), 0xFF1C6B5A.toInt(), 0xFF42FFA8.toInt(), LIGHT_PARAMS + VfxParam.SPEED),
    PRISM_LIGHT("prism_light", "Prism Light", VfxCategory.CAHAYA, 0xFF1A1830.toInt(), 0xFF4C2E6A.toInt(), 0xFF88D8FF.toInt(), LIGHT_PARAMS),
    RAINBOW_REFLECTIONS("rainbow_reflections", "Rainbow Reflections", VfxCategory.CAHAYA, 0xFF2A1830.toInt(), 0xFF225468.toInt(), 0xFFFF90C8.toInt(), LIGHT_PARAMS),
    DREAMY_LIGHT("dreamy_light", "Dreamy Light", VfxCategory.CAHAYA, 0xFF2C1E34.toInt(), 0xFF6E4B78.toInt(), 0xFFFFC8F0.toInt(), LIGHT_PARAMS + VfxParam.BLUR),
    LIGHT_PARTICLES("light_particles", "Light Particles", VfxCategory.CAHAYA, 0xFF1E1A14.toInt(), 0xFF4E4026.toInt(), 0xFFFFE29A.toInt(), PARTICLE_PARAMS + VfxParam.COLOR),

    // E. PARTIKEL DAN ATMOSFER (12)
    FLOATING_DUST("floating_dust", "Floating Dust", VfxCategory.PARTIKEL, 0xFF1C1A18.toInt(), 0xFF383430.toInt(), 0xFFE8DEC8.toInt(), PARTICLE_PARAMS),
    GOLDEN_DUST("golden_dust", "Golden Dust", VfxCategory.PARTIKEL, 0xFF261C0A.toInt(), 0xFF644616.toInt(), 0xFFFFD056.toInt(), PARTICLE_PARAMS),
    SILVER_PARTICLES("silver_particles", "Silver Particles", VfxCategory.PARTIKEL, 0xFF181E26.toInt(), 0xFF3E4B5A.toInt(), 0xFFE4EEFA.toInt(), PARTICLE_PARAMS),
    FIREFLIES("fireflies", "Fireflies", VfxCategory.PARTIKEL, 0xFF0E1B12.toInt(), 0xFF244222.toInt(), 0xFFD8FF58.toInt(), PARTICLE_PARAMS),
    FLOATING_SPARKLES("floating_sparkles", "Floating Sparkles", VfxCategory.PARTIKEL, 0xFF1A1628.toInt(), 0xFF423664.toInt(), 0xFFFFF0A8.toInt(), PARTICLE_PARAMS),
    MAGICAL_PARTICLES("magical_particles", "Magical Particles", VfxCategory.PARTIKEL, 0xFF180E32.toInt(), 0xFF482476.toInt(), 0xFFC282FF.toInt(), PARTICLE_PARAMS + VfxParam.COLOR),
    SMOKE("smoke", "Smoke", VfxCategory.PARTIKEL, 0xFF181A1E.toInt(), 0xFF3B4048.toInt(), 0xFFC4CCD6.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.BLUR, VfxParam.SPREAD)),
    FOG("fog", "Fog", VfxCategory.PARTIKEL, 0xFF1A2028.toInt(), 0xFF445262.toInt(), 0xFFD6E2EE.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.BLUR, VfxParam.SPREAD)),
    MIST("mist", "Mist", VfxCategory.PARTIKEL, 0xFF18222A.toInt(), 0xFF3C5060.toInt(), 0xFFCCE2F2.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.BLUR)),
    FLOATING_ASH("floating_ash", "Floating Ash", VfxCategory.PARTIKEL, 0xFF1A1716.toInt(), 0xFF3A3230.toInt(), 0xFFB8B0AA.toInt(), PARTICLE_PARAMS),
    GLOWING_EMBERS("glowing_embers", "Glowing Embers", VfxCategory.PARTIKEL, 0xFF2A0E06.toInt(), 0xFF6E240A.toInt(), 0xFFFF6820.toInt(), PARTICLE_PARAMS),
    STAR_PARTICLES("star_particles", "Star Particles", VfxCategory.PARTIKEL, 0xFF0A0F22.toInt(), 0xFF1E2C54.toInt(), 0xFFFFF6C8.toInt(), PARTICLE_PARAMS),

    // F. ALAM DAN CUACA (10)
    PETIR("petir", "Petir", VfxCategory.ALAM, 0xFF0E1224.toInt(), 0xFF28345C.toInt(), 0xFFD8EEFF.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.BRIGHTNESS)),
    AWAN_BERGERAK("awan_bergerak", "Awan Bergerak", VfxCategory.ALAM, 0xFF162234.toInt(), 0xFF3C5472.toInt(), 0xFFE2EEFA.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.DIRECTION)),
    KABUT_HUTAN("kabut_hutan", "Kabut Hutan", VfxCategory.ALAM, 0xFF0E201C.toInt(), 0xFF284C42.toInt(), 0xFFB6DEC8.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.DENSITY, VfxParam.BLUR)),
    ANGIN_DAN_DAUN("angin_daun", "Angin dan Daun", VfxCategory.ALAM, 0xFF122618.toInt(), 0xFF2D5636.toInt(), 0xFF78D684.toInt(), NATURE_PARAMS),
    KELOPAK_BUNGA("kelopak_bunga", "Kelopak Bunga", VfxCategory.ALAM, 0xFF2E1222.toInt(), 0xFF722C4E.toInt(), 0xFFFF88B8.toInt(), NATURE_PARAMS),
    DAUN_MUSIM_GUGUR("daun_gugur", "Daun Musim Gugur", VfxCategory.ALAM, 0xFF2E180A.toInt(), 0xFF783E18.toInt(), 0xFFFF8E38.toInt(), NATURE_PARAMS),
    BUNGA_SAKURA("bunga_sakura", "Bunga Sakura", VfxCategory.ALAM, 0xFF321828.toInt(), 0xFF7E4266.toInt(), 0xFFFFB8DA.toInt(), NATURE_PARAMS),
    MATAHARI_TERBENAM("matahari_terbenam", "Matahari Terbenam", VfxCategory.ALAM, 0xFF3A1812.toInt(), 0xFF9E4A22.toInt(), 0xFFFF9840.toInt(), LIGHT_PARAMS),
    CAHAYA_BULAN("cahaya_bulan", "Cahaya Bulan", VfxCategory.ALAM, 0xFF0C1628.toInt(), 0xFF243B62.toInt(), 0xFFC8E0FF.toInt(), LIGHT_PARAMS),
    BINTANG_BERJATUHAN("bintang_jatuh", "Bintang Berjatuhan", VfxCategory.ALAM, 0xFF070C1E.toInt(), 0xFF1A284E.toInt(), 0xFFEAF4FF.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.SIZE, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.DIRECTION)),

    // G. EFEK VISUAL KREATIF (12)
    FILM_GRAIN("film_grain", "Film Grain", VfxCategory.KREATIF, 0xFF1A1A1A.toInt(), 0xFF3A3A3A.toInt(), 0xFFD8D8D8.toInt(), CREATIVE_PARAMS),
    VHS("vhs", "VHS", VfxCategory.KREATIF, 0xFF1C1428.toInt(), 0xFF3A2848.toInt(), 0xFFFF5278.toInt(), CREATIVE_PARAMS),
    GLITCH("glitch", "Glitch", VfxCategory.KREATIF, 0xFF141026.toInt(), 0xFF28204C.toInt(), 0xFF00F0FF.toInt(), CREATIVE_PARAMS),
    CHROMATIC_ABERRATION("chromatic", "Chromatic Aberration", VfxCategory.KREATIF, 0xFF241022.toInt(), 0xFF18364A.toInt(), 0xFFFF4080.toInt(), listOf(VfxParam.INTENSITY, VfxParam.DISTANCE, VfxParam.OPACITY, VfxParam.DIRECTION)),
    RGB_SPLIT("rgb_split", "RGB Split", VfxCategory.KREATIF, 0xFF281218.toInt(), 0xFF123240.toInt(), 0xFF40FF90.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SPEED, VfxParam.DISTANCE, VfxParam.OPACITY)),
    MOTION_BLUR("motion_blur", "Motion Blur", VfxCategory.KREATIF, 0xFF161C24.toInt(), 0xFF384658.toInt(), 0xFFC2D4E8.toInt(), listOf(VfxParam.INTENSITY, VfxParam.BLUR, VfxParam.DIRECTION, VfxParam.OPACITY)),
    DEPTH_OF_FIELD("depth_of_field", "Depth of Field", VfxCategory.KREATIF, 0xFF141820.toInt(), 0xFF343E4E.toInt(), 0xFFD0DCEB.toInt(), listOf(VfxParam.INTENSITY, VfxParam.BLUR, VfxParam.SPREAD, VfxParam.OPACITY)),
    BOKEH("bokeh", "Bokeh", VfxCategory.KREATIF, 0xFF221828.toInt(), 0xFF563B64.toInt(), 0xFFFFC888.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SIZE, VfxParam.DENSITY, VfxParam.OPACITY, VfxParam.GLOW, VfxParam.COLOR)),
    GLASS_DISTORTION("glass_distortion", "Glass Distortion", VfxCategory.KREATIF, 0xFF14222E.toInt(), 0xFF36546C.toInt(), 0xFFB8E2FF.toInt(), listOf(VfxParam.INTENSITY, VfxParam.SCALE, VfxParam.SPEED, VfxParam.OPACITY, VfxParam.BLUR)),
    KALEIDOSCOPE("kaleidoscope", "Kaleidoscope", VfxCategory.KREATIF, 0xFF241236.toInt(), 0xFF562878.toInt(), 0xFFE088FF.toInt(), listOf(VfxParam.INTENSITY, VfxParam.ROTATION, VfxParam.SCALE, VfxParam.OPACITY)),
    RETRO_FILM("retro_film", "Retro Film", VfxCategory.KREATIF, 0xFF2C2014.toInt(), 0xFF664C30.toInt(), 0xFFFFC682.toInt(), CREATIVE_PARAMS + VfxParam.TEMPERATURE),
    VINTAGE_CAMERA("vintage_camera", "Vintage Camera", VfxCategory.KREATIF, 0xFF282018.toInt(), 0xFF5A4836.toInt(), 0xFFE8C89E.toInt(), CREATIVE_PARAMS + VfxParam.TEMPERATURE),
    ;

    fun defaultMap(): Map<VfxParam, Float> = supportedParams.associateWith { p -> defaults[p] ?: p.defaultVal }

    companion object {
        fun byId(id: String): VfxEffect? = entries.firstOrNull { it.id == id }
    }
}

data class ActiveVfxLayer(
    val effect: VfxEffect,
    val enabled: Boolean = true,
    val params: Map<VfxParam, Float> = effect.defaultMap(),
) {
    fun get(param: VfxParam): Float = params[param] ?: effect.defaults[param] ?: param.defaultVal

    fun withParam(param: VfxParam, value: Float): ActiveVfxLayer =
        copy(params = params + (param to value.coerceIn(0f, 1f)))

    fun resetParams(): ActiveVfxLayer = copy(params = effect.defaultMap())

    companion object {
        fun defaultFor(effect: VfxEffect): ActiveVfxLayer = ActiveVfxLayer(effect, true, effect.defaultMap())
    }
}

data class VfxPreset(
    val id: String,
    val name: String,
    val layers: List<ActiveVfxLayer>,
)

/** Lightweight SharedPreferences store for Favorites, Recents & Personal Presets (100% local & free). */
object VfxStudioPrefs {
    private const val PREF_NAME = "valora_vfx_studio_v1"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_RECENTS = "recents"
    private const val KEY_PRESETS = "presets"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun loadFavorites(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(context: Context, effectId: String): Set<String> {
        val next = loadFavorites(context).toMutableSet()
        if (!next.add(effectId)) next.remove(effectId)
        prefs(context).edit().putStringSet(KEY_FAVORITES, next).apply()
        return next
    }

    fun loadRecents(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_RECENTS, "") ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun recordRecent(context: Context, effectId: String): List<String> {
        val next = (listOf(effectId) + loadRecents(context).filterNot { it == effectId }).take(16)
        prefs(context).edit().putString(KEY_RECENTS, next.joinToString(",")).apply()
        return next
    }

    fun loadPresets(context: Context): List<VfxPreset> {
        val raw = prefs(context).getString(KEY_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.getString("name")
                    val lArr = obj.getJSONArray("layers")
                    val layers = buildList {
                        for (j in 0 until lArr.length()) {
                            val lo = lArr.getJSONObject(j)
                            val eff = VfxEffect.byId(lo.getString("effectId")) ?: continue
                            val en = lo.optBoolean("enabled", true)
                            val pObj = lo.optJSONObject("params")
                            val pMap = eff.defaultMap().toMutableMap()
                            if (pObj != null) {
                                eff.supportedParams.forEach { vp ->
                                    if (pObj.has(vp.id)) pMap[vp] = pObj.getDouble(vp.id).toFloat().coerceIn(0f, 1f)
                                }
                            }
                            add(ActiveVfxLayer(eff, en, pMap))
                        }
                    }
                    if (layers.isNotEmpty()) add(VfxPreset(id, name, layers))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePresets(context: Context, list: List<VfxPreset>) {
        val arr = JSONArray()
        list.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id)
            obj.put("name", preset.name)
            val lArr = JSONArray()
            preset.layers.forEach { layer ->
                val lo = JSONObject()
                lo.put("effectId", layer.effect.id)
                lo.put("enabled", layer.enabled)
                val pObj = JSONObject()
                layer.params.forEach { (k, v) -> pObj.put(k.id, v.toDouble()) }
                lo.put("params", pObj)
                lArr.put(lo)
            }
            obj.put("layers", lArr)
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_PRESETS, arr.toString()).apply()
    }

    fun addPreset(context: Context, name: String, layers: List<ActiveVfxLayer>): List<VfxPreset> {
        val cleanName = name.trim().ifEmpty { "Preset ${System.currentTimeMillis() % 1000}" }
        val next = listOf(VfxPreset("p_${System.currentTimeMillis()}", cleanName, layers)) + loadPresets(context)
        savePresets(context, next)
        return next
    }

    fun duplicatePreset(context: Context, preset: VfxPreset): List<VfxPreset> {
        val copy = preset.copy(id = "p_${System.currentTimeMillis()}", name = "${preset.name} (Salinan)")
        val next = listOf(copy) + loadPresets(context)
        savePresets(context, next)
        return next
    }

    fun deletePreset(context: Context, presetId: String): List<VfxPreset> {
        val next = loadPresets(context).filterNot { it.id == presetId }
        savePresets(context, next)
        return next
    }
}
