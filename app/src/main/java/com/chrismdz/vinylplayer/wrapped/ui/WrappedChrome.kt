package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewPhase
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController

private val Veil = Color.Black.copy(alpha = 0.55f)
private val PillShape = RoundedCornerShape(14.dp)

/**
 * What is sounding, scrolling when it doesn't fit. While background music has taken over from a
 * card's song, touching it goes back to that song.
 */
@Composable
internal fun NowPlayingPill(audio: WrappedAudioController, idle: String, modifier: Modifier = Modifier) {
    val state = audio.state
    val playing = !audio.muted && state.phase == PreviewPhase.PLAYING
    val title = when {
        audio.muted -> "Sonido desactivado"
        playing -> state.title.orEmpty()
        state.phase == PreviewPhase.LOADING -> "Buscando música…"
        state.phase == PreviewPhase.UNAVAILABLE -> "Sin audio disponible"
        else -> idle
    }
    val tones = rememberAccentTones()
    Row(
        modifier.heightIn(min = 44.dp).clip(PillShape).background(Veil)
            .border(1.dp, tones.base.copy(alpha = 0.35f), PillShape)
            .clickable(enabled = playing && state.ambient, onClickLabel = "Volver a la canción de la tarjeta", onClick = audio::replay)
            .padding(horizontal = VinylSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val spin = rememberSpin(2_400)
        VinylDisc(Modifier.size(30.dp), labelFraction = 0.42f, turn = { if (playing) spin() else 0f })
        Column(Modifier.weight(1f).padding(start = VinylSpacing.xs)) {
            Text(
                title, style = MaterialTheme.typography.labelLarge, color = WrappedColors.Cream, maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
            )
            if (playing && state.artist.isNotBlank()) {
                Text(
                    state.artist, style = MaterialTheme.typography.labelSmall, color = tones.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The full ranking on the left, sharing in the middle and the next story on the right. */
@Composable
internal fun StoryFooter(
    onNext: (() -> Unit)?,
    onShare: (() -> Unit)?,
    rankingSize: Int?,
    onRanking: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tones = rememberAccentTones()
    Row(
        modifier.fillMaxWidth().padding(horizontal = VinylSpacing.md, vertical = VinylSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VinylSpacing.sm)
    ) {
        Box(Modifier.width(72.dp).height(48.dp), contentAlignment = Alignment.Center) {
            if (rankingSize != null) {
                Box(
                    Modifier.fillMaxSize().clip(PillShape).background(Veil)
                        .clickable(onClickLabel = "Ver ranking completo", onClick = onRanking),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Ver $rankingSize", style = MaterialTheme.typography.labelLarge, color = tones.text)
                }
            }
        }
        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
            if (onShare != null) SharePill("Compartir", onShare, Modifier.fillMaxWidth())
        }
        Box(Modifier.width(72.dp).height(48.dp), contentAlignment = Alignment.Center) {
            if (onNext != null) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp).border(1.dp, tones.base.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, "Historia siguiente", tint = tones.text)
                }
            }
        }
    }
}

@Composable
internal fun SharePill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tones = rememberAccentTones()
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = PillShape, color = tones.base, contentColor = tones.onBase) {
        Box(Modifier.padding(horizontal = VinylSpacing.xl), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}
