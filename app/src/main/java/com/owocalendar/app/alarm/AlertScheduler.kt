package com.owocalendar.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.owocalendar.app.MainActivity
import com.owocalendar.app.R
import com.owocalendar.app.data.LocalStorage
import com.owocalendar.app.domain.model.AlertType
import com.owocalendar.app.domain.model.ScheduledAlert
import java.time.Instant

/**
 * Schedules and cancels OS-level AlarmManager alerts:
 * - WAKEUP_ALARM & Snooze use [AlarmManager.setAlarmClock], which is Android's highest-priority
 *   alarm API: wakes device from Deep Doze, bypasses Samsung sleeping restrictions, and displays
 *   the official alarm icon on the One UI status bar & lock screen.
 * - BEDTIME & DEPARTURE use [AlarmManager.setExactAndAllowWhileIdle] to fire reliably during Doze.
 */
class AlertScheduler(
    private val context: Context,
    private val storage: LocalStorage
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    @Synchronized
    fun rescheduleAll(alerts: List<ScheduledAlert>): Int {
        // 1. Cancel all previously registered alerts cleanly
        val previous = storage.getScheduledAlerts()
        for (old in previous) {
            cancelPendingAlert(old.requestCode, old.type)
        }

        // 2. Register all upcoming alerts
        val nowMillis = System.currentTimeMillis()
        val activelyScheduled = mutableListOf<ScheduledAlert>()

        for (alert in alerts) {
            if (alert.triggerAtEpochMillis <= nowMillis) continue
            if (scheduleSingle(alert)) {
                activelyScheduled += alert
            }
        }

        storage.saveScheduledAlerts(activelyScheduled)
        return activelyScheduled.size
    }

    private fun scheduleSingle(alert: ScheduledAlert): Boolean {
        val intent = buildTriggerIntent(alert)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alert.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exactAllowed = canScheduleExact()

        return try {
            when (alert.type) {
                AlertType.WAKEUP_ALARM -> {
                    if (exactAllowed) {
                        val showIntent = PendingIntent.getActivity(
                            context,
                            SHOW_INTENT_REQUEST_CODE,
                            Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            },
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val clockInfo = AlarmManager.AlarmClockInfo(alert.triggerAtEpochMillis, showIntent)
                        alarmManager.setAlarmClock(clockInfo, pendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            alert.triggerAtEpochMillis,
                            pendingIntent
                        )
                    }
                }

                AlertType.BEDTIME, AlertType.DEPARTURE -> {
                    if (exactAllowed) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            alert.triggerAtEpochMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            alert.triggerAtEpochMillis,
                            pendingIntent
                        )
                    }
                }
            }
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission revoked while scheduling ${alert.type}", se)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule alert ${alert.workdayId}/${alert.type}", e)
            false
        }
    }

    fun scheduleSnooze(
        shiftTitle: String,
        location: String,
        shiftStartEpochMillis: Long,
        departureEpochMillis: Long,
        zoneId: String,
        snoozeMinutes: Int
    ): Long {
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceAtLeast(1) * 60_000L
        val snoozeSuffix = context.getString(R.string.snooze_suffix)
        val snoozeAlert = ScheduledAlert(
            requestCode = SNOOZE_REQUEST_CODE,
            workdayId = "snooze",
            type = AlertType.WAKEUP_ALARM,
            triggerAtEpochMillis = triggerAt,
            shiftStartEpochMillis = shiftStartEpochMillis,
            shiftTitle = "$shiftTitle ($snoozeSuffix)",
            location = location,
            zoneId = zoneId,
            wakeUpEpochMillis = triggerAt,
            departureEpochMillis = departureEpochMillis
        )
        scheduleSingle(snoozeAlert)
        return triggerAt
    }

    fun scheduleTestAlarm(delaySeconds: Int = 5): Boolean {
        val now = Instant.now().toEpochMilli()
        val settings = storage.getSettings()
        val triggerAt = now + delaySeconds * 1_000L
        val fakeShiftStart = triggerAt + settings.wakeUpMinutesBefore * 60_000L
        val fakeDeparture = fakeShiftStart - settings.leaveMinutesBefore * 60_000L
        val testAlert = ScheduledAlert(
            requestCode = TEST_ALARM_REQUEST_CODE,
            workdayId = "test_alarm",
            type = AlertType.WAKEUP_ALARM,
            triggerAtEpochMillis = triggerAt,
            shiftStartEpochMillis = fakeShiftStart,
            shiftTitle = context.getString(R.string.test_shift_title),
            location = context.getString(R.string.test_location),
            zoneId = java.time.ZoneId.systemDefault().id,
            wakeUpEpochMillis = triggerAt,
            departureEpochMillis = fakeDeparture
        )
        return scheduleSingle(testAlert)
    }

    private fun cancelPendingAlert(requestCode: Int, type: AlertType) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALERT
            putExtra(AlarmReceiver.EXTRA_ALERT_TYPE, type.name)
        }
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildTriggerIntent(alert: ScheduledAlert): Intent {
        return Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALERT
            putExtra(AlarmReceiver.EXTRA_REQUEST_CODE, alert.requestCode)
            putExtra(AlarmReceiver.EXTRA_WORKDAY_ID, alert.workdayId)
            putExtra(AlarmReceiver.EXTRA_ALERT_TYPE, alert.type.name)
            putExtra(AlarmReceiver.EXTRA_SHIFT_START, alert.shiftStartEpochMillis)
            putExtra(AlarmReceiver.EXTRA_SHIFT_TITLE, alert.shiftTitle)
            putExtra(AlarmReceiver.EXTRA_LOCATION, alert.location)
            putExtra(AlarmReceiver.EXTRA_ZONE_ID, alert.zoneId)
            putExtra(AlarmReceiver.EXTRA_WAKEUP_MILLIS, alert.wakeUpEpochMillis)
            putExtra(AlarmReceiver.EXTRA_DEPARTURE_MILLIS, alert.departureEpochMillis)
        }
    }

    companion object {
        private const val TAG = "AlertScheduler"
        private const val SHOW_INTENT_REQUEST_CODE = 101
        private const val SNOOZE_REQUEST_CODE = 102
        private const val TEST_ALARM_REQUEST_CODE = 103
    }
}
