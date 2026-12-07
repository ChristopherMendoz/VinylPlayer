package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxSize

private val BarHeight = 3.dp

/**
 * One segment per story: the ones behind are full, the current one fills as its observation time
 * passes and the ones ahead are empty. It reads the controller while drawing, so it follows the
 * timer without recomposing. While the current story is still animating it stays empty, with a
 * lighter track, instead of pretending that it has been looked at.
 */
@Composable
internal fun StoryProgressBar(controller: WrappedStoryController, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(BarHeight).semantics { contentDescription = "Historia ${current + 1} de ${controller.stories.size}" },
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(controller.stories.size) { page -> Segment(controller, page, current) }
    }
}

@Composable
private fun RowScope.Segment(controller: WrappedStoryController, page: Int, current: Int) {
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.weight(1f).fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val corner = CornerRadius(size.height / 2f)
            val animating = page == current && controller.isAnimating(page)
            drawRoundRect(Color.White.copy(alpha = if (animating) 0.38f else 0.24f), size = size, cornerRadius = corner)
            val fraction = when {
                page < current -> 1f
                page > current -> 0f
                else -> controller.fraction(page)
            }
            if (fraction > 0f) {
                drawRoundRect(accent, size = Size(size.width * fraction, size.height), cornerRadius = corner)
            }
        }
    }
}
