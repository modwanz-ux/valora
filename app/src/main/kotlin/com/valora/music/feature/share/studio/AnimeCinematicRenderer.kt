package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import com.valora.music.R
import com.valora.music.feature.share.Gfx
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

enum class AnimeAmbientMotion {
    CITY_BOKEH,
    RAIN_STREAKS,
    SAKURA_PETALS,
    NEON_DRIZZLE,
    PASSING_LIGHTS,
    STARLIGHT_DRIFT,
}

/**
 * 6 curated transparent-background animated Anime character cutouts (32-frame RGBA Animated WebP)
 * with eye blink, wind-blown hair, and luminous outer silhouette glow layered over a customizable background.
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
    DUSK_STREET(
        drawableRes = R.drawable.anime_dusk_street,
        animatedAsset = "anime/anime_dusk_street.webp",
        label = "Dusk Glasses",
        subtitle = "Karakter anime monokrom transparan dengan aura putih lembut & kedipan natural.",
        accentColor = 0xFFE5E7EB.toInt(),
        rimColor = 0xFFFFF8E7.toInt(),
        ambientMotion = AnimeAmbientMotion.CITY_BOKEH,
        lightX = 0.25f,
        lightY = 0.22f,
    ),
    CYAN_RAIN(
        drawableRes = R.drawable.anime_cyan_rain,
        animatedAsset = "anime/anime_cyan_rain.webp",
        label = "Cyan Hoodie",
        subtitle = "Karakter anime hoodie gelap transparan dengan pantulan cahaya biru malam.",
        accentColor = 0xFF38BDF8.toInt(),
        rimColor = 0xFFE0F7FF.toInt(),
        ambientMotion = AnimeAmbientMotion.RAIN_STREAKS,
        lightX = 0.28f,
        lightY = 0.16f,
    ),
    MOONLIT_SAKURA(
        drawableRes = R.drawable.anime_moonlit_sakura,
        animatedAsset = "anime/anime_moonlit_sakura.webp",
        label = "Moonlit Girl",
        subtitle = "Gadis anime berambut panjang tertiup angin malam, latar transparan.",
        accentColor = 0xFFF472B6.toInt(),
        rimColor = 0xFFFFF1F2.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.26f,
        lightY = 0.22f,
    ),
    NEON_ROOFTOP(
        drawableRes = R.drawable.anime_neon_rooftop,
        animatedAsset = "anime/anime_neon_rooftop.webp",
        label = "Neon Youth",
        subtitle = "Karakter anime headphone bergaya malam modern, latar transparan.",
        accentColor = 0xFFE879F9.toInt(),
        rimColor = 0xFFE0F2FE.toInt(),
        ambientMotion = AnimeAmbientMotion.NEON_DRIZZLE,
        lightX = 0.28f,
        lightY = 0.24f,
    ),
    RAINY_TRAIN(
        drawableRes = R.drawable.anime_rainy_train,
        animatedAsset = "anime/anime_rainy_train.webp",
        label = "Sakura Breeze",
        subtitle = "Gadis anime berambut pink lembut tertiup angin, latar transparan.",
        accentColor = 0xFFFDA4AF.toInt(),
        rimColor = 0xFFFFF1F2.toInt(),
        ambientMotion = AnimeAmbientMotion.SAKURA_PETALS,
        lightX = 0.25f,
        lightY = 0.20f,
    ),
    STARRY_HORIZON(
        drawableRes = R.drawable.anime_starry_horizon,
        animatedAsset = "anime/anime_starry_horizon.webp",
        label = "Starry Coat",
        subtitle = "Karakter anime mantel gelap menatap langit malam, latar transparan.",
        accentColor = 0xFF818CF8.toInt(),
        rimColor = 0xFFE0E7FF.toInt(),
        ambientMotion = AnimeAmbientMotion.STARLIGHT_DRIFT,
        lightX = 0.24f,
        lightY = 0.18f,
    ),
}

/**
 * Transparent Anime Cutout + Customizable Background renderer used identically by Live Preview & MP4 Export.
 *
 * Layer stack:
 * 1. Customizable Background (Night Street photo, Midnight Blue, Pure Dark, Album Cover, or User Photo/Video)
 *    with manual Zoom, Blur, and Dim controls.
 * 2. Subtle atmospheric bokeh/rain/petals behind the character.
 * 3. Transparent Animated Anime Character (32-frame RGBA WebP or custom PNG/GIF/WebP) with signature
 *    soft glowing outer silhouette halo, manual Scale, X/Y Position, Opacity, Glow, and Color Tone.
 */
