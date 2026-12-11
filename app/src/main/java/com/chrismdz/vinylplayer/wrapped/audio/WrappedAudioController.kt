package com.chrismdz.vinylplayer.wrapped.audio

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.chrismdz.vinylplayer.wrapped.domain.PreviewRotation
import com.chrismdz.vinylplayer.wrapped.domain.PreviewSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class PreviewPhase { IDLE, LOADING, PLAYING, UNAVAILABLE }

data class PreviewState(
    val cueKey: String? = null,
    val phase: PreviewPhase = PreviewPhase.IDLE,
    val title: String? = null,
    /** What sounds is background music, not the card's own song. */
    val ambient: Boolean = false,
    val artist: String = ""
)

private enum class Outcome { UNPLAYABLE, FAILED, ENDED, INTERRUPTED }

/**
 * Plays everything heard in Vinyl Wrapped, one thing at a time: the song a card is about or, when
 * there is none or it is over, background music from the year. It uses a short-lived player of its
 * own, with no media session.
 * The playback service never sees them, so they can't reach the queue, the saved session or the
 * listening history. Use from the main thread; call [close] when Wrapped is left.
 */
class WrappedAudioController(
    context: Context,
    private val main: MainPlayback,
    private val rotation: PreviewRotation,
    private val settings: PreviewSettings = PreviewSettings()
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var job: Job? = null
    private var cue: PreviewCue? = null
    private var suspended = false
    private var closed = false
    /** Files that failed to play; not tried again while Wrapped stays open. */
    private val broken = HashSet<String>()

    /** The background music of the year on screen. */
    var ambience: Ambience? = null

    var state by mutableStateOf(PreviewState())
        private set

    /** 0–1 through the current fragment. */
    var progress by mutableFloatStateOf(0f)
        private set

    var muted by mutableStateOf(false)
        private set

    init {
        scope.launch {
            var wasPlaying: Boolean? = null
            main.isPlaying.distinctUntilChanged().collect { playing ->
                // The user started their music from the notification or a headset: it wins.
                if (wasPlaying == false && playing && !muted) {
                    muted = true
                    stopSound()
                    main.release(resume = false)
                }
                wasPlaying = playing
            }
        }
    }

    /** The card now on screen. Asking again for the same card changes nothing. */
    fun show(next: PreviewCue) {
        if (closed) return
        val same = cue?.key == next.key && state.cueKey == next.key && state.phase != PreviewPhase.IDLE
        cue = next
        if (!same) start()
    }

    /** A view without a song of its own is on screen. */
    fun ambient(view: String) {
        val music = ambience
        if (music == null) leave() else show(music.cue(view))
    }

    /** Nothing should sound. */
    fun leave() {
        cue = null
        stopSound()
    }

    fun replay() = start()

    /** Turning sound off gives the user their own music back. */
    fun toggleMuted() {
        muted = !muted
        if (muted) {
            stopSound()
            main.release(resume = true)
        } else {
            start()
        }
    }

    /** The app is no longer in front: silence and free the decoder. The user's music stays paused. */
    fun suspendSound() {
        suspended = true
        stopSound()
        player?.release()
        player = null
    }

    fun resumeSound() {
        if (!suspended) return
        suspended = false
        start()
    }

    fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        player?.release()
        player = null
        // Only after the fragment is gone, so both never sound at once.
        main.release(resume = true)
    }

    private fun stopSound() {
        job?.cancel()
        job = null
        player?.stop()
        player?.clearMediaItems()
        progress = 0f
        state = PreviewState()
    }

    private fun start() {
        val current = cue ?: return
        if (closed || suspended || muted) return
        job?.cancel()
        state = PreviewState(current.key, PreviewPhase.LOADING)
        job = scope.launch {
            fadeOutPrevious()
            progress = 0f
            delay(current.settleMs ?: settings.settleMs)
            if (current.continuous) {
                playBackground(current.key, current)
                return@launch
            }
            if (!current.ambient && playOwnSong(current) == Outcome.INTERRUPTED) {
                interrupted()
                return@launch
            }
            // No view stays silent: background music follows, or stands in for a missing song.
            val music = if (current.ambient) current else ambience?.cue(FOLLOW_UP)
            playBackground(current.key, music)
        }
    }

    /** The card's own song: the first of its files that opens. */
    private suspend fun playOwnSong(current: PreviewCue): Outcome {
        val ordered = rotation.order(current.group, candidatesOf(current)) { it.uri }
        for (track in ordered.take(settings.maxAttempts)) {
            val outcome = play(current, track, current.key)
            if (outcome != Outcome.UNPLAYABLE) return outcome
        }
        return Outcome.UNPLAYABLE
    }

    /** Random songs of the year, one after another, until the view changes. */
    private suspend fun playBackground(viewKey: String, music: PreviewCue?) {
        val songs = if (music == null) emptyList() else candidatesOf(music)
        var failures = 0
        while (music != null && failures < MAX_FAILURES) {
            val track = rotation.order(music.group, songs.filterNot { it.uri in broken }) { it.uri }.firstOrNull() ?: break
            when (play(music, track, viewKey)) {
                Outcome.ENDED -> failures = 0
                Outcome.UNPLAYABLE, Outcome.FAILED -> {
                    broken += track.uri
                    failures++
                }
                Outcome.INTERRUPTED -> {
                    interrupted()
                    return
                }
            }
        }
        state = PreviewState(viewKey, PreviewPhase.UNAVAILABLE)
    }

    private suspend fun candidatesOf(source: PreviewCue): List<PreviewTrack> = try {
        source.candidates()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }

    /**
     * Another app took the audio or the headphones were unplugged: stay quiet until asked, so the
     * next view doesn't start on the speaker.
     */
    private fun interrupted() {
        muted = true
        progress = 0f
        state = PreviewState()
        main.release(resume = false)
    }

    private suspend fun fadeOutPrevious() {
        val active = player ?: return
        if (active.isPlaying) {
            val from = active.volume
            for (step in FADE_STEPS - 1 downTo 0) {
                active.volume = from * step / FADE_STEPS
                delay(FRAME_MS / 2)
            }
        }
        active.stop()
        active.clearMediaItems()
    }

    /** Plays [track] as [source] asks, for the view [viewKey]; returns when it stops sounding. */
    private suspend fun play(source: PreviewCue, track: PreviewTrack, viewKey: String): Outcome {
        val active = player ?: createPlayer().also { player = it }
        active.volume = 0f
        active.playWhenReady = false
        active.repeatMode = if (source.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        val start = settings.startMs(track.durationMs)
        active.setMediaItem(MediaItem.fromUri(track.uri), start)
        active.prepare()
        val ready = withTimeoutOrNull(PREPARE_TIMEOUT_MS) {
            while (active.playerError == null && active.playbackState != Player.STATE_READY &&
                active.playbackState != Player.STATE_ENDED
            ) delay(FRAME_MS)
            active.playerError == null && active.playbackState == Player.STATE_READY
        } == true
        if (!ready) {
            active.stop()
            active.clearMediaItems()
            return Outcome.UNPLAYABLE
        }
        // The user's music is paused only once there is something to hear instead.
        main.hold()
        rotation.markHeard(source.group, track.uri)
        val timing = source.fadeInMs?.let { settings.copy(fadeInMs = it) } ?: settings
        state = PreviewState(viewKey, PreviewPhase.PLAYING, track.title, source.ambient, track.artist)
        active.play()
        if (source.loop) keepLooping(active, timing, start) else playThrough(active, timing, wholeSong = (source.ambient || source.continuous) && !source.fragments)
        // playWhenReady turns false if another app takes the audio or headphones are unplugged.
        val outcome = when {
            active.playerError != null -> Outcome.FAILED
            !active.playWhenReady -> Outcome.INTERRUPTED
            else -> Outcome.ENDED
        }
        active.stop()
        active.clearMediaItems()
        progress = 0f
        return outcome
    }

    /** One pass with fades: a fragment, or with [wholeSong] everything from the starting point. */
    private suspend fun playThrough(active: ExoPlayer, timing: PreviewSettings, wholeSong: Boolean) {
        val from = active.currentPosition
        val duration = active.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        val length = if (wholeSong) duration - from else minOf(timing.snippetMs, duration - from)
        while (active.playWhenReady && active.playerError == null && active.playbackState != Player.STATE_ENDED) {
            val elapsed = active.currentPosition - from
            if (elapsed >= length) break
            active.volume = timing.volume(elapsed, length)
            progress = (elapsed.toFloat() / length).coerceIn(0f, 1f)
            val fading = elapsed < timing.fadeInMs || length - elapsed < timing.fadeOutMs + WATCH_MS
            delay(if (fading) FRAME_MS else WATCH_MS)
        }
    }

    /** Fades in once and then only watches: returns if the audio is taken away or fails. */
    private suspend fun keepLooping(active: ExoPlayer, timing: PreviewSettings, from: Long) {
        var fadedIn = false
        while (active.playWhenReady && active.playerError == null && active.playbackState != Player.STATE_ENDED) {
            val position = active.currentPosition
            if (!fadedIn) {
                val elapsed = (position - from).coerceAtLeast(0L)
                active.volume = timing.volume(elapsed, Long.MAX_VALUE)
                fadedIn = elapsed >= timing.fadeInMs
                if (fadedIn) active.volume = 1f
            }
            val duration = active.duration
            progress = if (duration != C.TIME_UNSET && duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            delay(if (fadedIn) WATCH_MS else FRAME_MS)
        }
    }

    /** Unplugging the headphones silences Wrapped, and the user's music stays paused. */
    private val headphonesListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY || muted) return
            muted = true
            stopSound()
            main.release(resume = false)
        }
    }

    private fun createPlayer(): ExoPlayer {
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(appContext)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { it.addListener(headphonesListener) }
    }

    private companion object {
        const val FRAME_MS = 40L
        const val WATCH_MS = 100L
        const val FADE_STEPS = 6
        const val PREPARE_TIMEOUT_MS = 4_000L
        const val MAX_FAILURES = 8
        const val FOLLOW_UP = "follow-up"
    }
}
