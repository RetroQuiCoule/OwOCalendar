package com.owocalendar.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.owocalendar.app.R
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.permissions.SystemHealthStatus
import com.owocalendar.app.ui.theme.AmberGold
import com.owocalendar.app.ui.theme.CoralRed
import com.owocalendar.app.ui.theme.DarkBg
import com.owocalendar.app.ui.theme.DarkOutline
import com.owocalendar.app.ui.theme.DarkSurface
import com.owocalendar.app.ui.theme.MintGreen
import com.owocalendar.app.ui.theme.TextMuted
import com.owocalendar.app.ui.theme.TextPrimary
import com.owocalendar.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    health: SystemHealthStatus,
    snackbarMessage: String?,
    onConsumeSnackbar: () -> Unit,
    onBack: () -> Unit,
    onSaveSettings: (AppSettings) -> Unit,
    onOpenPermissions: () -> Unit,
    onTestAlarm: () -> Unit,
    onTestNotifications: () -> Unit
) {
    var draft by remember(settings) { mutableStateOf(settings) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeSnackbar()
    }

    Scaffold(
        containerColor = DarkBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkBg,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextPrimary
                        )
                    }
                },
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(title = stringResource(R.string.settings_section_offsets)) {
                    AlertTimingRow(
                        label = stringResource(R.string.settings_bedtime_label),
                        valueText = formatHoursMinutes(draft.bedtimeMinutesBefore),
                        enabled = draft.bedtimeEnabled,
                        onEnabledChange = { draft = draft.copy(bedtimeEnabled = it) },
                        onDecrease = {
                            draft = draft.copy(bedtimeMinutesBefore = (draft.bedtimeMinutesBefore - 15).coerceAtLeast(60))
                        },
                        onIncrease = {
                            draft = draft.copy(bedtimeMinutesBefore = (draft.bedtimeMinutesBefore + 15).coerceAtMost(900))
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    AlertTimingRow(
                        label = stringResource(R.string.settings_wakeup_label),
                        valueText = stringResource(R.string.unit_min, draft.wakeUpMinutesBefore),
                        enabled = draft.wakeUpEnabled,
                        onEnabledChange = { draft = draft.copy(wakeUpEnabled = it) },
                        onDecrease = {
                            draft = draft.copy(wakeUpMinutesBefore = (draft.wakeUpMinutesBefore - 5).coerceAtLeast(5))
                        },
                        onIncrease = {
                            draft = draft.copy(wakeUpMinutesBefore = (draft.wakeUpMinutesBefore + 5).coerceAtMost(240))
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    AlertTimingRow(
                        label = stringResource(R.string.settings_departure_label),
                        valueText = stringResource(R.string.unit_min, draft.leaveMinutesBefore),
                        enabled = draft.departureEnabled,
                        onEnabledChange = { draft = draft.copy(departureEnabled = it) },
                        onDecrease = {
                            draft = draft.copy(leaveMinutesBefore = (draft.leaveMinutesBefore - 1).coerceAtLeast(1))
                        },
                        onIncrease = {
                            draft = draft.copy(leaveMinutesBefore = (draft.leaveMinutesBefore + 1).coerceAtMost(120))
                        }
                    )
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_section_alarm)) {
                    SimpleStepperRow(
                        label = stringResource(R.string.settings_merge_gap_label),
                        subtitle = stringResource(
                            R.string.settings_merge_gap_subtitle,
                            formatHoursMinutes(draft.mergeGapMinutes)
                        ),
                        valueText = formatHoursMinutes(draft.mergeGapMinutes),
                        onDecrease = { draft = draft.copy(mergeGapMinutes = (draft.mergeGapMinutes - 30).coerceAtLeast(0)) },
                        onIncrease = { draft = draft.copy(mergeGapMinutes = (draft.mergeGapMinutes + 30).coerceAtMost(360)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SimpleStepperRow(
                        label = stringResource(R.string.settings_fadein_label),
                        subtitle = stringResource(R.string.settings_fadein_subtitle),
                        valueText = stringResource(R.string.unit_sec, draft.alarmFadeInSeconds),
                        onDecrease = { draft = draft.copy(alarmFadeInSeconds = (draft.alarmFadeInSeconds - 5).coerceAtLeast(0)) },
                        onIncrease = { draft = draft.copy(alarmFadeInSeconds = (draft.alarmFadeInSeconds + 5).coerceAtMost(60)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SimpleStepperRow(
                        label = stringResource(R.string.settings_snooze_label),
                        subtitle = stringResource(R.string.settings_snooze_subtitle),
                        valueText = stringResource(R.string.unit_min, draft.snoozeMinutes),
                        onDecrease = { draft = draft.copy(snoozeMinutes = (draft.snoozeMinutes - 1).coerceAtLeast(1)) },
                        onIncrease = { draft = draft.copy(snoozeMinutes = (draft.snoozeMinutes + 1).coerceAtMost(20)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SimpleStepperRow(
                        label = stringResource(R.string.settings_sync_interval_label),
                        subtitle = stringResource(R.string.settings_sync_interval_subtitle),
                        valueText = stringResource(R.string.settings_every_hours, draft.syncIntervalHours),
                        onDecrease = { draft = draft.copy(syncIntervalHours = (draft.syncIntervalHours - 1).coerceAtLeast(1)) },
                        onIncrease = { draft = draft.copy(syncIntervalHours = (draft.syncIntervalHours + 1).coerceAtMost(24)) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.settings_vibrate_label), color = TextPrimary, fontSize = 14.sp)
                        Switch(
                            checked = draft.vibrateOnAlarm,
                            onCheckedChange = { draft = draft.copy(vibrateOnAlarm = it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1204),
                                checkedTrackColor = AmberGold
                            )
                        )
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_section_url)) {
                    OutlinedTextField(
                        value = draft.icsUrl,
                        onValueChange = { draft = draft.copy(icsUrl = it) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_url_placeholder),
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AmberGold,
                            unfocusedBorderColor = DarkOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Button(
                    onClick = { onSaveSettings(draft) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = Color(0xFF1A1204)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.settings_save_btn), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_section_tests)) {
                    Text(
                        text = stringResource(R.string.settings_tests_desc),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestAlarm,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberGold),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGold),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.settings_test_alarm_btn),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = onTestNotifications,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MintGreen),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MintGreen),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.settings_test_notifs_btn),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_section_health)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (health.allCriticalGranted) MintGreen else CoralRed
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (health.allCriticalGranted) {
                                    stringResource(R.string.settings_health_ok)
                                } else {
                                    stringResource(R.string.settings_health_missing, health.missingCriticalCount)
                                },
                                color = if (health.allCriticalGranted) MintGreen else CoralRed,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenPermissions,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.settings_health_check_btn), fontSize = 13.sp)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                color = AmberGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun AlertTimingRow(
    label: String,
    valueText: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF1A1204),
                    checkedTrackColor = AmberGold
                )
            )
        }
        if (enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.settings_trigger_before_shift), color = TextMuted, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrease, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_decrease), tint = AmberGold)
                    }
                    Text(
                        text = valueText,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = onIncrease, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_increase), tint = AmberGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleStepperRow(
    label: String,
    subtitle: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = TextMuted, fontSize = 11.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrease, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_decrease), tint = AmberGold)
            }
            Text(
                text = valueText,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(onClick = onIncrease, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_increase), tint = AmberGold)
            }
        }
    }
}

private fun formatHoursMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h == 0 -> "${m} min"
        m == 0 -> "${h}h"
        else -> "${h}h%02d".format(m)
    }
}
