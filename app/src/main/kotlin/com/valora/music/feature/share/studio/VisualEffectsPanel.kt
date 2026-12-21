package com.valora.music.feature.share.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

private val CapCutBg = Color(0xFF121316)
private val CapCutPanel = Color(0xFF1A1C20)
private val CapCutSurface = Color(0xFF22252B)
private val CapCutBorder = Color(0x22FFFFFF)
private val CapCutMuted = Color(0x99FFFFFF)
private val CapCutTrack = Color(0xFF343840)

private enum class VfxTabFilter(val label: String, val category: VfxCategory? = null) {
    ALL("Semua"),
    FAVORITES("Favorit"),
    RECENTS("Terbaru"),
    HUJAN("Hujan", VfxCategory.HUJAN),
    SALJU("Salju", VfxCategory.SALJU),
    AIR("Air & Bawah Air", VfxCategory.AIR),
    CAHAYA("Cahaya", VfxCategory.CAHAYA),
    PARTIKEL("Partikel", VfxCategory.PARTIKEL),
    ALAM("Alam", VfxCategory.ALAM),
    KREATIF("Kreatif", VfxCategory.KREATIF),
}

@Composable
internal fun VisualEffectsStudioCard(
    layers: List<ActiveVfxLayer>,
    onLayersChange: (List<ActiveVfxLayer>) -> Unit,
    onOpenAdjust: (Int) -> Unit,
    onOpenPresets: () -> Unit,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(VfxTabFilter.HUJAN) }
    var favorites by remember { mutableStateOf(VfxStudioPrefs.loadFavorites(context)) }
    var recents by remember { mutableStateOf(VfxStudioPrefs.loadRecents(context)) }
    val tabScroll = rememberScrollState()
    val gridScroll = rememberScrollState()

    val filteredEffects = remember(searchQuery, selectedTab, favorites, recents) {
        val q = searchQuery.trim().lowercase()
        val base = when (selectedTab) {
            VfxTabFilter.ALL -> VfxEffect.entries
            VfxTabFilter.FAVORITES -> VfxEffect.entries.filter { it.id in favorites }
            VfxTabFilter.RECENTS -> recents.mapNotNull { VfxEffect.byId(it) }
            else -> VfxEffect.entries.filter { it.category == selectedTab.category }
        }
        if (q.isEmpty()) base else VfxEffect.entries.filter {
            it.label.lowercase().contains(q) || it.category.label.lowercase().contains(q)
        }
    }

    val activeIds = remember(layers) { layers.map { it.effect.id }.toSet() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CapCutPanel)
            .border(1.dp, CapCutBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(
                    "VALORA VFX STUDIO",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CapCutSurface)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${VfxEffect.entries.size} Efek",
                        color = CapCutMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(CapCutSurface)
                        .clickable { onOpenPresets() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text("Preset", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (layers.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x28FF5A5A))
                            .clickable { onLayersChange(emptyList()) }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Reset", color = Color(0xFFFF8888), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CapCutBg)
                .border(1.dp, CapCutBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = CapCutMuted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text("Cari efek (hujan, salju, bokeh, glitch, aura...)", color = Color(0x66FFFFFF), fontSize = 12.sp)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Hapus pencarian",
                    tint = CapCutMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { searchQuery = "" },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Category Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(tabScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VfxTabFilter.entries.forEach { tab ->
                val selected = selectedTab == tab && searchQuery.isBlank()
                val labelText = when (tab) {
                    VfxTabFilter.FAVORITES -> "${tab.label} (${favorites.size})"
                    else -> tab.label
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color.White else CapCutSurface)
                        .clickable {
                            selectedTab = tab
                            searchQuery = ""
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        labelText,
                        color = if (selected) Color(0xFF0E0F12) else Color(0xDDFFFFFF),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Effect Thumbnail Grid (2-row horizontal gallery like CapCut)
        if (filteredEffects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CapCutBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (selectedTab) {
                        VfxTabFilter.FAVORITES -> "Belum ada efek favorit. Ketuk ikon bintang pada efek."
                        VfxTabFilter.RECENTS -> "Belum ada riwayat efek terbaru."
                        else -> "Efek \"$searchQuery\" tidak ditemukan."
                    },
                    color = CapCutMuted,
                    fontSize = 12.sp,
                )
            }
        } else {
            val cols = remember(filteredEffects) { filteredEffects.chunked(2) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(gridScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cols.forEach { pair ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { eff ->
                            val isActive = eff.id in activeIds
                            val isFav = eff.id in favorites
                            VfxThumbnailTile(
                                effect = eff,
                                isActive = isActive,
                                isFavorite = isFav,
                                onClick = {
                                    recents = VfxStudioPrefs.recordRecent(context, eff.id)
                                    val existingIdx = layers.indexOfFirst { it.effect == eff }
                                    if (existingIdx >= 0) {
                                        onOpenAdjust(existingIdx)
                                    } else {
                                        val next = layers + ActiveVfxLayer.defaultFor(eff)
                                        onLayersChange(next)
                                    }
                                },
                                onToggleFavorite = {
                                    favorites = VfxStudioPrefs.toggleFavorite(context, eff.id)
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Active Multi-Layer Stack
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (layers.isEmpty()) "LAYER EFEK AKTIF (0)" else "LAYER EFEK AKTIF (${layers.size})",
                color = CapCutMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
            )
            Text(
                "Ketuk efek untuk tambah / sesuaikan",
                color = Color(0x66FFFFFF),
                fontSize = 10.sp,
            )
        }

        Spacer(Modifier.height(6.dp))

        if (layers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CapCutBg)
                    .border(1.dp, CapCutBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    "Belum ada efek aktif. Pilih satu atau beberapa efek di atas untuk menggabungkan layer secara real-time.",
                    color = Color(0x80FFFFFF),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                layers.forEachIndexed { idx, layer ->
                    ActiveVfxLayerRow(
                        index = idx,
                        total = layers.size,
                        layer = layer,
                        onToggleEnabled = {
                            onLayersChange(layers.mapIndexed { i, l -> if (i == idx) l.copy(enabled = !l.enabled) else l })
                        },
                        onMoveUp = {
                            if (idx > 0) {
                                val m = layers.toMutableList()
                                val tmp = m[idx - 1]
                                m[idx - 1] = m[idx]
                                m[idx] = tmp
                                onLayersChange(m)
                            }
                        },
                        onMoveDown = {
                            if (idx < layers.lastIndex) {
                                val m = layers.toMutableList()
                                val tmp = m[idx + 1]
                                m[idx + 1] = m[idx]
                                m[idx] = tmp
                                onLayersChange(m)
                            }
                        },
                        onAdjust = { onOpenAdjust(idx) },
                        onRemove = {
                            onLayersChange(layers.filterIndexed { i, _ -> i != idx })
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun VfxThumbnailTile(
    effect: VfxEffect,
    isActive: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val borderColor = if (isActive) Color.White else CapCutBorder
    Column(
        modifier = Modifier
            .width(114.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CapCutBg)
            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(effect.thumbTop), Color(effect.thumbBot)),
                    ),
                ),
        ) {
            // Subtle accent orb inside thumbnail
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(effect.accentColor).copy(alpha = 0.55f), Color.Transparent),
                        ),
                    ),
            )
            // Favorite Star button
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
                    .clickable { onToggleFavorite() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (isFavorite) Color(0xFFFFD54F) else Color(0xCCFFFFFF),
                    modifier = Modifier.size(13.dp),
                )
            }
            // Active Check indicator
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Aktif", tint = Color(0xFF0E0F12), modifier = Modifier.size(13.dp))
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 6.dp),
        ) {
            Text(
                effect.label,
                color = if (isActive) Color.White else Color(0xDDFFFFFF),
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActiveVfxLayerRow(
    index: Int,
    total: Int,
    layer: ActiveVfxLayer,
    onToggleEnabled: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onAdjust: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (layer.enabled) CapCutSurface else CapCutBg)
            .border(1.dp, if (layer.enabled) Color(0x33FFFFFF) else CapCutBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Color dot + name
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (layer.enabled) Color(layer.effect.accentColor) else Color(0x44FFFFFF)),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { onAdjust() },
        ) {
            Text(
                layer.effect.label,
                color = if (layer.enabled) Color.White else Color(0x77FFFFFF),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${layer.effect.category.label} · Intensitas ${(layer.get(VfxParam.INTENSITY) * 100).roundToInt()}%",
                color = Color(0x77FFFFFF),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Sesuaikan pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .clickable { onAdjust() }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color(0xFF0E0F12), modifier = Modifier.size(12.dp))
            Text("Sesuaikan", color = Color(0xFF0E0F12), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        // Visibility toggle
        Icon(
            if (layer.enabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
            contentDescription = "Aktifkan/Nonaktifkan",
            tint = if (layer.enabled) Color.White else Color(0x55FFFFFF),
            modifier = Modifier
                .size(20.dp)
                .clickable { onToggleEnabled() },
        )

        // Reorder arrows when > 1 layer
        if (total > 1) {
            Icon(
                Icons.Rounded.ArrowUpward,
                contentDescription = "Naik",
                tint = if (index > 0) Color(0xCCFFFFFF) else Color(0x33FFFFFF),
                modifier = Modifier
                    .size(18.dp)
                    .clickable(enabled = index > 0) { onMoveUp() },
            )
            Icon(
                Icons.Rounded.ArrowDownward,
                contentDescription = "Turun",
                tint = if (index < total - 1) Color(0xCCFFFFFF) else Color(0x33FFFFFF),
                modifier = Modifier
                    .size(18.dp)
                    .clickable(enabled = index < total - 1) { onMoveDown() },
            )
        }

        // Delete layer
        Icon(
            Icons.Rounded.Close,
            contentDescription = "Hapus layer",
            tint = Color(0x99FF7777),
            modifier = Modifier
                .size(18.dp)
                .clickable { onRemove() },
        )
    }
}

/**
 * CapCut-style "Sesuaikan" bottom sheet overlay.
 * Renders cleanly at the bottom of the screen so the live video preview remains visible above.
 */
@Composable
internal fun VfxAdjustBottomSheet(
    layer: ActiveVfxLayer,
    onUpdateParam: (VfxParam, Float) -> Unit,
    onReset: () -> Unit,
    onSavePreset: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x55000000))
            .clickable(onClick = onApply),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(CapCutPanel)
                .border(1.dp, CapCutBorder, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x44FFFFFF)),
            )
            Spacer(Modifier.height(10.dp))

            // Top bar: Batal | Sesuaikan (Effect) | Terapkan
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Batal",
                    color = CapCutMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onCancel() },
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Sesuaikan",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        layer.effect.label,
                        color = Color(0x99FFFFFF),
                        fontSize = 11.sp,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .clickable { onApply() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF0E0F12), modifier = Modifier.size(14.dp))
                    Text("Terapkan", color = Color(0xFF0E0F12), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Dynamic parameter sliders (only supported params for this effect)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                layer.effect.supportedParams.forEach { param ->
                    val currentVal = layer.get(param)
                    val pct = (currentVal * 100f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(param.label, color = Color(0xE6FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("$pct%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = currentVal,
                        onValueChange = { onUpdateParam(param, it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = CapCutTrack,
                        ),
                        modifier = Modifier.height(30.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Footer: Reset & Simpan Preset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CapCutSurface)
                        .clickable { onReset() }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Default", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CapCutSurface)
                        .clickable { onSavePreset() }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan Preset", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Local Preset Manager Dialog (Save, Apply, Duplicate, Delete). */
@Composable
internal fun VfxPresetManagerDialog(
    currentLayers: List<ActiveVfxLayer>,
    onApplyPreset: (List<ActiveVfxLayer>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var presets by remember { mutableStateOf(VfxStudioPrefs.loadPresets(context)) }
    var presetName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CapCutPanel)
                .border(1.dp, CapCutBorder, RoundedCornerShape(22.dp))
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Preset Efek Pribadi", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Tutup",
                    tint = CapCutMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onDismiss() },
                )
            }

            Spacer(Modifier.height(12.dp))

            // Save current layers as new preset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CapCutBg)
                        .border(1.dp, CapCutBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (presetName.isEmpty()) {
                        Text("Nama preset baru...", color = Color(0x66FFFFFF), fontSize = 12.sp)
                    }
                    BasicTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (currentLayers.isNotEmpty()) Color.White else CapCutSurface)
                        .clickable(enabled = currentLayers.isNotEmpty()) {
                            presets = VfxStudioPrefs.addPreset(context, presetName, currentLayers)
                            presetName = ""
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (currentLayers.isNotEmpty()) Color(0xFF0E0F12) else CapCutMuted,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        "Simpan",
                        color = if (currentLayers.isNotEmpty()) Color(0xFF0E0F12) else CapCutMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (presets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CapCutBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Belum ada preset tersimpan. Simpan kombinasi efek aktif di atas.",
                        color = CapCutMuted,
                        fontSize = 12.sp,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CapCutSurface)
                                .clickable {
                                    onApplyPreset(preset.layers)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(preset.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    preset.layers.joinToString(" + ") { it.effect.label },
                                    color = CapCutMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Duplikat",
                                tint = CapCutMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        presets = VfxStudioPrefs.duplicatePreset(context, preset)
                                    },
                            )
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Hapus",
                                tint = Color(0xFFFF7777),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        presets = VfxStudioPrefs.deletePreset(context, preset.id)
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
