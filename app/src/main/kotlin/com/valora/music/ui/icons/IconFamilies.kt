package com.valora.music.ui.icons

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.valora.music.feature.appearance.IconStyle
import java.util.concurrent.ConcurrentHashMap

/**
 * The chosen in-app icon family (25 distinct vector styles). Reading [style] from a composable
 * triggers instant recomposition across every screen without restarting the app.
 */
object IconFamily {
    var style: IconStyle by mutableStateOf(IconStyle.ROUND)

    /** How much heavier the iOS family's strokes are drawn. */
    private const val SOFT_STROKE = 1.2f

    private val caches = IconStyle.entries.associateWith { ConcurrentHashMap<String, ImageVector>() }

    private enum class FrameKind { NONE, SQUIRCLE, CIRCLE_RING, CIRCLE_FILL, DIAMOND, GLASS, MICRO_RING }

    private data class RenderSpec(
        val strokeDp: Float? = null,
        val strokeMult: Float = 1f,
        val capOverride: StrokeCap? = null,
        val joinOverride: StrokeJoin? = null,
        val duotoneFillAlpha: Float = 0f,
        val neonHaloAlpha: Float = 0f,
        val frame: FrameKind = FrameKind.NONE,
        val glyphScale: Float = 1f,
        val rotationDeg: Float = 0f,
        val soften: Boolean = false,
    )

    private fun specFor(s: IconStyle): RenderSpec =
        when (s) {
            IconStyle.LINE -> RenderSpec()
            IconStyle.IOS -> RenderSpec(soften = true)
            IconStyle.ROUND -> RenderSpec(strokeDp = 2.2f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round)
            IconStyle.HAIRLINE -> RenderSpec(strokeDp = 1.15f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round)
            IconStyle.BOLD_LINE -> RenderSpec(strokeDp = 2.75f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round)
            IconStyle.SHARP_TECH -> RenderSpec(strokeDp = 1.85f, capOverride = StrokeCap.Butt, joinOverride = StrokeJoin.Miter)
            IconStyle.SOFT_PILL -> RenderSpec(strokeDp = 2.35f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, soften = true)
            IconStyle.DUOTONE_SOFT -> RenderSpec(strokeDp = 1.9f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, duotoneFillAlpha = 0.22f)
            IconStyle.DUOTONE_IOS -> RenderSpec(strokeMult = 1.15f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, duotoneFillAlpha = 0.25f, soften = true)
            IconStyle.DUOTONE_BOLD -> RenderSpec(strokeDp = 2.45f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, duotoneFillAlpha = 0.28f)
            IconStyle.SOLID_MINIMAL -> RenderSpec(strokeDp = 2.1f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, glyphScale = 0.94f)
            IconStyle.SQUIRCLE_BADGE -> RenderSpec(strokeDp = 1.85f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, frame = FrameKind.SQUIRCLE, glyphScale = 0.66f)
            IconStyle.CIRCLE_RING -> RenderSpec(strokeDp = 1.8f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, frame = FrameKind.CIRCLE_RING, glyphScale = 0.64f)
            IconStyle.CIRCLE_FILLED -> RenderSpec(strokeDp = 1.95f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, frame = FrameKind.CIRCLE_FILL, glyphScale = 0.66f)
            IconStyle.DIAMOND_FRAME -> RenderSpec(strokeDp = 1.75f, capOverride = StrokeCap.Butt, joinOverride = StrokeJoin.Miter, frame = FrameKind.DIAMOND, glyphScale = 0.58f)
            IconStyle.NEON_DOUBLE -> RenderSpec(strokeDp = 1.7f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, neonHaloAlpha = 0.26f)
            IconStyle.EDITORIAL_SLIM -> RenderSpec(strokeDp = 1.35f, capOverride = StrokeCap.Butt, joinOverride = StrokeJoin.Miter)
            IconStyle.RETRO_PIXEL -> RenderSpec(strokeDp = 2.1f, capOverride = StrokeCap.Square, joinOverride = StrokeJoin.Bevel)
            IconStyle.BRUTALIST -> RenderSpec(strokeDp = 3.1f, capOverride = StrokeCap.Square, joinOverride = StrokeJoin.Miter)
            IconStyle.STUDIO_PRO -> RenderSpec(strokeDp = 1.55f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, frame = FrameKind.MICRO_RING, glyphScale = 0.72f, soften = true)
            IconStyle.COMPACT_MICRO -> RenderSpec(strokeDp = 1.8f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, glyphScale = 0.84f)
            IconStyle.EXPRESSIVE_XL -> RenderSpec(strokeDp = 2.4f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, glyphScale = 1.08f, soften = true)
            IconStyle.GLASS_FROST -> RenderSpec(strokeDp = 1.85f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, frame = FrameKind.GLASS, glyphScale = 0.66f, soften = true)
            IconStyle.MONO_INK -> RenderSpec(strokeDp = 2.25f, capOverride = StrokeCap.Butt, joinOverride = StrokeJoin.Miter, duotoneFillAlpha = 0.16f)
            IconStyle.DYNAMIC_SLANT -> RenderSpec(strokeDp = 1.9f, capOverride = StrokeCap.Round, joinOverride = StrokeJoin.Round, rotationDeg = -7f)
        }

