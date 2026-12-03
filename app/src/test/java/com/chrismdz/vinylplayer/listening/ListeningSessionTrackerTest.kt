package com.chrismdz.vinylplayer.listening

import com.chrismdz.vinylplayer.listening.domain.EndReason
import com.chrismdz.vinylplayer.listening.domain.ListeningSessionTracker
import com.chrismdz.vinylplayer.listening.domain.Moment
import com.chrismdz.vinylplayer.listening.domain.PlayedMedia
import com.chrismdz.vinylplayer.listening.domain.PlayerHint
import com.chrismdz.vinylplayer.listening.domain.PlayerSnapshot
import com.chrismdz.vinylplayer.listening.domain.SessionUpdate
import com.chrismdz.vinylplayer.listening.domain.TransitionCause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListeningSessionTrackerTest {
    private val updates = mutableListOf<SessionUpdate>()
    private var ids = 0
    private val tracker = ListeningSessionTracker(newSessionId = { "s${++ids}" }, emit = { updates += it })

    private val song = PlayedMedia("q1", "content://media/1", "Uno", "Ana", "Disco", 300_000L)
    private val other = PlayedMedia("q2", "content://media/2", "Dos", "Ana", "Disco", 200_000L)

    private fun state(
        second: Long,
        media: PlayedMedia? = song,
        playing: Boolean = true,
        position: Long = 0L,
        playWhenReady: Boolean = playing,
        ended: Boolean = false,
        failed: Boolean = false,
        speed: Float = 1f,
        hint: PlayerHint = PlayerHint()
    ) = tracker.onState(
        PlayerSnapshot(media, playing, playWhenReady, ended, failed, position, speed),
        hint,
        at(second)
    )

    private fun at(second: Long) = Moment(second * 1_000, 1_000_000 + second * 1_000)

    @Test
    fun pausesAndSeeksAddNoListening() {
        state(0)
        state(60, playing = false, position = 60_000)
        state(90, position = 60_000)
        state(180, position = 210_000, hint = PlayerHint(previousPositionMs = 150_000, seeked = true))
        state(240, playing = false, position = 270_000)

        val last = updates.last()
        assertEquals(210_000L, last.listenedMs)
        assertEquals(1, last.seekCount)
        assertEquals(2, last.pauseCount)
        assertEquals("s1", last.sessionId)
    }

    @Test
    fun bufferingAfterASeekBackIsNotCounted() {
        state(0)
        state(10, playing = false, playWhenReady = true, position = 0, hint = PlayerHint(previousPositionMs = 10_000, seeked = true))
        state(15, position = 0)
        state(25, playing = false)

        assertEquals(20_000L, updates.last().listenedMs)
        assertEquals(1, updates.last().pauseCount)
    }

    @Test
    fun naturalTransitionCompletesAndOpensTheNext() {
        state(0)
        state(300, media = other, hint = PlayerHint(TransitionCause.AUTO, previousPositionMs = 300_000))
        tracker.checkpoint(10_000, at(310))

        assertEquals(EndReason.COMPLETED, updates.first().endReason)
        assertEquals(300_000L, updates.first().listenedMs)
        assertEquals("s2", updates.last().sessionId)
        assertEquals(10_000L, updates.last().listenedMs)
    }

    @Test
    fun repeatingOneSongOpensANewSession() {
        state(0)
        state(300, hint = PlayerHint(TransitionCause.REPEAT, previousPositionMs = 300_000))
        tracker.checkpoint(5_000, at(305))

        assertEquals(listOf("s1", "s2"), updates.map { it.sessionId })
    }

    @Test
    fun reloadingTheQueueKeepsTheSession() {
        state(0)
        state(40, position = 40_000, hint = PlayerHint(TransitionCause.PLAYLIST_CHANGED, previousPositionMs = 40_000))
        // Same song and position under a new queue entry id.
        state(50, media = song.copy(mediaId = "q9"), position = 50_000,
            hint = PlayerHint(TransitionCause.PLAYLIST_CHANGED, previousPositionMs = 50_000))
        tracker.checkpoint(60_000, at(60))

        assertEquals("s1", updates.last().sessionId)
        assertEquals(60_000L, updates.last().listenedMs)
    }

    @Test
    fun duplicateQueueEntryRestartedIsANewListen() {
        state(0)
        state(100, media = song.copy(mediaId = "q9"), position = 0,
            hint = PlayerHint(TransitionCause.PLAYLIST_CHANGED, previousPositionMs = 100_000))

        assertEquals(EndReason.CHANGED, updates.single().endReason)
    }

    @Test
    fun changingSongStopsTheOldCount() {
        state(0)
        state(20, media = other, playing = false, playWhenReady = true,
            hint = PlayerHint(TransitionCause.SEEK, previousPositionMs = 20_000))

        assertEquals(EndReason.SKIPPED, updates.single().endReason)
        assertEquals(20_000L, updates.single().listenedMs)
    }

    @Test
    fun endClearErrorAndDestroyCloseTheSession() {
        state(0)
        state(10, playing = false, ended = true, position = 300_000)
        state(20, playing = false, ended = true)
        state(30)
        state(35, media = null, playing = false)
        state(40)
        state(45, playing = false, failed = true)
        state(50)
        tracker.finish(EndReason.SERVICE_DESTROYED, 8_000, at(58))

        assertEquals(
            listOf(EndReason.COMPLETED, EndReason.STOPPED, EndReason.ERROR, EndReason.SERVICE_DESTROYED),
            updates.mapNotNull { it.endReason }
        )
        assertEquals(8_000L, updates.last().listenedMs)
    }

    @Test
    fun speedCountsClockTimeAndContentSeparately() {
        state(0, speed = 2f)
        tracker.checkpoint(20_000, at(10))

        assertEquals(10_000L, updates.last().listenedMs)
        assertEquals(20_000L, updates.last().contentMs)
        assertNull(updates.last().endReason)
    }
}
