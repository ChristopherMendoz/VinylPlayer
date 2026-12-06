package com.chrismdz.vinylplayer.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.chrismdz.vinylplayer.listening.data.PlaybackListeningMonitor
import com.chrismdz.vinylplayer.settings.SettingsPreferences

class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var listeningMonitor: PlaybackListeningMonitor? = null
    private val settingsPreferences by lazy { getSharedPreferences("vinylplayer_settings", MODE_PRIVATE) }
    private val settingsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == SettingsPreferences.PAUSE_ON_DISCONNECT_KEY) applyNoisyHandling()
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this, SpectrumRenderersFactory(this)).build()
        applyNoisyHandling()
        listeningMonitor = PlaybackListeningMonitor(this, player!!).also { it.start() }
        // Follows the player's audio session for as long as this service lives.
        EqualizerController.bind(this, player!!)
        SleepTimerController.bind(player!!)
        settingsPreferences.registerOnSharedPreferenceChangeListener(settingsListener)
        mediaSession = MediaSession.Builder(this, player!!).build()
    }

    /** Pauses when headphones are unplugged or disconnected, so the music doesn't jump to the speaker. */
    private fun applyNoisyHandling() {
        player?.setHandleAudioBecomingNoisy(settingsPreferences.getBoolean(SettingsPreferences.PAUSE_ON_DISCONNECT_KEY, true))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        settingsPreferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        EqualizerController.unbind()
        SleepTimerController.unbind()
        // Before releasing the player: the monitor reads the final position.
        listeningMonitor?.stop()
        listeningMonitor = null
        mediaSession?.release()
        player?.release()
        mediaSession = null
        player = null
        super.onDestroy()
    }
}

/**
 * The default renderers, with the spectrum analyzer in the audio pipeline. The audio itself is not
 * changed: the analyzer only watches the buffers on their way to the speaker.
 */
@OptIn(UnstableApi::class)
private class SpectrumRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(AudioSpectrum.processor))
            .build()
}