    /** The icon [key] in the current family, or [fallback] when the family has none. */
    fun get(key: String, fallback: () -> ImageVector): ImageVector = getFor(style, key, fallback)

    /** Preview any [targetStyle] for a given [key] without changing the active app-wide family. */
    fun previewOf(targetStyle: IconStyle, key: String): ImageVector = getFor(targetStyle, key) { CustomIcons.Blank }

    private fun getFor(s: IconStyle, key: String, fallback: () -> ImageVector): ImageVector {
        val cache = caches.getValue(s)
        cache[key]?.let { return it }
        val spec = specFor(s)
        val icon =
            runCatching {
                when (s) {
                    IconStyle.ROUND -> RoundedData.get(key) ?: line(key, LucideData.get(key) ?: OwnData.get(key), 2.2f)
                    IconStyle.LINE -> line(key, LineOldData.get(key) ?: LucideData.get(key) ?: OwnData.get(key), null) ?: RoundedData.get(key)
                    IconStyle.IOS -> soft(key, IosOldData.get(key) ?: IosData.get(key) ?: OwnData.get(key)) ?: RoundedData.get(key)
                    IconStyle.SOLID_MINIMAL, IconStyle.MONO_INK -> {
                        val raw = if (s == IconStyle.SOLID_MINIMAL) RoundedData.get(key) else null
                        raw ?: parseStyled(key, LineOldData.get(key) ?: LucideData.get(key) ?: IosData.get(key) ?: OwnData.get(key), spec)
                            ?: RoundedData.get(key)
                    }
                    else -> {
                        val data =
                            when (s.baseGroup) {
                                1 -> IosOldData.get(key) ?: IosData.get(key) ?: LucideData.get(key) ?: OwnData.get(key)
                                2 -> LucideData.get(key) ?: IosData.get(key) ?: OwnData.get(key)
                                else -> LineOldData.get(key) ?: LucideData.get(key) ?: IosData.get(key) ?: OwnData.get(key)
                            }
                        parseStyled(key, data, spec) ?: RoundedData.get(key)
                    }
                }
            }.getOrNull() ?: fallback()
        cache[key] = icon
        return icon
    }

    private fun line(key: String, data: String?, stroke: Float?): ImageVector? = data?.let { parse(key, it, stroke) }

    private fun soft(key: String, data: String?): ImageVector? = data?.let { parse(key, it, null, soften = true) }

    /** Bottom-bar icon of tab [index] (house, magnifier, music note, person); filled when [selected] where it fits. */
    fun tab(index: Int, selected: Boolean): ImageVector {
        val s = style
        val key = "tab$index:${if (selected) 1 else 0}"
        val cache = caches.getValue(s)
        cache[key]?.let { return it }
        val spec = specFor(s)
        val icon =
            runCatching {
                when (s) {
                    IconStyle.ROUND -> RoundedData.tab(index, selected)
                    IconStyle.LINE ->
                        parse(
                            key,
                            when (index) {
                                0 -> if (selected) OwnData.LINE_HOUSE_FILLED else LucideData.get("home")!!
                                1 -> LucideData.get("search")!!
                                2 -> OwnData.LINE_LIBRARY
                                else -> LucideData.get("user")!!
                            },
                            null,
                        )
                    IconStyle.IOS ->
                        parse(
                            key,
                            when (index) {
                                0 -> if (selected) OwnData.TAB_HOUSE_FILLED else OwnData.TAB_HOUSE
                                1 -> OwnData.TAB_MAGNIFIER
                                2 -> if (selected) OwnData.TAB_NOTES_FILLED else OwnData.TAB_NOTES
                                else -> OwnData.TAB_PERSON
                            },
                            null,
                            soften = true,
                        )
                    else -> {
                        val data =
                            if (s.baseGroup == 1) {
                                when (index) {
                                    0 -> if (selected) OwnData.TAB_HOUSE_FILLED else OwnData.TAB_HOUSE
                                    1 -> OwnData.TAB_MAGNIFIER
                                    2 -> if (selected) OwnData.TAB_NOTES_FILLED else OwnData.TAB_NOTES
                                    else -> OwnData.TAB_PERSON
                                }
                            } else {
                                when (index) {
                                    0 -> if (selected) OwnData.LINE_HOUSE_FILLED else LucideData.get("home")!!
                                    1 -> LucideData.get("search")!!
                                    2 -> OwnData.LINE_LIBRARY
                                    else -> LucideData.get("user")!!
                                }
                            }
                        parseStyled(key, data, spec)
                    }
                }
            }.getOrNull() ?: CustomIcons.Blank
        cache[key] = icon
        return icon
    }

