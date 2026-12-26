package com.valora.music.feature.appearance

import com.valora.music.core.settings.Pref

/** 25 Music UI display styles selectable directly from 'Gaya tampilan'. */
enum class DisplayStyle(val label: String, val isGlass: Boolean) {
    FLAT("Datar", false),
    GLASS("Kaca", true),
    OBSIDIAN_LIQUID("Obsidian Liquid", true),
    SPATIAL_FROST("Spatial Frost", true),
    MIDNIGHT_VINYL("Midnight Vinyl", false),
    CYBER_PULSE("Cyber Pulse", true),
    VELVET_ROSE("Velvet Rosé", true),
    EMERALD_HIFI("Emerald Hi-Fi", false),
    SOLAR_AMBER("Solar Amber", false),
    ARCTIC_PORCELAIN("Arctic Porcelain", true),
    SAKURA_SILK("Sakura Silk", true),
    NORDIC_SLATE("Nordic Slate", true),
    CRIMSON_STAGE("Crimson Stage", false),
    MATCHA_ZEN("Matcha Zen", false),
    SYNTHWAVE_84("Synthwave '84", true),
    CHAMPAGNE_LUXE("Champagne Luxe", true),
    DEEP_ABYSS("Deep Abyss", true),
    MONOCHROME_INK("Monochrome Ink", false),
    TERRACOTTA_WARM("Terracotta Warm", false),
    LAVENDER_MIST("Lavender Mist", true),
    CARBON_PRO("Carbon Pro", false),
    IVORY_EDITORIAL("Ivory Editorial", false),
    AURORA_BOREALIS("Aurora Borealis", true),
    TITANIUM_MATTE("Titanium Matte", false),
    COFFEE_HOUSE("Coffee House", false),
}

/** 25 in-app icon styles selectable directly from 'Gaya ikon' (baseGroup: 0=Line, 1=iOS, 2=Round). */
enum class IconStyle(val label: String, val subtitle: String, val baseGroup: Int) {
    LINE("Garis", "Lucide standar", 0),
    IOS("iOS", "Ionicons lembut", 1),
    ROUND("Bulat", "Material padat", 2),
    HAIRLINE("Hairline", "Garis ultra-tipis", 0),
    BOLD_LINE("Tebal", "Garis tegas 2.8", 0),
    SHARP_TECH("Tajam", "Sudut miter presisi", 0),
    SOFT_PILL("Lembut", "Ujung bulat halus", 1),
    DUOTONE_SOFT("Duotone", "Isian 22% + garis", 0),
    DUOTONE_IOS("iOS Duotone", "Ionicons berlapis", 1),
    DUOTONE_BOLD("Duotone Tebal", "Isian 28% + tebal", 0),
    SOLID_MINIMAL("Minimal Solid", "Siluet penuh bersih", 2),
    SQUIRCLE_BADGE("Lencana", "Bingkai kotak bulat", 1),
    CIRCLE_RING("Cincin", "Bingkai lingkaran", 0),
    CIRCLE_FILLED("Kapsul", "Latar bulat lembut", 1),
    DIAMOND_FRAME("Berlian", "Bingkai wajik", 0),
    NEON_DOUBLE("Neon Ganda", "Halo cahaya ganda", 0),
    EDITORIAL_SLIM("Editorial", "Tipis klasik 1.35", 0),
    RETRO_PIXEL("Retro", "Ujung kotak bevel", 0),
    BRUTALIST("Brutalis", "Ekstra tebal tegas", 0),
    STUDIO_PRO("Studio Pro", "iOS + cincin mikro", 1),
    COMPACT_MICRO("Mikro", "Skala ramping 0.84x", 0),
    EXPRESSIVE_XL("Ekspresif", "Skala penuh tebal", 1),
    GLASS_FROST("Kaca Buram", "Latar kaca halus", 1),
    MONO_INK("Tinta Mono", "Kontras solid tinggi", 2),
    DYNAMIC_SLANT("Dinamis", "Miring kinetik", 0),
}

/** Where the accent colour comes from. */
enum class ColorMode { NEUTRAL, COVER, CUSTOM }

enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }

/** "Shaded effect": the cover colour washing every page from the top. */
enum class Shade { OFF, SOFT, STRONG }

/** App-wide custom background mode shown under "| Latar belakang" in Tampilan & animasi. */
enum class AppBgMode { SOLID, IMAGE, ABSTRACT }

/** Procedural abstract background patterns matching reference video. */
enum class AbstractBgStyle(val label: String) {
    BLOBS("Gumpalan"),
    RIBBONS("Pita"),
    RINGS("Cincin"),
    WAVES("Gelombang"),
    DOTS("Titik"),
    MIST("Kabut"),
}

enum class MiniPlayerBackground { THEME, TRANSPARENT, BLUR, GRADIENT, BLACK }

enum class PlayerBackground { THEME, GRADIENT, BLUR }

enum class PlayerButtonColors { DEFAULT, PRIMARY, TERTIARY }

/** The player's seek bar style; [IOS] = the iOS media scrubber (a thin bar that thickens while held, no thumb). */
enum class SliderStyle { DEFAULT, WAVY, SLIM, SQUIGGLY, IOS }

enum class StartTab { HOME, SEARCH, LIBRARY }

