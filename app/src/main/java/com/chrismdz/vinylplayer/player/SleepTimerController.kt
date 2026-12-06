package com.chrismdz.vinylplayer.player

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SleepTimerMode { NONE, COUNTDOWN, END_OF_TRACK }

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.NONE,
    /** [SystemClock.elapsedRealtime] at which a countdown ends. */
    val endsAtMs: Long = 0L,
    /** How many times a timer has stopped the music; lets others react to the stop. */
    val completions: Int = 0
)

/**
 * The only sleep timer. It is bound to the ExoPlayer of [PlaybackService], so it keeps working with
 * the screen closed or the app in the background, and there can never be two at once.
 *
 * - A countdown pauses the player when its time is over.
 * - "End of track" uses the player's own pause-at-end-of-item: the player stops by itself when the
 *   song really ends. Skipping, seeking, pausing or changing song do not trigger it, and the next
 *   song of the queue never starts.
 */
object SleepTimerController {
    const val MAX_MINUTES = 720
    private const val TAG = "VinylSleepTimer"

    private val mutableState = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = mutableState.asStateFlow()

    private var player: ExoPlayer? = null
    private var scope: CoroutineScope? = null
    private var countdown: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (mutableState.value.mode == SleepTimerMode.END_OF_TRACK &&
                !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
            ) {
                finish()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // The last song of the queue ends without a next item to pause before.
            if (mutableState.value.mode == SleepTimerMode.END_OF_TRACK && playbackState == Player.STATE_ENDED) finish()
        }
    }

    fun bind(player: ExoPlayer) {
        unbind()
        this.player = player
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        player.addListener(playerListener)
    }

    /** Called when the service dies: nothing is left to stop, so the timer ends with it. */
    fun unbind() {
        countdown?.cancel()
        countdown = null
        player?.run {
            removeListener(playerListener)
            pauseAtEndOfMediaItems = false
        }
        player = null
        scope?.cancel()
        scope = null
        mutableState.update { it.copy(mode = SleepTimerMode.NONE, endsAtMs = 0L) }
    }

    /** Starts a countdown of [minutes], replacing any timer. False when it cannot start. */
    fun startCountdown(minutes: Int): Boolean {
        val activePlayer = player ?: return false
        val activeScope = scope ?: return false
        if (minutes !in 1..MAX_MINUTES) return false
        clear(activePlayer)
        val duration = minutes * 60_000L
        val endsAt = SystemClock.elapsedRealtime() + duration
        mutableState.update { it.copy(mode = SleepTimerMode.COUNTDOWN, endsAtMs = endsAt) }
        countdown = activeScope.launch {
            delay(duration)
            Log.i(TAG, "Fin del temporizador de $minutes min")
            activePlayer.pause()
            finish()
        }
        return true
    }

    /** Stops the music when the current song ends. False when there is no song. */
    fun startEndOfTrack(): Boolean {
        val activePlayer = player ?: return false
        if (activePlayer.currentMediaItem == null) return false
        clear(activePlayer)
        activePlayer.pauseAtEndOfMediaItems = true
        mutableState.update { it.copy(mode = SleepTimerMode.END_OF_TRACK, endsAtMs = 0L) }
        return true
    }

    fun cancel() {
        player?.let(::clear)
        mutableState.update { it.copy(mode = SleepTimerMode.NONE, endsAtMs = 0L) }
    }

    /** The timer did its job. */
    private fun finish() {
        player?.let(::clear)
        mutableState.update { it.copy(mode = SleepTimerMode.NONE, endsAtMs = 0L, completions = it.completions + 1) }
    }

    private fun clear(player: ExoPlayer) {
        countdown?.cancel()
        countdown = null
        player.pauseAtEndOfMediaItems = false
    }
}
