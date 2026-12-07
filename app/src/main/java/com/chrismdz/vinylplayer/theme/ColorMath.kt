package com.chrismdz.vinylplayer.theme

import com.chrismdz.vinylplayer.settings.AccentColorValue
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Hue 0–360, saturation and value 0–1. */
internal data class Hsv(val hue: Float, val saturation: Float, val value: Float)

/**
 * Colour arithmetic for Theme Studio, on packed ARGB ints. HSL conversions are not repeated here:
 * [AccentColorValue] already has them and is used for that.
 *
 * Hex text convention: `#RGB`, `#RRGGBB` and `#RRGGBBAA` (alpha last, as in CSS). ARGB text is
 * deliberately not accepted, because it cannot be told apart from RGBA.
 */
internal object ColorMath {
    fun alpha(argb: Int): Int = argb ushr 24
    fun red(argb: Int): Int = (argb shr 16) and 0xFF
    fun green(argb: Int): Int = (argb shr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF

    fun rgb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (red.coerceIn(0, 255) shl 16) or (green.coerceIn(0, 255) shl 8) or blue.coerceIn(0, 255)

    fun withAlpha(argb: Int, alpha: Int): Int = (argb and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    fun opaque(argb: Int): Int = argb or (0xFF shl 24)

    // ---- Hex ----------------------------------------------------------------------------------

    /** `#RRGGBB`, or `#RRGGBBAA` when [includeAlpha]. */
    fun toHex(argb: Int, includeAlpha: Boolean = false): String =
        if (includeAlpha) String.format(Locale.US, "#%02X%02X%02X%02X", red(argb), green(argb), blue(argb), alpha(argb))
        else String.format(Locale.US, "#%02X%02X%02X", red(argb), green(argb), blue(argb))

    /** Null when [text] is not a complete, valid colour. The `#` is optional. */
    fun parseHex(text: String): Int? {
        val digits = text.trim().removePrefix("#")
        if (digits.isEmpty() || digits.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return when (digits.length) {
            3 -> {
                val r = digits.substring(0, 1).repeat(2).toInt(16)
                val g = digits.substring(1, 2).repeat(2).toInt(16)
                val b = digits.substring(2, 3).repeat(2).toInt(16)
                rgb(255, r, g, b)
            }
            6 -> rgb(255, digits.substring(0, 2).toInt(16), digits.substring(2, 4).toInt(16), digits.substring(4, 6).toInt(16))
            8 -> rgb(
                digits.substring(6, 8).toInt(16),
                digits.substring(0, 2).toInt(16), digits.substring(2, 4).toInt(16), digits.substring(4, 6).toInt(16)
            )
            else -> null
        }
    }

    // ---- HSV ----------------------------------------------------------------------------------

    /** [fallbackHue] is kept for greys, whose hue is undefined; it stops the picker jumping to red. */
    fun toHsv(argb: Int, fallbackHue: Float = 0f): Hsv {
        val r = red(argb) / 255f
        val g = green(argb) / 255f
        val b = blue(argb) / 255f
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val delta = high - low
        val hue = when {
            delta == 0f -> fallbackHue
            high == r -> 60f * (((g - b) / delta) % 6f)
            high == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Hsv(hue, if (high == 0f) 0f else delta / high, high)
    }

    fun fromHsv(hue: Float, saturation: Float, value: Float, alpha: Int = 255): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val chroma = v * s
        val x = chroma * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - chroma
        val (r, g, b) = when {
            h < 60f -> Triple(chroma, x, 0f)
            h < 120f -> Triple(x, chroma, 0f)
            h < 180f -> Triple(0f, chroma, x)
            h < 240f -> Triple(0f, x, chroma)
            h < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        return rgb(alpha, Math.round((r + m) * 255f), Math.round((g + m) * 255f), Math.round((b + m) * 255f))
    }

    // ---- Contrast (WCAG 2.x) -------------------------------------------------------------------

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(argb: Int): Double = 0.2126 * linear(red(argb)) + 0.7152 * linear(green(argb)) + 0.0722 * linear(blue(argb))

    /** [foreground] laid over an opaque [background], as it would be seen. */
    fun composite(foreground: Int, background: Int): Int {
        val a = alpha(foreground) / 255f
        fun mix(f: Int, b: Int) = Math.round(f * a + b * (1f - a))
        return rgb(255, mix(red(foreground), red(background)), mix(green(foreground), green(background)), mix(blue(foreground), blue(background)))
    }

    /** WCAG contrast ratio, 1–21, of [foreground] on [background] (both seen over black if translucent). */
    fun contrast(foreground: Int, background: Int): Double {
        val base = composite(background, 0xFF000000.toInt())
        val shown = composite(foreground, base)
        val a = luminance(shown)
        val b = luminance(base)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    /**
     * The nearest colour to [foreground] (same hue and alpha) that reaches [target] on [background], found by
     * moving its lightness; white or black when no lightness does. Returns [foreground] if it already reads.
     */
    fun readableOn(foreground: Int, background: Int, target: Double): Int {
        if (contrast(foreground, background) >= target) return foreground
        val hsl = AccentColorValue.toHsl(foreground)
        val alpha = alpha(foreground)
        val backgroundIsDark = luminance(composite(background, 0xFF000000.toInt())) < 0.18
        // Away from the background first: lighter on dark, darker on light.
        val directions = if (backgroundIsDark) listOf(1f, -1f) else listOf(-1f, 1f)
        for (direction in directions) {
            for (step in 1..100) {
                val lightness = (hsl.lightness + direction * step / 100f).coerceIn(0f, 1f)
                val candidate = withAlpha(AccentColorValue.fromHsl(hsl.hue, hsl.saturation, lightness), alpha)
                if (contrast(candidate, background) >= target) return candidate
                if (lightness == 0f || lightness == 1f) break
            }
        }
        val white = withAlpha(0xFFFFFFFF.toInt(), alpha)
        val black = withAlpha(0xFF000000.toInt(), alpha)
        return if (contrast(white, background) >= contrast(black, background)) white else black
    }
}
