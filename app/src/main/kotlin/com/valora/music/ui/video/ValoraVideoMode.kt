package com.valora.music.ui.video

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.engine.model.SearchFilter
import com.valora.engine.model.Track
import com.valora.engine.model.pick
import com.valora.engine.model.sized
import com.valora.music.AppGraph
import com.valora.music.core.feature.Features
import com.valora.music.core.feature.ScreenScope
import com.valora.music.feature.account.YtSession
import com.valora.music.feature.appearance.LocalAppBackgroundActive
import com.valora.music.playback.PlayerConnection
import com.valora.music.ui.components.ItemActions
import com.valora.music.ui.components.SpecCover
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraWaveformGlyph
import com.valora.music.ui.components.formatDuration
import com.valora.music.ui.components.joinArtists
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.nav.Entry
import com.valora.music.ui.nav.Route
import com.valora.music.ui.player.PlayerSheetState
import com.valora.music.ui.player.VideoMode
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.settings.RefSettingsIcons
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.delay

enum class ModeTransition { NONE, TO_VIDEO, TO_MUSIC }

/** Global state controlling Music <-> Video mode switch and its animated transition screen. */
object ValoraMode {
    var isVideo by mutableStateOf(false)
        private set
    var transition by mutableStateOf(ModeTransition.NONE)
        private set

    fun switchToVideo() {
        if (isVideo || transition != ModeTransition.NONE) return
        transition = ModeTransition.TO_VIDEO
    }

    fun switchToMusic() {
        if (!isVideo || transition != ModeTransition.NONE) return
        transition = ModeTransition.TO_MUSIC
    }

    internal fun commitTransition() {
        when (transition) {
            ModeTransition.TO_VIDEO -> isVideo = true
            ModeTransition.TO_MUSIC -> isVideo = false
            ModeTransition.NONE -> Unit
        }
    }

    internal fun finishTransition() {
        transition = ModeTransition.NONE
    }
}

private data class VideoCategory(val label: String, val query: String)

private val VideoCategories = listOf(
    VideoCategory("Beranda", "video viral indonesia terbaru 2026"),
    VideoCategory("Subscription", "official music video indonesia terbaru"),
    VideoCategory("Musik", "lagu santai viral tiktok indonesia official video"),
    VideoCategory("Live", "live music akustik indonesia konser"),
    VideoCategory("Podcast", "podcast indonesia populer terbaru"),
)

private val VideoRed = Color(0xFFE52D27)

