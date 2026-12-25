package com.valora.music.feature.share.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Reference-accurate 3D Lyrics-to-Code Renderer for VALORA Music to Video.
 *
 * Implements:
 * - Dynamic free-text + 7 preset theme engine with cached Linear/Radial gradients (zero per-frame shader allocs)
 * - Pre-baked 60Hz critically-damped spring 3D IDE camera with caret tracking & macro intro/outro reveals
 * - Cached 3-bucket BlurMaskFilter shallow Depth-of-Field (DOF) keeping the active line razor-sharp
 * - Word-box highlights, pop animation, bar/block caret, error squiggles, inlay pills, code-lens,
 *   hover hint cards, deduplicated autocomplete popup, statusbar EQ, waveform, bars & energy meter
 * - Deterministic 4-level particle system (NONE / SUBTLE / MODERATE / HIGH)
 */
internal class TypographyCodingRenderer {

    private val rhythmAnalyzer = CodingRhythmAnalyzer()
    private val kineticEngine = CodingKineticEngine()

    private val camera3d = Camera()
    private val matrix3d = Matrix()

    // Reusable paints & geometry (zero per-frame allocations)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val uiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpRect = RectF()
    private val tmpPath = Path()
    private val spectrumBuf = FloatArray(24)

    // Shader cache keyed by (themeId, customKeyHash, w, h)
    private var shaderKey = 0
    private var cachedBgShader: Shader? = null
    private var cachedBarsShader: Shader? = null
    private var cachedVignetteShader: Shader? = null

    // Cached 3-bucket BlurMaskFilter for shallow DOF (far lines softly blur while active line stays crisp)
    private var dofCacheRadius = -1f
    private var dofNear: BlurMaskFilter? = null
    private var dofMid: BlurMaskFilter? = null
    private var dofFar: BlurMaskFilter? = null

    // Typeface cache
    private var cachedTfKey = 0
    private var tfRegular: Typeface = Typeface.MONOSPACE
    private var tfItalic: Typeface = Typeface.MONOSPACE
    private var tfUi: Typeface = Typeface.SANS_SERIF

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
        // Convert clip-relative tMs (0..clipLenMs) into absolute song timestamp so trimmed clips stay 100% frame-exact
        val clipStartMs = if (config.fullSong) 0L else config.startMs.coerceIn(0L, (songDurationMs - 5_000L).coerceAtLeast(0L))
        val songPosMs = (clipStartMs + tMs.toLong()).coerceAtLeast(0L)
        val tSec = (songPosMs / 1000f).coerceAtLeast(0f)

        val coding = config.codingConfig
        val theme = CodingThemeCatalog.resolveTheme(coding.themeId, coding.customThemePrompt)

        ensureTypefaces(context, coding)
        ensureShaders(wf, hf, theme)
        ensureDofFilters(theme.fxDof * u)

        // 1. Build/fetch theme-independent CodeScript (changing themes never re-analyzes the song!)
        val script = kineticEngine.getOrBuildScript(
            title = title,
            artist = artist,
            songDurationMs = songDurationMs,
            syncedLines = syncedLines,
            rhythmAnalyzer = rhythmAnalyzer,
            lyricOffsetMs = coding.lyricOffsetMs,
            typingSpeed = coding.typingSpeed,
            wordOffsetsMs = coding.wordOffsetsMs,
        )

        // 2. Analyze beat, downbeat, groove & song section using absolute songPosMs
        val lyricQueryMs = (songPosMs - coding.lyricOffsetMs).coerceAtLeast(0L)
        val activeLyricIdx = findActiveLyricIndex(syncedLines, lyricQueryMs)
        val rhythm = rhythmAnalyzer.analyze(
            lines = syncedLines,
            activeIdx = activeLyricIdx,
            songPosMs = lyricQueryMs,
            beatSyncEnabled = coding.beatSyncEnabled,
            beatSyncStrength = coding.beatSyncStrength,
        )

        // 3. Snapshot exact typing progress, ornaments & 120Hz pre-baked spring camera
        val snap = kineticEngine.snapshot(script, tSec, theme, rhythm, coding)

        // 4. Hard opaque frame clear + theme background gradient
        drawThemeBackground(canvas, wf, hf, theme)

        // 5. Back visualizers & FX (beat flash, synthwave grid, bars, waveform)
        drawBackVisualizerAndFx(canvas, wf, hf, u, tSec, rhythm, theme, coding)

        // 6. 3D Perspective IDE Editor Window tracking spring camera
        drawEditorWindow3D(canvas, wf, hf, u, tSec, snap, rhythm, theme, coding)

        // 7. Foreground deterministic particles (4 levels: NONE / SUBTLE / MODERATE / HIGH)
        if (coding.particleLevel != CodingParticleLevel.NONE && theme.particleTypes.isNotEmpty() && theme.particleOpacity > 0.01f) {
            drawParticles(canvas, wf, hf, u, tSec, snap, rhythm, theme, coding)
        }

        // 8. Top-right live energy oscilloscope meter (`visMeter`, e.g. Matrix Terminal)
        if (theme.visMeter) {
            drawEnergyMeter(canvas, wf, hf, u, tSec, rhythm, theme)
        }

        // 8b. Pinned screen-bottom IDE Statusbar HUD with 24-bar EQ (matches reference `23d94c88.mp4`)
        if (theme.visStatusBar) {
            drawScreenStatusBarHud(canvas, wf, hf, u, tSec, snap, rhythm, theme)
        }

