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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

private val GayaCardBg = Color(0xFF15161A)
private val GayaTileBg = Color(0xFF1B1D23)
private val GayaBorder = Color(0x1EFFFFFF)
private val GayaMuted = Color(0x94FFFFFF)
private val GayaAccent = Color(0xFF38BDF8)

private val GayaColorPalette = listOf(
    0xFFFFFFFF.toInt(),
    0xFF000000.toInt(),
    0xFF040C14.toInt(),
    0xFF0B1F2E.toInt(),
    0xFF38BDF8.toInt(),
    0xFF22D3EE.toInt(),
    0xFF60A5FA.toInt(),
    0xFFA855F7.toInt(),
    0xFFF472B6.toInt(),
    0xFFFB7185.toInt(),
    0xFFFBBF24.toInt(),
    0xFF34D399.toInt(),
)

/**
 * Full-manual "GAYA" Studio panel inside Music to Video.
 * Replaces the locked "TEMPLATE / PRESET VIDEO" card with:
 * - "+ Buat Baru" (build from scratch), "Manual Klasik" (legacy Bunga/Kaset/Apple), and 8 editable Presets
 * - 4 Studio tabs: Layer, Edit, Timeline, and Rasio
 */
@Composable
fun GayaStudioPanel(
    config: MusicVideoConfig,
    clipDurSec: Float,
    previewPosMs: Long,
    onConfigChange: (MusicVideoConfig) -> Unit,
    onPickBackgroundPhoto: (layerId: String) -> Unit,
    onPickBackgroundVideo: (layerId: String) -> Unit,
    onPickOverlayMedia: (layerId: String, mediaKind: GayaMediaKind) -> Unit,
    onPickCustomFont: (layerId: String) -> Unit,
) {
    val project = config.gayaProject
    val presetScroll = rememberScrollState()
    var activeTab by remember { mutableIntStateOf(0) } // 0=Layer, 1=Edit, 2=Timeline, 3=Rasio
    var selectedLayerId by remember { mutableStateOf(project.layers.firstOrNull()?.id.orEmpty()) }
    var renameLayerId by remember { mutableStateOf<String?>(null) }
    var expandedFx by remember { mutableStateOf<CinematicFxType?>(null) }
    var selectedKeyframeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(project.layers) {
        if (project.layers.none { it.id == selectedLayerId }) {
            selectedLayerId = project.layers.firstOrNull()?.id.orEmpty()
        }
    }

    val selectedLayer = project.layers.firstOrNull { it.id == selectedLayerId }

    fun updateProject(transform: (GayaProject) -> GayaProject) {
        val updated = transform(config.gayaProject)
        onConfigChange(config.copy(gayaProject = updated))
    }

    StudioSectionCard("GAYA") {
        // Horizontal GAYA selector strip: + Buat Baru, Manual Klasik, Preset 1..8
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(presetScroll),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. "+ Buat Baru" (Create from scratch)
            val isScratch = project.enabled && config.videoTemplate == VideoTemplatePreset.CUSTOM
            GayaPresetThumbCard(
                badge = "BARU",
                title = "+ Buat Baru",
                topColor = Color(0xFF0E1726),
                midColor = Color(0xFF162742),
                botColor = Color(0xFF0A101C),
                accent = GayaAccent,
                selected = isScratch,
                onClick = {
                    val blank = GayaProject.blank(clipDurSec)
                    selectedLayerId = blank.layers.firstOrNull()?.id.orEmpty()
                    activeTab = 0
                    onConfigChange(
                        config.copy(
                            videoTemplate = VideoTemplatePreset.CUSTOM,
                            gayaProject = blank,
                        ),
                    )
                },
            )

            // 2. "Manual Klasik" (Bunga PNG / Kaset Bulat / Apple Playing)
            val isClassic = !project.enabled && config.videoTemplate == VideoTemplatePreset.CUSTOM
            GayaPresetThumbCard(
                badge = "Klasik",
                title = "Bunga / Apple",
                topColor = Color(0xFF181A22),
                midColor = Color(0xFF242733),
                botColor = Color(0xFF0D0E12),
                accent = Color.White,
                selected = isClassic,
                onClick = {
                    onConfigChange(
                        config.copy(
                            videoTemplate = VideoTemplatePreset.CUSTOM,
                            gayaProject = config.gayaProject.copy(enabled = false),
                        ),
                    )
                },
            )

            // 3. Presets 1..8 (Editable starting GAYA templates)
            VideoTemplatePreset.entries
                .filter { it != VideoTemplatePreset.CUSTOM }
                .forEach { tpl ->
                    val selected = project.enabled && config.videoTemplate == tpl
                    GayaPresetThumbCard(
                        badge = "Gaya ${tpl.number}",
                        title = tpl.label,
                        topColor = Color(tpl.thumbTop),
                        midColor = Color(tpl.thumbMid),
                        botColor = Color(tpl.thumbBot),
                        accent = Color(tpl.accentColor),
                        selected = selected,
                        onClick = {
                            val nextCfg = config.withVideoTemplate(tpl, clipDurSec)
                            selectedLayerId = nextCfg.gayaProject.layers.firstOrNull()?.id.orEmpty()
                            onConfigChange(nextCfg)
                        },
                    )
                }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = if (project.enabled) {
                "Mode Editor GAYA aktif (${project.name}) · Semua background, overlay, teks, efek & timeline dapat diedit manual."
            } else {
                "Mode Klasik aktif (Bunga PNG / Kaset Bulat / Apple Playing). Pilih '+ Buat Baru' atau salah satu Gaya untuk editor multi-layer penuh."
            },
            color = GayaMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )

        if (project.enabled) {
            Spacer(Modifier.height(12.dp))

            // 4 Studio Tabs: Layer, Edit, Timeline, Rasio
            val tabs = listOf("Layer (${project.layers.size})", "Edit", "Timeline", "Rasio")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E0F12))
                    .border(1.dp, GayaBorder, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) Color.White else Color.Transparent)
                            .clickable { activeTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color(0xFF0E0F12) else Color(0xCCFFFFFF),
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when (activeTab) {
                0 -> GayaLayersTab(
                    project = project,
                    selectedLayerId = selectedLayerId,
                    clipDurSec = clipDurSec,
                    onSelectLayer = { id ->
                        selectedLayerId = id
                    },
                    onOpenEdit = { id ->
                        selectedLayerId = id
                        activeTab = 1
                    },
                    onAddLayer = { newLayer ->
                        updateProject { p -> p.copy(layers = p.layers + newLayer) }
                        selectedLayerId = newLayer.id
                        activeTab = 1
                    },
                    onToggleVisible = { id ->
                        updateProject { p -> p.updateLayer(id) { it.copy(visible = !it.visible) } }
                    },
                    onToggleLock = { id ->
                        updateProject { p -> p.updateLayer(id) { it.copy(locked = !it.locked) } }
                    },
                    onMoveLayer = { id, delta ->
                        updateProject { p -> p.moveLayer(id, delta) }
                    },
                    onDuplicateLayer = { id ->
                        updateProject { p -> p.duplicateLayer(id) }
                    },
                    onRenameLayer = { id ->
                        renameLayerId = id
                    },
                    onDeleteLayer = { id ->
                        updateProject { p -> p.removeLayer(id) }
                    },
                )

                1 -> {
                    if (selectedLayer == null) {
                        Text("Pilih layer di tab Layer untuk mengedit.", color = GayaMuted, fontSize = 12.sp)
                    } else {
                        GayaLayerEditorTab(
                            layer = selectedLayer,
                            expandedFx = expandedFx,
                            onExpandFx = { expandedFx = if (expandedFx == it) null else it },
                            onUpdateLayer = { updated ->
                                if (!selectedLayer.locked) {
                                    updateProject { p -> p.updateLayer(selectedLayer.id) { updated } }
                                }
                            },
                            onPickBackgroundPhoto = { onPickBackgroundPhoto(selectedLayer.id) },
                            onPickBackgroundVideo = { onPickBackgroundVideo(selectedLayer.id) },
                            onPickOverlayMedia = { kind -> onPickOverlayMedia(selectedLayer.id, kind) },
                            onPickCustomFont = { onPickCustomFont(selectedLayer.id) },
                        )
                    }
                }

                2 -> GayaTimelineTab(
                    project = project,
                    selectedLayer = selectedLayer,
                    clipDurSec = clipDurSec,
                    previewPosMs = previewPosMs,
                    selectedKeyframeId = selectedKeyframeId,
                    onSelectLayer = { selectedLayerId = it },
                    onSelectKeyframe = { selectedKeyframeId = it },
                    onUpdateLayer = { layerId, transform ->
                        updateProject { p -> p.updateLayer(layerId, transform) }
                    },
                )

                3 -> GayaAspectRatioTab(
                    project = project,
                    quality = config.exportQuality,
                    onSelectRatio = { ratio ->
                        updateProject { p -> p.copy(aspectRatio = ratio) }
                    },
                )
            }
        }
    }

    // Rename layer dialog
    val targetRename = project.layers.firstOrNull { it.id == renameLayerId }
    if (targetRename != null) {
        var draftName by remember(targetRename.id) { mutableStateOf(targetRename.name) }
        Dialog(onDismissRequest = { renameLayerId = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF181A20))
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Ubah Nama Layer", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E0F12))
                        .border(1.dp, GayaBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    BasicTextField(
                        value = draftName,
                        onValueChange = { draftName = it.take(36) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton("Batal", false, Modifier.weight(1f)) { renameLayerId = null }
                    StudioPillButton("Simpan", true, Modifier.weight(1f)) {
                        val trimmed = draftName.trim()
                        if (trimmed.isNotEmpty()) {
                            updateProject { p -> p.updateLayer(targetRename.id) { it.copy(name = trimmed) } }
                        }
                        renameLayerId = null
                    }
                }
            }
        }
    }
}

