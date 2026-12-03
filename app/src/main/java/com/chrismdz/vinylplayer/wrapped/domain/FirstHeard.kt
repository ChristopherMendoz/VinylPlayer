package com.chrismdz.vinylplayer.wrapped.domain

import java.time.LocalDate

/** The earliest session of a song that started on one day. */
data class SessionStart(val trackId: Long, val epochDay: Long, val startedAtMs: Long)

/** When each song was first heard in each month of a period, from that period's records only. */
object FirstHeard {
    /**
     * Keyed by month (1–12) and song. [listenedDays] are (song, day) pairs with listening and
     * [sessions] the first start of each song on each day. A day with listening but no session of its
     * own comes from one that began before midnight, so the song was being heard as that day began.
     */
    fun byMonth(
        listenedDays: List<Pair<Long, Long>>,
        sessions: List<SessionStart>,
        dayStartMs: (Long) -> Long
    ): Map<Pair<Int, Long>, Long> {
        val started = sessions.associate { (it.trackId to it.epochDay) to it.startedAtMs }
        val result = HashMap<Pair<Int, Long>, Long>()
        listenedDays.forEach { (trackId, day) ->
            val key = LocalDate.ofEpochDay(day).monthValue to trackId
            val at = started[trackId to day] ?: dayStartMs(day)
            result.merge(key, at, ::minOf)
        }
        return result
    }
}
