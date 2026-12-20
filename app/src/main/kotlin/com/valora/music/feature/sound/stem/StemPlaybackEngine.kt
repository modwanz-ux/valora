package com.valora.music.feature.sound.stem

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.valora.music.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/**
 * Real 6-track synchronized stem playback engine (VOCALS, DRUMS, GUITAR, BASS, PIANO, OTHER).
 *
 * When 6 separated stems are active for the current song:
 * - The main ExoPlayer remains the master clock (preserving lyrics sync, seekbar, media session,
 *   sleep timer, and queue) with its audio output muted via [onMuteChanged].
 * - Six lightweight local-file ExoPlayer instances play the 6 cached stem tracks in lockstep,
 *   each with real-time volume, Mute, and Solo controls plus periodic drift correction (<35 ms).
 */
class StemPlaybackEngine(
    private val context: Context,
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val mainPlayer: () -> ExoPlayer,
    private val masterVolume: () -> Float,
    private val onMuteChanged: () -> Unit,
) {
    private val players = LinkedHashMap<StemTrack, ExoPlayer>(StemTrack.entries.size)
    private var loadedSongId: String? = null
    private var separationJob: Job? = null
    private var syncJob: Job? = null
    private var enabled = false

    val isMutingMainPlayer: Boolean
        get() = enabled && loadedSongId != null && loadedSongId == mainPlayer().currentMediaItem?.mediaId && players.size == StemTrack.entries.size

    init {
        StemManager.engine = this
    }

    fun onMediaItemChanged(item: MediaItem?) {
        separationJob?.cancel()
        val songId = item?.mediaId
        val title = item?.mediaMetadata?.title?.toString()
        StemManager.updateSong(songId, title)

        if (songId == null) {
            unloadStems()
            StemManager.updateJobState(StemJobState.Idle)
            return
        }

        val cached = StemRepository.cachedStems(context, songId)
        if (cached != null) {
            StemManager.updateJobState(StemJobState.Ready(songId, cached))
            if (enabled) {
                loadAndSyncStems(songId, cached)
            } else {
                unloadStems()
            }
        } else {
            unloadStems()
            StemManager.updateJobState(StemJobState.Idle)
        }
    }

    fun onPlayWhenReadyChanged(playWhenReady: Boolean) {
        if (!isMutingMainPlayer) return
        val pos = mainPlayer().currentPosition
        players.values.forEach { p ->
            if (abs(p.currentPosition - pos) > 40L) p.seekTo(pos)
            p.playWhenReady = playWhenReady
        }
    }

    fun onSeek(positionMs: Long) {
        if (!isMutingMainPlayer) return
        players.values.forEach { p -> p.seekTo(positionMs) }
    }

    fun onPlaybackParametersChanged(params: PlaybackParameters) {
        if (!isMutingMainPlayer) return
        players.values.forEach { p -> p.playbackParameters = params }
    }

    fun onMasterVolumeChanged() {
        applyMixGains()
    }

    fun setEnabled(enable: Boolean) {
        if (enabled == enable) return
        enabled = enable
        val currentId = mainPlayer().currentMediaItem?.mediaId
        if (enabled && currentId != null) {
            val state = StemManager.jobState.value
            if (state is StemJobState.Ready && state.songId == currentId) {
                loadAndSyncStems(currentId, state.files)
            } else {
                val cached = StemRepository.cachedStems(context, currentId)
                if (cached != null) {
                    StemManager.updateJobState(StemJobState.Ready(currentId, cached))
                    loadAndSyncStems(currentId, cached)
                }
            }
        } else {
            unloadStems()
        }
    }

    fun startSeparation(serverUrl: String) {
        val exo = mainPlayer()
        val item = exo.currentMediaItem ?: return
        val songId = item.mediaId
        separationJob?.cancel()
        separationJob = scope.launch(Dispatchers.Main) {
            val result = StemRepository.separate(
                context = context,
                graph = graph,
                item = item,
                serverUrlRaw = serverUrl,
                onProgress = { state ->
                    if (mainPlayer().currentMediaItem?.mediaId == songId) {
                        StemManager.updateJobState(state)
                    }
                },
            )
            if (mainPlayer().currentMediaItem?.mediaId != songId) return@launch
            StemManager.updateJobState(result)
            if (result is StemJobState.Ready) {
                enabled = true
                loadAndSyncStems(songId, result.files)
            }
        }
    }

    fun applyMixGains() {
        if (players.isEmpty()) return
        val mix = StemManager.mixState.value
        val master = masterVolume().coerceIn(0f, 1f)
        players.forEach { (track, p) ->
            p.volume = (mix.effectiveGain(track) * master).coerceIn(0f, 1f)
        }
    }

    private fun loadAndSyncStems(songId: String, files: Map<StemTrack, File>) {
        if (loadedSongId == songId && players.size == StemTrack.entries.size) {
            applyMixGains()
            StemManager.updateActive(true)
            onMuteChanged()
            return
        }
        releaseStemPlayersOnly()
        val exo = mainPlayer()
        val pos = exo.currentPosition
        val play = exo.playWhenReady && exo.playbackState != Player.STATE_ENDED
        val params = exo.playbackParameters
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        runCatching {
            StemTrack.entries.forEach { track ->
                val file = files.getValue(track)
                val p = ExoPlayer.Builder(context)
                    .setAudioAttributes(attrs, false) // main player owns audio focus
                    .build()
                p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                p.playbackParameters = params
                p.prepare()
                p.seekTo(pos)
                p.playWhenReady = play
                players[track] = p
            }
            loadedSongId = songId
            applyMixGains()
            StemManager.updateActive(true)
            onMuteChanged()
            startDriftSyncLoop()
        }.onFailure { t ->
            Log.e(TAG, "Failed to initialize 6-stem players", t)
            unloadStems()
            StemManager.updateJobState(StemJobState.Error(songId, "Gagal memutar 6 stem: ${t.message}"))
        }
    }

    private fun startDriftSyncLoop() {
        syncJob?.cancel()
        syncJob = scope.launch(Dispatchers.Main) {
            while (isActive && isMutingMainPlayer) {
                delay(300)
                val exo = mainPlayer()
                val playing = exo.isPlaying
                val targetPos = exo.currentPosition
                val params = exo.playbackParameters
                players.values.forEach { p ->
                    if (p.playbackParameters != params) p.playbackParameters = params
                    if (p.playWhenReady != playing) p.playWhenReady = playing
                    if (playing && abs(p.currentPosition - targetPos) > 35L) {
                        p.seekTo(targetPos)
                    }
                }
            }
        }
    }

    private fun unloadStems() {
        syncJob?.cancel()
        syncJob = null
        releaseStemPlayersOnly()
        loadedSongId = null
        StemManager.updateActive(false)
        onMuteChanged()
    }

    private fun releaseStemPlayersOnly() {
        players.values.forEach { runCatching { it.release() } }
        players.clear()
    }

    fun release() {
        separationJob?.cancel()
        unloadStems()
        if (StemManager.engine === this) StemManager.engine = null
    }

    companion object {
        private const val TAG = "ValoraStemEngine"
    }
}
