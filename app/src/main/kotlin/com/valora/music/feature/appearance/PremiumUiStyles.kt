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
import com.valora.music.ui.settings.AuAlert
import com.valora.music.ui.settings.DialogAction
import com.valora.music.ui.theme.Au
import com.valora.music.ui.theme.Palette

/**
 * 25 Flagship Premium Music UI Styles for VALORA.
 *
 * Each style defines a complete visual identity: curated surface/background/text/accent palette,
 * glass vs solid matte surface treatment, corner geometry scale, typography family/tracking/weight feel,
 * and motion feel. Applied reactively in ValoraTheme with zero app restart.
 */
@Immutable
data class PremiumUiTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val category: String,
    val dark: Boolean,
    val pureBlack: Boolean = false,
    val glass: Boolean = true,
    val iosMotion: Boolean = true,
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
        )

    fun toShapes(): Shapes {
        val s = cornerScale.coerceIn(0.4f, 1.45f)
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
    const val DEFAULT_ID = "default"

    val categories: List<String> = listOf("Semua", "Signature", "Glass & Neon", "Audiophile", "Editorial", "Atmosphere")

    val all: List<PremiumUiTheme> = listOf(
        // 1. Default (inherits user's base Theme + Color + Glass settings)
        PremiumUiTheme(
            id = DEFAULT_ID,
            name = "Valora Bawaan",
            tagline = "Ikuti tema & warna dasar",
            category = "Signature",
            dark = true,
            glass = true,
            cornerScale = 1.0f,
            background = Color(0xFF101010),
            surface = Color(0xFF171717),
            surfaceHigh = Color(0xFF202020),
            surfaceHigher = Color(0xFF2A2A2A),
            text = Color(0xFFFFFFFF),
            muted = Color(0xFFA2A2A2),
            faint = Color(0xFF6E6E6E),
            accent = Color(0xFFFFFFFF),
            onAccent = Color(0xFF101010),
            tertiary = Color(0xFF38BDF8),
        ),
        // 2. Obsidian Liquid
        PremiumUiTheme(
            id = "obsidian_glass",
            name = "Obsidian Liquid",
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
        // 3. Spatial Frost
        PremiumUiTheme(
            id = "apple_spatial",
            name = "Spatial Frost",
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
        // 4. Midnight Vinyl
        PremiumUiTheme(
            id = "midnight_vinyl",
            name = "Midnight Vinyl",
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
        // 5. Cyber Pulse
        PremiumUiTheme(
            id = "cyber_pulse",
            name = "Cyber Pulse",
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
        // 6. Velvet Rosé
        PremiumUiTheme(
            id = "velvet_rose",
            name = "Velvet Rosé",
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
        // 7. Emerald Hi-Fi
        PremiumUiTheme(
            id = "emerald_hifi",
            name = "Emerald Hi-Fi",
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
        // 8. Solar Amber
        PremiumUiTheme(
            id = "solar_amber",
            name = "Solar Amber",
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
        // 9. Arctic Porcelain (Light)
        PremiumUiTheme(
            id = "arctic_porcelain",
            name = "Arctic Porcelain",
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
        // 10. Sakura Silk (Light)
        PremiumUiTheme(
            id = "sakura_silk",
            name = "Sakura Silk",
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
        // 11. Nordic Slate
        PremiumUiTheme(
            id = "nordic_slate",
            name = "Nordic Slate",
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
        // 12. Crimson Stage
        PremiumUiTheme(
            id = "crimson_stage",
            name = "Crimson Stage",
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
        // 13. Matcha Zen (Light)
        PremiumUiTheme(
            id = "matcha_zen",
            name = "Matcha Zen",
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
        // 14. Synthwave '84
        PremiumUiTheme(
            id = "synthwave_84",
            name = "Synthwave '84",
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
        // 15. Champagne Luxe
        PremiumUiTheme(
            id = "champagne_luxe",
            name = "Champagne Luxe",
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
        // 16. Deep Abyss
        PremiumUiTheme(
            id = "deep_abyss",
            name = "Deep Abyss",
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
        // 17. Monochrome Ink (Light)
        PremiumUiTheme(
            id = "monochrome_ink",
            name = "Monochrome Ink",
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
        // 18. Terracotta Warm
        PremiumUiTheme(
            id = "terracotta_warm",
            name = "Terracotta Warm",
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
        // 19. Lavender Mist
        PremiumUiTheme(
            id = "lavender_mist",
            name = "Lavender Mist",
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
        // 20. Carbon Pro
        PremiumUiTheme(
            id = "carbon_pro",
            name = "Carbon Pro",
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
        // 21. Ivory Editorial (Light)
        PremiumUiTheme(
            id = "ivory_editorial",
            name = "Ivory Editorial",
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
        // 22. Aurora Borealis
        PremiumUiTheme(
            id = "aurora_borealis",
            name = "Aurora Borealis",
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
        // 23. Titanium Matte
        PremiumUiTheme(
            id = "titanium_matte",
            name = "Titanium Matte",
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
        // 24. Coffee House
        PremiumUiTheme(
            id = "coffee_house",
            name = "Coffee House",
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
        // 25. Ultra Violet
        PremiumUiTheme(
            id = "ultra_violet",
            name = "Ultra Violet",
            tagline = "AMOLED & ungu elektrik",
            category = "Glass & Neon",
            dark = true,
            pureBlack = true,
            glass = true,
            cornerScale = 1.15f,
            background = Color(0xFF05030A),
            surface = Color(0xFF110A21),
            surfaceHigh = Color(0xFF1B1033),
            surfaceHigher = Color(0xFF27184A),
            text = Color(0xFFF7F2FF),
            muted = Color(0xFFA997CF),
            faint = Color(0xFF6E5E94),
            accent = Color(0xFF9333EA),
            onAccent = Color(0xFFFFFFFF),
            tertiary = Color(0xFFC084FC),
        ),
    )

    fun byId(id: String): PremiumUiTheme = all.firstOrNull { it.id == id } ?: all.first()

    fun activeOrNull(id: String): PremiumUiTheme? = if (id == DEFAULT_ID) null else all.firstOrNull { it.id == id }
}

/**
 * Interactive 25-Style Premium Music UI Picker with live miniature player preview before applying.
 * Applies instantaneously via ValoraTheme with zero restart.
 */
@Composable
internal fun PremiumUiStyleDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val currentId by prefs.state(LookPrefs.PremiumUiStyle)
    var selectedId by remember(currentId) { mutableStateOf(currentId) }
    var selectedCategory by remember { mutableStateOf("Semua") }
    val preview = remember(selectedId) { PremiumUiStyles.byId(selectedId) }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == "Semua") PremiumUiStyles.all else PremiumUiStyles.all.filter { it.category == selectedCategory }
    }
    val c = Au.colors

    AuAlert(
        stringResource(R.string.look_premium_ui_style),
        null,
        listOf(
            DialogAction(stringResource(R.string.look_cancel)) {},
            DialogAction(stringResource(R.string.look_premium_ui_apply), main = true) {
                prefs.put(LookPrefs.PremiumUiStyle, selectedId)
                if (selectedId != PremiumUiStyles.DEFAULT_ID) {
                    prefs.put(LookPrefs.Style, if (preview.glass) DisplayStyle.GLASS else DisplayStyle.FLAT)
                }
            },
        ),
        onDismiss,
    ) {
        // Live miniature VALORA Music interface preview card
        MiniUiPreviewCard(preview)
        Spacer(Modifier.height(10.dp))

        // Category filter pills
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

        // 2-column visual style gallery (25 styles)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.heightIn(max = 285.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.id }) { item ->
                val isSelected = selectedId == item.id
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
                        .clickable { selectedId = item.id }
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
private fun MiniUiPreviewCard(style: PremiumUiTheme) {
    val cardCorner = (16f * style.cornerScale.coerceIn(0.6f, 1.3f)).dp
    val pillCorner = (12f * style.cornerScale.coerceIn(0.6f, 1.3f)).dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardCorner))
            .background(
                Brush.verticalGradient(
                    listOf(style.surfaceHigh.copy(alpha = if (style.glass) 0.92f else 1f), style.background),
                ),
            )
            .border(1.dp, style.text.copy(alpha = 0.14f), RoundedCornerShape(cardCorner))
            .padding(12.dp),
    ) {
        // Miniature top header + mode pill
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                style.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = style.fontFamily ?: FontFamily.Default,
                color = style.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(style.accent.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    "${if (style.dark) "Gelap" else "Terang"} · ${if (style.glass) "Kaca" else "Datar"}",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = style.accent,
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // Miniature Now Playing / Mini Player strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pillCorner))
                .background(style.surface)
                .border(1.dp, style.text.copy(alpha = 0.08f), RoundedCornerShape(pillCorner))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape((8f * style.cornerScale.coerceIn(0.5f, 1.3f)).dp))
                    .background(Brush.linearGradient(listOf(style.accent, style.tertiary))),
                contentAlignment = Alignment.Center,
            ) {
                Text("♪", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.onAccent)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "VALORA Studio Mix",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = style.fontFamily ?: FontFamily.Default,
                    color = style.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    style.tagline,
                    fontSize = 9.5.sp,
                    color = style.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(style.surfaceHigher)) {
                    Box(Modifier.fillMaxWidth(0.62f).height(3.dp).clip(RoundedCornerShape(50)).background(style.accent))
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(style.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text("▶", fontSize = 10.sp, color = style.onAccent)
            }
        }
    }
}
