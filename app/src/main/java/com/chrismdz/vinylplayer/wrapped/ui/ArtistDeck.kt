package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.RankedArtist
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlin.math.min as smallest

private const val CARD_RATIO = 0.66f

/**
 * The cards from the fifth artist to the first. A tap turns the card over and a swipe to the right
 * throws it off the deck; after the first comes the whole top.
 */
@Composable
internal fun ArtistDeck(
    summary: WrappedSummary,
    artists: List<RankedArtist>,
    art: WrappedArt,
    audio: WrappedAudioController,
    active: Boolean,
    actions: StoryActions
) {
    val countdown = artists.asReversed()
    val pager = rememberPagerState { countdown.size + 1 }
    val current = pager.settledPage.coerceIn(0, countdown.size)
    var turned by remember { mutableStateOf(emptySet<Int>()) }
    // Interactive: the time counts once the cards are over and the whole top is on screen.
    StoryDone(current == countdown.size)
    HoldStory(active && pager.isScrollInProgress)

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            current == countdown.size,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(300, 100)) togetherWith fadeOut(tween(200)) },
            label = "artist-pages"
        ) { overview ->
            HoldStory(transition.isRunning)
            if (overview) {
                ArtistsOverview(artists, art, summary.year)
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(VinylSpacing.md))
                    SleeveTitle("Voz n.º ${countdown.getOrNull(current)?.position ?: 1}", WrappedColors.accentText, 28.sp)
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val width = min(maxWidth * 0.78f, (maxHeight - 40.dp) * CARD_RATIO)
                        // Drawn from the bottom of the deck up.
                        for (index in countdown.lastIndex downTo 0) {
                            ArtistCard(
                                summary, countdown[index], art, width, index in turned,
                                Modifier.graphicsLayer {
                                    val ahead = index - (pager.currentPage + pager.currentPageOffsetFraction)
                                    if (ahead < 0f) {
                                        translationX = -ahead * (size.width * 1.4f)
                                        rotationZ = -ahead * 11f
                                    } else {
                                        val depth = smallest(ahead, 3f)
                                        translationX = depth * 11.dp.toPx()
                                        translationY = depth * 11.dp.toPx()
                                        scaleX = 1f - depth * 0.02f
                                        scaleY = scaleX
                                    }
                                    alpha = if (ahead < -1f || ahead > 3.5f) 0f else 1f
                                }
                            )
                        }
                    }
                    Text(
                        "Toca para ver la cara B\nDesliza a la derecha para sacar otra",
                        style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
                        color = WrappedColors.Cream,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(VinylSpacing.sm))
                }
            }
        }
        WrappedRankingPager(
            pager, active, audio, actions,
            cue = { page ->
                // Each card sounds with its artist; the overview with any of the top ones.
                countdown.getOrNull(page)?.let { PreviewCues.artist(summary.period.id, it, art.library) }
                    ?: PreviewCues.topArtists(summary.period.id, artists, art.library)
            },
            modifier = Modifier.fillMaxSize(),
            reverse = true,
            onTap = {
                val page = pager.settledPage
                if (page < countdown.size) turned = if (page in turned) turned - page else turned + page
                page < countdown.size
            }
        ) { _, _, _ -> Box(Modifier.fillMaxSize()) }
    }
}

@Composable
private fun ArtistCard(
    summary: WrappedSummary,
    artist: RankedArtist,
    art: WrappedArt,
    width: Dp,
    turned: Boolean,
    modifier: Modifier
) {
    val turn by animateFloatAsState(if (turned) 180f else 0f, tween(520, easing = FastOutSlowInEasing), label = "card-turn")
    val back = turn > 90f
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.size(width, width / CARD_RATIO).graphicsLayer {
            rotationY = if (back) turn - 180f else turn
            cameraDistance = 16f * density
        }
            .shadow(16.dp, shape)
            .background(Brush.verticalGradient(listOf(WrappedColors.accent.let { androidx.compose.ui.graphics.lerp(it, Color.Black, 0.72f) }, WrappedColors.Panel, Color(0xFF0B0908))), shape)
            .border(1.5.dp, WrappedColors.accentText, shape)
            .padding(width * 0.03f)
            .border(1.dp, WrappedColors.accentText.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(width * 0.05f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CardText("VINYL WRAPPED ${summary.year}", width * 0.036f, WrappedColors.accentText)
            CardText(if (back) "CARA B" else "CARA A", width * 0.036f, WrappedColors.accentText)
        }
        if (back) CardData(summary, artist, art, width) else CardFace(artist, art, width)
    }
}

