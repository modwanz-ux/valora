package com.valora.music.feature.island

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.valora.music.R
import com.valora.music.core.feature.SettingsGroup
import com.valora.music.core.feature.SettingsPage
import com.valora.music.core.feature.SettingsScope
import com.valora.music.core.settings.Pref
import com.valora.music.core.settings.Prefs
import com.valora.music.feature.lockscreen.OverlayPermission
import com.valora.music.graph
import com.valora.music.ui.components.AuSheet
import com.valora.music.ui.components.AuSlider
import com.valora.music.ui.components.AuSwitch
import com.valora.music.ui.icons.AuIcons
import com.valora.music.ui.settings.ActionRow
import com.valora.music.ui.settings.ChoiceDialog
import com.valora.music.ui.theme.Au
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The "Dynamic Island & widget" settings page: pinned live preview + visual style cards + presets + drill-down sheets. */
object IslandSettings {
    const val PAGE_ID = "island"

    fun page(): SettingsPage =
        SettingsPage(
            id = PAGE_ID,
            group = SettingsGroup.ISLAND,
            title = R.string.settings_part_island,
            icon = IslandIcon,
            order = 40,
            entries =
                com.valora.music.core.feature.settingsEntries {
                    group(R.string.island_title) {
                        row(R.string.island_show, R.string.island_show_sub)
                        row(R.string.island_permission)
                    }
                    group(R.string.island_group_look) {
                        row(R.string.island_style)
                        row(R.string.island_glow, R.string.island_glow_sub)
                    }
                    group(R.string.island_group_pill) { row(R.string.island_content) }
                    group(R.string.island_group_card) { row(R.string.island_layout) }
                    group(R.string.island_group_position) {
                        row(R.string.island_place, R.string.island_place_sub)
                        row(R.string.island_fit_front_camera, R.string.island_fit_front_camera_sub)
                    }
                    group(null) { row(R.string.island_reset_all, R.string.island_reset_all_sub) }
                    group(R.string.settings_sec_widget) { row(R.string.settings_widget_add) }
                },
        ) { scope -> Page(scope) }

    private val IslandIcon =
        ImageVector.Builder("island", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = androidx.compose.ui.graphics.SolidColor(Color.Black), strokeLineWidth = 1.9f) {
                moveTo(7.5f, 9f)
                horizontalLineTo(16.5f)
                arcToRelative(3f, 3f, 0f, false, true, 0f, 6f)
                horizontalLineTo(7.5f)
                arcToRelative(3f, 3f, 0f, false, true, 0f, -6f)
                close()
            }
        }.build()
}

private enum class IslandPreset(val label: String) {
    MALAM("Malam"),
    SIANG("Siang"),
    EMBUN("Embun"),
    KRISTAL("Kristal"),
    SENJA("Senja"),
}

private enum class AturSheet {
    WARNA_CAHAYA,
    KAPSUL,
    KARTU,
    SAMPUL,
    LETAK_UKURAN,
    SENTUHAN,
}

private fun presetConfig(p: IslandPreset, base: IslandConfig): IslandConfig {
    val d = IslandConfig()
    val reset =
        base.copy(
            style = d.style, opacity = d.opacity, glow = d.glow, glowIntensity = d.glowIntensity, glowTint = d.glowTint, eqTint = d.eqTint,
            equalizer = d.equalizer, customTop = d.customTop, customBottom = d.customBottom, textColor = d.textColor, accentColor = d.accentColor,
            borderWidth = d.borderWidth, borderColor = d.borderColor, coverBlur = d.coverBlur, shine = d.shine,
        )
    return when (p) {
        IslandPreset.MALAM -> reset
        IslandPreset.SIANG -> reset.copy(style = IslandStyle.LIGHT, glow = false, glowIntensity = 20f, eqTint = EqColor.COVER)
        IslandPreset.EMBUN -> reset.copy(style = IslandStyle.GLASS, glowIntensity = 38f, glowTint = GlowColor.WHITE, eqTint = EqColor.WHITE, opacity = 94f)
        IslandPreset.KRISTAL -> reset.copy(style = IslandStyle.LIQUID, glow = false, glowIntensity = 45f, glowTint = GlowColor.COVER, eqTint = EqColor.WHITE, coverBlur = 70f, shine = 88f)
        IslandPreset.SENJA ->
            reset.copy(
                style = IslandStyle.CUSTOM,
                customTop = 0xFF2B1C2E.toInt(),
                customBottom = 0xFF12101B.toInt(),
                accentColor = 0xFFFF9F43.toInt(),
                borderWidth = 1f,
                borderColor = 0xFFFF9F43.toInt(),
                glow = true,
                glowIntensity = 75f,
                glowTint = GlowColor.ACCENT,
                equalizer = EqStyle.WAVE,
                shine = 45f,
            )
    }
}

private suspend fun applyPreset(prefs: Prefs, c: IslandConfig) {
    prefs.set(IslandPrefs.Style, c.style)
    prefs.set(IslandPrefs.Opacity, c.opacity)
    prefs.set(IslandPrefs.Glow, c.glow)
    prefs.set(IslandPrefs.GlowIntensity, c.glowIntensity)
    prefs.set(IslandPrefs.GlowTint, c.glowTint)
    prefs.set(IslandPrefs.EqTint, c.eqTint)
    prefs.set(IslandPrefs.Equalizer, c.equalizer)
    prefs.set(IslandPrefs.CustomTop, c.customTop)
    prefs.set(IslandPrefs.CustomBottom, c.customBottom)
    prefs.set(IslandPrefs.TextColor, c.textColor)
    prefs.set(IslandPrefs.AccentColor, c.accentColor)
    prefs.set(IslandPrefs.BorderWidth, c.borderWidth)
    prefs.set(IslandPrefs.BorderColor, c.borderColor)
    prefs.set(IslandPrefs.CoverBlur, c.coverBlur)
    prefs.set(IslandPrefs.Shine, c.shine)
}

@Composable
private fun rememberConfig(prefs: Prefs): IslandConfig {
    val snap by prefs.snapshot.collectAsState()
    return remember(snap) { IslandConfig.read(prefs) }
}

private val CardBg = Color(0xFF14161A)
private val CardBorder = Color(0x14FFFFFF)
private val IconBadgeBg = Color(0xFF22252C)
private val DividerHairline = Color(0x10FFFFFF)
private val TileBg = Color(0xFF0B0D11)
private val TileBorderIdle = Color(0x1EFFFFFF)

