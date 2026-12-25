package com.valora.music.feature.share.studio

/**
 * Natural-language Prompt Command Parser for VALORA Typography Coding.
 *
 * Supports combined or single directives in Bahasa Indonesia & English:
 * - Aspect Ratio: `9:16`, `16:9`, `1:1`
 * - Camera Intensity: `intensity: low/medium/high` (or `kamera kalem/sedang/heboh`)
 * - Particles: `particles: none/low/medium/high` (or `tanpa partikel`, `particles: subtle/moderate`)
 * - Clip Range / Duration: `0:30-1:00`, `1:00-2:00`, `full song` / `lagu penuh`
 * - Render Mode: `draft`, `final`
 * - Lyric Timing Offset: `geser lirik 0.3 detik lebih lambat`, `geser lirik 0.25s lebih cepat`, `offset: +200ms`
 * - Theme Switch: preset names (`midnight-neon`, `sakura-light`, `matrix-terminal`, `sunset-retro`,
 *   `ocean-calm`, `mono-paper`, `candy-pop`) OR free-text custom theme (`dark neon purple`, `#ff8800 retro`).
 */
internal object CodingPromptParser {

    data class ParseOutcome(
        val updatedConfig: MusicVideoConfig,
        val appliedSummary: String,
    )

    private val rangeRegex = Regex("""(\d{1,2}):(\d{2})\s*[-–to]+\s*(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE)
    private val intensityRegex = Regex("""intensity\s*[:=]\s*(low|medium|med|high|kalem|sedang|heboh)""", RegexOption.IGNORE_CASE)
    private val particlesRegex = Regex("""particles?\s*[:=]\s*(none|off|low|subtle|medium|moderate|high)""", RegexOption.IGNORE_CASE)
    private val offsetSecRegex = Regex("""(?:geser\s+lirik|offset)\s*[:=]?\s*([+-]?\d+(?:[.,]\d+)?)\s*(ms|detik|s)?\s*(lebih\s+lambat|lambat|lebih\s+cepat|cepat)?""", RegexOption.IGNORE_CASE)
    private val aspectRegex = Regex("""\b(9:16|16:9|1:1|4:5)\b""")
    private val renderModeRegex = Regex("""\b(draft|final)\b""", RegexOption.IGNORE_CASE)

    fun applyPrompt(
        prompt: String,
        current: MusicVideoConfig,
        songDurationMs: Long,
    ): ParseOutcome {
        val raw = prompt.trim()
        if (raw.isEmpty()) {
            return ParseOutcome(current, "")
        }

        var cfg = current
        var coding = current.codingConfig
        var remaining = raw
        val notes = ArrayList<String>()

        // 1. Aspect ratio (`9:16`, `16:9`, `1:1`)
        aspectRegex.find(remaining)?.let { m ->
            val ar = when (m.groupValues[1]) {
                "16:9" -> VideoAspectRatio.LANDSCAPE_16_9
                "1:1" -> VideoAspectRatio.SQUARE_1_1
                "4:5" -> VideoAspectRatio.PORTRAIT_4_5
                else -> VideoAspectRatio.PORTRAIT_9_16
            }
            cfg = cfg.copy(aspectRatio = ar)
            notes.add("Rasio ${ar.badge}")
            remaining = remaining.replace(m.value, " ")
        }

        // 2. Camera intensity (`intensity: low/medium/high`)
        intensityRegex.find(remaining)?.let { m ->
            val inten = when (m.groupValues[1].lowercase()) {
                "low", "kalem" -> CodingCameraIntensity.LOW
                "high", "heboh" -> CodingCameraIntensity.HIGH
                else -> CodingCameraIntensity.MEDIUM
            }
            coding = coding.copy(cameraIntensity = inten)
            notes.add("Kamera ${inten.label}")
            remaining = remaining.replace(m.value, " ")
        }

        // 3. Particles (`particles: none/low/medium/high`)
        particlesRegex.find(remaining)?.let { m ->
            val lvl = when (m.groupValues[1].lowercase()) {
                "none", "off" -> CodingParticleLevel.NONE
                "low", "subtle" -> CodingParticleLevel.SUBTLE
                "high" -> CodingParticleLevel.HIGH
                else -> CodingParticleLevel.MODERATE
            }
            coding = coding.copy(particleLevel = lvl)
            notes.add("Partikel ${lvl.label}")
            remaining = remaining.replace(m.value, " ")
        }
        if (Regex("""\b(tanpa\s+partikel|tanpa\s+konfeti|no\s+particles?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(remaining)) {
            coding = coding.copy(particleLevel = CodingParticleLevel.NONE)
            notes.add("Partikel None")
            remaining = remaining.replace(Regex("""\b(tanpa\s+partikel|tanpa\s+konfeti|no\s+particles?)\b""", RegexOption.IGNORE_CASE), " ")
        }

        // 4. Time range (`0:30-1:00`) or `full song`
        val safeSongMs = songDurationMs.coerceAtLeast(15_000L)
        val rangeMatch = rangeRegex.find(remaining)
        if (rangeMatch != null) {
            val sMin = rangeMatch.groupValues[1].toLongOrNull() ?: 0L
            val sSec = rangeMatch.groupValues[2].toLongOrNull() ?: 0L
            val eMin = rangeMatch.groupValues[3].toLongOrNull() ?: 0L
            val eSec = rangeMatch.groupValues[4].toLongOrNull() ?: 30L
            val startMs = ((sMin * 60L + sSec) * 1000L).coerceIn(0L, safeSongMs - 5_000L)
            val endMs = ((eMin * 60L + eSec) * 1000L).coerceIn(startMs + 5_000L, safeSongMs)
            val durSec = ((endMs - startMs) / 1000L).toInt().coerceAtLeast(5)
            cfg = cfg.copy(fullSong = false, startMs = startMs, durationSec = durSec)
            notes.add("Durasi ${rangeMatch.value}")
            remaining = remaining.replace(rangeMatch.value, " ")
        } else if (Regex("""\b(full\s*song|lagu\s+penuh)\b""", RegexOption.IGNORE_CASE).containsMatchIn(remaining)) {
            cfg = cfg.copy(fullSong = true)
            notes.add("Full Song")
            remaining = remaining.replace(Regex("""\b(full\s*song|lagu\s+penuh)\b""", RegexOption.IGNORE_CASE), " ")
        }

        // 5. Render mode (`draft` / `final`)
        renderModeRegex.find(remaining)?.let { m ->
            val mode = if (m.groupValues[1].equals("draft", ignoreCase = true)) {
                CodingRenderMode.DRAFT
            } else {
                CodingRenderMode.FINAL
            }
            coding = coding.copy(renderMode = mode)
            notes.add("Mode ${mode.label}")
            remaining = remaining.replace(m.value, " ")
        }

        // 6. Lyric offset (`geser lirik 0.3 detik lebih lambat` / `offset: -200ms`)
        offsetSecRegex.find(remaining)?.let { m ->
            val rawNum = m.groupValues[1].replace(',', '.').toFloatOrNull()
            if (rawNum != null) {
                val unit = m.groupValues[2].lowercase()
                val dir = m.groupValues[3].lowercase()
                var deltaMs = if (unit == "ms") rawNum.toLong() else (rawNum * 1000f).toLong()
                if ("cepat" in dir && deltaMs > 0L) deltaMs = -deltaMs
                val newOffset = (coding.lyricOffsetMs + deltaMs).coerceIn(-2000L, 2000L)
                coding = coding.copy(lyricOffsetMs = newOffset)
                notes.add(String.format("Offset lirik %+.2fs", newOffset / 1000f))
                remaining = remaining.replace(m.value, " ")
            }
        }

        // 7. Theme directive (strip filler phrases like "ganti tema menjadi", "ubah tema ke", etc.)
        val cleanedTheme = remaining
            .replace(Regex("""\b(ganti\s+tema|ubah\s+tema|pakai\s+tema|menjadi|jadi|tanpa\s+mengubah.*|without\s+changing.*)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[,;]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (cleanedTheme.isNotEmpty()) {
            val lower = cleanedTheme.lowercase()
            val matchedPreset = CodingThemeId.entries.firstOrNull { preset ->
                lower == preset.id || lower == preset.label.lowercase() || lower.contains(preset.id)
            }
            if (matchedPreset != null && (lower == matchedPreset.id || lower == matchedPreset.label.lowercase() || remaining.length < 40)) {
                coding = coding.copy(themeId = matchedPreset, customThemePrompt = "")
                notes.add("Tema ${matchedPreset.label}")
            } else {
                coding = coding.copy(customThemePrompt = cleanedTheme)
                notes.add("Tema \"$cleanedTheme\"")
            }
        }

        val finalCfg = cfg.copy(codingConfig = coding)
        val summary = if (notes.isEmpty()) "Tema diperbarui" else notes.joinToString(" · ")
        return ParseOutcome(finalCfg, summary)
    }
}
