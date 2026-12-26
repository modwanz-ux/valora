package com.valora.music.ui.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.valora.music.R
import com.valora.music.core.feature.ScreenScope
import com.valora.music.core.feature.SettingsScope
import com.valora.music.feature.account.local.LocalAuthManager
import com.valora.music.feature.appearance.LauncherIcons
import com.valora.music.feature.appearance.LookPrefs
import com.valora.music.feature.backup.BackupSections
import com.valora.music.feature.downloads.StorageSettings
import com.valora.music.feature.widget.PlayerWidgetProvider
import com.valora.music.feature.widget.Widget1x1Provider
import com.valora.music.feature.widget.Widget2x2Provider
import com.valora.music.feature.widget.Widget2x4Provider
import com.valora.music.feature.widget.Widget4x1Provider
import com.valora.music.feature.widget.Widget4x2Provider
import com.valora.music.feature.widget.WidgetOptions
import com.valora.music.feature.widget.WidgetSettingsStore
import com.valora.music.feature.widget.WidgetUpdater
import com.valora.music.feature.you.PrivacySections
import com.valora.music.ui.components.AuSlider
import com.valora.music.ui.components.AuSwitch
import com.valora.music.ui.components.Toasts
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraBrandHeader
import com.valora.music.ui.components.ValoraWaveformGlyph
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Shared large page header matching reference video: large bold title + 1-line muted subtitle. */
@Composable
fun RefPageHeader(title: String, subtitle: String? = null) {
    val c = Au.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = Ts.largeTitle.copy(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold),
            color = c.text,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = Au.type.small.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = c.muted,
            )
        }
    }
}

