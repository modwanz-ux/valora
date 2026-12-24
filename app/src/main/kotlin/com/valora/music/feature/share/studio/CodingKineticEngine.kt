package com.valora.music.feature.share.studio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Native Kotlin port of the `lyrics-to-code-music-video` engine:
 * - `scripts/autocode.js`: converts synced lyrics into authentic JavaScript code lines
 *   (header comment + import, declarations, calls, strings, returns, awaits, arrows,
 *   console.log, function/if/while blocks with indent nesting, closing braces with codeLens,
 *   and `export default ...; // ♥`).
 * - `engine/typography.js`: full JS syntax tokenizer + per-character strictly monotonic typing
 *   timeline (lyric words type smoothly during vocal duration; code glue types briskly before).
 * - `engine/camera.js`: 3D perspective camera rig with alternating left/right hero angles every
 *   4 lines, shot variety (follow, close, wide, push, pull, dutch, orbit), beat punch-zoom,
 *   downbeat kick, bar-synced sway, new-line whip, and drop shake.
 * - Includes whole-word syllable merging (`extractWholeTimedWords`) so Apple Music / TTML
 *   syllable-synced lyrics never split a single word into fragmented tokens.
 */
internal class CodingKineticEngine {

    enum class SynKind { CM, STR, NUM, KW, BOOL, FN, PROP, TYPE, OP, BRACE, P, VAR, WS }

    enum class CamShot { FOLLOW, CLOSE, WIDE, PUSH, PULL, DUTCH, ORBIT }

    data class SyncedCodeWord(
        val text: String,
        val startCol: Int,
        val endCol: Int,
        val startSec: Float,
        val endSec: Float,
    )

    data class HoverHint(
        val title: String,
        val body: String,
        val emoji: String,
    )

    data class CodeLine(
        val lineNum: Int,
        val indent: Int,
        val code: String,
        val kinds: Array<SynKind>,
        val charTimesSec: FloatArray,
        val charWordIdx: IntArray,
        val words: List<SyncedCodeWord>,
        val appearSec: Float,
        val doneSec: Float,
        val isPreShown: Boolean,
        val shot: CamShot?,
        val inlay: String?,
        val hover: HoverHint?,
        val codeLens: String?,
        val squiggleWord: String?,
        val fxTrigger: String?,
        val lyricIdx: Int,
    )

    data class CodeScript(
        val lines: List<CodeLine>,
        val vocab: List<String>,
        val fileName: String,
        val slug: String,
        val title: String,
        val artist: String,
    )

    data class AutocompletePopup(
        val anchorCol: Int,
        val prefixLen: Int,
        val items: List<String>,
        val selectedIndex: Int,
    )

    data class CameraState(
        val focusCol: Float,
        val focusLineFloat: Float,
        val zoom: Float,
        val rxDeg: Float,
        val ryDeg: Float,
        val rzDeg: Float,
        val shakeX: Float,
        val shakeY: Float,
    )

    data class FrameSnapshot(
        val script: CodeScript,
        val tSec: Float,
        val activeLineIdx: Int,
        val caretCol: Int,
        val activeWordIdx: Int,
        val activeBreadcrumb: String,
        val autocomplete: AutocompletePopup?,
        val camera: CameraState,
    )

    private var cachedKey: Int = 0
    private var cachedScript: CodeScript? = null

    fun ensureScript(
        lines: List<SyncedLyricLine>,
        title: String,
        artist: String,
        songDurationMs: Long,
        theme: CodingThemeSpec,
        typingSpeed: Float,
    ): CodeScript {
        var h = 17
        h = 31 * h + title.hashCode()
        h = 31 * h + artist.hashCode()
        h = 31 * h + lines.size
        h = 31 * h + theme.cps.toInt()
        h = 31 * h + (typingSpeed * 100f).toInt()
        for (l in lines) {
            h = 31 * h + l.text.hashCode()
            h = 31 * h + l.startMs.toInt()
            h = 31 * h + l.words.size
        }
        val prev = cachedScript
        if (prev != null && h == cachedKey) return prev

        val built = buildAutoCodeScript(
            syncedLines = lines,
            title = title.ifBlank { "VALORA Track" },
            artist = artist.ifBlank { "VALORA" },
            songDurationMs = songDurationMs.coerceAtLeast(15_000L),
            cps = (theme.cps * typingSpeed.coerceIn(0.5f, 2.0f)).coerceIn(12f, 65f),
            wordFill = theme.wordFill,
        )
        cachedKey = h
        cachedScript = built
        return built
    }

