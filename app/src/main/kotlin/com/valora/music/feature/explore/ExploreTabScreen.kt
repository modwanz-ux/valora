package com.valora.music.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.engine.model.Track
import com.valora.engine.model.pick
import com.valora.engine.model.sized
import com.valora.music.core.feature.ScreenScope
import com.valora.music.ui.components.ItemActions
import com.valora.music.ui.components.SpecCover
import com.valora.music.ui.components.Ts
import com.valora.music.ui.components.ValoraBrandHeader
import com.valora.music.ui.components.joinArtists
import com.valora.music.ui.components.specClick
import com.valora.music.ui.screens.common.YtScreens
import com.valora.music.ui.screens.home.HomeData
import com.valora.music.ui.theme.Au

private data class ExploreGenreItem(val title: String, val query: String, val dotColor: Color)

private val ExploreGenres = listOf(
    ExploreGenreItem("Indonesia", "lagu indonesia terbaru", Color(0xFFE0607E)),
    ExploreGenreItem("Dangdut", "dangdut terbaru", Color(0xFFDB8B2E)),
    ExploreGenreItem("Pop Indo", "pop indonesia hits", Color(0xFF7E57C2)),
    ExploreGenreItem("Hip-Hop Indo", "hip hop indonesia", Color(0xFFB5462F)),
    ExploreGenreItem("R&B Indo", "r&b indonesia", Color(0xFF4F9A7E)),
    ExploreGenreItem("Jazz", "jazz santai", Color(0xFF3F88C5)),
    ExploreGenreItem("Rock", "rock indonesia", Color(0xFFE2743A)),
    ExploreGenreItem("K-Pop", "kpop terbaru", Color(0xFF5C6BC0)),
    ExploreGenreItem("Lo-fi", "lofi chill beats", Color(0xFF8D6E63)),
    ExploreGenreItem("Viral", "lagu viral indonesia", Color(0xFFD45A9C)),
)

@Composable
fun ExploreTabScreen(scope: ScreenScope, actions: ItemActions) {
    val c = Au.colors
    LaunchedEffect(Unit) { HomeData.start(scope.graph) }
    val content = HomeData.content
    val spotlightTracks = remember(content) {
        (content.fresh.map { it.track } + content.quick).distinctBy { it.videoId }.take(10)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(if (com.valora.music.feature.appearance.LocalAppBackgroundActive.current) Color.Transparent else c.background),
        contentPadding = PaddingValues(bottom = scope.bottomPadding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "header") { ValoraBrandHeader(scope) }

        item(key = "title") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text("Explore", style = Ts.largeTitle, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text("Pilih suasana atau genre.", style = Ts.secondary, color = c.muted)
            }
        }

        item(key = "genres") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExploreGenres.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { genre ->
                            val interactions = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF171717))
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                    .specClick(interactions, scale = 0.97f) {
                                        scope.open(YtScreens.search(genre.query))
                                    }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(genre.dotColor))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = genre.title,
                                    style = Ts.rowTitleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (spotlightTracks.isNotEmpty()) {
            item(key = "spotlight-title") {
                Text(
                    text = "Sorotan Pop",
                    style = Ts.section,
                    color = c.text,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                )
            }
            item(key = "spotlight-cards") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(spotlightTracks, key = { it.videoId }) { track ->
                        ExploreSpotlightCard(track = track, badge = "POP") {
                            actions.onPlay(track, spotlightTracks)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreSpotlightCard(track: Track, badge: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .width(290.dp)
            .aspectRatio(0.92f)
            .clip(shape)
            .background(Color(0xFF171717))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .specClick(interactions, scale = 0.97f, onClick = onClick),
    ) {
        SpecCover(track.thumbnails.pick(480)?.sized(720), Modifier.fillMaxSize(), radius = 24.dp)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.80f))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(badge, style = Ts.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp), color = Color.White)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(track.title, style = Ts.section, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(joinArtists(track.artists.map { it.name }), style = Ts.secondary, color = Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
