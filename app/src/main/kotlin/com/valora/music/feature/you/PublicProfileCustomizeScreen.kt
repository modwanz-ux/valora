package com.valora.music.feature.you

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.valora.music.R
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import com.valora.music.core.db.SongEntity
import com.valora.music.core.feature.ScreenScope
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.ui.components.AuSwitch
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraBrandHeader
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun PublicProfileCustomizeScreen(scope: ScreenScope) {
    val ctx = LocalContext.current
    val c = Au.colors
    val user = LocalAuthManager.currentUser
    val isAdmin = LocalAuthManager.isAdmin
    LaunchedEffect(user?.username) { ProfileCustomizationStore.reloadForUser(ctx, user?.username) }
    val custom = ProfileCustomizationStore.state
    val streak by Streak.state.collectAsState()
    val likedSongs by remember(scope.graph) { scope.graph.db.songs().liked() }.collectAsState(emptyList())
    val artists by remember(scope.graph) { scope.graph.db.artists().followed() }.collectAsState(emptyList())
    val history by remember(scope.graph) { scope.graph.db.ytYou().history(40) }.collectAsState(emptyList())
    var weeklyMinutes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(scope.graph) {
        val weekAgo = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
        val ms = withContext(Dispatchers.IO) { runCatching { scope.graph.db.ytYou().playedMsSince(weekAgo) }.getOrDefault(0L) }
        weeklyMinutes = ms / 60_000L
    }

    var showThemeSongPicker by remember { mutableStateOf(false) }
    var noticeBanner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(noticeBanner) {
        if (noticeBanner != null) {
            delay(2400L)
            noticeBanner = null
        }
    }
    val bestStreakDays = maxOf(streak?.count ?: 0, streak?.longest ?: 0)

    val cardBg = c.surface
    val borderCol = Color.White.copy(alpha = 0.08f)

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize()) {
            ValoraBrandHeader(scope = scope, onBack = { scope.back() })
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = scope.bottomPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header matching video reference 00:12
            item(key = "header") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = "Profil publik",
                        style = Ts.rowTitle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                        color = c.text,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Atur bagaimana profilmu terlihat oleh pengguna lain di Dengar Bersama.",
                        style = Ts.caption.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        color = c.muted,
                    )
                }
            }

            // | Pratinjau langsung
            item(key = "preview") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Pratinjau langsung")
                    Spacer(Modifier.height(10.dp))
                    PublicProfileLivePreviewCard(
                        custom = custom,
                        username = user?.username ?: "pengguna",
                        avatarPath = user?.avatarPath,
                        initial = user?.initial ?: "V",
                        streak = streak,
                        likedSongs = likedSongs,
                        artists = artists.map { it.name },
                        weeklyMinutes = weeklyMinutes,
                    )
                }
            }

            // | Hadiah recap
            item(key = "recap_rewards") {
                val claimedCount = custom.effectiveClaimedCount(isAdmin)
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Hadiah recap")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                            .clickable { scope.open(Route.Feature(YtScreens.STATS)) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Sparkles, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Klaim hadiah di halaman Recap", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text)
                            Text(if (isAdmin) "5 dari 5 hadiah terbuka (Akses Admin)" else "$claimedCount dari 5 hadiah diklaim", style = Ts.caption, color = if (isAdmin) Color(0xFFFBBF24) else c.muted)
                        }
                        Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // | Cincin & lencana
            item(key = "rings_badges") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Cincin & lencana")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp))
                            .padding(vertical = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Cincin foto (25 koleksi)",
                                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.text,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${custom.ringSpec.name} · ${custom.ringTier.label}",
                                style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = custom.ringTier.accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(14.dp))

                        // 6-tier grouped ring catalog: Bawaan, Biasa, Langka, Epik, Mistik, Legenda
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            ProfileRingTier.ALL.forEach { tier ->
                                val tierRings = ProfileRingCatalog.byTier(tier)
                                val tierUnlocked = custom.isTierClaimed(tier, isAdmin)
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(tier.accentColor.copy(alpha = 0.16f))
                                                .border(1.dp, tier.accentColor.copy(alpha = 0.45f), CircleShape)
                                                .padding(horizontal = 10.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = "${tier.badgeSymbol} ${tier.label}",
                                                style = Ts.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                                color = tier.accentColor,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${tierRings.size} cincin",
                                            style = Ts.caption.copy(fontSize = 11.sp),
                                            color = c.muted,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = when {
                                                tier == ProfileRingTier.BAWAAN -> "Gratis"
                                                isAdmin -> "Akses Admin"
                                                tierUnlocked -> "Terbuka"
                                                else -> "Streak ${tier.requiredStreakDays} hari"
                                            },
                                            style = Ts.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                            color = when {
                                                tierUnlocked -> tier.accentColor
                                                else -> c.muted.copy(alpha = 0.7f)
                                            },
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(tierRings, key = { it.id }) { spec ->
                                            val selected = custom.ringSpec.id == spec.id
                                            val unlocked = custom.isRingUnlocked(spec, isAdmin)
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(88.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(
                                                        if (selected) tier.accentColor.copy(alpha = 0.14f)
                                                        else Color.White.copy(alpha = 0.03f),
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (selected) tier.accentColor.copy(alpha = 0.75f)
                                                        else Color.White.copy(alpha = 0.06f),
                                                        RoundedCornerShape(16.dp),
                                                    )
                                                    .clickable {
                                                        if (unlocked) {
                                                            ProfileCustomizationStore.update(ctx) { it.copy(ringId = spec.id) }
                                                        } else if (bestStreakDays >= tier.requiredStreakDays) {
                                                            noticeBanner = "Streak ${tier.requiredStreakDays} hari tercapai! Klaim tier ${tier.label} di halaman Recap"
                                                        } else {
                                                            noticeBanner = "Capai streak ${tier.requiredStreakDays} hari untuk membuka tier ${tier.label}"
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    ProfileRing(
                                                        ringId = spec.id,
                                                        size = 60.dp,
                                                        animate = true,
                                                    ) {
                                                        val avatarPath = user?.avatarPath
                                                        if (avatarPath != null && File(avatarPath).exists()) {
                                                            AsyncImage(
                                                                model = File(avatarPath),
                                                                contentDescription = spec.name,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clip(CircleShape)
                                                                    .graphicsLayer { alpha = if (unlocked) 1f else 0.52f },
                                                            )
                                                        } else {
                                                            Text(
                                                                text = user?.initial ?: "V",
                                                                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = c.text.copy(alpha = if (unlocked) 1f else 0.52f),
                                                            )
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = spec.name,
                                                    style = Ts.caption.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    ),
                                                    color = if (selected) c.text else if (unlocked) c.text.copy(alpha = 0.85f) else c.muted.copy(alpha = 0.65f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (selected) tier.accentColor else Color.Transparent),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "Lencana nama",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.text,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        val unlockedBadges = PROFILE_BADGE_OPTIONS.filter { b ->
                            isAdmin || b.requiredTierId == null || custom.claimedRewards.contains(b.requiredTierId)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            unlockedBadges.forEach { badge ->
                                val selected = custom.badgeId == badge.id
                                val label = if (badge.symbol != null) "${badge.symbol} ${badge.label}" else badge.label
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) c.accent else c.surfaceHigh)
                                        .border(1.dp, if (selected) Color.White else borderCol, CircleShape)
                                        .clickable { ProfileCustomizationStore.update(ctx) { it.copy(badgeId = badge.id) } }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = Ts.caption.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.Black else c.text,
                                    )
                                }
                            }
                        }
                        if (!isAdmin && custom.claimedCount == 0) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Belum ada hadiah yang diklaim. Capai streak 5 hari untuk yang pertama.",
                                style = Ts.caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                color = c.muted,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }

            // | Layout
            item(key = "layout") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Layout")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PROFILE_LAYOUT_OPTIONS.forEach { opt ->
                            val selected = custom.layoutId == opt.id
                            LayoutOptionCard(
                                option = opt,
                                selected = selected,
                                accent = custom.accentColor,
                                modifier = Modifier.weight(1f),
                                onClick = { ProfileCustomizationStore.update(ctx) { it.copy(layoutId = opt.id) } },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Rasio sampul",
                        style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.text,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BannerAspectRatio.entries.forEach { ratioOpt ->
                            val active = custom.bannerAspectRatio == ratioOpt.id
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) c.accent else c.surfaceHigh)
                                    .border(
                                        1.dp,
                                        if (active) c.accent else c.line,
                                        CircleShape,
                                    )
                                    .clickable {
                                        ProfileCustomizationStore.update(ctx) { it.copy(bannerAspectRatio = ratioOpt.id) }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = ratioOpt.label,
                                    style = Ts.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = if (active) c.onAccent else c.text,
                                )
                            }
                        }
                    }
                }
            }

            // | Latar belakang
            item(key = "background") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Latar belakang")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp))
                            .padding(vertical = 16.dp),
                    ) {
                        Text(
                            text = "Corak",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.text,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PROFILE_PATTERN_OPTIONS.forEach { pat ->
                                val selected = custom.patternId == pat.id
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) c.accent else c.surfaceHigh)
                                        .border(1.dp, if (selected) Color.White else borderCol, CircleShape)
                                        .clickable { ProfileCustomizationStore.update(ctx) { it.copy(patternId = pat.id) } }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = pat.label,
                                        style = Ts.caption.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.Black else c.text,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Warna",
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.text,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PROFILE_ACCENT_SWATCHES.forEachIndexed { idx, swatch ->
                                val selected = custom.accentColorIndex == idx
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.2f),
                                            shape = CircleShape,
                                        )
                                        .clickable { ProfileCustomizationStore.update(ctx) { it.copy(accentColorIndex = idx) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(AuIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Kepekatan latar", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text)
                            Text("${(custom.bgOpacity * 100).roundToInt()}%", style = Ts.caption, color = c.muted)
                        }
                        Slider(
                            value = custom.bgOpacity,
                            onValueChange = { v -> ProfileCustomizationStore.update(ctx) { it.copy(bgOpacity = v) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                            ),
                        )
                    }
                }
            }

            // | Lagu tema
            item(key = "theme_song") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Lagu tema")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                            .clickable { showThemeSongPicker = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!custom.themeSongThumb.isNullOrBlank()) {
                            AsyncImage(
                                model = custom.themeSongThumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AuIcons.Music, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = custom.themeSongTitle ?: "Pilih lagu tema",
                                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = custom.themeSongArtist ?: "Tampilkan lagu andalan di profil publikmu",
                                style = Ts.caption,
                                color = c.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (custom.themeSongId != null) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        ProfileCustomizationStore.update(ctx) {
                                            it.copy(
                                                themeSongId = null,
                                                themeSongTitle = null,
                                                themeSongArtist = null,
                                                themeSongThumb = null,
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AuIcons.Close, contentDescription = "Hapus", tint = c.muted, modifier = Modifier.size(16.dp))
                            }
                        } else {
                            Icon(AuIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // | Yang ditampilkan
            item(key = "visibility") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Yang ditampilkan")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp)),
                    ) {
                        ToggleItemRow("Lagu tema", custom.showThemeSong) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showThemeSong = v) }
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleItemRow("Banner", custom.showBanner) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showBanner = v) }
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleItemRow("Statistik", custom.showStats) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showStats = v) }
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleItemRow("Kartu streak", custom.showStreak) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showStreak = v) }
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleItemRow("Lagu favorit", custom.showFavorites) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showFavorites = v) }
                        }
                        HorizontalDivider(color = borderCol, modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleItemRow("Artis tersimpan", custom.showArtists) { v ->
                            ProfileCustomizationStore.update(ctx) { it.copy(showArtists = v) }
                        }
                    }
                }
            }

            // | Privasi
            item(key = "privacy") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ProfileSectionHeading("Privasi")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.dp, borderCol, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Profil terlihat pengguna lain", style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text)
                            Spacer(Modifier.height(2.dp))
                            Text("Statistik dan lagu favorit tampil di Dengar Bersama", style = Ts.caption, color = c.muted)
                        }
                        Spacer(Modifier.width(12.dp))
                        AuSwitch(
                            checked = custom.publicVisible,
                            onCheckedChange = { v -> ProfileCustomizationStore.update(ctx) { it.copy(publicVisible = v) } },
                        )
                    }
                }
            }
        }
        }
        AnimatedVisibility(
            visible = noticeBanner != null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp, start = 20.dp, end = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.surfaceHigh)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_valora_fg),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(16.dp).graphicsLayer {
                            scaleX = 1.55f
                            scaleY = 1.55f
                        },
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = noticeBanner.orEmpty(),
                    style = Ts.rowTitleSmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 2,
                )
            }
        }
    }

    if (showThemeSongPicker) {
        val candidateSongs = remember(likedSongs, history) {
            val map = LinkedHashMap<String, SongEntity>()
            likedSongs.forEach { map[it.id] = it }
            history.forEach { map.putIfAbsent(it.song.id, it.song) }
            map.values.toList()
        }
        ThemeSongPickerDialog(
            songs = candidateSongs,
            selectedId = custom.themeSongId,
            onSelect = { song ->
                ProfileCustomizationStore.update(ctx) {
                    it.copy(
                        themeSongId = song.id,
                        themeSongTitle = song.title,
                        themeSongArtist = song.artistNames,
                        themeSongThumb = song.thumbnailUrl,
                    )
                }
                showThemeSongPicker = false
            },
            onDismiss = { showThemeSongPicker = false },
        )
    }
}

