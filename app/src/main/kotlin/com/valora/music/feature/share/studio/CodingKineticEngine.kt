package com.valora.music.feature.share.studio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Native Kotlin port of `lyrics-to-code-music-video` (`scripts/autocode.js` + `engine/editor.js`
 * + 10-shot 60Hz Spring Camera).
 *
 * Key architecture guarantees:
 * 1. Script & lyric-to-code generation is cached independently of Theme colors so switching themes
 *    is instant and never re-analyzes the song or shifts word timestamps.
 * 2. Uses `CodingLyricsValidator` for audio-to-lyrics precision (overlap repair, deduplication,
 *    syllable-weighted fallback, and per-word manual offsets).
 * 3. Generates authentic JS/TS code with `import { topWord } from "./secondWord";`, multi-line
 *    wrapping for long phrases, dot-chaining, real song-vocabulary autocomplete (`◆`), error
 *    squiggles, inlay pills, hover hints, code-lens, and `export default ...; // ♥`.
 * 4. Pre-bakes a 60Hz critically-damped spring-damper across all 10 cinematic shots so any frame
 *    timestamp interpolates in O(1) with zero snaps or teleports.
 */
internal class CodingKineticEngine {

    enum class SynKind { KW, VAR, FN, PROP, STR, NUM, OP, P, BRACE, CM, TYPE, BOOL, WS }

    enum class CameraShot { FOLLOW, CLOSE, WIDE, PUSH, PULL, DUTCH, ORBIT, TOP, LOW, FLAT }

    data class CodeToken(
        val text: String,
        val kind: SynKind,
        val startCol: Int,
        val endCol: Int,
    )

    data class TimedWord(
        val rawWord: String,
        val codeText: String,
        val startCol: Int,
        val endCol: Int,
        val startSec: Float,
        val endSec: Float,
        val kind: SynKind,
    )

    data class InlayBadge(
        val text: String,
        val isError: Boolean = false,
    )

    data class HoverHint(
        val title: String,
        val detail: String,
        val anchorCol: Int,
    )

    data class CodeLine(
        val lineIndex: Int,
        val indent: Int,
        val fullText: String,
        val tokens: List<CodeToken>,
        val words: List<TimedWord>,
        val startSec: Float,
        val endSec: Float,
        val shot: CameraShot,
        val side: Float,
        val section: SongSection,
        val isComment: Boolean = false,
        val isOutro: Boolean = false,
        val inlay: InlayBadge? = null,
        val squiggleRange: IntRange? = null,
        val codeLens: String? = null,
        val hoverHint: HoverHint? = null,
        val fxBurst: Boolean = false,
        val cut: Boolean = false,
    )

    data class CodeScript(
        val fileName: String,
        val tabNames: List<String>,
        val breadcrumb: List<String>,
        val vocabulary: List<String>,
        val validationReport: CodingLyricsValidator.ValidationReport,
        val lines: List<CodeLine>,
        val totalDurationSec: Float,
        val scriptHash: Int,
    )

    data class AutocompletePopup(
        val anchorCol: Int,
        val items: List<String>,
        val typedPrefixLen: Int,
        val selectedIndex: Int,
        val alpha: Float,
        val scale: Float,
    )

    data class CameraState(
        val focusCol: Float,
        val focusLine: Float,
        val zoom: Float,
        val rxDeg: Float,
        val ryDeg: Float,
        val rzDeg: Float,
        val shakeX: Float,
        val shakeY: Float,
        val shot: CameraShot,
    )

    data class FrameSnapshot(
        val script: CodeScript,
        val tSec: Float,
        val activeLineIdx: Int,
        val activeWordIdx: Int,
        val visibleCharsPerLine: IntArray,
        val caretCol: Float,
        val caretLine: Int,
        val caretVisible: Boolean,
        val activeWordColStart: Int,
        val activeWordColEnd: Int,
        val activeWordPopProgress: Float,
        val popup: AutocompletePopup?,
        val camera: CameraState,
    )

    private data class SpringCameraTrack(
        val key: Int,
        val fps: Int,
        val sampleCount: Int,
        val focusCol: FloatArray,
        val focusLine: FloatArray,
        val zoom: FloatArray,
        val rx: FloatArray,
        val ry: FloatArray,
        val rz: FloatArray,
    )

    private data class RawWord(
        val text: String,
        val startSec: Float,
        val endSec: Float,
    )

    private val jsReserved = setOf(
        "const", "let", "var", "function", "return", "if", "else", "for", "while", "do",
        "switch", "case", "break", "continue", "default", "export", "import", "from", "as",
        "class", "new", "this", "super", "try", "catch", "finally", "throw", "async", "await",
        "true", "false", "null", "undefined", "void", "typeof", "in", "of", "delete", "yield",
    )

    private var cachedScriptKey = 0
    private var cachedScript: CodeScript? = null
    private var cachedSpringTrack: SpringCameraTrack? = null
    private var visibleCharsBuf = IntArray(0)

    /**
     * Builds (or returns cached) CodeScript. Independent of theme colors so changing themes is instant.
     */
    fun getOrBuildScript(
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        rhythmAnalyzer: CodingRhythmAnalyzer,
        lyricOffsetMs: Long,
        typingSpeed: Float,
        wordOffsetsMs: Map<String, Long> = emptyMap(),
    ): CodeScript {
        var h = 17
        h = 31 * h + title.hashCode()
        h = 31 * h + artist.hashCode()
        h = 31 * h + (songDurationMs / 250L).toInt()
        h = 31 * h + (lyricOffsetMs / 10L).toInt()
        h = 31 * h + (typingSpeed * 100f).toInt()
        h = 31 * h + wordOffsetsMs.hashCode()
        for (l in syncedLines) {
            h = 31 * h + l.startMs.toInt()
            h = 31 * h + l.endMs.toInt()
            h = 31 * h + l.text.hashCode()
            h = 31 * h + l.words.size
        }
        cachedScript?.let { if (cachedScriptKey == h) return it }

        val built = buildScript(
            title, artist, songDurationMs, syncedLines, rhythmAnalyzer,
            lyricOffsetMs, typingSpeed, wordOffsetsMs, h,
        )
        cachedScriptKey = h
        cachedScript = built
        return built
    }

