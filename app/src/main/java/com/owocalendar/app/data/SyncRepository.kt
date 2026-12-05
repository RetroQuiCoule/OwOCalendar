package com.owocalendar.app.data

import android.content.Context
import com.owocalendar.app.R
import com.owocalendar.app.domain.ics.IcsParser
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.model.ScheduledAlert
import com.owocalendar.app.domain.model.SyncMetadata
import com.owocalendar.app.domain.model.Workday
import com.owocalendar.app.domain.scheduler.AlertPlanner
import com.owocalendar.app.domain.scheduler.WorkdayGrouper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

data class CalendarSnapshot(
    val settings: AppSettings,
    val workdays: List<Workday>,
    val plannedAlerts: List<ScheduledAlert>,
    val syncMetadata: SyncMetadata
)

sealed class SyncOutcome {
    data class Updated(val workdayCount: Int, val scheduledAlerts: Int) : SyncOutcome()
    data class Unchanged(val scheduledAlerts: Int) : SyncOutcome()
    data class Failed(val errorMessage: String) : SyncOutcome()
}

/**
 * Coordinates Skello ICS synchronization, local caching, workday grouping, and AlarmManager rescheduling.
 */
class SyncRepository(
    private val context: Context,
    private val storage: LocalStorage,
    private val onRescheduleAlerts: (List<ScheduledAlert>) -> Int
) {

    fun loadSnapshot(now: Instant = Instant.now()): CalendarSnapshot {
        val settings = storage.getSettings()
        val events = storage.getCachedEvents()
        val muted = storage.getMutedWorkdayIds()
        val workdays = WorkdayGrouper.buildWorkdays(events, settings.mergeGapMinutes, muted)
        val alerts = AlertPlanner.planAlerts(workdays, settings, now)
        val meta = storage.getSyncMetadata()
        return CalendarSnapshot(
            settings = settings,
            workdays = workdays,
            plannedAlerts = alerts,
            syncMetadata = meta
        )
    }

    fun rescheduleFromCache(now: Instant = Instant.now()): Int {
        val snapshot = loadSnapshot(now)
        val scheduledCount = onRescheduleAlerts(snapshot.plannedAlerts)
        val meta = snapshot.syncMetadata.copy(scheduledAlertCount = scheduledCount)
        storage.saveSyncMetadata(meta)
        return scheduledCount
    }

    fun updateSettings(newSettings: AppSettings, now: Instant = Instant.now()): CalendarSnapshot {
        val oldSettings = storage.getSettings()
        storage.saveSettings(newSettings)
        // Reset HTTP cache headers if URL changed so next sync always fetches fresh content
        if (oldSettings.icsUrl != newSettings.icsUrl) {
            val meta = storage.getSyncMetadata().copy(
                etag = null,
                lastModifiedHeader = null,
                contentHash = null
            )
            storage.saveSyncMetadata(meta)
        }
        rescheduleFromCache(now)
        return loadSnapshot(now)
    }

    fun toggleWorkdayMute(workdayId: String, muted: Boolean, now: Instant = Instant.now()): CalendarSnapshot {
        storage.setWorkdayMuted(workdayId, muted)
        rescheduleFromCache(now)
        return loadSnapshot(now)
    }

    suspend fun syncWithSkello(forceFullFetch: Boolean = false): SyncOutcome = withContext(Dispatchers.IO) {
        val now = Instant.now()
        val settings = storage.getSettings()
        val previousMeta = storage.getSyncMetadata()

        val result = SkelloApiClient.fetchIcs(
            urlString = settings.icsUrl,
            etag = if (forceFullFetch) null else previousMeta.etag,
            lastModified = if (forceFullFetch) null else previousMeta.lastModifiedHeader
        )

        when (result) {
            is FetchResult.NotModified -> {
                val scheduled = rescheduleFromCache(now)
                storage.saveSyncMetadata(
                    previousMeta.copy(
                        lastSyncEpochMillis = now.toEpochMilli(),
                        lastSuccessEpochMillis = now.toEpochMilli(),
                        lastError = null,
                        scheduledAlertCount = scheduled
                    )
                )
                SyncOutcome.Unchanged(scheduled)
            }

            is FetchResult.Success -> {
                val events = IcsParser.parse(result.rawIcs)
                val unchangedHash = !forceFullFetch &&
                    previousMeta.contentHash != null &&
                    previousMeta.contentHash == result.contentHash &&
                    storage.getCachedEvents().isNotEmpty()

                if (!unchangedHash) {
                    storage.saveCachedEvents(events)
                }

                val scheduled = rescheduleFromCache(now)
                val workdays = loadSnapshot(now).workdays
                storage.saveSyncMetadata(
                    SyncMetadata(
                        lastSyncEpochMillis = now.toEpochMilli(),
                        lastSuccessEpochMillis = now.toEpochMilli(),
                        lastError = null,
                        etag = result.etag,
                        lastModifiedHeader = result.lastModified,
                        contentHash = result.contentHash,
                        scheduledAlertCount = scheduled
                    )
                )

                if (unchangedHash) {
                    SyncOutcome.Unchanged(scheduled)
                } else {
                    SyncOutcome.Updated(workdays.count { !it.isDayOff }, scheduled)
                }
            }

            is FetchResult.Error -> {
                val message = when (val err = result.error) {
                    FetchError.HttpsRequired -> context.getString(R.string.error_https_required)
                    FetchError.InvalidIcs -> context.getString(R.string.error_invalid_ics)
                    is FetchError.HttpStatus -> context.getString(R.string.error_http_code, err.code)
                    is FetchError.Network -> err.detail ?: context.getString(R.string.error_network_generic)
                }
                // Keep existing cached shifts and alarms intact!
                val scheduled = rescheduleFromCache(now)
                storage.saveSyncMetadata(
                    previousMeta.copy(
                        lastSyncEpochMillis = now.toEpochMilli(),
                        lastError = message,
                        scheduledAlertCount = scheduled
                    )
                )
                SyncOutcome.Failed(message)
            }
        }
    }
}
