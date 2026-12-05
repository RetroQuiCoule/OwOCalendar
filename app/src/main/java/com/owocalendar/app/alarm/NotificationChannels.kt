package com.owocalendar.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationChannels {
    const val CHANNEL_ALARM = "owocalendar_wakeup_alarm_v1"
    const val CHANNEL_DEPARTURE = "owocalendar_departure_v1"
    const val CHANNEL_BEDTIME = "owocalendar_bedtime_v1"

    fun ensureCreated(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)

        // 1. Wake-up alarm channel: silent at channel level because AlarmRingingService plays
        //    USAGE_ALARM audio + USAGE_ALARM vibration directly with fade-in & DND bypass.
        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            "Réveil boulangerie (Alarme)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarme plein écran 45 min avant le début du shift."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        }

        // 2. Departure notification channel (22 min before shift)
        val departureChannel = NotificationChannel(
            CHANNEL_DEPARTURE,
            "Départ au travail (22 min avant)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notification prioritaire pour partir à l'heure au travail."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 350L, 180L, 350L)
            setShowBadge(true)
        }

        // 3. Bedtime notification channel (10h15 before shift)
        val bedtimeChannel = NotificationChannel(
            CHANNEL_BEDTIME,
            "Heure du coucher (10h15 avant)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Rappel pour aller dormir suffisamment tôt avant ton prochain shift."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 150L, 250L)
            setShowBadge(true)
        }

        nm.createNotificationChannels(listOf(alarmChannel, departureChannel, bedtimeChannel))
    }
}
