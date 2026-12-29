package com.valora.music.feature.update

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.valora.music.BuildConfig
import com.valora.music.R
import com.valora.music.graph
import com.valora.music.ui.components.ValoraMark
import com.valora.music.ui.components.drawValoraMark
import com.valora.music.ui.findActivity
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.settings.AuAlert
import com.valora.music.ui.settings.AuProgressAlert
import com.valora.music.ui.settings.DialogAction
import com.valora.music.ui.settings.SettingsRow
import com.valora.music.ui.settings.SwitchRow
import com.valora.music.ui.theme.Au
import java.util.Locale

/**
 * The update alerts (UPDATE-CRASH.md 2.2): one host, drawn from [UpdateController.state], so which alert shows does not
 * depend on which screen is open or on pressing Home.
 */
@Composable
fun UpdateAlerts() {
    val state by UpdateController.state.collectAsState()
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val cancelLabel = stringResource(R.string.look_cancel)
    when (val s = state) {
        UpdateState.Idle -> Unit
        is UpdateState.Offer -> OfferAlert(s)
        is UpdateState.NeedPermission ->
            AuAlert(
                stringResource(R.string.update_permission_title),
                stringResource(R.string.update_permission_text),
                listOf(
                    DialogAction(stringResource(R.string.update_later), cancel = true) {},
                    DialogAction(stringResource(R.string.update_open_settings), main = true, closes = false) {
                        context.findActivity()?.let { UpdateController.openPermissionSettings(it) }
                    },
                ),
                onDismiss = { UpdateController.cancel(context) },
                dismissible = !s.forced,
            )
        is UpdateState.Downloading -> if (!s.hidden) DownloadAlert(s, locale)
        is UpdateState.Working ->
            AuProgressAlert(
                title = stringResource(if (s.installing) R.string.update_installing else R.string.update_preparing),
                progress = null,
                actions = listOf(DialogAction(cancelLabel, cancel = true) {}),
                onDismiss = { UpdateController.cancel(context) },
            )
        is UpdateState.DownloadFailed ->
            AuAlert(
                null,
                stringResource(
                    when (s.problem) {
                        DownloadProblem.SPACE -> R.string.update_failed_space
                        DownloadProblem.BUSY -> R.string.update_failed_busy
                        DownloadProblem.RATE_LIMITED -> R.string.update_failed_limit
                        DownloadProblem.GONE -> R.string.update_failed_gone
                        else -> R.string.update_download_failed
                    },
                ),
                if (s.problem == DownloadProblem.GONE || s.problem == DownloadProblem.RATE_LIMITED) {
                    listOf(DialogAction(stringResource(R.string.look_ok), main = true) {})
                } else {
                    listOf(
                        DialogAction(cancelLabel, cancel = true) {},
                        DialogAction(stringResource(R.string.update_retry), main = true, closes = false) {
                            UpdateController.openModwanzManager(context)
                        },
                    )
                },
                onDismiss = { UpdateController.cancel(context) },
                dismissible = !s.forced,
            )
        is UpdateState.InstallFailed ->
            AuAlert(
                stringResource(R.string.update_install_failed),
                stringResource(installProblemText(s.problem)),
                if (s.canRetry) {
                    listOf(
                        DialogAction(cancelLabel, cancel = true) {},
                        DialogAction(stringResource(R.string.update_retry), main = true, closes = false) {
                            UpdateController.openModwanzManager(context)
                        },
                    )
                } else {
                    listOf(DialogAction(stringResource(R.string.look_ok), main = true) {})
                },
                onDismiss = { UpdateController.cancel(context) },
                dismissible = !s.forced,
            )
        is UpdateState.Invalid ->
            AuAlert(
                stringResource(R.string.update_invalid_title),
                stringResource(R.string.update_invalid_text),
                listOf(DialogAction(stringResource(R.string.look_ok), main = true) {}),
                onDismiss = { UpdateController.cancel(context) },
                dismissible = !s.forced,
            )
    }
}

private fun installProblemText(p: InstallProblem): Int =
    when (p) {
        InstallProblem.ABORTED -> R.string.update_install_aborted
        InstallProblem.BLOCKED -> R.string.update_install_blocked
        InstallProblem.STORAGE -> R.string.update_install_storage
        InstallProblem.INVALID, InstallProblem.CONFLICT -> R.string.update_install_conflict
        InstallProblem.INCOMPATIBLE -> R.string.update_install_incompatible
        InstallProblem.TIMEOUT -> R.string.update_install_timeout
        InstallProblem.OTHER -> R.string.update_install_other
    }

private fun formatVersionTag(raw: String): String {
    val clean = raw.trim().removePrefix("v").removePrefix("V")
    return if (clean.isEmpty()) "v${BuildConfig.VERSION_NAME}" else "v$clean"
}

