package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.DayRecord
import com.chrismdz.vinylplayer.wrapped.domain.MonthlyTotal
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalculator
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WrappedCalculatorTest {
    private val ana = ArtistRef("ana", "Ana")
    private val beto = ArtistRef("beto", "Beto")

    private fun track(id: Long, albumKey: String?, vararg artists: ArtistRef) = TrackInfo(
        id, "content://media/$id", "Canción $id", artists.joinToString(", ") { it.name }, albumKey ?: "",
        null, albumKey, 200_000, artists.toList()
    )

    private val tracks = listOf(track(1, "a", ana), track(2, "b", ana, beto), track(3, null, beto)).associateBy { it.trackId }

    private val rows = listOf(
        MonthlyTotal(1, 1, 600_000, 2),
        MonthlyTotal(2, 2, 300_000, 5),
        MonthlyTotal(2, 3, 900_000, 1)
    )

    @Test
    fun songsRankByPlays() {
        val stats = WrappedCalculator.period(rows, tracks)

        assertEquals(listOf(2L, 1L, 3L), stats.songs.map { it.track.trackId })
        assertEquals(1_800_000L, stats.listenedMs)
        assertEquals(8, stats.plays)
    }

    @Test
    fun artistsShareEachPlayWithoutLosingTheRealCount() {
        val stats = WrappedCalculator.period(rows, tracks)

        assertEquals(listOf("ana" to 7, "beto" to 6), stats.artists.map { it.artist.key to it.plays })
        assertEquals(listOf(5.5, 2.5), stats.artists.map { it.credit })
        assertEquals(stats.plays.toDouble(), stats.artists.sumOf { it.credit }, 1e-9)
        assertEquals(listOf(2L, 1L), stats.artists.first().topSongs.map { it.track.trackId })
    }

    @Test
    fun filesWithoutAnArtistTagDoNotRankAsAnArtist() {
        val untagged = track(4, null, ArtistRef("<unknown>", "<unknown>"))
        val stats = WrappedCalculator.period(listOf(MonthlyTotal(1, 4, 60_000, 1)), mapOf(4L to untagged))

        assertTrue(stats.artists.isEmpty())
        assertEquals(1, stats.songs.size)
    }

    @Test
    fun songsWithoutAValidPlayAreNotRanked() {
        val stats = WrappedCalculator.period(listOf(MonthlyTotal(1, 1, 20_000, 0)), tracks)

        assertTrue(stats.songs.isEmpty())
        assertTrue(stats.artists.isEmpty())
        assertTrue(stats.albums.isEmpty())
        assertEquals(20_000L, stats.listenedMs)
    }

    @Test
    fun yearRunsFromJanuaryToNovemberAndHasABusiestMonth() {
        val year = WrappedCalculator.summary(WrappedCalendar.year(2027), rows, tracks, emptyList())

        assertEquals(11, year.months.size)
        // Any heard song feeds the ambient music, ranked or not, once each.
        assertEquals(listOf(1L, 2L, 3L), year.heard.map { it.trackId })
        assertEquals(2, year.busiestMonth)
        assertNull(WrappedCalculator.summary(WrappedCalendar.year(2025), emptyList(), emptyMap(), emptyList()).busiestMonth)
    }

    @Test
    fun weekHasSevenDaysAndNoMonths() {
        val week = WrappedCalendar.week(LocalDate.of(2026, 12, 3))
        val day = LocalDate.of(2026, 12, 3).toEpochDay()
        val summary = WrappedCalculator.summary(week, rows, tracks, listOf(DayRecord(day, 5_000)))

        assertEquals(7, summary.days.size)
        assertEquals(day, summary.recordDay?.epochDay)
        assertTrue(summary.months.isEmpty())
    }

    @Test
    fun comparisonNeedsTheHistoryToCoverThePreviousPeriod() {
        val recording = LocalDate.of(2026, 12, 3).toEpochDay()

        assertNull(WrappedCalculator.comparisonRange(WrappedCalendar.week(LocalDate.of(2026, 12, 7)), recording))
        assertEquals(
            LocalDate.of(2026, 12, 7).toEpochDay(),
            WrappedCalculator.comparisonRange(WrappedCalendar.week(LocalDate.of(2026, 12, 14)), recording)?.first
        )
        val year = WrappedCalculator.comparisonRange(WrappedCalendar.year(2028), LocalDate.of(2027, 1, 5).toEpochDay())
        assertEquals(LocalDate.of(2027, 11, 30).toEpochDay(), year?.last)
    }
}
