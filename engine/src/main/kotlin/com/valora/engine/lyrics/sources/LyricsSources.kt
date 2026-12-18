package com.valora.engine.lyrics.sources

import com.valora.engine.YouTubeMusic
import com.valora.engine.lyrics.LyricsHttp
import com.valora.engine.lyrics.LyricsSource

/** Every lyrics source Valora knows, ready to hand to [com.valora.engine.lyrics.LyricsFinder]. */
object LyricsSources {
    fun all(http: LyricsHttp, youtube: YouTubeMusic): List<LyricsSource> =
        listOf(
            BetterLyricsSource(http),
            BiniLyricsSource(http),
            LrcRedSource(http),
            LrcLibSource(http),
            SimpMusicSource(http),
            UnisonSource(http),
            KuGouSource(http),
            PaxsenixSource(http),
            LyricsPlusSource(http),
            ZemerSource(http),
            YouTubeSubtitlesSource(youtube, http),
            YouTubeMusicLyricsSource(youtube),
        )
}
