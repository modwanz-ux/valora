package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin looping Animated WebP (RIFF/ANMF) & Animated GIF decoder with deterministic
 * timestamp-based frame selection (`tMs`) for both Live Preview and Full HD MP4 Export.
 *
 * Preserves full ARGB_8888 alpha transparency for transparent anime character cutouts,
 * static PNGs, transparent GIFs, and transparent Animated WebP assets.
 */
internal object AnimatedMediaDecoder {

    class AnimatedSequence(
        val key: String,
        val width: Int,
        val height: Int,
        val frames: List<Bitmap>,
        val durationsMs: IntArray,
        val totalDurationMs: Int,
        val hasAlpha: Boolean = true,
    ) {
        fun frameAt(tMs: Float): Bitmap? {
            if (frames.isEmpty()) return null
            if (frames.size == 1 || totalDurationMs <= 0) return frames[0]
            val mod = ((tMs.toLong() % totalDurationMs.toLong()) + totalDurationMs.toLong()).toInt() % totalDurationMs
            var acc = 0
            for (i in durationsMs.indices) {
                acc += durationsMs[i]
                if (mod < acc) return frames[i]
            }
            return frames.last()
        }
    }

    @Volatile
    private var cachedSequence: AnimatedSequence? = null
    private val decodeLock = Any()

    /** Loads & caches an Animated WebP from app assets (e.g. `anime/anime_dusk_street.webp`). */
    fun loadAssetWebp(context: Context, assetPath: String): AnimatedSequence? {
        cachedSequence?.let { if (it.key == assetPath) return it }
        synchronized(decodeLock) {
            cachedSequence?.let { if (it.key == assetPath) return it }
            val bytes = runCatching {
                context.assets.open(assetPath).use { it.readBytes() }
            }.getOrNull() ?: return null
            val seq = decodeAnimatedWebp(assetPath, bytes)
            if (seq != null) cachedSequence = seq
            return seq
        }
    }

    /** Loads & caches a user-selected transparent PNG, Animated GIF, or Animated WebP from a [Uri]. */
    fun loadCustomUri(context: Context, uriString: String): AnimatedSequence? {
        cachedSequence?.let { if (it.key == uriString) return it }
        synchronized(decodeLock) {
            cachedSequence?.let { if (it.key == uriString) return it }
            val bytes = runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull() ?: return null

            val seq = when {
                isWebp(bytes) -> decodeAnimatedWebp(uriString, bytes)
                isGif(bytes) -> decodeAnimatedGif(uriString, bytes)
                else -> {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val single = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (single != null) {
                        AnimatedSequence(
                            key = uriString,
                            width = single.width,
                            height = single.height,
                            frames = listOf(single),
                            durationsMs = intArrayOf(1000),
                            totalDurationMs = 1000,
                            hasAlpha = single.hasAlpha(),
                        )
                    } else {
                        null
                    }
                }
            }
            if (seq != null) cachedSequence = seq
            return seq
        }
    }

    private fun isWebp(b: ByteArray): Boolean =
        b.size >= 12 &&
            b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte() &&
            b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() && b[10] == 'B'.code.toByte() && b[11] == 'P'.code.toByte()

    private fun isGif(b: ByteArray): Boolean =
        b.size >= 6 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte()

