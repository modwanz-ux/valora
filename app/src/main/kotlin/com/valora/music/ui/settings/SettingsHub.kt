package com.valora.music.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.music.BuildConfig
import com.valora.music.R
import com.valora.music.core.feature.Features
import com.valora.music.core.feature.ScreenScope
import com.valora.music.core.feature.SettingsPage
import com.valora.music.core.feature.SettingsScope
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.feature.playback.PlaybackPrefs
import com.valora.music.feature.sound.SoundPrefs
import com.valora.music.feature.you.PUBLIC_PROFILE_SCREEN
import com.valora.music.ui.components.InlineTopBar
import com.valora.music.ui.components.Toasts
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraBrandHeader
import com.valora.music.ui.components.ValoraWaveformGlyph
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.icons.IconFamily
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.theme.Au

object HubRules {
    const val ACCOUNT = "account"
    const val PC_SYNC = "pc_sync"

    // Dedicated sub-page IDs matching reference video
    const val APP_ICON = "app_icon"
    const val RECAP_REMINDER = "recap_reminder"
    const val WIDGET_SETTINGS = "widget_settings"
    const val ACCOUNT_SECURITY = "account_security"
    const val VALORA_SYNC = "valora_sync"
    const val BACKUP = "backup"
    const val PRIVACY = "privacy"
    const val STORAGE = "storage"
    const val NOTIFICATIONS = "notifications"

    val lists =
        listOf(
            listOf("general", "sound_playback", "look", "performance", "lyrics", "island"),
            listOf("data", "about"),
        )

    private val names =
        mapOf(
            ACCOUNT to R.string.settings_part_account,
            "general" to R.string.settings_part_general,
            "sound_playback" to R.string.settings_part_playback,
            "look" to R.string.settings_part_look,
            "performance" to R.string.perf_title,
            "lyrics" to R.string.settings_part_lyrics,
            "island" to R.string.settings_part_island,
            "data" to R.string.settings_part_data,
            "about" to R.string.settings_part_about,
        )

    private val captions =
        mapOf(
            "general" to R.string.settings_cap_general,
            "sound_playback" to R.string.settings_cap_playback,
            "look" to R.string.settings_cap_look,
            "performance" to R.string.perf_hub_caption,
            "lyrics" to R.string.settings_cap_lyrics,
            "island" to R.string.settings_cap_island,
            "data" to R.string.settings_cap_data,
            "about" to R.string.settings_cap_about,
            PC_SYNC to R.string.settings_cap_pc_sync,
        )

    private val parents =
        mapOf(
            "look_theme" to "look",
            "lyrics_translation" to "lyrics",
            "lyrics_romanization" to "lyrics",
            PC_SYNC to ACCOUNT,
            "spotify" to ACCOUNT,
            com.valora.music.feature.account.valora.ValoraAccountFeature.PAGE to ACCOUNT,
            com.valora.music.feature.account.valora.ValoraAccountFeature.PROFILE_PAGE to ACCOUNT,
            "about_licences" to "about",
        )

    fun nameRes(id: String): Int? = names[id]

    fun captionRes(id: String): Int? = captions[id]

    fun categoryOf(pageId: String): String = parents[pageId] ?: pageId

    fun searchOrder(pageId: String): Int {
        val flat = listOf(ACCOUNT) + lists.flatten()
        val parent = categoryOf(pageId)
        val i = flat.indexOf(parent).let { if (it < 0) flat.size else it }
        return i * 10 + if (parent == pageId) 0 else 1
    }

    fun titleOf(p: SettingsPage): Int = names[p.id] ?: p.title

    fun icon(id: String): ImageVector =
        when (id) {
            "general" -> RefSettingsIcons.SlidersHorizontal
            "sound_playback" -> RefSettingsIcons.Headphones
            "look" -> RefSettingsIcons.Sparkle
            "performance" -> AuIcons.Speed
            "lyrics" -> RefSettingsIcons.LyricsBubble
            "island" -> RefSettingsIcons.DynamicPill
            "data" -> RefSettingsIcons.HardDrive
            "about" -> RefSettingsIcons.InfoCircle
            PC_SYNC -> AuIcons.Qr
            else -> RefSettingsIcons.SlidersHorizontal
        }

    fun pageDisplayTitle(id: String, fallback: String): String =
        when (id) {
            "look" -> "Tampilan & animasi"
            "sound_playback" -> "Pemutaran"
            "lyrics" -> "Lirik"
            "about" -> "Tentang"
            else -> fallback
        }