@Composable
private fun GayaPresetThumbCard(
    badge: String,
    title: String,
    topColor: Color,
    midColor: Color,
    botColor: Color,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF121316))
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) Color.White else Color(0x22FFFFFF),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable { onClick() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(Brush.linearGradient(listOf(topColor, midColor, botColor))),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), Color.Transparent))),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) Color.White else Color(0x70000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badge,
                    color = if (selected) Color(0xFF0E0F12) else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = title,
            color = if (selected) Color.White else Color(0xDDFFFFFF),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun GayaLayersTab(
    project: GayaProject,
    selectedLayerId: String,
    clipDurSec: Float,
    onSelectLayer: (String) -> Unit,
    onOpenEdit: (String) -> Unit,
    onAddLayer: (GayaLayer) -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveLayer: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onRenameLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
) {
    val dur = clipDurSec.coerceAtLeast(10f)
    val addScroll = rememberScrollState()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("TAMBAH LAYER", color = GayaMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(addScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GayaActionChip("+ Foto Overlay", Icons.Rounded.Image) {
                onAddLayer(
                    GayaLayer(
                        id = GayaProject.newId("img"),
                        name = "Overlay Foto",
                        kind = GayaLayerKind.IMAGE_OVERLAY,
                        startSec = 0f,
                        endSec = dur,
                        overlay = GayaOverlayConfig(mediaKind = GayaMediaKind.IMAGE, posX = 0.5f, posY = 0.5f),
                    ),
                )
            }
            GayaActionChip("+ Video Overlay", Icons.Rounded.Movie) {
                onAddLayer(
                    GayaLayer(
                        id = GayaProject.newId("vid"),
                        name = "Overlay Video",
                        kind = GayaLayerKind.VIDEO_OVERLAY,
                        startSec = 0f,
                        endSec = dur,
                        overlay = GayaOverlayConfig(mediaKind = GayaMediaKind.VIDEO, posX = 0.5f, posY = 0.5f),
                    ),
                )
            }
            GayaActionChip("+ Teks", Icons.Rounded.Add) {
                onAddLayer(
                    GayaLayer(
                        id = GayaProject.newId("txt"),
                        name = "Teks Kustom",
                        kind = GayaLayerKind.EXTRA_TEXT,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            customText = "Teks Kustom",
                            posX = 0.5f,
                            posY = 0.25f,
                            align = CardAlign.CENTER,
                            sizeNorm = 0.045f,
                            animation = GayaAnimation.FADE,
                        ),
                    ),
                )
            }
            GayaActionChip("+ Efek Sinematik", Icons.Rounded.AutoAwesome) {
                onAddLayer(
                    GayaLayer(
                        id = GayaProject.newId("fx"),
                        name = "Efek Sinematik",
                        kind = GayaLayerKind.CINEMATIC_FX,
                        startSec = 0f,
                        endSec = dur,
                        cinematicFx = GayaCinematicFxConfig(),
                    ),
                )
            }
            GayaActionChip("+ Cahaya", Icons.Rounded.AutoAwesome) {
                onAddLayer(
                    GayaLayer(
                        id = GayaProject.newId("light"),
                        name = "Cahaya Sinematik",
                        kind = GayaLayerKind.LIGHTING,
                        startSec = 0f,
                        endSec = dur,
                        cinematicFx = GayaCinematicFxConfig(
                            GayaCinematicFxConfig.defaultFxMap(
                                CinematicFxItem(CinematicFxType.CINEMATIC_LIGHTING, enabled = true, intensity = 0.60f),
                                CinematicFxItem(CinematicFxType.LIGHT_RAYS, enabled = true, intensity = 0.45f),
                            ),
                        ),
                    ),
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        Text("URUTAN LAYER (ATAS = DEPAN)", color = GayaMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)

        // Display highest Z-order first (reversed)
        val topDown = project.layers.asReversed()
        topDown.forEach { layer ->
            val origIdx = project.layers.indexOfFirst { it.id == layer.id }
            val isSelected = layer.id == selectedLayerId
            val isPrimaryBg = layer.kind == GayaLayerKind.BACKGROUND && project.layers.count { it.kind == GayaLayerKind.BACKGROUND } <= 1

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) Color(0xFF222734) else GayaTileBg)
                    .border(
                        width = if (isSelected) 1.4.dp else 1.dp,
                        color = if (isSelected) GayaAccent else GayaBorder,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelectLayer(layer.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = layer.name,
                            color = if (layer.visible) Color.White else Color(0x66FFFFFF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${layer.kind.label} · ${layer.startSec.roundToInt()}d–${layer.endSec.roundToInt()}d" +
                                if (layer.locked) " · Terkunci" else "",
                            color = GayaMuted,
                            fontSize = 10.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) Color.White else Color(0xFF2A2E3A))
                            .clickable { onOpenEdit(layer.id) }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            "Edit",
                            color = if (isSelected) Color(0xFF0E0F12) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Layer action bar: Visibility, Lock, Up/Down (Z-order), Rename, Duplicate, Delete
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GayaTinyIconBtn(
                        icon = if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        active = layer.visible,
                        onClick = { onToggleVisible(layer.id) },
                    )
                    GayaTinyIconBtn(
                        icon = if (layer.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        active = layer.locked,
                        onClick = { onToggleLock(layer.id) },
                    )
                    GayaTinyIconBtn(
                        icon = Icons.Rounded.ArrowUpward,
                        active = origIdx < project.layers.lastIndex,
                        onClick = { onMoveLayer(layer.id, +1) },
                    )
                    GayaTinyIconBtn(
                        icon = Icons.Rounded.ArrowDownward,
                        active = origIdx > 0,
                        onClick = { onMoveLayer(layer.id, -1) },
                    )
                    GayaTinyIconBtn(
                        icon = Icons.Rounded.Edit,
                        active = true,
                        onClick = { onRenameLayer(layer.id) },
                    )
                    GayaTinyIconBtn(
                        icon = Icons.Rounded.ContentCopy,
                        active = true,
                        onClick = { onDuplicateLayer(layer.id) },
                    )
                    if (!isPrimaryBg) {
                        GayaTinyIconBtn(
                            icon = Icons.Rounded.Delete,
                            active = true,
                            tint = Color(0xFFF87171),
                            onClick = { onDeleteLayer(layer.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GayaLayerEditorTab(
    layer: GayaLayer,
    expandedFx: CinematicFxType?,
    onExpandFx: (CinematicFxType) -> Unit,
    onUpdateLayer: (GayaLayer) -> Unit,
    onPickBackgroundPhoto: () -> Unit,
    onPickBackgroundVideo: () -> Unit,
    onPickOverlayMedia: (GayaMediaKind) -> Unit,
    onPickCustomFont: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1D222E))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Mengedit: ${layer.name} (${layer.kind.label})",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (layer.locked) {
                Text("TERKUNCI", color = Color(0xFFFBBF24), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (layer.locked) {
            Text(
                "Buka kunci layer ini di tab Layer untuk mengubah pengaturannya.",
                color = GayaMuted,
                fontSize = 11.sp,
            )
            return
        }

        when (layer.kind) {
            GayaLayerKind.BACKGROUND -> {
                val bg = layer.background ?: GayaBackgroundConfig()
                fun updBg(fn: (GayaBackgroundConfig) -> GayaBackgroundConfig) {
                    onUpdateLayer(layer.copy(background = fn(bg)))
                }

                // Upload Foto / Video / Warna
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillButton("Upload Foto", bg.mediaKind == GayaMediaKind.IMAGE, Modifier.weight(1f)) {
                        onPickBackgroundPhoto()
                    }
                    StudioPillButton("Upload Video", bg.mediaKind == GayaMediaKind.VIDEO, Modifier.weight(1f)) {
                        onPickBackgroundVideo()
                    }
                    StudioPillButton("Gradasi", bg.mediaKind == GayaMediaKind.NONE, Modifier.weight(0.8f)) {
                        updBg { it.copy(mediaKind = GayaMediaKind.NONE, mediaUri = null) }
                    }
                }

                if (bg.mediaKind == GayaMediaKind.NONE) {
                    GayaColorRow("Warna Atas", bg.colorTop) { c -> updBg { it.copy(colorTop = c) } }
                    GayaColorRow("Warna Bawah", bg.colorBot) { c -> updBg { it.copy(colorBot = c) } }
                }

                // Fill vs Fit crop
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton("Fill (Penuh)", bg.fillCrop, Modifier.weight(1f)) { updBg { it.copy(fillCrop = true) } }
                    StudioPillButton("Fit (Utuh)", !bg.fillCrop, Modifier.weight(1f)) { updBg { it.copy(fillCrop = false) } }
                }

                GayaSliderRow("Posisi X", bg.posX, 0f..1f, "${(bg.posX * 100).roundToInt()}%") { v -> updBg { it.copy(posX = v) } }
                GayaSliderRow("Posisi Y", bg.posY, 0f..1f, "${(bg.posY * 100).roundToInt()}%") { v -> updBg { it.copy(posY = v) } }
                GayaSliderRow("Zoom / Ukuran", bg.zoom, 0.5f..2.5f, "${(bg.zoom * 100).roundToInt()}%") { v -> updBg { it.copy(zoom = v) } }
                GayaSliderRow("Blur", bg.blur, 0f..1f, "${(bg.blur * 100).roundToInt()}%") { v -> updBg { it.copy(blur = v) } }
                GayaSliderRow("Brightness", bg.brightness, 0f..1f, "${((bg.brightness - 0.5f) * 200).roundToInt()}%") { v -> updBg { it.copy(brightness = v) } }
                GayaSliderRow("Contrast", bg.contrast, 0f..1f, "${((bg.contrast - 0.5f) * 200).roundToInt()}%") { v -> updBg { it.copy(contrast = v) } }
                GayaSliderRow("Saturation", bg.saturation, 0f..1f, "${(bg.saturation * 200).roundToInt()}%") { v -> updBg { it.copy(saturation = v) } }
                GayaSliderRow("Exposure", bg.exposure, 0f..1f, "${((bg.exposure - 0.5f) * 200).roundToInt()}%") { v -> updBg { it.copy(exposure = v) } }

                GayaEnumChipRow(
                    title = "Animasi Background",
                    items = listOf(GayaAnimation.NONE, GayaAnimation.KEN_BURNS, GayaAnimation.ZOOM_IN, GayaAnimation.ZOOM_OUT, GayaAnimation.FLOAT_WAVE),
                    selected = bg.animation,
                    labelOf = { it.label },
                    onSelect = { a -> updBg { it.copy(animation = a) } },
                )
            }

            GayaLayerKind.IMAGE_OVERLAY, GayaLayerKind.VIDEO_OVERLAY -> {
                val ov = layer.overlay ?: GayaOverlayConfig()
                fun updOv(fn: (GayaOverlayConfig) -> GayaOverlayConfig) {
                    onUpdateLayer(layer.copy(overlay = fn(ov)))
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton(
                        text = if (ov.mediaUri != null && ov.mediaKind == GayaMediaKind.IMAGE) "Ganti Foto" else "Upload Foto",
                        selected = ov.mediaKind == GayaMediaKind.IMAGE && ov.mediaUri != null,
                        modifier = Modifier.weight(1f),
                    ) { onPickOverlayMedia(GayaMediaKind.IMAGE) }

                    StudioPillButton(
                        text = if (ov.mediaUri != null && ov.mediaKind == GayaMediaKind.VIDEO) "Ganti Video" else "Upload Video",
                        selected = ov.mediaKind == GayaMediaKind.VIDEO && ov.mediaUri != null,
                        modifier = Modifier.weight(1f),
                    ) { onPickOverlayMedia(GayaMediaKind.VIDEO) }
                }

                GayaSliderRow("Posisi X", ov.posX, 0f..1f, "${(ov.posX * 100).roundToInt()}%") { v -> updOv { it.copy(posX = v) } }
                GayaSliderRow("Posisi Y", ov.posY, 0f..1f, "${(ov.posY * 100).roundToInt()}%") { v -> updOv { it.copy(posY = v) } }
                GayaSliderRow("Lebar", ov.widthFrac, 0.1f..1f, "${(ov.widthFrac * 100).roundToInt()}%") { v -> updOv { it.copy(widthFrac = v) } }
                GayaSliderRow("Tinggi", ov.heightFrac, 0.1f..1f, "${(ov.heightFrac * 100).roundToInt()}%") { v -> updOv { it.copy(heightFrac = v) } }
                GayaSliderRow("Skala", ov.scale, 0.2f..2.5f, "${(ov.scale * 100).roundToInt()}%") { v -> updOv { it.copy(scale = v) } }
                GayaSliderRow("Rotasi", ov.rotationDeg, -180f..180f, "${ov.rotationDeg.roundToInt()}°") { v -> updOv { it.copy(rotationDeg = v) } }
                GayaSliderRow("Opacity", ov.opacity, 0f..1f, "${(ov.opacity * 100).roundToInt()}%") { v -> updOv { it.copy(opacity = v) } }
                GayaSliderRow("Crop", ov.cropInset, 0f..0.4f, "${(ov.cropInset * 100).roundToInt()}%") { v -> updOv { it.copy(cropInset = v) } }
                GayaSliderRow("Blur", ov.blur, 0f..1f, "${(ov.blur * 100).roundToInt()}%") { v -> updOv { it.copy(blur = v) } }
                GayaSliderRow("Glow", ov.glow, 0f..1f, "${(ov.glow * 100).roundToInt()}%") { v -> updOv { it.copy(glow = v) } }
                GayaSliderRow("Bayangan", ov.shadow, 0f..1f, "${(ov.shadow * 100).roundToInt()}%") { v -> updOv { it.copy(shadow = v) } }

                GayaEnumChipRow(
                    title = "Blend Mode",
                    items = GayaBlendMode.entries,
                    selected = ov.blendMode,
                    labelOf = { it.label },
                    onSelect = { b -> updOv { it.copy(blendMode = b) } },
                )
                GayaEnumChipRow(
                    title = "Masking",
                    items = GayaMaskShape.entries,
                    selected = ov.maskShape,
                    labelOf = { it.label },
                    onSelect = { m -> updOv { it.copy(maskShape = m) } },
                )
            }

            GayaLayerKind.LYRICS, GayaLayerKind.ARTIST, GayaLayerKind.TITLE, GayaLayerKind.EXTRA_TEXT -> {
                val ts = layer.text ?: GayaTextStyle()
                fun updTs(fn: (GayaTextStyle) -> GayaTextStyle) {
                    onUpdateLayer(layer.copy(text = fn(ts)))
                }

                if (layer.kind == GayaLayerKind.EXTRA_TEXT) {
                    Text("ISI TEKS", color = GayaMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0E0F12))
                            .border(1.dp, GayaBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        BasicTextField(
                            value = ts.customText,
                            onValueChange = { s -> updTs { it.copy(customText = s) } },
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Font picker + custom TTF/OTF upload
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StudioPillButton(
                        text = if (ts.customFontUri != null) "Ganti Font (.ttf/.otf)" else "Upload Font (.ttf/.otf)",
                        selected = ts.customFontUri != null,
                        modifier = Modifier.weight(1f),
                    ) { onPickCustomFont() }
                    if (ts.customFontUri != null) {
                        GayaTinyIconBtn(Icons.Rounded.Refresh, active = true) {
                            updTs { it.copy(customFontUri = null) }
                        }
                    }
                }

                GayaEnumChipRow(
                    title = "Font Bawaan",
                    items = StudioFont.entries,
                    selected = ts.font,
                    labelOf = { it.label },
                    onSelect = { f -> updTs { it.copy(font = f, customFontUri = null) } },
                )

                // Bold + Alignment
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPillButton("Tebal", ts.bold, Modifier.weight(0.9f)) { updTs { it.copy(bold = !it.bold) } }
                    CardAlign.entries.forEach { al ->
                        StudioPillButton(al.label, ts.align == al, Modifier.weight(1f)) { updTs { it.copy(align = al) } }
                    }
                }

                if (layer.kind == GayaLayerKind.LYRICS) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioPillButton("Tanda Kutip \"", ts.showQuoteMark, Modifier.weight(1f)) {
                            updTs { it.copy(showQuoteMark = !it.showQuoteMark) }
                        }
                        StudioPillButton("Baris Berikutnya", ts.showNextLine, Modifier.weight(1f)) {
                            updTs { it.copy(showNextLine = !it.showNextLine) }
                        }
                    }
                }

                GayaColorRow("Warna Teks", ts.color) { c -> updTs { it.copy(color = c) } }
                GayaSliderRow("Ukuran", ts.sizeNorm, 0.018f..0.11f, "${(ts.sizeNorm * 1000).roundToInt()}") { v -> updTs { it.copy(sizeNorm = v) } }
                GayaSliderRow("Posisi X", ts.posX, 0f..1f, "${(ts.posX * 100).roundToInt()}%") { v -> updTs { it.copy(posX = v) } }
                GayaSliderRow("Posisi Y", ts.posY, 0f..1f, "${(ts.posY * 100).roundToInt()}%") { v -> updTs { it.copy(posY = v) } }
                GayaSliderRow("Lebar Maks", ts.maxWidthFrac, 0.2f..0.95f, "${(ts.maxWidthFrac * 100).roundToInt()}%") { v -> updTs { it.copy(maxWidthFrac = v) } }
                GayaSliderRow("Jarak Huruf", ts.letterSpacing, -0.05f..0.3f, "%.2f".format(ts.letterSpacing)) { v -> updTs { it.copy(letterSpacing = v) } }
                GayaSliderRow("Jarak Baris", ts.lineSpacing, 0.85f..2.0f, "%.2fx".format(ts.lineSpacing)) { v -> updTs { it.copy(lineSpacing = v) } }
                GayaSliderRow("Opacity", ts.opacity, 0f..1f, "${(ts.opacity * 100).roundToInt()}%") { v -> updTs { it.copy(opacity = v) } }
                GayaSliderRow("Bayangan", ts.shadow, 0f..1f, "${(ts.shadow * 100).roundToInt()}%") { v -> updTs { it.copy(shadow = v) } }
                GayaSliderRow("Outline / Stroke", ts.strokeWidth, 0f..1f, "${(ts.strokeWidth * 100).roundToInt()}%") { v -> updTs { it.copy(strokeWidth = v) } }
                if (ts.strokeWidth > 0.01f) {
                    GayaColorRow("Warna Stroke", ts.strokeColor) { c -> updTs { it.copy(strokeColor = c) } }
                }
                GayaSliderRow("Glow Teks", ts.glow, 0f..1f, "${(ts.glow * 100).roundToInt()}%") { v -> updTs { it.copy(glow = v) } }
                if (ts.glow > 0.01f) {
                    GayaColorRow("Warna Glow", ts.glowColor) { c -> updTs { it.copy(glowColor = c) } }
                }

                GayaEnumChipRow(
                    title = "Animasi Teks",
                    items = listOf(
                        GayaAnimation.TYPEWRITER_WORDS,
                        GayaAnimation.FADE,
                        GayaAnimation.SLIDE_UP,
                        GayaAnimation.FLOAT_WAVE,
                        GayaAnimation.NONE,
                    ),
                    selected = ts.animation,
                    labelOf = { it.label },
                    onSelect = { a -> updTs { it.copy(animation = a) } },
                )
                GayaSliderRow("Kecepatan Animasi", ts.animSpeed, 0.3f..2.5f, "%.1fx".format(ts.animSpeed)) { v -> updTs { it.copy(animSpeed = v) } }
            }

            GayaLayerKind.CINEMATIC_FX, GayaLayerKind.LIGHTING, GayaLayerKind.PARTICLES -> {
                val fxCfg = layer.cinematicFx ?: GayaCinematicFxConfig()
                fun updItem(item: CinematicFxItem) {
                    onUpdateLayer(layer.copy(cinematicFx = fxCfg.withItem(item)))
                }

                Text(
                    "Aktifkan & atur masing-masing dari 14 Efek Sinematik secara independen:",
                    color = GayaMuted,
                    fontSize = 11.sp,
                )

                CinematicFxType.entries.forEach { fxType ->
                    val item = fxCfg.get(fxType)
                    val isExp = expandedFx == fxType
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (item.enabled) Color(0xFF1D2330) else GayaTileBg)
                            .border(
                                1.dp,
                                if (item.enabled) GayaAccent.copy(alpha = 0.55f) else GayaBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExpandFx(fxType) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(fxType.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (item.enabled) "Aktif · Intensitas ${(item.intensity * 100).roundToInt()}%" else "Nonaktif · Ketuk untuk atur",
                                    color = GayaMuted,
                                    fontSize = 10.sp,
                                )
                            }
                            Switch(
                                checked = item.enabled,
                                onCheckedChange = { checked ->
                                    updItem(item.copy(enabled = checked))
                                    if (checked) onExpandFx(fxType)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0E0F12),
                                    checkedTrackColor = Color.White,
                                ),
                            )
                        }

                        if (isExp && item.enabled) {
                            Spacer(Modifier.height(6.dp))
                            GayaSliderRow("Intensitas", item.intensity, 0f..1f, "${(item.intensity * 100).roundToInt()}%") { v ->
                                updItem(item.copy(intensity = v))
                            }
                            GayaSliderRow("Ukuran", item.size, 0.1f..1f, "${(item.size * 100).roundToInt()}%") { v ->
                                updItem(item.copy(size = v))
                            }
                            GayaSliderRow("Posisi X", item.posX, 0f..1f, "${(item.posX * 100).roundToInt()}%") { v ->
                                updItem(item.copy(posX = v))
                            }
                            GayaSliderRow("Posisi Y", item.posY, 0f..1f, "${(item.posY * 100).roundToInt()}%") { v ->
                                updItem(item.copy(posY = v))
                            }
                            GayaColorRow("Warna Efek", item.color) { c ->
                                updItem(item.copy(color = c))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GayaTimelineTab(
    project: GayaProject,
    selectedLayer: GayaLayer?,
    clipDurSec: Float,
    previewPosMs: Long,
    selectedKeyframeId: String?,
    onSelectLayer: (String) -> Unit,
    onSelectKeyframe: (String?) -> Unit,
    onUpdateLayer: (String, (GayaLayer) -> GayaLayer) -> Unit,
) {
    val dur = clipDurSec.coerceAtLeast(5f)
    val playheadFrac = ((previewPosMs / 1000f) / dur).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "TIMELINE LAYER (0d – ${dur.roundToInt()}d · Playhead ${(previewPosMs / 1000f).let { "%.1fd".format(it) }})",
            color = GayaMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )

        // Visual timeline bars for all layers
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0E0F12))
                .border(1.dp, GayaBorder, RoundedCornerShape(12.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            project.layers.asReversed().forEach { lyr ->
                val isSel = lyr.id == selectedLayer?.id
                val startFrac = (lyr.startSec / dur).coerceIn(0f, 1f)
                val endFrac = (lyr.endSec / dur).coerceIn(startFrac, 1f)
                val barColor = when (lyr.kind) {
                    GayaLayerKind.BACKGROUND -> Color(0xFF3B82F6)
                    GayaLayerKind.IMAGE_OVERLAY, GayaLayerKind.VIDEO_OVERLAY -> Color(0xFFA855F7)
                    GayaLayerKind.LYRICS, GayaLayerKind.ARTIST, GayaLayerKind.TITLE, GayaLayerKind.EXTRA_TEXT -> Color(0xFF10B981)
                    else -> Color(0xFFF59E0B)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color(0xFF1F2533) else Color(0xFF15171D))
                        .clickable { onSelectLayer(lyr.id) }
                        .padding(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(lyr.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${lyr.startSec.roundToInt()}d–${lyr.endSec.roundToInt()}d · ${lyr.keyframes.size} KF", color = GayaMuted, fontSize = 9.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0x22FFFFFF)),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            if (startFrac > 0.001f) Spacer(Modifier.weight(startFrac))
                            Box(
                                modifier = Modifier
                                    .weight((endFrac - startFrac).coerceAtLeast(0.04f))
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (lyr.visible) barColor else barColor.copy(alpha = 0.35f)),
                            )
                            val rem = (1f - endFrac).coerceAtLeast(0f)
                            if (rem > 0.001f) Spacer(Modifier.weight(rem))
                        }
                        // Playhead indicator
                        Row(Modifier.fillMaxWidth()) {
                            if (playheadFrac > 0.005f) Spacer(Modifier.weight(playheadFrac))
                            Box(Modifier.width(2.dp).height(10.dp).background(Color.White))
                            val pRem = (1f - playheadFrac).coerceAtLeast(0.005f)
                            Spacer(Modifier.weight(pRem))
                        }
                    }
                }
            }
        }

        if (selectedLayer != null) {
            Text("WAKTU & TRANSISI: ${selectedLayer.name}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            GayaSliderRow(
                label = "Waktu Mulai",
                value = selectedLayer.startSec.coerceIn(0f, dur),
                range = 0f..dur,
                display = "%.1f dtk".format(selectedLayer.startSec),
            ) { v ->
                onUpdateLayer(selectedLayer.id) { l ->
                    val s = v.coerceAtMost(l.endSec - 0.5f).coerceAtLeast(0f)
                    l.copy(startSec = s)
                }
            }
            GayaSliderRow(
                label = "Waktu Selesai",
                value = selectedLayer.endSec.coerceIn(0f, dur),
                range = 0f..dur,
                display = "%.1f dtk".format(selectedLayer.endSec),
            ) { v ->
                onUpdateLayer(selectedLayer.id) { l ->
                    val e = v.coerceAtLeast(l.startSec + 0.5f).coerceAtMost(dur)
                    l.copy(endSec = e)
                }
            }
            GayaSliderRow(
                label = "Durasi Transisi",
                value = selectedLayer.animDurationSec,
                range = 0.1f..3.0f,
                display = "%.1f dtk".format(selectedLayer.animDurationSec),
            ) { v ->
                onUpdateLayer(selectedLayer.id) { it.copy(animDurationSec = v) }
            }

            GayaEnumChipRow(
                title = "Animasi Masuk",
                items = listOf(GayaAnimation.NONE, GayaAnimation.FADE, GayaAnimation.SLIDE_UP, GayaAnimation.SLIDE_DOWN, GayaAnimation.ZOOM_IN),
                selected = selectedLayer.animIn,
                labelOf = { it.label },
                onSelect = { a -> onUpdateLayer(selectedLayer.id) { it.copy(animIn = a) } },
            )
            GayaEnumChipRow(
                title = "Animasi Keluar",
                items = listOf(GayaAnimation.NONE, GayaAnimation.FADE, GayaAnimation.SLIDE_DOWN, GayaAnimation.ZOOM_OUT),
                selected = selectedLayer.animOut,
                labelOf = { it.label },
                onSelect = { a -> onUpdateLayer(selectedLayer.id) { it.copy(animOut = a) } },
            )

            // Keyframe Editor
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("KEYFRAME (${selectedLayer.keyframes.size})", color = GayaMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                GayaActionChip("+ Keyframe @ %.1fd".format(previewPosMs / 1000f), Icons.Rounded.Add) {
                    val tSec = (previewPosMs / 1000f).coerceIn(0f, dur)
                    val curX = selectedLayer.overlay?.posX ?: selectedLayer.text?.posX ?: selectedLayer.background?.posX ?: 0.5f
                    val curY = selectedLayer.overlay?.posY ?: selectedLayer.text?.posY ?: selectedLayer.background?.posY ?: 0.5f
                    val curScale = selectedLayer.overlay?.scale ?: selectedLayer.background?.zoom ?: 1f
                    val curOp = selectedLayer.overlay?.opacity ?: selectedLayer.text?.opacity ?: 1f
                    val curRot = selectedLayer.overlay?.rotationDeg ?: 0f
                    val kf = GayaKeyframe(
                        id = GayaProject.newId("kf"),
                        timeSec = tSec,
                        posX = curX,
                        posY = curY,
                        scale = curScale,
                        opacity = curOp,
                        rotationDeg = curRot,
                    )
                    onUpdateLayer(selectedLayer.id) { l ->
                        l.copy(keyframes = (l.keyframes + kf).sortedBy { it.timeSec })
                    }
                    onSelectKeyframe(kf.id)
                }
            }

            if (selectedLayer.keyframes.isNotEmpty()) {
                val kfScroll = rememberScrollState()
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(kfScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selectedLayer.keyframes.forEach { kf ->
                        val selKf = kf.id == selectedKeyframeId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selKf) Color.White else GayaTileBg)
                                .border(1.dp, if (selKf) Color.White else GayaBorder, RoundedCornerShape(8.dp))
                                .clickable { onSelectKeyframe(kf.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "%.1fd".format(kf.timeSec),
                                color = if (selKf) Color(0xFF0E0F12) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Hapus Keyframe",
                                tint = if (selKf) Color(0xFF0E0F12) else Color(0xFFF87171),
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        onUpdateLayer(selectedLayer.id) { l ->
                                            l.copy(keyframes = l.keyframes.filterNot { it.id == kf.id })
                                        }
                                        if (selKf) onSelectKeyframe(null)
                                    },
                            )
                        }
                    }
                }

                val activeKf = selectedLayer.keyframes.firstOrNull { it.id == selectedKeyframeId }
                if (activeKf != null) {
                    fun updKf(fn: (GayaKeyframe) -> GayaKeyframe) {
                        onUpdateLayer(selectedLayer.id) { l ->
                            l.copy(keyframes = l.keyframes.map { if (it.id == activeKf.id) fn(it) else it })
                        }
                    }
                    GayaSliderRow("KF Posisi X", activeKf.posX, 0f..1f, "${(activeKf.posX * 100).roundToInt()}%") { v -> updKf { it.copy(posX = v) } }
                    GayaSliderRow("KF Posisi Y", activeKf.posY, 0f..1f, "${(activeKf.posY * 100).roundToInt()}%") { v -> updKf { it.copy(posY = v) } }
                    GayaSliderRow("KF Skala", activeKf.scale, 0.2f..2.5f, "${(activeKf.scale * 100).roundToInt()}%") { v -> updKf { it.copy(scale = v) } }
                    GayaSliderRow("KF Opacity", activeKf.opacity, 0f..1f, "${(activeKf.opacity * 100).roundToInt()}%") { v -> updKf { it.copy(opacity = v) } }
                    GayaSliderRow("KF Rotasi", activeKf.rotationDeg, -180f..180f, "${activeKf.rotationDeg.roundToInt()}°") { v -> updKf { it.copy(rotationDeg = v) } }
                }
            }
        }
    }
}

