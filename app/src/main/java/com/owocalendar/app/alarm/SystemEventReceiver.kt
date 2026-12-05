package com.owocalendar.app.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.owocalendar.app.OwOCalendarApp

/**
 * Automatically restores all scheduled alarms from local cache after:
 * - Phone reboot (BOOT_COMPLETED / QUICKBOOT_POWERON)
 * - App update (MY_PACKAGE_REPLACED)
 * - Time / Timezone / Daylight Saving changes (TIME_SET / TIMEZONE_CHANGED)
 * - Exact Alarm permission being granted by the user
 */
class SystemEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return

        val pendingResult = goAsync()
        Thread {
            try {
                NotificationChannels.ensureCreated(context)
                val app = context.applicationContext as? OwOCalendarApp ?: return@Thread
                val count = app.syncRepository.rescheduleFromCache()
                val interval = app.storage.getSettings().syncIntervalHours
                SyncScheduler.schedulePeriodicSync(context, interval)
                Log.i(TAG, "Restored $count alarms on system event: $action")
            } catch (e: Exception) {
                Log.e(TAG, "Error restoring alarms on $action", e)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    companion object {
        private const val TAG = "SystemEventReceiver"
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }
}
