package com.valora.music.feature.appearance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.music.core.settings.Prefs
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.ui.components.AuSlider
import com.valora.music.ui.components.Toasts
import com.valora.music.ui.components.Ts
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.settings.RefIconBadge
import com.valora.music.ui.settings.SettingsSection
import com.valora.music.ui.theme.Au
import com.valora.music.ui.theme.CoverColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** True while a custom app background (Image or Abstract) is active so pages & cards become translucent. */
val LocalAppBackgroundActive = compositionLocalOf { false }

@Immutable
data class AppBackgroundState(
    val mode: AppBgMode = AppBgMode.SOLID,
    val imagePath: String = "",
    val imageVersion: Int = 0,
    val darkness: Int = 50,
    val opacity: Int = 100,
    val blur: Int = 0,
    val abstractStyle: AbstractBgStyle = AbstractBgStyle.BLOBS,
    val abstractColor: Int = 0,
) {
    val isCustomActive: Boolean
        get() = when (mode) {
            AppBgMode.SOLID -> false
            AppBgMode.IMAGE -> imagePath.isNotBlank()
            AppBgMode.ABSTRACT -> true
        }
}

/**
 * Per-account app background store.
 * Every VALORA username gets its own isolated SharedPreferences file and background image file so
 * switching from User A to User B never leaks User A's background.
 */
object AppBackgroundStore {
    private const val PREF_PREFIX = "valora_app_bg_v1_"
    private const val KEY_MODE = "mode"
    private const val KEY_IMAGE_PATH = "image_path"
    private const val KEY_IMAGE_VER = "image_ver"
    private const val KEY_DARKNESS = "darkness"
    private const val KEY_OPACITY = "opacity"
    private const val KEY_BLUR = "blur"
    private const val KEY_ABSTRACT_STYLE = "abstract_style"
    private const val KEY_ABSTRACT_COLOR = "abstract_color"

    private var loadedUserKey: String? = null

    var state by mutableStateOf(AppBackgroundState())
        private set

    fun userKeyFor(username: String?): String {
        val clean = username?.trim()?.lowercase()?.replace(Regex("[^a-z0-9._]"), "_").orEmpty()
        return if (clean.isEmpty()) "guest" else "u_$clean"
    }

    private fun currentUserKey(): String = userKeyFor(LocalAuthManager.currentUser?.username)

    @Synchronized
    fun reloadForUser(context: Context, username: String?) {
        val appCtx = context.applicationContext
        val key = userKeyFor(username)
        if (loadedUserKey == key) return
        val sp = appCtx.getSharedPreferences(PREF_PREFIX + key, Context.MODE_PRIVATE)
        val modeName = sp.getString(KEY_MODE, AppBgMode.SOLID.name)
        val mode = AppBgMode.entries.firstOrNull { it.name == modeName } ?: AppBgMode.SOLID
        val rawPath = sp.getString(KEY_IMAGE_PATH, "").orEmpty()
        val validPath = if (rawPath.isNotBlank() && File(rawPath).exists()) rawPath else ""
        val styleName = sp.getString(KEY_ABSTRACT_STYLE, AbstractBgStyle.BLOBS.name)
        val abstractStyle = AbstractBgStyle.entries.firstOrNull { it.name == styleName } ?: AbstractBgStyle.BLOBS
        state = AppBackgroundState(
            mode = mode,
            imagePath = validPath,
            imageVersion = sp.getInt(KEY_IMAGE_VER, 0),
            darkness = sp.getInt(KEY_DARKNESS, 50).coerceIn(0, 100),
            opacity = sp.getInt(KEY_OPACITY, 100).coerceIn(0, 100),
            blur = sp.getInt(KEY_BLUR, 0).coerceIn(0, 100),
            abstractStyle = abstractStyle,
            abstractColor = sp.getInt(KEY_ABSTRACT_COLOR, 0).coerceIn(0, 7),
        )
        loadedUserKey = key
    }