/** Scales the whole interface (the user's font scale stays as it is). */
enum class UiDensity(val scale: Float) {
    LARGE(1.25f),
    SLIGHTLY_LARGE(1.15f),
    NATIVE(1f),
    SLIGHTLY_COMPACT(0.85f),
    COMPACT(0.75f),
    VERY_COMPACT(0.65f),
    ULTRA_COMPACT(0.55f),
}

/**
 * Every setting of Look and style ("Tampilan dan gaya"). Keys are permanent.
 */
object LookPrefs {
    // theme group
    val Style = Pref.enum("look_display_style", DisplayStyle.GLASS)
    val Icons = Pref.enum("look_icon_style", IconStyle.IOS)

    /** The same key as [Icons], read raw: null = nobody picked an icon style yet. */
    val IconsPicked = Pref.optString("look_icon_style")

    /** The icon style of a phone where nobody picked one: iOS in Kaca (the default look), Bulat in Datar. Pure, tested. */
    fun defaultIcons(style: DisplayStyle): IconStyle = if (style.isGlass) IconStyle.IOS else IconStyle.ROUND

    /**
     * The old glass switches and [HighRefreshRate]: switches of the performance mode now (Performa, FEATURES 25.8).
     * A stored value is carried into it once (PerfRules.migrate) and then removed; kept for that and for merges.
     */
    val GlassBlur = Pref.bool("look_glass_blur", true)
    val GlassLens = Pref.bool("look_glass_lens", true)
    val CollapseNavBar = Pref.bool("look_collapse_nav_bar", true)
    val IosMotion = Pref.bool("look_ios_motion", true)
    // the same switch as the Stats streak card's (the banners read this one key)
    val StreakOnHome = com.valora.music.feature.you.YouPrefs.StreakOnHome
    val HighRefreshRate = Pref.bool("look_high_refresh_rate", true)
    val Color = Pref.enum("look_color_mode", ColorMode.NEUTRAL)

    /** ARGB of the picked colour; 0 = none picked yet. */
    val CustomColor = Pref.int("look_custom_color", 0)
    val DynamicIconColors = Pref.bool("look_dynamic_icon_colors", true)

    /** Launcher icon id (see [LauncherIcons]). */
    val LauncherIcon = Pref.string("look_launcher_icon", "default")
    val Theme = Pref.enum("look_theme_mode", ThemeMode.DARK)
    val ShadeEffect = Pref.enum("look_shade", Shade.SOFT)
    val Font = Pref.string("look_font", "default")

    /** -3..+3: every text style moves by 100 weight units per step. */
    val FontWeightShift = Pref.int("look_font_weight", 0)

    // app background (| Latar belakang)
    val AppBg = Pref.enum("look_app_bg_mode", AppBgMode.SOLID)
    val AppBgImagePath = Pref.string("look_app_bg_image_path", "")
    val AppBgImageVersion = Pref.int("look_app_bg_image_ver", 0)
    val AppBgDarkness = Pref.int("look_app_bg_darkness", 50)
    val AppBgOpacity = Pref.int("look_app_bg_opacity", 100)
    val AppBgBlur = Pref.int("look_app_bg_blur", 0)
    val AppBgAbstractStyle = Pref.enum("look_app_bg_abstract_style", AbstractBgStyle.BLOBS)
    /** 0 = Otomatis (dynamic), 1..7 = fixed accent colour swatches. */
    val AppBgAbstractColor = Pref.int("look_app_bg_abstract_color", 0)

    // mini player
    val MiniBackground = Pref.enum("look_mini_background", MiniPlayerBackground.THEME)

    // player
    val PlayerBg = Pref.enum("look_player_background", PlayerBackground.BLUR)
    val HideThumbnail = Pref.bool("look_hide_player_thumbnail", false)
    val FullScreenCover = Pref.bool("look_full_screen_cover", true)
    val CropArt = Pref.bool("look_crop_album_art", true)
    val ButtonColors = Pref.enum("look_player_button_colors", PlayerButtonColors.DEFAULT)
    // iOS is the default (owner, 1 Dec 2026); a style someone picked before is kept (the key is stored then)
    val Slider = Pref.enum("look_slider_style", SliderStyle.IOS)
    val SwipeSong = Pref.bool("look_swipe_to_change_song", true)


    // misc
    val DefaultTab = Pref.enum("look_default_tab", StartTab.HOME)

    /** Swipe a song row: left = add to queue, right = play next. */
    val SwipeSongs = Pref.bool("look_swipe_songs", false)
    val SlimBar = Pref.bool("look_slim_bar", false)
    val Density = Pref.enum("look_density", UiDensity.NATIVE)

    // player screen behaviour owned by the player UI
    val KeepScreenOn = Pref.bool("player_keep_screen_on", false)
    val QueueLocked = Pref.bool("playback_queue_locked", false)
}

/** Privacy settings. The play tracker and the search screen must honour the two pause switches. */
object PrivacyPrefs {
    val PauseListenHistory = Pref.bool("privacy_pause_listen_history", false)
    val PauseSearchHistory = Pref.bool("privacy_pause_search_history", false)

    /** Day (epoch ms, local midnight) the history was last cleared; account plays up to it are never merged back. */
    val HistoryClearedAt = Pref.long("privacy_history_cleared_at", 0L)
}

/** Content language and region of YouTube Music answers ("" = system default). */
object ContentPrefs {
    val Language = Pref.string("content_language", "")
    val Country = Pref.string("content_country", "")

    /** Only used below Android 13 (newer phones use the system's per-app language page). */
    val AppLanguage = Pref.string("content_app_language", "")
}
