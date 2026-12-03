package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.data.parseArtistCredits
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRole
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRoles
import com.chrismdz.vinylplayer.wrapped.domain.MonthlyTotal
import com.chrismdz.vinylplayer.wrapped.domain.ReleaseInfo
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalculator
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedMethodology
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedMethodologyTest {
    private var nextId = 0L

    private fun song(
        artist: String,
        title: String? = null,
        album: String = "",
        albumArtist: String? = null,
        release: ReleaseInfo = ReleaseInfo()
    ): TrackInfo {
        val id = ++nextId
        return TrackInfo(
            id, "content://media/$id", title ?: "Pista $id", artist, album, albumArtist,
            album.ifEmpty { null }, 200_000,
            parseArtistCredits(artist).map { ArtistRef(it.artistId, it.name) }, release
        )
    }

    private fun stats(vararg plays: Pair<TrackInfo, Int>, month: Int = 1) = WrappedCalculator.period(
        plays.map { MonthlyTotal(month, it.first.trackId, it.second * 200_000L, it.second) },
        plays.associate { it.first.trackId to it.first }
    )

    /** An album of [length] tracks (null: tags without total) where track n was played plays[n] times. */
    private fun album(name: String, length: Int?, plays: List<Int>) = plays.mapIndexed { index, count ->
        song("Ana", album = name, release = ReleaseInfo(trackNumber = index + 1, trackTotal = length)) to count
    }.toTypedArray()

    private fun roles(track: TrackInfo) = ArtistRoles.resolve(track).map { it.artist.name to it.role }

    // Case A
    @Test
    fun aSingleArtistGetsTheWholeCredit() {
        val artist = stats(song("Ana") to 10).artists.single()

        assertEquals(10.0, artist.credit, 0.0)
        assertEquals(10, artist.plays)
    }

    // Case B
    @Test
    fun theMainArtistOutweighsAFeaturedGuest() {
        val artists = stats(song("Ana feat. Beto") to 100).artists

        assertEquals(listOf("Ana" to 70.0, "Beto" to 30.0), artists.map { it.artist.name to it.credit })
        assertEquals(listOf(100, 100), artists.map { it.plays })
    }

    // Cases C and D
    @Test
    fun aCollaborationIsOneSongPlayAndDividedArtistCredit() {
        val result = stats(song("Kanye West, Travis Scott, Playboi Carti, travis scott") to 100)

        assertEquals(100, result.songs.single().plays)
        assertEquals(100, result.plays)
        assertEquals(
            listOf("Kanye West" to 70.0, "Playboi Carti" to 15.0, "Travis Scott" to 15.0),
            result.artists.map { it.artist.name to it.credit }
        )
    }

    @Test
    fun featuredGuestsWeighLessThanCoArtistsAndNothingIsLostToRounding() {
        val credits = ArtistRoles.resolve(song("Ana, Beto, Carla", title = "Tema (feat. Carla)"))
        val shares = ArtistRoles.split(credits, WrappedMethodology.DEFAULT)

        assertTrue(shares.getValue("ana") > shares.getValue("beto"))
        assertTrue(shares.getValue("beto") > shares.getValue("carla"))
        assertEquals(ArtistRoles.UNITS_PER_PLAY, shares.values.sum())
    }

    @Test
    fun rolesComeFromTagsAndTitleNotFromTheAlphabet() {
        assertEquals(
            listOf("Zoe" to ArtistRole.PRIMARY, "Ana" to ArtistRole.COLLABORATOR),
            roles(song("Zoe, Ana"))
        )
        assertEquals(
            listOf("Zoe" to ArtistRole.PRIMARY, "Beto" to ArtistRole.FEATURED, "Carla" to ArtistRole.FEATURED),
            roles(song("Zoe (feat. Beto, Carla)"))
        )
        assertEquals(
            listOf("Zoe" to ArtistRole.PRIMARY, "Beto" to ArtistRole.FEATURED, "Carla" to ArtistRole.FEATURED),
            roles(song("Zoe", title = "Tema [ft. Beto & Carla]"))
        )
        // The album's owner is the main artist even when written second.
        assertEquals(
            listOf("Ana" to ArtistRole.PRIMARY, "Zoe" to ArtistRole.COLLABORATOR),
            roles(song("Zoe, Ana", albumArtist = "Ana"))
        )
        assertEquals(listOf("Little Feat" to ArtistRole.PRIMARY), roles(song("Little Feat")))
    }

    // Cases E and F
    @Test
    fun anEvenlyPlayedAlbumBeatsOneCarriedByASingleTrack() {
        val hit = album("Éxito", 10, listOf(200, 1, 1, 1, 1, 1, 1))
        val whole = album("Entero", 10, List(10) { 5 })
        val albums = stats(*hit, *whole).albums

        assertEquals(listOf("Entero", "Éxito"), albums.map { it.name })
        assertTrue(albums[0].plays < albums[1].plays)
    }

    @Test
    fun anAlbumNeedsSeventyPercentOrFifteenTracks() {
        assertTrue(stats(*album("Seis", 10, List(6) { 3 })).albums.isEmpty())
        assertEquals(7, stats(*album("Siete", 10, List(7) { 1 })).albums.single().distinctTracks)
        assertTrue(stats(*album("Largo", 40, List(14) { 1 })).albums.isEmpty())
        assertEquals(1, stats(*album("Largo", 40, List(15) { 1 })).albums.size)
    }

    // Case G
    @Test
    fun anUnknownLengthIsNeverInvented() {
        assertTrue(stats(*album("Sin total", null, List(6) { 4 })).albums.isEmpty())
        val ranked = stats(*album("Sin total", null, List(7) { 1 })).albums.single()
        assertNull(ranked.totalTracks)
        // A second disc without its own total leaves the length unknown.
        val discs = (1..8).map {
            song("Ana", album = "Doble", release = ReleaseInfo(it, if (it <= 4) 1 else 2, if (it <= 4) 12 else null, 2)) to 1
        }
        assertNull(stats(*discs.toTypedArray()).albums.single().totalTracks)
    }

    @Test
    fun singlesEpsAndCompilationsAreNotAlbums() {
        assertTrue(stats(*album("Corto", 6, List(6) { 9 })).albums.isEmpty())
        assertTrue(stats(*album("Tema - Single", null, List(8) { 1 })).albums.isEmpty())
        val compilation = (1..10).map { song("Ana", album = "Grandes", release = ReleaseInfo(it, trackTotal = 10, compilation = true)) to 1 }
        assertTrue(stats(*compilation.toTypedArray()).albums.isEmpty())
        val various = (1..10).map { song("Ana", album = "Mezcla", albumArtist = "Various Artists") to 1 }
        assertTrue(stats(*various.toTypedArray()).albums.isEmpty())
    }

    @Test
    fun releaseIdentifiersKeepEditionsApart() {
        val editions = listOf("uno", "dos").flatMap { id ->
            (1..8).map { song("Ana", album = "Disco", release = ReleaseInfo(it, trackTotal = 8, releaseId = id)) to 1 }
        }
        val albums = stats(*editions.toTypedArray()).albums

        assertEquals(2, albums.size)
        assertEquals(2, albums.map { it.key }.distinct().size)
    }

    // Case H
    @Test
    fun monthsAndYearUseTheSameRules() {
        val track = song("Ana, Beto")
        val rows = listOf(MonthlyTotal(1, track.trackId, 200_000, 10), MonthlyTotal(2, track.trackId, 200_000, 10))
        val year = WrappedCalculator.summary(WrappedCalendar.year(2026), rows, mapOf(track.trackId to track), emptyList())

        assertEquals(listOf(14.0, 6.0), year.total.artists.map { it.credit })
        assertEquals(listOf(7.0, 3.0), year.months[0].stats.artists.map { it.credit })
        assertEquals(listOf(7.0, 3.0), year.months[1].stats.artists.map { it.credit })
    }

    @Test
    fun numbersAreReadFromSlashedTags() {
        val info = ReleaseInfo.fromTags("3/12", null, "1/2", null, " ABC ", "Album", "1")

        assertEquals(ReleaseInfo(3, 1, 12, 2, "abc", "album", true), info)
    }
}
