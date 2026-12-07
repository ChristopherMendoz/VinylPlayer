package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlin.math.min as smallest

private const val ALBUM_CARDS = 5
private const val COVER_SIDE = 720

/**
 * A countdown through the top albums: each cover slides onto a pile while a random song of that
 * album plays, and the last page gathers them with the ranking.
 */
@Composable
internal fun AlbumsExperience(summary: WrappedSummary, art: WrappedArt, audio: WrappedAudioController, active: Boolean, actions: StoryActions) {
    val ranked = summary.total.albums.take(ALBUM_CARDS)
    if (ranked.isEmpty()) return
    val countdown = ranked.asReversed()
    val pager = rememberPagerState { countdown.size + 1 }
    val current = pager.settledPage.coerceIn(0, countdown.size)
    // The first cover also arrives from the side.
    val arrival = remember { Animatable(1f) }
    // Interactive: the time counts once the reader has reached the closing shelf.
    StoryDone(current == countdown.size)
    HoldStory(active && (arrival.value > 0f || pager.isScrollInProgress))
    LaunchedEffect(active) {
        if (active) arrival.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
    }

    // The cover on show colours the background; on the closing shelf, the winner's.
    val backdropAlbum = countdown.getOrNull(current) ?: ranked.first()
    val backdropCover by produceState<Bitmap?>(null, backdropAlbum.key, art.library) {
        value = art.images.album(backdropAlbum, art.library, COVER_SIDE)
    }

    val onShelf = current == countdown.size
    val extraCovers by produceState<List<Bitmap?>>(emptyList(), onShelf, art.library) {
        value = if (onShelf) ranked.drop(1).take(2).map { art.images.album(it, art.library, COVER_SIDE) } else emptyList()
    }

    Box(Modifier.fillMaxSize()) {
        AlbumCoverBackdrop(backdropCover, extras = extraCovers)
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = StoryTop, bottom = StoryBottom)) {
            val side = min(maxWidth * 0.62f, maxHeight * 0.48f)
            countdown.forEachIndexed { index, album ->
                val spin = rememberSpin()
                Box(
                    Modifier.align(Alignment.TopCenter).offset(x = -side * 0.14f, y = maxHeight * 0.08f).size(side).graphicsLayer {
                        val position = pager.currentPage + pager.currentPageOffsetFraction
                        val ahead = index - position + if (index == 0) arrival.value else 0f
                        if (ahead > 0f) {
                            translationX = ahead * (size.width * 1.5f)
                            rotationZ = ahead * 6f
                        } else {
                            // Sleeves already shown lean back in a fan to the left.
                            val depth = smallest(-ahead, 4f)
                            translationX = -depth * 7.dp.toPx()
                            translationY = depth * 4.dp.toPx()
                            rotationZ = -depth * 3.2f
                            scaleX = 1f - depth * 0.025f
                            scaleY = scaleX
                        }
                        // The pile clears for the closing page.
                        alpha = if (ahead > 1.2f) 0f else (1f - (position - (countdown.size - 1))).coerceIn(0f, 1f)
                    }
                ) {
                    // The record slides out of the sleeve on top and spins.
                    VinylDisc(
                        Modifier.fillMaxSize().padding(side * 0.03f).graphicsLayer {
                            val position = pager.currentPage + pager.currentPageOffsetFraction
                            val onTop = 1f - kotlin.math.abs(index - position + if (index == 0) arrival.value else 0f).coerceAtMost(1f)
                            translationX = onTop * size.width * 0.36f
                        },
                        accent = WrappedColors.Sage,
                        turn = spin
                    )
                    AlbumSleeve(album, art, side, Modifier)
                }
            }
            AnimatedContent(
                current,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { (fadeIn(tween(320, 120)) + slideInVertically(tween(320, 120)) { it / 12 }) togetherWith fadeOut(tween(150)) },
                label = "album-page"
            ) { page ->
                HoldStory(transition.isRunning)
                val album = countdown.getOrNull(page)
                if (album == null) {
                    AlbumShelf(ranked, art, if (summary.isWeekly) "Tu estantería de la semana" else "Tu estantería ${summary.year}")
                } else {
                    AlbumCaption(
                        album, summary.daysWith(album.tracks.map { it.trackId }).size, side + this@BoxWithConstraints.maxHeight * 0.08f,
                        detail = "${WrappedFormat.duration(album.listenedMs)} · ${album.distinctTracks} canciones distintas"
                            .takeIf { summary.isWeekly }
                    )
                }
            }
            WrappedRankingPager(
                pager, active, audio, actions,
                // The collage keeps the music of the winner.
                cue = { PreviewCues.album(summary.period.id, countdown.getOrNull(it) ?: ranked.first(), art.library) },
                modifier = Modifier.fillMaxSize()
            ) { _, _, _ -> Box(Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun AlbumSleeve(album: RankedAlbum, art: WrappedArt, side: Dp, modifier: Modifier) {
    val cover by produceState<Bitmap?>(null, album.key, art.library) {
        value = art.images.album(album, art.library, COVER_SIDE)
    }
    val shape = RoundedCornerShape(6.dp)
    Picture(cover, modifier.size(side).shadow(18.dp, shape).border(1.dp, WrappedColors.Cream.copy(alpha = 0.3f), shape), shape, album.name)
}

@Composable
private fun AlbumCaption(album: RankedAlbum, days: Int, top: Dp, detail: String?) {
    Column(
        Modifier.fillMaxSize().padding(top = top + VinylSpacing.xl, start = VinylSpacing.xl, end = VinylSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "PUESTO ${album.position} EN TU ESTANTERÍA",
            style = MaterialTheme.typography.labelSmall,
            color = WrappedColors.Sage,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(VinylSpacing.xs))
        SleeveTitle(album.name, WrappedColors.Cream, 28.sp, typed = true)
        Text(
            album.artistLabel,
            style = MaterialTheme.typography.titleMedium,
            color = WrappedColors.accentText,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(VinylSpacing.md))
        TypedText(
            "Volviste a él en ${WrappedFormat.differentDays(days)}.",
            MaterialTheme.typography.bodyLarge,
            color = WrappedColors.Cream.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            delayMs = 500
        )
        if (detail != null) {
            Spacer(Modifier.height(VinylSpacing.xxs))
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = WrappedColors.Sage, textAlign = TextAlign.Center)
        }
    }
}

/** The closing page: the winner with its record out, the rest lined up on a shelf, and their names. */
@Composable
private fun AlbumShelf(albums: List<RankedAlbum>, art: WrappedArt, title: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = min(maxWidth - VinylSpacing.xl * 2, maxHeight * 0.55f)
        val spin = rememberSpin()
        val reveal = remember { Animatable(0f) }
        LaunchedEffect(Unit) { reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        HoldStory(reveal.value < 1f)
        Column(Modifier.fillMaxSize().scrollWhenTaller(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(VinylSpacing.xs))
            SleeveTitle(title, WrappedColors.Cream, 24.sp, typed = true)
            Spacer(Modifier.height(VinylSpacing.md))
            val winner = width * 0.52f
            Box(Modifier.width(width).height(winner)) {
                VinylDisc(
                    Modifier.offset(x = width * 0.12f).size(winner).graphicsLayer { translationX = reveal.value * size.width * 0.46f },
                    accent = WrappedColors.Sage, turn = spin
                )
                AlbumSleeve(albums.first(), art, winner, Modifier.offset(x = width * 0.12f))
            }
            if (albums.size > 1) {
                Spacer(Modifier.height(VinylSpacing.sm))
                Row(Modifier.width(width), horizontalArrangement = Arrangement.spacedBy(VinylSpacing.xs, Alignment.CenterHorizontally)) {
                    val small = (width - VinylSpacing.xs * 3) / 4
                    albums.drop(1).forEachIndexed { index, album ->
                        AlbumSleeve(
                            album, art, small,
                            Modifier.graphicsLayer {
                                val shown = (reveal.value * 2f - index * 0.3f).coerceIn(0f, 1f)
                                alpha = shown
                                translationY = (1f - shown) * 28.dp.toPx()
                            }
                        )
                    }
                }
                Box(Modifier.width(width).height(3.dp).background(WrappedColors.accent.copy(alpha = 0.7f)))
            }
            Spacer(Modifier.height(VinylSpacing.md))
            Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
                albums.forEach { album ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            album.position.toString().padStart(2, '0'),
                            style = MaterialTheme.typography.labelLarge,
                            color = WrappedColors.Sage,
                            modifier = Modifier.width(32.dp)
                        )
                        Column {
                            SleeveTitle(album.name, WrappedColors.Cream, 15.sp, align = TextAlign.Start, maxLines = 1)
                            Text(
                                album.artistLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = WrappedColors.accentText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
