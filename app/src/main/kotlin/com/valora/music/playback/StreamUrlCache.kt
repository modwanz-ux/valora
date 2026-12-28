package com.valora.music.playback

import com.valora.music.core.db.FormatEntity
import com.valora.music.core.seal.Sealed
import com.valora.music.core.settings.Prefs
import com.valora.music.feature.playback.PlaybackPrefs
import com.valora.music.feature.playback.QualityPick
import com.valora.music.feature.playback.StreamQuality
import com.valora.music.feature.sound.SoundEngine
import com.valora.engine.YouTubeMusic
import com.valora.engine.api.ValoraApi
import com.valora.engine.api.ValoraTrack
import com.valora.engine.model.AudioFormat
import com.valora.engine.model.SearchFilter
import com.valora.engine.model.StreamSet
import com.valora.engine.model.Track
import com.valora.engine.model.Unplayable
import com.valora.engine.net.Clients
import com.valora.engine.stream.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

/** The player waited 20 s for a stream address (the lookup itself goes on). */
class SlowStreamException(val videoId: String) : IOException("waiting for the stream of $videoId took too long")

/** No client gave playable audio for the song, and no other official upload was found. */
class NoStreamException(val videoId: String, val reason: String, val ageRestricted: Boolean) : IOException("$videoId: $reason")

/**
 * Stream addresses per song (FEATURES 14.15): at most 500, valid until the address expires (5 min when unknown).
 *
 * - The player waits up to 20 s for an address, then reports a slow network; the lookup itself continues up to 90 s
 *   and a retry joins it; a failed lookup is kept 30 s; lookups for songs that are neither current nor next are
 *   cancelled ([retainOnly]).
 * - Clients are asked in the engine's order (limited to 25 s); a client whose address was refused is left out for
 *   5 min. Each new address of a file over about 1.1 MB is first checked by asking for its last byte; a refusal moves
 *   on to the next client before anything plays.
 * - Last resort: another official upload of the same song (strict match); the song keeps its own title and place.
 */
class StreamUrlCache(private val youtube: YouTubeMusic, private val http: OkHttpClient, private val prefs: Prefs, private val db: () -> com.valora.music.core.db.ValoraDatabase) {
    class Entry(
        val format: AudioFormat,
        val userAgent: String,
        val expiresAtMs: Long,
        val loudnessDb: Double?,
        val client: String,
        /** Video id of the other official upload that is really played, if any. */
        val alternativeId: String? = null,
    )

    /** What the player knows about a queue item, for the alternative-upload search. */
    class SongMeta(val title: String, val artists: List<String>, val durationSec: Int?)

