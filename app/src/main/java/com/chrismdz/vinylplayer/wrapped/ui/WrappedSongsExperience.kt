package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.RankedSong
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlin.math.absoluteValue

private const val SONG_CARDS = 5
private const val HERO_SIDE = 640

/**
 * The top songs, one cinematic reveal each. The pager on top only handles gestures: its pages are
 * empty, and the stage below follows the page it rests on, which is also the one that sounds.
 */
@Composable
internal fun SongsExperience(summary: WrappedSummary, art: WrappedArt, audio: WrappedAudioController, active: Boolean, actions: StoryActions) {
    val songs = summary.total.songs.take(SONG_CARDS)
    if (songs.isEmpty()) return
    // Revealed as a countdown: the winner comes last.
    val countdown = remember(songs) { songs.asReversed() }
    // One reveal per song and a closing page with all of them.
    val pager = rememberPagerState { songs.size + 1 }
    val pool = rememberCollagePool(art, remember(summary) { summary.total.songs.map { it.track } }, summary.period.id.hashCode())
    val current = pager.settledPage.coerceIn(0, songs.size)
    var skippedPage by remember { mutableStateOf<Int?>(null) }
    // The timer steps through the songs and then the list; a swipe of the reader's own holds it.
    StoryInner(index = current, count = songs.size + 1) {
        val next = pager.settledPage + 1
        if (next <= songs.size) {
            pager.animateScrollToPage(next)
            true
        } else false
    }
    HoldStory(active && pager.isScrollInProgress)
    LaunchedEffect(current) { if (skippedPage != current) skippedPage = null }
    // The neighbouring winners are read ahead; the image cache keeps them for their turn.
    LaunchedEffect(current, art) {
        listOf(current, current + 1, current - 1).mapNotNull(countdown::getOrNull).forEach {
            art.images.song(it.track, art.library, HERO_SIDE)
        }
    }

    Box(Modifier.fillMaxSize()) {
        GrooveBackground(Backdrop.SONGS)
        Box(Modifier.fillMaxSize().padding(top = StoryTop, bottom = StoryBottom).clipToBounds()) {
            AnimatedContent(
                current,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // Follows the finger until the pager settles on another page.
                    val dragged = pager.currentPage + pager.currentPageOffsetFraction - pager.settledPage
                    translationX = -dragged * size.width * 0.3f
                    alpha = 1f - dragged.absoluteValue.coerceAtMost(1f) * 0.6f
                },
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "song-reveal"
            ) { page ->
                HoldStory(transition.isRunning)
                val item = countdown.getOrNull(page)
                if (item == null) TopSongsList(songs, art, "La cara A de ${WrappedFormat.yours(summary.period)}") else SongReveal(item, art, pool, active, skip = skippedPage == page)
            }
            WrappedRankingPager(
                pager, active, audio, actions,
                // The winner's own page and the list play the winner, over and over: nothing else may follow it.
                cue = {
                    val item = countdown.getOrNull(it)
                    if (item == null || item.position == songs.first().position) PreviewCues.topSong(summary.period.id, songs.first(), art.library)
                    else PreviewCues.song(summary.period.id, item, art.library)
                },
                modifier = Modifier.fillMaxSize(),
                onCentreTap = { skippedPage = pager.settledPage }
            ) { page, _, _ ->
                Box(Modifier.fillMaxSize().semantics { contentDescription = "Página ${page + 1} de ${songs.size + 1}" })
            }
        }
    }
}

@Composable
private fun SongReveal(item: RankedSong, art: WrappedArt, pool: CollagePool, active: Boolean, skip: Boolean) {
    // The song's own picture, which need not be its album's.
    val cover by produceState<Bitmap?>(null, item.track.uri, art.library) {
        value = art.images.song(item.track, art.library, HERO_SIDE)
    }
    CinematicReveal(
        target = cover,
        neighbours = pool.around(item.track.album, shift = (item.position - 1) * 3),
        variant = item.position - 1,
        active = active,
        skip = skip
    ) { step ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)
        ) {
            RevealStep(step, 1) {
                Text(
                    "#${item.position}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = Color.Black,
                    modifier = Modifier.background(WrappedColors.Copper, CircleShape)
                        .padding(horizontal = VinylSpacing.md, vertical = VinylSpacing.xxs)
                )
            }
            RevealStep(step, 2) {
                Text(
                    item.track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RevealStep(step, 3) {
                Text(
                    item.track.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RevealStep(step, 4) {
                Row(Modifier.fillMaxWidth().padding(top = VinylSpacing.xs), horizontalArrangement = Arrangement.SpaceEvenly) {
                    SongStat(WrappedFormat.number(item.plays.toLong()), "reproducciones")
                    SongStat(WrappedFormat.duration(item.listenedMs), "de escucha")
                    item.firstHeardMs?.let { SongStat(WrappedFormat.dateShort(it), "primera vez") }
                }
            }
        }
    }
}

@Composable
private fun SongStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = WrappedColors.Copper, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
    }
}
