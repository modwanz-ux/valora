package com.valora.music.feature.you

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.valora.music.feature.account.local.LocalAuthManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

const val PUBLIC_PROFILE_SCREEN = "valora_public_profile"

@Immutable
data class ProfileBadgeOption(
    val id: String,
    val label: String,
    val symbol: String?,
    val requiredTierId: String? = null,
)

@Immutable
data class ProfilePatternOption(
    val id: String,
    val label: String,
)

val PROFILE_BADGE_OPTIONS = listOf(
    ProfileBadgeOption("none", "Tanpa lencana", null, null),
    ProfileBadgeOption("biasa", "Biasa", "✦", ProfileRingTier.BIASA.id),
    ProfileBadgeOption("langka", "Langka", "◈", ProfileRingTier.LANGKA.id),
    ProfileBadgeOption("epik", "Epik", "❖", ProfileRingTier.EPIK.id),
    ProfileBadgeOption("mistik", "Mistik", "✧", ProfileRingTier.MISTIK.id),
    ProfileBadgeOption("legenda", "Legenda", "♛", ProfileRingTier.LEGENDA.id),
)

val PROFILE_PATTERN_OPTIONS = listOf(
    ProfilePatternOption("otomatis", "Otomatis"),
    ProfilePatternOption("gumpalan", "Gumpalan"),
    ProfilePatternOption("pita", "Pita"),
    ProfilePatternOption("cincin", "Cincin"),
    ProfilePatternOption("gelombang", "Gelombang"),
    ProfilePatternOption("titik", "Titik"),
    ProfilePatternOption("kabut", "Kabut"),
)

val PROFILE_ACCENT_SWATCHES = listOf(
    Color(0xFF52525B), // Otomatis / Slate
    Color(0xFFEF4444), // Merah
    Color(0xFFF97316), // Oranye
    Color(0xFFEAB308), // Emas
    Color(0xFF10B981), // Zamrud
    Color(0xFF06B6D4), // Cyan
    Color(0xFF3B82F6), // Biru
    Color(0xFFA855F7), // Ungu
    Color(0xFFEC4899), // Merah muda
)

@Immutable
data class ProfileCustomizationState(
    val bannerPath: String? = null,
    val ringId: String = ProfileRingCatalog.DEFAULT_ID,
    val badgeId: String = "none",
    val claimedRewards: Set<String> = emptySet(),
    val patternId: String = "otomatis",
    val accentColorIndex: Int = 0,
    val bgOpacity: Float = 0.65f,
    val themeSongId: String? = null,
    val themeSongTitle: String? = null,
    val themeSongArtist: String? = null,
    val themeSongThumb: String? = null,
    val showThemeSong: Boolean = true,
    val showBanner: Boolean = true,
    val showStats: Boolean = true,
    val showStreak: Boolean = true,
    val showFavorites: Boolean = true,
    val showArtists: Boolean = true,
    val publicVisible: Boolean = true,
    val flameStyle: Int? = null,
    val bio: String = "",
) {
    val ringSpec: ProfileRingSpec
        get() = ProfileRingCatalog.resolve(ringId)

    val ringTier: ProfileRingTier
        get() = ringSpec.tier

    val badgeOption: ProfileBadgeOption
        get() = PROFILE_BADGE_OPTIONS.firstOrNull { it.id == badgeId } ?: PROFILE_BADGE_OPTIONS.first()

    val accentColor: Color
        get() = PROFILE_ACCENT_SWATCHES.getOrElse(accentColorIndex) { PROFILE_ACCENT_SWATCHES.first() }

    fun isTierClaimed(tier: ProfileRingTier, isAdmin: Boolean = LocalAuthManager.isAdmin): Boolean =
        isAdmin || tier == ProfileRingTier.BAWAAN || claimedRewards.contains(tier.id) || ringSpec.tier == tier

    fun isRingUnlocked(spec: ProfileRingSpec, isAdmin: Boolean = LocalAuthManager.isAdmin): Boolean =
        isTierClaimed(spec.tier, isAdmin)

    val claimedCount: Int
        get() = ProfileRingTier.REWARD_TIERS.count { claimedRewards.contains(it.id) }

    fun effectiveClaimedCount(isAdmin: Boolean = LocalAuthManager.isAdmin): Int =
        if (isAdmin) ProfileRingTier.REWARD_TIERS.size else claimedCount

    /** Returns the authorized active flame level (ADMIN: any 0..9; USER: only unlocked by streak). */
    fun effectiveFlameLevel(defaultLevel: Int, bestStreakDays: Int, isAdmin: Boolean = LocalAuthManager.isAdmin): Int {
        val chosen = flameStyle ?: return defaultLevel
        if (chosen !in Flames.DAYS.indices) return defaultLevel
        return if (isAdmin || bestStreakDays >= Flames.DAYS[chosen]) chosen else defaultLevel
    }
}