    @Synchronized
    fun clearActiveInMemory() {
        loadedUserKey = null
        state = AppBackgroundState()
    }

    @Synchronized
    private fun update(context: Context, transform: (AppBackgroundState) -> AppBackgroundState) {
        val username = LocalAuthManager.currentUser?.username
        val key = userKeyFor(username)
        if (loadedUserKey != key) {
            reloadForUser(context, username)
        }
        val next = transform(state)
        state = next
        val sp = context.applicationContext.getSharedPreferences(PREF_PREFIX + key, Context.MODE_PRIVATE)
        sp.edit()
            .putString(KEY_MODE, next.mode.name)
            .putString(KEY_IMAGE_PATH, next.imagePath)
            .putInt(KEY_IMAGE_VER, next.imageVersion)
            .putInt(KEY_DARKNESS, next.darkness)
            .putInt(KEY_OPACITY, next.opacity)
            .putInt(KEY_BLUR, next.blur)
            .putString(KEY_ABSTRACT_STYLE, next.abstractStyle.name)
            .putInt(KEY_ABSTRACT_COLOR, next.abstractColor)
            .apply()
    }

    fun setMode(context: Context, mode: AppBgMode) = update(context) { it.copy(mode = mode) }
    fun setImage(context: Context, path: String) = update(context) {
        it.copy(mode = AppBgMode.IMAGE, imagePath = path, imageVersion = it.imageVersion + 1)
    }
    fun setDarkness(context: Context, value: Int) = update(context) { it.copy(darkness = value.coerceIn(0, 100)) }
    fun setOpacity(context: Context, value: Int) = update(context) { it.copy(opacity = value.coerceIn(0, 100)) }
    fun setBlur(context: Context, value: Int) = update(context) { it.copy(blur = value.coerceIn(0, 100)) }
    fun setAbstractStyle(context: Context, style: AbstractBgStyle) = update(context) { it.copy(abstractStyle = style) }
    fun setAbstractColor(context: Context, colorIndex: Int) = update(context) { it.copy(abstractColor = colorIndex.coerceIn(0, 7)) }
}

private val AbstractSwatches = listOf(
    Color.Unspecified,      // 0: Otomatis (dynamic / rainbow)
    Color(0xFFE86A33),      // 1: Oranye / Coral
    Color(0xFFF5B727),      // 2: Emas / Amber
    Color(0xFF34D399),      // 3: Hijau / Emerald
    Color(0xFF38BDF8),      // 4: Biru / Cyan
    Color(0xFFA855F7),      // 5: Ungu / Violet
    Color(0xFFEC4899),      // 6: Pink / Magenta
    Color(0xFFE5E7EB),      // 7: Putih / Silver
)

private val GalleryPhotoIcon: ImageVector by lazy {
    val stroke = SolidColor(Color.White)
    ImageVector.Builder(
        name = "RefGalleryPhoto",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = stroke,
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5f, 4f)
            horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 6f)
            verticalLineTo(18f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 20f)
            horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 18f)
            verticalLineTo(6f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 4f)
            close()
            // Mountain silhouette
            moveTo(3.5f, 16.5f)
            lineTo(8.5f, 11.5f)
            lineTo(13f, 16f)
            lineTo(16f, 13f)
            lineTo(20.5f, 17.5f)
            // Sun dot
            moveTo(15.5f, 8.5f)
            arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.49f, 8.5f)
        }
    }.build()
}

