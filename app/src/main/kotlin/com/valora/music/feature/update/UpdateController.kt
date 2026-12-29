package com.valora.music.feature.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.valora.music.BuildConfig
import com.valora.music.R
import com.valora.music.core.seal.Sealed
import com.valora.music.graph
import com.valora.music.ui.components.Toasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** What the update alerts show. The state lives here, not in a composable, so it survives Home and a recreated screen. */
sealed interface UpdateState {
    data object Idle : UpdateState

    /** "Pembaruan tersedia". */
    data class Offer(val manifest: UpdateManifest, val forced: Boolean) : UpdateState

    /** "Izinkan Valora memasang pembaruan". */
    data class NeedPermission(val manifest: UpdateManifest, val forced: Boolean) : UpdateState

    /** The download; [hidden] = the user hid the alert and it goes on in the notification. */
    data class Downloading(val manifest: UpdateManifest, val forced: Boolean, val done: Long, val total: Long, val hidden: Boolean = false) : UpdateState

    /** After the download: checking the file ([installing] false), then the system installer has it ([installing] true). */
    data class Working(val manifest: UpdateManifest, val forced: Boolean, val installing: Boolean) : UpdateState

    data class DownloadFailed(val manifest: UpdateManifest, val forced: Boolean, val problem: DownloadProblem) : UpdateState

    data class InstallFailed(val manifest: UpdateManifest, val forced: Boolean, val problem: InstallProblem, val canRetry: Boolean) : UpdateState

    /** The file was refused ("Pembaruan tidak valid"); it is deleted. */
    data class Invalid(val manifest: UpdateManifest, val forced: Boolean) : UpdateState
}

/**
 * The in-app updater (UPDATE-CRASH.md 2.2): checks the server, offers the update, downloads, verifies and hands the APK
 * to the system installer. One flow at a time. Everything runs on the app's own scope, so a download goes on when the
 * screen is gone; the alerts only draw [state].
 */
object UpdateController {
    private const val TAG = "ValoraUpdate"
    const val MODWANZ_MANAGER_PKG = "com.modwanz.manager"
    private const val VALORA_UPDATE_JSON_URL = "https://raw.githubusercontent.com/modwanz-ux/valora/refs/heads/main/update.json"
    private const val MODWANZ_APPS_JSON_URL = "https://raw.githubusercontent.com/modwanz-ux/manager/main/apps.json"
    private const val GITHUB_RELEASES_URL = "https://api.github.com/repos/modwanz-ux/valora/releases/latest"
    @Volatile private var activeTargetPackage: String = MODWANZ_MANAGER_PKG
    @Volatile var activeTitle: String = "Versi baru tersedia"
        private set
    private val feedJson = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _checking = MutableStateFlow(false)

    /** True while a check from "Periksa pembaruan" runs. */
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    @Volatile private var started = 0

    /** True while a screen of the app is on show (between onStart and onStop of its activities). */
    val appVisible: Boolean get() = started > 0

    @Volatile private var job: Job? = null
    @Volatile private var lastOpenCheck = 0L
    @Volatile private var opened = false
    @Volatile private var sessionId = -1
    @Volatile private var pendingConfirm: Intent? = null
    @Volatile private var cachedManifest: UpdateManifest? = null
    @Volatile private var cachedEtag: String? = null

    /**
     * Failed attempts at each update (by its code) since this process started: after [UpdateRules.FORCE_MAX_FAILURES] of
     * them a forced update can be dismissed (SEC-09). A phone that cannot install it (a blocked install, a server that
     * serves a file that fails the check) must never be locked out of the whole app.
     */
    private val failures = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    private fun failuresOf(code: Long): Int = failures[code] ?: 0

    /** A failed attempt at [manifest] (counted when [count]); true when the update is still forced after it. */
    private fun settle(manifest: UpdateManifest, forced: Boolean, count: Boolean = true): Boolean {
        if (!forced) return false
        val n = if (count) failures.merge(manifest.code, 1, Int::plus) ?: 1 else failuresOf(manifest.code)
        return UpdateRules.stillForced(true, n)
    }