@Composable
private fun GayaAspectRatioTab(
    project: GayaProject,
    quality: VideoExportQuality,
    onSelectRatio: (GayaAspectRatio) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("RASIO ASPEK VIDEO (PREVIEW & EKSPOR 100% SAMA)", color = GayaMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GayaAspectRatio.entries.forEach { ratio ->
                val sel = project.aspectRatio == ratio
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Color.White else GayaTileBg)
                        .border(1.dp, if (sel) Color.White else GayaBorder, RoundedCornerShape(12.dp))
                        .clickable { onSelectRatio(ratio) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        ratio.label,
                        color = if (sel) Color(0xFF0E0F12) else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${ratio.widthFor(quality)}×${ratio.heightFor(quality)}",
                        color = if (sel) Color(0x990E0F12) else GayaMuted,
                        fontSize = 9.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun GayaActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF222632))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GayaTinyIconBtn(
    icon: ImageVector,
    active: Boolean,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF14161C))
            .border(1.dp, GayaBorder, RoundedCornerShape(8.dp))
            .clickable(enabled = active) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) tint else Color(0x40FFFFFF),
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun GayaSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xCCFFFFFF), fontSize = 11.sp)
            Text(display, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(28.dp),
        )
    }
}

@Composable
private fun GayaColorRow(
    title: String,
    selectedColor: Int,
    onSelect: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Color(0xCCFFFFFF), fontSize = 11.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            GayaColorPalette.forEach { argb ->
                val sel = selectedColor == argb
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (sel) 2.5.dp else 1.dp,
                            color = if (sel) GayaAccent else Color(0x55FFFFFF),
                            shape = CircleShape,
                        )
                        .clickable { onSelect(argb) },
                )
            }
        }
    }
}

@Composable
private fun <T> GayaEnumChipRow(
    title: String,
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val scroll = rememberScrollState()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Color(0xCCFFFFFF), fontSize = 11.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { item ->
                val sel = item == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) Color.White else GayaTileBg)
                        .border(1.dp, if (sel) Color.White else GayaBorder, RoundedCornerShape(9.dp))
                        .clickable { onSelect(item) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = labelOf(item),
                        color = if (sel) Color(0xFF0E0F12) else Color(0xDDFFFFFF),
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
