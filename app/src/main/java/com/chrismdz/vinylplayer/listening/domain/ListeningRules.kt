package com.chrismdz.vinylplayer.listening.domain

/** Every threshold of the listening history, in one place. */
data class ListeningRules(
    /** Effective listening needed for a valid play. */
    val validPlayMs: Long = 30_000L,
    /** Share of a song shorter than [validPlayMs] that must be covered. */
    val shortSongRatio: Double = 0.8,
    /** Slack for songs barely longer than the threshold, so a full listen always counts. */
    val completionSlackMs: Long = 1_000L,
    /** Sessions with less listening than this are not stored. */
    val minStoredMs: Long = 1_000L,
    /** How often a playing session is saved; also the most that an unexpected kill can lose. */
    val checkpointIntervalMs: Long = 10_000L,
    /** Same song in a new queue entry within this distance of the old position is the same listen. */
    val continuityToleranceMs: Long = 5_000L,
    /** A restored session continues an interrupted one within this distance… */
    val resumePositionToleranceMs: Long = 15_000L,
    /** …and this age. */
    val resumeWindowMs: Long = 24 * 60 * 60 * 1_000L
) {
    /** [listenedMs] is wall-clock listening, [contentMs] the song content covered meanwhile. */
    fun isValidPlay(listenedMs: Long, contentMs: Long, durationMs: Long): Boolean = when {
        durationMs <= 0L -> listenedMs >= validPlayMs
        // Short songs are judged on content, so playing them faster doesn't make them uncountable.
        durationMs < validPlayMs -> listenedMs > 0L && contentMs >= (durationMs * shortSongRatio).toLong()
        else -> listenedMs >= minOf(validPlayMs, durationMs - completionSlackMs)
    }

    companion object {
        val DEFAULT = ListeningRules()
    }
}
