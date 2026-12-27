package com.valora.music.ui.components

import com.valora.music.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.feature.you.ProfileBannerMedia
import com.valora.music.feature.you.ProfileCustomizationStore
import com.valora.music.feature.you.ProfilePatternBackdrop
import com.valora.music.feature.you.ProfileRing
import com.valora.music.feature.you.USER_SEARCH_SCREEN
import java.io.File
import com.valora.music.core.feature.ScreenScope
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.nav.LocalNavigator
import com.valora.music.ui.nav.Navigator
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.settings.RefSettingsIcons
import com.valora.music.ui.theme.Au

/**
 * Shared top header matching reference:
 * Left: optional clean minimalist back chevron, glossy V logo box + VALORA / Music.
 * Right: segmented [Equalizer | Play] pill, circular Search button, circular Profile Avatar (with ring, opens quick menu).
 */
@Composable
fun ValoraBrandHeader(
    scope: ScreenScope,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val c = Au.colors
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val pillBg = c.surfaceHigh
    val borderCol = c.line
    var showProfileMenu by remember { mutableStateOf(false) }

    val activeUsername = LocalAuthManager.currentUser?.username
    LaunchedEffect(activeUsername) { ProfileCustomizationStore.reloadForUser(ctx, activeUsername) }
    val ringId = ProfileCustomizationStore.state.ringId

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            val backInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clickable(backInteractions, null, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AuIcons.Back, contentDescription = "Kembali", tint = c.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
        }

        // Brand Logo Box + Title
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(pillBg)
                .border(1.dp, borderCol, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            ValoraWaveformGlyph(color = c.text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "VALORA",
                style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                color = c.text,
                maxLines = 1,
            )
            Text(
                text = "Music",
                style = Ts.caption.copy(fontSize = 11.sp),
                color = c.muted,
                maxLines = 1,
            )
        }

        Spacer(Modifier.weight(1f))

        // Segmented [Equalizer | Play] pill
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, borderCol, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val eqInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(c.accent)
                    .clickable(eqInteractions, null) { scope.open(Route.Feature(YtScreens.EQUALIZER)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(RefSettingsIcons.SlidersVertical, contentDescription = "Equalizer", tint = c.onAccent, modifier = Modifier.size(18.dp))
            }
            val videoInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(videoInteractions, null) { com.valora.music.ui.video.ValoraMode.switchToVideo() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AuIcons.Play,
                    contentDescription = "Mode Video",
                    tint = c.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Circular Search button
        val searchInteractions = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, borderCol, CircleShape)
                .clickable(searchInteractions, null) { nav?.select(Navigator.TAB_SEARCH) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Search, contentDescription = "Search", tint = c.muted, modifier = Modifier.size(19.dp))
        }

        Spacer(Modifier.width(8.dp))

        // Circular Profile Avatar -> shows logged-in user's photo with selected ring & opens Quick-Menu Dialog
        val localUser = LocalAuthManager.currentUser
        val profileInteractions = remember { MutableInteractionSource() }
        val headerAvatarFile = remember(localUser?.avatarPath) {
            localUser?.avatarPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) }
        }
        ProfileRing(
            ringId = ringId,
            size = 40.dp,
            animate = false,
            modifier = Modifier.clickable(profileInteractions, null) { showProfileMenu = true },
        ) {
            if (headerAvatarFile != null) {
                AsyncImage(
                    model = headerAvatarFile,
                    contentDescription = "Profil",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(pillBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = localUser?.initial ?: "V",
                        style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.text,
                    )
                }
            }
        }
    }

    if (showProfileMenu) {
        ValoraProfileQuickDialog(
            scope = scope,
            ringId = ringId,
            onDismiss = { showProfileMenu = false },
            onProfile = {
                showProfileMenu = false
                scope.open(Route.You)
            },
            onSearchUsers = {
                showProfileMenu = false
                scope.open(Route.Feature(USER_SEARCH_SCREEN))
            },
            onSettings = {
                showProfileMenu = false
                scope.open(Route.Settings())
            },
            onLogout = {
                showProfileMenu = false
                scope.player.dismiss()
                LocalAuthManager.logout(ctx)
            },
        )
    }
}

