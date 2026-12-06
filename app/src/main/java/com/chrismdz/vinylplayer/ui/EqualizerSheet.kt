package com.chrismdz.vinylplayer.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chrismdz.vinylplayer.player.EqualizerController
import com.chrismdz.vinylplayer.player.EqualizerStatus
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The equalizer of the music being played. It only shows and drives [EqualizerController]: the bands,
 * their range and the presets are the ones the device reports, and what is shown is what is applied.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun EqualizerDialog(onDismiss: () -> Unit) {
    val state by EqualizerController.state.collectAsStateWithLifecycle()
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ecualizador", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Ajusta el sonido de esta reproducción", color = muted, fontSize = 13.sp)
                }
                if (state.status == EqualizerStatus.READY) {
                    Switch(checked = state.enabled, onCheckedChange = EqualizerController::setEnabled)
                }
            }
            Spacer(Modifier.height(14.dp))
            when (state.status) {
                EqualizerStatus.WAITING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Esperando a que el reproductor abra su salida de audio…", color = muted, fontSize = 13.sp)
                }
                EqualizerStatus.UNAVAILABLE -> Text(
                    state.message ?: "El dispositivo no admite el ecualizador.",
                    color = muted, fontSize = 14.sp
                )
                EqualizerStatus.READY -> {
                    val range = state.maxLevel - state.minLevel
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        state.bands.forEach { band ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(frequencyLabel(band.centerHz), modifier = Modifier.width(62.dp), fontSize = 11.sp, color = muted)
                                Slider(
                                    value = band.level.toFloat(),
                                    onValueChange = { EqualizerController.setBandLevel(band.index, it.roundToInt()) },
                                    valueRange = state.minLevel.toFloat()..state.maxLevel.toFloat().coerceAtLeast(state.minLevel + 1f),
                                    enabled = state.enabled && range > 0,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(decibels(band.level), modifier = Modifier.width(58.dp), fontSize = 11.sp, color = muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Preajuste: " + (state.presets.firstOrNull { it.id == state.presetId }?.name ?: "Personalizado"),
                        fontSize = 13.sp, color = muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.presets.forEach { preset ->
                            LibraryPill(preset.name, selected = preset.id == state.presetId) { EqualizerController.selectPreset(preset.id) }
                        }
                    }
                    state.message?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cerrar") }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun frequencyLabel(hz: Int): String =
    if (hz >= 1_000) String.format(Locale.US, "%s kHz", (hz / 1_000f).let { if (it % 1f == 0f) it.toInt().toString() else String.format(Locale.US, "%.1f", it) })
    else "$hz Hz"

private fun decibels(millibels: Int): String = String.format(Locale.US, "%+.1f dB", millibels / 100f)