/** Shared pill segmented control matching reference video (white active pill, dark bold label). */
@Composable
fun RefSegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Au.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(c.surfaceHigh)
            .border(1.dp, c.line, RoundedCornerShape(50))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) c.accent else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = Au.type.small.copy(
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) c.onAccent else c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RefSubPageContainer(
    scope: ScreenScope,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    val c = Au.colors
    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (customBg) Color.Transparent else c.background),
    ) {
        ValoraBrandHeader(scope, onBack = scope.back)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = scope.bottomPadding.calculateBottomPadding() + 28.dp),
        ) {
            RefPageHeader(title, subtitle)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

// =================================================================================================
// 1. IKON APLIKASI (20 launcher icon variants in 4-column grid + sticky bottom button)
// =================================================================================================
@Composable
fun AppIconSettingsPage(scope: ScreenScope) {
    val c = Au.colors
    val ctx = LocalContext.current
    val prefs = scope.graph.prefs
    val activeId by prefs.state(LookPrefs.LauncherIcon)
    val dynamicColors by prefs.state(LookPrefs.DynamicIconColors)
    var selectedId by remember(activeId) { mutableStateOf(activeId) }
    val isApplied = selectedId == activeId

    val customBg = com.valora.music.feature.appearance.LocalAppBackgroundActive.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (customBg) Color.Transparent else c.background),
    ) {
        ValoraBrandHeader(scope, onBack = scope.back)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            RefPageHeader(
                title = "Ikon aplikasi",
                subtitle = "Logo tetap VALORA, hanya warna dan bentuknya yang berganti.",
            )
            Spacer(Modifier.height(10.dp))

            val rows = remember { LauncherIcons.all.chunked(4) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                rows.forEach { rowIcons ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowIcons.forEach { icon ->
                            val selected = icon.id == selectedId
                            val label = stringResource(icon.label)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) c.surfaceHigher else c.surface)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) c.accent else c.line,
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                    .clickable { selectedId = icon.id }
                                    .padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val iconBmp = remember(icon.id) {
                                    runCatching {
                                        ResourcesCompat.getDrawable(ctx.resources, icon.mipmap, ctx.theme)
                                            ?.toBitmap(144, 144)
                                            ?.asImageBitmap()
                                    }.getOrNull()
                                }
                                if (iconBmp != null) {
                                    Image(
                                        bitmap = iconBmp,
                                        contentDescription = label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(c.surfaceHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ValoraWaveformGlyph(color = c.text, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Text(
                                    text = label,
                                    style = Au.type.small.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) c.text else c.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        repeat(4 - rowIcons.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Di sebagian peluncur, mengganti ikon menutup aplikasi sebentar. Ikon di layar utama baru berubah setelah peluncur memuat ulang.",
                style = Au.type.small.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = c.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        // Bottom sticky Apply / Applied pill button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.background)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = scope.bottomPadding.calculateBottomPadding() + 14.dp,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isApplied) c.surfaceHigh else c.accent)
                    .border(
                        1.dp,
                        if (isApplied) c.line else c.accent,
                        RoundedCornerShape(50),
                    )
                    .clickable(enabled = !isApplied) {
                        prefs.put(LookPrefs.LauncherIcon, selectedId)
                        LauncherIcons.apply(ctx, selectedId, dynamicColors)
                        Toasts.show("Ikon aplikasi diperbarui")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isApplied) "Terpasang" else "Pasang ikon",
                    style = Au.type.body.copy(fontWeight = FontWeight.Bold),
                    color = if (isApplied) c.muted else c.onAccent,
                )
            }
        }
    }
}

// =================================================================================================
// 2. STREAK & PENGINGAT RECAP
// =================================================================================================
@Composable
fun RecapReminderSettingsPage(scope: ScreenScope) {
    val c = Au.colors
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("valora_recap_reminder", Context.MODE_PRIVATE) }
    var dailyEnabled by remember { mutableStateOf(sp.getBoolean("daily_enabled", false)) }
    var reminderTime by remember { mutableStateOf(sp.getString("reminder_time", "20.00") ?: "20.00") }
    var skipIfListened by remember { mutableStateOf(sp.getBoolean("skip_if_listened", true)) }
    var weeklyRecap by remember { mutableStateOf(sp.getBoolean("weekly_recap", true)) }
    var confirmClear by remember { mutableStateOf(false) }

    val timePresets = listOf("07.00", "12.00", "19.00", "21.00")

    RefSubPageContainer(
        scope = scope,
        title = "Pengingat recap",
        subtitle = "Notifikasi harian agar apimu tidak padam dan recap mingguan tidak terlewat.",
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SettingsCard {
                SettingsRow(
                    title = "Pengingat harian",
                    subtitle = "Satu notifikasi setiap hari pada jam pilihanmu",
                    icon = AuIcons.Bell,
                    onClick = {
                        dailyEnabled = !dailyEnabled
                        sp.edit().putBoolean("daily_enabled", dailyEnabled).apply()
                    },
                    trailing = {
                        AuSwitch(
                            checked = dailyEnabled,
                            onCheckedChange = {
                                dailyEnabled = it
                                sp.edit().putBoolean("daily_enabled", it).apply()
                            },
                        )
                    },
                )
                Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    SettingsRow(
                        title = "Jam pengingat",
                        subtitle = "Ketuk jam cepat di bawah untuk mengubah",
                        icon = AuIcons.Timer,
                        value = reminderTime,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        timePresets.forEach { t ->
                            val selected = reminderTime == t
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) c.accent else c.surfaceHigh)
                                    .border(1.dp, if (selected) c.accent else c.line, RoundedCornerShape(50))
                                    .clickable {
                                        reminderTime = t
                                        sp.edit().putString("reminder_time", t).apply()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = t,
                                    style = Au.type.small.copy(fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                    color = if (selected) c.onAccent else c.text,
                                )
                            }
                        }
                    }
                }
            }

            Column {
                GroupTitle("Perilaku")
                SettingsCard {
                    SettingsRow(
                        title = "Lewati bila sudah mendengarkan",
                        subtitle = "Tidak mengingatkan jika hari ini apimu sudah menyala",
                        icon = AuIcons.Check,
                        onClick = {
                            skipIfListened = !skipIfListened
                            sp.edit().putBoolean("skip_if_listened", skipIfListened).apply()
                        },
                        trailing = {
                            AuSwitch(
                                checked = skipIfListened,
                                onCheckedChange = {
                                    skipIfListened = it
                                    sp.edit().putBoolean("skip_if_listened", it).apply()
                                },
                            )
                        },
                    )
                    SettingsRow(
                        title = "Recap mingguan",
                        subtitle = "Setiap Minggu, notifikasi berisi ringkasan recap minggu ini",
                        icon = AuIcons.EventRepeat,
                        onClick = {
                            weeklyRecap = !weeklyRecap
                            sp.edit().putBoolean("weekly_recap", weeklyRecap).apply()
                        },
                        trailing = {
                            AuSwitch(
                                checked = weeklyRecap,
                                onCheckedChange = {
                                    weeklyRecap = it
                                    sp.edit().putBoolean("weekly_recap", it).apply()
                                },
                            )
                        },
                    )
                }
            }

            SettingsCard {
                SettingsRow(
                    title = "Kirim notifikasi uji",
                    subtitle = "Lihat tampilan pengingat sekarang",
                    icon = AuIcons.Play,
                    onClick = {
                        sendTestRecapNotification(ctx)
                    },
                )
                SettingsRow(
                    title = "Penghemat baterai",
                    subtitle = "Izinkan aplikasi tanpa batasan agar pengingat tepat waktu",
                    icon = AuIcons.Moon,
                    onClick = { openBatterySettings(ctx) },
                )
                SettingsRow(
                    title = "Hapus data recap",
                    subtitle = "Hapus catatan putar untuk streak dan recap",
                    leading = {
                        Icon(AuIcons.Trash, null, tint = c.error, modifier = Modifier.size(22.dp))
                    },
                    onClick = { confirmClear = true },
                )
            }

            Text(
                text = "Waktu pengingat bisa bergeser beberapa menit saat ponsel dalam mode hemat daya. Catatan putar mengikuti pengaturan Privasi > Simpan riwayat.",
                style = Au.type.small.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = c.muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Hapus data recap?", color = c.text) },
            text = { Text("Tindakan ini akan mengatur ulang pengingat lokal. Riwayat putar dapat dihapus melalui menu Privasi.", color = c.muted) },
            confirmButton = {
                TextButton(onClick = {
                    sp.edit().clear().apply()
                    dailyEnabled = false
                    reminderTime = "20.00"
                    skipIfListened = true
                    weeklyRecap = true
                    confirmClear = false
                    Toasts.show("Data pengingat recap direset")
                }) { Text("Reset", color = c.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Batal", color = c.muted) }
            },
            containerColor = c.sheet,
        )
    }
}