@Composable
private fun ValoraProfileQuickDialog(
    scope: ScreenScope,
    ringId: String,
    onDismiss: () -> Unit,
    onProfile: () -> Unit,
    onSearchUsers: () -> Unit,
    onSettings: () -> Unit,
    onLogout: () -> Unit,
) {
    val c = Au.colors
    val user = LocalAuthManager.currentUser
    val likedSongs by remember(scope.graph) { scope.graph.db.songs().liked() }.collectAsState(emptyList())
    val playCount by remember(scope.graph) { scope.graph.db.ytYou().playCount() }.collectAsState(0)

    val cardBg = c.surfaceHigh
    val borderCol = c.line
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(c.sheet)
                .border(1.dp, borderCol, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cardBg)
                        .border(1.dp, borderCol, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ValoraWaveformGlyph(color = c.text, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "VALORA",
                    style = Ts.rowTitle.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                    color = c.text,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AuIcons.Close, contentDescription = "Tutup", tint = c.muted, modifier = Modifier.size(20.dp))
                }
            }

            // Card 1: Unified DeveloperBanner-style Hero Profile (full-bleed Photo/GIF/Video, name bottom-left, ringed avatar bottom-right)
            val custom = ProfileCustomizationStore.state
            val badgeSym = custom.badgeOption.symbol
            val handleLabel = if (user != null) {
                if (!badgeSym.isNullOrBlank()) "@${user.username} $badgeSym" else "@${user.username}"
            } else {
                "Profil & Statistik"
            }
            val statsLabel = "${likedSongs.size} favorit · $playCount riwayat"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .clickable(onClick = onProfile),
            ) {
                ProfileBannerMedia(
                    localPath = if (custom.showBanner) custom.bannerPath else null,
                    fallbackBrush = Brush.verticalGradient(
                        listOf(custom.accentColor.copy(alpha = 0.42f), cardBg),
                    ),
                    contentDescription = "Sampul profil",
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.38f to Color.Transparent,
                                0.72f to c.sheet.copy(alpha = 0.85f),
                                0.94f to c.sheet,
                                1.0f to c.sheet,
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 98.dp),
                ) {
                    Text(
                        text = handleLabel,
                        style = Ts.rowTitle.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                        color = c.text,
                        maxLines = 1,
                    )
                    Text(
                        text = statsLabel,
                        style = Ts.caption.copy(fontSize = 12.sp),
                        color = c.muted,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                ) {
                    val dlgAvatarFile = remember(user?.avatarPath) {
                        user?.avatarPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) }
                    }
                    ProfileRing(ringId = ringId, size = 72.dp) {
                        if (dlgAvatarFile != null) {
                            AsyncImage(
                                model = dlgAvatarFile,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize().background(cardBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(user?.initial ?: "V", style = Ts.rowTitle.copy(fontWeight = FontWeight.Bold), color = c.text)
                            }
                        }
                    }
                }
            }

            // Card 1b: Cari pengguna
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                    .clickable(onClick = onSearchUsers)
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AuIcons.Search, contentDescription = null, tint = c.text, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text("Cari pengguna", style = Ts.rowTitle, color = c.text, modifier = Modifier.weight(1f))
                Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
            }

            // Card 2: Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                    .clickable(onClick = onSettings)
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(RefSettingsIcons.SlidersHorizontal, contentDescription = null, tint = c.text, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text("Pengaturan", style = Ts.rowTitle, color = c.text, modifier = Modifier.weight(1f))
                Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
            }

            // Card 3: Logout
            if (user != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.errorContainer)
                        .border(1.dp, c.error.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                        .clickable(onClick = onLogout)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Keluar", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.error, modifier = Modifier.weight(1f))
                    Text("@${user.username}", style = Ts.caption, color = c.error.copy(alpha = 0.75f))
                }
            }
        }
    }
}

@Composable
internal fun ValoraWaveformGlyph(color: Color, modifier: Modifier = Modifier) {
    // Renders the custom glossy Valora "V" logo (scaled to fill past adaptive-icon safe padding)
    Image(
        painter = painterResource(R.drawable.ic_launcher_valora_fg),
        contentDescription = "Valora",
        contentScale = ContentScale.Fit,
        modifier = modifier.graphicsLayer {
            scaleX = 1.55f
            scaleY = 1.55f
        },
    )
}