@Composable
private fun Page(scope: SettingsScope) {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val saved = rememberConfig(prefs)
    var draft by remember { mutableStateOf<IslandConfig?>(null) }
    val cfg = draft ?: saved
    val h = scope.highlight
    val co = rememberCoroutineScope()
    var granted by remember { mutableStateOf(OverlayPermission.granted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = OverlayPermission.granted(context) }

    var previewOpen by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Pair<Pref<Int>, Boolean>?>(null) }
    var placing by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<AturSheet?>(null) }
    var showPremiumSheet by remember { mutableStateOf(false) }
    var inKapsulPage by remember { mutableStateOf(false) }

    BackHandler(enabled = inKapsulPage) { inKapsulPage = false }

    val scrollState = rememberScrollState()

    fun <T> put(p: Pref<T>, v: T) = prefs.put(p, v)

    if (inKapsulPage) {
        KapsulSubPage(
            cfg = cfg,
            prefs = prefs,
            bottomPadding = scope.screen.bottomPadding,
            onDraft = { draft = it },
            onBack = { inKapsulPage = false },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        // 1. PINNED LIVE PREVIEW STAGE (stays visible while scrolling controls below)
        PinnedIslandPreview(
            cfg = cfg,
            open = previewOpen,
            onToggleOpen = { previewOpen = !previewOpen },
            showHint = scrollState.value < 24 && !previewOpen,
        )

        // 2. SCROLLABLE SETTINGS CONTENT
        Column(
            modifier =
                Modifier.weight(1f)
                    .verticalScroll(scrollState)
                    .padding(scope.screen.bottomPadding)
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            // Card 1: Master Toggle + Android Overlay Permission
            MatteCard {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable {
                                val next = !cfg.enabled
                                put(IslandPrefs.Enabled, next)
                                if (next && !OverlayPermission.granted(context)) OverlayPermission.open(context)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(AuIcons.Phone)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Dynamic Island",
                            style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                            color = Au.colors.text,
                        )
                        Text(
                            text = "Lagu tampil di atas aplikasi lain",
                            style = Au.type.small.copy(fontSize = 12.sp),
                            color = Au.colors.muted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    AuSwitch(
                        checked = cfg.enabled,
                        onCheckedChange = { on ->
                            put(IslandPrefs.Enabled, on)
                            if (on && !OverlayPermission.granted(context)) OverlayPermission.open(context)
                        },
                    )
                }

                HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable { OverlayPermission.open(context) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(AuIcons.Security)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Izin Android",
                        style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = Au.colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (granted) "Diberikan" else "Belum diizinkan",
                        style = Au.type.small.copy(fontSize = 13.sp),
                        color = if (granted) Au.colors.muted else Color(0xFFFF6B6B),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = AuIcons.ChevronRight,
                        contentDescription = null,
                        tint = Au.colors.muted.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Section 2: Gaya (Polos / Kaca / Warna)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Gaya")
                MatteCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Polos
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SubGroupLabel("Polos")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StyleChoiceTile(
                                    label = "Hitam",
                                    style = IslandStyle.CLASSIC,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.CLASSIC,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.CLASSIC)
                                }

                                StyleChoiceTile(
                                    label = "Putih",
                                    style = IslandStyle.LIGHT,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.LIGHT,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.LIGHT)
                                }

                                StyleChoiceTile(
                                    label = "Otomatis",
                                    style = IslandStyle.AUTO,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.AUTO,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.AUTO)
                                }
                            }
                        }

                        // Kaca
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SubGroupLabel("Kaca")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StyleChoiceTile(
                                    label = "Buram",
                                    style = IslandStyle.GLASS,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.GLASS,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.GLASS)
                                }

                                StyleChoiceTile(
                                    label = "Bening",
                                    style = IslandStyle.LIQUID,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.LIQUID,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.LIQUID)
                                }

                                Spacer(Modifier.weight(1f))
                            }
                        }

                        // Warna
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SubGroupLabel("Warna")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StyleChoiceTile(
                                    label = "Sampul",
                                    style = IslandStyle.COVER,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.COVER,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.COVER)
                                }

                                StyleChoiceTile(
                                    label = "Gradasi",
                                    style = IslandStyle.CUSTOM,
                                    selected = cfg.premiumTheme == IslandPremiumTheme.NONE && cfg.style == IslandStyle.CUSTOM,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    put(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    put(IslandPrefs.Style, IslandStyle.CUSTOM)
                                }

                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Section 2B: Gaya Premium (25 Gaya dalam 5 Kategori)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Gaya Premium · 25 Tema")
                MatteCard {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { showPremiumSheet = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Sparkles)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (cfg.premiumTheme != IslandPremiumTheme.NONE) cfg.premiumTheme.label else "Koleksi Gaya Premium",
                                style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                color = Au.colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text =
                                    if (cfg.premiumTheme != IslandPremiumTheme.NONE) {
                                        "${cfg.premiumTheme.category.title} · Ketuk untuk ganti"
                                    } else {
                                        "25 gaya eksklusif dalam 5 kategori"
                                    },
                                style = Au.type.small.copy(fontSize = 12.sp),
                                color = Au.colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (cfg.premiumTheme != IslandPremiumTheme.NONE) {
                            Spacer(Modifier.width(8.dp))
                            PremiumPillThumbnail(theme = cfg.premiumTheme, compact = true)
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = AuIcons.ChevronRight,
                            contentDescription = null,
                            tint = Au.colors.muted.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Section 3: Siap pakai (5 visual presets)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Siap pakai")
                MatteCard {
                    val activePreset =
                        if (cfg.premiumTheme == IslandPremiumTheme.NONE) {
                            IslandPreset.entries.firstOrNull { presetConfig(it, cfg) == cfg }
                        } else {
                            null
                        }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (preset in IslandPreset.entries) {
                            PresetVisualTile(
                                preset = preset,
                                selected = preset == activePreset,
                                modifier = Modifier.weight(1f),
                            ) {
                                co.launch {
                                    prefs.set(IslandPrefs.PremiumTheme, IslandPremiumTheme.NONE)
                                    applyPreset(prefs, presetConfig(preset, IslandConfig.read(prefs)))
                                }
                            }
                        }
                    }
                }
            }

            // Section 4: Atur (6 compact drill-down rows)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Atur")
                MatteCard {
                    AturRow(
                        icon = AuIcons.Palette,
                        title = "Warna dan cahaya",
                        value = null,
                        onClick = { activeSheet = AturSheet.WARNA_CAHAYA },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    AturRow(
                        icon = AuIcons.Phone,
                        title = "Kapsul",
                        value = shortContentName(cfg.content),
                        onClick = { inKapsulPage = true },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    AturRow(
                        icon = AuIcons.Grid,
                        title = "Kartu",
                        value = if (cfg.layout == CardLayout.CARD) "Kartu" else "Baris",
                        onClick = { activeSheet = AturSheet.KARTU },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    // Sampul row with inline rounded selector pill (Kotak / Bulat)
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { activeSheet = AturSheet.SAMPUL }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Album)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Sampul",
                            style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            color = Au.colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier =
                                Modifier.clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF20232A))
                                    .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = if (cfg.shape == CoverShape.ROUNDED) CoverShape.CIRCLE else CoverShape.ROUNDED
                                        put(IslandPrefs.Shape, next)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = if (cfg.shape == CoverShape.ROUNDED) "Kotak" else "Bulat",
                                style = Au.type.small.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                color = Au.colors.text,
                            )
                            Icon(
                                imageVector = AuIcons.ChevronDown,
                                contentDescription = null,
                                tint = Au.colors.muted,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    val sizeLabel =
                        when {
                            cfg.size < 0.92f -> "Kecil"
                            cfg.size > 1.07f -> "Besar"
                            else -> "Sedang"
                        }
                    AturRow(
                        icon = AuIcons.Location,
                        title = "Letak dan ukuran",
                        value = sizeLabel,
                        onClick = { activeSheet = AturSheet.LETAK_UKURAN },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    val tapLabel =
                        when (cfg.tap) {
                            TapAction.EXPAND -> "Buka kartu"
                            TapAction.OPEN_APP -> "Buka Valora"
                            TapAction.PLAY_PAUSE -> "Putar/jeda"
                        }
                    AturRow(
                        icon = AuIcons.Hand,
                        title = "Sentuhan",
                        value = tapLabel,
                        onClick = { activeSheet = AturSheet.SENTUHAN },
                    )
                }
            }

            // Section 5: Standalone Reset Card
            MatteCard {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable {
                                co.launch {
                                    val enabled = prefs.now(IslandPrefs.Enabled)
                                    for (p in IslandPrefs.all) IslandPrefs.reset(prefs, p)
                                    prefs.set(IslandPrefs.Enabled, enabled)
                                    Toast.makeText(context, "Dynamic Island diatur ulang", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(AuIcons.Restore)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Atur ulang Dynamic Island",
                        style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = Au.colors.text,
                    )
                }
            }

            // Section 6: Widget
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Widget")
                MatteCard {
                    com.valora.music.feature.widget.WidgetPinRow()
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    // ---- Drill-down Bottom Sheets for each "Atur" category --------------------------------------------------------
    activeSheet?.let { sheet ->
        AuSheet(onDismiss = { activeSheet = null }) {
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
            ) {
                val titleText =
                    when (sheet) {
                        AturSheet.WARNA_CAHAYA -> "Warna dan cahaya"
                        AturSheet.KAPSUL -> "Kapsul"
                        AturSheet.KARTU -> "Kartu"
                        AturSheet.SAMPUL -> "Sampul"
                        AturSheet.LETAK_UKURAN -> "Letak dan ukuran"
                        AturSheet.SENTUHAN -> "Sentuhan"
                    }
                Text(
                    text = titleText,
                    style = Au.type.title.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                    color = Au.colors.text,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )

                when (sheet) {
                    AturSheet.WARNA_CAHAYA -> {
                        Slide(R.string.island_roundness, cfg.roundness, 0f..100f, 0, "${cfg.roundness.roundToInt()}%", h, AuIcons.Crop, { draft = cfg.copy(roundness = it) }) { put(IslandPrefs.Roundness, it); draft = null }
                        Slide(R.string.island_opacity, cfg.opacity, 60f..100f, 0, "${cfg.opacity.roundToInt()}%", h, AuIcons.Contrast, { draft = cfg.copy(opacity = it) }) { put(IslandPrefs.Opacity, it); draft = null }
                        if (cfg.style == IslandStyle.LIQUID) {
                            Slide(R.string.island_cover_blur, cfg.coverBlur, 0f..100f, 0, "${cfg.coverBlur.roundToInt()}%", h, AuIcons.Contrast, { draft = cfg.copy(coverBlur = it) }) { put(IslandPrefs.CoverBlur, it); draft = null }
                        }
                        if (cfg.style == IslandStyle.LIQUID || cfg.style == IslandStyle.GLASS) {
                            Slide(R.string.island_shine, cfg.shine, 0f..100f, 0, "${cfg.shine.roundToInt()}%", h, AuIcons.Gradient, { draft = cfg.copy(shine = it) }) { put(IslandPrefs.Shine, it); draft = null }
                        }
                        if (cfg.style == IslandStyle.CUSTOM) {
                            ColorRow(R.string.island_top_color, cfg.customTop, h) { picker = IslandPrefs.CustomTop to false }
                            ColorRow(R.string.island_bottom_color, cfg.customBottom, h) { picker = IslandPrefs.CustomBottom to false }
                        }
                        ColorRow(R.string.island_text_color, cfg.textColor, h) { picker = IslandPrefs.TextColor to true }
                        ColorRow(R.string.island_accent_color, cfg.accentColor, h, suffix = stringResource(R.string.island_accent_suffix)) { picker = IslandPrefs.AccentColor to true }
                        val borderStops = listOf(-1f, 0f, 1f, 2f, 3f, 4f)
                        val borderIndex = borderStops.indexOfFirst { it == cfg.borderWidth }.coerceAtLeast(0)
                        val borderText =
                            when {
                                cfg.borderWidth < 0f -> stringResource(R.string.island_border_auto)
                                cfg.borderWidth == 0f -> stringResource(R.string.island_border_none)
                                else -> stringResource(R.string.island_dp, cfg.borderWidth.toInt())
                            }
                        Slide(R.string.island_border_width, borderIndex.toFloat(), 0f..5f, 4, borderText, h, AuIcons.Crop, { draft = cfg.copy(borderWidth = borderStops[it.roundToInt().coerceIn(0, 5)]) }) {
                            put(IslandPrefs.BorderWidth, borderStops[it.roundToInt().coerceIn(0, 5)])
                            draft = null
                        }
                        if (cfg.borderWidth != 0f) ColorRow(R.string.island_border_color, cfg.borderColor, h) { picker = IslandPrefs.BorderColor to true }
                        Toggle(R.string.island_glow, stringResource(R.string.island_glow_sub), cfg.glow, h, icon = AuIcons.Gradient) { put(IslandPrefs.Glow, it) }
                        if (cfg.glow) {
                            Slide(R.string.island_glow_intensity, cfg.glowIntensity, 0f..100f, 0, "${cfg.glowIntensity.roundToInt()}%", h, AuIcons.Tune, { draft = cfg.copy(glowIntensity = it) }) { put(IslandPrefs.GlowIntensity, it); draft = null }
                            Choice(R.string.island_glow_color, GlowColor.entries, cfg.glowTint, h, icon = AuIcons.Palette, label = {
                                stringResource(
                                    when (it) {
                                        GlowColor.COVER -> R.string.island_glow_cover
                                        GlowColor.ACCENT -> R.string.island_glow_accent
                                        GlowColor.WHITE -> R.string.island_white
                                    },
                                )
                            }) { put(IslandPrefs.GlowTint, it) }
                        }
                    }

                    AturSheet.KAPSUL -> {
                        Choice(R.string.island_content, PillContent.entries, cfg.content, h, icon = AuIcons.Lyrics, label = { contentName(it) }) { put(IslandPrefs.Content, it) }
                        Slide(R.string.island_width, cfg.pillWidth, 80f..320f, 0, stringResource(R.string.island_dp, cfg.pillWidth.roundToInt()), h, AuIcons.Fullscreen, { draft = cfg.copy(pillWidth = it) }) { put(IslandPrefs.PillWidth, it.roundToInt().toFloat()); draft = null }
                        Slide(R.string.island_height, cfg.pillHeight, 24f..64f, 0, stringResource(R.string.island_dp, cfg.pillHeight.roundToInt()), h, AuIcons.Tune, { draft = cfg.copy(pillHeight = it) }) { put(IslandPrefs.PillHeight, it.roundToInt().toFloat()); draft = null }
                        Choice(R.string.island_mode, PositionMode.entries, cfg.mode, h, icon = AuIcons.LinearScale, label = { stringResource(if (it == PositionMode.ATTACHED) R.string.island_mode_attached else R.string.island_mode_floating) }) { put(IslandPrefs.Mode, it) }
                        Toggle(R.string.island_fit_camera, null, cfg.fitCamera, h, icon = AuIcons.Lyrics) { put(IslandPrefs.FitCamera, it) }
                        Slide(R.string.island_camera_gap, cfg.cameraGap, 16f..80f, 0, stringResource(R.string.island_dp, cfg.cameraGap.roundToInt()), h, AuIcons.Tune, { draft = cfg.copy(cameraGap = it) }) { put(IslandPrefs.CameraGap, it.roundToInt().toFloat()); draft = null }
                        Choice(
                            R.string.island_eq_style,
                            EqStyle.entries,
                            cfg.equalizer,
                            h,
                            icon = AuIcons.GraphicEq,
                            label = { it.label },
                            desc = { it.animDesc },
                        ) { put(IslandPrefs.Equalizer, it) }
                        Choice(R.string.island_eq_color, EqColor.entries, cfg.eqTint, h, icon = AuIcons.Equalizer, label = { stringResource(if (it == EqColor.WHITE) R.string.island_white else R.string.island_eq_cover) }) { put(IslandPrefs.EqTint, it) }
                    }

                    AturSheet.KARTU -> {
                        Choice(R.string.island_layout, CardLayout.entries, cfg.layout, h, icon = AuIcons.Grid, label = { stringResource(if (it == CardLayout.ROW) R.string.island_layout_row else R.string.island_layout_card) }, desc = { stringResource(if (it == CardLayout.ROW) R.string.island_layout_row_desc else R.string.island_layout_card_desc) }) { put(IslandPrefs.Layout, it) }
                        Slide(R.string.island_card_width, cfg.cardWidth, 240f..420f, 0, stringResource(R.string.island_dp, cfg.cardWidth.roundToInt()), h, AuIcons.Fullscreen, { draft = cfg.copy(cardWidth = it) }) { put(IslandPrefs.CardWidth, it.roundToInt().toFloat()); draft = null }
                        Toggle(R.string.island_same_roundness, null, cfg.sameRoundness, h, icon = AuIcons.Crop) { on ->
                            put(IslandPrefs.SameRoundness, on)
                            if (!on) put(IslandPrefs.CardRoundness, cfg.roundness)
                        }
                        if (!cfg.sameRoundness) Slide(R.string.island_card_roundness, cfg.cardRoundness, 0f..100f, 0, "${cfg.cardRoundness.roundToInt()}%", h, AuIcons.Crop, { draft = cfg.copy(cardRoundness = it) }) { put(IslandPrefs.CardRoundness, it); draft = null }
                        Slide(R.string.island_cover_size, cfg.coverSize, 70f..140f, 0, "${cfg.coverSize.roundToInt()}%", h, AuIcons.Album, { draft = cfg.copy(coverSize = it) }) { put(IslandPrefs.CoverSize, it.roundToInt().toFloat()); draft = null }
                        Slide(R.string.island_text_size, cfg.textSize, 70f..140f, 0, "${cfg.textSize.roundToInt()}%", h, AuIcons.Lyrics, { draft = cfg.copy(textSize = it) }) { put(IslandPrefs.TextSize, it.roundToInt().toFloat()); draft = null }
                        Toggle(R.string.island_show_artist, null, cfg.showArtist, h, icon = AuIcons.Music) { put(IslandPrefs.ShowArtist, it) }
                        Toggle(R.string.island_show_progress, stringResource(R.string.island_show_progress_sub), cfg.showProgress && cfg.layout == CardLayout.CARD, h, enabled = cfg.layout == CardLayout.CARD, icon = AuIcons.LinearScale) { put(IslandPrefs.ShowProgress, it) }
                        Toggle(R.string.island_show_lyrics, null, cfg.showLyrics, h, icon = AuIcons.Lyrics) { put(IslandPrefs.ShowLyrics, it) }
                        Toggle(R.string.island_show_buttons, null, cfg.showButtons, h, icon = AuIcons.Play) { put(IslandPrefs.ShowButtons, it) }
                        Choice(R.string.island_button_style, ButtonStyle.entries, cfg.buttons, h, icon = AuIcons.SkipNext, enabled = cfg.showButtons, label = { stringResource(if (it == ButtonStyle.OUTLINE) R.string.island_button_outline else R.string.island_button_filled) }) { put(IslandPrefs.Buttons, it) }
                    }

                    AturSheet.SAMPUL -> {
                        Choice(R.string.island_cover_shape, CoverShape.entries, cfg.shape, h, icon = AuIcons.Album, label = { stringResource(if (it == CoverShape.CIRCLE) R.string.island_shape_circle else R.string.island_shape_rounded) }) { put(IslandPrefs.Shape, it) }
                        if (cfg.shape == CoverShape.CIRCLE) {
                            Toggle(R.string.island_spin, stringResource(R.string.island_spin_sub), cfg.spin, h, icon = AuIcons.Sync) { put(IslandPrefs.Spin, it) }
                        }
                    }

                    AturSheet.LETAK_UKURAN -> {
                        ActionRow(R.string.island_place, stringResource(R.string.island_place_sub), icon = AuIcons.Island) {
                            activeSheet = null
                            placing = true
                        }
                        val xText =
                            when {
                                abs(cfg.x) < 0.005f -> stringResource(R.string.island_center)
                                cfg.x < 0 -> stringResource(R.string.island_left_pct, (-cfg.x * 100).roundToInt())
                                else -> stringResource(R.string.island_right_pct, (cfg.x * 100).roundToInt())
                            }
                        Slide(R.string.island_horizontal, cfg.x, -1f..1f, 0, xText, h, AuIcons.Drag, { v -> draft = cfg.copy(x = if (abs(v) < 0.04f) 0f else v) }) { v ->
                            put(IslandPrefs.X, if (abs(v) < 0.04f) 0f else v)
                            draft = null
                        }
                        Slide(R.string.island_shift, cfg.shift, -80f..80f, 0, stringResource(R.string.island_dp, cfg.shift.roundToInt()), h, AuIcons.Drag, { draft = cfg.copy(shift = it.roundToInt().toFloat()) }) { put(IslandPrefs.Shift, it.roundToInt().toFloat()); draft = null }
                        val pos = if (cfg.distance <= 0f) 0.5f + cfg.distance / 120f else 0.5f + cfg.distance / 1400f
                        fun fromPos(p: Float): Float {
                            if (abs(p - 0.5f) < 0.02f) return 0f
                            return if (p < 0.5f) (p - 0.5f) * 120f else (p - 0.5f) * 1400f
                        }
                        Slide(R.string.island_distance, pos, 0f..1f, 0, stringResource(R.string.island_dp, cfg.distance.roundToInt()), h, AuIcons.Tune, { draft = cfg.copy(distance = fromPos(it).roundToInt().toFloat()) }) {
                            put(IslandPrefs.Distance, fromPos(it).roundToInt().toFloat())
                            draft = null
                        }
                        val sizes = listOf(0.85f, 1f, 1.15f)
                        val sizeIndex = sizes.indexOfFirst { abs(it - cfg.size) < 0.01f }.let { if (it < 0) 1 else it }
                        val sizeText = stringResource(listOf(R.string.island_size_small, R.string.island_size_normal, R.string.island_size_large)[sizeIndex])
                        Slide(R.string.island_size, sizeIndex.toFloat(), 0f..2f, 1, sizeText, h, AuIcons.Island, { draft = cfg.copy(size = sizes[it.roundToInt().coerceIn(0, 2)]) }) {
                            put(IslandPrefs.Size, sizes[it.roundToInt().coerceIn(0, 2)])
                            draft = null
                        }
                        ActionRow(R.string.island_fit_front_camera, stringResource(R.string.island_fit_front_camera_sub), icon = AuIcons.Island) { fitToCamera(context, prefs, cfg) }
                        ActionRow(R.string.island_reset_position, stringResource(R.string.island_reset_position_sub), icon = AuIcons.Restore) {
                            co.launch {
                                prefs.set(IslandPrefs.X, 0f)
                                prefs.set(IslandPrefs.Distance, 6f)
                                prefs.set(IslandPrefs.Shift, 0f)
                            }
                        }
                    }

                    AturSheet.SENTUHAN -> {
                        Slide(R.string.island_auto_close, cfg.autoClose, 2f..15f, 12, stringResource(R.string.island_seconds, cfg.autoClose.roundToInt()), h, AuIcons.Timer, { draft = cfg.copy(autoClose = it) }) { put(IslandPrefs.AutoClose, it.roundToInt().toFloat()); draft = null }
                        Choice(R.string.island_tap, TapAction.entries, cfg.tap, h, icon = AuIcons.Island, label = {
                            stringResource(
                                when (it) {
                                    TapAction.EXPAND -> R.string.island_tap_expand
                                    TapAction.OPEN_APP -> R.string.island_tap_open
                                    TapAction.PLAY_PAUSE -> R.string.island_tap_play
                                },
                            )
                        }) { put(IslandPrefs.Tap, it) }
                        Choice(R.string.island_long_press, LongPressAction.entries, cfg.longPress, h, icon = AuIcons.Drag, label = { stringResource(if (it == LongPressAction.HIDE) R.string.island_long_hide else R.string.island_long_drag) }) { put(IslandPrefs.LongPress, it) }
                        Toggle(R.string.island_haptics, null, cfg.haptics, h, icon = AuIcons.Tune) { put(IslandPrefs.Haptics, it) }
                        HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        com.valora.music.ui.settings.InfoRow(stringResource(R.string.island_help_swipe), icon = AuIcons.Swipe)
                        com.valora.music.ui.settings.InfoRow(stringResource(R.string.island_help_card), icon = AuIcons.Island)
                    }
                }
            }
        }
    }

    if (showPremiumSheet) {
        PremiumStylesSheet(
            selected = cfg.premiumTheme,
            onSelect = { theme ->
                put(IslandPrefs.PremiumTheme, theme)
            },
            onDismiss = { showPremiumSheet = false },
        )
    }

    picker?.let { (pref, allowAuto) ->
        ColorPicker(stringResource(pickerTitle(pref)), prefs.now(pref), allowAuto, onDismiss = { picker = null }) { v ->
            prefs.put(pref, v)
            picker = null
        }
    }

    if (placing) {
        PlaceEditor(cfg, onDismiss = { placing = false }) { x, d ->
            co.launch {
                prefs.set(IslandPrefs.X, x)
                if (!cfg.attached) prefs.set(IslandPrefs.Distance, d)
                prefs.set(IslandPrefs.Shift, 0f)
            }
            placing = false
        }
    }
}

// ---- Reusable Matte UI Building Blocks ---------------------------------------------------------------------------

@Composable
private fun MatteCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(CardBg)
                .border(1.dp, CardBorder, shape),
        content = content,
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = Au.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
        color = Au.colors.muted,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
private fun SubGroupLabel(text: String) {
    Text(
        text = text,
        style = Au.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
        color = Au.colors.muted.copy(alpha = 0.85f),
    )
}

@Composable
private fun IconBadge(icon: ImageVector) {
    Box(
        modifier =
            Modifier.size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(IconBadgeBg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun AturRow(
    icon: ImageVector,
    title: String,
    value: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = Au.colors.text,
            modifier = Modifier.weight(1f),
        )
        if (!value.isNullOrEmpty()) {
            Text(
                text = value,
                style = Au.type.small.copy(fontSize = 13.sp),
                color = Au.colors.muted,
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = AuIcons.ChevronRight,
            contentDescription = null,
            tint = Au.colors.muted.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun RadioIndicator(selected: Boolean) {
    if (selected) {
        Box(
            modifier =
                Modifier.size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AuIcons.Check,
                contentDescription = null,
                tint = Color(0xFF0E1014),
                modifier = Modifier.size(13.dp),
            )
        }
    } else {
        Box(
            modifier =
                Modifier.size(20.dp)
                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape),
        )
    }
}

// ---- Visual Style Card (Polos / Kaca / Warna) -------------------------------------------------------------------

@Composable
private fun StyleChoiceTile(
    label: String,
    style: IslandStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val shape = RoundedCornerShape(16.dp)
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(74.dp)
                    .clip(shape)
                    .background(TileBg)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) Color.White else TileBorderIdle,
                        shape = shape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            MiniPillThumbnail(style = style, compact = false)
        }

        Text(
            text = label,
            style = Au.type.small.copy(fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) Color.White else Au.colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )

        RadioIndicator(selected)
    }
}

// ---- Visual Preset Card (Siap pakai: Malam / Siang / Embun / Kristal / Senja) ----------------------------------

@Composable
private fun PresetVisualTile(
    preset: IslandPreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val style =
        when (preset) {
            IslandPreset.MALAM -> IslandStyle.CLASSIC
            IslandPreset.SIANG -> IslandStyle.LIGHT
            IslandPreset.EMBUN -> IslandStyle.GLASS
            IslandPreset.KRISTAL -> IslandStyle.LIQUID
            IslandPreset.SENJA -> IslandStyle.CUSTOM
        }
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(58.dp)
                    .clip(shape)
                    .background(TileBg)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) Color.White else TileBorderIdle,
                        shape = shape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            MiniPillThumbnail(style = style, compact = true, sunset = preset == IslandPreset.SENJA)
        }

        Text(
            text = preset.label,
            style = Au.type.small.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) Color.White else Au.colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )

        RadioIndicator(selected)
    }
}