    fun pageSubtitle(id: String): String? =
        when (id) {
            "look" -> "Sesuaikan gerak dan nuansa aplikasi."
            "sound_playback" -> "Suara, kualitas, dan waktu tidur."
            "lyrics" -> "Tampilan dan gerak lirik di layar Sedang Diputar."
            "about" -> "Versi, lisensi, dan informasi aplikasi."
            else -> null
        }
}

/** Settings hub and all settings sub-pages, redesigned to match the reference UI/UX. */
@Composable
fun SettingsHub(scope: ScreenScope, route: Route.Settings) {
    val style = IconFamily.style
    val pages = remember(style) { Features.settingsPages().distinctBy { it.id } }

    val pageId = route.pageId
    if (pageId != null) {
        when (pageId) {
            HubRules.APP_ICON -> AppIconSettingsPage(scope)
            HubRules.RECAP_REMINDER -> RecapReminderSettingsPage(scope)
            HubRules.WIDGET_SETTINGS -> WidgetConfigSettingsPage(scope)
            HubRules.ACCOUNT_SECURITY -> AccountSecuritySettingsPage(scope)
            HubRules.VALORA_SYNC -> ValoraSyncSettingsPage(scope)
            HubRules.BACKUP -> BackupSettingsPage(scope)
            HubRules.PRIVACY -> PrivacySettingsPage(scope)
            HubRules.STORAGE -> StorageSettingsPage(scope)
            HubRules.NOTIFICATIONS -> NotificationsSettingsPage(scope)
            "island" -> {
                val page = pages.firstOrNull { it.id == "island" }
                if (page != null) {
                    page.content(SettingsScope(scope, null))
                } else {
                    Text(stringResource(R.string.look_page_missing), style = Au.type.body, color = Au.colors.muted, modifier = Modifier.padding(20.dp))
                }
            }
            else -> {
                val page = pages.firstOrNull { it.id == pageId }
                val fallbackTitle = page?.let { stringResource(HubRules.titleOf(it)) } ?: ""
                val displayTitle = HubRules.pageDisplayTitle(pageId, fallbackTitle)
                val subtitle = HubRules.pageSubtitle(pageId)
                BrandedSettingsPageScaffold(
                    scope = scope,
                    title = displayTitle,
                    subtitle = subtitle,
                    onBack = scope.back,
                ) {
                    if (page != null) page.content(SettingsScope(scope, null))
                    else Text(stringResource(R.string.look_page_missing), style = Au.type.body, color = Au.colors.muted, modifier = Modifier.padding(20.dp))
                }
            }
        }
        return
    }

    val c = Au.colors
    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    Box(Modifier.fillMaxSize().background(if (customBg) Color.Transparent else c.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = scope.bottomPadding.calculateBottomPadding() + 28.dp),
        ) {
            item(key = "valora-header") {
                ValoraBrandHeader(scope, onBack = scope.back)
            }
            item(key = "hub-title") {
                Text(
                    text = "Pengaturan",
                    style = Ts.largeTitle.copy(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold),
                    color = c.text,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            item(key = "bento-grid") {
                SettingsBentoGrid(scope)
            }

            // Section 1: Tampilan & Pemutaran
            item(key = "sec-display-playback") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(14.dp))
                    GroupTitle("Tampilan & Pemutaran")
                    SettingsCard {
                        SettingsRow(
                            title = "Tampilan",
                            subtitle = "Animasi, cover berputar, getaran",
                            leading = { RefIconBadge(RefSettingsIcons.Sparkle) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings("look")) },
                        )
                        SettingsRow(
                            title = "Pemutaran & audio",
                            subtitle = "Telepon, headset, kualitas, waktu tidur",
                            leading = { RefIconBadge(RefSettingsIcons.Headphones) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings("sound_playback")) },
                        )
                        SettingsRow(
                            title = "Lirik",
                            subtitle = "Kartu kaca, sorot kata, ukuran, waktu",
                            leading = { RefIconBadge(RefSettingsIcons.LyricsBubble) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings("lyrics")) },
                        )
                        SettingsRow(
                            title = "Ikon aplikasi",
                            subtitle = "Ganti warna dan bentuk ikon di layar utama",
                            leading = { RefIconBadge(RefSettingsIcons.Sparkle) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.APP_ICON)) },
                        )
                        SettingsRow(
                            title = "Streak & pengingat recap",
                            subtitle = "Jam notifikasi harian, recap mingguan",
                            leading = { RefIconBadge(RefSettingsIcons.Flame) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.RECAP_REMINDER)) },
                        )
                        SettingsRow(
                            title = "Dynamic Island",
                            subtitle = "Pil musik melayang di atas aplikasi lain",
                            leading = { RefIconBadge(RefSettingsIcons.DynamicPill) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings("island")) },
                        )
                        SettingsRow(
                            title = "Widget",
                            subtitle = "Kontrol musik di layar utama, tampilannya bisa diatur",
                            leading = { RefIconBadge(RefSettingsIcons.SlidersHorizontal) },
                            subtitleMaxLines = 2,
                            onClick = { scope.open(Route.Settings(HubRules.WIDGET_SETTINGS)) },
                        )
                        SettingsRow(
                            title = "Ekualiser",
                            subtitle = "Preset, pita frekuensi, bass boost",
                            leading = { RefIconBadge(RefSettingsIcons.SlidersVertical) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Feature(YtScreens.EQUALIZER)) },
                        )
                    }
                }
            }

            // Section 2: Akun & Data
            item(key = "sec-account-data") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(22.dp))
                    GroupTitle("Akun & Data")
                    SettingsCard {
                        SettingsRow(
                            title = "Akun & keamanan",
                            subtitle = "Foto profil, password, keluar",
                            leading = { RefIconBadge(RefSettingsIcons.Lock) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.ACCOUNT_SECURITY)) },
                        )
                        SettingsRow(
                            title = "Profil publik",
                            subtitle = "Layout, cincin, hadiah recap",
                            leading = { RefIconBadge(RefSettingsIcons.User) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Feature(PUBLIC_PROFILE_SCREEN)) },
                        )
                        SettingsRow(
                            title = "Sinkronisasi",
                            subtitle = "Tersinkron dengan akun",
                            leading = { RefIconBadge(RefSettingsIcons.SyncArrows) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.VALORA_SYNC)) },
                        )
                        SettingsRow(
                            title = "Pencadangan & pemulihan",
                            subtitle = "Ekspor atau impor library ke file",
                            leading = { RefIconBadge(RefSettingsIcons.DownloadTray) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.BACKUP)) },
                        )
                    }
                }
            }

            // Section 3: Privasi & Penyimpanan
            item(key = "sec-privacy-storage") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(22.dp))
                    GroupTitle("Privasi & Penyimpanan")
                    SettingsCard {
                        SettingsRow(
                            title = "Privasi",
                            subtitle = "Riwayat putar dan pencarian",
                            leading = { RefIconBadge(RefSettingsIcons.PrivacyShield) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.PRIVACY)) },
                        )
                        SettingsRow(
                            title = "Penyimpanan",
                            subtitle = "Cache gambar dan ukuran data",
                            leading = { RefIconBadge(RefSettingsIcons.HardDrive) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.STORAGE)) },
                        )
                    }
                }
            }

            // Section 4: Sistem & Tentang
            item(key = "sec-system-about") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(22.dp))
                    GroupTitle("Sistem & Tentang")
                    SettingsCard {
                        SettingsRow(
                            title = "Notifikasi & latar belakang",
                            subtitle = "Izin notifikasi dan penghemat baterai",
                            leading = { RefIconBadge(RefSettingsIcons.Bell) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings(HubRules.NOTIFICATIONS)) },
                        )
                        SettingsRow(
                            title = "Tentang",
                            subtitle = "Versi, lisensi, kode sumber",
                            leading = { RefIconBadge(RefSettingsIcons.InfoCircle) },
                            subtitleMaxLines = 1,
                            onClick = { scope.open(Route.Settings("about")) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBentoGrid(scope: ScreenScope) {
    val c = Au.colors
    val prefs = scope.graph.prefs
    val eqEnabled by prefs.state(SoundPrefs.EqEnabled)
    val keepPlaying by prefs.state(PlaybackPrefs.KeepPlayingNextToGames)
    val user = LocalAuthManager.currentUser

    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    val cardShape = RoundedCornerShape(22.dp)
    val cardBg = if (customBg) Color(0xFF17181C).copy(alpha = 0.78f) else Color(0xFF17181C)
    val borderCol = Color.White.copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Card 1: Full-width Hero App Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cardBg)
                .border(1.dp, borderCol, cardShape)
                .clickable { scope.open(Route.Settings("about")) }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF23252B))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                ValoraWaveformGlyph(color = c.text, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("VALORA", style = Ts.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = c.text)
                Text("Versi ${BuildConfig.VERSION_NAME}", style = Ts.caption, color = c.muted)
            }
        }

        // Card 2: Full-width Tampilan Card (rounded-square icon badge + title + subtitle)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cardBg)
                .border(1.dp, borderCol, cardShape)
                .clickable { scope.open(Route.Settings("look")) }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RefIconBadge(icon = RefSettingsIcons.Sparkle, contentDescription = "Tampilan")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Tampilan", style = Ts.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = c.text)
                Text("Animasi, cover, getaran", style = Ts.caption, color = c.muted)
            }
        }

        // Card 3 & 4: 2-Column Row (Pemutaran | Ekualiser)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsBentoTile(
                icon = RefSettingsIcons.Headphones,
                title = "Pemutaran",
                subtitle = if (keepPlaying) "Putar saat telepon" else "Kualitas otomatis",
                modifier = Modifier.weight(1f),
                onClick = { scope.open(Route.Settings("sound_playback")) },
            )
            SettingsBentoTile(
                icon = RefSettingsIcons.SlidersVertical,
                title = "Ekualiser",
                subtitle = if (eqEnabled) "Aktif" else "Mati",
                modifier = Modifier.weight(1f),
                onClick = { scope.open(Route.Feature(YtScreens.EQUALIZER)) },
            )
        }

        // Card 5: Full-width Akun & keamanan Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cardBg)
                .border(1.dp, borderCol, cardShape)
                .clickable { scope.open(Route.Settings(HubRules.ACCOUNT_SECURITY)) }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RefIconBadge(icon = RefSettingsIcons.Lock, contentDescription = "Akun & keamanan")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Akun & keamanan", style = Ts.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = c.text)
                Text(
                    text = if (user != null) "@${user.username}" else "Belum masuk",
                    style = Ts.caption,
                    color = c.muted,
                )
            }
        }
    }
}