/**
 * Per-account profile customization store.
 * - Profile Ring is stored in its own independent SharedPreferences (`valora_ring_independent_v1_<user>`)
 *   completely decoupled from Profile Picture (Avatar) storage and state.
 * - Local Video/GIF banners are strictly protected from being overwritten by cloud JPEG thumbnails.
 * - Video banner Ping-Pong conversion and cloud sync run on a serialized executor (zero race condition).
 */
object ProfileCustomizationStore {
    private const val PREF_PREFIX = "valora_profile_custom_v2_"
    private const val RING_PREF_PREFIX = "valora_ring_independent_v1_"

    private var loadedUserKey: String? = null
    private val syncExecutor = Executors.newSingleThreadExecutor()
    private val bannerPipelineExecutor = Executors.newSingleThreadExecutor()
    private val localMutationSeq = AtomicLong(0L)

    var state by mutableStateOf(ProfileCustomizationState())
        private set

    internal fun hasNewerLocalMutation(expectedSeq: Long): Boolean = localMutationSeq.get() != expectedSeq

    private fun userKeyFor(username: String?): String {
        val clean = username?.trim()?.lowercase()?.replace(Regex("[^a-z0-9._]"), "_").orEmpty()
        return if (clean.isEmpty()) "guest" else "u_$clean"
    }

    private fun currentUserKey(): String = userKeyFor(LocalAuthManager.currentUser?.username)

    fun init(context: Context) {
        reloadForUser(context, LocalAuthManager.currentUser?.username)
    }

    fun reloadForUser(context: Context, username: String?) {
        val key = userKeyFor(username)
        if (loadedUserKey == key) return
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences("$PREF_PREFIX$key", Context.MODE_PRIVATE)
        val ringPrefs = appCtx.getSharedPreferences("$RING_PREF_PREFIX$key", Context.MODE_PRIVATE)
        var rawBanner = prefs.getString("banner_path", null)?.takeIf { it.isNotBlank() && File(it).exists() }
        val rawBannerKind = rawBanner?.let { detectFileMediaKind(it) }
        if (rawBannerKind != BannerMediaKind.VIDEO && rawBannerKind != BannerMediaKind.GIF) {
            // Scan internal non-cache dir for any surviving animated video/GIF banner for this user (survives app updates)
            val bannerDir = File(appCtx.filesDir, "valora_banners")
            val survivingAnimated = bannerDir.listFiles()
                ?.filter { f ->
                    f.isFile && f.length() > 64L && f.name.startsWith("banner_${key}_") &&
                        detectFileMediaKind(f.absolutePath).let { k -> k == BannerMediaKind.VIDEO || k == BannerMediaKind.GIF }
                }
                ?.sortedWith(
                    compareByDescending<File> { BannerPingPongProcessor.isAlreadyPingPong(it.absolutePath) }
                        .thenByDescending { it.lastModified() },
                )
                ?.firstOrNull()
            if (survivingAnimated != null) {
                rawBanner = survivingAnimated.absolutePath
                prefs.edit().putString("banner_path", rawBanner).apply()
            }
        }
        val rawRingId = ringPrefs.getString("independent_ring_id", null)
            ?: prefs.getString("ring_id", ProfileRingCatalog.DEFAULT_ID)
        val savedRing = ProfileRingCatalog.resolve(rawRingId)
        val savedRingId = savedRing.id
        val savedClaimed = prefs.getStringSet("claimed_rewards", emptySet()).orEmpty().toMutableSet()
        if (savedRing.tier != ProfileRingTier.BAWAAN) {
            savedClaimed.add(savedRing.tier.id)
        }
        state = ProfileCustomizationState(
            bannerPath = rawBanner,
            ringId = savedRingId,
            badgeId = prefs.getString("badge_id", "none") ?: "none",
            claimedRewards = savedClaimed.toSet(),
            patternId = prefs.getString("pattern_id", "otomatis") ?: "otomatis",
            accentColorIndex = prefs.getInt("accent_idx", 0).coerceIn(0, PROFILE_ACCENT_SWATCHES.lastIndex),
            bgOpacity = prefs.getFloat("bg_opacity", 0.65f).coerceIn(0f, 1f),
            themeSongId = prefs.getString("theme_song_id", null),
            themeSongTitle = prefs.getString("theme_song_title", null),
            themeSongArtist = prefs.getString("theme_song_artist", null),
            themeSongThumb = prefs.getString("theme_song_thumb", null),
            showThemeSong = prefs.getBoolean("show_theme_song", true),
            showBanner = prefs.getBoolean("show_banner", true),
            showStats = prefs.getBoolean("show_stats", true),
            showStreak = prefs.getBoolean("show_streak", true),
            showFavorites = prefs.getBoolean("show_favorites", true),
            showArtists = prefs.getBoolean("show_artists", true),
            publicVisible = prefs.getBoolean("public_visible", true),
            flameStyle = prefs.getInt("flame_style", -1).takeIf { it in Flames.DAYS.indices },
            bio = prefs.getString("bio", "") ?: "",
        )
        loadedUserKey = key
        // Auto-backup already-uploaded local Video/GIF banner to persistent MediaStore vault (zero re-upload needed)
        val activeBanner = rawBanner
        if (activeBanner != null) {
            val activeKind = detectFileMediaKind(activeBanner)
            if (activeKind == BannerMediaKind.VIDEO || activeKind == BannerMediaKind.GIF) {
                val mirrorKey = "vault_mirrored_${File(activeBanner).name}"
                if (!prefs.getBoolean(mirrorKey, false)) {
                    bannerPipelineExecutor.execute {
                        val ok = runCatching {
                            ProfileMediaVault.backupBannerToVault(appCtx, username, File(activeBanner), activeKind)
                        }.getOrDefault(false)
                        if (ok) {
                            prefs.edit().putBoolean(mirrorKey, true).apply()
                        }
                    }
                }
            }
        }
    }

