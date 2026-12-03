package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.SectionLabel
import com.chrismdz.vinylplayer.ui.VinylShapes
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.PeriodStats
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.RankedArtist
import com.chrismdz.vinylplayer.wrapped.domain.RankedSong
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.share.WrappedCardKind

internal enum class RankingKind(val title: String, val card: WrappedCardKind) {
    ARTISTS("Artistas", WrappedCardKind.ARTISTS),
    SONGS("Canciones", WrappedCardKind.SONGS),
    ALBUMS("Álbumes", WrappedCardKind.ALBUMS)
}

private val rankingSizes = listOf(5, 10, 20)

@Composable
private fun DetailBar(title: String, onBack: () -> Unit, onShare: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = MaterialTheme.colorScheme.onBackground) }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onShare != null) {
            IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Compartir tarjeta", tint = MaterialTheme.colorScheme.onBackground) }
        }
    }
}

@Composable
internal fun RankingScreen(
    initial: RankingKind,
    summary: WrappedSummary,
    art: WrappedArt,
    onBack: () -> Unit,
    onShare: (WrappedCardKind) -> Unit
) {
    var kindName by rememberSaveable { mutableStateOf(initial.name) }
    var size by rememberSaveable { mutableIntStateOf(5) }
    val kind = RankingKind.valueOf(kindName)
    var expanded by remember(kind) { mutableStateOf<String?>(null) }
    val available = when (kind) {
        RankingKind.ARTISTS -> summary.total.artists.size
        RankingKind.SONGS -> summary.total.songs.size
        RankingKind.ALBUMS -> summary.total.albums.size
    }
    fun toggle(key: String) { expanded = if (expanded == key) null else key }

    Column(Modifier.fillMaxSize().padding(horizontal = VinylSpacing.screenHorizontal)) {
        DetailBar("Ranking · ${WrappedFormat.periodName(summary.period)}", onBack, if (available > 0) ({ onShare(kind.card) }) else null)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
            RankingKind.entries.forEach { item -> LibraryPill(item.title, selected = item == kind) { kindName = item.name } }
        }
        Spacer(Modifier.height(VinylSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
            rankingSizes.forEach { option -> LibraryPill("Top $option", selected = option == size) { size = option } }
        }
        Text(
            when (kind) {
                RankingKind.ARTISTS -> "Por reproducciones ponderadas: en colaboraciones pesa más el artista principal."
                RankingKind.SONGS -> "Por reproducciones válidas; a igualdad, por tiempo y por la que escuchaste antes."
                RankingKind.ALBUMS -> "Por puntuación de álbum: cuánto lo escuchaste y qué tan repartido entre sus canciones."
            } + if (available in 1 until size) " Solo hay $available con datos." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = VinylSpacing.xs)
        )
        if (available == 0) {
            EmptyNote(
                if (kind == RankingKind.ALBUMS) "Ningún álbum cumple todavía el mínimo de canciones distintas escuchadas."
                else "Todavía no hay datos suficientes para este ranking."
            )
        } else LazyColumn(Modifier.fillMaxSize()) {
            when (kind) {
                RankingKind.ARTISTS -> items(summary.total.artists.take(size), key = { it.artist.key }) { item ->
                    ArtistEntry(item, art, expanded == item.artist.key, summary.months.size) { toggle(item.artist.key) }
                }
                RankingKind.SONGS -> items(summary.total.songs.take(size), key = { it.track.trackId }) { item ->
                    val key = item.track.trackId.toString()
                    SongEntry(item, art, expanded == key, summary.months.size) { toggle(key) }
                }
                RankingKind.ALBUMS -> items(summary.total.albums.take(size), key = { it.key }) { item ->
                    AlbumEntry(item, art, expanded == item.key, summary.months.size) { toggle(item.key) }
                }
            }
        }
    }
}

@Composable
private fun SongEntry(item: RankedSong, art: WrappedArt, expanded: Boolean, months: Int, onToggle: () -> Unit) {
    Column {
        RankingRow(
            item.position, item.track.title,
            "${item.track.artist} · ${WrappedFormat.duration(item.listenedMs)}", "${item.plays}×", onClick = onToggle
        ) { SongPicture(art, item.track, it) }
        ItemStats(
            expanded, item.plays, item.listenedMs, item.share, item.monthlyMs, months,
            listOfNotNull(
                item.firstHeardMs?.let { "Primera escucha: ${WrappedFormat.dayAndMonth(it)}" },
                "Álbum: ${item.track.album}"
            ).joinToString("\n")
        )
    }
}

