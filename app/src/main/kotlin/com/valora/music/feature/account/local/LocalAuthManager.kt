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
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Immutable
data class LocalAccount(
    val username: String,
    val avatarPath: String? = null,
    val createdAt: Long = 0L,
) {
    val initial: String
        get() = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"

    /** Strictly true ONLY for the exact username "admin" (case-insensitive). */
    val isAdmin: Boolean
        get() = username.trim().equals("admin", ignoreCase = true)
}

@Immutable
data class PublicValoraUser(
    val username: String,
    val avatarUrl: String? = null,
    val createdAt: Long = 0L,
) {
    val initial: String
        get() = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"

    val isAdmin: Boolean
        get() = username.trim().equals("admin", ignoreCase = true)
}

data class UserSearchResult(
    val users: List<PublicValoraUser>,
    val error: String? = null,
)

sealed interface AuthResult {
    data class Success(val account: LocalAccount) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Cloud-backed VALORA account authentication via https://valora-music-api.vercel.app
 * (backed by permanent Supabase PostgreSQL storage), with instant local session cache
 * so startup stays fast and accounts survive app data clears or device switches.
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

    var currentUser by mutableStateOf<LocalAccount?>(null)
        private set

    /** Strictly true ONLY when logged in with exact username "admin". No other user can unlock admin perks. */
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
                com.valora.music.feature.you.ProfileCustomizationStore.reloadForUser(appCtx, acc.username)
            }
            // Refresh profile silently in background without blocking app startup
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
                val account = parseAndPersistAccount(context.applicationContext, token, accObj)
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
                val account = parseAndPersistAccount(context.applicationContext, token, accObj)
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
        val active = currentUser ?: return null
        val appCtx = context.applicationContext
        val jpegBytes = decodeAndCompressAvatar(appCtx, uri) ?: return null

        val dir = File(appCtx.filesDir, "valora_avatars").apply { mkdirs() }
        val safeName = active.username.lowercase().replace(Regex("[^a-z0-9._]"), "_")
        val dest = File(dir, "avatar_${safeName}_${System.currentTimeMillis()}.jpg")
        val savedLocal = runCatching {
            dest.writeBytes(jpegBytes)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (!savedLocal) return null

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
        saveCachedUser(prefs, updated)
        return true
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
                        val uname = obj.optString("username", "").trim()
                        if (uname.isEmpty()) continue
                        val avatar = obj.optString("avatarUrl", "").takeIf { it.isNotBlank() && it != "null" }
                        add(
                            PublicValoraUser(
                                username = uname,
                                avatarUrl = avatar,
                                createdAt = obj.optLong("createdAt", 0L),
                            ),
                        )
                    }
                }
            }
            return UserSearchResult(list, null)
        }
        val msg = json?.optString("error", "").takeIf { !it.isNullOrBlank() }
            ?: "Fitur cari pengguna belum aktif di server (${res.code})."
        return UserSearchResult(emptyList(), msg)
    }

    fun syncNow(context: Context): Boolean {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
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
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        clearSession(appCtx)
        if (token.isNotEmpty()) {
            Thread {
                runCatching { apiRequest("POST", "/api/auth/logout", token = token) }
            }.start()
        }
    }

    private fun clearSession(appCtx: Context) {
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER_JSON).apply()
        currentUser = null
        com.valora.music.feature.you.ProfileCustomizationStore.clearActiveInMemory()
    }

    private fun parseAndPersistAccount(appCtx: Context, token: String, accObj: JSONObject): LocalAccount {
        val username = accObj.optString("username", "User")
        val createdAt = accObj.optLong("createdAt", 0L)
        val avatarUrl = accObj.optString("avatarUrl", "").takeIf { it.isNotBlank() && it != "null" }
        val avatarPath = materializeAvatar(appCtx, username, avatarUrl)
        val account = LocalAccount(username = username, avatarPath = avatarPath, createdAt = createdAt)

        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TOKEN, token).apply()
        saveCachedUser(prefs, account)
        com.valora.music.feature.you.ProfileCustomizationStore.reloadForUser(appCtx, account.username)
        return account
    }

    private fun saveCachedUser(prefs: android.content.SharedPreferences, account: LocalAccount) {
        val obj = JSONObject().apply {
            put("username", account.username)
            put("avatarPath", account.avatarPath ?: JSONObject.NULL)
            put("createdAt", account.createdAt)
        }
        prefs.edit().putString(KEY_USER_JSON, obj.toString()).apply()
    }

    private fun JSONObject.toCachedAccount(): LocalAccount {
        val path = optString("avatarPath", "").takeIf { it.isNotBlank() && it != "null" && File(it).exists() }
        return LocalAccount(
            username = optString("username", "User"),
            avatarPath = path,
            createdAt = optLong("createdAt", 0L),
        )
    }

    private fun materializeAvatar(appCtx: Context, username: String, avatarUrl: String?): String? {
        if (avatarUrl.isNullOrBlank()) return null
        val dir = File(appCtx.filesDir, "valora_avatars").apply { mkdirs() }
        val safeName = username.lowercase().replace(Regex("[^a-z0-9._]"), "_")
        val dest = File(dir, "avatar_${safeName}_cloud.jpg")
        return runCatching {
            val bytes: ByteArray? = when {
                avatarUrl.startsWith("data:image/") && avatarUrl.contains(";base64,") -> {
                    val b64 = avatarUrl.substringAfter(";base64,")
                    Base64.decode(b64, Base64.DEFAULT)
                }
                avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://") -> {
                    val conn = (URL(avatarUrl).openConnection() as HttpURLConnection).apply {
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
                dest.writeBytes(bytes)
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
