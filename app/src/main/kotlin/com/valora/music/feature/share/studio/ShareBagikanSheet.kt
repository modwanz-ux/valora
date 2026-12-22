package com.valora.music.feature.share.studio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import com.valora.music.AppGraph
import com.valora.music.feature.lyrics.LyricsRepository
import com.valora.music.feature.lyrics.LyricsState
import com.valora.music.feature.lyrics.SongLyrics
import com.valora.music.feature.share.ShareTarget
import com.valora.music.feature.share.ShareTargetKind
import com.valora.music.feature.share.ShareTargets
import com.valora.music.playback.PlayerConnection
import com.valora.music.playback.isLocal
import kotlinx.coroutines.flow.collectLatest

/** Global trigger for opening the VALORA Share Studio ("Bagikan") from anywhere in the player. */
object ShareStudioHub {
    var openFor: MediaItem? by mutableStateOf(null)

    fun open(item: MediaItem?) {
        if (item != null) openFor = item
    }
}

internal enum class ShareStudioScreen {
    MENU,
    LYRIC_CARD,
    MUSIC_VIDEO,
}

@Composable
fun ShareBagikanHost(player: PlayerConnection, graph: AppGraph) {
    val activeItem = ShareStudioHub.openFor ?: return
    val context = LocalContext.current
    var screen by remember(activeItem.mediaId) { mutableStateOf(ShareStudioScreen.MENU) }
    var songLyrics by remember(activeItem.mediaId) { mutableStateOf<SongLyrics?>(null) }
    var loadingLyrics by remember(activeItem.mediaId) { mutableStateOf(true) }

    LaunchedEffect(activeItem.mediaId) {
        loadingLyrics = true
        LyricsRepository.get(graph).state(activeItem, lookUp = true).collectLatest { st ->
            when (st) {
                is LyricsState.Ready -> {
                    songLyrics = st.lyrics
                    loadingLyrics = false
                }

                is LyricsState.Loading -> loadingLyrics = true
                else -> {
                    songLyrics = null
                    loadingLyrics = false
                }
            }
        }
    }

    val plainLines = remember(songLyrics) {
        songLyrics?.doc?.lines?.filter { !it.background && it.text.isNotBlank() }?.map { it.text }.orEmpty()
    }
    val syncedLines = remember(songLyrics, player.durationMs) {
        buildSyncedLines(songLyrics, player.durationMs)
    }

    when (screen) {
        ShareStudioScreen.MENU -> {
            BagikanMenuDialog(
                item = activeItem,
                lineCount = plainLines.size,
                loadingLyrics = loadingLyrics,
                onDismiss = { ShareStudioHub.openFor = null },
                onShareLink = {
                    ShareStudioHub.openFor = null
                    shareLinkPlain(context, activeItem)
                },
                onShareLyricsText = {
                    if (plainLines.isEmpty()) {
                        Toast.makeText(context, "Lirik belum tersedia untuk lagu ini", Toast.LENGTH_SHORT).show()
                    } else {
                        ShareStudioHub.openFor = null
                        shareLyricsAsText(context, activeItem, plainLines)
                    }
                },
                onOpenLyricCard = { screen = ShareStudioScreen.LYRIC_CARD },
                onOpenMusicVideo = { screen = ShareStudioScreen.MUSIC_VIDEO },
            )
        }

        ShareStudioScreen.LYRIC_CARD -> {
            LyricCardStudioDialog(
                item = activeItem,
                lines = plainLines,
                onBack = { ShareStudioHub.openFor = null },
            )
        }

        ShareStudioScreen.MUSIC_VIDEO -> {
            MusicToVideoDialog(
                initialItem = activeItem,
                player = player,
                graph = graph,
                initialSyncedLines = syncedLines,
                onBack = { ShareStudioHub.openFor = null },
            )
        }
    }
}

