package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import com.chrismdz.vinylplayer.ui.VinylSpacing
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A place in the collage: centre as fractions of the stage, side as a fraction of its width. */
private class Slot(val x: Float, val y: Float, val side: Float, val tilt: Float, val depth: Float)

/** Scattered around the edges and overlapping on purpose, so it never reads as a grid. */
private val surroundingSlots = listOf(
    Slot(0.13f, 0.09f, 0.34f, -12f, 0.8f),
    Slot(0.50f, 0.06f, 0.26f, 7f, 0.4f),
    Slot(0.87f, 0.13f, 0.33f, 14f, 1.0f),
    Slot(0.22f, 0.26f, 0.24f, 9f, 0.3f),
    Slot(0.80f, 0.34f, 0.27f, -8f, 0.6f),
    Slot(0.06f, 0.45f, 0.31f, -6f, 0.9f),
    Slot(0.53f, 0.23f, 0.21f, -4f, 0.2f),
    Slot(0.95f, 0.55f, 0.30f, 10f, 0.85f),
    Slot(0.17f, 0.66f, 0.29f, 13f, 0.7f),
    Slot(0.55f, 0.77f, 0.31f, -10f, 0.75f),
    Slot(0.86f, 0.77f, 0.25f, 6f, 0.35f),
    Slot(0.22f, 0.89f, 0.33f, -8f, 1.0f),
    Slot(0.75f, 0.93f, 0.34f, 11f, 0.9f)
)

/** Where the winner hides; a different spot for each position, so the camera travels differently. */
private val targetSlots = listOf(
    Slot(0.33f, 0.43f, 0.30f, -6f, 0.5f),
    Slot(0.67f, 0.57f, 0.29f, 7f, 0.5f),
    Slot(0.38f, 0.62f, 0.30f, 5f, 0.5f),
    Slot(0.65f, 0.40f, 0.28f, -8f, 0.5f),
    Slot(0.50f, 0.50f, 0.30f, 4f, 0.5f)
)

