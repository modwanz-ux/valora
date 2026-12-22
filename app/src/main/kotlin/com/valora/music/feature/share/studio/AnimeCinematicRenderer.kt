package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import com.valora.music.R
import com.valora.music.feature.share.Gfx
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class AnimeAmbientMotion {
    RAIN_STREAKS,
    CITY_BOKEH,
    SAKURA_PETALS,
    NEON_DRIZZLE,
    PASSING_LIGHTS,
    STARLIGHT_DRIFT,
}

/**
 * 6 curated Anime Cinematic styles with studio-grade 16:9 WebP artwork,
 * rigid-face/flowing-hair mesh motion, dynamic rim lighting, and tailored atmospheric layers.
 */
enum class AnimeStyle(
    @DrawableRes val drawableRes: Int,
    val animatedAsset: String,
    val label: String,
    val subtitle: String,
    val accentColor: Int,
    val rimColor: Int,
    val ambientMotion: AnimeAmbientMotion,
    val lightX: Float,
    val lightY: Float,
) {
    CYAN_RAIN(
        drawableRes = R.drawable.anime_cyan_rain,
        animatedAsset = "anime/anime_cyan_rain.webp",
        label = "Cyan Rain",
        subtitle = "Hujan malam cyan dengan pencahayaan lampu jalan & gerimis halus.",
        accentColor = 0xFF38BDF8.toInt(),
        rimColor = 0xFF7CE8FF.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.56f,
        lightY = 0.08f,
    ),
    DUSK_STREET(
        drawableRes = R.drawable.anime_dusk_street,
        animatedAsset = "anime/anime_dusk_street.webp",
        label = "Dusk Street",
        subtitle = "Senja kota tenang dengan cahaya lampu jalan hangat & bokeh lembut.",
        accentColor = 0xFFF59E0B.toInt(),
        rimColor = 0xFFFDE68A.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.88f,
        lightY = 0.14f,
    ),
    MOONLIT_SAKURA(
        drawableRes = R.drawable.anime_moonlit_sakura,
        animatedAsset = "anime/anime_moonlit_sakura.webp",
        label = "Moonlit Sakura",
        subtitle = "Malam sakura bercahaya bulan dengan kelopak melayang halus.",
        accentColor = 0xFFF472B6.toInt(),
        rimColor = 0xFFFBCFE8.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.27f,
        lightY = 0.22f,
    ),
    NEON_ROOFTOP(
        drawableRes = R.drawable.anime_neon_rooftop,
        animatedAsset = "anime/anime_neon_rooftop.webp",
        label = "Neon Rooftop",
        subtitle = "Atap kota malam berhujan dengan pantulan neon cyan & magenta.",
        accentColor = 0xFFE879F9.toInt(),
        rimColor = 0xFF38BDF8.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.28f,
        lightY = 0.55f,
    ),
    RAINY_TRAIN(
        drawableRes = R.drawable.anime_rainy_train,
        animatedAsset = "anime/anime_rainy_train.webp",
        label = "Rainy Train",
        subtitle = "Jendela kereta malam berhujan dengan sorot lampu kota yang melintas.",
        accentColor = 0xFF60A5FA.toInt(),
        rimColor = 0xFFFCD34D.toInt(),
        ambientMotion = AnimeAmbientMotion.PASSING_LIGHTS,
        lightX = 0.24f,
        lightY = 0.12f,
    ),
    STARRY_HORIZON(
        drawableRes = R.drawable.anime_starry_horizon,
        animatedAsset = "anime/anime_starry_horizon.webp",
        label = "Starry Horizon",
        subtitle = "Tepi laut berbintang dengan angin malam & kilau cahaya bulan.",
        accentColor = 0xFF818CF8.toInt(),
        rimColor = 0xFFBAE6FD.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.24f,
        lightY = 0.20f,
    ),
}

/**
 * High-craft Anime Cinematic renderer used identically by Live Preview and Full HD MP4 Export.
 *
 * Uses a reusable 16x10 [Canvas.drawBitmapMesh] grid with a strict rigid-face protection zone
 * so the character's face, eyes, and proportions stay 100% consistent without distortion or flicker,
 * while hair fringes, clothing/shoulders, and background atmosphere move smoothly and organically.
 */
internal object AnimeCinematicRenderer {

    private const val MESH_COLS = 16
    private const val MESH_ROWS = 10
    private const val VERT_COUNT = (MESH_COLS + 1) * (MESH_ROWS + 1) * 2