/** Crisp miniature Dynamic Island pill preview drawn inside each Style & Preset tile. */
@Composable
private fun MiniPillThumbnail(
    style: IslandStyle,
    compact: Boolean,
    sunset: Boolean = false,
) {
    val pillW = if (compact) 46.dp else 72.dp
    val pillH = if (compact) 16.dp else 24.dp
    Canvas(modifier = Modifier.size(width = pillW, height = pillH)) {
        val r = CornerRadius(size.height / 2f, size.height / 2f)

        // Subtle ambient backdrop glow for Kaca / Warna / Senja
        when {
            sunset -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF4A2545), Color(0xFF281A2E), Color(0xFF1A1424))),
                    cornerRadius = r,
                )
            }
            style == IslandStyle.CLASSIC -> {
                drawRoundRect(color = Color(0xFF050608), cornerRadius = r)
            }
            style == IslandStyle.LIGHT -> {
                drawRoundRect(color = Color(0xFFF3F4F7), cornerRadius = r)
            }
            style == IslandStyle.AUTO -> {
                // Split dark-left / light-right capsule
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0xFF0A0C10),
                        0.48f to Color(0xFF0A0C10),
                        0.52f to Color(0xFFF3F4F7),
                        1.0f to Color(0xFFF3F4F7),
                    ),
                    cornerRadius = r,
                )
            }
            style == IslandStyle.GLASS -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF253240), Color(0xFF1C2632), Color(0xFF1A222B))),
                    cornerRadius = r,
                )
            }
            style == IslandStyle.LIQUID -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF2E4960), Color(0xFF1D3548), Color(0xFF223C4C))),
                    cornerRadius = r,
                )
            }
            style == IslandStyle.COVER -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF203A4A), Color(0xFF152836), Color(0xFF11202B))),
                    cornerRadius = r,
                )
            }
            style == IslandStyle.CUSTOM -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF1F3C5A), Color(0xFF2B2246), Color(0xFF182A38))),
                    cornerRadius = r,
                )
            }
        }

        // Hairline capsule border
        val borderColor =
            when (style) {
                IslandStyle.LIGHT -> Color(0x22000000)
                IslandStyle.LIQUID, IslandStyle.GLASS -> Color(0x44FFFFFF)
                else -> Color(0x28FFFFFF)
            }
        drawRoundRect(
            color = borderColor,
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
        )

        // Left tiny album art square
        val pad = size.height * 0.22f
        val artSide = size.height - pad * 2f
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF3FA9F5), Color(0xFF1C4E78))),
            topLeft = Offset(pad * 1.1f, pad),
            size = Size(artSide, artSide),
            cornerRadius = CornerRadius(artSide * 0.26f, artSide * 0.26f),
        )

        // Right 4 tiny EQ bars
        val eqColor =
            when {
                sunset -> Color(0xFFFF9F43)
                style == IslandStyle.LIGHT -> Color(0xFFDE8B3A)
                style == IslandStyle.AUTO -> Color(0xFFDE8B3A)
                else -> Color(0xFFF39C4F)
            }
        val barCount = 4
        val barW = max(1.2f, size.height * 0.085f)
        val barGap = max(1.2f, size.height * 0.075f)
        val totalEqW = barCount * barW + (barCount - 1) * barGap
        val startX = size.width - pad * 1.25f - totalEqW
        val heights = floatArrayOf(0.32f, 0.54f, 0.42f, 0.26f)
        for (i in 0 until barCount) {
            val bh = size.height * heights[i]
            val bx = startX + i * (barW + barGap)
            val by = (size.height - bh) / 2f
            drawRoundRect(
                color = eqColor,
                topLeft = Offset(bx, by),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

// ---- Pinned Interactive Live Preview Stage ----------------------------------------------------------------------

@Composable
private fun PinnedIslandPreview(
    cfg: IslandConfig,
    open: Boolean,
    onToggleOpen: () -> Unit,
    showHint: Boolean,
) {
    val density = LocalDensity.current.density
    val renderer = remember(density) { IslandRenderer(density) }
    val cover = remember { sampleCover() }
    val palette = remember(cover) { CoverPalette.of(cover) }
    val (sw, sh) = IslandController.screenSize().let { if (it.first == 0) 1080 to 2400 else it }
    val status = IslandController.statusBarHeight().takeIf { it > 0 } ?: (24 * density).toInt()
    val dark = Au.colors.dark
    val appAccent = Au.colors.accent.toArgb()

    var playing by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(42_000L) }
    var liquidLight by remember { mutableStateOf<Boolean?>(null) }
    val morph = remember { Spring.morph() }
    val page = remember { Spring.page() }
    val since = remember { android.os.SystemClock.uptimeMillis() }
    val tick by produceState(0L) { while (true) withFrameMillis { value = it } }

    LaunchedEffect(open) { morph.animateTo(if (open) 1f else 0f) }
    LaunchedEffect(open, cfg.autoClose) {
        if (open) {
            delay(((cfg.autoClose + 3) * 1000).toLong())
            onToggleOpen()
        }
    }

    val title = stringResource(R.string.island_sample_title)
    val artist = stringResource(R.string.island_sample_artist)
    val lyric = stringResource(R.string.island_sample_lyric)
    val frame = remember { IslandFrame() }
    val previewGeo =
        remember(cfg, density, sw, sh, status) {
            IslandGeometry(cfg, density, sw, sh, status, false, centerX = sw / 2f, topOverride = 18f * density)
        }

    LaunchedEffect(cfg, dark) {
        if (cfg.style != IslandStyle.LIQUID) {
            frame.liquidPill = null
            frame.liquidCard = null
            liquidLight = null
            return@LaunchedEffect
        }
        delay(80)
        val r = withContext(Dispatchers.Default) { runCatching { LiquidGlass.make(cover, previewGeo, cfg, dark) }.getOrNull() } ?: return@LaunchedEffect
        frame.liquidPill = r.pill
        frame.liquidCard = r.card
        frame.liquidMix = 1f
        liquidLight = r.light
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = min(1f, (constraints.maxWidth / sw.toFloat()) * 1.04f)
            val collapsedDp = 112f
            val expandedDp = max(172f, ((previewGeo.card.height() * scale) / density) + 46f)
            val animHeight by animateFloatAsState(
                targetValue = if (open) expandedDp else collapsedDp,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 220f),
                label = "pinnedPreviewHeight",
            )
            val geoNow by rememberUpdatedState(previewGeo)
            val scaleNow by rememberUpdatedState(scale)
            val openNow by rememberUpdatedState(open)

            val boxShape = RoundedCornerShape(24.dp)
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(animHeight.dp)
                        .clip(boxShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF1D2733), Color(0xFF121820), Color(0xFF0D1117)),
                            ),
                        )
                        .border(1.dp, Color(0x16FFFFFF), boxShape)
                        .pointerInput(Unit) {
                            detectTapGestures { o ->
                                if (!openNow) {
                                    onToggleOpen()
                                } else {
                                    val g = geoNow
                                    val x = (o.x - size.width / 2f) / scaleNow + g.card.centerX()
                                    val y = (o.y - 16f * density) / scaleNow + g.card.top
                                    when {
                                        renderer.hitLyrics.contains(x, y) || (page.target > 0.5f && g.card.contains(x, y)) -> {
                                            page.animateTo(if (page.target > 0.5f) 0f else 1f)
                                        }
                                        renderer.hitPlay.contains(x, y) -> playing = !playing
                                        renderer.hitPrev.contains(x, y) || renderer.hitNext.contains(x, y) -> positionMs = 0L
                                        else -> onToggleOpen()
                                    }
                                }
                            }
                        },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    tick
                    val m = morph.value()
                    frame.morph = m
                    frame.now = android.os.SystemClock.uptimeMillis()
                    frame.playing = playing
                    frame.eqLevel = if (playing) 1f else 0f
                    frame.title = title
                    frame.artist = artist
                    frame.titleArtist = "$title - $artist"
                    frame.marqueeFrom = since
                    frame.cover = cover
                    frame.colors = IslandColors.resolve(cfg, palette, dark, appAccent, liquidLight)
                    frame.positionMs = positionMs
                    frame.durationMs = 200_000
                    frame.lyric = lyric
                    frame.lyricFill = lyric.length * 0.45f
                    frame.lyricsAvailable = true
                    frame.pageLines[2] = lyric
                    frame.lyricPage = page.value()
                    frame.spinDeg = SpinClock.angle()
                    frame.hasNext = true
                    frame.holeX = Float.NaN

                    // Decorative subtle status-bar dots on left + mini battery pill on right (fades out when card expands)
                    val chromeAlpha = (1f - m * 1.4f).coerceIn(0f, 1f) * 0.28f
                    if (chromeAlpha > 0.01f) {
                        val barY = 28f * density
                        for (i in 0..2) {
                            drawCircle(
                                color = Color.White.copy(alpha = chromeAlpha),
                                radius = 2.6f * density,
                                center = Offset((20f + i * 9f) * density, barY),
                            )
                        }
                        drawRoundRect(
                            color = Color.White.copy(alpha = chromeAlpha),
                            topLeft = Offset(size.width - 36f * density, barY - 4.5f * density),
                            size = Size(18f * density, 9f * density),
                            cornerRadius = CornerRadius(3f * density, 3f * density),
                        )
                    }

                    // Render live Dynamic Island centered horizontally inside preview stage
                    drawIntoCanvas { c ->
                        val n = c.nativeCanvas
                        n.save()
                        val topMargin = 16f * density
                        n.translate(size.width / 2f, topMargin)
                        n.scale(scale, scale)
                        val anchorX = previewGeo.pill.centerX()
                        val anchorY = previewGeo.pill.top
                        renderer.draw(n, previewGeo, frame, anchorX, anchorY, cfg.opacity / 100f)
                        n.restore()
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showHint,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Text(
                text = "Ketuk kapsul untuk membuka kartu",
                style = Au.type.small.copy(fontSize = 12.sp),
                color = Au.colors.muted.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
            )
        }
    }
}

