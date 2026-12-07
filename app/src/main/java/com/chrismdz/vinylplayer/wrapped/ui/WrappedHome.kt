package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.data.WrappedEntry
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedType
import java.time.LocalDate
import java.time.Month
import kotlin.math.PI
import kotlin.math.sin

private val CardShape = RoundedCornerShape(28.dp)
private val RowShape = RoundedCornerShape(20.dp)
private const val TAU = (2 * PI).toFloat()

/** What a card can honestly say about its period; never what was listened to. */
private enum class Status { AVAILABLE, PREPARING, EMPTY }

/**
 * The entrance of Vinyl Wrapped: a cover that invites to open what is featured today and, below, the
 * summaries already closed. It shows nothing that was heard (no time, plays, names or pictures): of each
 * period it only knows whether it can be opened. All its colour comes from the theme's accent.
 */
@Composable
internal fun WrappedHome(
    state: WrappedUiState,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    var historyName by rememberSaveable { mutableStateOf(WrappedType.WEEKLY.name) }
    val history = WrappedType.valueOf(historyName)
    val today = state.today
    val week = state.entries.firstOrNull { it.period.isWeekly && it.period.isFeatured(today) }
    val year = state.entries.firstOrNull { !it.period.isWeekly && it.period.isFeatured(today) }
    val past = state.entries.filter { it.period.type == history && !it.period.isFeatured(today) }

    val tones = rememberAccentTones()
    val reduced = rememberReducedMotion()
    val pulse = rememberLoop(40_000, reduced)
    // One turn of a record every 90 seconds, drawn from the same kind of clock.
    val slowTurn = rememberLoop(90_000, reduced)

    Box(Modifier.fillMaxSize()) {
        HomeBackdrop(tones, reduced)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = VinylSpacing.screenHorizontal, end = VinylSpacing.screenHorizontal, bottom = VinylSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.md)
        ) {
            item { HomeHeader(tones, pulse, onClose) }
            if (state.error != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(VinylSpacing.xs)) {
                        Message(state.error)
                        LibraryPill("Reintentar", selected = true, onClick = onRetry)
                    }
                }
            }
            if (state.loading && state.entries.isEmpty()) {
                item { Box(Modifier.fillMaxWidth().padding(VinylSpacing.xl), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else if (!state.hasHistory) {
                item { FirstChapter(tones, reduced, slowTurn) }
            } else {
                item { WeeklyCard(week, today, tones, reduced, pulse, onOpen) }
                item { YearlyCard(year, today, tones, reduced, pulse, slowTurn, onOpen) }
                item { HistoryHeader(history, tones) { historyName = it.name } }
                if (past.isEmpty()) {
                    item { EmptyHistory(history, tones) }
                } else {
                    items(past, key = { it.period.id }) { HistoryRow(it, tones, onOpen) }
                }
                item { Spacer(Modifier.height(VinylSpacing.xl)) }
            }
        }
    }
}

/** Fades and rises into place, one after another. Skipped when the system has animations off. */
@Composable
private fun Modifier.appear(index: Int, reduced: Boolean): Modifier {
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) progress.animateTo(1f, tween(560, delayMillis = index * 110, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 36.dp.toPx()
    }
}

