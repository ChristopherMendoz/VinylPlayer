package com.chrismdz.vinylplayer.wrapped.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Publishes finished periods while the app is closed. Only a convenience: the app publishes whatever
 * is pending whenever it is opened, and what is featured is decided by the date, not by this running.
 */
class WrappedPublicationWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        WrappedRepository(applicationContext).publishPending()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Result.retry()
    }

    companion object {
        private const val WORK_NAME = "wrapped-publication"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WrappedPublicationWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
