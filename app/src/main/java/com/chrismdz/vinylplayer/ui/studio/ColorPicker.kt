package com.chrismdz.vinylplayer.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.settings.AccentColorValue
import com.chrismdz.vinylplayer.theme.ColorMath
import com.chrismdz.vinylplayer.theme.Hsv
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** A slider with its title and value; the editor's own, so every control looks the same. */
@Composable
internal fun LabeledSlider(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

private fun wheelPick(offset: Offset, width: Float, height: Float, onPick: (Float, Float) -> Unit) {
    val dx = offset.x - width / 2f
    val dy = offset.y - height / 2f
    val radius = min(width, height) / 2f
    val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()) + 360f) % 360f
    onPick(hue, (hypot(dx, dy) / radius).coerceIn(0f, 1f))
}

/** Hue round the edge, saturation from the middle out; touch or drag anywhere. */
@Composable
private fun ColorWheel(hsv: Hsv, onPick: (hue: Float, saturation: Float) -> Unit, modifier: Modifier = Modifier) {
    val pick by rememberUpdatedState(onPick)
    Canvas(
        modifier.aspectRatio(1f)
            .pointerInput(Unit) { detectTapGestures { offset -> wheelPick(offset, size.width.toFloat(), size.height.toFloat(), pick) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset -> wheelPick(offset, size.width.toFloat(), size.height.toFloat(), pick) }
                ) { change, _ ->
                    change.consume()
                    wheelPick(change.position, size.width.toFloat(), size.height.toFloat(), pick)
                }
            }
    ) {
        val radius = size.minDimension / 2f
        val hues = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color(ColorMath.fromHsv(it, 1f, 1f)) }
        drawCircle(Brush.sweepGradient(hues, center), radius)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center = center, radius = radius), radius)
        drawCircle(Color.Black.copy(alpha = 1f - hsv.value), radius)
        val angle = Math.toRadians(hsv.hue.toDouble())
        val distance = hsv.saturation * radius
        val thumb = Offset(center.x + (cos(angle) * distance).toFloat(), center.y + (sin(angle) * distance).toFloat())
        drawCircle(Color.White, 12.dp.toPx(), thumb, style = Stroke(3.dp.toPx()))
        drawCircle(Color(ColorMath.fromHsv(hsv.hue, hsv.saturation, hsv.value)), 9.dp.toPx(), thumb)
    }
}

/** A small number field, 0–[max]; the value is applied only while it is a complete, valid number. */
@Composable
private fun NumberField(label: String, value: Int, max: Int, onValid: (Int) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(value.toString()) }
    // Follows changes made elsewhere, but never rewrites what is being typed (keyed on the value only).
    LaunchedEffect(value) { if (text.toIntOrNull() != value) text = value.toString() }
    val parsed = text.toIntOrNull()
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(3)
            text = digits
            digits.toIntOrNull()?.takeIf { it in 0..max }?.let(onValid)
        },
        modifier = modifier,
        singleLine = true,
        label = { Text(label) },
        isError = parsed == null || parsed !in 0..max,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp)
    )
}

/**
 * Picks a colour, any colour: wheel, brightness, opacity, hex, RGB, and HSV or HSL on request. One state
 * (hue, saturation, value, alpha) feeds every control, so they can never disagree. [onChange] receives
 * the colour as ARGB. Where [alphaEditable] is false the colour is always opaque; [minAlpha] bounds it otherwise.
 */