    private fun parseStyled(name: String, data: String?, spec: RenderSpec): ImageVector? {
        if (data == null) return null
        val parts = data.split(';')
        val head = parts[0].split(',')
        val vw = head[0].toFloat()
        val vh = head[1].toFloat()
        val ty = head[2].toFloat()
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, vw, vh)
        val unit = vw / 24f
        val black = SolidColor(Color.Black)

        // 1. Optional geometric frame in the background
        when (spec.frame) {
            FrameKind.SQUIRCLE -> {
                val m = 1.6f * unit
                val w = vw - m * 2f
                val h = vh - m * 2f
                val r = 5.5f * unit
                val path = roundedRectPath(m, m, w, h, r)
                builder.addPath(
                    pathData = addPathNodes(path),
                    fill = SolidColor(Color.Black.copy(alpha = 0.08f)),
                    stroke = SolidColor(Color.Black.copy(alpha = 0.45f)),
                    strokeLineWidth = 1.25f * unit,
                )
            }
            FrameKind.CIRCLE_RING -> {
                val c = vw * 0.5f
                val r = 10.6f * unit
                builder.addPath(
                    pathData = addPathNodes(circlePath(c, vh * 0.5f, r)),
                    stroke = SolidColor(Color.Black.copy(alpha = 0.55f)),
                    strokeLineWidth = 1.3f * unit,
                )
            }
            FrameKind.MICRO_RING -> {
                val c = vw * 0.5f
                val r = 10.8f * unit
                builder.addPath(
                    pathData = addPathNodes(circlePath(c, vh * 0.5f, r)),
                    stroke = SolidColor(Color.Black.copy(alpha = 0.30f)),
                    strokeLineWidth = 1.0f * unit,
                )
            }
            FrameKind.CIRCLE_FILL -> {
                val c = vw * 0.5f
                val r = 11.2f * unit
                builder.addPath(
                    pathData = addPathNodes(circlePath(c, vh * 0.5f, r)),
                    fill = SolidColor(Color.Black.copy(alpha = 0.14f)),
                )
            }
            FrameKind.GLASS -> {
                val c = vw * 0.5f
                val r = 11.0f * unit
                builder.addPath(
                    pathData = addPathNodes(circlePath(c, vh * 0.5f, r)),
                    fill = SolidColor(Color.Black.copy(alpha = 0.14f)),
                    stroke = SolidColor(Color.Black.copy(alpha = 0.34f)),
                    strokeLineWidth = 1.15f * unit,
                )
            }
            FrameKind.DIAMOND -> {
                val cx = vw * 0.5f
                val cy = vh * 0.5f
                val r = 10.8f * unit
                val dPath = "M$cx,${cy - r} L${cx + r},$cy L$cx,${cy + r} L${cx - r},$cy Z"
                builder.addPath(
                    pathData = addPathNodes(dPath),
                    fill = SolidColor(Color.Black.copy(alpha = 0.08f)),
                    stroke = SolidColor(Color.Black.copy(alpha = 0.52f)),
                    strokeLineWidth = 1.2f * unit,
                    strokeLineJoin = StrokeJoin.Miter,
                )
            }
            FrameKind.NONE -> {}
        }

        // 2. Transform group for glyph scaling / kinetic slant / y-offset
        val needsGroup = ty != 0f || spec.glyphScale != 1f || spec.rotationDeg != 0f
        if (needsGroup) {
            builder.addGroup(
                rotate = spec.rotationDeg,
                pivotX = vw * 0.5f,
                pivotY = vh * 0.5f,
                scaleX = spec.glyphScale,
                scaleY = spec.glyphScale,
                translationY = ty * spec.glyphScale,
            )
        }

