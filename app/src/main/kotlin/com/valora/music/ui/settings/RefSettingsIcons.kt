package com.valora.music.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.valora.music.ui.theme.Au

/** Soft dark rounded-square icon badge matching the reference Settings screen (40 dp, 12 dp radius). */
@Composable
fun RefIconBadge(
    icon: ImageVector,
    contentDescription: String? = null,
    size: Dp = 40.dp,
    iconSize: Dp = 19.dp,
    tint: Color = Au.colors.text,
    background: Color = Color.White.copy(alpha = 0.06f),
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Exact 24x24 minimalist stroke vector icons matching the reference Settings UI/UX:
 * Sparkle, Headphones, SlidersVertical (Ekualiser), SlidersHorizontal (Widget/Pengaturan),
 * Lock, LyricsBubble, Flame, DynamicPill, User, SyncArrows, DownloadTray, EyePrivacy, HardDrive, Bell, InfoCircle.
 */
object RefSettingsIcons {
    private val stroke = SolidColor(Color.White)

    private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    /** Single 4-point star sparkle outline (Tampilan & Ikon aplikasi). */
    val Sparkle: ImageVector by lazy {
        icon("RefSparkle") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                curveTo(12.4f, 8.2f, 15.8f, 11.6f, 21f, 12f)
                curveTo(15.8f, 12.4f, 12.4f, 15.8f, 12f, 21f)
                curveTo(11.6f, 15.8f, 8.2f, 12.4f, 3f, 12f)
                curveTo(8.2f, 11.6f, 11.6f, 8.2f, 12f, 3f)
                close()
            }
        }
    }

    /** Headphones outline (Pemutaran & Pemutaran & audio). */
    val Headphones: ImageVector by lazy {
        icon("RefHeadphones") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Headband arch
                moveTo(3f, 14f)
                verticalLineTo(12f)
                arcTo(9f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 12f)
                verticalLineTo(14f)
                // Right earcup
                moveTo(21f, 14f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 19f)
                horizontalLineTo(18f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16.5f, 17.5f)
                verticalLineTo(14.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18f, 13f)
                horizontalLineTo(21f)
                // Left earcup
                moveTo(3f, 14f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 5f, 19f)
                horizontalLineTo(6f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 7.5f, 17.5f)
                verticalLineTo(14.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6f, 13f)
                horizontalLineTo(3f)
            }
        }
    }

    /** 3 vertical equalizer sliders with horizontal ticks (Ekualiser + Top Bar pill). */
    val SlidersVertical: ImageVector by lazy {
        icon("RefSlidersVertical") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Left vertical slider
                moveTo(6f, 4f); verticalLineTo(20f)
                moveTo(4f, 14f); horizontalLineTo(8f)
                // Center vertical slider
                moveTo(12f, 4f); verticalLineTo(20f)
                moveTo(10f, 9f); horizontalLineTo(14f)
                // Right vertical slider
                moveTo(18f, 4f); verticalLineTo(20f)
                moveTo(16f, 15f); horizontalLineTo(20f)
            }
        }
    }

    /** 3 horizontal sliders (Widget & Pengaturan menu item). */
    val SlidersHorizontal: ImageVector by lazy {
        icon("RefSlidersHorizontal") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top horizontal slider
                moveTo(4f, 7f); horizontalLineTo(20f)
                moveTo(14f, 5f); verticalLineTo(9f)
                // Middle horizontal slider
                moveTo(4f, 12f); horizontalLineTo(20f)
                moveTo(9f, 10f); verticalLineTo(14f)
                // Bottom horizontal slider
                moveTo(4f, 17f); horizontalLineTo(20f)
                moveTo(15f, 15f); verticalLineTo(19f)
            }
        }
    }

    /** Padlock outline (Akun & keamanan). */
    val Lock: ImageVector by lazy {
        icon("RefLock") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Lock body
                moveTo(6.5f, 11f)
                horizontalLineTo(17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19.5f, 13f)
                verticalLineTo(18.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.5f, 20.5f)
                horizontalLineTo(6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.5f, 18.5f)
                verticalLineTo(13f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.5f, 11f)
                close()
                // Shackle
                moveTo(8f, 11f)
                verticalLineTo(7.5f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 7.5f)
                verticalLineTo(11f)
            }
        }
    }

    /** Speech bubble with text lines & small music note (Lirik). */
    val LyricsBubble: ImageVector by lazy {
        icon("RefLyricsBubble") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Speech bubble
                moveTo(5f, 4.5f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 6.5f)
                verticalLineTo(14.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 16.5f)
                horizontalLineTo(9.5f)
                lineTo(5f, 20f)
                verticalLineTo(16.5f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 14.5f)
                verticalLineTo(6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 4.5f)
                close()
                // Two lyric lines on left
                moveTo(7f, 9f); horizontalLineTo(12f)
                moveTo(7f, 12.5f); horizontalLineTo(11f)
                // Mini musical note on right
                moveTo(15.5f, 13f); verticalLineTo(8.5f); lineTo(18f, 8f)
                moveTo(14.5f, 13f)
                arcTo(1f, 1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.5f, 13f)
            }
        }
    }

    /** Flame outline (Streak & pengingat recap). */
    val Flame: ImageVector by lazy {
        icon("RefFlame") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                curveTo(12f, 7f, 17f, 8.5f, 17f, 14f)
                arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 7f, 14f)
                curveTo(7f, 11.2f, 8.5f, 9.2f, 9.5f, 8f)
                curveTo(9.5f, 9.8f, 10.6f, 10.5f, 11.2f, 10.5f)
                curveTo(10.8f, 8.2f, 11.2f, 5.2f, 12f, 3f)
                close()
            }
        }
    }

    /** Dynamic Island capsule pill with dot indicator. */
    val DynamicPill: ImageVector by lazy {
        icon("RefDynamicPill") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 7.5f)
                horizontalLineTo(17f)
                arcTo(4.5f, 4.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17f, 16.5f)
                horizontalLineTo(7f)
                arcTo(4.5f, 4.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 7f, 7.5f)
                close()
                // Inner waveform/dot accents
                moveTo(7.5f, 12f); horizontalLineTo(12.5f)
                moveTo(16.5f, 12f); horizontalLineTo(16.6f)
            }
        }
    }

    /** Person outline (Profil publik). */
    val User: ImageVector by lazy {
        icon("RefUser") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Head
                moveTo(12f, 4.5f)
                arcTo(3.5f, 3.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 4.5f)
                close()
                // Shoulders
                moveTo(5f, 19.5f)
                verticalLineTo(18f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9f, 14f)
                horizontalLineTo(15f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 18f)
                verticalLineTo(19.5f)
            }
        }
    }

    /** Circular sync arrows (Sinkronisasi). */
    val SyncArrows: ImageVector by lazy {
        icon("RefSyncArrows") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20f, 11f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.3f, 6.3f)
                lineTo(4f, 8.5f)
                moveTo(4f, 4.5f); verticalLineTo(8.5f); horizontalLineTo(8f)
                moveTo(4f, 13f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.7f, 17.7f)
                lineTo(20f, 15.5f)
                moveTo(20f, 19.5f); verticalLineTo(15.5f); horizontalLineTo(16f)
            }
        }
    }

    /** Download tray (Pencadangan & pemulihan). */
    val DownloadTray: ImageVector by lazy {
        icon("RefDownloadTray") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4f); verticalLineTo(15f)
                moveTo(8f, 11f); lineTo(12f, 15f); lineTo(16f, 11f)
                moveTo(4f, 16f); verticalLineTo(18f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6f, 20f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20f, 18f)
                verticalLineTo(16f)
            }
        }
    }

    /** Shield / eye privacy outline (Privasi). */
    val PrivacyShield: ImageVector by lazy {
        icon("RefPrivacyShield") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                lineTo(19f, 6.5f)
                verticalLineTo(11.5f)
                curveTo(19f, 16f, 16f, 19.2f, 12f, 20.5f)
                curveTo(8f, 19.2f, 5f, 16f, 5f, 11.5f)
                verticalLineTo(6.5f)
                lineTo(12f, 3.5f)
                close()
            }
        }
    }

    /** Hard-drive storage box (Penyimpanan). */
    val HardDrive: ImageVector by lazy {
        icon("RefHardDrive") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 5f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.5f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18.5f, 19f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.5f, 17f)
                verticalLineTo(7f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5.5f, 5f)
                close()
                moveTo(3.5f, 13.5f); horizontalLineTo(20.5f)
                moveTo(7.5f, 16.25f); horizontalLineTo(7.6f)
                moveTo(11f, 16.25f); horizontalLineTo(11.1f)
            }
        }
    }

    /** Bell outline (Notifikasi & latar belakang). */
    val Bell: ImageVector by lazy {
        icon("RefBell") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18f, 15f)
                verticalLineTo(10f)
                arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6f, 10f)
                verticalLineTo(15f)
                lineTo(4.5f, 17f)
                horizontalLineTo(19.5f)
                lineTo(18f, 15f)
                close()
                moveTo(10f, 19.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 19.5f)
            }
        }
    }

    /** Info circle outline (Tentang). */
    val InfoCircle: ImageVector by lazy {
        icon("RefInfoCircle") {
            path(
                stroke = stroke,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 3.5f)
                close()
                moveTo(12f, 11f); verticalLineTo(16f)
                moveTo(12f, 8f); horizontalLineTo(12.01f)
            }
        }
    }
}
