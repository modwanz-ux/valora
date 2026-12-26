package com.valora.music.feature.you

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.valora.music.ui.components.Ts
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class BannerAspectRatio(val id: String, val label: String, val ratio: Float?) {
    FULL("full", "Penuh", null),
    R9_16("9:16", "9 : 16", 9f / 16f),
    R16_9("16:9", "16 : 9", 16f / 9f),
    R1_1("1:1", "1 : 1", 1f),
    R4_5("4:5", "4 : 5", 4f / 5f);

    companion object {
        fun fromId(id: String?): BannerAspectRatio =
            entries.firstOrNull { it.id == id } ?: FULL
    }
}

/**
 * Interactive pinch-to-zoom & drag-to-pan crop dialog for Profile Avatar (1:1 circle)
 * and Profile Banner/Sampul (Penuh, 9:16, 16:9, 1:1, 4:5).
 */
@Composable
fun ValoraImageCropDialog(
    uri: Uri,
    isAvatar: Boolean,
    initialAspectRatio: BannerAspectRatio = BannerAspectRatio.FULL,
    onDismiss: () -> Unit,
    onConfirm: (jpegBytes: ByteArray, chosenRatio: BannerAspectRatio) -> Unit,
) {
    val ctx = LocalContext.current
    val c = Au.colors
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    var selectedRatio by remember(uri, isAvatar, initialAspectRatio) {
        mutableStateOf(if (isAvatar) BannerAspectRatio.R1_1 else initialAspectRatio)
    }

    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(uri) {
        loadFailed = false
        val bmp = withContext(Dispatchers.IO) { decodeOrientedBitmap(ctx, uri, maxDim = 2048) }
        if (bmp != null) {
            sourceBitmap = bmp
        } else {
            loadFailed = true
        }
    }

    LaunchedEffect(selectedRatio) {
        zoom = 1f
        offsetX = 0f
        offsetY = 0f
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0D))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(enabled = !saving, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AuIcons.Close, contentDescription = "Batal", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (isAvatar) "Potong Foto Profil" else "Potong Sampul Profil",
                        style = Ts.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = "Cubit untuk zoom · Geser untuk atur posisi",
                        style = Ts.caption.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(enabled = !saving) {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("Reset", style = Ts.caption.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                }
            }

            // Crop Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val viewW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val viewH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val bmp = sourceBitmap

                when {
                    loadFailed -> {
                        Text("Gagal memuat gambar", style = Ts.rowTitleSmall, color = Color.White.copy(alpha = 0.7f))
                    }
                    bmp == null -> {
                        CircularProgressIndicator(color = c.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                    }
                    else -> {
                        val bmpW = bmp.width.toFloat().coerceAtLeast(1f)
                        val bmpH = bmp.height.toFloat().coerceAtLeast(1f)
                        val bmpRatio = bmpW / bmpH
                        val targetRatio = if (isAvatar) 1f else (selectedRatio.ratio ?: bmpRatio)

                        // Compute centered crop frame inside viewport with comfortable margin
                        val pad = with(density) { 16.dp.toPx() }
                        val availW = (viewW - pad * 2f).coerceAtLeast(64f)
                        val availH = (viewH - pad * 2f).coerceAtLeast(64f)
                        val cropW: Float
                        val cropH: Float
                        if (availW / availH > targetRatio) {
                            cropH = availH
                            cropW = cropH * targetRatio
                        } else {
                            cropW = availW
                            cropH = cropW / targetRatio
                        }

                        // Base displayed image dimensions at zoom=1f so image ALWAYS covers the crop frame completely
                        val baseScale = max(cropW / bmpW, cropH / bmpH)
                        val baseDispW = bmpW * baseScale
                        val baseDispH = bmpH * baseScale

                        fun clampOffsets(rawX: Float, rawY: Float, curZoom: Float): Pair<Float, Float> {
                            val maxX = ((baseDispW * curZoom - cropW) / 2f).coerceAtLeast(0f)
                            val maxY = ((baseDispH * curZoom - cropH) / 2f).coerceAtLeast(0f)
                            return rawX.coerceIn(-maxX, maxX) to rawY.coerceIn(-maxY, maxY)
                        }

                        val imgBitmap = remember(bmp) { bmp.asImageBitmap() }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(bmp, targetRatio, cropW, cropH) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        val nextZoom = (zoom * gestureZoom).coerceIn(1f, 5f)
                                        val (cx, cy) = clampOffsets(offsetX + pan.x, offsetY + pan.y, nextZoom)
                                        zoom = nextZoom
                                        offsetX = cx
                                        offsetY = cy
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = imgBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .size(
                                        width = with(density) { baseDispW.toDp() },
                                        height = with(density) { baseDispH.toDp() },
                                    )
                                    .graphicsLayer {
                                        scaleX = zoom
                                        scaleY = zoom
                                        translationX = offsetX
                                        translationY = offsetY
                                    },
                            )

                            // Scrim + crop frame + rule-of-thirds overlay
                            val frameBorderColor = c.accent
                            Canvas(Modifier.fillMaxSize()) {
                                val left = (size.width - cropW) / 2f
                                val top = (size.height - cropH) / 2f
                                val rect = Rect(left, top, left + cropW, top + cropH)

                                val scrimPath = Path().apply {
                                    fillType = PathFillType.EvenOdd
                                    addRect(Rect(Offset.Zero, size))
                                    if (isAvatar) {
                                        addOval(rect)
                                    } else {
                                        addRoundRect(RoundRect(rect, CornerRadius(14.dp.toPx(), 14.dp.toPx())))
                                    }
                                }
                                drawPath(scrimPath, color = Color.Black.copy(alpha = 0.64f))

                                // Rule of thirds lines
                                val gridColor = Color.White.copy(alpha = 0.25f)
                                for (i in 1..2) {
                                    val x = left + cropW * (i / 3f)
                                    val y = top + cropH * (i / 3f)
                                    drawLine(gridColor, Offset(x, top), Offset(x, top + cropH), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(left, y), Offset(left + cropW, y), strokeWidth = 1f)
                                }

                                // Frame outline
                                if (isAvatar) {
                                    drawOval(
                                        color = frameBorderColor,
                                        topLeft = Offset(left, top),
                                        size = Size(cropW, cropH),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                } else {
                                    drawRoundRect(
                                        color = frameBorderColor,
                                        topLeft = Offset(left, top),
                                        size = Size(cropW, cropH),
                                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                }
                            }
                        }

                        // Save trigger callback stored cleanly via outer button below
                        // We attach the crop parameters into a holder remembered for this frame
                        CropActionHolder.current = {
                            if (!saving) {
                                saving = true
                                scope.launch {
                                    val bytes = withContext(Dispatchers.IO) {
                                        cropBitmapToJpeg(
                                            src = bmp,
                                            baseDispW = baseDispW,
                                            baseDispH = baseDispH,
                                            cropW = cropW,
                                            cropH = cropH,
                                            zoom = zoom,
                                            offsetX = offsetX,
                                            offsetY = offsetY,
                                            maxOutputDim = if (isAvatar) 640 else 1440,
                                        )
                                    }
                                    saving = false
                                    if (bytes != null) {
                                        onConfirm(bytes, selectedRatio)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Aspect ratio selector chips (for Banner / Sampul)
            if (!isAvatar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BannerAspectRatio.entries.forEach { ratioOpt ->
                        val active = selectedRatio == ratioOpt
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) c.accent else Color.White.copy(alpha = 0.09f))
                                .border(
                                    1.dp,
                                    if (active) c.accent else Color.White.copy(alpha = 0.14f),
                                    CircleShape,
                                )
                                .clickable(enabled = !saving) { selectedRatio = ratioOpt }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = ratioOpt.label,
                                style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = if (active) c.onAccent else Color.White,
                            )
                        }
                    }
                }
            }

            // Bottom Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(enabled = !saving, onClick = onDismiss)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Batal", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                }
                Box(
                    modifier = Modifier
                        .weight(1.6f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sourceBitmap != null && !saving) c.accent else c.accent.copy(alpha = 0.45f))
                        .clickable(enabled = sourceBitmap != null && !saving) {
                            CropActionHolder.current?.invoke()
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (saving) {
                        CircularProgressIndicator(color = c.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(
                            text = "Terapkan & Unggah",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.onAccent,
                        )
                    }
                }
            }
        }
    }
}

