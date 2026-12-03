package com.chrismdz.vinylplayer.wrapped.domain

private const val MS_PER_MINUTE = 60_000L
private const val MINUTES_PER_DAY = 1440.0

/** What the listening time story shows; taken from the period summary, never recalculated apart. */
data class MinutesStatsData(
    val year: Int,
    val listenedMs: Long,
    val plays: Int,
    val distinctSongs: Int,
    /** 1–12 and its listening, or null when nothing was listened. */
    val busiestMonth: Int?,
    val busiestMonthMs: Long,
    val recordDay: DayRecord?,
    /** Standing among other listeners. Always null: there is no population to compare with. */
    val listenerPercentile: Int? = null
) {
    val totalMinutes: Long get() = listenedMs / MS_PER_MINUTE

    /** Days of uninterrupted music the whole minutes add up to. */
    val equivalentDays: Double get() = totalMinutes / MINUTES_PER_DAY

    companion object {
        fun from(summary: WrappedSummary) = MinutesStatsData(
            year = summary.year,
            listenedMs = summary.total.listenedMs,
            plays = summary.total.plays,
            distinctSongs = summary.total.distinctSongs,
            busiestMonth = summary.busiestMonth,
            busiestMonthMs = summary.busiestMonth?.let { summary.months.getOrNull(it - 1)?.stats?.listenedMs } ?: 0L,
            recordDay = summary.recordDay
        )
    }
}
