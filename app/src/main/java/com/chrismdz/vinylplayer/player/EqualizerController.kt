package com.chrismdz.vinylplayer.player

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.chrismdz.vinylplayer.settings.SettingsPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.ln
import kotlin.math.roundToInt

enum class EqualizerStatus {
    /** No audio session yet: the player has not told which one it plays on. */
    WAITING,
    READY,
    /** The device refused the effect; [EqualizerState.message] says why. */
    UNAVAILABLE
}

/** One band as the device reports it. [level] is in millibels. */
data class EqualizerBand(val index: Int, val centerHz: Int, val level: Int)

data class EqualizerPreset(val id: String, val name: String)

data class EqualizerState(
    val status: EqualizerStatus = EqualizerStatus.WAITING,
    val enabled: Boolean = true,
    val bands: List<EqualizerBand> = emptyList(),
    val minLevel: Int = 0,
    val maxLevel: Int = 0,
    val presets: List<EqualizerPreset> = emptyList(),
    /** [EqualizerController.CUSTOM] when the levels match no preset. */
    val presetId: String = EqualizerController.CUSTOM,
    val message: String? = null
)

/**
 * The equalizer of the music that is playing. It is bound to the ExoPlayer of [PlaybackService],
 * not to any screen: the effect lives as long as that player and follows its audio session, so it
 * keeps working across songs, in the background and when the screen is closed.
 *
 * The state is saved in the settings preferences (`eq_*`) and restored whenever an effect is
 * attached to a session. Everything runs on the main thread, where the player reports.
 */
object EqualizerController {
    const val CUSTOM = "custom"
    private const val TAG = "VinylEqualizer"
    private const val KEY_ENABLED = "eq_enabled"
    private const val KEY_BAND = "eq_band_"
    private const val KEY_BAND_COUNT = "eq_band_count"
    private const val KEY_PRESET = "eq_preset"
    private const val KEY_SUPPORTED = "eq_supported"
    private const val BUILT_IN = "vp:"
    private const val HARDWARE = "hw:"

    /** The 5 reference frequencies the Vinyl presets are drawn on (Hz); other band layouts are interpolated. */
    private val referenceHz = doubleArrayOf(60.0, 230.0, 910.0, 3_600.0, 14_000.0)

