package com.chrismdz.vinylplayer.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.chrismdz.vinylplayer.theme.BackgroundKind
import com.chrismdz.vinylplayer.theme.BackgroundSpec
import com.chrismdz.vinylplayer.theme.ColorMath
import com.chrismdz.vinylplayer.theme.GradientStop
import com.chrismdz.vinylplayer.theme.MeshPoint
import com.chrismdz.vinylplayer.theme.ThemeContrast
import com.chrismdz.vinylplayer.theme.ThemeLimits
import com.chrismdz.vinylplayer.theme.drawBackgroundSpec
import com.chrismdz.vinylplayer.ui.LibraryPill
import kotlin.math.abs

private const val HANDLE_REACH_DP = 24f

/**
 * Edits one fill: its type and, for a gradient, the colours along it (drag them, add, remove, duplicate, spread,
 * invert), the angle, the centre and the radius. Everything is committed through [onChange] as the user moves, so
 * the preview follows; whether it is kept is decided one level up.
 */
@Composable
internal fun BackgroundEditor(spec: BackgroundSpec, onChange: (BackgroundSpec) -> Unit, modifier: Modifier = Modifier) {
    var selected by remember { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, spec.stops.lastIndex.coerceAtLeast(0))

    fun update(stops: List<GradientStop> = spec.stops, next: BackgroundSpec = spec) = onChange(next.copy(stops = stops))

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TIPO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackgroundKind.entries.filter { !it.isEffect }.forEach { kind ->
                LibraryPill(kind.title, selected = spec.kind == kind) { onChange(switchKind(spec, kind)); selected = 0 }
            }
        }
        Text("EFECTOS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackgroundKind.entries.filter { it.isEffect }.forEach { kind ->
                LibraryPill(kind.title, selected = spec.kind == kind) { onChange(switchKind(spec, kind)); selected = 0 }
            }
        }

        if (spec.kind == BackgroundKind.SOLID) {
            ColorPickerPanel(
                spec.stops.first().argb,
                { color -> update(spec.stops.map { it.copy(argb = color) }) },
                alphaEditable = true
            )
            return@Column
        }

        if (spec.kind == BackgroundKind.MESH) {
            MeshEditor(spec, selected, { selected = it }, onChange)
            return@Column
        }

        if (spec.kind.isEffect) {
            EffectControls(spec, onChange)
            return@Column
        }

        // The colours along the gradient.
        StopsBar(
            spec = spec, selected = index,
            onSelect = { selected = it },
            onMove = { stopIndex, position -> update(spec.stops.mapIndexed { i, stop -> if (i == stopIndex) stop.copy(position = position) else stop }) },
            onAdd = { position ->
                if (spec.stops.size < ThemeLimits.MAX_STOPS) {
                    val color = ThemeContrast.colorAt(spec.copy(reversed = false), position)
                    update(spec.stops + GradientStop(position, color))
                    selected = spec.stops.size
                }
            }
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryPill("Añadir", enabled = spec.stops.size < ThemeLimits.MAX_STOPS) {
                val sorted = spec.stops.sortedBy { it.position }
                // In the widest gap, with the colour the gradient has there.
                val gap = sorted.zipWithNext().maxByOrNull { (a, b) -> b.position - a.position }
                val position = gap?.let { (it.first.position + it.second.position) / 2f } ?: 0.5f
                update(spec.stops + GradientStop(position, ThemeContrast.colorAt(spec.copy(reversed = false), position)))
                selected = spec.stops.size
            }
            LibraryPill("Duplicar", enabled = spec.stops.size < ThemeLimits.MAX_STOPS) {
                val source = spec.stops[index]
                update(spec.stops + source.copy(position = (source.position + 0.05f).coerceAtMost(1f)))
                selected = spec.stops.size
            }
            LibraryPill("Quitar", enabled = spec.stops.size > ThemeLimits.MIN_STOPS) {
                update(spec.stops.filterIndexed { i, _ -> i != index })
                selected = 0
            }
            LibraryPill("Repartir") {
                val sorted = spec.stops.sortedBy { it.position }
                update(sorted.mapIndexed { i, stop -> stop.copy(position = i / (sorted.size - 1f)) })
            }
            LibraryPill("Invertir colores") {
                update(spec.stops.map { it.copy(position = 1f - it.position) })
            }
        }
        val stop = spec.stops[index]
        LabeledSlider("Posición del color ${index + 1}", "${Math.round(stop.position * 100)}%", stop.position, 0f..1f, { position ->
            update(spec.stops.mapIndexed { i, s -> if (i == index) s.copy(position = position) else s })
        })
        ColorPickerPanel(stop.argb, { color -> update(spec.stops.mapIndexed { i, s -> if (i == index) s.copy(argb = color) else s }) }, alphaEditable = true)

        // The shape of the gradient.
        when (spec.kind) {
            BackgroundKind.LINEAR -> {
                LabeledSlider("Ángulo", "${Math.round(spec.angle)}°", spec.angle.coerceIn(0f, 360f), 0f..360f, { onChange(spec.copy(angle = Math.round(it).toFloat())) })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0f to "→", 45f to "↘", 90f to "↓", 135f to "↙", 180f to "←", 225f to "↖", 270f to "↑", 315f to "↗").forEach { (angle, arrow) ->
                        LibraryPill("$arrow ${angle.toInt()}°", selected = abs(spec.angle - angle) < 0.5f) { onChange(spec.copy(angle = angle)) }
                    }
                }
            }
            BackgroundKind.RADIAL -> {
                LabeledSlider("Centro horizontal", "${Math.round(spec.centerX * 100)}%", spec.centerX.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerX = it)) })
                LabeledSlider("Centro vertical", "${Math.round(spec.centerY * 100)}%", spec.centerY.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerY = it)) })
                LabeledSlider("Radio", "${Math.round(spec.radius * 100)}%", spec.radius.coerceIn(0.1f, 2f), 0.1f..2f, { onChange(spec.copy(radius = it)) })
            }
            BackgroundKind.SWEEP -> {
                LabeledSlider("Centro horizontal", "${Math.round(spec.centerX * 100)}%", spec.centerX.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerX = it)) })
                LabeledSlider("Centro vertical", "${Math.round(spec.centerY * 100)}%", spec.centerY.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerY = it)) })
                LabeledSlider("Ángulo inicial", "${Math.round(spec.angle)}°", spec.angle.coerceIn(0f, 360f), 0f..360f, { onChange(spec.copy(angle = Math.round(it).toFloat())) })
            }
            else -> Unit
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Invertir la dirección", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Switch(checked = spec.reversed, onCheckedChange = { onChange(spec.copy(reversed = it)) })
        }
    }
}

