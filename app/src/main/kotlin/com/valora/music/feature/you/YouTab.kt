package com.valora.music.feature.you

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.valora.music.R
import com.valora.music.core.feature.ScreenScope
import com.valora.music.feature.account.YouTubeMusicMark
import com.valora.music.feature.account.YtSession
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.feature.spotify.ConnectIcons
import com.valora.music.feature.spotify.SpotifyFeature
import com.valora.music.ui.components.AuSwitch
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraBrandHeader
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.screens.common.openIfExists
import com.valora.music.ui.screens.common.toTrack
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * VALORA full Profile screen (Route.You) styled after the reference:
 * Hero banner + Ubah banner, ringed avatar + quick picker, @username + sync status + Ganti cincin & hadiah,
 * 3 stat cards (Favorit / Playlist / Riwayat) + album/artist summary, StreakBanner,
 * | Akun card, | Hubungkan akun card (YouTube Music & Spotify), and | Terakhir diputar strip.
 */
@Composable
internal fun YouTab(scope: ScreenScope) {
    val ctx = LocalContext.current
    val c = Au.colors
    val uiScope = rememberCoroutineScope()

    val user = LocalAuthManager.currentUser
    LaunchedEffect(user?.username) { ProfileCustomizationStore.reloadForUser(ctx, user?.username) }
    val custom = ProfileCustomizationStore.state

    val likedSongs by remember(scope.graph) { scope.graph.db.songs().liked() }.collectAsState(emptyList())
    val playlists by remember(scope.graph) { scope.graph.db.playlists().all() }.collectAsState(emptyList())
    val albums by remember(scope.graph) { scope.graph.db.albums().saved() }.collectAsState(emptyList())
    val artists by remember(scope.graph) { scope.graph.db.artists().followed() }.collectAsState(emptyList())
    val playCount by remember(scope.graph) { scope.graph.db.ytYou().playCount() }.collectAsState(0)
    val recentHistory by remember(scope.graph) { scope.graph.db.ytYou().history(24) }.collectAsState(emptyList())

    val recentSongs = remember(recentHistory) {
        val seen = LinkedHashSet<String>()
        recentHistory.mapNotNull { entry ->
            if (seen.add(entry.song.id)) entry.song else null
        }.take(12)
    }

    var syncing by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBannerUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingAvatarUri = uri
    }

    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingBannerUri = uri
    }

    pendingAvatarUri?.let { uri ->
        ValoraImageCropDialog(
            uri = uri,
            isAvatar = true,
            onDismiss = { pendingAvatarUri = null },
            onConfirm = { bytes, _ ->
                pendingAvatarUri = null
                uiScope.launch {
                    val path = withContext(Dispatchers.IO) { LocalAuthManager.saveAvatarBytes(ctx, bytes) }
                    Toast.makeText(
                        ctx,
                        if (path != null) "Foto profil diperbarui" else "Gagal memperbarui foto profil",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    pendingBannerUri?.let { uri ->
        ValoraImageCropDialog(
            uri = uri,
            isAvatar = false,
            initialAspectRatio = BannerAspectRatio.fromId(custom.bannerAspectRatio),
            onDismiss = { pendingBannerUri = null },
            onConfirm = { bytes, chosenRatio ->
                pendingBannerUri = null
                uiScope.launch {
                    val path = withContext(Dispatchers.IO) {
                        ProfileCustomizationStore.saveBannerBytes(ctx, bytes, chosenRatio.id)
                    }
                    Toast.makeText(
                        ctx,
                        if (path != null) "Sampul profil diperbarui" else "Gagal memperbarui sampul profil",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    val cardBg = c.surface
    val borderCol = c.line

    Column(Modifier.fillMaxSize().background(c.background)) {
        ValoraBrandHeader(scope = scope, onBack = { scope.back() })
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = scope.bottomPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            // 1. Dynamic Hero Profile (adapts live to owner's layoutId: klasik | kartu | minimal | poster)
            item(key = "hero") {
                val badgeSymbol = custom.badgeOption.symbol
                val nameText = if (user != null) {
                    if (badgeSymbol != null) "@${user.username} $badgeSymbol" else "@${user.username}"
                } else {
                    "VALORA"
                }

                val avatarWithCamera: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { avatarSize ->
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ProfileRing(
                            ringId = custom.ringId,
                            size = avatarSize,
                            modifier = Modifier.clickable { avatarPicker.launch("image/*") },
                        ) {
                            val avatarPath = user?.avatarPath
                            if (avatarPath != null && File(avatarPath).exists()) {
                                AsyncImage(
                                    model = File(avatarPath),
                                    contentDescription = "Foto profil",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            } else {
                                Text(
                                    text = user?.initial ?: "V",
                                    style = Ts.rowTitle.copy(fontSize = (avatarSize.value * 0.3f).sp, fontWeight = FontWeight.Bold),
                                    color = c.text,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .zIndex(3f)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                                .border(2.dp, c.background, CircleShape)
                                .clickable { avatarPicker.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Image, contentDescription = "Ganti foto", tint = c.onAccent, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                val actionPills: @Composable () -> Unit = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.surfaceHigh)
                                .border(1.dp, c.line, CircleShape)
                                .clickable { scope.open(Route.Feature(PUBLIC_PROFILE_SCREEN)) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AuIcons.Sparkles, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Ganti cincin",
                                style = Ts.rowTitleSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = c.text,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.surfaceHigh)
                                .border(1.dp, c.line, CircleShape)
                                .clickable { scope.open(Route.Feature(USER_SEARCH_SCREEN)) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AuIcons.Search, contentDescription = null, tint = c.text, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Cari pengguna",
                                style = Ts.rowTitleSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = c.text,
                            )
                        }
                    }
                }

                val syncPill: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.surfaceHigh.copy(alpha = 0.7f))
                            .border(1.dp, c.line, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (user != null) Color(0xFF34D399) else c.muted),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (user != null) "Tersinkron dengan akun" else "Mode lokal",
                            style = Ts.caption.copy(fontSize = 12.sp),
                            color = c.muted,
                        )
                    }
                }

                when (custom.layoutId) {
                    "minimal" -> {
                        // Layout Minimal: bersih, sederhana, fokus identitas & informasi penting
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                avatarWithCamera(84.dp)
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = nameText,
                                            style = Ts.rowTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                                            color = c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (user?.isAdmin == true) {
                                            Spacer(Modifier.width(8.dp))
                                            AdminRoleBadge()
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    syncPill()
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            actionPills()
                        }
                    }

                    "kartu" -> {
                        // Layout Kartu: pendekatan kartu modern terpisah dengan banner terintegrasi di dalam kartu
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(cardBg)
                                .border(1.dp, custom.accentColor.copy(alpha = 0.25f), RoundedCornerShape(26.dp)),
                        ) {
                            val bannerRatio = BannerAspectRatio.fromId(custom.bannerAspectRatio)
                            val bannerFile = custom.bannerPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when {
                                            bannerRatio.ratio != null -> Modifier.aspectRatio(bannerRatio.ratio)
                                            bannerFile != null -> Modifier
                                            else -> Modifier.height(148.dp)
                                        },
                                    ),
                            ) {
                                if (bannerFile != null) {
                                    AsyncImage(
                                        model = bannerFile,
                                        contentDescription = "Banner profil",
                                        contentScale = if (bannerRatio.ratio == null) ContentScale.FillWidth else ContentScale.Crop,
                                        modifier = if (bannerRatio.ratio == null) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        Modifier.matchParentSize().background(
                                            Brush.horizontalGradient(
                                                listOf(custom.accentColor.copy(alpha = if (c.dark) 0.42f else 0.20f), c.surfaceHigh),
                                            ),
                                        ),
                                    )
                                }
                                Box(
                                    Modifier.matchParentSize().background(
                                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, cardBg.copy(alpha = 0.85f))),
                                    ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .clickable { bannerPicker.launch("image/*") }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(AuIcons.Image, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Ubah banner", style = Ts.caption.copy(fontSize = 11.sp), color = Color.White)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                avatarWithCamera(104.dp)
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = nameText,
                                        style = Ts.rowTitle.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                                        color = c.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (user?.isAdmin == true) {
                                        Spacer(Modifier.width(8.dp))
                                        AdminRoleBadge()
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                syncPill()
                                Spacer(Modifier.height(12.dp))
                                actionPills()
                            }
                        }
                    }

                    "poster" -> {
                        // Layout Poster: banner tinggi penuh & tipografi poster berani
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .border(1.dp, c.line, RoundedCornerShape(28.dp)),
                        ) {
                            val bannerRatio = BannerAspectRatio.fromId(custom.bannerAspectRatio)
                            val bannerFile = custom.bannerPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when {
                                            bannerRatio.ratio != null -> Modifier.aspectRatio(bannerRatio.ratio)
                                            else -> Modifier.height(340.dp)
                                        },
                                    ),
                            ) {
                                if (bannerFile != null) {
                                    AsyncImage(
                                        model = bannerFile,
                                        contentDescription = "Banner poster",
                                        contentScale = if (bannerRatio.ratio == null) ContentScale.Fit else ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        Modifier.fillMaxSize().background(
                                            Brush.verticalGradient(
                                                listOf(custom.accentColor.copy(alpha = if (c.dark) 0.48f else 0.22f), c.surface, c.background),
                                            ),
                                        ),
                                    )
                                }
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.88f)),
                                        ),
                                    ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                        .clickable { bannerPicker.launch("image/*") }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(AuIcons.Image, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ubah banner", style = Ts.caption.copy(fontSize = 12.sp), color = Color.White)
                                }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    avatarWithCamera(114.dp)
                                    Spacer(Modifier.height(12.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = nameText,
                                            style = Ts.rowTitle.copy(fontSize = 25.sp, fontWeight = FontWeight.ExtraBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (user?.isAdmin == true) {
                                            Spacer(Modifier.width(8.dp))
                                            AdminRoleBadge()
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    syncPill()
                                    Spacer(Modifier.height(12.dp))
                                    actionPills()
                                }
                            }
                        }
                    }

                    else -> {
                        // Layout Klasik (default)
                        Box(Modifier.fillMaxWidth()) {
                            val bannerRatio = BannerAspectRatio.fromId(custom.bannerAspectRatio)
                            val bannerFile = custom.bannerPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when {
                                            bannerRatio.ratio != null -> Modifier.aspectRatio(bannerRatio.ratio)
                                            bannerFile != null -> Modifier
                                            else -> Modifier.height(216.dp)
                                        },
                                    ),
                            ) {
                                if (bannerFile != null) {
                                    AsyncImage(
                                        model = bannerFile,
                                        contentDescription = "Banner profil",
                                        contentScale = if (bannerRatio.ratio == null) ContentScale.FillWidth else ContentScale.Crop,
                                        modifier = if (bannerRatio.ratio == null) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        custom.accentColor.copy(alpha = 0.38f),
                                                        c.surface,
                                                        c.background,
                                                    ),
                                                ),
                                            ),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Black.copy(alpha = 0.35f),
                                                    Color.Black.copy(alpha = 0.25f),
                                                    c.background,
                                                ),
                                            ),
                                        ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 12.dp, end = 16.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .clickable { bannerPicker.launch("image/*") }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(AuIcons.Image, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Ubah banner",
                                        style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        color = Color.White,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 136.dp, start = 20.dp, end = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                avatarWithCamera(112.dp)
                                Spacer(Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = nameText,
                                        style = Ts.rowTitle.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                                        color = c.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (user?.isAdmin == true) {
                                        Spacer(Modifier.width(8.dp))
                                        AdminRoleBadge()
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                syncPill()
                                Spacer(Modifier.height(12.dp))
                                actionPills()
                            }
                        }
                    }
                }
            }

            // 2. Three Stat Cards (Favorit, Playlist, Riwayat) + Album/Artist summary
            item(key = "stats") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileStatCard(
                            icon = AuIcons.HeartFilled,
                            iconTint = c.text.copy(alpha = 0.78f),
                            value = likedSongs.size.toString(),
                            label = "Favorit",
                            modifier = Modifier.weight(1f),
                            onClick = { scope.open(Route.Library) },
                        )
                        ProfileStatCard(
                            icon = AuIcons.PlaylistPlay,
                            iconTint = c.text.copy(alpha = 0.78f),
                            value = playlists.size.toString(),
                            label = "Playlist",
                            modifier = Modifier.weight(1f),
                            onClick = { scope.open(Route.Library) },
                        )
                        ProfileStatCard(
                            icon = AuIcons.History,
                            iconTint = c.text.copy(alpha = 0.78f),
                            value = playCount.toString(),
                            label = "Riwayat",
                            modifier = Modifier.weight(1f),
                            onClick = { scope.open(Route.Feature(YtScreens.HISTORY)) },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${albums.size} album · ${artists.size} artis tersimpan",
                        style = Ts.caption.copy(fontSize = 12.sp),
                        color = c.muted,
                    )
                }
            }

            // 3. Streak & Recap Banner (opens StatsScreen -> Streak, Recap, Story, Poster)
            item(key = "streak") {
                Spacer(Modifier.height(16.dp))
                StreakBanner(scope)
            }

            // 4. | Akun grouped card
            item(key = "akun_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp),
                ) {
                    ProfileSectionHeading("Akun")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp)),
                    ) {
                        AccountActionRow(
                            icon = AuIcons.Search,
                            title = "Cari pengguna",
                            subtitle = "Temukan akun VALORA lain berdasarkan username",
                            onClick = { scope.open(Route.Feature(USER_SEARCH_SCREEN)) },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.User,
                            title = "Ganti foto profil",
                            subtitle = "Pilih dari galeri",
                            onClick = { avatarPicker.launch("image/*") },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.Trash,
                            title = "Hapus foto profil",
                            subtitle = if (user?.avatarPath != null) "Kembali ke inisial akun" else "Belum ada foto profil",
                            onClick = {
                                if (user?.avatarPath != null) {
                                    LocalAuthManager.removeAvatar(ctx)
                                    Toast.makeText(ctx, "Foto profil dihapus", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.Image,
                            title = "Ganti banner profil",
                            subtitle = "Foto lebar di puncak profilmu",
                            onClick = { bannerPicker.launch("image/*") },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.Trash,
                            title = "Hapus banner profil",
                            subtitle = if (custom.bannerPath != null) "Kembali ke latar bawaan" else "Belum ada banner profil",
                            onClick = {
                                if (custom.bannerPath != null) {
                                    ProfileCustomizationStore.removeBanner(ctx)
                                    Toast.makeText(ctx, "Banner profil dihapus", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    ProfileCustomizationStore.update(ctx) { it.copy(publicVisible = !it.publicVisible) }
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(c.surfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AuIcons.Globe, contentDescription = null, tint = Au.colors.text.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Profil terlihat pengguna lain", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Medium), color = c.text)
                                Text("Statistik dan lagu favorit tampil di Dengar Bersama", style = Ts.caption, color = c.muted)
                            }
                            Spacer(Modifier.width(10.dp))
                            AuSwitch(
                                checked = custom.publicVisible,
                                onCheckedChange = { v -> ProfileCustomizationStore.update(ctx) { it.copy(publicVisible = v) } },
                            )
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.Sync,
                            title = if (syncing) "Menyinkronkan..." else "Sinkronkan sekarang",
                            subtitle = "Kirim dan ambil data terbaru dari akun",
                            onClick = {
                                if (!syncing) {
                                    syncing = true
                                    uiScope.launch {
                                        val ok = withContext(Dispatchers.IO) { LocalAuthManager.syncNow(ctx) }
                                        syncing = false
                                        Toast.makeText(
                                            ctx,
                                            if (ok) "Akun berhasil disinkronkan" else "Gagal menyinkronkan akun",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        )
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        AccountActionRow(
                            icon = AuIcons.Settings,
                            title = stringResource(R.string.settings),
                            subtitle = "Audio, tampilan, dan preferensi aplikasi",
                            onClick = { scope.open(Route.Settings()) },
                        )
                        if (user != null) {
                            HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                            AccountActionRow(
                                icon = AuIcons.Logout,
                                title = "Keluar",
                                subtitle = "@${user.username}",
                                titleColor = c.error,
                                iconTint = c.error,
                                showChevron = false,
                                onClick = { confirmLogout = true },
                            )
                        }
                    }
                }
            }

            // 5. | Hubungkan akun (YouTube Music & Spotify)
            item(key = "connect_accounts") {
                val ytSession by YtSession.state.collectAsState()
                val hasSpotify = YtScreens.exists(YtScreens.SPOTIFY)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp),
                ) {
                    ProfileSectionHeading("Hubungkan akun")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp)),
                    ) {
                        val ytConnected = ytSession != null
                        ConnectedServiceRow(
                            title = stringResource(R.string.account_youtube_music),
                            subtitle = if (ytConnected) {
                                ytSession?.name?.let { "Terhubung sebagai $it" } ?: "Terhubung"
                            } else {
                                "Sinkronkan perpustakaan & playlist"
                            },
                            pillText = if (ytConnected) "Kelola" else "Hubungkan",
                            connected = ytConnected,
                            mark = { YouTubeMusicMark(Modifier.size(36.dp)) },
                            onClick = { scope.open(Route.Feature(if (ytConnected) YtScreens.ACCOUNT else YtScreens.SIGN_IN)) },
                        )
                        if (hasSpotify) {
                            HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                            val spApi = SpotifyFeature.api
                            val spConnected by spApi.session.connected.collectAsState()
                            val spProfile by spApi.profile.collectAsState()
                            ConnectedServiceRow(
                                title = stringResource(R.string.spotify_title),
                                subtitle = if (spConnected) {
                                    spProfile?.name?.let { "Terhubung sebagai $it" } ?: "Terhubung"
                                } else {
                                    "Impor playlist & lagu favoritmu"
                                },
                                pillText = if (spConnected) "Kelola" else "Hubungkan",
                                connected = spConnected,
                                mark = {
                                    Icon(
                                        ConnectIcons.SpotifyMark,
                                        contentDescription = null,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.size(36.dp),
                                    )
                                },
                                onClick = { scope.openIfExists(YtScreens.SPOTIFY) },
                            )
                        }
                    }
                }
            }

            // 6. | Terakhir diputar (horizontal recently played strip)
            if (recentSongs.isNotEmpty()) {
                item(key = "recent_played") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            ProfileSectionHeading(
                                title = "Terakhir diputar",
                                trailing = {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { scope.open(Route.Feature(YtScreens.HISTORY)) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Lihat semua", style = Ts.caption, color = c.muted)
                                        Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        val tracks = remember(recentSongs) { recentSongs.map { it.toTrack() } }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(recentSongs, key = { _, s -> s.id }) { idx, song ->
                                Column(
                                    modifier = Modifier
                                        .width(140.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { scope.player.playList(tracks, idx) },
                                ) {
                                    AsyncImage(
                                        model = song.thumbnailUrl,
                                        contentDescription = song.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(140.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(c.surfaceHigh),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = song.title,
                                        style = Ts.rowTitleSmall.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                        color = c.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = song.artistNames,
                                        style = Ts.caption.copy(fontSize = 11.sp),
                                        color = c.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = c.sheet,
            titleContentColor = c.text,
            textContentColor = c.muted,
            title = { Text("Keluar dari akun?", style = Ts.rowTitle.copy(fontWeight = FontWeight.Bold)) },
            text = { Text("Kamu bisa masuk lagi kapan saja dengan username dan password akun VALORA-mu.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        scope.player.dismiss()
                        LocalAuthManager.logout(ctx)
                    },
                ) {
                    Text("Keluar", color = c.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("Batal", color = c.text)
                }
            },
        )
    }
}

@Composable
private fun ProfileStatCard(
    icon: ImageVector,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = Au.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Au.colors.surface)
            .border(1.dp, Au.colors.line, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = Ts.rowTitle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
            color = c.text,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = Ts.caption.copy(fontSize = 12.sp),
            color = c.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun AccountActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    titleColor: Color = Au.colors.text,
    iconTint: Color = Au.colors.muted,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Au.colors
    val isDestructive = titleColor != Au.colors.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (isDestructive) Au.colors.errorContainer else Au.colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (isDestructive) iconTint else Au.colors.text.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = titleColor)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = Ts.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showChevron) {
            Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ConnectedServiceRow(
    title: String,
    subtitle: String,
    pillText: String,
    connected: Boolean,
    mark: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val c = Au.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text)
            Text(subtitle, style = Ts.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (connected) c.surfaceHigh else c.accent)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = pillText,
                style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = if (connected) c.text else c.onAccent,
            )
        }
    }
}

/** Kept so older callers compile: an empty spacer of [h] dp. */
@Composable
internal fun Gap(h: Int) = Spacer(Modifier.height(h.dp))
