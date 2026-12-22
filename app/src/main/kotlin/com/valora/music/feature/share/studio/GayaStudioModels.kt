package com.valora.music.feature.share.studio

import kotlin.math.abs

/**
 * VALORA GAYA Studio — Full Manual Multi-Layer & Timeline Cinematic Editor Models.
 * All spatial coordinates are normalized (0f..1f) so Live Preview and Final MP4 Export
 * render with 100% consistent positioning, scale, crop, timing, and typography.
 */

enum class GayaAspectRatio(val label: String, val w720: Int, val h720: Int, val w1080: Int, val h1080: Int) {
    RATIO_16_9("16:9", 1280, 720, 1920, 1080),
    RATIO_9_16("9:16", 720, 1280, 1080, 1920),
    RATIO_1_1("1:1", 720, 720, 1080, 1080),
    RATIO_4_5("4:5", 720, 900, 1080, 1350),
    ;

    fun widthFor(q: VideoExportQuality): Int = if (q == VideoExportQuality.HD_720P) w720 else w1080
    fun heightFor(q: VideoExportQuality): Int = if (q == VideoExportQuality.HD_720P) h720 else h1080
    fun previewWidth(): Int = when (this) {
        RATIO_16_9 -> 854
        RATIO_9_16 -> 540
        RATIO_1_1 -> 640
        RATIO_4_5 -> 576
    }
    fun previewHeight(): Int = when (this) {
        RATIO_16_9 -> 480
        RATIO_9_16 -> 960
        RATIO_1_1 -> 640
        RATIO_4_5 -> 720
    }
}

enum class GayaMediaKind(val label: String) {
    NONE("Warna / Gradasi"),
    IMAGE("Foto"),
    VIDEO("Video"),
}

