package com.chrismdz.vinylplayer.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** The stops in order along the gradient, with [BackgroundSpec.reversed] applied. */
internal fun BackgroundSpec.orderedStops(): List<GradientStop> {
    val sorted = stops.sortedBy { it.position }
    return if (reversed) sorted.map { GradientStop(1f - it.position, it.argb) }.sortedBy { it.position } else sorted
}

private fun List<GradientStop>.asComposeStops(): Array<Pair<Float, Color>> =
    map { it.position.coerceIn(0f, 1f) to Color(it.argb) }.toTypedArray()

/**
 * Draws one fill over the whole drawing area. Linear gradients run edge to edge at any angle, radial ones
 * have a movable centre and radius, and sweeps turn about their centre. [alpha] is the layer's opacity.
 */
internal fun DrawScope.drawBackgroundSpec(spec: BackgroundSpec, alpha: Float = 1f) {
    val stops = spec.orderedStops()
    if (stops.isEmpty()) return
    when (spec.kind) {
        BackgroundKind.MESH -> { drawMesh(spec, alpha); return }
        BackgroundKind.GROOVES -> { drawGrooves(spec, Color(stops.first().argb), alpha); return }
        BackgroundKind.GRAIN -> { drawGrain(spec, Color(stops.first().argb), alpha); return }
        BackgroundKind.VIGNETTE -> { drawVignette(spec, Color(stops.first().argb), alpha); return }
        else -> Unit
    }
    // A gradient needs two colours; a broken spec degrades to its one colour instead of crashing the draw.
    if (spec.kind == BackgroundKind.SOLID || stops.size < 2) {
        drawRect(Color(stops.first().argb), alpha = alpha)
        return
    }
    val colors = stops.asComposeStops()
    when (spec.kind) {
        BackgroundKind.LINEAR -> {
            val radians = Math.toRadians(spec.angle.toDouble())
            val dx = cos(radians).toFloat()
            val dy = sin(radians).toFloat()
            // The gradient line is long enough for the corners to take the first and last colours.
            val length = abs(size.width * dx) + abs(size.height * dy)
            val middle = Offset(size.width / 2f, size.height / 2f)
            val half = Offset(dx * length / 2f, dy * length / 2f)
            drawRect(Brush.linearGradient(*colors, start = middle - half, end = middle + half), alpha = alpha)
        }
        BackgroundKind.RADIAL -> {
            val center = Offset(size.width * spec.centerX, size.height * spec.centerY)
            val radius = (spec.radius * max(size.width, size.height)).coerceAtLeast(1f)
            drawRect(Brush.radialGradient(*colors, center = center, radius = radius), alpha = alpha)
        }
        BackgroundKind.SWEEP -> {
            val center = Offset(size.width * spec.centerX, size.height * spec.centerY)
            val brush = Brush.sweepGradient(*colors, center = center)
            clipRect {
                rotate(spec.angle, center) {
                    // Rotated, a plain rectangle would leave corners bare: draw one much larger.
                    val reach = max(size.width, size.height) * 2f
                    drawRect(brush, topLeft = Offset(-reach, -reach), size = Size(size.width + reach * 2f, size.height + reach * 2f), alpha = alpha)
                }
            }
        }
        else -> Unit
    }
}

private fun DrawScope.screenReach(): Float = max(size.width, size.height)

/**
 * A mesh: the average of the blobs as a base, then each blob as a radial fade from its colour to nothing, eased so that
 * neighbouring blobs melt into one another without a visible edge. Nothing but plain radial gradients, so it is cheap.
 */
private fun DrawScope.drawMesh(spec: BackgroundSpec, alpha: Float) {
    val points = spec.points
    if (points.isEmpty()) return
    val count = points.size
    val base = ColorMath.rgb(
        255,
        points.sumOf { ColorMath.red(it.argb) } / count,
        points.sumOf { ColorMath.green(it.argb) } / count,
        points.sumOf { ColorMath.blue(it.argb) } / count
    )
    drawRect(Color(base), alpha = alpha)
    points.forEach { point ->
        val color = Color(point.argb)
        val center = Offset(size.width * point.x, size.height * point.y)
        val radius = (point.radius * screenReach()).coerceAtLeast(1f)
        drawRect(
            Brush.radialGradient(
                0f to color,
                0.35f to color.copy(alpha = color.alpha * 0.72f),
                0.7f to color.copy(alpha = color.alpha * 0.24f),
                1f to color.copy(alpha = 0f),
                center = center, radius = radius
            ),
            alpha = alpha
        )
    }
}

/** Thin concentric rings round a centre, every fifth a little stronger, like the grooves of a record. */
private fun DrawScope.drawGrooves(spec: BackgroundSpec, color: Color, alpha: Float) {
    val center = Offset(size.width * spec.centerX, size.height * spec.centerY)
    val reach = (spec.radius.coerceIn(0.1f, 3f)) * screenReach()
    val rings = 34
    val line = Stroke(1.dp.toPx())
    for (ring in 1..rings) {
        val strong = ring % 5 == 0
        drawCircle(color.copy(alpha = color.alpha * if (strong) 1f else 0.55f), reach * ring / rings, center, alpha = alpha, style = line)
    }
}

/** Fine grain: a fixed scatter of dots (the same every time, so the picture does not shimmer). [BackgroundSpec.radius] scales the density. */
private fun DrawScope.drawGrain(spec: BackgroundSpec, color: Color, alpha: Float) {
    val density = spec.radius.coerceIn(0.1f, 2f)
    val dots = ((size.width * size.height) / (this.density * this.density * 90f) * density).toInt().coerceIn(0, 6000)
    if (dots == 0) return
    val random = Random(GRAIN_SEED)
    val points = List(dots) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height) }
    drawPoints(points, PointMode.Points, color, strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round, alpha = alpha)
}

private const val GRAIN_SEED = 20_260

/** Darkens (or tints) the edges: clear in the middle, the layer's colour at [BackgroundSpec.radius] from the centre. */
private fun DrawScope.drawVignette(spec: BackgroundSpec, color: Color, alpha: Float) {
    val center = Offset(size.width * spec.centerX, size.height * spec.centerY)
    val radius = (spec.radius.coerceIn(0.1f, 3f) * screenReach()).coerceAtLeast(1f)
    drawRect(
        Brush.radialGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to color, center = center, radius = radius),
        alpha = alpha
    )
}

/** The base colour of [theme] and its enabled [layers] (the theme's own by default), bottom to top. */
internal fun DrawScope.drawThemeBackground(theme: CustomTheme, layers: List<ThemeLayer> = theme.layers) {
    drawRect(Color(theme.applied(ColorRole.BACKGROUND)))
    layers.forEach { layer ->
        if (layer.enabled && layer.opacity > 0f) drawBackgroundSpec(layer.spec, layer.opacity.coerceIn(0f, 1f))
    }
}

/** Paints [theme] behind a composable ([layers] being its own by default). Redraws only when the theme changes. */
internal fun Modifier.customThemeBackground(theme: CustomTheme, layers: List<ThemeLayer> = theme.layers): Modifier =
    drawBehind { drawThemeBackground(theme, layers) }
