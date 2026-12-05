package com.owocalendar.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.owocalendar.app.OwOCalendarApp
import com.owocalendar.app.R
import com.owocalendar.app.alarm.AlarmReceiver
import com.owocalendar.app.alarm.SyncScheduler
import com.owocalendar.app.data.SyncOutcome
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.model.ScheduledAlert
import com.owocalendar.app.domain.model.SyncMetadata
import com.owocalendar.app.domain.model.Workday
import com.owocalendar.app.permissions.PermissionChecker
import com.owocalendar.app.permissions.SystemHealthStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

data class MainUiState(
    val settings: AppSettings,
    val workdays: List<Workday>,
    val plannedAlerts: List<ScheduledAlert>,
    val syncMetadata: SyncMetadata,
    val healthStatus: SystemHealthStatus,
    val isSyncing: Boolean = false,
    val showSetupScreen: Boolean = false,
    val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as OwOCalendarApp

    private val _uiState: MutableStateFlow<MainUiState>
    val uiState: StateFlow<MainUiState>

    init {
        val snapshot = app.syncRepository.loadSnapshot()
        val health = PermissionChecker.check(app)
        val shouldShowSetup = !snapshot.settings.hasCompletedOnboarding || !health.allCriticalGranted

        _uiState = MutableStateFlow(
            MainUiState(
                settings = snapshot.settings,
                workdays = snapshot.workdays,
                plannedAlerts = snapshot.plannedAlerts,
                syncMetadata = snapshot.syncMetadata,
                healthStatus = health,
                showSetupScreen = shouldShowSetup
            )
        )
        uiState = _uiState.asStateFlow()

        val lastSuccess = snapshot.syncMetadata.lastSuccessEpochMillis ?: 0L
        val isStale = System.currentTimeMillis() - lastSuccess > 2 * 3_600_000L
        if (snapshot.settings.icsUrl.isNotBlank() && (snapshot.workdays.isEmpty() || isStale)) {
            syncNow(forceFullFetch = snapshot.workdays.isEmpty(), silent = true)
        }
    }

    fun refreshHealthAndReschedule() {
        val health = PermissionChecker.check(app)
        val previousExact = _uiState.value.healthStatus.exactAlarmsGranted
        if (!previousExact && health.exactAlarmsGranted) {
            app.syncRepository.rescheduleFromCache()
        }
        val snapshot = app.syncRepository.loadSnapshot()
        _uiState.update { state ->
            state.copy(
                settings = snapshot.settings,
                workdays = snapshot.workdays,
                plannedAlerts = snapshot.plannedAlerts,
                syncMetadata = snapshot.syncMetadata,
                healthStatus = health
            )
        }
    }

    fun openSetupScreen() {
        _uiState.update { it.copy(showSetupScreen = true) }
    }

    fun finishSetupScreen() {
        val updatedSettings = _uiState.value.settings.copy(hasCompletedOnboarding = true)
        val snapshot = app.syncRepository.updateSettings(updatedSettings)
        _uiState.update {
            it.copy(
                settings = snapshot.settings,
                workdays = snapshot.workdays,
                plannedAlerts = snapshot.plannedAlerts,
                syncMetadata = snapshot.syncMetadata,
                showSetupScreen = false
            )
        }
        if (snapshot.workdays.isEmpty() && snapshot.settings.icsUrl.isNotBlank()) {
            syncNow(forceFullFetch = true, silent = false)
        }
    }

    fun syncNow(forceFullFetch: Boolean = false, silent: Boolean = false) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            val outcome = app.syncRepository.syncWithSkello(forceFullFetch = forceFullFetch)
            val snapshot = app.syncRepository.loadSnapshot()
            val health = PermissionChecker.check(app)

            val message = when (outcome) {
                is SyncOutcome.Updated ->
                    app.getString(R.string.snack_sync_updated, outcome.workdayCount, outcome.scheduledAlerts)
                is SyncOutcome.Unchanged ->
                    if (silent) null else app.getString(R.string.snack_sync_unchanged, outcome.scheduledAlerts)
                is SyncOutcome.Failed ->
                    app.getString(R.string.snack_sync_failed, outcome.errorMessage)
            }

            _uiState.update {
                it.copy(
                    settings = snapshot.settings,
                    workdays = snapshot.workdays,
                    plannedAlerts = snapshot.plannedAlerts,
                    syncMetadata = snapshot.syncMetadata,
                    healthStatus = health,
                    isSyncing = false,
                    snackbarMessage = message
                )
            }
        }
    }

    fun toggleWorkdayMute(workdayId: String, muted: Boolean) {
        val snapshot = app.syncRepository.toggleWorkdayMute(workdayId, muted)
        _uiState.update {
            it.copy(
                workdays = snapshot.workdays,
                plannedAlerts = snapshot.plannedAlerts,
                syncMetadata = snapshot.syncMetadata,
                snackbarMessage = app.getString(
                    if (muted) R.string.snack_day_muted else R.string.snack_day_unmuted
                )
            )
        }
    }

    fun updateSettings(newSettings: AppSettings, triggerSyncIfUrlChanged: Boolean = true) {
        val urlChanged = newSettings.icsUrl.trim() != _uiState.value.settings.icsUrl.trim()
        val intervalChanged = newSettings.syncIntervalHours != _uiState.value.settings.syncIntervalHours
        val cleaned = newSettings.copy(icsUrl = newSettings.icsUrl.trim())

        val snapshot = app.syncRepository.updateSettings(cleaned)
        if (intervalChanged) {
            SyncScheduler.schedulePeriodicSync(app, cleaned.syncIntervalHours)
        }

        _uiState.update {
            it.copy(
                settings = snapshot.settings,
                workdays = snapshot.workdays,
                plannedAlerts = snapshot.plannedAlerts,
                syncMetadata = snapshot.syncMetadata,
                snackbarMessage = app.getString(R.string.snack_settings_saved, snapshot.plannedAlerts.size)
            )
        }

        if (urlChanged && cleaned.icsUrl.isNotBlank() && triggerSyncIfUrlChanged) {
            syncNow(forceFullFetch = true, silent = false)
        }
    }

    fun scheduleTestAlarm() {
        val ok = app.alertScheduler.scheduleTestAlarm(delaySeconds = 5)
        val msg = app.getString(
            if (ok) R.string.snack_test_alarm_ok else R.string.snack_test_alarm_fail
        )
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun sendTestNotifications() {
        val now = Instant.now().toEpochMilli()
        val settings = _uiState.value.settings
        val fakeShiftStart = now + settings.wakeUpMinutesBefore * 60_000L
        val fakeWakeUp = now
        val zoneId = ZoneId.systemDefault().id

        AlarmReceiver.postBedtimeNotification(
            context = app,
            notificationId = 8801,
            shiftTitle = app.getString(R.string.test_shift_title),
            location = app.getString(R.string.test_location),
            shiftStartMillis = fakeShiftStart,
            wakeUpMillis = fakeWakeUp,
            zoneId = zoneId
        )
        AlarmReceiver.postDepartureNotification(
            context = app,
            notificationId = 8802,
            shiftTitle = app.getString(R.string.test_shift_title),
            location = app.getString(R.string.test_location),
            shiftStartMillis = fakeShiftStart,
            leaveMinutesBefore = settings.leaveMinutesBefore,
            zoneId = zoneId
        )
        _uiState.update {
            it.copy(snackbarMessage = app.getString(R.string.snack_test_notifs_sent))
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
