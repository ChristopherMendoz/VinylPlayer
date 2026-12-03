package com.chrismdz.vinylplayer.listening.data

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.chrismdz.vinylplayer.listening.domain.EndReason
import com.chrismdz.vinylplayer.listening.domain.ListeningRules
import com.chrismdz.vinylplayer.listening.domain.ListeningSessionTracker
import com.chrismdz.vinylplayer.listening.domain.Moment
import com.chrismdz.vinylplayer.listening.domain.PlayedMedia
import com.chrismdz.vinylplayer.listening.domain.PlayerHint
import com.chrismdz.vinylplayer.listening.domain.PlayerSnapshot
import com.chrismdz.vinylplayer.listening.domain.TransitionCause

/**
 * Observes the service's player and records what is actually listened to. It only reads from the
 * player; playback behaves exactly as without it.
 */
class PlaybackListeningMonitor(context: Context, private val player: Player) {
    private val rules = ListeningRules.DEFAULT
    private val recorder = ListeningRecorder.get(context)
    private val tracker = ListeningSessionTracker(rules, emit = recorder::record)
    private val handler = Handler(player.applicationLooper)
    private var checkpointScheduled = false

    // Collected from the individual callbacks and consumed once per event batch.
    private var cause: TransitionCause? = null
    private var previousPositionMs: Long? = null
    private var seeked = false

    private val checkpoint = object : Runnable {
        override fun run() {
            checkpointScheduled = false
            tracker.checkpoint(player.currentPosition, now())
            scheduleCheckpoint()
        }
    }

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (previousPositionMs == null) previousPositionMs = oldPosition.positionMs
            if (reason == Player.DISCONTINUITY_REASON_SEEK && oldPosition.mediaItemIndex == newPosition.mediaItemIndex) {
                seeked = true
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            cause = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> TransitionCause.AUTO
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> TransitionCause.REPEAT
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> TransitionCause.SEEK
                else -> TransitionCause.PLAYLIST_CHANGED
            }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            val hint = PlayerHint(cause, previousPositionMs, seeked)
            cause = null
            previousPositionMs = null
            seeked = false
            tracker.onState(snapshot(), hint, now())
            scheduleCheckpoint()
        }
    }

    fun start() {
        recorder.recoverInterrupted()
        player.addListener(listener)
    }

    /** Ends the running session; call while the player is still usable. */
    fun stop() {
        handler.removeCallbacks(checkpoint)
        checkpointScheduled = false
        player.removeListener(listener)
        tracker.finish(EndReason.SERVICE_DESTROYED, player.currentPosition, now())
    }

    private fun scheduleCheckpoint() {
        if (!tracker.isCounting) {
            handler.removeCallbacks(checkpoint)
            checkpointScheduled = false
        } else if (!checkpointScheduled) {
            checkpointScheduled = true
            handler.postDelayed(checkpoint, rules.checkpointIntervalMs)
        }
    }

    private fun snapshot(): PlayerSnapshot {
        val item = player.currentMediaItem
        val uri = item?.localConfiguration?.uri?.toString()
        val media = if (item != null && uri != null) {
            val metadata = item.mediaMetadata
            PlayedMedia(
                mediaId = item.mediaId,
                uri = uri,
                title = metadata.title?.toString().orEmpty(),
                artist = metadata.artist?.toString().orEmpty(),
                album = metadata.albumTitle?.toString().orEmpty(),
                durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            )
        } else null
        return PlayerSnapshot(
            media = media,
            isPlaying = player.isPlaying,
            playWhenReady = player.playWhenReady,
            ended = player.playbackState == Player.STATE_ENDED,
            failed = player.playerError != null,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            speed = player.playbackParameters.speed
        )
    }

    private fun now() = Moment(SystemClock.elapsedRealtime(), System.currentTimeMillis())
}
