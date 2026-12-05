package com.owocalendar.app.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.owocalendar.app.alarm.NotificationChannels

data class SystemHealthStatus(
    val postNotificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val notificationsEnabledGlobally: Boolean,
    val alarmChannelEnabled: Boolean,
    val isSamsungDevice: Boolean
) {
    val allCriticalGranted: Boolean
        get() = postNotificationsGranted &&
            exactAlarmsGranted &&
            fullScreenIntentGranted &&
            batteryOptimizationIgnored &&
            notificationsEnabledGlobally &&
            alarmChannelEnabled

    val missingCriticalCount: Int
        get() = listOf(
            postNotificationsGranted && notificationsEnabledGlobally && alarmChannelEnabled,
            exactAlarmsGranted,
            fullScreenIntentGranted,
            batteryOptimizationIgnored
        ).count { !it }
}

/**
 * Audits every Android 12-15 & Samsung One UI requirement so overnight wake-up alarms
 * and background Skello syncs cannot be blocked or killed.
 */
object PermissionChecker {

    fun check(context: Context): SystemHealthStatus {
        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val powerManager = context.getSystemService(PowerManager::class.java)
        val batteryIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        val globalNotifs = notificationManager.areNotificationsEnabled()
        val alarmChannel = notificationManager.getNotificationChannel(NotificationChannels.CHANNEL_ALARM)
        val alarmChannelOk = alarmChannel == null || alarmChannel.importance != NotificationManager.IMPORTANCE_NONE

        val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

        return SystemHealthStatus(
            postNotificationsGranted = postNotif,
            exactAlarmsGranted = exactAlarms,
            fullScreenIntentGranted = fullScreenIntent,
            batteryOptimizationIgnored = batteryIgnored,
            notificationsEnabledGlobally = globalNotifs,
            alarmChannelEnabled = alarmChannelOk,
            isSamsungDevice = isSamsung
        )
    }

    fun exactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsIntent(context)
        }
    }

    fun fullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsIntent(context)
        }
    }

    fun batteryOptimizationIntent(context: Context): Intent {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return if (direct.resolveActivity(context.packageManager) != null) {
            direct
        } else {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }

    fun appNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }

    fun appDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
}
