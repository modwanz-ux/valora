package com.valora.music.feature.you

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Persistent media storage, integrity validation, and automatic reinstall recovery engine
 * for VALORA Video/GIF Banners and Transparent Profile Avatars.
 *
 * Architecture:
 * - Primary playback storage: non-cache internal app directory (`filesDir/valora_banners`, `filesDir/valora_avatars`).
 * - Persistent cross-reinstall vault: Android MediaStore public collections (`Movies/VALORA` for video banners,
 *   `Pictures/VALORA` for GIF banners and lossless PNG/WebP avatars) which survive app uninstall, reinstall,
 *   cache clear, and app updates even when the cloud backend cannot store raw MP4/GIF payloads.
 * - Metadata manifest: structured JSON per account stored under `filesDir/valora_vault_meta`.
 */
object ProfileMediaVault {
    private const val VAULT_SUBDIR = "VALORA"
    private const val META_DIR = "valora_vault_meta"

    private fun safeUserKey(username: String?): String {
        val clean = username?.trim()?.lowercase()?.replace(Regex("[^a-z0-9._]"), "_").orEmpty()
        return if (clean.isEmpty()) "guest" else clean
    }

    fun requiredReadPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_IMAGES,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasMediaReadPermission(context: Context): Boolean =
        requiredReadPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }

    fun validateVideoFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4096L) return false
        if (detectFileMediaKind(file.absolutePath) != BannerMediaKind.VIDEO) return false
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (dur <= 0L) return false
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val ok = frame != null
            frame?.recycle()
            ok
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun validateGifFile(file: File): Boolean {
        if (!file.exists() || file.length() < 64L) return false
        return detectFileMediaKind(file.absolutePath) == BannerMediaKind.GIF
    }

    fun validateImageFile(file: File): Boolean {
        if (!file.exists() || file.length() < 64L) return false
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        }.getOrDefault(false)
    }

    fun computeSha256(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    fun saveMetadataManifest(
        context: Context,
        username: String?,
        bannerPath: String? = null,
        bannerKind: BannerMediaKind? = null,
        ringId: String? = null,
        avatarPath: String? = null,
    ) {
        val appCtx = context.applicationContext
        val key = safeUserKey(username)
        val dir = File(appCtx.filesDir, META_DIR).apply { mkdirs() }
        val metaFile = File(dir, "meta_$key.json")
        runCatching {
            val obj = if (metaFile.exists()) {
                runCatching { JSONObject(metaFile.readText()) }.getOrDefault(JSONObject())
            } else {
                JSONObject()
            }
            obj.put("username", key)
            if (bannerPath != null) {
                val f = File(bannerPath)
                obj.put("bannerPath", bannerPath)
                obj.put("bannerFileName", f.name)
                obj.put("bannerKind", (bannerKind ?: detectFileMediaKind(bannerPath)).name)
                obj.put("isPingPong", BannerPingPongProcessor.isAlreadyPingPong(bannerPath))
                if (f.exists()) obj.put("bannerSha256", computeSha256(f))
            }
            if (ringId != null) {
                obj.put("ringId", ProfileRingCatalog.resolve(ringId).id)
            }
            if (avatarPath != null) {
                val f = File(avatarPath)
                obj.put("avatarPath", avatarPath)
                obj.put("avatarFileName", f.name)
                if (f.exists()) obj.put("avatarSha256", computeSha256(f))
            }
            obj.put("updatedAt", System.currentTimeMillis())
            metaFile.writeText(obj.toString())
        }
    }

    /**
     * Mirrors the user's Video or Animated GIF banner into Android MediaStore (`Movies/VALORA` or `Pictures/VALORA`)
     * so the original animated file survives uninstall, reinstall, cache clear, and updates.
     */
    fun backupBannerToVault(
        context: Context,
        username: String?,
        sourceFile: File,
        kind: BannerMediaKind,
    ): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
        val appCtx = context.applicationContext
        val key = safeUserKey(username)
        val ext = sourceFile.extension.lowercase().ifBlank {
            when (kind) {
                BannerMediaKind.VIDEO -> "mp4"
                BannerMediaKind.GIF -> "gif"
                BannerMediaKind.STATIC_IMAGE -> "jpg"
            }
        }
        val mime = when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "3gp" -> "video/3gpp"
            "gif" -> "image/gif"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val isPingPong = BannerPingPongProcessor.isAlreadyPingPong(sourceFile.absolutePath)
        val displayName = if (kind == BannerMediaKind.VIDEO && isPingPong) {
            "valora_banner_${key}_pp2.$ext"
        } else {
            "valora_banner_${key}.$ext"
        }
        val prefix = "valora_banner_${key}"

        saveMetadataManifest(appCtx, username, bannerPath = sourceFile.absolutePath, bannerKind = kind)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (kind == BannerMediaKind.VIDEO) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (kind == BannerMediaKind.VIDEO) {
                "${Environment.DIRECTORY_MOVIES}/$VAULT_SUBDIR"
            } else {
                "${Environment.DIRECTORY_PICTURES}/$VAULT_SUBDIR"
            }

            // Clean up any older vault banners owned by this install before inserting the latest
            deleteVaultEntries(appCtx, MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), prefix)
            deleteVaultEntries(appCtx, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), prefix)

            return runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = appCtx.contentResolver.insert(collection, values) ?: return@runCatching false
                try {
                    appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
                    } ?: return@runCatching false
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    appCtx.contentResolver.update(uri, done, null, null)
                    true
                } catch (_: Throwable) {
                    runCatching { appCtx.contentResolver.delete(uri, null, null) }
                    false
                }
            }.getOrDefault(false)
        }

        // Legacy Android 8-9 fallback
        return runCatching {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (kind == BannerMediaKind.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES,
            )
            val dir = File(baseDir, VAULT_SUBDIR).apply { mkdirs() }
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefix)) runCatching { f.delete() }
            }
            val dest = File(dir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
    }

    /**
     * Mirrors the user's lossless transparent PNG/WebP/JPG avatar into `Pictures/VALORA`
     * so reinstalls restore full transparency instead of flattened cloud JPEGs.
     */
    fun backupAvatarToVault(
        context: Context,
        username: String?,
        sourceFile: File,
        ext: String,
        mime: String,
    ): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
        val appCtx = context.applicationContext
        val key = safeUserKey(username)
        val prefix = "valora_avatar_${key}"
        val displayName = "${prefix}.$ext"

        saveMetadataManifest(appCtx, username, avatarPath = sourceFile.absolutePath)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            deleteVaultEntries(appCtx, collection, prefix)
            return runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$VAULT_SUBDIR")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = appCtx.contentResolver.insert(collection, values) ?: return@runCatching false
                try {
                    appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
                    } ?: return@runCatching false
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    appCtx.contentResolver.update(uri, done, null, null)
                    true
                } catch (_: Throwable) {
                    runCatching { appCtx.contentResolver.delete(uri, null, null) }
                    false
                }
            }.getOrDefault(false)
        }

        return runCatching {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), VAULT_SUBDIR)
                .apply { mkdirs() }
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefix)) runCatching { f.delete() }
            }
            val dest = File(dir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
    }

    fun removeBannerFromVault(context: Context, username: String?) {
        val appCtx = context.applicationContext
        val prefix = "valora_banner_${safeUserKey(username)}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            deleteVaultEntries(appCtx, MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), prefix)
            deleteVaultEntries(appCtx, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), prefix)
        }
    }

    fun removeAvatarFromVault(context: Context, username: String?) {
        val appCtx = context.applicationContext
        val prefix = "valora_avatar_${safeUserKey(username)}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            deleteVaultEntries(appCtx, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), prefix)
        }
    }

    private fun deleteVaultEntries(appCtx: Context, collection: Uri, displayNamePrefix: String) {
        runCatching {
            val proj = arrayOf(MediaStore.MediaColumns._ID)
            val sel = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("$displayNamePrefix%")
            appCtx.contentResolver.query(collection, proj, sel, args, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    runCatching { appCtx.contentResolver.delete(uri, null, null) }
                }
            }
        }
    }

    /**
     * Automatically searches the persistent MediaStore vault (`Movies/VALORA` and `Pictures/VALORA`)
     * for this user's animated Video or GIF banner, validates integrity, and restores it into
     * internal non-cache storage (`filesDir/valora_banners`).
     */
    fun restoreAnimatedBannerFromVault(context: Context, username: String?): String? {
        val appCtx = context.applicationContext
        val key = safeUserKey(username)
        val prefix = "valora_banner_${key}"
        val destDir = File(appCtx.filesDir, "valora_banners").apply { mkdirs() }

        // 1. Try Video Banner from Movies/VALORA first
        val videoMatch = queryLatestVaultEntry(
            appCtx = appCtx,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            prefix = prefix,
        )
        if (videoMatch != null) {
            val (uri, displayName) = videoMatch
            val ext = displayName.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
            val isPp = displayName.lowercase().contains("_pp2")
            val destName = if (isPp) {
                "banner_u_${key}_restored_${System.currentTimeMillis()}_pp2.$ext"
            } else {
                "banner_u_${key}_restored_${System.currentTimeMillis()}.$ext"
            }
            val dest = File(destDir, destName)
            val copied = copyUriToFile(appCtx, uri, dest)
            if (copied && validateVideoFile(dest)) {
                saveMetadataManifest(appCtx, username, bannerPath = dest.absolutePath, bannerKind = BannerMediaKind.VIDEO)
                return dest.absolutePath
            } else {
                runCatching { dest.delete() }
            }
        }

        // 2. Try Animated GIF Banner from Pictures/VALORA
        val gifMatch = queryLatestVaultEntry(
            appCtx = appCtx,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            prefix = prefix,
            requiredSuffix = ".gif",
        )
        if (gifMatch != null) {
            val (uri, _) = gifMatch
            val dest = File(destDir, "banner_u_${key}_restored_${System.currentTimeMillis()}.gif")
            val copied = copyUriToFile(appCtx, uri, dest)
            if (copied && validateGifFile(dest)) {
                saveMetadataManifest(appCtx, username, bannerPath = dest.absolutePath, bannerKind = BannerMediaKind.GIF)
                return dest.absolutePath
            } else {
                runCatching { dest.delete() }
            }
        }

        // 3. Direct public-directory fallback (helps on HyperOS/MIUI when MediaStore index lags behind)
        val directDirs = listOf(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), VAULT_SUBDIR),
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), VAULT_SUBDIR),
        )
        for (dir in directDirs) {
            val candidate = runCatching {
                dir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith(prefix) && it.length() > 64L }
                    ?.sortedWith(
                        compareByDescending<File> { it.name.lowercase().contains("_pp2") }
                            .thenByDescending { it.lastModified() },
                    )
                    ?.firstOrNull()
            }.getOrNull() ?: continue
            val kind = detectFileMediaKind(candidate.absolutePath)
            if (kind == BannerMediaKind.VIDEO || kind == BannerMediaKind.GIF) {
                val ext = candidate.extension.lowercase().ifBlank { if (kind == BannerMediaKind.VIDEO) "mp4" else "gif" }
                val suffix = if (candidate.name.lowercase().contains("_pp2")) "_pp2" else ""
                val dest = File(destDir, "banner_u_${key}_restored_${System.currentTimeMillis()}$suffix.$ext")
                val copied = runCatching { candidate.copyTo(dest, overwrite = true); dest.exists() }.getOrDefault(false)
                val valid = if (kind == BannerMediaKind.VIDEO) validateVideoFile(dest) else validateGifFile(dest)
                if (copied && valid) {
                    saveMetadataManifest(appCtx, username, bannerPath = dest.absolutePath, bannerKind = kind)
                    return dest.absolutePath
                } else {
                    runCatching { dest.delete() }
                }
            }
        }

        return null
    }

    /**
     * Restores the user's lossless transparent PNG/WebP avatar from `Pictures/VALORA` if available.
     */
    fun restoreAvatarFromVault(context: Context, username: String?): String? {
        val appCtx = context.applicationContext
        val key = safeUserKey(username)
        val prefix = "valora_avatar_${key}"
        val match = queryLatestVaultEntry(
            appCtx = appCtx,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            prefix = prefix,
        ) ?: return null

        val (uri, displayName) = match
        val ext = displayName.substringAfterLast('.', "png").lowercase().ifBlank { "png" }
        val destDir = File(appCtx.filesDir, "valora_avatars").apply { mkdirs() }
        val dest = File(destDir, "avatar_${key}_restored_${System.currentTimeMillis()}.$ext")
        val copied = copyUriToFile(appCtx, uri, dest)
        if (copied && validateImageFile(dest)) {
            saveMetadataManifest(appCtx, username, avatarPath = dest.absolutePath)
            return dest.absolutePath
        }
        runCatching { dest.delete() }
        return null
    }

    private fun queryLatestVaultEntry(
        appCtx: Context,
        collection: Uri,
        prefix: String,
        requiredSuffix: String? = null,
    ): Pair<Uri, String>? = runCatching {
        val proj = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val sel = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("$prefix%")
        val sort = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        var fallbackMatch: Pair<Uri, String>? = null
        appCtx.contentResolver.query(collection, proj, sel, args, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            while (c.moveToNext()) {
                val name = c.getString(nameCol)?.trim().orEmpty()
                if (name.isEmpty()) continue
                if (requiredSuffix != null && !name.lowercase().endsWith(requiredSuffix)) continue
                val entry = ContentUris.withAppendedId(collection, c.getLong(idCol)) to name
                if (name.lowercase().contains("_pp2")) return@runCatching entry
                if (fallbackMatch == null) fallbackMatch = entry
            }
        }
        if (fallbackMatch != null) return@runCatching fallbackMatch
        null
    }.getOrNull()

    private fun copyUriToFile(appCtx: Context, uri: Uri, dest: File): Boolean = runCatching {
        appCtx.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { out -> input.copyTo(out, 16 * 1024) }
        } ?: return@runCatching false
        dest.exists() && dest.length() > 0L
    }.getOrDefault(false)
}
