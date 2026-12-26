package com.valora.music.feature.you

import android.util.Base64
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.valora.music.core.feature.ScreenScope
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.feature.account.local.PublicValoraUser
import com.valora.music.ui.components.Ts
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.nav.Route
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val USER_SEARCH_SCREEN = "valora_user_search"

@Composable
internal fun UserSearchScreen(scope: ScreenScope) {
    val ctx = LocalContext.current
    val c = Au.colors
    val activeUser = LocalAuthManager.currentUser

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var users by remember { mutableStateOf<List<PublicValoraUser>>(emptyList()) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var selectedUsername by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query, retryNonce) {
        if (query.isNotBlank()) delay(260L)
        loading = true
        errorMsg = null
        val result = withContext(Dispatchers.IO) {
            LocalAuthManager.searchUsers(query.trim(), limit = 25)
        }
        users = result.users
        errorMsg = result.error
        loading = false
    }

    val cardBg = c.surface
    val borderCol = Color.White.copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(c.surfaceHigh)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .clickable { scope.back() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AuIcons.Back, contentDescription = "Kembali", tint = c.text, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Cari pengguna",
                        style = Ts.rowTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = c.text,
                    )
                    Text(
                        text = "Temukan akun VALORA berdasarkan username",
                        style = Ts.caption,
                        color = c.muted,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Search input box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AuIcons.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Ketik username (contoh: admin)...",
                            style = Ts.rowTitleSmall,
                            color = c.muted,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = Ts.rowTitleSmall.copy(color = c.text),
                        cursorBrush = SolidColor(c.text),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { query = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AuIcons.Close, contentDescription = "Hapus", tint = c.text, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Results area
        Box(Modifier.fillMaxSize()) {
            when {
                loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = c.text, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Mencari pengguna...", style = Ts.caption, color = c.muted)
                    }
                }
                errorMsg != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = errorMsg ?: "Gagal memuat pengguna.",
                            style = Ts.rowTitleSmall,
                            color = c.muted,
                        )
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { retryNonce++ }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Coba lagi",
                                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black,
                            )
                        }
                    }
                }
                users.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(AuIcons.User, contentDescription = null, tint = c.muted.copy(alpha = 0.6f), modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (query.isBlank()) "Belum ada pengguna terdaftar" else "Pengguna \"${query.trim()}\" tidak ditemukan",
                            style = Ts.rowTitleSmall,
                            color = c.muted,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 4.dp,
                            bottom = scope.bottomPadding.calculateBottomPadding() + 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "section_label") {
                            Text(
                                text = if (query.isBlank()) "Pengguna terdaftar (${users.size})" else "Hasil pencarian (${users.size})",
                                style = Ts.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = c.muted,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                        items(users, key = { it.username.lowercase() }) { item ->
                            val isSelf = activeUser != null && activeUser.username.equals(item.username, ignoreCase = true)
                            // Always render the PROFILE OWNER'S actual ringId (never the viewer's!)
                            val ownerRingId = ProfileRingCatalog.resolve(item.ringId).id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(cardBg)
                                    .border(
                                        1.dp,
                                        if (item.isAdmin) Color(0xFFF59E0B).copy(alpha = 0.35f) else borderCol,
                                        RoundedCornerShape(18.dp),
                                    )
                                    .clickable { selectedUsername = item.username }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProfileRing(ringId = ownerRingId, size = 48.dp) {
                                    RemoteImageOrInitial(
                                        imageUrl = item.avatarUrl,
                                        localPath = if (isSelf) activeUser?.avatarPath else null,
                                        initial = item.initial,
                                        contentDescription = "@${item.username}",
                                        textSizeSp = 17,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "@${item.username}",
                                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (item.isAdmin) {
                                            Spacer(Modifier.width(6.dp))
                                            AdminRoleBadge()
                                        } else if (isSelf) {
                                            Spacer(Modifier.width(6.dp))
                                            SelfTagBadge()
                                        }
                                    }
                                    val joined = formatJoinDate(item.createdAt)
                                    Text(
                                        text = if (joined != null) "Bergabung $joined" else "Pengguna VALORA",
                                        style = Ts.caption,
                                        color = c.muted,
                                        maxLines = 1,
                                    )
                                }
                                Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Fresh server-fetched profile dialog using strictly the PROFILE OWNER'S banner, ring, flame, privacy & layout
    selectedUsername?.let { targetUsername ->
        PublicOwnerProfileDialog(
            username = targetUsername,
            isSelf = activeUser != null && activeUser.username.equals(targetUsername, ignoreCase = true),
            selfAvatarPath = if (activeUser != null && activeUser.username.equals(targetUsername, ignoreCase = true)) activeUser.avatarPath else null,
            onDismiss = { selectedUsername = null },
            onOpenOwnProfile = {
                selectedUsername = null
                scope.open(Route.You)
            },
        )
    }
}

/**
 * Displays another user's public profile fetched freshly from `GET /api/users/profile?username=<owner>`.
 * Strictly applies the PROFILE OWNER'S banner, active ring, active flame style, privacy rules,
 * and chosen layout (Klasik, Kartu, Minimal, Poster) — never the viewer's preferences.
 */
@Composable
private fun PublicOwnerProfileDialog(
    username: String,
    isSelf: Boolean,
    selfAvatarPath: String?,
    onDismiss: () -> Unit,
    onOpenOwnProfile: () -> Unit,
) {
    val ctx = LocalContext.current
    val c = Au.colors

    var loading by remember(username) { mutableStateOf(true) }
    var owner by remember(username) { mutableStateOf<PublicValoraUser?>(null) }
    var error by remember(username) { mutableStateOf<String?>(null) }

    LaunchedEffect(username) {
        loading = true
        error = null
        val res = withContext(Dispatchers.IO) {
            LocalAuthManager.fetchUserProfile(ctx, username)
        }
        owner = res.user
        error = res.error
        loading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(c.surface)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = c.text, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Memuat profil @$username...", style = Ts.caption, color = c.muted)
                }
            }
            return@Dialog
        }

        val u = owner
        if (u == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(c.surface)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(error ?: "Profil tidak ditemukan.", style = Ts.rowTitleSmall, color = c.muted)
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceHigh)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Tutup", style = Ts.rowTitleSmall, color = c.text)
                }
            }
            return@Dialog
        }

        val selfCustom = if (isSelf) {
            LaunchedEffect(username) { ProfileCustomizationStore.reloadForUser(ctx, username) }
            ProfileCustomizationStore.state
        } else {
            null
        }
        val effectiveRingId = selfCustom?.ringSpec?.id ?: u.ringId
        val effectiveAccentIdx = selfCustom?.accentColorIndex ?: u.accentColorIndex
        val effectiveBadgeId = selfCustom?.badgeId ?: u.badgeId
        val effectiveLayoutId = selfCustom?.layoutId ?: u.layoutId
        val effectiveBannerRatio = BannerAspectRatio.fromId(selfCustom?.bannerAspectRatio ?: u.bannerAspectRatio)
        val effectivePatternId = selfCustom?.patternId ?: u.patternId
        val effectiveBgOpacity = selfCustom?.bgOpacity ?: u.bgOpacity
        val effectiveFlameStyle = if (selfCustom != null) selfCustom.flameStyle else u.flameStyle
        val effectiveBio = if (selfCustom != null && selfCustom.bio.isNotBlank()) selfCustom.bio else u.bio
        val effectivePublicVisible = selfCustom?.publicVisible ?: u.publicVisible

        val ringSpec = ProfileRingCatalog.resolve(effectiveRingId)
        val accent = PROFILE_ACCENT_SWATCHES.getOrElse(effectiveAccentIdx) { ringSpec.tier.accentColor }
        val badgeOpt = PROFILE_BADGE_OPTIONS.firstOrNull { it.id == effectiveBadgeId }
        val displayHandle = if (!badgeOpt?.symbol.isNullOrBlank() && (isSelf || effectivePublicVisible)) {
            "@${u.username} ${badgeOpt?.symbol}"
        } else {
            "@${u.username}"
        }
        val joined = formatJoinDate(u.createdAt)
        val showDetails = isSelf || effectivePublicVisible
        val ownerLayout = if (showDetails) effectiveLayoutId else "minimal"
        val flameLevel = effectiveFlameStyle?.takeIf { it in Flames.DAYS.indices }

        val bannerComposable: @Composable (Modifier, ContentScale) -> Unit = { mod, scale ->
            val remoteModel = rememberDecodedImage(u.bannerUrl)
            val localBannerFile = selfCustom?.bannerPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) }
            val model: Any? = localBannerFile ?: remoteModel
            Box(mod) {
                if (showDetails && model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = "Banner @${u.username}",
                        contentScale = scale,
                        modifier = if (scale == ContentScale.FillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        (if (scale == ContentScale.FillWidth) Modifier.fillMaxWidth().height(112.dp) else Modifier.fillMaxSize())
                            .background(
                                Brush.verticalGradient(listOf(accent.copy(alpha = if (c.dark) 0.42f else 0.20f), c.surface)),
                            ),
                    )
                }
            }
        }

        val footerButton: @Composable () -> Unit = {
            if (isSelf) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.accent)
                        .clickable(onClick = onOpenOwnProfile)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Buka profilku", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.onAccent)
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceHigh)
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Tutup", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text)
                }
            }
        }

        val ownerMetaSection: @Composable () -> Unit = {
            if (!showDetails) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AuIcons.Lock, contentDescription = null, tint = c.muted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Profil ini bersifat privat", style = Ts.caption, color = c.muted)
                }
            } else {
                if (effectiveBio.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(effectiveBio, style = Ts.caption.copy(fontSize = 12.sp), color = c.text.copy(alpha = 0.85f), maxLines = 3)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surfaceHigh)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(ringSpec.name, style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = ringSpec.tier.accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Cincin ${ringSpec.tier.label}", style = Ts.caption.copy(fontSize = 10.sp), color = c.muted)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surfaceHigh)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val flameLabel = if (flameLevel != null) stringResource(Flames.NAMES[flameLevel]) else "${u.streakDays} hari"
                        Text(flameLabel, style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1)
                        Text("Gaya api", style = Ts.caption.copy(fontSize = 10.sp), color = c.muted)
                    }
                }
                if (joined != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Bergabung $joined · Layout ${ownerLayout.replaceFirstChar { it.uppercase() }}", style = Ts.caption.copy(fontSize = 11.sp), color = c.muted)
                }
            }
        }

        // Dynamic owner layout: poster | kartu | minimal | klasik
        when (ownerLayout) {
            "poster" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(c.surface)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp)),
                ) {
                    bannerComposable(Modifier.matchParentSize(), if (effectiveBannerRatio.ratio == null) ContentScale.Fit else ContentScale.Crop)
                    Box(
                        Modifier.matchParentSize().background(
                            Brush.verticalGradient(listOf(Color.Transparent, c.surface.copy(alpha = 0.58f), c.surface.copy(alpha = 0.94f))),
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AuIcons.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 128.dp, start = 20.dp, end = 20.dp, bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ProfileRing(ringId = ringSpec.id, size = 94.dp) {
                            RemoteImageOrInitial(u.avatarUrl, selfAvatarPath, u.initial, "@${u.username}", 30)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayHandle, style = Ts.rowTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold), color = Color.White)
                            if (u.isAdmin) { Spacer(Modifier.width(6.dp)); AdminRoleBadge() }
                        }
                        ownerMetaSection()
                        Spacer(Modifier.height(16.dp))
                        footerButton()
                    }
                }
            }

            "minimal" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(c.surface)
                        .border(1.dp, c.line, RoundedCornerShape(26.dp)),
                ) {
                    ProfilePatternBackdrop(
                        patternId = effectivePatternId,
                        accent = accent,
                        opacity = effectiveBgOpacity,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProfileRing(ringId = ringSpec.id, size = 68.dp) {
                            RemoteImageOrInitial(u.avatarUrl, selfAvatarPath, u.initial, "@${u.username}", 22)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(displayHandle, style = Ts.rowTitle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (u.isAdmin) { Spacer(Modifier.width(6.dp)); AdminRoleBadge() }
                            }
                            if (joined != null) {
                                Text("Bergabung $joined", style = Ts.caption, color = c.muted)
                            }
                        }
                        Box(
                            modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Close, contentDescription = "Tutup", tint = c.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                    ownerMetaSection()
                    Spacer(Modifier.height(16.dp))
                    footerButton()
                    }
                }
            }

            "kartu" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(c.surface)
                        .border(1.dp, accent.copy(alpha = 0.36f), RoundedCornerShape(26.dp)),
                ) {
                    ProfilePatternBackdrop(
                        patternId = effectivePatternId,
                        accent = accent,
                        opacity = effectiveBgOpacity,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(if (effectiveBannerRatio.ratio != null) Modifier.aspectRatio(effectiveBannerRatio.ratio) else Modifier)
                            .clip(RoundedCornerShape(18.dp)),
                    ) {
                        bannerComposable(
                            if (effectiveBannerRatio.ratio != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                            if (effectiveBannerRatio.ratio == null) ContentScale.FillWidth else ContentScale.Crop,
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surfaceHigh)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ProfileRing(ringId = ringSpec.id, size = 82.dp) {
                            RemoteImageOrInitial(u.avatarUrl, selfAvatarPath, u.initial, "@${u.username}", 26)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayHandle, style = Ts.rowTitle.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold), color = c.text)
                            if (u.isAdmin) { Spacer(Modifier.width(6.dp)); AdminRoleBadge() }
                        }
                        ownerMetaSection()
                    }
                    Spacer(Modifier.height(14.dp))
                    footerButton()
                    }
                }
            }

            else -> {
                // Layout Klasik
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(c.surface)
                        .border(1.dp, c.line, RoundedCornerShape(26.dp)),
                ) {
                    ProfilePatternBackdrop(
                        patternId = effectivePatternId,
                        accent = accent,
                        opacity = effectiveBgOpacity,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(if (effectiveBannerRatio.ratio != null) Modifier.aspectRatio(effectiveBannerRatio.ratio) else Modifier),
                    ) {
                        bannerComposable(
                            if (effectiveBannerRatio.ratio != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                            if (effectiveBannerRatio.ratio == null) ContentScale.FillWidth else ContentScale.Crop,
                        )
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, c.surface.copy(alpha = 0.85f))),
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ProfileRing(ringId = ringSpec.id, size = 86.dp) {
                            RemoteImageOrInitial(u.avatarUrl, selfAvatarPath, u.initial, "@${u.username}", 28)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayHandle, style = Ts.rowTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), color = c.text)
                            if (u.isAdmin) { Spacer(Modifier.width(8.dp)); AdminRoleBadge() }
                        }
                        ownerMetaSection()
                        Spacer(Modifier.height(16.dp))
                        footerButton()
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberDecodedImage(imageUrl: String?): Any? = remember(imageUrl) {
    when {
        imageUrl.isNullOrBlank() -> null
        imageUrl.startsWith("data:image/") && imageUrl.contains(";base64,") -> {
            runCatching { Base64.decode(imageUrl.substringAfter(";base64,"), Base64.DEFAULT) }.getOrNull()
        }
        imageUrl.startsWith("http://") || imageUrl.startsWith("https://") -> imageUrl
        else -> null
    }
}

@Composable
private fun RemoteImageOrInitial(
    imageUrl: String?,
    localPath: String?,
    initial: String,
    contentDescription: String,
    textSizeSp: Int,
) {
    val c = Au.colors
    val decoded = rememberDecodedImage(imageUrl)
    val model: Any? = remember(decoded, localPath) {
        when {
            !localPath.isNullOrBlank() && File(localPath).exists() -> File(localPath)
            else -> decoded
        }
    }
    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
    } else {
        Text(
            text = initial,
            style = Ts.rowTitle.copy(fontSize = textSizeSp.sp, fontWeight = FontWeight.Bold),
            color = c.text,
        )
    }
}

@Composable
internal fun AdminRoleBadge() {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFFF59E0B).copy(alpha = 0.18f))
            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = "ADMIN",
            style = Ts.caption.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp),
            color = Color(0xFFFBBF24),
        )
    }
}

@Composable
private fun SelfTagBadge() {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = "Kamu",
            style = Ts.caption.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.85f),
        )
    }
}

private fun formatJoinDate(createdAt: Long): String? {
    if (createdAt <= 0L) return null
    return runCatching {
        SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(createdAt))
    }.getOrNull()
}