    /**
     * Parses RIFF/WEBP VP8X + ANMF chunks and reconstructs full composited loop frames.
     * Preserves 100% transparent alpha background when `hasAlpha` is set.
     */
    private fun decodeAnimatedWebp(key: String, data: ByteArray): AnimatedSequence? {
        if (!isWebp(data)) return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var canvasW = 0
        var canvasH = 0
        var hasAlpha = false
        var animBgColor = Color.TRANSPARENT

        data class RawFrame(
            val x: Int,
            val y: Int,
            val w: Int,
            val h: Int,
            val durMs: Int,
            val disposeBg: Boolean,
            val noBlend: Boolean,
            val payloadStart: Int,
            val payloadLen: Int,
        )
        val rawFrames = ArrayList<RawFrame>(32)

        while (pos + 8 <= data.size) {
            val tag = String(data, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            val dataStart = pos + 8
            if (chunkSize < 0 || dataStart + chunkSize > data.size) break

            when (tag) {
                "VP8X" -> if (chunkSize >= 10) {
                    val flags = data[dataStart].toInt() and 0xFF
                    hasAlpha = (flags and 0x10) != 0
                    canvasW = readUint24(data, dataStart + 4) + 1
                    canvasH = readUint24(data, dataStart + 7) + 1
                }
                "ANIM" -> if (chunkSize >= 6) {
                    animBgColor = buf.getInt(dataStart)
                }
                "ANMF" -> if (chunkSize > 16) {
                    val fx = readUint24(data, dataStart) * 2
                    val fy = readUint24(data, dataStart + 3) * 2
                    val fw = readUint24(data, dataStart + 6) + 1
                    val fh = readUint24(data, dataStart + 9) + 1
                    val dur = readUint24(data, dataStart + 12).coerceAtLeast(33)
                    val flags = data[dataStart + 15].toInt() and 0xFF
                    val disposeBg = (flags and 0x01) != 0
                    val noBlend = (flags and 0x02) != 0
                    rawFrames.add(
                        RawFrame(
                            x = fx,
                            y = fy,
                            w = fw,
                            h = fh,
                            durMs = dur,
                            disposeBg = disposeBg,
                            noBlend = noBlend,
                            payloadStart = dataStart + 16,
                            payloadLen = chunkSize - 16,
                        ),
                    )
                }
            }
            pos = dataStart + chunkSize + (chunkSize and 1)
        }

        if (rawFrames.isEmpty()) {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val single = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return null
            return AnimatedSequence(key, single.width, single.height, listOf(single), intArrayOf(1000), 1000, single.hasAlpha())
        }

        if (canvasW <= 0 || canvasH <= 0) {
            canvasW = rawFrames.maxOf { it.x + it.w }
            canvasH = rawFrames.maxOf { it.y + it.h }
        }

        val maxSide = 768
        val scale = if (maxOf(canvasW, canvasH) > maxSide) maxSide.toFloat() / maxOf(canvasW, canvasH).toFloat() else 1f
        val outW = (canvasW * scale).toInt().coerceAtLeast(64)
        val outH = (canvasH * scale).toInt().coerceAtLeast(64)
        val outCfg = if (hasAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        val clearColor = if (hasAlpha) Color.TRANSPARENT else animBgColor

        val workBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val workCanvas = Canvas(workBmp)
        if (hasAlpha) {
            workCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        } else {
            workCanvas.drawColor(clearColor)
        }

        val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val copyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        val clearPaint = Paint().apply {
            color = clearColor
            xfermode = PorterDuffXfermode(if (hasAlpha) PorterDuff.Mode.CLEAR else PorterDuff.Mode.SRC)
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val dstRect = RectF()
        val frames = ArrayList<Bitmap>(rawFrames.size)
        val durations = IntArray(rawFrames.size)
        var totalDur = 0

        for (i in rawFrames.indices) {
            val rf = rawFrames[i]
            val singleWebp = wrapSingleWebpFrame(data, rf.payloadStart, rf.payloadLen, rf.w, rf.h)
            val subBmp = BitmapFactory.decodeByteArray(singleWebp, 0, singleWebp.size, decodeOpts)
            if (subBmp != null) {
                dstRect.set(
                    rf.x * scale,
                    rf.y * scale,
                    (rf.x + rf.w) * scale,
                    (rf.y + rf.h) * scale,
                )
                workCanvas.drawBitmap(subBmp, null, dstRect, if (rf.noBlend) copyPaint else blendPaint)
            }
            val snap = workBmp.copy(outCfg, false)
            if (snap != null) {
                frames.add(snap)
                durations[i] = rf.durMs
                totalDur += rf.durMs
            }
            if (rf.disposeBg) {
                workCanvas.drawRect(
                    rf.x * scale,
                    rf.y * scale,
                    (rf.x + rf.w) * scale,
                    (rf.y + rf.h) * scale,
                    clearPaint,
                )
            }
        }

        if (frames.isEmpty()) return null
        return AnimatedSequence(key, outW, outH, frames, durations, totalDur.coerceAtLeast(100), hasAlpha)
    }

    /** Wraps an ANMF frame payload (`VP8 `, `VP8L`, or `ALPH`+`VP8 `) into a standalone RIFF/WEBP image. */
    private fun wrapSingleWebpFrame(src: ByteArray, offset: Int, len: Int, fw: Int, fh: Int): ByteArray {
        val hasAlph = len >= 4 &&
            src[offset] == 'A'.code.toByte() &&
            src[offset + 1] == 'L'.code.toByte() &&
            src[offset + 2] == 'P'.code.toByte() &&
            src[offset + 3] == 'H'.code.toByte()

        val out = ByteArrayOutputStream(len + 32)
        val extra = if (hasAlph) 18 else 0
        val riffSize = 4 + extra + len
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeUint32LE(out, riffSize)
        out.write("WEBP".toByteArray(Charsets.US_ASCII))
        if (hasAlph) {
            out.write("VP8X".toByteArray(Charsets.US_ASCII))
            writeUint32LE(out, 10)
            out.write(0x10) // alpha flag
            out.write(0)
            out.write(0)
            out.write(0)
            writeUint24LE(out, (fw - 1).coerceAtLeast(0))
            writeUint24LE(out, (fh - 1).coerceAtLeast(0))
        }
        out.write(src, offset, len)
        return out.toByteArray()
    }

    /** Decodes a user-uploaded Animated GIF preserving transparent background alpha (max 48 frames). */
    @Suppress("DEPRECATION")
    private fun decodeAnimatedGif(key: String, bytes: ByteArray): AnimatedSequence? {
        val movie = runCatching { Movie.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: return null
        val mw = movie.width()
        val mh = movie.height()
        if (mw <= 0 || mh <= 0) return null
        val dur = movie.duration().takeIf { it > 0 } ?: 2000
        val stepMs = (dur / 36).coerceIn(45, 90)
        val count = (dur / stepMs).coerceIn(1, 48)
        val maxSide = 768
        val scale = if (maxOf(mw, mh) > maxSide) maxSide.toFloat() / maxOf(mw, mh).toFloat() else 1f
        val outW = (mw * scale).toInt().coerceAtLeast(64)
        val outH = (mh * scale).toInt().coerceAtLeast(64)

        val frames = ArrayList<Bitmap>(count)
        val durs = IntArray(count) { stepMs }
        for (i in 0 until count) {
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            c.scale(scale, scale)
            movie.setTime((i * stepMs) % dur)
            movie.draw(c, 0f, 0f)
            frames.add(bmp)
        }
        return AnimatedSequence(key, outW, outH, frames, durs, count * stepMs, hasAlpha = true)
    }

    private fun readUint24(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16)

    private fun writeUint32LE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeUint24LE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
    }
}
