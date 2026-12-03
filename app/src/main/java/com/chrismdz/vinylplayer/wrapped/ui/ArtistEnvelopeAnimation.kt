package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.VinylShapes
import com.chrismdz.vinylplayer.ui.VinylSpacing
import kotlinx.coroutines.launch

private val EnvelopeBlack = Color(0xFF17130C)
private val EnvelopeShadow = Color(0xFF0B0906)

/**
 * A sealed pack of [cards] collectible cards. Dragging up tears its top off; a tap or the button
 * does the same. The cards fan out of it and [onOpened] is called, about a second and a half later.
 * Tapping again while it plays skips to the end. Other swipes are left to the stories.
 */
@Composable
internal fun ArtistEnvelopeAnimation(cards: Int, year: Int, onOpened: () -> Unit, modifier: Modifier = Modifier) {
    val gold = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnOpened by rememberUpdatedState(onOpened)
    val entrance = remember { Animatable(0f) }
    val tear = remember { Animatable(0f) }
    val deal = remember { Animatable(0f) }
    var opening by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
    LaunchedEffect(opening) {
        if (!opening) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        tear.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        deal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        currentOnOpened()
    }
    val idle = rememberInfiniteTransition(label = "envelope-idle")
    val float by idle.animateFloat(-1f, 1f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")

    fun open() {
        if (opening) currentOnOpened() else opening = true
    }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val width = min(maxWidth * 0.68f, maxHeight * 0.46f)
        val height = width * 1.34f
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(width, height)
                    .graphicsLayer {
                        scaleX = 0.6f + 0.4f * entrance.value
                        scaleY = scaleX
                        alpha = entrance.value.coerceIn(0f, 1f)
                        translationY = (1f - entrance.value) * 120.dp.toPx() + if (opening) 0f else float * 5.dp.toPx()
                        rotationZ = if (opening) 0f else float * 1.2f
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // Only a drag upwards is claimed; downwards it goes back a story.
                            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                                if (over < 0f) change.consume()
                            } ?: return@awaitEachGesture
                            var travelled = 0f
                            fun pull(amount: Float) {
                                if (opening) return
                                travelled = (travelled - amount).coerceAtLeast(0f)
                                val target = (travelled / (size.height * 0.45f)).coerceAtMost(1f)
                                scope.launch { tear.snapTo(target) }
                            }
                            pull(start.positionChange().y)
                            verticalDrag(start.id) { change ->
                                pull(change.positionChange().y)
                                change.consume()
                            }
                            if (!opening) {
                                if (tear.value > 0.3f) opening = true
                                else scope.launch { tear.animateTo(0f, spring()) }
                            }
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { open() } }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Sobre con tus $cards artistas. Abrir"
                        onClick { open(); true }
                    }
            ) {
                // The cards wait inside and fan out once the top is gone.
                repeat(cards) { index ->
                    val spread = index - (cards - 1) / 2f
                    Box(
                        Modifier.align(Alignment.Center).size(width * 0.66f, height * 0.7f)
                            .graphicsLayer {
                                val out = deal.value
                                translationY = -out * height.toPx() * 0.34f + kotlin.math.abs(spread) * out * 14.dp.toPx()
                                translationX = spread * out * width.toPx() * 0.23f
                                rotationZ = spread * out * 11f
                                alpha = if (tear.value > 0.5f) 1f else 0f
                            }
                            .shadow(8.dp, VinylShapes.group)
                            .background(Brush.linearGradient(listOf(lerp(gold, EnvelopeBlack, 0.35f), EnvelopeBlack)), VinylShapes.group)
                            .border(1.dp, gold, VinylShapes.group),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("?", style = MaterialTheme.typography.displaySmall, color = gold)
                    }
                }
                // Body of the envelope.
                Canvas(Modifier.fillMaxSize().graphicsLayer {
                    translationY = deal.value * size.height * 0.28f
                    alpha = 1f - 0.35f * deal.value
                }) {
                    val top = size.height * 0.2f
                    val body = Path().apply {
                        moveTo(0f, top)
                        // The torn edge.
                        val teeth = 18
                        for (tooth in 1..teeth) {
                            lineTo(size.width * tooth / teeth, top + if (tooth % 2 == 1) 7.dp.toPx() * tear.value else 0f)
                        }
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(body, Brush.linearGradient(listOf(Color(0xFF2A2214), EnvelopeBlack, EnvelopeShadow)))
                    drawPath(body, gold.copy(alpha = 0.75f), style = Stroke(1.5.dp.toPx()))
                    // A record as the seal.
                    val seal = center.copy(y = size.height * 0.6f)
                    drawCircle(Color.Black, size.width * 0.23f, seal)
                    for (ring in 1..4) drawCircle(gold.copy(alpha = 0.18f), size.width * (0.1f + ring * 0.028f), seal, style = Stroke(1.dp.toPx()))
                    drawCircle(gold, size.width * 0.09f, seal)
                    drawCircle(Color.Black, 3.dp.toPx(), seal)
                }
                // The strip that is torn away.
                Canvas(Modifier.fillMaxSize().graphicsLayer {
                    translationY = -tear.value * size.height * 0.2f - deal.value * size.height * 0.5f
                    translationX = tear.value * size.width * 0.12f + deal.value * size.width * 0.7f
                    rotationZ = tear.value * 9f + deal.value * 35f
                    alpha = 1f - deal.value
                }) {
                    val bottom = size.height * 0.2f
                    drawRect(Brush.horizontalGradient(listOf(lerp(gold, Color.Black, 0.25f), gold, lerp(gold, Color.Black, 0.4f))), size = size.copy(height = bottom))
                    var x = 6.dp.toPx()
                    while (x < size.width) {
                        drawLine(Color.Black.copy(alpha = 0.55f), center.copy(x, bottom - 5.dp.toPx()), center.copy(x + 5.dp.toPx(), bottom - 5.dp.toPx()), 1.5.dp.toPx())
                        x += 11.dp.toPx()
                    }
                }
            }
            Spacer(Modifier.height(VinylSpacing.xl))
            Text(
                "Tu colección $year",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                if (cards == 1) "Tu artista está dentro" else "Tus $cards artistas están dentro",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(VinylSpacing.md))
            LibraryPill(if (opening) "Saltar" else "Desliza hacia arriba o toca para abrir", selected = true) { open() }
        }
    }
}
