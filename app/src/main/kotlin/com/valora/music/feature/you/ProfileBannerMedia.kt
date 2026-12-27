package com.valora.music.feature.you

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.view.TextureView
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class BannerMediaKind {
    VIDEO,
    GIF,
    STATIC_IMAGE,
}

/**
 * Detects whether raw bytes represent a Video, Animated GIF, or Static Image using magic bytes.
 */
internal fun detectMediaKindFromHeader(header: ByteArray, size: Int): BannerMediaKind? {
    if (size >= 6) {
        // GIF87a or GIF89a
        if (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte() && (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return BannerMediaKind.GIF
        }
    }
    if (size >= 12) {
        // ISO Base Media (MP4 / MOV / 3GP / M4V): bytes 4..7 == "ftyp"
        if (header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        // WebM / Matroska (EBML): 0x1A 0x45 0xDF 0xA3
        if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        // AVI: RIFF....AVI
        if (header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'A'.code.toByte() && header[9] == 'V'.code.toByte() && header[10] == 'I'.code.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        // PNG: 89 50 4E 47
        if (header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        ) {
            return BannerMediaKind.STATIC_IMAGE
        }
        // WebP: RIFF....WEBP
        if (header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) {
            return BannerMediaKind.STATIC_IMAGE
        }
        // JPEG: FF D8 FF
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return BannerMediaKind.STATIC_IMAGE
        }
    }
    return null
}

/**
 * Reliable auto-detection for a picked content Uri: inspects MIME, magic bytes, and display name.
 */
internal fun detectBannerMediaKind(context: Context, uri: Uri): BannerMediaKind {
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()?.lowercase().orEmpty()
    if (mime.startsWith("video/")) return BannerMediaKind.VIDEO
    if (mime == "image/gif") return BannerMediaKind.GIF

    val magic = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(16)
            val n = stream.read(buf)
            if (n > 0) detectMediaKindFromHeader(buf, n) else null
        }
    }.getOrNull()
    if (magic != null) return magic

    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.lowercase().orEmpty()
    return when {
        isVideoBannerPath(name) -> BannerMediaKind.VIDEO
        isGifBannerPath(name) -> BannerMediaKind.GIF
        else -> BannerMediaKind.STATIC_IMAGE
    }
}

internal fun detectFileMediaKind(path: String?): BannerMediaKind {
    if (path.isNullOrBlank()) return BannerMediaKind.STATIC_IMAGE
    if (isVideoBannerPath(path)) return BannerMediaKind.VIDEO
    if (isGifBannerPath(path)) return BannerMediaKind.GIF
    val file = File(path)
    if (file.exists() && file.length() >= 12) {
        val magic = runCatching {
            file.inputStream().use { stream ->
                val buf = ByteArray(16)
                val n = stream.read(buf)
                if (n > 0) detectMediaKindFromHeader(buf, n) else null
            }
        }.getOrNull()
        if (magic != null) return magic
    }
    return BannerMediaKind.STATIC_IMAGE
}

internal fun isVideoBannerPath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase()
    return lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mkv") ||
        lower.endsWith(".mov") || lower.endsWith(".3gp") || lower.endsWith(".m4v") || lower.endsWith(".avi")
}

internal fun isGifBannerPath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    return path.lowercase().endsWith(".gif")
}

/**
 * Coordinates active video/GIF banners across screens & dialogs so that when an overlay/dialog
 * opens on top of the profile page, the occluded banner pauses immediately — preventing duplicate
 * hardware video decoding and keeping scrolling/rendering ultra-smooth.
 */
internal object BannerPlaybackCoordinator {
    private val seq = AtomicLong(0L)
    private val stack = mutableStateListOf<Long>()

    fun acquire(): Long {
        val id = seq.incrementAndGet()
        stack.add(id)
        return id
    }

    fun release(id: Long) {
        stack.remove(id)
    }

