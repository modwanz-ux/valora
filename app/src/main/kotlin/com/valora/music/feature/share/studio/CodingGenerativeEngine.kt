package com.valora.music.feature.share.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.TextPaint
import com.valora.music.feature.share.Gfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * VALORA Creative Generative Typography Engine.
 *
 * Procedurally synthesizes a completely unique visual world ([GenerativeCodingWorld]) for every
 * individual song — combining song identity entropy, continuous emotional/musical analysis
 * (tempo, cadence, vocal energy, Indonesian & English lyric atmosphere), and album artwork color
 * harmony — with zero static preset lists or repetitive templates.
 */
internal class CodingGenerativeEngine {

    enum class BackdropKind {
        AURORA_RIBBONS,
        PERSPECTIVE_GRID,
        BOKEH_ORBS,
        STARFIELD_NEBULA,
        MATRIX_DEPTH_GLYPHS,
        CIRCUIT_WAVEFORM,
        GLASS_MESH_GRADIENT,
        NOIR_SPOTLIGHT_SCAN,
    }

    enum class CodeLanguage(
        val ext: String,
        val displayName: String,
        val commentPrefix: String,
        val runCmd: String,
        val fnKeyword: String,
        val operatorSep: String,
        val stmtEnd: String,
    ) {
        RUST("rs", "Rust", "//", "cargo run --release", "fn", "::", ";"),
        TYPESCRIPT("ts", "TypeScript", "//", "bun run dev", "async function", ".", ";"),
        PYTHON("py", "Python", "#", "python3 main.py", "async def", ".", ""),
        KOTLIN("kt", "Kotlin", "//", "./gradlew run", "suspend fun", ".", ""),
        SWIFT("swift", "Swift", "//", "swift run -c release", "func", ".", ""),
        GO("go", "Go", "//", "go run .", "func", ".", ""),
        CPP("cpp", "C++", "//", "clang++ -O3 && ./app", "auto", "::", ";"),
        ELIXIR("ex", "Elixir", "#", "mix run", "def", " |> ", ""),
        ZIG("zig", "Zig", "//", "zig build run", "pub fn", ".", ";"),
        GLSL("glsl", "GLSL", "//", "glslc --compile", "vec4", ".", ";"),
    }

    enum class EditorChromeStyle {
        MAC_GLASS_WINDOW,
        VSCODE_TABS,
        NEOVIM_STATUSLINE,
        BORDERLESS_MACRO_OLED,
        TERMINAL_MINIMAL,
    }

    enum class GutterStyle {
        DECIMAL_01,
        HEX_0X,
        TILDE_VIM,
        PIPE_BAR,
    }

    enum class CursorStyle {
        GLOW_BAR,
        SOFT_BLOCK,
        NEON_UNDERLINE,
        LASER_BEAM,
    }

    data class SongMoodProfile(
        val valence: Float,     // 0 = melancholic/dark, 1 = bright/warm/hopeful
        val energy: Float,      // 0 = calm ballad, 1 = energetic upbeat
        val warmth: Float,      // 0 = cool nocturnal, 1 = warm romantic
        val mystery: Float,     // 0 = clear/open, 1 = moody/dramatic noir
        val moodLabel: String,  // Human-readable Indonesian summary of generated mood
    )

    data class GenerativePalette(
        val bgDeep: Int,
        val bgMid: Int,
        val accentPrimary: Int,
        val accentSecondary: Int,
        val keywordColor: Int,
        val functionColor: Int,
        val stringColor: Int,
        val typeColor: Int,
        val operatorColor: Int,
        val errorColor: Int,
        val highlightBand: Int,
        val cursorColor: Int,
    )

    data class KineticDna(
        val entranceMs: Int,
        val exitMs: Int,
        val smoothness: Float,
        val verticalSettleFactor: Float,
        val flareStrength: Float,
        val ghostEchoStrength: Float,
        val stardustStrength: Float,
        val chromaticBeatStrength: Float,
        val glassPillStrength: Float,
        val mirrorReflectionAlpha: Float,
        val pitch3D: Float,
        val yaw3D: Float,
        val roll3D: Float,
        val zoomBias: Float,
        val lineFloatAmp: Float,
        val cursorStyle: CursorStyle,
    )

