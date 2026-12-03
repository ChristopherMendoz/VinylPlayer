package com.chrismdz.vinylplayer.listening

import com.chrismdz.vinylplayer.listening.domain.ListeningRules
import com.chrismdz.vinylplayer.listening.domain.PlayedMedia
import com.chrismdz.vinylplayer.listening.domain.TrackIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningRulesTest {
    private val rules = ListeningRules.DEFAULT

    @Test
    fun longSongsNeedThirtySeconds() {
        assertFalse(rules.isValidPlay(29_999, 29_999, 200_000))
        assertTrue(rules.isValidPlay(30_000, 30_000, 200_000))
        assertTrue(rules.isValidPlay(30_000, 30_000, 0))
        assertTrue(rules.isValidPlay(29_200, 29_200, 30_000))
    }

    @Test
    fun shortSongsNeedMostOfTheirContent() {
        assertFalse(rules.isValidPlay(15_000, 15_000, 20_000))
        assertTrue(rules.isValidPlay(16_000, 16_000, 20_000))
        assertTrue(rules.isValidPlay(8_000, 16_000, 20_000))
    }

    private fun media(title: String = "Uno", artist: String = "Ana", album: String = "Disco", duration: Long = 200_000) =
        PlayedMedia("q", "content://media/1", title, artist, album, duration)

    @Test
    fun editedTagsKeepTheSongButAReusedUriDoesNot() {
        assertTrue(TrackIdentity.isSameFile("Uno", "Ana", "Disco", 200_000, media(title = "Uno (remaster)")))
        assertFalse(TrackIdentity.isSameFile("Uno", "Ana", "Disco", 200_000, media(duration = 180_000)))
        assertFalse(TrackIdentity.isSameFile("Uno", "Ana", "Disco", 200_000, media("Otra", "Beto", "Otro")))
    }

    @Test
    fun equalTitlesAndAlbumNamesStayApart() {
        assertNotEquals(
            TrackIdentity.fingerprint("Uno", "Ana", "Disco", 200_000),
            TrackIdentity.fingerprint("Uno", "Beto", "Disco", 200_000)
        )
        assertNotEquals(TrackIdentity.albumKey("Éxitos", null, "Ana"), TrackIdentity.albumKey("Éxitos", null, "Beto"))
        assertEquals(
            TrackIdentity.albumKey("Mezcla", "Varios", "Ana"),
            TrackIdentity.albumKey("MEZCLA", "varios", "Beto")
        )
        assertEquals(TrackIdentity.albumKey("Disco", null, "Ana, Beto"), TrackIdentity.albumKey("Disco", null, "Ana"))
        assertNull(TrackIdentity.albumKey("Álbum desconocido", null, "Ana"))
        assertNull(TrackIdentity.albumKey("  ", null, "Ana"))
    }
}
