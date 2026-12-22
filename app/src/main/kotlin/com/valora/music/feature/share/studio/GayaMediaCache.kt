package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe loader & cache for user-uploaded GAYA media:
 * - Images (PNG, JPG, JPEG, WEBP)
 * - Videos (MP4, MOV via MediaMetadataRetriever with quantized frame bucket caching)
 * - Custom Fonts (.ttf, .otf copied to cacheDir)
 * Zero cross-thread .recycle() calls so preview & export never race on recycled Bitmaps.
 */
internal class GayaMediaCache(private val context: Context) {
    private val lock = Any()
    private val images = ConcurrentHashMap<String, Bitmap>()
    private val fonts = ConcurrentHashMap<String, Typeface>()
    private val retrievers = HashMap<String, MediaMetadataRetriever>()
    private val videoDurationsMs = HashMap<String, Long>()
    private val videoFrameCache = HashMap<String, Pair<Long, Bitmap>>()

    fun loadImage(uriStr: String?, maxDim: Int = 1920): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        images[uriStr]?.let { if (!it.isRecycled) return it }
        return synchronized(lock) {
            images[uriStr]?.let { if (!it.isRecycled) return it }
            val loaded = decodeUriBitmap(uriStr, maxDim)
            if (loaded != null) images[uriStr] = loaded
            loaded
        }
    }

    /** Returns the video frame at [tMs] (loops cleanly if clip is longer than video duration). */
    fun loadVideoFrame(uriStr: String?, tMs: Long, exactExport: Boolean = false): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        return synchronized(lock) {
            val retriever = retrievers.getOrPut(uriStr) {
                MediaMetadataRetriever().apply {
                    runCatching { setDataSource(context.applicationContext, Uri.parse(uriStr)) }
                }
            }
            val durMs = videoDurationsMs.getOrPut(uriStr) {
                runCatching {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
                }.getOrDefault(10_000L).coerceAtLeast(500L)
            }
            val loopedMs = ((tMs % durMs) + durMs) % durMs
            // Quantize to ~33ms buckets (30fps) so live preview stays silky smooth
            val bucketMs = if (exactExport) (loopedMs / 16L) * 16L else (loopedMs / 50L) * 50L
            val cached = videoFrameCache[uriStr]
            if (cached != null && cached.first == bucketMs && !cached.second.isRecycled) {
                return cached.second
            }
            val opt = if (exactExport) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            val frame = runCatching {
                retriever.getFrameAtTime(bucketMs * 1000L, opt)
            }.getOrNull() ?: runCatching {
                retriever.getFrameAtTime(bucketMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()
            if (frame != null) {
                videoFrameCache[uriStr] = bucketMs to frame
                return frame
            }
            cached?.second?.takeIf { !it.isRecycled }
        }
    }

    fun loadCustomFont(uriStr: String?, fallback: Typeface): Typeface {
        if (uriStr.isNullOrBlank()) return fallback
        fonts[uriStr]?.let { return it }
        return synchronized(lock) {
            fonts[uriStr]?.let { return it }
            val loaded = runCatching {
                val dir = File(context.cacheDir, "gaya_fonts").apply { mkdirs() }
                val out = File(dir, "font_${uriStr.hashCode().toUInt()}.ttf")
                if (!out.exists() || out.length() == 0L) {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { inp ->
                        out.outputStream().use { inp.copyTo(it) }
                    }
                }
                if (out.exists() && out.length() > 0L) Typeface.createFromFile(out) else null
            }.getOrNull()
            if (loaded != null) {
                fonts[uriStr] = loaded
                loaded
            } else {
                fallback
            }
        }
    }

    private fun decodeUriBitmap(uriStr: String, maxDim: Int): Bitmap? {
        return runCatching {
            val uri = Uri.parse(uriStr)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    fun release() {
        synchronized(lock) {
            retrievers.values.forEach { runCatching { it.release() } }
            retrievers.clear()
            videoDurationsMs.clear()
            videoFrameCache.clear()
            images.clear()
        }
    }
}