    /**
     * Independent Profile Ring setter: updates ONLY the ring state & isolated ring storage,
     * and syncs ringId to cloud without ever touching or reloading the user's profile picture.
     */
    fun setRingId(context: Context, ringId: String) {
        init(context)
        val appCtx = context.applicationContext
        val key = currentUserKey()
        val resolved = ProfileRingCatalog.resolve(ringId).id
        appCtx.getSharedPreferences("$RING_PREF_PREFIX$key", Context.MODE_PRIVATE)
            .edit()
            .putString("independent_ring_id", resolved)
            .apply()
        ProfileMediaVault.saveMetadataManifest(appCtx, LocalAuthManager.currentUser?.username, ringId = resolved)
        update(appCtx, syncCloud = true) { cur -> cur.copy(ringId = resolved) }
    }

    /** Returns true if the current user already has an active local Video or Animated GIF banner on disk. */
    fun hasLocalAnimatedBanner(context: Context, username: String?): Boolean {
        val appCtx = context.applicationContext
        val key = userKeyFor(username)
        val prefs = appCtx.getSharedPreferences("$PREF_PREFIX$key", Context.MODE_PRIVATE)
        val existing = prefs.getString("banner_path", null)?.takeIf { it.isNotBlank() && File(it).exists() }
            ?: return false
        val kind = detectFileMediaKind(existing)
        return kind == BannerMediaKind.VIDEO || kind == BannerMediaKind.GIF
    }