// ---- Helpers & Existing Editors ---------------------------------------------------------------------------------

private fun shortContentName(c: PillContent): String =
    when (c) {
        PillContent.COVER_EQ -> "Sampul & EQ"
        PillContent.COVER -> "Sampul"
        PillContent.EQ -> "Equalizer"
        PillContent.COVER_TITLE -> "Judul"
        PillContent.COVER_LYRIC -> "Lirik"
        PillContent.LYRIC -> "Lirik"
        PillContent.TITLE -> "Judul"
    }

/** Centres the island on the camera hole and matches its size (18.12). */
private fun fitToCamera(context: android.content.Context, prefs: Prefs, cfg: IslandConfig) {
    val hole = IslandController.cameraHole()
    val (sw, sh) = IslandController.screenSize()
    if (hole == null || sw == 0 || hole.top > sh / 4) {
        Toast.makeText(context, R.string.island_no_cutout, Toast.LENGTH_LONG).show()
        return
    }
    val density = context.resources.displayMetrics.density
    val s = cfg.size
    val holeW = hole.width() / density
    val holeH = hole.height() / density
    val width = maxOf(cfg.pillWidth, (holeW + 70f) / s).coerceIn(80f, 320f)
    val height = ((holeH + 8f) / s).coerceIn(24f, 64f)
    val pillW = width * density * s
    val free = (sw - pillW).coerceAtLeast(1f)
    val left = hole.centerX() - pillW / 2
    val fraction = (left / (free / 2f) - 1f).coerceIn(-1f, 1f)
    val top = hole.top - 4 * density
    val distance = ((top - IslandController.statusBarHeight()) / density).coerceIn(-60f, 700f)
    prefs.put(IslandPrefs.PillWidth, width.roundToInt().toFloat())
    prefs.put(IslandPrefs.PillHeight, height.roundToInt().toFloat())
    prefs.put(IslandPrefs.X, fraction)
    prefs.put(IslandPrefs.Distance, distance.roundToInt().toFloat())
    prefs.put(IslandPrefs.Shift, 0f)
}

