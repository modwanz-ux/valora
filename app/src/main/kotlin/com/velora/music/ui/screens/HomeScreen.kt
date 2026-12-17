package com.velora.music.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.velora.music.core.feature.ScreenScope
import com.velora.music.ui.components.ItemActions
import com.velora.music.ui.nav.Entry
import com.velora.music.ui.nav.Route
import com.velora.music.ui.screens.home.HomeRoot
import com.velora.engine.YouTubeMusic

/** The Home tab (AppRoot calls this); the page lives in ui/screens/home. */
@Composable
fun HomeScreen(entry: Entry, yt: YouTubeMusic, actions: ItemActions, open: (Route) -> Unit, bottomPadding: PaddingValues, screen: ScreenScope) =
    HomeRoot(entry, yt, actions, open, bottomPadding, screen)
