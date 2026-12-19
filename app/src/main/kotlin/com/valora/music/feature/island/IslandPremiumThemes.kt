package com.valora.music.feature.island

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class IslandPremiumCategory(val title: String) {
    MINIMALIST_GLASS("Minimalis & Luxury Glass"),
    METALLIC_HOROLOGY("Metalik & Horologi"),
    FUTURISTIC_CYBER("Futuristik & Cyber Neon"),
    REACTIVE_DYNAMIC("Reaktif & Dinamis"),
    COSMIC_EXCLUSIVE("Kosmik & Elemen Eksklusif"),
}

/** 25 premium Dynamic Island styles grouped into 5 categories, persisted via IslandPrefs.PremiumTheme. */
enum class IslandPremiumTheme(
    val label: String,
    val desc: String,
    val category: IslandPremiumCategory,
) {
    NONE("Standar", "Menggunakan gaya dasar", IslandPremiumCategory.MINIMALIST_GLASS),

    // 1. Minimalis & Luxury Glass
    LIQUID_OBSIDIAN("Liquid Obsidian", "Kaca hitam pekat dengan pantulan atas halus", IslandPremiumCategory.MINIMALIST_GLASS),
    FROSTED_CRYSTAL("Frosted Crystal", "Glassmorphism buram dengan border putih 1dp", IslandPremiumCategory.MINIMALIST_GLASS),
    MATTE_CERAMIC("Matte Ceramic", "Keramik matte gelap bertekstur sangat halus", IslandPremiumCategory.MINIMALIST_GLASS),
    PEARL_IRIDESCENT("Pearl Iridescent", "Kilau mutiara perak-pastel bergeser lembut", IslandPremiumCategory.MINIMALIST_GLASS),
    SMOKED_SAPPHIRE("Smoked Sapphire", "Kaca safir pekat dengan bias cahaya dalam", IslandPremiumCategory.MINIMALIST_GLASS),

    // 2. Metalik & Horologi
    BRUSHED_TITANIUM("Brushed Titanium", "Bingkai logam titanium sikat berkilau dingin", IslandPremiumCategory.METALLIC_HOROLOGY),
    CHAMPAGNE_GOLD_TRIM("Champagne Gold Trim", "Hitam pekat dengan border emas shimmer", IslandPremiumCategory.METALLIC_HOROLOGY),
    ROSE_GOLD_CARBON("Rose Gold Carbon", "Pola serat karbon dengan aksen rose gold", IslandPremiumCategory.METALLIC_HOROLOGY),
    LIQUID_MERCURY("Liquid Mercury", "Pinggiran perak cair metalik mengalir halus", IslandPremiumCategory.METALLIC_HOROLOGY),
    EMERALD_BEZEL("Emerald Bezel", "Hitam dalam dengan cincin hijau zamrud", IslandPremiumCategory.METALLIC_HOROLOGY),

    // 3. Futuristik & Cyber Neon
    CYBER_PULSE_RIM("Cyber Pulse Rim", "Garis tepi neon cyan-violet berdenyut halus", IslandPremiumCategory.FUTURISTIC_CYBER),
    HOLOGRAPHIC_PRISM("Holographic Prism", "Border gradien prismatik berputar perlahan", IslandPremiumCategory.FUTURISTIC_CYBER),
    HUD_TACTICAL("HUD Tactical", "Kokpit mikro-grid dengan aksen sudut presisi", IslandPremiumCategory.FUTURISTIC_CYBER),
    SYNTHWAVE_HORIZON("Synthwave Horizon", "Gradien magenta ke biru elektrik berpendar", IslandPremiumCategory.FUTURISTIC_CYBER),
    QUANTUM_CIRCUIT("Quantum Circuit", "Jalur sirkuit mikro menyala saat aktif", IslandPremiumCategory.FUTURISTIC_CYBER),

    // 4. Reaktif & Dinamis
    AMBIENT_AURA("Ambient Aura", "Pendaran warna dominan sampul di balik kapsul", IslandPremiumCategory.REACTIVE_DYNAMIC),
    FLUID_SOUNDWAVE("Fluid Soundwave", "Gelombang audio cair mengalir saat musik diputar", IslandPremiumCategory.REACTIVE_DYNAMIC),
    AURORA_BOREALIS("Aurora Borealis", "Pita cahaya hijau, biru & ungu melintas pelan", IslandPremiumCategory.REACTIVE_DYNAMIC),
    MAGNETIC_PARTICLES("Magnetic Particles", "Partikel cahaya mikro bergerak responsif", IslandPremiumCategory.REACTIVE_DYNAMIC),
    HEARTBEAT_LINE("Heartbeat Line", "Garis gelombang detak cahaya di tepi bawah", IslandPremiumCategory.REACTIVE_DYNAMIC),

    // 5. Kosmik & Elemen Eksklusif
    SOLAR_ECLIPSE("Solar Eclipse", "Hitam pekat dengan korona emas di satu sisi", IslandPremiumCategory.COSMIC_EXCLUSIVE),
    NEBULA_DUST("Nebula Dust", "Debu bintang berkilau & kabut ungu-biru", IslandPremiumCategory.COSMIC_EXCLUSIVE),
    MOLTEN_MAGMA("Molten Magma", "Aliran cahaya magma oranye-merah di tepi", IslandPremiumCategory.COSMIC_EXCLUSIVE),
    ARCTIC_FROST("Arctic Frost", "Tekstur kristal es halus berkilau biru dingin", IslandPremiumCategory.COSMIC_EXCLUSIVE),
    DIMENSIONAL_VOID("Dimensional Void", "Kedalaman 3D dengan cincin ungu gelap", IslandPremiumCategory.COSMIC_EXCLUSIVE),
    ;

    companion object {
        val selectable: List<IslandPremiumTheme> = entries.filter { it != NONE }
        fun byCategory(cat: IslandPremiumCategory): List<IslandPremiumTheme> = selectable.filter { it.category == cat }
    }
}