    /**
     * Checks the persistent MediaStore vault (`Movies/VALORA` & `Pictures/VALORA`) and automatically
     * restores the original Video or Animated GIF banner if local storage is missing or only holds a static JPEG.
     */
    fun restoreBannerFromVaultIfNeeded(context: Context, username: String?): Boolean {
        val appCtx = context.applicationContext
        if (hasLocalAnimatedBanner(appCtx, username)) return false
        val restored = ProfileMediaVault.restoreAnimatedBannerFromVault(appCtx, username) ?: return false
        val key = userKeyFor(username)
        val prefs = appCtx.getSharedPreferences("$PREF_PREFIX$key", Context.MODE_PRIVATE)
        prefs.edit().putString("banner_path", restored).apply()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (loadedUserKey == key || currentUserKey() == key) {
                state = state.copy(bannerPath = restored)
            }
        }
        return true
    }

    /**
     * Automatically converts a raw forward-only video banner into a true Ping-Pong (Forward + Reverse)
     * seamless loop MP4 in the background, then atomically swaps it in and syncs to cloud.
     */
    fun upgradeBannerToPingPongIfNeeded(context: Context, sourcePath: String?) {
        if (sourcePath.isNullOrBlank()) return
        if (BannerPingPongProcessor.isAlreadyPingPong(sourcePath)) return
        if (detectFileMediaKind(sourcePath) != BannerMediaKind.VIDEO) return
        val appCtx = context.applicationContext
        val ownerUsername = LocalAuthManager.currentUser?.username
        bannerPipelineExecutor.execute {
            val newPingPongPath = BannerPingPongProcessor.buildPingPongMp4Sync(appCtx, sourcePath)
            if (newPingPongPath != null && File(newPingPongPath).exists()) {
                runCatching {
                    ProfileMediaVault.backupBannerToVault(appCtx, ownerUsername, File(newPingPongPath), BannerMediaKind.VIDEO)
                }
                val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                mainHandler.post {
                    if (state.bannerPath == sourcePath && File(newPingPongPath).exists()) {
                        val key = currentUserKey()
                        val next = state.copy(bannerPath = newPingPongPath)
                        state = next
                        persistToPrefs(appCtx, key, next)
                        if (sourcePath != newPingPongPath) {
                            runCatching { File(sourcePath).delete() }
                        }
                    }
                }
                runCatching { uploadAnimatedBannerToCloud(appCtx, newPingPongPath) }
            }
        }
    }

    fun clearActiveInMemory() {
        loadedUserKey = null
        state = ProfileCustomizationState()
    }

    fun claimReward(context: Context, tier: ProfileRingTier) {
        if (tier == ProfileRingTier.BAWAAN) return
        update(context) { cur ->
            cur.copy(claimedRewards = cur.claimedRewards + tier.id)
        }
    }

    fun selectFlameStyle(context: Context, level: Int, bestStreakDays: Int, isAdmin: Boolean = LocalAuthManager.isAdmin): Boolean {
        if (level !in Flames.DAYS.indices) return false
        if (!isAdmin && bestStreakDays < Flames.DAYS[level]) return false
        update(context) { it.copy(flameStyle = level) }
        return true
    }

    fun applyCloudProfile(
        context: Context,
        username: String,
        bannerPath: String?,
        hasBannerField: Boolean,
        bannerRemoved: Boolean,
        ringId: String?,
        badgeId: String?,
        patternId: String?,
        accentColorIndex: Int?,
        bgOpacity: Float?,
        flameStyle: Int?,
        hasFlameField: Boolean,
        publicVisible: Boolean?,
        bio: String?,
        claimedTiers: Set<String>?,
    ) {
        val appCtx = context.applicationContext
        val key = userKeyFor(username)
        reloadForUser(appCtx, username)
        val cur = state

        // Protect local Video or Animated GIF banner from being overwritten by a cloud JPEG thumbnail
        val curKind = cur.bannerPath?.takeIf { File(it).exists() }?.let { detectFileMediaKind(it) }
        val hasLocalAnimated = curKind == BannerMediaKind.VIDEO || curKind == BannerMediaKind.GIF
        val resolvedBanner = when {
            hasLocalAnimated -> cur.bannerPath
            bannerRemoved -> null
            bannerPath != null -> bannerPath
            else -> cur.bannerPath
        }

        // Preserve locally selected ring if independent store already has an explicit choice
        val ringPrefs = appCtx.getSharedPreferences("$RING_PREF_PREFIX$key", Context.MODE_PRIVATE)
        val localExplicitRing = ringPrefs.getString("independent_ring_id", null)
        val resolvedRing = when {
            !localExplicitRing.isNullOrBlank() -> ProfileRingCatalog.resolve(localExplicitRing).id
            ringId != null -> ProfileRingCatalog.resolve(ringId).id
            else -> cur.ringId
        }

        val next = cur.copy(
            bannerPath = if (hasBannerField) resolvedBanner else cur.bannerPath,
            ringId = resolvedRing,
            badgeId = badgeId ?: cur.badgeId,
            patternId = patternId ?: cur.patternId,
            accentColorIndex = accentColorIndex?.coerceIn(0, PROFILE_ACCENT_SWATCHES.lastIndex) ?: cur.accentColorIndex,
            bgOpacity = bgOpacity?.coerceIn(0f, 1f) ?: cur.bgOpacity,
            flameStyle = if (hasFlameField) flameStyle?.takeIf { it in Flames.DAYS.indices } else cur.flameStyle,
            publicVisible = publicVisible ?: cur.publicVisible,
            bio = bio ?: cur.bio,
            claimedRewards = claimedTiers?.let { cur.claimedRewards + it } ?: cur.claimedRewards,
        )
        state = next
        persistToPrefs(appCtx, key, next)
        loadedUserKey = key
    }

    fun update(context: Context, syncCloud: Boolean = true, transform: (ProfileCustomizationState) -> ProfileCustomizationState) {
        init(context)
        val appCtx = context.applicationContext
        val key = currentUserKey()
        val seq = localMutationSeq.incrementAndGet()
        val next = transform(state)
        state = next
        persistToPrefs(appCtx, key, next)
        if (syncCloud && LocalAuthManager.currentUser != null) {
            val payload = JSONObject().apply {
                put("ringId", next.ringSpec.id)
                put("badgeId", next.badgeId)
                put("patternId", next.patternId)
                put("accentColorIndex", next.accentColorIndex)
                put("bgOpacity", next.bgOpacity.toDouble())
                put("flameStyle", next.flameStyle ?: JSONObject.NULL)
                put("publicVisible", next.publicVisible)
                put("bio", next.bio)
                put("claimedTiers", JSONArray(next.claimedRewards.toList()))
                val bestStreak = maxOf(Streak.state.value?.count ?: 0, Streak.state.value?.longest ?: 0)
                put("streakDays", bestStreak)
            }
            syncExecutor.execute {
                if (localMutationSeq.get() != seq) return@execute
                runCatching { LocalAuthManager.syncProfileToCloud(appCtx, payload, expectedMutationSeq = seq) }
            }
        }
    }

    private fun persistToPrefs(appCtx: Context, key: String, next: ProfileCustomizationState) {
        appCtx.getSharedPreferences("$RING_PREF_PREFIX$key", Context.MODE_PRIVATE)
            .edit()
            .putString("independent_ring_id", next.ringId)
            .apply()
        val prefs = appCtx.getSharedPreferences("$PREF_PREFIX$key", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("banner_path", next.bannerPath)
            .putString("ring_id", next.ringId)
            .putString("badge_id", next.badgeId)
            .putStringSet("claimed_rewards", next.claimedRewards)
            .putString("pattern_id", next.patternId)
            .putInt("accent_idx", next.accentColorIndex)
            .putFloat("bg_opacity", next.bgOpacity)
            .putString("theme_song_id", next.themeSongId)
            .putString("theme_song_title", next.themeSongTitle)
            .putString("theme_song_artist", next.themeSongArtist)
            .putString("theme_song_thumb", next.themeSongThumb)
            .putBoolean("show_theme_song", next.showThemeSong)
            .putBoolean("show_banner", next.showBanner)
            .putBoolean("show_stats", next.showStats)
            .putBoolean("show_streak", next.showStreak)
            .putBoolean("show_favorites", next.showFavorites)
            .putBoolean("show_artists", next.showArtists)
            .putBoolean("public_visible", next.publicVisible)
            .putInt("flame_style", next.flameStyle ?: -1)
            .putString("bio", next.bio)
            .apply()
    }

    fun saveBannerFromUri(context: Context, uri: Uri): String? {
        return saveBannerMediaFromUri(context, uri)
    }

    /**
     * Auto-detects format via magic bytes + MIME + filename and saves:
     * - Video (MP4/WebM/MKV/MOV/3GP): stored raw immediately for instant playback, then serialized
     *   through Ping-Pong conversion and animated cloud upload (MP4 or tiered Ping-Pong GIF).
     * - Animated GIF: stored raw as .gif and synced to cloud.
     * - Static Image: compressed & stored cleanly.
     */
    fun saveBannerMediaFromUri(context: Context, uri: Uri): String? {
        init(context)
        val appCtx = context.applicationContext
        val kind = detectBannerMediaKind(appCtx, uri)
        val mime = runCatching { appCtx.contentResolver.getType(uri) }.getOrNull()?.lowercase().orEmpty()
        val displayName = runCatching {
            appCtx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.lowercase().orEmpty()
        val key = currentUserKey()
        LocalAuthManager.markLocalBannerChanged()
        val dir = File(appCtx.filesDir, "valora_banners").apply { mkdirs() }

        if (kind == BannerMediaKind.VIDEO) {
            val ext = when {
                mime.contains("webm") || displayName.endsWith(".webm") -> "webm"
                mime.contains("3gp") || displayName.endsWith(".3gp") -> "3gp"
                mime.contains("mkv") || mime.contains("matroska") || displayName.endsWith(".mkv") -> "mkv"
                mime.contains("quicktime") || displayName.endsWith(".mov") -> "mov"
                else -> "mp4"
            }
            val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.$ext")
            val copied = runCatching {
                val maxBytes = 40L * 1024L * 1024L
                appCtx.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > maxBytes) {
                                return@runCatching false
                            }
                            output.write(buf, 0, n)
                        }
                    }
                } ?: return@runCatching false
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (!copied) {
                runCatching { dest.delete() }
                return null
            }
            val prevBanner = state.bannerPath
            update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
            if (prevBanner != null && prevBanner != dest.absolutePath) {
                runCatching { File(prevBanner).delete() }
            }

            val savedPath = dest.absolutePath
            val ownerUsername = LocalAuthManager.currentUser?.username
            // Serialize persistent vault backup + Ping-Pong conversion + animated cloud sync on a single worker
            bannerPipelineExecutor.execute {
                runCatching {
                    ProfileMediaVault.backupBannerToVault(appCtx, ownerUsername, File(savedPath), BannerMediaKind.VIDEO)
                }
                val pingPongPath = runCatching {
                    BannerPingPongProcessor.buildPingPongMp4Sync(appCtx, savedPath)
                }.getOrNull()

                val finalUploadPath = if (pingPongPath != null && File(pingPongPath).exists()) {
                    runCatching {
                        ProfileMediaVault.backupBannerToVault(appCtx, ownerUsername, File(pingPongPath), BannerMediaKind.VIDEO)
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (state.bannerPath == savedPath && File(pingPongPath).exists()) {
                            val activeKey = currentUserKey()
                            val next = state.copy(bannerPath = pingPongPath)
                            state = next
                            persistToPrefs(appCtx, activeKey, next)
                            if (savedPath != pingPongPath) {
                                runCatching { File(savedPath).delete() }
                            }
                        }
                    }
                    pingPongPath
                } else {
                    savedPath
                }
                runCatching { uploadAnimatedBannerToCloud(appCtx, finalUploadPath) }
            }
            return savedPath
        }

        if (kind == BannerMediaKind.GIF) {
            val raw = runCatching { appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?: return null
            if (raw.isEmpty() || raw.size > 25 * 1024 * 1024) return null
            val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.gif")
            val ok = runCatching {
                dest.writeBytes(raw)
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (!ok) return null
            val prevBanner = state.bannerPath
            update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
            if (prevBanner != null && prevBanner != dest.absolutePath) {
                runCatching { File(prevBanner).delete() }
            }
            val ownerUsername = LocalAuthManager.currentUser?.username
            bannerPipelineExecutor.execute {
                runCatching {
                    ProfileMediaVault.backupBannerToVault(appCtx, ownerUsername, dest, BannerMediaKind.GIF)
                }
                val uploadedRaw = if (raw.size <= 3 * 1024 * 1024) {
                    runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, raw, "image/gif") }.getOrDefault(false)
                } else {
                    false
                }
                if (!uploadedRaw) {
                    val fallback = decodeAndCompressBanner(appCtx, uri)
                    if (fallback != null) {
                        runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, fallback, "image/jpeg") }
                    }
                }
            }
            return dest.absolutePath
        }

        val bytes = decodeAndCompressBanner(appCtx, uri) ?: return null
        return saveBannerBytes(appCtx, bytes)
    }

    fun saveBannerBytes(context: Context, bytes: ByteArray): String? {
        init(context)
        val appCtx = context.applicationContext
        val key = currentUserKey()
        LocalAuthManager.markLocalBannerChanged()
        val dir = File(appCtx.filesDir, "valora_banners").apply { mkdirs() }
        val (ext, mime) = detectBannerImageExtAndMime(bytes)
        val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.$ext")
        val ok = runCatching {
            dest.writeBytes(bytes)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (!ok) return null
        val prevBanner = state.bannerPath
        update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
        if (prevBanner != null && prevBanner != dest.absolutePath) {
            runCatching { File(prevBanner).delete() }
        }
        bannerPipelineExecutor.execute {
            runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, bytes, mime) }
        }
        return dest.absolutePath
    }

    private fun detectBannerImageExtAndMime(bytes: ByteArray): Pair<String, String> {
        if (bytes.size >= 12) {
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
                return "png" to "image/png"
            }
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return "webp" to "image/webp"
            }
            if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()) {
                return "gif" to "image/gif"
            }
        }
        return "jpg" to "image/jpeg"
    }

    /**
     * Uploads an animated banner to cloud so uninstall + reinstall or switching devices preserves motion:
     * 1. Tries direct `video/mp4` upload if file <= 2.6 MB.
     * 2. Falls back to progressive size tiers of genuinely animated Ping-Pong GIF (`image/gif`)
     *    so any backend image MIME allowlist and payload size limit (1.5 MB / 750 KB / 350 KB) succeeds.
     * 3. Falls back to static JPEG frame only if every animated upload fails.
     */
    private fun uploadAnimatedBannerToCloud(appCtx: Context, videoPath: String) {
        val file = File(videoPath)
        if (!file.exists()) return
        if (file.length() in 1L..2_600_000L) {
            val mp4Bytes = runCatching { file.readBytes() }.getOrNull()
            if (mp4Bytes != null && mp4Bytes.isNotEmpty()) {
                val uploadedVideo = runCatching {
                    LocalAuthManager.uploadBannerToCloud(appCtx, mp4Bytes, "video/mp4")
                }.getOrDefault(false)
                if (uploadedVideo) return
            }
        }

        // Progressive animated Ping-Pong GIF tiers to satisfy strict backend payload size limits
        val gifTiers = listOf(
            Triple(280f, 18, 1_500_000),
            Triple(200f, 14, 750_000),
            Triple(150f, 10, 350_000),
        )
        for ((maxSide, targetFrames, maxBytes) in gifTiers) {
            val gifBytes = runCatching {
                BannerPingPongProcessor.extractCompactPingPongGif(
                    videoPath = videoPath,
                    maxSide = maxSide,
                    targetFrames = targetFrames,
                    maxBytes = maxBytes,
                )
            }.getOrNull()
            if (gifBytes != null && gifBytes.isNotEmpty()) {
                val uploadedGif = runCatching {
                    LocalAuthManager.uploadBannerToCloud(appCtx, gifBytes, "image/gif")
                }.getOrDefault(false)
                if (uploadedGif) return
            }
        }

        val thumbBytes = extractVideoPreviewFrame(videoPath)
        if (thumbBytes != null) {
            runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, thumbBytes, "image/jpeg") }
        }
    }

    private fun extractVideoPreviewFrame(videoPath: String): ByteArray? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoPath)
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@runCatching null
            val scale = minOf(1f, 1080f / maxOf(frame.width, frame.height).coerceAtLeast(1))
            val scaled = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                frame
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== frame) scaled.recycle()
            frame.recycle()
            out.toByteArray()
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    fun removeBanner(context: Context) {
        init(context)
        val appCtx = context.applicationContext
        val ownerUsername = LocalAuthManager.currentUser?.username
        state.bannerPath?.let { old -> runCatching { File(old).delete() } }
        update(appCtx, syncCloud = false) { it.copy(bannerPath = null) }
        bannerPipelineExecutor.execute {
            runCatching { ProfileMediaVault.removeBannerFromVault(appCtx, ownerUsername) }
            runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, null) }
        }
    }

    private fun decodeAndCompressBanner(appCtx: Context, uri: Uri): ByteArray? = runCatching {
        val raw = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        val maxDim = 1280
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@runCatching raw
        val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
        val scaled = if (scale < 0.99f) {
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
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        out.toByteArray()
    }.getOrNull()
}

/**
 * Compatibility wrapper delegating directly to the unified [ProfileRing] component.
 */
@Composable
fun ProfileRingAvatarFrame(
    ringId: String,
    size: Dp,
    strokeWidth: Dp = 3.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    ProfileRing(
        ringId = ringId,
        size = size,
        modifier = modifier,
        content = content,
    )
}
