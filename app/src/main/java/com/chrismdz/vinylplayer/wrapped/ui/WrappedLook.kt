package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Room the story header and footer take over the full-screen stories. */
internal val StoryTop = 64.dp
internal val StoryBottom = 96.dp

internal object WrappedColors {
    val Page = Color(0xFF0E0C0A)
    val Panel = Color(0xFF1A1612)
    val Copper = Color(0xFFE7946A)
    val Sage = Color(0xFFA9CDA8)
    val Cream = Color(0xFFF3E9D2)
}

/** The accent of the theme, for fills. Wrapped has no colour of its own for it. */
internal val WrappedColors.accent: Color
    @Composable get() = MaterialTheme.colorScheme.primary

/** The accent of the theme for text, icons and thin lines: lifted when the accent is too dark to read on black. */
internal val WrappedColors.accentText: Color
    @Composable get() = rememberAccentTones().text

/** Each section's light, and where the record behind it is centred (fractions of the screen). */
internal enum class Backdrop(val light: Color, val x: Float, val y: Float) {
    ALBUMS(Color(0xFF3F6B55), 1.05f, 0.3f),
    SONGS(Color(0xFF8A4527), -0.05f, 0.12f),
    ARTISTS(Color(0xFF8A6420), 0.5f, -0.08f),
    YEAR(Color(0xFF5C4319), 0.9f, 0.95f),
    WEEK(Color(0xFF8A3F52), 0.1f, 0.95f)
}

private const val LOOP_MS = 22_000
private const val GROOVES = 22

/**
 * The grooves of a huge record turning slowly under a warm light. The clock is read only while drawing.
 * With [over] it paints only the grooves and their reflections (in that colour), to go on top of a
 * background of its own instead of the section's light.
 */
@Composable
internal fun GrooveBackground(backdrop: Backdrop, modifier: Modifier = Modifier, over: Color? = null) {
    val clock = rememberInfiniteTransition(label = "grooves").animateFloat(
        0f, 1f, infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing), RepeatMode.Restart), label = "grooves-clock"
    )
    val second = WrappedColors.accent
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val center = Offset(size.width * backdrop.x, size.height * backdrop.y)
        val reach = size.maxDimension
        val turn = clock.value * (2 * PI).toFloat()
        if (over == null) {
            drawRect(WrappedColors.Page)
            drawRect(
                Brush.radialGradient(
                    listOf(backdrop.light.copy(alpha = 0.62f + 0.12f * sin(turn * 2)), Color.Transparent),
                    center = center, radius = reach * 0.62f
                )
            )
            // Two pools of light drifting over the record, like colour moving in liquid. Whole turns per loop: no seam.
            val drifting = listOf(
                Triple(Offset(0.5f + 0.38f * sin(turn), 0.34f + 0.12f * cos(turn * 2)), backdrop.light, 0.5f),
                Triple(Offset(0.5f + 0.4f * cos(turn), 0.72f + 0.1f * sin(turn * 2)), second, 0.3f)
            )
            drifting.forEach { (at, color, strength) ->
                val pool = Offset(size.width * at.x, size.height * at.y)
                drawRect(
                    Brush.radialGradient(
                        listOf(color.copy(alpha = strength * 0.55f), Color.Transparent),
                        center = pool, radius = size.width * 0.75f
                    )
                )
            }
        }
        val line = Stroke(1.dp.toPx())
        for (groove in 1..GROOVES) {
            val radius = reach * groove / GROOVES
            drawCircle(WrappedColors.Cream.copy(alpha = if (groove % 5 == 0) 0.1f else 0.045f), radius, center, style = line)
        }
        // The reflections that travel round a record.
        rotate(clock.value * 360f, center) {
            for (groove in 3..GROOVES step 3) {
                val radius = reach * groove / GROOVES
                repeat(2) { side ->
                    drawArc(
                        (over?.copy(alpha = 0.5f) ?: backdrop.light.copy(alpha = 0.75f)), startAngle = side * 180f + groove * 11f, sweepAngle = 26f, useCenter = false,
                        topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2), style = Stroke(2.5.dp.toPx())
                    )
                }
            }
        }
    }
}

/**
 * A record with a picture or a plain label in the middle. [turn] gives its angle while drawing, so
 * spinning doesn't recompose it.
 */
@Composable
internal fun VinylDisc(
    modifier: Modifier = Modifier,
    labelFraction: Float = 0.38f,
    /** The colour of the label and rim; unspecified means the accent of the theme. */
    accent: Color = Color.Unspecified,
    turn: () -> Float = { 0f },
    label: (@Composable () -> Unit)? = null
) {
    val accent = if (accent == Color.Unspecified) rememberAccentTones().base else accent
    Box(modifier.graphicsLayer { rotationZ = turn() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(Color(0xFF080706), radius)
            var ring = radius * 0.96f
            while (ring > radius * labelFraction) {
                drawCircle(Color.White.copy(alpha = 0.07f), ring, style = Stroke(1f))
                ring -= radius * 0.055f
            }
            repeat(2) { side ->
                drawArc(
                    Color.White.copy(alpha = 0.16f), startAngle = 200f + side * 180f, sweepAngle = 34f, useCenter = false,
                    topLeft = center - Offset(radius * 0.82f, radius * 0.82f), size = Size(radius * 1.64f, radius * 1.64f),
                    style = Stroke(radius * 0.12f)
                )
            }
            drawCircle(accent.copy(alpha = 0.55f), radius, style = Stroke(1.dp.toPx()))
            drawCircle(accent, radius * labelFraction)
        }
        if (label != null) {
            Box(Modifier.fillMaxSize(labelFraction).clip(CircleShape)) { label() }
        }
        Box(Modifier.fillMaxSize(0.035f).background(Color.Black, CircleShape))
    }
}

/** The angle of a record that never stops. */
@Composable
internal fun rememberSpin(periodMs: Int = 6_000): () -> Float {
    val angle = rememberInfiniteTransition(label = "spin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label = "spin-angle"
    )
    return { angle.value }
}

/** The serif lettering of titles, as on the app's own cards. */
@Composable
internal fun SleeveTitle(
    text: String,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Center,
    maxLines: Int = 2,
    /** Written letter by letter when it appears. */
    typed: Boolean = false
) {
    val style = TextStyle(
        fontSize = size, lineHeight = size * 1.22f, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif
    )
    if (typed) {
        TypedText(text, style, modifier, color, align, maxLines)
    } else {
        Text(text, modifier = modifier, style = style, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

/** Where the user is among a few cards. */
@Composable
internal fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(count) { index ->
            val color by animateColorAsState(WrappedColors.accentText.copy(alpha = if (index == current) 1f else 0.28f), label = "page-dot")
            Box(Modifier.size(7.dp).background(color, CircleShape))
        }
    }
}
