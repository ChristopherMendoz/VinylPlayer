package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.PreviousFigures
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedPeriod
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary

private val Panel = RoundedCornerShape(16.dp)

/** This week against the one before, or this year against the last. */
@Composable
internal fun ComparisonStory(summary: WrappedSummary, active: Boolean) {
    val before = WrappedCalendar.previous(summary.period)
    val previous = summary.previous
    val now = WrappedFormat.periodName(summary.period)
    val then = WrappedFormat.periodName(before)
    Reveal(active, 0) {
        Eyebrow("$now frente a ${then.lowercase()}")
        Headline(headline(summary, previous))
    }
    Spacer(Modifier.height(VinylSpacing.lg))
    if (previous == null) {
        Reveal(active, 1) { Caption(nothingBefore(summary.period, before)) }
        return
    }
    Reveal(active, 1) { MinuteBars(then, previous.listenedMs, now, summary.total.listenedMs, active) }
    Spacer(Modifier.height(VinylSpacing.md))
    Reveal(active, 2) {
        Column(
            Modifier.fillMaxWidth().background(WrappedColors.Panel.copy(alpha = 0.9f), Panel).padding(VinylSpacing.md),
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.xs)
        ) {
            Figures("", then, now, WrappedColors.accentText)
            Figures("Reproducciones", number(previous.plays), number(summary.total.plays))
            Figures("Canciones distintas", number(previous.distinctSongs), number(summary.total.distinctSongs))
            Figures("Artistas", number(previous.artistCount), number(summary.total.artistCount))
            Figures("Días con música", number(previous.days), number(summary.daysWith(summary.heard.map { it.trackId }).size))
        }
    }
    Spacer(Modifier.height(VinylSpacing.md))
    Reveal(active, 3) {
        change("Artista n.º 1", previous.topArtist, summary.total.artists.firstOrNull()?.artist?.name)?.let { Caption(it) }
        change("Canción n.º 1", previous.topSong, summary.total.songs.firstOrNull()?.track?.title)?.let { Caption(it) }
        if (!previous.complete) {
            Spacer(Modifier.height(VinylSpacing.xs))
            Text(
                "El registro no cubre ${if (summary.isWeekly) "toda la semana anterior" else "todo el año anterior"}, " +
                    "así que las cifras no están en igualdad de condiciones.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun headline(summary: WrappedSummary, previous: PreviousFigures?): String {
    if (previous == null) return "Aún no hay con qué comparar"
    // A percentage only between periods that are both whole.
    val comparison = summary.comparison ?: return "Antes y ahora"
    val more = summary.total.listenedMs - comparison.previousListenedMs
    return when {
        more > 0 -> "Escuchaste más música"
        more < 0 -> "Escuchaste menos música"
        else -> "Escuchaste lo mismo"
    } + "\n" + WrappedFormat.comparison(summary).orEmpty()
}

private fun nothingBefore(period: WrappedPeriod, before: WrappedPeriod): String =
    if (period.isWeekly) "No hay música registrada en la semana anterior (${WrappedFormat.periodRange(before)}). " +
        "Con dos semanas seguidas, aquí las verás lado a lado."
    else "No hay música registrada en ${before.year}. En tu Vinyl Wrapped ${period.year + 1} verás los dos años lado a lado."

private fun number(value: Int) = WrappedFormat.number(value.toLong())

private fun change(label: String, before: String?, now: String?): String? = when {
    now == null -> null
    before == null -> "$label: $now"
    before == now -> "$label: repite $now"
    else -> "$label: de $before a $now"
}

@Composable
private fun Figures(label: String, before: String, now: String, color: Color = WrappedColors.Cream) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium, color = WrappedColors.Cream.copy(alpha = 0.75f))
        Text(before, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = color.copy(alpha = 0.6f), textAlign = TextAlign.End)
        Text(now, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = color, textAlign = TextAlign.End)
    }
}

@Composable
private fun MinuteBars(beforeName: String, beforeMs: Long, nowName: String, nowMs: Long, active: Boolean) {
    val max = maxOf(beforeMs, nowMs, 1L)
    val growth by animateFloatAsState(if (active) 1f else 0f, tween(800, easing = FastOutSlowInEasing), label = "comparison-bars")
    HoldStory(active && growth < 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VinylSpacing.sm)) {
        listOf(Triple(beforeName, beforeMs, WrappedColors.Sage), Triple(nowName, nowMs, WrappedColors.Copper))
            .forEach { (name, ms, color) ->
                val text = "$name: ${WrappedFormat.duration(ms)}"
                Column(Modifier.semantics(mergeDescendants = true) { contentDescription = text }) {
                    Text(text, style = MaterialTheme.typography.titleSmall, color = WrappedColors.Cream)
                    Box(Modifier.fillMaxWidth().height(22.dp).background(WrappedColors.Panel, RoundedCornerShape(11.dp))) {
                        Box(
                            Modifier.fillMaxWidth((ms.toFloat() / max).coerceAtLeast(0.02f) * growth).fillMaxHeight()
                                .background(color, RoundedCornerShape(11.dp))
                        )
                    }
                }
            }
    }
}
