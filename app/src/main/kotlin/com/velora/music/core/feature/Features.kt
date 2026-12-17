package com.velora.music.core.feature

/**
 * Every feature of the app. Add your feature object here (one line); the order matters for audio processors and for
 * Home sections.
 */
object Features {
    val all: List<Feature> by lazy {
        listOf<Feature>(
            // feature objects are listed here
            com.velora.music.feature.performance.PerfFeature,
            com.velora.music.feature.library.LibraryFeature,
            com.velora.music.feature.account.AccountFeature,
            com.velora.music.feature.explore.ExploreFeature,
            com.velora.music.ui.screens.home.HomeFeature,
            com.velora.music.ui.screens.pages.PagesFeature,
            com.velora.music.feature.podcasts.PodcastsFeature,
            com.velora.music.feature.you.YouFeature,
            com.velora.music.feature.sound.SoundFeature,
            com.velora.music.feature.playback.PlaybackFeature,
            com.velora.music.feature.spotify.SpotifyFeature,
            com.velora.music.feature.canvas.CanvasFeature,
            com.velora.music.feature.ambient.AmbientFeature,
            com.velora.music.feature.imports.ImportsFeature,
            com.velora.music.feature.sync.SyncFeature,
            com.velora.music.feature.appearance.AppearanceFeature,
            com.velora.music.feature.about.AboutFeature,
            com.velora.music.feature.about.CrashFeature,
            com.velora.music.feature.poster.PosterFeature,
            com.velora.music.feature.share.ShareFeature,
            com.velora.music.feature.widget.WidgetFeature,
            com.velora.music.feature.recognition.RecognitionFeature,
            com.velora.music.feature.update.UpdateFeature,
            com.velora.music.feature.lyrics.LyricsFeature,
            com.velora.music.feature.chord.ChordFeature,
            com.velora.music.feature.island.IslandFeature,
            com.velora.music.feature.lockscreen.LockScreenFeature,
            com.velora.music.feature.temu.TemuFeature,
            com.velora.music.feature.live.LiveFeature,
            com.velora.music.feature.account.velora.VeloraAccountFeature,
            com.velora.music.feature.seal.SealFeature,
        )
    }

    fun settingsPages(): List<SettingsPage> = all.flatMap { it.settingsPages() }.sortedWith(compareBy({ it.group.ordinal }, { it.order }))

    fun screen(id: String): FeatureScreen? = all.firstNotNullOfOrNull { it.screens()[id] }

    fun playerActions(): List<PlayerAction> = all.flatMap { it.playerActions() }

    fun playerPlugins(): List<PlayerPlugin> = all.mapNotNull { it.playerPlugin() }

    fun homeSections(): List<HomeSection> = all.flatMap { it.homeSections() }
}