    private val bitmapCache = ConcurrentHashMap<Int, Bitmap>()
    private val thumbCache = ConcurrentHashMap<Int, Bitmap>()
    private val meshVertsLocal = ThreadLocal.withInitial { FloatArray(VERT_COUNT) }

    // Deterministic particle seeds for zero-flicker rain, petals, bokeh, and starlight
    private val particles = Array(56) { i ->
        fun h(s: Double): Float {
            val v = sin(s) * 43758.5453123
            return (v - floor(v)).toFloat()
        }
        floatArrayOf(
            h(i * 17.3 + 2.1), // x0
            h(i * 31.7 + 9.4), // y0
            h(i * 53.9 + 5.7), // size/depth
            h(i * 79.1 + 13.2), // speed/phase
        )
    }

    fun loadBitmap(context: Context, style: AnimeStyle): Bitmap? {
        bitmapCache[style.drawableRes]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, style.drawableRes, opts)
        }.getOrNull()
        if (bmp != null) {
            bitmapCache[style.drawableRes] = bmp
        }
        return bmp
    }

    /** Lightweight 240x135 thumbnail for the GAYA VISUAL Anime picker grid. */
    fun loadThumbnail(context: Context, style: AnimeStyle): Bitmap? {
        thumbCache[style.drawableRes]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = 4
        }
        val decoded = runCatching {
            BitmapFactory.decodeResource(context.resources, style.drawableRes, opts)
        }.getOrNull() ?: return null
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, 240, 135, true)
        }.getOrDefault(decoded)
        thumbCache[style.drawableRes] = scaled
        return scaled
    }

    /**
     * Renders the complete animated Anime Cinematic backdrop + character motion + atmospheric depth.
     * Supports [mirrorForRightText] so when user picks "Teks Kanan", the character smoothly shifts left.
     */
    fun drawScene(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tSec: Float,
        style: AnimeStyle,
        intensity: Float = 0.65f,
        mirrorForRightText: Boolean = false,
        customAnimeUri: String? = null,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val tMs = tSec * 1000f
        val animSeq = if (!customAnimeUri.isNullOrBlank()) {
            AnimatedMediaDecoder.loadCustomUri(context, customAnimeUri)
        } else {
            AnimatedMediaDecoder.loadAssetWebp(context, style.animatedAsset)
        }
        val animFrame = animSeq?.frameAt(tMs)
        val bmp = animFrame ?: loadBitmap(context, style)
        val eff = intensity.coerceIn(0.15f, 1.0f)

        if (bmp == null || bmp.isRecycled) {
            val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, wf, hf, 0xFF040C14.toInt(), 0xFF0E2233.toInt(), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, wf, hf, fallback)
            return
        }

        // Compute cover-fit scale with gentle 4.5% cinematic camera breathing (zero abrupt zoom)
        val srcRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val dstRatio = wf / hf.coerceAtLeast(1f)
        val breathScale = 1.045f + 0.014f * sin(tSec * 0.34f) * eff
        val drawW: Float
        val drawH: Float
        if (srcRatio > dstRatio) {
            drawH = hf * breathScale
            drawW = drawH * srcRatio
        } else {
            drawW = wf * breathScale
            drawH = drawW / srcRatio
        }

        // Gentle cinematic handheld camera float (tiny, smooth, natural)
        val camDriftX = sin(tSec * 0.28f) * wf * 0.008f * eff
        val camDriftY = cos(tSec * 0.23f) * hf * 0.006f * eff
        val baseLeft = (wf - drawW) * 0.5f + camDriftX
        val baseTop = (hf - drawH) * 0.5f + camDriftY

        // Populate reusable 16x10 deformation mesh:
        // - Rigid face protection zone around normalized (0.63..0.80, 0.22..0.52) -> 0 distortion on face/eyes!
        // - Subtle breathing lift on torso/shoulders (y > 0.55, x > 0.50)
        // - Organic wind-sway on hair fringes & outer foliage (y < 0.45 or outer edges)
        val verts = meshVertsLocal.get() ?: FloatArray(VERT_COUNT)
        var idx = 0
        for (row in 0..MESH_ROWS) {
            val v = row.toFloat() / MESH_ROWS
            for (col in 0..MESH_COLS) {
                val u = col.toFloat() / MESH_COLS
                var vx = baseLeft + u * drawW
                var vy = baseTop + v * drawH

                // Distance from character's face center (approx u=0.70, v=0.36 in our 6 curated scenes)
                val fdx = (u - 0.70f) / 0.14f
                val fdy = (v - 0.36f) / 0.18f
                val faceDistSq = fdx * fdx + fdy * fdy
                // Smoothly 0 inside face, ramping to 1 outside face
                val faceMask = ((faceDistSq - 0.85f) / 1.15f).coerceIn(0f, 1f)

                // Pin outer frame borders slightly so edges never pull inside viewport
                val edgePin = min(min(u, 1f - u), min(v, 1f - v)).coerceIn(0f, 0.12f) / 0.12f

                // 1. Hair & foliage gentle breeze wave (upper half & character periphery)
                val hairBand = ((1f - v * 1.15f).coerceIn(0f, 1f)) * faceMask * edgePin
                val swayX = sin(tSec * 1.55f + u * 5.2f + v * 3.1f) * wf * 0.0038f * eff * hairBand
                val swayY = cos(tSec * 1.25f + u * 4.4f) * hf * 0.0022f * eff * hairBand

                // 2. Natural chest/shoulder breathing (lower-right character zone)
                val torsoMask = ((v - 0.52f) / 0.35f).coerceIn(0f, 1f) * ((u - 0.45f) / 0.30f).coerceIn(0f, 1f) * edgePin
                val breathY = -sin(tSec * 1.15f) * hf * 0.0042f * eff * torsoMask

                // 3. Subtle background depth parallax on left atmospheric side
                val bgMask = ((0.52f - u) / 0.42f).coerceIn(0f, 1f) * edgePin
                val parallaxX = sin(tSec * 0.42f + v * 1.5f) * wf * 0.0045f * eff * bgMask

                vx += swayX + parallaxX
                vy += swayY + breathY

                verts[idx++] = vx
                verts[idx++] = vy
            }
        }

        val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.save()
        if (mirrorForRightText) {
            canvas.scale(-1f, 1f, wf * 0.5f, hf * 0.5f)
        }
        if (animFrame != null) {
            val dst = RectF(baseLeft, baseTop, baseLeft + drawW, baseTop + drawH)
            canvas.drawBitmap(animFrame, null, dst, meshPaint)
        } else {
            canvas.drawBitmapMesh(bmp, MESH_COLS, MESH_ROWS, verts, 0, null, 0, meshPaint)
        }
        canvas.restore()

        // Dynamic volumetric light & rim-light breathing anchored to scene light source
        val lx = if (mirrorForRightText) wf * (1f - style.lightX) else wf * style.lightX
        val ly = hf * style.lightY
        val pulse = 0.78f + 0.22f * sin(tSec * 0.95f)
        val glowR = max(wf, hf) * (0.42f + 0.04f * sin(tSec * 0.65f))
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                lx,
                ly,
                glowR,
                intArrayOf(
                    Gfx.withAlpha(style.rimColor, 0.24f * pulse * eff),
                    Gfx.withAlpha(style.accentColor, 0.10f * pulse * eff),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, glowPaint)

        // Tailored atmospheric motion layer (rain, petals, bokeh, passing lights, starlight)
        drawAtmosphere(canvas, wf, hf, tSec, style, eff)

        // Subtle cinematic vignette + text-side legibility scrim
        val scrimLeft = if (mirrorForRightText) 0x10000000 else 0x8C02060C.toInt()
        val scrimRight = if (mirrorForRightText) 0x8C02060C.toInt() else 0x10000000
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                wf,
                0f,
                intArrayOf(scrimLeft, 0x3002060C, scrimRight),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, scrimPaint)

        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                wf * 0.5f,
                hf * 0.5f,
                max(wf, hf) * 0.78f,
                intArrayOf(Color.TRANSPARENT, 0x58000000),
                floatArrayOf(0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, vig)
    }

    private fun drawAtmosphere(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        style: AnimeStyle,
        eff: Float,
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style.ambientMotion) {
            AnimeAmbientMotion.RAIN_STREAKS, AnimeAmbientMotion.NEON_DRIZZLE -> {
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                val isNeon = style.ambientMotion == AnimeAmbientMotion.NEON_DRIZZLE
                for (i in particles.indices) {
                    val s = particles[i]
                    val speed = 0.65f + s[2] * 0.75f
                    val yFrac = (s[1] + tSec * speed) % 1.15f - 0.08f
                    val xFrac = (s[0] + (yFrac * 0.07f)) % 1.0f
                    val len = hf * (0.032f + s[2] * 0.048f)
                    p.strokeWidth = max(1.0f, hf * (0.0011f + s[2] * 0.0014f))
                    val col = if (isNeon && i % 3 == 0) style.accentColor else style.rimColor
                    p.color = Gfx.withAlpha(col, (0.14f + s[2] * 0.24f) * eff)
                    val px = xFrac * wf
                    val py = yFrac * hf
                    canvas.drawLine(px, py, px - len * 0.14f, py + len, p)
                }
            }

            AnimeAmbientMotion.CITY_BOKEH -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 24) {
                    val s = particles[i]
                    val x = ((s[0] + sin(tSec * 0.25f + s[3] * 6f) * 0.03f) * wf)
                    val y = ((s[1] - tSec * (0.018f + s[2] * 0.02f)) % 1f + 1f) % 1f * hf
                    val r = hf * (0.008f + s[2] * 0.022f)
                    val twinkle = 0.55f + 0.45f * sin(tSec * (1.2f + s[3]) + i)
                    val col = if (i % 2 == 0) style.rimColor else style.accentColor
                    p.shader = RadialGradient(
                        x,
                        y,
                        r,
                        intArrayOf(Gfx.withAlpha(col, 0.28f * twinkle * eff), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(x, y, r, p)
                }
                p.shader = null
            }

            AnimeAmbientMotion.SAKURA_PETALS -> {
                p.style = Paint.Style.FILL
                val oval = RectF()
                for (i in 0 until 30) {
                    val s = particles[i]
                    val fall = (s[1] + tSec * (0.06f + s[2] * 0.065f)) % 1.15f - 0.07f
                    val drift = (s[0] - tSec * (0.035f + s[2] * 0.03f) + sin(tSec * 1.4f + s[3] * 6f) * 0.025f)
                    val x = ((drift % 1.15f) + 1.15f) % 1.15f * wf - wf * 0.05f
                    val y = fall * hf
                    val rw = hf * (0.008f + s[2] * 0.009f)
                    val rh = rw * (0.48f + 0.25f * sin(tSec * 2.2f + i))
                    val rot = (tSec * (35f + s[3] * 55f) + i * 27f) % 360f
                    p.color = Gfx.withAlpha(if (i % 3 == 0) Color.WHITE else style.rimColor, (0.42f + s[2] * 0.38f) * eff)
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(rot)
                    oval.set(-rw, -rh, rw, rh)
                    canvas.drawOval(oval, p)
                    canvas.restore()
                }
            }

            AnimeAmbientMotion.PASSING_LIGHTS -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 18) {
                    val s = particles[i]
                    val speed = 0.22f + s[2] * 0.35f
                    val x = ((s[0] + tSec * speed) % 1.3f - 0.15f) * wf
                    val y = (0.18f + s[1] * 0.65f) * hf
                    val rw = wf * (0.045f + s[2] * 0.08f)
                    val rh = hf * (0.012f + s[2] * 0.018f)
                    val col = if (i % 2 == 0) style.accentColor else style.rimColor
                    p.shader = RadialGradient(
                        x,
                        y,
                        rw,
                        intArrayOf(Gfx.withAlpha(col, 0.22f * eff), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.scale(1f, rh / rw.coerceAtLeast(1f))
                    canvas.drawCircle(0f, 0f, rw, p)
                    canvas.restore()
                }
                p.shader = null
            }

            AnimeAmbientMotion.STARLIGHT_DRIFT -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 42) {
                    val s = particles[i]
                    val x = s[0] * wf
                    val y = s[1] * hf * 0.62f
                    val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(tSec * (1.3f + s[3] * 2.2f) + i * 1.7f))
                    val r = max(1.2f, hf * (0.0014f + s[2] * 0.0022f))
                    p.color = Gfx.withAlpha(if (i % 4 == 0) style.rimColor else Color.WHITE, 0.55f * twinkle * eff)
                    canvas.drawCircle(x, y, r, p)
                }
                // Soft water shimmer lines in lower-left ocean
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 14) {
                    val s = particles[i + 20]
                    val y = hf * (0.68f + s[1] * 0.28f)
                    val x = wf * (0.08f + s[0] * 0.42f + sin(tSec * 1.1f + i) * 0.015f)
                    val len = wf * (0.025f + s[2] * 0.045f)
                    val shimmer = 0.35f + 0.65f * (0.5f + 0.5f * sin(tSec * 2.0f + i * 2.1f))
                    p.strokeWidth = max(1.2f, hf * 0.0018f)
                    p.color = Gfx.withAlpha(style.rimColor, 0.26f * shimmer * eff)
                    canvas.drawLine(x - len * 0.5f, y, x + len * 0.5f, y, p)
                }
            }
        }
    }
}