// =================================================================================================
// LIVE APP-WIDE BACKGROUND LAYER (rendered behind PageHost in AppRoot)
// =================================================================================================
@Composable
fun AppBackgroundLayer(
    @Suppress("UNUSED_PARAMETER") prefs: Prefs,
    powerSave: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bgState = AppBackgroundStore.state
    if (bgState.mode == AppBgMode.SOLID) return

    val c = Au.colors
    val opacity = (bgState.opacity / 100f).coerceIn(0f, 1f)
    val darkness = (bgState.darkness / 100f).coerceIn(0f, 0.96f)

    Box(modifier = modifier.fillMaxSize()) {
        when (bgState.mode) {
            AppBgMode.IMAGE -> {
                AppImageBackground(
                    path = bgState.imagePath,
                    version = bgState.imageVersion,
                    opacity = opacity,
                    blurPct = bgState.blur,
                )
            }
            AppBgMode.ABSTRACT -> {
                AppAbstractBackground(
                    style = bgState.abstractStyle,
                    colorIndex = bgState.abstractColor,
                    opacity = opacity,
                    animate = !powerSave,
                )
            }
            AppBgMode.SOLID -> Unit
        }

        // Darkness overlay blending background with theme color so text remains legible
        if (darkness > 0.005f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(c.background.copy(alpha = darkness)),
            )
        }
    }
}

@Composable
private fun AppImageBackground(
    path: String,
    version: Int,
    opacity: Float,
    blurPct: Int,
) {
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val useDownsampleBlur = Build.VERSION.SDK_INT < 31 && blurPct > 0

    LaunchedEffect(path, version, if (useDownsampleBlur) blurPct / 10 else 0) {
        bitmap = withContext(Dispatchers.IO) {
            if (path.isBlank()) return@withContext null
            val file = File(path)
            if (!file.exists()) return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val maxDim = if (useDownsampleBlur) (240 - (blurPct * 1.9f).toInt()).coerceAtLeast(36) else 1440
                var sample = 1
                while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
                val finalBmp = if (useDownsampleBlur) fastBlurDownscale(raw, blurPct) else raw
                finalBmp.asImageBitmap()
            }.getOrNull()
        }
    }

    val bmp = bitmap ?: return
    val blurDp = if (Build.VERSION.SDK_INT >= 31 && blurPct > 0) (blurPct / 100f * 26f).dp else 0.dp
    Image(
        bitmap = bmp,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier)
            .graphicsLayer { alpha = opacity },
    )
}

private fun fastBlurDownscale(src: Bitmap, blurPct: Int): Bitmap {
    val factor = (1f - (blurPct / 100f) * 0.88f).coerceIn(0.08f, 1f)
    val w = (src.width * factor).toInt().coerceAtLeast(16)
    val h = (src.height * factor).toInt().coerceAtLeast(16)
    return Bitmap.createScaledBitmap(src, w, h, true)
}

@Composable
private fun AppAbstractBackground(
    style: AbstractBgStyle,
    colorIndex: Int,
    opacity: Float,
    animate: Boolean,
) {
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "appBgAbstract")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        p
    } else {
        0.7f
    }

    val cover = CoverColor.current
    val palette = remember(colorIndex, cover) {
        val base = when {
            colorIndex <= 0 -> cover ?: Color(0xFFE86A33)
            colorIndex in AbstractSwatches.indices -> AbstractSwatches[colorIndex]
            else -> Color(0xFFE86A33)
        }
        val secondary = when (colorIndex) {
            0 -> Color(0xFF7C3AED)
            1 -> Color(0xFFF59E0B)
            2 -> Color(0xFFEA580C)
            3 -> Color(0xFF0EA5E9)
            4 -> Color(0xFF6366F1)
            5 -> Color(0xFFEC4899)
            6 -> Color(0xFF8B5CF6)
            else -> Color(0xFF94A3B8)
        }
        val tertiary = when (colorIndex) {
            0 -> Color(0xFF0EA5E9)
            else -> base.copy(
                red = (base.red * 0.7f + 0.15f).coerceIn(0f, 1f),
                green = (base.green * 0.85f + 0.1f).coerceIn(0f, 1f),
                blue = (base.blue * 0.9f + 0.1f).coerceIn(0f, 1f),
            )
        }
        Triple(base, secondary, tertiary)
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = opacity },
    ) {
        val (c1, c2, c3) = palette
        when (style) {
            AbstractBgStyle.BLOBS -> drawBlobs(c1, c2, c3, phase)
            AbstractBgStyle.RIBBONS -> drawRibbons(c1, c2, c3, phase)
            AbstractBgStyle.RINGS -> drawRings(c1, c2, phase)
            AbstractBgStyle.WAVES -> drawWaves(c1, c2, c3, phase)
            AbstractBgStyle.DOTS -> drawDots(c1, c2, phase)
            AbstractBgStyle.MIST -> drawMist(c1, c2, c3, phase)
        }
    }
}

