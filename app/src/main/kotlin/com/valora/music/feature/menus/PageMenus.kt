package com.valora.music.feature.menus

import androidx.compose.runtime.Composable
import com.valora.music.core.db.PlaylistEntity
import com.valora.music.core.db.SongEntity
import com.valora.music.core.feature.ScreenScope

/** What a playlist page's "More" button shows (10.9). */
enum class PageMenuKind {
    /** Liked, Downloaded, Uploaded, Episodes for later. */
    AUTO,

    /** My Top N. */
    TOP,

    /** Cached. */
    CACHED,
}

/**
 * "More" of a local playlist page: Make poster, Edit (rename), Sync (linked only), Add to queue, download row,
 * Share, Export playlist, Delete. [onDeleted] closes the page.
 */
@Composable
fun LocalPlaylistPageMenu(scope: ScreenScope, playlist: PlaylistEntity, songs: List<SongEntity>, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    PageMenusImpl.Local(scope, playlist, songs, onDismiss, onDeleted)
}

/** "More" of the auto playlists, My Top and Cached pages. [title] names the list (exports, posters). */
@Composable
fun ListPageMenu(scope: ScreenScope, kind: PageMenuKind, title: String, songs: List<SongEntity>, onDismiss: () -> Unit) {
    PageMenusImpl.List(scope, kind, title, songs, onDismiss)
}

