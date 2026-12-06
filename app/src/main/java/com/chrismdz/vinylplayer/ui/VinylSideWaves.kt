package com.chrismdz.vinylplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.chrismdz.vinylplayer.player.AudioSpectrum
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Bars on each side of the label: one in the middle and this many above and below it. */
private const val ROWS_EACH_WAY = 6
private const val ROWS = ROWS_EACH_WAY * 2 + 1

/** Geometry in fractions of the record's radius. */
private const val LABEL = 0.45f
private const val SPAN = 0.40f
private const val RIM = 0.93f
private const val LABEL_MARGIN = 0.05f

/**
 * Frequency waves on the rings of the record, the part that stays still while only the label turns.
 * At each side of the label the rows grow outwards over the grooves towards the rim; lows in the
 * middle row, highs towards the top and bottom, the same on both sides. Each
 * row is a lightly shaded track with a window cut in it whose length follows the music: the
 * cover shows through the window with its own colors, as if the cover itself were moving. Fills the box of the record.
 */
@Composable
internal fun VinylSideWaves(spectrum: SmoothedSpectrum, modifier: Modifier = Modifier) {
    // Offscreen, so the bars can cut through the shade and leave the cover itself showing.
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        spectrum.frame // redraw on every analysed frame
        val radius = size.minDimension / 2f
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val pitch = radius * SPAN / ROWS_EACH_WAY
        val thickness = max(pitch * 0.56f, 2f)
        val corner = CornerRadius(thickness / 2f)
        for (row in 0 until ROWS) {
            val dy = (row - ROWS_EACH_WAY) * pitch
            val inner = sqrt(max((radius * LABEL).let { it * it } - dy * dy, 0f)) + radius * LABEL_MARGIN
            val outer = sqrt(max((radius * RIM).let { it * it } - dy * dy, 0f))
            val room = outer - inner
            if (room <= thickness) continue
            val band = bandFor(abs(row - ROWS_EACH_WAY), spectrum.heights)
            val length = (thickness + (room - thickness) * band).coerceIn(thickness, room)
            val top = centerY + dy - thickness / 2f
            for (side in 0..1) {
                val left = if (side == 0) centerX - inner - length else centerX + inner
                // Each row has a lightly shaded track; the bar is a window in it where the cover shows
                // as it is. No color of its own: it reads as the cover itself moving with the music.
                val trackLeft = if (side == 0) centerX - inner - room else centerX + inner
                drawRoundRect(Color.Black.copy(alpha = 0.40f), Offset(trackLeft, top), Size(room, thickness), corner)
                drawRoundRect(Color.Black, Offset(left, top), Size(length, thickness), corner, blendMode = BlendMode.Clear)
            }
        }
    }
}

/** Energy of the rows at [distance] from the middle: its own slice of the spectrum, the lows at the centre. */
private fun bandFor(distance: Int, heights: FloatArray): Float {
    val span = AudioSpectrum.BANDS / (ROWS_EACH_WAY + 1)
    val first = (distance * span).coerceAtMost(heights.size - 1)
    val last = (first + span - 1).coerceAtMost(heights.size - 1)
    var sum = 0f
    for (band in first..last) sum += heights[band]
    return (sum / (last - first + 1)).coerceIn(0f, 1f)
}
