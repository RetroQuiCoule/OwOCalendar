package com.owocalendar.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.owocalendar.app.R

object NotificationChannels {
    const val CHANNEL_ALARM = "owocalendar_wakeup_alarm_v1"
    const val CHANNEL_DEPARTURE = "owocalendar_departure_v1"
    const val CHANNEL_BEDTIME = "owocalendar_bedtime_v1"

    fun ensureCreated(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            context.getString(R.string.channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alarm_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        }

        val departureChannel = NotificationChannel(
            CHANNEL_DEPARTURE,
            context.getString(R.string.channel_departure_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_departure_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 350L, 180L, 350L)
            setShowBadge(true)
        }

        val bedtimeChannel = NotificationChannel(
            CHANNEL_BEDTIME,
            context.getString(R.string.channel_bedtime_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_bedtime_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 150L, 250L)
            setShowBadge(true)
        }

        nm.createNotificationChannels(listOf(alarmChannel, departureChannel, bedtimeChannel))
    }
}
