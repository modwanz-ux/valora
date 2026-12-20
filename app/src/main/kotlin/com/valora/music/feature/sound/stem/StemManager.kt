package com.valora.music.feature.sound.stem

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Shared state bridge between [StemPlaybackEngine] (in PlaybackService) and the Compose UI ([StemMixerSheet]).
 */
object StemManager {
    private val _jobState = MutableStateFlow<StemJobState>(StemJobState.Idle)
    val jobState: StateFlow<StemJobState> = _jobState

    private val _mixState = MutableStateFlow(StemMixState())
    val mixState: StateFlow<StemMixState> = _mixState

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    private val _songTitle = MutableStateFlow<String?>(null)
    val songTitle: StateFlow<String?> = _songTitle

    private val _songId = MutableStateFlow<String?>(null)
    val songId: StateFlow<String?> = _songId

    @Volatile
    internal var engine: StemPlaybackEngine? = null

    fun setVolume(track: StemTrack, volume: Float) {
        _mixState.value = _mixState.value.withVolume(track, volume)
        engine?.applyMixGains()
    }

    fun toggleMute(track: StemTrack) {
        _mixState.value = _mixState.value.toggleMute(track)
        engine?.applyMixGains()
    }

    fun toggleSolo(track: StemTrack) {
        _mixState.value = _mixState.value.toggleSolo(track)
        engine?.applyMixGains()
    }

    fun applyPreset(state: StemMixState) {
        _mixState.value = state
        engine?.applyMixGains()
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
