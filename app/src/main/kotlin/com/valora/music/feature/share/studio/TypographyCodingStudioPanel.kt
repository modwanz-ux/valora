package com.valora.music.feature.share.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Compact 5-column square tile picker for Typography Coding (50), designed to match
 * the exact layout of Bunga (10) and Kaset (25) inside the GAYA VISUAL card.
 */
@Composable
fun TypographyCodingPickerGrid(
    coding: TypographyCodingConfig,
    onChange: (TypographyCodingConfig) -> Unit,
) {
    val activeSpec = remember(coding.animationId) { CodingAnimationCatalog.byId(coding.animationId) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(searchQuery, selectedFilter, coding.favoriteAnimIds) {
        val q = searchQuery.trim().lowercase()
        CodingAnimationCatalog.all.filter { spec ->
            val catMatch = when (selectedFilter) {
                "ALL" -> true
                "SIGNATURE" -> spec.isSignature
                "FAV" -> spec.animId.id in coding.favoriteAnimIds
                else -> spec.category.id == selectedFilter
            }
            val qMatch = q.isEmpty() ||
                spec.title.lowercase().contains(q) ||
                spec.description.lowercase().contains(q) ||
                spec.category.label.lowercase().contains(q) ||
                spec.number.toString().padStart(2, '0').contains(q)
            catMatch && qMatch
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Exact header style matching PILIH KASET (25)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "PILIH TYPOGRAPHY CODING (50)",
                color = Color(0xAAFFFFFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            Text(
                text = "${activeSpec.number.toString().padStart(2, '0')}. ${activeSpec.title}",
                color = Color(0xFF7CE8FF),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Compact search bar + favorite toggle for active effect
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1118))
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF7A859C), modifier = Modifier.size(14.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Cari efek (01-50, glass, nexus...)", color = Color(0xFF667085), fontSize = 11.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
                        cursorBrush = SolidColor(Color(activeSpec.accentColor)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Hapus",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(14.dp).clickable { searchQuery = "" },
                    )
                }
            }

            val isActiveFav = activeSpec.animId.id in coding.favoriteAnimIds
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isActiveFav) Color(0xFF2D2512) else Color(0xFF151923))
                    .border(1.dp, if (isActiveFav) Color(0xFFFACC15) else Color(0x26FFFFFF), RoundedCornerShape(10.dp))
                    .clickable {
                        val nextFav = if (isActiveFav) {
                            coding.favoriteAnimIds - activeSpec.animId.id
                        } else {
                            coding.favoriteAnimIds + activeSpec.animId.id
                        }
                        onChange(coding.copy(favoriteAnimIds = nextFav))
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isActiveFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (isActiveFav) Color(0xFFFACC15) else Color(0xFFD0D7E5),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Compact category chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val chips = buildList {
                add("ALL" to "Semua")
                add("SIGNATURE" to "★ Signature")
                add("FAV" to "Favorit (${coding.favoriteAnimIds.size})")
                CodingAnimCategory.entries.forEach { add(it.id to it.label) }
            }
            chips.forEach { (id, label) ->
                val selected = selectedFilter == id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Color.White else Color(0xFF151923))
                        .border(1.dp, if (selected) Color.White else Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                        .clickable { selectedFilter = id }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color(0xFF0A0C12) else Color(0xFFD0D7E5),
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        // 5-COLUMN SQUARE TILE GRID (EXACT SAME STYLE AS BUNGA & KASET!)
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Tidak ada efek yang cocok.", color = Color(0xFF7A859C), fontSize = 11.sp)
            }
        } else {
            val rows = filtered.chunked(5)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { spec ->
                            val selected = spec.animId.id == coding.animationId
                            val isFav = spec.animId.id in coding.favoriteAnimIds
                            val accent = Color(spec.accentColor)
                            val secondary = Color(spec.secondaryColor)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(0xFF090D16),
                                                accent.copy(alpha = if (selected) 0.42f else 0.24f),
                                                secondary.copy(alpha = if (selected) 0.30f else 0.14f),
                                            ),
                                        ),
                                    )
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) Color.White else Color(0x22FFFFFF),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        onChange(
                                            coding.copy(
                                                animationId = spec.animId.id,
                                                entranceDurationMs = spec.defaultEntranceMs,
                                                exitDurationMs = spec.defaultExitMs,
                                                glowIntensity = spec.defaultGlow,
                                                blurIntensity = if (spec.supportsBlur) spec.defaultBlur.coerceAtLeast(0.25f) else coding.blurIntensity,
                                                particleIntensity = if (spec.supportsParticles) spec.defaultParticles.coerceAtLeast(0.35f) else coding.particleIntensity,
                                                holographicIntensity = if (spec.supportsHolo) spec.defaultHolo.coerceAtLeast(0.45f) else coding.holographicIntensity,
                                                glassTransparency = if (spec.supportsGlass) spec.defaultGlass.coerceAtLeast(0.45f) else coding.glassTransparency,
                                            ),
                                        )
                                    },
                            ) {
                                // Iconic mini visual preview inside each square tile
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cx = size.width * 0.50f
                                    val cy = size.height * 0.50f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(accent.copy(alpha = 0.58f), Color.Transparent),
                                            center = Offset(cx, cy),
                                            radius = size.minDimension * 0.62f,
                                        ),
                                        radius = size.minDimension * 0.62f,
                                        center = Offset(cx, cy),
                                    )
                                    val pad = size.width * 0.20f
                                    when (spec.lineMode) {
                                        LineAnimMode.DYNAMIC_INDENT -> {
                                            drawLine(accent, Offset(pad, cy - 10f), Offset(size.width - pad * 1.3f, cy - 10f), 3f)
                                            drawLine(secondary, Offset(pad + 10f, cy), Offset(size.width - pad, cy), 3f)
                                            drawLine(Color.White, Offset(pad + 20f, cy + 10f), Offset(size.width - pad * 0.8f, cy + 10f), 3f)
                                        }
                                        LineAnimMode.TERMINAL_OUT -> {
                                            drawLine(Color(0xFF4ADE80), Offset(pad, cy - 5f), Offset(pad + 10f, cy + 1f), 2.5f)
                                            drawLine(Color(0xFF4ADE80), Offset(pad + 10f, cy + 1f), Offset(pad, cy + 7f), 2.5f)
                                            drawLine(accent, Offset(pad + 16f, cy + 5f), Offset(size.width - pad, cy + 5f), 2.5f)
                                        }
                                        LineAnimMode.SPLIT_EDITOR -> {
                                            drawLine(accent, Offset(cx, pad), Offset(cx, size.height - pad), 2f)
                                            drawLine(accent, Offset(pad, cy - 4f), Offset(cx - 5f, cy - 4f), 2.5f)
                                            drawLine(secondary, Offset(cx + 5f, cy + 4f), Offset(size.width - pad, cy + 4f), 2.5f)
                                        }
                                        else -> {
                                            drawLine(accent, Offset(pad, cy - 5f), Offset(size.width * 0.68f, cy - 5f), 3f)
                                            drawLine(secondary, Offset(pad, cy + 6f), Offset(size.width * 0.78f, cy + 6f), 2.5f)
                                            if (spec.supportsCursor) {
                                                drawLine(Color.White, Offset(size.width * 0.82f, cy - 2f), Offset(size.width * 0.82f, cy + 12f), 2.5f)
                                            }
                                        }
                                    }
                                }

                                // Tiny number badge (01..50)
                                Text(
                                    text = spec.number.toString().padStart(2, '0'),
                                    color = if (selected) Color.White else Color(0xCCFFFFFF),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(5.dp),
                                )

                                // Tiny gold star for VALORA SIGNATURE or user favorite
                                if (spec.isSignature || isFav) {
                                    Text(
                                        text = "★",
                                        color = if (isFav) Color(0xFFFACC15) else Color(0xFFEAB308),
                                        fontSize = 9.sp,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 5.dp),
                                    )
                                }
                            }
                        }
                        repeat(5 - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Compact active effect description right under grid
        Text(
            text = (if (activeSpec.isSignature) "★ VALORA SIGNATURE — " else "") + activeSpec.description,
            color = if (activeSpec.isSignature) Color(0xFFFDE68A) else Color(0xFF94A3B8),
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Clean 4-tab manual customization card for Typography Coding placed below RASIO ASPEK.
 */
@Composable
fun TypographyCodingCustomizeCard(
    coding: TypographyCodingConfig,
    onChange: (TypographyCodingConfig) -> Unit,
) {
    val activeSpec = remember(coding.animationId) { CodingAnimationCatalog.byId(coding.animationId) }
    var showCustomize by remember { mutableStateOf(false) }
    var customTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF131722))
                .clickable { showCustomize = !showCustomize }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Kustomisasi ${activeSpec.title}",
                color = Color(0xFFDCE4F5),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1D2332))
                        .clickable {
                            onChange(
                                TypographyCodingConfig(
                                    animationId = coding.animationId,
                                    favoriteAnimIds = coding.favoriteAnimIds,
                                ),
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = Color(0xFFD0D7E5), modifier = Modifier.size(13.dp))
                    Text("Reset", color = Color(0xFFD0D7E5), fontSize = 10.sp)
                }
                Icon(
                    if (showCustomize) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (showCustomize) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Tipografi", "Posisi", "Animasi", "Visual").forEachIndexed { idx, label ->
                    val sel = customTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color.White else Color(0xFF151923))
                            .clickable { customTab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (sel) Color(0xFF0B0E14) else Color(0xFFB5C0D6),
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E121B))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (customTab) {
                    0 -> {
                        Text("Font Family", color = Color(0xFF94A3B8), fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioFont.entries.forEach { f ->
                                MiniChip(f.label, coding.font == f) { onChange(coding.copy(font = f)) }
                            }
                        }
                        Text("Font Weight", color = Color(0xFF94A3B8), fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(400 to "Reg", 500 to "Med", 600 to "Semi", 700 to "Bold", 800 to "Heavy").forEach { (w, lbl) ->
                                MiniChip(lbl, coding.fontWeight == w, Modifier.weight(1f)) { onChange(coding.copy(fontWeight = w)) }
                            }
                        }
                        CodingSlider("Ukuran Font", coding.fontSizeScale, 0.70f..1.45f, "${(coding.fontSizeScale * 100).roundToInt()}%") {
                            onChange(coding.copy(fontSizeScale = it))
                        }
                        CodingSlider("Jarak Huruf", coding.letterSpacing, -0.04f..0.16f, "${(coding.letterSpacing * 100).roundToInt()}%") {
                            onChange(coding.copy(letterSpacing = it))
                        }
                        CodingSlider("Jarak Antarbaris", coding.lineSpacing, 1.05f..1.75f, String.format("%.2fx", coding.lineSpacing)) {
                            onChange(coding.copy(lineSpacing = it))
                        }
                        Text("Tema Sintaks", color = Color(0xFF94A3B8), fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CodingSyntaxTheme.entries.forEach { th ->
                                MiniChip(th.label, coding.syntaxTheme == th) { onChange(coding.copy(syntaxTheme = th)) }
                            }
                        }
                    }

                    1 -> {
                        CodingSlider("Posisi Lirik X", coding.lyricsOffsetX, -0.40f..0.40f, "${(coding.lyricsOffsetX * 100).roundToInt()}%") {
                            onChange(coding.copy(lyricsOffsetX = it))
                        }
                        CodingSlider("Posisi Lirik Y", coding.lyricsOffsetY, -0.40f..0.40f, "${(coding.lyricsOffsetY * 100).roundToInt()}%") {
                            onChange(coding.copy(lyricsOffsetY = it))
                        }
                        CodingSlider("Posisi Judul X", coding.titleOffsetX, -0.40f..0.40f, "${(coding.titleOffsetX * 100).roundToInt()}%") {
                            onChange(coding.copy(titleOffsetX = it))
                        }
                        CodingSlider("Posisi Judul Y", coding.titleOffsetY, -0.40f..0.40f, "${(coding.titleOffsetY * 100).roundToInt()}%") {
                            onChange(coding.copy(titleOffsetY = it))
                        }
                        CodingSlider("Posisi Penyanyi X", coding.artistOffsetX, -0.40f..0.40f, "${(coding.artistOffsetX * 100).roundToInt()}%") {
                            onChange(coding.copy(artistOffsetX = it))
                        }
                        CodingSlider("Posisi Penyanyi Y", coding.artistOffsetY, -0.40f..0.40f, "${(coding.artistOffsetY * 100).roundToInt()}%") {
                            onChange(coding.copy(artistOffsetY = it))
                        }
                        CodingSlider("Skala Kamera", coding.panelScale, 0.75f..1.25f, "${(coding.panelScale * 100).roundToInt()}%") {
                            onChange(coding.copy(panelScale = it))
                        }
                        CodingSlider("Rotasi Kamera", coding.cameraRotationDeg, -14f..14f, "${coding.cameraRotationDeg.roundToInt()}°") {
                            onChange(coding.copy(cameraRotationDeg = it))
                        }
                    }

                    2 -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Beat Sync", color = Color(0xFFD0D7E5), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            MiniChip(if (coding.beatSyncEnabled) "Aktif" else "Mati", coding.beatSyncEnabled) {
                                onChange(coding.copy(beatSyncEnabled = !coding.beatSyncEnabled))
                            }
                        }
                        if (coding.beatSyncEnabled) {
                            CodingSlider("Kekuatan Beat", coding.beatSyncStrength, 0f..1.3f, "${(coding.beatSyncStrength * 100).roundToInt()}%") {
                                onChange(coding.copy(beatSyncStrength = it))
                            }
                        }
                        CodingSlider("Kecepatan Animasi", coding.animSpeed, 0.5f..1.8f, String.format("%.2fx", coding.animSpeed)) {
                            onChange(coding.copy(animSpeed = it))
                        }
                        CodingSlider("Kecepatan Ketik", coding.typingSpeed, 0.5f..1.8f, String.format("%.2fx", coding.typingSpeed)) {
                            onChange(coding.copy(typingSpeed = it))
                        }
                        CodingSlider("Smoothness (Inersia)", coding.motionSmoothness, 0.25f..1.0f, "${(coding.motionSmoothness * 100).roundToInt()}%") {
                            onChange(coding.copy(motionSmoothness = it))
                        }
                        CodingSlider("Intensitas Gerak", coding.motionIntensity, 0f..1.4f, "${(coding.motionIntensity * 100).roundToInt()}%") {
                            onChange(coding.copy(motionIntensity = it))
                        }
                        CodingSlider("Durasi Entrance", coding.entranceDurationMs.toFloat(), 80f..420f, "${coding.entranceDurationMs} ms") {
                            onChange(coding.copy(entranceDurationMs = it.roundToInt()))
                        }
                        CodingSlider("Durasi Exit", coding.exitDurationMs.toFloat(), 160f..680f, "${coding.exitDurationMs} ms") {
                            onChange(coding.copy(exitDurationMs = it.roundToInt()))
                        }
                        CodingSlider("Delay Huruf", coding.charDelayMs.toFloat(), 0f..80f, "${coding.charDelayMs} ms") {
                            onChange(coding.copy(charDelayMs = it.roundToInt()))
                        }
                    }

                    else -> {
                        CodingSlider("Glow Intensity", coding.glowIntensity, 0f..1.2f, "${(coding.glowIntensity * 100).roundToInt()}%") {
                            onChange(coding.copy(glowIntensity = it))
                        }
                        CodingSlider("Pencahayaan", coding.lightingIntensity, 0f..1.25f, "${(coding.lightingIntensity * 100).roundToInt()}%") {
                            onChange(coding.copy(lightingIntensity = it))
                        }
                        CodingSlider("Opasitas Teks", coding.textOpacity, 0.35f..1.0f, "${(coding.textOpacity * 100).roundToInt()}%") {
                            onChange(coding.copy(textOpacity = it))
                        }
                        CodingSlider("Bayangan Teks", coding.shadowIntensity, 0f..1.0f, "${(coding.shadowIntensity * 100).roundToInt()}%") {
                            onChange(coding.copy(shadowIntensity = it))
                        }
                        if (activeSpec.supportsBlur) {
                            CodingSlider("Blur Intensity", coding.blurIntensity, 0f..1.0f, "${(coding.blurIntensity * 100).roundToInt()}%") {
                                onChange(coding.copy(blurIntensity = it))
                            }
                        }
                        if (activeSpec.supportsParticles) {
                            CodingSlider("Partikel", coding.particleIntensity, 0f..1.2f, "${(coding.particleIntensity * 100).roundToInt()}%") {
                                onChange(coding.copy(particleIntensity = it))
                            }
                        }
                        if (activeSpec.supportsHolo) {
                            CodingSlider("Holographic", coding.holographicIntensity, 0f..1.0f, "${(coding.holographicIntensity * 100).roundToInt()}%") {
                                onChange(coding.copy(holographicIntensity = it))
                            }
                        }
                        if (activeSpec.supportsGlass) {
                            CodingSlider("Transparansi Kaca", coding.glassTransparency, 0.25f..1.0f, "${(coding.glassTransparency * 100).roundToInt()}%") {
                                onChange(coding.copy(glassTransparency = it))
                            }
                        }
                        if (activeSpec.supportsOutline) {
                            CodingSlider("Outline Neon", coding.outlineIntensity, 0f..1.0f, "${(coding.outlineIntensity * 100).roundToInt()}%") {
                                onChange(coding.copy(outlineIntensity = it))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White else Color(0xFF191F2B))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF0A0C12) else Color(0xFFC2CCDF),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun CodingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = Color(0xFFC2CCDF), fontSize = 10.sp)
            Text(display, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFF38BDF8),
                inactiveTrackColor = Color(0xFF252C3D),
            ),
            modifier = Modifier.height(26.dp),
        )
    }
}
