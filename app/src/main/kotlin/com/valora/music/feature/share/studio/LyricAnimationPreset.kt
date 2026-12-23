package com.valora.music.feature.share.studio

import android.graphics.Color

enum class LyricAnimCategory(val label: String) {
    IPHONE("Gaya iPhone"),
    REFERENSI("Referensi"),
}

enum class LyricMotionMode {
    /** #1 Gaya iPhone — Exact VALORA Reference 1 / Apple Music sweep + critically-damped glide. */
    APPLE_IPHONE,
    /** Multi-line staggered pop & rise (Beberapa Baris, Penyesuaian Baris, Naik Bertahap 2, Paduan Suara). */
    MULTI_LINE_POP,
    /** Snappy spring word-by-word / line pop (Kata Demi Kata, Pop Up, Teks Berganti, Satu Peralihan). */
    WORD_POP,
    /** Scattered / playful random word reveal (Acak, Garis Pusing, Emoji Masuk, Acak Emoji). */
    RANDOM_SCATTER,
    /** Progressive character-by-character typewriter (Mesin Ketik, Pengetik Bosan, Pengetikan Kilat). */
    TYPEWRITER,
    /** Typewriter with blinking solid block cursor (Sedang Mengetik, Mesin Ketik Baru, Mengetik Bantal). */
    TYPEWRITER_CURSOR,
    /** Horizontal upper/lower half split-slice reveal (Terbuka Terpotong, Potongan Baris). */
    SPLIT_SLICE,
    /** Active text with animated gold dust / 4-point star sparkles (Bintang Graffiti, Bubuk Emas Jatuh, Keajaiban Musik). */
    SPARKLE_STARS,
    /** Bright sweeping light beam / bloom highlight (Shine II, Sapu Bentuk, Noda Cahaya, Gerhana Sederhana, Urutan Sinar). */
    SHINE_SWEEP,
    /** Multi-trail horizontal/zoom motion blur slam (Mesin Motor, Hantaman Pusat, Lompatan Buram). */
    MOTION_RUSH,
    /** Vivid Cyan/Red RGB chromatic aberration offset & glitch (Glitch Shift, Getar Offset, Strobo Chroma). */
    RGB_GLITCH,
    /** Mirrored inverted water / rainbow reflection underneath active line (Di Atas Air, Bayangan Pelangi). */
    WATER_REFLECT,
    /** Translucent expanding ghost echo behind text (Grainy Echo, Pantulan Keluar, Cahaya Bayangan). */
    ECHO_GHOST,
    /** Gravity drop-in from above with bounce settle (Jatuh Cepat, Alihkan Tetesan, Hujan Lebat, Titik Turun, Lompatan Realistis). */
    DROP_BOUNCE,
    /** Smooth cycling neon rainbow color wave + glow (Warna Bergelombang). */
    RAINBOW_WAVE,
    /** Word-by-word vivid highlight color + scale pop (Karaoke 3, Perubahan Warna, Potongan Berwarna, Strob Rentang, Kode Merah). */
    WORD_HIGHLIGHT,
    /** Rounded colored pill shell jumping behind the spoken word (Cangkang Kuning). */
    WORD_PILL_BOX,
    /** Smooth zoom in, zoom out, or shrink-grow pulse (Memperbesar Perlahan, Menjauh, Perkecil dan Perbesar, Terbuka Cepat). */
    ZOOM_IN_OUT,
    /** Crisp directional / alternating horizontal slide (Geser Saling Silang, Gesek ke Kiri II, Geser Kata, Kurva Aliran). */
    SLIDE_CROSS,
    /** Gentle liquid floating / wave undulation (Pelarian Balon, Getaran Melayang, Melayang ke Atas, Makhluk Laut, Gelombang Atas). */
    FLOAT_WAVE,
    /** Rhythmic flash, neon strobe, or red laser scan (Kedipan Cemas, Bleep Fade, Strobo Neon, Pixel Flash, Pemindaian Merah, Garis Besar Warna). */
    STROBE_FLASH,
    /** Smooth rotation entrance or rhythmic seesaw rock (Berputar, Berputar dan Muncul, Jungkat-Jungkit, Rocker Bersinar). */
    ROTATE_ROCK,
    /** Energetic rhythmic jump / punchy micro-shake (Guncangan Lompat, Guncangan Dasar, Lompatan Listrik). */
    SHAKE_JUMP,
    /** Crisp animated glowing underline bar tracking the active word (Garis Bawah). */
    UNDERLINE_WORD,
    /** Clean fade in/out or crisp instant swap (Datang & Pergi, Tukar Sekejap). */
    FADE_SWAP,
}

