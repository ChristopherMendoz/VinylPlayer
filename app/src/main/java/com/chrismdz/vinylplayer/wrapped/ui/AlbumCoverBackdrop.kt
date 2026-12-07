package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.chrismdz.vinylplayer.settings.AccentColorValue
import com.chrismdz.vinylplayer.ui.CoverAmbience
import com.chrismdz.vinylplayer.ui.coverAmbienceBackground
import com.chrismdz.vinylplayer.ui.rememberAnimatedCoverAmbience
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Saturation under which a cover counts as black, white or grey: its own colour has nothing to give. */
private const val GREY_BELOW = 0.25f

/**
 * The backdrop of a cover in the top albums: the same one the album screen paints, with the
 * grooves of the section on top. A cover with hardly any colour (black, grey, none at all) would give a
 * flat, dull field, so its tones are mixed with the section's green and the theme's accent and a pair of
 * soft lights drifts through them. The more colourless the cover, the stronger the mix; a colourful one is
 * left as it is.
 */
@Composable
internal fun AlbumCoverBackdrop(cover: Bitmap?, modifier: Modifier = Modifier, extras: List<Bitmap?> = emptyList()) {
    val ambience = rememberAnimatedCoverAmbience(cover)
    // The closing shelf adds the next covers: the first keeps the main tone, the others tint the rest of the page.
    val second = rememberAnimatedCoverAmbience(extras.getOrNull(0))
    val third = rememberAnimatedCoverAmbience(extras.getOrNull(1))
    val together by animateFloatAsState(if (extras.isEmpty()) 0f else 1f, tween(650), label = "backdrop-together")
    val accent = MaterialTheme.colorScheme.primary
    val reduced = rememberReducedMotion()
    val clock = rememberLoop(30_000, reduced)

    // 0 for a vivid cover, 1 for a colourless one; derived from the (animated) tone, so it eases between albums.
    val saturation = AccentColorValue.toHsl(ambience.primary.toArgb()).saturation
    val colourless = (1f - saturation / GREY_BELOW).coerceIn(0f, 1f)
    val single = CoverAmbience(
        primary = lerp(ambience.primary, lerp(Backdrop.ALBUMS.light, Color.Black, 0.1f), colourless * 0.8f),
        secondary = lerp(ambience.secondary, lerp(accent, Color.Black, 0.6f), colourless * 0.7f)
    )
    val mixed = CoverAmbience(single.primary, lerp(single.secondary, second.secondary, together * 0.85f))

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().coverAmbienceBackground(mixed, base = WrappedColors.Page))
        // Light moving through the colour; it only shows much when the cover gave little of its own.
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            val turn = clock() * (2 * PI).toFloat()
            val strength = (0.1f + 0.3f * colourless).coerceAtLeast(0.3f * together)
            val upper = Offset(size.width * (0.5f + 0.4f * sin(turn)), size.height * (0.3f + 0.1f * cos(turn * 2)))
            val lower = Offset(size.width * (0.5f + 0.42f * cos(turn)), size.height * (0.7f + 0.08f * sin(turn * 2)))
            drawRect(
                Brush.radialGradient(
                    listOf(lerp(lerp(mixed.primary, second.primary, together), Color.White, 0.3f).copy(alpha = strength), Color.Transparent),
                    center = upper, radius = size.width * 0.8f
                )
            )
            drawRect(
                Brush.radialGradient(
                    listOf(lerp(lerp(accent, Color.Black, 0.3f), third.primary, together).copy(alpha = strength * 0.8f), Color.Transparent),
                    center = lower, radius = size.width * 0.9f
                )
            )
        }
        // The grooves and their reflections stay on top, in a light tone of the cover.
        GrooveBackground(Backdrop.ALBUMS, over = lerp(mixed.primary, Color.White, 0.55f))
    }
}
