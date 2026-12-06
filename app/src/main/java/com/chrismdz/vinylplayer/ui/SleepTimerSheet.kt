package com.chrismdz.vinylplayer.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chrismdz.vinylplayer.data.MusicFile
import com.chrismdz.vinylplayer.player.SleepTimerController
import com.chrismdz.vinylplayer.player.SleepTimerMode
import kotlinx.coroutines.delay
import java.util.Locale

private val quickMinutes = listOf(5, 10, 15, 30, 45, 60)

private enum class TimerChoice(val title: String) {
    COUNTDOWN("Después de un tiempo"),
    END_OF_TRACK("Al terminar la canción")
}

/**
 * Stops the music after a time or when the current song ends. It only shows and drives
 * [SleepTimerController], which lives with the playback service, so closing this sheet never
 * affects a running timer.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun SleepTimerSheet(
    song: MusicFile?,
    onStart: (minutes: Int) -> Boolean,
    onStartAtEndOfTrack: () -> Boolean,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val timer by SleepTimerController.state.collectAsStateWithLifecycle()
    // Both choices keep what was typed when switching between them.
    var choice by rememberSaveable { mutableStateOf(TimerChoice.COUNTDOWN) }
    var minutesText by rememberSaveable { mutableStateOf("30") }
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Temporizador", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Detén la reproducción automáticamente", color = muted, fontSize = 13.sp)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Cerrar", tint = muted) }
            }
            Spacer(Modifier.height(20.dp))
            AnimatedContent(
                timer.mode == SleepTimerMode.NONE,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "sleep-timer-state"
            ) { idle ->
                if (idle) {
                    Column {
                        ChoiceSelector(choice) { choice = it; failure = null }
                        Spacer(Modifier.height(20.dp))
                        when (choice) {
                            TimerChoice.COUNTDOWN -> CountdownSetup(
                                minutesText, { minutesText = it; failure = null }, failure
                            ) { minutes -> if (!onStart(minutes)) failure = "No se pudo iniciar: el reproductor no está disponible." }
                            TimerChoice.END_OF_TRACK -> EndOfTrackSetup(song, failure, muted) {
                                if (!onStartAtEndOfTrack()) failure = "No hay ninguna canción para esperar."
                            }
                        }
                    }
                } else {
                    ActiveTimer(timer.mode, timer.endsAtMs, song, muted, onCancel)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ChoiceSelector(selected: TimerChoice, onSelect: (TimerChoice) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TimerChoice.entries.forEach { option ->
            val active = option == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(CircleShape)
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onSelect(option) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    option.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun CountdownSetup(
    minutesText: String,
    onMinutesChange: (String) -> Unit,
    failure: String?,
    onStart: (Int) -> Unit
) {
    val minutes = minutesText.toIntOrNull()
    val error = when {
        minutesText.isEmpty() -> null
        minutes == null || minutes <= 0 -> "Escribe un número de minutos mayor que cero."
        minutes > SleepTimerController.MAX_MINUTES -> "El máximo es ${SleepTimerController.MAX_MINUTES} minutos (12 horas)."
        else -> null
    }
    val valid = minutes != null && error == null && minutes > 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        quickMinutes.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { option ->
                    val active = minutesText == option.toString()
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable { onMinutesChange(option.toString()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$option min", fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = minutesText,
            onValueChange = { text -> onMinutesChange(text.filter(Char::isDigit).take(3)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Otra duración") },
            suffix = { Text("minutos") },
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp)
        )
        (error ?: failure)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
    }
    Spacer(Modifier.height(20.dp))
    Button(
        onClick = { minutes?.let(onStart) },
        enabled = valid,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = CircleShape
    ) {
        Text(if (valid) "Iniciar · ${durationLabel(minutes ?: 0)}" else "Iniciar", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EndOfTrackSetup(song: MusicFile?, failure: String?, muted: Color, onStart: () -> Unit) {
    Text("Detendremos la reproducción cuando termine la canción que estás escuchando.", color = muted, fontSize = 14.sp, lineHeight = 20.sp)
    if (song != null) {
        Spacer(Modifier.height(14.dp))
        SongLine(song)
    }
    val message = if (song == null) "Reproduce una canción para usar esta opción." else failure
    message?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, color = if (song == null) muted else MaterialTheme.colorScheme.error, fontSize = 12.sp)
    }
    Spacer(Modifier.height(20.dp))
    Button(onClick = onStart, enabled = song != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = CircleShape) {
        Text("Activar", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActiveTimer(mode: SleepTimerMode, endsAtMs: Long, song: MusicFile?, muted: Color, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TEMPORIZADOR ACTIVO", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(12.dp))
        when (mode) {
            SleepTimerMode.COUNTDOWN -> {
                RemainingTime(endsAtMs)
                Spacer(Modifier.height(4.dp))
                Text("La música se pausará al llegar a cero", color = muted, fontSize = 13.sp)
            }
            else -> {
                Text("Se detendrá al terminar esta canción", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (song != null) {
                    Spacer(Modifier.height(14.dp))
                    SongLine(song)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    ) { Text("Cancelar temporizador") }
}

@Composable
private fun SongLine(song: MusicFile) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            song.artist, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )
    }
}

/** Only this text changes each second. */
@Composable
private fun RemainingTime(endsAtMs: Long) {
    val remaining by produceState(initialValue = (endsAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L), endsAtMs) {
        while (true) {
            val left = (endsAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            value = left
            if (left == 0L) break
            delay(left % 1_000L + 1L)
        }
    }
    Text(
        clock(remaining),
        style = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurface
    )
}

private fun clock(ms: Long): String {
    val seconds = (ms + 999L) / 1_000L
    val hours = seconds / 3_600
    val minutes = seconds % 3_600 / 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds % 60)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds % 60)
}

private fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