@Composable
private fun SettingsBentoTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = Au.colors
    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (customBg) Color(0xFF17181C).copy(alpha = 0.78f) else Color(0xFF17181C))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RefIconBadge(icon = icon, contentDescription = title)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = Ts.rowTitleSmall.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
            Text(subtitle, style = Ts.caption, color = c.muted, maxLines = 1)
        }
    }
}

/** Opens the system page where Valora can be chosen for YouTube Music links (Android 12+). */
fun openLinkSettings(context: android.content.Context) {
    val intent = Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(intent) }.onFailure { Toasts.show(context.getString(R.string.settings_links_failed), failure = true) }
}

/** Branded settings page scaffold with ValoraBrandHeader + Large Bold Title + optional subtitle. */
@Composable
private fun BrandedSettingsPageScaffold(
    scope: ScreenScope,
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = Au.colors
    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    val first = remember { FirstSection() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (customBg) Color.Transparent else c.background),
    ) {
        ValoraBrandHeader(scope, onBack = onBack)
        if (title.isNotBlank()) {
            RefPageHeader(title = title, subtitle = subtitle)
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalFirstSection provides first, LocalSettingsTop provides 0.dp) {
                content()
            }
        }
    }
}

/** Kept compatible for callers like AboutFeature and LicencesPage. */
@Composable
fun SettingsPageScaffold(title: String, onBack: () -> Unit, onBackLong: (() -> Unit)?, content: @Composable () -> Unit) {
    val first = remember { FirstSection() }
    SettingsFrame(title, onBack, onBackLong, padContent = { !first.claimed }) { top ->
        CompositionLocalProvider(LocalFirstSection provides first, LocalSettingsTop provides top) { content() }
    }
}

