package com.chrismdz.vinylplayer.listening.data

import android.content.Context
import android.util.Log
import com.chrismdz.vinylplayer.listening.domain.SessionUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * The single ordered writer of the listening history. It belongs to the process, not to the service,
 * so the last update sent from `onDestroy` is still written. Failures are logged and never reach
 * playback.
 */
internal class ListeningRecorder private constructor(context: Context) {
    private val store = ListeningStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (operation in operations) {
                try {
                    operation()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "No se pudo guardar el historial de escucha", error)
                }
            }
        }
    }

    /** Marks sessions left open by a previous process. Call before recording anything new. */
    fun recoverInterrupted() {
        operations.trySend { store.recoverInterrupted() }
    }

    fun record(update: SessionUpdate) {
        operations.trySend { store.save(update) }
    }

    companion object {
        private const val TAG = "ListeningRecorder"

        @Volatile private var instance: ListeningRecorder? = null

        fun get(context: Context): ListeningRecorder = instance ?: synchronized(this) {
            instance ?: ListeningRecorder(context.applicationContext).also { instance = it }
        }
    }
}
