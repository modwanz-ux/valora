package com.valora.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Queue items play valora://song/<id>; zaneva://song/<id> and auralys://song/<id> from before the renames are still read. */
class SongUrisTest {
    @Test
    fun newAddressesUseTheValoraScheme() {
        assertEquals("valora://song/dQw4w9WgXcQ", SongUris.song("dQw4w9WgXcQ"))
        assertEquals("valora://song/local:42", SongUris.song("local:42"))
        assertEquals("valora://cached/dQw4w9WgXcQ", SongUris.cached("dQw4w9WgXcQ"))
    }

    @Test
    fun everySchemeIsASongScheme() {
        assertTrue(SongUris.isSongScheme("valora"))
        assertTrue(SongUris.isSongScheme("zaneva"))
        assertTrue(SongUris.isSongScheme("auralys"))
        assertTrue(SongUris.isSongScheme("Valora"))
        assertTrue(SongUris.isSongScheme("Zaneva"))
        assertFalse(SongUris.isSongScheme("https"))
        assertFalse(SongUris.isSongScheme("file"))
        assertFalse(SongUris.isSongScheme(null))
    }
}
