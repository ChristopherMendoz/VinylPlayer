package com.chrismdz.vinylplayer.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.chrismdz.vinylplayer.player.AudioSpectrum
import kotlin.math.exp
import kotlin.math.sin

/** Seconds the bars take to rise to a louder band and to fall back to a quieter one. */
private const val RISE_SECONDS = 0.04f
private const val FALL_SECONDS = 0.14f

/**
 * The spectrum of the music, eased frame by frame, for every visualizer on the screen to draw. One
 * instance feeds them all, so the analysis and the smoothing are done once. [frame] changes with
 * every new picture; read it while drawing to redraw without recomposing.
 */
@Stable
internal class SmoothedSpectrum {
    val heights = FloatArray(AudioSpectrum.BANDS) { resting(it) }
    var frame by mutableIntStateOf(0)
        internal set

    companion object {
        /** The calm shape the bars have when nothing is sounding or the audio cannot be analysed; not random. */
        fun resting(band: Int): Float = 0.22f + 0.10f * sin(band * 0.6f)
    }
}

/**
 * Follows the audio while [enabled] and [playing]. With every visualizer off ([enabled] false) it
 * takes no analysis at all. Paused, the bars stay as they were; a new [songKey] starts them calm.
 */
@Composable
internal fun rememberSmoothedSpectrum(enabled: Boolean, playing: Boolean, songKey: Any?): SmoothedSpectrum {
    val spectrum = remember(songKey) { SmoothedSpectrum() }
    val active = enabled && playing
    DisposableEffect(active) {
        if (active) AudioSpectrum.acquire()
        onDispose { if (active) AudioSpectrum.release() }
    }
    LaunchedEffect(active, spectrum) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1_000_000_000f
            last = now
            val bands = AudioSpectrum.bandsAt(SystemClock.uptimeMillis())
            val heights = spectrum.heights
            for (band in heights.indices) {
                val target = bands?.get(band) ?: SmoothedSpectrum.resting(band)
                val response = if (target > heights[band]) RISE_SECONDS else FALL_SECONDS
                heights[band] += (target - heights[band]) * (1f - exp(-seconds / response))
            }
            spectrum.frame++
        }
    }
    return spectrum
}