        // 9. Post FX: CRT scanlines + radial vignette
        drawPostFx(canvas, wf, hf, u, tSec, theme)
    }

    private fun findActiveLyricIndex(lines: List<SyncedLyricLine>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = -1
        for (i in lines.indices) {
            if (posMs >= lines[i].startMs) idx = i else break
        }
        return idx
    }

    private fun ensureTypefaces(context: Context, coding: TypographyCodingConfig) {
        val key = coding.font.ordinal * 31 + coding.fontWeight
        if (key == cachedTfKey) return
        cachedTfKey = key
        tfRegular = runCatching {
            com.valora.music.feature.share.Gfx.font(context, coding.font.resName, coding.fontWeight, false)
        }.getOrElse { Typeface.MONOSPACE }
        tfItalic = runCatching {
            com.valora.music.feature.share.Gfx.font(context, coding.font.resName, coding.fontWeight, true)
        }.getOrElse { Typeface.create(tfRegular, Typeface.ITALIC) }
        tfUi = runCatching {
            com.valora.music.feature.share.Gfx.font(context, StudioFont.JAKARTA.resName, 600, false)
        }.getOrElse { Typeface.SANS_SERIF }
    }

    private fun ensureShaders(wf: Float, hf: Float, theme: CodingThemeSpec) {
        var key = 17
        key = 31 * key + theme.id.ordinal
        key = 31 * key + theme.customKey.hashCode()
        key = 31 * key + wf.toInt()
        key = 31 * key + hf.toInt()
        if (key == shaderKey) return
        shaderKey = key

        cachedBgShader = when (theme.bgKind) {
            CodingBgKind.SOLID -> null
            CodingBgKind.LINEAR_VERTICAL -> LinearGradient(
                0f, 0f, 0f, hf, theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP
            )
            CodingBgKind.LINEAR_DIAGONAL -> LinearGradient(
                0f, 0f, wf, hf, theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP
            )
            CodingBgKind.RADIAL_TOP -> RadialGradient(
                wf * 0.50f, hf * 0.16f, max(wf, hf) * 0.92f,
                theme.bgColors, theme.bgStops, Shader.TileMode.CLAMP
            )
        }
        val maxBarsH = hf * theme.visHeight
        cachedBarsShader = if (theme.visBars) {
            LinearGradient(0f, hf, 0f, hf - maxBarsH, theme.visColor, theme.visColor2, Shader.TileMode.CLAMP)
        } else null
        cachedVignetteShader = if (theme.fxVignette > 0.02f) {
            val edgeAlpha = (theme.fxVignette * 0.62f * 255f).toInt().coerceIn(0, 200)
            RadialGradient(
                wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else null
    }

    private fun ensureDofFilters(baseRadius: Float) {
        val clamped = baseRadius.coerceIn(0f, 12f)
        if (abs(clamped - dofCacheRadius) < 0.15f) return
        dofCacheRadius = clamped
        if (clamped < 0.4f) {
            dofNear = null
            dofMid = null
            dofFar = null
        } else {
            dofNear = BlurMaskFilter((clamped * 0.65f).coerceAtLeast(0.8f), BlurMaskFilter.Blur.NORMAL)
            dofMid = BlurMaskFilter((clamped * 1.25f).coerceAtLeast(1.4f), BlurMaskFilter.Blur.NORMAL)
            dofFar = BlurMaskFilter((clamped * 2.0f).coerceAtLeast(2.2f), BlurMaskFilter.Blur.NORMAL)
        }
    }

    private fun drawThemeBackground(canvas: Canvas, wf: Float, hf: Float, theme: CodingThemeSpec) {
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

        // Beat flash (stronger in chorus / drops)
        if (theme.fxFlash > 0f && coding.beatSyncEnabled) {
            val pulse = max(rhythm.beatPulse * 0.65f, rhythm.downbeatPulse)
            val a = (theme.fxFlash * pulse * (0.45f + 0.55f * rhythm.phraseEnergy) * lightMult).coerceIn(0f, 0.24f)
            if (a > 0.005f) {
                fillPaint.shader = null
                fillPaint.color = theme.fxFlashColor
                fillPaint.alpha = (a * 255f).toInt()
                canvas.drawRect(0f, 0f, wf, hf, fillPaint)
                fillPaint.alpha = 255
            }
        }

        // Synthwave scrolling floor grid (`sunset-retro` & retro prompts)
        if (theme.fxGrid) {
            val hz = hf * 0.62f
            val period = 60f / rhythm.estimatedBpm.coerceIn(72f, 150f)
            val scroll = ((tSec / period) % 1f + 1f) % 1f
            strokePaint.shader = null
            strokePaint.color = theme.fxGridColor
            strokePaint.strokeWidth = max(1.2f, 1.8f * u)
            strokePaint.alpha = 82
            for (i in 0..10) {
                val frac = ((i + scroll) / 11f).coerceIn(0f, 1f)
                val y = hz + frac * frac * (hf - hz)
                canvas.drawLine(0f, y, wf, y, strokePaint)
            }
            val cx = wf * 0.5f
            for (j in -7..7) {
                val bx = cx + j * wf * 0.14f
                canvas.drawLine(cx + j * wf * 0.025f, hz, bx, hf, strokePaint)
            }
            strokePaint.alpha = 255
        }

        // Frequency spectrum bars (`sunset-retro`)
        if (theme.visBars) {
            computeSpectrum(tSec, rhythm, spectrumBuf)
            val n = spectrumBuf.size
            val barW = wf / n.toFloat()
            val maxH = hf * theme.visHeight
            fillPaint.shader = cachedBarsShader
            fillPaint.color = theme.visColor
            fillPaint.alpha = (theme.visOpacity * 255f).toInt().coerceIn(24, 210)
            for (i in 0 until n) {
                val bh = spectrumBuf[i] * maxH * (0.65f + 0.35f * rhythm.sectionEnergyMult)
                val x0 = i * barW + barW * 0.14f
                val x1 = (i + 1) * barW - barW * 0.14f
                tmpRect.set(x0, hf - bh, x1, hf)
                canvas.drawRoundRect(tmpRect, 4f * u, 4f * u, fillPaint)
            }
            fillPaint.shader = null
            fillPaint.alpha = 255
        }

        // Smooth audio waveform (`midnight-neon`, `ocean-calm`)
        if (theme.visWave) {
            val baseY = hf * theme.visWaveY
            val amp = hf * theme.visHeight * 0.42f * (0.35f + 0.65f * rhythm.vocalIntensity) *
                (0.75f + 0.40f * rhythm.beatPulse) * rhythm.sectionEnergyMult
            tmpPath.reset()
            val steps = 48
            for (s in 0..steps) {
                val f = s / steps.toFloat()
                val x = f * wf
                val env = sin(f * PI).toFloat()
                val w1 = sin(f * 14f + tSec * 5.2f).toFloat()
                val w2 = sin(f * 27f - tSec * 8.4f).toFloat() * 0.45f
                val y = baseY + (w1 + w2) * amp * env
                if (s == 0) tmpPath.moveTo(x, y) else tmpPath.lineTo(x, y)
            }
            strokePaint.shader = null
            strokePaint.color = theme.visColor
            strokePaint.strokeWidth = 3.2f * u
            strokePaint.alpha = (theme.visOpacity * 255f).toInt().coerceIn(28, 210)
            canvas.drawPath(tmpPath, strokePaint)
            strokePaint.alpha = 255
        }
    }

    private fun drawEditorWindow3D(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ) {
        val cam = snap.camera
        val script = snap.script

        // Editor logical dimensions (full-bleed portrait presence matching reference videos from Frame 0)
        val isPortrait = hf >= wf
        val editorW = if (isPortrait) wf * 1.18f else wf * 0.82f
        val editorH = if (isPortrait) hf * 1.04f else hf * 0.90f

        val fontScale = coding.fontSizeScale.coerceIn(0.70f, 1.45f)
        val baseFontPx = (if (isPortrait) 33f else 26.5f) * u * fontScale
        val lineH = baseFontPx * coding.lineSpacing.coerceIn(1.18f, 1.65f)

        textPaint.typeface = tfRegular
        textPaint.textSize = baseFontPx
        val charW = textPaint.measureText("M").coerceAtLeast(baseFontPx * 0.58f)

        val titleH = 36f * u
        val tabH = 30f * u
        val crumbH = 22f * u
        val statusH = if (theme.visStatusBar) 10f * u else 20f * u
        val topChromeH = titleH + tabH + crumbH
        val gutterW = 58f * u
        val codePadX = gutterW + 18f * u
        val codePadTop = topChromeH + 22f * u
        val codeAreaH = (editorH - topChromeH - statusH).coerceAtLeast(lineH * 4f)

        // Focus point inside editor local coordinates (tracks spring focusCol & focusLine!)
        val localFocusX = codePadX + cam.focusCol * charW
        val localFocusY = codePadTop + (cam.focusLine + 0.5f) * lineH

        // Scroll code vertically inside editor so active line sits comfortably inside the editor frame
        val visibleRows = (codeAreaH / lineH).toInt().coerceAtLeast(4)
        val scrollLineOffset = max(0f, cam.focusLine - visibleRows * 0.45f)
        val scrollPxY = scrollLineOffset * lineH
        val scrolledFocusY = localFocusY - scrollPxY

        // Screen anchor where the active typing focus point should land, clamped so Frame 0 never leaves a giant top void
        val rawFocusX = wf * (theme.camFocusX + coding.lyricsOffsetX + coding.panelOffsetX * 0.45f) + cam.shakeX * u
        val rawFocusY = hf * (theme.camFocusY + coding.lyricsOffsetY + coding.panelOffsetY * 0.45f) + cam.shakeY * u
        val estTopOnScreen = rawFocusY - scrolledFocusY * cam.zoom
        val maxTopGap = if (isPortrait) hf * 0.08f else hf * 0.14f
        val screenFocusY = if (estTopOnScreen > maxTopGap) rawFocusY - (estTopOnScreen - maxTopGap) else rawFocusY
        val estLeftOnScreen = rawFocusX - localFocusX * cam.zoom
        val maxLeftGap = if (isPortrait) wf * 0.05f else wf * 0.14f
        val screenFocusX = if (estLeftOnScreen > maxLeftGap) rawFocusX - (estLeftOnScreen - maxLeftGap) else rawFocusX

        canvas.save()
        // Apply 3D camera transform pivoted around the optical focus point
        canvas.translate(screenFocusX, screenFocusY)
        camera3d.save()
        camera3d.setLocation(0f, 0f, -theme.camPerspective / 72f)
        camera3d.rotateX(cam.rxDeg)
        camera3d.rotateY(cam.ryDeg)
        camera3d.rotateZ(-cam.rzDeg)
        camera3d.getMatrix(matrix3d)
        camera3d.restore()
        canvas.concat(matrix3d)
        canvas.scale(cam.zoom, cam.zoom)
        // Translate editor so (localFocusX, scrolledFocusY) sits directly at the 3D pivot
        canvas.translate(-localFocusX, -scrolledFocusY)

        val cornerR = 16f * u
        val panelAlpha = (coding.panelAlpha.coerceIn(0.60f, 1.0f) * 255f).toInt()

        // 1. Drop shadow behind IDE window
        fillPaint.shader = null
        fillPaint.color = theme.shadow
        tmpRect.set(8f * u, 16f * u, editorW + 12f * u, editorH + 22f * u)
        canvas.drawRoundRect(tmpRect, cornerR, cornerR, fillPaint)

        // 2. Main IDE window background
        fillPaint.color = theme.editorBg
        fillPaint.alpha = min(Color.alpha(theme.editorBg), panelAlpha)
        tmpRect.set(0f, 0f, editorW, editorH)
        canvas.drawRoundRect(tmpRect, cornerR, cornerR, fillPaint)
        fillPaint.alpha = 255

        // Clip interior to rounded IDE window
        canvas.save()
        tmpPath.reset()
        tmpPath.addRoundRect(tmpRect, cornerR, cornerR, Path.Direction.CW)
        canvas.clipPath(tmpPath)

        // 3. Title bar + macOS traffic lights + centered file title
        fillPaint.color = theme.titleBg
        canvas.drawRect(0f, 0f, editorW, titleH, fillPaint)
        val dotY = titleH * 0.5f
        val dotR = 5.4f * u
        val dotColors = intArrayOf(0xFFFF5F56.toInt(), 0xFFFFBD2E.toInt(), 0xFF27C93F.toInt())
        for (d in 0..2) {
            fillPaint.color = dotColors[d]
            canvas.drawCircle(18f * u + d * 18f * u, dotY, dotR, fillPaint)
        }
        uiPaint.typeface = tfUi
        uiPaint.textSize = 12.5f * u
        uiPaint.color = theme.muted
        val titleLabel = "${script.fileName} — VALORA Code"
        val tw = uiPaint.measureText(titleLabel)
        canvas.drawText(titleLabel, (editorW - tw) * 0.5f, dotY + 4.5f * u, uiPaint)

        // 4. Tab bar
        fillPaint.color = theme.tabBg
        canvas.drawRect(0f, titleH, editorW, topChromeH, fillPaint)
        var tabX = 0f
        for (ti in script.tabNames.indices) {
            val tName = if (ti == 1) "${theme.id.id}.css" else script.tabNames[ti]
            val tabW = (uiPaint.measureText(tName) + 34f * u).coerceAtLeast(88f * u)
            if (ti == 0) {
                fillPaint.color = theme.tabActive
                canvas.drawRect(tabX, titleH, tabX + tabW, topChromeH, fillPaint)
                fillPaint.color = theme.accent
                canvas.drawRect(tabX, titleH, tabX + tabW, titleH + 2.5f * u, fillPaint)
                uiPaint.color = theme.text
            } else {
                uiPaint.color = theme.muted
            }
            canvas.drawText(tName, tabX + 16f * u, titleH + tabH * 0.65f, uiPaint)
            tabX += tabW
        }

        // 4b. Breadcrumb bar (`artist › src › file.js`, matches reference `1b223359.mp4`)
        fillPaint.color = theme.tabActive
        canvas.drawRect(0f, titleH + tabH, editorW, topChromeH, fillPaint)
        uiPaint.typeface = tfRegular
        uiPaint.textSize = 10.5f * u
        uiPaint.color = theme.muted
        val crumbText = script.breadcrumb.joinToString("  ›  ")
        canvas.drawText(crumbText, 16f * u, titleH + tabH + crumbH * 0.70f, uiPaint)

        // 5. Code viewport clip
        canvas.save()
        canvas.clipRect(0f, topChromeH, editorW, editorH - statusH)

        // Vertical indent guide
        strokePaint.color = theme.guide
        strokePaint.strokeWidth = max(1f, 1.1f * u)
        canvas.drawLine(gutterW, topChromeH, gutterW, editorH - statusH, strokePaint)
        canvas.drawLine(codePadX + charW * 2f, topChromeH, codePadX + charW * 2f, editorH - statusH, strokePaint)

        // Render visible lines with shallow Depth-of-Field (DOF) blur on distant inactive lines
        val firstVis = max(0, floor(scrollLineOffset).toInt() - 2)
        val lastVis = min(script.lines.lastIndex, firstVis + visibleRows + 4)

        for (i in firstVis..lastVis) {
            val line = script.lines[i]
            val visChars = snap.visibleCharsPerLine.getOrElse(i) { 0 }
            if (visChars <= 0 && i > snap.activeLineIdx) continue

            val yTop = codePadTop + i * lineH - scrollPxY
            val yBase = yTop + baseFontPx * 0.88f
            val isActive = (i == snap.activeLineIdx)
            val dist = abs(i - snap.activeLineIdx)

            // Active line highlight band + luminous border (matching dark neon reference `1000913439.mp4`)
            if (isActive) {
                fillPaint.color = theme.lineHighlight
                canvas.drawRect(0f, yTop - 3f * u, editorW, yTop + lineH - 3f * u, fillPaint)
                if (theme.isDark && theme.fxGlowStrength > 0.35f) {
                    strokePaint.color = withAlpha(theme.accent, 0.32f * coding.glowIntensity.coerceIn(0.2f, 1.3f))
                    strokePaint.strokeWidth = 1.4f * u
                    canvas.drawLine(0f, yTop - 3f * u, editorW, yTop - 3f * u, strokePaint)
                    canvas.drawLine(0f, yTop + lineH - 3f * u, editorW, yTop + lineH - 3f * u, strokePaint)
                }
            }

            // Calibrated Shallow DOF: light IDE themes stay crisp up to 3 lines away (matching Ocean Calm reference),
            // while dark macro themes (Midnight Neon) get rich bokeh starting at dist == 2.
            val isDarkMacro = theme.isDark && theme.fxDof >= 3.2f
            val dofFilter: BlurMaskFilter? = when {
                isActive || theme.fxDof < 0.3f -> null
                isDarkMacro -> when {
                    dist <= 1 -> null
                    dist == 2 -> dofNear
                    dist == 3 -> dofMid
                    else -> dofFar
                }
                !theme.isDark -> when {
                    dist <= 3 -> null
                    dist <= 5 -> dofNear
                    else -> dofMid
                }
                else -> when {
                    dist <= 2 -> null
                    dist == 3 -> dofNear
                    else -> dofMid
                }
            }
            val lineAlpha = when {
                isActive -> 255
                !theme.isDark -> when {
                    dist <= 1 -> 248
                    dist <= 3 -> 232
                    else -> 205
                }
                dist == 1 -> 238
                dist == 2 -> if (dofFilter != null) 195 else 220
                else -> if (dofFilter != null) 150 else 190
            }

            // Gutter line number
            textPaint.typeface = tfRegular
            textPaint.textSize = baseFontPx * 0.78f
            textPaint.maskFilter = dofFilter
            textPaint.color = if (isActive) theme.gutterActive else theme.muted
            textPaint.alpha = lineAlpha
            val lnStr = (i + 1).toString()
            val lnW = textPaint.measureText(lnStr)
            canvas.drawText(lnStr, gutterW - lnW - 12f * u, yBase, textPaint)

            // Active word highlight box (`wordBox`) behind active typing word
            if (isActive && theme.wordBox && snap.activeWordColStart >= 0 && snap.activeWordColEnd > snap.activeWordColStart) {
                val endShown = min(visChars, snap.activeWordColEnd)
                if (endShown > snap.activeWordColStart) {
                    val bx0 = codePadX + snap.activeWordColStart * charW - 4f * u
                    val bx1 = codePadX + endShown * charW + 4f * u
                    val by0 = yTop - 1f * u
                    val by1 = yTop + baseFontPx * 1.12f
                    tmpRect.set(bx0, by0, bx1, by1)
                    fillPaint.color = theme.wordBoxBg
                    canvas.drawRoundRect(tmpRect, 6f * u, 6f * u, fillPaint)
                    strokePaint.color = theme.wordBoxBorder
                    strokePaint.strokeWidth = 1.6f * u
                    canvas.drawRoundRect(tmpRect, 6f * u, 6f * u, strokePaint)
                }
            }

            // Draw syntax-highlighted tokens up to `visChars`
            textPaint.textSize = baseFontPx
            for (tok in line.tokens) {
                if (tok.startCol >= visChars) break
                val endC = min(tok.endCol, visChars)
                val seg = tok.text.substring(0, (endC - tok.startCol).coerceIn(0, tok.text.length))
                if (seg.isEmpty()) continue

                val useItalic = theme.italicKeywords && tok.kind == CodingKineticEngine.SynKind.KW
                textPaint.typeface = if (useItalic) tfItalic else tfRegular
                textPaint.color = syntaxColor(theme, tok.kind)
                textPaint.alpha = lineAlpha
                textPaint.maskFilter = dofFilter

                val xPos = codePadX + tok.startCol * charW

                // Word pop-in transform on the active typing word
                val isPoppingWord = isActive &&
                    snap.activeWordColStart >= 0 &&
                    tok.startCol >= snap.activeWordColStart &&
                    tok.endCol <= snap.activeWordColEnd &&
                    snap.activeWordPopProgress < 0.99f &&
                    theme.popScale > 0.02f

                if (isPoppingWord) {
                    val eased = CodingKineticEngine.easePop(snap.activeWordPopProgress, theme.popEase)
                    val sc = (1f + (1f - eased) * theme.popScale * 0.45f).coerceIn(0.85f, 1.45f)
                    val lift = (1f - eased) * theme.popLift * baseFontPx
                    val segW = seg.length * charW
                    canvas.save()
                    canvas.translate(xPos + segW * 0.5f, yBase - lift)
                    canvas.scale(sc, sc)
                    canvas.drawText(seg, -segW * 0.5f, 0f, textPaint)
                    canvas.restore()
                } else {
                    canvas.drawText(seg, xPos, yBase, textPaint)
                }
            }
            textPaint.maskFilter = null
            textPaint.alpha = 255

            // Red wavy error squiggle under flagged error word
            val sq = line.squiggleRange
            if (sq != null && visChars >= sq.last + 1) {
                val sx0 = codePadX + sq.first * charW
                val sx1 = codePadX + (sq.last + 1) * charW
                val sy = yBase + 4f * u
                drawWavySquiggle(canvas, sx0, sx1, sy, 2.2f * u, 5.5f * u, theme.error)
            }

            // Inline inlay pill (`✗ word: undefined` or `∞ word`) once line is typed
            val inlay = line.inlay
            if (inlay != null && visChars >= line.fullText.length) {
                val ix = codePadX + (line.fullText.length + 1.4f) * charW
                uiPaint.typeface = tfRegular
                uiPaint.textSize = baseFontPx * 0.66f
                val iw = uiPaint.measureText(inlay.text)
                val padX = 8f * u
                tmpRect.set(ix, yTop + 3f * u, ix + iw + padX * 2f, yTop + baseFontPx * 1.04f)
                fillPaint.color = if (inlay.isError) withAlpha(theme.error, 0.16f) else theme.inlayBg
                canvas.drawRoundRect(tmpRect, 6f * u, 6f * u, fillPaint)
                uiPaint.color = if (inlay.isError) theme.error else theme.inlayText
                uiPaint.alpha = lineAlpha
                canvas.drawText(inlay.text, ix + padX, yBase - 2f * u, uiPaint)
                uiPaint.alpha = 255
            }

            // Inline code-lens (`▸ ✓ fn() ✓`) on closing brace lines
            val lens = line.codeLens
            if (lens != null && visChars >= line.fullText.length) {
                val lx = codePadX + (line.fullText.length + 1.6f) * charW
                uiPaint.typeface = tfRegular
                uiPaint.textSize = baseFontPx * 0.68f
                uiPaint.color = theme.lens
                uiPaint.alpha = (lineAlpha * 0.88f).toInt()
                canvas.drawText("▸ $lens", lx, yBase - 1f * u, uiPaint)
                uiPaint.alpha = 255
            }

            // Blinking Caret on active line
            if (isActive && snap.caretVisible) {
                val cx = codePadX + snap.caretCol * charW
                fillPaint.color = theme.caret
                when (theme.caretStyle) {
                    CodingCaretStyle.BLOCK -> {
                        tmpRect.set(cx, yTop + 2f * u, cx + charW * 0.82f, yTop + baseFontPx * 1.06f)
                        fillPaint.alpha = 215
                        canvas.drawRoundRect(tmpRect, 2f * u, 2f * u, fillPaint)
                        fillPaint.alpha = 255
                    }
                    CodingCaretStyle.UNDERLINE -> {
                        tmpRect.set(cx, yTop + baseFontPx * 0.98f, cx + charW * 0.85f, yTop + baseFontPx * 1.12f)
                        canvas.drawRoundRect(tmpRect, 1.5f * u, 1.5f * u, fillPaint)
                    }
                    CodingCaretStyle.BAR -> {
                        tmpRect.set(cx, yTop + 1f * u, cx + 3.2f * u, yTop + baseFontPx * 1.08f)
                        canvas.drawRoundRect(tmpRect, 1.6f * u, 1.6f * u, fillPaint)
                    }
                }
            }

            // Floating hover hint card above anchor word on active line
            val hint = line.hoverHint
            if (isActive && hint != null && visChars >= hint.anchorCol + 2) {
                drawHoverCard(
                    canvas = canvas,
                    anchorX = codePadX + hint.anchorCol * charW,
                    anchorY = yTop - 8f * u,
                    u = u,
                    hint = hint,
                    theme = theme,
                )
            }
        }

        // Deduplicated Autocomplete popup below the active typing word
        val popup = snap.popup
        if (popup != null) {
            val activeYTop = codePadTop + snap.activeLineIdx * lineH - scrollPxY
            drawAutocompletePopup(
                canvas = canvas,
                anchorX = codePadX + popup.anchorCol * charW,
                anchorY = activeYTop + lineH + 2f * u,
                u = u,
                popup = popup,
                theme = theme,
            )
        }

        canvas.restore() // end code viewport clip

        // 6. Subtle internal footer strip when screen HUD statusbar is inactive
        if (!theme.visStatusBar) {
            drawStatusBar(
                canvas = canvas,
                editorW = editorW,
                editorH = editorH,
                statusH = statusH,
                u = u,
                tSec = tSec,
                snap = snap,
                rhythm = rhythm,
                theme = theme,
            )
        }

        canvas.restore() // end IDE rounded clip

        // 7. Outer crisp IDE border
        strokePaint.shader = null
        strokePaint.color = theme.editorBorder
        strokePaint.strokeWidth = 1.6f * u
        tmpRect.set(0f, 0f, editorW, editorH)
        canvas.drawRoundRect(tmpRect, cornerR, cornerR, strokePaint)

        canvas.restore() // end 3D camera transform
    }

    private fun drawWavySquiggle(
        canvas: Canvas,
        x0: Float,
        x1: Float,
        y: Float,
        amp: Float,
        step: Float,
        color: Int,
    ) {
        if (x1 <= x0) return
        tmpPath.reset()
        tmpPath.moveTo(x0, y)
        var x = x0
        var up = true
        while (x < x1) {
            val nx = min(x + step, x1)
            val mid = (x + nx) * 0.5f
            tmpPath.quadTo(mid, if (up) y - amp else y + amp, nx, y)
            x = nx
            up = !up
        }
        strokePaint.shader = null
        strokePaint.color = color
        strokePaint.strokeWidth = max(1.4f, amp * 0.85f)
        canvas.drawPath(tmpPath, strokePaint)
    }

    private fun drawHoverCard(
        canvas: Canvas,
        anchorX: Float,
        anchorY: Float,
        u: Float,
        hint: CodingKineticEngine.HoverHint,
        theme: CodingThemeSpec,
    ) {
        uiPaint.typeface = tfRegular
        uiPaint.textSize = 13.5f * u
        val w1 = uiPaint.measureText(hint.title)
        val w2 = uiPaint.measureText(hint.detail)
        val boxW = max(w1, w2) + 22f * u
        val boxH = 42f * u
        val left = anchorX
        val top = anchorY - boxH

        tmpRect.set(left, top, left + boxW, top + boxH)
        fillPaint.color = theme.popupBg
        canvas.drawRoundRect(tmpRect, 8f * u, 8f * u, fillPaint)
        strokePaint.color = theme.popupBorder
        strokePaint.strokeWidth = 1.2f * u
        canvas.drawRoundRect(tmpRect, 8f * u, 8f * u, strokePaint)

        uiPaint.color = theme.accent
        canvas.drawText(hint.title, left + 11f * u, top + 16f * u, uiPaint)
        uiPaint.color = theme.popupText
        canvas.drawText(hint.detail, left + 11f * u, top + 34f * u, uiPaint)
    }

    private fun drawAutocompletePopup(
        canvas: Canvas,
        anchorX: Float,
        anchorY: Float,
        u: Float,
        popup: CodingKineticEngine.AutocompletePopup,
        theme: CodingThemeSpec,
    ) {
        uiPaint.typeface = tfRegular
        uiPaint.textSize = 15.5f * u
        var maxW = 148f * u
        for (it in popup.items) {
            maxW = max(maxW, uiPaint.measureText(it) + 48f * u)
        }
        val rowH = 27f * u
        val boxH = popup.items.size * rowH + 10f * u
        val pAlpha = popup.alpha.coerceIn(0f, 1f)
        val iconColors = intArrayOf(theme.synBrace, theme.synFn, theme.synProp)

        canvas.save()
        canvas.translate(anchorX, anchorY)
        canvas.scale(popup.scale, popup.scale)

        // Soft drop shadow (preserves base rgba alpha of theme.shadow)
        fillPaint.color = scaleColorAlpha(theme.shadow, pAlpha * 0.72f)
        tmpRect.set(3f * u, 6f * u, maxW + 3f * u, boxH + 6f * u)
        canvas.drawRoundRect(tmpRect, 9f * u, 9f * u, fillPaint)

        // Popup card body (preserves base rgba alpha of theme.popupBg & popupBorder)
        tmpRect.set(0f, 0f, maxW, boxH)
        fillPaint.color = scaleColorAlpha(theme.popupBg, pAlpha)
        canvas.drawRoundRect(tmpRect, 9f * u, 9f * u, fillPaint)
        strokePaint.color = scaleColorAlpha(theme.popupBorder, pAlpha)
        strokePaint.strokeWidth = 1.2f * u
        canvas.drawRoundRect(tmpRect, 9f * u, 9f * u, strokePaint)

        val typedPrefix = popup.items.firstOrNull()?.take(popup.typedPrefixLen)?.lowercase() ?: ""
        for (idx in popup.items.indices) {
            val ry = 5f * u + idx * rowH
            val item = popup.items[idx]
            if (idx == popup.selectedIndex) {
                // Preserve translucent tint alpha of theme.popupSelected so selected row text stays 100% readable!
                fillPaint.color = scaleColorAlpha(theme.popupSelected, pAlpha)
                tmpRect.set(4f * u, ry, maxW - 4f * u, ry + rowH)
                canvas.drawRoundRect(tmpRect, 6f * u, 6f * u, fillPaint)
            }
            // Colored diamond `◆` icon matching reference videos
            uiPaint.typeface = tfRegular
            uiPaint.color = scaleColorAlpha(iconColors[idx % iconColors.size], pAlpha)
            canvas.drawText("◆", 11f * u, ry + rowH * 0.71f, uiPaint)

            // Highlight matching typed prefix in accent/bold + remaining text in popupText
            val matchLen = if (typedPrefix.isNotEmpty() && item.lowercase().startsWith(typedPrefix)) {
                typedPrefix.length.coerceAtMost(item.length)
            } else 0
            val textX = 29f * u
            val textY = ry + rowH * 0.72f
            if (matchLen > 0) {
                val pre = item.substring(0, matchLen)
                val rest = item.substring(matchLen)
                uiPaint.color = scaleColorAlpha(if (idx == 0) theme.accent else theme.popupText, pAlpha)
                uiPaint.isFakeBoldText = true
                canvas.drawText(pre, textX, textY, uiPaint)
                val preW = uiPaint.measureText(pre)
                uiPaint.isFakeBoldText = false
                uiPaint.color = scaleColorAlpha(theme.popupText, pAlpha)
                canvas.drawText(rest, textX + preW, textY, uiPaint)
            } else {
                uiPaint.isFakeBoldText = false
                uiPaint.color = scaleColorAlpha(theme.popupText, pAlpha)
                canvas.drawText(item, textX, textY, uiPaint)
            }
        }
        canvas.restore()
        fillPaint.alpha = 255
        strokePaint.alpha = 255
        uiPaint.alpha = 255
        uiPaint.isFakeBoldText = false
    }

    /**
     * Pinned flat screen-bottom IDE Statusbar HUD (`engine/visualizer.js` + `23d94c88.mp4`).
     */
    private fun drawScreenStatusBarHud(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
    ) {
        val barH = 38f * u
        val y0 = hf - barH
        fillPaint.shader = null
        fillPaint.color = theme.statusBg
        fillPaint.alpha = 236
        canvas.drawRect(0f, y0, wf, hf, fillPaint)
        fillPaint.alpha = 255

        uiPaint.typeface = tfRegular
        uiPaint.textSize = 14.5f * u
        uiPaint.color = theme.statusText
        val mins = (tSec / 60f).toInt()
        val secs = (tSec % 60f).toInt()
        val leftTxt = String.format("⎇ main   %02d:%02d", mins, secs)
        val ty = y0 + barH * 0.67f
        canvas.drawText(leftTxt, 18f * u, ty, uiPaint)

        // Centered 24-bar live EQ
        computeSpectrum(tSec, rhythm, spectrumBuf)
        val eqW = min(wf * 0.30f, 220f * u)
        val eqX = (wf - eqW) * 0.5f
        val bw = eqW / spectrumBuf.size
        fillPaint.color = theme.statusText
        fillPaint.alpha = 225
        for (i in spectrumBuf.indices) {
            val bh = (spectrumBuf[i] * barH * 0.70f).coerceAtLeast(3f * u)
            val bx = eqX + i * bw
            canvas.drawRect(bx + 1.4f * u, hf - 5f * u - bh, bx + bw - 1.4f * u, hf - 5f * u, fillPaint)
        }
        fillPaint.alpha = 255

        val rightTxt = "Ln ${snap.caretLine + 1}, Col ${snap.caretCol.toInt() + 1}   ${rhythm.estimatedBpm.toInt()} BPM"
        val rw = uiPaint.measureText(rightTxt)
        canvas.drawText(rightTxt, wf - rw - 18f * u, ty, uiPaint)
    }

    private fun drawStatusBar(
        canvas: Canvas,
        editorW: Float,
        editorH: Float,
        statusH: Float,
        u: Float,
        tSec: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
    ) {
        val y0 = editorH - statusH
        fillPaint.color = theme.statusBg
        canvas.drawRect(0f, y0, editorW, editorH, fillPaint)

        uiPaint.typeface = tfRegular
        uiPaint.textSize = 12f * u
        uiPaint.color = theme.statusText
        val mins = (tSec / 60f).toInt()
        val secs = (tSec % 60f).toInt()
        val leftTxt = String.format("⎇ main   ♪ %02d:%02d   %s", mins, secs, rhythm.section.label)
        val ty = y0 + statusH * 0.68f
        canvas.drawText(leftTxt, 14f * u, ty, uiPaint)

        // Center 24-bar EQ inside statusbar when enabled
        if (theme.visStatusBar) {
            computeSpectrum(tSec, rhythm, spectrumBuf)
            val eqW = min(editorW * 0.28f, 150f * u)
            val eqX = (editorW - eqW) * 0.5f
            val bw = eqW / spectrumBuf.size
            fillPaint.color = theme.statusText
            fillPaint.alpha = 220
            for (i in spectrumBuf.indices) {
                val bh = (spectrumBuf[i] * statusH * 0.66f).coerceAtLeast(2f * u)
                val bx = eqX + i * bw
                canvas.drawRect(bx + 1f * u, editorH - 4f * u - bh, bx + bw - 1f * u, editorH - 4f * u, fillPaint)
            }
            fillPaint.alpha = 255
        }

        val rightTxt = "Ln ${snap.caretLine + 1}, Col ${snap.caretCol.toInt() + 1}   ${rhythm.estimatedBpm.toInt()} BPM"
        val rw = uiPaint.measureText(rightTxt)
        canvas.drawText(rightTxt, editorW - rw - 14f * u, ty, uiPaint)
    }

    private fun drawEnergyMeter(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
    ) {
        val boxW = 165f * u
        val boxH = 54f * u
        val left = wf - boxW - 22f * u
        val top = 26f * u
        tmpRect.set(left, top, left + boxW, top + boxH)
        fillPaint.color = withAlpha(theme.editorBg, 0.86f)
        canvas.drawRoundRect(tmpRect, 8f * u, 8f * u, fillPaint)
        strokePaint.color = withAlpha(theme.visColor, 0.65f)
        strokePaint.strokeWidth = 1.4f * u
        canvas.drawRoundRect(tmpRect, 8f * u, 8f * u, strokePaint)

        uiPaint.typeface = tfRegular
        uiPaint.textSize = 11f * u
        uiPaint.color = theme.visColor
        canvas.drawText("♪ energy  ${(rhythm.phraseEnergy * 100).toInt()}%", left + 10f * u, top + 16f * u, uiPaint)

        tmpPath.reset()
        val gx0 = left + 10f * u
        val gx1 = left + boxW - 10f * u
        val gyMid = top + boxH * 0.68f
        val gAmp = 12f * u * (0.35f + 0.65f * rhythm.vocalIntensity) * (0.70f + 0.55f * rhythm.beatPulse)
        val steps = 28
        for (s in 0..steps) {
            val f = s / steps.toFloat()
            val x = gx0 + f * (gx1 - gx0)
            val y = gyMid + sin(f * 16f + tSec * 12f).toFloat() * gAmp * sin(f * PI).toFloat()
            if (s == 0) tmpPath.moveTo(x, y) else tmpPath.lineTo(x, y)
        }
        strokePaint.color = theme.visColor
        strokePaint.strokeWidth = 1.8f * u
        canvas.drawPath(tmpPath, strokePaint)
    }

    /**
     * Deterministic, zero-allocation particle renderer scaled cleanly by 4-level CodingParticleLevel.
     */
    private fun drawParticles(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        u: Float,
        tSec: Float,
        snap: CodingKineticEngine.FrameSnapshot,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ) {
        val levelMult = coding.particleLevel.densityMult
        if (levelMult <= 0.01f) return
        val baseCount = ((22f * theme.particleDensity * levelMult * (0.75f + 0.35f * rhythm.sectionEnergyMult)).toInt())
            .coerceIn(6, 54)
        val colors = theme.particleColors
        if (colors.isEmpty()) return

        val types = theme.particleTypes
        val mode = theme.particleAmbientMode

        for (i in 0 until baseCount) {
            val seed = hashFloat(i * 197 + 13)
            val seed2 = hashFloat(i * 353 + 71)
            val seed3 = hashFloat(i * 521 + 29)
            val speed = 0.14f + seed * 0.24f
            val life = ((tSec * speed + seed2) % 1f + 1f) % 1f

            val px: Float
            val py: Float
            when (mode) {
                CodingParticleMode.FALL, CodingParticleMode.RAIN -> {
                    px = (seed * wf + sin(tSec * 1.4f + i) * 18f * u + wf) % wf
                    py = life * (hf + 80f * u) - 40f * u
                }
                CodingParticleMode.RISE -> {
                    px = (seed * wf + sin(tSec * 1.1f + i * 1.7f) * 26f * u + wf) % wf
                    py = hf + 40f * u - life * (hf + 80f * u)
                }
                CodingParticleMode.FLOAT -> {
                    px = (seed * wf + sin(tSec * 0.7f + i * 2.1f) * 44f * u + wf) % wf
                    py = (seed2 * hf + cos(tSec * 0.6f + i * 1.3f) * 38f * u + hf) % hf
                }
            }

            val fade = (sin(life * PI).toFloat()).coerceIn(0f, 1f)
            val alpha = (fade * theme.particleOpacity * (0.65f + 0.35f * rhythm.beatPulse) * 255f).toInt().coerceIn(0, 255)
            if (alpha <= 6) continue

            val typeSpec = types[i % types.size]
            val colArr = typeSpec.colors ?: colors
            val col = colArr[i % colArr.size]
            val sz = (7f + seed3 * 9f) * u * typeSpec.sizeScale

            particlePaint.color = col
            particlePaint.alpha = alpha
            particlePaint.style = Paint.Style.FILL

            when (typeSpec.kind) {
                CodingParticleKind.CONFETTI -> {
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(tSec * (90f + seed * 140f) + i * 37f)
                    tmpRect.set(-sz * 0.6f, -sz * 0.32f, sz * 0.6f, sz * 0.32f)
                    canvas.drawRect(tmpRect, particlePaint)
                    canvas.restore()
                }
                CodingParticleKind.STREAMER -> {
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(tSec * 65f + i * 23f)
                    tmpRect.set(-sz * 1.3f, -sz * 0.18f, sz * 1.3f, sz * 0.18f)
                    canvas.drawRoundRect(tmpRect, sz * 0.18f, sz * 0.18f, particlePaint)
                    canvas.restore()
                }
                CodingParticleKind.ORB -> {
                    canvas.drawCircle(px, py, sz * 0.55f, particlePaint)
                }
                CodingParticleKind.BUBBLE -> {
                    particlePaint.style = Paint.Style.STROKE
                    particlePaint.strokeWidth = 1.8f * u
                    canvas.drawCircle(px, py, sz * 0.72f, particlePaint)
                    particlePaint.style = Paint.Style.FILL
                }
                CodingParticleKind.SPARKLE -> {
                    canvas.drawLine(px - sz, py, px + sz, py, particlePaint.apply { strokeWidth = 2f * u })
                    canvas.drawLine(px, py - sz, px, py + sz, particlePaint)
                }
                CodingParticleKind.PIXEL -> {
                    canvas.drawRect(px, py, px + sz * 0.65f, py + sz * 0.65f, particlePaint)
                }
                CodingParticleKind.HEART -> {
                    particlePaint.textSize = sz * 1.45f
                    canvas.drawText("♥", px, py, particlePaint)
                }
                CodingParticleKind.NOTE -> {
                    particlePaint.textSize = sz * 1.50f
                    canvas.drawText(if (i % 2 == 0) "♪" else "♫", px, py, particlePaint)
                }
                CodingParticleKind.GLYPH -> {
                    val chars = typeSpec.chars
                    val ch = if (chars != null && chars.isNotEmpty()) chars[(i + (tSec * 5f).toInt()) % chars.size] else "1"
                    particlePaint.typeface = tfRegular
                    particlePaint.textSize = sz * 1.45f
                    canvas.drawText(ch, px, py, particlePaint)
                }
                CodingParticleKind.EMOJI -> {
                    val chars = typeSpec.chars
                    val ch = if (chars != null && chars.isNotEmpty()) chars[i % chars.size] else "✨"
                    particlePaint.textSize = sz * 1.55f
                    canvas.drawText(ch, px, py, particlePaint)
                }
            }
        }
        particlePaint.alpha = 255
    }

    private fun drawPostFx(canvas: Canvas, wf: Float, hf: Float, u: Float, tSec: Float, theme: CodingThemeSpec) {
        // Subtle deterministic film grain for cinematic/CRT/editorial themes
        if (theme.fxGrain > 0.01f) {
            val frameSeed = (tSec * 24f).toInt()
            val dots = 56
            fillPaint.shader = null
            fillPaint.color = if (theme.isDark) Color.WHITE else Color.BLACK
            fillPaint.alpha = (theme.fxGrain * 180f).toInt().coerceIn(4, 24)
            val dotR = max(1f, 1.4f * u)
            for (g in 0 until dots) {
                val gx = hashFloat(frameSeed * 97 + g * 313 + 7) * wf
                val gy = hashFloat(frameSeed * 131 + g * 577 + 19) * hf
                canvas.drawRect(gx, gy, gx + dotR, gy + dotR, fillPaint)
            }
            fillPaint.alpha = 255
        }
        if (theme.fxScanlines) {
            fillPaint.shader = null
            fillPaint.color = Color.argb(36, 0, 0, 0)
            val step = max(4f, 5.5f * u)
            var y = 0f
            while (y < hf) {
                canvas.drawRect(0f, y, wf, y + step * 0.42f, fillPaint)
                y += step
            }
        }
        val vig = cachedVignetteShader
        if (vig != null) {
            bgPaint.color = Color.WHITE
            bgPaint.alpha = 255
            bgPaint.shader = vig
            canvas.drawRect(0f, 0f, wf, hf, bgPaint)
            bgPaint.shader = null
        }
    }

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
        val base = 0.20f + 0.50f * rhythm.vocalIntensity + 0.30f * rhythm.beatPulse
        for (i in out.indices) {
            val f = i / out.size.toFloat()
            val arch = 0.55f + 0.45f * sin(f * PI).toFloat()
            val w = 0.5f + 0.5f * sin(tSec * (6.5f + (i % 5) * 1.4f) + i * 0.72f).toFloat()
            out[i] = (base * arch * (0.45f + 0.55f * w)).coerceIn(0.08f, 1.0f)
        }
    }

    private fun hashFloat(n: Int): Float {
        var x = n xor (n shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        return (x and 0x7FFFFFFF).toFloat() / 2147483647f
    }

    private fun scaleColorAlpha(color: Int, factor: Float): Int {
        val baseA = Color.alpha(color)
        val a = (baseA * factor.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun withAlpha(color: Int, a: Float): Int =
        Color.argb((a.coerceIn(0f, 1f) * 255f).toInt(), Color.red(color), Color.green(color), Color.blue(color))
}
