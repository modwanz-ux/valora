package com.valora.music.feature.account.local

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

@Immutable
data class LocalAccount(
    val username: String,
    val avatarPath: String? = null,
    val createdAt: Long = 0L,
) {
    val initial: String
        get() = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
}

sealed interface AuthResult {
    data class Success(val account: LocalAccount) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Local username/password authentication with salted PBKDF2-HMAC-SHA256 password hashing
 * and persistent session storage (no Google Login or external OAuth).
 */
object LocalAuthManager {
    private const val PREF_NAME = "valora_local_auth_v1"
    private const val KEY_ACCOUNTS = "accounts_json"
    private const val KEY_ACTIVE = "active_username"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{3,24}$")

    var initialized by mutableStateOf(false)
        private set

    var currentUser by mutableStateOf<LocalAccount?>(null)
        private set

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val active = prefs.getString(KEY_ACTIVE, null)?.trim().orEmpty()
        if (active.isNotEmpty()) {
            val found = findAccountObj(prefs, active)
            if (found != null) {
                currentUser = found.toLocalAccount()
            }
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

        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val arr = readAccounts(prefs)
        val lower = username.lowercase()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("usernameLower") == lower) {
                return AuthResult.Error("Username @$username sudah digunakan. Pilih username lain.")
            }
        }

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(password, salt)
        val now = System.currentTimeMillis()
        val entry = JSONObject().apply {
            put("username", username)
            put("usernameLower", lower)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            put("avatarPath", JSONObject.NULL)
            put("createdAt", now)
        }
        arr.put(entry)
        prefs.edit()
            .putString(KEY_ACCOUNTS, arr.toString())
            .putString(KEY_ACTIVE, lower)
            .apply()

        val account = LocalAccount(username = username, avatarPath = null, createdAt = now)
        currentUser = account
        initialized = true
        return AuthResult.Success(account)
    }

    fun login(context: Context, rawUsername: String, password: String): AuthResult {
        val username = rawUsername.trim()
        if (username.isEmpty() || password.isEmpty()) {
            return AuthResult.Error("Masukkan username dan password.")
        }
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val obj = findAccountObj(prefs, username.lowercase())
            ?: return AuthResult.Error("Username atau password salah.")

        val saltB64 = obj.optString("salt", "")
        val hashB64 = obj.optString("hash", "")
        if (saltB64.isEmpty() || hashB64.isEmpty()) {
            return AuthResult.Error("Data akun tidak valid.")
        }
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = hashPassword(password, salt)
        if (!MessageDigest.isEqual(expected, actual)) {
            return AuthResult.Error("Username atau password salah.")
        }

        val lower = obj.optString("usernameLower")
        prefs.edit().putString(KEY_ACTIVE, lower).apply()
        val account = obj.toLocalAccount()
        currentUser = account
        initialized = true
        return AuthResult.Success(account)
    }

    fun saveAvatarFromUri(context: Context, uri: Uri): String? {
        val active = currentUser ?: return null
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, "valora_avatars").apply { mkdirs() }
        val safeName = active.username.lowercase().replace(Regex("[^a-z0-9._]"), "_")
        val dest = File(dir, "avatar_${safeName}_${System.currentTimeMillis()}.jpg")
        val copied = runCatching {
            appCtx.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (!copied) return null

        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val arr = readAccounts(prefs)
        val lower = active.username.lowercase()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("usernameLower") == lower) {
                obj.put("avatarPath", dest.absolutePath)
                break
            }
        }
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
        currentUser = active.copy(avatarPath = dest.absolutePath)
        return dest.absolutePath
    }

    fun logout(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_ACTIVE).apply()
        currentUser = null
    }

    private fun readAccounts(prefs: android.content.SharedPreferences): JSONArray {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return JSONArray()
        return runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
    }

    private fun findAccountObj(prefs: android.content.SharedPreferences, lower: String): JSONObject? {
        val arr = readAccounts(prefs)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("usernameLower") == lower) return obj
        }
        return null
    }

    private fun JSONObject.toLocalAccount(): LocalAccount {
        val path = optString("avatarPath", "").takeIf { it.isNotBlank() && it != "null" && File(it).exists() }
        return LocalAccount(
            username = optString("username", "User"),
            avatarPath = path,
            createdAt = optLong("createdAt", 0L),
        )
    }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return skf.generateSecret(spec).encoded
    }
}
