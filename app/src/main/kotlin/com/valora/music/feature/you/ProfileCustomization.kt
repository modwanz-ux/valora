package com.valora.music.feature.you

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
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
 * Every VALORA username gets its own isolated SharedPreferences file and banner files so
 * switching from User A to User B never leaks User A's banner, ring, theme song, or background.
 */
object ProfileCustomizationStore {
    private const val PREF_PREFIX = "valora_profile_custom_v2_"

    private var loadedUserKey: String? = null
    private val syncExecutor = Executors.newSingleThreadExecutor()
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
        val prefs = context.applicationContext.getSharedPreferences("$PREF_PREFIX$key", Context.MODE_PRIVATE)
        val rawBanner = prefs.getString("banner_path", null)?.takeIf { it.isNotBlank() && File(it).exists() }
        // Fallback Safety: any legacy/unknown ring ID safely falls back to matte_obsidian
        val savedRing = ProfileRingCatalog.resolve(prefs.getString("ring_id", ProfileRingCatalog.DEFAULT_ID))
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
        val resolvedBanner = when {
            bannerPath != null -> bannerPath
            bannerRemoved -> null
            else -> cur.bannerPath
        }
        val resolvedRing = ringId?.let { ProfileRingCatalog.resolve(it).id } ?: cur.ringId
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
     * Saves a Video (MP4/WebM/etc.), Animated GIF, or Static Image URI as the user's profile banner.
     * Videos and GIFs are stored directly with their original extension so animation/looping plays natively.
     */
    fun saveBannerMediaFromUri(context: Context, uri: Uri): String? {
        init(context)
        val appCtx = context.applicationContext
        val mime = runCatching { appCtx.contentResolver.getType(uri) }.getOrNull()?.lowercase().orEmpty()
        val key = currentUserKey()
        LocalAuthManager.markLocalBannerChanged()
        val dir = File(appCtx.filesDir, "valora_banners").apply { mkdirs() }

        if (mime.startsWith("video/")) {
            val ext = when {
                mime.contains("webm") -> "webm"
                mime.contains("3gp") -> "3gp"
                mime.contains("mkv") || mime.contains("matroska") -> "mkv"
                else -> "mp4"
            }
            val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.$ext")
            val copied = runCatching {
                val maxBytes = 35L * 1024L * 1024L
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
            state.bannerPath?.let { old -> if (old != dest.absolutePath) runCatching { File(old).delete() } }
            update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
            // Extract a crisp preview frame to upload to cloud so other users still see a banner preview
            val thumbBytes = extractVideoPreviewFrame(dest.absolutePath)
            if (thumbBytes != null) {
                runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, thumbBytes, "image/jpeg") }
            }
            return dest.absolutePath
        }

        if (mime == "image/gif") {
            val raw = runCatching { appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?: return null
            if (raw.isEmpty() || raw.size > 20 * 1024 * 1024) return null
            val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.gif")
            val ok = runCatching {
                dest.writeBytes(raw)
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (!ok) return null
            state.bannerPath?.let { old -> if (old != dest.absolutePath) runCatching { File(old).delete() } }
            update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
            if (raw.size <= 3 * 1024 * 1024) {
                runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, raw, "image/gif") }
            } else {
                val fallback = decodeAndCompressBanner(appCtx, uri)
                if (fallback != null) runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, fallback, "image/jpeg") }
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
        val dest = File(dir, "banner_${key}_${System.currentTimeMillis()}.jpg")
        val ok = runCatching {
            dest.writeBytes(bytes)
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (!ok) return null
        state.bannerPath?.let { old -> if (old != dest.absolutePath) runCatching { File(old).delete() } }
        update(appCtx, syncCloud = false) { it.copy(bannerPath = dest.absolutePath) }
        runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, bytes, "image/jpeg") }
        return dest.absolutePath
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
        state.bannerPath?.let { old -> runCatching { File(old).delete() } }
        update(appCtx, syncCloud = false) { it.copy(bannerPath = null) }
        Thread { runCatching { LocalAuthManager.uploadBannerToCloud(appCtx, null) } }.start()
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
 * Compatibility wrapper delegating directly to the new unified [ProfileRing] component.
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
