package com.valora.music.ui.components

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.valora.music.R
import com.valora.music.ui.theme.AppFont
import com.valora.music.ui.theme.fontFamilyOf
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * VALORA Splash Screen — PREMIUM 3D MAGNETIC FUSION · LIQUID LIGHT REVEAL (0–2400 ms).
 *
 * - Scene 01 (0–300 ms): Awakening — pure #000000 black, dual thin studio light lines converging to center + faint V silhouette.
 * - Scene 02 (300–750 ms): Magnetic Attraction — clipped original glossy V halves glide in from top-left/top-right with 3D perspective & subtle motion blur.
 * - Scene 03 (750–1050 ms): Perfect Fusion — seamless lock into unclipped original V asset, single subtle elastic pulse, soft white radial glow & surface-masked liquid light sweep.
 * - Scene 04 (1050–1750 ms): Valora Identity — tracking + opacity reveal for "VALORA" and minimalist "MUSIC" subtitle.
 * - Scene 05 (1750–2400 ms): Seamless Exit — glow dissipates, logo & text scale down ~2.5% while crossfading directly into the ready app screen (zero blank black frame).
 *
 * Honors system Reduce Motion (animator duration scale == 0).
 */
object Splash {
    @Volatile private var played = false

    /** True once the splash has finished and the app screen is fully interactive. */
    var gone by mutableStateOf(false)
        private set

    // Scene 01–04 end at 1750 ms; Scene 05 Seamless Exit runs 1750–2400 ms (650 ms)
    private const val MOTION_END = 1750f
    private const val PREBUILD_AT = 1480f
    private const val EXIT_MS = 650
    private const val STILL_MS = 600L
    private const val MAX_STEP_MS = 34f

