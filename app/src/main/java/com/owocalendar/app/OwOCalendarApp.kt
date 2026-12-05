package com.owocalendar.app

import android.app.Application
import com.owocalendar.app.alarm.AlertScheduler
import com.owocalendar.app.alarm.NotificationChannels
import com.owocalendar.app.alarm.SyncScheduler
import com.owocalendar.app.data.LocalStorage
import com.owocalendar.app.data.SyncRepository

class OwOCalendarApp : Application() {

    lateinit var storage: LocalStorage
        private set

    lateinit var alertScheduler: AlertScheduler
        private set

    lateinit var syncRepository: SyncRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)

        storage = LocalStorage(this)
        alertScheduler = AlertScheduler(this, storage)
        syncRepository = SyncRepository(
            context = this,
            storage = storage,
            onRescheduleAlerts = { alerts -> alertScheduler.rescheduleAll(alerts) }
        )

        val settings = storage.getSettings()
        SyncScheduler.schedulePeriodicSync(this, settings.syncIntervalHours)
    }
}
