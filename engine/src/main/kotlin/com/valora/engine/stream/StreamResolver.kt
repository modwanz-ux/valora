package com.valora.engine.stream

import com.valora.engine.json.at
import com.valora.engine.json.items
import com.valora.engine.json.num
import com.valora.engine.json.str
import com.valora.engine.model.AudioFormat
import com.valora.engine.model.StreamSet
import com.valora.engine.model.Unplayable
import com.valora.engine.model.VideoFormat
import com.valora.engine.net.ClientProfile
import com.valora.engine.net.Clients
import com.valora.engine.net.InnerTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Finds playable audio for a song: asks each client in [order] until one gives audio URLs that really answer.
 *
 * Format URLs are verified in parallel with tight timeouts so a refused client fails fast (<4 s) and immediately
 * falls back to the next client instead of stalling playback.
 */
class StreamResolver(
    private val innerTube: InnerTube,
    private val order: List<ClientProfile> = Clients.PLAYBACK_ORDER,
    private val verify: Boolean = true,
) {
    private val probeHttp by lazy {
        innerTube.http.newBuilder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun resolve(videoId: String): StreamSet {
        val reasons = ArrayList<String>()
        for (profile in order) {
            val set =
                try {
                    withTimeoutOrNull(7_000) { request(profile, videoId) }
                        ?: throw Unplayable(videoId, "timed out")
                } catch (e: Unplayable) {
                    reasons += "${profile.clientName}: ${e.reason}"
                    continue
                } catch (e: Exception) {
                    reasons += "${profile.clientName}: ${e.message}"
                    continue
                }
            if (set.formats.isEmpty()) {
                reasons += "${profile.clientName}: no audio"
                continue
            }
            if (!verify) return set
            // Verify top candidate audio formats concurrently (bounded 3.8s total) to avoid socket saturation
            val toCheck =
                if (set.formats.size <= 6) {
                    set.formats
                } else {
                    val opus = set.formats.filter { it.isOpus }.take(3)
                    val other = set.formats.filter { !it.isOpus }.take(3)
                    (opus + other).distinctBy { it.itag }
                }
            val ok = coroutineScope {
                toCheck.map { fmt ->
                    async(Dispatchers.IO) {
                        val reachable = withTimeoutOrNull(3_800) { answers(fmt.url, profile.userAgent) } == true
                        if (reachable) fmt else null
                    }
                }.awaitAll().filterNotNull()
            }
            if (ok.isNotEmpty()) return set.copy(formats = ok)
            reasons += "${profile.clientName}: URLs refused"
        }
        throw Unplayable(videoId, reasons.joinToString("; "))
    }

    private suspend fun request(profile: ClientProfile, videoId: String): StreamSet {
        val root =
            innerTube.call(profile, "player", withLogin = profile.acceptsLogin) {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                putJsonObject("playbackContext") {
                    putJsonObject("contentPlaybackContext") { put("html5Preference", "HTML5_PREF_WANTS") }
                }
            }
        return parsePlayer(root, videoId, profile.clientName, profile.userAgent)
    }

    private suspend fun answers(url: String, userAgent: String): Boolean =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-1023")
                .get()
                .build()
            runCatching {
                probeHttp.newCall(req).execute().use { resp ->
                    if (resp.code != 200 && resp.code != 206) return@use false
                    val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (ct.startsWith("text/") || ct.contains("html") || ct.contains("json")) return@use false
                    true
                }
            }.getOrDefault(false)
        }
}

