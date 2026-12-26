package com.valora.music.ui.video

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.valora.engine.model.ArtistRef
import com.valora.engine.model.Thumbnail
import com.valora.engine.model.Track
import com.valora.engine.model.pick
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

enum class VideoThemeMode(val label: String) {
    FOLLOW_APP("Ikuti aplikasi"),
    DARK("Gelap"),
    LIGHT("Terang"),
}

@Serializable
data class SavedVideoItem(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSec: Int? = null,
    val thumbnailUrl: String? = null,
    val savedAt: Long = System.currentTimeMillis(),
) {
    fun toTrack(): Track = Track(
        videoId = videoId,
        title = title,
        artists = if (channel.isNotBlank()) listOf(ArtistRef(name = channel, id = null)) else emptyList(),
        album = null,
        durationSec = durationSec,
        thumbnails = thumbnailUrl?.let { listOf(Thumbnail(it, 640, 360)) } ?: emptyList(),
    )

    companion object {
        fun fromTrack(track: Track): SavedVideoItem = SavedVideoItem(
            videoId = track.videoId,
            title = track.title,
            channel = track.artists.joinToString(", ") { it.name }.ifBlank { "YouTube" },
            durationSec = track.durationSec,
            thumbnailUrl = track.thumbnails.pick(640)?.url,
        )
    }
}

data class VideoPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val chipActiveBg: Color,
    val chipActiveText: Color,
    val accent: Color = Color(0xFFE52D27),
)

object VideoModeStore {
    private const val PREF_FILE = "valora_video_mode_prefs"
    private val json = Json { ignoreUnknownKeys = true }
    private var initialized = false

    var themeMode by mutableStateOf(VideoThemeMode.FOLLOW_APP)
        private set
    var autoPlay by mutableStateOf(true)
        private set
    var backgroundPlay by mutableStateOf(false)
        private set
    var defaultQuality by mutableStateOf("Otomatis")
        private set
    var defaultSpeed by mutableFloatStateOf(1.0f)
        private set