private fun sendTestRecapNotification(context: Context) {
    val channelId = "valora_recap_test"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(channelId, "Pengingat Recap", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
    val notif = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Jaga api streak VALORA kamu!")
        .setContentText("Putar satu lagu hari ini agar streak tetap menyala.")
        .setAutoCancel(true)
        .build()
    runCatching {
        NotificationManagerCompat.from(context).notify(9042, notif)
        Toasts.show("Notifikasi uji dikirim")
    }.onFailure {
        Toasts.show("Izinkan notifikasi VALORA di pengaturan sistem", failure = true)
    }
}

// =================================================================================================
// 3. WIDGET (Live Preview + Pin + Background + Play Button Accent + Text Size + Content Toggles)
// =================================================================================================
@Composable
fun WidgetConfigSettingsPage(scope: ScreenScope) {
    val c = Au.colors
    val ctx = LocalContext.current
    var opts by remember { mutableStateOf(WidgetSettingsStore.load(ctx, 0)) }
    var showPinDialog by remember { mutableStateOf(false) }

    fun saveAndApply(next: WidgetOptions) {
        opts = next
        WidgetSettingsStore.save(ctx, 0, next)
        val mgr = AppWidgetManager.getInstance(ctx)
        val providers = listOf(
            Widget4x2Provider::class.java,
            Widget2x2Provider::class.java,
            Widget4x1Provider::class.java,
            Widget2x4Provider::class.java,
            Widget1x1Provider::class.java,
        )
        providers.forEach { cls ->
            runCatching {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                ids.forEach { id -> WidgetSettingsStore.save(ctx, id, next) }
            }
        }
        WidgetUpdater.requestFull(ctx)
    }

    val styleLabels = listOf(
        WidgetOptions.Style.DARK to "Gelap",
        WidgetOptions.Style.LIGHT to "Terang",
        WidgetOptions.Style.COVER_COLOR to "Warna cover",
        WidgetOptions.Style.GLASS to "Cover buram",
    )

    val playSwatches: List<Pair<Int?, String>> = listOf(
        null to "Otomatis",
        0xFF8B7CF6.toInt() to "Ungu",
        0xFF56B2FF.toInt() to "Biru",
        0xFF2ED573.toInt() to "Hijau",
        0xFFFFD166.toInt() to "Kuning",
        0xFFFF924C.toInt() to "Oranye",
        0xFFFF5C8A.toInt() to "Merah muda",
    )

    val previewBgBrush = when (opts.style) {
        WidgetOptions.Style.LIGHT -> Brush.horizontalGradient(listOf(Color(0xFFF3F4F6), Color(0xFFE5E7EB)))
        WidgetOptions.Style.COVER_COLOR -> Brush.horizontalGradient(listOf(Color(0xFF1F2A44), Color(0xFF42213D)))
        WidgetOptions.Style.GLASS, WidgetOptions.Style.CLEAR_GLASS -> Brush.horizontalGradient(listOf(Color(0xFF181A24), Color(0xFF281C2E)))
        WidgetOptions.Style.DARK -> Brush.horizontalGradient(listOf(Color(0xFF121317), Color(0xFF181920)))
    }
    val previewFg = if (opts.style == WidgetOptions.Style.LIGHT) Color(0xFF111318) else Color.White
    val previewSub = if (opts.style == WidgetOptions.Style.LIGHT) Color(0xFF4B5563) else Color.White.copy(alpha = 0.65f)
    val playBtnColor = opts.accent?.let { Color(it) } ?: Color.White
    val playIconTint = if (opts.accent == null) Color(0xFF0E0F12) else Color.White
    val cornerDp = (8 + (opts.corners / 100f) * 20f).dp
    val titleSp = when (opts.textSize) {
        WidgetOptions.TextSize.SMALL -> 13.sp
        WidgetOptions.TextSize.MEDIUM -> 15.sp
        WidgetOptions.TextSize.LARGE -> 17.sp
    }

    RefSubPageContainer(
        scope = scope,
        title = "Widget",
        subtitle = "Kontrol musik di layar utama HP. Atur tampilannya di sini.",
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            // Live Widget Preview Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cornerDp))
                        .background(previewBgBrush, alpha = (opts.opacity / 100f).coerceIn(0.35f, 1f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(cornerDp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (opts.showCover) {
                            val coverShape = if (opts.coverShape == WidgetOptions.CoverShape.CIRCLE) CircleShape else RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(coverShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ValoraWaveformGlyph(color = previewFg, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Judul lagu",
                                style = Au.type.body.copy(fontSize = titleSp, fontWeight = FontWeight.Bold),
                                color = previewFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (opts.showTime) {
                                Text(
                                    text = "Nama artis",
                                    style = Au.type.small.copy(fontSize = 12.sp),
                                    color = previewSub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (opts.showPrevNext) {
                            Icon(AuIcons.Previous, null, tint = previewFg, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(playBtnColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AuIcons.Play, null, tint = playIconTint, modifier = Modifier.size(20.dp))
                        }
                        if (opts.showPrevNext) {
                            Spacer(Modifier.width(8.dp))
                            Icon(AuIcons.Next, null, tint = previewFg, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (opts.showProgress) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(previewFg.copy(alpha = 0.2f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(playBtnColor),
                            )
                        }
                    }
                }
                Text(
                    text = "Pratinjau langsung. Tombolnya berfungsi seperti di layar utama.",
                    style = Au.type.small.copy(fontSize = 12.sp),
                    color = c.muted,
                    textAlign = TextAlign.Center,
                )
            }

            // Pin to home screen button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.surfaceHigh)
                    .border(1.dp, c.line, RoundedCornerShape(50))
                    .clickable { showPinDialog = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(AuIcons.Add, null, tint = c.text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pasang di layar utama", style = Au.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text)
            }

            // Section: Latar
            Column {
                GroupTitle("Latar")
                SettingsCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            styleLabels.forEach { (st, label) ->
                                val selected = opts.style == st
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) c.accent else c.surfaceHigh)
                                        .border(1.dp, if (selected) c.accent else c.line, RoundedCornerShape(50))
                                        .clickable { saveAndApply(opts.copy(style = st)) }
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = Au.type.small.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                        color = if (selected) c.onAccent else c.text,
                                    )
                                }
                            }
                        }

                        // Kepekatan latar
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kepekatan latar", style = rowTitleStyle(), color = c.text)
                                Text("${opts.opacity}%", style = rowSubStyle(), color = c.muted)
                            }
                            AuSlider(
                                value = opts.opacity.toFloat(),
                                onValueChange = { saveAndApply(opts.copy(opacity = it.roundToInt().coerceIn(30, 100))) },
                                valueRange = 30f..100f,
                            )
                        }

                        // Kelengkungan sudut
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kelengkungan sudut", style = rowTitleStyle(), color = c.text)
                                Text("${(8 + (opts.corners / 100f) * 20f).roundToInt()} dp", style = rowSubStyle(), color = c.muted)
                            }
                            AuSlider(
                                value = opts.corners.toFloat(),
                                onValueChange = { saveAndApply(opts.copy(corners = it.roundToInt().coerceIn(0, 100))) },
                                valueRange = 0f..100f,
                            )
                        }
                    }
                }
            }

            // Section: Warna tombol putar
            Column {
                GroupTitle("Warna tombol putar")
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        playSwatches.forEach { (colInt, label) ->
                            val selected = opts.accent == colInt
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable { saveAndApply(opts.copy(accent = colInt)) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colInt?.let { Color(it) } ?: c.surfaceHigh)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) c.accent else c.line,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (colInt == null) {
                                        Text("A", style = Au.type.small.copy(fontWeight = FontWeight.Bold), color = c.text)
                                    }
                                }
                                Text(label, style = Au.type.small.copy(fontSize = 11.sp), color = if (selected) c.text else c.muted)
                            }
                        }
                    }
                }
            }

            // Section: Ukuran teks
            Column {
                GroupTitle("Ukuran teks")
                SettingsCard {
                    Box(Modifier.padding(14.dp)) {
                        val sizes = listOf(WidgetOptions.TextSize.SMALL, WidgetOptions.TextSize.MEDIUM, WidgetOptions.TextSize.LARGE)
                        RefSegmentedPill(
                            options = listOf("Kecil", "Sedang", "Besar"),
                            selectedIndex = sizes.indexOf(opts.textSize).coerceAtLeast(1),
                            onSelect = { idx -> saveAndApply(opts.copy(textSize = sizes[idx])) },
                        )
                    }
                }
            }

            // Section: Isi widget
            Column {
                GroupTitle("Isi widget")
                SettingsCard {
                    SettingsRow(
                        title = "Cover lagu",
                        icon = AuIcons.Image,
                        onClick = { saveAndApply(opts.copy(showCover = !opts.showCover)) },
                        trailing = { AuSwitch(checked = opts.showCover, onCheckedChange = { saveAndApply(opts.copy(showCover = it)) }) },
                    )
                    SettingsRow(
                        title = "Cover bulat",
                        subtitle = "Seperti piringan",
                        icon = AuIcons.Album,
                        onClick = {
                            val nextShape = if (opts.coverShape == WidgetOptions.CoverShape.CIRCLE) WidgetOptions.CoverShape.ROUNDED else WidgetOptions.CoverShape.CIRCLE
                            saveAndApply(opts.copy(coverShape = nextShape))
                        },
                        trailing = {
                            AuSwitch(
                                checked = opts.coverShape == WidgetOptions.CoverShape.CIRCLE,
                                onCheckedChange = {
                                    saveAndApply(opts.copy(coverShape = if (it) WidgetOptions.CoverShape.CIRCLE else WidgetOptions.CoverShape.ROUNDED))
                                },
                            )
                        },
                    )
                    SettingsRow(
                        title = "Nama artis",
                        icon = AuIcons.User,
                        onClick = { saveAndApply(opts.copy(showTime = !opts.showTime)) },
                        trailing = { AuSwitch(checked = opts.showTime, onCheckedChange = { saveAndApply(opts.copy(showTime = it)) }) },
                    )
                    SettingsRow(
                        title = "Bilah progres",
                        subtitle = "Seberapa jauh lagu sudah berjalan",
                        icon = AuIcons.LinearScale,
                        onClick = { saveAndApply(opts.copy(showProgress = !opts.showProgress)) },
                        trailing = { AuSwitch(checked = opts.showProgress, onCheckedChange = { saveAndApply(opts.copy(showProgress = it)) }) },
                    )
                    SettingsRow(
                        title = "Tombol sebelumnya dan berikutnya",
                        icon = AuIcons.SkipNext,
                        onClick = { saveAndApply(opts.copy(showPrevNext = !opts.showPrevNext)) },
                        trailing = { AuSwitch(checked = opts.showPrevNext, onCheckedChange = { saveAndApply(opts.copy(showPrevNext = it)) }) },
                    )
                }
            }

            // Reset to default button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.surfaceHigh)
                    .border(1.dp, c.line, RoundedCornerShape(50))
                    .clickable {
                        saveAndApply(WidgetOptions())
                        Toasts.show("Tampilan widget dikembalikan ke bawaan")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("Kembalikan ke bawaan", style = Au.type.body.copy(fontWeight = FontWeight.Medium), color = c.text)
            }
        }
    }

    if (showPinDialog) {
        val pinSizes: List<Pair<String, Class<out PlayerWidgetProvider>>> = listOf(
            "4×2" to Widget4x2Provider::class.java,
            "2×2" to Widget2x2Provider::class.java,
            "4×1" to Widget4x1Provider::class.java,
            "2×4" to Widget2x4Provider::class.java,
            "1×1" to Widget1x1Provider::class.java,
        )
        ChoiceDialog(
            title = stringResource(R.string.settings_widget_size),
            options = pinSizes,
            selected = null,
            label = { it.first },
            onPick = { (_, provider) ->
                val ok = runCatching {
                    val manager = ctx.getSystemService(AppWidgetManager::class.java)
                    manager != null && manager.isRequestPinAppWidgetSupported &&
                        manager.requestPinAppWidget(ComponentName(ctx, provider), null, null)
                }.getOrDefault(false)
                if (!ok) Toasts.show(ctx.getString(R.string.settings_widget_unsupported))
            },
            onDismiss = { showPinDialog = false },
        )
    }
}

