package com.valora.music.ui.components

import android.content.Context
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.valora.music.R
import com.valora.music.ui.theme.AppFont
import com.valora.music.ui.theme.fontFamilyOf
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * VALORA Splash Screen — DIAGONAL LIGHT BEAM (0–1850 ms).
 *
 * - 0–1020 ms: A volumetric white diagonal light beam sweeps from top-left to bottom-right across pure #000000 black,
 *   illuminating the center with soft studio radiance.
 * - 220–980 ms: As the beam crosses the center, the locked original glossy 3D V asset (R.drawable.ic_launcher_valora_fg)
 *   emerges with a surface-masked specular highlight glint (SrcAtop).
 * - 700–1380 ms: "VALORA" wordmark and minimalist "MUSIC" subtitle fade and rise cleanly into place.
 * - 1450–1850 ms: Seamless crossfade exit directly into the prebuilt app screen (zero blank black frame).
 *
 * Hardware-accelerated Compose drawing, zero new PNGs, honors system Reduce Motion.
 */
object Splash {
    @Volatile private var played = false

    /** True once the splash has finished and the app screen is fully interactive. */
    var gone by mutableStateOf(false)
        private set

    private const val MOTION_END = 1450f
    private const val PREBUILD_AT = 1150f
    private const val EXIT_MS = 400
    private const val STILL_MS = 550L
    private const val MAX_STEP_MS = 34f