/** Reads the streams of a "player" answer: audio formats by bitrate and the H.264 video-only formats by height. */
internal fun parsePlayer(root: kotlinx.serialization.json.JsonElement, videoId: String, clientName: String, userAgent: String): StreamSet {
    val status = root.at("playabilityStatus", "status").str()
    if (status != "OK") {
        throw Unplayable(videoId, root.at("playabilityStatus", "reason").str() ?: status ?: "unknown")
    }
    val videos =
        root.at("streamingData", "adaptiveFormats").items().mapNotNull { f ->
            val mime = f.at("mimeType").str() ?: return@mapNotNull null
            if (!mime.startsWith("video/mp4") || !mime.contains("avc1")) return@mapNotNull null
            val url = f.at("url").str() ?: return@mapNotNull null
            VideoFormat(
                itag = f.at("itag").num()?.toInt() ?: return@mapNotNull null,
                mimeType = mime,
                width = f.at("width").num()?.toInt() ?: 0,
                height = f.at("height").num()?.toInt() ?: 0,
                url = url,
            )
        }.sortedByDescending { it.height }
    val adaptiveAudio =
        root.at("streamingData", "adaptiveFormats").items().mapNotNull { f ->
            val mime = f.at("mimeType").str() ?: return@mapNotNull null
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val url = f.at("url").str() ?: return@mapNotNull null
            AudioFormat(
                itag = f.at("itag").num()?.toInt() ?: return@mapNotNull null,
                mimeType = mime,
                bitrate = f.at("bitrate").num()?.toInt() ?: 0,
                url = url,
                contentLength = f.at("contentLength").num(),
                sampleRate = f.at("audioSampleRate").num()?.toInt(),
                channels = f.at("audioChannels").num()?.toInt(),
                quality = f.at("audioQuality").str(),
            )
        }.sortedByDescending { it.bitrate }
    // Fallback to muxed streamingData.formats (e.g. itag 18) if adaptive audio URLs were omitted (SABR-only)
    val formats =
        adaptiveAudio.ifEmpty {
            root.at("streamingData", "formats").items().mapNotNull { f ->
                val mime = f.at("mimeType").str() ?: return@mapNotNull null
                val url = f.at("url").str() ?: return@mapNotNull null
                AudioFormat(
                    itag = f.at("itag").num()?.toInt() ?: return@mapNotNull null,
                    mimeType = mime,
                    bitrate = f.at("bitrate").num()?.toInt() ?: 96_000,
                    url = url,
                    contentLength = f.at("contentLength").num(),
                    sampleRate = f.at("audioSampleRate").num()?.toInt(),
                    channels = f.at("audioChannels").num()?.toInt(),
                    quality = f.at("audioQuality").str(),
                )
            }.sortedByDescending { it.bitrate }
        }
    val expire = formats.firstOrNull()?.url?.toHttpUrlOrNull()?.queryParameter("expire")?.toLongOrNull()
    return StreamSet(
        videoId = videoId,
        formats = formats,
        expiresAt = expire,
        loudnessDb = (root.at("playerConfig", "audioConfig", "loudnessDb") as? JsonPrimitive)?.doubleOrNull,
        durationSec = root.at("videoDetails", "lengthSeconds").num()?.toInt(),
        title = root.at("videoDetails", "title").str(),
        author = root.at("videoDetails", "author").str(),
        clientName = clientName,
        userAgent = userAgent,
        perceptualLoudnessDb = (root.at("playerConfig", "audioConfig", "perceptualLoudnessDb") as? JsonPrimitive)?.doubleOrNull,
        videos = videos,
    )
}

/** The video stream for the player's video mode: the largest H.264 stream up to [maxHeight] (720 p by default). */
fun StreamSet.chooseVideo(maxHeight: Int = 720): VideoFormat? = videos.filter { it.height in 1..maxHeight }.maxByOrNull { it.height } ?: videos.minByOrNull { it.height }

/** Picks the format to play: Opus when allowed (better at the same size), then by bitrate for the quality wanted. */
fun StreamSet.choose(preferOpus: Boolean = true, highQuality: Boolean = true): AudioFormat? {
    val pool = if (preferOpus) formats.filter { it.isOpus }.ifEmpty { formats } else formats.filter { !it.isOpus }.ifEmpty { formats }
    return if (highQuality) pool.maxByOrNull { it.bitrate } else pool.minByOrNull { it.bitrate }
}
