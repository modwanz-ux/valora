package com.valora.music.ui.video

import android.content.Intent
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import coil3.compose.AsyncImage
import com.valora.engine.model.SearchFilter
import com.valora.engine.model.Track
import com.valora.engine.model.pick
import com.valora.engine.model.sized
import com.valora.music.AppGraph
import com.valora.music.feature.account.YtSession
import com.valora.music.feature.appearance.LocalAppBackgroundActive
import com.valora.music.playback.PlayerConnection
import com.valora.music.playback.RangedDataSource
import com.valora.music.ui.components.SpecCover
import com.valora.music.ui.components.Toasts
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.formatDuration
import com.valora.music.ui.components.joinArtists
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.settings.RefSettingsIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

private val ShortsRed = Color(0xFFE52D27)

enum class VideoSubPage {
    NONE,
    HISTORY,
    WATCH_LATER,
    PLAYLISTS,
    LIKED,
    DOWNLOADS,
    SETTINGS,
}

// =================================================================================================
// 1. FULL-SCREEN VERTICAL SWIPEABLE SHORTS FEED (matching reference video 2: 00:02 - 00:13)
// =================================================================================================
@Composable
internal fun ShortsVerticalFeed(
    graph: AppGraph,
    player: PlayerConnection,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shorts by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        loading = true
        val list = runCatching {
            val page = graph.youtube.search("shorts viral indonesia #shorts", SearchFilter.VIDEOS, withLogin = false)
            page.shelves.flatMap { it.items }
                .filterIsInstance<Track>()
                .distinctBy { it.videoId }
                .sortedBy { it.durationSec ?: 999 }
                .take(25)
        }.getOrDefault(emptyList())
        shorts = list
        loading = false
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        when {
            loading -> {
                CircularProgressIndicator(
                    color = ShortsRed,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            shorts.isEmpty() -> {
                Text(
                    text = "Belum ada Shorts tersedia",
                    style = Ts.rowTitleSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                val pagerState = rememberPagerState(pageCount = { shorts.size })
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    val track = shorts[page]
                    val isActive = pagerState.currentPage == page
                    ShortVideoPage(
                        graph = graph,
                        player = player,
                        track = track,
                        isActive = isActive,
                        onOpenSearch = onOpenSearch,
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortVideoPage(
    graph: AppGraph,
    player: PlayerConnection,
    track: Track,
    isActive: Boolean,
    onOpenSearch: () -> Unit,
) {
    val ctx = LocalContext.current
    val channel = joinArtists(track.artists.map { it.name }).ifBlank { "Channel" }
    val liked = VideoModeStore.isLiked(track.videoId)
    val subscribed = VideoModeStore.isSubscribed(channel)
    val fakeLikes = remember(track.videoId) { (abs(track.videoId.hashCode()) % 450) + 12 }
    val fakeComments = remember(track.videoId) { (abs(track.title.hashCode()) % 1800) + 42 }

    var paused by remember(track.videoId) { mutableStateOf(false) }
    var streamPair by remember(track.videoId) { mutableStateOf<Triple<String, String?, String>?>(null) }
    var buffering by remember(track.videoId) { mutableStateOf(true) }

    LaunchedEffect(track.videoId, isActive) {
        if (!isActive) return@LaunchedEffect
        if (player.isPlaying) player.toggle()
        VideoModeStore.recordWatch(ctx, track)
        if (streamPair != null) return@LaunchedEffect
        buffering = true
        streamPair = runCatching {
            coroutineScope {
                val vJob = async { graph.youtube.videoStream(track.videoId, VideoModeStore.maxQualityHeight()) }
                val aJob = async { runCatching { graph.youtube.stream(track.videoId) }.getOrNull() }
                val v = vJob.await() ?: return@coroutineScope null
                val a = aJob.await()
                val audioUrl = a?.formats?.maxByOrNull { it.bitrate }?.url
                Triple(v.first.url, audioUrl, v.second)
            }
        }.getOrNull()
        if (streamPair == null) buffering = false
    }

    val resolved = streamPair
    val exo = remember(resolved) {
        if (resolved == null) null
        else {
            val (videoUrl, audioUrl, ua) = resolved
            val http = OkHttpDataSource.Factory(graph.http).setUserAgent(ua)
            val factory = DefaultMediaSourceFactory(RangedDataSource.Factory(http))
            val load = DefaultLoadControl.Builder()
                .setBufferDurationsMs(4_000, 12_000, 600, 1_200)
                .build()
            ExoPlayer.Builder(ctx.applicationContext)
                .setMediaSourceFactory(factory)
                .setLoadControl(load)
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    playbackParameters = PlaybackParameters(VideoModeStore.defaultSpeed)
                    val videoSrc = factory.createMediaSource(MediaItem.fromUri(videoUrl))
                    if (!audioUrl.isNullOrBlank()) {
                        val audioSrc = factory.createMediaSource(MediaItem.fromUri(audioUrl))
                        setMediaSource(MergingMediaSource(videoSrc, audioSrc))
                    } else {
                        setMediaSource(videoSrc)
                    }
                    prepare()
                }
        }
    }

    DisposableEffect(exo) {
        if (exo == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                buffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    LaunchedEffect(exo, isActive, paused) {
        exo?.playWhenReady = isActive && !paused
    }

    val tapInteractions = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(tapInteractions, null) { paused = !paused },
    ) {
        // Fallback thumbnail behind video
        SpecCover(
            track.thumbnails.pick(640)?.sized(720),
            modifier = Modifier.fillMaxSize(),
            radius = 0.dp,
        )

        if (exo != null) {
            AndroidView(
                factory = { context ->
                    TextureView(context).also { tv -> exo.setVideoTextureView(tv) }
                },
                update = { tv -> exo.setVideoTextureView(tv) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Subtle top & bottom readability gradients
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
        )

        // Buffering spinner
        if (buffering && isActive) {
            CircularProgressIndicator(
                color = ShortsRed,
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center).size(34.dp),
            )
        } else if (paused) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AuIcons.Play, contentDescription = "Putar", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }

        // Top-right floating Search icon (matching reference 00:02 - 00:13)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenSearch),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Search, contentDescription = "Cari Shorts", tint = Color.White, modifier = Modifier.size(22.dp))
        }

        // Right-side vertical action rail: Suka, Komentar, Bagikan
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ShortRailAction(
                icon = AuIcons.Heart,
                label = if (liked) "${fakeLikes + 1} rb" else "$fakeLikes rb",
                tint = if (liked) ShortsRed else Color.White,
                onClick = { VideoModeStore.toggleLike(ctx, track) },
            )
            ShortRailAction(
                icon = RefSettingsIcons.LyricsBubble,
                label = "$fakeComments Ko...",
                tint = Color.White,
                onClick = { Toasts.show("Komentar ($fakeComments)") },
            )
            ShortRailAction(
                icon = AuIcons.Share,
                label = "Bagikan",
                tint = Color.White,
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, track.title)
                        putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/${track.videoId}")
                    }
                    runCatching { ctx.startActivity(Intent.createChooser(shareIntent, "Bagikan Shorts")) }
                },
            )
        }

        // Bottom-left channel info + Subscribe pill + title
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282828))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = channel.firstOrNull()?.uppercaseChar()?.toString() ?: "C",
                        style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = channel,
                    style = Ts.rowTitleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (subscribed) Color.White.copy(alpha = 0.20f) else Color.White)
                        .clickable { VideoModeStore.toggleSubscribe(ctx, channel) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (subscribed) "Subscribed" else "Subscribe",
                        style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = if (subscribed) Color.White else Color.Black,
                    )
                }
            }
            Text(
                text = track.title,
                style = Ts.rowTitleSmall.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShortRailAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        Text(
            text = label,
            style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
    }
}