private fun DrawScope.drawBlobs(c1: Color, c2: Color, c3: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val blobs = listOf(
        Triple(Offset(w * (0.22f + 0.10f * cos(phase)), h * (0.18f + 0.06f * sin(phase))), w * 0.65f, c1.copy(alpha = 0.65f)),
        Triple(Offset(w * (0.80f + 0.08f * sin(phase)), h * (0.28f + 0.08f * cos(phase))), w * 0.60f, c2.copy(alpha = 0.55f)),
        Triple(Offset(w * (0.35f + 0.12f * sin(phase + 1.5f)), h * (0.68f + 0.07f * cos(phase))), w * 0.72f, c3.copy(alpha = 0.45f)),
        Triple(Offset(w * (0.78f + 0.09f * cos(phase + 2f)), h * (0.82f + 0.06f * sin(phase))), w * 0.55f, c1.copy(alpha = 0.50f)),
    )
    blobs.forEach { (center, radius, color) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color, color.copy(alpha = color.alpha * 0.35f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}

private fun DrawScope.drawRibbons(c1: Color, c2: Color, c3: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val colors = listOf(c1, c2, c3)
    for (i in 0..2) {
        val offset = i * 0.24f
        val shift = sin(phase + i * 1.4f) * h * 0.06f
        val path = Path().apply {
            moveTo(-w * 0.1f, h * (0.15f + offset) + shift)
            cubicTo(
                w * 0.32f, h * (0.04f + offset) - shift,
                w * 0.68f, h * (0.34f + offset) + shift,
                w * 1.1f, h * (0.18f + offset) - shift,
            )
            lineTo(w * 1.1f, h * (0.36f + offset) - shift)
            cubicTo(
                w * 0.68f, h * (0.50f + offset) + shift,
                w * 0.32f, h * (0.20f + offset) - shift,
                -w * 0.1f, h * (0.33f + offset) + shift,
            )
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    colors[i].copy(alpha = 0.08f),
                    colors[i].copy(alpha = 0.45f),
                    colors[(i + 1) % 3].copy(alpha = 0.38f),
                    Color.Transparent,
                ),
                start = Offset(0f, h * offset),
                end = Offset(w, h * (offset + 0.4f)),
            ),
        )
    }
}

