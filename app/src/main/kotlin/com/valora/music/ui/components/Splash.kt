package com.valora.music.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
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

/**
 * The brand splash (FEATURES 2.1), once per app process: the logo builds itself and "Valora Music" settles under it,
 * about 1.4 s in all, then the page shows. Not replayed when the screen is recreated.
 *
 * Timeline (ms, from the first frame that comes in time): the mark's arc draws in from its top to both ends (0-520),
 * the three bars rise from the bottom with a small level-meter bounce (left 140, middle 210, right 280, 520 each),
 * "Valora" rises in letter by letter (440-1045, its 7 letters 37.5 ms apart), "MUSIC" settles while its wide spacing
 * closes in (700-1060); a still hold while the first page is built underneath (to 1180), then the mark and the words
 * fade out with a slight
 * lift (220 ms). Every step follows the system animator scale; at 0 a still version shows instead.
 *
 * It continues the system's start window: the same window colour and the system's day/night (the Android 12+ start
 * screen shows that colour without an icon, Android 8-11 the window background), so nothing can jump at the hand-over;
 * the frame before the first step is that plain colour. The first frames of a cold start are slow (shaders, glyphs,
 * layers): until frames come in time the finished picture is drawn in the background colour (so nothing shows), so that
 * work is done before the first step instead of eating it. Per frame only alpha, transforms and simple paths change, and
 * the letters are layers that only move and fade.
 */
object Splash {
    @Volatile private var played = false

    /** True once the splash has gone and the page shows (also when it was not played in this process). */
    var gone by mutableStateOf(false)
        private set

    private const val MOTION_END = 1280f
    private const val HOLD_MS = 120L
    private const val EXIT_MS = 220

    /** How long the still version (animator scale 0) shows; the page is built under it meanwhile. */
    private const val STILL_MS = 600L

    /** The warm-up before the first step ends after this many frames in time, or after [WARM_MAX_NS]. */
    private const val WARM_FRAMES = 3
    private const val WARM_FRAME_NS = 25_000_000L
    private const val WARM_MAX_NS = 500_000_000L

    /**
     * The splash time moves on by the frame time but never by more than this per frame: when a frame is late (other
     * start-up work on a slow phone), the picture goes on from where it was instead of skipping a piece.
     */
    private const val MAX_STEP_MS = 34f

