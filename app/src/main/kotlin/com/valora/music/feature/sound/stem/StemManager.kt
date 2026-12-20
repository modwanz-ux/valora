package com.valora.music.feature.sound.stem

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Shared state bridge between [StemPlaybackEngine] (AI 6-stem playback),
 * [com.valora.music.feature.sound.dsp.StemDspStage] (instant on-device 6-stem DSP),
 * and the Compose UI ([StemMixerDialog]).
 */
object StemManager {
    private val _jobState = MutableStateFlow<StemJobState>(StemJobState.Idle)
    val jobState: StateFlow<StemJobState> = _jobState

    private val _mixState = MutableStateFlow(StemMixState())
    val mixState: StateFlow<StemMixState> = _mixState

    /** True when real 6-file AI stem playback is active for the current song. */
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    /** True when instant on-device 6-stem DSP mixer is enabled (default true so all 6 sliders work immediately). */
    private val _dspEnabled = MutableStateFlow(true)
    val dspEnabled: StateFlow<Boolean> = _dspEnabled

    private val _songTitle = MutableStateFlow<String?>(null)
    val songTitle: StateFlow<String?> = _songTitle

    private val _songId = MutableStateFlow<String?>(null)
    val songId: StateFlow<String?> = _songId

    @Volatile
    internal var engine: StemPlaybackEngine? = null

    fun setVolume(track: StemTrack, volume: Float) {
        if (!_dspEnabled.value && !_active.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.withVolume(track, volume)
        engine?.applyMixGains()
    }

    fun toggleMute(track: StemTrack) {
        if (!_dspEnabled.value && !_active.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.toggleMute(track)
        engine?.applyMixGains()
    }

    fun toggleSolo(track: StemTrack) {
        if (!_dspEnabled.value && !_active.value) _dspEnabled.value = true
        _mixState.value = _mixState.value.toggleSolo(track)
        engine?.applyMixGains()
    }

    fun applyPreset(state: StemMixState) {
        if (!_dspEnabled.value && !_active.value) _dspEnabled.value = true
        _mixState.value = state
        engine?.applyMixGains()
    }

    fun setDspEnabled(enabled: Boolean) {
        _dspEnabled.value = enabled
    }

    fun hasCustomMix(): Boolean {
        val m = _mixState.value
        return StemTrack.entries.any { kotlin.math.abs(m.effectiveGain(it) - 1f) > 0.01f }
    }

    fun requestSeparation(serverUrl: String) {
        engine?.startSeparation(serverUrl)
    }

    fun setStemPlaybackEnabled(enabled: Boolean) {
        engine?.setEnabled(enabled)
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
