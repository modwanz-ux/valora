package com.valora.music.feature.you

import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    val c = Au.colors
    val activeUser = LocalAuthManager.currentUser
    val activeRingId = ProfileCustomizationStore.state.ringId

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var users by remember { mutableStateOf<List<PublicValoraUser>>(emptyList()) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var selectedUser by remember { mutableStateOf<PublicValoraUser?>(null) }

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

    val cardBg = Color(0xFF161619)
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
                        .background(Color(0xFF1A1A1E))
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
                            val ringId = when {
                                isSelf -> activeRingId
                                item.isAdmin -> ProfileRingTier.LEGENDA.id
                                else -> ProfileRingTier.BAWAAN.id
                            }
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
                                    .clickable { selectedUser = item }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProfileRing(ringId = ringId, size = 48.dp) {
                                    PublicUserAvatarImage(
                                        user = item,
                                        selfAvatarPath = if (isSelf) activeUser?.avatarPath else null,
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

    selectedUser?.let { picked ->
        val isSelf = activeUser != null && activeUser.username.equals(picked.username, ignoreCase = true)
        val ringId = when {
            isSelf -> activeRingId
            picked.isAdmin -> ProfileRingTier.LEGENDA.id
            else -> ProfileRingTier.BAWAAN.id
        }
        PublicUserProfileDialog(
            user = picked,
            isSelf = isSelf,
            selfAvatarPath = if (isSelf) activeUser?.avatarPath else null,
            ringId = ringId,
            onDismiss = { selectedUser = null },
            onOpenOwnProfile = {
                selectedUser = null
                scope.open(Route.You)
            },
        )
    }
}

@Composable
private fun PublicUserProfileDialog(
    user: PublicValoraUser,
    isSelf: Boolean,
    selfAvatarPath: String?,
    ringId: String,
    onDismiss: () -> Unit,
    onOpenOwnProfile: () -> Unit,
) {
    val c = Au.colors
    val ringTier = ProfileRingTier.fromId(ringId)
    val joined = formatJoinDate(user.createdAt)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF141417))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ringTier.accentColor.copy(alpha = 0.42f),
                                Color(0xFF141417),
                            ),
                        ),
                    ),
            ) {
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
                ProfileRing(ringId = ringId, size = 86.dp) {
                    PublicUserAvatarImage(user = user, selfAvatarPath = selfAvatarPath, textSizeSp = 28)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "@${user.username}",
                        style = Ts.rowTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = c.text,
                    )
                    if (user.isAdmin) {
                        Spacer(Modifier.width(8.dp))
                        AdminRoleBadge()
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (user.isAdmin) "Administrator VALORA · Semua fitur terbuka" else "Pengguna VALORA",
                    style = Ts.caption,
                    color = if (user.isAdmin) Color(0xFFF59E0B) else c.muted,
                )
                if (joined != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Bergabung $joined",
                        style = Ts.caption,
                        color = c.muted,
                    )
                }

                Spacer(Modifier.height(18.dp))

                if (isSelf) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable(onClick = onOpenOwnProfile)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Buka profilku",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.Black,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF232329))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onDismiss)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Tutup",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.text,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicUserAvatarImage(
    user: PublicValoraUser,
    selfAvatarPath: String?,
    textSizeSp: Int,
) {
    val c = Au.colors
    val model: Any? = remember(user.avatarUrl, selfAvatarPath) {
        when {
            !selfAvatarPath.isNullOrBlank() && File(selfAvatarPath).exists() -> File(selfAvatarPath)
            !user.avatarUrl.isNullOrBlank() && user.avatarUrl.startsWith("data:image/") && user.avatarUrl.contains(";base64,") -> {
                runCatching {
                    Base64.decode(user.avatarUrl.substringAfter(";base64,"), Base64.DEFAULT)
                }.getOrNull()
            }
            !user.avatarUrl.isNullOrBlank() && (user.avatarUrl.startsWith("http://") || user.avatarUrl.startsWith("https://")) -> {
                user.avatarUrl
            }
            else -> null
        }
    }
    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = "@${user.username}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
    } else {
        Text(
            text = user.initial,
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
