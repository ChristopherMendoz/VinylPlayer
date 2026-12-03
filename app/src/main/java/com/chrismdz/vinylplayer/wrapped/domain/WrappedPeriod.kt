package com.chrismdz.vinylplayer.wrapped.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

enum class WrappedType { WEEKLY, YEARLY }

/**
 * The stretch of local days one summary is about, `[start, end)`, and when it is shown. Days rather
 * than instants: the history files every listen under the local day it happened on, so a later time
 * zone change can't move it to another period.
 */
data class WrappedPeriod(
    val type: WrappedType,
    /** For weeks, the ISO week-based year, which may differ from the calendar year of some of its days. */
    val year: Int,
    /** ISO 8601 week number; null for a year. */
    val week: Int?,
    val start: LocalDate,
    /** First day that no longer belongs to the period. */
    val end: LocalDate,
    /** First day the summary can be seen. Only the launch year is seen before it ends. */
    val publishDate: LocalDate = end
) {
    val isWeekly: Boolean get() = type == WrappedType.WEEKLY

    /** The same period always gets the same id, so it can only be stored once. */
    val id: String get() = if (isWeekly) "weekly-$year-W${week.toString().padStart(2, '0')}" else "yearly-$year"

    val lastDay: LocalDate get() = end.minusDays(1)
    val epochDays: LongRange get() = start.toEpochDay() until end.toEpochDay()

    /** First day it is no longer featured: a week later, or when the new year begins. */
    val availableUntil: LocalDate get() = if (isWeekly) publishDate.plusWeeks(1) else LocalDate.of(year + 1, 1, 1)

    fun isPublished(today: LocalDate): Boolean = !today.isBefore(publishDate)

    fun isFeatured(today: LocalDate): Boolean = isPublished(today) && today.isBefore(availableUntil)

    /** The period is over, so its figures can't change and its summary is stored. */
    fun isFinished(today: LocalDate): Boolean = !today.isBefore(end)

    /** Already visible and still counting: recomputed every time instead of stored. */
    fun isLive(today: LocalDate): Boolean = isPublished(today) && !isFinished(today)
}

/** Every calendar rule of Vinyl Wrapped. */
object WrappedCalendar {
    /** The Monday-to-Sunday week [date] belongs to. */
    fun week(date: LocalDate): WrappedPeriod {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return WrappedPeriod(
            WrappedType.WEEKLY, monday.get(IsoFields.WEEK_BASED_YEAR), monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
            monday, monday.plusWeeks(1)
        )
    }

    /**
     * The year Wrapped arrived in, with only its December left to record. Its summary shows from
     * 1 December like any other, but counts until the year ends. A one-off.
     */
    private const val LAUNCH_YEAR = 2026

    /** The yearly summary covers January to November; December belongs to no year, except in [LAUNCH_YEAR]. */
    fun year(year: Int): WrappedPeriod {
        val start = LocalDate.of(year, Month.JANUARY, 1)
        val december = LocalDate.of(year, Month.DECEMBER, 1)
        val end = if (year == LAUNCH_YEAR) december.plusMonths(1) else december
        return WrappedPeriod(WrappedType.YEARLY, year, null, start, end, publishDate = december)
    }

    fun previous(period: WrappedPeriod): WrappedPeriod =
        if (period.isWeekly) week(period.start.minusWeeks(1)) else year(period.year - 1)

    /** The week whose summary is featured on [today]: the last one that ended. */
    fun featuredWeek(today: LocalDate): WrappedPeriod = week(today.minusWeeks(1))

    /** The year whose summary is featured on [today]; only during December. */
    fun featuredYear(today: LocalDate): WrappedPeriod? = year(today.year).takeIf { it.isFeatured(today) }

    fun nextWeeklyPublication(today: LocalDate): LocalDate = week(today).publishDate

    fun nextYearlyPublication(today: LocalDate): LocalDate =
        year(today.year).publishDate.takeIf { today.isBefore(it) } ?: year(today.year + 1).publishDate

    /** The summary that is visible on [today] while still counting, if any. */
    fun livePeriod(today: LocalDate): WrappedPeriod? = year(today.year).takeIf { it.isLive(today) }

    /**
     * Every finished period that has listening, oldest publication first. Periods without a single
     * recorded day don't get a summary.
     */
    fun finishedPeriods(recordedDays: Collection<Long>, today: LocalDate): List<WrappedPeriod> {
        val days = recordedDays.map(LocalDate::ofEpochDay)
        val weeks = days.map(::week)
        val years = days.map { year(it.year) to it }.filter { (period, day) -> day.isBefore(period.end) }.map { it.first }
        return (weeks + years).distinct().filter { it.isFinished(today) }.sortedWith(compareBy({ it.publishDate }, { it.id }))
    }
}