    private val BeamEase = CubicBezierEasing(0.32f, 0.0f, 0.22f, 1.0f)
    private val RevealEase = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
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
        val risePx = with(density) { 10.dp.toPx() }
        val logoPainter = painterResource(R.drawable.ic_launcher_valora_fg)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - exit.value }
                .background(Color.Black)
                .drawBehind {
                    if (!still) {
                        val t = time()
                        // Full-screen volumetric Diagonal Light Beam sweeping from top-left to bottom-right
                        val beamT = step(t, 0f, 1020f)
                        if (beamT > 0f && beamT < 1f) {
                            val p = BeamEase.transform(beamT)
                            val env = sin(beamT * PI.toFloat()).coerceIn(0f, 1f)
                            val exitFade = (1f - exit.value * 1.6f).coerceIn(0f, 1f)
                            val alphaBase = env * exitFade
                            val diag = hypot(size.width, size.height)
                            val beamHeight = diag * 1.35f
                            val wideW = size.width * 0.68f
                            val coreW = size.width * 0.20f
                            val startOffset = -diag * 0.55f
                            val endOffset = diag * 0.55f
                            val shiftX = startOffset + (endOffset - startOffset) * p

                            rotate(degrees = 32f, pivot = center) {
                                // Wide soft ambient volumetric haze
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.32f to Color.White.copy(alpha = 0.045f * alphaBase),
                                            0.50f to Color.White.copy(alpha = 0.13f * alphaBase),
                                            0.68f to Color.White.copy(alpha = 0.045f * alphaBase),
                                            1.0f to Color.Transparent,
                                        ),
                                        startX = center.x + shiftX - wideW / 2f,
                                        endX = center.x + shiftX + wideW / 2f,
                                    ),
                                    topLeft = Offset(center.x + shiftX - wideW / 2f, center.y - beamHeight / 2f),
                                    size = Size(wideW, beamHeight),
                                )
                                // Crisp focused core ray
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.42f to Color.White.copy(alpha = 0.16f * alphaBase),
                                            0.50f to Color.White.copy(alpha = 0.34f * alphaBase),
                                            0.58f to Color.White.copy(alpha = 0.16f * alphaBase),
                                            1.0f to Color.Transparent,
                                        ),
                                        startX = center.x + shiftX - coreW / 2f,
                                        endX = center.x + shiftX + coreW / 2f,
                                    ),
                                    topLeft = Offset(center.x + shiftX - coreW / 2f, center.y - beamHeight / 2f),
                                    size = Size(coreW, beamHeight),
                                )
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val s = 1f - 0.025f * exit.value
                    scaleX = s
                    scaleY = s
                    alpha = (1f - exit.value * 1.12f).coerceIn(0f, 1f)
                },
            ) {
                // Logo V with soft studio halo + surface-masked diagonal specular beam
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .drawBehind {
                            val t = time()
                            val baseGlow = if (still) 0.15f else RevealEase.transform(step(t, 260f, 520f)) * 0.13f
                            val beamPeak = if (still) 0f else sin(step(t, 240f, 640f) * PI.toFloat()).coerceIn(0f, 1f)
                            val exitFade = (1f - exit.value * 1.6f).coerceIn(0f, 1f)
                            val glowAlpha = (baseGlow + beamPeak * 0.12f) * exitFade
                            if (glowAlpha > 0.004f) {
                                val r = size.minDimension * (0.94f + 0.14f * beamPeak)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.White.copy(alpha = glowAlpha),
                                            0.44f to Color(0xFFE6ECF5).copy(alpha = glowAlpha * 0.42f),
                                            0.78f to Color.White.copy(alpha = glowAlpha * 0.09f),
                                            1.0f to Color.Transparent,
                                        ),
                                        center = center,
                                        radius = r,
                                    ),
                                    radius = r,
                                    center = center,
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                                val t = time()
                                val enterP = if (still) 1f else RevealEase.transform(step(t, 220f, 500f))
                                alpha = enterP
                                val s = 0.93f + 0.07f * enterP
                                scaleX = s
                                scaleY = s
                            }
                            .drawWithContent {
                                drawContent()
                                if (!still) {
                                    val t = time()
                                    val sweepT = step(t, 280f, 720f)
                                    if (sweepT > 0f && sweepT < 1f) {
                                        val p = BeamEase.transform(sweepT)
                                        val env = sin(sweepT * PI.toFloat()).coerceIn(0f, 1f)
                                        val travel = size.width * 2.6f
                                        val x = -size.width * 0.85f + travel * p
                                        val bandW = size.width * 0.52f
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colorStops = arrayOf(
                                                    0.00f to Color.Transparent,
                                                    0.30f to Color.White.copy(alpha = 0.24f * env),
                                                    0.50f to Color.White.copy(alpha = 0.82f * env),
                                                    0.70f to Color.White.copy(alpha = 0.24f * env),
                                                    1.00f to Color.Transparent,
                                                ),
                                                start = Offset(x - bandW * 0.55f, size.height * 0.05f),
                                                end = Offset(x + bandW * 0.55f, size.height * 0.95f),
                                            ),
                                            blendMode = BlendMode.SrcAtop,
                                        )
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = logoPainter,
                            contentDescription = "VALORA",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // "VALORA" wordmark with subtle trailing glint
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            val t = time()
                            val p = if (still) 1f else RevealEase.transform(step(t, 680f, 400f))
                            alpha = p
                            translationY = risePx * (1f - p)
                        }
                        .drawWithContent {
                            drawContent()
                            if (!still) {
                                val t = time()
                                val glint = step(t, 860f, 480f)
                                if (glint > 0f && glint < 1f) {
                                    val p = BeamEase.transform(glint)
                                    val env = sin(glint * PI.toFloat()).coerceIn(0f, 1f)
                                    val x = -size.width * 0.35f + size.width * 1.7f * p
                                    val bw = size.width * 0.38f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.5f to Color.White.copy(alpha = 0.80f * env),
                                                1.0f to Color.Transparent,
                                            ),
                                            start = Offset(x - bw * 0.5f, 0f),
                                            end = Offset(x + bw * 0.5f, size.height),
                                        ),
                                        blendMode = BlendMode.SrcAtop,
                                    )
                                }
                            }
                        },
                ) {
                    Text(
                        text = "VALORA",
                        color = Color(0xFFEAECEF),
                        style = wordStyle,
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "MUSIC",
                    color = Color.White.copy(alpha = 0.58f),
                    style = tagStyle,
                    modifier = Modifier.graphicsLayer {
                        val t = time()
                        val p = if (still) 1f else RevealEase.transform(step(t, 800f, 380f))
                        alpha = p
                        translationY = (risePx * 0.7f) * (1f - p)
                    },
                )
            }
        }
    }

    private fun step(t: Float, start: Float, duration: Float): Float =
        ((t - start) / duration).coerceIn(0f, 1f)

    private fun animatorScale(context: Context): Float = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f).coerceAtLeast(0f)
    } catch (_: Throwable) {
        1f
    }
}
