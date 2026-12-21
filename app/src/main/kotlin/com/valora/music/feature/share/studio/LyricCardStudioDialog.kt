package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import com.valora.music.feature.share.Gfx
import com.valora.music.feature.share.ImageSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Full-screen "Gambar lirik" studio matching the reference video:
 * 1:1 / 4:5 / 9:16 card, line count & start scrubber, Sampul/Preset/Sampul Blur/Foto backgrounds,
 * 13 bundled fonts, alignment/size/header toggles, optional @username, Save to Gallery & Share.
 */
@Composable
fun LyricCardStudioDialog(
    item: MediaItem,
    lines: List<String>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardScrollState = rememberScrollState()
    val title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "VALORA" }
    val artist = item.mediaMetadata.artist?.toString().orEmpty()
    val coverUrl = item.mediaMetadata.artworkUri?.toString()

    var config by remember { mutableStateOf(LyricCardConfig(lineCount = lines.size.coerceIn(1, 4))) }
    var coverBmp by remember { mutableStateOf<Bitmap?>(null) }
    var blurredCover by remember { mutableStateOf<Bitmap?>(null) }
    var photoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var shareTargetUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.let { Gfx.fit(it, 1400) }
                    }
                }.getOrNull()
                if (bmp != null) {
                    withContext(Dispatchers.Main) {
                        photoBmp = bmp
                        config = config.copy(bgMode = CardBgMode.PHOTO)
                    }
                }
            }
        }
    }

    LaunchedEffect(coverUrl) {
        withContext(Dispatchers.IO) {
            val loaded = Gfx.loadBitmap(context, coverUrl, 900)
            val blurred = loaded?.let { Gfx.blurred(it, 26f, keepSize = false) }
            withContext(Dispatchers.Main) {
                coverBmp = loaded
                blurredCover = blurred
            }
        }
    }

    LaunchedEffect(config, coverBmp, blurredCover, photoBmp, lines) {
        val rendered = withContext(Dispatchers.Default) {
            val pw = 540
            val ph = (pw / config.aspect.ratio).roundToInt().coerceAtLeast(300)
            val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            ShareRenderers.drawLyricCard(
                canvas = Canvas(bmp),
                w = pw,
                h = ph,
                context = context,
                title = title,
                artist = artist,
                lines = lines,
                coverBmp = coverBmp,
                blurredCover = blurredCover,
                photoBmp = photoBmp,
                config = config,
            )
            bmp
        }
        previewBmp = rendered
    }

    DisposableEffect(Unit) {
        onDispose {
            // Let GC collect bitmaps safely after Compose drops ImageBitmap references
        }
    }

    fun renderFullRes(): Bitmap {
        val w = config.aspect.width
        val h = config.aspect.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        ShareRenderers.drawLyricCard(
            canvas = Canvas(bmp),
            w = w,
            h = h,
            context = context,
            title = title,
            artist = artist,
            lines = lines,
            coverBmp = coverBmp,
            blurredCover = blurredCover,
            photoBmp = photoBmp,
            config = config,
        )
        return bmp
    }

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0B0E))
                .systemBarsPadding(),
        ) {
            Column(Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Gambar lirik", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Atur kartu lirik, lalu simpan atau bagikan", color = Color(0x88FFFFFF), fontSize = 12.sp)
                    }
                }

                // Scrollable editor body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(cardScrollState)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Live preview card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = previewBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratinjau kartu lirik",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .heightIn(max = 320.dp)
                                    .aspectRatio(config.aspect.ratio)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(220.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF16181D)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                            }
                        }
                    }

                    // BENTUK
                    StudioSectionCard("BENTUK") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardAspect.entries.forEach { aspect ->
                                StudioPillButton(
                                    text = aspect.label,
                                    selected = config.aspect == aspect,
                                    modifier = Modifier.weight(1f),
                                    onClick = { config = config.copy(aspect = aspect) },
                                )
                            }
                        }
                    }

                    // BARIS LIRIK
                    if (lines.isNotEmpty()) {
                        val maxCount = lines.size.coerceAtMost(6)
                        val maxStart = (lines.size - 1).coerceAtLeast(0)
                        StudioSectionCard("BARIS LIRIK") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Jumlah baris", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SmallCircleBtn(Icons.Rounded.Remove) {
                                        config = config.copy(lineCount = (config.lineCount - 1).coerceIn(1, maxCount))
                                    }
                                    Text("${config.lineCount}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    SmallCircleBtn(Icons.Rounded.Add) {
                                        config = config.copy(lineCount = (config.lineCount + 1).coerceIn(1, maxCount))
                                    }
                                }
                            }
                            if (maxStart > 0) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Mulai dari baris ${config.startLine + 1} dari ${lines.size}",
                                    color = Color(0x99FFFFFF),
                                    fontSize = 12.sp,
                                )
                                Slider(
                                    value = config.startLine.toFloat().coerceIn(0f, maxStart.toFloat()),
                                    onValueChange = { config = config.copy(startLine = it.roundToInt().coerceIn(0, maxStart)) },
                                    valueRange = 0f..maxStart.toFloat(),
                                    colors = studioSliderColors(),
                                )
                            }
                        }
                    }

                    // LATAR BELAKANG
                    StudioSectionCard("LATAR BELAKANG") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CardBgMode.entries.forEach { mode ->
                                StudioPillButton(
                                    text = mode.label,
                                    selected = config.bgMode == mode,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (mode == CardBgMode.PHOTO && photoBmp == null) {
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                        config = config.copy(bgMode = mode)
                                    },
                                )
                            }
                        }

                        if (config.bgMode == CardBgMode.PRESET) {
                            Spacer(Modifier.height(12.dp))
                            StudioPresetRow(selected = config.preset) { config = config.copy(preset = it) }
                        }

                        if (config.bgMode == CardBgMode.PHOTO) {
                            Spacer(Modifier.height(10.dp))
                            StudioPillButton(
                                text = "Pilih foto lain",
                                selected = false,
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                        }

                        if (config.bgMode == CardBgMode.COVER_BLUR || config.bgMode == CardBgMode.PHOTO) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Gelapkan latar", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                Text("${(config.bgDarken * 100).roundToInt()}%", color = Color(0x99FFFFFF), fontSize = 12.sp)
                            }
                            Slider(
                                value = config.bgDarken,
                                onValueChange = { config = config.copy(bgDarken = it) },
                                valueRange = 0f..0.85f,
                                colors = studioSliderColors(),
                            )
                        }
                    }

                    // FONT LIRIK
                    StudioSectionCard("FONT LIRIK") {
                        StudioFontGrid(selected = config.font) { config = config.copy(font = it) }
                    }

                    // TATA LETAK TEKS
                    StudioSectionCard("TATA LETAK TEKS") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardAlign.entries.forEach { a ->
                                StudioPillButton(
                                    text = a.label,
                                    selected = config.align == a,
                                    modifier = Modifier.weight(1f),
                                    onClick = { config = config.copy(align = a) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ukuran teks", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                            Text("${(config.textScale * 100).roundToInt()}%", color = Color(0x99FFFFFF), fontSize = 12.sp)
                        }
                        Slider(
                            value = config.textScale,
                            onValueChange = { config = config.copy(textScale = it) },
                            valueRange = 0.70f..1.40f,
                            colors = studioSliderColors(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPillButton(
                                text = "Sampul & judul tampil",
                                selected = config.showHeader,
                                modifier = Modifier.weight(1f),
                                onClick = { config = config.copy(showHeader = true) },
                            )
                            StudioPillButton(
                                text = "Hanya lirik",
                                selected = !config.showHeader,
                                modifier = Modifier.weight(1f),
                                onClick = { config = config.copy(showHeader = false) },
                            )
                        }
                    }

                    // USERNAME (OPSIONAL)
                    StudioSectionCard("USERNAME (OPSIONAL)") {
                        StudioUsernameInput(
                            value = config.username,
                            onValueChange = { config = config.copy(username = it) },
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                }

                // Bottom pinned action bar: Simpan + Bagikan
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1014))
                        .border(1.dp, Color(0x14FFFFFF))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1C1E24))
                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                            .clickable(enabled = !busy) {
                                busy = true
                                scope.launch(Dispatchers.IO) {
                                    val full = renderFullRes()
                                    val saved = ImageSaver.saveToGallery(context, full, ImageSaver.timestampName("Valora-Lirik"), ImageSaver.Format.PNG)
                                    full.recycle()
                                    withContext(Dispatchers.Main) {
                                        busy = false
                                        Toast.makeText(
                                            context,
                                            if (saved != null) "Tersimpan ke Galeri (DCIM/Valora)" else "Gagal menyimpan gambar",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable(enabled = !busy) {
                                busy = true
                                scope.launch(Dispatchers.IO) {
                                    val full = renderFullRes()
                                    val baseName = ImageSaver.timestampName("Valora-Lirik")
                                    val saved = ImageSaver.saveToGallery(context, full, baseName, ImageSaver.Format.PNG)
                                    val uri = ImageSaver.shareCopy(context, full, baseName, ImageSaver.Format.PNG)
                                    full.recycle()
                                    withContext(Dispatchers.Main) {
                                        busy = false
                                        if (saved != null) {
                                            Toast.makeText(context, "Otomatis tersimpan ke Galeri (DCIM/Valora)", Toast.LENGTH_SHORT).show()
                                        }
                                        if (uri != null) {
                                            shareTargetUri = uri
                                        } else {
                                            Toast.makeText(context, "Gagal menyiapkan gambar", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = Color(0xFF0E0F12), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (busy) "Membuat..." else "Bagikan", color = Color(0xFF0E0F12), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    shareTargetUri?.let { uri ->
        StudioShareTargetDialog(
            uri = uri,
            mime = "image/png",
            onDismiss = { shareTargetUri = null },
        )
    }
}

@Composable
internal fun SmallCircleBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(0xFF23262D))
            .border(1.dp, Color(0x22FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun StudioUsernameInput(value: String, onValueChange: (String) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1D1F25))
            .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) {
            Text("cth: abc2243 (kosongkan jika tidak perlu)", color = Color(0x66FFFFFF), fontSize = 13.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= 28) onValueChange(it) },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun studioSliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = Color.White,
    inactiveTrackColor = Color(0x33FFFFFF),
)