data class LyricAnimationSpec(
    val id: String,
    val index: Int,
    val label: String,
    val category: LyricAnimCategory,
    val motionMode: LyricMotionMode = LyricMotionMode.APPLE_IPHONE,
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
    val highlightColor: Int = 0xFFFACC15.toInt(),
    val glowColor: Int = Color.BLACK,
    val glowRadiusFactor: Float = 1.0f,
    val glowAlpha: Float = 0.68f,
    val letterSpacingExtra: Float = 0.006f,
    val lineSpacingMult: Float = 1.18f,
    val singleFocus: Boolean = false,
    /** Variant parameter controlling speed, direction, or sub-style per preset. */
    val variant: Int = 0,
)

/**
 * 97 curated lyric animations for Music to Video:
 * - #1: Gaya iPhone (1 pilihan — exact Apple Music / VALORA Reference 1).
 * - #2..#97: 96 animasi Keterangan dari video referensi (100% sesuai urutan & karakteristik visual).
 */
object LyricAnimations {

    val all: List<LyricAnimationSpec> = listOf(
        // =========================================================================
        // 1 GAYA IPHONE (Default — Reference 1 Apple Music Sweep & Glide)
        // =========================================================================
        LyricAnimationSpec(
            id = "iphone_01",
            index = 1,
            label = "Gaya iPhone",
            category = LyricAnimCategory.IPHONE,
            motionMode = LyricMotionMode.APPLE_IPHONE,
            omega = 9.0f,
            waveDelayMs = 20f,
            edgeWidthFactor = 0.56f,
        ),

        // =========================================================================
        // 96 ANIMASI VIDEO REFERENSI (Row 1..25 dari Keterangan Referensi)
        // =========================================================================
        // Row 1
        LyricAnimationSpec("ref_01", 2, "Beberapa Baris", LyricAnimCategory.REFERENSI, LyricMotionMode.MULTI_LINE_POP, omega = 10.5f, waveDelayMs = 36f, variant = 0),
        LyricAnimationSpec("ref_02", 3, "Kata Demi Kata", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 12.0f, singleFocus = true, activeScaleBoost = 0.05f, variant = 0),
        LyricAnimationSpec("ref_03", 4, "Acak", LyricAnimCategory.REFERENSI, LyricMotionMode.RANDOM_SCATTER, omega = 10.0f, variant = 0),

        // Row 2
        LyricAnimationSpec("ref_04", 5, "Jenis Jeda Baris", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER, omega = 11.0f, edgeWidthFactor = 0.16f, variant = 0),
        LyricAnimationSpec("ref_05", 6, "Terbuka Terpotong", LyricAnimCategory.REFERENSI, LyricMotionMode.SPLIT_SLICE, omega = 12.5f, sungColor = 0xFFFF5722.toInt(), highlightColor = 0xFFFF3D00.toInt(), glowColor = 0xFFFF3D00.toInt(), glowAlpha = 0.55f, variant = 1),
        LyricAnimationSpec("ref_06", 7, "Mesin Ketik", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER, omega = 11.5f, edgeWidthFactor = 0.12f, variant = 1),
        LyricAnimationSpec("ref_07", 8, "Bintang Graffiti", LyricAnimCategory.REFERENSI, LyricMotionMode.SPARKLE_STARS, omega = 10.0f, highlightColor = 0xFFFDE047.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.45f, variant = 0),

        // Row 3
        LyricAnimationSpec("ref_08", 9, "Shine II", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 9.5f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.55f, variant = 0),
        LyricAnimationSpec("ref_09", 10, "Mesin Motor", LyricAnimCategory.REFERENSI, LyricMotionMode.MOTION_RUSH, omega = 13.5f, activeScaleBoost = 0.04f, variant = 0),
        LyricAnimationSpec("ref_10", 11, "Glitch Shift", LyricAnimCategory.REFERENSI, LyricMotionMode.RGB_GLITCH, omega = 12.5f, highlightColor = 0xFF00F5FF.toInt(), glowColor = 0xFFFF2A6D.toInt(), glowAlpha = 0.48f, variant = 0),
        LyricAnimationSpec("ref_11", 12, "Di Atas Air", LyricAnimCategory.REFERENSI, LyricMotionMode.WATER_REFLECT, omega = 8.5f, glowColor = 0xFF7DD3FC.toInt(), glowAlpha = 0.40f, variant = 0),

        // Row 4
        LyricAnimationSpec("ref_12", 13, "Satu Peralihan", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 12.5f, singleFocus = true, activeScaleBoost = 0.04f, variant = 1),
        LyricAnimationSpec("ref_13", 14, "Grainy Echo", LyricAnimCategory.REFERENSI, LyricMotionMode.ECHO_GHOST, omega = 9.2f, glowColor = 0xCCFFFFFF.toInt(), glowAlpha = 0.40f, variant = 0),
        LyricAnimationSpec("ref_14", 15, "Cahaya Berdenyut", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 9.5f, highlightColor = 0xFFFACC15.toInt(), sungColor = 0xFFFFF7D6.toInt(), glowColor = 0xFFF59E0B.toInt(), glowRadiusFactor = 1.7f, glowAlpha = 0.65f, variant = 1),
        LyricAnimationSpec("ref_15", 16, "Alihkan Tetesan", LyricAnimCategory.REFERENSI, LyricMotionMode.DROP_BOUNCE, omega = 11.5f, singleFocus = true, variant = 0),

        // Row 5
        LyricAnimationSpec("ref_16", 17, "Terbuka Cepat", LyricAnimCategory.REFERENSI, LyricMotionMode.ZOOM_IN_OUT, omega = 14.0f, activeScaleBoost = 0.03f, variant = 3),
        LyricAnimationSpec("ref_17", 18, "Jatuh Cepat", LyricAnimCategory.REFERENSI, LyricMotionMode.DROP_BOUNCE, omega = 13.5f, variant = 1),
        LyricAnimationSpec("ref_18", 19, "Pengetik Bosan", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER, omega = 9.5f, variant = 2),
        LyricAnimationSpec("ref_19", 20, "Pengetikan Kilat", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER, omega = 14.5f, variant = 3),

        // Row 6
        LyricAnimationSpec("ref_20", 21, "Warna Bergelombang", LyricAnimCategory.REFERENSI, LyricMotionMode.RAINBOW_WAVE, omega = 10.0f, highlightColor = 0xFF4ADE80.toInt(), glowColor = 0xFF22C55E.toInt(), glowRadiusFactor = 1.7f, glowAlpha = 0.65f, variant = 0),
        LyricAnimationSpec("ref_21", 22, "Hujan Lebat", LyricAnimCategory.REFERENSI, LyricMotionMode.DROP_BOUNCE, omega = 11.5f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFF59E0B.toInt(), glowAlpha = 0.45f, variant = 2),
        LyricAnimationSpec("ref_22", 23, "Karaoke 3", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.0f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFFACC15.toInt(), glowRadiusFactor = 1.55f, glowAlpha = 0.62f, activeScaleBoost = 0.03f, variant = 0),
        LyricAnimationSpec("ref_23", 24, "Memperbesar Perlahan", LyricAnimCategory.REFERENSI, LyricMotionMode.ZOOM_IN_OUT, omega = 8.2f, activeScaleBoost = 0.06f, variant = 0),

        // Row 7
        LyricAnimationSpec("ref_24", 25, "Penyesuaian Baris", LyricAnimCategory.REFERENSI, LyricMotionMode.MULTI_LINE_POP, omega = 11.5f, waveDelayMs = 16f, variant = 1),
        LyricAnimationSpec("ref_25", 26, "Geser Saling Silang", LyricAnimCategory.REFERENSI, LyricMotionMode.SLIDE_CROSS, omega = 11.0f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.42f, variant = 0),
        LyricAnimationSpec("ref_26", 27, "Bayangan Pelangi", LyricAnimCategory.REFERENSI, LyricMotionMode.WATER_REFLECT, omega = 9.5f, sungColor = 0xFFFDE047.toInt(), highlightColor = 0xFFE879F9.toInt(), glowColor = 0xFFE879F9.toInt(), glowAlpha = 0.50f, variant = 1),
        LyricAnimationSpec("ref_27", 28, "Perusahaan Baru", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 11.5f, highlightColor = 0xFFFACC15.toInt(), activeScaleBoost = 0.03f, variant = 2),

        // Row 8
        LyricAnimationSpec("ref_28", 29, "Datang & Pergi", LyricAnimCategory.REFERENSI, LyricMotionMode.FADE_SWAP, omega = 9.0f, variant = 0),
        LyricAnimationSpec("ref_29", 30, "Pop Up", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 12.5f, activeScaleBoost = 0.06f, variant = 3),
        LyricAnimationSpec("ref_30", 31, "Perubahan Warna", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 10.5f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFF59E0B.toInt(), glowAlpha = 0.48f, variant = 1),
        LyricAnimationSpec("ref_31", 32, "Lapisan Warna", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 10.0f, sungColor = 0xFFFDE047.toInt(), highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.52f, variant = 2),

        // Row 9
        LyricAnimationSpec("ref_32", 33, "Sapu Bentuk", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 10.5f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.7f, glowAlpha = 0.60f, variant = 2),
        LyricAnimationSpec("ref_33", 34, "Warna Verbatim", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.0f, highlightColor = 0xFFFDE047.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.50f, activeScaleBoost = 0.025f, variant = 3),
        LyricAnimationSpec("ref_34", 35, "Teks Berganti", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 13.0f, singleFocus = true, sungColor = 0xFFFACC15.toInt(), highlightColor = 0xFFFDE047.toInt(), glowColor = 0xFFF59E0B.toInt(), glowAlpha = 0.45f, activeScaleBoost = 0.07f, variant = 4),
        LyricAnimationSpec("ref_35", 36, "Pelarian Balon", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 8.0f, variant = 0),

        // Row 10
        LyricAnimationSpec("ref_36", 37, "Getaran Melayang", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 9.0f, variant = 1),
        LyricAnimationSpec("ref_37", 38, "Potongan Berwarna", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.5f, sungColor = 0xFFEC4899.toInt(), highlightColor = 0xFFF43F5E.toInt(), glowColor = 0xFFEC4899.toInt(), glowRadiusFactor = 1.5f, glowAlpha = 0.60f, activeScaleBoost = 0.04f, variant = 4),
        LyricAnimationSpec("ref_38", 39, "Tukar Sekejap", LyricAnimCategory.REFERENSI, LyricMotionMode.FADE_SWAP, omega = 15.0f, singleFocus = true, variant = 1),
        LyricAnimationSpec("ref_39", 40, "Naik Bertahap 2", LyricAnimCategory.REFERENSI, LyricMotionMode.MULTI_LINE_POP, omega = 10.2f, waveDelayMs = 40f, variant = 2),

        // Row 11
        LyricAnimationSpec("ref_40", 41, "Kedipan Cemas", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 12.0f, variant = 0),
        LyricAnimationSpec("ref_41", 42, "Berputar", LyricAnimCategory.REFERENSI, LyricMotionMode.ROTATE_ROCK, omega = 10.5f, variant = 0),
        LyricAnimationSpec("ref_42", 43, "Gerhana Sederhana", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 9.2f, glowColor = 0xFF94A3B8.toInt(), glowAlpha = 0.42f, variant = 3),
        LyricAnimationSpec("ref_43", 44, "Titik Turun", LyricAnimCategory.REFERENSI, LyricMotionMode.DROP_BOUNCE, omega = 10.8f, variant = 3),

        // Row 12
        LyricAnimationSpec("ref_44", 45, "Pantulan Keluar", LyricAnimCategory.REFERENSI, LyricMotionMode.ECHO_GHOST, omega = 11.5f, activeScaleBoost = 0.04f, variant = 1),
        LyricAnimationSpec("ref_45", 46, "Gesek ke Kiri II", LyricAnimCategory.REFERENSI, LyricMotionMode.SLIDE_CROSS, omega = 11.5f, variant = 1),
        LyricAnimationSpec("ref_46", 47, "Gerakan Ringan", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 9.2f, variant = 2),
        LyricAnimationSpec("ref_47", 48, "Bleep Fade", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 11.0f, variant = 1),

        // Row 13
        LyricAnimationSpec("ref_48", 49, "Perkecil dan Perbesar", LyricAnimCategory.REFERENSI, LyricMotionMode.ZOOM_IN_OUT, omega = 11.5f, sungColor = 0xFFFDE047.toInt(), highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.50f, activeScaleBoost = 0.06f, variant = 2),
        LyricAnimationSpec("ref_49", 50, "Sedang Mengetik", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER_CURSOR, omega = 11.5f, highlightColor = Color.WHITE, variant = 0),
        LyricAnimationSpec("ref_50", 51, "Guncangan Lompat", LyricAnimCategory.REFERENSI, LyricMotionMode.SHAKE_JUMP, omega = 13.0f, activeScaleBoost = 0.04f, variant = 0),
        LyricAnimationSpec("ref_51", 52, "Subjek Utama", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 10.8f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFF59E0B.toInt(), glowAlpha = 0.45f, activeScaleBoost = 0.05f, variant = 5),

        // Row 14
        LyricAnimationSpec("ref_52", 53, "Strob Rentang", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 12.5f, highlightColor = 0xFF4ADE80.toInt(), glowColor = 0xFF22C55E.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.65f, variant = 6),
        LyricAnimationSpec("ref_53", 54, "Potongan Baris", LyricAnimCategory.REFERENSI, LyricMotionMode.SPLIT_SLICE, omega = 12.0f, variant = 0),
        LyricAnimationSpec("ref_54", 55, "Getar Offset", LyricAnimCategory.REFERENSI, LyricMotionMode.RGB_GLITCH, omega = 13.0f, highlightColor = 0xFF00F5FF.toInt(), glowColor = 0xFFFF2A6D.toInt(), glowRadiusFactor = 1.5f, glowAlpha = 0.62f, activeScaleBoost = 0.04f, variant = 1),
        LyricAnimationSpec("ref_55", 56, "Lompatan Realistis", LyricAnimCategory.REFERENSI, LyricMotionMode.DROP_BOUNCE, omega = 12.5f, activeScaleBoost = 0.03f, variant = 4),

        // Row 15
        LyricAnimationSpec("ref_56", 57, "Paduan Suara", LyricAnimCategory.REFERENSI, LyricMotionMode.MULTI_LINE_POP, omega = 9.5f, waveDelayMs = 28f, variant = 3),
        LyricAnimationSpec("ref_57", 58, "Garis Pusing", LyricAnimCategory.REFERENSI, LyricMotionMode.RANDOM_SCATTER, omega = 11.0f, variant = 1),
        LyricAnimationSpec("ref_58", 59, "Geser Kata", LyricAnimCategory.REFERENSI, LyricMotionMode.SLIDE_CROSS, omega = 11.5f, variant = 2),
        LyricAnimationSpec("ref_59", 60, "Kombo Acak", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.5f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.50f, activeScaleBoost = 0.04f, variant = 7),

        // Row 16
        LyricAnimationSpec("ref_60", 61, "Pixel Flash", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 13.5f, glowColor = 0xFFFFFFFF.toInt(), glowAlpha = 0.65f, variant = 2),
        LyricAnimationSpec("ref_61", 62, "Ketik Terpotong", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER, omega = 12.0f, variant = 4),
        LyricAnimationSpec("ref_62", 63, "Noda Cahaya", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 9.0f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 2.0f, glowAlpha = 0.72f, variant = 4),
        LyricAnimationSpec("ref_63", 64, "Perbesar dan Sorot", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.5f, highlightColor = 0xFF4ADE80.toInt(), glowColor = 0xFF22C55E.toInt(), glowRadiusFactor = 1.5f, glowAlpha = 0.58f, activeScaleBoost = 0.06f, variant = 8),

        // Row 17
        LyricAnimationSpec("ref_64", 65, "Perubahan & Sorot", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.0f, highlightColor = 0xFFFDE047.toInt(), glowColor = 0xFFFACC15.toInt(), glowAlpha = 0.52f, activeScaleBoost = 0.05f, variant = 9),
        LyricAnimationSpec("ref_65", 66, "Lompatan Listrik", LyricAnimCategory.REFERENSI, LyricMotionMode.SHAKE_JUMP, omega = 14.0f, glowColor = 0xFF60A5FA.toInt(), glowAlpha = 0.55f, variant = 1),
        LyricAnimationSpec("ref_66", 67, "Alur Santai", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 7.8f, variant = 3),
        LyricAnimationSpec("ref_67", 68, "Emoji Masuk", LyricAnimCategory.REFERENSI, LyricMotionMode.RANDOM_SCATTER, omega = 11.5f, highlightColor = 0xFFFACC15.toInt(), activeScaleBoost = 0.04f, variant = 2),

        // Row 18
        LyricAnimationSpec("ref_68", 69, "Sambaran Merata", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 13.0f, glowColor = 0xFFFFFFFF.toInt(), glowAlpha = 0.60f, variant = 3),
        LyricAnimationSpec("ref_69", 70, "Garis Besar Warna", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 11.0f, highlightColor = 0xFF38BDF8.toInt(), glowColor = 0xFFEF4444.toInt(), glowRadiusFactor = 2.0f, glowAlpha = 0.85f, activeScaleBoost = 0.03f, variant = 4),
        LyricAnimationSpec("ref_70", 71, "Hantaman Pusat", LyricAnimCategory.REFERENSI, LyricMotionMode.MOTION_RUSH, omega = 14.0f, activeScaleBoost = 0.07f, variant = 1),
        LyricAnimationSpec("ref_71", 72, "Kurva Aliran", LyricAnimCategory.REFERENSI, LyricMotionMode.SLIDE_CROSS, omega = 9.8f, variant = 3),

        // Row 19
        LyricAnimationSpec("ref_72", 73, "Melayang ke Atas", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 8.6f, variant = 4),
        LyricAnimationSpec("ref_73", 74, "Urutan Sinar", LyricAnimCategory.REFERENSI, LyricMotionMode.SHINE_SWEEP, omega = 10.2f, glowColor = 0xFFE2F1FF.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.58f, variant = 5),
        LyricAnimationSpec("ref_74", 75, "Berputar dan Muncul", LyricAnimCategory.REFERENSI, LyricMotionMode.ROTATE_ROCK, omega = 11.0f, variant = 1),
        LyricAnimationSpec("ref_75", 76, "Gelombang Atas", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 9.5f, variant = 5),

        // Row 20
        LyricAnimationSpec("ref_76", 77, "Garis Bawah", LyricAnimCategory.REFERENSI, LyricMotionMode.UNDERLINE_WORD, omega = 10.5f, highlightColor = Color.WHITE, glowColor = 0xFFFFFFFF.toInt(), glowAlpha = 0.55f, variant = 0),
        LyricAnimationSpec("ref_77", 78, "Lift Bergoyang", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 9.6f, variant = 6),
        LyricAnimationSpec("ref_78", 79, "Mesin Ketik Baru", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER_CURSOR, omega = 12.0f, highlightColor = Color.WHITE, variant = 1),
        LyricAnimationSpec("ref_79", 80, "Lompatan Buram", LyricAnimCategory.REFERENSI, LyricMotionMode.MOTION_RUSH, omega = 12.5f, activeScaleBoost = 0.05f, variant = 2),

        // Row 21
        LyricAnimationSpec("ref_80", 81, "Mengetik Bantal", LyricAnimCategory.REFERENSI, LyricMotionMode.TYPEWRITER_CURSOR, omega = 11.5f, highlightColor = Color.WHITE, variant = 2),
        LyricAnimationSpec("ref_81", 82, "Peringatan Kaca", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 12.5f, glowColor = 0xFF94A3B8.toInt(), glowAlpha = 0.55f, variant = 5),
        LyricAnimationSpec("ref_82", 83, "Keajaiban Musik", LyricAnimCategory.REFERENSI, LyricMotionMode.SPARKLE_STARS, omega = 9.5f, highlightColor = 0xFF93C5FD.toInt(), glowColor = 0xFF60A5FA.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.58f, variant = 1),
        LyricAnimationSpec("ref_83", 84, "Presentasi Dasar", LyricAnimCategory.REFERENSI, LyricMotionMode.SLIDE_CROSS, omega = 10.5f, variant = 4),

        // Row 22
        LyricAnimationSpec("ref_84", 85, "Strobo Neon", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 13.0f, glowColor = 0xFF38BDF8.toInt(), glowRadiusFactor = 1.9f, glowAlpha = 0.78f, variant = 6),
        LyricAnimationSpec("ref_85", 86, "Pemindaian Merah", LyricAnimCategory.REFERENSI, LyricMotionMode.STROBE_FLASH, omega = 11.5f, highlightColor = 0xFFFF2A2A.toInt(), glowColor = 0xFFFF1744.toInt(), glowRadiusFactor = 2.0f, glowAlpha = 0.85f, variant = 7),
        LyricAnimationSpec("ref_86", 87, "Bubuk Emas Jatuh", LyricAnimCategory.REFERENSI, LyricMotionMode.SPARKLE_STARS, omega = 9.2f, sungColor = 0xFFFFF4CC.toInt(), highlightColor = 0xFFFFD54F.toInt(), glowColor = 0xFFF59E0B.toInt(), glowRadiusFactor = 1.75f, glowAlpha = 0.72f, variant = 2),
        LyricAnimationSpec("ref_87", 88, "Menjauh", LyricAnimCategory.REFERENSI, LyricMotionMode.ZOOM_IN_OUT, omega = 9.0f, variant = 1),

        // Row 23
        LyricAnimationSpec("ref_88", 89, "Lompatan Mata", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 13.0f, activeScaleBoost = 0.06f, variant = 5),
        LyricAnimationSpec("ref_89", 90, "Makhluk Laut", LyricAnimCategory.REFERENSI, LyricMotionMode.FLOAT_WAVE, omega = 8.4f, glowColor = 0xFF22D3EE.toInt(), glowAlpha = 0.45f, variant = 7),
        LyricAnimationSpec("ref_90", 91, "Cahaya Bayangan", LyricAnimCategory.REFERENSI, LyricMotionMode.ECHO_GHOST, omega = 9.5f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.55f, variant = 2),
        LyricAnimationSpec("ref_91", 92, "Acak Emoji", LyricAnimCategory.REFERENSI, LyricMotionMode.RANDOM_SCATTER, omega = 11.5f, highlightColor = 0xFFF472B6.toInt(), glowColor = 0xFFEC4899.toInt(), glowAlpha = 0.50f, variant = 3),

        // Row 24
        LyricAnimationSpec("ref_92", 93, "Jungkat-Jungkit", LyricAnimCategory.REFERENSI, LyricMotionMode.ROTATE_ROCK, omega = 10.5f, variant = 2),
        LyricAnimationSpec("ref_93", 94, "Dorongan Bintang", LyricAnimCategory.REFERENSI, LyricMotionMode.SPARKLE_STARS, omega = 10.5f, highlightColor = 0xFFA3E635.toInt(), glowColor = 0xFF84CC16.toInt(), glowAlpha = 0.52f, variant = 3),
        LyricAnimationSpec("ref_94", 95, "Kode Merah", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_HIGHLIGHT, omega = 11.8f, highlightColor = 0xFFFF3B30.toInt(), glowColor = 0xFFEF4444.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.65f, activeScaleBoost = 0.035f, variant = 10),
        LyricAnimationSpec("ref_95", 96, "Cangkang Kuning", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_PILL_BOX, omega = 11.5f, highlightColor = 0xFFFACC15.toInt(), glowColor = 0xFFF59E0B.toInt(), glowAlpha = 0.45f, variant = 0),

        // Row 25
        LyricAnimationSpec("ref_96", 97, "Karaoke Ceria", LyricAnimCategory.REFERENSI, LyricMotionMode.WORD_POP, omega = 11.5f, highlightColor = 0xFFFDE047.toInt(), glowColor = 0xFFFFFFFF.toInt(), glowAlpha = 0.48f, activeScaleBoost = 0.05f, variant = 6),
        LyricAnimationSpec("ref_97", 98, "Strobo Chroma", LyricAnimCategory.REFERENSI, LyricMotionMode.RGB_GLITCH, omega = 13.0f, highlightColor = 0xFF38BDF8.toInt(), glowColor = 0xFFF97316.toInt(), glowRadiusFactor = 1.6f, glowAlpha = 0.65f, variant = 2),
        LyricAnimationSpec("ref_98", 99, "Guncangan Dasar", LyricAnimCategory.REFERENSI, LyricMotionMode.SHAKE_JUMP, omega = 13.5f, activeScaleBoost = 0.03f, variant = 2),
        LyricAnimationSpec("ref_99", 100, "Rocker Bersinar", LyricAnimCategory.REFERENSI, LyricMotionMode.ROTATE_ROCK, omega = 10.2f, glowColor = 0xFFFFFFFF.toInt(), glowRadiusFactor = 1.7f, glowAlpha = 0.65f, variant = 3),
    )

    val default: LyricAnimationSpec = all.first()

    val iphonePresets: List<LyricAnimationSpec> = all.filter { it.category == LyricAnimCategory.IPHONE }
    val referencePresets: List<LyricAnimationSpec> = all.filter { it.category == LyricAnimCategory.REFERENSI }

    private val byIdMap: Map<String, LyricAnimationSpec> = all.associateBy { it.id }

    fun byId(id: String?): LyricAnimationSpec = byIdMap[id] ?: default
}
