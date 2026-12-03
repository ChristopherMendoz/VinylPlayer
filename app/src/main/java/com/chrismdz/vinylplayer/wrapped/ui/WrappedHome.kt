package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.SectionLabel
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.data.WrappedEntry
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedType
import java.time.Month

private val CardShape = RoundedCornerShape(20.dp)
private const val COVER_SIDE = 320

/** The entrance of Vinyl Wrapped: what is featured today and everything published before. */
@Composable
internal fun WrappedHome(
    state: WrappedUiState,
    art: WrappedArt,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    var historyName by rememberSaveable { mutableStateOf(WrappedType.WEEKLY.name) }
    val history = WrappedType.valueOf(historyName)
    val today = state.today
    val week = state.entries.firstOrNull { it.period.isWeekly && it.period.isFeatured(today) }
    val year = state.entries.firstOrNull { !it.period.isWeekly && it.period.isFeatured(today) }
    val past = state.entries.filter { it.period.type == history && !it.period.isFeatured(today) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = VinylSpacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(VinylSpacing.sm)
    ) {
        item {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cerrar Vinyl Wrapped", tint = WrappedColors.Cream)
                }
                SleeveTitle("Vinyl Wrapped", WrappedColors.Cream, 22.sp)
            }
        }
        if (state.error != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
                    Note(state.error)
                    LibraryPill("Reintentar", selected = true, onClick = onRetry)
                }
            }
        }
        if (state.loading && state.entries.isEmpty()) {
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (!state.hasHistory) {
            item {
                Note(
                    "Tu historial empieza ahora. VinylPlayer registra en este dispositivo lo que escuchas; " +
                        "cada lunes tendrás el resumen de tu semana."
                )
            }
        } else {
            item { SectionLabel("Tu semana") }
            item {
                if (week != null) {
                    Featured(
                        week, art, WrappedColors.Copper,
                        "Disponible hasta el ${WrappedFormat.weekdayDate(week.period.availableUntil.minusDays(1))}", onOpen
                    )
                } else {
                    val last = WrappedCalendar.featuredWeek(today)
                    Note(
                        "No hay escuchas en la ${WrappedFormat.periodName(last).lowercase()} (${WrappedFormat.periodRange(last)}). " +
                            "El próximo Weekly Wrapped llega el ${WrappedFormat.weekdayDate(WrappedCalendar.nextWeeklyPublication(today))}."
                    )
                }
            }
            item { SectionLabel("Tu año") }
            item {
                when {
                    year != null -> Featured(
                        year, art, WrappedColors.Gold,
                        if (year.live) "Sigue sumando hasta el 31 de diciembre" else "Disponible durante todo diciembre", onOpen
                    )
                    today.month == Month.DECEMBER -> Note(
                        "No hay escuchas registradas en ${WrappedFormat.periodRange(WrappedCalendar.year(today.year))}, " +
                            "así que todavía no hay Yearly Wrapped."
                    )
                    else -> Note("El Yearly Wrapped ${today.year} se publica el 1 de diciembre.")
                }
            }
            item { SectionLabel("Historial") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
                    LibraryPill("Semanales", selected = history == WrappedType.WEEKLY) { historyName = WrappedType.WEEKLY.name }
                    LibraryPill("Anuales", selected = history == WrappedType.YEARLY) { historyName = WrappedType.YEARLY.name }
                }
            }
            if (past.isEmpty()) {
                item { Note("Todavía no hay resúmenes anteriores.") }
            } else {
                items(past, key = { it.period.id }) { HistoryRow(it, art, onOpen) }
            }
            item { Box(Modifier.height(VinylSpacing.xl)) }
        }
    }
}

@Composable
private fun Featured(entry: WrappedEntry, art: WrappedArt, color: Color, availability: String, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.34f), WrappedColors.Panel)))
            .border(1.5.dp, color.copy(alpha = 0.8f), CardShape)
            .clickable(onClickLabel = "Abrir") { onOpen(entry.period.id) }
            .padding(VinylSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = VinylSpacing.sm), verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
            Text(WrappedFormat.badge(entry.period), style = MaterialTheme.typography.labelSmall, color = color)
            SleeveTitle(
                "${WrappedFormat.number(WrappedFormat.minutes(entry.listenedMs))} minutos", WrappedColors.Cream, 24.sp,
                align = androidx.compose.ui.text.style.TextAlign.Start, maxLines = 1
            )
            Line(WrappedFormat.periodRange(entry.period), WrappedColors.Cream)
            entry.artistName?.let { Line(it, color) }
            entry.song?.let { Line(it.title, WrappedColors.Cream.copy(alpha = 0.75f)) }
            Line(availability, WrappedColors.Cream.copy(alpha = 0.6f))
        }
        EntryPicture(entry, art, 104.dp, color)
    }
}

@Composable
private fun HistoryRow(entry: WrappedEntry, art: WrappedArt, onOpen: (String) -> Unit) {
    val color = if (entry.period.isWeekly) WrappedColors.Copper else WrappedColors.Gold
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(WrappedColors.Panel)
            .clickable(onClickLabel = "Abrir") { onOpen(entry.period.id) }.padding(VinylSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EntryPicture(entry, art, 60.dp, color)
        Column(Modifier.weight(1f).padding(horizontal = VinylSpacing.sm)) {
            Text(
                if (entry.period.isWeekly) "${WrappedFormat.periodName(entry.period)} · ${entry.period.year}" else entry.period.year.toString(),
                style = MaterialTheme.typography.titleMedium, color = WrappedColors.Cream
            )
            Line(WrappedFormat.periodRange(entry.period), color)
            Line(
                listOfNotNull(entry.artistName, entry.song?.title).joinToString(" · ").ifEmpty { "Sin canción destacada" },
                WrappedColors.Cream.copy(alpha = 0.7f)
            )
        }
        Text(WrappedFormat.duration(entry.listenedMs), style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** The top song's picture, or the artist's; a plain record when neither is on the device any more. */
@Composable
private fun EntryPicture(entry: WrappedEntry, art: WrappedArt, side: Dp, color: Color) {
    val picture by produceState<Bitmap?>(null, entry.period.id, art.library) {
        value = entry.song?.let { art.images.song(it, art.library, COVER_SIDE) }
            ?: entry.artistKey?.let { art.images.artist(it) }
    }
    val bitmap = picture
    if (bitmap != null) Picture(bitmap, Modifier.size(side), RoundedCornerShape(10.dp), entry.song?.title.orEmpty())
    else VinylDisc(Modifier.size(side), accent = color)
}

@Composable
private fun Line(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().background(WrappedColors.Panel, CardShape).padding(VinylSpacing.md)
    )
}