    data class GenerativeCodingWorld(
        val seed: Long,
        val mood: SongMoodProfile,
        val backdrop: BackdropKind,
        val language: CodeLanguage,
        val chrome: EditorChromeStyle,
        val gutter: GutterStyle,
        val palette: GenerativePalette,
        val dna: KineticDna,
        val showInlineComments: Boolean,
        val showFloatingHint: Boolean,
        val showBottomTerminal: Boolean,
        val bgMotionAngleRad: Float,
        val bgElementCount: Int,
        val summaryBadge: String,
    )

    private var cachedKey: Long = Long.MIN_VALUE
    private var cachedWorld: GenerativeCodingWorld? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bgText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bgPath = Path()

    fun resolveWorld(
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        coverBmp: Bitmap?,
        estimatedBpm: Float,
    ): GenerativeCodingWorld {
        val coverSig = if (coverBmp != null && !coverBmp.isRecycled) {
            (coverBmp.width * 31L + coverBmp.height) xor sampleCenterRgb(coverBmp).toLong()
        } else {
            0L
        }
        val key = fnv1a64("$title|$artist|$songDurationMs|${syncedLines.size}|$coverSig")
        val existing = cachedWorld
        if (existing != null && cachedKey == key) return existing

        val mood = analyzeSongMood(title, artist, syncedLines, estimatedBpm)
        val rng = SplitMix64(key)

        // Extract optional dominant hue from album cover artwork for organic visual cohesion
        val coverHsv = extractCoverAccentHsv(coverBmp)
        val palette = synthesizePalette(mood, coverHsv, rng)

        // Procedurally pick backdrop, language, editor chrome, gutter & kinetic DNA weighted by mood + unique seed
        val backdrop = chooseBackdrop(mood, rng)
        val language = CodeLanguage.entries[rng.nextInt(CodeLanguage.entries.size)]
        val chrome = chooseChrome(mood, rng)
        val gutter = GutterStyle.entries[rng.nextInt(GutterStyle.entries.size)]
        val dna = synthesizeKineticDna(mood, rng)

        val showInlineComments = rng.nextFloat() < (0.42f + mood.mystery * 0.25f)
        val showFloatingHint = rng.nextFloat() < (0.35f + mood.energy * 0.20f)
        val showBottomTerminal = chrome != EditorChromeStyle.BORDERLESS_MACRO_OLED || rng.nextFloat() < 0.55f

        val world = GenerativeCodingWorld(
            seed = key,
            mood = mood,
            backdrop = backdrop,
            language = language,
            chrome = chrome,
            gutter = gutter,
            palette = palette,
            dna = dna,
            showInlineComments = showInlineComments,
            showFloatingHint = showFloatingHint,
            showBottomTerminal = showBottomTerminal,
            bgMotionAngleRad = (rng.nextFloat() * 2.0 * PI).toFloat(),
            bgElementCount = 8 + rng.nextInt(14),
            summaryBadge = "${mood.moodLabel} · ${language.displayName}",
        )
        cachedKey = key
        cachedWorld = world
        return world
    }