    fun snapshot(
        script: CodeScript,
        tSec: Float,
        theme: CodingThemeSpec,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        coding: TypographyCodingConfig,
    ): FrameSnapshot {
        val lines = script.lines
        val n = lines.size
        if (visibleCharsBuf.size != n) visibleCharsBuf = IntArray(n)

        var activeIdx = 0
        for (i in 0 until n) {
            if (tSec >= lines[i].startSec - 0.03f) {
                activeIdx = i
            } else {
                break
            }
        }

        val speed = coding.typingSpeed.coerceIn(0.5f, 2.0f)
        val cps = (theme.cps * speed).coerceAtLeast(10f)
        val wordFill = theme.wordFill.coerceIn(0.45f, 0.98f)

        var activeWordIdx = -1
        var activeWordStart = -1
        var activeWordEnd = -1
        var activeWordPop = 0f
        var caretCol = 0f

        for (i in 0 until n) {
            val line = lines[i]
            val fullLen = line.fullText.length
            when {
                i < activeIdx -> visibleCharsBuf[i] = fullLen
                i > activeIdx -> visibleCharsBuf[i] = 0
                else -> {
                    if (line.words.isEmpty()) {
                        val elapsed = (tSec - line.startSec).coerceAtLeast(0f)
                        val dur = (line.endSec - line.startSec).coerceAtLeast(0.25f)
                        val frac = (elapsed / (dur * 0.85f)).coerceIn(0f, 1f)
                        val vis = (frac * fullLen).toInt().coerceIn(0, fullLen)
                        visibleCharsBuf[i] = vis
                        caretCol = vis.toFloat()
                    } else {
                        var vis = 0
                        for (wi in line.words.indices) {
                            val w = line.words[wi]
                            if (tSec < w.startSec) {
                                // Type syntax glue (`const `, `=`, `.`, `(`, `, `) rapidly at `cps` right before the word starts
                                val prevEndCol = if (wi == 0) 0 else line.words[wi - 1].endCol
                                val glueLen = (w.startCol - prevEndCol).coerceAtLeast(0)
                                val glueDur = (glueLen / (cps * 1.15f)).coerceIn(0.04f, 0.24f)
                                val glueStart = w.startSec - glueDur
                                if (tSec >= glueStart && glueLen > 0) {
                                    val gFrac = ((tSec - glueStart) / glueDur).coerceIn(0f, 1f)
                                    vis = prevEndCol + (gFrac * glueLen).toInt()
                                } else {
                                    vis = prevEndCol
                                }
                                break
                            }
                            val wDur = (w.endSec - w.startSec).coerceAtLeast(0.08f)
                            val typeDur = min(wDur * wordFill, (w.codeText.length / cps).coerceAtLeast(0.055f))
                            val elapsed = (tSec - w.startSec).coerceAtLeast(0f)
                            if (elapsed >= typeDur) {
                                vis = w.endCol
                                activeWordIdx = wi
                                activeWordStart = w.startCol
                                activeWordEnd = w.endCol
                                activeWordPop = (elapsed / theme.popTimeSec.coerceAtLeast(0.08f)).coerceIn(0f, 1f)
                            } else {
                                val frac = (elapsed / typeDur).coerceIn(0f, 1f)
                                val chars = max(1, (frac * w.codeText.length).toInt())
                                vis = (w.startCol + chars).coerceAtMost(w.endCol)
                                activeWordIdx = wi
                                activeWordStart = w.startCol
                                activeWordEnd = w.endCol
                                activeWordPop = (elapsed / theme.popTimeSec.coerceAtLeast(0.08f)).coerceIn(0f, 1f)
                                break
                            }
                        }
                        val lastW = line.words.last()
                        if (tSec >= lastW.endSec - 0.03f) {
                            val tailElapsed = (tSec - (lastW.endSec - 0.03f)).coerceAtLeast(0f)
                            val tailChars = (tailElapsed * cps * 1.4f).toInt()
                            vis = (lastW.endCol + tailChars).coerceAtMost(fullLen)
                        }
                        visibleCharsBuf[i] = vis.coerceIn(0, fullLen)
                        caretCol = visibleCharsBuf[i].toFloat()
                    }
                }
            }
        }

        val activeLine = lines.getOrNull(activeIdx)
        val caretVisible = activeLine != null && (
            tSec < activeLine.endSec + 0.12f || ((tSec * 2.1f).toInt() % 2 == 0)
            )

        // Faithful real song-vocabulary autocomplete popup (`engine/editor.js` lines 124-152)
        val popup = buildAutocomplete(
            script = script,
            line = activeLine,
            activeWordIdx = activeWordIdx,
            visChars = visibleCharsBuf.getOrElse(activeIdx) { 0 },
            tSec = tSec,
        )

        val camera = sampleCamera(script, activeLine, tSec, theme, rhythm, coding)

        return FrameSnapshot(
            script = script,
            tSec = tSec,
            activeLineIdx = activeIdx,
            activeWordIdx = activeWordIdx,
            visibleCharsPerLine = visibleCharsBuf,
            caretCol = caretCol,
            caretLine = activeIdx,
            caretVisible = caretVisible,
            activeWordColStart = activeWordStart,
            activeWordColEnd = activeWordEnd,
            activeWordPopProgress = activeWordPop,
            popup = popup,
            camera = camera,
        )
    }