@Composable
fun ValoraVideoModeScreen(
    graph: AppGraph,
    player: PlayerConnection,
    sheet: PlayerSheetState,
    actions: ItemActions,
    open: (Route) -> Unit,
) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { VideoModeStore.init(ctx) }

    val palette = VideoModeStore.palette(Au.colors)
    val customBg = LocalAppBackgroundActive.current

    var selectedChip by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf<String?>(null) }
    var showNotifications by remember { mutableStateOf(false) }
    var showSignIn by remember { mutableStateOf(false) }
    var activeSubPage by remember { mutableStateOf(VideoSubPage.NONE) }

    var videos by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            showSignIn -> showSignIn = false
            showNotifications -> showNotifications = false
            activeSubPage != VideoSubPage.NONE -> activeSubPage = VideoSubPage.NONE
            searching -> {
                searching = false
                searchQuery = ""
                submittedQuery = null
            }
            selectedTab != 0 -> selectedTab = 0
            else -> ValoraMode.switchToMusic()
        }
    }

    val activeQuery = remember(selectedChip, submittedQuery) {
        if (!submittedQuery.isNullOrBlank()) submittedQuery!! else VideoCategories[selectedChip].query
    }

    LaunchedEffect(activeQuery) {
        loading = true
        errorMsg = null
        val loaded = runCatching {
            val page = graph.youtube.search(activeQuery, SearchFilter.VIDEOS, withLogin = YtSession.signedIn)
            page.shelves.flatMap { it.items }.filterIsInstance<Track>().distinctBy { it.videoId }
        }
        loaded.onSuccess { list ->
            videos = list
            loading = false
        }.onFailure { err ->
            errorMsg = err.message ?: "Gagal memuat video"
            loading = false
        }
    }

    val playInVideoPlayer: (Track, List<Track>) -> Unit = { track, list ->
        VideoModeStore.recordWatch(ctx, track)
        VideoMode.requestOnce(track.videoId)
        actions.onPlay(track, list)
        sheet.expand()
    }

    val letCustomBgShow = customBg && palette.isDark && (selectedTab == 2 || selectedTab == 3)
    val rootBg = if (letCustomBgShow) Color.Black.copy(alpha = 0.52f) else palette.bg

    Box(modifier = Modifier.fillMaxSize().background(rootBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header: VALORA Video + [SlidersVertical | Red Video Pill] + Search + Bell
            VideoTopHeader(
                palette = palette,
                searching = searching,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSearchSubmit = {
                    val q = searchQuery.trim()
                    if (q.isNotBlank()) {
                        VideoModeStore.recordSearch(ctx, q)
                        submittedQuery = q
                        selectedTab = 0
                    }
                },
                onToggleSearch = {
                    searching = !searching
                    if (!searching) {
                        searchQuery = ""
                        submittedQuery = null
                    }
                },
                onSwitchToMusic = { ValoraMode.switchToMusic() },
                onOpenNotifications = { showNotifications = true },
            )

            // Category Filter Chips ONLY on Beranda tab when not searching
            if (selectedTab == 0 && !searching) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VideoCategories.forEachIndexed { idx, cat ->
                        val active = selectedChip == idx && submittedQuery == null
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) palette.chipActiveBg else palette.surface)
                                .border(1.dp, if (active) palette.chipActiveBg else palette.border, CircleShape)
                                .clickable {
                                    selectedChip = idx
                                    submittedQuery = null
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cat.label,
                                style = Ts.chip.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) palette.chipActiveText else palette.text,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Tab Content Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    1 -> {
                        ShortsVerticalFeed(
                            graph = graph,
                            player = player,
                            onOpenSearch = {
                                searching = true
                                selectedTab = 0
                            },
                        )
                    }
                    2 -> {
                        VideoSubscriptionTab(
                            graph = graph,
                            palette = palette,
                            onSignIn = { showSignIn = true },
                            onPlayVideo = playInVideoPlayer,
                        )
                    }
                    3 -> {
                        VideoYouTab(
                            palette = palette,
                            onSignIn = { showSignIn = true },
                            onOpenSubPage = { activeSubPage = it },
                        )
                    }
                    else -> {
                        when {
                            loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = VideoRed, strokeWidth = 2.5.dp)
                                }
                            }
                            errorMsg != null && videos.isEmpty() -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("Tidak dapat memuat video", style = Ts.rowTitle, color = palette.text)
                                    Spacer(Modifier.height(6.dp))
                                    Text(errorMsg ?: "", style = Ts.caption, color = palette.muted)
                                }
                            }
                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    items(videos, key = { it.videoId }) { video ->
                                        VideoFeedCard(
                                            video = video,
                                            palette = palette,
                                            onClick = { playInVideoPlayer(video, videos) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Video Mode Bottom Navigation Bar: Beranda | Shorts | Subscription | Kamu
            VideoBottomNav(
                selected = selectedTab,
                palette = palette,
                onSelect = { tab ->
                    submittedQuery = null
                    searching = false
                    selectedTab = tab
                },
            )
        }

        // Sub-pages from Kamu tab (Histori, Tonton nanti, Playlist saya, Video yang disukai, Download, Pengaturan video)
        if (activeSubPage == VideoSubPage.SETTINGS) {
            VideoSettingsSubPage(
                graph = graph,
                palette = palette,
                onBack = { activeSubPage = VideoSubPage.NONE },
                onOpenDownloads = { activeSubPage = VideoSubPage.DOWNLOADS },
                onSignIn = { showSignIn = true },
            )
        } else if (activeSubPage != VideoSubPage.NONE) {
            VideoCollectionSubPage(
                subPage = activeSubPage,
                palette = palette,
                onBack = { activeSubPage = VideoSubPage.NONE },
                onPlayVideo = { track, list ->
                    activeSubPage = VideoSubPage.NONE
                    playInVideoPlayer(track, list)
                },
            )
        }

        // Notifications Overlay (< Notifikasi)
        if (showNotifications) {
            VideoNotificationsScreen(
                graph = graph,
                palette = palette,
                onBack = { showNotifications = false },
                onSignIn = { showSignIn = true },
                onPlayVideo = { track ->
                    showNotifications = false
                    playInVideoPlayer(track, listOf(track))
                },
            )
        }

        // Official YouTube Music / Google Sign-In Overlay
        if (showSignIn) {
            val signInEntry = remember { Entry(Route.Feature(YtScreens.SIGN_IN)) }
            val signInScope = remember(graph, player, actions, open) {
                ScreenScope(
                    graph = graph,
                    player = player,
                    actions = actions,
                    args = emptyMap(),
                    open = open,
                    back = { showSignIn = false },
                    entry = signInEntry,
                    bottomPadding = PaddingValues(0.dp),
                )
            }
            Box(modifier = Modifier.fillMaxSize().background(palette.bg)) {
                Features.screen(YtScreens.SIGN_IN)?.Content(signInScope)
            }
        }
    }
}