@Composable
private fun HomeHeader(tones: AccentTones, pulse: () -> Float, onClose: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cerrar Vinyl Wrapped", tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clip(CircleShape).background(tones.soft).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiveBars(tones, pulse)
                Spacer(Modifier.width(8.dp))
                Text("EXPERIENCIA", style = MaterialTheme.typography.labelSmall, color = tones.text)
            }
        }
        SleeveTitle("Vinyl Wrapped", MaterialTheme.colorScheme.onBackground, 40.sp, align = TextAlign.Start, maxLines = 1)
        Text(
            "Hay una historia detrás de cada reproducción.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Three tiny bars that dance: the mark of the experience. */
@Composable
private fun LiveBars(tones: AccentTones, pulse: () -> Float) {
    Canvas(Modifier.size(width = 16.dp, height = 12.dp)) {
        val turn = pulse() * TAU
        val barWidth = 3.dp.toPx()
        listOf(20f, 27f, 33f).forEachIndexed { index, cycles ->
            val height = size.height * (0.4f + 0.6f * (0.5f + 0.5f * sin(turn * cycles + index)))
            drawRoundRect(
                tones.text, topLeft = Offset(index * (barWidth + 2.dp.toPx()), size.height - height),
                size = androidx.compose.ui.geometry.Size(barWidth, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

/** A card of the entrance: lifts under the finger, appears in turn, and is plain when it cannot be opened. */
@Composable
private fun CardFrame(
    enabled: Boolean,
    clickLabel: String,
    index: Int,
    tones: AccentTones,
    reduced: Boolean,
    minHeight: Dp,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && enabled) 0.97f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "card-press"
    )
    val surface = MaterialTheme.colorScheme.surface
    val fill: Brush = if (enabled) {
        Brush.linearGradient(listOf(tones.base.copy(alpha = 0.32f), tones.deep.copy(alpha = 0.6f), surface))
    } else {
        SolidColor(surface.copy(alpha = 0.7f))
    }
    val edge: Brush = if (enabled) {
        Brush.linearGradient(listOf(tones.light.copy(alpha = 0.8f), tones.base.copy(alpha = 0.2f), tones.light.copy(alpha = 0.5f)))
    } else {
        SolidColor(MaterialTheme.colorScheme.outlineVariant)
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = minHeight).appear(index, reduced)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CardShape).background(fill).border(1.dp, edge, CardShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClickLabel = clickLabel, onClick = onClick),
        content = content
    )
}

@Composable
private fun StatusChip(status: Status, text: String, tones: AccentTones, pulse: () -> Float) {
    val available = status == Status.AVAILABLE
    val dot = if (available) tones.text else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.clip(CircleShape).background(if (available) tones.soft else Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(8.dp)) {
            if (available) {
                val beat = 0.5f + 0.5f * sin(pulse() * TAU * 30f)
                drawCircle(dot.copy(alpha = 0.3f * beat), radius = size.minDimension / 2f * (1f + beat * 0.9f))
            }
            drawCircle(dot)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (available) tones.text else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Tag(text: String, tones: AccentTones, lit: Boolean) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = if (lit) tones.text else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Caption(text: String, alpha: Float = 0.7f) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = alpha))
}

@Composable
private fun WeeklyCard(
    entry: WrappedEntry?, today: LocalDate, tones: AccentTones, reduced: Boolean, pulse: () -> Float, onOpen: (String) -> Unit
) {
    // Without a summary the card still speaks of the last week that closed, without pretending it exists.
    val period = entry?.period ?: WrappedCalendar.featuredWeek(today)
    val available = entry != null
    CardFrame(
        enabled = available, clickLabel = "Abrir Weekly Wrapped", index = 1, tones = tones, reduced = reduced, minHeight = 184.dp,
        onClick = { entry?.let { onOpen(it.period.id) } }
    ) {
        HomeWaves(
            tones, period.id.hashCode(), pulse,
            Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.36f).height(120.dp).padding(end = VinylSpacing.md),
            alive = available
        )
        Column(
            Modifier.fillMaxWidth(0.66f).padding(VinylSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)
        ) {
            Tag("WEEKLY WRAPPED", tones, available)
            SleeveTitle(WrappedFormat.periodName(period), MaterialTheme.colorScheme.onBackground, 30.sp, align = TextAlign.Start, maxLines = 1)
            Caption(WrappedFormat.periodRange(period))
            Spacer(Modifier.height(VinylSpacing.xxs))
            Caption(
                if (available) "Tu semana, en sonido. Ábrela para descubrirla." else "Esta semana no hubo escuchas que contar.",
                alpha = 0.9f
            )
            Spacer(Modifier.height(VinylSpacing.xxs))
            StatusChip(if (available) Status.AVAILABLE else Status.EMPTY, if (available) "Disponible" else "Sin escuchas", tones, pulse)
            Caption(
                if (available) "Hasta el ${WrappedFormat.weekdayDate(period.availableUntil.minusDays(1))}"
                else "El próximo llega el ${WrappedFormat.weekdayDate(WrappedCalendar.nextWeeklyPublication(today))}",
                alpha = 0.55f
            )
        }
    }
}

