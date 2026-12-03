package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val RINGS = 6
private const val SPOKES = 72
private const val RUSH = 3.2f
private const val CALM = 0.55f

/**
 * A tape rewinding: rings that fall back towards the centre while breathing, spokes and arcs turning
 * counter-clockwise. It rushes at first and settles once [calm]. The clock only runs while [running],
 * and only the canvas redraws.
 */
@Composable
internal fun IntroSongBackground(running: Boolean, calm: Boolean, tint: Color, accent: Color, modifier: Modifier = Modifier) {
    /** Distance travelled backwards, and plain elapsed seconds. */
    var rewound by remember { mutableFloatStateOf(0f) }
    var seconds by remember { mutableFloatStateOf(0f) }
    val speed = remember { Animatable(RUSH) }
    LaunchedEffect(running, calm) {
        if (running) speed.animateTo(if (calm) CALM else RUSH, tween(if (calm) 1400 else 250, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // A long gap, as after returning to the app, must not jump the picture.
                val delta = ((now - previous) / 1_000_000_000f).coerceAtMost(0.05f)
                previous = now
                seconds += delta
                rewound += delta * speed.value
            }
        }
    }

    // Clipped: the rings are wider than the story and would show over its neighbour while swiping.
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val center = Offset(size.width / 2f, size.height * 0.4f)
        val reach = size.maxDimension * 0.72f
        drawRect(
            Brush.radialGradient(
                listOf(tint.copy(alpha = 0.5f), tint.copy(alpha = 0.14f), Color.Transparent),
                center = center, radius = reach
            )
        )
        // Rings born outside that shrink inwards: the opposite of a ripple.
        repeat(RINGS) { ring ->
            val phase = 1f - (rewound * 0.22f + ring.toFloat() / RINGS) % 1f
            val breath = 1f + 0.035f * sin(seconds * 2.1f + ring)
            val fade = sin(phase * PI.toFloat()).coerceAtLeast(0f)
            drawCircle(
                (if (ring % 2 == 0) accent else tint).copy(alpha = 0.34f * fade),
                radius = reach * phase * breath, center = center,
                style = Stroke((1f + 2.5f * phase).dp.toPx())
            )
        }
        rotate(degrees = -rewound * 26f, pivot = center) {
            repeat(SPOKES) { spoke ->
                val angle = spoke * 2.0 * PI / SPOKES
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val major = spoke % 6 == 0
                val inner = size.width * if (major) 0.5f else 0.56f
                drawLine(
                    accent.copy(alpha = if (major) 0.22f else 0.09f),
                    center + direction * inner, center + direction * (size.width * 0.62f),
                    strokeWidth = (if (major) 2f else 1f).dp.toPx()
                )
            }
        }
        // Tape guides spinning at different paces, which gives depth.
        listOf(0.34f to 70f, 0.47f to -42f, 0.74f to 24f).forEachIndexed { index, (scale, pace) ->
            val radius = size.width * scale
            rotate(degrees = -rewound * pace, pivot = center) {
                repeat(3) { part ->
                    drawArc(
                        accent.copy(alpha = 0.26f - index * 0.06f),
                        startAngle = part * 120f, sweepAngle = 38f + index * 12f, useCenter = false,
                        topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2),
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
        // Keeps the text below readable.
        drawRect(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f)))
    }
}
