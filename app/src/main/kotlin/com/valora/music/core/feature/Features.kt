package com.valora.music.core.feature

/**
 * Every feature of the app. Add your feature object here (one line); the order matters for audio processors and for
 * Home sections.
 */
object Features {
    val all: List<Feature> by lazy {
        listOf<Feature>(
            // feature objects are listed here
            com.valora.music.feature.performance.PerfFeature,
            com.valora.music.feature.library.LibraryFeature,
            com.valora.music.feature.account.AccountFeature,
            com.valora.music.feature.explore.ExploreFeature,
            com.valora.music.ui.screens.home.HomeFeature,
            com.valora.music.ui.screens.pages.PagesFeature,
            com.valora.music.feature.podcasts.PodcastsFeature,
            com.valora.music.feature.you.YouFeature,
            com.valora.music.feature.sound.SoundFeature,
            com.valora.music.feature.playback.PlaybackFeature,
            com.valora.music.feature.spotify.SpotifyFeature,
            com.valora.music.feature.canvas.CanvasFeature,
            com.valora.music.feature.ambient.AmbientFeature,
            com.valora.music.feature.imports.ImportsFeature,
            com.valora.music.feature.sync.SyncFeature,
            com.valora.music.feature.appearance.AppearanceFeature,
            com.valora.music.feature.about.AboutFeature,
            com.valora.music.feature.about.CrashFeature,
            com.valora.music.feature.poster.PosterFeature,
            com.valora.music.feature.share.ShareFeature,
            com.valora.music.feature.widget.WidgetFeature,
            com.valora.music.feature.recognition.RecognitionFeature,
            com.valora.music.feature.update.UpdateFeature,
            com.valora.music.feature.lyrics.LyricsFeature,
            com.valora.music.feature.chord.ChordFeature,
            com.valora.music.feature.island.IslandFeature,
            com.valora.music.feature.lockscreen.LockScreenFeature,
            com.valora.music.feature.temu.TemuFeature,
            com.valora.music.feature.live.LiveFeature,
            com.valora.music.feature.account.valora.ValoraAccountFeature,
            com.valora.music.feature.seal.SealFeature,
        )
    }

    fun settingsPages(): List<SettingsPage> = all.flatMap { it.settingsPages() }.sortedWith(compareBy({ it.group.ordinal }, { it.order }))

    fun screen(id: String): FeatureScreen? = all.firstNotNullOfOrNull { it.screens()[id] }

    fun playerActions(): List<PlayerAction> = all.flatMap { it.playerActions() }

    fun playerPlugins(): List<PlayerPlugin> = all.mapNotNull { it.playerPlugin() }

    fun homeSections(): List<HomeSection> = all.flatMap { it.homeSections() }
}