@Composable
private fun YearlyCard(
    entry: WrappedEntry?, today: LocalDate, tones: AccentTones, reduced: Boolean,
    pulse: () -> Float, turn: () -> Float, onOpen: (String) -> Unit
) {
    val period = entry?.period ?: WrappedCalendar.year(today.year)
    val available = entry != null
    val status = when {
        available -> Status.AVAILABLE
        today.month == Month.DECEMBER -> Status.EMPTY
        else -> Status.PREPARING
    }
    CardFrame(
        enabled = available, clickLabel = "Abrir Vinyl Wrapped ${period.year}", index = 2, tones = tones, reduced = reduced, minHeight = 300.dp,
        onClick = { entry?.let { onOpen(it.period.id) } }
    ) {
        // The record is bigger than its card and leaves it on the right; the card clips the rest.
        HomeVinyl(
            tones, period.id.hashCode(), turn,
            Modifier.align(Alignment.CenterEnd).offset(x = 110.dp).size(310.dp),
            strength = if (available) 1f else 0.35f
        )
        Column(
            Modifier.fillMaxWidth(0.7f).padding(VinylSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)
        ) {
            Tag("TU AÑO EN SONIDO", tones, available)
            SleeveTitle(period.year.toString(), MaterialTheme.colorScheme.onBackground, 60.sp, align = TextAlign.Start, maxLines = 1)
            Caption(WrappedFormat.periodRange(period))
            Spacer(Modifier.height(VinylSpacing.xs))
            Caption(
                when (status) {
                    Status.AVAILABLE -> "Tu año musical está esperando ser descubierto."
                    Status.PREPARING -> "Estamos guardando cada reproducción. Tu año se publica el ${WrappedFormat.weekdayDate(WrappedCalendar.nextYearlyPublication(today))}."
                    Status.EMPTY -> "No hay escuchas registradas en ${WrappedFormat.periodRange(period)}, así que todavía no hay Yearly Wrapped."
                },
                alpha = 0.9f
            )
            Spacer(Modifier.height(VinylSpacing.xs))
            StatusChip(
                status, when (status) { Status.AVAILABLE -> "Disponible"; Status.PREPARING -> "En preparación"; Status.EMPTY -> "Sin escuchas" },
                tones, pulse
            )
            if (entry != null) {
                Caption(if (entry.live) "Sigue sumando hasta el 31 de diciembre" else "Disponible durante todo diciembre", alpha = 0.55f)
                Spacer(Modifier.height(VinylSpacing.xs))
                Row(
                    Modifier.clip(CircleShape).background(tones.base).padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Descubrir", style = MaterialTheme.typography.labelLarge, color = tones.onBase)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = tones.onBase, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun HistoryHeader(history: WrappedType, tones: AccentTones, onChange: (WrappedType) -> Unit) {
    Column(Modifier.padding(top = VinylSpacing.sm), verticalArrangement = Arrangement.spacedBy(VinylSpacing.xxs)) {
        Text(
            "Historial", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "Los capítulos que ya cerraste.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(VinylSpacing.xxs))
        Row(
            Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.07f)).padding(4.dp),
        ) {
            Segment("Semanales", history == WrappedType.WEEKLY, tones) { onChange(WrappedType.WEEKLY) }
            Segment("Anuales", history == WrappedType.YEARLY, tones) { onChange(WrappedType.YEARLY) }
        }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, tones: AccentTones, onClick: () -> Unit) {
    val background by animateColorAsState(if (selected) tones.base else Color.Transparent, tween(250), label = "segment-background")
    val content by animateColorAsState(
        if (selected) tones.onBase else MaterialTheme.colorScheme.onSurfaceVariant, tween(250), label = "segment-content"
    )
    Box(
        Modifier.clip(CircleShape).background(background)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
private fun HistoryRow(entry: WrappedEntry, tones: AccentTones, onOpen: (String) -> Unit) {
    val period = entry.period
    Row(
        Modifier.fillMaxWidth().clip(RowShape)
            .background(Brush.horizontalGradient(listOf(tones.soft, Color.White.copy(alpha = 0.04f))))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RowShape)
            .clickable(onClickLabel = "Abrir") { onOpen(period.id) }
            .padding(VinylSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeVinyl(tones, period.id.hashCode(), { 0f }, Modifier.size(56.dp))
        Column(Modifier.weight(1f).padding(horizontal = VinylSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Tag(if (period.isWeekly) "WEEKLY WRAPPED" else "YEARLY WRAPPED", tones, lit = true)
            Text(
                if (period.isWeekly) "${WrappedFormat.periodName(period)} · ${period.year}" else period.year.toString(),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground
            )
            Caption(WrappedFormat.periodRange(period), alpha = 0.6f)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (entry.live) "En curso" else "Finalizado",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = tones.text, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun EmptyHistory(history: WrappedType, tones: AccentTones) {
    Row(
        Modifier.fillMaxWidth().clip(RowShape).background(Color.White.copy(alpha = 0.04f)).padding(VinylSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeVinyl(tones, history.ordinal + 7, { 0f }, Modifier.size(64.dp), strength = 0.35f)
        Column(Modifier.padding(start = VinylSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Tu próximo capítulo musical.",
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                if (history == WrappedType.WEEKLY) "Tus semanas ya cerradas aparecerán aquí." else "Tus años ya cerrados aparecerán aquí.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Before anything has been recorded. */
@Composable
private fun FirstChapter(tones: AccentTones, reduced: Boolean, turn: () -> Float) {
    Column(
        Modifier.fillMaxWidth().appear(1, reduced).padding(vertical = VinylSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VinylSpacing.md)
    ) {
        HomeVinyl(tones, 11, turn, Modifier.size(220.dp))
        SleeveTitle("Tu próximo capítulo musical.", MaterialTheme.colorScheme.onBackground, 24.sp)
        Text(
            "Tu historial empieza ahora. VinylPlayer registra en este dispositivo lo que escuchas; " +
                "cada lunes tendrás el resumen de tu semana.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RowShape).padding(VinylSpacing.md)
    )
}
