package com.chrismdz.vinylplayer.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The spectrum of the music being played, taken from the audio the player itself decodes.
 *
 * Instead of an `android.media.audiofx.Visualizer`, which needs the RECORD_AUDIO permission and a
 * session id, a [TeeAudioProcessor] sits in the ExoPlayer's audio pipeline and sees every PCM
 * buffer on its way to the speaker without changing it. It works only while something is looking
 * ([acquire]), and the analysis (a 1024-point FFT about 30 times a second) is small enough to run
 * on the playback thread.
 *
 * Each result is stored with the time it was made; the screen asks for the one that is sounding now,
 * a little behind what has been decoded.
 */
@OptIn(UnstableApi::class)
object AudioSpectrum {
    const val BANDS = 44

    /** Roughly how far the speaker is behind the decoder (audio buffers). Tune on a device. */
    private const val OUTPUT_LATENCY_MS = 160L
    private const val STALE_MS = 1_500L
    private const val FFT_SIZE = 1_024
    private const val FRAMES_PER_SECOND = 30
    private const val RING = 40
    private const val MIN_HZ = 40.0
    private const val MAX_HZ = 16_000.0

    private val watchers = AtomicInteger(0)
    private val lock = Any()
    private val times = LongArray(RING)
    private val ring = arrayOfNulls<FloatArray>(RING)
    private var next = 0

    /** The processor to give to the player's audio sink. */
    val processor: AudioProcessor = TeeAudioProcessor(Analyzer())

    /** A screen starts watching: analysis begins. Pair with [release]. */
    fun acquire() { watchers.incrementAndGet() }

    fun release() { watchers.updateAndGet { (it - 1).coerceAtLeast(0) } }

    /** Bands (0–1, low to high pitch) of what is sounding at [uptimeMs], or null when there is no recent data. */
    fun bandsAt(uptimeMs: Long = SystemClock.uptimeMillis()): FloatArray? = synchronized(lock) {
        val wanted = uptimeMs - OUTPUT_LATENCY_MS
        var index = (next - 1 + RING) % RING
        repeat(RING) {
            val bands = ring[index] ?: return null
            if (times[index] <= wanted) return if (wanted - times[index] > STALE_MS) null else bands
            index = (index - 1 + RING) % RING
        }
        null
    }

    private fun publish(bands: FloatArray) = synchronized(lock) {
        ring[next] = bands
        times[next] = SystemClock.uptimeMillis()
        next = (next + 1) % RING
    }

    private fun clear() = synchronized(lock) {
        ring.fill(null)
        next = 0
    }

    private class Analyzer : TeeAudioProcessor.AudioBufferSink {
        private var sampleRate = 0
        private var channels = 0
        private var bytesPerSample = 0
        private var hop = 1
        private val window = FloatArray(FFT_SIZE)
        private var writeIndex = 0
        private var filled = 0
        private var sinceHop = 0
        private var edges = IntArray(BANDS + 1)
        private var centers = DoubleArray(BANDS)

        private val hann = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / (FFT_SIZE - 1))).toFloat() }
        private val cosTable = FloatArray(FFT_SIZE / 2) { cos(2.0 * PI * it / FFT_SIZE).toFloat() }
        private val sinTable = FloatArray(FFT_SIZE / 2) { (-sin(2.0 * PI * it / FFT_SIZE)).toFloat() }
        private val bitReversed = IntArray(FFT_SIZE).also { table ->
            val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
            for (i in 0 until FFT_SIZE) table[i] = Integer.reverse(i) ushr (32 - bits)
        }
        private val re = FloatArray(FFT_SIZE)
        private val im = FloatArray(FFT_SIZE)

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            sampleRate = sampleRateHz
            channels = channelCount
            bytesPerSample = when (encoding) {
                C.ENCODING_PCM_16BIT -> 2
                C.ENCODING_PCM_FLOAT -> 4
                else -> 0
            }
            hop = (sampleRateHz / FRAMES_PER_SECOND).coerceAtLeast(1)
            writeIndex = 0
            filled = 0
            sinceHop = 0
            layoutBands()
            // A seek or a new song: what was analysed before is not what comes next.
            clear()
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (watchers.get() == 0 || bytesPerSample == 0 || channels <= 0) return
            val data = buffer.duplicate().order(ByteOrder.nativeOrder())
            val frames = data.remaining() / (bytesPerSample * channels)
            var position = data.position()
            repeat(frames) {
                var sum = 0f
                repeat(channels) {
                    sum += if (bytesPerSample == 2) data.getShort(position) / 32_768f else data.getFloat(position)
                    position += bytesPerSample
                }
                window[writeIndex] = sum / channels
                writeIndex = (writeIndex + 1) % FFT_SIZE
                if (filled < FFT_SIZE) filled++
                if (++sinceHop >= hop && filled == FFT_SIZE) {
                    sinceHop = 0
                    publish(analyse())
                }
            }
        }

        /** Log-spaced bands between [MIN_HZ] and [MAX_HZ] (or just under half the sample rate), as FFT bins. */
        private fun layoutBands() {
            val top = minOf(MAX_HZ, sampleRate / 2.0 * 0.95)
            val ratio = top / MIN_HZ
            for (band in 0..BANDS) {
                val hz = MIN_HZ * ratio.pow(band.toDouble() / BANDS)
                edges[band] = (hz * FFT_SIZE / sampleRate).toInt().coerceIn(1, FFT_SIZE / 2 - 1)
            }
            for (band in 0 until BANDS) centers[band] = MIN_HZ * ratio.pow((band + 0.5) / BANDS) * FFT_SIZE / sampleRate
        }

        private fun analyse(): FloatArray {
            for (i in 0 until FFT_SIZE) {
                re[bitReversed[i]] = window[(writeIndex + i) % FFT_SIZE] * hann[i]
                im[bitReversed[i]] = 0f
            }
            var size = 2
            while (size <= FFT_SIZE) {
                val half = size / 2
                val step = FFT_SIZE / size
                var start = 0
                while (start < FFT_SIZE) {
                    for (k in 0 until half) {
                        val c = cosTable[k * step]
                        val s = sinTable[k * step]
                        val a = start + k
                        val b = a + half
                        val tr = re[b] * c - im[b] * s
                        val ti = re[b] * s + im[b] * c
                        re[b] = re[a] - tr
                        im[b] = im[a] - ti
                        re[a] += tr
                        im[a] += ti
                    }
                    start += size
                }
                size *= 2
            }
            val bands = FloatArray(BANDS)
            for (band in 0 until BANDS) {
                val low = edges[band]
                val high = edges[band + 1]
                // Narrow low bands fall between two bins: read the spectrum between them.
                val magnitude = if (high - low >= 1) {
                    var peak = 0f
                    for (bin in low..high) peak = maxOf(peak, magnitude(bin))
                    peak
                } else {
                    val position = centers[band]
                    val lower = position.toInt().coerceIn(1, FFT_SIZE / 2 - 2)
                    val fraction = (position - lower).toFloat().coerceIn(0f, 1f)
                    magnitude(lower) * (1f - fraction) + magnitude(lower + 1) * fraction
                }
                // A full-scale sine is about 1 after the window; the scale is in decibels, with a slight lift of the
                // high end, which music holds with less energy.
                val db = 20.0 * log10(magnitude * 4.0 / FFT_SIZE + 1e-6)
                bands[band] = (((db + 80.0) / 62.0) + 0.22 * band / (BANDS - 1)).toFloat().coerceIn(0f, 1f)
            }
            return bands
        }

        private fun magnitude(bin: Int): Float = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
    }
}
