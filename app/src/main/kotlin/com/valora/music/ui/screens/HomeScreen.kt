package com.valora.music.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.valora.music.core.feature.ScreenScope
import com.valora.music.ui.components.ItemActions
import com.valora.music.ui.nav.Entry
import com.valora.music.ui.nav.Route
import com.valora.music.ui.screens.home.HomeRoot
import com.valora.engine.YouTubeMusic

/** The Home tab (AppRoot calls this); the page lives in ui/screens/home. */
@Composable
fun HomeScreen(entry: Entry, yt: YouTubeMusic, actions: ItemActions, open: (Route) -> Unit, bottomPadding: PaddingValues, screen: ScreenScope) =
    HomeRoot(entry, yt, actions, open, bottomPadding, screen)
