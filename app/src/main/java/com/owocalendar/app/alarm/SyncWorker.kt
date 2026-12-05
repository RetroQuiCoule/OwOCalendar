package com.owocalendar.app.alarm

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.owocalendar.app.OwOCalendarApp
import com.owocalendar.app.data.SyncOutcome
import java.util.concurrent.TimeUnit

/**
 * Battery-efficient background worker that periodically fetches the Skello ICS feed
 * (using HTTP ETag/If-Modified-Since caching) and keeps AlarmManager up to date.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OwOCalendarApp ?: return Result.failure()
        return when (app.syncRepository.syncWithSkello(forceFullFetch = false)) {
            is SyncOutcome.Updated,
            is SyncOutcome.Unchanged -> Result.success()
            is SyncOutcome.Failed -> Result.retry()
        }
    }
}

object SyncScheduler {
    private const val UNIQUE_WORK_NAME = "owocalendar_skello_periodic_sync"

    fun schedulePeriodicSync(context: Context, intervalHours: Int) {
        val clampedHours = intervalHours.coerceIn(1, 24).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<SyncWorker>(
            clampedHours,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