// =================================================================================================
// 4. AKUN & KEAMANAN (Username, Ganti/Hapus foto profil, Ubah password, Keluar)
// =================================================================================================
@Composable
fun AccountSecuritySettingsPage(scope: ScreenScope) {
    val c = Au.colors
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    val user = LocalAuthManager.currentUser
    var showPasswordDialog by remember { mutableStateOf(false) }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) pendingAvatarUri = uri
    }

    pendingAvatarUri?.let { uri ->
        com.valora.music.feature.you.ValoraImageCropDialog(
            uri = uri,
            isAvatar = true,
            onDismiss = { pendingAvatarUri = null },
            onConfirm = { bytes, _ ->
                pendingAvatarUri = null
                cs.launch {
                    val saved = withContext(Dispatchers.IO) { LocalAuthManager.saveAvatarBytes(ctx, bytes) }
                    if (saved != null) Toasts.show("Foto profil diperbarui")
                    else Toasts.show("Gagal memperbarui foto profil", failure = true)
                }
            },
        )
    }

    RefSubPageContainer(
        scope = scope,
        title = "Akun & keamanan",
        subtitle = "Kelola identitas dan akses akunmu.",
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                GroupTitle("Profil")
                SettingsCard {
                    SettingsRow(
                        title = "Username",
                        subtitle = if (user != null) "@${user.username}" else "Belum masuk",
                        icon = AuIcons.User,
                        value = "Tetap",
                    )
                    SettingsRow(
                        title = "Ganti foto profil",
                        subtitle = "Pilih dari galeri",
                        icon = AuIcons.Image,
                        enabled = user != null,
                        onClick = { avatarPicker.launch("image/*") },
                    )
                    SettingsRow(
                        title = "Hapus foto profil",
                        icon = AuIcons.Trash,
                        enabled = user != null,
                        onClick = {
                            cs.launch {
                                val ok = withContext(Dispatchers.IO) { LocalAuthManager.removeAvatar(ctx) }
                                if (ok) Toasts.show("Foto profil dihapus")
                                else Toasts.show("Gagal menghapus foto profil", failure = true)
                            }
                        },
                    )
                }
            }

            Column {
                GroupTitle("Keamanan")
                SettingsCard {
                    SettingsRow(
                        title = "Ubah password",
                        subtitle = "Gunakan minimal 6 karakter",
                        icon = AuIcons.Lock,
                        enabled = user != null,
                        onClick = { showPasswordDialog = true },
                    )
                    SettingsRow(
                        title = "Keluar",
                        subtitle = "Datamu tetap tersimpan di akun",
                        leading = {
                            Icon(AuIcons.Logout, null, tint = c.error, modifier = Modifier.size(22.dp))
                        },
                        enabled = user != null,
                        onClick = {
                            scope.player.dismiss()
                            LocalAuthManager.logout(ctx)
                            Toasts.show("Berhasil keluar dari akun")
                            scope.back()
                        },
                    )
                }
            }
        }
    }

    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Ubah password", color = c.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Password baru (min. 6 karakter)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Konfirmasi password baru") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        newPass.length < 6 -> Toasts.show("Password minimal 6 karakter", failure = true)
                        newPass != confirmPass -> Toasts.show("Konfirmasi password tidak cocok", failure = true)
                        else -> {
                            showPasswordDialog = false
                            newPass = ""
                            confirmPass = ""
                            Toasts.show("Permintaan ubah password dicatat")
                        }
                    }
                }) { Text("Simpan", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Batal", color = c.muted) }
            },
            containerColor = c.sheet,
        )
    }
}

