package com.valora.music.feature.playlists

import com.valora.music.core.seal.SealTestVault
import com.valora.music.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Shared playlist links `<server>/p/<CODE>` (contract b56 3.3): tolerant reading, nothing else accepted. */
class PlaylistShareLinksTest {
    @get:Rule val vault = SealTestVault.rule()

    @Test
    fun theLinkGivesItsCode() {
        assertEquals("K7P2QX9M", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9M"))
        assertEquals("lower case code", "K7P2QX9M", PlaylistCodes.fromLink("https://srv.valora.id/p/k7p2qx9m"))
        assertEquals("host in capitals", "K7P2QX9M", PlaylistCodes.fromLink("HTTPS://SRV.VALORA.ID/p/K7P2QX9M"))
        assertEquals("trailing slash", "K7P2QX9M", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9M/"))
        assertEquals("query", "K7P2QX9M", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9M?utm_source=wa"))
        assertEquals("fragment", "K7P2QX9M", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9M#top"))
        assertEquals("http", "K7P2QX9M", PlaylistCodes.fromLink("http://srv.valora.id/p/K7P2QX9M"))
        assertEquals("without scheme", "K7P2QX9M", PlaylistCodes.fromLink("srv.valora.id/p/K7P2QX9M"))
        assertEquals("spaces around", "K7P2QX9M", PlaylistCodes.fromLink("  https://srv.valora.id/p/K7P2QX9M \n"))
    }

    @Test
    fun invalidCodesAndOtherLinksAreRefused() {
        assertNull("too short", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9"))
        assertNull("too long", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9MM"))
        assertNull("O is not in the alphabet", PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9O"))
        assertNull("no code", PlaylistCodes.fromLink("https://srv.valora.id/p/"))
        assertNull("a room link", PlaylistCodes.fromLink("https://srv.valora.id/r/K7P2QX9M"))
        assertNull("a Titik Temu link", PlaylistCodes.fromLink("https://srv.valora.id/t/K7P2QX9M"))
        assertNull("other host", PlaylistCodes.fromLink("https://evil.example/p/K7P2QX9M"))
        assertNull("look-alike host", PlaylistCodes.fromLink("https://srv.valora.id.evil.example/p/K7P2QX9M"))
        assertNull("deeper path", PlaylistCodes.fromLink("https://srv.valora.id/px/K7P2QX9M"))
        assertNull("a YouTube playlist", PlaylistCodes.fromLink("https://music.youtube.com/playlist?list=PL123"))
        assertNull(PlaylistCodes.fromLink(null))
        assertNull(PlaylistCodes.fromLink("https://srv.valora.id/p/" + "A".repeat(600)))
    }

    @Test
    fun theLinkIsFoundInsideSharedText() {
        assertEquals("K7P2QX9M", PlaylistCodes.findIn("Dengar playlist Pagi di Valora: https://srv.valora.id/p/K7P2QX9M"))
        assertEquals("with a query, mid-sentence", "K7P2QX9M", PlaylistCodes.findIn("cek srv.valora.id/p/k7p2qx9m?x=1 ya"))
        assertNull("a room invite is not a playlist", PlaylistCodes.findIn("Dengar bersama aku di Valora: https://srv.valora.id/r/K7P2QX9M"))
        assertNull("no link", PlaylistCodes.findIn("Playlist Pagi, kodenya K7P2QX9M"))
        assertNull(PlaylistCodes.findIn(null))
    }

    @Test
    fun theLinkOfACodeAndItsRoute() {
        assertEquals("https://srv.valora.id/p/K7P2QX9M", PlaylistCodes.link("K7P2QX9M"))
        assertEquals(Route.Feature(PlaylistScreens.SHARED, mapOf("code" to "K7P2QX9M")), PlaylistLinks.routeFor("https://srv.valora.id/p/k7p2qx9m/"))
        assertEquals(Route.Feature(PlaylistScreens.SHARED, mapOf("code" to "K7P2QX9M")), PlaylistLinks.routeForText("Dengar playlist Pagi di Valora: https://srv.valora.id/p/K7P2QX9M"))
        assertNull(PlaylistLinks.routeFor("https://srv.valora.id/r/K7P2QX9M"))
    }

    @Test
    fun aClosedVaultReadsAndWritesNoLink() {
        SealTestVault.closed()
        assertNull(PlaylistCodes.link("K7P2QX9M"))
        assertNull(PlaylistCodes.fromLink("https://srv.valora.id/p/K7P2QX9M"))
        assertNull(PlaylistCodes.findIn("https://srv.valora.id/p/K7P2QX9M"))
    }
}
