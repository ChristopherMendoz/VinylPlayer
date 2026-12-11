package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay

private const val LETTER_MS = 32
private const val LONGEST_MS = 1300

/** Letters fading in at once, at the writing edge. */
private const val EDGE = 3f

/**
 * Text that appears letter by letter. The whole text is laid out from the start, so nothing around it
 * moves while it is written.
 */
@Composable
internal fun TypedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    active: Boolean = true,
    delayMs: Int = 0
) {
    /** Where each letter begins; a pair of surrogates is one letter. */
    val letters = remember(text) { text.indices.filterNot { text[it].isLowSurrogate() } }
    val written = remember(text) { Animatable(0f) }
    val gate = LocalStoryGate.current
    LaunchedEffect(text, active) {
        written.snapTo(0f)
        if (!active) return@LaunchedEffect
        gate.pausableDelay(delayMs.toLong())
        written.animateTo(letters.size + EDGE, tween((letters.size * LETTER_MS).coerceAtMost(LONGEST_MS), easing = LinearEasing))
    }
    // Holds the story while the letters are still coming.
    HoldStory(active && written.value < letters.size + EDGE)
    val ink = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val shown = buildAnnotatedString {
        append(text)
        val position = written.value
        var letter = (position - EDGE).toInt().coerceAtLeast(0)
        while (letter < letters.size) {
            val strength = ((position - letter) / EDGE).coerceIn(0f, 1f)
            if (strength <= 0f) {
                addStyle(SpanStyle(color = ink.copy(alpha = 0f)), letters[letter], text.length)
                break
            }
            if (strength < 1f) {
                addStyle(SpanStyle(color = ink.copy(alpha = ink.alpha * strength)), letters[letter], letters.getOrElse(letter + 1) { text.length })
            }
            letter++
        }
    }
    Text(
        shown, modifier = modifier, style = style, color = ink, textAlign = textAlign,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis
    )
}

/**
 * Scrolls only when the content doesn't fit. Otherwise it takes no part in the gesture, so a swipe
 * goes straight to the stories.
 */
@Composable
internal fun Modifier.scrollWhenTaller(): Modifier {
    val state = rememberScrollState()
    return verticalScroll(state, enabled = state.maxValue > 0)
}
