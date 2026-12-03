package com.chrismdz.vinylplayer.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.chrismdz.vinylplayer.settings.AccentColorValue
import kotlinx.coroutines.delay

private const val TINT_MS = 650

/** The colors of one album's screen. The app's theme is not touched outside it. */
@Immutable
internal data class AlbumTint(
    /** Controls, indicators and the playing song. */
    val accent: Color,
    val onAccent: Color,
    val title: Color,
    val trackTitle: Color,
    /** Numbering and small labels. */
    val secondary: Color,
    /** Artists, durations and other facts. */
    val muted: Color,
    /** Icons and text over the strongest part of the backdrop. */
    val chrome: Color
) {
    val surface: Color get() = accent.copy(alpha = 0.16f)
    val divider: Color get() = accent.copy(alpha = 0.24f)
}

/**
 * The tint of the album [albumKey], read from its cover through the shared cover cache and eased in.
 * A cover that is still loading keeps the colors of this album; another album never inherits them.
 */
@Composable
internal fun rememberAlbumTint(albumKey: String, artwork: Bitmap?): AlbumTint {
    val fallback = MaterialTheme.colorScheme.primary
    var look by remember(albumKey) { mutableStateOf(artwork?.let(CoverAmbienceCache::peekLook)) }
    LaunchedEffect(albumKey, artwork) {
        if (artwork != null) {
            look = CoverAmbienceCache.look(artwork)
        } else {
            // Give a lazily loaded cover a moment before concluding there is none.
            delay(700)
            look = null
        }
    }
    val target = remember(look, fallback) {
        val ambience = look?.ambience ?: CoverAmbience.Neutral
        AlbumTintRules.colors(
            look?.accents, ambience.primary.toArgb(), ambience.secondary.toArgb(),
            VinylPalette.Background.toArgb(), fallback.toArgb()
        )
    }

    @Composable
    fun eased(argb: Int): Color {
        val color by animateColorAsState(Color(argb), tween(TINT_MS), label = "album-tint")
        return color
    }
    return AlbumTint(
        eased(target.accent), eased(target.onAccent), eased(target.title), eased(target.trackTitle),
        eased(target.secondary), eased(target.muted), eased(target.chrome)
    )
}

/**
 * Applies [tint] to the shared components inside the album screen (pills, play button, scrollbar,
 * playing bars) by overriding the theme only around [content].
 */
@Composable
internal fun AlbumTintTheme(tint: AlbumTint, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = tint.accent,
            onPrimary = tint.onAccent,
            surfaceContainerHighest = tint.surface,
            onSurface = tint.muted
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}

/** Turns a cover's accents into legible colors. Plain ARGB, so it can be checked without a device. */
internal object AlbumTintRules {
    data class Colors(
        val accent: Int,
        val onAccent: Int,
        val title: Int,
        val trackTitle: Int,
        val secondary: Int,
        val muted: Int,
        val chrome: Int
    )

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val LARGE_TEXT = 3.0f
    private const val SMALL_TEXT = 4.5f

    fun colors(accents: CoverPalette.Accents?, backdropTop: Int, backdropMiddle: Int, base: Int, fallback: Int): Colors {
        // Where most text sits: the backdrop's second color already fading into the page.
        val behind = mix(backdropMiddle, base, 0.3f)
        if (accents == null) {
            // A cover without color keeps the app's own look: white text and the usual accent.
            val accent = readable(fallback, behind, LARGE_TEXT)
            return Colors(
                accent, AccentColorValue.highContrastForeground(accent, base), WHITE, WHITE,
                mix(WHITE, behind, 0.35f), mix(WHITE, behind, 0.28f), WHITE
            )
        }
        val hsl = AccentColorValue.toHsl(accents.primary)
        val primary = AccentColorValue.fromHsl(hsl.hue, hsl.saturation.coerceAtMost(0.88f), hsl.lightness)
        val accent = readable(primary, behind, LARGE_TEXT)
        val second = accents.secondary ?: AccentColorValue.fromHsl(hsl.hue + 24f, hsl.saturation * 0.8f, 0.72f)
        val soft = AccentColorValue.fromHsl(hsl.hue, (hsl.saturation * 0.45f).coerceAtMost(0.34f), 0.7f)
        return Colors(
            accent = accent,
            onAccent = AccentColorValue.highContrastForeground(accent, base),
            title = accent,
            trackTitle = readable(primary, behind, SMALL_TEXT),
            secondary = readable(second, behind, SMALL_TEXT),
            muted = readable(soft, behind, SMALL_TEXT),
            chrome = readable(primary, backdropTop, LARGE_TEXT)
        )
    }

    /** The same hue, as light as needed to reach [ratio] against [background]; white if it can't. */
    fun readable(color: Int, background: Int, ratio: Float): Int {
        val hsl = AccentColorValue.toHsl(color)
        var lightness = hsl.lightness.coerceAtLeast(0.45f)
        while (lightness <= 0.94f) {
            val candidate = AccentColorValue.fromHsl(hsl.hue, hsl.saturation, lightness)
            if (contrast(candidate, background) >= ratio) return candidate
            lightness += 0.02f
        }
        return WHITE
    }

    /** WCAG contrast ratio of two opaque colors. */
    fun contrast(first: Int, second: Int): Float {
        val a = luminance(first)
        val b = luminance(second)
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    private fun luminance(argb: Int): Float {
        fun linear(channel: Int): Float {
            val value = channel / 255f
            return if (value <= 0.04045f) value / 12.92f else Math.pow((value + 0.055) / 1.055, 2.4).toFloat()
        }
        return 0.2126f * linear(argb shr 16 and 0xFF) + 0.7152f * linear(argb shr 8 and 0xFF) + 0.0722f * linear(argb and 0xFF)
    }

    private fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = from shr shift and 0xFF
            val b = to shr shift and 0xFF
            return (a + (b - a) * amount).toInt()
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