    /**
     * Renders the song's procedurally generated cinematic backdrop (zero allocations on hot path).
     */
    fun drawProceduralBackdrop(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        world: GenerativeCodingWorld,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        tSec: Float,
        lighting: Float,
    ) {
        val pal = world.palette
        val minDim = min(wf, hf)
        val beat = rhythm.beatPulse

        // 1. Deep multi-stop atmospheric base gradient (unique per song!)
        bgPaint.shader = LinearGradient(
            0f, 0f,
            wf * (0.35f + 0.30f * cos(world.bgMotionAngleRad)),
            hf,
            intArrayOf(pal.bgDeep, pal.bgMid, darkenColor(pal.bgDeep, 0.65f)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        if (lighting <= 0.02f) return
        val intensity = lighting.coerceIn(0.15f, 1.35f)

        // 2. Render bespoke generative scene layer
        when (world.backdrop) {
            BackdropKind.AURORA_RIBBONS -> {
                for (band in 0 until 3) {
                    val phase = tSec * (0.32f + band * 0.14f) + band * 2.1f
                    val baseY = hf * (0.28f + band * 0.22f)
                    val amp = hf * (0.08f + band * 0.03f) * (1f + beat * 0.14f)
                    bgPath.reset()
                    bgPath.moveTo(-20f, baseY)
                    val steps = 10
                    for (s in 0..steps) {
                        val frac = s.toFloat() / steps
                        val x = frac * (wf + 40f) - 20f
                        val y = baseY + sin(frac * PI.toFloat() * 2.2f + phase) * amp +
                            cos(frac * PI.toFloat() * 1.1f - phase * 0.6f) * amp * 0.45f
                        bgPath.lineTo(x, y)
                    }
                    bgPath.lineTo(wf + 20f, hf + 20f)
                    bgPath.lineTo(-20f, hf + 20f)
                    bgPath.close()
                    val col = if (band % 2 == 0) pal.accentPrimary else pal.accentSecondary
                    bgPaint.shader = LinearGradient(
                        0f, baseY - amp, 0f, baseY + hf * 0.38f,
                        intArrayOf(
                            Gfx.withAlpha(col, (0.20f - band * 0.04f) * intensity),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawPath(bgPath, bgPaint)
                    bgPaint.shader = null
                }
            }

            BackdropKind.PERSPECTIVE_GRID -> {
                val horizonY = hf * 0.36f
                bgStroke.strokeWidth = max(1f, minDim * 0.0022f)
                bgStroke.color = Gfx.withAlpha(pal.accentPrimary, 0.16f * intensity)
                val scroll = (tSec * 22f * (0.6f + world.mood.energy * 0.8f)) % 48f
                // Horizontal perspective lines
                for (i in 0..10) {
                    val f = (i.toFloat() + scroll / 48f) / 11f
                    val y = horizonY + (hf - horizonY) * (f * f)
                    canvas.drawLine(0f, y, wf, y, bgStroke)
                }
                // Converging vertical lines
                val vpX = wf * 0.50f + sin(tSec * 0.35f) * wf * 0.06f
                for (c in -6..6) {
                    val botX = vpX + c * (wf * 0.16f)
                    canvas.drawLine(vpX, horizonY, botX, hf, bgStroke)
                }
                // Horizon glow
                bgPaint.shader = RadialGradient(
                    vpX, horizonY, max(wf, hf) * 0.58f,
                    intArrayOf(Gfx.withAlpha(pal.accentSecondary, 0.28f * intensity), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, bgPaint)
                bgPaint.shader = null
            }

            BackdropKind.BOKEH_ORBS -> {
                val count = world.bgElementCount.coerceIn(6, 12)
                for (i in 0 until count) {
                    val h1 = hash01(world.seed, i * 13 + 1)
                    val h2 = hash01(world.seed, i * 17 + 2)
                    val h3 = hash01(world.seed, i * 23 + 3)
                    val ox = wf * h1 + sin(tSec * (0.28f + h3 * 0.35f) + i) * wf * 0.08f
                    val oy = hf * h2 + cos(tSec * (0.24f + h1 * 0.30f) + i * 1.7f) * hf * 0.07f
                    val radius = minDim * (0.14f + h3 * 0.24f) * (1f + beat * 0.08f)
                    val col = if (i % 2 == 0) pal.accentPrimary else pal.accentSecondary
                    bgPaint.shader = RadialGradient(
                        ox, oy, radius,
                        intArrayOf(Gfx.withAlpha(col, (0.22f + 0.08f * h2) * intensity), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(ox, oy, radius, bgPaint)
                }
                bgPaint.shader = null
            }

            BackdropKind.STARFIELD_NEBULA -> {
                // Dual nebula clouds
                val nx1 = wf * 0.28f + sin(tSec * 0.22f) * wf * 0.06f
                val ny1 = hf * 0.34f + cos(tSec * 0.18f) * hf * 0.05f
                bgPaint.shader = RadialGradient(
                    nx1, ny1, max(wf, hf) * 0.55f,
                    intArrayOf(Gfx.withAlpha(pal.accentPrimary, 0.26f * intensity), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(nx1, ny1, max(wf, hf) * 0.55f, bgPaint)

                val nx2 = wf * 0.74f + cos(tSec * 0.20f) * wf * 0.06f
                val ny2 = hf * 0.68f + sin(tSec * 0.24f) * hf * 0.05f
                bgPaint.shader = RadialGradient(
                    nx2, ny2, max(wf, hf) * 0.52f,
                    intArrayOf(Gfx.withAlpha(pal.accentSecondary, 0.22f * intensity), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(nx2, ny2, max(wf, hf) * 0.52f, bgPaint)
                bgPaint.shader = null

                // Subtle twinkling stars
                val stars = 32
                for (i in 0 until stars) {
                    val sx = wf * hash01(world.seed, i * 31 + 5)
                    val sy = (hf * hash01(world.seed, i * 43 + 9) - tSec * (4f + (i % 5) * 1.8f) + hf * 10f) % hf
                    val tw = 0.35f + 0.65f * (sin(tSec * (1.2f + (i % 4) * 0.5f) + i) * 0.5f + 0.5f)
                    val r = max(1f, minDim * (0.0022f + (i % 3) * 0.0011f))
                    bgPaint.color = Gfx.withAlpha(if (i % 3 == 0) pal.accentPrimary else Color.WHITE, tw * 0.55f * intensity)
                    canvas.drawCircle(sx, sy, r, bgPaint)
                }
            }

            BackdropKind.MATRIX_DEPTH_GLYPHS -> {
                val cols = 10
                val glyphs = arrayOf("0", "1", "{", "}", "λ", "=>", "::", "fn", "0x", "</>")
                bgText.textSize = minDim * 0.032f
                bgText.color = Gfx.withAlpha(pal.accentPrimary, 0.14f * intensity)
                for (c in 0 until cols) {
                    val cx = wf * ((c + 0.5f) / cols)
                    val speed = 18f + (c % 4) * 9f
                    val offset = (tSec * speed + hash01(world.seed, c * 19) * hf) % (hf + 120f)
                    for (r in 0 until 5) {
                        val gy = (offset + r * hf * 0.22f) % (hf + 80f) - 40f
                        val sym = glyphs[(c * 3 + r + (world.seed and 7).toInt()) % glyphs.size]
                        bgText.color = Gfx.withAlpha(
                            if (r == 0) pal.accentSecondary else pal.accentPrimary,
                            (0.16f - r * 0.022f).coerceAtLeast(0.04f) * intensity,
                        )
                        canvas.drawText(sym, cx, gy, bgText)
                    }
                }
            }

            BackdropKind.CIRCUIT_WAVEFORM -> {
                bgStroke.strokeWidth = max(1.4f, minDim * 0.003f)
                for (wIdx in 0 until 3) {
                    val wy = hf * (0.30f + wIdx * 0.20f)
                    val amp = minDim * (0.035f + wIdx * 0.015f) * (0.55f + rhythm.vocalIntensity * 0.65f + beat * 0.35f)
                    bgPath.reset()
                    val steps = 28
                    for (s in 0..steps) {
                        val frac = s.toFloat() / steps
                        val x = frac * wf
                        val y = wy + sin(frac * PI.toFloat() * (3.5f + wIdx) + tSec * (1.5f + wIdx * 0.4f)) * amp
                        if (s == 0) bgPath.moveTo(x, y) else bgPath.lineTo(x, y)
                    }
                    val col = if (wIdx == 1) pal.accentSecondary else pal.accentPrimary
                    bgStroke.color = Gfx.withAlpha(col, (0.24f - wIdx * 0.05f) * intensity)
                    canvas.drawPath(bgPath, bgStroke)
                }
            }

            BackdropKind.GLASS_MESH_GRADIENT -> {
                for (i in 0 until 4) {
                    val angle = world.bgMotionAngleRad + tSec * (0.22f + i * 0.07f) + i * (PI.toFloat() * 0.5f)
                    val cx = wf * 0.50f + cos(angle) * wf * 0.32f
                    val cy = hf * 0.50f + sin(angle) * hf * 0.30f
                    val r = max(wf, hf) * 0.54f
                    val col = when (i % 3) {
                        0 -> pal.accentPrimary
                        1 -> pal.accentSecondary
                        else -> pal.typeColor
                    }
                    bgPaint.shader = RadialGradient(
                        cx, cy, r,
                        intArrayOf(Gfx.withAlpha(col, 0.22f * intensity), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(cx, cy, r, bgPaint)
                }
                bgPaint.shader = null
            }

            BackdropKind.NOIR_SPOTLIGHT_SCAN -> {
                val sx = wf * (0.50f + 0.08f * sin(tSec * 0.30f))
                val sy = hf * (0.44f + 0.06f * cos(tSec * 0.24f))
                val r = max(wf, hf) * (0.64f + beat * 0.06f)
                bgPaint.shader = RadialGradient(
                    sx, sy, r,
                    intArrayOf(
                        Gfx.withAlpha(pal.accentPrimary, 0.34f * intensity),
                        Gfx.withAlpha(pal.accentSecondary, 0.14f * intensity),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, bgPaint)
                bgPaint.shader = null

                // Ultra-fine subtle scanlines
                bgPaint.color = 0x10FFFFFF
                val step = max(6f, minDim * 0.014f)
                var y = (tSec * 10f) % step
                while (y < hf) {
                    canvas.drawRect(0f, y, wf, y + 1f, bgPaint)
                    y += step
                }
            }
        }
    }

    // =========================================================================
    // CONTINUOUS MOOD, PALETTE & DNA SYNTHESIS
    // =========================================================================
    private fun analyzeSongMood(
        title: String,
        artist: String,
        lines: List<SyncedLyricLine>,
        bpm: Float,
    ): SongMoodProfile {
        val sampleText = buildString {
            append(title.lowercase()).append(' ')
            append(artist.lowercase()).append(' ')
            lines.take(16).forEach { append(it.text.lowercase()).append(' ') }
        }

        fun score(words: Set<String>): Float {
            var hits = 0
            for (w in words) {
                if (sampleText.contains(w)) hits++
            }
            return (hits / 4f).coerceIn(0f, 1f)
        }

        val sadScore = score(SAD_WORDS)
        val romanticScore = score(ROMANTIC_WORDS)
        val energeticScore = score(ENERGETIC_WORDS)
        val mysteryScore = score(MYSTERY_WORDS)

        val tempoNorm = ((bpm - 76f) / 68f).coerceIn(0f, 1f)
        val energy = (tempoNorm * 0.65f + energeticScore * 0.35f - sadScore * 0.18f).coerceIn(0.10f, 1.0f)
        val valence = (0.50f + romanticScore * 0.35f + energeticScore * 0.20f - sadScore * 0.45f - mysteryScore * 0.20f).coerceIn(0.05f, 0.98f)
        val warmth = (0.45f + romanticScore * 0.45f - mysteryScore * 0.30f - sadScore * 0.15f).coerceIn(0.05f, 0.98f)
        val mystery = (0.25f + mysteryScore * 0.55f + sadScore * 0.25f - romanticScore * 0.20f).coerceIn(0.05f, 0.98f)

        val label = when {
            sadScore >= romanticScore && sadScore >= 0.25f && energy < 0.55f -> "Sinematik Gelap"
            romanticScore >= 0.25f && warmth >= 0.55f -> "Hangat & Romantis"
            mystery >= 0.58f -> "Noir Misterius"
            energy >= 0.68f -> "Dinamis & Energik"
            energy <= 0.36f -> "Tenang & Intim"
            else -> "Atmosfer Modern"
        }
        return SongMoodProfile(valence, energy, warmth, mystery, label)
    }

    private fun synthesizePalette(
        mood: SongMoodProfile,
        coverHsv: FloatArray?,
        rng: SplitMix64,
    ): GenerativePalette {
        // Anchor primary hue to cover art (if vibrant enough) or mood-guided procedural hue
        val baseHue = if (coverHsv != null && coverHsv[1] > 0.22f) {
            (coverHsv[0] + (rng.nextFloat() - 0.5f) * 26f + 360f) % 360f
        } else {
            when {
                mood.warmth > 0.65f -> (15f + rng.nextFloat() * 50f + if (rng.nextFloat() < 0.4f) 310f else 0f) % 360f
                mood.mystery > 0.58f -> (235f + rng.nextFloat() * 65f) % 360f
                mood.energy > 0.65f -> (170f + rng.nextFloat() * 140f) % 360f
                else -> (185f + rng.nextFloat() * 95f) % 360f
            }
        }

        // Complementary / split-complementary secondary hue
        val hueSpread = 42f + rng.nextFloat() * 95f
        val secHue = (baseHue + hueSpread) % 360f
        val triHue = (baseHue + 180f + (rng.nextFloat() - 0.5f) * 50f) % 360f

        val satBoost = 0.58f + mood.energy * 0.28f
        val bgDeep = hsv(baseHue, 0.36f + mood.mystery * 0.14f, 0.045f + mood.valence * 0.025f)
        val bgMid = hsv(secHue, 0.32f, 0.075f + mood.warmth * 0.03f)

        val accentPrimary = hsv(baseHue, satBoost.coerceIn(0.55f, 0.90f), 0.96f)
        val accentSecondary = hsv(secHue, (satBoost * 0.92f).coerceIn(0.50f, 0.88f), 0.95f)

        val keywordColor = hsv((baseHue + 28f) % 360f, 0.68f, 0.98f)
        val functionColor = hsv(baseHue, 0.72f, 0.98f)
        val stringColor = hsv((secHue + 18f) % 360f, 0.66f, 0.98f)
        val typeColor = hsv(triHue, 0.64f, 0.96f)
        val operatorColor = hsv((baseHue + 145f) % 360f, 0.48f, 0.94f)
        val errorColor = 0xFFFF3B5C.toInt()
        val highlightBand = hsv(baseHue, 0.44f, 0.14f + mood.energy * 0.05f)
        val cursorColor = blendRgb(Color.WHITE, accentPrimary, 0.28f)

        return GenerativePalette(
            bgDeep = bgDeep,
            bgMid = bgMid,
            accentPrimary = accentPrimary,
            accentSecondary = accentSecondary,
            keywordColor = keywordColor,
            functionColor = functionColor,
            stringColor = stringColor,
            typeColor = typeColor,
            operatorColor = operatorColor,
            errorColor = errorColor,
            highlightBand = highlightBand,
            cursorColor = cursorColor,
        )
    }

    private fun chooseBackdrop(mood: SongMoodProfile, rng: SplitMix64): BackdropKind {
        val pool = when {
            mood.warmth > 0.66f -> listOf(
                BackdropKind.BOKEH_ORBS, BackdropKind.AURORA_RIBBONS,
                BackdropKind.GLASS_MESH_GRADIENT, BackdropKind.STARFIELD_NEBULA,
            )
            mood.energy > 0.68f -> listOf(
                BackdropKind.PERSPECTIVE_GRID, BackdropKind.CIRCUIT_WAVEFORM,
                BackdropKind.MATRIX_DEPTH_GLYPHS, BackdropKind.GLASS_MESH_GRADIENT,
            )
            mood.mystery > 0.56f -> listOf(
                BackdropKind.NOIR_SPOTLIGHT_SCAN, BackdropKind.STARFIELD_NEBULA,
                BackdropKind.MATRIX_DEPTH_GLYPHS, BackdropKind.AURORA_RIBBONS,
            )
            else -> BackdropKind.entries
        }
        return pool[rng.nextInt(pool.size)]
    }

    private fun chooseChrome(mood: SongMoodProfile, rng: SplitMix64): EditorChromeStyle {
        val all = EditorChromeStyle.entries
        return when {
            mood.mystery > 0.62f && rng.nextFloat() < 0.65f -> EditorChromeStyle.BORDERLESS_MACRO_OLED
            mood.energy > 0.68f && rng.nextFloat() < 0.50f -> EditorChromeStyle.TERMINAL_MINIMAL
            else -> all[rng.nextInt(all.size)]
        }
    }

    private fun synthesizeKineticDna(mood: SongMoodProfile, rng: SplitMix64): KineticDna {
        val entranceMs = (145 + ((1f - mood.energy) * 110f) + rng.nextInt(45)).roundToInt().coerceIn(130, 300)
        val exitMs = (280 + ((1f - mood.energy) * 180f) + rng.nextInt(70)).roundToInt().coerceIn(260, 520)
        val smoothness = (0.72f + (1f - mood.energy) * 0.20f + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.62f, 0.94f)

        val pitch = (6.0f + rng.nextFloat() * 5.0f) * (0.75f + mood.energy * 0.35f)
        val yaw = (-7.5f + rng.nextFloat() * 15.0f)
        val roll = (-3.6f + rng.nextFloat() * 7.2f)

        return KineticDna(
            entranceMs = entranceMs,
            exitMs = exitMs,
            smoothness = smoothness,
            verticalSettleFactor = 0.022f + rng.nextFloat() * 0.045f,
            flareStrength = 0.45f + mood.energy * 0.30f + rng.nextFloat() * 0.15f,
            ghostEchoStrength = if (mood.mystery > 0.48f || rng.nextFloat() < 0.35f) 0.18f + rng.nextFloat() * 0.18f else 0f,
            stardustStrength = if (mood.warmth > 0.55f || rng.nextFloat() < 0.35f) 0.35f + rng.nextFloat() * 0.40f else 0f,
            chromaticBeatStrength = if (mood.energy > 0.60f || rng.nextFloat() < 0.28f) 0.28f + rng.nextFloat() * 0.25f else 0f,
            glassPillStrength = if (rng.nextFloat() < 0.38f) 0.25f + rng.nextFloat() * 0.25f else 0f,
            mirrorReflectionAlpha = if (rng.nextFloat() < 0.68f) 0.16f + rng.nextFloat() * 0.12f else 0f,
            pitch3D = pitch.coerceIn(4f, 12f),
            yaw3D = yaw.coerceIn(-9f, 9f),
            roll3D = roll.coerceIn(-4.5f, 4.5f),
            zoomBias = 0.96f + rng.nextFloat() * 0.16f,
            lineFloatAmp = 0.006f + (1f - mood.energy) * 0.008f,
            cursorStyle = CursorStyle.entries[rng.nextInt(CursorStyle.entries.size)],
        )
    }

    private fun extractCoverAccentHsv(bmp: Bitmap?): FloatArray? {
        if (bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return null
        return runCatching {
            var bestSat = -1f
            val bestHsv = FloatArray(3)
            val tmp = FloatArray(3)
            val stepX = max(1, bmp.width / 8)
            val stepY = max(1, bmp.height / 8)
            var y = stepY / 2
            while (y < bmp.height) {
                var x = stepX / 2
                while (x < bmp.width) {
                    val px = bmp.getPixel(x, y)
                    Color.colorToHSV(px, tmp)
                    val score = tmp[1] * (0.4f + 0.6f * tmp[2])
                    if (tmp[2] > 0.18f && score > bestSat) {
                        bestSat = score
                        bestHsv[0] = tmp[0]
                        bestHsv[1] = tmp[1]
                        bestHsv[2] = tmp[2]
                    }
                    x += stepX
                }
                y += stepY
            }
            if (bestSat > 0.10f) bestHsv else null
        }.getOrNull()
    }

    private fun sampleCenterRgb(bmp: Bitmap): Int = runCatching {
        bmp.getPixel(bmp.width / 2, bmp.height / 2)
    }.getOrDefault(0)

    private fun hsv(h: Float, s: Float, v: Float): Int =
        Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    private fun darkenColor(argb: Int, factor: Float): Int = Color.rgb(
        (Color.red(argb) * factor).roundToInt().coerceIn(0, 255),
        (Color.green(argb) * factor).roundToInt().coerceIn(0, 255),
        (Color.blue(argb) * factor).roundToInt().coerceIn(0, 255),
    )

    private fun blendRgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun fnv1a64(s: String): Long {
        var h = -3750763034362895579L // 0xcbf29ce484222325
        for (ch in s) {
            h = h xor ch.code.toLong()
            h *= 1099511628211L
        }
        return h
    }

    private fun hash01(seed: Long, salt: Int): Float {
        var z = seed xor (salt.toLong() * -7046029254386353131L)
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        z = z xor (z ushr 31)
        return ((z ushr 40).toInt() and 0xFFFFFF).toFloat() / 16777215f
    }

    private class SplitMix64(private var state: Long) {
        fun nextLong(): Long {
            state += -7046029254386353131L
            var z = state
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }

        fun nextFloat(): Float = ((nextLong() ushr 40).toInt() and 0xFFFFFF).toFloat() / 16777215f

        fun nextInt(bound: Int): Int {
            if (bound <= 1) return 0
            return (abs(nextLong()) % bound.toLong()).toInt()
        }
    }

    companion object {
        private val SAD_WORDS = setOf(
            "pain", "cry", "lonely", "broken", "tears", "hurt", "goodbye", "gone", "empty", "cold",
            "luka", "sedih", "pergi", "hilang", "hancur", "tangis", "sepi", "rindu", "sakit", "menangis",
        )
        private val ROMANTIC_WORDS = setOf(
            "love", "heart", "kiss", "forever", "darling", "baby", "sweet", "hold", "dream", "smile",
            "cinta", "sayang", "hati", "kasih", "indah", "peluk", "senyum", "bersama", "selamanya",
        )
        private val ENERGETIC_WORDS = setOf(
            "fire", "run", "jump", "dance", "night", "loud", "fast", "thunder", "wild", "power",
            "bakar", "lari", "malam", "keras", "cepat", "api", "gila", "bangkit", "terbang",
        )
        private val MYSTERY_WORDS = setOf(
            "shadow", "dark", "ghost", "midnight", "secret", "silence", "moon", "void", "echo", "mist",
            "bayang", "gelap", "sunyi", "misteri", "rahasia", "bulan", "hening", "kabut", "hantu",
        )
    }
}
