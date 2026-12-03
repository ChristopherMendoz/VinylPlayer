package com.chrismdz.vinylplayer.listening.domain

import java.util.UUID
import kotlin.math.abs

/**
 * Turns player snapshots into listening sessions. Time is counted only between a snapshot that is
 * playing and the next one, so pauses, buffering and seeks never add listening.
 *
 * Not thread safe: feed it from the player's thread.
 */
class ListeningSessionTracker(
    private val rules: ListeningRules = ListeningRules.DEFAULT,
    private val newSessionId: () -> String = { UUID.randomUUID().toString() },
    private val emit: (SessionUpdate) -> Unit
) {
    private class Session(
        val id: String,
        var media: PlayedMedia,
        val startedAtMs: Long,
        val startPositionMs: Long,
        var lastPositionMs: Long,
        var lastActiveAtMs: Long
    ) {
        var listenedMs = 0L
        var contentMs = 0.0
        var pauseCount = 0
        var seekCount = 0
    }

    private var session: Session? = null

    /** Monotonic time of the last accrual while playing; null while not playing. */
    private var playingSince: Long? = null
    private var speed = 1f
    private var playWhenReady = false

    val isCounting: Boolean get() = playingSince != null

    fun onState(snapshot: PlayerSnapshot, hint: PlayerHint, now: Moment) {
        // Time up to now belongs to whatever was playing, at the speed it was playing.
        accrue(now)
        val wasPlayWhenReady = playWhenReady
        val wasCounting = playingSince != null
        playWhenReady = snapshot.playWhenReady
        speed = snapshot.speed

        session?.let { current -> closeIfReplaced(current, snapshot, hint) }
        session?.let { current ->
            current.media = snapshot.media ?: current.media
            current.lastPositionMs = snapshot.positionMs
            if (hint.seeked) current.seekCount++
            if (wasPlayWhenReady && !snapshot.playWhenReady && !snapshot.ended) current.pauseCount++
        }

        val media = snapshot.media
        when {
            snapshot.ended -> close(EndReason.COMPLETED, snapshot.positionMs)
            snapshot.failed -> close(EndReason.ERROR, snapshot.positionMs)
            snapshot.isPlaying && media != null -> {
                if (session == null) {
                    session = Session(
                        id = newSessionId(),
                        media = media,
                        startedAtMs = now.wallMs,
                        startPositionMs = snapshot.positionMs,
                        lastPositionMs = snapshot.positionMs,
                        lastActiveAtMs = now.wallMs
                    )
                }
                if (playingSince == null) playingSince = now.elapsedMs
            }
            else -> {
                playingSince = null
                // Save as soon as playback stops advancing; the process may not live much longer.
                if (wasCounting) publish(null)
            }
        }
    }

    /** Saves the running session without ending it. */
    fun checkpoint(positionMs: Long, now: Moment) {
        if (playingSince == null) return
        accrue(now)
        session?.lastPositionMs = positionMs
        publish(null)
    }

    fun finish(reason: EndReason, positionMs: Long?, now: Moment) {
        accrue(now)
        close(reason, positionMs)
    }

    private fun closeIfReplaced(current: Session, snapshot: PlayerSnapshot, hint: PlayerHint) {
        val previousPosition = hint.previousPositionMs ?: current.lastPositionMs
        val media = snapshot.media
        when {
            media == null -> close(EndReason.STOPPED, previousPosition)
            hint.cause == TransitionCause.AUTO || hint.cause == TransitionCause.REPEAT ->
                close(EndReason.COMPLETED, hint.previousPositionMs ?: current.media.durationMs)
            media.uri != current.media.uri ->
                close(if (hint.cause == TransitionCause.SEEK) EndReason.SKIPPED else EndReason.CHANGED, previousPosition)
            // Same song in another queue entry: only a restart elsewhere in the song is a new listen.
            media.mediaId != current.media.mediaId && !continues(previousPosition, snapshot.positionMs) ->
                close(EndReason.CHANGED, previousPosition)
        }
    }

    private fun continues(previousMs: Long, currentMs: Long): Boolean =
        previousMs > rules.continuityToleranceMs && abs(currentMs - previousMs) <= rules.continuityToleranceMs

    private fun accrue(now: Moment) {
        val since = playingSince ?: return
        playingSince = now.elapsedMs
        val current = session ?: return
        val delta = (now.elapsedMs - since).coerceAtLeast(0L)
        current.listenedMs += delta
        current.contentMs += delta * speed.toDouble()
        if (delta > 0) current.lastActiveAtMs = now.wallMs
    }

    private fun close(reason: EndReason, positionMs: Long?) {
        val current = session
        playingSince = null
        if (current == null) return
        positionMs?.let { current.lastPositionMs = it }
        publish(reason)
        session = null
    }

    private fun publish(reason: EndReason?) {
        val current = session ?: return
        emit(
            SessionUpdate(
                sessionId = current.id,
                media = current.media,
                startedAtMs = current.startedAtMs,
                lastActiveAtMs = current.lastActiveAtMs,
                listenedMs = current.listenedMs,
                contentMs = current.contentMs.toLong(),
                startPositionMs = current.startPositionMs.coerceAtLeast(0L),
                endPositionMs = current.lastPositionMs.coerceAtLeast(0L),
                pauseCount = current.pauseCount,
                seekCount = current.seekCount,
                endReason = reason
            )
        )
    }
}
