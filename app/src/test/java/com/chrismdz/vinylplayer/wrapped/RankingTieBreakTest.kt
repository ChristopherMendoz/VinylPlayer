package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.FirstHeard
import com.chrismdz.vinylplayer.wrapped.domain.MonthlyTotal
import com.chrismdz.vinylplayer.wrapped.domain.SessionStart
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalculator
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RankingTieBreakTest {
    private fun track(id: Long, vararg artists: String) = TrackInfo(
        id, "content://media/$id", "Canción $id", artists.joinToString(", "), "Álbum", null, null, 200_000,
        artists.map { ArtistRef(it.lowercase(), it) }
    )

    private fun row(id: Long, plays: Int, ms: Long, first: Long) = MonthlyTotal(1, id, ms, plays, first)

    @Test
    fun songsGoByPlaysThenTimeThenFirstListen() {
        val tracks = listOf(track(1, "A"), track(2, "B"), track(3, "C"), track(4, "D")).associateBy { it.trackId }
        val stats = WrappedCalculator.period(
            listOf(row(1, 3, 100, 50), row(2, 3, 200, 90), row(3, 3, 200, 10), row(4, 4, 1, 99)), tracks
        )

        assertEquals(listOf(4L, 3L, 2L, 1L), stats.songs.map { it.track.trackId })
        assertEquals(10L, stats.songs[1].firstHeardMs)
    }

    @Test
    fun aCatalogueOutweighsASingleSong() {
        val tracks = listOf(track(1, "X"), track(2, "X"), track(3, "X"), track(4, "Y")).associateBy { it.trackId }
        val stats = WrappedCalculator.period(
            listOf(row(1, 20, 1, 1), row(2, 15, 1, 1), row(3, 10, 1, 1), row(4, 30, 1, 1)), tracks
        )

        assertEquals("x", stats.artists.first().artist.key)
        assertEquals(45.0, stats.artists.first().credit, 0.0)
        assertEquals(4L, stats.songs.first().track.trackId)
    }

    @Test
    fun aCollaborationSharesOnePlay() {
        val tracks = mapOf(1L to track(1, "A", "B", "C"))
        val stats = WrappedCalculator.period(listOf(row(1, 100, 1_000, 1)), tracks)

        assertEquals(100, stats.songs.single().plays)
        assertEquals(100.0, stats.artists.sumOf { it.credit }, 1e-6)
        assertEquals(70.0, stats.artists.first().credit, 1e-3)
    }

    @Test
    fun aYearNeedsFiveArtistsForItsFullTopAndAWeekDoesNot() {
        val tracks = mapOf(1L to track(1, "A"))
        val rows = listOf(row(1, 2, 1_000, 1))
        val year = WrappedCalculator.summary(WrappedCalendar.year(2027), rows, tracks, emptyList())
        val week = WrappedCalculator.summary(WrappedCalendar.week(LocalDate.of(2027, 1, 6)), rows, tracks, emptyList())

        assertFalse(year.hasFullArtistTop)
        assertTrue(week.hasFullArtistTop)
    }

    @Test
    fun firstListenComesFromThePeriodAndCoversSessionsAcrossMidnight() {
        val day = LocalDate.of(2027, 3, 8).toEpochDay()
        val firsts = FirstHeard.byMonth(
            listOf(1L to day, 1L to day + 1, 2L to day + 1),
            listOf(SessionStart(1, day + 1, 999_000), SessionStart(2, day + 1, 500)),
            dayStartMs = { it * 10 }
        )

        assertEquals(day * 10, firsts[3 to 1L])
        assertEquals(500L, firsts[3 to 2L])
    }
}
