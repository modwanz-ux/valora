package com.velora.music.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.velora.music.R
import com.velora.music.core.feature.SettingsGroup
import com.velora.music.core.feature.SettingsPage
import com.velora.music.core.feature.SettingsScope
import com.velora.music.feature.backup.BackupEntries
import com.velora.music.feature.backup.BackupSections
import com.velora.music.feature.downloads.StorageSettings
import com.velora.music.feature.you.PrivacyEntries
import com.velora.music.feature.you.PrivacySections
import com.velora.music.ui.icons.AuIcons

/**
 * "Data" (a part of the settings hub): what the app keeps on the phone, in one page. Downloads and the two caches
 * (downloads feature), backup and the playlist imports (backup feature), listening and search history (You feature).
 */
internal object DataPage {
    const val ID = "data"

    fun page(): SettingsPage =
        SettingsPage(
            id = ID,
            group = SettingsGroup.DATA,
            title = R.string.settings_part_data,
            icon = AuIcons.Storage,
            order = 10,
            entries = StorageSettings.entries + BackupEntries + PrivacyEntries,
        ) { Content(it) }

    @Composable
    private fun Content(s: SettingsScope) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = s.screen.bottomPadding.calculateBottomPadding() + 16.dp)) {
            StorageSettings.Sections(s)
            BackupSections(s)
            PrivacySections(s)
        }
    }
}
