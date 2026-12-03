package com.chrismdz.vinylplayer.wrapped.ui

import com.chrismdz.vinylplayer.wrapped.domain.MinutesStatsData
import com.chrismdz.vinylplayer.wrapped.domain.WrappedPeriod
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal object WrappedFormat {
    private val spanish = Locale("es", "ES")

    fun number(value: Long): String = NumberFormat.getIntegerInstance(spanish).format(value)

    fun minutes(ms: Long): Long = ms / 60_000L

    fun hours(ms: Long): String = NumberFormat.getNumberInstance(spanish)
        .apply { maximumFractionDigits = 1 }
        .format(ms / 3_600_000.0)

    fun duration(ms: Long): String {
        val total = minutes(ms)
        return when {
            total < 1 -> "menos de 1 min"
            total < 60 -> "$total min"
            else -> "${number(total / 60)} h ${total % 60} min"
        }
    }

    fun plays(count: Int): String = if (count == 1) "1 reproducción" else "${number(count.toLong())} reproducciones"

    /** Weighted plays, with one decimal. */
    fun credit(credit: Double): String = NumberFormat.getNumberInstance(spanish)
        .apply { maximumFractionDigits = 1 }
        .format(credit)

    fun share(share: Float): String {
        val percent = (share * 100).roundToInt()
        return if (percent < 1 && share > 0f) "<1 %" else "$percent %"
    }

    fun month(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL, spanish)
        .replaceFirstChar { it.titlecase(spanish) }

    fun monthShort(month: Int): String = month(month).take(1)

    /** "1 de enero". */
    fun dayAndMonth(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d 'de' MMMM", spanish))

    /** "3 dic". */
    fun dateShort(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM", spanish)).removeSuffix(".")

    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm", spanish))

    fun day(epochDay: Long): String = LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", spanish))

    /** "22 may". */
    fun dayShort(epochDay: Long): String = LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d MMM", spanish)).removeSuffix(".")

    fun differentDays(count: Int): String = if (count == 1) "un día" else "$count días diferentes"

    /** "14 de agosto". */
    fun dayAndMonthOf(epochDay: Long): String = LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d 'de' MMMM", spanish))

    /**
     * What the minutes add up to, in days or, short of one, in hours. Cut off rather than rounded, so
     * it never claims more than was listened; null under an hour.
     */
    fun nonStop(data: MinutesStatsData): String? {
        val hours = data.totalMinutes / 60.0
        if (hours < 1) return null
        val inDays = data.equivalentDays >= 1
        val value = if (inDays) data.equivalentDays else hours
        val text = NumberFormat.getNumberInstance(spanish).apply {
            maximumFractionDigits = 1
            roundingMode = RoundingMode.DOWN
        }.format(value)
        val unit = if (inDays) { if (text == "1") "día seguido" else "días seguidos" }
        else { if (text == "1") "hora seguida" else "horas seguidas" }
        return "Eso equivale a $text $unit"
    }

    // --- Periods -------------------------------------------------------------------------------------

    private fun date(day: LocalDate, pattern: String): String =
        day.format(DateTimeFormatter.ofPattern(pattern, spanish)).replace(".", "")

    /** "2026" or "Semana 49". */
    fun periodName(period: WrappedPeriod): String = if (period.isWeekly) "Semana ${period.week}" else period.year.toString()

    /** "30 nov – 6 dic 2026" or "enero – noviembre 2027". */
    fun periodRange(period: WrappedPeriod): String {
        if (!period.isWeekly) return "${months(period)} ${period.year}"
        val start = date(period.start, if (period.start.year == period.lastDay.year) "d MMM" else "d MMM yyyy")
        return "$start – ${date(period.lastDay, "d MMM yyyy")}"
    }

    /** The months a year counts: "enero – noviembre". */
    fun months(period: WrappedPeriod): String =
        "${month(period.start.monthValue)} – ${month(period.lastDay.monthValue)}".lowercase(spanish)

    fun badge(period: WrappedPeriod): String =
        if (period.isWeekly) "WEEKLY WRAPPED · SEMANA ${period.week}" else "VINYL WRAPPED · ${period.year}"

    fun title(period: WrappedPeriod): String =
        if (period.isWeekly) "Weekly Wrapped · Semana ${period.week}" else "Vinyl Wrapped ${period.year}"

    /** "tu semana" or "tu año". */
    fun yours(period: WrappedPeriod): String = if (period.isWeekly) "tu semana" else "tu año"

    /** "lunes 7 de diciembre". */
    fun weekdayDate(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", spanish))

    fun weekday(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.FULL, spanish)

    /** Whether the history began after the period had started. */
    fun startsMidPeriod(summary: WrappedSummary): Boolean =
        summary.recordingSinceDay?.let { it > summary.period.start.toEpochDay() } == true

    /** "Registro desde …" when the history starts partway through the period; null when it covers it. */
    fun coverage(summary: WrappedSummary): String? {
        val since = summary.recordingSinceDay ?: return null
        return if (startsMidPeriod(summary)) "Registro desde el ${day(since)}" else null
    }

    fun comparison(summary: WrappedSummary): String? {
        val comparison = summary.comparison ?: return null
        val change = ((summary.total.listenedMs - comparison.previousListenedMs) * 100.0 / comparison.previousListenedMs).roundToInt()
        val reference = if (summary.isWeekly) "la semana anterior" else "${months(summary.period)} de ${summary.year - 1}"
        return when {
            change > 0 -> "$change % más que en $reference"
            change < 0 -> "${-change} % menos que en $reference"
            else -> "Igual que en $reference"
        }
    }

    /** The comparison of a week, or why there is none. */
    fun weekComparison(summary: WrappedSummary): String =
        comparison(summary) ?: "Sin una semana anterior completa y con música para comparar"

    /** Change against the previous month, only when both are recorded. */
    fun monthComparison(summary: WrappedSummary, month: Int): String? {
        if (month <= 1) return null
        val since = summary.recordingSinceDay ?: return null
        if (since > LocalDate.of(summary.year, month - 1, 1).toEpochDay()) return null
        val previous = summary.months.getOrNull(month - 2)?.stats?.listenedMs ?: return null
        if (previous <= 0) return null
        val current = summary.months.getOrNull(month - 1)?.stats?.listenedMs ?: return null
        val change = ((current - previous) * 100.0 / previous).roundToInt()
        return "${if (change >= 0) "+" else ""}$change % respecto a ${WrappedFormat.month(month - 1).lowercase(spanish)}"
    }
}