private object CropActionHolder {
    var current: (() -> Unit)? = null
}

private fun decodeOrientedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
        sample *= 2
    }
    val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return@runCatching null

    val rotation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    if (rotation == 0f) {
        decoded
    } else {
        val m = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }
}.getOrNull()

private fun cropBitmapToJpeg(
    src: Bitmap,
    baseDispW: Float,
    baseDispH: Float,
    cropW: Float,
    cropH: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    maxOutputDim: Int,
): ByteArray? = runCatching {
    val dispW = baseDispW * zoom
    val dispH = baseDispH * zoom

    // Center of crop box relative to top-left of displayed image:
    val imgLeft = -dispW / 2f + offsetX
    val imgTop = -dispH / 2f + offsetY
    val cropLeftInDisp = -cropW / 2f - imgLeft
    val cropTopInDisp = -cropH / 2f - imgTop

    val normLeft = (cropLeftInDisp / dispW).coerceIn(0f, 1f)
    val normTop = (cropTopInDisp / dispH).coerceIn(0f, 1f)
    val normRight = ((cropLeftInDisp + cropW) / dispW).coerceIn(normLeft, 1f)
    val normBottom = ((cropTopInDisp + cropH) / dispH).coerceIn(normTop, 1f)

    val pxX = (normLeft * src.width).roundToInt().coerceIn(0, (src.width - 1).coerceAtLeast(0))
    val pxY = (normTop * src.height).roundToInt().coerceIn(0, (src.height - 1).coerceAtLeast(0))
    val pxW = ((normRight - normLeft) * src.width).roundToInt().coerceIn(1, (src.width - pxX).coerceAtLeast(1))
    val pxH = ((normBottom - normTop) * src.height).roundToInt().coerceIn(1, (src.height - pxY).coerceAtLeast(1))

    val cropped = Bitmap.createBitmap(src, pxX, pxY, pxW, pxH)
    val scale = min(1f, maxOutputDim.toFloat() / max(cropped.width, cropped.height).coerceAtLeast(1))
    val finalBmp = if (scale < 0.99f) {
        Bitmap.createScaledBitmap(
            cropped,
            (cropped.width * scale).roundToInt().coerceAtLeast(1),
            (cropped.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    } else {
        cropped
    }

    val out = ByteArrayOutputStream()
    finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
    if (finalBmp !== cropped) finalBmp.recycle()
    if (cropped !== src) cropped.recycle()
    out.toByteArray()
}.getOrNull()
