package com.valora.music.feature.sound.stem

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import com.valora.music.AppGraph
import com.valora.music.R
import com.valora.music.playback.isLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Handles universal audio acquisition (streaming, cached, or local phone files),
 * AI 6-stem separation via an HTDemucs 6-stem (`htdemucs_6s`) worker server,
 * and local disk caching so previously separated songs load instantaneously.
 */
object StemRepository {
    private const val TAG = "ValoraStems"
    private const val CACHE_DIR = "valora_stems"
    private const val MAX_CACHED_SONGS = 15

    private fun rootDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR).apply { if (!exists()) mkdirs() }

    private fun safeId(songId: String): String =
        songId.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(96)

    private fun songDir(context: Context, songId: String): File =
        File(rootDir(context), safeId(songId))

    /** Returns all 6 cached stem files if present and non-empty, else null. */
    fun cachedStems(context: Context, songId: String): Map<StemTrack, File>? {
        val dir = songDir(context, songId)
        if (!dir.isDirectory) return null
        val out = LinkedHashMap<StemTrack, File>(StemTrack.entries.size)
        for (track in StemTrack.entries) {
            val file = findStemFile(dir, track.key) ?: return null
            if (!file.isFile || file.length() <= 1024L) return null
            out[track] = file
        }
        dir.setLastModified(System.currentTimeMillis())
        return out
    }

    private fun findStemFile(dir: File, key: String): File? {
        for (ext in listOf("m4a", "mp3", "ogg", "wav")) {
            val f = File(dir, "$key.$ext")
            if (f.isFile && f.length() > 1024L) return f
        }
        return null
    }

    /** Clears cached stems for a specific song or all songs. */
    fun clearCache(context: Context, songId: String? = null) {
        runCatching {
            if (songId == null) {
                rootDir(context).deleteRecursively()
            } else {
                songDir(context, songId).deleteRecursively()
            }
        }
    }

    /**
     * Separates [item] into 6 real stems using the configured HTDemucs 6-stem worker server.
     * Works universally for local phone songs, downloaded/cached songs, and online streams.
     */
    suspend fun separate(
        context: Context,
        graph: AppGraph,
        item: MediaItem,
        serverUrlRaw: String,
        onProgress: (StemJobState) -> Unit,
    ): StemJobState = withContext(Dispatchers.IO) {
        val songId = item.mediaId
        cachedStems(context, songId)?.let { cached ->
            return@withContext StemJobState.Ready(songId, cached)
        }

        val baseUrl = serverUrlRaw.trim().trimEnd('/')
        if (baseUrl.isEmpty() || (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://"))) {
            return@withContext StemJobState.Error(
                songId = songId,
                message = context.getString(R.string.stem_err_no_server),
                needsServerSetup = true,
            )
        }

        val http = graph.http.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .build()

        var tempSource: File? = null
        try {
            onProgress(StemJobState.Preparing(songId, context.getString(R.string.stem_status_acquiring)))
            tempSource = acquireSourceAudio(context, graph, item, http)

            onProgress(StemJobState.Separating(songId, 0.12f, context.getString(R.string.stem_status_uploading)))
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("song_id", safeId(songId))
                .addFormDataPart(
                    "audio",
                    tempSource.name,
                    tempSource.asRequestBody("application/octet-stream".toMediaType()),
                )
                .build()

            val startReq = Request.Builder()
                .url("$baseUrl/api/stems/separate")
                .post(body)
                .build()

            val jobId: String
            val stemUrls = LinkedHashMap<StemTrack, String>()
            http.newCall(startReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${text.take(180)}")
                }
                val json = JSONObject(text)
                val status = json.optString("status")
                if (status == "done" && json.has("stems")) {
                    parseStemUrls(baseUrl, json.getJSONObject("stems"), stemUrls)
                    jobId = ""
                } else {
                    jobId = json.optString("job_id")
                    if (jobId.isBlank()) throw IOException("Server tidak mengembalikan job_id")
                }
            }

            if (stemUrls.isEmpty() && jobId.isNotEmpty()) {
                var attempts = 0
                while (attempts < 240) {
                    attempts++
                    delay(2000)
                    val pollReq = Request.Builder()
                        .url("$baseUrl/api/stems/status/$jobId")
                        .get()
                        .build()
                    http.newCall(pollReq).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) throw IOException("Poll HTTP ${resp.code}")
                        val json = JSONObject(text)
                        val status = json.optString("status")
                        val progress = json.optDouble("progress", 0.2).toFloat().coerceIn(0.15f, 0.92f)
                        val stage = json.optString("message").ifBlank { context.getString(R.string.stem_status_separating) }
                        when (status) {
                            "done" -> {
                                parseStemUrls(baseUrl, json.getJSONObject("stems"), stemUrls)
                            }
                            "error", "failed" -> {
                                throw IOException(json.optString("error").ifBlank { "Pemisahan gagal di server AI" })
                            }
                            else -> {
                                onProgress(StemJobState.Separating(songId, progress, stage))
                            }
                        }
                    }
                    if (stemUrls.size == StemTrack.entries.size) break
                }
            }

            if (stemUrls.size < StemTrack.entries.size) {
                throw IOException("Timeout atau jumlah stem tidak lengkap (${stemUrls.size}/6)")
            }

            val targetDir = songDir(context, songId).apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val downloaded = LinkedHashMap<StemTrack, File>(StemTrack.entries.size)
            StemTrack.entries.forEachIndexed { idx, track ->
                val frac = 0.92f + (idx.toFloat() / StemTrack.entries.size) * 0.08f
                onProgress(StemJobState.Separating(songId, frac, context.getString(R.string.stem_status_downloading, idx + 1, StemTrack.entries.size)))
                val url = stemUrls.getValue(track)
                val ext = url.substringBefore('?').substringAfterLast('.', "m4a").lowercase().takeIf { it in setOf("m4a", "mp3", "ogg", "wav") } ?: "m4a"
                val dest = File(targetDir, "${track.key}.$ext")
                downloadFile(http, url, dest)
                downloaded[track] = dest
            }

            pruneCache(context)
            StemJobState.Ready(songId, downloaded)
        } catch (t: Throwable) {
            Log.w(TAG, "6-stem separation failed for $songId", t)
            StemJobState.Error(
                songId = songId,
                message = t.message?.take(200) ?: context.getString(R.string.stem_err_generic),
            )
        } finally {
            runCatching { tempSource?.delete() }
        }
    }

    private fun parseStemUrls(baseUrl: String, obj: JSONObject, out: MutableMap<StemTrack, String>) {
        for (track in StemTrack.entries) {
            val raw = obj.optString(track.key)
            if (raw.isNotBlank()) {
                out[track] = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "$baseUrl/${raw.trimStart('/')}"
            }
        }
    }

    private suspend fun acquireSourceAudio(
        context: Context,
        graph: AppGraph,
        item: MediaItem,
        http: okhttp3.OkHttpClient,
    ): File {
        val outFile = File(context.cacheDir, "valora_stem_upload_${System.currentTimeMillis()}.audio")
        val uri: Uri? = item.localConfiguration?.uri
        if (item.isLocal || uri?.scheme == "content" || uri?.scheme == "file") {
            val resolvedUri = uri ?: throw IOException("URI file lokal tidak ditemukan")
            context.contentResolver.openInputStream(resolvedUri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: throw IOException("Gagal membaca file audio lokal")
            if (outFile.length() <= 1024L) throw IOException("File audio lokal kosong")
            return outFile
        }

        val entry = graph.streams.peek(item.mediaId) ?: graph.streams.get(item.mediaId)
        val reqBuilder = Request.Builder().url(entry.format.url).get()
        if (entry.userAgent.isNotEmpty()) reqBuilder.header("User-Agent", entry.userAgent)
        http.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Gagal mengambil stream audio (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("Stream audio kosong")
            body.byteStream().use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
        }
        if (outFile.length() <= 1024L) throw IOException("Stream audio terlalu kecil / gagal diunduh")
        return outFile
    }

    private fun downloadFile(http: okhttp3.OkHttpClient, url: String, dest: File) {
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Gagal mengunduh stem (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("File stem kosong")
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun pruneCache(context: Context) {
        runCatching {
            val dirs = rootDir(context).listFiles()?.filter { it.isDirectory } ?: return
            if (dirs.size <= MAX_CACHED_SONGS) return
            dirs.sortedBy { it.lastModified() }
                .take(dirs.size - MAX_CACHED_SONGS)
                .forEach { it.deleteRecursively() }
        }
    }
}
