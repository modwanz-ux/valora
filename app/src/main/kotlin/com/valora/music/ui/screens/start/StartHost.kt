package com.valora.music.ui.screens.start

import com.valora.music.core.SafeIntent
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.valora.music.MainActivity
import com.valora.music.R
import com.valora.music.core.feature.ScreenScope
import com.valora.music.feature.account.AccountPrefs
import com.valora.music.feature.account.YtSession
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.screens.common.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Intents the activity received (links, shared text, NFC, shortcuts); [StartHost] handles them. */
object IncomingLinks {
    const val ACTION_SEARCH = "com.valora.music.action.SEARCH"
    const val ACTION_LIBRARY = "com.valora.music.action.LIBRARY"

    val pending = MutableStateFlow<Intent?>(null)

    /** Call from the activity's onCreate (first creation only) and onNewIntent. */
    fun offer(intent: Intent?) {
        if (intent == null) return
        val a = intent.action
        if (a == Intent.ACTION_VIEW || a == Intent.ACTION_SEND || a == NfcAdapter.ACTION_NDEF_DISCOVERED || a == ACTION_SEARCH || a == ACTION_LIBRARY) {
            pending.value = intent
        }
    }
}

/** Process-wide start-up state: the splash plays once per process (not again on rotation). */
private object StartOnce {
    var splashDone = false
    var startedJobs = false
}

/** The one-time "Valora gratis" notice (b67). */
internal object FreeNotice {
    val Seen = com.valora.music.core.settings.Pref.bool("start_free_notice_seen", false)
}

/**
 * The start-up layer above every screen (section 2): the brand splash, the welcome screen on first launch ([Welcome]),
 * incoming links, the launcher shortcuts, and the hosts of Akun Valora (the restore and the gate). AppRoot draws it
 * last, with the current screen's scope.
 */
@Composable
fun StartHost(scope: ScreenScope) {
    val context = scope.graph.app
    LaunchedEffect(Unit) {
        if (!StartOnce.startedJobs) {
            StartOnce.startedJobs = true
            publishShortcuts(context)
            // warm the YouTube engine (visitor id) a little after start
            scope.graph.scope.launch {
                delay(2500)
                runCatching { scope.graph.youtube.innerTube.visitorData() }
            }
        }
    }

    val pending by IncomingLinks.pending.collectAsState()
    LaunchedEffect(pending) {
        val intent = pending ?: return@LaunchedEffect
        IncomingLinks.pending.value = null
        handle(intent, scope)
    }

    // Initialize local username/password session synchronously before first frame (prevents Home screen flash)
    remember {
        com.valora.music.feature.account.local.LocalAuthManager.init(context)
        true
    }
    val localUser = com.valora.music.feature.account.local.LocalAuthManager.currentUser
    var showWelcome by rememberSaveable { mutableStateOf(localUser == null) }
    // Only re-open Welcome on logout; never auto-close it on register so ProfilePhotoStep can complete
    LaunchedEffect(localUser) {
        if (localUser == null) showWelcome = true
    }

    // Automatic post-reinstall / post-update recovery of Video/GIF cover & transparent avatar from Movies/VALORA
    val vaultRestorePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        scope.graph.scope.launch(Dispatchers.IO) {
            runCatching { com.valora.music.feature.account.local.LocalAuthManager.restoreLocalMediaFromVault(context) }
        }
    }
    LaunchedEffect(localUser?.username, showWelcome) {
        val activeUser = localUser ?: return@LaunchedEffect
        if (showWelcome) return@LaunchedEffect
        val hasAnimated = com.valora.music.feature.you.ProfileCustomizationStore.hasLocalAnimatedBanner(context, activeUser.username)
        if (hasAnimated) return@LaunchedEffect
        if (com.valora.music.feature.you.ProfileMediaVault.hasMediaReadPermission(context)) {
            withContext(Dispatchers.IO) {
                runCatching { com.valora.music.feature.account.local.LocalAuthManager.restoreLocalMediaFromVault(context) }
            }
        } else {
            // Ask once per fresh install right after login so MediaStore can read Movies/VALORA from previous installs
            val prefs = context.getSharedPreferences("valora_vault_recovery_v1", Context.MODE_PRIVATE)
            val askedKey = "asked_${activeUser.username.trim().lowercase()}"
            if (!prefs.getBoolean(askedKey, false)) {
                prefs.edit().putBoolean(askedKey, true).apply()
                delay(450)
                runCatching {
                    vaultRestorePermLauncher.launch(com.valora.music.feature.you.ProfileMediaVault.requiredReadPermissions())
                }
            }
        }
    }
    if (showWelcome) {
        Welcome(scope) {
            scope.graph.prefs.put(AccountPrefs.WelcomeDone, true)
            showWelcome = false
        }
    }

    // Akun Valora: the restore offer after a Google sign-in, its progress and its result (FEATURES 42)
    com.valora.music.feature.account.valora.ValoraAccountHost(scope.graph)
    // Dengar Bersama and Titik Temu need Akun Valora: "Masuk dulu", and the username right after a sign-in (SATU-AKUN.md)
    com.valora.music.feature.account.valora.AccountGateHost(scope.graph)
    // the share menu of an own playlist and its "Berhenti bagikan?" question (FEATURES 44)
    com.valora.music.feature.playlists.PlaylistShareHost(scope.graph)

}