@Composable
internal fun ProfileSectionHeading(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Au.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.85f)),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = title,
            style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = c.text,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

@Composable
private fun PublicProfileLivePreviewCard(
    custom: ProfileCustomizationState,
    username: String,
    avatarPath: String?,
    initial: String,
    streak: StreakState?,
    likedSongs: List<SongEntity>,
    artists: List<String>,
    weeklyMinutes: Long,
) {
    val c = Au.colors
    val accent = custom.accentColor
    val isMinimal = custom.layoutId == "minimal"
    val isPoster = custom.layoutId == "poster"
    val isKartu = custom.layoutId == "kartu"
    val badgeSymbol = custom.badgeOption.symbol
    val displayName = if (badgeSymbol != null) "@$username $badgeSymbol" else "@$username"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(c.surface)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp)),
    ) {
        // Pattern & color backdrop
        ProfilePatternBackdrop(
            patternId = custom.patternId,
            accent = accent,
            opacity = custom.bgOpacity,
            modifier = Modifier.matchParentSize(),
        )

        val bannerRatio = BannerAspectRatio.fromId(custom.bannerAspectRatio)
        val bannerFile = custom.bannerPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)

        // Poster mode uses full-card banner backdrop filling the entire card cleanly
        if (isPoster && custom.showBanner) {
            Box(Modifier.matchParentSize()) {
                if (bannerFile != null) {
                    AsyncImage(
                        model = bannerFile,
                        contentDescription = null,
                        contentScale = if (bannerRatio.ratio == null) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        accent.copy(alpha = 0.62f * custom.bgOpacity + 0.18f),
                                        c.surfaceHigh,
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
                                listOf(Color.Black.copy(alpha = 0.12f), c.surface.copy(alpha = 0.58f), c.surface.copy(alpha = 0.92f)),
                            ),
                        ),
                )
            }
        }

        Column(Modifier.fillMaxWidth()) {
            // Optional banner header (hidden in Minimal; full-card backdrop handled above in Poster)
            if (custom.showBanner && !isMinimal && !isPoster) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isKartu) Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp).clip(RoundedCornerShape(16.dp)) else Modifier)
                        .then(
                            when {
                                bannerRatio.ratio != null -> Modifier.aspectRatio(bannerRatio.ratio)
                                bannerFile != null -> Modifier
                                else -> Modifier.height(if (isKartu) 100.dp else 112.dp)
                            },
                        ),
                ) {
                    if (bannerFile != null) {
                        AsyncImage(
                            model = bannerFile,
                            contentDescription = null,
                            contentScale = if (bannerRatio.ratio == null) ContentScale.FillWidth else ContentScale.Crop,
                            modifier = if (bannerRatio.ratio == null) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accent.copy(alpha = 0.55f * custom.bgOpacity + 0.15f),
                                            c.surfaceHigh,
                                        ),
                                    ),
                                ),
                        )
                    }
                    if (!isKartu) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Transparent, c.surface.copy(alpha = 0.85f)),
                                    ),
                                ),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isKartu) 12.dp else 16.dp,
                        end = if (isKartu) 12.dp else 16.dp,
                        top = if (isPoster) 76.dp else 14.dp,
                        bottom = 14.dp,
                    )
                    .then(
                        if (isKartu) {
                            Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.surfaceHigh.copy(alpha = 0.88f))
                                .border(1.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        } else {
                            Modifier
                        },
                    ),
                horizontalAlignment = if (isMinimal) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                if (isMinimal) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PreviewAvatar(custom.ringId, avatarPath, initial, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(displayName, style = Ts.rowTitle.copy(fontWeight = FontWeight.Bold), color = c.text)
                            Text("VALORA · Layout Minimal", style = Ts.caption, color = c.muted)
                        }
                    }
                } else {
                    PreviewAvatar(custom.ringId, avatarPath, initial, if (isPoster) 78.dp else 64.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = displayName,
                        style = Ts.rowTitle.copy(
                            fontSize = if (isPoster) 20.sp else 16.sp,
                            fontWeight = if (isPoster) FontWeight.ExtraBold else FontWeight.Bold,
                        ),
                        color = c.text,
                    )
                }

                // Theme song pill
                if (custom.showThemeSong && !custom.themeSongTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AuIcons.Music, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${custom.themeSongTitle} · ${custom.themeSongArtist.orEmpty()}",
                            style = Ts.caption.copy(fontSize = 11.sp),
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Stats chips
                if (custom.showStats) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PreviewStatPill("${streak?.count ?: 0} hari", Modifier.weight(1f))
                        PreviewStatPill("${likedSongs.size} lagu disukai", Modifier.weight(1f))
                        PreviewStatPill("$weeklyMinutes mnt minggu ini", Modifier.weight(1f))
                    }
                }

                // Streak mini-card
                if (custom.showStreak) {
                    val streakLevel = streak?.level ?: 0
                    val streakCount = streak?.count ?: 0
                    val flameName = stringResource(Flames.NAMES[streakLevel.coerceIn(0, Flames.NAMES.lastIndex)])
                    val flameColor = Color(Flames.COLORS[streakLevel.coerceIn(0, Flames.COLORS.lastIndex)].outer)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, flameColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AuIcons.Flame, contentDescription = null, tint = flameColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = flameName,
                            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "$streakCount hari beruntun",
                            style = Ts.caption,
                            color = flameColor,
                        )
                    }
                }

                // Favorites preview
                if (custom.showFavorites && likedSongs.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        likedSongs.take(3).forEach { song ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = song.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = song.title,
                                    style = Ts.caption.copy(fontSize = 10.sp),
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Artists preview
                if (custom.showArtists && artists.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        artists.take(3).forEach { artistName ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = artistName,
                                    style = Ts.caption.copy(fontSize = 10.sp),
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

@Composable
private fun PreviewAvatar(ringId: String, avatarPath: String?, initial: String, size: androidx.compose.ui.unit.Dp) {
    val c = Au.colors
    ProfileRing(ringId = ringId, size = size) {
        if (avatarPath != null && File(avatarPath).exists()) {
            AsyncImage(
                model = File(avatarPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(initial, style = Ts.rowTitle.copy(fontWeight = FontWeight.Bold), color = c.text)
        }
    }
}

@Composable
private fun PreviewStatPill(text: String, modifier: Modifier = Modifier) {
    val c = Au.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Ts.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ProfilePatternBackdrop(
    patternId: String,
    accent: Color,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val alpha = (opacity * 0.36f).coerceIn(0f, 0.45f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (patternId) {
            "gumpalan", "otomatis" -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = alpha), Color.Transparent),
                        center = Offset(w * 0.2f, h * 0.25f),
                        radius = w * 0.55f,
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.2f, h * 0.25f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = alpha * 0.8f), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.78f),
                        radius = w * 0.5f,
                    ),
                    radius = w * 0.5f,
                    center = Offset(w * 0.85f, h * 0.78f),
                )
            }
            "pita" -> {
                val path = Path().apply {
                    moveTo(0f, h * 0.35f)
                    cubicTo(w * 0.35f, h * 0.1f, w * 0.65f, h * 0.6f, w, h * 0.25f)
                    lineTo(w, h * 0.55f)
                    cubicTo(w * 0.65f, h * 0.85f, w * 0.35f, h * 0.35f, 0f, h * 0.65f)
                    close()
                }
                drawPath(path, accent.copy(alpha = alpha * 0.7f))
            }
            "cincin" -> {
                listOf(0.28f, 0.48f, 0.68f).forEach { r ->
                    drawCircle(
                        color = accent.copy(alpha = alpha * 0.65f),
                        radius = w * r,
                        center = Offset(w * 0.85f, h * 0.2f),
                        style = Stroke(width = 3f),
                    )
                }
            }
            "gelombang" -> {
                for (row in 0..3) {
                    val yBase = h * (0.25f + row * 0.2f)
                    val path = Path().apply {
                        moveTo(0f, yBase)
                        var x = 0f
                        while (x <= w) {
                            val y = yBase + sin((x / w) * 8.0 + row).toFloat() * 14f
                            lineTo(x, y)
                            x += 18f
                        }
                    }
                    drawPath(path, accent.copy(alpha = alpha * 0.7f), style = Stroke(width = 2.5f))
                }
            }
            "titik" -> {
                val step = 36f
                var y = 20f
                while (y < h) {
                    var x = 20f
                    while (x < w) {
                        drawCircle(accent.copy(alpha = alpha * 0.6f), radius = 2.2f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            "kabut" -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = alpha * 0.9f),
                            accent.copy(alpha = alpha * 0.25f),
                            Color.Transparent,
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun LayoutOptionCard(
    option: ProfileLayoutOption,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = Au.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) c.surfaceHigher else c.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Miniature wireframe preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surfaceHigh)
                .padding(6.dp),
        ) {
            when (option.id) {
                "klasik" -> {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.fillMaxWidth(0.9f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.16f)))
                    }
                }
                "kartu" -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(accent))
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
                        }
                    }
                }
                "minimal" -> {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.width(5.dp))
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth(0.65f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
                        }
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.45f)))
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.fillMaxWidth(0.6f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = option.label,
            style = Ts.caption.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) c.text else c.muted,
        )
    }
}

@Composable
private fun ToggleItemRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = Au.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Medium),
            color = c.text,
            modifier = Modifier.weight(1f),
        )
        AuSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ThemeSongPickerDialog(
    songs: List<SongEntity>,
    selectedId: String?,
    onSelect: (SongEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Au.colors
    var query by remember { mutableStateOf("") }
    val filtered = remember(songs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) songs
        else songs.filter {
            it.title.lowercase().contains(q) || it.artistNames.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(c.surface)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pilih lagu tema",
                    style = Ts.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    color = c.text,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AuIcons.Close, contentDescription = "Tutup", tint = c.muted, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceHigh)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AuIcons.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Cari lagu...", style = Ts.rowTitleSmall, color = c.muted)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = Ts.rowTitleSmall.copy(color = c.text),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (songs.isEmpty()) "Putar atau sukai lagu dulu untuk memilih lagu tema" else "Lagu tidak ditemukan",
                        style = Ts.caption,
                        color = c.muted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { song ->
                        val isSelected = song.id == selectedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) c.accentSoft else c.surfaceHigh)
                                .clickable { onSelect(song) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = song.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artistNames, style = Ts.caption, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (isSelected) {
                                Icon(AuIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
