package com.valora.music.feature.appearance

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valora.music.R
import com.valora.music.graph
import com.valora.music.ui.icons.IconFamily
import com.valora.music.ui.settings.AuAlert
import com.valora.music.ui.settings.DialogAction
import com.valora.music.ui.theme.Au
import com.valora.music.ui.theme.Palette

/**
 * 25 Flagship Music UI Display Styles bound directly to [DisplayStyle] ("Gaya tampilan").
 *
 * [DisplayStyle.FLAT] and [DisplayStyle.GLASS] keep [overrideTheme] = false so they inherit
 * the user's base Theme + Color settings cleanly. The other 23 flagship styles apply a complete
 * curated visual identity (palette, glass/matte treatment, corner geometry, typography feel)
 * reactively across every screen with zero app restart.
 */
@Immutable
data class DisplayStyleSpec(
    val style: DisplayStyle,
    val tagline: String,
    val category: String,
    val overrideTheme: Boolean = true,
    val dark: Boolean = true,
    val pureBlack: Boolean = false,
    val glass: Boolean = style.isGlass,
    val cornerScale: Float = 1f,
    val fontFamily: FontFamily? = null,
    val weightDelta: Int = 0,
    val trackingDeltaSp: Float = 0f,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHigher: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val onAccent: Color,
    val tertiary: Color,
) {
    val name: String get() = style.label

    fun toPalette(): Palette =
        Palette(
            background = background,
            surface = surface,
            surfaceHigh = surfaceHigh,
            surfaceHigher = surfaceHigher,
            line = if (dark) Color.White.copy(alpha = 0.13f) else text.copy(alpha = 0.10f),
            text = text,
            muted = muted,
            faint = faint,
            accent = accent,
            accentSoft = accent.copy(alpha = if (dark) 0.20f else 0.14f),
            onAccent = onAccent,
            scrim = if (dark) Color(0xAA000000) else Color(0x660B1018),
            error = if (dark) Color(0xFFFF8A80) else Color(0xFFC62828),
            dark = dark,
            pureBlack = pureBlack,
            neutral = false,
            tertiary = tertiary,
            sheet = surface,
            sheetGroup = surfaceHigh,
            onError = if (dark) Color(0xFF101010) else Color.White,
            errorContainer = if (dark) Color(0xFF2C1719) else Color(0xFFF3DCDF),
            success = if (dark) Color(0xFF34D399) else Color(0xFF15803D),
            warning = if (dark) Color(0xFFFBBF24) else Color(0xFFB45309),
            info = if (dark) Color(0xFF38BDF8) else Color(0xFF0369A1),
        )

    fun toShapes(): Shapes {
        val s = cornerScale.coerceIn(0.45f, 1.45f)
        return Shapes(
            extraSmall = RoundedCornerShape((4f * s).dp),
            small = RoundedCornerShape((8f * s).dp),
            medium = RoundedCornerShape((12f * s).dp),
            large = RoundedCornerShape((16f * s).dp),
            extraLarge = RoundedCornerShape((24f * s).dp),
        )
    }
}

object PremiumUiStyles {
    val categories: List<String> = listOf("Semua", "Dasar", "Signature", "Glass & Neon", "Audiophile", "Editorial", "Atmosphere")

