package com.valora.engine.api

import com.valora.engine.json.at
import com.valora.engine.json.items
import com.valora.engine.json.num
import com.valora.engine.json.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A track from the Valora streaming API (`srv.valora.id`). */
data class ValoraTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val streamUrl: String,
    val coverUrl: String,
)

/** The Valora API answered with an HTTP error (the caller decides whether trying again can help). */
class ValoraHttpException(val code: Int) : IOException("the Valora API answered HTTP $code") {
    /** A busy or briefly broken server (timeouts, rate limit, 5xx); 401/403/404 and other 4xx will not change. */
    val retryable: Boolean get() = code == 408 || code == 429 || code >= 500
}

/** Client for the Valora streaming API (b59): search and stream. The app's HTTP client adds the API key (b65). */
class ValoraApi(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Search for tracks. [searchUrl] = `https://srv.valora.id/search` (from Sealed). An empty list means the server
     * answered and has nothing that fits; a server that could not answer (network, timeout, an HTTP error, a body
     * that is not the expected JSON) throws [IOException] / [ValoraHttpException], so the caller can try again
     * instead of taking it for "not there" (owner, b68: "jangan buru-buru fallback ke YouTube").
     */
    suspend fun search(searchUrl: String, q: String, limit: Int = 5): List<ValoraTrack> =
        withContext(Dispatchers.IO) {
            val httpUrl =
                searchUrl.toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.addQueryParameter("q", q)
                    ?.addQueryParameter("limit", limit.toString())
                    ?.build() ?: return@withContext emptyList()
            val req = Request.Builder().url(httpUrl).get().build()
            val body =
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw ValoraHttpException(resp.code)
                    resp.body?.string() ?: throw IOException("the Valora API sent no body")
                }
            val root =
                try {
                    json.parseToJsonElement(body)
                } catch (e: Exception) {
                    throw IOException("the Valora API sent something that is not JSON", e)
                }
            root.at("tracks").items().mapNotNull { t ->
                ValoraTrack(
                    id = t.at("id").num()?.toLong() ?: return@mapNotNull null,
                    title = t.at("title").str() ?: return@mapNotNull null,
                    artist = t.at("artist").str() ?: "",
                    durationSec = t.at("duration").num()?.toInt() ?: 0,
                    streamUrl = t.at("stream_url").str() ?: return@mapNotNull null,
                    coverUrl = t.at("cover").str() ?: "",
                )
            }
        }
}