@Composable
private fun contentName(c: PillContent): String =
    stringResource(
        when (c) {
            PillContent.COVER_EQ -> R.string.island_content_cover_eq
            PillContent.COVER -> R.string.island_content_cover
            PillContent.EQ -> R.string.island_content_eq
            PillContent.COVER_TITLE -> R.string.island_content_title
            PillContent.COVER_LYRIC -> R.string.island_content_lyric
            PillContent.LYRIC -> R.string.island_content_lyric_only
            PillContent.TITLE -> R.string.island_content_title
        },
    )

@Composable
private fun Toggle(title: Int, subtitle: String?, on: Boolean, highlight: Int?, enabled: Boolean = true, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    com.valora.music.ui.settings.ToggleRow(stringResource(title), on, { if (enabled) onChange(it) }, subtitle, icon, enabled)
}

@Composable
private fun Slide(title: Int, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, valueText: String, highlight: Int?, icon: ImageVector?, onDrag: (Float) -> Unit, onDone: (Float) -> Unit) {
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    com.valora.music.ui.settings.SettingsRow(stringResource(title), valueText, icon) {
        AuSlider(
            value = if (dragging) local else value,
            onValueChange = {
                dragging = true
                local = it
                onDrag(it)
            },
            onValueChangeFinished = {
                dragging = false
                onDone(local)
            },
            valueRange = range,
            steps = steps,
        )
    }
}