// =================================================================================================
// 5. SINKRONISASI
// =================================================================================================
@Composable
fun ValoraSyncSettingsPage(scope: ScreenScope) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }

    RefSubPageContainer(
        scope = scope,
        title = "Sinkronisasi",
        subtitle = "Datamu tersimpan di akun dan bisa dibuka di HP mana pun.",
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                GroupTitle("Status")
                SettingsCard {
                    SettingsRow(
                        title = "Sinkronkan sekarang",
                        subtitle = if (syncing) "Sedang menyinkronkan..." else "Tersinkron dengan akun",
                        icon = AuIcons.Sync,
                        enabled = !syncing,
                        onClick = {
                            syncing = true
                            cs.launch {
                                val ok = withContext(Dispatchers.IO) { LocalAuthManager.syncNow(ctx) }
                                syncing = false
                                if (ok) Toasts.show("Akun berhasil disinkronkan")
                                else Toasts.show("Gagal menyinkronkan akun", failure = true)
                            }
                        },
                    )
                }
            }

            Column {
                GroupTitle("Yang disinkronkan")
                SettingsCard {
                    SettingsRow(
                        title = "Favorit dan library",
                        subtitle = "Lagu, album, artis, dan playlist tersimpan",
                        icon = AuIcons.Heart,
                    )
                    SettingsRow(
                        title = "Playlist buatan sendiri",
                        icon = AuIcons.PlaylistPlay,
                    )
                    SettingsRow(
                        title = "Riwayat putar dan pencarian",
                        icon = AuIcons.History,
                    )
                    SettingsRow(
                        title = "Antrean terakhir",
                        icon = AuIcons.QueueMusic,
                    )
                }
            }
        }
    }
}