private fun handle(intent: Intent, scope: ScreenScope) {
    when (intent.action) {
        IncomingLinks.ACTION_SEARCH -> scope.open(Route.Search)
        IncomingLinks.ACTION_LIBRARY -> scope.open(if (YtScreens.exists("library")) Route.Feature("library") else Route.Library)
        Intent.ACTION_SEND -> {
            // the shared text of another app: read without ever throwing on a hostile Bundle (SEC-12)
            val text = SafeIntent.text(intent, Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (text.isEmpty()) return
            // a shared Titik Temu invite: only its confirm sheet opens (FEATURES 40); Akun Valora first (SATU-AKUN.md 3.2)
            com.valora.music.feature.temu.TemuLinks.routeForText(text)?.let { r -> gated(scope, r, toLive = false); return }
            // a shared playlist link: its page opens, no account needed (FEATURES 44)
            com.valora.music.feature.playlists.PlaylistLinks.routeForText(text)?.let { r -> scope.open(r); return }
            val link = YtLinks.findIn(text)?.let { YtLinks.parse(it, allowBareId = false) }
            // text without a YouTube link becomes a search for that text
            if (link != null) YtLinks.open(link, scope) else scope.open(YtScreens.search(text.take(200)))
        }
        else -> {
            val uri = intent.dataString ?: return
            // Titik Temu invite links (srv.valora.id/t/CODE, valora://temu/CODE): nothing joins before "Gabung"
            com.valora.music.feature.temu.TemuLinks.routeFor(uri)?.let { r -> gated(scope, r, toLive = false); return }
            // shared playlist links (srv.valora.id/p/CODE): the page opens, no account needed (FEATURES 44)
            com.valora.music.feature.playlists.PlaylistLinks.routeFor(uri)?.let { r -> scope.open(r); return }
            val link = YtLinks.parse(uri, allowBareId = false)
            if (link != null) YtLinks.open(link, scope) else scope.graph.app.say(R.string.start_link_unknown)
        }
    }
}

/** A Titik Temu or Dengar Bersama link: opened at once with Akun Valora, else after "Masuk dulu" (SATU-AKUN.md 3.2). */
private fun gated(scope: ScreenScope, route: Route, toLive: Boolean) {
    val open = scope.open
    com.valora.music.feature.account.valora.AccountGate.open(scope.graph, toLive) { open(route) }
}

private fun publishShortcuts(context: Context) {
    runCatching {
        fun shortcut(id: String, action: String, label: Int) =
            ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(context.getString(label))
                .setIcon(IconCompat.createWithResource(context, if (id == "search") R.drawable.look_shortcut_search else R.drawable.look_shortcut_library))
                .setIntent(Intent(context, MainActivity::class.java).setAction(action))
                .build()
        ShortcutManagerCompat.setDynamicShortcuts(
            context,
            listOf(
                shortcut("search", IncomingLinks.ACTION_SEARCH, R.string.start_shortcut_search),
                shortcut("library", IncomingLinks.ACTION_LIBRARY, R.string.start_shortcut_library),
            ),
        )
    }
}