// =================================================================================================
// 2. SUBSCRIPTION TAB (matching reference video 2: 00:14 - 00:15)
// =================================================================================================
@Composable
internal fun VideoSubscriptionTab(
    graph: AppGraph,
    palette: VideoPalette,
    onSignIn: () -> Unit,
    onPlayVideo: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session by YtSession.state.collectAsState()
    var videos by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(session?.signedIn) {
        if (session?.signedIn == true) {
            loading = true
            videos = runCatching {
                val page = graph.youtube.search("official music video terbaru indonesia", SearchFilter.VIDEOS, withLogin = true)
                page.shelves.flatMap { it.items }.filterIsInstance<Track>().distinctBy { it.videoId }
            }.getOrDefault(emptyList())
            loading = false
        } else {
            videos = emptyList()
            loading = false
        }
    }

    if (session?.signedIn != true) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Video dari channel yang kamu ikuti",
                style = Ts.section.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = palette.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Masuk dengan akun Google untuk melihat video terbaru dari semua channel yang kamu subscribe.",
                style = Ts.caption.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = palette.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(ShortsRed)
                    .clickable(onClick = onSignIn),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Masuk",
                    style = Ts.rowTitleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
            }
        }
    } else if (loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ShortsRed, strokeWidth = 2.5.dp)
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(videos, key = { it.videoId }) { video ->
                VideoSavedRowCard(video = SavedVideoItem.fromTrack(video), palette = palette) {
                    onPlayVideo(video, videos)
                }
            }
        }
    }
}

