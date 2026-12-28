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
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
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
        if (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte() && (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return BannerMediaKind.GIF
        }
    }
    if (size >= 12) {
        if (header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        if (header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'A'.code.toByte() && header[9] == 'V'.code.toByte() && header[10] == 'I'.code.toByte()
        ) {
            return BannerMediaKind.VIDEO
        }
        if (header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        ) {
            return BannerMediaKind.STATIC_IMAGE
        }
        if (header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) {
            return BannerMediaKind.STATIC_IMAGE
        }
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return BannerMediaKind.STATIC_IMAGE
        }
    }
    return null
}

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
 * In-memory cache of decoded video first frames so re-opening the profile dialog or navigating
 * across screens renders frame 0 synchronously on the very first Compose frame with zero flash.
 */
internal object BannerFirstFrameCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    private fun keyFor(path: String): String {
        val f = File(path)
        return "$path:${f.lastModified()}:${f.length()}"
    }

    fun get(path: String): ImageBitmap? = cache[keyFor(path)]

    fun put(path: String, bitmap: ImageBitmap) {
        if (cache.size >= 6) {
            cache.clear()
        }
        cache[keyFor(path)] = bitmap
    }
}

/**
 * Renders a full-bleed profile banner supporting:
 * - Local Video (MP4/WebM/MKV/MOV/3GP): hardware-accelerated Media3 ExoPlayer with audio disabled,
 *   automatic on-device Ping-Pong (Forward+Reverse) seamless loop upgrade, synchronous centerCrop
 *   before first frame reveal (zero stretch/resize jump, zero ghosting, zero black screen).
 * - Local Animated GIF: native ImageDecoder + AnimatedImageDrawable on API 28+ with attach-state,
 *   lifecycle, and visibility pause/resume.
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
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }

    DisposableEffect(filePath, lifecycle) {
        resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_STOP -> resumed = false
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
    val shouldPlayRef = remember(filePath) { booleanArrayOf(shouldPlay) }
    shouldPlayRef[0] = shouldPlay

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
                            if (shouldPlayRef[0]) drawable.start()
                        }
                    }
                }
                // Guarantee AnimatedImageDrawable starts once attached to window (important on HyperOS/MIUI dialogs)
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val d = (v as? ImageView)?.drawable
                            if (d is AnimatedImageDrawable) {
                                d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                if (shouldPlayRef[0] && !d.isRunning) d.start()
                            }
                        }
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val d = (v as? ImageView)?.drawable
                            if (d is AnimatedImageDrawable && d.isRunning) d.stop()
                        }
                    }
                })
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

    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    var firstFrameRendered by remember(filePath) { mutableStateOf(false) }
    var surfaceFrameCount by remember(filePath) { mutableIntStateOf(0) }
    var revealFallbackReady by remember(filePath) { mutableStateOf(false) }
    var videoWidth by remember(filePath) { mutableIntStateOf(0) }
    var videoHeight by remember(filePath) { mutableIntStateOf(0) }
    var firstFrameBitmap by remember(filePath) {
        mutableStateOf(BannerFirstFrameCache.get(filePath))
    }
    val textureViewHolder = remember(filePath) { arrayOfNulls<TextureView>(1) }

    // Automatically upgrade any raw non-ping-pong video banner into a seamless Ping-Pong MP4 in the background
    LaunchedEffect(filePath) {
        ProfileCustomizationStore.upgradeBannerToPingPongIfNeeded(context, filePath)
    }

    // Extract first frame on IO thread if not already cached in RAM
    LaunchedEffect(filePath) {
        if (firstFrameBitmap == null) {
            val extracted = withContext(Dispatchers.IO) {
                extractFirstFrameImageBitmap(filePath)
            }
            if (extracted != null) {
                BannerFirstFrameCache.put(filePath, extracted)
                firstFrameBitmap = extracted
            }
        }
    }

    val player = remember(filePath) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 2_000,
                /* maxBufferMs = */ 12_000,
                /* bufferForPlaybackMs = */ 120,
                /* bufferForPlaybackAfterRebufferMs = */ 250,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .build()
            .apply {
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
        // Sync already-resolved video size immediately in case ExoPlayer emitted it before listener registration
        val existingSize = player.videoSize
        if (existingSize.width > 0 && existingSize.height > 0) {
            videoWidth = existingSize.width
            videoHeight = existingSize.height
            textureViewHolder[0]?.let { tv ->
                centerCropTexture(tv, existingSize.width, existingSize.height)
            }
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    textureViewHolder[0]?.let { tv ->
                        centerCropTexture(tv, videoSize.width, videoSize.height)
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                textureViewHolder[0]?.let { tv ->
                    if (videoWidth > 0 && videoHeight > 0) {
                        centerCropTexture(tv, videoWidth, videoHeight)
                    }
                }
                firstFrameRendered = true
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    val vs = player.videoSize
                    if (vs.width > 0 && vs.height > 0) {
                        videoWidth = vs.width
                        videoHeight = vs.height
                        textureViewHolder[0]?.let { tv ->
                            centerCropTexture(tv, vs.width, vs.height)
                        }
                    }
                }
            }
        }
        player.addListener(listener)

        resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_STOP -> resumed = false
                else -> {}
            }
        }
        lifecycle.addObserver(obs)

        onDispose {
            lifecycle.removeObserver(obs)
            player.removeListener(listener)
            textureViewHolder[0] = null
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

    // Safety fallback so TextureView never stays hidden if a device throttles onSurfaceTextureUpdated,
    // while still waiting past the initial uninitialized YUV (0,0,0 = green) hardware buffer window.
    LaunchedEffect(firstFrameRendered) {
        if (firstFrameRendered) {
            delay(260L)
            revealFallbackReady = true
        } else {
            revealFallbackReady = false
        }
    }

    val readyToShow =
        videoWidth > 0 && videoHeight > 0 &&
            ((firstFrameRendered && (surfaceFrameCount >= 2 || revealFallbackReady)) || surfaceFrameCount >= 3)
    val videoAlpha by animateFloatAsState(
        targetValue = if (readyToShow) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "bannerVideoFadeIn",
    )

    Box(modifier) {
        // Crisp first-frame fallback while ExoPlayer prepares (zero black screen)
        val thumb = firstFrameBitmap
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF111114)))
        }

        // Pure hardware-accelerated Media3 ExoPlayer surface
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    alpha = 0f
                    textureViewHolder[0] = this
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        val tv = v as TextureView
                        if (videoWidth > 0 && videoHeight > 0) {
                            centerCropTexture(tv, videoWidth, videoHeight)
                        }
                    }
                }
            },
            update = { tv ->
                textureViewHolder[0] = tv
                if (tv.tag !== player) {
                    tv.tag = player
                    surfaceFrameCount = 0
                    player.setVideoTextureView(tv)
                    val exoListener = tv.surfaceTextureListener
                    tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            exoListener?.onSurfaceTextureAvailable(surface, width, height)
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                            exoListener?.onSurfaceTextureSizeChanged(surface, width, height)
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            return exoListener?.onSurfaceTextureDestroyed(surface) ?: true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                            exoListener?.onSurfaceTextureUpdated(surface)
                            if (surfaceFrameCount < 4) {
                                surfaceFrameCount += 1
                            }
                        }
                    }
                }
                tv.alpha = videoAlpha
                if (videoWidth > 0 && videoHeight > 0) {
                    centerCropTexture(tv, videoWidth, videoHeight)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = videoAlpha },
        )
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
