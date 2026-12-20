package com.valora.music.feature.sound

import com.valora.music.R
import com.valora.music.core.settings.Pref

/** Loudness targets of "Audio normalization" (LUFS). */
enum class LoudnessLevel(val lufs: Double, val label: Int) {
    AGGRESSIVE(-7.0, R.string.sound_loudness_aggressive),
    LOUD(-11.0, R.string.sound_loudness_loud),
    BALANCED(-14.0, R.string.sound_loudness_balanced),
    QUIET(-19.0, R.string.sound_loudness_quiet),
}

/**
 * Sound styles: speed and pitch move together (like a record played faster or slower), plus a colour stage.
 * Values are the old app's, wanted unchanged.
 */
/** Sub-modes for Instrumental Mode (real-time vocal / instrument separation). */
enum class InstrumentalSubMode(val label: Int, val description: Int) {
    ORIGINAL(R.string.sound_inst_original, R.string.sound_inst_original_desc),
    INSTRUMENTAL(R.string.sound_inst_instrumental, R.string.sound_inst_instrumental_desc),
    VOCAL_FOCUS(R.string.sound_inst_vocal_focus, R.string.sound_inst_vocal_focus_desc),
}

/** Real-time compatibility status reported by [com.valora.music.feature.sound.dsp.VocalSeparationStage]. */
enum class SeparationStatus { IDLE, ACTIVE_STEREO, LIMITED_MONO }

enum class SoundStyle(
    val speed: Float,
    val reverb: Float,
    val lofi: Boolean,
    val pan8d: Boolean,
    val label: Int,
    val description: Int,
    val ultraClear: Boolean = false,
    val instrumental: Boolean = false,
) {
    NORMAL(1.00f, 0f, false, false, R.string.sound_style_normal, R.string.sound_style_normal_desc),
    SPED_UP(1.25f, 0f, false, false, R.string.sound_style_sped_up, R.string.sound_style_sped_up_desc),
    SLOWED_REVERB(0.85f, 1.0f, false, false, R.string.sound_style_slowed, R.string.sound_style_slowed_desc),
    NIGHTCORE(1.40f, 0f, false, false, R.string.sound_style_nightcore, R.string.sound_style_nightcore_desc),
    LOFI(0.94f, 0.45f, true, false, R.string.sound_style_lofi, R.string.sound_style_lofi_desc),
    EIGHT_D(1.00f, 0.35f, false, true, R.string.sound_style_8d, R.string.sound_style_8d_desc),
    CONCERT(1.00f, 0.75f, false, false, R.string.sound_style_concert, R.string.sound_style_concert_desc),
    ULTRA_CLEAR(1.00f, 0f, false, false, R.string.sound_style_ultra_clear, R.string.sound_style_ultra_clear_desc, ultraClear = true),
    INSTRUMENTAL_MODE(1.00f, 0f, false, false, R.string.sound_style_instrumental, R.string.sound_style_instrumental_desc, instrumental = true),
    ;

    val pitch: Float get() = speed

    /** Needs the app's own sample processing (reverb, lo-fi, 8D, Ultra Clear, or Instrumental Mode). */
    val colours: Boolean get() = reverb > 0f || lofi || pan8d || ultraClear || instrumental
}

object SoundPrefs {
    val Style = Pref.enum("sound_style", SoundStyle.NORMAL)
    val InstrumentalMode = Pref.enum("sound_instrumental_submode", InstrumentalSubMode.INSTRUMENTAL)
    /** Base URL of the HTDemucs 6-stem AI separation worker (e.g. Hugging Face Space / Modal / VPS). */
    val StemServerUrl = Pref.string("sound_stem_server_url", "")
    /** Tempo set by hand in "Tempo and pitch" (0.25-2.00). */
    val Tempo = Pref.float("sound_tempo", 1f)
    /** Pitch set by hand, in semitones (-12..+12). */
    val PitchSemitones = Pref.int("sound_pitch_semitones", 0)
    val Normalization = Pref.bool("sound_normalization", true)

    /** "Matikan di speaker HP" (b67): normalization steps aside while the phone's own speaker plays. */
    val NormalizationOffOnSpeaker = Pref.bool("sound_normalization_off_speaker", false)
    val Loudness = Pref.enum("sound_loudness_level", LoudnessLevel.AGGRESSIVE)
    val SkipSilence = Pref.bool("sound_skip_silence", false)
    /** "Use equalizer". The curve itself lives in the equalizer store. */
    val EqEnabled = Pref.bool("sound_eq_enabled", false)
}
