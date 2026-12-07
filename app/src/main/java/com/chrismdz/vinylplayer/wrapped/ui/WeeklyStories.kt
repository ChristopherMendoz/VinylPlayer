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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.DayRecord
import com.chrismdz.vinylplayer.wrapped.domain.WeekPersonality
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary

private const val TOP_ARTISTS = 5
private const val WEEK_LETTERS = "LMXJVSD"

/** The artist of the week and the four that followed. */
@Composable
internal fun WeekArtistStory(summary: WrappedSummary, art: WrappedArt, active: Boolean) {
    val top = summary.total.artists.firstOrNull() ?: return
    Reveal(active, 0) { Eyebrow("Tu artista de la semana") }
    Reveal(active, 1) { ArtistPicture(art, top.artist.key, top.artist.name, Modifier.widthIn(max = 200.dp).fillMaxWidth(0.5f).aspectRatio(1f)) }
    Spacer(Modifier.height(VinylSpacing.sm))
    Reveal(active, 2) {
        Headline(top.artist.name, maxLines = 2)
        Caption("${WrappedFormat.duration(top.listenedMs)} · ${WrappedFormat.plays(top.plays)}")
    }
    Spacer(Modifier.height(VinylSpacing.sm))
    Reveal(active, 3) {
        summary.total.artists.take(TOP_ARTISTS).forEach { artist ->
            RankingRow(artist.position, artist.artist.name, WrappedFormat.plays(artist.plays), WrappedFormat.duration(artist.listenedMs)) {
                ArtistPicture(art, artist.artist.key, artist.artist.name, it)
            }
        }
    }
}

/** Monday to Sunday. */
@Composable
internal fun ActivityStory(summary: WrappedSummary, active: Boolean) {
    val listened = summary.days.filter { it.listenedMs > 0 }
    val most = summary.recordDay
    val least = listened.filter { it.epochDay != most?.epochDay }.minByOrNull { it.listenedMs }
    Reveal(active, 0) {
        Eyebrow("Así escuchaste música")
        Headline(if (most != null) "El ${WrappedFormat.weekday(most.epochDay)} fue tu día más activo" else "Tu semana, día a día")
    }
    Spacer(Modifier.height(VinylSpacing.lg))
    DayBars(summary.days, most?.epochDay, active)
    Spacer(Modifier.height(VinylSpacing.lg))
    Reveal(active, 1) {
        most?.let { Caption("Más activo: ${WrappedFormat.weekday(it.epochDay)} · ${WrappedFormat.duration(it.listenedMs)}") }
        least?.let { Caption("Más tranquilo con música: ${WrappedFormat.weekday(it.epochDay)} · ${WrappedFormat.duration(it.listenedMs)}") }
        Caption(if (listened.size == 1) "Escuchaste música un solo día" else "Escuchaste música ${listened.size} de 7 días")
    }
    Spacer(Modifier.height(VinylSpacing.xs))
    Reveal(active, 2) { Caption(WrappedFormat.weekComparison(summary)) }
}

@Composable
private fun DayBars(days: List<DayRecord>, highlighted: Long?, active: Boolean) {
    val max = days.maxOfOrNull { it.listenedMs }?.coerceAtLeast(1L) ?: 1L
    val total = days.sumOf { it.listenedMs }.coerceAtLeast(1L)
    val growth by animateFloatAsState(if (active) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "day-bars")
    HoldStory(active && growth < 1f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        days.forEachIndexed { index, day ->
            val share = WrappedFormat.share((day.listenedMs.toDouble() / total).toFloat())
            val description = "${WrappedFormat.weekday(day.epochDay)}: ${WrappedFormat.duration(day.listenedMs)}, $share"
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    if (day.listenedMs > 0) "${WrappedFormat.minutes(day.listenedMs)}′" else "–",
                    style = MaterialTheme.typography.labelSmall, color = WrappedColors.Cream, maxLines = 1
                )
                Box(Modifier.height(150.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val fraction = if (day.listenedMs > 0) (day.listenedMs.toFloat() / max).coerceAtLeast(0.03f) else 0.01f
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(fraction * growth).background(
                            if (day.epochDay == highlighted) WrappedColors.Copper else WrappedColors.Sage.copy(alpha = 0.45f),
                            RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                        )
                    )
                }
                Text(WEEK_LETTERS.getOrElse(index) { ' ' }.toString(), style = MaterialTheme.typography.labelSmall, color = WrappedColors.accentText)
                Text(share, style = MaterialTheme.typography.labelSmall, color = WrappedColors.Cream.copy(alpha = 0.6f), maxLines = 1)
            }
        }
    }
}

/** What the week's figures say, and nothing they don't. */
@Composable
internal fun PersonalityStory(summary: WrappedSummary, active: Boolean) {
    val traits = remember(summary) { WeekPersonality.traits(summary) }
    Reveal(active, 0) {
        Eyebrow("Tu personalidad musical de la semana")
        Headline(traits.firstOrNull()?.title ?: "Todavía sin un patrón claro")
        Caption(
            traits.firstOrNull()?.detail
                ?: if (summary.total.plays < WeekPersonality.MIN_PLAYS) "Con tan pocas reproducciones válidas no se puede concluir nada."
                else "Esta semana nada destacó lo suficiente sobre lo demás."
        )
    }
    traits.drop(1).forEachIndexed { index, trait ->
        Spacer(Modifier.height(VinylSpacing.md))
        Reveal(active, index + 1) {
            Column(
                Modifier.fillMaxWidth().background(WrappedColors.Panel.copy(alpha = 0.9f), RoundedCornerShape(16.dp)).padding(VinylSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(trait.title, style = MaterialTheme.typography.titleMedium, color = WrappedColors.accentText, textAlign = TextAlign.Center)
                Text(trait.detail, style = MaterialTheme.typography.bodyMedium, color = WrappedColors.Cream, textAlign = TextAlign.Center)
            }
        }
    }
}
