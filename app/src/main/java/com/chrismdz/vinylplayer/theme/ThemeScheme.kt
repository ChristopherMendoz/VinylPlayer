package com.chrismdz.vinylplayer.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Opaque mix of two colours, keeping the alpha of [base]. */
private fun blend(base: Color, toward: Color, amount: Float): Color =
    lerp(base.copy(alpha = 1f), toward.copy(alpha = 1f), amount).copy(alpha = base.alpha)

/**
 * Lays the colours of a custom theme over a base scheme. The accent is not touched here: the theme already
 * gives it as `primary`, and everything derived from it (`onPrimary` and the rest) stays as before.
 * Every role maps onto tokens the whole app already reads, so no screen needs to know about themes.
 */
internal fun ColorScheme.withCustomTheme(theme: CustomTheme): ColorScheme {
    fun color(role: ColorRole) = Color(theme.applied(role))
    val background = color(ColorRole.BACKGROUND)
    val sheet = color(ColorRole.SHEET)
    val card = color(ColorRole.CARD)
    val text = color(ColorRole.TEXT)
    val secondary = color(ColorRole.TEXT_SECONDARY)
    val line = color(ColorRole.OUTLINE)
    return copy(
        background = background,
        onBackground = text,
        surface = sheet,
        onSurface = text,
        onSecondaryContainer = text,
        surfaceVariant = blend(card, text, 0.06f),
        onSurfaceVariant = secondary,
        surfaceContainerLowest = background,
        surfaceContainerLow = sheet,
        surfaceContainer = card,
        surfaceContainerHigh = blend(card, text, 0.06f),
        surfaceContainerHighest = blend(card, text, 0.12f),
        outline = line,
        outlineVariant = line.copy(alpha = line.alpha * 0.5f)
    )
}