    // screens ------------------------------------------------------------------------------------------------------------

    fun onActivityStarted() {
        // the first screen after none was on show = the app was opened (cold start or back from the background)
        if (started == 0) opened = true
        started++
    }

    /** True once per opening of the app; the caller then schedules the quiet check. */
    fun consumeOpened(): Boolean {
        val o = opened
        opened = false
        return o
    }

    fun onActivityStopped() {
        started = (started - 1).coerceAtLeast(0)
    }

    /** The main screen came to the front: carry on after the permission page, and open a waiting install screen. */
    fun onForeground(activity: Activity) {
        val s = _state.value
        if (s is UpdateState.NeedPermission && canInstall(activity)) {
            accept(activity)
        } else if (s is UpdateState.Working && s.installing) {
            val confirm = pendingConfirm
            if (confirm != null) {
                pendingConfirm = null
                UpdateNotifications.cancel(activity, UpdateNotifications.ID_CONFIRM)
                runCatching { activity.startActivity(confirm) }
            } else if (!UpdateInstaller.sessionAlive(activity, sessionId)) {
                // the system dropped the session without telling (its screen was swiped away): offer another try
                val file = File(updatesDir(activity), UpdateRules.apkName(s.manifest.code))
                _state.value = if (file.isFile) UpdateState.InstallFailed(s.manifest, settle(s.manifest, s.forced), InstallProblem.ABORTED, true) else UpdateState.Idle
            }
        }
    }

    // checking -----------------------------------------------------------------------------------------------------------

    /**
     * The silent check after the app is opened (a cold start, or back from the background), at most once a minute: only a
     * newer version shows, every time until the app is updated. "Nanti" is not remembered.
     */
    fun checkOnOpen(context: Context, forceImmediate: Boolean = false) {
        val now = System.currentTimeMillis()
        // Always check when the app is opened or returned from background (only guard against rapid 1.5s duplicates)
        if (!forceImmediate && now - lastOpenCheck < 1_500L) return
        lastOpenCheck = now
        val app = context.applicationContext
        app.graph.scope.launch {
            val prefs = app.graph.prefs
            val notifyOn = prefs.now(UpdatePrefs.Notify)
            val manifest = (fetch(app) as? CheckResult.Available)?.manifest ?: return@launch
            val installed = installedCode(app)
            if (!UpdateRules.isNewer(manifest.code, installed)) return@launch
            // Respect the "Beri tahu saat ada pembaruan" switch unless update.json marks forceUpdate = true
            val isForced = UpdateRules.isForced(manifest, installed)
            if (!notifyOn && !isForced) return@launch
            prefs.set(UpdatePrefs.NotifiedCode, UpdateRules.notifiedAfter(prefs.now(UpdatePrefs.NotifiedCode), manifest.code))
            if (notifyOn) UpdateNotifications.available(app, manifest)
            offer(app, manifest, installed)
        }
    }

    /** "Periksa pembaruan" (and a tap on the notification): shows the alert, or says it is up to date or failed. */
    fun checkNow(context: Context) {
        if (_checking.value) return
        _checking.value = true
        val app = context.applicationContext
        app.graph.scope.launch {
            try {
                val installed = installedCode(app)
                val result = fetch(app)
                val manifest = (result as? CheckResult.Available)?.manifest
                when {
                    manifest != null && UpdateRules.isNewer(manifest.code, installed) -> {
                        val prefs = app.graph.prefs
                        prefs.set(UpdatePrefs.NotifiedCode, UpdateRules.notifiedAfter(prefs.now(UpdatePrefs.NotifiedCode), manifest.code))
                        if (prefs.now(UpdatePrefs.Notify)) UpdateNotifications.available(app, manifest)
                        offer(app, manifest, installed)
                    }
                    result is CheckResult.Failed -> Toasts.show(app.getString(R.string.update_failed))
                    // this copy is not recognised: the one alert of SealFeature says why
                    result is CheckResult.Unavailable -> Unit
                    else -> Toasts.show(app.getString(R.string.update_up_to_date, BuildConfig.VERSION_NAME))
                }
            } finally {
                _checking.value = false
            }
        }
    }

