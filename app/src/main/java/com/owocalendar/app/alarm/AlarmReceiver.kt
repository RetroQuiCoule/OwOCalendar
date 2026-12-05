package com.owocalendar.app.alarm

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.owocalendar.app.MainActivity
import com.owocalendar.app.OwOCalendarApp
import com.owocalendar.app.R
import com.owocalendar.app.domain.model.AlertType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Receives AlarmManager triggers even when the app process was completely dead overnight.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRIGGER_ALERT) return

        NotificationChannels.ensureCreated(context)

        val typeName = intent.getStringExtra(EXTRA_ALERT_TYPE) ?: return
        val alertType = runCatching { AlertType.valueOf(typeName) }.getOrNull() ?: return
        val shiftTitle = intent.getStringExtra(EXTRA_SHIFT_TITLE).orEmpty().ifBlank { "Shift" }
        val location = intent.getStringExtra(EXTRA_LOCATION).orEmpty()
        val shiftStartMillis = intent.getLongExtra(EXTRA_SHIFT_START, 0L)
        val wakeUpMillis = intent.getLongExtra(EXTRA_WAKEUP_MILLIS, 0L)
        val departureMillis = intent.getLongExtra(EXTRA_DEPARTURE_MILLIS, 0L)
        val zoneId = intent.getStringExtra(EXTRA_ZONE_ID).orEmpty().ifBlank { "Europe/Paris" }
        val workdayId = intent.getStringExtra(EXTRA_WORKDAY_ID).orEmpty()
        val requestCode = intent.getIntExtra(EXTRA_REQUEST_CODE, 2000)

        when (alertType) {
            AlertType.WAKEUP_ALARM -> {
                // Acquire brief partial WakeLock to guarantee service start under Deep Doze
                val pm = context.getSystemService(PowerManager::class.java)
                val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OwOCalendar:AlarmStart")
                wl.acquire(30_000L)
                try {
                    val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                        action = AlarmRingingService.ACTION_START_ALARM
                        putExtra(EXTRA_SHIFT_TITLE, shiftTitle)
                        putExtra(EXTRA_LOCATION, location)
                        putExtra(EXTRA_SHIFT_START, shiftStartMillis)
                        putExtra(EXTRA_DEPARTURE_MILLIS, departureMillis)
                        putExtra(EXTRA_ZONE_ID, zoneId)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                } finally {
                    if (wl.isHeld) wl.release()
                }
            }

            AlertType.BEDTIME -> {
                postBedtimeNotification(
                    context = context,
                    notificationId = requestCode,
                    shiftTitle = shiftTitle,
                    location = location,
                    shiftStartMillis = shiftStartMillis,
                    wakeUpMillis = wakeUpMillis,
                    zoneId = zoneId
                )
            }

            AlertType.DEPARTURE -> {
                val app = context.applicationContext as? OwOCalendarApp
                val leaveMinutes = app?.storage?.getSettings()?.leaveMinutesBefore ?: 30
                postDepartureNotification(
                    context = context,
                    notificationId = requestCode,
                    shiftTitle = shiftTitle,
                    location = location,
                    shiftStartMillis = shiftStartMillis,
                    leaveMinutesBefore = leaveMinutes,
                    zoneId = zoneId
                )
            }
        }

        // Keep rolling alarm horizon topped up after a real alert fires
        if (workdayId != "test_alarm" && workdayId != "snooze") {
            val pendingResult = goAsync()
            Thread {
                try {
                    val app = context.applicationContext as? OwOCalendarApp
                    app?.syncRepository?.rescheduleFromCache()
                } finally {
                    pendingResult.finish()
                }
            }.start()
        }
    }

    companion object {
        const val ACTION_TRIGGER_ALERT = "com.owocalendar.app.ACTION_TRIGGER_ALERT"
        const val EXTRA_REQUEST_CODE = "extra_request_code"
        const val EXTRA_WORKDAY_ID = "extra_workday_id"
        const val EXTRA_ALERT_TYPE = "extra_alert_type"
        const val EXTRA_SHIFT_START = "extra_shift_start"
        const val EXTRA_SHIFT_TITLE = "extra_shift_title"
        const val EXTRA_LOCATION = "extra_location"
        const val EXTRA_ZONE_ID = "extra_zone_id"
        const val EXTRA_WAKEUP_MILLIS = "extra_wakeup_millis"
        const val EXTRA_DEPARTURE_MILLIS = "extra_departure_millis"

        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

        fun postBedtimeNotification(
            context: Context,
            notificationId: Int,
            shiftTitle: String,
            location: String,
            shiftStartMillis: Long,
            wakeUpMillis: Long,
            zoneId: String
        ) {
            if (!hasNotificationPermission(context)) return
            NotificationChannels.ensureCreated(context)

            val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
            val shiftTimeStr = Instant.ofEpochMilli(shiftStartMillis).atZone(zone).format(TIME_FMT)
            val wakeTimeStr = Instant.ofEpochMilli(wakeUpMillis).atZone(zone).format(TIME_FMT)

            val openIntent = PendingIntent.getActivity(
                context,
                notificationId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val locPart = if (location.isNotBlank()) " ($location)" else ""
            val body = context.getString(
                R.string.notif_bedtime_body,
                shiftTitle,
                shiftTimeStr,
                locPart,
                wakeTimeStr
            )

            val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_BEDTIME)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.notif_bedtime_title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()

            context.getSystemService(NotificationManager::class.java).notify(notificationId, notification)
        }

        fun postDepartureNotification(
            context: Context,
            notificationId: Int,
            shiftTitle: String,
            location: String,
            shiftStartMillis: Long,
            leaveMinutesBefore: Int,
            zoneId: String
        ) {
            if (!hasNotificationPermission(context)) return
            NotificationChannels.ensureCreated(context)

            val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
            val shiftTimeStr = Instant.ofEpochMilli(shiftStartMillis).atZone(zone).format(TIME_FMT)

            val openIntent = PendingIntent.getActivity(
                context,
                notificationId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val locPart = if (location.isNotBlank()) " — $location" else ""
            val body = context.getString(
                R.string.notif_departure_body,
                shiftTitle,
                shiftTimeStr,
                leaveMinutesBefore,
                locPart
            )

            val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_DEPARTURE)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.notif_departure_title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()

            context.getSystemService(NotificationManager::class.java).notify(notificationId, notification)
        }

        private fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }
}