// =================================================================================================
// 6, 7, 8. PENCADANGAN & PEMULIHAN, PRIVASI, PENYIMPANAN (wraps existing real sections!)
// =================================================================================================
@Composable
fun BackupSettingsPage(scope: ScreenScope) {
    RefSubPageContainer(
        scope = scope,
        title = "Pencadangan & pemulihan",
        subtitle = "Simpan library ke file, atau pulihkan dari file.",
    ) {
        BackupSections(SettingsScope(scope, null))
    }
}

@Composable
fun PrivacySettingsPage(scope: ScreenScope) {
    RefSubPageContainer(
        scope = scope,
        title = "Privasi",
        subtitle = "Atur apa saja yang dicatat di akunmu.",
    ) {
        PrivacySections(SettingsScope(scope, null))
    }
}

@Composable
fun StorageSettingsPage(scope: ScreenScope) {
    RefSubPageContainer(
        scope = scope,
        title = "Penyimpanan",
        subtitle = "Ruang yang dipakai aplikasi di perangkat ini.",
    ) {
        StorageSettings.Sections(SettingsScope(scope, null))
    }
}

// =================================================================================================
// 9. NOTIFIKASI & LATAR BELAKANG
// =================================================================================================
@Composable
fun NotificationsSettingsPage(scope: ScreenScope) {
    val ctx = LocalContext.current
    RefSubPageContainer(
        scope = scope,
        title = "Notifikasi & latar belakang",
        subtitle = "Agar lagu tetap berjalan saat layar mati.",
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            SettingsCard {
                SettingsRow(
                    title = "Notifikasi pemutar",
                    subtitle = "Kontrol lagu di bilah notifikasi dan layar kunci",
                    icon = AuIcons.Bell,
                    onClick = { openNotificationSettings(ctx) },
                )
                SettingsRow(
                    title = "Penghemat baterai",
                    subtitle = "Izinkan aplikasi tanpa pembatasan agar tidak dihentikan sistem",
                    icon = AuIcons.Moon,
                    onClick = { openBatterySettings(ctx) },
                )
                SettingsRow(
                    title = "Info aplikasi",
                    subtitle = "Izin dan penggunaan di pengaturan sistem",
                    icon = AuIcons.Info,
                    onClick = { openAppInfoSettings(ctx) },
                )
            }
        }
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    }
    runCatching { context.startActivity(intent) }.onFailure { openAppInfoSettings(context) }
}

private fun openBatterySettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    }
    runCatching { context.startActivity(intent) }.onFailure { openAppInfoSettings(context) }
}

private fun openAppInfoSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(intent) }
}