private fun DrawScope.drawRings(c1: Color, c2: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val center1 = Offset(w * (0.52f + 0.06f * cos(phase)), h * (0.32f + 0.04f * sin(phase)))
    val center2 = Offset(w * (0.45f - 0.05f * sin(phase)), h * (0.72f + 0.04f * cos(phase)))
    for (i in 1..6) {
        val pulse = sin(phase + i * 0.5f) * 14f
        val r = w * 0.12f * i + pulse
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(c1.copy(alpha = 0.45f), c2.copy(alpha = 0.18f), c1.copy(alpha = 0.45f)),
                center = center1,
            ),
            radius = r.coerceAtLeast(10f),
            center = center1,
            style = Stroke(width = 3.dp.toPx()),
        )
    }
    for (i in 1..4) {
        val r = w * 0.14f * i - sin(phase + i) * 10f
        drawCircle(
            color = c2.copy(alpha = 0.22f),
            radius = r.coerceAtLeast(10f),
            center = center2,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

private fun DrawScope.drawWaves(c1: Color, c2: Color, c3: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val colors = listOf(c1, c2, c3, c1)
    for (layer in 0..3) {
        val baseY = h * (0.20f + layer * 0.20f)
        val amp = h * (0.045f + layer * 0.008f)
        val freq = 2.2f + layer * 0.4f
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            val steps = 28
            for (s in 0..steps) {
                val x = w * s / steps
                val angle = (s.toFloat() / steps) * PI.toFloat() * freq + phase + layer * 1.1f
                val y = baseY + sin(angle) * amp
                lineTo(x, y)
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(colors[layer].copy(alpha = 0.34f), Color.Transparent),
                startY = baseY - amp,
                endY = baseY + h * 0.32f,
            ),
        )
    }
}

private fun DrawScope.drawDots(c1: Color, c2: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val spacing = 34.dp.toPx()
    val cols = (w / spacing).toInt() + 2
    val rows = (h / spacing).toInt() + 2
    val maxRadius = 7.5.dp.toPx()

    for (r in 0..rows) {
        for (col in 0..cols) {
            val x = col * spacing + (if (r % 2 == 1) spacing * 0.5f else 0f)
            val y = r * spacing
            val wave = (sin(col * 0.45f + r * 0.35f + phase) + 1f) * 0.5f
            val radius = maxRadius * (0.35f + 0.65f * wave)
            val dotColor = if ((r + col) % 3 == 0) c2 else c1
            drawCircle(
                color = dotColor.copy(alpha = 0.14f + 0.42f * wave),
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}

private fun DrawScope.drawMist(c1: Color, c2: Color, c3: Color, phase: Float) {
    val w = size.width
    val h = size.height
    val plumes = listOf(
        Triple(Offset(w * (0.25f + 0.14f * sin(phase)), h * 0.22f), w * 0.95f, c1.copy(alpha = 0.40f)),
        Triple(Offset(w * (0.78f - 0.12f * cos(phase)), h * 0.48f), w * 1.05f, c2.copy(alpha = 0.34f)),
        Triple(Offset(w * (0.40f + 0.10f * cos(phase + 1f)), h * 0.78f), w * 0.90f, c3.copy(alpha = 0.32f)),
    )
    plumes.forEach { (center, radius, col) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(col, col.copy(alpha = col.alpha * 0.4f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}

// =================================================================================================
// SETTINGS SECTION: "| Latar belakang" (placed directly below "| Tema" in Tampilan & animasi)
// =================================================================================================
@Composable
fun AppBackgroundSettingsSection(@Suppress("UNUSED_PARAMETER") prefs: Prefs) {
    val c = Au.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeUsername = LocalAuthManager.currentUser?.username

    LaunchedEffect(activeUsername) {
        AppBackgroundStore.reloadForUser(ctx, activeUsername)
    }

    val bgState = AppBackgroundStore.state
    val mode = bgState.mode
    val imagePath = bgState.imagePath
    val imageVer = bgState.imageVersion
    val darkness = bgState.darkness
    val opacity = bgState.opacity
    val blur = bgState.blur
    val abstractStyle = bgState.abstractStyle
    val abstractColor = bgState.abstractColor

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val saved = copyUriToInternalBg(ctx, uri, activeUsername)
                if (saved != null) {
                    AppBackgroundStore.setImage(ctx, saved)
                } else {
                    Toasts.show("Gagal memuat gambar", failure = true)
                }
            }
        }
    }

    SettingsSection("Latar belakang") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Label + 3-way segmented pill: Polos | Gambar | Abstrak
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Latar aplikasi",
                    style = Au.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = c.muted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        AppBgMode.SOLID to "Polos",
                        AppBgMode.IMAGE to "Gambar",
                        AppBgMode.ABSTRACT to "Abstrak",
                    ).forEach { (option, label) ->
                        val selected = mode == option
                        val interactions = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(if (selected) c.text else Color.Transparent)
                                .clickable(interactions, null) { AppBackgroundStore.setMode(ctx, option) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = Ts.rowTitleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) c.background else c.muted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Mode: Gambar
            AnimatedVisibility(
                visible = mode == AppBgMode.IMAGE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val hasImg = imagePath.isNotBlank() && remember(imagePath, imageVer) { File(imagePath).exists() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RefIconBadge(icon = GalleryPhotoIcon, contentDescription = "Galeri")
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (hasImg) "Ganti gambar" else "Pilih gambar",
                                style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                color = c.text,
                            )
                            Text(
                                text = "Dari galeri",
                                style = Au.type.caption.copy(fontSize = 12.sp),
                                color = c.muted,
                            )
                        }
                        Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                    }

                    BgPercentSlider(
                        label = "Kegelapan",
                        value = darkness,
                        onValueChange = { AppBackgroundStore.setDarkness(ctx, it) },
                    )
                    BgPercentSlider(
                        label = "Kepekatan gambar",
                        value = opacity,
                        onValueChange = { AppBackgroundStore.setOpacity(ctx, it) },
                    )
                    BgPercentSlider(
                        label = "Keburaman",
                        value = blur,
                        onValueChange = { AppBackgroundStore.setBlur(ctx, it) },
                    )
                    Text(
                        text = "Kegelapan memudarkan latar dengan warna tema supaya teks tetap terbaca.",
                        style = Au.type.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = c.muted,
                    )
                }
            }

            // Mode: Abstrak
            AnimatedVisibility(
                visible = mode == AppBgMode.ABSTRACT,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // 6 pattern pill chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AbstractBgStyle.entries.forEach { st ->
                            val selected = abstractStyle == st
                            val interactions = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) c.text else Color.White.copy(alpha = 0.06f))
                                    .border(
                                        1.dp,
                                        if (selected) c.text else Color.White.copy(alpha = 0.12f),
                                        CircleShape,
                                    )
                                    .clickable(interactions, null) { AppBackgroundStore.setAbstractStyle(ctx, st) }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = st.label,
                                    style = Ts.rowTitleSmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) c.background else c.text,
                                )
                            }
                        }
                    }

                    // 8 circular color swatches (0 = rainbow auto, 1..7 = solid accents)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AbstractSwatches.forEachIndexed { idx, swatchColor ->
                            val selected = abstractColor == idx
                            val interactions = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, c.text, CircleShape)
                                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                                    )
                                    .padding(if (selected) 3.dp else 0.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (idx == 0) {
                                            Modifier.background(
                                                Brush.sweepGradient(
                                                    listOf(
                                                        Color(0xFFFF5E62),
                                                        Color(0xFFFFB75E),
                                                        Color(0xFF34D399),
                                                        Color(0xFF38BDF8),
                                                        Color(0xFFA855F7),
                                                        Color(0xFFFF5E62),
                                                    ),
                                                ),
                                            )
                                        } else {
                                            Modifier.background(swatchColor)
                                        },
                                    )
                                    .clickable(interactions, null) { AppBackgroundStore.setAbstractColor(ctx, idx) },
                            )
                        }
                    }

                    BgPercentSlider(
                        label = "Kegelapan",
                        value = darkness,
                        onValueChange = { AppBackgroundStore.setDarkness(ctx, it) },
                    )
                    BgPercentSlider(
                        label = "Kepekatan gambar",
                        value = opacity,
                        onValueChange = { AppBackgroundStore.setOpacity(ctx, it) },
                    )
                    Text(
                        text = "Kegelapan memudarkan latar dengan warna tema supaya teks tetap terbaca.",
                        style = Au.type.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = c.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun BgPercentSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    val c = Au.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = Au.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = c.text,
            )
            Text(
                text = "$value%",
                style = Au.type.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = c.muted,
            )
        }
        AuSlider(
            value = value / 100f,
            onValueChange = { onValueChange((it * 100f).roundToInt().coerceIn(0, 100)) },
            activeColor = c.text,
            inactiveColor = Color.White.copy(alpha = 0.14f),
        )
    }
}

private suspend fun copyUriToInternalBg(context: Context, uri: Uri, username: String?): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "valora_app_bgs").apply { mkdirs() }
            val userKey = AppBackgroundStore.userKeyFor(username)
            val dest = File(dir, "bg_${userKey}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            dest.absolutePath
        }.getOrNull()
    }