    fun evaluateFrame(
        script: CodeScript,
        tSec: Float,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ): FrameSnapshot {
        val lines = script.lines
        if (lines.isEmpty()) {
            return FrameSnapshot(
                script = script,
                tSec = tSec,
                activeLineIdx = 0,
                caretCol = 0,
                activeWordIdx = -1,
                activeBreadcrumb = script.fileName,
                autocomplete = null,
                camera = CameraState(0f, 0f, theme.camZoom, theme.camRx, theme.camRy, theme.camRz, 0f, 0f),
            )
        }

        // Find active line (last line whose appearSec <= tSec)
        var activeIdx = 0
        for (i in lines.indices) {
            if (lines[i].appearSec <= tSec) activeIdx = i else break
        }
        val activeLine = lines[activeIdx]
        val visCount = visibleCharCount(activeLine, tSec).coerceAtLeast(0)
        val caretCol = visCount.coerceIn(0, activeLine.code.length)

        // Active word index inside active line
        val activeWordIdx = findActiveWordIndex(activeLine, tSec)

        // Autocomplete popup (mirrors engine/editor.js: show while typing a word of length >= 2)
        val autocomplete = if (activeWordIdx in activeLine.words.indices) {
            val w = activeLine.words[activeWordIdx]
            val typed = (visCount - w.startCol).coerceIn(0, w.text.length)
            if (typed >= 2 && typed < w.text.length && w.text.length >= 3) {
                buildAutocompletePopup(w, typed, script.vocab)
            } else null
        } else null

        // Breadcrumb: nearest enclosing function or song slug
        var breadcrumb = "${script.slug}()"
        for (i in activeIdx downTo 0) {
            val c = lines[i].code.trim()
            if (c.startsWith("function ")) {
                val nm = c.removePrefix("function ").substringBefore("(").trim()
                if (nm.isNotEmpty()) {
                    breadcrumb = "$nm()"
                    break
                }
            }
        }

        val cam = evaluateCamera(
            script = script,
            activeIdx = activeIdx,
            caretCol = caretCol,
            tSec = tSec,
            rhythm = rhythm,
            theme = theme,
            coding = coding,
        )

        return FrameSnapshot(
            script = script,
            tSec = tSec,
            activeLineIdx = activeIdx,
            caretCol = caretCol,
            activeWordIdx = activeWordIdx,
            activeBreadcrumb = breadcrumb,
            autocomplete = autocomplete,
            camera = cam,
        )
    }

