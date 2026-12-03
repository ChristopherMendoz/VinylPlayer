package com.chrismdz.vinylplayer.wrapped.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chrismdz.vinylplayer.wrapped.data.WrappedEntry
import com.chrismdz.vinylplayer.wrapped.data.WrappedRepository
import com.chrismdz.vinylplayer.wrapped.domain.PreviewRotation
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class WrappedUiState(
    val loading: Boolean = true,
    /** The day the list was read: it decides what is featured. */
    val today: LocalDate = LocalDate.now(),
    /** Published summaries, newest period first. */
    val entries: List<WrappedEntry> = emptyList(),
    /** Whether anything has been recorded at all. */
    val hasHistory: Boolean = false,
    /** The summary being read, if any. */
    val openId: String? = null,
    val summary: WrappedSummary? = null,
    val error: String? = null
)

/** Publishes pending summaries and opens published ones. Opening one never changes any of them. */
class WrappedViewModel(application: Application) : AndroidViewModel(application) {
    private val repository by lazy { WrappedRepository(application) }
    internal val images by lazy { WrappedImages(application) }
    /** Which fragments were already heard, kept while the app lives. */
    internal val previewRotation = PreviewRotation()

    private val _state = MutableStateFlow(WrappedUiState())
    val state: StateFlow<WrappedUiState> = _state.asStateFlow()

    private var listJob: Job? = null
    private var openJob: Job? = null

    /** Catches up with the calendar without showing anything. */
    fun publishPending() {
        viewModelScope.launch {
            try {
                repository.publishPending()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Tried again when Wrapped is opened, which reports it.
            }
        }
    }

    fun refresh() {
        listJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        listJob = viewModelScope.launch {
            val today = LocalDate.now()
            var error: String? = null
            try {
                repository.publishPending(today)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "No se pudieron generar los resúmenes pendientes"
            }
            try {
                val entries = repository.entries(today)
                val hasHistory = repository.hasHistory()
                _state.update { it.copy(loading = false, today = today, entries = entries, hasHistory = hasHistory, error = error) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, error = "No se pudieron leer los resúmenes") }
            }
        }
    }

    fun open(id: String) {
        openJob?.cancel()
        _state.update { it.copy(openId = id, summary = null, error = null) }
        openJob = viewModelScope.launch {
            try {
                val summary = repository.summary(id)
                _state.update {
                    if (summary != null) it.copy(summary = summary)
                    else it.copy(openId = null, error = "Ese resumen ya no está disponible")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(openId = null, error = "No se pudo abrir el resumen") }
            }
        }
    }

    fun closeSummary() {
        openJob?.cancel()
        _state.update { it.copy(openId = null, summary = null) }
    }
}