@Composable
private fun <T> Choice(title: Int, options: List<T>, value: T, highlight: Int?, icon: ImageVector? = null, enabled: Boolean = true, label: @Composable (T) -> String, desc: (@Composable (T) -> String)? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    com.valora.music.ui.settings.SettingsRow(stringResource(title), label(value), icon, enabled, onClick = { open = true })
    if (open) ChoiceDialog(stringResource(title), options, value, label, onPick = onPick, onDismiss = { open = false }, description = desc)
}

@Composable
private fun ColorRow(title: Int, color: Int, highlight: Int?, suffix: String? = null, onClick: () -> Unit) {
    val value = if (color == 0) stringResource(R.string.island_auto) else String.format("#%06X", color and 0xFFFFFF)
    com.valora.music.ui.settings.SettingsRow(
        stringResource(title),
        if (suffix != null) "$value \u00B7 $suffix" else value,
        AuIcons.Palette,
        onClick = onClick,
        trailing = if (color == 0) null else ({ Box(Modifier.size(28.dp).clip(CircleShape).background(Color(color)).border(1.dp, Au.colors.line, CircleShape)) }),
        chevron = false,
    )
}

private fun pickerTitle(pref: Pref<Int>): Int =
    when (pref) {
        IslandPrefs.CustomTop -> R.string.island_top_color
        IslandPrefs.CustomBottom -> R.string.island_bottom_color
        IslandPrefs.TextColor -> R.string.island_text_color
        IslandPrefs.AccentColor -> R.string.island_accent_color
        else -> R.string.island_border_color
    }

private fun sampleCover(): Bitmap {
    val b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 128f, 128f, intArrayOf(0xFF42B4FF.toInt(), 0xFF2B6CB0.toInt(), 0xFF1A365D.toInt()), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, 128f, 128f, p)
    p.shader = android.graphics.RadialGradient(44f, 40f, 46f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    c.drawCircle(44f, 40f, 46f, p)
    return b
}

@Composable
private fun PreviewBox(modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF363F54), Color(0xFF1C2230), Color(0xFF10141A))))
            .border(1.dp, Color.White.copy(alpha = 0.24f), shape),
    ) { content() }
}

private val SWATCHES =
    listOf(0xFFFFFFFF, 0xFF111114, 0xFF8E8E93, 0xFFFF453A, 0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF22E6FF, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF375F).map { it.toInt() }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(title: String, current: Int, allowAuto: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val start = if (current == 0) 0xFF0A84FF.toInt() else current
    val hsv = remember { FloatArray(3).also { AColor.colorToHSV(start, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val color = AColor.HSVToColor(floatArrayOf(hue, sat, value))
    val actions =
        buildList {
            if (allowAuto) add(com.valora.music.ui.settings.DialogAction(stringResource(R.string.island_use_auto), reset = true) { onPick(0) })
            add(com.valora.music.ui.settings.DialogAction(stringResource(R.string.island_cancel)) {})
            add(com.valora.music.ui.settings.DialogAction(stringResource(R.string.island_ok), main = true) { onPick(color or 0xFF000000.toInt()) })
        }
    com.valora.music.ui.settings.AuAlert(title, null, actions, onDismiss) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SWATCHES.forEach { Swatch(it) { c -> AColor.colorToHSV(c, hsv); hue = hsv[0]; sat = hsv[1]; value = hsv[2] } }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp)).background(Color(color)))
        Text(stringResource(R.string.island_hue), style = Au.type.small, color = Au.colors.muted, modifier = Modifier.padding(top = 8.dp))
        AuSlider(hue, { hue = it }, valueRange = 0f..360f)
        Text(stringResource(R.string.island_saturation), style = Au.type.small, color = Au.colors.muted)
        AuSlider(sat, { sat = it })
        Text(stringResource(R.string.island_brightness), style = Au.type.small, color = Au.colors.muted)
        AuSlider(value, { value = it })
    }
}

@Composable
private fun Swatch(c: Int, onPick: (Int) -> Unit) {
    Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).border(1.dp, Au.colors.line, CircleShape).clickable { onPick(c) })
}

@Composable
private fun PlaceEditor(cfg: IslandConfig, onDismiss: () -> Unit, onSave: (Float, Float) -> Unit) {
    val density = LocalDensity.current.density
    val renderer = remember(density) { IslandRenderer(density) }
    val (sw, sh) = IslandController.screenSize().let { if (it.first == 0) 1080 to 2400 else it }
    val status = IslandController.statusBarHeight().takeIf { it > 0 } ?: (24 * density).toInt()
    val hole = remember { IslandController.cameraHole()?.takeIf { it.top < sh / 4f } }
    val cover = remember { sampleCover() }
    val palette = remember(cover) { CoverPalette.of(cover) }
    val dark = Au.colors.dark
    var center by remember { mutableStateOf<Offset?>(null) }
    val frame = remember { IslandFrame() }
    val base = IslandGeometry(cfg.copy(shift = 0f), density, sw, sh, status, false)
    fun snapped(raw: Offset): Offset {
        var x = raw.x
        var y = raw.y
        if (abs(x - sw / 2f) < sw * 0.05f) x = sw / 2f
        if (hole != null && abs(x - hole.centerX()) < 26 * density && abs(y - hole.centerY()) < 26 * density) {
            x = hole.centerX().toFloat()
            y = hole.centerY().toFloat()
        }
        return Offset(x, y)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Au.colors.background).padding(16.dp)) {
            Text(stringResource(R.string.island_place), style = Au.type.title.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), color = Au.colors.text)
            Text(stringResource(R.string.island_place_hint), style = Au.type.small, color = Au.colors.muted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            PreviewBox(Modifier.weight(1f).fillMaxWidth().aspectRatio(sw.toFloat() / sh, matchHeightConstraintsFirst = true).align(Alignment.CenterHorizontally)) {
                Canvas(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { o -> center = Offset(o.x / size.width * sw, o.y / size.height * sh) } }
                        .pointerInput(Unit) { detectDragGestures { change, _ -> center = Offset(change.position.x / size.width * sw, change.position.y / size.height * sh) } },
                ) {
                    val scale = size.width / sw
                    val c = center?.let { snapped(it) }
                    val top = c?.let { (it.y - base.pillH / 2).coerceAtLeast(0f) }
                    val geo = IslandGeometry(cfg, density, sw, sh, status, false, centerX = c?.x, topOverride = if (cfg.attached) null else top)
                    if (c != null && c.x == sw / 2f) drawLine(Color(0x66FFFFFF), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 1.5f * density)
                    drawRect(Color(0x2EFFFFFF), topLeft = Offset(0f, status * scale), size = Size(size.width, 1f * density))
                    if (hole != null) drawCircle(Color(0xFF050506), radius = max(3f * density, min(hole.width(), hole.height()) / 2f * scale), center = Offset(hole.centerX() * scale, hole.centerY() * scale))
                    frame.morph = 0f
                    frame.cover = cover
                    frame.eqLevel = 0f
                    frame.colors = IslandColors.resolve(cfg, palette, dark, 0xFFF2F4F7.toInt())
                    frame.title = ""
                    frame.now = android.os.SystemClock.uptimeMillis()
                    drawIntoCanvas { cv ->
                        cv.nativeCanvas.save()
                        cv.nativeCanvas.scale(scale, scale)
                        renderer.draw(cv.nativeCanvas, geo, frame, 0f, 0f, 1f)
                        cv.nativeCanvas.restore()
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.island_cancel), color = Au.colors.text) }
                TextButton(
                    onClick = {
                        val c = center?.let { snapped(it) } ?: return@TextButton onDismiss()
                        val free = (sw - base.pillW).coerceAtLeast(1f)
                        val fraction = ((c.x - base.pillW / 2) / (free / 2f) - 1f).coerceIn(-1f, 1f)
                        val top = (c.y - base.pillH / 2).coerceAtLeast(0f)
                        val distance = ((top - status) / density).coerceIn(-60f, 700f)
                        onSave(fraction, distance.roundToInt().toFloat())
                    },
                ) { Text(stringResource(R.string.island_ok), color = Au.colors.text) }
            }
        }
    }
}

