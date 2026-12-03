package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Purple = Color(0xFF7B3FF2)
private val Lime = Color(0xFFB6F23F)
private val Electric = Color(0xFF2F7BFF)

private const val LOOP_MS = 24_000
private const val BLOB_POINTS = 48
private const val WAVE_POINTS = 32
private const val TURN = (2 * PI).toFloat()

private val directions = List(BLOB_POINTS) { point ->
    val angle = point * TURN / BLOB_POINTS
    Offset(cos(angle), sin(angle))
}

/**
 * Large slow shapes behind the listening time. Every movement repeats a whole number of times per
 * loop, so the restart is invisible; the clock is read only while drawing.
 */
@Composable
internal fun MinutesBackground(accent: Color, modifier: Modifier = Modifier) {
    val clock = rememberInfiniteTransition(label = "minutes-background").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "minutes-clock"
    )
    val path = remember { Path() }
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val turn = clock.value * TURN
        val width = size.width
        val height = size.height

        blob(path, Offset(width * (0.02f + 0.05f * sin(turn)), height * (0.14f + 0.03f * cos(turn * 2))),
            width * (0.52f + 0.03f * sin(turn * 3)), lobes = 3, turn * 2, Purple.copy(alpha = 0.55f))
        blob(path, Offset(width * (1.02f + 0.04f * cos(turn * 2)), height * (0.42f + 0.04f * sin(turn))),
            width * (0.36f + 0.025f * cos(turn * 2)), lobes = 5, -turn * 3, Electric.copy(alpha = 0.45f))
        blob(path, Offset(width * (0.1f + 0.05f * cos(turn)), height * (0.94f + 0.025f * sin(turn * 2))),
            width * (0.4f + 0.03f * sin(turn * 2)), lobes = 4, turn * 3, Lime.copy(alpha = 0.3f))

        // Gold geometry: a tumbling square outline and a broken ring.
        val square = width * (0.34f + 0.015f * sin(turn * 4))
        val corner = Offset(width * 0.86f, height * 0.1f)
        rotate(degrees = clock.value * 360f, pivot = corner) {
            drawRect(accent.copy(alpha = 0.4f), corner - Offset(square / 2, square / 2), Size(square, square), style = Stroke(2.dp.toPx()))
        }
        val ring = width * 0.46f
        val hub = Offset(width * 0.92f, height * 0.82f)
        rotate(degrees = -clock.value * 360f, pivot = hub) {
            repeat(4) { part ->
                drawArc(accent.copy(alpha = 0.3f), part * 90f, 52f, useCenter = false,
                    topLeft = hub - Offset(ring, ring), size = Size(ring * 2, ring * 2),
                    style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        listOf(Electric, Lime, Purple).forEachIndexed { index, color ->
            val base = height * (0.7f + index * 0.045f)
            path.reset()
            for (point in 0..WAVE_POINTS) {
                val x = point.toFloat() / WAVE_POINTS
                val y = base + sin(x * TURN * (1.2f + index * 0.3f) + turn * (index + 2)) * height * 0.022f
                if (point == 0) path.moveTo(x * width, y) else path.lineTo(x * width, y)
            }
            drawPath(path, color.copy(alpha = 0.35f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** A circle whose edge ripples with [lobes] bulges, turned by [phase]. */
private fun DrawScope.blob(path: Path, center: Offset, radius: Float, lobes: Int, phase: Float, color: Color) {
    path.reset()
    directions.forEachIndexed { point, direction ->
        val reach = radius * (1f + 0.13f * sin(point * TURN * lobes / BLOB_POINTS + phase))
        val edge = center + direction * reach
        if (point == 0) path.moveTo(edge.x, edge.y) else path.lineTo(edge.x, edge.y)
    }
    path.close()
    drawPath(path, color)
}