    private val Decelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** The bars' rise: decelerating with a small overshoot (about 6 %) before they settle, like a level meter. */
    private val Rise = CubicBezierEasing(0.3f, 1.45f, 0.55f, 1f)
    private val Accelerate = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    /**
     * Shows the splash until it has completely finished and only then shows [content] (owner: the splash must end
     * before the page appears). While the mark animates nothing composes underneath, so the animation stays smooth;
     * data that the first page needs is fetched in the background meanwhile (MainActivity starts it). The page is built
     * during the still hold before the fade, drawn invisibly, and shown at once when the splash has gone, instead of
     * being built only after the fade.
     */
    @Composable
    fun Gate(content: @Composable () -> Unit) {
        val played0 = remember { played }
        var done by remember {
            if (played) gone = true
            mutableStateOf(played)
        }
        var build by remember { mutableStateOf(played) }
        if (build) {
            // the window's own constraints (fixed) pass on to the page, as when it was the root's child
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (done) 1f else 0f }, propagateMinConstraints = true) { content() }
        }
        if (done && !played0) {
            LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos {}
                val ms = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
                android.util.Log.i("ValoraPerf", "page shown $ms ms after process start")
            }
        }
        if (!done) {
            Overlay(
                onHold = { build = true },
                onFinished = {
                    done = true
                    gone = true
                },
            )
        }
    }

    @Composable
    fun Overlay(onHold: () -> Unit = {}, onFinished: () -> Unit = {}) {
        var visible by remember { mutableStateOf(!played) }
        if (!visible) return
        val context = LocalContext.current
        val animScale = remember { animatorScale(context) }
        val still = animScale == 0f
        // Start immediately on frame 1 (no 500ms blank warm-up screen)
        val clock = remember { mutableFloatStateOf(if (still) MOTION_END else 0f) }
        val exit = remember { Animatable(0f) }
        var warm by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            played = true
            if (!still) {
                var last = withFrameNanos { it }
                while (clock.floatValue < MOTION_END) {
                    val now = withFrameNanos { it }
                    val step = ((now - last) / 1_000_000f).coerceAtMost(MAX_STEP_MS) / animScale
                    clock.floatValue = (clock.floatValue + step).coerceAtMost(MOTION_END)
                    last = now
                }
            }
            onHold()
            if (still) {
                delay(STILL_MS)
            } else {
                delay((HOLD_MS * animScale).toLong())
                exit.animateTo(1f, tween(EXIT_MS, easing = Accelerate))
            }
            visible = false
            onFinished()
        }
        val time = remember(clock) { { clock.floatValue } }
        // the start window's colour and day/night, not the app's theme: the hand-over from it must not change colour
        val background = Color.Black
        val ink = colorResource(R.color.accent)
        val dark = isSystemInDarkTheme()
        // white on dark, dark ink on light
        val look = remember(dark) { ValoraMark.forPage(dark) }
        // the warm-up draws the same shapes in the background colour
        val hidden = remember(background) { ValoraMark.Look(background) }
        val markInk = if (warm) background else ink
        val family = remember { fontFamilyOf(AppFont.DEFAULT) }
        val wordStyle = remember(family) { TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.6).sp) }
        val tagStyle = remember(family) { TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.46.em) }
        Box(
            Modifier
                .fillMaxSize()
                .background(background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            contentAlignment = Alignment.Center,
        ) {
            // the fade is a layer over the whole screen (the column is centred, so the lift still grows from its middle)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val e = exit.value
                    alpha = 1f - e
                    scaleX = 1f + 0.035f * e
                    scaleY = 1f + 0.035f * e
                },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val logoPainter = painterResource(R.drawable.ic_launcher_valora_fg)
                    Box(
                        modifier = Modifier
                            .size(132.dp)
                            .drawBehind {
                                if (!warm) {
                                    val t = time()
                                    // Soft glow blooms once the "V" finishes being written (~640ms)
                                    val bloom = Decelerate.transform(step(t, 600f, 340f))
                                    val settle = 1f - 0.28f * step(t, 920f, 360f)
                                    val a = (0.28f * bloom * settle).coerceIn(0f, 1f)
                                    if (a > 0.005f) {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(Color.White.copy(alpha = a), Color.Transparent),
                                                center = center,
                                                radius = size.minDimension * (0.42f + 0.24f * bloom),
                                            ),
                                            radius = size.minDimension * 0.68f,
                                            center = center,
                                        )
                                    }
                                    // Traveling luminous pen-tip glint following the "V" stroke
                                    val p1 = Decelerate.transform(step(t, 0f, 350f))
                                    val p2 = Decelerate.transform(step(t, 330f, 350f))
                                    val tipAlpha = (step(t, 0f, 60f) * (1f - step(t, 640f, 120f))).coerceIn(0f, 1f)
                                    if (tipAlpha > 0.01f) {
                                        val w = size.width
                                        val h = size.height
                                        val tip = if (t < 340f) {
                                            Offset(
                                                x = w * (0.27f + (0.50f - 0.27f) * p1),
                                                y = h * (0.23f + (0.76f - 0.23f) * p1),
                                            )
                                        } else {
                                            Offset(
                                                x = w * (0.50f + (0.73f - 0.50f) * p2),
                                                y = h * (0.76f + (0.23f - 0.76f) * p2),
                                            )
                                        }
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(Color.White.copy(alpha = 0.72f * tipAlpha), Color.Transparent),
                                                center = tip,
                                                radius = w * 0.14f,
                                            ),
                                            radius = w * 0.14f,
                                            center = tip,
                                        )
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Goresan 1 (kiri-atas turun ke bawah): mengungkap lengan kiri V dari atas ke bawah
                        Image(
                            painter = logoPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(116.dp)
                                .graphicsLayer {
                                    scaleX = 1.18f
                                    scaleY = 1.18f
                                    alpha = if (warm) 0f else (1f - step(t = time(), start = 690f, duration = 70f)).coerceIn(0f, 1f)
                                }
                                .drawWithContent {
                                    val p1 = Decelerate.transform(step(time(), 0f, 350f))
                                    if (p1 > 0.001f) {
                                        val revealY = size.height * (0.14f + 0.76f * p1)
                                        clipRect(left = 0f, top = 0f, right = size.width * 0.515f, bottom = revealY) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                },
                        )
                        // Goresan 2 (dari ujung bawah naik ke kanan-atas): mengungkap lengan kanan V dari bawah ke atas
                        Image(
                            painter = logoPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(116.dp)
                                .graphicsLayer {
                                    scaleX = 1.18f
                                    scaleY = 1.18f
                                    alpha = if (warm) 0f else (1f - step(t = time(), start = 690f, duration = 70f)).coerceIn(0f, 1f)
                                }
                                .drawWithContent {
                                    val p2 = Decelerate.transform(step(time(), 330f, 350f))
                                    if (p2 > 0.001f) {
                                        val revealTop = size.height * (0.90f - 0.76f * p2)
                                        clipRect(left = size.width * 0.485f, top = revealTop, right = size.width, bottom = size.height) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                },
                        )
                        // Logo V utuh: mengunci mulus tepat setelah goresan selesai tanpa garis sambungan
                        Image(
                            painter = logoPainter,
                            contentDescription = "Valora",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(116.dp)
                                .graphicsLayer {
                                    if (warm) {
                                        alpha = 0f
                                    } else {
                                        val t = time()
                                        val finishIn = step(t, 650f, 80f)
                                        val finishPulse = 1f + 0.045f * kotlin.math.sin(step(t, 660f, 320f) * Math.PI.toFloat())
                                        scaleX = 1.18f * finishPulse
                                        scaleY = 1.18f * finishPulse
                                        alpha = finishIn.coerceIn(0f, 1f)
                                    }
                                },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Letters("VALORA", wordStyle.copy(fontSize = 24.sp, letterSpacing = 2.4.sp), if (warm) background else Color.White, time, start = 640f, stagger = 34f, duration = 320f, rise = 12f, spread = 0f)
                    Spacer(Modifier.height(4.dp))
                    Letters("Music", tagStyle.copy(fontSize = 12.sp, letterSpacing = 1.0.sp), (if (warm) background else Color.White).copy(alpha = 0.55f), time, start = 860f, stagger = 0f, duration = 300f, rise = 6f, spread = 0f)
                }
            }
        }
    }

    /** 0 to 1: how far [t] is into the step that starts at [start] and lasts [duration]. */
    private fun step(t: Float, start: Float, duration: Float): Float = ((t - start) / duration).coerceIn(0f, 1f)

    /**
     * The mark ([ValoraMark]) filling the box, at the splash time [time]: the arc draws in from its top to both ends
     * (its flat ends follow), the bars rise one after the other with a small bounce.
     */
    private fun Modifier.mark(time: () -> Float, look: ValoraMark.Look): Modifier =
        drawBehind {
            val t = time()
            val bars = FloatArray(3) { i -> Rise.transform(step(t, 140f + 70f * i, 520f)) }
            drawValoraMark(
                look,
                scale = size.height / ValoraMark.BOX_H,
                arc = Decelerate.transform(step(t, 0f, 520f)),
                bars = bars,
            )
        }

    /**
     * [text] as one layer per letter, each placed where the whole line's layout puts it (kerning and spacing kept),
     * rising by [rise] dp and fading in, [stagger] ms after the one before; [spread] dp of extra spacing per letter closes
     * in at the same time.
     */
    @Composable
    private fun Letters(text: String, style: TextStyle, color: Color, time: () -> Float, start: Float, stagger: Float, duration: Float, rise: Float, spread: Float) {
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
                    modifier =
                        Modifier.graphicsLayer {
                            val p = step(time(), start + i * stagger, duration)
                            val e = Decelerate.transform(p)
                            translationX = xs[i] + (i - centre) * spreadPx * (1f - e)
                            translationY = (1f - e) * risePx
                            alpha = (p / 0.7f).coerceAtMost(1f)
                        },
                )
            }
        }
    }

    /** The system's animator duration scale (developer options, or "Remove animations"); 0 = no animations. */
    private fun animatorScale(context: Context): Float =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
}