// =================================================================================================
// 3. "KAMU" TAB IN VIDEO MODE (matching reference video 2: 00:16 - 00:24)
// =================================================================================================
@Composable
internal fun VideoYouTab(
    palette: VideoPalette,
    onSignIn: () -> Unit,
    onOpenSubPage: (VideoSubPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session by YtSession.state.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        // Top Google Account prompt / connected header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
                    .border(1.dp, palette.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = session?.avatarUrl
                if (!avatar.isNullOrBlank()) {
                    AsyncImage(
                        model = avatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                } else {
                    Icon(RefSettingsIcons.User, contentDescription = null, tint = palette.muted, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            if (session?.signedIn != true) {
                Text(
                    text = "Masuk dengan Google",
                    style = Ts.section.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = palette.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Untuk subscribe, menyukai video, dan berkomentar. Akun ini sama dengan akun YouTube Music, jadi cukup masuk sekali. Masuk lewat halaman resmi Google; kata sandimu tidak lewat aplikasi ini.",
                    style = Ts.caption.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(ShortsRed)
                        .clickable(onClick = onSignIn),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Masuk",
                        style = Ts.rowTitleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            } else {
                Text(
                    text = session?.name ?: session?.email ?: "Akun Google",
                    style = Ts.section.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = palette.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = session?.email ?: "Tersambung dengan Google",
                    style = Ts.caption.copy(fontSize = 13.sp),
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "Koleksi",
            style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = palette.text,
        )
        Spacer(Modifier.height(10.dp))

        VideoCollectionRow(
            icon = RefSettingsIcons.SyncArrows,
            title = "Histori",
            subtitle = "Video yang baru kamu tonton",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.HISTORY) },
        )
        VideoCollectionRow(
            icon = AuIcons.Add,
            title = "Tonton nanti",
            subtitle = "Video yang kamu simpan",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.WATCH_LATER) },
        )
        VideoCollectionRow(
            icon = AuIcons.PlaylistPlay,
            title = "Playlist saya",
            subtitle = "Video yang kamu simpan ke playlist",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.PLAYLISTS) },
        )
        VideoCollectionRow(
            icon = AuIcons.Heart,
            title = "Video yang disukai",
            subtitle = "Yang kamu beri suka",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.LIKED) },
        )
        VideoCollectionRow(
            icon = RefSettingsIcons.DownloadTray,
            title = "Download",
            subtitle = "Tersimpan di folder Download/Valora",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.DOWNLOADS) },
        )
        VideoCollectionRow(
            icon = RefSettingsIcons.SlidersHorizontal,
            title = "Pengaturan video",
            subtitle = "Putar otomatis, kualitas, download, akun",
            palette = palette,
            onClick = { onOpenSubPage(VideoSubPage.SETTINGS) },
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun VideoCollectionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    palette: VideoPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = palette.text,
            )
            Text(
                text = subtitle,
                style = Ts.caption.copy(fontSize = 12.5.sp),
                color = palette.muted,
            )
        }
        Icon(AuIcons.ChevronRight, contentDescription = null, tint = palette.muted, modifier = Modifier.size(18.dp))
    }
}