/**
 * The gradient drawn flat, with a handle for each colour. Dragging a handle moves that colour; touching empty bar
 * adds one there. Handles keep their place in the list while they move, so the selection never jumps.
 */
@Composable
private fun StopsBar(
    spec: BackgroundSpec,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, position: Float) -> Unit,
    onAdd: (position: Float) -> Unit
) {
    val currentSpec by rememberUpdatedState(spec)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentMove by rememberUpdatedState(onMove)
    val currentAdd by rememberUpdatedState(onAdd)
    val outline = MaterialTheme.colorScheme.onSurface
    var dragging by remember { mutableIntStateOf(-1) }

    fun nearest(x: Float, width: Float, reach: Float): Int {
        var best = -1
        var bestDistance = reach
        currentSpec.stops.forEachIndexed { i, stop ->
            val distance = abs(stop.position * width - x)
            if (distance <= bestDistance) { best = i; bestDistance = distance }
        }
        return best
    }

    Canvas(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val hit = nearest(offset.x, size.width.toFloat(), HANDLE_REACH_DP.dp.toPx())
                    if (hit >= 0) currentSelect(hit) else currentAdd((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        dragging = nearest(offset.x, size.width.toFloat(), HANDLE_REACH_DP.dp.toPx())
                        if (dragging >= 0) currentSelect(dragging)
                    },
                    onDragEnd = { dragging = -1 },
                    onDragCancel = { dragging = -1 }
                ) { change, _ ->
                    if (dragging >= 0) {
                        change.consume()
                        currentMove(dragging, (change.position.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val barTop = 6.dp.toPx()
        val barHeight = 28.dp.toPx()
        val corner = CornerRadius(8.dp.toPx())
        // The bar shows the colours along a line, whatever the real shape is.
        val flat = currentSpec.copy(kind = BackgroundKind.LINEAR, angle = 0f)
        clipRect(0f, barTop, size.width, barTop + barHeight) {
            drawRect(Color.Gray.copy(alpha = 0.35f))
            drawBackgroundSpec(flat)
        }
        drawRoundRect(outline.copy(alpha = 0.4f), Offset(0f, barTop), Size(size.width, barHeight), corner, style = Stroke(1.dp.toPx()))
        currentSpec.stops.forEachIndexed { i, stop ->
            val x = stop.position * size.width
            val isSelected = i == selected
            val center = Offset(x, barTop + barHeight + 10.dp.toPx())
            drawCircle(Color(ColorMath.opaque(stop.argb)), if (isSelected) 10.dp.toPx() else 8.dp.toPx(), center)
            drawCircle(if (isSelected) outline else outline.copy(alpha = 0.55f), if (isSelected) 10.dp.toPx() else 8.dp.toPx(), center, style = Stroke(if (isSelected) 3.dp.toPx() else 1.5.dp.toPx()))
        }
    }
}


private const val EFFECT_GROOVES = 0x40FFFFFF
private const val EFFECT_GRAIN = 0x30FFFFFF
private const val EFFECT_VIGNETTE = 0xCC000000.toInt()

/**
 * Changes the type of a fill keeping what can be kept. Leaving solid for a gradient needs a second, different colour;
 * a mesh starts from three blobs made of the colours it had; an effect starts translucent so it does not cover the layers below.
 */
private fun switchKind(spec: BackgroundSpec, kind: BackgroundKind): BackgroundSpec {
    if (kind == spec.kind) return spec
    val first = spec.stops.first().argb
    val last = spec.stops.last().argb
    return when {
        kind == BackgroundKind.MESH -> spec.copy(
            kind = kind,
            points = spec.points.ifEmpty {
                listOf(
                    MeshPoint(0.2f, 0.15f, first, 0.8f),
                    MeshPoint(0.85f, 0.35f, last, 0.7f),
                    MeshPoint(0.4f, 0.9f, ColorMath.withAlpha(ColorMath.fromHsv(ColorMath.toHsv(first).hue + 120f, 0.7f, 0.85f), ColorMath.alpha(first)), 0.7f)
                )
            }
        )
        kind.isEffect -> {
            val color = if (spec.kind.isEffect) first else when (kind) {
                BackgroundKind.GROOVES -> EFFECT_GROOVES
                BackgroundKind.GRAIN -> EFFECT_GRAIN
                else -> EFFECT_VIGNETTE
            }
            spec.copy(
                kind = kind, stops = listOf(GradientStop(0f, color), GradientStop(1f, color)),
                radius = if (kind == BackgroundKind.GRAIN) 1f else if (kind == BackgroundKind.VIGNETTE) 0.9f else 1.2f
            )
        }
        else -> {
            // From a mesh the colours of its blobs become the stops; from an effect or a solid, two different colours.
            val stops = when {
                spec.kind == BackgroundKind.MESH && spec.points.size >= 2 ->
                    spec.points.mapIndexed { i, point -> GradientStop(i / (spec.points.size - 1f), point.argb) }
                kind != BackgroundKind.SOLID && spec.stops.map { it.argb }.distinct().size == 1 ->
                    listOf(GradientStop(0f, first), GradientStop(1f, ColorMath.withAlpha(ColorMath.fromHsv(ColorMath.toHsv(first).hue + 40f, 0.8f, 0.9f), ColorMath.alpha(first))))
                else -> spec.stops
            }
            spec.copy(kind = kind, stops = stops)
        }
    }
}

/** Colour and shape of a grooves, grain or vignette layer. */
@Composable
private fun EffectControls(spec: BackgroundSpec, onChange: (BackgroundSpec) -> Unit) {
    Text(
        when (spec.kind) {
            BackgroundKind.GROOVES -> "Anillos finos alrededor de un centro, como los surcos de un disco."
            BackgroundKind.GRAIN -> "Grano fino y fijo: da textura sin cambiar el color de fondo."
            else -> "Oscurece (o tiñe) los bordes y deja limpio el centro."
        },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    ColorPickerPanel(spec.stops.first().argb, { color -> onChange(spec.copy(stops = listOf(GradientStop(0f, color), GradientStop(1f, color)))) }, alphaEditable = true)
    if (spec.kind != BackgroundKind.GRAIN) {
        LabeledSlider("Centro horizontal", "${Math.round(spec.centerX * 100)}%", spec.centerX.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerX = it)) })
        LabeledSlider("Centro vertical", "${Math.round(spec.centerY * 100)}%", spec.centerY.coerceIn(0f, 1f), 0f..1f, { onChange(spec.copy(centerY = it)) })
    }
    LabeledSlider(
        if (spec.kind == BackgroundKind.GRAIN) "Densidad" else "Alcance", "${Math.round(spec.radius * 100)}%",
        spec.radius.coerceIn(0.1f, 2f), 0.1f..2f, { onChange(spec.copy(radius = it)) }
    )
}

/** A mesh: blobs of colour on a pad, to drag where they sit, with the colour and reach of the selected one below. */
@Composable
private fun MeshEditor(spec: BackgroundSpec, selected: Int, onSelect: (Int) -> Unit, onChange: (BackgroundSpec) -> Unit) {
    val points = spec.points
    val index = selected.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    fun update(next: List<MeshPoint>) = onChange(spec.copy(points = next))

    MeshPad(spec, index, onSelect, { i, x, y -> update(points.mapIndexed { n, p -> if (n == i) p.copy(x = x, y = y) else p }) }, { x, y ->
        if (points.size < ThemeLimits.MAX_MESH_POINTS) {
            update(points + MeshPoint(x, y, points.getOrNull(index)?.argb ?: 0xFF888888.toInt(), 0.7f))
            onSelect(points.size)
        }
    })
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryPill("Añadir punto", enabled = points.size < ThemeLimits.MAX_MESH_POINTS) {
            update(points + MeshPoint(0.5f, 0.5f, points.getOrNull(index)?.argb ?: 0xFF888888.toInt(), 0.7f))
            onSelect(points.size)
        }
        LibraryPill("Duplicar", enabled = points.size < ThemeLimits.MAX_MESH_POINTS && points.isNotEmpty()) {
            val source = points[index]
            update(points + source.copy(x = (source.x + 0.12f).coerceAtMost(1f), y = (source.y + 0.12f).coerceAtMost(1f)))
            onSelect(points.size)
        }
        LibraryPill("Quitar punto", enabled = points.size > ThemeLimits.MIN_MESH_POINTS) {
            update(points.filterIndexed { i, _ -> i != index })
            onSelect(0)
        }
    }
    if (points.isEmpty()) return
    val point = points[index]
    LabeledSlider("Posición horizontal", "${Math.round(point.x * 100)}%", point.x.coerceIn(0f, 1f), 0f..1f, { value -> update(points.mapIndexed { n, p -> if (n == index) p.copy(x = value) else p }) })
    LabeledSlider("Posición vertical", "${Math.round(point.y * 100)}%", point.y.coerceIn(0f, 1f), 0f..1f, { value -> update(points.mapIndexed { n, p -> if (n == index) p.copy(y = value) else p }) })
    LabeledSlider("Alcance", "${Math.round(point.radius * 100)}%", point.radius.coerceIn(0.1f, 1.5f), 0.1f..1.5f, { value -> update(points.mapIndexed { n, p -> if (n == index) p.copy(radius = value) else p }) })
    ColorPickerPanel(point.argb, { color -> update(points.mapIndexed { n, p -> if (n == index) p.copy(argb = color) else p }) }, alphaEditable = true)
}

@Composable
private fun MeshPad(
    spec: BackgroundSpec,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, x: Float, y: Float) -> Unit,
    onAdd: (x: Float, y: Float) -> Unit
) {
    val currentSpec by rememberUpdatedState(spec)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentMove by rememberUpdatedState(onMove)
    val currentAdd by rememberUpdatedState(onAdd)
    val outline = MaterialTheme.colorScheme.onSurface
    var dragging by remember { mutableIntStateOf(-1) }

    fun nearest(x: Float, y: Float, width: Float, height: Float, reach: Float): Int {
        var best = -1
        var bestDistance = reach
        currentSpec.points.forEachIndexed { i, point ->
            val distance = kotlin.math.hypot(point.x * width - x, point.y * height - y)
            if (distance <= bestDistance) { best = i; bestDistance = distance }
        }
        return best
    }

    Canvas(
        Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val hit = nearest(offset.x, offset.y, size.width.toFloat(), size.height.toFloat(), HANDLE_REACH_DP.dp.toPx())
                    if (hit >= 0) currentSelect(hit) else currentAdd((offset.x / size.width).coerceIn(0f, 1f), (offset.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        dragging = nearest(offset.x, offset.y, size.width.toFloat(), size.height.toFloat(), HANDLE_REACH_DP.dp.toPx())
                        if (dragging >= 0) currentSelect(dragging)
                    },
                    onDragEnd = { dragging = -1 },
                    onDragCancel = { dragging = -1 }
                ) { change, _ ->
                    if (dragging >= 0) {
                        change.consume()
                        currentMove(dragging, (change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        drawRect(Color.Gray.copy(alpha = 0.35f))
        drawBackgroundSpec(currentSpec)
        currentSpec.points.forEachIndexed { i, point ->
            val center = Offset(point.x * size.width, point.y * size.height)
            val isSelected = i == selected
            val radius = if (isSelected) 12.dp.toPx() else 9.dp.toPx()
            drawCircle(Color(ColorMath.opaque(point.argb)), radius, center)
            drawCircle(if (isSelected) outline else outline.copy(alpha = 0.6f), radius, center, style = Stroke(if (isSelected) 3.dp.toPx() else 1.5.dp.toPx()))
        }
    }
}
