package com.owocalendar.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.owocalendar.app.OwOCalendarApp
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

        // Auto-sync on first launch or if cache is empty / stale (> 2h) when an ICS URL is configured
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
                    "Planning synchronisé (${outcome.workdayCount} shifts, ${outcome.scheduledAlerts} alertes actives)"
                is SyncOutcome.Unchanged ->
                    if (silent) null else "Planning déjà à jour (${outcome.scheduledAlerts} alertes actives)"
                is SyncOutcome.Failed ->
                    "Échec synchro : ${outcome.errorMessage}"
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
                snackbarMessage = if (muted) "Alertes désactivées pour ce jour" else "Alertes réactivées pour ce jour"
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
                snackbarMessage = "Réglages enregistrés (${snapshot.plannedAlerts.size} alertes programmées)"
            )
        }

        if (urlChanged && triggerSyncIfUrlChanged) {
            syncNow(forceFullFetch = true, silent = false)
        }
    }

    fun scheduleTestAlarm() {
        val ok = app.alertScheduler.scheduleTestAlarm(delaySeconds = 5)
        val msg = if (ok) {
            "Réveil test dans 5 s — verrouille ton téléphone pour tester !"
        } else {
            "Impossible de programmer le réveil test : vérifie l'autorisation Alarmes exactes."
        }
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun sendTestNotifications() {
        val now = Instant.now().toEpochMilli()
        val fakeShiftStart = now + 45 * 60_000L
        val fakeWakeUp = now
        val leaveMin = _uiState.value.settings.leaveMinutesBefore

        AlarmReceiver.postBedtimeNotification(
            context = app,
            notificationId = 8801,
            shiftTitle = "OUVERTURE (Test)",
            location = "Boulangerie",
            shiftStartMillis = fakeShiftStart,
            wakeUpMillis = fakeWakeUp,
            zoneId = "Europe/Paris"
        )
        AlarmReceiver.postDepartureNotification(
            context = app,
            notificationId = 8802,
            shiftTitle = "OUVERTURE (Test)",
            location = "Boulangerie",
            shiftStartMillis = fakeShiftStart,
            leaveMinutesBefore = leaveMin,
            zoneId = "Europe/Paris"
        )
        _uiState.update { it.copy(snackbarMessage = "2 notifications de test envoyées (coucher + départ)") }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