private fun lerp(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction

/** Number of covers around the winner. */
internal val CollageNeighbours = surroundingSlots.size

private val CameraEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val AMBIENT_MS = 1200L
private const val ENTRANCE_MS = 380
private const val CAMERA_MS = 1150
private const val STEP_MS = 140L

/** The information steps revealed one after another once the camera has arrived. */
internal const val REVEAL_STEPS = 4

/**
 * A reveal in three movements: a floating collage, a camera flight into [target] while everything
 * else dissolves, and the information under it. It runs whenever [active] becomes true, finitely,
 * and [skip] jumps to its end. Any ranking can use it: it only knows pictures.
 *
 * Animated values are read inside graphics layers, so frames don't recompose.
 */
@Composable
internal fun CinematicReveal(
    target: Bitmap?,
    /** Up to [CollageNeighbours] covers; null entries are still loading and stay invisible. */
    neighbours: List<Bitmap?>,
    variant: Int,
    active: Boolean,
    skip: Boolean,
    modifier: Modifier = Modifier,
    info: @Composable ColumnScope.(step: Int) -> Unit
) {
    val entrance = remember { Animatable(0f) }
    val drift = remember { Animatable(0f) }
    val camera = remember { Animatable(0f) }
    val dismissal = remember { Animatable(0f) }
    var step by remember { mutableIntStateOf(0) }
    var zooming by remember { mutableStateOf(false) }
    // Latched: a skip asked while this reveal is current stays, even as it is being replaced.
    var skipped by remember { mutableStateOf(false) }
    var sequenceDone by remember(active) { mutableStateOf(false) }
    val gate = LocalStoryGate.current
    HoldStory(active && !sequenceDone)
    LaunchedEffect(skip, active) {
        if (!active) skipped = false else if (skip) skipped = true
    }
    // Cancelled as a whole when the target changes or the story is left, so nothing piles up.
    LaunchedEffect(active, skipped) {
        if (!active) return@LaunchedEffect
        if (skipped) {
            zooming = true
            entrance.snapTo(1f)
            drift.snapTo(1f)
            camera.snapTo(1f)
            dismissal.snapTo(1f)
            step = REVEAL_STEPS
            sequenceDone = true
            return@LaunchedEffect
        }
        step = 0
        zooming = false
        entrance.snapTo(0f)
        drift.snapTo(0f)
        camera.snapTo(0f)
        dismissal.snapTo(0f)
        coroutineScope {
            launch { entrance.animateTo(1f, tween(ENTRANCE_MS, easing = FastOutSlowInEasing)) }
            launch { drift.animateTo(1f, tween((AMBIENT_MS + CAMERA_MS).toInt(), easing = LinearEasing)) }
            launch {
                gate.pausableDelay(AMBIENT_MS)
                zooming = true
                coroutineScope {
                    launch { camera.animateTo(1f, tween(CAMERA_MS, easing = CameraEasing)) }
                    launch { dismissal.animateTo(1f, tween(CAMERA_MS * 3 / 4, delayMillis = 60, easing = FastOutSlowInEasing)) }
                }
                for (next in 1..REVEAL_STEPS) {
                    step = next
                    gate.pausableDelay(STEP_MS)
                }
            }
        }
        sequenceDone = true
    }

    val tint = rememberAmbience(target, MaterialTheme.colorScheme.primary)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val height = maxHeight
        val winner = targetSlots[variant.mod(targetSlots.size)]
        val winnerSide = width * winner.side
        // About 70 % of the width, less on short screens so the information fits below.
        val finalSide = min(width * 0.7f, height * 0.46f)
        val finalCentreY = finalSide / 2 + height * 0.04f

        // The winner's own colors take over as the camera closes in.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = camera.value }
                .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.75f), tint.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.2f))))
        )

        // The camera: one transform for the whole collage that carries the winner to its final place.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val progress = camera.value
                val zoom = lerp(1f, finalSide / winnerSide, progress)
                val fromX = width.toPx() * winner.x
                val fromY = height.toPx() * winner.y
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = zoom
                scaleY = zoom
                translationX = lerp(fromX, width.toPx() / 2f, progress) - zoom * fromX
                translationY = lerp(fromY, finalCentreY.toPx(), progress) - zoom * fromY
            }
        ) {
            surroundingSlots.forEachIndexed { index, slot ->
                val bitmap = neighbours.getOrNull(index)
                val side = width * slot.side
                // Fades in when its picture arrives instead of popping.
                val loaded by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(260), label = "tile")
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset(x = width * slot.x - side / 2, y = height * slot.y - side / 2)
                            .size(side)
                            .graphicsLayer {
                                val away = dismissal.value
                                val float = drift.value
                                val outX = slot.x - winner.x
                                val outY = slot.y - winner.y
                                // Nearer covers move more, which gives the collage its depth.
                                val sway = (if (index % 2 == 0) 1f else -1f) * slot.depth
                                translationX = sway * float * 14.dp.toPx() + outX * away * 60.dp.toPx()
                                translationY = (float - 0.5f) * slot.depth * 20.dp.toPx() + outY * away * 60.dp.toPx()
                                val scale = (0.86f + 0.14f * entrance.value) * (1f + 0.05f * float * slot.depth + 0.22f * away)
                                scaleX = scale
                                scaleY = scale
                                rotationZ = slot.tilt + sway * float * 2.5f
                                alpha = loaded * (0.35f + 0.65f * entrance.value) * (0.55f + 0.45f * slot.depth) * (1f - away)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                    )
                }
            }
            Box(
                Modifier
                    .zIndex(if (zooming) 1f else 0f)
                    .offset(x = width * winner.x - winnerSide / 2, y = height * winner.y - winnerSide / 2)
                    .size(winnerSide)
                    .graphicsLayer {
                        val remaining = 1f - camera.value
                        translationY = (drift.value - 0.5f) * 8.dp.toPx() * remaining
                        scaleX = 0.86f + 0.14f * entrance.value
                        scaleY = scaleX
                        // Straightens up as the camera reaches it.
                        rotationZ = winner.tilt * remaining
                        alpha = 0.35f + 0.65f * entrance.value
                    }
                    .shadow(10.dp, RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (target != null) {
                    Image(target.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Column(
            Modifier.fillMaxWidth()
                .offset(y = finalCentreY + finalSide / 2 + VinylSpacing.md)
                .height((height - finalCentreY - finalSide / 2 - VinylSpacing.md).coerceAtLeast(0.dp))
                .padding(horizontal = VinylSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            info(step)
        }
    }
}

/** One element of the information, entering when [step] reaches [at]. */
@Composable
internal fun RevealStep(step: Int, at: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = step >= at,
        enter = fadeIn(tween(320)) + slideInVertically(tween(360, easing = CameraEasing)) { it / 2 } +
            scaleIn(tween(360, easing = CameraEasing), initialScale = 0.9f)
    ) {
        // Held while this element is coming in or going out.
        HoldStory(transition.isRunning)
        content()
    }
}
