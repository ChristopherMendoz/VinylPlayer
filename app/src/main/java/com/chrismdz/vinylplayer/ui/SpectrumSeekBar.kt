package com.chrismdz.vinylplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.player.AudioSpectrum

private const val BARS = AudioSpectrum.BANDS

/**
 * The seek bar of the player: bars that follow the spectrum of the music. The bars up to
 * [progress] are gold and the rest dark; a thin line marks the position. Where it is in the song
 * comes only from [progress]; the spectrum only decides how tall the bars are.
 *
 * Tapping or dragging calls [onSeek] with the fraction touched, exactly as the slider it replaces.
 */
@Composable
internal fun SpectrumSeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    spectrum: SmoothedSpectrum,
    modifier: Modifier = Modifier
) {
    val heights = spectrum.heights
    val currentSeek by rememberUpdatedState(onSeek)

    val played = MaterialTheme.colorScheme.primary
    val pending = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val fraction = progress.coerceIn(0f, 1f)
    Canvas(
        modifier.fillMaxWidth().height(32.dp)
            .semantics {
                contentDescription = "Posición de reproducción"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { target -> currentSeek(target.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> currentSeek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> currentSeek((offset.x / size.width).coerceIn(0f, 1f)) }
                ) { change, _ ->
                    change.consume()
                    currentSeek((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        spectrum.frame // redraw on every analysed frame
        val gap = 3.dp.toPx()
        val barWidth = (size.width - gap * (BARS - 1)) / BARS
        val minHeight = 3.dp.toPx()
        val corner = CornerRadius(barWidth / 2f)
        for (bar in 0 until BARS) {
            val height = (heights[bar] * size.height).coerceIn(minHeight, size.height)
            val left = bar * (barWidth + gap)
            val reached = (left + barWidth / 2f) / size.width <= fraction
            drawRoundRect(
                color = if (reached) played else pending,
                topLeft = Offset(left, (size.height - height) / 2f),
                size = Size(barWidth, height),
                cornerRadius = corner
            )
        }
        // The position, discreetly.
        val x = (fraction * size.width).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
        drawRoundRect(
            color = played,
            topLeft = Offset(x - 1.dp.toPx(), 0f),
            size = Size(2.dp.toPx(), size.height),
            cornerRadius = CornerRadius(1.dp.toPx())
        )
    }
}