@Composable
private fun ColumnScope.CardFace(artist: RankedArtist, art: WrappedArt, width: Dp) {
    val spin = rememberSpin(9_000)
    Spacer(Modifier.height(width * 0.05f))
    // The portrait is the label of the artist's own record.
    VinylDisc(Modifier.size(width * 0.76f), labelFraction = 0.68f, turn = spin) {
        ArtistPicture(art, artist.artist.key, artist.artist.name, Modifier.fillMaxSize())
    }
    Spacer(Modifier.weight(1f))
    CardName(artist.artist.name, width)
    Divider()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(width * 0.04f)) {
        Figure("DE TU ESCUCHA", WrappedFormat.share(artist.share), width, Modifier.weight(1f))
        Figure("MINUTOS", WrappedFormat.number(WrappedFormat.minutes(artist.listenedMs)), width, Modifier.weight(1f))
    }
}

@Composable
private fun ColumnScope.CardData(summary: WrappedSummary, artist: RankedArtist, art: WrappedArt, width: Dp) {
    val days = remember(summary, artist) { summary.daysWith(artist.trackIds) }
    Spacer(Modifier.height(width * 0.08f))
    CardName(artist.artist.name, width)
    Divider()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(width * 0.04f)) {
        Figure("PRIMERA ESCUCHA", days.minOrNull()?.let(WrappedFormat::dayShort) ?: "—", width, Modifier.weight(1f))
        Figure("CANCIONES", WrappedFormat.number(artist.trackIds.size.toLong()), width, Modifier.weight(1f))
    }
    Spacer(Modifier.height(width * 0.04f))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(width * 0.04f)) {
        Figure("DÍAS DE ESCUCHA", days.size.toString(), width, Modifier.weight(1f))
        Figure("REPRODUCCIONES", WrappedFormat.number(artist.plays.toLong()), width, Modifier.weight(1f))
    }
    Spacer(Modifier.weight(1f))
    artist.topSongs.firstOrNull()?.let { song ->
        CardText("EL TEMA QUE MÁS GIRÓ", width * 0.036f, WrappedColors.accentText)
        Spacer(Modifier.height(width * 0.03f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SongPicture(art, song.track, Modifier.size(width * 0.18f))
            CardText(song.track.title, width * 0.055f, WrappedColors.Cream, Modifier.padding(start = width * 0.045f), maxLines = 2)
        }
    }
}

@Composable
private fun CardName(name: String, width: Dp) = CardText(name, width * 0.11f, WrappedColors.Cream, maxLines = 2)

@Composable
private fun Divider() {
    Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(WrappedColors.accentText.copy(alpha = 0.55f)))
}

@Composable
private fun Figure(label: String, value: String, width: Dp, modifier: Modifier) {
    Column(
        modifier.background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp)).padding(width * 0.03f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CardText(value, width * 0.08f, WrappedColors.Cream)
        CardText(label, width * 0.03f, WrappedColors.accentText)
    }
}

/** Serif lettering sized with the card, so large system fonts don't break its layout. */
@Composable
private fun CardText(text: String, size: Dp, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text,
        modifier = modifier,
        style = TextStyle(fontSize = fontSize, lineHeight = fontSize * 1.18f, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif),
        color = color,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/** The whole top: the winner's record and the others in pairs. */
@Composable
private fun ArtistsOverview(artists: List<RankedArtist>, art: WrappedArt, year: Int) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val width = min(maxWidth - VinylSpacing.xl * 2, maxHeight * 0.62f)
        val spin = rememberSpin(9_000)
        Column(Modifier.fillMaxSize().scrollWhenTaller(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(VinylSpacing.xs))
            SleeveTitle("Las voces de tu $year", WrappedColors.Cream, 23.sp, typed = true)
            Spacer(Modifier.height(VinylSpacing.md))
            artists.firstOrNull()?.let { winner ->
                VinylDisc(Modifier.size(width * 0.62f), labelFraction = 0.68f, turn = spin) {
                    ArtistPicture(art, winner.artist.key, winner.artist.name, Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(VinylSpacing.xs))
                SleeveTitle("1 · ${winner.artist.name}", WrappedColors.accentText, 19.sp, maxLines = 1)
            }
            Spacer(Modifier.height(VinylSpacing.md))
            artists.drop(1).chunked(2).forEach { pair ->
                Row(Modifier.width(width), horizontalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
                    pair.forEach { artist ->
                        Row(
                            Modifier.weight(1f).background(WrappedColors.Panel.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                                .padding(VinylSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VinylDisc(Modifier.size(width * 0.16f), labelFraction = 0.7f) {
                                ArtistPicture(art, artist.artist.key, artist.artist.name, Modifier.fillMaxSize())
                            }
                            SleeveTitle(
                                "${artist.position} · ${artist.artist.name}", WrappedColors.Cream, 13.sp,
                                Modifier.padding(start = VinylSpacing.xs), TextAlign.Start, maxLines = 2
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(VinylSpacing.xs))
            }
        }
    }
}