    /**
     * Faithful port of `engine/editor.js` song-vocabulary autocomplete:
     * Suggests `[activeWord, realSongWord1, realSongWord2]` prioritizing real words from the song
     * that share the same starting letter, with `backOut` pop-in scale & matched prefix highlighting.
     */
    private fun buildAutocomplete(
        script: CodeScript,
        line: CodeLine?,
        activeWordIdx: Int,
        visChars: Int,
        tSec: Float,
    ): AutocompletePopup? {
        if (line == null || line.isComment || line.isOutro || activeWordIdx !in line.words.indices) return null
        val w = line.words[activeWordIdx]
        if (w.kind == SynKind.STR || w.kind == SynKind.CM || w.codeText.length < 2) return null
        val typedLen = (visChars - w.startCol).coerceAtLeast(0)
        if (typedLen < 1) return null

        val elapsed = tSec - w.startSec
        val wordDur = (w.endSec - w.startSec).coerceAtLeast(0.16f)
        if (elapsed < 0.02f || elapsed > wordDur + 0.14f) return null

        val fadeIn = (elapsed / 0.07f).coerceIn(0f, 1f)
        val fadeOut = ((wordDur + 0.14f - elapsed) / 0.09f).coerceIn(0f, 1f)
        val alpha = min(fadeIn, fadeOut)
        if (alpha <= 0.05f) return null

        val target = w.codeText
        val firstCh = target.first().lowercaseChar()
        val pool = script.vocabulary
        val sameFirst = ArrayList<String>()
        val others = ArrayList<String>()
        for (cand in pool) {
            if (cand.equals(target, ignoreCase = true)) continue
            if (cand.first().lowercaseChar() == firstCh) sameFirst.add(cand) else others.add(cand)
        }
        val source = if (sameFirst.size >= 2) sameFirst else if (sameFirst.isNotEmpty()) sameFirst + others else others
        val picks = LinkedHashSet<String>(3)
        picks.add(target)
        var seed = abs((target.hashCode() * 31) xor (line.lineIndex * 197 + 17))
        var guard = 0
        while (picks.size < 3 && source.isNotEmpty() && guard < 12) {
            val pick = source[seed % source.size]
            picks.add(pick)
            seed = abs(seed * 1103515245 + 12345)
            guard++
        }
        if (picks.size < 3) picks.add("${target}Now")
        if (picks.size < 3) picks.add("${target}True")

        val scProgress = (elapsed / 0.18f).coerceIn(0f, 1f)
        val sc = 0.62f + 0.38f * easePop(scProgress, CodingPopEase.BACK_OUT_STRONG).coerceIn(0f, 1.08f)

        return AutocompletePopup(
            anchorCol = w.startCol,
            items = picks.take(3),
            typedPrefixLen = typedLen.coerceAtMost(target.length),
            selectedIndex = 0,
            alpha = alpha,
            scale = sc,
        )
    }

    private fun sampleCamera(
        script: CodeScript,
        activeLine: CodeLine?,
        tSec: Float,
        theme: CodingThemeSpec,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        coding: TypographyCodingConfig,
    ): CameraState {
        val track = ensureSpringTrack(script, theme, coding)
        val fIdx = (tSec * track.fps).coerceIn(0f, (track.sampleCount - 1).toFloat())
        val i0 = floor(fIdx).toInt().coerceIn(0, track.sampleCount - 1)
        val i1 = (i0 + 1).coerceAtMost(track.sampleCount - 1)
        val frac = fIdx - i0

        fun lerp(arr: FloatArray): Float = arr[i0] + (arr[i1] - arr[i0]) * frac

        val baseFocusCol = lerp(track.focusCol)
        val baseFocusLine = lerp(track.focusLine)
        val baseZoom = lerp(track.zoom)
        val baseRx = lerp(track.rx)
        val baseRy = lerp(track.ry)
        val baseRz = lerp(track.rz)

        val inten = coding.cameraIntensity
        val beatOn = if (coding.beatSyncEnabled) coding.beatSyncStrength.coerceIn(0f, 1.3f) else 0f
        val secMult = rhythm.sectionEnergyMult

        val punch = (theme.camPunch * rhythm.beatPulse + theme.camDownPunch * rhythm.downbeatPulse) *
            inten.punchMult * beatOn * secMult
        val sway = sin(tSec * 1.15f) * theme.camSway * inten.motionMult * 0.45f +
            rhythm.grooveWave * theme.camSway * inten.motionMult * 0.35f * beatOn

        val shakeAmp = theme.camShake * rhythm.downbeatPulse * inten.motionMult * beatOn * secMult
        val shakeX = if (shakeAmp > 0.05f) sin(tSec * 47.0f) * shakeAmp * 3.5f else 0f
        val shakeY = if (shakeAmp > 0.05f) cos(tSec * 53.0f) * shakeAmp * 3.5f else 0f

        val userRot = coding.cameraRotationDeg.coerceIn(-25f, 25f)
        val zoom = (baseZoom * (1f + punch)).coerceIn(0.68f, 2.40f)

        return CameraState(
            focusCol = baseFocusCol,
            focusLine = baseFocusLine,
            zoom = zoom,
            rxDeg = baseRx + sway * 0.35f,
            ryDeg = baseRy + sway * 0.70f,
            rzDeg = baseRz + sway * 0.25f + userRot,
            shakeX = shakeX,
            shakeY = shakeY,
            shot = activeLine?.shot ?: CameraShot.FOLLOW,
        )
    }

