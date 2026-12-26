package com.valora.music.feature.you

import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import java.io.File

internal fun isVideoBannerPath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase()
    return lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mkv") || lower.endsWith(".mov") || lower.endsWith(".3gp")
}

internal fun isGifBannerPath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    return path.lowercase().endsWith(".gif")
}

/**
 * Renders a full-bleed profile banner supporting:
 * - Local Video (MP4/WebM/etc.): muted, looping, center-cropped TextureView + MediaPlayer (never takes audio focus)
 * - Local Animated GIF: native AnimatedImageDrawable on API 28+ (smooth hardware playback), Coil fallback on API 26-27
 * - Local Static Image (JPG/PNG/WebP): Coil AsyncImage with ContentScale.Crop
 * - Remote Image/GIF model: Coil AsyncImage with ContentScale.Crop
 * - Fallback Brush when no banner is set
 */
@Composable
fun ProfileBannerMedia(
    localPath: String?,
    remoteModel: Any? = null,
    fallbackBrush: Brush,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val validLocal = localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    Box(modifier) {
        when {
            validLocal != null && isVideoBannerPath(validLocal) -> {
                key(validLocal) {
                    LoopingFileVideo(
                        filePath = validLocal,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            validLocal != null && isGifBannerPath(validLocal) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                key(validLocal) {
                    AnimatedGifBannerView(
                        filePath = validLocal,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            validLocal != null -> {
                AsyncImage(
                    model = File(validLocal),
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
                            drawable.start()
                        }
                    }
                }
            }
        },
        update = { iv ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val d = iv.drawable
                if (d is AnimatedImageDrawable && !d.isRunning) {
                    d.start()
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun LoopingFileVideo(filePath: String, modifier: Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember(filePath) { arrayOfNulls<MediaPlayer>(1) }

    DisposableEffect(lifecycle, filePath) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> runCatching { holder[0]?.pause() }
                Lifecycle.Event.ON_RESUME -> runCatching { holder[0]?.start() }
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            runCatching { holder[0]?.release() }
            holder[0] = null
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        runCatching {
                            val mp = MediaPlayer()
                            mp.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_UNKNOWN)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build(),
                            )
                            mp.setDataSource(filePath)
                            mp.setSurface(Surface(st))
                            mp.setVolume(0f, 0f)
                            mp.isLooping = true
                            mp.setOnVideoSizeChangedListener { _, vw, vh -> centerCropTexture(this@apply, vw, vh) }
                            mp.setOnPreparedListener {
                                centerCropTexture(this@apply, it.videoWidth, it.videoHeight)
                                it.start()
                            }
                            mp.prepareAsync()
                            holder[0] = mp
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                        val mp = holder[0] ?: return
                        runCatching { centerCropTexture(this@apply, mp.videoWidth, mp.videoHeight) }
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        runCatching { holder[0]?.release() }
                        holder[0] = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier,
    )
}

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