    private val MagneticEase = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    private val Decelerate = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)
    private val ExitEase = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)

    @Composable
    fun Gate(content: @Composable () -> Unit) {
        val played0 = remember { played }
        var done by remember {
            if (played) gone = true
            mutableStateOf(played)
        }
        var build by remember { mutableStateOf(played) }
        var exitProgress by remember { mutableFloatStateOf(if (played) 1f else 0f) }

        if (build) {
            // Underlying screen is already composed & visible underneath during Scene 05 crossfade (zero blank black frame)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (done) 1f else exitProgress.coerceIn(0f, 1f) },
                propagateMinConstraints = true,
            ) {
                content()
            }
        }
        if (done && !played0) {
            LaunchedEffect(Unit) {
                withFrameNanos {}
                val ms = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
                android.util.Log.i("ValoraPerf", "page shown $ms ms after process start")
            }
        }
        if (!done) {
            Overlay(
                onHold = { build = true },
                onExitProgress = { exitProgress = it },
                onFinished = {
                    done = true
                    gone = true
                },
            )
        }
    }

    @Composable
    fun Overlay(
        onHold: () -> Unit = {},
        onExitProgress: (Float) -> Unit = {},
        onFinished: () -> Unit = {},
    ) {
        var visible by remember { mutableStateOf(!played) }
        if (!visible) return
        val context = LocalContext.current
        val animScale = remember { animatorScale(context) }
        val still = animScale == 0f

        val clock = remember { mutableFloatStateOf(if (still) MOTION_END else 0f) }
        val exit = remember { Animatable(0f) }

        LaunchedEffect(Unit) {
            played = true
            var prebuilt = false
            if (!still) {
                var last = withFrameNanos { it }
                while (clock.floatValue < MOTION_END) {
                    val now = withFrameNanos { it }
                    val dt = ((now - last) / 1_000_000f).coerceAtMost(MAX_STEP_MS) / animScale
                    clock.floatValue = (clock.floatValue + dt).coerceAtMost(MOTION_END)
                    last = now
                    if (!prebuilt && clock.floatValue >= PREBUILD_AT) {
                        prebuilt = true
                        onHold()
                    }
                }
            }
            if (!prebuilt) onHold()
            if (still) {
                delay(STILL_MS)
                onExitProgress(1f)
            } else {
                // Scene 05 — Seamless Exit (1750–2400 ms): crossfade directly into the prebuilt app screen
                exit.animateTo(
                    targetValue = 1f,
                    animationSpec = tween((EXIT_MS * animScale).toInt().coerceAtLeast(180), easing = ExitEase),
                ) {
                    onExitProgress(value)
                }
            }
            visible = false
            onFinished()
        }

        val time = remember(clock) { { clock.floatValue } }
        val family = remember { fontFamilyOf(AppFont.DEFAULT) }
        val wordStyle = remember(family) {
            TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                letterSpacing = 0.24.em,
            )
        }
        val tagStyle = remember(family) {
            TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.46.em,
            )
        }
        val density = LocalDensity.current
        val cameraDist = 12f * density.density
        val leftStartX = with(density) { -56.dp.toPx() }
        val leftStartY = with(density) { -34.dp.toPx() }
        val rightStartX = with(density) { 62.dp.toPx() }
        val rightStartY = with(density) { -28.dp.toPx() }
        val logoPainter = painterResource(R.drawable.ic_launcher_valora_fg)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Whole splash background crossfades smoothly out in Scene 05
                    alpha = 1f - exit.value
                }
                .background(Color.Black)
                .drawBehind {
                    // SCENE 01 — AWAKENING (0–300 ms): dual thin studio light lines converging from left & right
                    if (!still) {
                        val t = time()
                        val lineProgress = Decelerate.transform(step(t, 0f, 320f))
                        val lineFade = (step(t, 0f, 80f) * (1f - step(t, 240f, 180f))).coerceIn(0f, 1f)
                        if (lineFade > 0.005f) {
                            val cy = size.height * 0.455f
                            val halfW = size.width * 0.5f
                            val streakW = size.width * 0.26f
                            val strokeH = 1.5.dp.toPx()
                            val leftHead = halfW * lineProgress
                            val rightHead = size.width - halfW * lineProgress

                            // Left converging light streak
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f * lineFade), Color.Transparent),
                                    startX = (leftHead - streakW).coerceAtLeast(0f),
                                    endX = leftHead.coerceAtLeast(1f),
                                ),
                                topLeft = Offset((leftHead - streakW).coerceAtLeast(0f), cy - strokeH / 2f),
                                size = Size(streakW, strokeH),
                            )
                            // Right converging light streak
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f * lineFade), Color.Transparent),
                                    startX = rightHead,
                                    endX = (rightHead + streakW).coerceAtMost(size.width),
                                ),
                                topLeft = Offset(rightHead, cy - strokeH / 2f),
                                size = Size(streakW, strokeH),
                            )
                        }
                    }
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            contentAlignment = Alignment.Center,
        ) {
            // Centered Hero Stack: scales down ~2.5% smoothly during Scene 05 Seamless Exit
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val e = exit.value
                    val s = 1f - 0.026f * e
                    scaleX = s
                    scaleY = s
                    alpha = (1f - e * 1.15f).coerceIn(0f, 1f)
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .drawBehind {
                            val t = time()
                            // SCENE 03 — Soft studio white radial glow behind fused logo (740 ms onward), fades first in Scene 05
                            val glowIn = if (still) 1f else Decelerate.transform(step(t, 730f, 320f))
                            val glowExit = (1f - exit.value * 1.8f).coerceIn(0f, 1f)
                            val glowAlpha = (0.24f * glowIn * glowExit).coerceIn(0f, 1f)
                            if (glowAlpha > 0.004f) {
                                val r = size.minDimension * (0.44f + 0.16f * glowIn)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0.0f to Color.White.copy(alpha = glowAlpha),
                                        0.48f to Color.White.copy(alpha = glowAlpha * 0.36f),
                                        1.0f to Color.Transparent,
                                        center = center,
                                        radius = r,
                                    ),
                                    radius = r,
                                    center = center,
                                )
                            }
                            // Subtle realistic 3D ambient shadow beneath the V
                            if (glowIn > 0.05f) {
                                drawOval(
                                    brush = Brush.radialGradient(
                                        colors = listOf(Color.Black.copy(alpha = 0.55f * glowIn * glowExit), Color.Transparent),
                                        center = Offset(center.x, size.height * 0.84f),
                                        radius = size.width * 0.28f,
                                    ),
                                    topLeft = Offset(center.x - size.width * 0.24f, size.height * 0.78f),
                                    size = Size(size.width * 0.48f, size.height * 0.12f),
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // SCENE 01 — Faint V silhouette (0–300 ms, dissolves gently as real halves attract)
                    if (!still) {
                        Image(
                            painter = logoPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(124.dp)
                                .graphicsLayer {
                                    val t = time()
                                    val inA = Decelerate.transform(step(t, 70f, 230f))
                                    val outA = 1f - step(t, 360f, 260f)
                                    scaleX = 1.16f
                                    scaleY = 1.16f
                                    alpha = (0.14f * inA * outA).coerceIn(0f, 1f)
                                },
                        )

                        // SCENE 02 — MAGNETIC ATTRACTION (300–750 ms): Right half with 3D perspective & subtle motion blur
                        Image(
                            painter = logoPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(124.dp)
                                .graphicsLayer {
                                    val t = time()
                                    val p = step(t, 330f, 420f)
                                    val e = MagneticEase.transform(p)
                                    val rem = 1f - e
                                    val hideAfterLock = 1f - step(t, 760f, 40f)
                                    cameraDistance = cameraDist
                                    translationX = rightStartX * rem
                                    translationY = rightStartY * rem
                                    rotationY = -28f * rem
                                    rotationX = -10f * rem
                                    rotationZ = 15f * rem
                                    scaleX = (0.88f + 0.12f * e) * 1.18f
                                    scaleY = (0.88f + 0.12f * e) * 1.18f
                                    alpha = ((p / 0.30f).coerceIn(0f, 1f) * hideAfterLock).coerceIn(0f, 1f)
                                    if (Build.VERSION.SDK_INT >= 31) {
                                        val vel = sin(p * PI.toFloat()).coerceAtLeast(0f) * (1f - step(t, 700f, 50f))
                                        val blur = 3.2f * vel
                                        renderEffect = if (blur > 0.35f) {
                                            RenderEffect.createBlurEffect(blur, blur * 0.45f, Shader.TileMode.DECAL).asComposeRenderEffect()
                                        } else {
                                            null
                                        }
                                    }
                                }
                                .drawWithContent {
                                    clipRect(left = size.width * 0.495f, top = 0f, right = size.width, bottom = size.height) {
                                        this@drawWithContent.drawContent()
                                    }
                                },
                        )

                        // SCENE 02 — MAGNETIC ATTRACTION (300–750 ms): Left half with coordinated 3D perspective & subtle motion blur
                        Image(
                            painter = logoPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(124.dp)
                                .graphicsLayer {
                                    val t = time()
                                    val p = step(t, 300f, 450f)
                                    val e = MagneticEase.transform(p)
                                    val rem = 1f - e
                                    val hideAfterLock = 1f - step(t, 760f, 40f)
                                    cameraDistance = cameraDist
                                    translationX = leftStartX * rem
                                    translationY = leftStartY * rem
                                    rotationY = 26f * rem
                                    rotationX = 12f * rem
                                    rotationZ = -14f * rem
                                    scaleX = (0.88f + 0.12f * e) * 1.18f
                                    scaleY = (0.88f + 0.12f * e) * 1.18f
                                    alpha = ((p / 0.30f).coerceIn(0f, 1f) * hideAfterLock).coerceIn(0f, 1f)
                                    if (Build.VERSION.SDK_INT >= 31) {
                                        val vel = sin(p * PI.toFloat()).coerceAtLeast(0f) * (1f - step(t, 700f, 50f))
                                        val blur = 3.2f * vel
                                        renderEffect = if (blur > 0.35f) {
                                            RenderEffect.createBlurEffect(blur, blur * 0.45f, Shader.TileMode.DECAL).asComposeRenderEffect()
                                        } else {
                                            null
                                        }
                                    }
                                }
                                .drawWithContent {
                                    clipRect(left = 0f, top = 0f, right = size.width * 0.505f, bottom = size.height) {
                                        this@drawWithContent.drawContent()
                                    }
                                },
                        )
                    }

                    // SCENE 03 — PERFECT FUSION (750–1050 ms): Original unclipped V asset + single elastic pulse + surface liquid light sweep
                    Image(
                        painter = logoPainter,
                        contentDescription = "Valora",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(124.dp)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                                if (still) {
                                    scaleX = 1.18f
                                    scaleY = 1.18f
                                    alpha = 1f
                                } else {
                                    val t = time()
                                    val lockIn = step(t, 735f, 40f)
                                    // Single very subtle damped elastic pulse right after magnetic lock
                                    val ep = step(t, 750f, 300f)
                                    val pulse = if (ep in 0.001f..0.999f) {
                                        1f + 0.042f * sin(ep * PI.toFloat() * 1.4f) * exp(-3.2f * ep)
                                    } else {
                                        1f
                                    }
                                    scaleX = 1.18f * pulse
                                    scaleY = 1.18f * pulse
                                    alpha = lockIn.coerceIn(0f, 1f)
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                // Liquid light sweep masked strictly onto the glossy V surface (780–1100 ms)
                                if (!still) {
                                    val sw = step(time(), 780f, 340f)
                                    if (sw in 0.001f..0.999f) {
                                        val sweepX = size.width * (-0.4f + 1.8f * Decelerate.transform(sw))
                                        val band = size.width * 0.36f
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.White.copy(alpha = 0.52f * sin(sw * PI.toFloat())),
                                                    Color.Transparent,
                                                ),
                                                start = Offset(sweepX - band, 0f),
                                                end = Offset(sweepX + band, size.height),
                                            ),
                                            blendMode = BlendMode.SrcAtop,
                                        )
                                    }
                                }
                            },
                    )
                }

                Spacer(Modifier.height(10.dp))

                // SCENE 04 — VALORA IDENTITY (1050–1750 ms): Tracking reveal + opacity for "VALORA" & "MUSIC"
                Letters(
                    text = "VALORA",
                    style = wordStyle,
                    color = Color.White,
                    time = time,
                    start = 1050f,
                    stagger = 45f,
                    duration = 380f,
                    rise = 8f,
                    spread = 5f,
                )
                Spacer(Modifier.height(5.dp))
                Letters(
                    text = "MUSIC",
                    style = tagStyle,
                    color = Color.White.copy(alpha = 0.58f),
                    time = time,
                    start = 1360f,
                    stagger = 0f,
                    duration = 350f,
                    rise = 5f,
                    spread = 3f,
                )
            }
        }
    }

    private fun step(t: Float, start: Float, duration: Float): Float = ((t - start) / duration).coerceIn(0f, 1f)

    @Composable
    private fun Letters(
        text: String,
        style: TextStyle,
        color: Color,
        time: () -> Float,
        start: Float,
        stagger: Float,
        duration: Float,
        rise: Float,
        spread: Float,
    ) {
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val density = LocalDensity.current
        val line = remember(text, style, density) { measurer.measure(text, style, softWrap = false, maxLines = 1) }
        val xs = remember(line) { FloatArray(text.length) { line.getHorizontalPosition(it, usePrimaryDirection = true) } }
        val risePx = with(density) { rise.dp.toPx() }
        val spreadPx = with(density) { spread.dp.toPx() }
        val centre = (text.length - 1) / 2f
        val box = with(density) { DpSize(line.size.width.toDp(), line.size.height.toDp()) }
        Box(Modifier.size(box)) {
            for (i in text.indices) {
                Text(
                    text[i].toString(),
                    style = style,
                    color = color,
                    softWrap = false,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        val p = step(time(), start + i * stagger, duration)
                        val e = Decelerate.transform(p)
                        translationX = xs[i] + (i - centre) * spreadPx * (1f - e)
                        translationY = (1f - e) * risePx
                        alpha = (p / 0.65f).coerceIn(0f, 1f)
                    },
                )
            }
        }
    }

    private fun animatorScale(context: Context): Float =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
}