    private fun ensureSpringTrack(
        script: CodeScript,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ): SpringCameraTrack {
        var key = script.scriptHash
        key = 31 * key + (theme.camZoom * 100f).toInt()
        key = 31 * key + (theme.camRx * 10f).toInt()
        key = 31 * key + (theme.camRy * 10f).toInt()
        key = 31 * key + (theme.camRz * 10f).toInt()
        key = 31 * key + coding.cameraIntensity.ordinal
        key = 31 * key + (coding.panelScale * 100f).toInt()
        key = 31 * key + (coding.motionSmoothness * 100f).toInt()

        cachedSpringTrack?.let { if (it.key == key) return it }

        // Fixed-step 120 Hz spring physics simulation from t = 0 (stiffness=28, damping=0.8)
        val fps = 120
        val dt = 1f / fps.toFloat()
        val totalSec = script.totalDurationSec.coerceIn(6f, 600f)
        val count = (totalSec * fps).toInt().coerceIn(240, 72000)

        val outCol = FloatArray(count)
        val outLine = FloatArray(count)
        val outZoom = FloatArray(count)
        val outRx = FloatArray(count)
        val outRy = FloatArray(count)
        val outRz = FloatArray(count)

        val inten = coding.cameraIntensity
        val angleMult = inten.angleMult
        val scaleUser = coding.panelScale.coerceIn(0.75f, 1.25f)
        val smooth = coding.motionSmoothness.coerceIn(0.25f, 1.0f)
        val stiffnessPos = 28f * (0.72f + (1f - smooth) * 0.65f)
        val stiffnessCam = 18f * (0.70f + (1f - smooth) * 0.60f)
        val dampingRatio = 0.80f
        val cPos = 2f * dampingRatio * sqrt(stiffnessPos)
        val cCam = 2f * dampingRatio * sqrt(stiffnessCam)
        var whipDeg = 0f
        var prevIdx = 0

        val lines = script.lines
        val firstLine = lines.firstOrNull()

        // Start wide on frame 0 so the intro glides smoothly into the first lyric line
        var pCol = 9f
        var vCol = 0f
        var pLine = 1.5f
        var vLine = 0f
        var pZoom = (theme.camZoom * 0.74f * scaleUser).coerceIn(0.76f, 1.80f)
        var vZoom = 0f
        var pRx = theme.camRx * 0.50f * angleMult
        var vRx = 0f
        var pRy = theme.camRy * 0.50f * angleMult
        var vRy = 0f
        var pRz = theme.camRz * 0.42f * angleMult
        var vRz = 0f

        var curIdx = 0
        for (s in 0 until count) {
            val t = s * dt
            while (curIdx + 1 < lines.size && t >= lines[curIdx + 1].startSec - 0.03f) {
                curIdx++
            }
            val line = lines.getOrNull(curIdx) ?: firstLine
            val lineChanged = curIdx != prevIdx
            if (lineChanged) {
                // Crisp line-change whip impulse (decays smoothly)
                whipDeg = (line?.side ?: 1f) * theme.camWhip * inten.motionMult * 0.55f
                prevIdx = curIdx
            }
            whipDeg *= exp(-7.5f * dt)
            val lineProgress = if (line != null) {
                val dur = (line.endSec - line.startSec).coerceAtLeast(0.30f)
                ((t - line.startSec) / dur).coerceIn(0f, 1f)
            } else 0f

            val lineLen = line?.fullText?.length?.toFloat() ?: 16f
            val caretEst = if (line == null) 8f else {
                val rawCaret = if (line.words.isEmpty()) {
                    lineProgress * lineLen
                } else {
                    var c = line.words.first().startCol.toFloat()
                    for (w in line.words) {
                        if (t < w.startSec) break
                        val wd = (w.endSec - w.startSec).coerceAtLeast(0.08f)
                        val wf = ((t - w.startSec) / (wd * 0.85f)).coerceIn(0f, 1f)
                        c = w.startCol + wf * w.codeText.length
                    }
                    c
                }
                (rawCaret + theme.camAheadX * 14f).coerceIn(6.5f, max(16f, lineLen))
            }

            val side = line?.side ?: 1f
            val shot = line?.shot ?: CameraShot.FOLLOW
            val baseZ = theme.camZoom * scaleUser
            val bRx = theme.camRx * angleMult
            val bRy = theme.camRy * angleMult * side
            val bRz = theme.camRz * angleMult * side

            val tCol: Float
            val tLine: Float
            val tZoom: Float
            val tRx: Float
            val tRy: Float
            val tRz: Float

            when (shot) {
                CameraShot.FOLLOW -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ
                    tRx = bRx; tRy = bRy; tRz = bRz
                }
                CameraShot.CLOSE -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * 1.18f
                    tRx = bRx * 1.12f; tRy = bRy * 1.10f; tRz = bRz * 0.90f
                }
                CameraShot.WIDE -> {
                    tCol = 13f; tLine = max(2f, curIdx - 1.4f); tZoom = (baseZ * 0.70f).coerceAtLeast(0.80f)
                    tRx = bRx * 0.48f; tRy = bRy * 0.42f; tRz = bRz * 0.32f
                }
                CameraShot.PUSH -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * (0.94f + 0.24f * lineProgress)
                    tRx = bRx * (0.92f + 0.18f * lineProgress); tRy = bRy; tRz = bRz * 0.85f
                }
                CameraShot.PULL -> {
                    tCol = caretEst * (1f - 0.25f * lineProgress) + 12f * (0.25f * lineProgress)
                    tLine = curIdx.toFloat(); tZoom = baseZ * (1.14f - 0.26f * lineProgress)
                    tRx = bRx * (1.08f - 0.24f * lineProgress); tRy = bRy * 0.85f; tRz = bRz * 0.70f
                }
                CameraShot.DUTCH -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * 1.08f
                    tRx = bRx * 1.05f; tRy = bRy * 1.15f; tRz = (bRz + side * 7.5f * angleMult).coerceIn(-16f, 16f)
                }
                CameraShot.ORBIT -> {
                    val phase = sin(t * 0.9f)
                    tCol = 14f + phase * 4f; tLine = curIdx.toFloat(); tZoom = baseZ * 0.88f
                    tRx = bRx * 0.85f + cos(t * 0.7f) * 4f * angleMult
                    tRy = phase * 16f * angleMult; tRz = phase * 4.5f * angleMult
                }
                CameraShot.TOP -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * 0.96f
                    tRx = (bRx + 14f * angleMult).coerceAtMost(36f); tRy = bRy * 0.45f; tRz = bRz * 0.30f
                }
                CameraShot.LOW -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * 1.06f
                    tRx = (bRx - 12f * angleMult).coerceAtLeast(-10f); tRy = bRy * 0.90f; tRz = bRz * 0.80f
                }
                CameraShot.FLAT -> {
                    tCol = caretEst; tLine = curIdx.toFloat(); tZoom = baseZ * 1.02f
                    tRx = 0f; tRy = 0f; tRz = 0f
                }
            }

            if (lineChanged && line?.cut == true) {
                // Instant cinematic drop cut (`cut: true`)
                pCol = tCol; vCol = 0f
                pLine = tLine; vLine = 0f
                pZoom = tZoom; vZoom = 0f
                pRx = tRx; vRx = 0f
                pRy = tRy; vRy = 0f
                pRz = tRz; vRz = 0f
            } else {
                // 120 Hz fixed-step 2nd-order spring integrator (stiffness=28, damping=0.8)
                vCol += (stiffnessPos * (tCol - pCol) - cPos * vCol) * dt; pCol += vCol * dt
                vLine += (stiffnessPos * (tLine - pLine) - cPos * vLine) * dt; pLine += vLine * dt
                vZoom += (stiffnessCam * (tZoom - pZoom) - cCam * vZoom) * dt; pZoom += vZoom * dt
                vRx += (stiffnessCam * (tRx - pRx) - cCam * vRx) * dt; pRx += vRx * dt
                vRy += (stiffnessCam * (tRy - pRy) - cCam * vRy) * dt; pRy += vRy * dt
                vRz += (stiffnessCam * (tRz - pRz) - cCam * vRz) * dt; pRz += vRz * dt
            }

            outCol[s] = pCol.coerceAtLeast(6.5f)
            outLine[s] = pLine
            outZoom[s] = pZoom
            outRx[s] = pRx
            outRy[s] = pRy + whipDeg
            outRz[s] = pRz + whipDeg * 0.25f
        }

        val track = SpringCameraTrack(key, fps, count, outCol, outLine, outZoom, outRx, outRy, outRz)
        cachedSpringTrack = track
        return track
    }

    // -------------------------------------------------------------------------
    // Faithful `scripts/autocode.js` Lyric-to-Code Builder with Multi-Line Wrap
    // -------------------------------------------------------------------------

    private class LineBuilder(private val indentSpaces: Int) {
        val sb = StringBuilder()
        val tokens = ArrayList<CodeToken>()
        val words = ArrayList<TimedWord>()

        init {
            if (indentSpaces > 0) {
                val ws = " ".repeat(indentSpaces)
                tokens.add(CodeToken(ws, SynKind.WS, 0, ws.length))
                sb.append(ws)
            }
        }

        fun syn(text: String, kind: SynKind) {
            if (text.isEmpty()) return
            val s = sb.length
            sb.append(text)
            tokens.add(CodeToken(text, kind, s, sb.length))
        }

        fun word(raw: RawWord, codeText: String, kind: SynKind) {
            val s = sb.length
            sb.append(codeText)
            val e = sb.length
            tokens.add(CodeToken(codeText, kind, s, e))
            words.add(
                TimedWord(
                    rawWord = raw.text,
                    codeText = codeText,
                    startCol = s,
                    endCol = e,
                    startSec = raw.startSec,
                    endSec = raw.endSec,
                    kind = kind,
                )
            )
        }

        fun dotList(
            ws: List<RawWord>,
            toIdent: (String) -> String,
            sep: String = ", ",
            pair: Boolean = true,
            firstKind: SynKind = SynKind.VAR,
        ) {
            var i = 0
            while (i < ws.size) {
                if (i > 0) syn(sep, if (sep.contains('&') || sep.contains('|')) SynKind.OP else SynKind.P)
                if (pair && i + 1 < ws.size && (ws.size - i >= 2)) {
                    word(ws[i], toIdent(ws[i].text), firstKind)
                    syn(".", SynKind.P)
                    word(ws[i + 1], toIdent(ws[i + 1].text), SynKind.PROP)
                    i += 2
                } else {
                    word(ws[i], toIdent(ws[i].text), firstKind)
                    i += 1
                }
            }
        }
    }

    private fun buildScript(
        title: String,
        artist: String,
        songDurationMs: Long,
        syncedLines: List<SyncedLyricLine>,
        rhythmAnalyzer: CodingRhythmAnalyzer,
        lyricOffsetMs: Long,
        typingSpeed: Float,
        wordOffsetsMs: Map<String, Long>,
        scriptHash: Int,
    ): CodeScript {
        val safeTitle = title.ifBlank { "valoraTrack" }
        val safeArtist = artist.ifBlank { "valora" }
        val fileSlug = slugify(safeTitle).ifBlank { "song" }
        val artistSlug = slugify(safeArtist).ifBlank { "valora" }
        val fileName = "$fileSlug.js"
        val tabNames = listOf(fileName, "style.css")
        val breadcrumb = listOf(artistSlug, "src", fileName)

        val effectiveSrc = if (syncedLines.isNotEmpty()) syncedLines else listOf(
            SyncedLyricLine(safeTitle, 1200L, 4600L),
            SyncedLyricLine("by $safeArtist", 4800L, 8200L),
            SyncedLyricLine("playing in valora studio", 8500L, 12500L),
        )

        val validation = CodingLyricsValidator.validate(
            syncedLines = effectiveSrc,
            songDurationMs = songDurationMs,
            globalOffsetMs = lyricOffsetMs,
            wordOffsetsMs = wordOffsetsMs,
        )
        val vocab = validation.vocabulary
        val totalSec = (songDurationMs.coerceAtLeast(15_000L) / 1000f)
        val outLines = ArrayList<CodeLine>()

        // Line 1: `// Title — Artist`
        outLines.add(
            CodeLine(
                lineIndex = 0,
                indent = 0,
                fullText = "// $safeTitle — $safeArtist",
                tokens = listOf(CodeToken("// $safeTitle — $safeArtist", SynKind.CM, 0, "// $safeTitle — $safeArtist".length)),
                words = emptyList(),
                startSec = 0f,
                endSec = 0.25f,
                shot = CameraShot.WIDE,
                side = 1f,
                section = SongSection.INTRO,
                isComment = true,
            )
        )

        // Line 2: `import { topWord } from "./secondWord";` (exact match to 1b223359.mp4 & 23d94c88.mp4!)
        val importSym = vocab.firstOrNull { it.length >= 4 } ?: fileSlug
        val importFrom = vocab.firstOrNull { it.length >= 4 && it != importSym } ?: "hati"
        val ib = LineBuilder(0)
        ib.syn("import ", SynKind.KW)
        ib.syn("{ ", SynKind.BRACE)
        ib.syn(importSym, SynKind.VAR)
        ib.syn(" } ", SynKind.BRACE)
        ib.syn("from ", SynKind.KW)
        ib.syn("\"./$importFrom\";", SynKind.STR)
        outLines.add(
            CodeLine(
                lineIndex = 1,
                indent = 0,
                fullText = ib.sb.toString(),
                tokens = ib.tokens,
                words = emptyList(),
                startSec = 0.05f,
                endSec = 0.35f,
                shot = CameraShot.WIDE,
                side = 1f,
                section = SongSection.INTRO,
                isComment = false,
            )
        )

        val validatedLines = validation.lines
        val firstStartSec = validatedLines.firstOrNull()?.let { it.startMs / 1000f } ?: 1.2f
        if (firstStartSec > 2.2f) {
            val introTxt = "// ♪ intro …"
            outLines.add(
                CodeLine(
                    lineIndex = outLines.size,
                    indent = 0,
                    fullText = introTxt,
                    tokens = listOf(CodeToken(introTxt, SynKind.CM, 0, introTxt.length)),
                    words = emptyList(),
                    startSec = 0.45f,
                    endSec = firstStartSec - 0.15f,
                    shot = CameraShot.ORBIT,
                    side = 1f,
                    section = SongSection.INTRO,
                    isComment = true,
                )
            )
        }

        var indent = 0
        var openBlockName: String? = null
        var openBlockLines = 0
        var firstLyricIdent = fileSlug
        var side = 1f
        val patterns = arrayOf("decl", "call", "str", "await", "arrow", "log", "ret")

        for (li in validatedLines.indices) {
            val vLine = validatedLines[li]
            val lStart = vLine.startMs / 1000f
            val lEnd = vLine.endMs / 1000f
            val section = rhythmAnalyzer.sectionForLine(effectiveSrc, vLine.originalLineIndex)

            // Instrumental gap comment (`// ♪ ~ ~ ~`)
            if (li > 0) {
                val prevEnd = validatedLines[li - 1].endMs / 1000f
                val gap = lStart - prevEnd
                if (gap > 4.2f) {
                    val txt = " ".repeat(indent * 2) + "// ♪ ~ ~ ~"
                    outLines.add(
                        CodeLine(
                            lineIndex = outLines.size,
                            indent = indent,
                            fullText = txt,
                            tokens = listOf(CodeToken(txt, SynKind.CM, 0, txt.length)),
                            words = emptyList(),
                            startSec = prevEnd + 0.6f,
                            endSec = lStart - 0.30f,
                            shot = CameraShot.ORBIT,
                            side = side,
                            section = SongSection.INSTRUMENTAL,
                            isComment = true,
                        )
                    )
                }
            }

            if (li > 0 && li % 4 == 0) side = -side

            val rawWords = vLine.words.map { w ->
                RawWord(w.text, w.startMs / 1000f, w.endMs / 1000f)
            }
            if (rawWords.isEmpty()) continue
            if (li == 0) firstLyricIdent = safeIdent(rawWords.first().text)

            // Close open block after 3-4 lines inside it (with code-lens)
            if (indent > 0 && openBlockLines >= 3) {
                indent = 0
                val closeStart = (lStart - 0.20f).coerceAtLeast(0.4f)
                val bName = openBlockName ?: fileSlug
                outLines.add(
                    CodeLine(
                        lineIndex = outLines.size,
                        indent = 0,
                        fullText = "}",
                        tokens = listOf(CodeToken("}", SynKind.BRACE, 0, 1)),
                        words = emptyList(),
                        startSec = closeStart,
                        endSec = closeStart + 0.16f,
                        shot = CameraShot.FOLLOW,
                        side = side,
                        section = section,
                        codeLens = "✓ $bName() ✓",
                    )
                )
                openBlockName = null
                openBlockLines = 0
            }

            val wc = rawWords.size
            val openNewBlock = indent == 0 && wc >= 2 && (li == 0 || li % 5 == 0)
            var openedBlockHere = false
            val shot = pickShot(li, section, openNewBlock)

            // Multi-line wrap for 4+ word `decl` / `call` statements (matches 1b223359.mp4 lines 5-6!)
            val estChars = rawWords.sumOf { it.text.length + 2 } + 10
            val isChorusDrop = section == SongSection.CHORUS &&
                (li == 0 || rhythmAnalyzer.sectionForLine(effectiveSrc, validatedLines[li - 1].originalLineIndex) != SongSection.CHORUS)
            if (!openNewBlock && wc >= 4 && (estChars > 32 || li % 3 == 0)) {
                val headWords = rawWords.take(2)
                val tailWords = rawWords.drop(2)
                val b1 = LineBuilder(indent * 2)
                b1.syn("const ", SynKind.KW)
                b1.word(headWords[0], safeIdent(headWords[0].text), SynKind.VAR)
                b1.syn(" = ", SynKind.OP)
                b1.word(headWords[1], safeIdent(headWords[1].text), SynKind.FN)
                b1.syn("(", SynKind.P)

                val b2 = LineBuilder((indent + 1) * 2)
                b2.dotList(tailWords, ::safeIdent, ", ", pair = true)
                b2.syn(");", SynKind.P)

                val line1End = headWords.last().endSec
                val line2Start = tailWords.first().startSec
                val lastW = b2.words.lastOrNull()
                val inlay = if (li % 6 == 0 && lastW != null) InlayBadge("{ ${lastW.codeText}: true }", isError = false) else null

                outLines.add(
                    CodeLine(
                        lineIndex = outLines.size,
                        indent = indent,
                        fullText = b1.sb.toString(),
                        tokens = b1.tokens,
                        words = b1.words,
                        startSec = lStart,
                        endSec = max(lStart + 0.12f, line1End),
                        shot = shot,
                        side = side,
                        section = section,
                    )
                )
                outLines.add(
                    CodeLine(
                        lineIndex = outLines.size,
                        indent = indent + 1,
                        fullText = b2.sb.toString(),
                        tokens = b2.tokens,
                        words = b2.words,
                        startSec = max(line1End, line2Start),
                        endSec = lEnd,
                        shot = CameraShot.FOLLOW,
                        side = side,
                        section = section,
                        inlay = inlay,
                        fxBurst = (section == SongSection.CHORUS && li % 3 == 0),
                    )
                )
                if (indent > 0) openBlockLines++
                continue
            }

            val b = LineBuilder(indent * 2)
            var lineInlay: InlayBadge? = null
            var squiggleRange: IntRange? = null
            var hoverHint: HoverHint? = null

            if (openNewBlock) {
                openedBlockHere = true
                when ((li / 5) % 3) {
                    0 -> {
                        val fnName = safeIdent(rawWords[0].text)
                        openBlockName = fnName
                        b.syn("function ", SynKind.KW)
                        b.word(rawWords[0], fnName, SynKind.FN)
                        b.syn("(", SynKind.P)
                        b.dotList(rawWords.drop(1), ::safeIdent, ", ", pair = true, firstKind = SynKind.VAR)
                        b.syn(") {", SynKind.BRACE)
                    }
                    1 -> {
                        openBlockName = safeIdent(rawWords[0].text)
                        b.syn("if ", SynKind.KW)
                        b.syn("(!", SynKind.OP)
                        b.dotList(rawWords, ::safeIdent, " && ", pair = true, firstKind = SynKind.VAR)
                        b.syn(") {", SynKind.BRACE)
                    }
                    else -> {
                        openBlockName = safeIdent(rawWords[0].text)
                        b.syn("while ", SynKind.KW)
                        b.syn("(", SynKind.P)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(" !== ", SynKind.OP)
                        b.dotList(rawWords.drop(1), ::safeIdent, ", ", pair = true, firstKind = SynKind.VAR)
                        b.syn(") {", SynKind.BRACE)
                    }
                }
            } else {
                val pat = when {
                    wc == 1 -> "call1"
                    wc == 2 -> if (li % 2 == 0) "call2" else "decl2"
                    else -> patterns[(li + wc) % patterns.size]
                }
                when (pat) {
                    "call1" -> {
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.FN)
                        b.syn("();", SynKind.P)
                    }
                    "call2" -> {
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(".", SynKind.P)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("();", SynKind.P)
                    }
                    "decl2" -> {
                        b.syn("const ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(" = ", SynKind.OP)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("();", SynKind.P)
                    }
                    "decl" -> {
                        b.syn("const ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(" = ", SynKind.OP)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("(", SynKind.P)
                        b.dotList(rawWords.drop(2), ::safeIdent, ", ", pair = true)
                        b.syn(");", SynKind.P)
                    }
                    "str" -> {
                        b.syn("let ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(" = \"", SynKind.STR)
                        val rest = rawWords.drop(1)
                        for (ri in rest.indices) {
                            if (ri > 0) b.syn(" ", SynKind.STR)
                            b.word(rest[ri], rest[ri].text, SynKind.STR)
                        }
                        b.syn("\";", SynKind.STR)
                    }
                    "call" -> {
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(".", SynKind.P)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("(", SynKind.P)
                        b.dotList(rawWords.drop(2), ::safeIdent, ", ", pair = true)
                        b.syn(");", SynKind.P)
                    }
                    "await" -> {
                        b.syn("await ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(".", SynKind.P)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("(", SynKind.P)
                        b.dotList(rawWords.drop(2), ::safeIdent, ", ", pair = true)
                        b.syn(");", SynKind.P)
                    }
                    "arrow" -> {
                        b.syn("const ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(" = (", SynKind.P)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.VAR)
                        b.syn(") => ", SynKind.OP)
                        b.dotList(rawWords.drop(2), ::safeIdent, " + ", pair = true)
                        b.syn(";", SynKind.P)
                    }
                    "log" -> {
                        b.syn("console", SynKind.VAR)
                        b.syn(".", SynKind.P)
                        b.syn("log", SynKind.FN)
                        b.syn("(\"", SynKind.STR)
                        val body = rawWords.dropLast(1)
                        for (bi in body.indices) {
                            if (bi > 0) b.syn(" ", SynKind.STR)
                            b.word(body[bi], body[bi].text, SynKind.STR)
                        }
                        b.syn("\", ", SynKind.P)
                        b.word(rawWords.last(), safeIdent(rawWords.last().text), SynKind.VAR)
                        b.syn(");", SynKind.P)
                    }
                    else -> {
                        b.syn("return ", SynKind.KW)
                        b.word(rawWords[0], safeIdent(rawWords[0].text), SynKind.VAR)
                        b.syn(".", SynKind.P)
                        b.word(rawWords[1], safeIdent(rawWords[1].text), SynKind.FN)
                        b.syn("(", SynKind.P)
                        b.dotList(rawWords.drop(2), ::safeIdent, ", ", pair = true)
                        b.syn(");", SynKind.P)
                    }
                }
            }

            if (b.words.isNotEmpty()) {
                val lastW = b.words.last()
                when {
                    li % 6 == 2 -> {
                        lineInlay = InlayBadge("✗ ${lastW.codeText}: undefined", isError = true)
                        squiggleRange = lastW.startCol until lastW.endCol
                    }
                    li % 6 == 4 -> {
                        lineInlay = InlayBadge("∞ ${lastW.codeText}", isError = false)
                    }
                    li % 7 == 3 -> {
                        val anchor = b.words.first()
                        val preview = rawWords.take(4).joinToString(" ") { it.text }
                        hoverHint = HoverHint(
                            title = "(const) ${anchor.codeText}",
                            detail = "♥ $preview",
                            anchorCol = anchor.startCol,
                        )
                    }
                }
            }

            outLines.add(
                CodeLine(
                    lineIndex = outLines.size,
                    indent = indent,
                    fullText = b.sb.toString(),
                    tokens = b.tokens,
                    words = b.words,
                    startSec = lStart,
                    endSec = lEnd,
                    shot = shot,
                    side = side,
                    section = section,
                    inlay = lineInlay,
                    squiggleRange = squiggleRange,
                    hoverHint = hoverHint,
                    fxBurst = isChorusDrop || (section == SongSection.CHORUS && li % 3 == 0),
                    cut = isChorusDrop,
                )
            )

            if (openedBlockHere) {
                indent = 1
                openBlockLines = 0
            } else if (indent > 0) {
                openBlockLines++
            }
        }

        val lastEndSec = outLines.lastOrNull()?.endSec ?: (totalSec * 0.75f)
        if (indent > 0) {
            val bName = openBlockName ?: fileSlug
            outLines.add(
                CodeLine(
                    lineIndex = outLines.size,
                    indent = 0,
                    fullText = "}",
                    tokens = listOf(CodeToken("}", SynKind.BRACE, 0, 1)),
                    words = emptyList(),
                    startSec = lastEndSec + 0.10f,
                    endSec = lastEndSec + 0.30f,
                    shot = CameraShot.PULL,
                    side = side,
                    section = SongSection.OUTRO,
                    codeLens = "✓ $bName() ✓",
                )
            )
        }

        // Outro line (`export default firstWord; // ♥`) with WIDE pull-back revealing full code
        val outroStart = (outLines.lastOrNull()?.endSec ?: lastEndSec) + 0.25f
        val outroEnd = max(outroStart + 1.4f, totalSec)
        val ob = LineBuilder(0)
        ob.syn("export default ", SynKind.KW)
        ob.syn(firstLyricIdent, SynKind.VAR)
        ob.syn("; ", SynKind.P)
        ob.syn("// ♥", SynKind.CM)
        outLines.add(
            CodeLine(
                lineIndex = outLines.size,
                indent = 0,
                fullText = ob.sb.toString(),
                tokens = ob.tokens,
                words = emptyList(),
                startSec = outroStart,
                endSec = outroEnd,
                shot = CameraShot.WIDE,
                side = 1f,
                section = SongSection.OUTRO,
                isOutro = true,
                fxBurst = true,
            )
        )

        return CodeScript(
            fileName = fileName,
            tabNames = tabNames,
            breadcrumb = breadcrumb,
            vocabulary = vocab,
            validationReport = validation.report,
            lines = outLines,
            totalDurationSec = max(totalSec, outroEnd + 1.0f),
            scriptHash = scriptHash,
        )
    }

    private fun pickShot(li: Int, section: SongSection, openedBlock: Boolean): CameraShot {
        if (li == 0) return CameraShot.PUSH
        if (openedBlock && section != SongSection.CHORUS) return CameraShot.FOLLOW
        return when (section) {
            SongSection.INTRO -> CameraShot.WIDE
            SongSection.PRE_CHORUS -> if (li % 2 == 0) CameraShot.PUSH else CameraShot.CLOSE
            SongSection.CHORUS -> when (li % 5) {
                0 -> CameraShot.CLOSE
                1 -> CameraShot.DUTCH
                2 -> CameraShot.PUSH
                3 -> CameraShot.LOW
                else -> CameraShot.FOLLOW
            }
            SongSection.BRIDGE -> if (li % 2 == 0) CameraShot.PULL else CameraShot.TOP
            SongSection.OUTRO -> CameraShot.PULL
            SongSection.INSTRUMENTAL -> CameraShot.ORBIT
            SongSection.VERSE -> when (li % 6) {
                0, 1, 3 -> CameraShot.FOLLOW
                2 -> CameraShot.CLOSE
                4 -> CameraShot.FLAT
                else -> CameraShot.PUSH
            }
        }
    }

    private fun slugify(raw: String): String {
        val words = raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return "song"
        val sb = StringBuilder(words[0])
        for (i in 1 until min(words.size, 3)) {
            val w = words[i]
            sb.append(w.replaceFirstChar { it.uppercaseChar() })
        }
        val res = sb.toString()
        return if (res.first().isDigit()) "_$res" else res
    }

    private fun safeIdent(raw: String): String {
        val cleaned = raw.lowercase()
            .replace('-', '_')
            .replace(Regex("[^a-z0-9_]"), "")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifEmpty { "note" }
        val prefixed = if (cleaned.first().isDigit()) "_$cleaned" else cleaned
        return if (prefixed in jsReserved) "${prefixed}_" else prefixed
    }

    companion object {
        fun easePop(t: Float, ease: CodingPopEase): Float {
            val x = t.coerceIn(0f, 1f)
            return when (ease) {
                CodingPopEase.EASE_OUT -> 1f - (1f - x).pow(3)
                CodingPopEase.EXPO_OUT -> if (x >= 1f) 1f else 1f - 2f.pow(-10f * x)
                CodingPopEase.BACK_OUT_STRONG -> {
                    val c1 = 2.4f
                    val c3 = c1 + 1f
                    1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
                }
                CodingPopEase.ELASTIC_OUT -> {
                    if (x <= 0f || x >= 1f) x
                    else {
                        val c4 = (2.0 * PI / 3.0).toFloat()
                        2f.pow(-10f * x) * sin((x * 10f - 0.75f) * c4) + 1f
                    }
                }
            }
        }
    }
}