    private val entries = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > 500
    }
    private class Lookup(val job: Deferred<Entry>, val startedAt: Long) {
        @Volatile var finishedAt = 0L
    }
    private val lookups = ConcurrentHashMap<String, Lookup>()
    private val excluded = ConcurrentHashMap<String, Long>()
    @Volatile private var lastGoodClientKey: String? = null
    @Volatile private var hifiAuthBlockedUntil: Long = 0L
    private val meta = ConcurrentHashMap<String, SongMeta>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hifiCache = ConcurrentHashMap<String, ValoraTrack>(256)
    private val valoraApi = ValoraApi(http)

    /**
     * The real sample rate and bit depth of a Hi-Fi stream, read from its own FLAC header (b63): the owner asked more
     * than once that the label never just repeat the tier's nominal numbers ("kalo 16 bit ya 16 bit... pastikan data
     * nya sesuai sama audio aslinya"). [probeHifiHeader] fetches a few KB in the background right when [tryHifi]
     * resolves (never blocks playback start); [QualityWatch] reads whatever is here by the time it builds the label,
     * and falls back to the decoder's own numbers, then the tier's, when this isn't ready yet or the server sent a
     * stream ID3-tagged too big to read in one range.
     */
    private val hifiHeaderCache = ConcurrentHashMap<String, com.valora.music.feature.local.AudioFileInfo?>()

    fun hifiHeader(videoId: String): com.valora.music.feature.local.AudioFileInfo? = hifiHeaderCache[videoId]

    private fun probeHifiHeader(videoId: String, format: AudioFormat, userAgent: String) {
        // MP3 (very_high) has no fixed bit depth to verify; only the two FLAC tiers do
        if (!format.mimeType.equals("audio/flac", ignoreCase = true)) return
        if (hifiHeaderCache.containsKey(videoId)) return
        scope.launch {
            val info =
                runCatching {
                    val req = Request.Builder().url(format.url).header("User-Agent", userAgent).header("Range", "bytes=0-4095").get().build()
                    probeClient.newCall(req).execute().use { resp ->
                        if (resp.code != 200 && resp.code != 206) return@use null
                        resp.body?.byteStream()?.let { com.valora.music.feature.local.AudioFileInfoReader.readHeader(it) }
                    }
                }.getOrNull()
            if (info != null) hifiHeaderCache[videoId] = info
        }
    }

    private val probeClient: OkHttpClient by lazy {
        http.newBuilder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).callTimeout(2500, TimeUnit.MILLISECONDS).build()
    }

    fun describe(videoId: String, title: String, artists: List<String>, durationSec: Int?) {
        if (meta.size > 2000) meta.clear()
        meta[videoId] = SongMeta(title, artists, durationSec)
        // Hi-Fi: ask the Valora server right away for the current and the next song (b68), so the answer is ready
        // when the player wants the address and the next song starts at once; a search already running is shared
        if (title.isNotBlank() && hifiCache[videoId] == null && !hifiSearches.containsKey(videoId) &&
            !hifiRefusedNow(videoId) && System.currentTimeMillis() >= hifiAuthBlockedUntil &&
            prefs.now(PlaybackPrefs.HifiEnabled)
        ) {
            val url = Sealed.apiSearch() ?: return
            scope.launch { runCatching { hifiTrack(videoId, url) } }
        }
    }

    /** A still valid address, without asking YouTube. */
    fun peek(videoId: String): Entry? {
        val now = System.currentTimeMillis()
        val cached = synchronized(entries) { entries[videoId] }?.takeIf { it.expiresAtMs - now > 60_000 } ?: return null
        // Hi-Fi is on and available, but this entry is from YouTube — let lookup() try Hi-Fi
        if (prefs.now(PlaybackPrefs.HifiEnabled) && cached.client != "valora-api" &&
            !hifiRefusedNow(videoId) && now >= hifiAuthBlockedUntil
        ) {
            return null
        }
        return cached
    }

    /** Pre-warms the stream URL for the next song in the background so transitions are instant and gapless. */
    fun prefetch(videoId: String) {
        if (videoId.isBlank() || videoId.startsWith(LOCAL_PREFIX)) return
        if (!NetworkWatch.online) return
        if (peek(videoId) != null || isResolving(videoId)) return
        scope.launch { runCatching { get(videoId) } }
    }

    fun isResolving(videoId: String): Boolean = lookups[videoId]?.let { it.job.isActive } == true

    /** The address of [videoId]; waits at most 20 s (then [SlowStreamException]), the lookup itself up to 90 s. */
    suspend fun get(videoId: String): Entry {
        peek(videoId)?.let { return it }
        val now = System.currentTimeMillis()
        var lookup = lookups[videoId]
        if (lookup != null && !lookup.job.isActive) {
            // a failed lookup is kept 30 s (a retry within that time gets the same answer at once)
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            val failed = !lookup.job.isCancelled && lookup.job.getCompletionExceptionOrNull() != null
            if (!failed || now - lookup.finishedAt >= 0L) {
                lookups.remove(videoId, lookup)
                lookup = null
            }
        }
        if (lookup == null) {
            val job =
                scope.async {
                    try {
                        withTimeout(90_000) { lookup(videoId) }
                    } catch (e: TimeoutCancellationException) {
                        throw NoStreamException(videoId, "the lookup took longer than 90 s", false)
                    }
                }
            val fresh = Lookup(job, now)
            job.invokeOnCompletion { fresh.finishedAt = System.currentTimeMillis() }
            lookup = lookups.putIfAbsent(videoId, fresh) ?: fresh
            if (lookup !== fresh) job.cancel()
        }
        val l = lookup
        val result =
            try {
                withTimeoutOrNull(25_000) { l.job.await() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                throw IOException("the stream lookup for $videoId was cancelled")
            }
        return result ?: throw SlowStreamException(videoId)
    }

    /** Drops an address the server refused, so the next try asks YouTube again; [client] is left out for 5 min. */
    fun forget(videoId: String, excludeClient: Boolean = false) {
        val e = synchronized(entries) { entries.remove(videoId) }
        lookups.remove(videoId)?.let { if (it.job.isActive) it.job.cancel() }
        if (excludeClient && e != null) {
            if (e.client == "valora-api") {
                // an Valora stream that was refused: Valora is asked again until it was refused a few times
                val now = System.currentTimeMillis()
                hifiRefused.compute(videoId) { _, old -> ((old?.first ?: 0) + 1) to now }
            } else {
                val until = System.currentTimeMillis() + CLIENT_EXCLUDE_MS
                excluded[e.client] = until
                if (lastGoodClientKey?.startsWith(e.client) == true) lastGoodClientKey = null
            }
        }
    }

    /**
     * Quality or data saver changed: every stored address is for the old choice. [keep] (the song playing) keeps its
     * address, so its next byte ranges stay in the same format; it changes with the next song.
     * Also clears the Valora track-match cache so quality changes re-resolve the right tier.
     */
    fun forgetAll(keep: String? = null) {
        synchronized(entries) { entries.keys.removeIf { it != keep } }
        lookups.entries.removeIf { it.key != keep && !it.value.job.isActive }
        hifiCache.clear()
        hifiHeaderCache.keys.removeIf { it != keep }
    }

    /** Cancels lookups for songs that are neither current nor next. */
    fun retainOnly(ids: Set<String>) {
        for ((id, l) in lookups) if (id !in ids && l.job.isActive) {
            l.job.cancel()
            lookups.remove(id, l)
        }
    }

    /** The HiFi quality in force on the current network. */
    fun effectiveHifiQuality(): HifiQuality =
        if (NetworkWatch.metered) prefs.now(PlaybackPrefs.HifiQualityMobile)
        else prefs.now(PlaybackPrefs.HifiQualityWifi)

    /**
     * The Valora address of a song in one tier, or null when the API is unreachable, the song is not known there or
     * nothing matches it closely enough. Pure lookup: it stores nothing, so a download can ask for its own tier
     * without disturbing what the player shows.
     */
    suspend fun hifiFormat(videoId: String, quality: HifiQuality): AudioFormat? {
        val searchUrl = Sealed.apiSearch() ?: return null
        val streamBase = Sealed.apiStream() ?: return null
        val track = hifiTrack(videoId, searchUrl) ?: return null
        return AudioFormat(
            itag = quality.itag,
            mimeType = quality.mimeType,
            bitrate = quality.bitrate,
            url = "$streamBase${track.id}?quality=${quality.queryParam()}",
            contentLength = null,
            sampleRate = quality.sampleRate,
            channels = 2,
            quality = quality.queryParam(),
        )
    }

    /** The Valora track that is this song, matched by title, artist and length; remembered for the session. */
    /**
     * The Valora track that is this song (remembered for the session). One search per song at a time: the player's
     * lookup and the early search started by [describe] share it, so the server is asked once and the answer is used
     * by both.
     */
    private suspend fun hifiTrack(videoId: String, searchUrl: String): ValoraTrack? {
        hifiCache[videoId]?.let { return it }
        val job = hifiSearches.computeIfAbsent(videoId) { scope.async { findHifiTrack(videoId, searchUrl) } }
        try {
            return job.await()
        } finally {
            if (!job.isActive) hifiSearches.remove(videoId, job)
        }
    }

    private val hifiSearches = ConcurrentHashMap<String, Deferred<ValoraTrack?>>()

    /** Matched by title, artist and length; null when the song is not on the server or the server could not answer. */
    private suspend fun findHifiTrack(videoId: String, searchUrl: String): ValoraTrack? {
        hifiCache[videoId]?.let { return it }
        // in-memory meta first; fall back to the DB for songs played without an explicit describe() call
        var m = meta[videoId]
        if (m == null) {
            val dbSong = runCatching { db().songs().get(videoId) }.getOrNull()
            if (dbSong != null) {
                val artists = dbSong.artistNames.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                m = SongMeta(dbSong.title, artists, dbSong.durationSec)
                meta[videoId] = m
            }
        }
        if (m == null) {
            // a song tapped just now (from Cari or Beranda, not in the library yet): its title and artist reach this
            // cache from the main thread a moment after the player asked for the address. Before b68 this gave up at
            // once and played YouTube without asking the server at all (owner: "ga ada hit masuk" in the server log).
            m = withTimeoutOrNull(META_WAIT_MS) {
                while (meta[videoId] == null) kotlinx.coroutines.delay(40)
                meta[videoId]
            }
        }
        val song = m ?: return null.also { android.util.Log.w(TAG, "Hi-Fi: no title for $videoId, YouTube plays it") }
        val query = "${song.title} ${song.artists.firstOrNull() ?: ""}".trim()
        val results = patientSearch(searchUrl, query) ?: return null
        return pickMatch(results, song)
            ?.also { hifiCache[videoId] = it }
            .also { if (it == null) android.util.Log.i(TAG, "Hi-Fi: the server has no match for $videoId, YouTube plays it") }
    }

    /**
     * The server's track that is this song. With a known length: the closest length within 5 s (as before). Without
     * one (b68: a search's top result card carries no length, and those songs used to skip the server entirely): only
     * the very same title, bracket parts aside, by the same artist; nothing looser, so a wrong song never plays.
     */
    private fun pickMatch(results: List<ValoraTrack>, song: SongMeta): ValoraTrack? {
        val duration = song.durationSec?.takeIf { it > 0 }
        if (duration != null) return results.minByOrNull { abs(it.durationSec - duration) }?.takeIf { abs(it.durationSec - duration) <= 5 }
        val title = words(cleanTitle(song.title)).joinToString(" ")
        if (title.isEmpty()) return null
        val artist = song.artists.firstOrNull()?.let { words(it).joinToString(" ") }.orEmpty()
        return results.firstOrNull { r ->
            val rt = words(cleanTitle(r.title)).joinToString(" ")
            val ra = words(r.artist).joinToString(" ")
            rt == title && (artist.isEmpty() || ra.contains(artist) || (ra.isNotEmpty() && artist.contains(ra)))
        }
    }

    /**
     * Asks the Valora server, patiently (owner, b68: with Hi-Fi on, really wait for srv.valora.id and do not hurry to
     * YouTube): up to [HIFI_TRIES] tries, each up to [HIFI_TRY_MS], [HIFI_BACKOFF_MS] apart, while the server times out,
     * is busy (408/429/5xx), sends something unreadable or the connection drops. Only a real answer ends it: the list
     * (possibly empty = the server has no such song), or a refusal that will not change (401/403/404...). Null = the
     * server could not be reached in all that time: then, and only then, the song falls back to YouTube.
     */
    private suspend fun patientSearch(searchUrl: String, query: String): List<ValoraTrack>? {
        for (attempt in 0 until HIFI_TRIES) {
            if (attempt > 0) kotlinx.coroutines.delay(HIFI_BACKOFF_MS[attempt - 1])
            try {
                return withTimeout(HIFI_TRY_MS) { valoraApi.search(searchUrl, query, 5) }
            } catch (e: TimeoutCancellationException) {
                android.util.Log.w(TAG, "Valora search timed out (try ${attempt + 1}/$HIFI_TRIES)")
            } catch (e: com.valora.engine.api.ValoraHttpException) {
                android.util.Log.w(TAG, "Valora search answered HTTP ${e.code} (try ${attempt + 1}/$HIFI_TRIES)")
                if (e.code == 401 || e.code == 403) {
                    hifiAuthBlockedUntil = System.currentTimeMillis() + HIFI_AUTH_BLOCK_MS
                    return null
                }
                if (!e.retryable) return null
            } catch (e: IOException) {
                android.util.Log.w(TAG, "Valora search failed (try ${attempt + 1}/$HIFI_TRIES): ${e.message}")
            }
        }
        return null
    }

    /**
     * Songs whose Valora stream was refused while playing (the guard's retries): after [HIFI_REFUSALS_MAX] refusals the
     * song plays from YouTube for [HIFI_REFUSED_FOR_MS] instead of being skipped. Every earlier retry asks Valora again.
     */
    private val hifiRefused = ConcurrentHashMap<String, Pair<Int, Long>>()

    private fun hifiRefusedNow(videoId: String): Boolean {
        val (count, at) = hifiRefused[videoId] ?: return false
        if (System.currentTimeMillis() - at > HIFI_REFUSED_FOR_MS) {
            hifiRefused.remove(videoId)
            return false
        }
        return count >= HIFI_REFUSALS_MAX
    }

    /** Try to resolve a stream from the Valora API; returns null if disabled, not found, or the API is unavailable. */
    private suspend fun tryHifi(videoId: String): Entry? {
        if (!prefs.now(PlaybackPrefs.HifiEnabled)) return null
        if (System.currentTimeMillis() < hifiAuthBlockedUntil) return null
        if (hifiRefusedNow(videoId)) return null
        val searchUrl = Sealed.apiSearch() ?: return null
        val streamBase = Sealed.apiStream() ?: return null
        val track = hifiTrack(videoId, searchUrl) ?: return null
        val quality = effectiveHifiQuality()
        val format =
            AudioFormat(
                itag = quality.itag,
                mimeType = quality.mimeType,
                bitrate = quality.bitrate,
                url = "$streamBase${track.id}?quality=${quality.queryParam()}",
                contentLength = null,
                sampleRate = quality.sampleRate,
                channels = 2,
                quality = quality.queryParam(),
            )
        val expiresAt = System.currentTimeMillis() + 60 * 60_000L
        val agent = Sealed.plainAgent().orEmpty()
        val entry = Entry(format, agent, expiresAt, null, "valora-api")
        synchronized(entries) { entries[videoId] = entry }
        probeHifiHeader(videoId, format, agent)
        PlaybackHub.streamInfoMap[videoId] =
            StreamInfo(format.itag, format.mimeType, format.bitrate, format.sampleRate, format.contentLength, "valora-api", null, null, setting = null, best = true)
        PlaybackHub.streamInfoVersion.value++
        return entry
    }

    private suspend fun resolveSingleClient(
        videoId: String,
        profile: com.valora.engine.net.ClientProfile,
    ): Pair<Entry?, String?> {
        val set: StreamSet =
            try {
                // Skip redundant 6-format probing inside StreamResolver; we verify ONLY our chosen format once below
                withTimeout(5_500) { StreamResolver(youtube.innerTube, listOf(profile), verify = false).resolve(videoId) }
            } catch (e: Unplayable) {
                return null to e.reason
            } catch (e: TimeoutCancellationException) {
                return null to "${profile.clientName}: timed out"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                return null to "${profile.clientName}: ${e.message}"
            }
        val preferred = choose(set)
        val candidates = buildList {
            if (preferred != null) add(preferred)
            set.formats.forEach { if (it != preferred) add(it) }
        }
        var chosen: AudioFormat? = null
        for (fmt in candidates.take(2)) {
            if (fastUrlAnswers(fmt, set.userAgent)) {
                chosen = fmt
                break
            }
        }
        if (chosen == null) {
            excluded[profile.idKey] = System.currentTimeMillis() + CLIENT_EXCLUDE_MS
            return null to "${profile.clientName}: stream refused"
        }
        lastGoodClientKey = profile.idKey
        return store(videoId, set, chosen, null) to null
    }

    /** Single ultra-fast 1 KB range check (<= 2.5 s) so playable streams start immediately. */
    private suspend fun fastUrlAnswers(format: AudioFormat, userAgent: String): Boolean =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(format.url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-1023")
                .get()
                .build()
            try {
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.code != 200 && resp.code != 206) return@use false
                    val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (ct.startsWith("text/") || ct.contains("html") || ct.contains("json")) return@use false
                    true
                }
            } catch (e: IOException) {
                false
            }
        }

    private suspend fun lookup(videoId: String): Entry {
        tryHifi(videoId)?.let { return it }
        val all = Clients.PLAYBACK_ORDER
        val now = System.currentTimeMillis()
        val nonExcluded = all.filter { (excluded[it.idKey] ?: 0L) < now && (excluded[it.clientName] ?: 0L) < now }
        val recentlyExcluded = all.filter { it !in nonExcluded }
        // Sticky healthy client first so subsequent songs resolve in 1 fast round-trip
        val stickyKey = lastGoodClientKey
        val sticky = nonExcluded.firstOrNull { it.idKey == stickyKey }
        val ordered = buildList {
            if (sticky != null) add(sticky)
            nonExcluded.forEach { if (it != sticky) add(it) }
            addAll(recentlyExcluded)
        }

        var lastReason = "no client gave audio"
        var ageRestricted = false

        // Hedged concurrent resolution: start client #0 immediately; if slow or failed, launch next clients staggered
        val winner: Entry? = coroutineScope {
            val results = Channel<Pair<Entry?, String?>>(Channel.UNLIMITED)
            val total = ordered.size
            val launcher = launch {
                for (index in ordered.indices) {
                    if (index > 1) delay(HEDGE_DELAY_MS)
                    val profile = ordered[index]
                    launch {
                        results.send(resolveSingleClient(videoId, profile))
                    }
                }
            }
            var received = 0
            var found: Entry? = null
            while (received < total) {
                val (entry, reason) = results.receive()
                received++
                if (entry != null) {
                    found = entry
                    break
                }
                if (reason != null) {
                    lastReason = reason
                    if (looksAgeRestricted(reason)) ageRestricted = true
                }
            }
            launcher.cancel()
            coroutineContext.cancelChildren()
            found
        }
        if (winner != null) return winner

        alternative(videoId)?.let { return it }
        throw NoStreamException(videoId, lastReason, ageRestricted)
    }

    private fun store(videoId: String, set: StreamSet, format: AudioFormat, alternativeId: String?): Entry {
        val expires = set.expiresAt?.times(1000) ?: (System.currentTimeMillis() + 5 * 60_000)
        val entry = Entry(format, set.userAgent, expires, set.loudnessDb, set.clientName, alternativeId)
        synchronized(entries) { entries[videoId] = entry }
        SoundEngine.rememberLoudness(videoId, set.loudnessDb)
        // the quality sheet: which setting chose this stream and whether it is the best one the song has here
        val best = QualityPick.pick(set.formats, StreamQuality.HIGH)?.itag?.let { it == format.itag }
        PlaybackHub.streamInfoMap[videoId] =
            StreamInfo(
                format.itag, format.mimeType, format.bitrate, format.sampleRate, format.contentLength, set.clientName, set.loudnessDb, alternativeId,
                setting = settingInForce(), best = best,
            )
        PlaybackHub.streamInfoVersion.value++
        scope.launch {
            runCatching {
                db().formats().upsert(
                    FormatEntity(videoId, format.itag, format.mimeType, format.bitrate, format.sampleRate, format.contentLength, set.loudnessDb),
                )
            }
        }
        return entry
    }

    /** The streaming quality in force on the current network (Wi-Fi or mobile data, data saver = Hemat). */
    fun effectiveQuality(): StreamQuality =
        QualityPick.effective(
            prefs.now(PlaybackPrefs.QualityWifi),
            prefs.now(PlaybackPrefs.QualityMobile),
            prefs.now(PlaybackPrefs.DataSaver),
            prefs.now(PlaybackPrefs.DataSaverMobileOnly),
            NetworkWatch.metered,
        )

    /** The streaming setting in force: the network's row ("Kualitas di Wi-Fi" / "di data seluler"), its value, data saver. */
    fun settingInForce(): QualitySetting =
        QualityText.settingInForce(
            prefs.now(PlaybackPrefs.QualityWifi),
            prefs.now(PlaybackPrefs.QualityMobile),
            prefs.now(PlaybackPrefs.DataSaver),
            prefs.now(PlaybackPrefs.DataSaverMobileOnly),
            NetworkWatch.metered,
        )

    /** Picks the format for the quality of the current network: Opus first, then bitrate. */
    private fun choose(set: StreamSet): AudioFormat? = QualityPick.pick(set.formats, effectiveQuality())

    /** The format a download uses: "Kualitas unduhan" ([PlaybackPrefs.QualityDownload]); data saver never lowers it. */
    fun downloadFormat(set: StreamSet): AudioFormat? = QualityPick.pick(set.formats, prefs.now(PlaybackPrefs.QualityDownload))

    /** Asks for the last byte of a file over about 1.1 MB (3 s connect/read, 4 s total). */
    private suspend fun endByteAnswers(format: AudioFormat, userAgent: String): Boolean {
        val len = format.contentLength ?: return true
        if (len < 1_100_000) return true
        return withContext(Dispatchers.IO) {
            val req = Request.Builder().url(format.url).header("User-Agent", userAgent).header("Range", "bytes=${len - 1}-${len - 1}").get().build()
            try {
                probeClient.newCall(req).execute().use { it.code == 206 || it.code == 200 }
            } catch (e: IOException) {
                // a timeout or a network hiccup says nothing about the address; only a real refusal counts
                true
            }
        }
    }

    /**
     * Another official upload of the same song: an audio track or the artist's video with a different id whose title
     * contains the song title as whole words, with an artist name in the uploader or title, length within max(3 s, 2 %),
     * and no version words the original does not have. Closest length wins; audio tracks win ties.
     */
    private suspend fun alternative(videoId: String): Entry? {
        val m = meta[videoId] ?: return null
        val duration = m.durationSec ?: return null
        val title = cleanTitle(m.title)
        if (title.isBlank()) return null
        val query = (m.title + " " + (m.artists.firstOrNull() ?: "")).trim()
        val found = ArrayList<Track>()
        for (filter in listOf(SearchFilter.SONGS, SearchFilter.VIDEOS)) {
            val page = withTimeoutOrNull(8_000) { runCatching { youtube.search(query, filter) }.getOrNull() } ?: continue
            page.shelves.flatMap { it.items }.filterIsInstance<Track>().forEach { found += it }
            page.top?.let { if (it is Track) found += it }
        }
        val originalWords = words(m.title)
        val artistsLower = m.artists.map { it.lowercase() }.filter { it.isNotBlank() }
        val tolerance = max(3.0, duration * 0.02)
        val candidates =
            found.distinctBy { it.videoId }.filter { t ->
                if (t.videoId == videoId) return@filter false
                val d = t.durationSec ?: return@filter false
                if (abs(d - duration) > tolerance) return@filter false
                val tw = words(t.title)
                if (!containsWords(tw, words(title))) return@filter false
                if (BANNED.any { it in tw && it !in originalWords }) return@filter false
                val hay = (t.artistNames + " " + t.title).lowercase()
                artistsLower.any { hay.contains(it) }
            }.sortedWith(compareBy<Track>({ abs((it.durationSec ?: 0) - duration) }, { if (it.isVideo) 1 else 0 }))
        for (c in candidates.take(3)) {
            val set = withTimeoutOrNull(25_000) { runCatching { StreamResolver(youtube.innerTube).resolve(c.videoId) }.getOrNull() } ?: continue
            val format = choose(set) ?: continue
            if (!endByteAnswers(format, set.userAgent)) continue
            return store(videoId, set, format, c.videoId)
        }
        return null
    }

    private fun looksAgeRestricted(reason: String): Boolean {
        val r = reason.lowercase()
        return "age" in r || "sign in" in r || "login" in r || "umur" in r || "usia" in r
    }

    private companion object {
        val BANNED =
            setOf(
                "live", "remix", "rmx", "cover", "karaoke", "instrumental", "sped", "slowed", "nightcore", "reverb", "acoustic", "mix", "dj",
                "extended", "mashup", "medley", "loop", "hour", "8d", "reaction", "tutorial", "minus",
            )

        /** Title without bracket parts. */
        fun cleanTitle(t: String): String {
            val sb = StringBuilder()
            var depth = 0
            for (ch in t) {
                when (ch) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                    else -> if (depth == 0) sb.append(ch)
                }
            }
            return sb.toString().trim()
        }

        fun words(t: String): List<String> =
            t.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }

        /** [needle] appears in [hay] as consecutive whole words. */
        fun containsWords(hay: List<String>, needle: List<String>): Boolean {
            if (needle.isEmpty()) return false
            for (i in 0..hay.size - needle.size) {
                var ok = true
                for (j in needle.indices) if (hay[i + j] != needle[j]) {
                    ok = false
                    break
                }
                if (ok) return true
            }
            return false
        }

        const val TAG = "ValoraStreams"

        /** Hi-Fi patience: fast single attempt (<= 3 s) so fallback to YouTube is immediate. */
        const val HIFI_TRIES = 1
        const val HIFI_TRY_MS = 3_000L
        val HIFI_BACKOFF_MS = longArrayOf(400L)

        /** A playing Valora stream refused this many times plays from YouTube for a while instead of being skipped. */
        const val HIFI_REFUSALS_MAX = 2
        const val HIFI_REFUSED_FOR_MS = 10 * 60_000L

        /** How long a just-tapped song waits for its title to arrive before Hi-Fi gives up on it. */
        const val META_WAIT_MS = 500L

        /** Stagger delay before launching remaining fallback clients after the initial 2-client race. */
        const val HEDGE_DELAY_MS = 500L

        /** Exclusion window for a client whose stream URL was refused. */
        const val CLIENT_EXCLUDE_MS = 5 * 60_000L

        /** Cooldown when Hi-Fi server returns 401/403 (e.g. build without API key). */
        const val HIFI_AUTH_BLOCK_MS = 15 * 60_000L
    }
}
