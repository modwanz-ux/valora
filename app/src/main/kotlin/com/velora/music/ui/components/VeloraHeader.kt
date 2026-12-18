package com.velora.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velora.music.core.feature.ScreenScope
import com.velora.music.ui.icons.AuIcons
import com.velora.music.ui.nav.LocalNavigator
import com.velora.music.ui.nav.Navigator
import com.velora.music.ui.nav.Route
import com.velora.music.ui.screens.common.YtScreens
import com.velora.music.ui.theme.Au

/**
 * Shared top header matching reference screenshots 1, 2, and 4:
 * Left: waveform logo box + VELORA / Music.
 * Right: segmented [Equalizer | Play] pill, circular Search button, circular Profile Avatar.
 */
@Composable
fun VeloraBrandHeader(scope: ScreenScope, modifier: Modifier = Modifier) {
    val c = Au.colors
    val nav = LocalNavigator.current
    val pillBg = Color(0xFF171717)
    val borderCol = Color.White.copy(alpha = 0.14f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Brand Logo Box + Title
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(pillBg)
                .border(1.dp, borderCol, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            VeloraWaveformGlyph(color = c.text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "VELORA",
                style = Ts.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                color = c.text,
                maxLines = 1,
            )
            Text(
                text = "Music",
                style = Ts.caption.copy(fontSize = 11.sp),
                color = c.muted,
                maxLines = 1,
            )
        }

        Spacer(Modifier.weight(1f))

        // Segmented [Equalizer | Play] pill
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, borderCol, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val eqInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(c.text)
                    .clickable(eqInteractions, null) { scope.open(Route.Feature(YtScreens.EQUALIZER)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(AuIcons.Equalizer, contentDescription = "Equalizer", tint = c.background, modifier = Modifier.size(18.dp))
            }
            val playInteractions = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(playInteractions, null) { scope.player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (scope.player.isPlaying) AuIcons.Pause else AuIcons.Play,
                    contentDescription = "Play",
                    tint = c.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Circular Search button
        val searchInteractions = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, borderCol, CircleShape)
                .clickable(searchInteractions, null) { nav?.select(Navigator.TAB_SEARCH) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AuIcons.Search, contentDescription = "Search", tint = c.muted, modifier = Modifier.size(19.dp))
        }

        Spacer(Modifier.width(8.dp))

        // Circular Profile Avatar -> opens Profile/You screen
        val profileInteractions = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFF222222))
                .border(1.dp, borderCol, CircleShape)
                .clickable(profileInteractions, null) { scope.open(Route.You) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "V",
                style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                color = c.text,
            )
        }
    }
}

@Composable
private fun VeloraWaveformGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val heights = floatArrayOf(0.55f, 0.92f, 0.48f, 0.78f, 0.42f)
        val count = heights.size
        val barW = size.width / (count * 2f - 1f)
        val radius = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0 until count) {
            val h = size.height * heights[i]
            val x = i * barW * 2f
            val y = (size.height - h) / 2f
            drawRoundRect(color = color, topLeft = Offset(x, y), size = Size(barW, h), cornerRadius = radius)
        }
    }
}
