package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.VinylPalette
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.DayRecord
import com.chrismdz.vinylplayer.wrapped.domain.MinutesStatsData
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlinx.coroutines.delay

private const val INTRO_MS = 1600L
private const val COUNT_MS = 1500
private const val PEAK_SCALE = 1.15f
private const val PEAK_MS = 130
private const val STEP_MS = 280L
private const val DETAIL_STEPS = 4

/** Share of the width the number may fill, leaving room for its impact. */
private const val NUMBER_WIDTH = 0.82f

/**
 * The listening time story: an opening line, the minutes counting up to the real total, an impact
 * and then what they mean. Its background music is the ambient one every plain story gets.
 */
@Composable
internal fun WrappedMinutesScreen(summary: WrappedSummary, active: Boolean, actions: StoryActions) {
    val data = remember(summary) { MinutesStatsData.from(summary) }

    var introducing by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    val count = remember { Animatable(0f) }
    val impact = remember { Animatable(1f) }
    // Latched anew each time the story is entered, so it holds from the very first composition.
    var sequenceDone by remember(active) { mutableStateOf(false) }
    val gate = LocalStoryGate.current
    HoldStory(active && !sequenceDone)
    // One coroutine drives the sequence: recompositions don't restart it and leaving cancels it.
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        step = 0
        count.snapTo(0f)
        impact.snapTo(1f)
        introducing = true
        gate.pausableDelay(INTRO_MS)
        introducing = false
        count.animateTo(1f, tween(COUNT_MS, easing = FastOutSlowInEasing))
        impact.animateTo(PEAK_SCALE, tween(PEAK_MS, easing = FastOutSlowInEasing))
        // Returns once settled; only then the rest appears.
        impact.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.002f))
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
        val viewport = maxHeight - StoryTop - StoryBottom
        val width = maxWidth - VinylSpacing.screenHorizontal * 2
        MinutesBackground(MaterialTheme.colorScheme.primary)
        // Darkens the middle so the shapes never compete with the number.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))))

        Column(
            Modifier.fillMaxWidth().padding(top = StoryTop, bottom = StoryBottom).scrollWhenTaller()
                .heightIn(min = viewport).padding(horizontal = VinylSpacing.screenHorizontal, vertical = VinylSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Anchored to the top, so the number stays put while details appear under it.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(viewport * 0.06f))
                MinutesCounter(
                    data, width, viewport * 0.22f, { count.value },
                    Modifier.graphicsLayer {
                        alpha = (count.value * 5f).coerceIn(0f, 1f)
                        scaleX = impact.value
                        scaleY = impact.value
                    }
                )
                Spacer(Modifier.height(VinylSpacing.xl))
                RevealStep(step, 1) { Equivalence(summary, data) }
                Spacer(Modifier.height(VinylSpacing.md))
                RevealStep(step, 2) { Highlight(summary, data) }
                Spacer(Modifier.height(VinylSpacing.md))
                RevealStep(step, 3) { Context(summary, data) }
            }
            data.recordDay?.let { record ->
                Box(Modifier.padding(top = VinylSpacing.md)) { RevealStep(step, DETAIL_STEPS) { RecordCard(record, summary.isWeekly) } }
            }
        }

        AnimatedVisibility(
            introducing,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = VinylSpacing.xxl),
            enter = fadeIn(tween(320)) + scaleIn(tween(480, easing = FastOutSlowInEasing), initialScale = 0.82f),
            exit = fadeOut(tween(220))
        ) {
            TypedText(
                if (summary.isWeekly) "Tu semana en minutos..." else "Este año la música no paró...",
                MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The number, as large as its final value allows. */
@Composable
private fun MinutesCounter(data: MinutesStatsData, width: Dp, maxSize: Dp, progress: () -> Float, modifier: Modifier) {
    val underAMinute = data.totalMinutes == 0L && data.listenedMs > 0
    val final = if (underAMinute) "<1" else WrappedFormat.number(data.totalMinutes)
    val style = TextStyle(fontWeight = FontWeight.Black, fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fontSize = remember(final, width, maxSize, density) {
        val reference = 100f
        val measured = measurer.measure(final, style.copy(fontSize = reference.sp), maxLines = 1, softWrap = false).size.width
        with(density) {
            val fitting = reference * (width * NUMBER_WIDTH).toPx() / measured.coerceAtLeast(1)
            minOf(fitting, maxSize.toSp().value).sp
        }
    }
    val shown by remember(data, final) {
        derivedStateOf {
            if (underAMinute) final else WrappedFormat.number((data.totalMinutes * progress().toDouble()).toLong())
        }
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            shown,
            style = style.copy(fontSize = fontSize, lineHeight = fontSize * 1.1f),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
        Text(
            if (underAMinute || data.totalMinutes == 1L) "MINUTO ESCUCHADO" else "MINUTOS ESCUCHADOS",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            letterSpacing = 3.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Equivalence(summary: WrappedSummary, data: MinutesStatsData) {
    TypedText(
        WrappedFormat.nonStop(data)
            ?: if (data.listenedMs > 0) "Tu música apenas está empezando a sumar" else "Sin escucha registrada en ${WrappedFormat.yours(summary.period)}",
        MaterialTheme.typography.headlineSmall,
        color = Color.White,
        textAlign = TextAlign.Center
    )
}

/** A standing among listeners if one ever exists; meanwhile, the busiest month, or the previous week. */
@Composable
private fun Highlight(summary: WrappedSummary, data: MinutesStatsData) {
    val text = data.listenerPercentile?.let { "Superaste al $it % de oyentes" }
        ?: WrappedFormat.weekComparison(summary).takeIf { summary.isWeekly }
        ?: data.busiestMonth?.let { "Tu mes más musical: ${WrappedFormat.month(it)} · ${WrappedFormat.duration(data.busiestMonthMs)}" }
        ?: return
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = Color.Black) {
        TypedText(
            text,
            MaterialTheme.typography.titleSmall,
            Modifier.padding(horizontal = VinylSpacing.lg, vertical = VinylSpacing.sm),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Context(summary: WrappedSummary, data: MinutesStatsData) {
    val songs = if (data.distinctSongs == 1) "1 canción distinta" else "${WrappedFormat.number(data.distinctSongs.toLong())} canciones distintas"
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
        listOfNotNull(
            "${WrappedFormat.plays(data.plays)} · $songs",
            // A week already shows its comparison as the highlight.
            WrappedFormat.comparison(summary).takeUnless { summary.isWeekly },
            WrappedFormat.coverage(summary)
        )
            .forEachIndexed { line, it ->
                TypedText(
                    it, MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center, delayMs = line * 350
                )
            }
    }
}

@Composable
private fun RecordCard(record: DayRecord, weekly: Boolean) {
    val minutes = WrappedFormat.minutes(record.listenedMs)
    val amount = when (minutes) {
        0L -> "menos de 1 minuto"
        1L -> "1 minuto"
        else -> "${WrappedFormat.number(minutes)} minutos"
    }
    Surface(
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = VinylPalette.SurfaceContainerHigh.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(VinylSpacing.lg), verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
            Text(if (weekly) "TU DÍA MÁS ACTIVO" else "TU DÍA RÉCORD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                "${if (weekly) WrappedFormat.weekday(record.epochDay) + " " else ""}${WrappedFormat.dayAndMonthOf(record.epochDay)} · $amount",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }
    }
}