internal object AnimeCinematicRenderer {

    private val bitmapCache = ConcurrentHashMap<Int, Bitmap>()
    private val thumbCache = ConcurrentHashMap<Int, Bitmap>()
    private val glowCache = WeakHashMap<Bitmap, Bitmap>()
    private val glowLock = Any()

    private val particles = Array(48) { i ->
        fun h(s: Double): Float {
            val v = sin(s) * 43758.5453123
            return (v - floor(v)).toFloat()
        }
        floatArrayOf(
            h(i * 17.3 + 2.1),
            h(i * 31.7 + 9.4),
            h(i * 53.9 + 5.7),
            h(i * 79.1 + 13.2),
        )
    }

    fun loadDrawable(context: Context, @DrawableRes resId: Int): Bitmap? {
        bitmapCache[resId]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
        if (bmp != null) bitmapCache[resId] = bmp
        return bmp
    }

    fun loadBitmap(context: Context, style: AnimeStyle): Bitmap? = loadDrawable(context, style.drawableRes)

    /** Lightweight transparent RGBA portrait thumbnail for the 2x3 Anime picker grid. */
    fun loadThumbnail(context: Context, style: AnimeStyle): Bitmap? {
        thumbCache[style.drawableRes]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = 2
        }
        val decoded = runCatching {
            BitmapFactory.decodeResource(context.resources, style.drawableRes, opts)
        }.getOrNull() ?: return null
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, 180, 240, true)
        }.getOrDefault(decoded)
        thumbCache[style.drawableRes] = scaled
        return scaled
    }

    /**
     * Builds & caches a software-blurred silhouette halo bitmap from the character's alpha channel.
     * Rendering via a pre-blurred software bitmap guarantees identical glowing white outline on both
     * GPU-accelerated Live Preview and software MP4 Export across all Android devices.
     */
    private fun getOrBuildGlowBitmap(src: Bitmap): Bitmap? {
        synchronized(glowLock) {
            glowCache[src]?.let { if (!it.isRecycled) return it }
            val pad = 16
            val smallW = (src.width / 3).coerceIn(64, 220)
            val smallH = (src.height / 3).coerceIn(64, 280)
            val outW = smallW + pad * 2
            val outH = smallH + pad * 2
            val alphaSmall = runCatching {
                val scaled = Bitmap.createScaledBitmap(src, smallW, smallH, true)
                val alpha = scaled.extractAlpha()
                if (scaled != src) scaled.recycle()
                alpha
            }.getOrNull() ?: return null

            val glowBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(glowBmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                color = Color.WHITE
                maskFilter = BlurMaskFilter(11f, BlurMaskFilter.Blur.NORMAL)
            }
            c.drawBitmap(alphaSmall, pad.toFloat(), pad.toFloat(), p)
            alphaSmall.recycle()
            glowCache[src] = glowBmp
            return glowBmp
        }
    }

    fun drawScene(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tSec: Float,
        config: MusicVideoConfig,
        coverBitmap: Bitmap? = null,
        mediaCache: GayaMediaCache? = null,
        exactExport: Boolean = false,
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val tMs = tSec * 1000f
        val style = config.animeStyle
        val eff = config.effectIntensity.coerceIn(0.15f, 1.0f)

        // 1. CUSTOMIZABLE BACKGROUND LAYER
        drawCustomBackground(
            context = context,
            canvas = canvas,
            wf = wf,
            hf = hf,
            tSec = tSec,
            tMs = tMs.toLong(),
            config = config,
            coverBitmap = coverBitmap,
            mediaCache = mediaCache,
            exactExport = exactExport,
        )

        // 2. SUBTLE ATMOSPHERIC DEPTH BEHIND CHARACTER
        drawAtmosphere(canvas, wf, hf, tSec, style, eff * 0.55f)

        // 3. TRANSPARENT ANIMATED ANIME CHARACTER CUTOUT + OUTER GLOW
        val animSeq = if (!config.customAnimeMediaUri.isNullOrBlank()) {
            AnimatedMediaDecoder.loadCustomUri(context, config.customAnimeMediaUri)
        } else {
            AnimatedMediaDecoder.loadAssetWebp(context, style.animatedAsset)
        }
        val charBmp = animSeq?.frameAt(tMs) ?: loadBitmap(context, style)
        if (charBmp != null && !charBmp.isRecycled) {
            drawTransparentCharacter(
                canvas = canvas,
                wf = wf,
                hf = hf,
                tSec = tSec,
                charBmp = charBmp,
                config = config,
                style = style,
            )
        }
    }

    private fun drawCustomBackground(
        context: Context,
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        tMs: Long,
        config: MusicVideoConfig,
        coverBitmap: Bitmap?,
        mediaCache: GayaMediaCache?,
        exactExport: Boolean,
    ) {
        val customBgBmp: Bitmap? = when {
            !config.animeCustomBgUri.isNullOrBlank() && mediaCache != null -> {
                if (config.animeCustomBgIsVideo) {
                    mediaCache.loadVideoFrame(config.animeCustomBgUri, tMs, exactExport)
                } else {
                    mediaCache.loadImage(config.animeCustomBgUri, 1920)
                }
            }
            config.animeBgPreset == AnimeBgPreset.NIGHT_STREET -> {
                loadDrawable(context, R.drawable.bg_anime_night_street)
            }
            config.animeBgPreset == AnimeBgPreset.ALBUM_COVER -> {
                coverBitmap?.takeIf { !it.isRecycled }
            }
            else -> null
        }

        if (customBgBmp != null && !customBgBmp.isRecycled) {
            val bgToDraw = if (config.animeBgBlur > 0.04f) {
                fastBlurBitmap(customBgBmp, config.animeBgBlur)
            } else {
                customBgBmp
            }
            val srcRatio = bgToDraw.width.toFloat() / bgToDraw.height.toFloat().coerceAtLeast(1f)
            val dstRatio = wf / hf.coerceAtLeast(1f)
            val zoom = config.animeBgZoom.coerceIn(1.0f, 2.0f) * (1.03f + 0.012f * sin(tSec * 0.25f))
            val drawW: Float
            val drawH: Float
            if (srcRatio > dstRatio) {
                drawH = hf * zoom
                drawW = drawH * srcRatio
            } else {
                drawW = wf * zoom
                drawH = drawW / srcRatio
            }
            val driftX = sin(tSec * 0.22f) * wf * 0.008f
            val driftY = cos(tSec * 0.18f) * hf * 0.006f
            val left = (wf - drawW) * 0.5f + driftX
            val top = (hf - drawH) * 0.5f + driftY
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bgToDraw, null, RectF(left, top, left + drawW, top + drawH), bgPaint)
            if (bgToDraw != customBgBmp && !bgToDraw.isRecycled) {
                bgToDraw.recycle()
            }
        } else if (config.animeBgPreset == AnimeBgPreset.MIDNIGHT_BLUE) {
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    0f,
                    hf,
                    intArrayOf(0xFF0C1A36.toInt(), 0xFF071022.toInt(), 0xFF03050A.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, wf, hf, grad)
        } else {
            // PURE_DARK
            canvas.drawColor(0xFF06070A.toInt())
        }

        // User-controlled dim overlay for clean lyric readability
        val dimAlpha = config.animeBgDim.coerceIn(0f, 0.90f)
        if (dimAlpha > 0.01f) {
            canvas.drawColor(Gfx.withAlpha(Color.BLACK, dimAlpha))
        }

        // Soft cinematic vignette
        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                wf * 0.5f,
                hf * 0.45f,
                max(wf, hf) * 0.78f,
                intArrayOf(Color.TRANSPARENT, 0x66000000),
                floatArrayOf(0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, vig)
    }

    private fun drawTransparentCharacter(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        tSec: Float,
        charBmp: Bitmap,
        config: MusicVideoConfig,
        style: AnimeStyle,
    ) {
        val scale = config.animeCharScale.coerceIn(0.45f, 1.55f)
        val aspect = charBmp.width.toFloat() / charBmp.height.toFloat().coerceAtLeast(1f)
        val drawH = hf * 0.96f * scale
        val drawW = drawH * aspect

        // Default placement matches Video 2: bottom-left when lyrics are on right, or bottom-right when lyrics are on left
        val textRight = config.textSide == VideoTextSide.RIGHT
        val defaultCenterX = if (textRight) wf * 0.24f else wf * 0.76f
        val floatY = sin(tSec * 1.15f) * hf * 0.007f
        val swayX = cos(tSec * 0.75f) * wf * 0.003f

        val cx = defaultCenterX + config.animeCharOffsetX * wf + swayX
        val bottomY = hf * 1.03f + config.animeCharOffsetY * hf + floatY
        val left = cx - drawW * 0.5f
        val top = bottomY - drawH
        val dst = RectF(left, top, left + drawW, bottomY)

        val charAlpha = (config.animeCharOpacity.coerceIn(0.20f, 1.0f) * 255f).toInt().coerceIn(0, 255)
        val glowStrength = config.animeCharGlow.coerceIn(0f, 1.0f)

        // Signature Video 2 soft luminous white/cream outer silhouette aura
        if (glowStrength > 0.02f) {
            val glowBmp = getOrBuildGlowBitmap(charBmp)
            if (glowBmp != null && !glowBmp.isRecycled) {
                val padX = drawW * (16f / ((charBmp.width / 3f).coerceIn(64f, 220f)))
                val padY = drawH * (16f / ((charBmp.height / 3f).coerceIn(64f, 280f)))
                val expand = 0.014f * glowStrength
                val glowRect = RectF(
                    dst.left - padX - drawW * expand,
                    dst.top - padY - drawH * expand,
                    dst.right + padX + drawW * expand,
                    dst.bottom + padY + drawH * expand,
                )
                val pulse = 0.88f + 0.12f * sin(tSec * 1.4f)
                val glowTint = if (config.animeCharTone == AnimeColorTone.COOL_NIGHT) 0xFFBAE6FD.toInt() else style.rimColor
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (225f * glowStrength * pulse * (charAlpha / 255f)).toInt().coerceIn(0, 255)
                    colorFilter = PorterDuffColorFilter(glowTint, PorterDuff.Mode.SRC_IN)
                }
                canvas.drawBitmap(glowBmp, null, glowRect, glowPaint)
                // Second tighter crisp rim pass for Video 2's luminous edge
                if (glowStrength > 0.35f) {
                    val innerRect = RectF(
                        dst.left - padX * 0.72f,
                        dst.top - padY * 0.72f,
                        dst.right + padX * 0.72f,
                        dst.bottom + padY * 0.72f,
                    )
                    glowPaint.alpha = (165f * glowStrength * (charAlpha / 255f)).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(glowBmp, null, innerRect, glowPaint)
                }
            }
        }

        // Character bitmap with optional color tone filter
        val charPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = charAlpha
            colorFilter = buildToneFilter(config.animeCharTone)
        }
        canvas.drawBitmap(charBmp, null, dst, charPaint)
    }

    private fun buildToneFilter(tone: AnimeColorTone): ColorMatrixColorFilter? =
        when (tone) {
            AnimeColorTone.ORIGINAL -> null
            AnimeColorTone.MONOCHROME -> ColorMatrixColorFilter(
                ColorMatrix().apply {
                    setSaturation(0f)
                },
            )
            AnimeColorTone.COOL_NIGHT -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0.86f, 0f, 0f, 0f, -6f,
                        0f, 0.94f, 0f, 0f, 2f,
                        0f, 0f, 1.12f, 0f, 14f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
            AnimeColorTone.WARM_DUSK -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.10f, 0f, 0f, 0f, 10f,
                        0f, 1.00f, 0f, 0f, 4f,
                        0f, 0f, 0.86f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

    /** Fast downscale-upscale blur (works identically on all Android API levels with zero RenderScript). */
    private fun fastBlurBitmap(src: Bitmap, amount: Float): Bitmap {
        val factor = (2f + amount.coerceIn(0f, 1f) * 18f)
        val sw = (src.width / factor).toInt().coerceAtLeast(16)
        val sh = (src.height / factor).toInt().coerceAtLeast(16)
        return runCatching {
            val tiny = Bitmap.createScaledBitmap(src, sw, sh, true)
            val up = Bitmap.createScaledBitmap(tiny, src.width.coerceAtMost(960), src.height.coerceAtMost(540), true)
            if (tiny != src && tiny != up) tiny.recycle()
            up
        }.getOrDefault(src)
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
                    val len = hf * (0.032f + s[2] * 0.045f)
                    p.strokeWidth = max(1.0f, hf * (0.0011f + s[2] * 0.0013f))
                    val col = if (isNeon && i % 3 == 0) style.accentColor else style.rimColor
                    p.color = Gfx.withAlpha(col, (0.12f + s[2] * 0.22f) * eff)
                    val px = xFrac * wf
                    val py = yFrac * hf
                    canvas.drawLine(px, py, px - len * 0.14f, py + len, p)
                }
            }

            AnimeAmbientMotion.CITY_BOKEH -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 18) {
                    val s = particles[i]
                    val x = ((s[0] + sin(tSec * 0.22f + s[3] * 6f) * 0.025f) * wf)
                    val y = ((s[1] - tSec * (0.015f + s[2] * 0.018f)) % 1f + 1f) % 1f * hf
                    val r = hf * (0.006f + s[2] * 0.016f)
                    val twinkle = 0.55f + 0.45f * sin(tSec * (1.1f + s[3]) + i)
                    val col = if (i % 2 == 0) style.rimColor else style.accentColor
                    p.shader = RadialGradient(
                        x,
                        y,
                        r,
                        intArrayOf(Gfx.withAlpha(col, 0.22f * twinkle * eff), Color.TRANSPARENT),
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
                for (i in 0 until 24) {
                    val s = particles[i]
                    val fall = (s[1] + tSec * (0.055f + s[2] * 0.06f)) % 1.15f - 0.07f
                    val drift = (s[0] - tSec * (0.03f + s[2] * 0.028f) + sin(tSec * 1.4f + s[3] * 6f) * 0.025f)
                    val x = ((drift % 1.15f) + 1.15f) % 1.15f * wf - wf * 0.05f
                    val y = fall * hf
                    val rw = hf * (0.007f + s[2] * 0.008f)
                    val rh = rw * (0.48f + 0.25f * sin(tSec * 2.2f + i))
                    val rot = (tSec * (35f + s[3] * 55f) + i * 27f) % 360f
                    p.color = Gfx.withAlpha(if (i % 3 == 0) Color.WHITE else style.accentColor, (0.36f + s[2] * 0.34f) * eff)
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(rot)
                    oval.set(-rw, -rh, rw, rh)
                    canvas.drawOval(oval, p)
                    canvas.restore()
                }
            }

            AnimeAmbientMotion.PASSING_LIGHTS, AnimeAmbientMotion.STARLIGHT_DRIFT -> {
                p.style = Paint.Style.FILL
                for (i in 0 until 32) {
                    val s = particles[i]
                    val x = s[0] * wf
                    val y = s[1] * hf * 0.65f
                    val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(tSec * (1.3f + s[3] * 2.2f) + i * 1.7f))
                    val r = max(1.2f, hf * (0.0014f + s[2] * 0.0020f))
                    p.color = Gfx.withAlpha(if (i % 4 == 0) style.rimColor else Color.WHITE, 0.48f * twinkle * eff)
                    canvas.drawCircle(x, y, r, p)
                }
            }
        }
    }
}