    val all: List<DisplayStyleSpec> = listOf(
        // 1. Datar (Base flat mode — inherits user Theme & Color)
        DisplayStyleSpec(
            style = DisplayStyle.FLAT,
            tagline = "Matte bersih sesuai tema dasar",
            category = "Dasar",
            overrideTheme = false,
            dark = true,
            glass = false,
            cornerScale = 0.95f,
            background = Color(0xFF121212),
            surface = Color(0xFF1B1B1B),
            surfaceHigh = Color(0xFF242424),
            surfaceHigher = Color(0xFF2F2F2F),
            text = Color(0xFFFFFFFF),
            muted = Color(0xFFA0A0A0),
            faint = Color(0xFF6B6B6B),
            accent = Color(0xFFE5E5E5),
            onAccent = Color(0xFF121212),
            tertiary = Color(0xFF94A3B8),
        ),
        // 2. Kaca (Base glass mode — inherits user Theme & Color)
        DisplayStyleSpec(
            style = DisplayStyle.GLASS,
            tagline = "Kaca buram sesuai tema dasar",
            category = "Dasar",
            overrideTheme = false,
            dark = true,
            glass = true,
            cornerScale = 1.1f,
            background = Color(0xFF101216),
            surface = Color(0xFF181B22),
            surfaceHigh = Color(0xFF222731),
            surfaceHigher = Color(0xFF2E3542),
            text = Color(0xFFFFFFFF),
            muted = Color(0xFFA4AAB8),
            faint = Color(0xFF6F7685),
            accent = Color(0xFFFFFFFF),
            onAccent = Color(0xFF101216),
            tertiary = Color(0xFF38BDF8),
        ),
        // 3. Obsidian Liquid
        DisplayStyleSpec(
            style = DisplayStyle.OBSIDIAN_LIQUID,
            tagline = "AMOLED pekat & perak es",
            category = "Signature",
            dark = true,
            pureBlack = true,
            glass = true,
            cornerScale = 1.25f,
            background = Color(0xFF000000),
            surface = Color(0xFF0C0E14),
            surfaceHigh = Color(0xFF151923),
            surfaceHigher = Color(0xFF1F2534),
            text = Color(0xFFF4F7FF),
            muted = Color(0xFF98A4BC),
            faint = Color(0xFF5F6B82),
            accent = Color(0xFFDCE8FF),
            onAccent = Color(0xFF05070B),
            tertiary = Color(0xFF7DD3FC),
        ),
        // 4. Spatial Frost
        DisplayStyleSpec(
            style = DisplayStyle.SPATIAL_FROST,
            tagline = "Kaca iOS Spatial & rosé",
            category = "Glass & Neon",
            dark = true,
            glass = true,
            cornerScale = 1.2f,
            background = Color(0xFF11131A),
            surface = Color(0xFF191C26),
            surfaceHigh = Color(0xFF232836),
            surfaceHigher = Color(0xFF2E3446),
            text = Color(0xFFF8FAFC),
            muted = Color(0xFFA1A8BC),
            faint = Color(0xFF697086),
            accent = Color(0xFFFA2D48),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFFFF758F),
        ),
        // 5. Midnight Vinyl
        DisplayStyleSpec(
            style = DisplayStyle.MIDNIGHT_VINYL,
            tagline = "Studio arang & emas analog",
            category = "Audiophile",
            dark = true,
            glass = false,
            cornerScale = 0.85f,
            fontFamily = FontFamily.Serif,
            background = Color(0xFF12100E),
            surface = Color(0xFF1B1815),
            surfaceHigh = Color(0xFF25201B),
            surfaceHigher = Color(0xFF322B24),
            text = Color(0xFFF7EFE4),
            muted = Color(0xFFB5A897),
            faint = Color(0xFF7B6F61),
            accent = Color(0xFFE0B860),
            onAccent = Color(0xFF18130B),
            tertiary = Color(0xFFD97706),
        ),
        // 6. Cyber Pulse
        DisplayStyleSpec(
            style = DisplayStyle.CYBER_PULSE,
            tagline = "Indigo gelap & cyan elektrik",
            category = "Glass & Neon",
            dark = true,
            glass = true,
            cornerScale = 0.65f,
            fontFamily = FontFamily.Monospace,
            trackingDeltaSp = 0.2f,
            background = Color(0xFF060913),
            surface = Color(0xFF0D1326),
            surfaceHigh = Color(0xFF151E3A),
            surfaceHigher = Color(0xFF1E2B50),
            text = Color(0xFFE6FAFF),
            muted = Color(0xFF88A9C4),
            faint = Color(0xFF53708C),
            accent = Color(0xFF00F5D4),
            onAccent = Color(0xFF041714),
            tertiary = Color(0xFF38BDF8),
        ),
        // 7. Velvet Rosé
        DisplayStyleSpec(
            style = DisplayStyle.VELVET_ROSE,
            tagline = "Burgundy malam & mawar",
            category = "Atmosphere",
            dark = true,
            glass = true,
            cornerScale = 1.2f,
            background = Color(0xFF170B11),
            surface = Color(0xFF23111A),
            surfaceHigh = Color(0xFF311824),
            surfaceHigher = Color(0xFF422131),
            text = Color(0xFFFFF0F5),
            muted = Color(0xFFC99EB0),
            faint = Color(0xFF8C6275),
            accent = Color(0xFFFF85A8),
            onAccent = Color(0xFF260914),
            tertiary = Color(0xFFF472B6),
        ),
        // 8. Emerald Hi-Fi
        DisplayStyleSpec(
            style = DisplayStyle.EMERALD_HIFI,
            tagline = "Mastering hijau zamrud",
            category = "Audiophile",
            dark = true,
            glass = false,
            cornerScale = 0.8f,
            background = Color(0xFF081410),
            surface = Color(0xFF10211B),
            surfaceHigh = Color(0xFF172F27),
            surfaceHigher = Color(0xFF204035),
            text = Color(0xFFECFDF5),
            muted = Color(0xFF94BBA9),
            faint = Color(0xFF5A806E),
            accent = Color(0xFF10B981),
            onAccent = Color(0xFF041B12),
            tertiary = Color(0xFF34D399),
        ),
        // 9. Solar Amber
        DisplayStyleSpec(
            style = DisplayStyle.SOLAR_AMBER,
            tagline = "Hangat tabung amplifier",
            category = "Audiophile",
            dark = true,
            glass = false,
            cornerScale = 0.9f,
            background = Color(0xFF140F0A),
            surface = Color(0xFF1F1710),
            surfaceHigh = Color(0xFF2C2117),
            surfaceHigher = Color(0xFF3A2B1D),
            text = Color(0xFFFFF7ED),
            muted = Color(0xFFC2A88B),
            faint = Color(0xFF856E55),
            accent = Color(0xFFF59E0B),
            onAccent = Color(0xFF1E1202),
            tertiary = Color(0xFFFB923C),
        ),
        // 10. Arctic Porcelain (Light)
        DisplayStyleSpec(
            style = DisplayStyle.ARCTIC_PORCELAIN,
            tagline = "Terang bersih & biru kobalt",
            category = "Editorial",
            dark = false,
            glass = true,
            cornerScale = 1.15f,
            background = Color(0xFFF2F6FC),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFE6EEF9),
            surfaceHigher = Color(0xFFD6E3F5),
            text = Color(0xFF0C1829),
            muted = Color(0xFF4B5E78),
            faint = Color(0xFF7B8FA8),
            accent = Color(0xFF2563EB),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFF0EA5E9),
        ),
        // 11. Sakura Silk (Light)
        DisplayStyleSpec(
            style = DisplayStyle.SAKURA_SILK,
            tagline = "Krem sakura lembut & halus",
            category = "Editorial",
            dark = false,
            glass = true,
            cornerScale = 1.3f,
            background = Color(0xFFFDF5F7),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFF9E6EC),
            surfaceHigher = Color(0xFFF2D4DE),
            text = Color(0xFF2B121B),
            muted = Color(0xFF754E5C),
            faint = Color(0xFFA67F8D),
            accent = Color(0xFFDB2777),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFFF43F5E),
        ),
        // 12. Nordic Slate
        DisplayStyleSpec(
            style = DisplayStyle.NORDIC_SLATE,
            tagline = "Biru-abu Skandinavia tenang",
            category = "Glass & Neon",
            dark = true,
            glass = true,
            cornerScale = 1.1f,
            trackingDeltaSp = 0.15f,
            background = Color(0xFF0F1722),
            surface = Color(0xFF172231),
            surfaceHigh = Color(0xFF202E42),
            surfaceHigher = Color(0xFF2B3D56),
            text = Color(0xFFF1F5F9),
            muted = Color(0xFF94A3B8),
            faint = Color(0xFF64748B),
            accent = Color(0xFF7DD3FC),
            onAccent = Color(0xFF082032),
            tertiary = Color(0xFF38BDF8),
        ),
        // 13. Crimson Stage
        DisplayStyleSpec(
            style = DisplayStyle.CRIMSON_STAGE,
            tagline = "Panggung konser merah tegas",
            category = "Signature",
            dark = true,
            pureBlack = true,
            glass = false,
            cornerScale = 0.75f,
            weightDelta = 1,
            background = Color(0xFF0A0607),
            surface = Color(0xFF170D10),
            surfaceHigh = Color(0xFF241418),
            surfaceHigher = Color(0xFF331B21),
            text = Color(0xFFFFF5F5),
            muted = Color(0xFFC49A9F),
            faint = Color(0xFF875F64),
            accent = Color(0xFFE11D48),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFFFB7185),
        ),
        // 14. Matcha Zen (Light)
        DisplayStyleSpec(
            style = DisplayStyle.MATCHA_ZEN,
            tagline = "Kertas teh hijau & serif",
            category = "Editorial",
            dark = false,
            glass = false,
            cornerScale = 1.0f,
            fontFamily = FontFamily.Serif,
            background = Color(0xFFF3F6F0),
            surface = Color(0xFFFAFDF8),
            surfaceHigh = Color(0xFFE6EDE0),
            surfaceHigher = Color(0xFFD6E2CC),
            text = Color(0xFF18261A),
            muted = Color(0xFF4C634F),
            faint = Color(0xFF7B917E),
            accent = Color(0xFF2E6F40),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFF4D7C0F),
        ),
        // 15. Synthwave '84
        DisplayStyleSpec(
            style = DisplayStyle.SYNTHWAVE_84,
            tagline = "Ungu malam & magenta retro",
            category = "Glass & Neon",
            dark = true,
            glass = true,
            cornerScale = 0.9f,
            background = Color(0xFF120824),
            surface = Color(0xFF1D0E38),
            surfaceHigh = Color(0xFF2B164F),
            surfaceHigher = Color(0xFF3B1F69),
            text = Color(0xFFFDF4FF),
            muted = Color(0xFFC0A6DE),
            faint = Color(0xFF856BA6),
            accent = Color(0xFFFF2E93),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFF22D3EE),
        ),
        // 16. Champagne Luxe
        DisplayStyleSpec(
            style = DisplayStyle.CHAMPAGNE_LUXE,
            tagline = "Mewah gelap & sampanye emas",
            category = "Signature",
            dark = true,
            glass = true,
            cornerScale = 1.05f,
            fontFamily = FontFamily.Serif,
            background = Color(0xFF110F0D),
            surface = Color(0xFF1B1814),
            surfaceHigh = Color(0xFF27221C),
            surfaceHigher = Color(0xFF352E26),
            text = Color(0xFFFDF8EE),
            muted = Color(0xFFBBAE98),
            faint = Color(0xFF827562),
            accent = Color(0xFFF3D59B),
            onAccent = Color(0xFF1C160C),
            tertiary = Color(0xFFE5B869),
        ),
        // 17. Deep Abyss
        DisplayStyleSpec(
            style = DisplayStyle.DEEP_ABYSS,
            tagline = "Laut dalam bioluminesens",
            category = "Atmosphere",
            dark = true,
            glass = true,
            cornerScale = 1.2f,
            background = Color(0xFF04101C),
            surface = Color(0xFF081C2E),
            surfaceHigh = Color(0xFF0E2942),
            surfaceHigher = Color(0xFF153858),
            text = Color(0xFFE8F6FF),
            muted = Color(0xFF86B2D1),
            faint = Color(0xFF517C9B),
            accent = Color(0xFF22D3EE),
            onAccent = Color(0xFF031921),
            tertiary = Color(0xFF38BDF8),
        ),
        // 18. Monochrome Ink (Light)
        DisplayStyleSpec(
            style = DisplayStyle.MONOCHROME_INK,
            tagline = "Editorial hitam-putih tajam",
            category = "Editorial",
            dark = false,
            glass = false,
            cornerScale = 0.5f,
            weightDelta = 1,
            background = Color(0xFFF6F6F4),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFEAEAE6),
            surfaceHigher = Color(0xFFDDDDD8),
            text = Color(0xFF0B0B0B),
            muted = Color(0xFF4A4A48),
            faint = Color(0xFF7D7D79),
            accent = Color(0xFF111111),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFF3F3F46),
        ),
        // 19. Terracotta Warm
        DisplayStyleSpec(
            style = DisplayStyle.TERRACOTTA_WARM,
            tagline = "Akustik hangat tanah liat",
            category = "Atmosphere",
            dark = true,
            glass = false,
            cornerScale = 1.1f,
            background = Color(0xFF1A110E),
            surface = Color(0xFF261915),
            surfaceHigh = Color(0xFF36231D),
            surfaceHigher = Color(0xFF472F27),
            text = Color(0xFFFDF3EE),
            muted = Color(0xFFC9A699),
            faint = Color(0xFF8F6E63),
            accent = Color(0xFFE07A5F),
            onAccent = Color(0xFF210C07),
            tertiary = Color(0xFFF2CC8F),
        ),
        // 20. Lavender Mist
        DisplayStyleSpec(
            style = DisplayStyle.LAVENDER_MIST,
            tagline = "Ungu lembut & kaca pastel",
            category = "Glass & Neon",
            dark = true,
            glass = true,
            cornerScale = 1.3f,
            background = Color(0xFF13101D),
            surface = Color(0xFF1C172B),
            surfaceHigh = Color(0xFF28213D),
            surfaceHigher = Color(0xFF362D52),
            text = Color(0xFFF6F2FF),
            muted = Color(0xFFB5A9D4),
            faint = Color(0xFF7D709E),
            accent = Color(0xFFC4B5FD),
            onAccent = Color(0xFF1D1338),
            tertiary = Color(0xFFA78BFA),
        ),
        // 21. Carbon Pro
        DisplayStyleSpec(
            style = DisplayStyle.CARBON_PRO,
            tagline = "Instrumen karbon & oranye",
            category = "Audiophile",
            dark = true,
            glass = false,
            cornerScale = 0.6f,
            background = Color(0xFF111214),
            surface = Color(0xFF1A1C20),
            surfaceHigh = Color(0xFF24272D),
            surfaceHigher = Color(0xFF2F333B),
            text = Color(0xFFF4F5F7),
            muted = Color(0xFF9EA3AE),
            faint = Color(0xFF696E78),
            accent = Color(0xFFFF5722),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFFFF8A65),
        ),
        // 22. Ivory Editorial (Light)
        DisplayStyleSpec(
            style = DisplayStyle.IVORY_EDITORIAL,
            tagline = "Majalah musik gading klasik",
            category = "Editorial",
            dark = false,
            glass = false,
            cornerScale = 0.8f,
            fontFamily = FontFamily.Serif,
            background = Color(0xFFF8F4EC),
            surface = Color(0xFFFFFBF3),
            surfaceHigh = Color(0xFFEDE5D5),
            surfaceHigher = Color(0xFFE0D5C0),
            text = Color(0xFF231C14),
            muted = Color(0xFF685A48),
            faint = Color(0xFF998974),
            accent = Color(0xFF8C4A27),
            onAccent = Color(0xFFFFFBF3),
            tertiary = Color(0xFFB45309),
        ),
        // 23. Aurora Borealis
        DisplayStyleSpec(
            style = DisplayStyle.AURORA_BOREALIS,
            tagline = "Langit kutub & mint bercahaya",
            category = "Atmosphere",
            dark = true,
            glass = true,
            cornerScale = 1.2f,
            background = Color(0xFF07131A),
            surface = Color(0xFF0D1F29),
            surfaceHigh = Color(0xFF142D3B),
            surfaceHigher = Color(0xFF1D3E50),
            text = Color(0xFFECFEFF),
            muted = Color(0xFF8FC4C9),
            faint = Color(0xFF568B91),
            accent = Color(0xFF2DD4BF),
            onAccent = Color(0xFF04221F),
            tertiary = Color(0xFF818CF8),
        ),
        // 24. Titanium Matte
        DisplayStyleSpec(
            style = DisplayStyle.TITANIUM_MATTE,
            tagline = "Matte industrial tanpa blur",
            category = "Signature",
            dark = true,
            glass = false,
            cornerScale = 0.85f,
            background = Color(0xFF16181C),
            surface = Color(0xFF202329),
            surfaceHigh = Color(0xFF2B2F37),
            surfaceHigher = Color(0xFF373C46),
            text = Color(0xFFF2F4F8),
            muted = Color(0xFFA5ABB8),
            faint = Color(0xFF707684),
            accent = Color(0xFFC8D0DC),
            onAccent = Color(0xFF14171C),
            tertiary = Color(0xFF94A3B8),
        ),
        // 25. Coffee House
        DisplayStyleSpec(
            style = DisplayStyle.COFFEE_HOUSE,
            tagline = "Kopi sangrai & karamel hangat",
            category = "Atmosphere",
            dark = true,
            glass = false,
            cornerScale = 1.05f,
            background = Color(0xFF16110D),
            surface = Color(0xFF221A14),
            surfaceHigh = Color(0xFF30241C),
            surfaceHigher = Color(0xFF403126),
            text = Color(0xFFFAF3EB),
            muted = Color(0xFFC2AE9B),
            faint = Color(0xFF877362),
            accent = Color(0xFFD49A6A),
            onAccent = Color(0xFF1F140B),
            tertiary = Color(0xFFE6B88A),
        ),
    )

    private val byStyleMap: Map<DisplayStyle, DisplayStyleSpec> = all.associateBy { it.style }

    fun specOf(style: DisplayStyle): DisplayStyleSpec = byStyleMap[style] ?: all.first()

    /** Returns the overriding theme spec for flagship styles, or null for base FLAT / GLASS. */
    fun themeOverrideOrNull(style: DisplayStyle): DisplayStyleSpec? = byStyleMap[style]?.takeIf { it.overrideTheme }
}

