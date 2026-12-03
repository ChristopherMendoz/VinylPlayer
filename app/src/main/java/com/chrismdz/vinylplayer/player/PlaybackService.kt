package com.chrismdz.vinylplayer.player

import android.media.audiofx.Equalizer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.chrismdz.vinylplayer.listening.data.PlaybackListeningMonitor
import com.chrismdz.vinylplayer.settings.SettingsPreferences

class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var equalizer: Equalizer? = null
    private var listeningMonitor: PlaybackListeningMonitor? = null
    private val equalizerPreferences by lazy { getSharedPreferences("vinylplayer_settings", MODE_PRIVATE) }
    private val equalizerListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "eq_enabled" || key?.startsWith("eq_band_") == true) applyEqualizer()
        if (key == SettingsPreferences.PAUSE_ON_DISCONNECT_KEY) applyNoisyHandling()
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build()
        applyNoisyHandling()
        listeningMonitor = PlaybackListeningMonitor(this, player!!).also { it.start() }
        equalizer = runCatching {
            Equalizer(0, player!!.audioSessionId).apply { enabled = true }
        }.getOrNull()
        equalizerPreferences.edit().putBoolean("eq_supported", equalizer != null).apply()
        equalizerPreferences.registerOnSharedPreferenceChangeListener(equalizerListener)
        applyEqualizer()
        mediaSession = MediaSession.Builder(this, player!!).build()
    }

    /** Pauses when headphones are unplugged or disconnected, so the music doesn't jump to the speaker. */
    private fun applyNoisyHandling() {
        player?.setHandleAudioBecomingNoisy(equalizerPreferences.getBoolean(SettingsPreferences.PAUSE_ON_DISCONNECT_KEY, true))
    }

    private fun applyEqualizer() {
        val effect = equalizer ?: return
        runCatching { effect.enabled = equalizerPreferences.getBoolean("eq_enabled", true) }
        val bands = effect.numberOfBands.toInt()
        for (index in 0 until bands.coerceAtMost(5)) {
            val value = equalizerPreferences.getInt("eq_band_$index", 0).coerceIn(-1000, 1000)
            runCatching { effect.setBandLevel(index.toShort(), value.toShort()) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        equalizerPreferences.unregisterOnSharedPreferenceChangeListener(equalizerListener)
        equalizer?.release()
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
