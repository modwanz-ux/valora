package com.valora.music.feature.account.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.valora.music.feature.appearance.AppBackgroundStore
import com.valora.music.feature.you.ProfileCustomizationStore
import com.valora.music.feature.you.ProfileRingCatalog
import com.valora.music.playback.PlaybackService
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Immutable
data class LocalAccount(
    val username: String,
    val role: String = "user",
    val avatarPath: String? = null,
    val createdAt: Long = 0L,
) {
    val initial: String
        get() = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"

    /**
     * Authoritative admin privilege derived strictly from server-issued role ("admin").
     * Never writable or spoofable from client profile settings.
     */
    val isAdmin: Boolean
        get() = role.equals("admin", ignoreCase = true)
}

@Immutable
data class PublicValoraUser(
    val username: String,
    val role: String = "user",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val ringId: String = ProfileRingCatalog.DEFAULT_ID,
    val badgeId: String = "none",
    val layoutId: String = "klasik",
    val bannerAspectRatio: String = "full",
    val patternId: String = "otomatis",
    val accentColorIndex: Int = 0,
    val bgOpacity: Float = 0.65f,
    val flameStyle: Int? = null,
    val publicVisible: Boolean = true,
    val bio: String = "",
    val streakDays: Int = 0,
    val createdAt: Long = 0L,
) {
    val initial: String
        get() = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"

    val isAdmin: Boolean
        get() = role.equals("admin", ignoreCase = true)
}

data class UserSearchResult(
    val users: List<PublicValoraUser>,
    val error: String? = null,
)

data class PublicProfileResult(
    val user: PublicValoraUser? = null,
    val error: String? = null,
)

sealed interface AuthResult {
    data class Success(val account: LocalAccount) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Cloud-backed VALORA account authentication & profile sync via https://valora-music-api.vercel.app
 * (backed by permanent Supabase PostgreSQL storage).
 */
object LocalAuthManager {
    private const val API_BASE = "https://valora-music-api.vercel.app"
    private const val PREF_NAME = "valora_cloud_auth_v1"
    private const val KEY_TOKEN = "session_token"
    private const val KEY_USER_JSON = "active_user_json"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{3,24}$")

    var initialized by mutableStateOf(false)
        private set

    private val lastLocalAvatarChangeMs = AtomicLong(0L)
    private val lastLocalBannerChangeMs = AtomicLong(0L)

    internal fun markLocalBannerChanged() {
        lastLocalBannerChangeMs.set(System.currentTimeMillis())
    }

    var currentUser by mutableStateOf<LocalAccount?>(null)
        private set

    /** Strictly true ONLY when the server-authenticated account holds role == "admin". */
    val isAdmin: Boolean
        get() = currentUser?.isAdmin == true

    fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        val cachedJson = prefs.getString(KEY_USER_JSON, null)
        if (token.isNotEmpty() && !cachedJson.isNullOrBlank()) {
            runCatching { JSONObject(cachedJson) }.getOrNull()?.let { obj ->
                val acc = obj.toCachedAccount()
                currentUser = acc
                ProfileCustomizationStore.reloadForUser(appCtx, acc.username)
                AppBackgroundStore.reloadForUser(appCtx, acc.username)
            }
            // Refresh session, role, and cloud profile silently in background
            Thread {
                runCatching {
                    val res = apiRequest("GET", "/api/auth/me", token = token)
                    if (res.code == 200 && res.json?.optBoolean("ok") == true) {
                        val accObj = res.json.optJSONObject("account")
                        if (accObj != null) {
                            val synced = parseAndPersistAccount(appCtx, token, accObj)
                            currentUser = synced
                        }
                    } else if (res.code == 401) {
                        // Token expired or revoked from another device -> stop playback & clear session
                        clearSession(appCtx)
                    }
                }
            }.start()
        }
        initialized = true
    }

