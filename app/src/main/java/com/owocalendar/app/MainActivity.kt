package com.owocalendar.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.owocalendar.app.permissions.PermissionChecker
import com.owocalendar.app.ui.MainViewModel
import com.owocalendar.app.ui.screens.PermissionOnboardingScreen
import com.owocalendar.app.ui.screens.PlanningScreen
import com.owocalendar.app.ui.screens.SettingsScreen
import com.owocalendar.app.ui.theme.OwOCalendarTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OwOCalendarTheme {
                val vm: MainViewModel = viewModel()
                val state by vm.uiState.collectAsState()
                var showingSettings by rememberSaveable { mutableStateOf(false) }

                // Re-audit all permissions every time the user returns from Android Settings
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    vm.refreshHealthAndReschedule()
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    vm.refreshHealthAndReschedule()
                }

                fun safeLaunch(intent: Intent) {
                    runCatching { startActivity(intent) }
                        .onFailure {
                            runCatching { startActivity(PermissionChecker.appDetailsIntent(this@MainActivity)) }
                        }
                }

                when {
                    state.showSetupScreen -> {
                        PermissionOnboardingScreen(
                            health = state.healthStatus,
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !state.healthStatus.postNotificationsGranted
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    safeLaunch(PermissionChecker.appNotificationSettingsIntent(this))
                                }
                            },
                            onRequestExactAlarms = {
                                safeLaunch(PermissionChecker.exactAlarmSettingsIntent(this))
                            },
                            onRequestFullScreenIntent = {
                                safeLaunch(PermissionChecker.fullScreenIntentSettingsIntent(this))
                            },
                            onRequestBatteryUnrestricted = {
                                safeLaunch(PermissionChecker.batteryOptimizationIntent(this))
                            },
                            onOpenAppDetails = {
                                safeLaunch(PermissionChecker.appDetailsIntent(this))
                            },
                            onContinue = { vm.finishSetupScreen() }
                        )
                    }

                    showingSettings -> {
                        SettingsScreen(
                            settings = state.settings,
                            health = state.healthStatus,
                            snackbarMessage = state.snackbarMessage,
                            onConsumeSnackbar = { vm.consumeSnackbar() },
                            onBack = { showingSettings = false },
                            onSaveSettings = { updated ->
                                vm.updateSettings(updated)
                                showingSettings = false
                            },
                            onOpenPermissions = {
                                showingSettings = false
                                vm.openSetupScreen()
                            },
                            onTestAlarm = { vm.scheduleTestAlarm() },
                            onTestNotifications = { vm.sendTestNotifications() }
                        )
                    }

                    else -> {
                        PlanningScreen(
                            state = state,
                            onSyncNow = { vm.syncNow(forceFullFetch = true, silent = false) },
                            onToggleMute = { id, muted -> vm.toggleWorkdayMute(id, muted) },
                            onOpenSettings = { showingSettings = true },
                            onOpenSetup = { vm.openSetupScreen() },
                            onConsumeSnackbar = { vm.consumeSnackbar() }
                        )
                    }
                }
            }
        }
    }
}