private fun parseChangelogBullets(notes: String): List<String> {
    val lines = notes
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            line.removePrefix("•")
                .removePrefix("-")
                .removePrefix("*")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .toList()
    return lines.ifEmpty { listOf("Perbaikan bug dan peningkatan performa") }
}

/**
 * Modern dark glassmorphic update modal ("Versi baru tersedia"):
 * - Centered Valora logo badge
 * - Bold title & version pill (current -> latest)
 * - Scrollable "YANG BARU" bullet changelog
 * - Full-width white pill CTA "Perbarui sekarang" -> opens Modwanz Manager (`com.modwanz.manager`)
 * - Centered "Nanti" dismiss action (hidden when forced)
 */
@Composable
private fun OfferAlert(s: UpdateState.Offer) {
    val context = LocalContext.current
    val currentTag = remember { formatVersionTag(BuildConfig.VERSION_NAME) }
    val latestTag = remember(s.manifest.name) { formatVersionTag(s.manifest.name) }
    val bullets = remember(s.manifest.notes) { parseChangelogBullets(s.manifest.notes) }
    val cardShape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = { if (!s.forced) UpdateController.later() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !s.forced,
            dismissOnClickOutside = !s.forced,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(cardShape)
                .background(Color(0xEE101014))
                .border(1.dp, Color.White.copy(alpha = 0.16f), cardShape)
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // App logo badge
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1A1A20))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(34.dp)) {
                    drawValoraMark(ValoraMark.forPage(true))
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = UpdateController.activeTitle.ifBlank { "Versi baru tersedia" },
                style = Au.type.display.copy(
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(12.dp))

            // Version pill: v1.0.0 -> v1.1.0
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.11f))
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "$currentTag  \u2192  $latestTag",
                    style = Au.type.small.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = Color.White.copy(alpha = 0.88f),
                )
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.10f))
            Spacer(Modifier.height(18.dp))

            Text(
                text = "YANG BARU",
                style = Au.type.caption.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                ),
                color = Color.White.copy(alpha = 0.50f),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                bullets.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.72f)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item,
                            style = Au.type.body.copy(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.10f))
            Spacer(Modifier.height(20.dp))

            // Primary CTA: "Perbarui sekarang" -> opens Modwanz Manager (com.modwanz.manager)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable { UpdateController.openModwanzManager(context) }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = AuIcons.Download,
                    contentDescription = null,
                    tint = Color(0xFF0E0E11),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Perbarui sekarang",
                    style = Au.type.body.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color(0xFF0E0E11),
                )
            }

            if (!s.forced) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { UpdateController.later() }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.update_later),
                        style = Au.type.body.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
            }
        }
    }
}

/** "Mengunduh pembaruan": a thin bar, "x dari y MB" and "Batal"; back hides it and the download goes on in the notification. */
@Composable
private fun DownloadAlert(s: UpdateState.Downloading, locale: Locale) {
    val context = LocalContext.current
    var cancelled by remember { mutableStateOf(false) }
    AuProgressAlert(
        title = stringResource(R.string.update_downloading),
        progress = UpdateRules.fraction(s.done, s.total),
        detail = stringResource(R.string.update_progress, UpdateRules.megabytes(s.done, locale), UpdateRules.megabytes(s.total, locale)),
        actions = listOf(DialogAction(stringResource(R.string.look_cancel), cancel = true) { cancelled = true }),
        onDismiss = { if (cancelled || s.forced) UpdateController.cancel(context) else UpdateController.hideProgress() },
        dismissible = !s.forced,
    )
}

/** The About rows: "Periksa pembaruan" and the "Beri tahu saat ada pembaruan" switch. Both live in the page's card. */
@Composable
fun UpdateRows() {
    val context = LocalContext.current
    val checking by UpdateController.checking.collectAsState()
    val notifPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                UpdateController.checkOnOpen(context, forceImmediate = true)
            } else {
                com.valora.music.ui.components.Toasts.show("Izinkan notifikasi agar pengingat pembaruan muncul di bilah status")
            }
        }
    SettingsRow(
        stringResource(if (checking) R.string.update_checking else R.string.update_check),
        icon = AuIcons.Update,
        onClick = { UpdateController.checkNow(context) },
    )
    SwitchRow(
        context.graph.prefs,
        UpdatePrefs.Notify,
        R.string.update_notify,
        icon = AuIcons.Bell,
        onChange = { on ->
            context.graph.prefs.put(UpdatePrefs.Notify, on)
            UpdateBackground.schedule(context, on)
            if (on) {
                com.valora.music.ui.components.Toasts.show("Notifikasi pembaruan diaktifkan")
                val needsPerm =
                    Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsPerm) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    UpdateController.checkOnOpen(context, forceImmediate = true)
                }
            } else {
                UpdateNotifications.cancel(context, UpdateNotifications.ID_AVAILABLE)
                com.valora.music.ui.components.Toasts.show("Notifikasi pembaruan dimatikan")
            }
        },
    )
}
