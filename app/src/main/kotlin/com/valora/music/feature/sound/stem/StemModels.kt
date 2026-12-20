package com.valora.music.feature.sound.stem

import com.valora.music.R
import java.io.File

/**
 * The 6 separated audio stems matching Moises / HTDemucs 6-stem (`htdemucs_6s`):
 * VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER.
 */
enum class StemTrack(val key: String, val labelRes: Int) {
    VOCALS("vocals", R.string.stem_vocals),
    DRUMS("drums", R.string.stem_drums),
    GUITAR("guitar", R.string.stem_guitar),
    BASS("bass", R.string.stem_bass),
    PIANO("piano", R.string.stem_piano),
    OTHER("other", R.string.stem_other),
}

/** Per-stem mixer channel state: volume 0..1, Mute, and Solo. */
data class StemChannelState(
    val volume: Float = 1f,
    val muted: Boolean = false,
    val solo: Boolean = false,
)

/** Complete 6-channel mix state with standard DAW/Moises Solo & Mute gain rules. */
data class StemMixState(
    val channels: Map<StemTrack, StemChannelState> = StemTrack.entries.associateWith { StemChannelState() },
) {
    val anySolo: Boolean get() = channels.values.any { it.solo }

    fun channel(track: StemTrack): StemChannelState = channels[track] ?: StemChannelState()

    fun effectiveGain(track: StemTrack): Float {
        val ch = channel(track)
        if (anySolo) {
            return if (ch.solo && !ch.muted) ch.volume.coerceIn(0f, 1f) else 0f
        }
        return if (ch.muted) 0f else ch.volume.coerceIn(0f, 1f)
    }

    fun withVolume(track: StemTrack, volume: Float): StemMixState {
        val current = channel(track)
        val clamped = volume.coerceIn(0f, 1f)
        return copy(channels = channels + (track to current.copy(volume = clamped, muted = if (clamped > 0f && current.muted) false else current.muted)))
    }

    fun toggleMute(track: StemTrack): StemMixState {
        val current = channel(track)
        return copy(channels = channels + (track to current.copy(muted = !current.muted)))
    }

    fun toggleSolo(track: StemTrack): StemMixState {
        val current = channel(track)
        return copy(channels = channels + (track to current.copy(solo = !current.solo)))
    }

    companion object {
        fun original(): StemMixState = StemMixState()

        fun karaoke(): StemMixState =
            StemMixState(
                StemTrack.entries.associateWith {
                    if (it == StemTrack.VOCALS) StemChannelState(volume = 0f, muted = true)
                    else StemChannelState(volume = 1f)
                },
            )

        fun vocalsOnly(): StemMixState =
            StemMixState(
                StemTrack.entries.associateWith {
                    if (it == StemTrack.VOCALS) StemChannelState(volume = 1f, solo = true)
                    else StemChannelState(volume = 1f)
                },
            )

        fun noDrums(): StemMixState =
            StemMixState(
                StemTrack.entries.associateWith {
                    if (it == StemTrack.DRUMS) StemChannelState(volume = 0f, muted = true)
                    else StemChannelState(volume = 1f)
                },
            )
    }
}

/** Lifecycle state of AI 6-stem separation for the currently playing song. */
sealed class StemJobState {
    data object Idle : StemJobState()
    data class Preparing(val songId: String, val message: String) : StemJobState()
    data class Separating(val songId: String, val progress: Float, val message: String) : StemJobState()
    data class Ready(val songId: String, val files: Map<StemTrack, File>) : StemJobState()
    data class Error(val songId: String, val message: String, val needsServerSetup: Boolean = false) : StemJobState()
}