    /** Asks Modwanz Manager apps.json, then GitHub Releases, then sealed server (if configured). */
    internal suspend fun fetch(app: Context): CheckResult =
        withContext(Dispatchers.IO) {
            val http = app.graph.http.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
            val installed = installedCode(app)

            // 1. Primary: Direct control file in modwanz-ux/valora/update.json (editable via GitHub & Termux)
            val fromValoraJson = fetchFromValoraUpdateJson(http, installed)
            if (fromValoraJson is CheckResult.Available || fromValoraJson is CheckResult.None) {
                if (fromValoraJson is CheckResult.Available) cachedManifest = fromValoraJson.manifest
                return@withContext fromValoraJson
            }

            // 2. Fallback: Modwanz Manager apps.json
            val fromModwanz = fetchFromModwanzAppsJson(http, app.packageName, installed)
            if (fromModwanz is CheckResult.Available) {
                cachedManifest = fromModwanz.manifest
                return@withContext fromModwanz
            }

            // 2. Fallback: GitHub Releases latest for modwanz-ux/valora
            val fromGithub = fetchFromGithubReleases(http, installed)
            if (fromGithub is CheckResult.Available) {
                cachedManifest = fromGithub.manifest
                return@withContext fromGithub
            }

            // 3. Legacy sealed server fallback (if available)
            val base = Sealed.serverBase()
            val agent = Sealed.appAgent(BuildConfig.VERSION_NAME)
            if (base != null && agent != null) {
                val api = UpdateApi(http, base, app.packageName, agent)
                val cached = cachedManifest
                val result = api.check(if (cached != null) cachedEtag else null)
                return@withContext when (result) {
                    is CheckResult.Available -> {
                        cachedManifest = result.manifest
                        cachedEtag = result.etag
                        result
                    }
                    CheckResult.NotModified -> if (cached != null) CheckResult.Available(cached, cachedEtag) else CheckResult.Failed
                    else -> result
                }
            }

            if (fromModwanz is CheckResult.None || fromGithub is CheckResult.None) CheckResult.None else CheckResult.Failed
        }