@Composable
private fun VideoNotificationsScreen(
    graph: AppGraph,
    palette: VideoPalette,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onPlayVideo: (Track) -> Unit,
) {
    val session by YtSession.state.collectAsState()
    var items by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(session?.signedIn) {
        if (session?.signedIn == true) {
            loading = true
            val fetched = runCatching {
                val page = graph.youtube.search("rilis musik video terbaru", SearchFilter.VIDEOS, withLogin = true)
                page.shelves.flatMap { it.items }.filterIsInstance<Track>().distinctBy { it.videoId }.take(15)
            }.getOrDefault(emptyList())
            items = fetched
            loading = false
        } else {
            items = emptyList()
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
    ) {
        VideoSubPageTopBar(title = "Notifikasi", palette = palette, onBack = onBack)

        if (session?.signedIn != true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 42.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Masuk dengan akun Google untuk melihat notifikasi.",
                    style = Au.type.small.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .width(164.dp)
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(VideoRed)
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
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = VideoRed, strokeWidth = 2.5.dp)
            }
        } else if (items.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Belum ada notifikasi baru.",
                    style = Au.type.small.copy(fontSize = 14.sp),
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(items, key = { it.videoId }) { video ->
                    val channel = joinArtists(video.artists.map { it.name }).ifBlank { "YouTube" }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayVideo(video) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = channel.firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
                                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.text,
                            )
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
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = channel,
                                style = Ts.caption,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .width(78.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface),
                        ) {
                            SpecCover(video.thumbnails.pick(320)?.sized(320), Modifier.fillMaxSize(), radius = 8.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoTopHeader(
    palette: VideoPalette,
    searching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onToggleSearch: () -> Unit,
    onSwitchToMusic: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searching) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.border, CircleShape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AuIcons.Back,
                    contentDescription = "Tutup",
                    tint = palette.text,
                    modifier = Modifier.size(19.dp).clickable(onClick = onToggleSearch),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Cari video YouTube...", style = Ts.rowTitleSmall, color = palette.muted)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = Ts.rowTitleSmall.copy(color = palette.text),
                        cursorBrush = SolidColor(VideoRed),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Icon(
                    AuIcons.Search,
                    contentDescription = "Cari",
                    tint = palette.text,
                    modifier = Modifier.size(19.dp).clickable(onClick = onSearchSubmit),
                )
            }
            return
        }

        // Brand Logo Box + VALORA / Video
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            ValoraWaveformGlyph(color = palette.text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "VALORA",
                style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                color = palette.text,
                maxLines = 1,
            )
            Text(
                text = "Video",
                style = Ts.caption.copy(fontSize = 11.sp),
                color = palette.muted,
                maxLines = 1,
            )
        }

        Spacer(Modifier.weight(1f))

        // Segmented [Music (SlidersVertical) | Video (RED active)] pill
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .border(1.dp, palette.border, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val musicInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(musicInteractions, null, onClick = onSwitchToMusic),
                contentAlignment = Alignment.Center,
            ) {
                Icon(RefSettingsIcons.SlidersVertical, contentDescription = "Mode Musik", tint = palette.muted, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(VideoRed),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AuIcons.Play, contentDescription = "Mode Video", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.width(8.dp))

        // Search Button
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .border(1.dp, palette.border, CircleShape)
                .clickable(onClick = onToggleSearch),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Search, contentDescription = "Cari Video", tint = palette.text, modifier = Modifier.size(19.dp))
        }

        Spacer(Modifier.width(8.dp))

        // Notifications Bell Button
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .border(1.dp, palette.border, CircleShape)
                .clickable(onClick = onOpenNotifications),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Bell, contentDescription = "Notifikasi", tint = palette.text, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun VideoFeedCard(video: Track, palette: VideoPalette, onClick: () -> Unit) {
    val channel = joinArtists(video.artists.map { it.name }).ifBlank { "YouTube" }
    val dur = formatDuration(video.durationSec)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface),
        ) {
            SpecCover(video.thumbnails.pick(640)?.sized(960), Modifier.fillMaxSize(), radius = 14.dp)
            if (dur.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.80f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(dur, style = Ts.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp), color = Color.White)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
                    .border(1.dp, palette.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = channel.firstOrNull()?.uppercaseChar()?.toString() ?: "V",
                    style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.text,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                    color = palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (dur.isNotBlank()) "$channel · $dur" else channel,
                    style = Ts.caption,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun VideoBottomNav(selected: Int, palette: VideoPalette, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple("Beranda", AuIcons.Home, 0),
        Triple("Shorts", AuIcons.Video, 1),
        Triple("Subscription", AuIcons.PlaylistPlay, 2),
        Triple("Kamu", RefSettingsIcons.User, 3),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .border(0.5.dp, palette.border)
            .navigationBarsPadding()
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (label, icon, idx) ->
            val active = selected == idx
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) palette.text else palette.muted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = label,
                    style = Ts.caption.copy(fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal),
                    color = if (active) palette.text else palette.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Full-screen animated transition overlay:
 * - TO_VIDEO: crimson radial glow + rotating dashed red ring + "Menyiapkan Video"
 * - TO_MUSIC: monochrome charcoal radial glow + rotating dashed white ring + "Kembali ke Musik"
 */
@Composable
fun ValoraModeTransitionOverlay() {
    val state = ValoraMode.transition
    var targetProgress by remember(state) { mutableStateOf(0f) }

    LaunchedEffect(state) {
        if (state == ModeTransition.NONE) return@LaunchedEffect
        targetProgress = 1f
        delay(420)
        ValoraMode.commitTransition()
        delay(280)
        ValoraMode.finishTransition()
    }

    AnimatedVisibility(
        visible = state != ModeTransition.NONE,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(240)),
    ) {
        val c = Au.colors
        val toVideo = state == ModeTransition.TO_VIDEO
        val accent = if (toVideo) c.accent else c.text
        val glowCenter = if (toVideo) c.accent.copy(alpha = if (c.dark) 0.24f else 0.16f) else c.surfaceHigh
        val progress by animateFloatAsState(targetProgress, tween(650), label = "modeProgress")
        val infinite = rememberInfiniteTransition(label = "ringSpin")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "angle",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background)
                .background(Brush.radialGradient(listOf(glowCenter, Color.Transparent), radius = 900f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = size.minDimension * 0.40f
                        rotate(angle, pivot = Offset(cx, cy)) {
                            val count = 18
                            for (i in 0 until count) {
                                val deg = i * (360f / count)
                                rotate(deg, pivot = Offset(cx, cy)) {
                                    val alpha = 0.25f + 0.75f * ((i % 6) / 5f)
                                    drawRoundRect(
                                        color = accent.copy(alpha = alpha),
                                        topLeft = Offset(cx - 2.5.dp.toPx(), cy - r - 8.dp.toPx()),
                                        size = Size(5.dp.toPx(), 12.dp.toPx()),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surface)
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        ValoraWaveformGlyph(color = c.text, modifier = Modifier.size(34.dp))
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = if (toVideo) "Menyiapkan Video" else "Kembali ke Musik",
                    style = Ts.section.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (toVideo) "Mengambil tontonan untukmu" else "Menyetel lagu terakhirmu",
                    style = Ts.caption,
                    color = c.muted,
                )
                Spacer(Modifier.height(22.dp))
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(c.line),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
        }
    }
}
