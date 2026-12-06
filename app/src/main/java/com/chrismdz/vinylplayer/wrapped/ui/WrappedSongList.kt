package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.RankedSong

private const val LIST_SIDE = 320

/** The closing page of the top songs: all of them, big covers and names. */
@Composable
internal fun TopSongsList(songs: List<RankedSong>, art: WrappedArt, title: String) {
    val spin = rememberSpin()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cover = min(maxWidth * 0.18f, (maxHeight - 84.dp) / 6.4f)
        Column(Modifier.fillMaxSize().scrollWhenTaller(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(VinylSpacing.md))
            SleeveTitle(title, WrappedColors.Cream, 24.sp, typed = true)
            Spacer(Modifier.height(VinylSpacing.lg))
            songs.forEachIndexed { index, song -> SongLine(song, art, cover, index, spin) }
        }
    }
}

@Composable
private fun SongLine(song: RankedSong, art: WrappedArt, side: Dp, index: Int, spin: () -> Float) {
    val picture by produceState<Bitmap?>(null, song.track.uri, art.library) {
        value = art.images.song(song.track, art.library, LIST_SIDE)
    }
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(460, delayMillis = index * 110, easing = FastOutSlowInEasing)) }
    HoldStory(arrival.value < 1f)
    val winner = index == 0
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = VinylSpacing.md, vertical = VinylSpacing.xxs).graphicsLayer {
            alpha = arrival.value
            translationY = (1f - arrival.value) * 40.dp.toPx()
        }
            .background(WrappedColors.Panel.copy(alpha = 0.9f), shape)
            .border(1.dp, WrappedColors.Gold.copy(alpha = if (winner) 0.8f else 0.16f), shape)
            .padding(VinylSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The sleeve with its record peeking out.
        Box(Modifier.size(side * 1.34f, side)) {
            VinylDisc(
                Modifier.align(Alignment.CenterEnd).size(side * 0.94f), accent = WrappedColors.Copper,
                turn = { if (winner) spin() else 0f }
            )
            Picture(picture, Modifier.size(side), RoundedCornerShape(6.dp), song.track.title)
        }
        Column(Modifier.weight(1f).padding(horizontal = VinylSpacing.sm)) {
            SleeveTitle(song.track.title, WrappedColors.Cream, 16.sp, align = TextAlign.Start, maxLines = 1)
            Text(
                song.track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = WrappedColors.Copper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text("A${song.position}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = WrappedColors.Gold)
    }
}