        for (i in 1 until parts.size) {
            val p = parts[i]
            val bar = p.indexOf('|')
            if (bar < 0) continue
            val meta = p.substring(0, bar)
            val d = p.substring(bar + 1)
            val kind = meta[0]
            val comma = meta.indexOf(',')
            val width = meta.substring(1, comma).toFloat()
            val cap = spec.capOverride ?: if (spec.soften) StrokeCap.Round else when (meta.getOrNull(comma + 1)) {
                'r' -> StrokeCap.Round
                's' -> StrokeCap.Square
                else -> StrokeCap.Butt
            }
            val join = spec.joinOverride ?: if (spec.soften) StrokeJoin.Round else when (meta.getOrNull(comma + 2)) {
                'r' -> StrokeJoin.Round
                'b' -> StrokeJoin.Bevel
                else -> StrokeJoin.Miter
            }
            val strokeWidth =
                when {
                    spec.strokeDp != null && width > 0f -> spec.strokeDp * unit
                    spec.soften -> width * SOFT_STROKE * spec.strokeMult
                    else -> width * spec.strokeMult
                }
            val nodes = addPathNodes(d)

            // Optional duotone translucent interior fill
            if (spec.duotoneFillAlpha > 0f && kind == 'S') {
                builder.addPath(
                    pathData = nodes,
                    fill = SolidColor(Color.Black.copy(alpha = spec.duotoneFillAlpha)),
                )
            }

            // Optional neon double-stroke outer halo
            if (spec.neonHaloAlpha > 0f && (kind == 'S' || kind == 'B') && strokeWidth > 0f) {
                builder.addPath(
                    pathData = nodes,
                    stroke = SolidColor(Color.Black.copy(alpha = spec.neonHaloAlpha)),
                    strokeLineWidth = strokeWidth * 2.1f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }

            builder.addPath(
                pathData = nodes,
                pathFillType = if (kind == 'E') PathFillType.EvenOdd else PathFillType.NonZero,
                fill = if (kind == 'F' || kind == 'B' || kind == 'E') black else null,
                stroke = if (kind == 'S' || kind == 'B') black else null,
                strokeLineWidth = strokeWidth,
                strokeLineCap = cap,
                strokeLineJoin = join,
            )
        }

        if (needsGroup) builder.clearGroup()
        return builder.build()
    }

    private fun circlePath(cx: Float, cy: Float, r: Float): String =
        "M${cx - r},$cy A$r,$r 0 1 0 ${cx + r},$cy A$r,$r 0 1 0 ${cx - r},$cy Z"

    private fun roundedRectPath(x: Float, y: Float, w: Float, h: Float, r: Float): String =
        "M${x + r},$y H${x + w - r} A$r,$r 0 0 1 ${x + w},${y + r} V${y + h - r} A$r,$r 0 0 1 ${x + w - r},${y + h} H${x + r} A$r,$r 0 0 1 $x,${y + h - r} V${y + r} A$r,$r 0 0 1 ${x + r},$y Z"

    /** Builds an icon from the compact form written by the icon converter (see IconData.kt). */
    internal fun parse(name: String, data: String, strokeOverride: Float?, soften: Boolean = false): ImageVector {
        val parts = data.split(';')
        val head = parts[0].split(',')
        val vw = head[0].toFloat()
        val vh = head[1].toFloat()
        val ty = head[2].toFloat()
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, vw, vh)
        if (ty != 0f) builder.addGroup(translationY = ty)
        for (i in 1 until parts.size) {
            val p = parts[i]
            val bar = p.indexOf('|')
            if (bar < 0) continue
            val meta = p.substring(0, bar)
            val d = p.substring(bar + 1)
            val kind = meta[0]
            val comma = meta.indexOf(',')
            val width = meta.substring(1, comma).toFloat()
            val cap =
                if (soften) StrokeCap.Round else when (meta.getOrNull(comma + 1)) {
                    'r' -> StrokeCap.Round
                    's' -> StrokeCap.Square
                    else -> StrokeCap.Butt
                }
            val join =
                if (soften) StrokeJoin.Round else when (meta.getOrNull(comma + 2)) {
                    'r' -> StrokeJoin.Round
                    'b' -> StrokeJoin.Bevel
                    else -> StrokeJoin.Miter
                }
            val black = SolidColor(Color.Black)
            val strokeWidth =
                when {
                    strokeOverride != null && width > 0f -> strokeOverride * vw / 24f
                    soften -> width * SOFT_STROKE
                    else -> width
                }
            builder.addPath(
                pathData = addPathNodes(d),
                pathFillType = if (kind == 'E') PathFillType.EvenOdd else PathFillType.NonZero,
                fill = if (kind == 'F' || kind == 'B' || kind == 'E') black else null,
                stroke = if (kind == 'S' || kind == 'B') black else null,
                strokeLineWidth = strokeWidth,
                strokeLineCap = cap,
                strokeLineJoin = join,
            )
        }
        if (ty != 0f) builder.clearGroup()
        return builder.build()
    }
}
