package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.VinylShapes
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo

/** What any Wrapped screen needs to load pictures. */
internal class WrappedArt(val images: WrappedImages, val library: LibraryIndex)

@Composable
internal fun Picture(bitmap: Bitmap?, modifier: Modifier, shape: Shape = VinylShapes.artwork, initial: String? = null) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        when {
            bitmap != null -> Image(bitmap.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            !initial.isNullOrBlank() -> Text(
                initial.trim().take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            else -> Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SongPicture(art: WrappedArt, track: TrackInfo, modifier: Modifier, minSide: Int = 160) {
    val bitmap by produceState<Bitmap?>(null, track.uri, art.library, minSide) {
        value = art.images.song(track, art.library, minSide)
    }
    Picture(bitmap, modifier)
}

@Composable
internal fun AlbumPicture(art: WrappedArt, album: RankedAlbum, modifier: Modifier, minSide: Int = 160) {
    val bitmap by produceState<Bitmap?>(null, album.key, art.library, minSide) {
        value = art.images.album(album, art.library, minSide)
    }
    Picture(bitmap, modifier)
}

@Composable
internal fun ArtistPicture(art: WrappedArt, key: String, name: String, modifier: Modifier, shape: Shape = CircleShape) {
    val bitmap by produceState<Bitmap?>(null, key) { value = art.images.artist(key) }
    Picture(bitmap, modifier, shape, initial = name)
}

/** One line of a ranking: position, picture, two texts and the ranked value. */
@Composable
internal fun RankingRow(
    position: Int,
    title: String,
    subtitle: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    picture: @Composable (Modifier) -> Unit
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).clip(VinylShapes.control)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            position.toString(),
            modifier = Modifier.width(30.dp),
            style = MaterialTheme.typography.titleMedium,
            color = if (position == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        picture(Modifier.size(48.dp))
        Column(Modifier.weight(1f).padding(horizontal = VinylSpacing.sm)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
    }
}

/** Twelve monthly bars. Selectable when [onSelect] is given. */
@Composable
internal fun MonthBars(
    valuesMs: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    highlighted: Int? = null,
    active: Boolean = true,
    labels: Boolean = true,
    onSelect: ((Int) -> Unit)? = null
) {
    val max = valuesMs.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val growth by animateFloatAsState(if (active) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "month-bars")
    HoldStory(active && growth < 1f)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        valuesMs.forEachIndexed { index, value ->
            val month = index + 1
            val description = "${WrappedFormat.month(month)}: ${WrappedFormat.duration(value)}"
            Column(
                Modifier.weight(1f)
                    .then(if (onSelect != null) Modifier.clickable { onSelect(month) } else Modifier)
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                        selected = highlighted == month
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(height).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val fraction = if (value > 0) (value.toFloat() / max).coerceAtLeast(0.03f) else 0f
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(fraction * growth)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                if (highlighted == null || highlighted == month) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                            )
                    )
                    // Baseline, so empty months still read as months.
                    Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
                if (labels) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        WrappedFormat.monthShort(month),
                        modifier = Modifier.clearAndSetSemantics { },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (highlighted == month) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(VinylShapes.group).background(MaterialTheme.colorScheme.surfaceContainer).padding(VinylSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