    fun isTopmost(id: Long): Boolean = stack.lastOrNull() == id
}

/**
 * Renders a full-bleed profile banner supporting:
 * - Local Video (MP4/WebM/MKV/MOV/3GP): hardware-accelerated Media3 ExoPlayer with audio disabled
 *   (never takes audio focus), instant thumbnail fallback, smooth seamless looping & seam crossfade.
 * - Local Animated GIF: native ImageDecoder + AnimatedImageDrawable on API 28+ with lifecycle & visibility pause/resume.
 * - Local Static Image (JPG/PNG/WebP) & Remote Image/GIF: Coil AsyncImage with ContentScale.Crop.
 * - Fallback Brush when no banner is set.
 */
@Composable
fun ProfileBannerMedia(
    localPath: String?,
    remoteModel: Any? = null,
    fallbackBrush: Brush,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val validLocal = remember(localPath) {
        localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    }
    val localKind = remember(validLocal) {
        if (validLocal != null) detectFileMediaKind(validLocal) else null
    }
    val localFile = remember(validLocal) { validLocal?.let { File(it) } }

    Box(modifier) {
        when {
            validLocal != null && localKind == BannerMediaKind.VIDEO -> {
                key(validLocal) {
                    SeamlessLoopingVideoBanner(
                        filePath = validLocal,
                        fallbackBrush = fallbackBrush,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            validLocal != null && localKind == BannerMediaKind.GIF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                key(validLocal) {
                    AnimatedGifBannerView(
                        filePath = validLocal,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            localFile != null -> {
                AsyncImage(
                    model = localFile,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            remoteModel != null -> {
                AsyncImage(
                    model = remoteModel,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Box(Modifier.fillMaxSize().background(fallbackBrush))
            }
        }
    }
}

@Composable
private fun AnimatedGifBannerView(filePath: String, modifier: Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val token = remember(filePath) { BannerPlaybackCoordinator.acquire() }
    val isTopmost = BannerPlaybackCoordinator.isTopmost(token)
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

    DisposableEffect(filePath, lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            BannerPlaybackCoordinator.release(token)
        }
    }

    val shouldPlay = resumed && isTopmost

    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(File(filePath))
                        val drawable = ImageDecoder.decodeDrawable(src)
                        setImageDrawable(drawable)
                        if (drawable is AnimatedImageDrawable) {
                            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            if (shouldPlay) drawable.start()
                        }
                    }
                }
            }
        },
        update = { iv ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val d = iv.drawable
                if (d is AnimatedImageDrawable) {
                    if (shouldPlay && !d.isRunning) {
                        d.start()
                    } else if (!shouldPlay && d.isRunning) {
                        d.stop()
                    }
                }
            }
        },
        modifier = modifier,
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun SeamlessLoopingVideoBanner(
    filePath: String,
    fallbackBrush: Brush,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val token = remember(filePath) { BannerPlaybackCoordinator.acquire() }
    val isTopmost = BannerPlaybackCoordinator.isTopmost(token)

    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var firstFrameRendered by remember(filePath) { mutableStateOf(false) }
    var videoWidth by remember(filePath) { mutableIntStateOf(0) }
    var videoHeight by remember(filePath) { mutableIntStateOf(0) }
    var firstFrameBitmap by remember(filePath) { mutableStateOf<ImageBitmap?>(null) }
    var seamOverlayAlpha by remember(filePath) { mutableFloatStateOf(0f) }

    // Extract first frame on IO thread for instant zero-black-screen fallback & seamless loop-seam smoothing
    LaunchedEffect(filePath) {
        firstFrameBitmap = withContext(Dispatchers.IO) {
            extractFirstFrameImageBitmap(filePath)
        }
    }

    val player = remember(filePath) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1_500,
                /* maxBufferMs = */ 8_000,
                /* bufferForPlaybackMs = */ 150,
                /* bufferForPlaybackAfterRebufferMs = */ 300,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .build()
            .apply {
                // Disable audio track decoding completely so video never takes audio focus or interrupts music
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player, lifecycle, token) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }
        }
        player.addListener(listener)

        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> {}
            }
        }
        lifecycle.addObserver(obs)

        onDispose {
            lifecycle.removeObserver(obs)
            player.removeListener(listener)
            runCatching {
                player.clearVideoSurface()
                player.release()
            }
            BannerPlaybackCoordinator.release(token)
        }
    }

    val shouldPlay = resumed && isTopmost
    LaunchedEffect(player, shouldPlay) {
        if (shouldPlay) {
            player.playWhenReady = true
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        } else {
            player.pause()
        }
    }

    // Subtle loop-seam smoothing: for videos >= 1.5s, softly bridge the final 180ms into frame 0
    // so non-looping source clips transition smoothly without a harsh snap or blink.
    LaunchedEffect(player, shouldPlay, firstFrameRendered, firstFrameBitmap) {
        if (!shouldPlay || !firstFrameRendered || firstFrameBitmap == null) {
            seamOverlayAlpha = 0f
            return@LaunchedEffect
        }
        while (isActive) {
            val dur = player.duration
            if (dur > 1_500L) {
                val pos = player.currentPosition
                val remaining = dur - pos
                seamOverlayAlpha = when {
                    remaining in 0L..180L -> ((180L - remaining) / 180f).coerceIn(0f, 1f) * 0.48f
                    pos in 0L..140L -> ((140L - pos) / 140f).coerceIn(0f, 1f) * 0.48f
                    else -> 0f
                }
                delay(if (remaining < 450L || pos < 250L) 16L else 120L)
            } else {
                seamOverlayAlpha = 0f
                delay(300L)
            }
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "bannerVideoFadeIn",
    )

    Box(modifier) {
        // Fallback layer: gradient + first-frame thumbnail while ExoPlayer prepares (zero black screen)
        val thumb = firstFrameBitmap
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(fallbackBrush))
        }

        // Live hardware-accelerated Media3 ExoPlayer surface
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        val tv = v as TextureView
                        if (videoWidth > 0 && videoHeight > 0) {
                            centerCropTexture(tv, videoWidth, videoHeight)
                        }
                    }
                }
            },
            update = { tv ->
                if (tv.tag !== player) {
                    tv.tag = player
                    player.setVideoTextureView(tv)
                }
                if (videoWidth > 0 && videoHeight > 0) {
                    centerCropTexture(tv, videoWidth, videoHeight)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = videoAlpha },
        )

        // Subtle seam bridge layer at exact loop wrap point
        if (thumb != null && seamOverlayAlpha > 0.01f) {
            Image(
                bitmap = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = seamOverlayAlpha },
            )
        }
    }
}

private fun extractFirstFrameImageBitmap(videoPath: String): ImageBitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(videoPath)
        val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@runCatching null
        val maxDim = 960
        val scale = minOf(1f, maxDim.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
        val bmp = if (scale < 0.99f) {
            val scaled = Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            if (scaled !== raw) raw.recycle()
            scaled
        } else {
            raw
        }
        bmp.asImageBitmap()
    } finally {
        runCatching { retriever.release() }
    }
}.getOrNull()

private fun centerCropTexture(tv: TextureView, vw: Int, vh: Int) {
    if (vw <= 0 || vh <= 0 || tv.width <= 0 || tv.height <= 0) return
    val viewRatio = tv.width.toFloat() / tv.height.toFloat()
    val videoRatio = vw.toFloat() / vh.toFloat()
    val sx: Float
    val sy: Float
    if (videoRatio > viewRatio) {
        sx = videoRatio / viewRatio
        sy = 1f
    } else {
        sx = 1f
        sy = viewRatio / videoRatio
    }
    val m = Matrix()
    m.setScale(sx, sy, tv.width / 2f, tv.height / 2f)
    tv.setTransform(m)
}