/**
 * Interactive 25-Style "Gaya tampilan" picker with live miniature VALORA Music interface preview.
 * Applies instantaneously across all screens without restarting the app.
 */
@Composable
internal fun DisplayStyleDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val current by prefs.state(LookPrefs.Style)
    var selected by remember(current) { mutableStateOf(current) }
    var selectedCategory by remember { mutableStateOf("Semua") }
    val preview = remember(selected) { PremiumUiStyles.specOf(selected) }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == "Semua") PremiumUiStyles.all else PremiumUiStyles.all.filter { it.category == selectedCategory }
    }
    val c = Au.colors

    AuAlert(
        stringResource(R.string.look_display_style),
        null,
        listOf(
            DialogAction(stringResource(R.string.look_cancel)) {},
            DialogAction(stringResource(R.string.look_ok), main = true) {
                if (selected == DisplayStyle.GLASS && current != DisplayStyle.GLASS && prefs.now(LookPrefs.IconsPicked) == null) {
                    prefs.put(LookPrefs.Icons, IconStyle.IOS)
                }
                prefs.put(LookPrefs.Style, selected)
            },
        ),
        onDismiss,
    ) {
        MiniUiPreviewCard(preview)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PremiumUiStyles.categories.forEach { cat ->
                val active = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) c.accent else c.surfaceHigh)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        cat,
                        style = Au.type.caption.copy(fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                        color = if (active) c.onAccent else c.muted,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.heightIn(max = 285.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.style.name }) { item ->
                val isSelected = selected == item.style
                val cardR = (14f * item.cornerScale.coerceIn(0.65f, 1.25f)).dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardR))
                        .background(item.background)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) c.text else item.text.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(cardR),
                        )
                        .clickable { selected = item.style }
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(item.accent))
                        Box(Modifier.size(10.dp).clip(CircleShape).background(item.tertiary))
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (item.glass) "Kaca" else "Datar",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = item.muted,
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        item.name,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = item.fontFamily ?: FontFamily.Default,
                        color = item.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.tagline,
                        fontSize = 10.sp,
                        color = item.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniUiPreviewCard(spec: DisplayStyleSpec) {
    val cardCorner = (16f * spec.cornerScale.coerceIn(0.6f, 1.3f)).dp
    val pillCorner = (12f * spec.cornerScale.coerceIn(0.6f, 1.3f)).dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardCorner))
            .background(
                Brush.verticalGradient(
                    listOf(spec.surfaceHigh.copy(alpha = if (spec.glass) 0.92f else 1f), spec.background),
                ),
            )
            .border(1.dp, spec.text.copy(alpha = 0.14f), RoundedCornerShape(cardCorner))
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                spec.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = spec.fontFamily ?: FontFamily.Default,
                color = spec.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(spec.accent.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    if (!spec.overrideTheme) {
                        "Tema dasar · ${if (spec.glass) "Kaca" else "Datar"}"
                    } else {
                        "${if (spec.dark) "Gelap" else "Terang"} · ${if (spec.glass) "Kaca" else "Datar"}"
                    },
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = spec.accent,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // Miniature Music Mini-Player bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pillCorner))
                .background(spec.surface.copy(alpha = if (spec.glass) 0.88f else 1f))
                .border(1.dp, spec.text.copy(alpha = 0.08f), RoundedCornerShape(pillCorner))
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape((8f * spec.cornerScale.coerceIn(0.6f, 1.25f)).dp))
                    .background(Brush.linearGradient(listOf(spec.accent, spec.tertiary))),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "VALORA Music",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = spec.fontFamily ?: FontFamily.Default,
                    color = spec.text,
                    maxLines = 1,
                )
                Text(
                    spec.tagline,
                    fontSize = 9.5.sp,
                    color = spec.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(spec.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text("▶", fontSize = 9.sp, color = spec.onAccent)
            }
        }
        Spacer(Modifier.height(6.dp))
        // Miniature progress track
        Box(
            Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(spec.surfaceHigher),
        ) {
            Box(Modifier.fillMaxWidth(0.62f).height(3.dp).clip(RoundedCornerShape(50)).background(spec.accent))
        }
    }
}