internal fun buildSyncedLines(lyrics: SongLyrics?, songDurationMs: Long): List<SyncedLyricLine> {
    val raw = lyrics?.doc?.lines?.filter { !it.background && it.text.isNotBlank() }.orEmpty()
    if (raw.isEmpty()) return emptyList()
    val hasSync = raw.any { it.startMs >= 0L }
    if (hasSync) {
        val offset = lyrics?.offsetMs ?: 0L
        return raw.mapIndexed { idx, line ->
            val start = (line.startMs - offset).coerceAtLeast(0L)
            val nextStart = raw.getOrNull(idx + 1)?.startMs?.let { (it - offset).coerceAtLeast(start + 600L) }
            val words = if (line.hasPieces) {
                line.pieces.mapNotNull { piece ->
                    val wStart = (piece.startMs - offset).coerceAtLeast(0L)
                    val wEnd = (piece.endMs - offset).coerceAtLeast(wStart + 40L)
                    val cStart = piece.charStart.coerceIn(0, line.text.length)
                    val cEnd = piece.charEnd.coerceIn(cStart, line.text.length)
                    if (cEnd > cStart) SyncedLyricWord(cStart, cEnd, wStart, wEnd) else null
                }
            } else {
                emptyList()
            }
            val pieceEnd = words.lastOrNull()?.endMs ?: 0L
            val rawLineEnd = (line.endMs - offset).coerceAtLeast(0L)
            val end = when {
                pieceEnd > start -> pieceEnd
                rawLineEnd > start -> rawLineEnd
                nextStart != null -> nextStart
                else -> start + 4000L
            }
            SyncedLyricLine(line.text, start, end, words)
        }
    }
    // Fallback even spacing when only plain lyrics exist
    val total = songDurationMs.coerceAtLeast(30_000L)
    val step = (total / raw.size.coerceAtLeast(1)).coerceAtLeast(1500L)
    return raw.mapIndexed { idx, line ->
        SyncedLyricLine(line.text, idx * step, (idx + 1) * step)
    }
}

private fun shareLinkPlain(context: Context, item: MediaItem) {
    val title = item.mediaMetadata.title?.toString().orEmpty()
    val artist = item.mediaMetadata.artist?.toString().orEmpty()
    val text = buildString {
        if (title.isNotBlank()) append(title)
        if (artist.isNotBlank()) append(" - ").append(artist)
        if (!item.isLocal) {
            if (isNotEmpty()) append("\n")
            append("https://music.youtube.com/watch?v=").append(item.mediaId)
        }
    }
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun shareLyricsAsText(context: Context, item: MediaItem, lines: List<String>) {
    val title = item.mediaMetadata.title?.toString().orEmpty()
    val artist = item.mediaMetadata.artist?.toString().orEmpty()
    val header = if (artist.isNotBlank()) "$title — $artist" else title
    val body = buildString {
        if (header.isNotBlank()) append(header).append("\n\n")
        append(lines.joinToString("\n"))
    }
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
    runCatching { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun BagikanMenuDialog(
    item: MediaItem,
    lineCount: Int,
    loadingLyrics: Boolean,
    onDismiss: () -> Unit,
    onShareLink: () -> Unit,
    onShareLyricsText: () -> Unit,
    onOpenLyricCard: () -> Unit,
    onOpenMusicVideo: () -> Unit,
) {
    val title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "VALORA" }
    val lyricSubtitle = when {
        loadingLyrics -> "Memuat lirik..."
        lineCount > 0 -> "$lineCount baris, dibagikan sebagai teks"
        else -> "Lirik belum tersedia untuk lagu ini"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF141518))
                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Bagikan", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(title, color = Color(0x99FFFFFF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color(0xCCFFFFFF))
                    }
                }

                Spacer(Modifier.height(14.dp))

                BagikanOptionCard(
                    icon = Icons.Rounded.FileUpload,
                    title = "Tautan lagu",
                    subtitle = "Kirim tautan lagu ini",
                    onClick = onShareLink,
                )
                Spacer(Modifier.height(10.dp))
                BagikanOptionCard(
                    icon = Icons.Rounded.Description,
                    title = "Lirik (teks)",
                    subtitle = lyricSubtitle,
                    onClick = onShareLyricsText,
                )
                Spacer(Modifier.height(10.dp))
                BagikanOptionCard(
                    icon = Icons.Rounded.Image,
                    title = "Gambar lirik",
                    subtitle = "Kartu lirik 1:1, 4:5, atau 9:16 — latar, font, dan baris bisa diatur",
                    onClick = onOpenLyricCard,
                )
                Spacer(Modifier.height(10.dp))
                BagikanOptionCard(
                    icon = Icons.Rounded.Movie,
                    title = "Video lirik",
                    subtitle = "Klip 16:9 dengan lirik sinkron, bunga, dan efek — bisa diatur",
                    onClick = onOpenMusicVideo,
                )
            }
        }
    }
}