    fun register(context: Context, rawUsername: String, password: String, confirmPassword: String): AuthResult {
        val username = rawUsername.trim()
        if (username.isEmpty()) return AuthResult.Error("Username tidak boleh kosong.")
        if (username.length < 3) return AuthResult.Error("Username minimal 3 karakter.")
        if (!USERNAME_REGEX.matches(username)) {
            return AuthResult.Error("Username hanya boleh huruf, angka, titik, atau underscore.")
        }
        if (password.length < 6) return AuthResult.Error("Password minimal 6 karakter.")
        if (password != confirmPassword) return AuthResult.Error("Ulangi password tidak cocok.")

        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
            put("confirmPassword", confirmPassword)
        }
        val res = apiRequest("POST", "/api/auth/register", body = body)
        if (res.networkError) {
            return AuthResult.Error("Tidak dapat terhubung ke server. Periksa koneksi internetmu.")
        }
        val json = res.json
        if (res.code in 200..299 && json?.optBoolean("ok") == true) {
            val token = json.optString("token", "")
            val accObj = json.optJSONObject("account")
            if (token.isNotEmpty() && accObj != null) {
                val appCtx = context.applicationContext
                val prevUser = currentUser?.username
                if (prevUser != null && !prevUser.equals(username, ignoreCase = true)) {
                    PlaybackService.stopAndClearForLogout(appCtx)
                }
                val account = parseAndPersistAccount(appCtx, token, accObj)
                currentUser = account
                initialized = true
                return AuthResult.Success(account)
            }
        }
        val msg = json?.optString("error", "").takeIf { !it.isNullOrBlank() }
            ?: "Pendaftaran gagal (${res.code}). Coba lagi."
        return AuthResult.Error(msg)
    }

    fun login(context: Context, rawUsername: String, password: String): AuthResult {
        val username = rawUsername.trim()
        if (username.isEmpty() || password.isEmpty()) {
            return AuthResult.Error("Masukkan username dan password.")
        }

        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
        }
        val res = apiRequest("POST", "/api/auth/login", body = body)
        if (res.networkError) {
            return AuthResult.Error("Tidak dapat terhubung ke server. Periksa koneksi internetmu.")
        }
        val json = res.json
        if (res.code in 200..299 && json?.optBoolean("ok") == true) {
            val token = json.optString("token", "")
            val accObj = json.optJSONObject("account")
            if (token.isNotEmpty() && accObj != null) {
                val appCtx = context.applicationContext
                val prevUser = currentUser?.username
                if (prevUser != null && !prevUser.equals(username, ignoreCase = true)) {
                    // Switching accounts: clear previous user's audio & queue completely
                    PlaybackService.stopAndClearForLogout(appCtx)
                }
                val account = parseAndPersistAccount(appCtx, token, accObj)
                currentUser = account
                initialized = true
                return AuthResult.Success(account)
            }
        }
        val msg = json?.optString("error", "").takeIf { !it.isNullOrBlank() }
            ?: "Username atau password salah."
        return AuthResult.Error(msg)
    }

    fun saveAvatarFromUri(context: Context, uri: Uri): String? {
        val appCtx = context.applicationContext
        val jpegBytes = decodeAndCompressAvatar(appCtx, uri) ?: return null
        return saveAvatarBytes(appCtx, jpegBytes)
    }

    fun saveAvatarBytes(context: Context, jpegBytes: ByteArray): String? {
        val active = currentUser ?: return null
        val appCtx = context.applicationContext
        lastLocalAvatarChangeMs.set(System.currentTimeMillis())

        val dir = File(appCtx.filesDir, "valora_avatars").apply { mkdirs() }
        val safeName = active.username.lowercase().replace(Regex("[^a-z0-9._]"), "_")
        val dest = File(dir, "avatar_${safeName}_${System.currentTimeMillis()}.jpg")
        val savedLocal = runCatching {
            dest.writeBytes(jpegBytes)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (!savedLocal) return null

        // Delete previous local avatar files for this user so stale files never linger
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("avatar_${safeName}_") && f.absolutePath != dest.absolutePath) {
                runCatching { f.delete() }
            }
        }

        val updated = active.copy(avatarPath = dest.absolutePath)
        currentUser = updated
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        saveCachedUser(prefs, updated)

        if (token.isNotEmpty()) {
            runCatching {
                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                val body = JSONObject().apply {
                    put("imageBase64", b64)
                    put("mimeType", "image/jpeg")
                }
                apiRequest("POST", "/api/auth/avatar", body = body, token = token)
            }
        }
        return dest.absolutePath
    }

    fun removeAvatar(context: Context): Boolean {
        val active = currentUser ?: return false
        val appCtx = context.applicationContext
        active.avatarPath?.let { old -> runCatching { File(old).delete() } }
        val updated = active.copy(avatarPath = null)
        currentUser = updated
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        saveCachedUser(prefs, updated)
        if (token.isNotEmpty()) {
            Thread {
                runCatching {
                    apiRequest("POST", "/api/auth/avatar", body = JSONObject().put("remove", true), token = token)
                }
            }.start()
        }
        return true
    }

    fun uploadBannerToCloud(context: Context, jpegBytes: ByteArray?): Boolean {
        val appCtx = context.applicationContext
        val token = getSavedToken(appCtx)
        if (token.isEmpty()) return false
        val body = if (jpegBytes == null) {
            JSONObject().put("remove", true)
        } else {
            JSONObject().apply {
                put("imageBase64", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
                put("mimeType", "image/jpeg")
            }
        }
        val res = apiRequest("POST", "/api/auth/banner", body = body, token = token)
        if (res.code == 401) {
            clearSession(appCtx)
            return false
        }
        return res.code in 200..299 && res.json?.optBoolean("ok") == true
    }

    fun syncProfileToCloud(context: Context, payload: JSONObject, expectedMutationSeq: Long? = null): Boolean {
        val appCtx = context.applicationContext
        val token = getSavedToken(appCtx)
        if (token.isEmpty()) return false
        val res = apiRequest("POST", "/api/auth/profile", body = payload, token = token)
        if (res.code == 401) {
            clearSession(appCtx)
            return false
        }
        if (res.code in 200..299 && res.json?.optBoolean("ok") == true) {
            if (expectedMutationSeq != null && ProfileCustomizationStore.hasNewerLocalMutation(expectedMutationSeq)) {
                return true
            }
            val accObj = res.json.optJSONObject("account")
            if (accObj != null) {
                val synced = parseAndPersistAccount(appCtx, token, accObj, downloadBannerIfMissing = false, downloadAvatarIfMissing = false)
                currentUser = synced
            }
            return true
        }
        return false
    }

    fun searchUsers(query: String, limit: Int = 25): UserSearchResult {
        val safeLimit = limit.coerceIn(1, 30)
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val res = apiRequest("GET", "/api/users/search?q=$encoded&limit=$safeLimit")
        if (res.networkError) {
            return UserSearchResult(emptyList(), "Tidak dapat terhubung ke server. Periksa koneksi internetmu.")
        }
        val json = res.json
        if (res.code in 200..299 && json?.optBoolean("ok") == true) {
            val arr = json.optJSONArray("users")
            val list = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        parsePublicUser(obj)?.let { add(it) }
                    }
                }
            }
            return UserSearchResult(list, null)
        }
        val msg = json?.optString("error", "").takeIf { !it.isNullOrBlank() }
            ?: "Fitur cari pengguna belum aktif di server (${res.code})."
        return UserSearchResult(emptyList(), msg)
    }

    fun fetchUserProfile(context: Context, username: String): PublicProfileResult {
        val clean = username.trim()
        if (clean.isEmpty()) return PublicProfileResult(null, "Username tidak valid.")
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val token = getSavedToken(context.applicationContext).takeIf { it.isNotEmpty() }
        val res = apiRequest("GET", "/api/users/profile?username=$encoded", token = token)
        if (res.networkError) {
            return PublicProfileResult(null, "Tidak dapat terhubung ke server.")
        }
        val json = res.json
        if (res.code in 200..299 && json?.optBoolean("ok") == true) {
            val userObj = json.optJSONObject("user")
            val parsed = userObj?.let { parsePublicUser(it) }
            if (parsed != null) return PublicProfileResult(parsed, null)
        }
        val msg = json?.optString("error", "").takeIf { !it.isNullOrBlank() }
            ?: "Gagal memuat profil pengguna (${res.code})."
        return PublicProfileResult(null, msg)
    }

    fun syncNow(context: Context): Boolean {
        val appCtx = context.applicationContext
        val token = getSavedToken(appCtx)
        if (token.isEmpty()) return false
        val res = apiRequest("GET", "/api/auth/me", token = token)
        if (res.code == 200 && res.json?.optBoolean("ok") == true) {
            val accObj = res.json.optJSONObject("account") ?: return false
            val synced = parseAndPersistAccount(appCtx, token, accObj)
            currentUser = synced
            return true
        }
        if (res.code == 401) {
            clearSession(appCtx)
        }
        return false
    }

    fun logout(context: Context) {
        val appCtx = context.applicationContext
        val token = getSavedToken(appCtx)
        // Stop playback, clear queue, abandon audio focus & stop foreground service immediately
        PlaybackService.stopAndClearForLogout(appCtx)
        clearSession(appCtx)
        if (token.isNotEmpty()) {
            Thread {
                runCatching { apiRequest("POST", "/api/auth/logout", token = token) }
            }.start()
        }
    }

    private fun getSavedToken(appCtx: Context): String =
        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_TOKEN, null)?.trim().orEmpty()

    private fun clearSession(appCtx: Context) {
        PlaybackService.stopAndClearForLogout(appCtx)
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER_JSON).apply()
        currentUser = null
        ProfileCustomizationStore.clearActiveInMemory()
        AppBackgroundStore.clearActiveInMemory()
    }

    private fun parsePublicUser(obj: JSONObject): PublicValoraUser? {
        val uname = obj.optString("username", "").trim()
        if (uname.isEmpty()) return null
        val role = obj.optString("role", "").takeIf { it.isNotBlank() && it != "null" }
            ?: if (obj.optBoolean("isAdmin", false)) "admin" else "user"
        val avatar = obj.optString("avatarUrl", "").takeIf { it.isNotBlank() && it != "null" }
        val banner = obj.optString("bannerUrl", "").takeIf { it.isNotBlank() && it != "null" }
        val ringId = ProfileRingCatalog.resolve(obj.optString("ringId", ProfileRingCatalog.DEFAULT_ID)).id
        val badgeId = obj.optString("badgeId", "none").takeIf { it.isNotBlank() && it != "null" } ?: "none"
        val layoutId = obj.optString("layoutId", "").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("layout_id", "").takeIf { it.isNotBlank() && it != "null" }
            ?: "klasik"
        val bannerAspectRatio = obj.optString("bannerAspectRatio", "").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("banner_aspect_ratio", "").takeIf { it.isNotBlank() && it != "null" }
            ?: "full"
        val patternId = obj.optString("patternId", "otomatis").takeIf { it.isNotBlank() && it != "null" } ?: "otomatis"
        val accentIdx = obj.optInt("accentColorIndex", 0).coerceIn(0, 8)
        val bgOpacity = obj.optDouble("bgOpacity", 0.65).toFloat().coerceIn(0f, 1f)
        val flameStyle = if (obj.has("flameStyle") && !obj.isNull("flameStyle")) obj.optInt("flameStyle") else null
        val publicVisible = obj.optBoolean("publicVisible", true)
        val bio = obj.optString("bio", "").takeIf { it != "null" } ?: ""
        val streakDays = obj.optInt("streakDays", 0).coerceAtLeast(0)
        return PublicValoraUser(
            username = uname,
            role = role,
            avatarUrl = avatar,
            bannerUrl = banner,
            ringId = ringId,
            badgeId = badgeId,
            layoutId = layoutId,
            bannerAspectRatio = bannerAspectRatio,
            patternId = patternId,
            accentColorIndex = accentIdx,
            bgOpacity = bgOpacity,
            flameStyle = flameStyle,
            publicVisible = publicVisible,
            bio = bio,
            streakDays = streakDays,
            createdAt = obj.optLong("createdAt", 0L),
        )
    }

    private fun parseAndPersistAccount(
        appCtx: Context,
        token: String,
        accObj: JSONObject,
        downloadBannerIfMissing: Boolean = true,
        downloadAvatarIfMissing: Boolean = true,
    ): LocalAccount {
        val username = accObj.optString("username", "User")
        val role = accObj.optString("role", "").takeIf { it.isNotBlank() && it != "null" }
            ?: if (accObj.optBoolean("isAdmin", false)) "admin" else "user"
        val createdAt = accObj.optLong("createdAt", 0L)
        val avatarUrl = accObj.optString("avatarUrl", "").takeIf { it.isNotBlank() && it != "null" }
        val existingLocalAvatar = currentUser
            ?.takeIf { it.username.equals(username, ignoreCase = true) }
            ?.avatarPath
            ?.takeIf { it.isNotBlank() && File(it).exists() }
        val recentLocalAvatarChange = (System.currentTimeMillis() - lastLocalAvatarChangeMs.get()) < 60_000L
        val avatarPath = when {
            !downloadAvatarIfMissing && existingLocalAvatar != null -> existingLocalAvatar
            recentLocalAvatarChange && existingLocalAvatar != null -> existingLocalAvatar
            else -> materializeImage(appCtx, "valora_avatars", "avatar", username, avatarUrl) ?: existingLocalAvatar
        }
        val account = LocalAccount(username = username, role = role, avatarPath = avatarPath, createdAt = createdAt)

        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TOKEN, token).apply()
        saveCachedUser(prefs, account)

        // Hydrate cloud profile customization (banner, ring, layout, flameStyle, badge, privacy)
        val bannerUrl = accObj.optString("bannerUrl", "").takeIf { it.isNotBlank() && it != "null" }
        val recentLocalBannerChange = (System.currentTimeMillis() - lastLocalBannerChangeMs.get()) < 60_000L
        val bannerPath = if (downloadBannerIfMissing && !recentLocalBannerChange && bannerUrl != null) {
            materializeImage(appCtx, "valora_banners", "banner", username, bannerUrl)
        } else {
            null
        }
        val claimedArr: JSONArray? = accObj.optJSONArray("claimedTiers")
        val claimedSet = buildSet {
            if (claimedArr != null) {
                for (i in 0 until claimedArr.length()) {
                    val v = claimedArr.optString(i, "").trim().lowercase()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }
        val flameStyle = if (accObj.has("flameStyle") && !accObj.isNull("flameStyle")) accObj.optInt("flameStyle") else null
        ProfileCustomizationStore.applyCloudProfile(
            context = appCtx,
            username = username,
            bannerPath = bannerPath,
            hasBannerField = accObj.has("bannerUrl"),
            bannerRemoved = accObj.has("bannerUrl") && bannerUrl == null,
            ringId = accObj.optString("ringId", "").takeIf { it.isNotBlank() && it != "null" },
            badgeId = accObj.optString("badgeId", "").takeIf { it.isNotBlank() && it != "null" },
            layoutId = accObj.optString("layoutId", "").takeIf { it.isNotBlank() && it != "null" }
                ?: accObj.optString("layout_id", "").takeIf { it.isNotBlank() && it != "null" },
            bannerAspectRatio = accObj.optString("bannerAspectRatio", "").takeIf { it.isNotBlank() && it != "null" }
                ?: accObj.optString("banner_aspect_ratio", "").takeIf { it.isNotBlank() && it != "null" },
            patternId = accObj.optString("patternId", "").takeIf { it.isNotBlank() && it != "null" },
            accentColorIndex = if (accObj.has("accentColorIndex")) accObj.optInt("accentColorIndex", 0) else null,
            bgOpacity = if (accObj.has("bgOpacity")) accObj.optDouble("bgOpacity", 0.65).toFloat() else null,
            flameStyle = flameStyle,
            hasFlameField = accObj.has("flameStyle"),
            publicVisible = if (accObj.has("publicVisible")) accObj.optBoolean("publicVisible", true) else null,
            bio = if (accObj.has("bio")) accObj.optString("bio", "") else null,
            claimedTiers = if (claimedArr != null) claimedSet else null,
        )
        AppBackgroundStore.reloadForUser(appCtx, username)
        return account
    }

    private fun saveCachedUser(prefs: android.content.SharedPreferences, account: LocalAccount) {
        val obj = JSONObject().apply {
            put("username", account.username)
            put("role", account.role)
            put("avatarPath", account.avatarPath ?: JSONObject.NULL)
            put("createdAt", account.createdAt)
        }
        prefs.edit().putString(KEY_USER_JSON, obj.toString()).apply()
    }

    private fun JSONObject.toCachedAccount(): LocalAccount {
        val path = optString("avatarPath", "").takeIf { it.isNotBlank() && it != "null" && File(it).exists() }
        val username = optString("username", "User")
        val role = optString("role", "user").takeIf { it.isNotBlank() && it != "null" } ?: "user"
        return LocalAccount(
            username = username,
            role = role,
            avatarPath = path,
            createdAt = optLong("createdAt", 0L),
        )
    }

    private fun materializeImage(
        appCtx: Context,
        folderName: String,
        prefix: String,
        username: String,
        imageUrl: String?,
    ): String? {
        if (imageUrl.isNullOrBlank()) return null
        val dir = File(appCtx.filesDir, folderName).apply { mkdirs() }
        val safeName = username.lowercase().replace(Regex("[^a-z0-9._]"), "_")
        return runCatching {
            val bytes: ByteArray? = when {
                imageUrl.startsWith("data:image/") && imageUrl.contains(";base64,") -> {
                    val b64 = imageUrl.substringAfter(";base64,")
                    Base64.decode(b64, Base64.DEFAULT)
                }
                imageUrl.startsWith("http://") || imageUrl.startsWith("https://") -> {
                    val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                    }
                    try {
                        if (conn.responseCode in 200..299) conn.inputStream.use { it.readBytes() } else null
                    } finally {
                        conn.disconnect()
                    }
                }
                else -> null
            }
            if (bytes != null && bytes.isNotEmpty()) {
                val hash = MessageDigest.getInstance("SHA-256")
                    .digest(bytes)
                    .take(6)
                    .joinToString("") { "%02x".format(it) }
                val dest = File(dir, "${prefix}_${safeName}_${hash}.jpg")
                if (!dest.exists() || dest.length() != bytes.size.toLong()) {
                    dest.writeBytes(bytes)
                }
                dir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("${prefix}_${safeName}_") && f.absolutePath != dest.absolutePath) {
                        runCatching { f.delete() }
                    }
                }
                dest.absolutePath
            } else {
                null
            }
        }.getOrNull()
    }

    private fun decodeAndCompressAvatar(appCtx: Context, uri: Uri): ByteArray? = runCatching {
        val raw = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        val maxDim = 512
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return@runCatching raw
        val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
        val finalBmp = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (finalBmp !== decoded) finalBmp.recycle()
        decoded.recycle()
        out.toByteArray()
    }.getOrNull()

    private data class ApiResponse(
        val code: Int,
        val json: JSONObject?,
        val networkError: Boolean = false,
    )

    private fun apiRequest(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null,
    ): ApiResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$API_BASE$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    val bytes = body.toString().toByteArray(Charsets.UTF_8)
                    setFixedLengthStreamingMode(bytes.size)
                    outputStream.use { it.write(bytes) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val parsed = runCatching { if (text.isNotBlank()) JSONObject(text) else null }.getOrNull()
            ApiResponse(code = code, json = parsed)
        } catch (_: Throwable) {
            ApiResponse(code = -1, json = null, networkError = true)
        } finally {
            conn?.disconnect()
        }
    }
}