    /** Gain of each reference point, as a fraction of 10 dB. */
    private val vinylPresets: List<Triple<String, String, DoubleArray>> = listOf(
        Triple("flat", "Plano", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0)),
        Triple("bass", "Bajos", doubleArrayOf(0.75, 0.45, 0.0, -0.2, -0.2)),
        Triple("treble", "Agudos", doubleArrayOf(-0.2, -0.1, 0.0, 0.45, 0.75)),
        Triple("vocal", "Vocal", doubleArrayOf(-0.25, 0.0, 0.55, 0.65, 0.25)),
        Triple("rock", "Rock", doubleArrayOf(0.5, 0.3, -0.2, 0.35, 0.5)),
        Triple("pop", "Pop", doubleArrayOf(-0.15, 0.25, 0.45, 0.25, -0.1)),
        Triple("classical", "Clásica", doubleArrayOf(0.4, 0.25, -0.1, 0.2, 0.35)),
        Triple("jazz", "Jazz", doubleArrayOf(0.3, 0.2, -0.2, 0.25, 0.4))
    )

    private val mutableState = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = mutableState.asStateFlow()

    private var preferences: SharedPreferences? = null
    private var player: ExoPlayer? = null
    private var effect: Equalizer? = null
    private var sessionId = C.AUDIO_SESSION_ID_UNSET

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) = attach(audioSessionId)

        override fun onPlaybackStateChanged(playbackState: Int) {
            // A safety net: if the effect and the player ever disagree, the player is right.
            if (playbackState == Player.STATE_READY) player?.let { attach(it.audioSessionId) }
        }
    }

    /** The settings screen writes the switch straight to the preferences. */
    private val preferencesListener = SharedPreferences.OnSharedPreferenceChangeListener { shared, key ->
        if (key == KEY_ENABLED) {
            val wanted = shared.getBoolean(KEY_ENABLED, true)
            if (wanted != mutableState.value.enabled) applyEnabled(wanted)
        }
    }

    /** Starts following [player]. Called when the playback service is created. */
    fun bind(context: Context, player: ExoPlayer) {
        unbind()
        val shared = context.applicationContext.getSharedPreferences(SettingsPreferences.PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences = shared
        shared.registerOnSharedPreferenceChangeListener(preferencesListener)
        this.player = player
        player.addListener(playerListener)
        mutableState.value = EqualizerState(enabled = shared.getBoolean(KEY_ENABLED, true))
        attach(player.audioSessionId)
    }

    /** Releases the effect. Called when the playback service is destroyed. */
    fun unbind() {
        player?.removeListener(playerListener)
        player = null
        preferences?.unregisterOnSharedPreferenceChangeListener(preferencesListener)
        releaseEffect()
        sessionId = C.AUDIO_SESSION_ID_UNSET
        mutableState.update { EqualizerState(enabled = it.enabled) }
    }

    fun setEnabled(enabled: Boolean) {
        preferences?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
        applyEnabled(enabled)
    }

    /** Sets one band, in millibels, within the device's range. The effect is not rebuilt. */
    fun setBandLevel(index: Int, level: Int) {
        val current = mutableState.value
        val equalizer = effect ?: return
        if (current.status != EqualizerStatus.READY || index !in current.bands.indices) return
        val value = level.coerceIn(current.minLevel, current.maxLevel)
        try {
            equalizer.setBandLevel(index.toShort(), value.toShort())
        } catch (error: RuntimeException) {
            fail("No se pudo ajustar la banda $index", error)
            return
        }
        val bands = current.bands.map { if (it.index == index) it.copy(level = value) else it }
        commit(current, bands, presetFor(bands.map { it.level }, current))
    }

    fun selectPreset(id: String) {
        val current = mutableState.value
        val equalizer = effect ?: return
        if (current.status != EqualizerStatus.READY) return
        val levels: List<Int> = try {
            when {
                id.startsWith(BUILT_IN) -> {
                    val wanted = builtInLevels(id, current)
                    wanted.forEachIndexed { band, level -> equalizer.setBandLevel(band.toShort(), level.toShort()) }
                    wanted
                }
                id.startsWith(HARDWARE) -> {
                    equalizer.usePreset(id.removePrefix(HARDWARE).toShort())
                    current.bands.map { equalizer.getBandLevel(it.index.toShort()).toInt() }
                }
                else -> return
            }
        } catch (error: RuntimeException) {
            fail("No se pudo aplicar el preajuste $id", error)
            return
        }
        val bands = current.bands.mapIndexed { position, band -> band.copy(level = levels[position]) }
        commit(current, bands, id)
    }

    private fun commit(previous: EqualizerState, bands: List<EqualizerBand>, presetId: String) {
        preferences?.edit()?.apply {
            bands.forEach { putInt(KEY_BAND + it.index, it.level) }
            putInt(KEY_BAND_COUNT, bands.size)
            putString(KEY_PRESET, presetId)
        }?.apply()
        mutableState.value = previous.copy(bands = bands, presetId = presetId, message = null)
    }

    private fun applyEnabled(enabled: Boolean) {
        val equalizer = effect
        if (equalizer == null) {
            mutableState.update { it.copy(enabled = enabled) }
            return
        }
        try {
            val result = equalizer.setEnabled(enabled)
            check(result == AudioEffect.SUCCESS) { "setEnabled devolvió $result" }
            mutableState.update { it.copy(enabled = equalizer.enabled, message = null) }
        } catch (error: RuntimeException) {
            Log.w(TAG, "No se pudo ${if (enabled) "activar" else "desactivar"} el ecualizador", error)
            // The screen shows what the effect really does, not what was asked.
            mutableState.update { it.copy(enabled = runCatching { equalizer.enabled }.getOrDefault(false), message = "El dispositivo no permitió cambiar el ecualizador.") }
        }
    }

    /** Binds an effect to [id] unless it already is, and gives it the saved settings. */
    private fun attach(id: Int) {
        if (id == C.AUDIO_SESSION_ID_UNSET) {
            Log.d(TAG, "El reproductor aún no tiene sesión de audio")
            return
        }
        if (id == sessionId && (effect != null || mutableState.value.status == EqualizerStatus.UNAVAILABLE)) return
        releaseEffect()
        sessionId = id
        val shared = preferences ?: return
        val created = try {
            Equalizer(0, id)
        } catch (error: RuntimeException) {
            fail("El dispositivo no pudo crear el ecualizador en la sesión $id", error)
            return
        }
        effect = created
        try {
            val count = created.numberOfBands.toInt()
            val range = created.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val centers = List(count) { created.getCenterFreq(it.toShort()) / 1_000 }
            val levels = savedLevels(shared, count).map { it.coerceIn(min, max) }
            levels.forEachIndexed { band, level -> created.setBandLevel(band.toShort(), level.toShort()) }
            val enabled = shared.getBoolean(KEY_ENABLED, true)
            check(created.setEnabled(enabled) == AudioEffect.SUCCESS) { "no se pudo ${if (enabled) "activar" else "desactivar"}" }

            val hardware = List(created.numberOfPresets.toInt()) {
                EqualizerPreset(HARDWARE + it, "${created.getPresetName(it.toShort())} (dispositivo)")
            }
            val base = EqualizerState(
                status = EqualizerStatus.READY,
                enabled = created.enabled,
                bands = List(count) { EqualizerBand(it, centers[it], levels[it]) },
                minLevel = min,
                maxLevel = max,
                presets = vinylPresets.map { EqualizerPreset(BUILT_IN + it.first, it.second) } + hardware
            )
            val saved = shared.getString(KEY_PRESET, CUSTOM).orEmpty()
            val keepSaved = saved.startsWith(HARDWARE) && hardware.any { it.id == saved } &&
                shared.getInt(KEY_BAND_COUNT, count) == count
            val presetId = if (keepSaved) saved else presetFor(levels, base)
            mutableState.value = base.copy(presetId = presetId)
            shared.edit().putBoolean(KEY_SUPPORTED, true).apply()
            Log.i(TAG, "Ecualizador en la sesión $id: $count bandas, $min..$max mB, ${hardware.size} preajustes del dispositivo")
        } catch (error: RuntimeException) {
            releaseEffect()
            fail("No se pudo configurar el ecualizador en la sesión $id", error)
        }
    }

    private fun fail(message: String, error: Throwable) {
        Log.w(TAG, message, error)
        mutableState.update {
            it.copy(status = EqualizerStatus.UNAVAILABLE, bands = emptyList(), presets = emptyList(), message = "El dispositivo no admite el ecualizador.")
        }
        preferences?.edit()?.putBoolean(KEY_SUPPORTED, false)?.apply()
    }

    private fun releaseEffect() {
        effect?.release()
        effect = null
    }

    /** Levels saved for a device with [count] bands; saved with another layout, they are spread over this one. */
    private fun savedLevels(shared: SharedPreferences, count: Int): List<Int> {
        // The first version of the screen always stored 5 bands and no count.
        val savedCount = shared.getInt(KEY_BAND_COUNT, 5).coerceAtLeast(1)
        val saved = List(savedCount) { shared.getInt(KEY_BAND + it, 0) }
        if (savedCount == count) return saved
        return List(count) { band ->
            val source = if (count == 1) 0 else (band * (savedCount - 1).toDouble() / (count - 1)).roundToInt()
            saved[source]
        }
    }

    private fun builtInLevels(id: String, state: EqualizerState): List<Int> {
        val gains = vinylPresets.first { BUILT_IN + it.first == id }.third
        return state.bands.map { band ->
            (interpolate(gains, band.centerHz.toDouble()) * 1_000).roundToInt().coerceIn(state.minLevel, state.maxLevel)
        }
    }

    /** Gain at [hz], moving along the reference points by octaves. */
    private fun interpolate(gains: DoubleArray, hz: Double): Double {
        if (hz <= referenceHz.first()) return gains.first()
        if (hz >= referenceHz.last()) return gains.last()
        val upper = referenceHz.indexOfFirst { it >= hz }
        val lower = upper - 1
        val position = (ln(hz) - ln(referenceHz[lower])) / (ln(referenceHz[upper]) - ln(referenceHz[lower]))
        return gains[lower] + (gains[upper] - gains[lower]) * position
    }

    /** The preset whose levels these are, or [CUSTOM]; a preset is never shown when the levels no longer match it. */
    private fun presetFor(levels: List<Int>, state: EqualizerState): String {
        return vinylPresets.map { BUILT_IN + it.first }.firstOrNull { builtInLevels(it, state) == levels } ?: CUSTOM
    }
}