@Composable
private fun BagikanOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1C1E22))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF282B31)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color(0x8CFFFFFF), fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

// ---- Shared Dark Studio Controls -----------------------------------------------------------------------------------

@Composable
internal fun StudioSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF15161A))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Text(
            text = title,
            color = Color(0x80FFFFFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
internal fun StudioPillButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White else Color(0xFF1D1F24))
            .border(1.dp, if (selected) Color.White else Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF0E0F12) else Color(0xE0FFFFFF),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun StudioFontGrid(
    selected: StudioFont,
    onSelect: (StudioFont) -> Unit,
) {
    val rows = remember { StudioFont.entries.chunked(3) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f ->
                    StudioPillButton(
                        text = f.label,
                        selected = f == selected,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(f) },
                    )
                }
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun StudioPresetRow(
    selected: SharePreset,
    onSelect: (SharePreset) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SharePreset.entries.forEach { p ->
            val active = p == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(p) },
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 62.dp, height = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(p.topColor), Color(p.bottomColor))))
                        .border(if (active) 2.dp else 1.dp, if (active) Color.White else Color(0x33FFFFFF), RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    p.label,
                    color = if (active) Color.White else Color(0x88FFFFFF),
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
internal fun StudioShareTargetDialog(
    uri: Uri,
    mime: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF16181C))
                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(24.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Bagikan", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))

            // Aplikasi lain (white primary pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .clickable {
                        ShareTargets.send(context, ShareTarget(ShareTargetKind.OTHER, null), uri, mime)
                        onDismiss()
                    }
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = Color(0xFF0E0F12), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Aplikasi lain", color = Color(0xFF0E0F12), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShareAppTile(
                    label = "Instagram",
                    badgeBg = Brush.linearGradient(listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))),
                    glyph = "IG",
                    modifier = Modifier.weight(1f),
                ) {
                    val pkg = if (ShareTargets.isInstalled(context, ShareTargets.INSTAGRAM)) ShareTargets.INSTAGRAM else null
                    ShareTargets.send(context, ShareTarget(ShareTargetKind.INSTAGRAM_STORY, pkg), uri, mime)
                    onDismiss()
                }
                ShareAppTile(
                    label = "WhatsApp",
                    badgeBg = Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E))),
                    glyph = "WA",
                    modifier = Modifier.weight(1f),
                ) {
                    val pkg = when {
                        ShareTargets.isInstalled(context, ShareTargets.WHATSAPP) -> ShareTargets.WHATSAPP
                        ShareTargets.isInstalled(context, ShareTargets.WHATSAPP_BUSINESS) -> ShareTargets.WHATSAPP_BUSINESS
                        else -> null
                    }
                    ShareTargets.send(context, ShareTarget(ShareTargetKind.WHATSAPP_STATUS, pkg), uri, mime)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun ShareAppTile(
    label: String,
    badgeBg: Brush,
    glyph: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1F2228))
            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(glyph, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
