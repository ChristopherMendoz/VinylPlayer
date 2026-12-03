package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WrappedCalendarTest {
    private fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    @Test
    fun weeksRunFromMondayAndFollowIsoNumbering() {
        val week = WrappedCalendar.week(date(2026, 12, 6))

        assertEquals("weekly-2026-W49", week.id)
        assertEquals(date(2026, 11, 30), week.start)
        assertEquals(date(2026, 12, 7), week.publishDate)
        assertEquals(date(2026, 12, 14), week.availableUntil)
        // A week across New Year belongs to one ISO year and keeps the days of both.
        assertEquals("weekly-2026-W53", WrappedCalendar.week(date(2027, 1, 2)).id)
    }

    @Test
    fun aWeekIsFeaturedForSevenDays() {
        val week = WrappedCalendar.week(date(2026, 12, 3))

        assertFalse(week.isFeatured(date(2026, 12, 6)))
        assertTrue(week.isFeatured(date(2026, 12, 7)))
        assertTrue(week.isFeatured(date(2026, 12, 13)))
        assertFalse(week.isFeatured(date(2026, 12, 14)))
    }

    @Test
    fun theLaunchYearShowsInDecemberAndStillCountsIt() {
        val year = WrappedCalendar.year(2026)

        assertEquals(date(2026, 12, 31), year.lastDay)
        assertNull(WrappedCalendar.livePeriod(date(2026, 11, 30)))
        assertEquals(year, WrappedCalendar.livePeriod(date(2026, 12, 3)))
        assertEquals(year, WrappedCalendar.featuredYear(date(2026, 12, 31)))
        assertNull(WrappedCalendar.livePeriod(date(2027, 1, 1)))
        assertNull(WrappedCalendar.featuredYear(date(2027, 1, 1)))
        assertTrue(year.isFinished(date(2027, 1, 1)))
    }

    @Test
    fun theYearEndsWithNovemberAndIsFeaturedThroughDecember() {
        val year = WrappedCalendar.year(2027)

        assertEquals(date(2027, 11, 30), year.lastDay)
        assertFalse(date(2027, 12, 1).toEpochDay() in year.epochDays)
        assertNull(WrappedCalendar.featuredYear(date(2027, 11, 30)))
        assertEquals(year, WrappedCalendar.featuredYear(date(2027, 12, 31)))
        assertNull(WrappedCalendar.featuredYear(date(2028, 1, 1)))
        assertNull(WrappedCalendar.livePeriod(date(2027, 12, 15)))
    }

    @Test
    fun everyFinishedPeriodWithListeningIsPublishedOnce() {
        val days = listOf(date(2026, 5, 12), date(2026, 5, 13), date(2026, 6, 2), date(2026, 12, 3)).map { it.toEpochDay() }

        // The launch year is still counting, so it is not stored yet.
        assertEquals(
            listOf("weekly-2026-W20", "weekly-2026-W23", "weekly-2026-W49"),
            WrappedCalendar.finishedPeriods(days, date(2026, 12, 7)).map { it.id }
        )
        assertTrue("yearly-2026" in WrappedCalendar.finishedPeriods(days, date(2027, 1, 1)).map { it.id })
    }

    @Test
    fun decemberAloneMakesNoLaterYear() {
        val days = listOf(date(2027, 12, 3).toEpochDay())

        assertTrue(WrappedCalendar.finishedPeriods(days, date(2028, 1, 4)).none { !it.isWeekly })
    }
}
