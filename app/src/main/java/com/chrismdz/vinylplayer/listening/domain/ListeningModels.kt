package com.chrismdz.vinylplayer.listening.domain

/** The item the player is on, as much as the playback layer knows about it. */
data class PlayedMedia(
    /** Queue entry id: identifies one occurrence in the queue, not the song. */
    val mediaId: String,
    val uri: String,
    val title: String,
    /** Raw artist metadata; credits are parsed when the session is stored. */
    val artist: String,
    val album: String,
    /** 0 when unknown. */
    val durationMs: Long
)

/** Player state at one moment. */
data class PlayerSnapshot(
    val media: PlayedMedia?,
    /** True only while audio is actually advancing (not paused, buffering or suppressed). */
    val isPlaying: Boolean,
    val playWhenReady: Boolean,
    val ended: Boolean,
    val failed: Boolean,
    val positionMs: Long,
    val speed: Float = 1f
)

/** Why the player moved to another item since the previous snapshot. */
enum class TransitionCause { AUTO, REPEAT, SEEK, PLAYLIST_CHANGED }

data class PlayerHint(
    val cause: TransitionCause? = null,
    /** Position in the item that was current before a discontinuity. */
    val previousPositionMs: Long? = null,
    val seeked: Boolean = false
)

/** [elapsedMs] is monotonic and measures listening; [wallMs] dates it. */
data class Moment(val elapsedMs: Long, val wallMs: Long)

enum class EndReason {
    COMPLETED,
    SKIPPED,
    CHANGED,
    STOPPED,
    ERROR,
    SERVICE_DESTROYED,
    /** The process died with the session open. */
    INTERRUPTED
}

/**
 * Cumulative state of one session. Every update carries totals rather than increments, so storing the
 * same update twice changes nothing.
 */
data class SessionUpdate(
    val sessionId: String,
    val media: PlayedMedia,
    val startedAtMs: Long,
    val lastActiveAtMs: Long,
    val listenedMs: Long,
    /** Song content covered while playing (listened time × speed). */
    val contentMs: Long,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val pauseCount: Int,
    val seekCount: Int,
    /** Null while the session is still open. */
    val endReason: EndReason?
)
