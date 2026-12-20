package com.valora.music.feature.sound.stem

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Shared state bridge between [com.valora.music.feature.sound.dsp.SpectralStemStage]
 * (real-time on-device STFT + HPSS 6-stem engine, 100% without AI) and [StemMixerDialog].
 */
object StemManager {
    private val _jobState = MutableStateFlow<StemJobState>(StemJobState.Idle)
    val jobState: StateFlow<StemJobState> = _jobState

    private val _mixState = MutableStateFlow(StemMixState())
    val mixState: StateFlow<StemMixState> = _mixState

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    /** True when the on-device 6-stem spectral mixer is active (default true so all controls work immediately). */
    private val _dspEnabled = MutableStateFlow(true)
    val dspEnabled: StateFlow<Boolean> = _dspEnabled

    private val _songTitle = MutableStateFlow<String?>(null)
    val songTitle: StateFlow<String?> = _songTitle

    private val _songId = MutableStateFlow<String?>(null)
    val songId: StateFlow<String?> = _songId

    @Volatile
    internal var engine: StemPlaybackEngine? = null

    fun setDspEnabled(enabled: Boolean) {
        _dspEnabled.value = enabled
    }

    fun setMasterVolume(volume: Float) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.withMasterVolume(volume)
    }

    fun setVolume(track: StemTrack, volume: Float) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.withVolume(track, volume)
    }

    fun toggleMute(track: StemTrack) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.toggleMute(track)
    }

    fun toggleSolo(track: StemTrack) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.toggleSolo(track)
    }

    fun toggleAutoSolo(track: StemTrack) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.toggleAutoSolo(track)
    }

    fun applyPreset(state: StemMixState) {
        if (!_dspEnabled.value) _dspEnabled.value = true
        _mixState.value = state
    }

    fun hasCustomMix(): Boolean {
        val m = _mixState.value
        if (abs(m.masterVolume - 1f) > 0.01f) return true
        return StemTrack.entries.any { abs(m.effectiveGain(it) - 1f) > 0.01f }
    }

    internal fun updateSong(songId: String?, title: String?) {
        _songId.value = songId
        _songTitle.value = title
    }

    internal fun updateJobState(state: StemJobState) {
        _jobState.value = state
    }

    internal fun updateActive(isActive: Boolean) {
        _active.value = isActive
    }
}
