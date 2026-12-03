package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.chrismdz.vinylplayer.ui.CoverPalette
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCue
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

/** The color that characterizes a picture, easing in once it has loaded. */
@Composable
internal fun rememberAmbience(bitmap: Bitmap?, fallback: Color): Color {
    val extracted by produceState<Color?>(null, bitmap) {
        value = bitmap?.let { source ->
            withContext(Dispatchers.Default) { CoverPalette.ambienceFromBitmap(source)?.let { Color(it.first) } }
        }
    }
    val color by animateColorAsState(extracted ?: fallback, tween(500), label = "ambience")
    return color
}

/**
 * The pages of one ranking, swiped horizontally while stories go vertically. At either end a tap on
 * a side carries on to the neighbouring story. While [active], the card the pager rests on is the one that sounds.
 */
@Composable
internal fun WrappedRankingPager(
    pager: PagerState,
    active: Boolean,
    audio: WrappedAudioController,
    actions: StoryActions,
    cue: (Int) -> PreviewCue,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    /** When given, only the side edges navigate and the middle of the screen does this instead. */
    onCentreTap: (() -> Unit)? = null,
    /** Swiping to the right goes forward. */
    reverse: Boolean = false,
    /** Sees every tap first; true when it used it. */
    onTap: (() -> Boolean)? = null,
    card: @Composable (page: Int, pageOffset: () -> Float, settled: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentActions by rememberUpdatedState(actions)
    val currentCue by rememberUpdatedState(cue)
    val currentCentreTap by rememberUpdatedState(onCentreTap)
    val currentTap by rememberUpdatedState(onTap)
    val settledPage = pager.settledPage
    val settledKey = if (pager.pageCount > 0) cue(settledPage.coerceIn(0, pager.pageCount - 1)).key else null
    LaunchedEffect(active, settledKey) {
        if (active && settledKey != null) audio.show(currentCue(settledPage.coerceIn(0, pager.pageCount - 1)))
    }

    HorizontalPager(
        state = pager,
        modifier = modifier,
        contentPadding = contentPadding,
        reverseLayout = reverse,
        // The neighbours are composed ahead, which loads their pictures before they are needed.
        beyondViewportPageCount = 1
    ) { page ->
        Box(
            Modifier.fillMaxSize().pointerInput(page) {
                detectTapGestures { offset ->
                    if (currentTap?.invoke() == true) return@detectTapGestures
                    val centreTap = currentCentreTap
                    if (centreTap != null && offset.x > size.width * 0.3f && offset.x < size.width * 0.7f) {
                        centreTap()
                        return@detectTapGestures
                    }
                    val back = offset.x < size.width / if (centreTap != null) 2f else 3f
                    val target = pager.currentPage + if (back) -1 else 1
                    when {
                        target in 0 until pager.pageCount -> scope.launch { pager.animateScrollToPage(target) }
                        back -> currentActions.onPrevious()
                        else -> currentActions.onNext()
                    }
                }
            }
        ) {
            card(page, { (pager.currentPage - page) + pager.currentPageOffsetFraction }, active && settledPage == page)
        }
    }
}

/** How far a page is from the centre, 0–1. */
internal fun distance(offset: Float): Float = offset.absoluteValue.coerceAtMost(1f)

@Composable
internal fun SoundButton(audio: WrappedAudioController, modifier: Modifier = Modifier) {
    IconButton(onClick = audio::toggleMuted, modifier = modifier) {
        Icon(
            if (audio.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            if (audio.muted) "Activar sonido" else "Desactivar sonido",
            tint = MaterialTheme.colorScheme.onBackground
        )
    }
}
