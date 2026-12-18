package com.valora.music.feature.library

import android.content.Context
import com.valora.music.AppGraph
import com.valora.music.core.feature.Feature
import com.valora.music.core.feature.FeatureScreen
import com.valora.music.core.feature.PlayerPlugin
import com.valora.music.core.feature.SettingsPage
import com.valora.music.feature.backup.BackupModule
import com.valora.music.feature.downloads.DownloadsModule
import com.valora.music.feature.local.LocalModule
import com.valora.music.feature.menus.Menus
import com.valora.music.feature.playlists.PlaylistScreens

/**
 * The Library tab and everything around it: collections, playlists, phone music, item menus, downloads and cache,
 * backup and imports.
 */
object LibraryFeature : Feature {
    override val id = "library"

    override fun onAppStart(context: Context, graph: AppGraph) {
        // first: finishes or undoes a restore that was cut off, before anything opens the database
        runCatching { BackupModule.onAppStart(context, graph) }
        Menus.install()
        runCatching { LocalModule.onAppStart(context, graph) }
        runCatching { DownloadsModule.onAppStart(context, graph) }
    }

    /** "Data": downloads, caches, backup and imports, and the history rows of the You feature. */
    override fun settingsPages(): List<SettingsPage> = listOf(com.valora.music.ui.settings.DataPage.page())

    private val screenMap: Map<String, FeatureScreen> by lazy {
        mapOf(LibraryScreens.LIBRARY to FeatureScreen { LibraryScreen(it) }) + PlaylistScreens.all() + LocalModule.screens()
    }

    override fun screens(): Map<String, FeatureScreen> = screenMap

    override fun playerPlugin(): PlayerPlugin? = DownloadsModule.playerPlugin()
}

object LibraryScreens {
    /** The Library tab. */
    const val LIBRARY = "library"
}