@Composable
private fun ArtistEntry(item: RankedArtist, art: WrappedArt, expanded: Boolean, months: Int, onToggle: () -> Unit) {
    Column {
        RankingRow(
            item.position, item.artist.name,
            "${WrappedFormat.duration(item.listenedMs)} · ${WrappedFormat.share(item.share)}", "${item.plays}×", onClick = onToggle
        ) { ArtistPicture(art, item.artist.key, item.artist.name, it) }
        ItemStats(
            expanded, item.plays, item.listenedMs, item.share, item.monthlyMs, months,
            "Puntuación ponderada: ${WrappedFormat.credit(item.credit)}\n" +
                item.topSongs.joinToString("\n") { "${it.position}. ${it.track.title} · ${it.plays}×" }
        )
    }
}

@Composable
private fun AlbumEntry(item: RankedAlbum, art: WrappedArt, expanded: Boolean, months: Int, onToggle: () -> Unit) {
    Column {
        RankingRow(
            item.position, item.name,
            "${item.artistLabel} · ${WrappedFormat.plays(item.plays)}", WrappedFormat.duration(item.listenedMs), onClick = onToggle
        ) { AlbumPicture(art, item, it) }
        ItemStats(
            expanded, item.plays, item.listenedMs, item.share, item.monthlyMs, months,
            item.totalTracks?.let { "${item.distinctTracks} de $it canciones escuchadas" }
                ?: "${item.distinctTracks} canciones escuchadas · total del álbum desconocido"
        )
    }
}

@Composable
private fun ItemStats(visible: Boolean, plays: Int, listenedMs: Long, share: Float, monthlyMs: List<Long>, months: Int, detail: String) {
    AnimatedVisibility(visible) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = VinylSpacing.xs).clip(VinylShapes.group)
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(VinylSpacing.md),
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.xs)
        ) {
            Text(
                "${WrappedFormat.plays(plays)} · ${WrappedFormat.duration(listenedMs)} · ${WrappedFormat.share(share)} de tu escucha",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            // A week has no months to break down.
            if (months > 0) MonthBars(monthlyMs.take(months), height = 56.dp)
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun MonthsScreen(initialMonth: Int, summary: WrappedSummary, art: WrappedArt, onBack: () -> Unit) {
    var month by rememberSaveable { mutableIntStateOf(initialMonth) }
    val stats: PeriodStats = summary.months[month - 1].stats

    Column(Modifier.fillMaxSize().padding(horizontal = VinylSpacing.screenHorizontal)) {
        DetailBar("Meses de ${summary.year}", onBack)
        MonthBars(summary.months.map { it.stats.listenedMs }, height = 110.dp, highlighted = month, onSelect = { month = it })
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = VinylSpacing.md)) {
                    Text(WrappedFormat.month(month), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    if (!stats.isEmpty) {
                        Text(
                            "${WrappedFormat.duration(stats.listenedMs)} · ${WrappedFormat.plays(stats.plays)}" +
                                if (month == summary.busiestMonth) " · Mes más activo" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        WrappedFormat.monthComparison(summary, month)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (stats.isEmpty) {
                item { EmptyNote("No hay escuchas registradas en este mes.") }
            } else {
                if (stats.songs.isNotEmpty()) {
                    item { Section("Canciones destacadas") }
                    items(stats.songs.take(5), key = { "song-${it.track.trackId}" }) { song ->
                        RankingRow(song.position, song.track.title, song.track.artist, "${song.plays}×") { SongPicture(art, song.track, it) }
                    }
                }
                if (stats.artists.isNotEmpty()) {
                    item { Section("Artistas") }
                    items(stats.artists.take(5), key = { "artist-${it.artist.key}" }) { artist ->
                        RankingRow(artist.position, artist.artist.name, WrappedFormat.duration(artist.listenedMs), "${artist.plays}×") {
                            ArtistPicture(art, artist.artist.key, artist.artist.name, it)
                        }
                    }
                }
                if (stats.albums.isNotEmpty()) {
                    item { Section("Álbumes") }
                    items(stats.albums.take(5), key = { "album-${it.key}" }) { album ->
                        RankingRow(album.position, album.name, album.artistLabel, WrappedFormat.duration(album.listenedMs)) {
                            AlbumPicture(art, album, it)
                        }
                    }
                }
            }
            if (summary.total.artists.isNotEmpty()) {
                item { Section("Evolución de tus artistas del año") }
                items(summary.total.artists.take(5), key = { "trend-${it.artist.key}" }) { artist ->
                    Column(Modifier.fillMaxWidth().padding(bottom = VinylSpacing.md)) {
                        Text(
                            "${artist.artist.name} · ${WrappedFormat.duration(artist.monthlyMs[month - 1])} en ${WrappedFormat.month(month).lowercase()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = VinylSpacing.xxs)
                        )
                        MonthBars(artist.monthlyMs.take(summary.months.size), height = 40.dp, highlighted = month, labels = false, onSelect = { month = it })
                    }
                }
            }
            item { Spacer(Modifier.height(VinylSpacing.xl)) }
        }
    }
}

@Composable
private fun Section(text: String) {
    SectionLabel(text, Modifier.padding(top = VinylSpacing.lg))
}

@Composable
internal fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(VinylSpacing.xxl)
    )
}
