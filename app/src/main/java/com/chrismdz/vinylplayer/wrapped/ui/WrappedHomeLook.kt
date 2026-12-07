package com.chrismdz.vinylplayer.wrapped.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/**
 * Every shade the entrance of Vinyl Wrapped paints with, derived from the accent colour of the
 * current theme. There is no palette of its own here: change the accent in the settings and every
 * shade follows.
 */
@Immutable
internal class AccentTones(
    /** The accent itself. */
    val base: Color,
    /** For reflections and highlights. */
    val light: Color,
    /** For depth and shadows. */
    val deep: Color,
    /** See-through, for surfaces and chips. */
    val soft: Color,
    /** See-through and stronger, for glows. */
    val glow: Color,
    /** Readable on top of [base]. */
    val onBase: Color,
    /** The accent as text or icon on a near-black page: lifted when the accent itself is too dark to read. */
    val text: Color
)

internal fun accentTones(primary: Color, onPrimary: Color): AccentTones {
    val lift = ((0.5f - primary.luminance()) * 1.8f).coerceIn(0f, 0.75f)
    return AccentTones(
        base = primary,
        light = lerp(primary, Color.White, 0.38f),
        deep = lerp(primary, Color.Black, 0.6f),
        soft = primary.copy(alpha = 0.16f),
        glow = primary.copy(alpha = 0.5f),
        onBase = onPrimary,
        text = lerp(primary, Color.White, lift)
    )
}

/** The accent of the theme this is drawn in; recomputed whenever it changes. */
@Composable
internal fun rememberAccentTones(): AccentTones {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    return remember(primary, onPrimary) { accentTones(primary, onPrimary) }
}

/** The system has animations switched off (or set to zero). Decorative movement stops then. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** A looping 0–1 clock. It is read only while drawing, so nothing recomposes with it. */
@Composable
internal fun rememberLoop(periodMs: Int, reduced: Boolean): () -> Float {
    val clock = rememberInfiniteTransition(label = "wrapped-home").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart),
        label = "wrapped-home-clock"
    )
    return { if (reduced) 0f else clock.value }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pool(at: Offset, radius: Float, color: Color, alpha: Float) {
    drawRect(
        Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = at, radius = radius)
    )
}

