package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Native Android Canvas Renderer for the `lyrics-to-code-music-video` engine (`v49`).
 *
 * Faithfully renders all 7 built-in themes (Sakura Light, Midnight Neon, Matrix Terminal,
 * Sunset Retro, Ocean Calm, Mono Paper, Candy Pop) across 9:16, 16:9, and 1:1 canvases:
 * - Guaranteed opaque frame clear (zero frame-to-frame ghosting).
 * - Back-layer theme gradients, synthwave grid, beat flash, and spectrum bars/waves.
 * - 3D tilted IDE editor window tracking the active typing caret with traffic lights, tabs,
 *   breadcrumbs, activity bar, line numbers, indent guides, word-box highlight, popping typed
 *   character, bar/block caret, autocomplete dropdown, hover hint card, inlay pills, code-lens,
 *   and wavy error squiggles.
 * - Deterministic seekable particle system (confetti, hearts, orbs, sparkles, streamers,
 *   bubbles, matrix katakana/code glyphs, notes, emoji, pixels).
 * - Front-layer HUD visualizers (full-width IDE status bar with live 24-bar EQ + BPM, and
 *   top-right energy oscilloscope meter) plus CRT scanlines and radial vignette.
 */
internal class TypographyCodingRenderer {

    private val rhythmAnalyzer = CodingRhythmAnalyzer()
    private val kineticEngine = CodingKineticEngine()

    private val sharpFlags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(sharpFlags)
    private val uiPaint = TextPaint(sharpFlags)

    private val rectF = RectF()
    private val clipRect = RectF()
    private val path = Path()
    private val wavePath = Path()
    private val heartPath = Path()
    private val sparklePath = Path()

    private val camera3D = Camera()
    private val matrix3D = Matrix()
    private val spectrumBuf = FloatArray(24)

    // Cached typefaces
    private var cachedFont: StudioFont? = null
    private var cachedFontWeight: Int = -1
    private var cachedCodeFace: Typeface? = null
    private var cachedCodeItalic: Typeface? = null
    private var cachedSansBold: Typeface? = null
    private var cachedSansReg: Typeface? = null
    private var cachedMonoBold: Typeface? = null

    // Cached shaders (zero per-frame LinearGradient/RadialGradient allocations)
    private var cachedShaderKey: Int = 0
    private var cachedBgShader: Shader? = null
    private var cachedBarsShader: Shader? = null
    private var cachedVignetteShader: Shader? = null

    // Deterministic particle pool cache
    private data class Particle(
        val t0: Float,
        val kind: CodingParticleKind,
        val color: Int,
        val glyph: String?,
        val sizePx: Float,
        val x0: Float,
        val y0: Float,
        val vx: Float,
        val vy: Float,
        val g: Float,
        val drag: Float,
        val rot0: Float,
        val vrot: Float,
        val phase: Float,
        val flutter: Float,
        val life: Float,
    )

    private var cachedParticleKey: Int = 0
    private var cachedParticles: List<Particle> = emptyList()
    private var cachedMaxParticleLife: Float = 8f

    fun drawFrame(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        tMs: Float,
        config: MusicVideoConfig,
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        coverBmp: Bitmap?,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val u = min(wf, hf) / 1080f
        val coding = config.codingConfig
        val theme = CodingThemeCatalog.specFor(coding.themeId)

        // Apply optional lyric timing offset (`lyricOffsetMs`: positive delays lyrics, negative advances)
        val rawSongPosMs = ((if (config.fullSong) 0L else config.startMs) + tMs.toLong()).coerceAtLeast(0L)
        val songPosMs = (rawSongPosMs - coding.lyricOffsetMs).coerceAtLeast(0L)
        val tSec = (songPosMs / 1000f) * coding.animSpeed.coerceIn(0.45f, 2.0f)

        ensureTypefaces(context, coding.font, coding.fontWeight)
        val codeFace = cachedCodeFace ?: Typeface.MONOSPACE
        val codeItalic = cachedCodeItalic ?: Typeface.create(codeFace, Typeface.ITALIC)
        val sansBold = cachedSansBold ?: Typeface.DEFAULT_BOLD
        val sansReg = cachedSansReg ?: Typeface.SANS_SERIF
        val monoBold = cachedMonoBold ?: Typeface.MONOSPACE

        val safeTitle = title.ifBlank { "VALORA Track" }
        val safeArtist = artist.ifBlank { "VALORA" }

        // 1. Build/reuse AutoCode script & analyze musical rhythm
        val script = kineticEngine.ensureScript(
            lines = syncedLines,
            title = safeTitle,
            artist = safeArtist,
            songDurationMs = songDurationMs,
            theme = theme,
            typingSpeed = coding.typingSpeed,
        )
        val activeLyricIdx = findActiveSyncedLyricIdx(syncedLines, songPosMs)
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = activeLyricIdx,
            songPosMs = songPosMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )
        val snap = kineticEngine.evaluateFrame(
            script = script,
            tSec = tSec,
            rhythm = rhythm,
            theme = theme,
            coding = coding,
        )
        computeSpectrum(tSec, rhythm, spectrumBuf)

        // 2. Opaque background clear + theme gradient (zero frame ghosting!)
        drawThemeBackground(canvas, wf, hf, theme)

        // 3. Back-layer FX & visualizers (beat flash, synthwave grid, bars, wave)
        drawBackVisualizerAndFx(canvas, wf, hf, u, tSec, rhythm, theme, coding)

        // 4. 3D tilted IDE Editor Window focused on the active typing caret
        drawEditorWindow3D(
            canvas = canvas,
            wf = wf,
            hf = hf,
            u = u,
            snap = snap,
            theme = theme,
            coding = coding,
            codeFace = codeFace,
            codeItalic = codeItalic,
            sansBold = sansBold,
            sansReg = sansReg,
            monoBold = monoBold,
        )

        // 5. Front-layer deterministic particles (confetti, hearts, bubbles, matrix glyphs, etc.)
        if (coding.particlesEnabled && theme.particlesDefaultEnabled && theme.particleTypes.isNotEmpty()) {
            ensureParticles(wf, hf, u, songDurationMs, rhythm.estimatedBpm, script, theme)
            drawParticles(canvas, wf, hf, u, tSec, theme, monoBold)
        }

        // 6. Front-layer HUD visualizers (bottom IDE statusbar + top-right energy meter)
        drawFrontHudVisualizers(
            canvas = canvas,
            wf = wf,
            hf = hf,
            u = u,
            tSec = tSec,
            snap = snap,
            rhythm = rhythm,
            theme = theme,
            monoBold = monoBold,
        )

