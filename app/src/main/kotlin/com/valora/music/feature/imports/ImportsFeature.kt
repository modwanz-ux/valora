package com.valora.music.feature.imports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.valora.music.R
import com.valora.music.core.feature.Feature
import com.valora.music.core.feature.SettingsGroup
import com.valora.music.core.feature.SettingsPage
import com.valora.music.feature.spotify.ConnectIcons
import com.valora.music.ui.nav.Route
import com.valora.music.ui.settings.ActionRow
import com.valora.music.ui.settings.SettingsSection

/**
 * Importing Spotify and Apple Music playlists and albums from a link (FEATURES.md section 30.3). The Backup and
 * import page (Library feature) can embed [ImportLinkRows]; until then the rows have their own settings page.
 */
object ImportsFeature : Feature {
    override val id: String = "imports"

    // no page of its own: the two rows sit on "Cadangan dan pemulihan" (old app)
}

/** "Import from Spotify" and "Import from Apple Music" rows with their dialogs. */
@Composable
fun ImportLinkRows(highlight: Int?, open: (Route) -> Unit) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    ActionRow(R.string.imports_from_spotify, icon = com.valora.music.ui.icons.AuIcons.Link, highlight = highlight) { dialog = ImportService.SPOTIFY.name }
    ActionRow(R.string.imports_from_apple, icon = com.valora.music.ui.icons.AuIcons.Link, highlight = highlight) { dialog = ImportService.APPLE_MUSIC.name }
    dialog?.let { name ->
        ImportLinkDialog(ImportService.valueOf(name), open) { dialog = null }
    }
}