// ---- 25 Premium Dynamic Island Styles Modal Picker (5 Categories) ----------------------------------------------

@Composable
private fun PremiumStylesSheet(
    selected: IslandPremiumTheme,
    onSelect: (IslandPremiumTheme) -> Unit,
    onDismiss: () -> Unit,
) {
    AuSheet(onDismiss = onDismiss, fullHeight = true) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Gaya Dynamic Island Premium",
                        style = Au.type.title.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                        color = Au.colors.text,
                    )
                    Text(
                        text = "25 desain eksklusif dalam 5 kategori · tersimpan permanen",
                        style = Au.type.small.copy(fontSize = 12.sp),
                        color = Au.colors.muted,
                    )
                }
                if (selected != IslandPremiumTheme.NONE) {
                    Text(
                        text = "Standar",
                        style = Au.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = Au.colors.text,
                        modifier =
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Color(0xFF232730))
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(50))
                                .clickable { onSelect(IslandPremiumTheme.NONE) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            IslandPremiumCategory.entries.forEachIndexed { catIdx, category ->
                val themes = remember(category) { IslandPremiumTheme.byCategory(category) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${catIdx + 1}. ${category.title}",
                        style = Au.type.body.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    val rows = themes.chunked(2)
                    for (pair in rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (theme in pair) {
                                PremiumStyleCard(
                                    theme = theme,
                                    selected = theme == selected,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelect(theme) },
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumStyleCard(
    theme: IslandPremiumTheme,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(TileBg)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else TileBorderIdle,
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PremiumPillThumbnail(theme = theme, compact = false)
            RadioIndicator(selected)
        }
        Text(
            text = theme.label,
            style = Au.type.body.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = theme.desc,
            style = Au.type.small.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = Au.colors.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PremiumPillThumbnail(
    theme: IslandPremiumTheme,
    compact: Boolean,
) {
    val pillW = if (compact) 48.dp else 76.dp
    val pillH = if (compact) 18.dp else 25.dp
    val palette = remember(theme) { resolvePremiumColors(theme, IslandConfig(), null, 0xFF38BDF8.toInt()) }
    Canvas(modifier = Modifier.size(width = pillW, height = pillH)) {
        val r = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(palette.top), Color(palette.middle), Color(palette.bottom))),
            cornerRadius = r,
        )

        // Signature accent shimmer / glow hint per theme family
        when (theme) {
            IslandPremiumTheme.HOLOGRAPHIC_PRISM -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFFFF5FD2), Color(0xFF5CE1FF), Color(0xFF8BFF85), Color(0xFFA855F7))),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
                )
            }
            IslandPremiumTheme.SOLAR_ECLIPSE -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0x22FFFFFF), Color(0x22FFFFFF), Color(0xFFFFD166))),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()),
                )
            }
            IslandPremiumTheme.SYNTHWAVE_HORIZON -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFFFF4FD8), Color(0xFF22D3EE))),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.3.dp.toPx()),
                )
            }
            IslandPremiumTheme.AURORA_BOREALIS -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0x5534D399), Color(0x4438BDF8), Color(0x55A855F7))),
                    cornerRadius = r,
                )
                drawRoundRect(
                    color = Color(palette.border),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.1.dp.toPx()),
                )
            }
            else -> {
                drawRoundRect(
                    color = Color(palette.border),
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()),
                )
            }
        }

        // Mini album square
        val pad = size.height * 0.22f
        val artSide = size.height - pad * 2f
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(palette.accent), Color(palette.glow).copy(alpha = 0.7f))),
            topLeft = Offset(pad * 1.1f, pad),
            size = Size(artSide, artSide),
            cornerRadius = CornerRadius(artSide * 0.28f, artSide * 0.28f),
        )

        // Mini EQ bars
        val barCount = 4
        val barW = max(1.2f, size.height * 0.085f)
        val barGap = max(1.2f, size.height * 0.075f)
        val totalEqW = barCount * barW + (barCount - 1) * barGap
        val startX = size.width - pad * 1.25f - totalEqW
        val heights = floatArrayOf(0.30f, 0.56f, 0.42f, 0.28f)
        val eqCol = Color(palette.eq)
        for (i in 0 until barCount) {
            val bh = size.height * heights[i]
            val bx = startX + i * (barW + barGap)
            val by = (size.height - bh) / 2f
            drawRoundRect(
                color = eqCol,
                topLeft = Offset(bx, by),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

// ---- Dedicated "Kapsul" Sub-Page (matching reference video) -----------------------------------------------------

@Composable
private fun KapsulSubPage(
    cfg: IslandConfig,
    prefs: Prefs,
    bottomPadding: androidx.compose.foundation.layout.PaddingValues,
    onDraft: (IslandConfig?) -> Unit,
    onBack: () -> Unit,
) {
    fun <T> save(pref: Pref<T>, value: T) = prefs.put(pref, value)

    var previewOpen by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    // Derive Sampul / Teks / Equalizer states independently
    val showCover = cfg.content != PillContent.EQ && cfg.content != PillContent.LYRIC && cfg.content != PillContent.TITLE
    val textMode =
        when (cfg.content) {
            PillContent.COVER_TITLE, PillContent.TITLE -> 1
            PillContent.COVER_LYRIC, PillContent.LYRIC -> 2
            else -> 0
        }
    val showEq = cfg.hasEqInPill

    fun updateContent(cover: Boolean, text: Int, eq: Boolean) {
        val nextEq: Boolean
        val next =
            when (text) {
                2 -> {
                    nextEq = eq
                    if (cover) PillContent.COVER_LYRIC else PillContent.LYRIC
                }
                1 -> {
                    nextEq = eq
                    if (cover) PillContent.COVER_TITLE else PillContent.TITLE
                }
                else ->
                    when {
                        cover && eq -> {
                            nextEq = true
                            PillContent.COVER_EQ
                        }
                        cover -> {
                            nextEq = false
                            PillContent.COVER
                        }
                        eq -> {
                            nextEq = true
                            PillContent.EQ
                        }
                        else -> {
                            // Keep at least one element visible when text is off
                            nextEq = false
                            PillContent.COVER
                        }
                    }
            }
        save(IslandPrefs.ShowEqualizer, nextEq)
        save(IslandPrefs.Content, next)
    }

    // Celah lirik mode: 0 = Mati, 1 = Otomatis, 2 = Atur (shows Lebar celah slider)
    var gapManual by remember { mutableStateOf(cfg.fitCamera && cfg.cameraGap.roundToInt() != 36) }
    val gapMode =
        when {
            !cfg.fitCamera -> 0
            gapManual -> 2
            else -> 1
        }

    Column(Modifier.fillMaxSize().background(Au.colors.background)) {
        // Sub-page top bar: circular back button + centered "Kapsul"
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Box(
                modifier =
                    Modifier.size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A1D24))
                        .border(1.dp, Color(0x16FFFFFF), CircleShape)
                        .clickable(onClick = onBack)
                        .align(Alignment.CenterStart),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AuIcons.Back,
                    contentDescription = "Kembali",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "Kapsul",
                style = Au.type.title.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                color = Au.colors.text,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Pinned Live Dynamic Island Preview (reacts immediately while dragging sliders or tapping segments)
        PinnedIslandPreview(
            cfg = cfg,
            open = previewOpen,
            onToggleOpen = { previewOpen = !previewOpen },
            showHint = false,
        )

        // Scrollable controls matching reference video
        Column(
            modifier =
                Modifier.weight(1f)
                    .verticalScroll(scrollState)
                    .padding(bottomPadding)
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            // 1. Section: Isi
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Isi")
                MatteCard {
                    // Sampul toggle
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { updateContent(!showCover, textMode, showEq) }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Album)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Sampul",
                            style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            color = Au.colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        AuSwitch(
                            checked = showCover,
                            onCheckedChange = { updateContent(it, textMode, showEq) },
                        )
                    }

                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    // Teks: Tanpa | Judul | Lirik
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Lyrics)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Teks",
                                style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                color = Au.colors.text,
                            )
                            SegmentedPillControl(
                                options = listOf("Tanpa", "Judul", "Lirik"),
                                selectedIndex = textMode,
                                onSelect = { idx -> updateContent(showCover, idx, showEq) },
                            )
                        }
                    }

                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    // Equalizer toggle
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { updateContent(showCover, textMode, !showEq) }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Equalizer)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Equalizer",
                            style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            color = Au.colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        AuSwitch(
                            checked = showEq,
                            onCheckedChange = { updateContent(showCover, textMode, it) },
                        )
                    }

                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    // Bentuk equalizer (3 klasik + 17 bentuk animasi baru dengan live preview)
                    var showAllEqSheet by remember { mutableStateOf(false) }
                    val eqTick by produceState(0L) {
                        while (true) withFrameMillis { value = it }
                    }
                    val eqDensity = LocalDensity.current.density
                    val miniEqPainter = remember(eqDensity) { IslandEqualizerPainter(eqDensity) }
                    val eqAccentArgb = remember(Au.colors.accent) { Au.colors.accent.toArgb() }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(AuIcons.GraphicEq)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Bentuk equalizer",
                                    style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                    color = Au.colors.text,
                                )
                                Text(
                                    text = "${cfg.equalizer.label} · ${cfg.equalizer.animDesc}",
                                    style = Au.type.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                    color = Au.colors.muted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Semua (${EqStyle.entries.size})",
                                style = Au.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = Au.colors.text,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .clickable { showAllEqSheet = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(EqStyle.entries) { style ->
                                val selected = cfg.equalizer == style
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.12f) else TileBg)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) Color.White else TileBorderIdle,
                                            shape = RoundedCornerShape(14.dp),
                                        )
                                        .clickable {
                                            save(IslandPrefs.Equalizer, style)
                                            if (!showEq) updateContent(showCover, textMode, true)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Canvas(modifier = Modifier.size(width = 40.dp, height = 22.dp)) {
                                        val rect = RectF(0f, 0f, size.width, size.height)
                                        drawIntoCanvas { c ->
                                            miniEqPainter.draw(
                                                canvas = c.nativeCanvas,
                                                style = style,
                                                r = rect,
                                                color = if (selected) AColor.WHITE else eqAccentArgb,
                                                now = eqTick,
                                                level = 1f,
                                                alpha = 1f,
                                            )
                                        }
                                    }
                                    Text(
                                        text = style.label,
                                        style = Au.type.small.copy(
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.White else Au.colors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    if (showAllEqSheet) {
                        AuSheet(onDismiss = { showAllEqSheet = false }) {
                            Text(
                                text = "Bentuk equalizer (${EqStyle.entries.size})",
                                style = Au.type.heading.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = Au.colors.text,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 520.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                EqStyle.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        pair.forEach { style ->
                                            val selected = cfg.equalizer == style
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(if (selected) Color.White.copy(alpha = 0.12f) else TileBg)
                                                    .border(
                                                        width = if (selected) 1.5.dp else 1.dp,
                                                        color = if (selected) Color.White else TileBorderIdle,
                                                        shape = RoundedCornerShape(16.dp),
                                                    )
                                                    .clickable {
                                                        save(IslandPrefs.Equalizer, style)
                                                        if (!showEq) updateContent(showCover, textMode, true)
                                                        showAllEqSheet = false
                                                    }
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.Black.copy(alpha = 0.55f)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Canvas(modifier = Modifier.size(width = 44.dp, height = 22.dp)) {
                                                        val rect = RectF(0f, 0f, size.width, size.height)
                                                        drawIntoCanvas { c ->
                                                            miniEqPainter.draw(
                                                                canvas = c.nativeCanvas,
                                                                style = style,
                                                                r = rect,
                                                                color = if (selected) AColor.WHITE else eqAccentArgb,
                                                                now = eqTick,
                                                                level = 1f,
                                                                alpha = 1f,
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = style.label,
                                                    style = Au.type.body.copy(
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = style.animDesc,
                                                    style = Au.type.small.copy(fontSize = 11.sp, lineHeight = 14.sp),
                                                    color = Au.colors.muted,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }

            // 2. Section: Ukuran (Lebar, Tinggi, Sudut)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Ukuran")
                MatteCard {
                    KapsulSliderRow(
                        icon = AuIcons.LinearScale,
                        title = "Lebar",
                        valueText = "${cfg.pillWidth.roundToInt()} dp",
                        value = cfg.pillWidth,
                        range = 80f..328f,
                        onDrag = { onDraft(cfg.copy(pillWidth = it)) },
                        onDone = {
                            save(IslandPrefs.PillWidth, it.roundToInt().toFloat())
                            onDraft(null)
                        },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    KapsulSliderRow(
                        icon = AuIcons.Fullscreen,
                        title = "Tinggi",
                        valueText = "${cfg.pillHeight.roundToInt()} dp",
                        value = cfg.pillHeight,
                        range = 24f..64f,
                        onDrag = { onDraft(cfg.copy(pillHeight = it)) },
                        onDone = {
                            save(IslandPrefs.PillHeight, it.roundToInt().toFloat())
                            onDraft(null)
                        },
                    )
                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    KapsulSliderRow(
                        icon = AuIcons.Crop,
                        title = "Sudut",
                        valueText = "${cfg.roundness.roundToInt()}%",
                        value = cfg.roundness,
                        range = 0f..100f,
                        onDrag = { onDraft(cfg.copy(roundness = it)) },
                        onDone = {
                            save(IslandPrefs.Roundness, it.roundToInt().toFloat())
                            onDraft(null)
                        },
                    )
                }
            }

            // 3. Section: Kamera depan (Menyatu dengan tepi atas + Celah lirik + Lebar celah)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Kamera depan")
                MatteCard {
                    // Menyatu dengan tepi atas
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    val next = if (cfg.attached) PositionMode.FLOATING else PositionMode.ATTACHED
                                    save(IslandPrefs.Mode, next)
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Dock)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Menyatu dengan tepi atas",
                                style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                color = Au.colors.text,
                            )
                            Text(
                                text = "Melingkari kamera depan",
                                style = Au.type.small.copy(fontSize = 12.sp),
                                color = Au.colors.muted,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        AuSwitch(
                            checked = cfg.attached,
                            onCheckedChange = { on ->
                                save(IslandPrefs.Mode, if (on) PositionMode.ATTACHED else PositionMode.FLOATING)
                            },
                        )
                    }

                    HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))

                    // Celah lirik: Mati | Otomatis | Atur
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(AuIcons.Crop)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Celah lirik",
                                style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                color = Au.colors.text,
                            )
                            SegmentedPillControl(
                                options = listOf("Mati", "Otomatis", "Atur"),
                                selectedIndex = gapMode,
                                onSelect = { idx ->
                                    when (idx) {
                                        0 -> {
                                            gapManual = false
                                            save(IslandPrefs.FitCamera, false)
                                        }
                                        1 -> {
                                            gapManual = false
                                            save(IslandPrefs.FitCamera, true)
                                            save(IslandPrefs.CameraGap, 36f)
                                        }
                                        else -> {
                                            gapManual = true
                                            save(IslandPrefs.FitCamera, true)
                                        }
                                    }
                                },
                            )
                        }
                    }

                    // Expandable Lebar celah slider when "Atur" is selected
                    AnimatedVisibility(
                        visible = gapMode == 2,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column {
                            HorizontalDivider(color = DividerHairline, modifier = Modifier.padding(horizontal = 16.dp))
                            KapsulSliderRow(
                                icon = AuIcons.Grid,
                                title = "Lebar celah",
                                valueText = "${cfg.cameraGap.roundToInt()} dp",
                                value = cfg.cameraGap,
                                range = 16f..80f,
                                onDrag = { onDraft(cfg.copy(cameraGap = it)) },
                                onDone = {
                                    save(IslandPrefs.CameraGap, it.roundToInt().toFloat())
                                    onDraft(null)
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SegmentedPillControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F2229))
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier =
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) Color(0xFF424652) else Color.Transparent)
                        .clickable { onSelect(idx) }
                        .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = Au.type.small.copy(fontSize = 12.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (selected) Color.White else Au.colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun KapsulSliderRow(
    icon: ImageVector,
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onDrag: (Float) -> Unit,
    onDone: (Float) -> Unit,
) {
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = Au.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = Au.colors.text,
                )
                Text(
                    text = valueText,
                    style = Au.type.small.copy(fontSize = 13.sp),
                    color = Au.colors.muted,
                )
            }
            AuSlider(
                value = if (dragging) local else value,
                onValueChange = {
                    dragging = true
                    local = it
                    onDrag(it)
                },
                onValueChangeFinished = {
                    dragging = false
                    onDone(local)
                },
                valueRange = range,
            )
        }
    }
}
