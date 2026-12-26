package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.valora.music.AppGraph
import com.valora.music.feature.lyrics.LyricsRepository
import com.valora.music.feature.lyrics.LyricsState
import com.valora.music.feature.share.Gfx
import com.valora.music.feature.share.ImageSaver
import com.valora.music.feature.share.video.VideoMaker
import com.valora.music.playback.EXTRA_DURATION
import com.valora.music.playback.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Full-screen "Music to Video" studio matching the reference video:
 * Bunga (10 flowers, spin toggle), Kaset (25 discs), Apple Playing (9:16 liquid glass),
 * Gelombang / Halus motion, 13 fonts, duration & start scrubber, live synced audio preview,
 * and Full HD MP4 export via Media3 Transformer ([VideoMaker]).
 */
@OptIn(UnstableApi::class)
@Composable
fun MusicToVideoDialog(
    initialItem: MediaItem,
    player: PlayerConnection,
    graph: AppGraph,
    initialSyncedLines: List<SyncedLyricLine>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeItem by remember { mutableStateOf(initialItem) }
    var showSongPicker by remember { mutableStateOf(false) }

    val title = activeItem.mediaMetadata.title?.toString().orEmpty().ifBlank { "VALORA" }
    val artist = activeItem.mediaMetadata.artist?.toString().orEmpty()
    val coverUrl = activeItem.mediaMetadata.artworkUri?.toString()
    val songDurationMs = remember(activeItem.mediaId, player.durationMs) {
        val fromExtra = (activeItem.mediaMetadata.extras?.getInt(EXTRA_DURATION, 0) ?: 0) * 1000L
        when {
            activeItem.mediaId == player.current?.mediaId && player.durationMs > 5_000L -> player.durationMs
            fromExtra > 5_000L -> fromExtra
            else -> 180_000L
        }
    }

    var syncedLines by remember(activeItem.mediaId) {
        mutableStateOf(if (activeItem.mediaId == initialItem.mediaId) initialSyncedLines else emptyList())
    }
    var hasSyncedLyrics by remember(activeItem.mediaId) { mutableStateOf(syncedLines.isNotEmpty()) }

    LaunchedEffect(activeItem.mediaId) {
        LyricsRepository.get(graph).state(activeItem, lookUp = true).collectLatest { st ->
            if (st is LyricsState.Ready) {
                syncedLines = buildSyncedLines(st.lyrics, songDurationMs)
                hasSyncedLyrics = st.lyrics.synced
            }
        }
    }

    var config by remember(activeItem.mediaId) {
        mutableStateOf(
            MusicVideoConfig(
                startMs = (player.positionMs().takeIf { activeItem.mediaId == player.current?.mediaId } ?: 0L)
                    .coerceIn(0L, (songDurationMs - 30_000L).coerceAtLeast(0L)),
            ),
        )
    }

    var coverBmp by remember(activeItem.mediaId) { mutableStateOf<Bitmap?>(null) }
    var photoBmp by remember { mutableStateOf<Bitmap?>(null) }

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
                        config = config.copy(appleBgMode = AppleBgMode.PHOTO)
                    }
                }
            }
        }
    }

    var showFullscreenPreview by remember { mutableStateOf(false) }

    fun takePersistableRead(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    val animeGifPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            takePersistableRead(uri)
            config = config.copy(
                videoTemplate = VideoTemplatePreset.ANIME_CINEMATIC,
                visualStyle = VideoVisualStyle.ANIME,
                customAnimeMediaUri = uri.toString(),
            )
        }
    }

    val animeBgPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            takePersistableRead(uri)
            config = config.copy(
                animeCustomBgUri = uri.toString(),
                animeCustomBgIsVideo = false,
            )
        }
    }

    val animeBgVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            takePersistableRead(uri)
            config = config.copy(
                animeCustomBgUri = uri.toString(),
                animeCustomBgIsVideo = true,
            )
        }
    }

    LaunchedEffect(coverUrl) {
        withContext(Dispatchers.IO) {
            val loaded = Gfx.loadBitmap(context, coverUrl, 900)
            withContext(Dispatchers.Main) { coverBmp = loaded }
        }
    }

    // Hoisted scroll state & focus manager (prevents scroll-to-top jumps on recomposition or focus steal)
    val mainScrollState = rememberScrollState()
    var adjustLayerIndex by remember { mutableStateOf<Int?>(null) }
    var adjustLayerSnapshot by remember { mutableStateOf<ActiveVfxLayer?>(null) }
    var showPresetManager by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(mainScrollState.isScrollInProgress) {
        if (mainScrollState.isScrollInProgress) {
            focusManager.clearFocus(force = false)
        }
    }

    // Live audio snippet preview via dedicated ExoPlayer
    var previewPlaying by remember { mutableStateOf(false) }
    val previewPosState = remember { mutableLongStateOf(0L) }
    var pausedMainPlayer by remember { mutableStateOf(false) }

    val previewPlayer = remember {
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(VideoMaker.mediaSources(context.applicationContext, graph))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .build()
            .apply { repeatMode = Player.REPEAT_MODE_ONE }
    }

    val clipLenMs = config.clipLengthMs(songDurationMs)
    val clipStartMs = if (config.fullSong) 0L else config.startMs.coerceIn(0L, (songDurationMs - 5_000L).coerceAtLeast(0L))
    val clipEndMs = config.clipEndMs(songDurationMs)

    LaunchedEffect(activeItem.mediaId, clipStartMs, clipEndMs) {
        previewPlayer.setMediaItem(VideoMaker.songItem(activeItem.mediaId, clipStartMs, clipEndMs))
        previewPlayer.prepare()
        previewPosState.longValue = 0L
        if (previewPlaying) previewPlayer.play()
    }

    // Video export state
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var activeJob by remember { mutableStateOf<VideoMaker.Job?>(null) }
    var generatedFile by remember { mutableStateOf<File?>(null) }
    var savedToGallery by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var shareVideoUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(exporting) {
        while (exporting) {
            exportProgress = activeJob?.progress ?: 0f
            delay(100L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            activeJob = null
            runCatching { previewPlayer.release() }
            if (pausedMainPlayer) runCatching { player.play() }
        }
    }

    fun togglePreview() {
        if (previewPlaying) {
            runCatching { previewPlayer.pause() }
            previewPlaying = false
        } else {
            if (player.isPlaying) {
                runCatching { player.pause() }
                pausedMainPlayer = true
            }
            runCatching {
                if (previewPlayer.playbackState == Player.STATE_IDLE) {
                    previewPlayer.prepare()
                }
                previewPlayer.play()
            }
            previewPlaying = true
        }
    }

    // Persistent painter: NEVER torn down when coverBmp/photoBmp load or sliders drag (eliminates recycled-bitmap race)
    val previewPainter = remember(activeItem.mediaId, title, artist, songDurationMs, syncedLines) {
        ShareRenderers.MusicVideoPainter(
            context = context,
            title = title,
            artist = artist,
            songDurationMs = songDurationMs,
            syncedLines = syncedLines,
            initialCoverBmp = coverBmp,
            initialPhotoBmp = photoBmp,
            initialConfig = config,
        )
    }

    // Double-buffered offscreen preview Bitmaps rendered strictly on Dispatchers.Default (zero Main-Thread jank)
    val previewFrameState = remember { mutableStateOf<Bitmap?>(null) }
    val previewFrameTick = remember { mutableIntStateOf(0) }
    val previewRenderLock = remember { Any() }
    val renderBuffers = remember { arrayOfNulls<Bitmap>(2) }
    val renderCanvases = remember { arrayOfNulls<Canvas>(2) }
    var activeBufIdx by remember { mutableIntStateOf(0) }
    val configVersionState = remember { mutableIntStateOf(0) }
    val latestConfig = remember { mutableStateOf(config) }
    latestConfig.value = config

    // Sync asynchronously loaded cover/photo bitmaps into the persistent painter safely
    LaunchedEffect(previewPainter, coverBmp, photoBmp) {
        withContext(Dispatchers.Default) {
            runCatching { previewPainter.updateBitmaps(coverBmp, photoBmp) }
        }
        configVersionState.intValue++
    }

    // Debounced off-main-thread config sync so slider drags never stutter scrolling or restart playback loop
    LaunchedEffect(config) {
        delay(16L)
        withContext(Dispatchers.Default) {
            runCatching { previewPainter.updateConfig(config) }
        }
        configVersionState.intValue++
    }

    // Thread-safe helper for crisp preview buffer (540x960 portrait / 854x480 landscape)
    fun renderPreviewFrameLocked(targetW: Int, targetH: Int, tMs: Float): Bitmap? {
        if (targetW <= 0 || targetH <= 0) return null
        return synchronized(previewRenderLock) {
            val nextIdx = (activeBufIdx + 1) % 2
            val cur = renderBuffers[nextIdx]
            val pair = if (cur != null && !cur.isRecycled && cur.width == targetW && cur.height == targetH && renderCanvases[nextIdx] != null) {
                cur to renderCanvases[nextIdx]!!
            } else {
                val created = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                val c = Canvas(created)
                renderBuffers[nextIdx] = created
                renderCanvases[nextIdx] = c
                created to c
            }
            val (b, c) = pair
            val ok = runCatching { previewPainter.draw(c, tMs) }.isSuccess
            if (ok && !b.isRecycled) {
                activeBufIdx = nextIdx
                b
            } else {
                null
            }
        }
    }

    // Immediate frame render whenever config or seek position changes while paused
    val pausedSeekPos = if (previewPlaying) -1L else previewPosState.longValue
    LaunchedEffect(previewPainter, configVersionState.intValue, previewPlaying, pausedSeekPos) {
        if (previewPlaying) return@LaunchedEffect
        val targetW = latestConfig.value.previewWidth()
        val targetH = latestConfig.value.previewHeight()
        val t = previewPosState.longValue.toFloat()
        val bmp = withContext(Dispatchers.Default) {
            renderPreviewFrameLocked(targetW, targetH, t)
        }
        if (bmp != null && !bmp.isRecycled) {
            previewFrameState.value = bmp
            previewFrameTick.intValue++
        }
    }

    // Continuous smooth 30fps background animation loop with adaptive frame pacing (yields during active scrolling)
    LaunchedEffect(previewPainter, previewPlaying, clipLenMs) {
        if (!previewPlaying) return@LaunchedEffect
        while (previewPlaying) {
            val frameStartMs = android.os.SystemClock.uptimeMillis()
            val pos = runCatching { previewPlayer.currentPosition }.getOrDefault(previewPosState.longValue)
                .coerceIn(0L, clipLenMs)
            previewPosState.longValue = pos
            if (showFullscreenPreview || (!mainScrollState.isScrollInProgress && mainScrollState.value < 950)) {
                val targetW = latestConfig.value.previewWidth()
                val targetH = latestConfig.value.previewHeight()
                val bmp = withContext(Dispatchers.Default) {
                    renderPreviewFrameLocked(targetW, targetH, pos.toFloat())
                }
                if (bmp != null && !bmp.isRecycled) {
                    previewFrameState.value = bmp
                    previewFrameTick.intValue++
                }
            }
            val elapsed = android.os.SystemClock.uptimeMillis() - frameStartMs
            delay((33L - elapsed).coerceAtLeast(8L))
        }
    }

    DisposableEffect(previewPainter) {
        onDispose { previewPainter.release() }
    }
    DisposableEffect(Unit) {
        onDispose {
            previewFrameState.value = null
            renderBuffers.indices.forEach { i ->
                renderBuffers[i] = null
                renderCanvases[i] = null
            }
        }
    }

    fun startGenerate() {
        if (exporting) return
        if (previewPlaying) {
            previewPlayer.pause()
            previewPlaying = false
        }
        generatedFile?.delete()
        generatedFile = null
        savedToGallery = false
        saveError = null

        val outDir = File(context.cacheDir, "shared/videos").apply { mkdirs() }
        val outFile = File(outDir, ImageSaver.timestampName("Valora-Video") + ".mp4")
        val exportPainter = ShareRenderers.MusicVideoPainter(
            context = context,
            title = title,
            artist = artist,
            songDurationMs = songDurationMs,
            syncedLines = syncedLines,
            initialCoverBmp = coverBmp,
            initialPhotoBmp = photoBmp,
            initialConfig = config,
            exactExport = true,
        )
        val spec = VideoMaker.Spec(
            width = config.exportWidth(),
            height = config.exportHeight(),
            lengthMs = clipLenMs,
            painter = exportPainter,
            sound = VideoMaker.Sound.Song(activeItem.mediaId, clipStartMs, clipEndMs),
            fps = config.effectiveExportFps(),
        )
        exporting = true
        exportProgress = 0f
        val job = VideoMaker.Job(
            context = context,
            graph = graph,
            spec = spec,
            out = outFile,
            onDone = { file, _ ->
                exporting = false
                exportProgress = 1f
                activeJob = null
                generatedFile = file
                graph.scope.launch(Dispatchers.IO) {
                    val uri = VideoMaker.saveToGallery(
                        context.applicationContext,
                        file,
                        ImageSaver.timestampName("Valora-Video"),
                        VideoMaker.SaveKind.VIDEO,
                    )
                    withContext(Dispatchers.Main) {
                        if (uri != null) {
                            savedToGallery = true
                            saveError = null
                            Toast.makeText(
                                context,
                                "Video selesai & otomatis tersimpan ke Galeri (DCIM/Valora)!",
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            savedToGallery = false
                            saveError = "Gagal menyimpan otomatis ke Galeri. File tetap aman—ketuk Simpan Ulang di bawah."
                            Toast.makeText(
                                context,
                                "Gagal menyimpan otomatis ke Galeri. Gunakan tombol Simpan Ulang.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
            },
            onError = { err ->
                exporting = false
                activeJob = null
                Toast.makeText(context, "Gagal membuat video: ${err.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
            },
        )
        activeJob = job
        job.start()
    }

    // Photorealistic thumbnails for the 10 flowers (2x5 grid) & 30 Anime Cinematic characters off Main Thread
    var flowerThumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var vinylThumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var animeThumbs by remember { mutableStateOf<Map<AnimeStyle, Bitmap?>>(emptyMap()) }
    var animeGenderFilter by remember { mutableStateOf(AnimeGenderFilter.ALL) }
    var showAllAnimeChars by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val (loadedFlowers, loadedVinyls, loadedAnimes) = withContext(Dispatchers.Default) {
            val fls = FlowerStyle.entries.map { fl ->
                val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(0xFF06070B.toInt())
                ShareRenderers.drawFlower(context, c, 80f, 80f, 58f, fl, 0f, 0f)
                bmp
            }
            val vns = VinylStyle.entries.map { vn ->
                val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(vn.bgTopColor)
                ShareRenderers.drawVinylDisc(
                    canvas = c,
                    cx = 72f,
                    cy = 72f,
                    discR = 54f,
                    vinylStyle = vn,
                    coverBmp = coverBmp?.takeIf { !it.isRecycled },
                    coverAccent = 0xFF6366F1.toInt(),
                    rotationDeg = -22f,
                )
                bmp
            }
            val ans = AnimeStyle.entries.associateWith { an ->
                AnimeCinematicRenderer.loadThumbnail(context, an)
            }
            Triple(fls, vns, ans)
        }
        flowerThumbs = loadedFlowers
        vinylThumbs = loadedVinyls
        animeThumbs = loadedAnimes
    }
    DisposableEffect(Unit) {
        onDispose {
            flowerThumbs = emptyList()
            vinylThumbs = emptyList()
            animeThumbs = emptyMap()
        }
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
                        Text("Music to Video", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Ekspor klip lirik ${config.aspectBadge()} ke Galeri",
                            color = Color(0x88FFFFFF),
                            fontSize = 12.sp,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(mainScrollState)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Song info bar with "Ganti" button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF15161A))
                            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(16.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF23252C)),
                        ) {
                            coverBmp?.let {
                                Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val syncTag = when {
                                syncedLines.isEmpty() -> "Tanpa lirik"
                                hasSyncedLyrics -> "Lirik sinkron"
                                else -> "Lirik teks"
                            }
                            Text("$artist · $syncTag", color = Color(0x88FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF23262E))
                                .clickable { showSongPicker = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("Ganti", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Live Video Preview Canvas
                    val aspectRatio = config.previewWidth().toFloat() / config.previewHeight().toFloat()
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .then(
                                    if (config.isPortraitMode() || aspectRatio <= 1.05f) {
                                        Modifier.heightIn(max = 360.dp).aspectRatio(aspectRatio)
                                    } else {
                                        Modifier.fillMaxWidth().aspectRatio(aspectRatio)
                                    },
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
                                .clickable { togglePreview() },
                        ) {
                            // Ultra-lightweight hardware-layered Canvas with bilinear filter for razor-sharp text & zero scroll jank
                            val dstRect = remember { RectF() }
                            val blitPaint = remember {
                                android.graphics.Paint(
                                    android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG,
                                )
                            }
                            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                                val tick = previewFrameTick.intValue // subscribe only inside DrawScope
                                val bmp = previewFrameState.value
                                if (tick >= 0 && bmp != null && !bmp.isRecycled) {
                                    dstRect.set(0f, 0f, size.width, size.height)
                                    drawIntoCanvas { c ->
                                        c.nativeCanvas.drawBitmap(bmp, null, dstRect, blitPaint)
                                    }
                                }
                            }
                            // Top-left time pill (isolated recomposition scope)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x88000000))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                PreviewTimeText(
                                    posProvider = { previewPosState.longValue },
                                    clipLenMs = clipLenMs,
                                )
                            }
                            // Top-right aspect badge + Fullscreen Preview button
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x88000000))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        config.aspectBadge(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x99000000))
                                        .clickable { showFullscreenPreview = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Fullscreen,
                                        contentDescription = "Preview Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Audio preview transport strip (isolated slider recomposition so scrolling never stutters)
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable { togglePreview() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (previewPlaying) "Jeda" else "Putar",
                                    tint = Color(0xFF0E0F12),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            PreviewSeekSlider(
                                posProvider = { previewPosState.longValue },
                                clipLenMs = clipLenMs,
                                onSeek = { pos ->
                                    previewPosState.longValue = pos
                                    previewPlayer.seekTo(pos)
                                    if (!previewPlaying) configVersionState.intValue++
                                },
                                modifier = Modifier.weight(1f),
                            )
                            fun jumpPreview(forward: Boolean) {
                                val curRelMs = previewPosState.longValue.coerceIn(0L, clipLenMs)
                                val curAbsMs = clipStartMs + curRelMs
                                val targetRelMs = if (syncedLines.isNotEmpty()) {
                                    if (forward) {
                                        val nextLine = syncedLines.firstOrNull { line ->
                                            line.startMs > curAbsMs + 250L && line.startMs < clipEndMs
                                        }
                                        if (nextLine != null) {
                                            (nextLine.startMs - clipStartMs).coerceIn(0L, clipLenMs)
                                        } else {
                                            (curRelMs + 5_000L).coerceAtMost(clipLenMs)
                                        }
                                    } else {
                                        val prevLine = syncedLines.lastOrNull { line ->
                                            line.startMs >= clipStartMs && line.startMs < curAbsMs - 800L
                                        }
                                        if (prevLine != null) {
                                            (prevLine.startMs - clipStartMs).coerceIn(0L, clipLenMs)
                                        } else {
                                            (curRelMs - 5_000L).coerceAtLeast(0L)
                                        }
                                    }
                                } else {
                                    if (forward) {
                                        (curRelMs + 5_000L).coerceAtMost(clipLenMs)
                                    } else {
                                        (curRelMs - 5_000L).coerceAtLeast(0L)
                                    }
                                }
                                previewPosState.longValue = targetRelMs
                                runCatching {
                                    if (previewPlayer.playbackState == Player.STATE_IDLE) {
                                        previewPlayer.prepare()
                                    }
                                    previewPlayer.seekTo(targetRelMs)
                                }
                                if (!previewPlaying) configVersionState.intValue++
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1F222A))
                                    .clickable { jumpPreview(forward = false) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Lirik sebelumnya / mundur 5 detik", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1F222A))
                                    .clickable { jumpPreview(forward = true) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Lirik berikutnya / maju 5 detik", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            if (previewPlaying) "Sedang memutar pratinjau musik" else "Tekan putar untuk pratinjau musik",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Bagian ${ShareRenderers.formatTimeMs(clipStartMs)} – ${ShareRenderers.formatTimeMs(clipEndMs)} (${(clipLenMs / 1000L)} detik)",
                            color = Color(0x80FFFFFF),
                            fontSize = 11.sp,
                        )
                    }

                    // GAYA (3 pilihan utama: Bunga, Anime Cinematic & Typography Coding)
                    StudioSectionCard("GAYA") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VideoTemplatePreset.entries.forEach { tpl ->
                                val selected = config.videoTemplate == tpl
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF121316))
                                        .border(
                                            width = if (selected) 1.6.dp else 1.dp,
                                            color = if (selected) Color.White else Color(0x22FFFFFF),
                                            shape = RoundedCornerShape(14.dp),
                                        )
                                        .clickable {
                                            config = config.withVideoTemplate(tpl)
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(60.dp)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(tpl.thumbTop), Color(tpl.thumbMid), Color(tpl.thumbBot)),
                                                ),
                                            ),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(Color(tpl.accentColor).copy(alpha = 0.55f), Color.Transparent),
                                                    ),
                                                ),
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "Aktif",
                                                    color = Color(0xFF0E0F12),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = tpl.label,
                                        color = if (selected) Color.White else Color(0xCCFFFFFF),
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = config.videoTemplate.shortDesc,
                            color = Color(0x94FFFFFF),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )

                    }

                    // RASIO ASPEK (16:9, 9:16, 1:1)
                    if (config.visualStyle != VideoVisualStyle.APPLE_PLAYING) {
                        StudioSectionCard("RASIO ASPEK") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VideoAspectRatio.entries.forEach { ar ->
                                    StudioPillButton(
                                        text = ar.badge,
                                        selected = config.aspectRatio == ar,
                                        modifier = Modifier.weight(1f),
                                        onClick = { config = config.copy(aspectRatio = ar) },
                                    )
                                }
                            }
                        }
                    }

                    // Pengaturan opsional Typography Coding Generatif (tanpa daftar preset)
                    if (config.visualStyle == VideoVisualStyle.TYPOGRAPHY_CODING) {
                        StudioSectionCard("PENGATURAN TYPOGRAPHY CODING") {
                            TypographyCodingGenerativeSettingsCard(
                                fullConfig = config,
                                songDurationMs = songDurationMs,
                                syncedLines = syncedLines,
                                onChange = { updated ->
                                    config = config.copy(codingConfig = updated)
                                },
                                onApplyFullConfig = { updatedFull ->
                                    config = updatedFull
                                },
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

                    // POSISI TEKS & ELEMEN (for 16:9 modes)
                    if (config.visualStyle != VideoVisualStyle.APPLE_PLAYING && config.visualStyle != VideoVisualStyle.TYPOGRAPHY_CODING) {
                        StudioSectionCard("POSISI TEKS & ELEMEN") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoTextSide.entries.forEach { side ->
                                    StudioPillButton(
                                        text = side.label,
                                        selected = config.textSide == side,
                                        modifier = Modifier.weight(1f),
                                        onClick = { config = config.copy(textSide = side) },
                                    )
                                }
                            }
                        }
                    }

                    // FONT LIRIK
                    StudioSectionCard("FONT LIRIK") {
                        StudioFontGrid(selected = config.font) { config = config.copy(font = it) }
                    }

                    // ANIMASI LIRIK (5 Pilihan Independen: Stationary, Word Reveal, Ghost Exit, Glossy, Luminous)
                    StudioSectionCard("ANIMASI LIRIK") {
                        LyricAnimationPickerCard(
                            selectedId = config.lyricAnimationId,
                            onSelect = { selectedAnimId ->
                                config = config.copy(lyricAnimationId = selectedAnimId)
                            },
                        )
                    }

                    // PENGATURAN POSISI MANUAL (Lirik, Judul Lagu, Nama Penyanyi)
                    StudioSectionCard("POSISI MANUAL TEKS") {
                        val hasCustomPos =
                            config.lyricsOffsetX != 0f || config.lyricsOffsetY != 0f ||
                                config.titleOffsetX != 0f || config.titleOffsetY != 0f ||
                                config.artistOffsetX != 0f || config.artistOffsetY != 0f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Geser X (kiri/kanan) & Y (atas/bawah)",
                                color = Color(0x99FFFFFF),
                                fontSize = 11.sp,
                            )
                            Text(
                                text = "Reset Posisi",
                                color = if (hasCustomPos) Color.White else Color(0x55FFFFFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (hasCustomPos) Color(0x2BFFFFFF) else Color(0x10FFFFFF))
                                    .clickable(enabled = hasCustomPos) {
                                        config = config.copy(
                                            lyricsOffsetX = 0f,
                                            lyricsOffsetY = 0f,
                                            titleOffsetX = 0f,
                                            titleOffsetY = 0f,
                                            artistOffsetX = 0f,
                                            artistOffsetY = 0f,
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))

                        Text("Posisi Lirik", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        AnimeSliderRow(
                            label = "Horizontal (Kiri / Kanan)",
                            valueText = "${(config.lyricsOffsetX * 100).toInt()}%",
                            value = config.lyricsOffsetX,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(lyricsOffsetX = it) },
                        )
                        AnimeSliderRow(
                            label = "Vertikal (Atas / Bawah)",
                            valueText = "${(config.lyricsOffsetY * 100).toInt()}%",
                            value = config.lyricsOffsetY,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(lyricsOffsetY = it) },
                        )

                        Spacer(Modifier.height(10.dp))
                        Text("Posisi Judul Lagu", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        AnimeSliderRow(
                            label = "Horizontal (Kiri / Kanan)",
                            valueText = "${(config.titleOffsetX * 100).toInt()}%",
                            value = config.titleOffsetX,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(titleOffsetX = it) },
                        )
                        AnimeSliderRow(
                            label = "Vertikal (Atas / Bawah)",
                            valueText = "${(config.titleOffsetY * 100).toInt()}%",
                            value = config.titleOffsetY,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(titleOffsetY = it) },
                        )

                        Spacer(Modifier.height(10.dp))
                        Text("Posisi Nama Penyanyi", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        AnimeSliderRow(
                            label = "Horizontal (Kiri / Kanan)",
                            valueText = "${(config.artistOffsetX * 100).toInt()}%",
                            value = config.artistOffsetX,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(artistOffsetX = it) },
                        )
                        AnimeSliderRow(
                            label = "Vertikal (Atas / Bawah)",
                            valueText = "${(config.artistOffsetY * 100).toInt()}%",
                            value = config.artistOffsetY,
                            valueRange = -0.40f..0.40f,
                            onValueChange = { config = config.copy(artistOffsetY = it) },
                        )
                    }

                    // GAYA VISUAL (Bunga, Kaset, Apple Playing, Anime)
                    StudioSectionCard("GAYA VISUAL") {
                        val vsRows = VideoVisualStyle.entries.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            vsRows.forEach { rowItems ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowItems.forEach { vs ->
                                        StudioPillButton(
                                            text = vs.label,
                                            selected = config.visualStyle == vs,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                config = when (vs) {
                                                    VideoVisualStyle.ANIME -> config.copy(
                                                        videoTemplate = VideoTemplatePreset.ANIME_CINEMATIC,
                                                        visualStyle = vs,
                                                    )
                                                    VideoVisualStyle.TYPOGRAPHY_CODING ->
                                                        config.withVideoTemplate(VideoTemplatePreset.TYPOGRAPHY_CODING)
                                                    else -> config.copy(
                                                        videoTemplate = VideoTemplatePreset.BUNGA,
                                                        visualStyle = vs,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (config.visualStyle == VideoVisualStyle.ANIME) {
                                "${config.animeStyle.label} · ${config.animeStyle.subtitle}"
                            } else {
                                config.visualStyle.subtitle
                            },
                            color = Color(0x88FFFFFF),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )

                        // 30 Anime Cinematic transparent characters with gender filter & compact/expand toggle
                        if (config.visualStyle == VideoVisualStyle.ANIME) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AnimeGenderFilter.entries.forEach { gf ->
                                    StudioPillButton(
                                        text = gf.label,
                                        selected = animeGenderFilter == gf,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        animeGenderFilter = gf
                                        if (gf != AnimeGenderFilter.ALL) showAllAnimeChars = true
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            val filteredAnimes = when (animeGenderFilter) {
                                AnimeGenderFilter.ALL -> AnimeStyle.entries
                                AnimeGenderFilter.MALE -> AnimeStyle.entries.filter { !it.isFemale }
                                AnimeGenderFilter.FEMALE -> AnimeStyle.entries.filter { it.isFemale }
                            }
                            val visibleAnimes = if (showAllAnimeChars || filteredAnimes.size <= 6) {
                                filteredAnimes
                            } else {
                                filteredAnimes.take(6)
                            }
                            val animeRows = visibleAnimes.chunked(3)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                animeRows.forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { an ->
                                            val selected = config.animeStyle == an && config.customAnimeMediaUri == null
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF101218))
                                                    .border(
                                                        if (selected) 2.dp else 1.dp,
                                                        if (selected) Color.White else Color(0x22FFFFFF),
                                                        RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable {
                                                        config = config.copy(
                                                            videoTemplate = VideoTemplatePreset.ANIME_CINEMATIC,
                                                            visualStyle = VideoVisualStyle.ANIME,
                                                            animeStyle = an,
                                                            customAnimeMediaUri = null,
                                                                )
                                                    },
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(3f / 4f)
                                                        .background(Color(0xFF0D111A)),
                                                ) {
                                                    animeThumbs[an]?.let { thumbBmp ->
                                                        if (!thumbBmp.isRecycled) {
                                                            Image(
                                                                bitmap = thumbBmp.asImageBitmap(),
                                                                contentDescription = an.label,
                                                                contentScale = ContentScale.Fit,
                                                                modifier = Modifier.fillMaxSize().padding(top = 4.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = an.label,
                                                    color = if (selected) Color.White else Color(0xCCFFFFFF),
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                        repeat(3 - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            if (filteredAnimes.size > 6) {
                                Spacer(Modifier.height(8.dp))
                                StudioPillButton(
                                    text = if (showAllAnimeChars) {
                                        "Ringkas Daftar Karakter"
                                    } else {
                                        "Lihat Semua ${filteredAnimes.size} Karakter"
                                    },
                                    selected = false,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    showAllAnimeChars = !showAllAnimeChars
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioPillButton(
                                    text = if (config.customAnimeMediaUri != null) "Ganti Anime PNG / GIF / WebP" else "Upload Anime PNG / GIF / WebP",
                                    selected = config.customAnimeMediaUri != null,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    animeGifPicker.launch(arrayOf("image/png", "image/gif", "image/webp", "image/*"))
                                }
                                if (config.customAnimeMediaUri != null) {
                                    StudioPillButton(
                                        text = "Reset",
                                        selected = false,
                                        modifier = Modifier.width(74.dp),
                                    ) {
                                        config = config.copy(customAnimeMediaUri = null)
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "BACKGROUND ANIME (CUSTOM MANUAL)",
                                color = Color(0xAAFFFFFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AnimeBgPreset.entries.chunked(2).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { bgPreset ->
                                            StudioPillButton(
                                                text = bgPreset.label,
                                                selected = config.animeCustomBgUri == null && config.animeBgPreset == bgPreset,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                config = config.copy(
                                                    animeBgPreset = bgPreset,
                                                    animeCustomBgUri = null,
                                                    animeCustomBgIsVideo = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioPillButton(
                                    text = if (config.animeCustomBgUri != null && !config.animeCustomBgIsVideo) "Ganti Foto BG" else "Upload Foto BG",
                                    selected = config.animeCustomBgUri != null && !config.animeCustomBgIsVideo,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    animeBgPhotoPicker.launch(arrayOf("image/*"))
                                }
                                StudioPillButton(
                                    text = if (config.animeCustomBgUri != null && config.animeCustomBgIsVideo) "Ganti Video BG" else "Upload Video BG",
                                    selected = config.animeCustomBgUri != null && config.animeCustomBgIsVideo,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    animeBgVideoPicker.launch(arrayOf("video/*"))
                                }
                            }
                            if (config.animeCustomBgUri != null) {
                                Spacer(Modifier.height(6.dp))
                                StudioPillButton(
                                    text = "Reset ke Background Bawaan",
                                    selected = false,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    config = config.copy(animeCustomBgUri = null, animeCustomBgIsVideo = false)
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            AnimeSliderRow(
                                label = "Gelap Background",
                                valueText = "${(config.animeBgDim * 100).toInt()}%",
                                value = config.animeBgDim,
                                valueRange = 0f..0.90f,
                                onValueChange = { config = config.copy(animeBgDim = it) },
                            )
                            AnimeSliderRow(
                                label = "Blur Background",
                                valueText = "${(config.animeBgBlur * 100).toInt()}%",
                                value = config.animeBgBlur,
                                valueRange = 0f..1.0f,
                                onValueChange = { config = config.copy(animeBgBlur = it) },
                            )
                            AnimeSliderRow(
                                label = "Zoom Background",
                                valueText = "${(config.animeBgZoom * 100).toInt()}%",
                                value = config.animeBgZoom,
                                valueRange = 1.0f..2.0f,
                                onValueChange = { config = config.copy(animeBgZoom = it) },
                            )

                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "KARAKTER ANIME TRANSPARAN",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    text = "Reset Posisi",
                                    color = Color(0xFF7CE8FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        config = config.copy(
                                            animeCharScale = 1.0f,
                                            animeCharOffsetX = 0.0f,
                                            animeCharOffsetY = 0.0f,
                                            animeCharOpacity = 1.0f,
                                            animeCharGlow = 0.72f,
                                            animeCharTone = AnimeColorTone.ORIGINAL,
                                        )
                                    },
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AnimeColorTone.entries.chunked(2).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { tone ->
                                            StudioPillButton(
                                                text = tone.label,
                                                selected = config.animeCharTone == tone,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                config = config.copy(animeCharTone = tone)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimeSliderRow(
                                label = "Aura / Glow Outline",
                                valueText = "${(config.animeCharGlow * 100).toInt()}%",
                                value = config.animeCharGlow,
                                valueRange = 0f..1.0f,
                                onValueChange = { config = config.copy(animeCharGlow = it) },
                            )
                            AnimeSliderRow(
                                label = "Ukuran Karakter",
                                valueText = "${(config.animeCharScale * 100).toInt()}%",
                                value = config.animeCharScale,
                                valueRange = 0.45f..1.55f,
                                onValueChange = { config = config.copy(animeCharScale = it) },
                            )
                            AnimeSliderRow(
                                label = "Posisi X Karakter",
                                valueText = "${(config.animeCharOffsetX * 100).toInt()}%",
                                value = config.animeCharOffsetX,
                                valueRange = -0.50f..0.50f,
                                onValueChange = { config = config.copy(animeCharOffsetX = it) },
                            )
                            AnimeSliderRow(
                                label = "Posisi Y Karakter",
                                valueText = "${(config.animeCharOffsetY * 100).toInt()}%",
                                value = config.animeCharOffsetY,
                                valueRange = -0.30f..0.30f,
                                onValueChange = { config = config.copy(animeCharOffsetY = it) },
                            )
                            AnimeSliderRow(
                                label = "Opacity Karakter",
                                valueText = "${(config.animeCharOpacity * 100).toInt()}%",
                                value = config.animeCharOpacity,
                                valueRange = 0.20f..1.0f,
                                onValueChange = { config = config.copy(animeCharOpacity = it) },
                            )

                            if (config.customAnimeMediaUri == null) {
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "KEDIPAN MATA (MANUAL)",
                                        color = Color(0xAAFFFFFF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = "Reset Kedip",
                                        color = Color(0xFF7CE8FF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            config = config.copy(
                                                animeBlinkEnabled = true,
                                                animeBlinkIntervalSec = 3.8f,
                                                animeBlinkDurationMs = 520,
                                            )
                                        },
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioPillButton(
                                        text = "Kedip Aktif",
                                        selected = config.animeBlinkEnabled,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        config = config.copy(animeBlinkEnabled = true)
                                    }
                                    StudioPillButton(
                                        text = "Nonaktif",
                                        selected = !config.animeBlinkEnabled,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        config = config.copy(animeBlinkEnabled = false)
                                    }
                                }
                                if (config.animeBlinkEnabled) {
                                    Spacer(Modifier.height(8.dp))
                                    val intervalRounded = ((config.animeBlinkIntervalSec * 10f).toInt() / 10f)
                                    AnimeSliderRow(
                                        label = "Jeda Kedipan (Interval)",
                                        valueText = "${intervalRounded} dtk",
                                        value = config.animeBlinkIntervalSec,
                                        valueRange = 1.5f..8.0f,
                                        onValueChange = { config = config.copy(animeBlinkIntervalSec = it) },
                                    )
                                    val speedLabel = when {
                                        config.animeBlinkDurationMs <= 300 -> "Cepat"
                                        config.animeBlinkDurationMs <= 440 -> "Sedang"
                                        config.animeBlinkDurationMs <= 680 -> "Perlahan"
                                        else -> "Sangat Pelan"
                                    }
                                    AnimeSliderRow(
                                        label = "Kecepatan Kedip",
                                        valueText = "${config.animeBlinkDurationMs} ms · $speedLabel",
                                        value = config.animeBlinkDurationMs.toFloat(),
                                        valueRange = 200f..1000f,
                                        onValueChange = {
                                            config = config.copy(animeBlinkDurationMs = (it / 10f).toInt() * 10)
                                        },
                                    )
                                }

                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "MEMEJAMKAN MATA",
                                        color = Color(0xAAFFFFFF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = "Reset",
                                        color = Color(0xFF7CE8FF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            config = config.copy(
                                                animeSlowCloseEnabled = false,
                                                animeSlowCloseTransitionSec = 1.4f,
                                                animeSlowCloseHoldSec = 2.0f,
                                                animeSlowCloseIntervalSec = 3.5f,
                                            )
                                        },
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Menutup dan membuka kedua mata secara perlahan & halus.",
                                    color = Color(0x80FFFFFF),
                                    fontSize = 11.sp,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioPillButton(
                                        text = "Aktif",
                                        selected = config.animeSlowCloseEnabled,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        config = config.copy(animeSlowCloseEnabled = true)
                                    }
                                    StudioPillButton(
                                        text = "Nonaktif",
                                        selected = !config.animeSlowCloseEnabled,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        config = config.copy(animeSlowCloseEnabled = false)
                                    }
                                }
                                if (config.animeSlowCloseEnabled) {
                                    Spacer(Modifier.height(8.dp))
                                    val transRounded = ((config.animeSlowCloseTransitionSec * 10f).toInt() / 10f)
                                    val transLabel = when {
                                        config.animeSlowCloseTransitionSec <= 0.8f -> "Halus"
                                        config.animeSlowCloseTransitionSec <= 1.8f -> "Perlahan"
                                        else -> "Sangat Pelan"
                                    }
                                    AnimeSliderRow(
                                        label = "Kecepatan Tutup & Buka",
                                        valueText = "${transRounded} dtk · $transLabel",
                                        value = config.animeSlowCloseTransitionSec,
                                        valueRange = 0.5f..3.0f,
                                        onValueChange = { config = config.copy(animeSlowCloseTransitionSec = it) },
                                    )
                                    val holdRounded = ((config.animeSlowCloseHoldSec * 10f).toInt() / 10f)
                                    AnimeSliderRow(
                                        label = "Lama Terpejam",
                                        valueText = "${holdRounded} dtk",
                                        value = config.animeSlowCloseHoldSec,
                                        valueRange = 0.4f..6.0f,
                                        onValueChange = { config = config.copy(animeSlowCloseHoldSec = it) },
                                    )
                                    val pauseRounded = ((config.animeSlowCloseIntervalSec * 10f).toInt() / 10f)
                                    AnimeSliderRow(
                                        label = "Jeda Sebelum Memejam",
                                        valueText = "${pauseRounded} dtk",
                                        value = config.animeSlowCloseIntervalSec,
                                        valueRange = 1.0f..8.0f,
                                        onValueChange = { config = config.copy(animeSlowCloseIntervalSec = it) },
                                    )
                                }
                            }
                        }

                        // 5x5 Kaset picker (25 curated disc styles)
                        if (config.visualStyle == VideoVisualStyle.VINYL_DISC) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "PILIH KASET (25)",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    text = config.vinylStyle.label,
                                    color = Color(0xFF7CE8FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val vinylRows = VinylStyle.entries.chunked(5)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                vinylRows.forEachIndexed { rIdx, row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEachIndexed { cIdx, vn ->
                                            val idx = rIdx * 5 + cIdx
                                            val selected = config.vinylStyle == vn
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        if (selected) 2.dp else 1.dp,
                                                        if (selected) Color.White else Color(0x22FFFFFF),
                                                        RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable { config = config.copy(vinylStyle = vn) },
                                            ) {
                                                vinylThumbs.getOrNull(idx)?.let { thumbBmp ->
                                                    if (!thumbBmp.isRecycled) {
                                                        Image(
                                                            bitmap = thumbBmp.asImageBitmap(),
                                                            contentDescription = vn.label,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2x5 Flower picker for Bunga
                        if (config.visualStyle == VideoVisualStyle.FLOWER_PNG) {
                            Spacer(Modifier.height(12.dp))
                            val rows = FlowerStyle.entries.chunked(5)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEachIndexed { rIdx, row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEachIndexed { cIdx, fl ->
                                            val idx = rIdx * 5 + cIdx
                                            val selected = config.flower == fl
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        if (selected) 2.dp else 1.dp,
                                                        if (selected) Color.White else Color(0x22FFFFFF),
                                                        RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable { config = config.copy(flower = fl) },
                                            ) {
                                                flowerThumbs.getOrNull(idx)?.let { thumbBmp ->
                                                    if (!thumbBmp.isRecycled) {
                                                        Image(
                                                            bitmap = thumbBmp.asImageBitmap(),
                                                            contentDescription = fl.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // PUTAR BUNGA (when Bunga)
                    if (config.visualStyle == VideoVisualStyle.FLOWER_PNG) {
                        StudioSectionCard("PUTAR BUNGA") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioPillButton("Aktif", config.rotateFlower, Modifier.weight(1f)) {
                                    config = config.copy(rotateFlower = true)
                                }
                                StudioPillButton("Nonaktif", !config.rotateFlower, Modifier.weight(1f)) {
                                    config = config.copy(rotateFlower = false)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (config.rotateFlower) "Bunga berputar pelan seperti biasa." else "Bunga diam tanpa berputar.",
                                color = Color(0x80FFFFFF),
                                fontSize = 12.sp,
                            )
                        }
                    }

                    // LATAR KACA (LIQUID + BLUR) when Apple Playing
                    if (config.visualStyle == VideoVisualStyle.APPLE_PLAYING) {
                        StudioSectionCard("LATAR KACA (LIQUID + BLUR)") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppleBgMode.entries.forEach { m ->
                                    StudioPillButton(
                                        text = m.label,
                                        selected = config.appleBgMode == m,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (m == AppleBgMode.PHOTO) {
                                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }
                                            config = config.copy(appleBgMode = m)
                                        },
                                    )
                                }
                            }

                            if (config.appleBgMode == AppleBgMode.PRESET) {
                                Spacer(Modifier.height(12.dp))
                                StudioPresetRow(selected = config.applePreset) { config = config.copy(applePreset = it) }
                            }

                            if (config.appleBgMode != AppleBgMode.PRESET) {
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Keburaman latar", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                    Text("${(config.appleBgBlur * 100).roundToInt()} / 100", color = Color(0x99FFFFFF), fontSize = 12.sp)
                                }
                                Slider(
                                    value = config.appleBgBlur,
                                    onValueChange = { config = config.copy(appleBgBlur = it) },
                                    valueRange = 0f..1f,
                                    colors = studioSliderColors(),
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Gelap latar", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                Text("${(config.appleBgDarken * 100).roundToInt()} / 100", color = Color(0x99FFFFFF), fontSize = 12.sp)
                            }
                            Slider(
                                value = config.appleBgDarken,
                                onValueChange = { config = config.copy(appleBgDarken = it) },
                                valueRange = 0f..0.85f,
                                colors = studioSliderColors(),
                            )

                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Keburaman kartu", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                Text("${(config.appleCardBlur * 100).roundToInt()} / 100", color = Color(0x99FFFFFF), fontSize = 12.sp)
                            }
                            Slider(
                                value = config.appleCardBlur,
                                onValueChange = { config = config.copy(appleCardBlur = it) },
                                valueRange = 0f..1f,
                                colors = studioSliderColors(),
                            )
                            Text(
                                "Makin tinggi, bagian tengah kartu makin buram. Tepi kartu selalu lebih buram.",
                                color = Color(0x70FFFFFF),
                                fontSize = 11.sp,
                            )
                        }
                    }

                    // FLOATING LYRICS OVERLAY (terintegrasi di preview & export MP4)
                    StudioSectionCard("LIRIK MENGAMBANG") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPillButton("Aktif", config.showFloatingLyrics, Modifier.weight(1f)) {
                                config = config.copy(showFloatingLyrics = true)
                            }
                            StudioPillButton("Nonaktif", !config.showFloatingLyrics, Modifier.weight(1f)) {
                                config = config.copy(showFloatingLyrics = false)
                            }
                        }
                        if (config.showFloatingLyrics) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioPillButton("Kapsul Kiri", !config.floatingLyricsDockRight, Modifier.weight(1f)) {
                                    config = config.copy(floatingLyricsDockRight = false)
                                }
                                StudioPillButton("Kapsul Kanan", config.floatingLyricsDockRight, Modifier.weight(1f)) {
                                    config = config.copy(floatingLyricsDockRight = true)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (config.showFloatingLyrics) {
                                "Menampilkan kapsul Lirik mengambang melayang dengan sampul bulat, highlight karaoke, dan progress bar di preview & hasil MP4."
                            } else {
                                "Aktifkan untuk menambahkan kapsul Lirik mengambang melayang yang sinkron dengan audio ke dalam video."
                            },
                            color = Color(0x80FFFFFF),
                            fontSize = 12.sp,
                        )
                    }

                    // BADGE ARTIS (CENTANG BIRU)
                    StudioSectionCard("BADGE CENTANG BIRU") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPillButton("Aktif", config.showVerifiedBadge, Modifier.weight(1f)) {
                                config = config.copy(showVerifiedBadge = true)
                            }
                            StudioPillButton("Nonaktif", !config.showVerifiedBadge, Modifier.weight(1f)) {
                                config = config.copy(showVerifiedBadge = false)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (config.showVerifiedBadge) {
                                "Menampilkan badge centang biru di samping nama artis."
                            } else {
                                "Nama artis tampil polos tanpa badge centang biru."
                            },
                            color = Color(0x80FFFFFF),
                            fontSize = 12.sp,
                        )
                    }

                    // LIRIK APPLE PLAYING (when Apple Playing)
                    if (config.visualStyle == VideoVisualStyle.APPLE_PLAYING) {
                        StudioSectionCard("LIRIK APPLE PLAYING") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioPillButton("Aktif", config.showAppleLyrics, Modifier.weight(1f)) {
                                    config = config.copy(showAppleLyrics = true)
                                }
                                StudioPillButton("Nonaktif", !config.showAppleLyrics, Modifier.weight(1f)) {
                                    config = config.copy(showAppleLyrics = false)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (config.showAppleLyrics) {
                                    "Lirik sinkron tampil rapi di bawah nama penyanyi pada kartu Apple Playing."
                                } else {
                                    "Kartu Apple Playing hanya menampilkan sampul, judul, artis, progres & kontrol."
                                },
                                color = Color(0x80FFFFFF),
                                fontSize = 12.sp,
                            )
                        }
                    }

                    // VALORA VISUAL EFFECTS STUDIO (78 Efek Gratis Gaya CapCut)
                    VisualEffectsStudioCard(
                        layers = config.vfxLayers,
                        onLayersChange = { newLayers ->
                            config = config.copy(vfxLayers = newLayers)
                        },
                        onOpenAdjust = { idx ->
                            val target = config.vfxLayers.getOrNull(idx)
                            if (target != null) {
                                adjustLayerSnapshot = target
                                adjustLayerIndex = idx
                            }
                        },
                        onOpenPresets = { showPresetManager = true },
                    )

                    // KUALITAS EKSPOR VIDEO (720p / 1080p, 24 / 30 / 60 FPS, Tanpa Watermark Paksa)
                    StudioSectionCard("KUALITAS EKSPOR") {
                        Text("RESOLUSI", color = Color(0x99FFFFFF), fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoExportQuality.entries.forEach { q ->
                                StudioPillButton(
                                    text = q.label,
                                    selected = config.exportQuality == q,
                                    modifier = Modifier.weight(1f),
                                    onClick = { config = config.copy(exportQuality = q) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("FRAME RATE (FPS)", color = Color(0x99FFFFFF), fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(24, 30, 60).forEach { fpsOpt ->
                                StudioPillButton(
                                    text = "$fpsOpt FPS",
                                    selected = config.exportFps == fpsOpt,
                                    modifier = Modifier.weight(1f),
                                    onClick = { config = config.copy(exportFps = fpsOpt) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Tampilkan Watermark VALORA", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                            Switch(
                                checked = config.showWatermark,
                                onCheckedChange = { config = config.copy(showWatermark = it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0E0F12),
                                    checkedTrackColor = Color.White,
                                    uncheckedThumbColor = Color(0x99FFFFFF),
                                    uncheckedTrackColor = Color(0xFF282B33),
                                ),
                            )
                        }
                    }

                    // GAYA EDITAN
                    StudioSectionCard("GAYA EDITAN") {
                        if (config.visualStyle == VideoVisualStyle.APPLE_PLAYING) {
                            Text(
                                "Apple Playing memakai gerak halus saja (tanpa gelombang).",
                                color = Color(0x99FFFFFF),
                                fontSize = 12.sp,
                            )
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoEditMotion.entries.forEach { em ->
                                    StudioPillButton(
                                        text = em.label,
                                        selected = config.editMotion == em,
                                        modifier = Modifier.weight(1f),
                                        onClick = { config = config.copy(editMotion = em) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (config.editMotion == VideoEditMotion.WAVE) {
                                    "Gelombang pelan menyapu bunga/kartu, judul & lirik (latar tetap tenang)."
                                } else {
                                    "Gerakan mengambang halus tanpa gelombang."
                                },
                                color = Color(0x80FFFFFF),
                                fontSize = 12.sp,
                            )
                            if (config.editMotion == VideoEditMotion.WAVE) {
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Intensitas gelombang", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                    Text("${(config.effectIntensity * 100).roundToInt()}%", color = Color(0x99FFFFFF), fontSize = 12.sp)
                                }
                                Slider(
                                    value = config.effectIntensity,
                                    onValueChange = { config = config.copy(effectIntensity = it) },
                                    valueRange = 0.10f..1f,
                                    colors = studioSliderColors(),
                                )
                            }
                        }
                    }

                    // DURASI & BAGIAN LAGU
                    StudioSectionCard("DURASI & BAGIAN LAGU") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 60).forEach { sec ->
                                StudioPillButton(
                                    text = "$sec dtk",
                                    selected = !config.fullSong && config.durationSec == sec,
                                    modifier = Modifier.weight(1f),
                                    onClick = { config = config.copy(fullSong = false, durationSec = sec) },
                                )
                            }
                            StudioPillButton(
                                text = "Penuh",
                                selected = config.fullSong,
                                modifier = Modifier.weight(1f),
                                onClick = { config = config.copy(fullSong = true) },
                            )
                        }

                        if (config.fullSong) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Seluruh lagu: 0:00 – ${ShareRenderers.formatTimeMs(songDurationMs)}",
                                color = Color(0x99FFFFFF),
                                fontSize = 12.sp,
                            )
                        } else {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Durasi", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SmallCircleBtn(Icons.Rounded.Remove) {
                                        config = config.copy(durationSec = (config.durationSec - 5).coerceIn(10, 120))
                                    }
                                    Text("${config.durationSec} dtk", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    SmallCircleBtn(Icons.Rounded.Add) {
                                        config = config.copy(durationSec = (config.durationSec + 5).coerceIn(10, 120))
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            val maxStart = (songDurationMs - config.durationSec * 1000L).coerceAtLeast(0L)
                            Text(
                                "Mulai dari ${ShareRenderers.formatTimeMs(clipStartMs)}",
                                color = Color(0x99FFFFFF),
                                fontSize = 12.sp,
                            )
                            Slider(
                                value = clipStartMs.toFloat().coerceIn(0f, maxStart.toFloat().coerceAtLeast(1f)),
                                onValueChange = { config = config.copy(startMs = it.toLong().coerceIn(0L, maxStart)) },
                                valueRange = 0f..maxStart.toFloat().coerceAtLeast(1f),
                                colors = studioSliderColors(),
                            )
                        }
                    }

                    // Generate / Progress / Save & Share footer
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (exporting) {
                            LinearProgressIndicator(
                                progress = { exportProgress.coerceIn(0f, 1f) },
                                color = Color.White,
                                trackColor = Color(0x33FFFFFF),
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Merender video ${config.exportWidth()}×${config.exportHeight()} ${config.effectiveExportFps()}fps… ${(exportProgress * 100).roundToInt()}%",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    "Batal",
                                    color = Color(0xFFFF6B6B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        activeJob?.cancel()
                                        activeJob = null
                                        exporting = false
                                    },
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .clickable { startGenerate() }
                                    .padding(vertical = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = Color(0xFF0E0F12), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (generatedFile != null) "Generate Ulang" else "Generate",
                                    color = Color(0xFF0E0F12),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            val readyFile = generatedFile
                            if (readyFile != null && readyFile.exists()) {
                                Spacer(Modifier.height(10.dp))
                                if (savedToGallery) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0x2222C55E))
                                            .border(1.dp, Color(0x5522C55E), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            "Tersimpan otomatis ke Galeri (DCIM/Valora)",
                                            color = Color(0xFF86EFAC),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                } else if (saveError != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0x24EF4444))
                                            .border(1.dp, Color(0x55EF4444), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            saveError ?: "Gagal menyimpan ke Galeri.",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF1D2026))
                                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                                            .clickable {
                                                scope.launch(Dispatchers.IO) {
                                                    val uri = VideoMaker.saveToGallery(
                                                        context,
                                                        readyFile,
                                                        ImageSaver.timestampName("Valora-Video"),
                                                        VideoMaker.SaveKind.VIDEO,
                                                    )
                                                    withContext(Dispatchers.Main) {
                                                        if (uri != null) {
                                                            savedToGallery = true
                                                            saveError = null
                                                        } else {
                                                            saveError = "Gagal menyimpan ke Galeri. Periksa ruang penyimpanan lalu coba lagi."
                                                        }
                                                        Toast.makeText(
                                                            context,
                                                            if (uri != null) "Video berhasil disimpan ke Galeri (DCIM/Valora)" else "Gagal menyimpan video ke Galeri",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                }
                                            }
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (savedToGallery) "Tersimpan" else if (saveError != null) "Simpan Ulang" else "Simpan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF282C35))
                                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                                            .clickable {
                                                val uri = runCatching {
                                                    FileProvider.getUriForFile(context, "${context.packageName}.files", readyFile)
                                                }.getOrNull()
                                                if (uri != null) {
                                                    shareVideoUri = uri
                                                } else {
                                                    Toast.makeText(context, "Gagal membuka berbagi video", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Bagikan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Ekspor ${config.exportWidth()}×${config.exportHeight()} · ${config.effectiveExportFps()} FPS tanpa watermark paksa · otomatis tersimpan ke Galeri (DCIM/Valora).",
                                color = Color(0x70FFFFFF),
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            // CapCut-style "Sesuaikan" bottom sheet overlay (preview stays live above)
            val adjIdx = adjustLayerIndex
            val adjLayer = if (adjIdx != null) config.vfxLayers.getOrNull(adjIdx) else null
            if (adjIdx != null && adjLayer != null) {
                VfxAdjustBottomSheet(
                    layer = adjLayer,
                    onUpdateParam = { param, value ->
                        config = config.copy(
                            vfxLayers = config.vfxLayers.mapIndexed { i, l ->
                                if (i == adjIdx) l.withParam(param, value) else l
                            },
                        )
                    },
                    onReset = {
                        config = config.copy(
                            vfxLayers = config.vfxLayers.mapIndexed { i, l ->
                                if (i == adjIdx) l.resetParams() else l
                            },
                        )
                    },
                    onSavePreset = {
                        adjustLayerIndex = null
                        adjustLayerSnapshot = null
                        showPresetManager = true
                    },
                    onCancel = {
                        val snap = adjustLayerSnapshot
                        if (snap != null) {
                            config = config.copy(
                                vfxLayers = config.vfxLayers.mapIndexed { i, l ->
                                    if (i == adjIdx) snap else l
                                },
                            )
                        }
                        adjustLayerIndex = null
                        adjustLayerSnapshot = null
                    },
                    onApply = {
                        adjustLayerIndex = null
                        adjustLayerSnapshot = null
                    },
                )
            }
        }
    }

    if (showPresetManager) {
        VfxPresetManagerDialog(
            currentLayers = config.vfxLayers,
            onApplyPreset = { layers ->
                config = config.copy(vfxLayers = layers)
            },
            onDismiss = { showPresetManager = false },
        )
    }

    // Queue song picker when tapping "Ganti"
    if (showSongPicker) {
        val queueItems = player.queue
        Dialog(onDismissRequest = { showSongPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF15171B))
                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(22.dp))
                    .padding(16.dp),
            ) {
                Text("Pilih lagu dari antrean", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    queueItems.forEach { qItem ->
                        val qTitle = qItem.mediaMetadata.title?.toString().orEmpty().ifBlank { "Lagu" }
                        val qArtist = qItem.mediaMetadata.artist?.toString().orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (qItem.mediaId == activeItem.mediaId) Color(0xFF282B33) else Color(0xFF1C1E24))
                                .clickable {
                                    activeItem = qItem
                                    generatedFile = null
                                    savedToGallery = false
                                    showSongPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(qTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (qArtist.isNotBlank()) {
                                    Text(qArtist, color = Color(0x88FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullscreenPreview) {
        Dialog(
            onDismissRequest = { showFullscreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val fsAspect = config.previewWidth().toFloat() / config.previewHeight().toFloat()
            val fsRect = remember { RectF() }
            val fsPaint = remember {
                android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .systemBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .aspectRatio(fsAspect)
                        .clickable { togglePreview() },
                ) {
                    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                        val tick = previewFrameTick.intValue
                        val bmp = previewFrameState.value
                        if (tick >= 0 && bmp != null && !bmp.isRecycled) {
                            fsRect.set(0f, 0f, size.width, size.height)
                            drawIntoCanvas { c ->
                                c.nativeCanvas.drawBitmap(bmp, null, fsRect, fsPaint)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x99000000))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        PreviewTimeText(posProvider = { previewPosState.longValue }, clipLenMs = clipLenMs)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA000000))
                            .clickable { showFullscreenPreview = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = "Tutup Fullscreen", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xB3000000))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { togglePreview() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF0E0F12),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    PreviewSeekSlider(
                        posProvider = { previewPosState.longValue },
                        clipLenMs = clipLenMs,
                        onSeek = { pos ->
                            previewPosState.longValue = pos
                            previewPlayer.seekTo(pos)
                            if (!previewPlaying) configVersionState.intValue++
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    shareVideoUri?.let { uri ->
        StudioShareTargetDialog(
            uri = uri,
            mime = "video/mp4",
            onDismiss = { shareVideoUri = null },
        )
    }
}

@Composable
private fun PreviewTimeText(
    posProvider: () -> Long,
    clipLenMs: Long,
) {
    Text(
        "${ShareRenderers.formatTimeMs(posProvider())} / ${ShareRenderers.formatTimeMs(clipLenMs)}",
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun PreviewSeekSlider(
    posProvider: () -> Long,
    clipLenMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = posProvider().toFloat().coerceIn(0f, clipLenMs.toFloat()),
        onValueChange = { onSeek(it.toLong()) },
        valueRange = 0f..clipLenMs.toFloat().coerceAtLeast(1000f),
        colors = studioSliderColors(),
        modifier = modifier,
    )
}


@Composable
private fun AnimeSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, color = Color(0xCCFFFFFF), fontSize = 12.sp)
            Text(text = valueText, color = Color(0x99FFFFFF), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = studioSliderColors(),
            modifier = Modifier.fillMaxWidth().height(28.dp),
        )
    }
}

@Composable
private fun LyricAnimationPickerCard(
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val selectedSpec = remember(selectedId) { LyricAnimations.byId(selectedId) }
    val firstRow = remember { LyricAnimations.all.take(3) }
    val secondRow = remember { LyricAnimations.all.drop(3) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            firstRow.forEach { spec ->
                StudioPillButton(
                    text = spec.label,
                    selected = spec.id == selectedSpec.id,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(spec.id) },
                )
            }
        }
        if (secondRow.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                secondRow.forEach { spec ->
                    StudioPillButton(
                        text = spec.label,
                        selected = spec.id == selectedSpec.id,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(spec.id) },
                    )
                }
            }
        }
        Text(
            text = selectedSpec.subtitle,
            color = Color(0x99FFFFFF),
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


@Composable
private fun TypographyCodingGenerativeSettingsCard(
    fullConfig: MusicVideoConfig,
    songDurationMs: Long,
    syncedLines: List<SyncedLyricLine>,
    onChange: (TypographyCodingConfig) -> Unit,
    onApplyFullConfig: (MusicVideoConfig) -> Unit,
) {
    val coding = fullConfig.codingConfig
    val defaultCfg = remember { TypographyCodingConfig() }
    val isModified = coding != defaultCfg
    val weights = remember { listOf(400 to "Reg", 500 to "Med", 600 to "Semi", 700 to "Bold", 800 to "Heavy") }
    val themes = remember { CodingThemeId.entries }
    var promptDraft by remember(coding.customThemePrompt) { mutableStateOf(coding.customThemePrompt) }
    var promptFeedback by remember { mutableStateOf("") }
    val syncReport = remember(syncedLines, songDurationMs, coding.lyricOffsetMs, coding.wordOffsetsMs) {
        CodingLyricsValidator.validate(syncedLines, songDurationMs, coding.lyricOffsetMs, coding.wordOffsetsMs).report
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Lyrics-to-Code Engine: tiap kata diketik di editor kode 3D, kamera ikut beat, partikel & visualizer.",
                color = Color(0x99FFFFFF),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Reset",
                color = if (isModified) Color.White else Color(0x55FFFFFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isModified) Color(0x2BFFFFFF) else Color(0x10FFFFFF))
                    .clickable(enabled = isModified) { onChange(TypographyCodingConfig()) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        // Status Validasi Sinkronisasi Audio-Lirik
        val syncLabel = if (syncReport.totalLines > 0) {
            val modeTxt = if (syncReport.wordSyncedLines > 0) "Word-level" else "Silabel-proporsional"
            val fixTxt = if (syncReport.fixedOverlaps + syncReport.removedDuplicates > 0) {
                " · ${syncReport.fixedOverlaps + syncReport.removedDuplicates} koreksi otomatis"
            } else ""
            "Sinkronisasi: ${syncReport.totalLines} baris · ${syncReport.totalWords} kata ($modeTxt$fixTxt)"
        } else {
            "Lirik sinkron belum tersedia — memakai judul & artis"
        }
        Text(
            text = syncLabel,
            color = Color(0xAA9DFFCF),
            fontSize = 10.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x142FBF71))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )

        // Prompt Tema & Kontrol Cepat (Tema bebas, 16:9/1:1, intensity, particles, 0:30-1:00, draft/final, geser lirik)
        Text("Prompt Tema & Kontrol Cepat", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x16FFFFFF))
                .border(
                    width = if (promptDraft.isNotBlank()) 1.2.dp else 0.8.dp,
                    color = if (promptDraft.isNotBlank()) Color.White else Color(0x2AFFFFFF),
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (promptDraft.isEmpty()) {
                    Text(
                        text = "dark neon purple, 16:9, intensity: high, 0:30-1:00, draft",
                        color = Color(0x66FFFFFF),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (promptDraft.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Terapkan",
                    color = Color(0xFF0E0F12),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White)
                        .clickable {
                            val res = CodingPromptParser.applyPrompt(promptDraft, fullConfig, songDurationMs)
                            onApplyFullConfig(res.updatedConfig)
                            promptFeedback = res.appliedSummary
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        if (promptFeedback.isNotEmpty()) {
            Text(
                text = "Diterapkan: $promptFeedback",
                color = Color(0xCCFFFFFF),
                fontSize = 10.sp,
            )
        }

        // 7 Tema Built-in (langsung ganti tanpa ulang analisis lagu)
        Text("Atau Pilih 7 Preset Tema", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            themes.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pair.forEach { theme ->
                        val selected = coding.customThemePrompt.isBlank() && coding.themeId == theme
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Color(0x2BFFFFFF) else Color(0x12FFFFFF))
                                .border(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) Color.White else Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onChange(coding.copy(themeId = theme, customThemePrompt = "")) }
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(theme.swatchPrimary))
                                    .border(1.5.dp, Color(theme.swatchAccent), CircleShape),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = theme.label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = theme.subtitle,
                                    color = Color(0x88FFFFFF),
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Intensitas Gerakan Kamera (Low / Medium / High)
        Text("Intensitas Kamera", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CodingCameraIntensity.entries.forEach { inten ->
                StudioPillButton(
                    text = inten.label,
                    selected = coding.cameraIntensity == inten,
                    modifier = Modifier.weight(1f),
                    onClick = { onChange(coding.copy(cameraIntensity = inten)) },
                )
            }
        }

        // Partikel & Konfeti (4 Level: None / Subtle / Moderate / High)
        Text("Partikel & Konfeti", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CodingParticleLevel.entries.forEach { lvl ->
                StudioPillButton(
                    text = lvl.label,
                    selected = coding.particleLevel == lvl,
                    modifier = Modifier.weight(1f),
                    onClick = { onChange(coding.copy(particleLevel = lvl)) },
                )
            }
        }

        // Mode Render (Draft cepat vs Final 1080p)
        Text("Mode Render", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CodingRenderMode.entries.forEach { mode ->
                StudioPillButton(
                    text = "${mode.label} (${mode.shortSide}p)",
                    selected = coding.renderMode == mode,
                    modifier = Modifier.weight(1f),
                    onClick = { onChange(coding.copy(renderMode = mode)) },
                )
            }
        }

        // Sinkronisasi Beat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sinkronisasi Beat", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Punch-zoom, goyangan bar & kilatan mengikuti tempo lagu", color = Color(0x88FFFFFF), fontSize = 10.sp)
            }
            Switch(
                checked = coding.beatSyncEnabled,
                onCheckedChange = { onChange(coding.copy(beatSyncEnabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0E0F12),
                    checkedTrackColor = Color.White,
                    uncheckedThumbColor = Color(0xAAFFFFFF),
                    uncheckedTrackColor = Color(0x28FFFFFF),
                ),
            )
        }
        if (coding.beatSyncEnabled) {
            AnimeSliderRow(
                label = "Kekuatan Beat Sync",
                valueText = "${(coding.beatSyncStrength * 100).toInt()}%",
                value = coding.beatSyncStrength,
                valueRange = 0.0f..1.30f,
                onValueChange = { onChange(coding.copy(beatSyncStrength = it)) },
            )
        }

        // Geser Lirik (Offset timing -2.00s .. +2.00s, step 0.05s)
        val offsetSec = coding.lyricOffsetMs / 1000f
        AnimeSliderRow(
            label = "Geser Timing Lirik",
            valueText = String.format("%+.2fs", offsetSec),
            value = offsetSec,
            valueRange = -2.0f..2.0f,
            onValueChange = {
                val snappedMs = (kotlin.math.round(it / 0.05f) * 50f).toLong().coerceIn(-2000L, 2000L)
                onChange(coding.copy(lyricOffsetMs = snappedMs))
            },
        )

        // Font & Ketebalan
        Text("Jenis Font", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        StudioFontGrid(selected = coding.font) { onChange(coding.copy(font = it)) }

        Text("Ketebalan Font", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weights.forEach { (wVal, wLabel) ->
                StudioPillButton(
                    text = wLabel,
                    selected = coding.fontWeight == wVal,
                    modifier = Modifier.weight(1f),
                    onClick = { onChange(coding.copy(fontWeight = wVal)) },
                )
            }
        }

        // Gerakan, Kamera & Pencahayaan
        AnimeSliderRow(
            label = "Ukuran Typography",
            valueText = "${(coding.fontSizeScale * 100).toInt()}%",
            value = coding.fontSizeScale,
            valueRange = 0.70f..1.45f,
            onValueChange = { onChange(coding.copy(fontSizeScale = it)) },
        )
        AnimeSliderRow(
            label = "Kecepatan Typing",
            valueText = String.format("%.1fx", coding.typingSpeed),
            value = coding.typingSpeed,
            valueRange = 0.50f..2.00f,
            onValueChange = { onChange(coding.copy(typingSpeed = it)) },
        )
        AnimeSliderRow(
            label = "Skala Kamera (Zoom)",
            valueText = "${(coding.panelScale * 100).toInt()}%",
            value = coding.panelScale,
            valueRange = 0.75f..1.25f,
            onValueChange = { onChange(coding.copy(panelScale = it)) },
        )
        AnimeSliderRow(
            label = "Posisi Lirik X",
            valueText = "${(coding.lyricsOffsetX * 100).toInt()}%",
            value = coding.lyricsOffsetX,
            valueRange = -0.35f..0.35f,
            onValueChange = { onChange(coding.copy(lyricsOffsetX = it)) },
        )
        AnimeSliderRow(
            label = "Posisi Lirik Y",
            valueText = "${(coding.lyricsOffsetY * 100).toInt()}%",
            value = coding.lyricsOffsetY,
            valueRange = -0.35f..0.35f,
            onValueChange = { onChange(coding.copy(lyricsOffsetY = it)) },
        )
        AnimeSliderRow(
            label = "Intensitas Glow",
            valueText = "${(coding.glowIntensity * 100).toInt()}%",
            value = coding.glowIntensity,
            valueRange = 0.0f..1.0f,
            onValueChange = { onChange(coding.copy(glowIntensity = it)) },
        )
        AnimeSliderRow(
            label = "Intensitas Pencahayaan",
            valueText = "${(coding.lightingIntensity * 100).toInt()}%",
            value = coding.lightingIntensity,
            valueRange = 0.0f..1.20f,
            onValueChange = { onChange(coding.copy(lightingIntensity = it)) },
        )
    }
}