    private fun fetchFromValoraUpdateJson(http: OkHttpClient, installedCode: Long): CheckResult =
        runCatching {
            val req = Request.Builder()
                .url("$VALORA_UPDATE_JSON_URL?t=${System.currentTimeMillis()}")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "Valora/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@use CheckResult.Failed
                if (!resp.isSuccessful) return@use CheckResult.Failed
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use CheckResult.Failed
                val obj = feedJson.parseToJsonElement(body) as? JsonObject ?: return@use CheckResult.Failed
                val enableVal = (obj["enableUpdate"] as? JsonPrimitive)?.contentOrNull
                    ?: (obj["enabled"] as? JsonPrimitive)?.contentOrNull
                val enabled = enableVal?.lowercase() != "false"
                if (!enabled) return@use CheckResult.None

                activeTitle = obj.strAny("title").orEmpty().ifBlank { "Versi baru tersedia" }
                val rawName = obj.strAny("versionName", "version", "version_name").orEmpty().trim()
                val forceFlag = (obj["forceUpdate"] as? JsonPrimitive)?.contentOrNull?.lowercase() == "true"
                val targetPkg = obj.strAny("targetPackage", "target_package").orEmpty().ifBlank { MODWANZ_MANAGER_PKG }
                activeTargetPackage = targetPkg
                val notesRaw = obj.notesAny("changelog", "notes", "whatsNew", "whats_new")

                // Update detection uses versionName only (ignores versionCode)
                val isNewerByName = rawName.isNotBlank() && compareSemver(rawName, BuildConfig.VERSION_NAME) > 0
                val effectiveCode = if (isNewerByName) installedCode + 1L else installedCode
                val effectiveMin = if (forceFlag && isNewerByName) effectiveCode else 0L
                val displayName = rawName.ifBlank { BuildConfig.VERSION_NAME }
                CheckResult.Available(
                    UpdateManifest(
                        code = effectiveCode,
                        name = displayName,
                        size = 0L,
                        sha256 = "",
                        notes = UpdateManifestParser.notes(notesRaw),
                        min = effectiveMin,
                        at = 0L,
                        url = "",
                    ),
                    resp.header("ETag"),
                )
            }
        }.getOrElse { CheckResult.Failed }

    private fun fetchFromModwanzAppsJson(http: OkHttpClient, pkg: String, installedCode: Long): CheckResult =
        runCatching {
            val req = Request.Builder()
                .url(MODWANZ_APPS_JSON_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "Valora/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use CheckResult.Failed
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use CheckResult.Failed
                val root = feedJson.parseToJsonElement(body)
                val list: List<JsonObject> = when (root) {
                    is JsonArray -> root.mapNotNull { it as? JsonObject }
                    is JsonObject -> (root["apps"] as? JsonArray)?.mapNotNull { it as? JsonObject }
                        ?: (root["items"] as? JsonArray)?.mapNotNull { it as? JsonObject }
                        ?: listOf(root)
                    else -> emptyList()
                }
                val entry = list.firstOrNull { obj ->
                    val p = obj.strAny("packageName", "package", "package_name", "pkg", "id").orEmpty()
                    val n = obj.strAny("name", "title", "appName").orEmpty()
                    p.equals(pkg, ignoreCase = true) || p.equals("com.valora.music", ignoreCase = true) || n.contains("valora", ignoreCase = true)
                } ?: return@use CheckResult.None

                val rawName = entry.strAny("versionName", "version", "version_name", "latestVersion", "latest_version").orEmpty().trim()
                val rawCode = entry.longAny("versionCode", "version_code", "code") ?: 0L
                val minCode = entry.longAny("minVersionCode", "min_version_code", "min") ?: 0L
                val notesRaw = entry.notesAny("changelog", "notes", "whatsNew", "whats_new", "changes", "releaseNotes", "release_notes")
                val size = entry.longAny("size", "fileSize") ?: 0L

                val isNewerByName = rawName.isNotBlank() && compareSemver(rawName, BuildConfig.VERSION_NAME) > 0
                val effectiveCode = when {
                    rawCode > installedCode -> rawCode
                    isNewerByName -> maxOf(installedCode + 1L, semverToCode(rawName))
                    rawCode > 0L -> rawCode
                    else -> installedCode
                }
                val displayName = rawName.ifBlank { BuildConfig.VERSION_NAME }
                CheckResult.Available(
                    UpdateManifest(
                        code = effectiveCode,
                        name = displayName,
                        size = size,
                        sha256 = "",
                        notes = UpdateManifestParser.notes(notesRaw),
                        min = minCode,
                        at = 0L,
                        url = "",
                    ),
                    resp.header("ETag"),
                )
            }
        }.getOrElse { CheckResult.Failed }

    private fun fetchFromGithubReleases(http: OkHttpClient, installedCode: Long): CheckResult =
        runCatching {
            val req = Request.Builder()
                .url(GITHUB_RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Valora/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@use CheckResult.None
                if (!resp.isSuccessful) return@use CheckResult.Failed
                val body = resp.body?.string().orEmpty()
                val obj = feedJson.parseToJsonElement(body) as? JsonObject ?: return@use CheckResult.Failed
                val tag = obj.strAny("tag_name", "name").orEmpty().trim()
                if (tag.isBlank()) return@use CheckResult.None
                val notes = obj.strAny("body").orEmpty()
                val isNewer = compareSemver(tag, BuildConfig.VERSION_NAME) > 0
                val effectiveCode = if (isNewer) maxOf(installedCode + 1L, semverToCode(tag)) else installedCode
                CheckResult.Available(
                    UpdateManifest(
                        code = effectiveCode,
                        name = tag,
                        size = 0L,
                        sha256 = "",
                        notes = UpdateManifestParser.notes(notes),
                        min = 0L,
                        at = 0L,
                        url = "",
                    ),
                    resp.header("ETag"),
                )
            }
        }.getOrElse { CheckResult.Failed }

    private fun JsonObject.strAny(vararg keys: String): String? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun JsonObject.longAny(vararg keys: String): Long? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.longOrNull?.let { return it }
            p.contentOrNull?.trim()?.toLongOrNull()?.let { return it }
        }
        return null
    }

    private fun JsonObject.notesAny(vararg keys: String): String {
        for (k in keys) {
            val el: JsonElement = this[k] ?: continue
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
                is JsonArray -> {
                    val lines = el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() } }
                    if (lines.isNotEmpty()) return lines.joinToString("\n")
                }
                else -> {}
            }
        }
        return ""
    }

    private fun extractSemverParts(raw: String): List<Int> {
        val m = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""").find(raw) ?: return emptyList()
        return listOf(
            m.groupValues[1].toIntOrNull() ?: 0,
            m.groupValues[2].toIntOrNull() ?: 0,
            m.groupValues.getOrNull(3)?.toIntOrNull() ?: 0,
        )
    }

    private fun compareSemver(a: String, b: String): Int {
        val pa = extractSemverParts(a)
        val pb = extractSemverParts(b)
        if (pa.isEmpty() || pb.isEmpty()) return 0
        for (i in 0 until 3) {
            if (pa[i] != pb[i]) return pa[i].compareTo(pb[i])
        }
        return 0
    }

    private fun semverToCode(raw: String): Long {
        val p = extractSemverParts(raw)
        if (p.size < 3) return 0L
        return p[0] * 10_000L + p[1] * 100L + p[2]
    }

    /**
     * Shows the offer unless the updater is busy with something else. A forced update (`min` above the installed version) is
     * honoured for [UpdateRules.FORCE_WINDOW_MS] from the first time it was seen on this phone, and not any more after
     * [UpdateRules.FORCE_MAX_FAILURES] failed attempts: the alert then has its "Nanti" (SEC-09).
     */
    private fun offer(app: Context, manifest: UpdateManifest, installed: Long) {
        val now = System.currentTimeMillis()
        val firstSeen = if (UpdateRules.isForced(manifest, installed)) UpdateStore.forcedSince(app, manifest.min, now) else 0L
        val forced = UpdateRules.forcedNow(manifest, installed, firstSeen, now, failuresOf(manifest.code))
        _state.update { s ->
            when (s) {
                UpdateState.Idle, is UpdateState.Offer -> UpdateState.Offer(manifest, forced)
                else -> s
            }
        }
    }

    // the user's choices -------------------------------------------------------------------------------------------------

    /** "Nanti": nothing is remembered for the next start (the notification is not repeated, see [checkOnOpen]). */
    fun later() {
        _state.update { if (it is UpdateState.Offer && !it.forced) UpdateState.Idle else it }
    }

    /**
     * "Perbarui sekarang": directly launches the Modwanz Manager app (`com.modwanz.manager`).
     * Browser download is intentionally removed; updates are handled via Modwanz Manager.
     */
    fun openModwanzManager(context: Context) {
        val forced = (_state.value as? UpdateState.Offer)?.forced == true
        val pkg = activeTargetPackage.ifBlank { MODWANZ_MANAGER_PKG }
        val launch = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launch.putExtra("target_package", context.packageName)
            launch.putExtra("app_name", "Valora")
            runCatching {
                context.startActivity(launch)
                if (!forced) _state.value = UpdateState.Idle
            }.onFailure {
                Toasts.show("Gagal membuka aplikasi Modwanz")
            }
        } else {
            Toasts.show("Aplikasi Modwanz belum terpasang")
        }
    }

    /** "Perbarui", "Coba lagi", and the return from the permission page. */
    fun accept(context: Context) {
        val s = _state.value
        val (manifest, forced) =
            when (s) {
                is UpdateState.Offer -> s.manifest to s.forced
                is UpdateState.NeedPermission -> s.manifest to s.forced
                is UpdateState.DownloadFailed -> s.manifest to s.forced
                is UpdateState.InstallFailed -> s.manifest to s.forced
                else -> return
            }
        if (job?.isActive == true) return
        if (!canInstall(context)) {
            _state.value = UpdateState.NeedPermission(manifest, forced)
            return
        }
        start(context.applicationContext, manifest, forced)
    }

    /** "Buka pengaturan": the system page where the user allows Valora to install apps. */
    fun openPermissionSettings(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
        }.onFailure { Log.w(TAG, "install permission page did not open", it) }
    }

    /** "Batal" in any alert (and "Nanti" of the permission alert): back to the offer for a forced update, else nothing. */
    fun cancel(context: Context? = null) {
        job?.cancel()
        job = null
        val s = _state.value
        if (s is UpdateState.Working && s.installing && context != null) UpdateInstaller.abandon(context, sessionId)
        if (s is UpdateState.Working && context != null) UpdateStore.clearPending(context)
        sessionId = -1
        pendingConfirm = null
        _state.value =
            when (s) {
                is UpdateState.Offer -> if (s.forced) s else UpdateState.Idle
                // a forced update whose install permission is refused counts as a failed attempt too
                is UpdateState.NeedPermission -> if (settle(s.manifest, s.forced)) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                is UpdateState.Downloading -> if (s.forced) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                is UpdateState.Working -> if (s.forced) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                is UpdateState.DownloadFailed -> if (s.forced) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                is UpdateState.InstallFailed -> if (s.forced) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                is UpdateState.Invalid -> if (s.forced) UpdateState.Offer(s.manifest, true) else UpdateState.Idle
                UpdateState.Idle -> UpdateState.Idle
            }
    }

    /** Back on the progress alert: it goes away, the download goes on (the notification shows it). */
    fun hideProgress() {
        _state.update { if (it is UpdateState.Downloading && !it.forced) it.copy(hidden = true) else it }
    }

    /** A tap on the progress notification: the alert comes back. */
    fun showProgress() {
        _state.update { if (it is UpdateState.Downloading) it.copy(hidden = false) else it }
    }

    // the flow -----------------------------------------------------------------------------------------------------------

    private fun start(app: Context, manifest: UpdateManifest, forced: Boolean) {
        _state.value = UpdateState.Downloading(manifest, forced, 0L, manifest.size)
        startService(app)
        job =
            app.graph.scope.launch {
                try {
                    val http = app.graph.http.newBuilder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
                    val downloader = UpdateDownloader(http, agent = Sealed.appAgent(BuildConfig.VERSION_NAME))
                    val outcome =
                        downloader.download(manifest, updatesDir(app)) { done, total ->
                            _state.update { if (it is UpdateState.Downloading && it.manifest === manifest) it.copy(done = done, total = total) else it }
                        }
                    when (outcome) {
                        // a phone without network is not a failed attempt; every other problem (server, limit, space) is
                        is DownloadOutcome.Failed -> _state.value = UpdateState.DownloadFailed(manifest, settle(manifest, forced, count = outcome.problem != DownloadProblem.NETWORK), outcome.problem)
                        is DownloadOutcome.Done -> verifyAndInstall(app, manifest, forced, outcome.file)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "update flow failed: ${e.javaClass.simpleName}")
                    _state.value = UpdateState.DownloadFailed(manifest, settle(manifest, forced), DownloadProblem.SERVER)
                }
            }
    }

    private suspend fun verifyAndInstall(app: Context, manifest: UpdateManifest, forced: Boolean, file: File) {
        _state.value = UpdateState.Working(manifest, forced, installing = false)
        val pm = app.packageManager
        val problem =
            withContext(Dispatchers.IO) {
                UpdateVerifier.problem(file, manifest, app.packageName, ApkReader.installedIdentity(pm, app.packageName), { ApkReader.archiveIdentity(pm, file.path) })
            }
        if (problem != null) {
            // never prompt the system installer for a file that cannot install
            Log.w(TAG, "update file refused: $problem")
            file.delete()
            _state.value = UpdateState.Invalid(manifest, settle(manifest, forced))
            return
        }
        try {
            sessionId = withContext(Dispatchers.IO) { UpdateInstaller.commit(app, file, manifest.code) }
            _state.value = UpdateState.Working(manifest, forced, installing = true)
        } catch (e: Exception) {
            Log.w(TAG, "install session failed: ${e.javaClass.simpleName}")
            _state.value = UpdateState.InstallFailed(manifest, settle(manifest, forced), if (e is SecurityException) InstallProblem.BLOCKED else InstallProblem.OTHER, canRetry = true)
        }
    }

    /** The answer of the system installer (from [UpdateInstallReceiver]), possibly in a process started just for it. */
    fun onInstallStatus(context: Context, intent: Intent) {
        val app = context.applicationContext
        val status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE)
        when {
            UpdateInstallStatus.isPending(status) -> {
                val confirm = confirmIntent(intent) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (appVisible) {
                    Handler(Looper.getMainLooper()).post { runCatching { app.startActivity(confirm) }.onFailure { Log.w(TAG, "install screen did not open") } }
                } else {
                    // another app is in front: a screen started from here may be refused, so the user is asked to come back
                    pendingConfirm = confirm
                    UpdateNotifications.confirm(app)
                }
            }
            UpdateInstallStatus.isSuccess(status) -> {
                // the process normally ends with the install; the new version posts "sudah diperbarui" itself
                _state.value = UpdateState.Idle
            }
            else -> {
                val failure = UpdateInstallStatus.failure(status) ?: return
                UpdateStore.clearPending(app)
                val s = _state.value
                if (!failure.keepFile) deleteApks(app)
                sessionId = -1
                pendingConfirm = null
                UpdateNotifications.cancel(app, UpdateNotifications.ID_CONFIRM)
                // a process started just for this answer knows nothing of the update: there is no alert to show
                // (the screen coming back can have noticed the dropped session first: then the alert is already up)
                _state.value =
                    when (s) {
                        is UpdateState.Working -> UpdateState.InstallFailed(s.manifest, settle(s.manifest, s.forced), failure.problem, failure.keepFile)
                        is UpdateState.InstallFailed -> UpdateState.InstallFailed(s.manifest, settle(s.manifest, s.forced), failure.problem, failure.keepFile)
                        else -> UpdateState.Idle
                    }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun confirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)

    // helpers ------------------------------------------------------------------------------------------------------------

    fun updatesDir(context: Context): File = File(context.cacheDir, "updates")

    private fun deleteApks(context: Context) {
        updatesDir(context).listFiles()?.forEach { if (it.name.startsWith("Valora-")) it.delete() }
    }

    fun canInstall(context: Context): Boolean = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    /** The installed version code, from the package manager (what the system compares), else from the build. */
    fun installedCode(context: Context): Long =
        runCatching {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        }.getOrDefault(BuildConfig.VERSION_CODE.toLong())

    /** Keeps the process alive and shows the progress notification while the app is in the background. */
    private fun startService(app: Context) {
        runCatching { ContextCompat.startForegroundService(app, Intent(app, UpdateService::class.java)) }
            .onFailure { Log.i(TAG, "progress notification could not start: ${it.javaClass.simpleName}") }
    }
}