    var watchHistory by mutableStateOf<List<SavedVideoItem>>(emptyList())
        private set
    var watchLater by mutableStateOf<List<SavedVideoItem>>(emptyList())
        private set
    var likedVideos by mutableStateOf<List<SavedVideoItem>>(emptyList())
        private set
    var searchHistory by mutableStateOf<List<String>>(emptyList())
        private set
    var subscribedChannels by mutableStateOf<Set<String>>(emptySet())
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val sp = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        themeMode = runCatching {
            VideoThemeMode.valueOf(sp.getString("theme_mode", VideoThemeMode.FOLLOW_APP.name) ?: VideoThemeMode.FOLLOW_APP.name)
        }.getOrDefault(VideoThemeMode.FOLLOW_APP)
        autoPlay = sp.getBoolean("auto_play", true)
        backgroundPlay = sp.getBoolean("bg_play", false)
        defaultQuality = sp.getString("quality", "Otomatis") ?: "Otomatis"
        defaultSpeed = sp.getFloat("speed", 1.0f)
        watchHistory = decodeList(sp.getString("history", null))
        watchLater = decodeList(sp.getString("watch_later", null))
        likedVideos = decodeList(sp.getString("liked", null))
        searchHistory = runCatching {
            sp.getString("search_history", null)?.let { json.decodeFromString<List<String>>(it) } ?: emptyList()
        }.getOrDefault(emptyList())
        subscribedChannels = sp.getStringSet("subs", emptySet())?.toSet() ?: emptySet()
    }

    fun setTheme(context: Context, mode: VideoThemeMode) {
        themeMode = mode
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putString("theme_mode", mode.name).apply()
    }

    fun setAutoPlay(context: Context, enabled: Boolean) {
        autoPlay = enabled
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putBoolean("auto_play", enabled).apply()
    }

    fun setBackgroundPlay(context: Context, enabled: Boolean) {
        backgroundPlay = enabled
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putBoolean("bg_play", enabled).apply()
    }

    fun setQuality(context: Context, q: String) {
        defaultQuality = q
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putString("quality", q).apply()
    }

    fun setSpeed(context: Context, s: Float) {
        defaultSpeed = s
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putFloat("speed", s).apply()
    }

    fun maxQualityHeight(): Int = when (defaultQuality) {
        "360p" -> 360
        "480p" -> 480
        "720p" -> 720
        "1080p" -> 1080
        else -> 720
    }

    fun recordWatch(context: Context, track: Track) {
        val item = SavedVideoItem.fromTrack(track)
        val updated = (listOf(item) + watchHistory.filterNot { it.videoId == track.videoId }).take(60)
        watchHistory = updated
        saveList(context, "history", updated)
    }

    fun toggleLike(context: Context, track: Track): Boolean {
        val exists = likedVideos.any { it.videoId == track.videoId }
        val updated = if (exists) {
            likedVideos.filterNot { it.videoId == track.videoId }
        } else {
            (listOf(SavedVideoItem.fromTrack(track)) + likedVideos).take(100)
        }
        likedVideos = updated
        saveList(context, "liked", updated)
        return !exists
    }

    fun isLiked(videoId: String): Boolean = likedVideos.any { it.videoId == videoId }

    fun toggleWatchLater(context: Context, track: Track): Boolean {
        val exists = watchLater.any { it.videoId == track.videoId }
        val updated = if (exists) {
            watchLater.filterNot { it.videoId == track.videoId }
        } else {
            (listOf(SavedVideoItem.fromTrack(track)) + watchLater).take(100)
        }
        watchLater = updated
        saveList(context, "watch_later", updated)
        return !exists
    }

    fun toggleSubscribe(context: Context, channel: String): Boolean {
        val key = channel.trim().lowercase()
        val exists = key in subscribedChannels
        val updated = if (exists) subscribedChannels - key else subscribedChannels + key
        subscribedChannels = updated
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().putStringSet("subs", updated).apply()
        return !exists
    }

    fun isSubscribed(channel: String): Boolean = channel.trim().lowercase() in subscribedChannels

    fun recordSearch(context: Context, query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        val updated = (listOf(q) + searchHistory.filterNot { it.equals(q, ignoreCase = true) }).take(30)
        searchHistory = updated
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("search_history", json.encodeToString(updated))
            .apply()
    }

    fun clearWatchHistory(context: Context) {
        watchHistory = emptyList()
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().remove("history").apply()
    }

    fun clearSearchHistory(context: Context) {
        searchHistory = emptyList()
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit().remove("search_history").apply()
    }

    fun listDownloadedVideos(): List<File> {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Valora")
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return runCatching {
            dir.walkTopDown()
                .filter { it.isFile && it.extension.lowercase() in setOf("mp4", "mkv", "webm", "mov") }
                .sortedByDescending { it.lastModified() }
                .toList()
        }.getOrDefault(emptyList())
    }

    fun palette(appPalette: com.valora.music.ui.theme.Palette): VideoPalette {
        if (themeMode == VideoThemeMode.FOLLOW_APP) {
            return VideoPalette(
                isDark = appPalette.dark,
                bg = appPalette.background,
                surface = appPalette.surface,
                surfaceVariant = appPalette.surfaceHigh,
                text = appPalette.text,
                muted = appPalette.muted,
                border = appPalette.line,
                chipActiveBg = appPalette.accent,
                chipActiveText = appPalette.onAccent,
                accent = appPalette.accent,
            )
        }
        return palette(appIsDark = themeMode == VideoThemeMode.DARK)
    }

    fun palette(appIsDark: Boolean): VideoPalette {
        val dark = when (themeMode) {
            VideoThemeMode.FOLLOW_APP -> appIsDark
            VideoThemeMode.DARK -> true
            VideoThemeMode.LIGHT -> false
        }
        return if (dark) {
            VideoPalette(
                isDark = true,
                bg = Color(0xFF0E0E0E),
                surface = Color(0xFF1A1A1A),
                surfaceVariant = Color(0xFF242424),
                text = Color.White,
                muted = Color(0xFF9E9E9E),
                border = Color.White.copy(alpha = 0.12f),
                chipActiveBg = Color.White,
                chipActiveText = Color(0xFF101010),
                accent = Color(0xFFE52D27),
            )
        } else {
            VideoPalette(
                isDark = false,
                bg = Color(0xFFF6F6F7),
                surface = Color(0xFFFFFFFF),
                surfaceVariant = Color(0xFFEBEBEF),
                text = Color(0xFF111114),
                muted = Color(0xFF5F6368),
                border = Color.Black.copy(alpha = 0.10f),
                chipActiveBg = Color(0xFF111114),
                chipActiveText = Color.White,
                accent = Color(0xFFE52D27),
            )
        }
    }

    private fun decodeList(raw: String?): List<SavedVideoItem> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<SavedVideoItem>>(raw) }.getOrDefault(emptyList())

    private fun saveList(context: Context, key: String, items: List<SavedVideoItem>) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(key, json.encodeToString(items))
            .apply()
    }
}