private val iconPreviewKeys = listOf("home", "search", "music", "heart", "play", "settings")
private val iconCardKeys = listOf("home", "music", "heart")
private val iconCategories = listOf("Semua", "Klasik", "Garis", "Duotone", "Bingkai", "Khusus")

private fun iconCategoryOf(style: IconStyle): String =
    when (style) {
        IconStyle.LINE, IconStyle.IOS, IconStyle.ROUND -> "Klasik"
        IconStyle.HAIRLINE, IconStyle.BOLD_LINE, IconStyle.SHARP_TECH, IconStyle.SOFT_PILL, IconStyle.EDITORIAL_SLIM -> "Garis"
        IconStyle.DUOTONE_SOFT, IconStyle.DUOTONE_IOS, IconStyle.DUOTONE_BOLD, IconStyle.NEON_DOUBLE -> "Duotone"
        IconStyle.SQUIRCLE_BADGE, IconStyle.CIRCLE_RING, IconStyle.CIRCLE_FILLED, IconStyle.DIAMOND_FRAME, IconStyle.STUDIO_PRO, IconStyle.GLASS_FROST -> "Bingkai"
        IconStyle.SOLID_MINIMAL, IconStyle.RETRO_PIXEL, IconStyle.BRUTALIST, IconStyle.COMPACT_MICRO, IconStyle.EXPRESSIVE_XL, IconStyle.MONO_INK, IconStyle.DYNAMIC_SLANT -> "Khusus"
    }