private fun premAlpha(color: Int, a: Float): Int =
    Color.argb((a.coerceIn(0f, 1f) * 255f).toInt(), Color.red(color), Color.green(color), Color.blue(color))

private fun premBlend(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    val al = (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt()
    val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt()
    val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt()
    val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
    return Color.argb(al, r, g, bl)
}

/** High-contrast color resolution for every one of the 25 premium themes. */
internal fun resolvePremiumColors(
    theme: IslandPremiumTheme,
    config: IslandConfig,
    palette: CoverPalette?,
    appAccent: Int,
): IslandColors {
    val coverAcc = palette?.vibrant ?: appAccent
    val (top, mid, bot, text0, accent0, border0, glow0, isLight) =
        when (theme) {
            IslandPremiumTheme.LIQUID_OBSIDIAN ->
                ThemePalette(0xF00D0F14.toInt(), 0xF507080B.toInt(), 0xFA040507.toInt(), Color.WHITE, 0xFFE2E8F0.toInt(), 0x38FFFFFF, 0xFF94A3B8.toInt(), false)
            IslandPremiumTheme.FROSTED_CRYSTAL ->
                ThemePalette(0xD62A313D.toInt(), 0xD61C222B.toInt(), 0xDE141820.toInt(), Color.WHITE, 0xFFE6F4FF.toInt(), 0x66FFFFFF, 0xFFCBD5E1.toInt(), false)
            IslandPremiumTheme.MATTE_CERAMIC ->
                ThemePalette(0xFF1A1B1F.toInt(), 0xFF16171B.toInt(), 0xFF131418.toInt(), 0xFFF4F4F6.toInt(), 0xFFD4D4D8.toInt(), 0x22FFFFFF, 0xFF52525B.toInt(), false)
            IslandPremiumTheme.PEARL_IRIDESCENT ->
                ThemePalette(0xFFF3EFF8.toInt(), 0xFFE8F0F7.toInt(), 0xFFF5EAF2.toInt(), 0xFF14161D.toInt(), 0xFF6D5AE6.toInt(), 0x448B5CF6, 0xFFC4B5FD.toInt(), true)
            IslandPremiumTheme.SMOKED_SAPPHIRE ->
                ThemePalette(0xF0101D38.toInt(), 0xF40B152A.toInt(), 0xFA070D1B.toInt(), Color.WHITE, 0xFF60A5FA.toInt(), 0x553B82F6, 0xFF2563EB.toInt(), false)

            IslandPremiumTheme.BRUSHED_TITANIUM ->
                ThemePalette(0xFF2B2F36.toInt(), 0xFF20242A.toInt(), 0xFF171A1F.toInt(), Color.WHITE, 0xFFD1D5DB.toInt(), 0x66CBD5E1, 0xFF9CA3AF.toInt(), false)
            IslandPremiumTheme.CHAMPAGNE_GOLD_TRIM ->
                ThemePalette(0xFF0A0A0C.toInt(), 0xFF070709.toInt(), 0xFF050507.toInt(), Color.WHITE, 0xFFF3D59B.toInt(), 0x88E6C37A.toInt(), 0xFFE6C37A.toInt(), false)
            IslandPremiumTheme.ROSE_GOLD_CARBON ->
                ThemePalette(0xFF151417.toInt(), 0xFF100F12.toInt(), 0xFF0B0A0D.toInt(), Color.WHITE, 0xFFE8A598.toInt(), 0x88D99B8C.toInt(), 0xFFE8A598.toInt(), false)
            IslandPremiumTheme.LIQUID_MERCURY ->
                ThemePalette(0xFF171A20.toInt(), 0xFF101217.toInt(), 0xFF0A0C10.toInt(), Color.WHITE, 0xFFE2E8F0.toInt(), 0x88E2E8F0.toInt(), 0xFFCBD5E1.toInt(), false)
            IslandPremiumTheme.EMERALD_BEZEL ->
                ThemePalette(0xFF07100D.toInt(), 0xFF050B09.toInt(), 0xFF030706.toInt(), Color.WHITE, 0xFF34D399.toInt(), 0x9910B981.toInt(), 0xFF10B981.toInt(), false)

            IslandPremiumTheme.CYBER_PULSE_RIM ->
                ThemePalette(0xFF0A0D18.toInt(), 0xFF080A14.toInt(), 0xFF060710.toInt(), Color.WHITE, 0xFF22E6FF.toInt(), 0xAA22E6FF.toInt(), 0xFF22E6FF.toInt(), false)
            IslandPremiumTheme.HOLOGRAPHIC_PRISM ->
                ThemePalette(0xFF0D0E16.toInt(), 0xFF090A10.toInt(), 0xFF07080D.toInt(), Color.WHITE, 0xFF7DD3FC.toInt(), 0x99A78BFA.toInt(), 0xFFA78BFA.toInt(), false)
            IslandPremiumTheme.HUD_TACTICAL ->
                ThemePalette(0xFF0A1116.toInt(), 0xFF080D11.toInt(), 0xFF05090C.toInt(), 0xFFE6FFFA.toInt(), 0xFF38BDF8.toInt(), 0x6638BDF8, 0xFF0EA5E9.toInt(), false)
            IslandPremiumTheme.SYNTHWAVE_HORIZON ->
                ThemePalette(0xFF1E0B2E.toInt(), 0xFF150E2D.toInt(), 0xFF0B1433.toInt(), Color.WHITE, 0xFFFF4FD8.toInt(), 0x88FF4FD8.toInt(), 0xFFFF2E93.toInt(), false)
            IslandPremiumTheme.QUANTUM_CIRCUIT ->
                ThemePalette(0xFF081018.toInt(), 0xFF060C13.toInt(), 0xFF04080D.toInt(), Color.WHITE, 0xFF00F0FF.toInt(), 0x6600F0FF, 0xFF00D1FF.toInt(), false)

            IslandPremiumTheme.AMBIENT_AURA -> {
                val baseDark = premBlend(0xFF0A0B10.toInt(), coverAcc, 0.22f)
                ThemePalette(baseDark, 0xFF090A0F.toInt(), 0xFF06070B.toInt(), Color.WHITE, coverAcc, premAlpha(coverAcc, 0.55f), coverAcc, false)
            }
            IslandPremiumTheme.FLUID_SOUNDWAVE ->
                ThemePalette(0xFF0C1222.toInt(), 0xFF090E1B.toInt(), 0xFF060A14.toInt(), Color.WHITE, 0xFF60A5FA.toInt(), 0x5538BDF8, 0xFF38BDF8.toInt(), false)
            IslandPremiumTheme.AURORA_BOREALIS ->
                ThemePalette(0xFF08141B.toInt(), 0xFF0B1020.toInt(), 0xFF090918.toInt(), Color.WHITE, 0xFF34D399.toInt(), 0x6634D399, 0xFF2DD4BF.toInt(), false)
            IslandPremiumTheme.MAGNETIC_PARTICLES ->
                ThemePalette(0xFF0C0E18.toInt(), 0xFF090A13.toInt(), 0xFF06070E.toInt(), Color.WHITE, 0xFFA5B4FC.toInt(), 0x55818CF8, 0xFF818CF8.toInt(), false)
            IslandPremiumTheme.HEARTBEAT_LINE ->
                ThemePalette(0xFF14090E.toInt(), 0xFF0D0609.toInt(), 0xFF080406.toInt(), Color.WHITE, 0xFFFF4D6D.toInt(), 0x66FF4D6D, 0xFFFF4D6D.toInt(), false)

            IslandPremiumTheme.SOLAR_ECLIPSE ->
                ThemePalette(0xFF040406.toInt(), 0xFF030305.toInt(), 0xFF020203.toInt(), Color.WHITE, 0xFFFFB703.toInt(), 0x55FFB703, 0xFFFFB703.toInt(), false)
            IslandPremiumTheme.NEBULA_DUST ->
                ThemePalette(0xFF120B24.toInt(), 0xFF0C091C.toInt(), 0xFF070614.toInt(), Color.WHITE, 0xFFC084FC.toInt(), 0x66A855F7, 0xFF9333EA.toInt(), false)
            IslandPremiumTheme.MOLTEN_MAGMA ->
                ThemePalette(0xFF140A07.toInt(), 0xFF0D0605.toInt(), 0xFF080403.toInt(), Color.WHITE, 0xFFFF6B2B.toInt(), 0x99FF5722.toInt(), 0xFFFF5722.toInt(), false)
            IslandPremiumTheme.ARCTIC_FROST ->
                ThemePalette(0xFF0E1D2C.toInt(), 0xFF0A1622.toInt(), 0xFF07101A.toInt(), Color.WHITE, 0xFF7DD3FC.toInt(), 0x88BAE6FD.toInt(), 0xFF38BDF8.toInt(), false)
            IslandPremiumTheme.DIMENSIONAL_VOID ->
                ThemePalette(0xFF090512.toInt(), 0xFF06030C.toInt(), 0xFF040208.toInt(), Color.WHITE, 0xFFA855F7.toInt(), 0x777E22CE, 0xFF7E22CE.toInt(), false)
            IslandPremiumTheme.NONE ->
                ThemePalette(Color.BLACK, Color.BLACK, Color.BLACK, Color.WHITE, appAccent, 0x22FFFFFF, appAccent, false)
        }

    val text = if (config.textColor != 0) config.textColor else text0
    val accent = if (config.accentColor != 0) config.accentColor else accent0
    val border = if (config.borderColor != 0) config.borderColor else border0
    val borderDp = if (config.borderWidth >= 0f) config.borderWidth else 1.15f
    val eq = if (config.eqTint == EqColor.WHITE) (if (isLight) text else Color.WHITE) else accent

    return IslandColors(
        top = top,
        middle = mid,
        bottom = bot,
        text = text,
        accent = accent,
        border = border,
        borderDp = borderDp,
        glow = glow0,
        eq = eq,
        sheen = !isLight,
        light = isLight,
    )
}

private data class ThemePalette(
    val top: Int,
    val mid: Int,
    val bot: Int,
    val text: Int,
    val accent: Int,
    val border: Int,
    val glow: Int,
    val isLight: Boolean,
)

/**
 * Hardware-accelerated 60fps Canvas painter for all 25 premium Dynamic Island styles.
 * Works seamlessly on both collapsed pill and expanded card shapes by clipping to [path].
 */
internal class IslandPremiumPainter(private val density: Float) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val wavePath = Path()
    private val matrix = Matrix()
    private fun dp(v: Float): Float = v * density

    fun drawBackgroundEffects(
        canvas: Canvas,
        path: Path,
        rect: RectF,
        radius: Float,
        theme: IslandPremiumTheme,
        f: IslandFrame,
        m: Float,
    ) {
        if (theme == IslandPremiumTheme.NONE) return
        val t = (f.now % 60_000L) / 1000f
        val active = if (f.playing) max(0.35f, f.eqLevel) else 0.18f

        canvas.save()
        canvas.clipPath(path)

        when (theme) {
            IslandPremiumTheme.LIQUID_OBSIDIAN -> {
                // Curved top specular highlight
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.top + rect.height() * 0.48f,
                    intArrayOf(0x30FFFFFF, 0x0AFFFFFF, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.5f, fill)
                fill.shader = null
            }

            IslandPremiumTheme.FROSTED_CRYSTAL -> {
                // Frosted glass sheen + soft inner depth
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0x28FFFFFF, 0x0CFFFFFF, 0x18D8ECFF),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.MATTE_CERAMIC -> {
                // Ultra-subtle ceramic satin sheen
                fill.shader = RadialGradient(
                    rect.centerX(), rect.top, max(rect.width() * 0.7f, 1f),
                    intArrayOf(0x14FFFFFF, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.PEARL_IRIDESCENT -> {
                // Shifting silver-pastel pearl shimmer reacting to expansion morph & slow phase
                val shift = sin(t * 0.8f + m * 2.2f) * rect.width() * 0.25f
                fill.shader = LinearGradient(
                    rect.left + shift, rect.top, rect.right + shift, rect.bottom,
                    intArrayOf(0x55FBCFE8, 0x44DDD6FE, 0x55BAE6FD, 0x44FDE68A),
                    floatArrayOf(0f, 0.35f, 0.7f, 1f),
                    Shader.TileMode.MIRROR,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.SMOKED_SAPPHIRE -> {
                // Deep royal sapphire inner refraction glow
                val cx = rect.centerX() + sin(t * 0.6f) * rect.width() * 0.14f
                fill.shader = RadialGradient(
                    cx, rect.centerY(), max(rect.width() * 0.55f, 1f),
                    intArrayOf(0x403B82F6, 0x141D4ED8, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.BRUSHED_TITANIUM -> {
                // Fine horizontal brushed titanium metallic grain lines
                stroke.shader = null
                stroke.strokeWidth = dp(0.6f)
                var y = rect.top + dp(3f)
                var idx = 0
                while (y < rect.bottom) {
                    stroke.color = if (idx % 2 == 0) 0x0CFFFFFF else 0x08000000
                    canvas.drawLine(rect.left, y, rect.right, y, stroke)
                    y += dp(2.6f)
                    idx++
                }
                // Metallic diagonal specular band
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0x18FFFFFF, Color.TRANSPARENT, 0x16CBD5E1, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.CHAMPAGNE_GOLD_TRIM -> {
                // Subtle warm gold inner vignette
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(0x18F3D59B, Color.TRANSPARENT, 0x12D4AF37),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.ROSE_GOLD_CARBON -> {
                // Subtle diagonal carbon-fiber weave pattern
                stroke.shader = null
                stroke.strokeWidth = dp(1.1f)
                stroke.color = 0x0EFFFFFF
                val step = dp(6.5f)
                var x = rect.left - rect.height()
                while (x < rect.right + rect.height()) {
                    canvas.drawLine(x, rect.top, x + rect.height(), rect.bottom, stroke)
                    x += step
                }
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.top,
                    intArrayOf(0x16E8A598, Color.TRANSPARENT, 0x16E8A598),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.LIQUID_MERCURY -> {
                val flow = (t * 0.35f + m * 0.6f) % 1f
                val gx = rect.left + rect.width() * flow
                fill.shader = RadialGradient(
                    gx, rect.centerY(), max(rect.width() * 0.45f, 1f),
                    intArrayOf(0x28E2E8F0, 0x0A94A3B8, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.EMERALD_BEZEL -> {
                val pulse = 0.55f + 0.45f * sin(t * 1.8f) * active
                fill.shader = RadialGradient(
                    rect.centerX(), rect.bottom, max(rect.width() * 0.6f, 1f),
                    intArrayOf(premAlpha(0xFF10B981.toInt(), 0.20f * pulse), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.CYBER_PULSE_RIM -> {
                val pulse = 0.4f + 0.6f * (0.5f + 0.5f * sin(t * 3.0f)) * active
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(premAlpha(0xFF22E6FF.toInt(), 0.14f * pulse), Color.TRANSPARENT, premAlpha(0xFFA855F7.toInt(), 0.16f * pulse)),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.HOLOGRAPHIC_PRISM -> {
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0x16FF6BD6, 0x127DD3FC, 0x16A78BFA),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.HUD_TACTICAL -> {
                // Subtle cockpit micro-grid
                stroke.shader = null
                stroke.strokeWidth = dp(0.55f)
                stroke.color = 0x1438BDF8
                val grid = dp(10f)
                var gx = rect.left + grid
                while (gx < rect.right) {
                    canvas.drawLine(gx, rect.top, gx, rect.bottom, stroke)
                    gx += grid
                }
                var gy = rect.top + grid
                while (gy < rect.bottom) {
                    canvas.drawLine(rect.left, gy, rect.right, gy, stroke)
                    gy += grid
                }
            }

            IslandPremiumTheme.SYNTHWAVE_HORIZON -> {
                // Bottom neon horizon glow bar
                fill.shader = LinearGradient(
                    rect.left, rect.bottom - dp(12f), rect.left, rect.bottom,
                    intArrayOf(Color.TRANSPARENT, 0x55FF2E93, 0x8822D3EE.toInt()),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect.left, rect.bottom - dp(14f), rect.right, rect.bottom, fill)
                fill.shader = null
            }

            IslandPremiumTheme.QUANTUM_CIRCUIT -> {
                // Micro PCB traces with moving light pulse
                stroke.shader = null
                stroke.strokeWidth = dp(0.9f)
                stroke.color = 0x2200F0FF
                val midY = rect.centerY()
                val seg = rect.width() * 0.22f
                canvas.drawLine(rect.left + dp(8f), midY - dp(5f), rect.left + seg, midY - dp(5f), stroke)
                canvas.drawLine(rect.left + seg, midY - dp(5f), rect.left + seg + dp(6f), midY, stroke)
                canvas.drawLine(rect.right - dp(8f), midY + dp(5f), rect.right - seg, midY + dp(5f), stroke)
                canvas.drawLine(rect.right - seg, midY + dp(5f), rect.right - seg - dp(6f), midY, stroke)

                // Travelling quantum data packet
                val packet = ((t * 0.9f + m) % 1f)
                val px = rect.left + rect.width() * packet
                fill.shader = null
                fill.color = premAlpha(0xFF00F0FF.toInt(), 0.65f * active)
                canvas.drawCircle(px, midY, dp(2.0f), fill)
            }

            IslandPremiumTheme.AMBIENT_AURA -> {
                val auraColor = f.colors.accent
                val breathe = 0.65f + 0.35f * sin(t * 1.6f)
                fill.shader = RadialGradient(
                    rect.centerX(), rect.centerY(), max(rect.width() * 0.65f, 1f),
                    intArrayOf(premAlpha(auraColor, 0.28f * breathe), premAlpha(auraColor, 0.08f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.FLUID_SOUNDWAVE -> {
                // Dual layered fluid audio sine waves at the bottom of the capsule
                val amp = dp(4.5f) * active
                val baseY = rect.bottom - dp(8f)
                val steps = 28
                for (layer in 0..1) {
                    wavePath.reset()
                    wavePath.moveTo(rect.left, rect.bottom)
                    for (i in 0..steps) {
                        val frac = i / steps.toFloat()
                        val x = rect.left + rect.width() * frac
                        val phase = t * (3.2f + layer * 1.3f) + frac * 7.5f + layer * 1.4f
                        val y = baseY + sin(phase) * amp * (0.65f + 0.35f * sin(frac * PI.toFloat()))
                        wavePath.lineTo(x, y)
                    }
                    wavePath.lineTo(rect.right, rect.bottom)
                    wavePath.close()
                    fill.shader = null
                    fill.color = if (layer == 0) 0x2A38BDF8 else 0x22818CF8
                    canvas.drawPath(wavePath, fill)
                }
            }

            IslandPremiumTheme.AURORA_BOREALIS -> {
                // Soft flowing green-blue-violet aurora curtains
                val drift = sin(t * 0.55f) * rect.width() * 0.22f
                fill.shader = LinearGradient(
                    rect.left + drift, rect.top, rect.right - drift, rect.bottom,
                    intArrayOf(0x3634D399, 0x2838BDF8, 0x36A855F7, 0x222DD4BF),
                    floatArrayOf(0f, 0.35f, 0.7f, 1f),
                    Shader.TileMode.MIRROR,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.MAGNETIC_PARTICLES -> {
                // 12 micro light particles drifting gently & accelerating when playing/morphing
                fill.shader = null
                val speed = if (f.playing) 1.0f else 0.35f
                for (i in 0 until 12) {
                    val seed = i * 1.37f
                    val px = rect.left + rect.width() * ((sin(t * 0.45f * speed + seed * 2.1f) * 0.44f + 0.5f))
                    val py = rect.top + rect.height() * ((cos(t * 0.6f * speed + seed * 1.7f + m * 2f) * 0.38f + 0.5f))
                    val pr = dp(1.1f + (i % 3) * 0.45f)
                    val a = 0.25f + 0.45f * (0.5f + 0.5f * sin(t * 2.2f + seed))
                    fill.color = premAlpha(if (i % 2 == 0) 0xFFA5B4FC.toInt() else 0xFF67E8F9.toInt(), a)
                    canvas.drawCircle(px, py, pr, fill)
                }
            }

            IslandPremiumTheme.HEARTBEAT_LINE -> {
                // Thin pulsing ECG/heartbeat line along the bottom edge
                val baseY = rect.bottom - dp(5.5f)
                val pulseX = rect.left + rect.width() * ((t * 0.55f) % 1f)
                wavePath.reset()
                val steps = 36
                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val x = rect.left + rect.width() * frac
                    val dist = (x - pulseX) / dp(14f)
                    val spike =
                        when {
                            dist in -1f..1f -> sin(dist * PI.toFloat()) * dp(5.5f) * active
                            else -> 0f
                        }
                    val y = baseY - spike
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                stroke.shader = LinearGradient(
                    rect.left, baseY, rect.right, baseY,
                    intArrayOf(Color.TRANSPARENT, 0xCCFF4D6D.toInt(), Color.TRANSPARENT),
                    floatArrayOf(0f, ((t * 0.55f) % 1f).coerceIn(0.05f, 0.95f), 1f),
                    Shader.TileMode.CLAMP,
                )
                stroke.strokeWidth = dp(1.3f)
                canvas.drawPath(wavePath, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.SOLAR_ECLIPSE -> {
                // Golden solar corona blooming from one curved side of the black capsule
                val glowX = rect.right - radius * 0.25f
                fill.shader = RadialGradient(
                    glowX, rect.centerY(), max(rect.height() * 1.15f, 1f),
                    intArrayOf(0x66FFD166, 0x28F77F00, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.NEBULA_DUST -> {
                // Drifting violet-blue cosmic clouds + twinkling stars
                val drift = sin(t * 0.4f) * rect.width() * 0.16f
                fill.shader = RadialGradient(
                    rect.centerX() + drift, rect.centerY(), max(rect.width() * 0.55f, 1f),
                    intArrayOf(0x38A855F7, 0x243B82F6, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
                for (i in 0 until 14) {
                    val sx = rect.left + rect.width() * (((i * 29 + 13) % 100) / 100f)
                    val sy = rect.top + rect.height() * (((i * 47 + 7) % 100) / 100f)
                    val twinkle = 0.25f + 0.65f * (0.5f + 0.5f * sin(t * 2.4f + i * 1.3f))
                    fill.color = premAlpha(Color.WHITE, twinkle)
                    canvas.drawCircle(sx, sy, dp(0.75f + (i % 2) * 0.45f), fill)
                }
            }

            IslandPremiumTheme.MOLTEN_MAGMA -> {
                // Glowing volcanic ember wash near the rim
                val flow = sin(t * 1.3f) * rect.width() * 0.2f
                fill.shader = RadialGradient(
                    rect.centerX() + flow, rect.bottom, max(rect.width() * 0.6f, 1f),
                    intArrayOf(0x44FF5722, 0x18FF9800, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.ARCTIC_FROST -> {
                // Crisp crystalline frost sheen at corners
                fill.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0x34BAE6FD, Color.TRANSPARENT, Color.TRANSPARENT, 0x2C7DD3FC),
                    floatArrayOf(0f, 0.28f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.DIMENSIONAL_VOID -> {
                // Deep 3D recessed inner shadow + dark purple event-horizon vignette
                fill.shader = RadialGradient(
                    rect.centerX(), rect.centerY(), max(rect.width() * 0.58f, 1f),
                    intArrayOf(0x00000000, 0x2E7E22CE, 0x8804010A.toInt()),
                    floatArrayOf(0.25f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, fill)
                fill.shader = null
            }

            IslandPremiumTheme.NONE -> Unit
        }

        canvas.restore()
    }

    fun drawBorderEffects(
        canvas: Canvas,
        path: Path,
        rect: RectF,
        radius: Float,
        theme: IslandPremiumTheme,
        f: IslandFrame,
        m: Float,
    ) {
        if (theme == IslandPremiumTheme.NONE) return
        val t = (f.now % 60_000L) / 1000f
        val active = if (f.playing) max(0.4f, f.eqLevel) else 0.25f

        when (theme) {
            IslandPremiumTheme.CHAMPAGNE_GOLD_TRIM -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0x66D4AF37, 0xFFFFF1C1.toInt(), 0x88E6C37A.toInt(), 0x55A88435, 0x66D4AF37),
                    floatArrayOf(0f, 0.16f, 0.38f, 0.72f, 1f),
                )
                matrix.setRotate((t * 34f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.4f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.LIQUID_MERCURY -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0x7794A3B8, 0xFFFFFFFF.toInt(), 0x66CBD5E1, 0xFFE2E8F0.toInt(), 0x7794A3B8),
                    null,
                )
                matrix.setRotate((t * 52f + m * 120f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.6f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.EMERALD_BEZEL -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0x88059669.toInt(), 0xFF6EE7B7.toInt(), 0x66047857, 0x88059669.toInt()),
                    null,
                )
                matrix.setRotate((t * 28f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.5f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.CYBER_PULSE_RIM -> {
                val pulse = 0.55f + 0.45f * sin(t * 3.2f) * active
                val grad = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(premAlpha(0xFF22E6FF.toInt(), pulse), premAlpha(0xFFA855F7.toInt(), pulse)),
                    null,
                    Shader.TileMode.CLAMP,
                )
                stroke.shader = grad
                stroke.strokeWidth = dp(1.6f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.HOLOGRAPHIC_PRISM -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0xFFFF5FD2.toInt(), 0xFF5CE1FF.toInt(), 0xFF8BFF85.toInt(), 0xFFFFE169.toInt(), 0xFFA855F7.toInt(), 0xFFFF5FD2.toInt()),
                    null,
                )
                matrix.setRotate((t * 48f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.7f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.HUD_TACTICAL -> {
                // Precision glowing cyan corner brackets
                stroke.shader = null
                stroke.color = 0xCC38BDF8.toInt()
                stroke.strokeWidth = dp(1.4f)
                val len = min(dp(9f), radius * 0.7f)
                val inset = dp(3.5f)
                // Top-left & bottom-left ticks
                canvas.drawLine(rect.left + inset + len, rect.top + dp(1.5f), rect.left + inset + len * 2.1f, rect.top + dp(1.5f), stroke)
                canvas.drawLine(rect.right - inset - len * 2.1f, rect.bottom - dp(1.5f), rect.right - inset - len, rect.bottom - dp(1.5f), stroke)
            }

            IslandPremiumTheme.SOLAR_ECLIPSE -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0xFFFFD166.toInt(), 0xAAFB8500.toInt(), 0x18FFFFFF, 0x10FFFFFF, 0xFFFFD166.toInt()),
                    floatArrayOf(0f, 0.14f, 0.38f, 0.82f, 1f),
                )
                stroke.shader = sweep
                stroke.strokeWidth = dp(2.0f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.MOLTEN_MAGMA -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0xFFFF3D00.toInt(), 0xFFFFB300.toInt(), 0x557F1D1D, 0xFFFF6D00.toInt(), 0xFFFF3D00.toInt()),
                    null,
                )
                matrix.setRotate((t * 36f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.7f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.ARCTIC_FROST -> {
                val grad = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0xFFE0F2FE.toInt(), 0x8838BDF8.toInt(), 0xFFE0F2FE.toInt()),
                    null,
                    Shader.TileMode.CLAMP,
                )
                stroke.shader = grad
                stroke.strokeWidth = dp(1.4f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            IslandPremiumTheme.DIMENSIONAL_VOID -> {
                val sweep = SweepGradient(
                    rect.centerX(), rect.centerY(),
                    intArrayOf(0xCC9333EA.toInt(), 0x334C1D95, 0xAA7E22CE.toInt(), 0x222E1065, 0xCC9333EA.toInt()),
                    null,
                )
                matrix.setRotate((-t * 30f) % 360f, rect.centerX(), rect.centerY())
                sweep.setLocalMatrix(matrix)
                stroke.shader = sweep
                stroke.strokeWidth = dp(1.6f)
                canvas.drawPath(path, stroke)
                stroke.shader = null
            }

            else -> Unit
        }
    }
}