enum class GayaBlendMode(val label: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    ADD("Add / Glow"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    LIGHTEN("Lighten"),
    DARKEN("Darken"),
}

enum class GayaMaskShape(val label: String) {
    NONE("Tanpa Mask"),
    ROUNDED("Sudut Bulat"),
    CIRCLE("Lingkaran"),
    VIGNETTE_SOFT("Tepi Lembut"),
    TOP_FADE("Fade Atas"),
    BOTTOM_FADE("Fade Bawah"),
}

enum class GayaAnimation(val label: String) {
    NONE("Diam"),
    FADE("Fade Halus"),
    SLIDE_UP("Geser Naik"),
    SLIDE_DOWN("Geser Turun"),
    SLIDE_LEFT("Geser Kiri"),
    SLIDE_RIGHT("Geser Kanan"),
    ZOOM_IN("Zoom Masuk"),
    ZOOM_OUT("Zoom Keluar"),
    KEN_BURNS("Ken Burns"),
    FLOAT_WAVE("Mengambang"),
    TYPEWRITER_WORDS("Per-Kata"),
}

enum class GayaLayerKind(val label: String) {
    BACKGROUND("Background"),
    IMAGE_OVERLAY("Overlay Foto"),
    VIDEO_OVERLAY("Overlay Video"),
    LYRICS("Lirik Sinkron"),
    ARTIST("Nama Artis"),
    TITLE("Judul Lagu"),
    EXTRA_TEXT("Teks Tambahan"),
    LIGHTING("Cahaya"),
    PARTICLES("Partikel"),
    CINEMATIC_FX("Efek Sinematik"),
}

enum class CinematicFxType(val label: String) {
    BLOOM("Bloom"),
    GLOW("Glow"),
    LENS_FLARE("Lens Flare"),
    BOKEH("Bokeh"),
    FILM_GRAIN("Film Grain"),
    VIGNETTE("Vignette"),
    MOTION_BLUR("Motion Blur"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    LIGHT_RAYS("Light Rays"),
    PARTICLES("Particles"),
    FOG("Fog"),
    RAIN("Rain Effect"),
    COLOR_GRADING("Color Grading"),
    CINEMATIC_LIGHTING("Cinematic Lighting"),
}

data class GayaKeyframe(
    val id: String,
    val timeSec: Float,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val scale: Float = 1.0f,
    val opacity: Float = 1.0f,
    val rotationDeg: Float = 0f,
)

data class GayaBackgroundConfig(
    val mediaKind: GayaMediaKind = GayaMediaKind.NONE,
    val mediaUri: String? = null,
    val colorTop: Int = 0xFF040C14.toInt(),
    val colorBot: Int = 0xFF0B1F2E.toInt(),
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val zoom: Float = 1.0f,
    val fillCrop: Boolean = true,
    val blur: Float = 0f,
    val brightness: Float = 0.5f,
    val contrast: Float = 0.5f,
    val saturation: Float = 0.5f,
    val exposure: Float = 0.5f,
    val animation: GayaAnimation = GayaAnimation.KEN_BURNS,
)

data class GayaOverlayConfig(
    val mediaKind: GayaMediaKind = GayaMediaKind.IMAGE,
    val mediaUri: String? = null,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val widthFrac: Float = 0.45f,
    val heightFrac: Float = 0.45f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1.0f,
    val blendMode: GayaBlendMode = GayaBlendMode.NORMAL,
    val maskShape: GayaMaskShape = GayaMaskShape.NONE,
    val cropInset: Float = 0f,
    val blur: Float = 0f,
    val glow: Float = 0f,
    val shadow: Float = 0f,
)

data class GayaTextStyle(
    val customText: String = "",
    val font: StudioFont = StudioFont.OUTFIT,
    val customFontUri: String? = null,
    val sizeNorm: Float = 0.056f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val bold: Boolean = true,
    val align: CardAlign = CardAlign.LEFT,
    val letterSpacing: Float = 0.02f,
    val lineSpacing: Float = 1.18f,
    val posX: Float = 0.14f,
    val posY: Float = 0.52f,
    val maxWidthFrac: Float = 0.44f,
    val shadow: Float = 0.65f,
    val strokeWidth: Float = 0f,
    val strokeColor: Int = 0xFF000000.toInt(),
    val glow: Float = 0.45f,
    val glowColor: Int = 0xFF1CC8FF.toInt(),
    val opacity: Float = 1.0f,
    val showQuoteMark: Boolean = false,
    val showNextLine: Boolean = false,
    val animation: GayaAnimation = GayaAnimation.TYPEWRITER_WORDS,
    val animSpeed: Float = 1.0f,
)

data class CinematicFxItem(
    val type: CinematicFxType,
    val enabled: Boolean = false,
    val intensity: Float = 0.55f,
    val size: Float = 0.50f,
    val color: Int = 0xFF42D4FF.toInt(),
    val posX: Float = 0.78f,
    val posY: Float = 0.28f,
)

data class GayaCinematicFxConfig(
    val items: Map<CinematicFxType, CinematicFxItem> = defaultFxMap(),
) {
    fun get(type: CinematicFxType): CinematicFxItem = items[type] ?: CinematicFxItem(type)
    fun withItem(item: CinematicFxItem): GayaCinematicFxConfig = copy(items = items + (item.type to item))

    companion object {
        fun defaultFxMap(vararg enabled: CinematicFxItem): Map<CinematicFxType, CinematicFxItem> {
            val base = CinematicFxType.entries.associateWith { t ->
                val col = when (t) {
                    CinematicFxType.BLOOM, CinematicFxType.GLOW, CinematicFxType.LIGHT_RAYS -> 0xFF7CE2FF.toInt()
                    CinematicFxType.LENS_FLARE, CinematicFxType.BOKEH -> 0xFF38C8FF.toInt()
                    CinematicFxType.CINEMATIC_LIGHTING -> 0xFF18B8F0.toInt()
                    CinematicFxType.COLOR_GRADING -> 0xFF16384C.toInt()
                    else -> 0xFFFFFFFF.toInt()
                }
                CinematicFxItem(type = t, enabled = false, color = col)
            }.toMutableMap()
            enabled.forEach { base[it.type] = it }
            return base
        }
    }
}

data class GayaLayer(
    val id: String,
    val name: String,
    val kind: GayaLayerKind,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val startSec: Float = 0f,
    val endSec: Float = 60f,
    val animIn: GayaAnimation = GayaAnimation.FADE,
    val animOut: GayaAnimation = GayaAnimation.NONE,
    val animDurationSec: Float = 0.6f,
    val keyframes: List<GayaKeyframe> = emptyList(),
    val background: GayaBackgroundConfig? = null,
    val overlay: GayaOverlayConfig? = null,
    val text: GayaTextStyle? = null,
    val cinematicFx: GayaCinematicFxConfig? = null,
) {
    /** Evaluates smoothly interpolated transform values from keyframes at [tSec]. */
    fun evalKeyframes(tSec: Float, baseX: Float, baseY: Float, baseScale: Float, baseOpacity: Float, baseRot: Float): EvaluatedTransform {
        if (keyframes.isEmpty()) return EvaluatedTransform(baseX, baseY, baseScale, baseOpacity, baseRot)
        val sorted = keyframes.sortedBy { it.timeSec }
        if (tSec <= sorted.first().timeSec) {
            val k = sorted.first()
            return EvaluatedTransform(k.posX, k.posY, k.scale, k.opacity, k.rotationDeg)
        }
        if (tSec >= sorted.last().timeSec) {
            val k = sorted.last()
            return EvaluatedTransform(k.posX, k.posY, k.scale, k.opacity, k.rotationDeg)
        }
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (tSec >= a.timeSec && tSec <= b.timeSec) {
                val span = (b.timeSec - a.timeSec).coerceAtLeast(0.001f)
                val u = ((tSec - a.timeSec) / span).coerceIn(0f, 1f)
                val s = u * u * (3f - 2f * u)
                return EvaluatedTransform(
                    posX = a.posX + (b.posX - a.posX) * s,
                    posY = a.posY + (b.posY - a.posY) * s,
                    scale = a.scale + (b.scale - a.scale) * s,
                    opacity = a.opacity + (b.opacity - a.opacity) * s,
                    rotationDeg = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * s,
                )
            }
        }
        return EvaluatedTransform(baseX, baseY, baseScale, baseOpacity, baseRot)
    }

    /** Evaluates fade-in / fade-out envelope in [0f..1f] based on layer timeline window. */
    fun timelineEnvelope(tSec: Float): Float {
        if (tSec < startSec || tSec > endSec) return 0f
        val d = animDurationSec.coerceAtLeast(0.05f)
        var alpha = 1f
        if (animIn != GayaAnimation.NONE && tSec - startSec < d) {
            alpha = minOf(alpha, ((tSec - startSec) / d).coerceIn(0f, 1f))
        }
        if (animOut != GayaAnimation.NONE && endSec - tSec < d) {
            alpha = minOf(alpha, ((endSec - tSec) / d).coerceIn(0f, 1f))
        }
        return alpha
    }
}

data class EvaluatedTransform(
    val posX: Float,
    val posY: Float,
    val scale: Float,
    val opacity: Float,
    val rotationDeg: Float,
)

data class GayaProject(
    val enabled: Boolean = false,
    val name: String = "Gaya Kustom",
    val aspectRatio: GayaAspectRatio = GayaAspectRatio.RATIO_16_9,
    val layers: List<GayaLayer> = emptyList(),
) {
    fun updateLayer(layerId: String, transform: (GayaLayer) -> GayaLayer): GayaProject =
        copy(layers = layers.map { if (it.id == layerId) transform(it) else it })

    fun removeLayer(layerId: String): GayaProject =
        copy(layers = layers.filterNot { it.id == layerId })

    fun duplicateLayer(layerId: String): GayaProject {
        val idx = layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return this
        val src = layers[idx]
        val dup = src.copy(
            id = "lyr_${System.currentTimeMillis()}_${layers.size}",
            name = "${src.name} (Salinan)",
            locked = false,
        )
        val next = layers.toMutableList()
        next.add(idx + 1, dup)
        return copy(layers = next)
    }

    fun moveLayer(layerId: String, delta: Int): GayaProject {
        val idx = layers.indexOfFirst { it.id == layerId }
        val target = idx + delta
        if (idx < 0 || target !in layers.indices) return this
        val next = layers.toMutableList()
        val item = next.removeAt(idx)
        next.add(target, item)
        return copy(layers = next)
    }

    companion object {
        fun newId(prefix: String): String = "${prefix}_${System.currentTimeMillis()}_${abs((Math.random() * 9999).toInt())}"

        /** Builds a clean editable GAYA project from scratch (user uploads own photo/video & builds layers). */
        fun blank(clipDurSec: Float = 60f): GayaProject {
            val dur = clipDurSec.coerceAtLeast(10f)
            return GayaProject(
                enabled = true,
                name = "Gaya Baru",
                aspectRatio = GayaAspectRatio.RATIO_16_9,
                layers = listOf(
                    GayaLayer(
                        id = "bg_main",
                        name = "Background",
                        kind = GayaLayerKind.BACKGROUND,
                        startSec = 0f,
                        endSec = dur,
                        animIn = GayaAnimation.NONE,
                        background = GayaBackgroundConfig(colorTop = 0xFF0A0C12.toInt(), colorBot = 0xFF141824.toInt()),
                    ),
                    GayaLayer(
                        id = "lyr_lyrics",
                        name = "Lirik Sinkron",
                        kind = GayaLayerKind.LYRICS,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = 0.10f,
                            posY = 0.44f,
                            maxWidthFrac = 0.56f,
                            font = StudioFont.OUTFIT,
                            sizeNorm = 0.058f,
                            showQuoteMark = true,
                            animation = GayaAnimation.TYPEWRITER_WORDS,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_artist",
                        name = "Nama Artis",
                        kind = GayaLayerKind.ARTIST,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = 0.10f,
                            posY = 0.72f,
                            maxWidthFrac = 0.48f,
                            font = StudioFont.JAKARTA,
                            sizeNorm = 0.032f,
                            bold = true,
                            glow = 0.25f,
                            animation = GayaAnimation.FADE,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_title",
                        name = "Judul Lagu",
                        kind = GayaLayerKind.TITLE,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = 0.10f,
                            posY = 0.77f,
                            maxWidthFrac = 0.48f,
                            font = StudioFont.JAKARTA,
                            sizeNorm = 0.028f,
                            color = 0xC8D8E8F8.toInt(),
                            bold = false,
                            glow = 0.18f,
                            animation = GayaAnimation.FADE,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_fx",
                        name = "Efek Sinematik",
                        kind = GayaLayerKind.CINEMATIC_FX,
                        startSec = 0f,
                        endSec = dur,
                        cinematicFx = GayaCinematicFxConfig(),
                    ),
                ),
            )
        }

        /** Converts either root GAYA mode (Bunga or Anime Cinematic) into a manually editable multi-layer project. */
        fun fromPreset(preset: VideoTemplatePreset, clipDurSec: Float = 60f): GayaProject {
            val dur = clipDurSec.coerceAtLeast(10f)
            val isAnime = preset == VideoTemplatePreset.ANIME_CINEMATIC
            val fxMap = if (isAnime) {
                GayaCinematicFxConfig.defaultFxMap(
                    CinematicFxItem(CinematicFxType.RAIN, enabled = true, intensity = 0.72f, size = 0.55f),
                    CinematicFxItem(CinematicFxType.CINEMATIC_LIGHTING, enabled = true, intensity = 0.65f, color = 0xFF18B8F0.toInt(), posX = 0.76f, posY = 0.24f),
                    CinematicFxItem(CinematicFxType.BOKEH, enabled = true, intensity = 0.52f, color = 0xFF38C8FF.toInt()),
                    CinematicFxItem(CinematicFxType.VIGNETTE, enabled = true, intensity = 0.45f),
                )
            } else {
                GayaCinematicFxConfig.defaultFxMap(
                    CinematicFxItem(CinematicFxType.BLOOM, enabled = true, intensity = 0.45f, color = 0xFFFF9A3C.toInt()),
                    CinematicFxItem(CinematicFxType.BOKEH, enabled = true, intensity = 0.35f, color = 0xFFFFC078.toInt()),
                    CinematicFxItem(CinematicFxType.VIGNETTE, enabled = true, intensity = 0.35f),
                )
            }

            return GayaProject(
                enabled = true,
                name = preset.label,
                aspectRatio = GayaAspectRatio.RATIO_16_9,
                layers = listOf(
                    GayaLayer(
                        id = "bg_main",
                        name = "Background",
                        kind = GayaLayerKind.BACKGROUND,
                        startSec = 0f,
                        endSec = dur,
                        animIn = GayaAnimation.NONE,
                        background = GayaBackgroundConfig(
                            colorTop = preset.thumbTop,
                            colorBot = preset.thumbBot,
                            animation = GayaAnimation.KEN_BURNS,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_lyrics",
                        name = "Lirik Sinkron",
                        kind = GayaLayerKind.LYRICS,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = if (isAnime) 0.085f else 0.50f,
                            posY = 0.46f,
                            maxWidthFrac = if (isAnime) 0.44f else 0.72f,
                            font = preset.recommendedFont,
                            sizeNorm = 0.056f,
                            align = if (isAnime) CardAlign.LEFT else CardAlign.CENTER,
                            glow = if (isAnime) 0.55f else 0.28f,
                            glowColor = preset.accentColor,
                            showQuoteMark = preset.hasQuoteMark,
                            showNextLine = !isAnime,
                            animation = if (isAnime) GayaAnimation.TYPEWRITER_WORDS else GayaAnimation.FADE,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_artist",
                        name = "Nama Artis",
                        kind = GayaLayerKind.ARTIST,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = if (isAnime) 0.085f else 0.50f,
                            posY = 0.73f,
                            maxWidthFrac = 0.46f,
                            font = StudioFont.JAKARTA,
                            sizeNorm = 0.030f,
                            align = if (isAnime) CardAlign.LEFT else CardAlign.CENTER,
                            bold = true,
                            glow = 0.25f,
                            glowColor = preset.accentColor,
                            animation = GayaAnimation.FADE,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_title",
                        name = "Judul Lagu",
                        kind = GayaLayerKind.TITLE,
                        startSec = 0f,
                        endSec = dur,
                        text = GayaTextStyle(
                            posX = if (isAnime) 0.085f else 0.50f,
                            posY = 0.78f,
                            maxWidthFrac = 0.46f,
                            font = StudioFont.JAKARTA,
                            sizeNorm = 0.025f,
                            color = 0xC8D8E8F8.toInt(),
                            align = if (isAnime) CardAlign.LEFT else CardAlign.CENTER,
                            bold = false,
                            glow = 0.18f,
                            glowColor = preset.accentColor,
                            animation = GayaAnimation.FADE,
                        ),
                    ),
                    GayaLayer(
                        id = "lyr_fx",
                        name = "Efek Sinematik",
                        kind = GayaLayerKind.CINEMATIC_FX,
                        startSec = 0f,
                        endSec = dur,
                        cinematicFx = GayaCinematicFxConfig(fxMap),
                    ),
                ),
            )
        }
    }
}