/** The page behind the entrance: black, with pools of the accent drifting through it and faint grooves. */
@Composable
internal fun HomeBackdrop(tones: AccentTones, reduced: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberLoop(28_000, reduced)
    val page = MaterialTheme.colorScheme.background
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val turn = clock() * TAU
        val w = size.width
        val h = size.height
        drawRect(page)
        // Whole turns per loop, so the restart is invisible.
        pool(Offset(w * (0.2f + 0.28f * sin(turn)), h * (0.1f + 0.05f * cos(turn * 2))), w * 0.95f, tones.base, 0.34f)
        pool(Offset(w * (0.95f + 0.1f * cos(turn)), h * (0.5f + 0.08f * sin(turn))), w * 0.8f, tones.light, 0.16f)
        pool(Offset(w * (0.1f + 0.2f * sin(turn + 2f)), h * (0.95f + 0.04f * cos(turn))), w * 0.9f, tones.deep, 0.5f)

        // Grooves spreading from the top corner, like a record half out of the screen.
        val corner = Offset(w, 0f)
        repeat(7) { ring ->
            drawCircle(
                tones.light.copy(alpha = if (ring % 3 == 0) 0.09f else 0.04f),
                radius = w * (0.3f + ring * 0.17f), center = corner, style = Stroke(1.dp.toPx())
            )
        }
        // Three slow sound lines low on the page.
        repeat(3) { line ->
            val base = h * (0.8f + line * 0.05f)
            val path = androidx.compose.ui.graphics.Path()
            for (step in 0..40) {
                val x = step / 40f
                val y = base + sin(x * TAU * (1.1f + line * 0.35f) + turn * (line + 1)) * h * 0.018f
                if (step == 0) path.moveTo(x * w, y) else path.lineTo(x * w, y)
            }
            drawPath(path, tones.glow.copy(alpha = 0.16f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/**
 * An illustrative record: grooves, bands of accent, reflections that travel round it and a clean
 * label in the middle. [seed] only decides where its bands fall, so each period has its own disc
 * without it saying anything about what was listened to. [turn] is 0–1 and read while drawing.
 */
@Composable
internal fun HomeVinyl(
    tones: AccentTones,
    seed: Int,
    turn: () -> Float,
    modifier: Modifier = Modifier,
    /** 1 for a lit record, less for one that is not available. */
    strength: Float = 1f
) {
    val bands = remember(seed) { Random(seed).let { random -> List(3) { 0.46f + 0.5f * random.nextFloat() } } }
    val start = remember(seed) { Random(seed + 1).nextFloat() * 360f }
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(
            Brush.radialGradient(listOf(lerp(tones.deep, Color.Black, 0.45f), Color.Black), center = c, radius = r),
            radius = r, center = c, alpha = 0.55f + 0.45f * strength
        )
        for (groove in 0..26) {
            drawCircle(
                tones.light.copy(alpha = (if (groove % 4 == 0) 0.15f else 0.05f) * strength),
                radius = r * (0.36f + 0.62f * groove / 26f), center = c, style = Stroke(1.dp.toPx())
            )
        }
        bands.forEach { band ->
            drawCircle(tones.base.copy(alpha = 0.4f * strength), radius = r * band, center = c, style = Stroke(2.5.dp.toPx()))
        }
        rotate(turn() * 360f + start, c) {
            listOf(0.52f, 0.64f, 0.76f, 0.88f, 0.96f).forEachIndexed { index, fraction ->
                val radius = r * fraction
                repeat(2) { side ->
                    drawArc(
                        tones.light.copy(alpha = 0.55f * strength), startAngle = side * 180f + index * 14f, sweepAngle = 24f,
                        useCenter = false, topLeft = c - Offset(radius, radius), size = Size(radius * 2, radius * 2),
                        style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
        // The label stays plain.
        drawCircle(
            Brush.radialGradient(listOf(tones.light, tones.base, tones.deep), center = c, radius = r * 0.3f),
            radius = r * 0.3f, center = c, alpha = 0.35f + 0.65f * strength
        )
        drawCircle(Color.Black.copy(alpha = 0.3f), radius = r * 0.3f, center = c, style = Stroke(1.5.dp.toPx()))
        drawCircle(Color.Black, radius = r * 0.035f, center = c)
        drawCircle(tones.light.copy(alpha = 0.35f * strength), radius = r - 1.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
    }
}

private const val WAVE_BARS = 19

/**
 * Bars of sound, symmetrical about the middle. Decorative: their heights come from [seed] and the
 * clock, never from the listening. When not [alive] they lie flat and dim.
 */
@Composable
internal fun HomeWaves(
    tones: AccentTones,
    seed: Int,
    clock: () -> Float,
    modifier: Modifier = Modifier,
    alive: Boolean = true
) {
    val shape = remember(seed) { List(WAVE_BARS) { Random(seed + it).nextFloat() } }
    Canvas(modifier) {
        val turn = clock() * TAU
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (WAVE_BARS - 1)) / WAVE_BARS
        val corner = CornerRadius(barWidth / 2f)
        for (bar in 0 until WAVE_BARS) {
            val envelope = sin(PI.toFloat() * (bar + 0.5f) / WAVE_BARS)
            val wobble = 0.5f + 0.5f * sin(turn * 2f + bar * 0.7f)
            val fraction = if (alive) 0.1f + 0.85f * envelope * (0.35f + 0.65f * shape[bar]) * (0.55f + 0.45f * wobble) else 0.05f + 0.03f * envelope
            val height = (size.height * fraction).coerceAtLeast(barWidth)
            drawRoundRect(
                lerp(tones.base, tones.light, envelope).copy(alpha = if (alive) 0.9f else 0.28f),
                topLeft = Offset(bar * (barWidth + gap), (size.height - height) / 2f),
                size = Size(barWidth, height), cornerRadius = corner
            )
        }
    }
}
