package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.share.WrappedCardKind

private const val CARD_RATIO = 0.56f
private const val HERO_SIDE = 720
private val CardShape = RoundedCornerShape(18.dp)

/** The closing story: the year in a few cards, swiped sideways, each one ready to share. */
@Composable
internal fun WrappedYearCards(
    summary: WrappedSummary,
    art: WrappedArt,
    audio: WrappedAudioController,
    active: Boolean,
    actions: StoryActions
) {
    val kinds = remember(summary) {
        listOfNotNull(
            WrappedCardKind.SUMMARY,
            WrappedCardKind.TOP_ARTIST.takeIf { summary.total.artists.isNotEmpty() },
            WrappedCardKind.TOP_SONG.takeIf { summary.total.songs.isNotEmpty() }
        )
    }
    val pager = rememberPagerState { kinds.size }
    val shown = kinds[pager.settledPage.coerceIn(0, kinds.lastIndex)]
    LaunchedEffect(active, shown) {
        if (!active) return@LaunchedEffect
        val winner = summary.total.artists.firstOrNull()
        val topSong = summary.total.songs.firstOrNull()
        // The artist's card sounds with that artist, the song's with that song; the first with the year's background music.
        if (shown == WrappedCardKind.TOP_ARTIST && winner != null) audio.show(PreviewCues.artist(summary.period.id, winner, art.library))
        else if (shown == WrappedCardKind.TOP_SONG && topSong != null) audio.show(PreviewCues.topSong(summary.period.id, topSong, art.library))
        else audio.ambient("story:cards")
    }
    Box(Modifier.fillMaxSize()) {
        GrooveBackground(if (summary.isWeekly) Backdrop.WEEK else Backdrop.YEAR)
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = StoryTop, bottom = StoryBottom)) {
            val width = min(maxWidth * 0.72f, (maxHeight - 140.dp) * CARD_RATIO)
            val side = ((maxWidth - width) / 2).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                SleeveTitle(if (summary.isWeekly) "Tu semana en vinilo" else "Tu año en vinilo", WrappedColors.Cream, 22.sp, typed = true)
                Spacer(Modifier.height(VinylSpacing.md))
                HorizontalPager(pager, pageSize = PageSize.Fixed(width), contentPadding = PaddingValues(horizontal = side), pageSpacing = VinylSpacing.lg) { page ->
                    Box(
                        Modifier.size(width, width / CARD_RATIO).graphicsLayer {
                            val away = distance((pager.currentPage - page) + pager.currentPageOffsetFraction)
                            alpha = 1f - 0.55f * away
                            scaleX = 1f - 0.08f * away
                            scaleY = scaleX
                        }.shadow(20.dp, CardShape).background(WrappedColors.Panel, CardShape)
                            .border(1.5.dp, WrappedColors.accentText, CardShape).clip(CardShape)
                    ) {
                        YearCard(kinds[page], summary, art, width)
                    }
                }
                Spacer(Modifier.height(VinylSpacing.md))
                PageDots(kinds.size, pager.currentPage)
                Spacer(Modifier.height(VinylSpacing.md))
                SharePill("Compartir", { actions.onShare(kinds[pager.currentPage.coerceIn(0, kinds.lastIndex)]) })
            }
        }
    }
}

@Composable
private fun YearCard(kind: WrappedCardKind, summary: WrappedSummary, art: WrappedArt, width: Dp) {
    val artist = summary.total.artists.firstOrNull()
    val song = summary.total.songs.firstOrNull()
    val picture by produceState<Bitmap?>(null, kind, summary, art) {
        // The week's card is represented by its song; the year's by its artist.
        value = if (kind == WrappedCardKind.TOP_SONG || (summary.isWeekly && kind == WrappedCardKind.SUMMARY)) {
            song?.let { art.images.song(it.track, art.library, HERO_SIDE) }
        } else {
            artist?.let { art.images.artist(it.artist.key) } ?: song?.let { art.images.song(it.track, art.library, HERO_SIDE) }
        }
    }
    val spin = rememberSpin(10_000)
    val minutes = WrappedFormat.number(WrappedFormat.minutes(summary.total.listenedMs))
    Column(
        Modifier.fillMaxSize().padding(width * 0.065f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Line(WrappedFormat.badge(summary.period), width * 0.04f, WrappedColors.accentText, bold = true)
        VinylDisc(Modifier.size(width * 0.64f), labelFraction = 0.66f, turn = spin) { Picture(picture, Modifier.fillMaxSize(), CircleShape) }
        when (kind) {
            WrappedCardKind.TOP_ARTIST -> {
                Entry("El artista que más giró", artist?.artist?.name.orEmpty(), width)
                Entry("Su canción", artist?.topSongs?.firstOrNull()?.track?.title.orEmpty(), width)
                Entry("Minutos con su música", WrappedFormat.number(WrappedFormat.minutes(artist?.listenedMs ?: 0)), width)
            }
            WrappedCardKind.TOP_SONG -> {
                Entry("La canción que más giró", song?.track?.title.orEmpty(), width)
                Entry("De", song?.track?.artist.orEmpty(), width)
                Entry("Reproducciones", WrappedFormat.number((song?.plays ?: 0).toLong()), width)
            }
            else -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Line(minutes, width * 0.15f, WrappedColors.Cream, bold = true)
                    Line("minutos girando", width * 0.04f, WrappedColors.accentText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(width * 0.04f)) {
                    Ranking("CARA A · TEMAS", summary.total.songs.take(5).map { it.track.title }, width, Modifier.weight(1f))
                    Ranking("CARA B · VOCES", summary.total.artists.take(5).map { it.artist.name }, width, Modifier.weight(1f))
                }
                val album = summary.total.albums.firstOrNull()
                Line(
                    if (album != null) "Álbum ${if (summary.isWeekly) "de la semana" else "del año"}: ${album.name}" else "${summary.total.distinctSongs} canciones distintas",
                    width * 0.042f, WrappedColors.accentText, bold = true
                )
            }
        }
        Line("VinylPlayer", width * 0.036f, WrappedColors.Cream.copy(alpha = 0.6f))
    }
}

@Composable
private fun Ranking(label: String, names: List<String>, width: Dp, modifier: Modifier) {
    Column(modifier) {
        Line(label, width * 0.03f, WrappedColors.accentText, bold = true)
        names.forEachIndexed { index, name -> Line("${index + 1}. $name", width * 0.04f, WrappedColors.Cream) }
    }
}

@Composable
private fun Entry(label: String, value: String, width: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Line(label, width * 0.036f, WrappedColors.accentText)
        Line(value, width * 0.075f, WrappedColors.Cream, bold = true)
    }
}

/** One serif line sized with the card, so large system fonts don't break its layout. */
@Composable
private fun Line(text: String, size: Dp, color: Color, bold: Boolean = false) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text,
        style = TextStyle(
            fontSize = fontSize, lineHeight = fontSize * 1.3f,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = FontFamily.Serif
        ),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
