package com.valora.music.feature.you

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Converts a short forward-only uploaded banner video (<= 12s) into a true hardware-encoded
 * Ping-Pong (Forward + Reverse) H.264 MP4 using `COLOR_FormatYUV420Flexible` + explicit
 * presentation timestamps (`ptsUs`) so hardware encoders never drop frames.
 *
 * Also provides multi-tier compact Ping-Pong Animated GIF extraction using actual moving frames
 * (`getFramesAtIndex` / `OPTION_CLOSEST`, never `OPTION_CLOSEST_SYNC`) for cloud sync fallback.
 */
internal object BannerPingPongProcessor {
    private val executor = Executors.newSingleThreadExecutor()
    private val inProgress = ConcurrentHashMap.newKeySet<String>()

    fun isAlreadyPingPong(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return path.lowercase().endsWith("_pp2.mp4")
    }

    /**
     * Synchronous Ping-Pong MP4 conversion for serialized upload pipelines.
     * Returns the new validated `_pp2.mp4` file path if conversion & validation succeed, else null.
     */
    fun buildPingPongMp4Sync(context: Context, sourcePath: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        if (isAlreadyPingPong(sourcePath)) return sourcePath
        val srcFile = File(sourcePath)
        if (!srcFile.exists() || srcFile.length() <= 0L) return null
        if (!inProgress.add(sourcePath)) return null
        return try {
            val outFile = buildPingPongMp4(context.applicationContext, srcFile)
            if (outFile != null && outFile.exists() && outFile.length() > 4096L) {
                outFile.absolutePath
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            inProgress.remove(sourcePath)
        }
    }

    /**
     * Schedules background conversion of [sourcePath] into a validated ping-pong `_pp2.mp4` file.
     * Calls [onComplete] on the worker thread with the new absolute file path if conversion & validation succeed.
     */
    fun processAsync(
        context: Context,
        sourcePath: String,
        onComplete: (newPingPongPath: String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (isAlreadyPingPong(sourcePath)) return
        val srcFile = File(sourcePath)
        if (!srcFile.exists() || srcFile.length() <= 0L) return
        val appCtx = context.applicationContext
        executor.execute {
            val outPath = buildPingPongMp4Sync(appCtx, sourcePath)
            if (outPath != null) {
                onComplete(outPath)
            }
        }
    }

    private fun buildPingPongMp4(appCtx: Context, srcFile: File): File? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null

        val retriever = MediaMetadataRetriever()
        val tempDir = File(appCtx.cacheDir, "valora_pp2_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            retriever.setDataSource(srcFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return null
            if (durationMs < 800L || durationMs > 12_000L) return null

            val totalFramesRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                ?.toIntOrNull()
                ?: return null
            if (totalFramesRaw < 8) return null

            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val orientedW = if (rotation == 90 || rotation == 270) rawH else rawW
            val orientedH = if (rotation == 90 || rotation == 270) rawW else rawH
            if (orientedW <= 0 || orientedH <= 0) return null

            // Cap resolution to 544p max side (compact ~1.2-2.2MB for cloud sync + crisp on profile card)
            // Aligned to 16px for 100% hardware H.264 encoder compatibility
            val maxSide = 544f
            val scale = minOf(1f, maxSide / maxOf(orientedW, orientedH).toFloat())
            val outW = ((orientedW * scale).roundToInt() / 16 * 16).coerceAtLeast(256)
            val outH = ((orientedH * scale).roundToInt() / 16 * 16).coerceAtLeast(256)

            val maxExtractFrames = 210
            val stride = if (totalFramesRaw > maxExtractFrames) {
                (totalFramesRaw + maxExtractFrames - 1) / maxExtractFrames
            } else {
                1
            }

            // Stage 1: Single-pass hardware batch frame extraction to disk cache
            val frameFiles = ArrayList<File>()
            val batchSize = 8
            var cursor = 0
            while (cursor < totalFramesRaw) {
                val count = minOf(batchSize, totalFramesRaw - cursor)
                val batch = runCatching { retriever.getFramesAtIndex(cursor, count) }.getOrNull() ?: break
                if (batch.isEmpty()) break
                for (i in batch.indices) {
                    val globalIdx = cursor + i
                    val bmp = batch[i]
                    if (globalIdx % stride == 0) {
                        val scaled = if (bmp.width != outW || bmp.height != outH) {
                            Bitmap.createScaledBitmap(bmp, outW, outH, true)
                        } else {
                            bmp
                        }
                        val f = File(tempDir, "f_${frameFiles.size}.jpg")
                        f.outputStream().use { out ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        }
                        if (scaled !== bmp) scaled.recycle()
                        frameFiles.add(f)
                    }
                    bmp.recycle()
                }
                cursor += batch.size
            }

            if (frameFiles.size < 6) return null

            val effectiveFps = ((frameFiles.size.toDouble() * 1000.0) / durationMs.toDouble())
                .roundToInt()
                .coerceIn(15, 30)

            // Build ping-pong sequence: 0..N-1 then N-2..1 (zero pause at turnaround points)
            val sequence = ArrayList<File>(frameFiles.size * 2)
            for (i in frameFiles.indices) {
                sequence.add(frameFiles[i])
            }
            for (i in (frameFiles.size - 2) downTo 1) {
                sequence.add(frameFiles[i])
            }

            // Stage 2: Hardware H.264 YUV420Flexible encoding with explicit per-frame PTS
            val parentDir = srcFile.parentFile ?: return null
            val cleanBase = srcFile.nameWithoutExtension
                .removeSuffix("_pp2")
                .removeSuffix("_pp")
            val finalOut = File(parentDir, "${cleanBase}_pp2.mp4")
            val tmpOut = File(tempDir, "encoded_pp2.mp4")

            val encodedOk = encodeSequenceYuvFlexible(
                frames = sequence,
                outW = outW,
                outH = outH,
                fps = effectiveFps,
                outputFile = tmpOut,
            )
            if (!encodedOk) return null

            // Stage 3: Strict validation before replacing original video
            if (!verifyEncodedVideo(tmpOut, minExpectedDurationMs = (durationMs * 1.35).toLong(), minFrames = frameFiles.size)) {
                return null
            }

            tmpOut.copyTo(finalOut, overwrite = true)
            return finalOut
        } finally {
            runCatching { retriever.release() }
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun verifyEncodedVideo(file: File, minExpectedDurationMs: Long, minFrames: Int): Boolean {
        if (!file.exists() || file.length() < 4096L) return false
        val check = MediaMetadataRetriever()
        return try {
            check.setDataSource(file.absolutePath)
            val dur = check.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (dur < minExpectedDurationMs) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val fc = check.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
                if (fc < minFrames) return false
            }
            val midFrame = check.getFrameAtTime(dur * 500L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val ok = midFrame != null
            midFrame?.recycle()
            ok
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { check.release() }
        }
    }

    private fun encodeSequenceYuvFlexible(
        frames: List<File>,
        outW: Int,
        outH: Int,
        fps: Int,
        outputFile: File,
    ): Boolean {
        val bitrate = (outW * outH * 4).coerceIn(1_100_000, 2_200_000)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var muxedFrames = 0L
        val frameDurationUs = 1_000_000L / fps.toLong()
        val bufferInfo = MediaCodec.BufferInfo()
        val argbBuf = IntArray(outW * outH)

        fun drainOutput(waitForEos: Boolean) {
            val timeoutUs = if (waitForEos) 10_000L else 0L
            while (true) {
                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!waitForEos) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            val m = muxer ?: MediaMuxer(
                                outputFile.absolutePath,
                                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                            ).also { muxer = it }
                            trackIndex = m.addTrack(encoder.outputFormat)
                            m.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encodedBuf = encoder.getOutputBuffer(outIdx)
                        if (encodedBuf != null) {
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && bufferInfo.size > 0 && muxerStarted && trackIndex >= 0) {
                                encodedBuf.position(bufferInfo.offset)
                                encodedBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer?.writeSampleData(trackIndex, encodedBuf, bufferInfo)
                                muxedFrames++
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        return try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            var frameIdx = 0
            while (frameIdx < frames.size) {
                val inIdx = encoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val image = encoder.getInputImage(inIdx)
                    val bmp = BitmapFactory.decodeFile(frames[frameIdx].absolutePath, opts)
                    if (image != null && bmp != null) {
                        bmp.getPixels(argbBuf, 0, outW, 0, 0, outW, outH)
                        fillYuvImageFromArgb(image, argbBuf, outW, outH)
                        val ptsUs = frameIdx.toLong() * frameDurationUs
                        val byteSize = outW * outH * 3 / 2
                        encoder.queueInputBuffer(inIdx, 0, byteSize, ptsUs, 0)
                        bmp.recycle()
                        frameIdx++
                    } else {
                        bmp?.recycle()
                        encoder.queueInputBuffer(inIdx, 0, 0, frameIdx.toLong() * frameDurationUs, 0)
                        frameIdx++
                    }
                }
                drainOutput(waitForEos = false)
            }

            // Signal EOS cleanly via input buffer flag
            var eosQueued = false
            for (attempt in 0 until 200) {
                val inIdx = encoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    encoder.queueInputBuffer(
                        inIdx,
                        0,
                        0,
                        frameIdx.toLong() * frameDurationUs,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                    )
                    eosQueued = true
                    break
                }
                drainOutput(waitForEos = false)
            }
            if (eosQueued) {
                drainOutput(waitForEos = true)
            }
            muxerStarted && muxedFrames >= (frames.size * 0.85).toLong()
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    /**
     * Writes BT.601 YUV420 directly into `MediaCodec.getInputImage()` planes respecting exact
     * vendor `rowStride` and `pixelStride` (works cleanly on NV12, I420, Qualcomm, MediaTek, Exynos).
     */
    private fun fillYuvImageFromArgb(image: Image, argb: IntArray, width: Int, height: Int) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (j in 0 until height) {
            val rowOffset = j * width
            val yRowPos = j * yRowStride
            val uvRow = j shr 1
            val uRowPos = uvRow * uRowStride
            val vRowPos = uvRow * vRowStride

            for (i in 0 until width) {
                val px = argb[rowOffset + i]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF

                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yBuf.put(yRowPos + i * yPixelStride, y.toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uvCol = i shr 1
                    uBuf.put(uRowPos + uvCol * uPixelStride, u.toByte())
                    vBuf.put(vRowPos + uvCol * vPixelStride, v.toByte())
                }
            }
        }
    }

    /**
     * Generates a compact, genuinely animated Ping-Pong GIF89a from a video file using exact decoded
     * frames (`getFramesAtIndex` / `OPTION_CLOSEST`, never `OPTION_CLOSEST_SYNC` which snaps to keyframes).
     */
    fun extractCompactPingPongGif(
        videoPath: String,
        maxSide: Float = 280f,
        targetFrames: Int = 18,
        maxBytes: Int = 1_500_000,
    ): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoPath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val oW = if (rot == 90 || rot == 270) rawH else rawW
            val oH = if (rot == 90 || rot == 270) rawW else rawH
            if (oW <= 0 || oH <= 0 || durationMs < 400L) return null

            val scale = minOf(1f, maxSide / maxOf(oW, oH).toFloat())
            val w = (oW * scale).roundToInt().coerceAtLeast(64)
            val h = (oH * scale).roundToInt().coerceAtLeast(64)

            val alreadyPingPong = isAlreadyPingPong(videoPath)
            val desiredCount = if (alreadyPingPong) (targetFrames * 2).coerceAtMost(36) else targetFrames.coerceIn(8, 22)
            val totalFrames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0

            val bitmaps = ArrayList<Bitmap>(desiredCount)
            if (totalFrames >= desiredCount) {
                // Fast, exact sequential frame decoding via getFramesAtIndex (guarantees real moving frames)
                val stride = (totalFrames.toFloat() / desiredCount.toFloat()).coerceAtLeast(1f)
                var nextPick = 0f
                val batchSize = 8
                var cursor = 0
                while (cursor < totalFrames && bitmaps.size < desiredCount) {
                    val count = minOf(batchSize, totalFrames - cursor)
                    val batch = runCatching { retriever.getFramesAtIndex(cursor, count) }.getOrNull() ?: break
                    if (batch.isEmpty()) break
                    for (i in batch.indices) {
                        val globalIdx = cursor + i
                        val raw = batch[i]
                        if (globalIdx >= nextPick.toInt() && bitmaps.size < desiredCount) {
                            val scaled = if (raw.width != w || raw.height != h) {
                                Bitmap.createScaledBitmap(raw, w, h, true)
                            } else {
                                raw
                            }
                            bitmaps.add(scaled)
                            if (scaled !== raw) raw.recycle()
                            nextPick += stride
                        } else {
                            raw.recycle()
                        }
                    }
                    cursor += batch.size
                }
            }

            if (bitmaps.size < 4) {
                bitmaps.forEach { it.recycle() }
                bitmaps.clear()
                val stepUs = (durationMs * 1000L) / desiredCount
                for (i in 0 until desiredCount) {
                    // Use OPTION_CLOSEST (never OPTION_CLOSEST_SYNC) so non-keyframe motion is preserved
                    val raw = retriever.getFrameAtTime(i * stepUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                    val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
                    if (scaled !== raw) raw.recycle()
                    bitmaps.add(scaled)
                }
            }

            if (bitmaps.size < 4) {
                bitmaps.forEach { it.recycle() }
                return null
            }

            val seq = ArrayList<Bitmap>(bitmaps.size * 2)
            seq.addAll(bitmaps)
            if (!alreadyPingPong) {
                for (i in (bitmaps.size - 2) downTo 1) {
                    seq.add(bitmaps[i])
                }
            }
            val totalLoopMs = if (alreadyPingPong) durationMs else durationMs * 2L
            val delayCs = ((totalLoopMs / seq.size.coerceAtLeast(1)).coerceIn(50L, 140L) / 10L).toInt().coerceAtLeast(5)
            val gifBytes = encodeGif89a(seq, w, h, delayCs)
            bitmaps.forEach { it.recycle() }
            gifBytes.takeIf { it.isNotEmpty() && it.size <= maxBytes }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Minimal, fast GIF89a infinite-loop encoder using a 216-color web-safe + 40-gray 256-entry palette. */
    private fun encodeGif89a(frames: List<Bitmap>, w: Int, h: Int, delayCs: Int): ByteArray {
        val out = ByteArrayOutputStream(256 * 1024)
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShortLE(out, w)
        writeShortLE(out, h)
        out.write(0xF7)
        out.write(0)
        out.write(0)

        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    out.write(r * 51)
                    out.write(g * 51)
                    out.write(b * 51)
                }
            }
        }
        for (i in 0 until 40) {
            val v = (i * 255 / 39).coerceIn(0, 255)
            out.write(v)
            out.write(v)
            out.write(v)
        }

        // NETSCAPE2.0 Infinite Loop Application Extension
        out.write(byteArrayOf(
            0x21, 0xFF.toByte(), 0x0B,
            'N'.code.toByte(), 'E'.code.toByte(), 'T'.code.toByte(), 'S'.code.toByte(),
            'C'.code.toByte(), 'A'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(),
            '2'.code.toByte(), '.'.code.toByte(), '0'.code.toByte(),
            0x03, 0x01, 0x00, 0x00, 0x00,
        ))

        val pixels = IntArray(w * h)
        val indices = ByteArray(w * h)
        for (bmp in frames) {
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            for (k in pixels.indices) {
                val p = pixels[k]
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val ri = (r * 5 + 127) / 255
                val gi = (g * 5 + 127) / 255
                val bi = (b * 5 + 127) / 255
                indices[k] = (ri * 36 + gi * 6 + bi).toByte()
            }
            out.write(0x21)
            out.write(0xF9)
            out.write(0x04)
            out.write(0x00)
            writeShortLE(out, delayCs)
            out.write(0x00)
            out.write(0x00)
            out.write(0x2C)
            writeShortLE(out, 0)
            writeShortLE(out, 0)
            writeShortLE(out, w)
            writeShortLE(out, h)
            out.write(0x00)
            writeLzwData(out, indices)
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun writeShortLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    /** Standard variable-width GIF LZW compressor (minCodeSize = 8, clear=256, eoi=257). */
    private fun writeLzwData(out: ByteArrayOutputStream, data: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1

        val subBlock = ByteArray(255)
        var subLen = 0
        var bitBuf = 0
        var bitCount = 0

        fun flushSubBlock() {
            if (subLen > 0) {
                out.write(subLen)
                out.write(subBlock, 0, subLen)
                subLen = 0
            }
        }

        fun emitCode(code: Int, codeSize: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock[subLen++] = (bitBuf and 0xFF).toByte()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
                if (subLen == 255) flushSubBlock()
            }
        }

        val tableSize = 4096
        val hashSize = 8192
        val hashKeys = IntArray(hashSize) { -1 }
        val hashVals = IntArray(hashSize)

        var nextCode = eoiCode + 1
        var codeSize = minCodeSize + 1
        var maxCode = (1 shl codeSize) - 1

        fun resetTable() {
            hashKeys.fill(-1)
            nextCode = eoiCode + 1
            codeSize = minCodeSize + 1
            maxCode = (1 shl codeSize) - 1
        }

        emitCode(clearCode, codeSize)
        if (data.isEmpty()) {
            emitCode(eoiCode, codeSize)
        } else {
            var prefix = data[0].toInt() and 0xFF
            for (i in 1 until data.size) {
                val c = data[i].toInt() and 0xFF
                val key = (prefix shl 8) or c
                var slot = ((key * 2654435761L).toInt() ushr 19) and (hashSize - 1)
                var found = -1
                while (hashKeys[slot] != -1) {
                    if (hashKeys[slot] == key) {
                        found = hashVals[slot]
                        break
                    }
                    slot = (slot + 1) and (hashSize - 1)
                }
                if (found != -1) {
                    prefix = found
                } else {
                    emitCode(prefix, codeSize)
                    if (nextCode < tableSize) {
                        hashKeys[slot] = key
                        hashVals[slot] = nextCode++
                        if (nextCode > maxCode + 1 && codeSize < 12) {
                            codeSize++
                            maxCode = (1 shl codeSize) - 1
                        }
                    } else {
                        emitCode(clearCode, codeSize)
                        resetTable()
                    }
                    prefix = c
                }
            }
            emitCode(prefix, codeSize)
            emitCode(eoiCode, codeSize)
        }

        if (bitCount > 0) {
            subBlock[subLen++] = (bitBuf and 0xFF).toByte()
        }
        flushSubBlock()
        out.write(0x00)
    }
}