@Composable
internal fun SettingsFrame(
    title: String,
    onBack: () -> Unit,
    onBackLong: (() -> Unit)?,
    padContent: () -> Boolean = { false },
    content: @Composable (top: androidx.compose.ui.unit.Dp) -> Unit,
) {
    val c = Au.colors
    val glass = Au.look.glass
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    val scrolled = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val follow =
        remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    scrolled.floatValue = (scrolled.floatValue - consumed.y).coerceAtLeast(0f)
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(follow)
                .layout { m, cons ->
                    val pad = if (padContent()) top.roundToPx() else 0
                    val p = m.measure(cons.copy(minHeight = (cons.minHeight - pad).coerceAtLeast(0), maxHeight = (cons.maxHeight - pad).coerceAtLeast(0)))
                    layout(p.width, p.height + pad) { p.place(0, pad) }
                },
        ) { content(top) }
        val page = c.background
        Box(
            Modifier
                .fillMaxWidth()
                .height(top)
                .drawWithCache {
                    val scrim = androidx.compose.ui.graphics.Brush.verticalGradient(0f to page.copy(alpha = 0.86f), 0.65f to page.copy(alpha = 0.58f), 1f to page.copy(alpha = 0f))
                    onDrawBehind {
                        if (!glass) {
                            drawRect(page)
                        } else {
                            val a = ((scrolled.floatValue - 8.dp.toPx()) / 44.dp.toPx()).coerceIn(0f, 1f)
                            if (a > 0f) drawRect(scrim, alpha = a)
                        }
                    }
                },
        )
        InlineTopBar(title, onBack = onBack, onBackLong = onBackLong)
    }
}