@Composable
internal fun ColorPickerPanel(
    argb: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    alphaEditable: Boolean = true,
    minAlpha: Float = 0f
) {
    val floor = Math.round(minAlpha.coerceIn(0f, 1f) * 255f)
    var hsv by remember { mutableStateOf(ColorMath.toHsv(argb)) }
    var alpha by remember { mutableIntStateOf(ColorMath.alpha(argb)) }
    val currentChange by rememberUpdatedState(onChange)

    fun compose(h: Hsv, a: Int): Int = ColorMath.fromHsv(h.hue, h.saturation, h.value, a)

    // A colour changed from outside (another role, a preset): follow it, keeping the hue of a grey.
    LaunchedEffect(argb) {
        if (compose(hsv, alpha) != argb) {
            hsv = ColorMath.toHsv(argb, hsv.hue)
            alpha = ColorMath.alpha(argb)
        }
    }

    fun emit(next: Hsv, nextAlpha: Int) {
        val safeAlpha = if (alphaEditable) nextAlpha.coerceIn(floor, 255) else 255
        hsv = next
        alpha = safeAlpha
        currentChange(compose(next, safeAlpha))
    }

    /** A colour typed or pasted: its alpha counts only where alpha is editable. */
    fun emitArgb(color: Int) {
        emit(ColorMath.toHsv(color, hsv.hue), ColorMath.alpha(color))
    }

    val current = compose(hsv, if (alphaEditable) alpha else 255)
    val clipboard = LocalClipboardManager.current
    var advanced by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ColorWheel(hsv, { hue, saturation -> emit(Hsv(hue, saturation, hsv.value), alpha) }, Modifier.widthIn(max = 240.dp).fillMaxWidth())
        }
        LabeledSlider("Brillo", "${(hsv.value * 100).toInt()}%", hsv.value, 0f..1f, { emit(hsv.copy(value = it), alpha) })
        if (alphaEditable) {
            LabeledSlider(
                "Opacidad", "${Math.round(alpha / 255f * 100)}%", alpha / 255f, (floor / 255f)..1f,
                { emit(hsv, Math.round(it * 255f)) }
            )
        }

        // Hex.
        var hexText by remember { mutableStateOf(ColorMath.toHex(current, alphaEditable)) }
        LaunchedEffect(current) {
            val typed = ColorMath.parseHex(hexText)
            if (typed == null || ColorMath.toHex(typed, alphaEditable) != ColorMath.toHex(current, alphaEditable)) {
                hexText = ColorMath.toHex(current, alphaEditable)
            }
        }
        val hexValid = ColorMath.parseHex(hexText) != null
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .background(Color(current))
            )
            OutlinedTextField(
                value = hexText,
                onValueChange = { input ->
                    hexText = input.take(9)
                    ColorMath.parseHex(input)?.let(::emitArgb)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("HEX") },
                isError = !hexValid,
                supportingText = { Text(if (hexValid) "#RGB, #RRGGBB o #RRGGBBAA" else "Formato no válido: no se aplica") },
                shape = RoundedCornerShape(12.dp)
            )
            IconButton(onClick = { clipboard.setText(AnnotatedString(ColorMath.toHex(current, alphaEditable))) }) {
                Icon(Icons.Default.ContentCopy, "Copiar el código", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = {
                clipboard.getText()?.text?.let { pasted ->
                    ColorMath.parseHex(pasted)?.let { color ->
                        hexText = pasted.trim()
                        emitArgb(color)
                    }
                }
            }) {
                Icon(Icons.Default.ContentPaste, "Pegar un código", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // RGB.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val keepAlpha = if (alphaEditable) alpha else 255
            NumberField("R", ColorMath.red(current), 255, { emitArgb(ColorMath.rgb(keepAlpha, it, ColorMath.green(current), ColorMath.blue(current))) }, Modifier.weight(1f))
            NumberField("G", ColorMath.green(current), 255, { emitArgb(ColorMath.rgb(keepAlpha, ColorMath.red(current), it, ColorMath.blue(current))) }, Modifier.weight(1f))
            NumberField("B", ColorMath.blue(current), 255, { emitArgb(ColorMath.rgb(keepAlpha, ColorMath.red(current), ColorMath.green(current), it)) }, Modifier.weight(1f))
        }

        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Ocultar HSV y HSL" else "Mostrar HSV y HSL") }
        if (advanced) {
            Text("HSV", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LabeledSlider("Tono (H)", "${hsv.hue.toInt()}°", hsv.hue, 0f..360f, { emit(hsv.copy(hue = it), alpha) })
            LabeledSlider("Saturación (S)", "${(hsv.saturation * 100).toInt()}%", hsv.saturation, 0f..1f, { emit(hsv.copy(saturation = it), alpha) })
            LabeledSlider("Valor (V)", "${(hsv.value * 100).toInt()}%", hsv.value, 0f..1f, { emit(hsv.copy(value = it), alpha) })
            val hsl = AccentColorValue.toHsl(current)
            Text("HSL", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LabeledSlider("Luminosidad (L)", "${(hsl.lightness * 100).toInt()}%", hsl.lightness, 0f..1f, {
                emitArgb(ColorMath.withAlpha(AccentColorValue.fromHsl(hsl.hue, hsl.saturation, it), alpha))
            })
            LabeledSlider("Saturación HSL", "${(hsl.saturation * 100).toInt()}%", hsl.saturation, 0f..1f, {
                emitArgb(ColorMath.withAlpha(AccentColorValue.fromHsl(hsl.hue, it, hsl.lightness), alpha))
            })
        }
        Spacer(Modifier.height(4.dp))
    }
}
