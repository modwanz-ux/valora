package com.valora.music.feature.sound.stem

import com.valora.music.R
import java.io.File

/**
 * The 6 independent AI-separated audio stems produced by HTDemucs 6-stem (`htdemucs_6s`):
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

/** Per-stem mixer channel state: independent volume 0..1, Mute (M), and Solo (S). */
data class StemChannelState(
    val volume: Float = 1f,
    val muted: Boolean = false,
    val solo: Boolean = false,
)

/**
 * Complete 6-channel mix state with:
 * - Independent per-stem volume (0..1)
 * - Master volume (0..1)
 * - Manual multi-stem Solo (S) & Mute (M)
 * - Auto Solo (tap any stem to isolate it cleanly and restore exact previous mix when turned off)
 */
data class StemMixState(
    val channels: Map<StemTrack, StemChannelState> = StemTrack.entries.associateWith { StemChannelState() },
    val masterVolume: Float = 1f,
    val autoSoloTrack: StemTrack? = null,
    val preAutoSoloChannels: Map<StemTrack, StemChannelState>? = null,
) {
    val anyManualSolo: Boolean get() = channels.values.any { it.solo }

    fun channel(track: StemTrack): StemChannelState = channels[track] ?: StemChannelState()

    fun isEffectivelySoloed(track: StemTrack): Boolean =
        autoSoloTrack == track || (autoSoloTrack == null && channel(track).solo)

    /** Effective linear gain 0..1 for [track] before masterVolume. */
    fun effectiveGain(track: StemTrack): Float {
        val ch = channel(track)
        if (autoSoloTrack != null) {
            return if (track == autoSoloTrack && !ch.muted) {
                ch.volume.coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        if (anyManualSolo) {
            return if (ch.solo && !ch.muted) ch.volume.coerceIn(0f, 1f) else 0f
        }
        return if (ch.muted) 0f else ch.volume.coerceIn(0f, 1f)
    }

    /** Final output gain 0..1 for [track] including Master Volume. */
    fun finalGain(track: StemTrack): Float = (effectiveGain(track) * masterVolume.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    fun withMasterVolume(volume: Float): StemMixState = copy(masterVolume = volume.coerceIn(0f, 1f))

    fun withVolume(track: StemTrack, volume: Float): StemMixState {
        val current = channel(track)
        val clamped = volume.coerceIn(0f, 1f)
        val updated = current.copy(volume = clamped, muted = if (clamped > 0f && current.muted) false else current.muted)
        return copy(channels = channels + (track to updated))
    }

    fun toggleMute(track: StemTrack): StemMixState {
        val current = channel(track)
        val nextMuted = !current.muted
        val nextAutoSolo = if (autoSoloTrack == track && nextMuted) null else autoSoloTrack
        val restored = if (autoSoloTrack == track && nextMuted && preAutoSoloChannels != null) {
            preAutoSoloChannels + (track to (preAutoSoloChannels[track] ?: current).copy(muted = true))
        } else {
            channels + (track to current.copy(muted = nextMuted))
        }
        return copy(
            channels = restored,
            autoSoloTrack = nextAutoSolo,
            preAutoSoloChannels = if (nextAutoSolo == null) null else preAutoSoloChannels,
        )
    }

    /** Manual multi-stem Solo button (S): supports combining multiple soloed stems. */
    fun toggleSolo(track: StemTrack): StemMixState {
        val baseChannels = if (autoSoloTrack != null) {
            val restored = preAutoSoloChannels ?: channels
            restored.mapValues { (t, ch) -> ch.copy(solo = (t == autoSoloTrack)) }
        } else {
            channels
        }
        val current = baseChannels[track] ?: StemChannelState()
        val nextSolo = !current.solo
        val nextVol = if (nextSolo && current.volume <= 0.01f) 1f else current.volume
        return copy(
            channels = baseChannels + (track to current.copy(solo = nextSolo, muted = if (nextSolo) false else current.muted, volume = nextVol)),
            autoSoloTrack = null,
            preAutoSoloChannels = null,
        )
    }

    /**
     * Auto Solo: tapping a stem isolates ONLY that stem (all other 5 stems automatically silent).
     * Tapping the same stem again restores the exact previous mixer configuration without losing user volumes.
     */
    fun toggleAutoSolo(track: StemTrack): StemMixState {
        if (autoSoloTrack == track) {
            return copy(
                channels = preAutoSoloChannels ?: channels,
                autoSoloTrack = null,
                preAutoSoloChannels = null,
            )
        }
        val snapshot = preAutoSoloChannels ?: channels
        val target = channels[track] ?: StemChannelState()
        val ensuredVol = if (target.volume <= 0.01f) 1f else target.volume
        return copy(
            channels = channels + (track to target.copy(volume = ensuredVol, muted = false)),
            autoSoloTrack = track,
            preAutoSoloChannels = snapshot,
        )
    }

    companion object {
        fun original(masterVolume: Float = 1f): StemMixState = StemMixState(masterVolume = masterVolume)

        fun karaoke(masterVolume: Float = 1f): StemMixState =
            StemMixState(
                channels = StemTrack.entries.associateWith {
                    if (it == StemTrack.VOCALS) StemChannelState(volume = 0f, muted = true)
                    else StemChannelState(volume = 1f)
                },
                masterVolume = masterVolume,
            )

        fun vocalsOnly(masterVolume: Float = 1f): StemMixState =
            StemMixState(
                channels = StemTrack.entries.associateWith {
                    if (it == StemTrack.VOCALS) StemChannelState(volume = 1f, solo = true)
                    else StemChannelState(volume = 1f)
                },
                masterVolume = masterVolume,
            )

        fun noDrums(masterVolume: Float = 1f): StemMixState =
            StemMixState(
                channels = StemTrack.entries.associateWith {
                    if (it == StemTrack.DRUMS) StemChannelState(volume = 0f, muted = true)
                    else StemChannelState(volume = 1f)
                },
                masterVolume = masterVolume,
            )
    }
}

/** Lifecycle state of real AI 6-stem separation (`htdemucs_6s`) for the currently playing song. */
sealed class StemJobState {
    data object Idle : StemJobState()
    data class Preparing(val songId: String, val message: String) : StemJobState()
    data class Separating(val songId: String, val progress: Float, val message: String) : StemJobState()
    data class Ready(val songId: String, val files: Map<StemTrack, File>) : StemJobState()
    data class Error(val songId: String, val message: String, val needsServerSetup: Boolean = false) : StemJobState()
}