        // 7. Post-FX (CRT scanlines + soft radial vignette)
        drawPostFx(canvas, wf, hf, u, theme, coding)
    }

    // -------------------------------------------------------------------------
    // Background & Back-Layer FX / Visualizers
    // -------------------------------------------------------------------------

    private fun ensureShaders(wf: Float, hf: Float, theme: CodingThemeSpec) {
        val key = 31 * (31 * theme.id.ordinal + wf.toInt()) + hf.toInt()
        if (key == cachedShaderKey) return
        cachedShaderKey = key
        cachedBgShader = when (theme.bgKind) {
            CodingBgKind.SOLID -> if (theme.bgColors.size >= 2 && theme.bgColors[0] != theme.bgColors[1]) {
                LinearGradient(0f, 0f, 0f, hf, theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP)
            } else null
            CodingBgKind.LINEAR_VERTICAL -> LinearGradient(0f, 0f, 0f, hf, theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP)
            CodingBgKind.LINEAR_DIAGONAL -> LinearGradient(0f, 0f, wf * 0.4f, hf, theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP)
            CodingBgKind.RADIAL_TOP -> RadialGradient(
                wf * 0.50f, hf * 0.30f, max(wf, hf) * 0.78f,
                theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP,
            )
        }
        val maxBarsH = hf * theme.visHeight
        cachedBarsShader = if (theme.visBars) {
            LinearGradient(0f, hf, 0f, hf - maxBarsH, theme.visColor, theme.visColor2, Shader.TileMode.CLAMP)
        } else null
        cachedVignetteShader = if (theme.fxVignette > 0.02f) {
            val edgeAlpha = (theme.fxVignette * 0.60f * 255f).toInt().coerceIn(0, 195)
            RadialGradient(
                wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else null
    }

    private fun drawThemeBackground(canvas: Canvas, wf: Float, hf: Float, theme: CodingThemeSpec) {
        ensureShaders(wf, hf, theme)
        // Hard opaque fill first so prior frame pixels can NEVER bleed through
        canvas.drawColor(theme.bgColors[0])
        val shader = cachedBgShader
        if (shader != null) {
            bgPaint.color = Color.WHITE
            bgPaint.alpha = 255
            bgPaint.shader = shader
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
            bgPaint.shader = null
        }
    }

    private fun drawBackVisualizerAndFx(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ) {
        val lightMult = coding.lightingIntensity.coerceIn(0f, 1.3f)

        // Beat flash
        if (theme.fxFlash > 0f && coding.beatSyncEnabled) {
            val a = (theme.fxFlash * rhythm.beatPulse * (0.45f + 0.55f * rhythm.phraseEnergy) * lightMult).coerceIn(0f, 0.25f)
            if (a > 0.005f) {
                fillPaint.shader = null
                fillPaint.color = theme.fxFlashColor
                fillPaint.alpha = (a * 255f).toInt()
                canvas.drawRect(0f, 0f, wf, hf, fillPaint)
                fillPaint.alpha = 255
            }
        }

        // Synthwave scrolling floor grid (`sunset-retro`)
        if (theme.fxGrid) {
            val hz = hf * 0.62f
            val period = 60f / rhythm.estimatedBpm.coerceIn(72f, 150f)
            val scroll = ((tSec / period) % 1f + 1f) % 1f
            strokePaint.shader = null
            strokePaint.color = theme.fxGridColor
            strokePaint.strokeWidth = 1.6f * u
            strokePaint.alpha = ((0.35f + 0.30f * rhythm.beatPulse) * 255f).toInt().coerceIn(40, 210)
            for (i in 0 until 18) {
                val z = (i + scroll) / 18f
                val y = hz + (hf - hz) * z * z
                canvas.drawLine(0f, y, wf, y, strokePaint)
            }
            for (i in -12..12) {
                canvas.drawLine(wf * 0.5f + i * wf * 0.02f, hz, wf * 0.5f + i * wf * 0.22f, hf, strokePaint)
            }
            strokePaint.alpha = 255
        }

        // Spectrum Bars (`sunset-retro`)
        if (theme.visBars) {
            val n = 24
            val bw = wf / n
            val maxH = hf * theme.visHeight
            fillPaint.shader = cachedBarsShader
            fillPaint.alpha = (theme.visOpacity * 255f).toInt().coerceIn(20, 220)
            for (i in 0 until n) {
                val v = spectrumBuf[i] * maxH
                canvas.drawRect(i * bw + bw * 0.18f, hf - v, i * bw + bw * 0.82f, hf, fillPaint)
            }
            fillPaint.shader = null
            fillPaint.alpha = 255
        }

        // Smooth mirrored audio wave (`midnight-neon`, `ocean-calm`)
        if (theme.visWave) {
            val base = hf * theme.visWaveY
            val maxH = hf * theme.visHeight * 0.80f
            val stepX = max(8f, 10f * u)
            strokePaint.shader = null
            strokePaint.strokeWidth = 3.0f * u
            strokePaint.alpha = (theme.visOpacity * 255f).toInt().coerceIn(25, 220)

            for (pass in 0..1) {
                val dir = if (pass == 0) -1f else 1f
                strokePaint.color = if (pass == 0) theme.visColor else theme.visColor2
                wavePath.reset()
                var x = 0f
                var first = true
                while (x <= wf + stepX) {
                    val cx = min(x, wf)
                    val f = (cx / wf) * 23f
                    val i0 = f.toInt().coerceIn(0, 22)
                    val fr = f - i0
                    val interp = spectrumBuf[i0] + (spectrumBuf[i0 + 1] - spectrumBuf[i0]) * (0.5f - 0.5f * cos(PI * fr).toFloat())
                    val y = base + dir * interp * maxH * (0.60f + 0.40f * sin(cx * 0.018f + tSec * 3.0f))
                    if (first) {
                        wavePath.moveTo(cx, y)
                        first = false
                    } else {
                        wavePath.lineTo(cx, y)
                    }
                    x += stepX
                }
                canvas.drawPath(wavePath, strokePaint)
            }
            strokePaint.alpha = 255
        }
    }

    // -------------------------------------------------------------------------
    // 3D Tilted IDE Editor Window (port of engine/editor.js + typography.js)
    // -------------------------------------------------------------------------

    private fun drawEditorWindow3D(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
        codeFace: Typeface,
        codeItalic: Typeface,
        sansBold: Typeface,
        sansReg: Typeface,
        monoBold: Typeface,
    ) {
        val cam = snap.camera
        val script = snap.script
        val lines = script.lines

        // Balanced IDE window dimensions: always fits cleanly inside 9:16, 16:9, and 1:1 viewports
        val isPortrait = hf >= wf
        val winW = if (isPortrait) wf * 0.90f else wf * 0.74f
        val winH = if (isPortrait) hf * 0.64f else hf * 0.78f

        val titleH = 42f * u
        val tabH = 36f * u
        val breadH = 28f * u
        val headerH = titleH + tabH + breadH
        val actBarW = 42f * u
        val gutterW = 46f * u
        val codePadX = 14f * u
        val codeStartX = actBarW + gutterW + codePadX

        val baseFontPx = if (isPortrait) 26f else 28f
        val codeFontSize = (baseFontPx * u * coding.fontSizeScale.coerceIn(0.70f, 1.45f)).coerceIn(13f, 54f)
        val lineH = codeFontSize * coding.lineSpacing.coerceIn(1.28f, 1.65f)

        textPaint.typeface = codeFace
        textPaint.textSize = codeFontSize
        val charW = textPaint.measureText("M").coerceAtLeast(codeFontSize * 0.58f)

        // Smooth vertical scroll keeping active line comfortably centered inside the editor
        val activeIdx = snap.activeLineIdx.coerceIn(0, max(0, lines.lastIndex))
        val viewportTop = headerH + 16f * u
        val viewportH = (winH - viewportTop - 18f * u).coerceAtLeast(lineH * 3f)
        val targetCaretLocalY = viewportTop + viewportH * 0.46f
        val rawScrollY = cam.focusLineFloat * lineH - (targetCaretLocalY - viewportTop)
        val scrollOffsetY = rawScrollY.coerceAtLeast(0f)

        // Pivot 3D camera calmly around the center of the IDE window (never swings off-screen!)
        val pivotLocalX = (winW * 0.50f + cam.focusCol * charW).coerceIn(winW * 0.40f, winW * 0.60f)
        val pivotLocalY = winH * 0.50f

        val focusScreenX = wf * (0.50f + coding.lyricsOffsetX) + cam.shakeX
        val focusScreenY = hf * (0.50f + coding.lyricsOffsetY) + cam.shakeY

        // Apply subtle, lightweight 3D perspective transform
        canvas.save()
        camera3D.save()
        camera3D.setLocation(0f, 0f, -24f)
        camera3D.rotateX(cam.rxDeg)
        camera3D.rotateY(cam.ryDeg)
        camera3D.rotateZ(-cam.rzDeg)
        camera3D.getMatrix(matrix3D)
        camera3D.restore()

        matrix3D.preTranslate(-pivotLocalX, -pivotLocalY)
        matrix3D.preScale(cam.zoom, cam.zoom, pivotLocalX, pivotLocalY)
        matrix3D.postTranslate(focusScreenX, focusScreenY)
        canvas.concat(matrix3D)

        val cornerR = 16f * u

        // 1. Soft multi-layer window shadow
        fillPaint.shader = null
        fillPaint.color = theme.shadow
        rectF.set(-10f * u, 10f * u, winW + 14f * u, winH + 22f * u)
        canvas.drawRoundRect(rectF, cornerR + 4f * u, cornerR + 4f * u, fillPaint)
        fillPaint.alpha = 255

        // 2. Main IDE Window Surface + Clip
        canvas.save()
        path.reset()
        rectF.set(0f, 0f, winW, winH)
        path.addRoundRect(rectF, cornerR, cornerR, Path.Direction.CW)
        canvas.clipPath(path)

        fillPaint.color = theme.editorBg
        canvas.drawRect(0f, 0f, winW, winH, fillPaint)

        // 3. Title Bar (macOS traffic lights + filename)
        fillPaint.color = theme.titleBg
        canvas.drawRect(0f, 0f, winW, titleH, fillPaint)
        val dotR = 6.5f * u
        val dotY = titleH * 0.5f
        val dotColors = intArrayOf(Color.parseColor("#FF5F56"), Color.parseColor("#FFBD2E"), Color.parseColor("#27C93F"))
        for (i in 0..2) {
            fillPaint.color = dotColors[i]
            canvas.drawCircle(20f * u + i * 21f * u, dotY, dotR, fillPaint)
        }
        uiPaint.typeface = sansBold
        uiPaint.textSize = 15.5f * u
        uiPaint.color = theme.muted
        uiPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("${script.fileName} — VALORA", winW * 0.5f, dotY + 5.5f * u, uiPaint)

        // 4. Tab Bar (`JS <slug>.js ●` + `# style.css`)
        fillPaint.color = theme.tabBg
        canvas.drawRect(0f, titleH, winW, titleH + tabH, fillPaint)

        val tab1W = max(175f * u, uiPaint.measureText(script.fileName) + 74f * u)
        fillPaint.color = theme.tabActive
        canvas.drawRect(actBarW, titleH, actBarW + tab1W, titleH + tabH, fillPaint)
        // Top accent bar on active tab
        fillPaint.color = theme.accent
        canvas.drawRect(actBarW, titleH, actBarW + tab1W, titleH + 2.8f * u, fillPaint)

        uiPaint.textAlign = Paint.Align.LEFT
        uiPaint.typeface = monoBold
        uiPaint.textSize = 13.5f * u
        uiPaint.color = theme.synBrace
        canvas.drawText("JS", actBarW + 14f * u, titleH + tabH * 0.63f, uiPaint)

        uiPaint.typeface = sansBold
        uiPaint.textSize = 14.5f * u
        uiPaint.color = theme.text
        canvas.drawText(script.fileName, actBarW + 40f * u, titleH + tabH * 0.63f, uiPaint)

        fillPaint.color = theme.accent
        canvas.drawCircle(actBarW + tab1W - 18f * u, titleH + tabH * 0.5f, 4.2f * u, fillPaint)

        // Secondary tab (`# style.css`)
        uiPaint.typeface = monoBold
        uiPaint.textSize = 13.5f * u
        uiPaint.color = theme.synProp
        canvas.drawText("#", actBarW + tab1W + 16f * u, titleH + tabH * 0.63f, uiPaint)
        uiPaint.typeface = sansReg
        uiPaint.color = theme.muted
        canvas.drawText("style.css", actBarW + tab1W + 32f * u, titleH + tabH * 0.63f, uiPaint)

        // 5. Breadcrumbs Bar
        fillPaint.color = theme.editorBg
        canvas.drawRect(actBarW, titleH + tabH, winW, headerH, fillPaint)
        uiPaint.typeface = sansReg
        uiPaint.textSize = 13f * u
        uiPaint.color = theme.muted
        canvas.drawText("src  ›  ${script.fileName}  ›  ${snap.activeBreadcrumb}", actBarW + 16f * u, titleH + tabH + breadH * 0.65f, uiPaint)

        // Thin divider under header
        fillPaint.color = theme.guide
        canvas.drawRect(actBarW, headerH - 1f, winW, headerH, fillPaint)

        // 6. Left Activity Bar (minimal icons)
        fillPaint.color = theme.tabBg
        canvas.drawRect(0f, titleH, actBarW, winH, fillPaint)
        fillPaint.color = theme.accent
        canvas.drawRect(0f, titleH + 10f * u, 3f * u, titleH + 46f * u, fillPaint)
        drawActivityIcons(canvas, actBarW, titleH + 18f * u, u, theme)

        // 7. Code Viewport (clipped cleanly below header)
        canvas.save()
        clipRect.set(actBarW, headerH, winW, winH)
        canvas.clipRect(clipRect)

        // Vertical indent guides (2 levels)
        strokePaint.color = theme.guide
        strokePaint.strokeWidth = 1.2f * u
        for (lvl in 1..2) {
            val gx = codeStartX + lvl * 2 * charW
            canvas.drawLine(gx, headerH, gx, winH, strokePaint)
        }

        // Render visible lines
        val firstVisible = max(0, floor((scrollOffsetY - lineH * 2f) / lineH).toInt())
        val lastVisible = min(lines.lastIndex, floor((scrollOffsetY + viewportH + lineH * 2f) / lineH).toInt())

        var activeWordAnchorX = codeStartX
        var activeLineBaseY = targetCaretLocalY
        var activeLineRowTop = targetCaretLocalY - lineH * 0.72f
        var caretDrawX = codeStartX

        for (i in firstVisible..lastVisible) {
            val L = lines[i]
            val vis = kineticEngine.visibleCharCount(L, snap.tSec)
            if (vis < 0) continue

            val rowTop = viewportTop + i * lineH - scrollOffsetY
            val baseY = rowTop + lineH * 0.72f
            val isActive = i == activeIdx

            // Active line highlight band + left accent stripe
            if (isActive) {
                fillPaint.color = theme.lineHighlight
                canvas.drawRect(actBarW, rowTop, winW, rowTop + lineH, fillPaint)
                fillPaint.color = theme.accent
                canvas.drawRect(actBarW, rowTop, actBarW + 3.5f * u, rowTop + lineH, fillPaint)
                activeLineBaseY = baseY
                activeLineRowTop = rowTop
            }

            // Code-lens rendered cleanly inline to the right of `}` (zero vertical overlap with line above)
            if (L.codeLens != null && snap.tSec >= L.appearSec + 0.05f) {
                uiPaint.typeface = sansReg
                uiPaint.textSize = (codeFontSize * 0.52f).coerceAtLeast(10f)
                uiPaint.color = theme.lens
                uiPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(L.codeLens, codeStartX + (L.indent * 2 + 2) * charW + 8f * u, baseY, uiPaint)
            }

            // Line number in gutter
            uiPaint.typeface = monoBold
            uiPaint.textSize = (codeFontSize * 0.62f).coerceAtLeast(11f)
            uiPaint.color = if (isActive) theme.gutterActive else theme.muted
            uiPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(L.lineNum.toString(), actBarW + gutterW - 10f * u, baseY, uiPaint)

            // Draw syntax-highlighted visible runs
            val curWordIdx = if (isActive) snap.activeWordIdx else -1
            val squigIdx = if (L.squiggleWord != null && snap.tSec > L.doneSec + 0.15f) {
                L.words.indexOfFirst { it.text == L.squiggleWord }
            } else -1

            var runStart = 0
            var cursorX = codeStartX
            val safeVis = vis.coerceIn(0, L.code.length)

            while (runStart < safeVis) {
                val kind = L.kinds[runStart]
                val wd = L.charWordIdx[runStart]
                var runEnd = runStart + 1
                while (runEnd < safeVis && L.kinds[runEnd] == kind && L.charWordIdx[runEnd] == wd) {
                    runEnd++
                }

                val runText = L.code.substring(runStart, runEnd)
                val useItalic = theme.italicKeywords && kind == CodingKineticEngine.SynKind.KW
                textPaint.typeface = if (useItalic) codeItalic else codeFace
                textPaint.textSize = codeFontSize
                val runW = textPaint.measureText(runText)

                // Track anchor X for autocomplete dropdown
                if (isActive && wd >= 0 && wd == curWordIdx && runStart == L.words[wd].startCol) {
                    activeWordAnchorX = cursorX
                }

                // Active word-box background + border
                if (wd >= 0 && wd == curWordIdx && theme.wordBox) {
                    val padH = 4.5f * u
                    val padV = 3.5f * u
                    rectF.set(cursorX - padH, rowTop + padV, cursorX + runW + padH, rowTop + lineH - padV)
                    if (Color.alpha(theme.wordBoxBg) > 0) {
                        fillPaint.color = theme.wordBoxBg
                        canvas.drawRoundRect(rectF, 6f * u, 6f * u, fillPaint)
                    }
                    strokePaint.color = theme.wordBoxBorder
                    strokePaint.strokeWidth = 1.6f * u
                    canvas.drawRoundRect(rectF, 6f * u, 6f * u, strokePaint)
                }

                // Popping last typed character on active line
                val isLastRun = isActive && runEnd == safeVis && safeVis > 0
                val lastCharAge = if (isLastRun) snap.tSec - L.charTimesSec[safeVis - 1] else 99f
                val shouldPop = isLastRun && lastCharAge in 0f..(theme.popTimeSec + 0.18f) && L.charTimesSec[safeVis - 1] > -1e5f

                textPaint.color = syntaxColor(theme, kind)

                if (shouldPop && runText.isNotEmpty()) {
                    val prefix = runText.dropLast(1)
                    val lastCh = runText.takeLast(1)
                    val preW = if (prefix.isNotEmpty()) textPaint.measureText(prefix) else 0f
                    if (prefix.isNotEmpty()) {
                        canvas.drawText(prefix, cursorX, baseY, textPaint)
                    }
                    val p = kineticEngine.evalPopEase(theme.popEase, lastCharAge / theme.popTimeSec.coerceAtLeast(0.06f))
                    val scale = 1f + theme.popScale * (1f - p)
                    val liftY = -theme.popLift * codeFontSize * (1f - p)
                    val lastW = textPaint.measureText(lastCh)
                    canvas.save()
                    canvas.translate(cursorX + preW + lastW * 0.5f, baseY + liftY)
                    canvas.scale(scale, scale)
                    canvas.drawText(lastCh, -lastW * 0.5f, 0f, textPaint)
                    canvas.restore()
                } else {
                    canvas.drawText(runText, cursorX, baseY, textPaint)
                }

                // Wavy red error squiggle
                if (wd >= 0 && wd == squigIdx) {
                    drawSquiggle(canvas, cursorX, baseY + 5f * u, runW, u, theme.error)
                }

                cursorX += runW
                runStart = runEnd
            }

            if (isActive) {
                caretDrawX = cursorX
            }

            // Inlay pill to the right of completed lines
            if (L.inlay != null && snap.tSec > L.doneSec + 0.10f) {
                drawInlayPill(canvas, cursorX + 12f * u, rowTop + lineH * 0.16f, lineH * 0.68f, L.inlay, u, theme, monoBold)
            }

            // Hover hint card above line (shown briefly after line finishes or near active)
            if (L.hover != null && isActive && snap.tSec >= L.appearSec + 0.35f && snap.tSec <= L.doneSec + 1.2f) {
                drawHoverCard(canvas, codeStartX + L.indent * 2 * charW, rowTop - 8f * u, L.hover, u, theme, sansBold, sansReg)
            }
        }

        // Draw typing caret on active line
        val activeL = lines.getOrNull(activeIdx)
        if (activeL != null) {
            val idleBlink = if (snap.tSec > activeL.doneSec + 0.3f) {
                (sin(snap.tSec * 7.5f) > -0.2f)
            } else true
            if (idleBlink) {
                fillPaint.color = theme.caret
                val cTop = activeLineRowTop + lineH * 0.14f
                val cBot = activeLineRowTop + lineH * 0.88f
                if (theme.caretStyle == CodingCaretStyle.BLOCK) {
                    fillPaint.alpha = 215
                    rectF.set(caretDrawX, cTop, caretDrawX + charW * 0.85f, cBot)
                    canvas.drawRoundRect(rectF, 3f * u, 3f * u, fillPaint)
                    fillPaint.alpha = 255
                } else {
                    rectF.set(caretDrawX, cTop, caretDrawX + 3.2f * u, cBot)
                    canvas.drawRoundRect(rectF, 2f * u, 2f * u, fillPaint)
                }
            }
        }

        // Draw Autocomplete Dropdown directly under the active word
        val ac = snap.autocomplete
        if (ac != null && ac.items.isNotEmpty()) {
            drawAutocompletePopup(
                canvas = canvas,
                anchorX = activeWordAnchorX.coerceIn(codeStartX, winW - 240f * u),
                anchorY = activeLineRowTop + lineH + 4f * u,
                popup = ac,
                u = u,
                theme = theme,
                monoBold = monoBold,
                sansReg = sansReg,
            )
        }

        canvas.restore() // end code viewport clip
        canvas.restore() // end window round-rect clip

        // Crisp 1.5px IDE window border
        strokePaint.color = theme.editorBorder
        strokePaint.strokeWidth = 2.0f * u
        rectF.set(0f, 0f, winW, winH)
        canvas.drawRoundRect(rectF, cornerR, cornerR, strokePaint)

        canvas.restore() // end 3D camera transform
    }

    private fun drawActivityIcons(canvas: Canvas, barW: Float, startY: Float, u: Float, theme: CodingThemeSpec) {
        val cx = barW * 0.5f
        val gap = 46f * u
        strokePaint.strokeWidth = 2.0f * u
        strokePaint.strokeCap = Paint.Cap.ROUND
        for (i in 0..3) {
            val cy = startY + i * gap + 14f * u
            strokePaint.color = if (i == 0) theme.text else theme.muted
            val s = 8.5f * u
            when (i) {
                0 -> { // Files icon
                    rectF.set(cx - s, cy - s, cx + s * 0.7f, cy + s)
                    canvas.drawRoundRect(rectF, 2.5f * u, 2.5f * u, strokePaint)
                }
                1 -> { // Search icon
                    canvas.drawCircle(cx - 2f * u, cy - 2f * u, s * 0.72f, strokePaint)
                    canvas.drawLine(cx + 3.5f * u, cy + 3.5f * u, cx + s, cy + s, strokePaint)
                }
                2 -> { // Git branch icon
                    canvas.drawLine(cx - 4f * u, cy - s, cx - 4f * u, cy + s, strokePaint)
                    canvas.drawCircle(cx - 4f * u, cy - s * 0.65f, 2.5f * u, strokePaint)
                    canvas.drawCircle(cx + 4f * u, cy + s * 0.35f, 2.5f * u, strokePaint)
                }
                else -> { // Play/debug triangle
                    path.reset()
                    path.moveTo(cx - s * 0.6f, cy - s * 0.8f)
                    path.lineTo(cx + s * 0.8f, cy)
                    path.lineTo(cx - s * 0.6f, cy + s * 0.8f)
                    path.close()
                    canvas.drawPath(path, strokePaint)
                }
            }
        }
    }

    private fun drawSquiggle(canvas: Canvas, x: Float, y: Float, w: Float, u: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = 1.8f * u
        path.reset()
        val step = 5f * u
        val amp = 2.2f * u
        var cx = x
        var up = true
        path.moveTo(cx, y)
        while (cx < x + w) {
            val nx = min(x + w, cx + step)
            path.lineTo((cx + nx) * 0.5f, if (up) y - amp else y + amp)
            path.lineTo(nx, y)
            cx = nx
            up = !up
        }
        canvas.drawPath(path, strokePaint)
    }

    private fun drawInlayPill(
        canvas: Canvas,
        x: Float,
        y: Float,
        h: Float,
        text: String,
        u: Float,
        theme: CodingThemeSpec,
        monoBold: Typeface,
    ) {
        uiPaint.typeface = monoBold
        uiPaint.textSize = (h * 0.56f).coerceIn(10f, 22f)
        uiPaint.textAlign = Paint.Align.LEFT
        val tw = uiPaint.measureText(text)
        val padX = 10f * u
        rectF.set(x, y, x + tw + padX * 2f, y + h)
        fillPaint.color = theme.inlayBg
        canvas.drawRoundRect(rectF, h * 0.35f, h * 0.35f, fillPaint)
        uiPaint.color = theme.inlayText
        canvas.drawText(text, x + padX, y + h * 0.70f, uiPaint)
    }

    private fun drawHoverCard(
        canvas: Canvas,
        x: Float,
        bottomY: Float,
        hint: CodingKineticEngine.HoverHint,
        u: Float,
        theme: CodingThemeSpec,
        sansBold: Typeface,
        sansReg: Typeface,
    ) {
        val pad = 12f * u
        uiPaint.typeface = sansBold
        uiPaint.textSize = 14f * u
        uiPaint.textAlign = Paint.Align.LEFT
        val titleStr = "${hint.emoji} ${hint.title}"
        val w1 = uiPaint.measureText(titleStr)
        uiPaint.typeface = sansReg
        uiPaint.textSize = 13f * u
        val w2 = uiPaint.measureText(hint.body)
        val cardW = max(w1, w2) + pad * 2f
        val cardH = 48f * u
        val topY = bottomY - cardH

        rectF.set(x, topY, x + cardW, bottomY)
        fillPaint.color = theme.popupBg
        canvas.drawRoundRect(rectF, 10f * u, 10f * u, fillPaint)
        strokePaint.color = theme.popupBorder
        strokePaint.strokeWidth = 1.5f * u
        canvas.drawRoundRect(rectF, 10f * u, 10f * u, strokePaint)

        uiPaint.typeface = sansBold
        uiPaint.textSize = 14f * u
        uiPaint.color = theme.synFn
        canvas.drawText(titleStr, x + pad, topY + 20f * u, uiPaint)

        uiPaint.typeface = sansReg
        uiPaint.textSize = 12.8f * u
        uiPaint.color = theme.popupText
        canvas.drawText(hint.body, x + pad, topY + 38f * u, uiPaint)
    }

    private fun drawAutocompletePopup(
        canvas: Canvas,
        anchorX: Float,
        anchorY: Float,
        popup: CodingKineticEngine.AutocompletePopup,
        u: Float,
        theme: CodingThemeSpec,
        monoBold: Typeface,
        sansReg: Typeface,
    ) {
        val rowH = 32f * u
        val padX = 12f * u
        val boxW = 225f * u
        val boxH = popup.items.size * rowH + 10f * u

        // Subtle shadow
        fillPaint.color = theme.shadow
        rectF.set(anchorX + 3f * u, anchorY + 5f * u, anchorX + boxW + 3f * u, anchorY + boxH + 5f * u)
        canvas.drawRoundRect(rectF, 10f * u, 10f * u, fillPaint)

        // Box surface + border
        rectF.set(anchorX, anchorY, anchorX + boxW, anchorY + boxH)
        fillPaint.color = theme.popupBg
        canvas.drawRoundRect(rectF, 10f * u, 10f * u, fillPaint)
        strokePaint.color = theme.popupBorder
        strokePaint.strokeWidth = 1.6f * u
        canvas.drawRoundRect(rectF, 10f * u, 10f * u, strokePaint)

        popup.items.forEachIndexed { idx, item ->
            val ry = anchorY + 5f * u + idx * rowH
            if (idx == popup.selectedIndex) {
                fillPaint.color = theme.popupSelected
                rectF.set(anchorX + 5f * u, ry + 1f * u, anchorX + boxW - 5f * u, ry + rowH - 1f * u)
                canvas.drawRoundRect(rectF, 6f * u, 6f * u, fillPaint)
            }
            // Diamond icon ◆
            uiPaint.typeface = monoBold
            uiPaint.textSize = 13f * u
            uiPaint.textAlign = Paint.Align.LEFT
            uiPaint.color = if (idx == popup.selectedIndex) theme.accent else theme.synProp
            canvas.drawText("◆", anchorX + padX, ry + rowH * 0.68f, uiPaint)

            // Matched prefix in bold accent + remainder in normal text
            val textX = anchorX + padX + 18f * u
            val pLen = popup.prefixLen.coerceIn(0, item.length)
            if (idx == popup.selectedIndex && pLen > 0) {
                val pre = item.substring(0, pLen)
                val rem = item.substring(pLen)
                uiPaint.typeface = monoBold
                uiPaint.textSize = 15f * u
                uiPaint.color = theme.accent
                canvas.drawText(pre, textX, ry + rowH * 0.68f, uiPaint)
                val pw = uiPaint.measureText(pre)
                uiPaint.typeface = sansReg
                uiPaint.color = theme.popupText
                canvas.drawText(rem, textX + pw, ry + rowH * 0.68f, uiPaint)
            } else {
                uiPaint.typeface = sansReg
                uiPaint.textSize = 15f * u
                uiPaint.color = theme.popupText
                canvas.drawText(item, textX, ry + rowH * 0.68f, uiPaint)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Deterministic Seekable Particle System (port of engine/particles.js)
    // -------------------------------------------------------------------------

    private fun ensureParticles(
        wf: Float,
        hf: Float,
        u: Float,
        songDurationMs: Long,
        bpm: Float,
        script: CodingKineticEngine.CodeScript,
        theme: CodingThemeSpec,
    ) {
        val key = 31 * (31 * (31 * theme.id.ordinal + wf.toInt()) + hf.toInt()) + script.lines.size + songDurationMs.toInt()
        if (key == cachedParticleKey && cachedParticles.isNotEmpty()) return
        cachedParticleKey = key

        val durSec = (songDurationMs / 1000f).coerceIn(15f, 420f)
        val rng = Random(key.toLong() xor 0x5A3C91L)
        val out = ArrayList<Particle>(450)
        val totalW = theme.particleTypes.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.01f)

        fun pickType(forceKind: CodingParticleKind? = null): CodingParticleTypeSpec {
            if (forceKind != null) {
                theme.particleTypes.firstOrNull { it.kind == forceKind }?.let { return it }
            }
            var r = rng.nextFloat() * totalW
            for (ty in theme.particleTypes) {
                r -= ty.weight
                if (r <= 0f) return ty
            }
            return theme.particleTypes.first()
        }

        fun pickColor(ty: CodingParticleTypeSpec): Int {
            val cs = ty.colors ?: theme.particleColors
            return cs[rng.nextInt(cs.size)]
        }

        fun spawn(t0: Float, mode: CodingParticleMode, count: Int, forceKind: CodingParticleKind? = null, spread: Float = 0f, burstX: Float = wf * 0.5f, burstY: Float = hf * 0.56f, isBurst: Boolean = false) {
            for (i in 0 until count) {
                val ty = pickType(forceKind)
                val color = pickColor(ty)
                val glyph = ty.chars?.let { it[rng.nextInt(it.size)] }
                val sizePx = ty.sizeScale * u * (10f + rng.nextFloat() * 14f)
                val rot0 = rng.nextFloat() * 6.283f
                val vrot = (rng.nextFloat() - 0.5f) * 11f
                val phase = rng.nextFloat() * 6.283f
                val flutter = 2f + rng.nextFloat() * 4f
                val tSpawn = t0 + rng.nextFloat() * spread

                val x0: Float
                val y0: Float
                val vx: Float
                val vy: Float
                val g: Float
                val drag: Float
                val life: Float

                if (isBurst) {
                    val a = rng.nextFloat() * 6.283f
                    val sp = (420f + rng.nextFloat() * 980f) * u
                    x0 = burstX
                    y0 = burstY
                    vx = cos(a) * sp
                    vy = sin(a) * sp - 360f * u
                    g = theme.particleGravity * u
                    drag = 2.4f + rng.nextFloat() * 1.4f
                    life = 1.6f + rng.nextFloat() * 1.5f
                } else when (mode) {
                    CodingParticleMode.RAIN -> {
                        x0 = rng.nextFloat() * wf
                        y0 = -36f * u - rng.nextFloat() * hf * 0.16f
                        vx = (rng.nextFloat() - 0.5f) * 180f * u
                        vy = (100f + rng.nextFloat() * 190f) * u
                        g = theme.particleGravity * 0.25f * u
                        drag = 1.2f + rng.nextFloat() * 1.3f
                        life = 4.2f + rng.nextFloat() * 2.0f
                    }
                    CodingParticleMode.RISE -> {
                        x0 = rng.nextFloat() * wf
                        y0 = hf + 36f * u
                        vx = (rng.nextFloat() - 0.5f) * 60f * u
                        vy = -(120f + rng.nextFloat() * 150f) * u
                        g = -10f * u
                        drag = 0.15f
                        life = 6.0f + rng.nextFloat() * 2.8f
                    }
                    CodingParticleMode.FLOAT -> {
                        x0 = rng.nextFloat() * wf
                        y0 = rng.nextFloat() * hf
                        vx = (rng.nextFloat() - 0.5f) * 42f * u
                        vy = (rng.nextFloat() - 0.5f) * 42f * u
                        g = 0f
                        drag = 0.10f
                        life = 3.2f + rng.nextFloat() * 2.0f
                    }
                    CodingParticleMode.FALL -> {
                        x0 = rng.nextFloat() * wf
                        y0 = -28f * u
                        vx = 0f
                        vy = (280f + rng.nextFloat() * 440f) * u
                        g = 0f
                        drag = 0f
                        life = (hf / (260f * u).coerceAtLeast(100f)) + 1.2f
                    }
                }
                out.add(Particle(tSpawn, ty.kind, color, glyph, sizePx, x0, y0, vx, vy, g, drag, rot0, vrot, phase, flutter, life))
            }
        }

        val d = theme.particleDensity
        // Beat-driven rain / fall
        if (theme.particleOnBeat && theme.particlesPerBeat > 0) {
            val beatStep = (60f / bpm.coerceIn(72f, 150f))
            var bt = 0.2f
            var bi = 0
            while (bt < durSec && out.size < 220) {
                val n = max(1, (theme.particlesPerBeat * d * (if (bi % 4 == 0) 1.5f else 0.7f)).roundToInt())
                spawn(bt, theme.particleBeatMode, n, spread = 0.05f)
                bt += beatStep
                bi++
            }
        }

        // Ambient stream (hearts, bubbles, matrix glyphs, sparkles, emoji)
        if (theme.particleAmbientRate > 0f) {
            val step = (1.6f / (theme.particleAmbientRate * d).coerceAtLeast(0.15f)).coerceAtLeast(0.45f)
            var t = 0f
            while (t < durSec && out.size < 360) {
                spawn(t, theme.particleAmbientMode, 1, forceKind = theme.particleAmbientKind)
                t += step
            }
        }

        // Per-line celebratory bursts around caret focus
        val fxX = wf * theme.camFocusX
        val fxY = hf * theme.camFocusY
        for (L in script.lines) {
            if (L.isPreShown || out.size > 480) continue
            if (L.fxTrigger == "burst") {
                spawn(L.appearSec, theme.particleBeatMode, (12 * d).roundToInt().coerceAtLeast(4), burstX = fxX, burstY = fxY, isBurst = true)
            } else if (theme.particlesPerLine > 0 && L.words.isNotEmpty()) {
                val n = (theme.particlesPerLine * d * 0.35f).roundToInt().coerceAtLeast(1)
                spawn(L.doneSec, theme.particleBeatMode, n, burstX = fxX + (rng.nextFloat() - 0.3f) * wf * 0.22f, burstY = fxY, isBurst = true)
            }
        }

        out.sortBy { it.t0 }
        cachedParticles = out
        cachedMaxParticleLife = out.maxOfOrNull { it.life }?.coerceAtLeast(6f) ?: 8f
    }

    private fun drawParticles(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        theme: CodingThemeSpec,
        monoBold: Typeface,
    ) {
        val parts = cachedParticles
        if (parts.isEmpty()) return

        // Binary search first particle that could still be alive
        val from = tSec - cachedMaxParticleLife
        var lo = 0
        var hi = parts.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (parts[m].t0 < from) lo = m + 1 else hi = m
        }

        fillPaint.shader = null
        strokePaint.shader = null

        var drawnCount = 0
        for (i in lo until parts.size) {
            if (drawnCount >= 28) break
            val p = parts[i]
            if (p.t0 > tSec) break
            val a = tSec - p.t0
            if (a > p.life) continue

            val f = if (p.drag > 0f) (1f - exp(-p.drag * a)) / p.drag else a
            val flutterAmp = if (p.kind == CodingParticleKind.CONFETTI) 18f * u else 11f * u
            val x = p.x0 + p.vx * f + sin(a * p.flutter + p.phase) * flutterAmp
            val y = p.y0 + p.vy * f + 0.5f * p.g * a * a * (if (p.kind == CodingParticleKind.CONFETTI) 0.35f else 0.20f)
            if (x < -90f || x > wf + 90f || y > hf + 90f || y < -260f) continue

            val fade = min(1f, a / 0.12f) * min(1f, (p.life - a) / 0.60f)
            val alpha = (fade * theme.particleOpacity * 255f).toInt().coerceIn(0, 255)
            if (alpha <= 4) continue

            val rotDeg = (p.rot0 + p.vrot * a) * (180f / PI.toFloat())
            canvas.save()
            canvas.translate(x, y)

            when (p.kind) {
                CodingParticleKind.CONFETTI -> {
                    canvas.rotate(rotDeg)
                    canvas.scale(cos(a * p.flutter * 1.7f + p.phase), 1f)
                    fillPaint.color = p.color
                    fillPaint.alpha = alpha
                    canvas.drawRect(-p.sizePx * 0.30f, -p.sizePx * 0.45f, p.sizePx * 0.30f, p.sizePx * 0.45f, fillPaint)
                }
                CodingParticleKind.STREAMER -> {
                    canvas.rotate(rotDeg)
                    strokePaint.color = p.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = max(1.8f, p.sizePx * 0.18f)
                    path.reset()
                    path.moveTo(-p.sizePx, 0f)
                    path.quadTo(0f, sin(a * 8f) * p.sizePx, p.sizePx, 0f)
                    canvas.drawPath(path, strokePaint)
                }
                CodingParticleKind.HEART -> {
                    canvas.rotate(sin(a * 2f + p.phase) * 18f)
                    fillPaint.color = p.color
                    fillPaint.alpha = alpha
                    drawHeart(canvas, 0f, -p.sizePx * 0.45f, p.sizePx * 0.85f)
                }
                CodingParticleKind.ORB -> {
                    fillPaint.color = p.color
                    fillPaint.alpha = (alpha * 0.45f).toInt()
                    canvas.drawCircle(0f, 0f, p.sizePx * 1.25f, fillPaint)
                    fillPaint.alpha = alpha
                    canvas.drawCircle(-p.sizePx * 0.18f, -p.sizePx * 0.18f, p.sizePx * 0.45f, fillPaint)
                }
                CodingParticleKind.SPARKLE -> {
                    canvas.rotate(rotDeg * 0.3f)
                    fillPaint.color = p.color
                    fillPaint.alpha = alpha
                    drawSparkle(canvas, p.sizePx * (0.70f + 0.30f * sin(a * 10f)))
                }
                CodingParticleKind.BUBBLE -> {
                    strokePaint.color = p.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = 2.0f * u
                    canvas.drawCircle(0f, 0f, p.sizePx, strokePaint)
                    fillPaint.color = p.color
                    fillPaint.alpha = (alpha * 0.22f).toInt()
                    canvas.drawCircle(0f, 0f, p.sizePx, fillPaint)
                }
                CodingParticleKind.GLYPH, CodingParticleKind.NOTE, CodingParticleKind.EMOJI -> {
                    if (p.kind != CodingParticleKind.GLYPH) {
                        canvas.rotate(sin(a * 2f + p.phase) * 22f)
                    }
                    uiPaint.typeface = monoBold
                    uiPaint.textSize = p.sizePx * (if (p.kind == CodingParticleKind.EMOJI) 1.55f else 1.45f)
                    uiPaint.textAlign = Paint.Align.CENTER
                    uiPaint.color = p.color
                    uiPaint.alpha = alpha
                    val ch = p.glyph ?: if (p.kind == CodingParticleKind.NOTE) "♪" else "✨"
                    canvas.drawText(ch, 0f, uiPaint.textSize * 0.35f, uiPaint)
                    uiPaint.alpha = 255
                }
                CodingParticleKind.PIXEL -> {
                    fillPaint.color = p.color
                    fillPaint.alpha = alpha
                    canvas.drawRect(-p.sizePx * 0.35f, -p.sizePx * 0.35f, p.sizePx * 0.35f, p.sizePx * 0.35f, fillPaint)
                }
            }
            canvas.restore()
            drawnCount++
        }
        fillPaint.alpha = 255
        strokePaint.alpha = 255
    }

    private fun drawHeart(canvas: Canvas, x: Float, y: Float, s: Float) {
        heartPath.reset()
        heartPath.moveTo(x, y + s * 0.3f)
        heartPath.cubicTo(x, y - s * 0.2f, x - s, y - s * 0.2f, x - s, y + s * 0.25f)
        heartPath.cubicTo(x - s, y + s * 0.7f, x, y + s, x, y + s * 1.2f)
        heartPath.cubicTo(x, y + s, x + s, y + s * 0.7f, x + s, y + s * 0.25f)
        heartPath.cubicTo(x + s, y - s * 0.2f, x, y - s * 0.2f, x, y + s * 0.3f)
        canvas.drawPath(heartPath, fillPaint)
    }

    private fun drawSparkle(canvas: Canvas, s: Float) {
        sparklePath.reset()
        for (i in 0 until 8) {
            val r = if (i % 2 == 1) s * 0.25f else s
            val a = (i / 8.0) * 2.0 * PI
            val px = (cos(a) * r).toFloat()
            val py = (sin(a) * r).toFloat()
            if (i == 0) sparklePath.moveTo(px, py) else sparklePath.lineTo(px, py)
        }
        sparklePath.close()
        canvas.drawPath(sparklePath, fillPaint)
    }

    // -------------------------------------------------------------------------
    // Front-Layer HUD Visualizers (port of engine/visualizer.js: drawFront)
    // -------------------------------------------------------------------------

    private fun drawFrontHudVisualizers(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        monoBold: Typeface,
    ) {
        // 1. Full-width bottom IDE status bar (`⑂ main  ♪ 00:12` | EQ bars | `Ln X, Col Y  BPM`)
        if (theme.visStatusBar) {
            val h = 48f * u
            val y = hf - h
            fillPaint.shader = null
            fillPaint.color = theme.statusBg
            fillPaint.alpha = 236
            canvas.drawRect(0f, y, wf, hf, fillPaint)
            fillPaint.alpha = 255

            uiPaint.typeface = monoBold
            uiPaint.textSize = 18.5f * u
            uiPaint.color = theme.statusText
            val cy = y + h * 0.64f

            uiPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("⎇ main  ♪ ${formatTime(tSec)}", 18f * u, cy, uiPaint)

            val lnNum = snap.script.lines.getOrNull(snap.activeLineIdx)?.lineNum ?: 1
            uiPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("Ln $lnNum, Col ${snap.caretCol + 1}   ${rhythm.estimatedBpm.roundToInt()} BPM", wf - 18f * u, cy, uiPaint)

            // Center 24-bar live spectrum
            val bw = 7.2f * u
            val x0 = wf * 0.5f - 12f * bw
            fillPaint.color = theme.statusText
            for (i in 0 until 24) {
                val barH = max(2.5f * u, spectrumBuf[i] * h * 0.72f)
                canvas.drawRect(x0 + i * bw, y + h * 0.86f - barH, x0 + i * bw + bw * 0.60f, y + h * 0.86f, fillPaint)
            }
        }

        // 2. Top-right live `♪ energy` oscilloscope meter (`matrix-terminal`)
        if (theme.visMeter) {
            val mw = wf * 0.34f
            val mh = hf * 0.055f
            val x0 = wf - mw - 24f * u
            val y0 = 28f * u + mh

            uiPaint.typeface = monoBold
            uiPaint.textSize = 15.5f * u
            uiPaint.textAlign = Paint.Align.LEFT
            uiPaint.color = theme.visColor
            canvas.drawText("♪ energy", x0, y0 - mh - 6f * u, uiPaint)

            strokePaint.shader = null
            strokePaint.color = theme.visColor
            strokePaint.strokeWidth = 2.6f * u
            wavePath.reset()
            val bpmRad = (rhythm.estimatedBpm / 60f) * 2f * PI.toFloat()
            for (i in 0..56) {
                val frac = i / 56f
                val tt = (tSec - 4f + frac * 4f).coerceAtLeast(0f)
                val env = (0.35f + 0.45f * rhythm.phraseEnergy + 0.25f * rhythm.vocalIntensity).coerceIn(0.15f, 1f)
                val v = (env * (0.50f + 0.28f * sin(tt * bpmRad) + 0.14f * cos(tt * bpmRad * 2.1f) + 0.08f * sin(tt * 17.3f))).coerceIn(0.05f, 1f)
                val px = x0 + frac * mw
                val py = y0 - v * mh
                if (i == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
            }
            canvas.drawPath(wavePath, strokePaint)
        }
    }

    // -------------------------------------------------------------------------
    // Post-FX (CRT Scanlines & Vignette)
    // -------------------------------------------------------------------------

    private fun drawPostFx(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ) {
        if (theme.fxScanlines) {
            fillPaint.shader = null
            fillPaint.color = Color.BLACK
            fillPaint.alpha = 42
            val step = max(4f, 5f * u)
            var y = 0f
            while (y < hf) {
                canvas.drawRect(0f, y, wf, y + step * 0.42f, fillPaint)
                y += step
            }
            fillPaint.alpha = 255
        }

        val vigShader = cachedVignetteShader
        if (vigShader != null) {
            fillPaint.shader = vigShader
            fillPaint.alpha = (coding.lightingIntensity.coerceIn(0.35f, 1.15f) * 255f).toInt().coerceIn(60, 255)
            canvas.drawRect(0f, 0f, wf, hf, fillPaint)
            fillPaint.shader = null
            fillPaint.alpha = 255
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun syntaxColor(theme: CodingThemeSpec, kind: CodingKineticEngine.SynKind): Int = when (kind) {
        CodingKineticEngine.SynKind.KW -> theme.synKw
        CodingKineticEngine.SynKind.VAR -> theme.synVar
        CodingKineticEngine.SynKind.FN -> theme.synFn
        CodingKineticEngine.SynKind.PROP -> theme.synProp
        CodingKineticEngine.SynKind.STR -> theme.synStr
        CodingKineticEngine.SynKind.NUM -> theme.synNum
        CodingKineticEngine.SynKind.OP -> theme.synOp
        CodingKineticEngine.SynKind.P -> theme.synP
        CodingKineticEngine.SynKind.BRACE -> theme.synBrace
        CodingKineticEngine.SynKind.CM -> theme.synCm
        CodingKineticEngine.SynKind.TYPE -> theme.synType
        CodingKineticEngine.SynKind.BOOL -> theme.synBool
        CodingKineticEngine.SynKind.WS -> theme.text
    }

    private fun computeSpectrum(tSec: Float, rhythm: CodingRhythmAnalyzer.RhythmFrame, out: FloatArray) {
        val baseEnergy = (0.28f + 0.42f * rhythm.vocalIntensity + 0.30f * rhythm.beatPulse).coerceIn(0.12f, 1f)
        for (i in out.indices) {
            val norm = i / 23f
            val bell = 1f - abs(norm - 0.42f) * 0.85f
            val w1 = 0.5f + 0.5f * sin(tSec * (5.5f + i * 0.42f) + i * 0.7f)
            val w2 = 0.5f + 0.5f * cos(tSec * (9.2f - i * 0.21f) + i * 1.3f)
            out[i] = (baseEnergy * bell * (0.45f + 0.38f * w1 + 0.22f * w2)).coerceIn(0.06f, 1.0f)
        }
    }

    private fun findActiveSyncedLyricIdx(lines: List<SyncedLyricLine>, songPosMs: Long): Int {
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= songPosMs) idx = i else break
        }
        return idx
    }

    private fun formatTime(sec: Float): String {
        val s = max(0, sec.toInt())
        val m = s / 60
        val r = s % 60
        return "%02d:%02d".format(m, r)
    }

    private fun ensureTypefaces(context: Context, font: StudioFont, weight: Int) {
        if (cachedFont == font && cachedFontWeight == weight && cachedCodeFace != null) return
        cachedFont = font
        cachedFontWeight = weight
        val codeFace = Gfx.font(context, font.resName, weight, font.italic)
        cachedCodeFace = codeFace
        cachedCodeItalic = Gfx.font(context, font.resName, weight, true)
        cachedSansBold = Gfx.font(context, StudioFont.JAKARTA.resName, 700, false)
        cachedSansReg = Gfx.font(context, StudioFont.JAKARTA.resName, 500, false)
        cachedMonoBold = Gfx.font(context, StudioFont.MONO.resName, 700, false)
    }
}