/**
 * Interactive 25-Style "Gaya ikon" picker with live 6-icon vector preview strip before applying.
 * Applies instantaneously across navigation, player, library, and settings with zero restart.
 */
@Composable
internal fun IconStyleDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val current by prefs.state(LookPrefs.Icons)
    var selected by remember(current) { mutableStateOf(current) }
    var selectedCategory by remember { mutableStateOf("Semua") }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == "Semua") IconStyle.entries else IconStyle.entries.filter { iconCategoryOf(it) == selectedCategory }
    }
    val c = Au.colors

    AuAlert(
        stringResource(R.string.look_icon_style),
        null,
        listOf(
            DialogAction(stringResource(R.string.look_cancel)) {},
            DialogAction(stringResource(R.string.look_ok), main = true) {
                IconFamily.style = selected
                prefs.put(LookPrefs.Icons, selected)
            },
        ),
        onDismiss,
    ) {
        // Live 6-icon vector preview card (standard 24dp + compact 16dp clarity strip)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceHigh)
                .border(1.dp, c.line, RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        selected.label,
                        style = Au.type.item.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        selected.subtitle,
                        style = Au.type.caption.copy(fontSize = 10.5.sp),
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        iconCategoryOf(selected),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                iconPreviewKeys.forEachIndexed { idx, key ->
                    val vec = remember(selected, key) { IconFamily.previewOf(selected, key) }
                    Icon(
                        imageVector = vec,
                        contentDescription = null,
                        tint = if (idx == 0 || idx == 4) c.accent else c.text,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Category filter pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            iconCategories.forEach { cat ->
                val active = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) c.accent else c.surfaceHigh)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        cat,
                        style = Au.type.caption.copy(fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                        color = if (active) c.onAccent else c.muted,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // 2-column gallery of all 25 in-app icon styles
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.heightIn(max = 285.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.name }) { item ->
                val isSelected = selected == item
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) c.surfaceHigher else c.surface)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) c.accent else c.line,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { selected = item }
                        .padding(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        iconCardKeys.forEachIndexed { idx, key ->
                            val vec = remember(item, key) { IconFamily.previewOf(item, key) }
                            Icon(
                                imageVector = vec,
                                contentDescription = null,
                                tint = if (isSelected && idx == 0) c.accent else c.text,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        item.label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.subtitle,
                        fontSize = 10.sp,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
