package com.owocalendar.app.domain.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

const val DEFAULT_SKELLO_ICS_URL = ""

@Serializable
data class RawCalendarEvent(
    val uid: String,
    val summary: String,
    val description: String = "",
    val location: String = "",
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val zoneId: String = "Europe/Paris",
    val isAllDay: Boolean = false,
    val sequence: Long = 0L
) {
    fun startZoned(): ZonedDateTime =
        Instant.ofEpochMilli(startEpochMillis).atZone(ZoneId.of(zoneId))

    fun endZoned(): ZonedDateTime =
        Instant.ofEpochMilli(endEpochMillis).atZone(ZoneId.of(zoneId))
}

@Serializable
data class WorkSegment(
    val uid: String,
    val title: String,
    val location: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val zoneId: String
) {
    fun startZoned(): ZonedDateTime =
        Instant.ofEpochMilli(startEpochMillis).atZone(ZoneId.of(zoneId))

    fun endZoned(): ZonedDateTime =
        Instant.ofEpochMilli(endEpochMillis).atZone(ZoneId.of(zoneId))
}

@Serializable
data class BreakPeriod(
    val startEpochMillis: Long,
    val endEpochMillis: Long
)

@Serializable
data class Workday(
    val id: String,
    val dateIso: String,
    val title: String,
    val location: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val zoneId: String,
    val segments: List<WorkSegment>,
    val breaks: List<BreakPeriod> = emptyList(),
    val isDayOff: Boolean = false,
    val isAlarmMuted: Boolean = false
) {
    fun date(): LocalDate = LocalDate.parse(dateIso)

    fun startZoned(): ZonedDateTime =
        Instant.ofEpochMilli(startEpochMillis).atZone(ZoneId.of(zoneId))

    fun endZoned(): ZonedDateTime =
        Instant.ofEpochMilli(endEpochMillis).atZone(ZoneId.of(zoneId))

    val totalWorkMinutes: Long
        get() = if (isDayOff) 0L else segments.sumOf { (it.endEpochMillis - it.startEpochMillis) / 60_000L }
}

@Serializable
enum class AlertType {
    BEDTIME,
    WAKEUP_ALARM,
    DEPARTURE
}

@Serializable
data class ScheduledAlert(
    val requestCode: Int,
    val workdayId: String,
    val type: AlertType,
    val triggerAtEpochMillis: Long,
    val shiftStartEpochMillis: Long,
    val shiftTitle: String,
    val location: String,
    val zoneId: String,
    val wakeUpEpochMillis: Long,
    val departureEpochMillis: Long
) {
    fun triggerZoned(): ZonedDateTime =
        Instant.ofEpochMilli(triggerAtEpochMillis).atZone(ZoneId.of(zoneId))

    fun shiftStartZoned(): ZonedDateTime =
        Instant.ofEpochMilli(shiftStartEpochMillis).atZone(ZoneId.of(zoneId))
}

@Serializable
data class AppSettings(
    val icsUrl: String = DEFAULT_SKELLO_ICS_URL,
    val wakeUpMinutesBefore: Int = 60,   // 1h before shift
    val leaveMinutesBefore: Int = 30,    // 30 min before shift
    val bedtimeMinutesBefore: Int = 600, // 10h before shift
    val mergeGapMinutes: Int = 180,      // Merge split shifts separated by <= 3h
    val syncIntervalHours: Int = 6,
    val alarmFadeInSeconds: Int = 15,
    val vibrateOnAlarm: Boolean = true,
    val snoozeMinutes: Int = 5,
    val bedtimeEnabled: Boolean = true,
    val wakeUpEnabled: Boolean = true,
    val departureEnabled: Boolean = true,
    val hasCompletedOnboarding: Boolean = false
)

@Serializable
data class SyncMetadata(
    val lastSyncEpochMillis: Long? = null,
    val lastSuccessEpochMillis: Long? = null,
    val lastError: String? = null,
    val etag: String? = null,
    val lastModifiedHeader: String? = null,
    val contentHash: String? = null,
    val scheduledAlertCount: Int = 0
)