    fun visibleCharCount(line: CodeLine, tSec: Float): Int {
        if (line.isPreShown) return line.code.length
        if (tSec < line.appearSec) return -1
        val times = line.charTimesSec
        var lo = 0
        var hi = times.size - 1
        var r = 0
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            if (times[m] <= tSec) {
                r = m + 1
                lo = m + 1
            } else {
                hi = m - 1
            }
        }
        return r
    }

    fun findActiveWordIndex(line: CodeLine, tSec: Float): Int {
        val words = line.words
        for (i in words.indices) {
            val w = words[i]
            val nextStart = if (i + 1 < words.size) words[i + 1].startSec else Float.MAX_VALUE
            val endLimit = min(nextStart, w.endSec + 0.60f)
            if (tSec >= w.startSec - 0.02f && tSec < endLimit) return i
        }
        return -1
    }

    fun evalPopEase(ease: CodingPopEase, t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (ease) {
            CodingPopEase.EASE_OUT -> 1f - (1f - x).pow(3)
            CodingPopEase.EXPO_OUT -> if (x >= 1f) 1f else 1f - 2f.pow(-10f * x)
            CodingPopEase.BACK_OUT_STRONG -> {
                val c1 = 2.6f
                val c3 = c1 + 1f
                1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
            }
            CodingPopEase.ELASTIC_OUT -> {
                if (x == 0f || x == 1f) x
                else 2f.pow(-10f * x) * sin(((x * 10f - 0.75f) * (2.0 * PI) / 3.0)).toFloat() + 1f
            }
        }
    }

    // -------------------------------------------------------------------------
    // Camera Engine (port of engine/camera.js — smooth, deterministic, seekable)
    // -------------------------------------------------------------------------

    private fun evaluateCamera(
        script: CodeScript,
        activeIdx: Int,
        caretCol: Int,
        tSec: Float,
        rhythm: CodingRhythmAnalyzer.RhythmFrame,
        theme: CodingThemeSpec,
        coding: TypographyCodingConfig,
    ): CameraState {
        val inten = coding.cameraIntensity
        val beatMult = if (coding.beatSyncEnabled) coding.beatSyncStrength.coerceIn(0f, 1.3f) else 0f
        val motionMult = inten.motionMult * coding.motionIntensity.coerceIn(0.25f, 1.5f)
        val angleMult = inten.angleMult
        val punchMult = inten.punchMult * beatMult

        val lines = script.lines
        val line = lines[activeIdx]

        // Smoothly interpolate focus line & col across recent line transitions
        val timeOnLine = (tSec - line.appearSec).coerceAtLeast(0f)
        val lineBlend = smootherstep01(timeOnLine / (0.42f / coding.motionSmoothness.coerceIn(0.35f, 1.2f)))
        val prevIdx = (activeIdx - 1).coerceAtLeast(0)
        val focusLineFloat = prevIdx + (activeIdx - prevIdx) * lineBlend

        val prevCol = if (prevIdx != activeIdx) lines[prevIdx].code.length.toFloat() else caretCol.toFloat()
        val targetCol = caretCol.toFloat() + 3.2f // aheadX lead
        val focusCol = prevCol + (targetCol - prevCol) * smootherstep01((timeOnLine + 0.08f) / 0.45f)

        // Side alternates every 4 lyric lines (+1 / -1), matching engine/camera.js
        val blockIdx = activeIdx / 4
        val blockLocal = activeIdx % 4
        val sideCur = if (blockIdx % 2 == 0) 1f else -1f
        val sidePrev = if ((blockIdx - 1).coerceAtLeast(0) % 2 == 0) 1f else -1f
        val sideBlend = if (blockLocal == 0 && activeIdx >= 4) smootherstep01(timeOnLine / 0.75f) else 1f
        val side = sidePrev + (sideCur - sidePrev) * sideBlend

        // Determine active shot from line or automatic rhythm
        val shot = line.shot ?: when {
            activeIdx % 9 == 4 -> CamShot.CLOSE
            activeIdx % 9 == 7 -> CamShot.WIDE
            activeIdx % 11 == 5 -> CamShot.PUSH
            activeIdx % 13 == 8 -> CamShot.DUTCH
            else -> CamShot.FOLLOW
        }

        val lineProg = ((tSec - line.appearSec) / max(0.45f, line.doneSec - line.appearSec)).coerceIn(0f, 1f)
        val baseZoom = theme.camZoom * coding.panelScale.coerceIn(0.75f, 1.25f)
        var targetZoom = baseZoom
        var rx = theme.camRx * angleMult
        var ry = theme.camRy * side * angleMult
        var rz = theme.camRz * side * angleMult

        when (shot) {
            CamShot.CLOSE -> {
                targetZoom = baseZoom * 1.18f
                rx *= 0.72f
                ry *= 0.65f
                rz *= 0.65f
            }
            CamShot.WIDE -> {
                targetZoom = baseZoom * 0.78f
                rx *= 0.55f
                ry *= 0.45f
                rz *= 0.40f
            }
            CamShot.PUSH -> {
                targetZoom = baseZoom * (0.94f + 0.24f * lineProg)
            }
            CamShot.PULL -> {
                targetZoom = baseZoom * (1.16f - 0.22f * lineProg)
            }
            CamShot.DUTCH -> {
                rz = (theme.camRz * 1.65f + 6f) * side * angleMult
                rx *= 1.10f
            }
            CamShot.ORBIT -> {
                val orb = sin(tSec * 0.9f)
                ry = (theme.camRy + 12f * orb) * angleMult
                rz = (theme.camRz + 4f * cos(tSec * 0.7f)) * angleMult
            }
            CamShot.FOLLOW -> Unit
        }

        // Intro pull-in on the first 1.5s
        if (activeIdx <= 1 && tSec < 1.6f) {
            val introT = smootherstep01(tSec / 1.5f)
            targetZoom *= (0.86f + 0.14f * introT)
        }

        // Beat punch-zoom + downbeat kick
        val beatPunch = rhythm.beatPulse * theme.camPunch * punchMult
        val downPunch = if (rhythm.isClimax) rhythm.beatPulse * theme.camDownPunch * punchMult else 0f
        val finalZoom = (targetZoom + beatPunch + downPunch).coerceIn(0.85f, 2.25f)

        // Bar-synced sway + new-line whip
        val bpmPeriod = (60f / rhythm.estimatedBpm.coerceIn(72f, 150f))
        val swayWave = sin((tSec / (bpmPeriod * 2f)) * (2.0 * PI)).toFloat()
        val sway = theme.camSway * swayWave * motionMult
        val whipDecay = exp(-timeOnLine * 5.2f)
        val whip = theme.camWhip * whipDecay * side * motionMult * 0.45f

        val finalRx = (rx + sway * 0.35f).coerceIn(-36f, 36f)
        val finalRy = (ry + sway * 0.9f + whip * 0.5f).coerceIn(-34f, 34f)
        val finalRz = (rz + sway * 0.5f + coding.cameraRotationDeg).coerceIn(-22f, 22f)

        // Drop / climax micro-shake
        val shakeMag = if (rhythm.isClimax && theme.camShake > 0f) {
            theme.camShake * rhythm.beatPulse * punchMult * 3.5f
        } else 0f
        val shakeX = if (shakeMag > 0.05f) sin(tSec * 67f) * shakeMag else 0f
        val shakeY = if (shakeMag > 0.05f) cos(tSec * 53f) * shakeMag else 0f

        return CameraState(
            focusCol = focusCol,
            focusLineFloat = focusLineFloat,
            zoom = finalZoom,
            rxDeg = finalRx,
            ryDeg = finalRy,
            rzDeg = finalRz,
            shakeX = shakeX,
            shakeY = shakeY,
        )
    }

    // -------------------------------------------------------------------------
    // AutoCode Builder (port of scripts/autocode.js + v48 whole-word merging)
    // -------------------------------------------------------------------------

    private data class RawTimedWord(
        val text: String,
        val startSec: Float,
        val endSec: Float,
    )

    private fun buildAutoCodeScript(
        syncedLines: List<SyncedLyricLine>,
        title: String,
        artist: String,
        songDurationMs: Long,
        cps: Float,
        wordFill: Float,
    ): CodeScript {
        val slug = slugify(title)
        val fileName = "$slug.js"
        val outLines = ArrayList<CodeLine>(syncedLines.size + 12)
        val vocabSet = LinkedHashSet<String>()

        // Collect all whole words across all lyric lines
        val allLineWords = ArrayList<Pair<Int, List<RawTimedWord>>>(syncedLines.size)
        for (li in syncedLines.indices) {
            val l = syncedLines[li]
            val words = extractWholeTimedWords(l)
            if (words.isNotEmpty()) {
                allLineWords.add(li to words)
                for (w in words) {
                    val clean = cleanIdent(w.text)
                    if (clean.length >= 2) vocabSet.add(clean)
                }
            }
        }

        // Fallback demo lines if song has no synced lyrics
        if (allLineWords.isEmpty()) {
            val durSec = (songDurationMs / 1000f).coerceIn(15f, 180f)
            val demo = listOf(
                listOf("melody", "flows", "through", "the", "night"),
                listOf("every", "beat", "lights", "up", "the", "code"),
                listOf("feel", "the", "rhythm", "in", "your", "heart"),
                listOf("valora", "plays", "forever", "bright"),
            )
            val step = durSec / (demo.size + 1)
            demo.forEachIndexed { idx, ws ->
                val baseT = 1.0f + idx * step
                val wDur = (step * 0.72f) / ws.size
                val rtw = ws.mapIndexed { wi, w ->
                    vocabSet.add(w)
                    RawTimedWord(w, baseT + wi * wDur, baseT + (wi + 1) * wDur)
                }
                allLineWords.add(idx to rtw)
            }
        }

        val firstImportWord = allLineWords.firstOrNull()?.second?.firstOrNull()?.text?.let { cleanIdent(it) }?.ifBlank { "heart" } ?: "heart"
        val vocab = (vocabSet.toList() + listOf("rhythm", "melody", "tempo", "vibe", "dream", "night", "light", "heart", "memory", "signal", "pulse", "forever")).distinct()

        // Pre-shown header lines (Line 1 & Line 2, visible before first vocal)
        outLines.add(
            buildCodeLine(
                lineNum = 1,
                indent = 0,
                codeRaw = "// $title — $artist",
                appearSec = -1f,
                endSec = -1f,
                syncWords = emptyList(),
                cps = cps,
                wordFill = wordFill,
                shot = null,
                inlay = null,
                hover = null,
                codeLens = null,
                squiggleWord = null,
                fxTrigger = null,
                lyricIdx = -1,
            ),
        )
        outLines.add(
            buildCodeLine(
                lineNum = 2,
                indent = 0,
                codeRaw = "import { $firstImportWord } from \"./$slug\";",
                appearSec = -1f,
                endSec = -1f,
                syncWords = emptyList(),
                cps = cps,
                wordFill = wordFill,
                shot = null,
                inlay = null,
                hover = null,
                codeLens = null,
                squiggleWord = null,
                fxTrigger = null,
                lyricIdx = -1,
            ),
        )

        var depth = 0
        val openFns = ArrayDeque<String>()
        var lineCounter = 2
        var patternIdx = 0

        // Split long lyric lines into chunks of at most 5 words (like autocode.js)
        data class ChunkItem(val lyricIdx: Int, val words: List<RawTimedWord>, val isLineEnd: Boolean)
        val chunks = ArrayList<ChunkItem>()
        for ((li, words) in allLineWords) {
            if (words.size <= 5) {
                chunks.add(ChunkItem(li, words, true))
            } else {
                var i = 0
                while (i < words.size) {
                    val end = min(words.size, i + 4)
                    chunks.add(ChunkItem(li, words.subList(i, end), end >= words.size))
                    i = end
                }
            }
        }

        val emojis = arrayOf("✨", "💫", "🎵", "💗", "⚡", "🌙")
        val inlayTemplates = arrayOf(
            { w: String -> "{ $w: true }" },
            { w: String -> "✓ $w: active" },
            { w: String -> "→ $w()" },
            { w: String -> "♪ synced: $w" },
        )

        for (ci in chunks.indices) {
            val chunk = chunks[ci]
            val ws = chunk.words
            val tStart = ws.first().startSec
            val tEnd = ws.last().endSec
            val prevDone = outLines.lastOrNull()?.doneSec ?: 0f
            val appearSec = max(prevDone + 0.02f, (tStart - 0.24f).coerceAtLeast(0f))

            // Close an open block periodically before opening a new one
            if (depth > 0 && (patternIdx % 5 == 4 || (ci == chunks.lastIndex && depth > 0))) {
                depth--
                val closedName = if (openFns.isNotEmpty()) openFns.removeLast() else "verse"
                lineCounter++
                val closeT = max(prevDone + 0.02f, (tStart - 0.14f).coerceAtLeast(0f))
                outLines.add(
                    buildCodeLine(
                        lineNum = lineCounter,
                        indent = depth,
                        codeRaw = "}",
                        appearSec = closeT,
                        endSec = closeT + 0.10f,
                        syncWords = emptyList(),
                        cps = cps,
                        wordFill = wordFill,
                        shot = null,
                        inlay = null,
                        hover = null,
                        codeLens = "▸ ✓ $closedName() ✓",
                        squiggleWord = null,
                        fxTrigger = null,
                        lyricIdx = chunk.lyricIdx,
                    ),
                )
            }

            // Pick JS statement pattern (mirrors scripts/autocode.js)
            val rawTokens = ws.map { it.text }
            val id0 = cleanIdent(rawTokens[0]).ifBlank { "line$ci" }
            val restJoined = rawTokens.drop(1).joinToString(" ")
            val allJoined = rawTokens.joinToString(" ")
            val argList = rawTokens.drop(1).map { cleanIdent(it).ifBlank { "v" } }.joinToString(", ")

            val canOpen = depth < 2 && ci < chunks.lastIndex - 1
            val kindChoice = patternIdx % 10
            var opensBlock = false
            var blockLabel = id0

            val codeRaw: String = when {
                ws.size == 1 -> "await $id0();"
                canOpen && kindChoice == 0 -> {
                    opensBlock = true
                    blockLabel = id0
                    "function $id0($argList) {"
                }
                canOpen && kindChoice == 5 -> {
                    opensBlock = true
                    blockLabel = id0
                    "if ($id0) { // $restJoined"
                }
                kindChoice == 1 -> "const $id0 = \"$restJoined\";"
                kindChoice == 2 -> "$id0($argList);"
                kindChoice == 3 -> "return \"$allJoined\";"
                kindChoice == 4 -> "await $id0(\"$restJoined\");"
                kindChoice == 6 -> "const $id0 = () => \"$restJoined\";"
                kindChoice == 7 -> "console.log(\"$allJoined\");"
                kindChoice == 8 -> "let $id0 = { ${rawTokens.drop(1).take(2).joinToString(", ") { "${cleanIdent(it).ifBlank { "v" }}: true" }} };"
                else -> "$id0.emit(\"$restJoined\");"
            }

            // Build sync word mappings that exist inside codeRaw
            val syncMapped = ArrayList<RawTimedWord>(ws.size)
            var searchPos = 0
            for (w in ws) {
                val exactIdx = codeRaw.indexOf(w.text, searchPos, ignoreCase = true)
                if (exactIdx >= 0) {
                    syncMapped.add(RawTimedWord(codeRaw.substring(exactIdx, exactIdx + w.text.length), w.startSec, w.endSec))
                    searchPos = exactIdx + w.text.length
                } else {
                    val ciWord = cleanIdent(w.text)
                    if (ciWord.isNotEmpty()) {
                        val cIdx = codeRaw.indexOf(ciWord, searchPos, ignoreCase = true)
                        if (cIdx >= 0) {
                            syncMapped.add(RawTimedWord(codeRaw.substring(cIdx, cIdx + ciWord.length), w.startSec, w.endSec))
                            searchPos = cIdx + ciWord.length
                        }
                    }
                }
            }

            // Decorative IDE annotations (subtle, authentic, never cluttered)
            val inlay = if (!opensBlock && patternIdx % 3 == 1 && ws.size >= 2) {
                val kw = cleanIdent(ws.last().text).ifBlank { id0 }
                inlayTemplates[patternIdx % inlayTemplates.size](kw)
            } else null

            val hover = if (patternIdx % 6 == 2 && ws.size >= 2) {
                HoverHint(
                    title = "(const) $id0",
                    body = restJoined.take(28),
                    emoji = emojis[patternIdx % emojis.size],
                )
            } else null

            val squiggleWord = if (!opensBlock && patternIdx % 7 == 4 && syncMapped.isNotEmpty()) {
                syncMapped.last().text
            } else null

            val shot = when {
                patternIdx % 8 == 3 -> CamShot.CLOSE
                patternIdx % 8 == 6 -> CamShot.WIDE
                patternIdx % 12 == 9 -> CamShot.PUSH
                else -> null
            }

            val fxTrigger = if (patternIdx % 8 == 0 && ci > 0) "burst" else null

            lineCounter++
            outLines.add(
                buildCodeLine(
                    lineNum = lineCounter,
                    indent = depth,
                    codeRaw = codeRaw,
                    appearSec = appearSec,
                    endSec = tEnd,
                    syncWords = syncMapped,
                    cps = cps,
                    wordFill = wordFill,
                    shot = shot,
                    inlay = inlay,
                    hover = hover,
                    codeLens = null,
                    squiggleWord = squiggleWord,
                    fxTrigger = fxTrigger,
                    lyricIdx = chunk.lyricIdx,
                ),
            )

            if (opensBlock) {
                depth++
                openFns.addLast(blockLabel)
            }
            patternIdx++
        }

        // Close any remaining open blocks cleanly
        while (depth > 0) {
            depth--
            val closedName = if (openFns.isNotEmpty()) openFns.removeLast() else slug
            val lastDone = outLines.lastOrNull()?.doneSec ?: 1f
            lineCounter++
            outLines.add(
                buildCodeLine(
                    lineNum = lineCounter,
                    indent = depth,
                    codeRaw = "}",
                    appearSec = lastDone + 0.15f,
                    endSec = lastDone + 0.30f,
                    syncWords = emptyList(),
                    cps = cps,
                    wordFill = wordFill,
                    shot = null,
                    inlay = null,
                    hover = null,
                    codeLens = "▸ ✓ $closedName() ✓",
                    squiggleWord = null,
                    fxTrigger = null,
                    lyricIdx = -1,
                ),
            )
        }

        // Final export line (`export default <slug>; // ♥`)
        val finalDone = outLines.lastOrNull()?.doneSec ?: 2f
        lineCounter++
        outLines.add(
            buildCodeLine(
                lineNum = lineCounter,
                indent = 0,
                codeRaw = "export default $firstImportWord; // ♥",
                appearSec = finalDone + 0.25f,
                endSec = finalDone + 1.10f,
                syncWords = emptyList(),
                cps = cps,
                wordFill = wordFill,
                shot = CamShot.WIDE,
                inlay = null,
                hover = null,
                codeLens = null,
                squiggleWord = null,
                fxTrigger = "hearts",
                lyricIdx = -1,
            ),
        )

        return CodeScript(
            lines = outLines,
            vocab = vocab,
            fileName = fileName,
            slug = slug,
            title = title,
            artist = artist,
        )
    }

    /**
     * Port of `engine/typography.js: buildLine` — computes syntax kinds and strictly monotonic
     * per-character typing timestamps.
     */
    private fun buildCodeLine(
        lineNum: Int,
        indent: Int,
        codeRaw: String,
        appearSec: Float,
        endSec: Float,
        syncWords: List<RawTimedWord>,
        cps: Float,
        wordFill: Float,
        shot: CamShot?,
        inlay: String?,
        hover: HoverHint?,
        codeLens: String?,
        squiggleWord: String?,
        fxTrigger: String?,
        lyricIdx: Int,
    ): CodeLine {
        val indentStr = "  ".repeat(indent.coerceAtLeast(0))
        val code = indentStr + codeRaw
        val n = code.length
        val kinds = tokenizeJs(code)
        val times = FloatArray(n)
        val charWordIdx = IntArray(n) { -1 }
        val isPre = appearSec < 0f

        val words = ArrayList<SyncedCodeWord>(syncWords.size)
        var cursor = indentStr.length
        for (sw in syncWords) {
            var at = code.indexOf(sw.text, cursor)
            if (at < 0) at = code.indexOf(sw.text, cursor, ignoreCase = true)
            if (at < 0) continue
            val t0 = sw.startSec
            val t1 = max(sw.endSec, t0 + 0.08f)
            words.add(SyncedCodeWord(code.substring(at, at + sw.text.length), at, at + sw.text.length, t0, t1))
            cursor = at + sw.text.length
        }

        for (k in 0 until indentStr.length) {
            times[k] = if (isPre) -1e6f else appearSec
        }

        if (isPre) {
            times.fill(-1e6f)
        } else if (words.isEmpty()) {
            val m = (n - indentStr.length).coerceAtLeast(1)
            val span = if (endSec > appearSec) (endSec - appearSec).coerceAtLeast(0.08f) else min(m / cps, 2.5f)
            for (k in 0 until (n - indentStr.length)) {
                times[indentStr.length + k] = appearSec + 0.05f + span * (k.toFloat() / m)
            }
        } else {
            var pos = indentStr.length
            var tc = appearSec + 0.04f

            fun glue(from: Int, to: Int, endBy: Float?) {
                val len = to - from
                if (len <= 0) return
                val start: Float
                val step: Float
                if (endBy != null) {
                    val want = len / cps
                    start = max(tc, endBy - want)
                    step = ((endBy - start) / len).coerceAtLeast(0.005f)
                } else {
                    start = tc
                    step = 1f / (cps * 1.3f)
                }
                for (k in 0 until len) {
                    times[from + k] = start + step * k
                }
                tc = start + step * len
            }

            words.forEachIndexed { wi, w ->
                glue(pos, w.startCol, w.startSec)
                val len = (w.endCol - w.startCol).coerceAtLeast(1)
                val dur = max(0.032f * len, (w.endSec - w.startSec) * wordFill)
                for (k in 0 until len) {
                    times[w.startCol + k] = max(tc, w.startSec + dur * (k.toFloat() / len))
                    charWordIdx[w.startCol + k] = wi
                }
                tc = times[w.endCol - 1] + 0.002f
                pos = w.endCol
            }
            glue(pos, n, null)
        }

        // Enforce strict monotonicity across every character
        for (k in 1 until n) {
            if (times[k] < times[k - 1]) times[k] = times[k - 1]
        }
        val doneSec = if (n > 0) times[n - 1] else appearSec

        return CodeLine(
            lineNum = lineNum,
            indent = indent,
            code = code,
            kinds = kinds,
            charTimesSec = times,
            charWordIdx = charWordIdx,
            words = words,
            appearSec = if (isPre) -1e6f else appearSec,
            doneSec = if (isPre) -1e6f else doneSec,
            isPreShown = isPre,
            shot = shot,
            inlay = inlay,
            hover = hover,
            codeLens = codeLens,
            squiggleWord = squiggleWord,
            fxTrigger = fxTrigger,
            lyricIdx = lyricIdx,
        )
    }

    /**
     * Merges syllable-synced Apple Music / TTML `SyncedLyricWord` entries into whole words
     * (carrying forward our v48 fix so words are never broken into syllables).
     */
    private fun extractWholeTimedWords(line: SyncedLyricLine): List<RawTimedWord> {
        val text = line.text.trim()
        if (text.isEmpty()) return emptyList()
        val matches = WORD_REGEX.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()

        val lineStartSec = (line.startMs.coerceAtLeast(0L)) / 1000f
        val lineEndSec = (line.endMs.coerceAtLeast(line.startMs + 350L)) / 1000f
        val lineDur = (lineEndSec - lineStartSec).coerceAtLeast(0.35f)
        val rawWords = line.words

        val out = ArrayList<RawTimedWord>(matches.size)
        if (rawWords.isNotEmpty()) {
            // Map each regex whole word to overlapping SyncedLyricWord syllables
            val leadTrim = line.text.indexOf(text).coerceAtLeast(0)
            for (m in matches) {
                val wStart = m.range.first + leadTrim
                val wEnd = m.range.last + 1 + leadTrim
                var minStart = Long.MAX_VALUE
                var maxEnd = Long.MIN_VALUE
                for (sw in rawWords) {
                    if (sw.charEnd > wStart && sw.charStart < wEnd) {
                        if (sw.startMs < minStart) minStart = sw.startMs
                        if (sw.endMs > maxEnd) maxEnd = sw.endMs
                    }
                }
                if (minStart < Long.MAX_VALUE && maxEnd > Long.MIN_VALUE) {
                    val s = (minStart.coerceAtLeast(0L)) / 1000f
                    val e = max(s + 0.08f, maxEnd / 1000f)
                    out.add(RawTimedWord(m.value, s, e))
                } else {
                    val frac0 = m.range.first.toFloat() / text.length.coerceAtLeast(1)
                    val frac1 = (m.range.last + 1).toFloat() / text.length.coerceAtLeast(1)
                    val s = lineStartSec + lineDur * frac0
                    val e = max(s + 0.08f, lineStartSec + lineDur * frac1)
                    out.add(RawTimedWord(m.value, s, e))
                }
            }
        } else {
            val totalChars = matches.sumOf { it.value.length }.coerceAtLeast(1)
            var cursor = lineStartSec
            for (m in matches) {
                val share = lineDur * (m.value.length.toFloat() / totalChars)
                val end = cursor + max(0.08f, share)
                out.add(RawTimedWord(m.value, cursor, end))
                cursor = end
            }
        }

        // Enforce monotonic non-overlapping word start times
        for (i in 1 until out.size) {
            val prev = out[i - 1]
            val cur = out[i]
            if (cur.startSec < prev.startSec + 0.04f) {
                val ns = prev.startSec + 0.04f
                out[i] = cur.copy(startSec = ns, endSec = max(ns + 0.08f, cur.endSec))
            }
        }
        return out
    }

    private fun buildAutocompletePopup(
        word: SyncedCodeWord,
        typedLen: Int,
        vocab: List<String>,
    ): AutocompletePopup {
        val target = word.text
        val firstCh = target.first().lowercaseChar()
        val sameFirst = vocab.filter { !it.equals(target, ignoreCase = true) && it.isNotEmpty() && it.first().lowercaseChar() == firstCh }
        val others = vocab.filter { !it.equals(target, ignoreCase = true) && (it.isEmpty() || it.first().lowercaseChar() != firstCh) }
        val picked = ArrayList<String>(4)
        picked.add(target)
        for (s in sameFirst) {
            if (picked.size >= 4) break
            picked.add(s)
        }
        for (s in others) {
            if (picked.size >= 4) break
            picked.add(s)
        }
        return AutocompletePopup(
            anchorCol = word.startCol,
            prefixLen = typedLen,
            items = picked,
            selectedIndex = 0,
        )
    }

    // -------------------------------------------------------------------------
    // JS Syntax Tokenizer (port of engine/typography.js: tokenize)
    // -------------------------------------------------------------------------

    private fun tokenizeJs(code: String): Array<SynKind> {
        val n = code.length
        val out = Array(n) { SynKind.VAR }
        var i = 0
        var prevSig = ""

        while (i < n) {
            val c = code[i]
            // Line comment //
            if (c == '/' && i + 1 < n && code[i + 1] == '/') {
                for (k in i until n) out[k] = SynKind.CM
                break
            }
            // Whitespace
            if (c.isWhitespace()) {
                out[i] = SynKind.WS
                i++
                continue
            }
            // String literal
            if (c == '"' || c == '\'' || c == '`') {
                val q = c
                val start = i
                i++
                while (i < n) {
                    if (code[i] == '\\' && i + 1 < n) {
                        i += 2
                        continue
                    }
                    if (code[i] == q) {
                        i++
                        break
                    }
                    i++
                }
                for (k in start until i) out[k] = SynKind.STR
                prevSig = "\"\""
                continue
            }
            // Number
            if (c.isDigit()) {
                val start = i
                while (i < n && (code[i].isDigit() || code[i] == '.' || code[i] == '_')) i++
                for (k in start until i) out[k] = SynKind.NUM
                prevSig = "0"
                continue
            }
            // Identifier / keyword
            if (c.isLetter() || c == '_' || c == '$') {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '$')) i++
                val w = code.substring(start, i)
                var look = i
                while (look < n && code[look] == ' ') look++
                val followedByParen = look < n && code[look] == '('
                val kind = when {
                    w in JS_KEYWORDS -> SynKind.KW
                    w in JS_BOOLEANS -> SynKind.BOOL
                    followedByParen -> SynKind.FN
                    prevSig == "." -> SynKind.PROP
                    prevSig == "function" || prevSig == "class" -> SynKind.FN
                    w.first().isUpperCase() -> SynKind.TYPE
                    else -> SynKind.VAR
                }
                for (k in start until i) out[k] = kind
                prevSig = w
                continue
            }
            // Braces / parens / brackets
            if (c == '{' || c == '}' || c == '(' || c == ')' || c == '[' || c == ']') {
                out[i] = SynKind.BRACE
                prevSig = c.toString()
                i++
                continue
            }
            // Operators
            if (c in "=+-*/%!<>&|?:^~") {
                val start = i
                if (i + 1 < n && ((c == '=' && code[i + 1] == '>') || (c == '=' && code[i + 1] == '=') || (c == '!' && code[i + 1] == '='))) {
                    i += 2
                } else {
                    i++
                }
                for (k in start until i) out[k] = SynKind.OP
                prevSig = code.substring(start, i)
                continue
            }
            // Punctuation
            out[i] = SynKind.P
            prevSig = c.toString()
            i++
        }
        return out
    }

    private fun slugify(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return if (cleaned.isEmpty()) "track" else cleaned.take(22)
    }

    private fun cleanIdent(raw: String): String {
        val s = raw.replace(Regex("[^\\p{L}\\p{N}_]"), "")
        if (s.isEmpty()) return ""
        return if (s.first().isDigit()) "_$s" else s.lowercase()
    }

    private fun smootherstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * x * (x * (x * 6f - 15f) + 10f)
    }

    companion object {
        private val WORD_REGEX = Regex("\\S+")
        private val JS_KEYWORDS = setOf(
            "const", "let", "var", "function", "return", "if", "else", "while", "for", "do",
            "await", "async", "import", "from", "export", "default", "new", "class", "extends",
            "of", "in", "typeof", "try", "catch", "finally", "break", "continue", "switch", "case",
            "throw", "yield", "this", "super", "static",
        )
        private val JS_BOOLEANS = setOf("true", "false", "null", "undefined", "NaN", "Infinity")
    }
}
