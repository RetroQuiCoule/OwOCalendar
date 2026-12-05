package com.owocalendar.app.domain.scheduler

import com.owocalendar.app.domain.model.AlertType
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.model.ScheduledAlert
import com.owocalendar.app.domain.model.Workday
import java.security.MessageDigest
import java.time.Instant

/**
 * Pure, deterministic planner that turns [Workday]s + [AppSettings] into the exact future [ScheduledAlert]s.
 * Uses real elapsed duration (Instant arithmetic) so DST clock shifts still give the exact required
 * sleep duration (10h15), wake-up prep time (45 min), and commute time (22 min).
 */
object AlertPlanner {

    // Keep at most 21 days ahead (<= 63 alarms) to stay comfortably below Samsung/Android alarm limits
    // while surviving weeks offline; every sync, reboot, and fired alert tops up the rolling window.
    private const val HORIZON_DAYS = 21L
    private const val MAX_ALERTS = 60

    fun planAlerts(
        workdays: List<Workday>,
        settings: AppSettings,
        now: Instant = Instant.now()
    ): List<ScheduledAlert> {
        val nowMillis = now.toEpochMilli()
        val horizonMillis = nowMillis + HORIZON_DAYS * 24L * 3_600_000L
        val planned = mutableListOf<ScheduledAlert>()

        for (day in workdays) {
            if (day.isDayOff || day.isAlarmMuted) continue
            if (day.startEpochMillis <= nowMillis) continue

            val shiftStart = day.startEpochMillis
            val wakeUpMillis = shiftStart - settings.wakeUpMinutesBefore.coerceAtLeast(1) * 60_000L
            val departureMillis = shiftStart - settings.leaveMinutesBefore.coerceAtLeast(1) * 60_000L
            val bedtimeMillis = shiftStart - settings.bedtimeMinutesBefore.coerceAtLeast(1) * 60_000L

            if (settings.bedtimeEnabled && bedtimeMillis in (nowMillis + 1)..horizonMillis) {
                planned += ScheduledAlert(
                    requestCode = stableRequestCode(day.id, AlertType.BEDTIME),
                    workdayId = day.id,
                    type = AlertType.BEDTIME,
                    triggerAtEpochMillis = bedtimeMillis,
                    shiftStartEpochMillis = shiftStart,
                    shiftTitle = day.title,
                    location = day.location,
                    zoneId = day.zoneId,
                    wakeUpEpochMillis = wakeUpMillis,
                    departureEpochMillis = departureMillis
                )
            }

            if (settings.wakeUpEnabled && wakeUpMillis in (nowMillis + 1)..horizonMillis) {
                planned += ScheduledAlert(
                    requestCode = stableRequestCode(day.id, AlertType.WAKEUP_ALARM),
                    workdayId = day.id,
                    type = AlertType.WAKEUP_ALARM,
                    triggerAtEpochMillis = wakeUpMillis,
                    shiftStartEpochMillis = shiftStart,
                    shiftTitle = day.title,
                    location = day.location,
                    zoneId = day.zoneId,
                    wakeUpEpochMillis = wakeUpMillis,
                    departureEpochMillis = departureMillis
                )
            }

            if (settings.departureEnabled && departureMillis in (nowMillis + 1)..horizonMillis) {
                planned += ScheduledAlert(
                    requestCode = stableRequestCode(day.id, AlertType.DEPARTURE),
                    workdayId = day.id,
                    type = AlertType.DEPARTURE,
                    triggerAtEpochMillis = departureMillis,
                    shiftStartEpochMillis = shiftStart,
                    shiftTitle = day.title,
                    location = day.location,
                    zoneId = day.zoneId,
                    wakeUpEpochMillis = wakeUpMillis,
                    departureEpochMillis = departureMillis
                )
            }
        }

        return planned
            .sortedBy { it.triggerAtEpochMillis }
            .take(MAX_ALERTS)
    }

    /**
     * Generates a stable, collision-resistant positive Int requestCode for PendingIntents
     * (leaving 100..999 reserved for test/snooze alarms).
     */
    fun stableRequestCode(workdayId: String, type: AlertType): Int {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${workdayId}|${type.name}".toByteArray(Charsets.UTF_8))
        val raw = ((digest[0].toInt() and 0x7F) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        return if (raw < 10_000) raw + 10_000 else raw
    }
}
