package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.FirstListen
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlinx.coroutines.delay

private const val EXPECTATION_MS = 1500L
private const val EXPECTATION_EXIT_MS = 180
private const val DETAIL_STEPS = 4
private const val STEP_MS = 170L
private const val COVER_SIDE = 720

/**
 * The opening story: rewinds to the first song of the year's history. The song sounds from the
 * first frame and loops; the picture goes through anticipation, cover and details in one sequence.
 */
@Composable
internal fun WrappedIntroTrackScreen(
    summary: WrappedSummary,
    first: FirstListen,
    art: WrappedArt,
    audio: WrappedAudioController,
    active: Boolean,
    actions: StoryActions
) {
    val cue = remember(summary.period.id, first, art) { PreviewCues.firstListen(summary.period.id, first, art.library) }
    LaunchedEffect(active, cue.key) { if (active) audio.show(cue) }

    // The song's own picture, read while the anticipation text is on screen.
    val cover by produceState<Bitmap?>(null, first.track.uri, art.library) {
        value = art.images.song(first.track, art.library, COVER_SIDE)
    }
    val accent = MaterialTheme.colorScheme.primary
    val tint = lerp(rememberAmbience(cover, accent), accent, 0.2f)

    var expecting by remember { mutableStateOf(false) }
    var revealing by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    val arrival = remember { Animatable(0f) }
    var sequenceDone by remember(active) { mutableStateOf(false) }
    val gate = LocalStoryGate.current
    HoldStory(active && !sequenceDone)
    // One coroutine drives the whole sequence; leaving the story cancels it.
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        revealing = false
        step = 0
        arrival.snapTo(0f)
        expecting = true
        gate.pausableDelay(EXPECTATION_MS)
        expecting = false
        gate.pausableDelay(EXPECTATION_EXIT_MS.toLong())
        revealing = true
        // Returns once the cover has settled.
        arrival.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow, visibilityThreshold = 0.002f))
        for (next in 1..DETAIL_STEPS) {
            step = next
            gate.pausableDelay(STEP_MS)
        }
        sequenceDone = true
    }

    val currentActions by rememberUpdatedState(actions)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures { offset ->
                if (offset.x < size.width / 3f) currentActions.onPrevious() else currentActions.onNext()
            }
        }
    ) {
        val side = min(maxWidth * 0.7f, maxHeight * 0.38f)
        val top = maxHeight * 0.02f
        IntroSongBackground(running = active, calm = revealing, tint = tint, accent = accent)

        Column(
            Modifier.fillMaxSize().padding(top = StoryTop, bottom = StoryBottom).scrollWhenTaller()
                .padding(horizontal = VinylSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(top))
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                RevealStep(step, 1) { IntroSongLabel(summary) }
            }
            Spacer(Modifier.height(VinylSpacing.sm))
            IntroSongCover(
                cover, side,
                Modifier.graphicsLayer {
                    val progress = arrival.value
                    scaleX = 0.4f + 0.6f * progress
                    scaleY = scaleX
                    rotationZ = -8f * (1f - progress)
                    alpha = (progress * 2.5f).coerceIn(0f, 1f)
                    // Starts from the middle of the screen and rises into place.
                    translationY = (1f - progress) * 56.dp.toPx()
                }
            )
            Spacer(Modifier.height(VinylSpacing.lg))
            IntroSongDetails(summary, first, step)
        }

        AnimatedVisibility(
            expecting,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = VinylSpacing.xxl),
            enter = fadeIn(tween(300)) + scaleIn(tween(450), initialScale = 0.86f) + slideInVertically(tween(450)) { it / 3 },
            exit = fadeOut(tween(EXPECTATION_EXIT_MS)) + slideOutVertically(tween(EXPECTATION_EXIT_MS)) { -it / 4 }
        ) {
            TypedText(
                if (coversWholeYear(summary)) "Rebobinemos al inicio del año..." else "Rebobinemos al inicio de tu registro...",
                MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** False when recording began partway through the year: what came first before that is unknown. */
private fun coversWholeYear(summary: WrappedSummary): Boolean = !WrappedFormat.startsMidPeriod(summary)

@Composable
private fun IntroSongLabel(summary: WrappedSummary) {
    TypedText(
        if (coversWholeYear(summary)) "TU PRIMERA CANCIÓN DEL AÑO" else "LA PRIMERA CANCIÓN DE TU REGISTRO ${summary.year}",
        MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center
    )
}

/** The song's cover in its own proportions, or the usual placeholder. */
@Composable
private fun IntroSongCover(cover: Bitmap?, side: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.size(side).shadow(24.dp, shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (cover != null) {
            Image(cover.asImageBitmap(), "Portada", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(side * 0.3f))
        }
    }
}

@Composable
private fun IntroSongDetails(summary: WrappedSummary, first: FirstListen, step: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
        RevealStep(step, 2) {
            TypedText(
                first.track.title,
                MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 3
            )
        }
        RevealStep(step, 3) {
            TypedText(
                first.track.artist,
                MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                delayMs = 150
            )
        }
        RevealStep(step, 4) {
            Column(Modifier.padding(top = VinylSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                TypedText(
                    "${WrappedFormat.dayAndMonth(first.startedAtMs)} · ${WrappedFormat.time(first.startedAtMs)}",
                    MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                WrappedFormat.coverage(summary)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                }
            }
        }
    }
}