// =================================================================================================
// 4. COLLECTION SUB-PAGES: < Histori, < Tonton nanti, < Playlist saya, < Video yang disukai, < Download
// =================================================================================================
@Composable
internal fun VideoCollectionSubPage(
    subPage: VideoSubPage,
    palette: VideoPalette,
    onBack: () -> Unit,
    onPlayVideo: (Track, List<Track>) -> Unit,
) {
    val title = when (subPage) {
        VideoSubPage.HISTORY -> "Histori"
        VideoSubPage.WATCH_LATER -> "Tonton nanti"
        VideoSubPage.PLAYLISTS -> "Playlist saya"
        VideoSubPage.LIKED -> "Video yang disukai"
        VideoSubPage.DOWNLOADS -> "Download"
        else -> ""
    }
    val items = when (subPage) {
        VideoSubPage.HISTORY -> VideoModeStore.watchHistory
        VideoSubPage.WATCH_LATER -> VideoModeStore.watchLater
        VideoSubPage.LIKED -> VideoModeStore.likedVideos
        else -> emptyList()
    }
    val downloadedFiles = remember(subPage) {
        if (subPage == VideoSubPage.DOWNLOADS) VideoModeStore.listDownloadedVideos() else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
    ) {
        VideoSubPageTopBar(title = title, palette = palette, onBack = onBack)

        if (subPage == VideoSubPage.DOWNLOADS) {
            if (downloadedFiles.isEmpty()) {
                Text(
                    text = "Belum ada video yang diunduh.\nBuka menu ⋮ pada video lalu pilih Download.",
                    style = Ts.caption.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(downloadedFiles, key = { it.absolutePath }) { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(RefSettingsIcons.DownloadTray, contentDescription = null, tint = palette.text, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(file.nameWithoutExtension, style = Ts.rowTitleSmall, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${(file.length() / (1024 * 1024)).coerceAtLeast(1)} MB · ${file.parentFile?.name ?: "Valora"}", style = Ts.caption, color = palette.muted)
                            }
                        }
                    }
                }
            }
        } else if (items.isEmpty()) {
            val emptyText = when (subPage) {
                VideoSubPage.HISTORY -> "Riwayat tontonan masih kosong."
                VideoSubPage.WATCH_LATER -> "Belum ada video di Tonton nanti."
                VideoSubPage.PLAYLISTS -> "Riwayat tontonan masih kosong."
                VideoSubPage.LIKED -> "Belum ada video yang disukai."
                else -> "Kosong."
            }
            Text(
                text = emptyText,
                style = Ts.caption.copy(fontSize = 14.sp),
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else {
            val tracks = remember(items) { items.map { it.toTrack() } }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(items, key = { it.videoId }) { item ->
                    VideoSavedRowCard(video = item, palette = palette) {
                        onPlayVideo(item.toTrack(), tracks)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSavedRowCard(
    video: SavedVideoItem,
    palette: VideoPalette,
    onClick: () -> Unit,
) {
    val dur = formatDuration(video.durationSec)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface),
        ) {
            SpecCover(video.thumbnailUrl, Modifier.fillMaxSize(), radius = 10.dp)
            if (dur.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(dur, style = Ts.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = Color.White)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = Ts.rowTitleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
                color = palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = video.channel,
                style = Ts.caption,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// =================================================================================================
// 5. < PENGATURAN VIDEO SUB-PAGE (matching reference video 2: 00:25 - 00:38)
// =================================================================================================
@Composable
internal fun VideoSettingsSubPage(
    graph: AppGraph,
    palette: VideoPalette,
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSignIn: () -> Unit,
) {
    val ctx = LocalContext.current
    val session by YtSession.state.collectAsState()
    val downloadCount = remember { VideoModeStore.listDownloadedVideos().size }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
    ) {
        VideoSubPageTopBar(title = "Pengaturan video", palette = palette, onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Tampilan
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tampilan", style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = palette.muted)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tema mode Video", style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
                    Text("Terpisah dari tema aplikasi Musik.", style = Ts.caption, color = palette.muted)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VideoThemeMode.entries.forEach { mode ->
                        VideoChoiceChip(
                            label = mode.label,
                            selected = VideoModeStore.themeMode == mode,
                            palette = palette,
                            onClick = { VideoModeStore.setTheme(ctx, mode) },
                        )
                    }
                }
            }

            // Pemutaran
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Pemutaran", style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = palette.muted)

                VideoSwitchRow(
                    title = "Putar otomatis",
                    subtitle = "Lanjut ke video berikutnya setelah video selesai",
                    checked = VideoModeStore.autoPlay,
                    palette = palette,
                    onCheckedChange = { VideoModeStore.setAutoPlay(ctx, it) },
                )

                VideoSwitchRow(
                    title = "Putar di latar belakang",
                    subtitle = "Suara video tetap berjalan saat aplikasi ditinggalkan. Mati: video dijeda lalu lanjut saat kamu kembali",
                    checked = VideoModeStore.backgroundPlay,
                    palette = palette,
                    onCheckedChange = { VideoModeStore.setBackgroundPlay(ctx, it) },
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Kualitas bawaan", style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
                        Text("Dipakai saat video dibuka. Bisa diganti di dalam player.", style = Ts.caption, color = palette.muted)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Otomatis", "360p", "480p", "720p", "1080p").forEach { q ->
                            VideoChoiceChip(
                                label = q,
                                selected = VideoModeStore.defaultQuality == q,
                                palette = palette,
                                onClick = { VideoModeStore.setQuality(ctx, q) },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Kecepatan bawaan", style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0.75f to "0,75x", 1.0f to "Normal", 1.25f to "1,25x", 1.5f to "1,5x", 2.0f to "2x").forEach { (spd, label) ->
                            VideoChoiceChip(
                                label = label,
                                selected = abs(VideoModeStore.defaultSpeed - spd) < 0.01f,
                                palette = palette,
                                onClick = { VideoModeStore.setSpeed(ctx, spd) },
                            )
                        }
                    }
                }
            }

            // Download
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Download", style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = palette.muted)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Folder", style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
                    Text("Download/Valora/<nama channel>", style = Ts.caption, color = palette.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Video terunduh", style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
                    Text("$downloadCount video", style = Ts.caption, color = palette.muted)
                }
                Text(
                    text = "Lihat download",
                    style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = palette.text,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDownloads).padding(vertical = 4.dp),
                )
            }

            // Data di perangkat
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Data di perangkat", style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = palette.muted)
                Text(
                    text = "Hapus riwayat tontonan",
                    style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = palette.text,
                    modifier = Modifier.fillMaxWidth().clickable {
                        VideoModeStore.clearWatchHistory(ctx)
                        Toasts.show("Riwayat tontonan dihapus")
                    }.padding(vertical = 4.dp),
                )
                Text(
                    text = "Hapus riwayat pencarian",
                    style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = palette.text,
                    modifier = Modifier.fillMaxWidth().clickable {
                        VideoModeStore.clearSearchHistory(ctx)
                        Toasts.show("Riwayat pencarian dihapus")
                    }.padding(vertical = 4.dp),
                )
            }

            // Akun Google
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Akun Google", style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = palette.muted)
                if (session?.signedIn != true) {
                    Text(
                        text = "Masuk dengan Google",
                        style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = palette.text,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onSignIn).padding(vertical = 4.dp),
                    )
                } else {
                    Text(
                        text = "Keluar dari Google (${session?.name ?: session?.email ?: "Akun"})",
                        style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = ShortsRed,
                        modifier = Modifier.fillMaxWidth().clickable {
                            YtSession.clear(ctx, graph)
                            Toasts.show("Keluar dari akun Google")
                        }.padding(vertical = 4.dp),
                    )
                }
                Text(
                    text = "Akun ini sama dengan akun YouTube Music. Keluar di sini juga keluar dari mode Musik.",
                    style = Ts.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = palette.muted,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun VideoSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: VideoPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = palette.text)
            Text(subtitle, style = Ts.caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp), color = palette.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ShortsRed,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = if (palette.isDark) Color(0xFF333333) else Color(0xFFCCCCCC),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun VideoChoiceChip(
    label: String,
    selected: Boolean,
    palette: VideoPalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) palette.chipActiveBg else palette.surface)
            .border(1.dp, if (selected) palette.chipActiveBg else palette.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = Ts.chip.copy(fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) palette.chipActiveText else palette.text,
            maxLines = 1,
        )
    }
}

@Composable
internal fun VideoSubPageTopBar(
    title: String,
    palette: VideoPalette,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backInteractions = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(backInteractions, null, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Back, contentDescription = "Kembali", tint = palette.text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = Ts.largeTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = palette.text,
        )
    }
}
