package com.owocalendar.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.owocalendar.app.R
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.model.Workday
import com.owocalendar.app.ui.MainUiState
import com.owocalendar.app.ui.theme.AmberGold
import com.owocalendar.app.ui.theme.AmberGoldDim
import com.owocalendar.app.ui.theme.CoralRed
import com.owocalendar.app.ui.theme.CoralRedDim
import com.owocalendar.app.ui.theme.DarkBg
import com.owocalendar.app.ui.theme.DarkOutline
import com.owocalendar.app.ui.theme.DarkSurface
import com.owocalendar.app.ui.theme.DarkSurfaceElevated
import com.owocalendar.app.ui.theme.MintGreen
import com.owocalendar.app.ui.theme.MintGreenDim
import com.owocalendar.app.ui.theme.SoftBlue
import com.owocalendar.app.ui.theme.SoftBlueDim
import com.owocalendar.app.ui.theme.TextMuted
import com.owocalendar.app.ui.theme.TextPrimary
import com.owocalendar.app.ui.theme.TextSecondary
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanningScreen(
    state: MainUiState,
    onSyncNow: () -> Unit,
    onToggleMute: (String, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSetup: () -> Unit,
    onConsumeSnackbar: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val locale = remember { Locale.getDefault() }
    val syncFmt = remember(locale) { DateTimeFormatter.ofPattern("dd/MM HH:mm", locale) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeSnackbar()
    }

    val nowMillis = System.currentTimeMillis()
    val today = LocalDate.now(ZoneId.systemDefault())

    val upcomingDays = remember(state.workdays, today) {
        state.workdays.filter { day ->
            !day.date().isBefore(today) || day.endEpochMillis > nowMillis
        }
    }

    val nextWorkday = remember(upcomingDays, nowMillis) {
        upcomingDays.firstOrNull { !it.isDayOff && it.startEpochMillis > nowMillis }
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
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        val syncText = state.syncMetadata.lastSuccessEpochMillis?.let { ts ->
                            val formatted = Instant.ofEpochMilli(ts)
                                .atZone(ZoneId.systemDefault())
                                .format(syncFmt)
                            stringResource(R.string.sync_status_at, formatted)
                        } ?: stringResource(R.string.sync_status_pending)
                        Text(
                            text = syncText,
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSetup) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = stringResource(R.string.cd_permissions),
                            tint = if (state.healthStatus.allCriticalGranted) MintGreen else CoralRed
                        )
                    }
                    IconButton(onClick = onSyncNow, enabled = !state.isSyncing) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = AmberGold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_sync),
                                tint = TextPrimary
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = TextPrimary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.healthStatus.allCriticalGranted) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CoralRedDim),
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSetup)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = CoralRed,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.banner_missing_perms_title,
                                        state.healthStatus.missingCriticalCount
                                    ),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = stringResource(R.string.banner_missing_perms_subtitle),
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            val lastError = state.syncMetadata.lastError
            if (!lastError.isNullOrBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.banner_sync_error, lastError),
                            color = CoralRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item {
                if (nextWorkday != null) {
                    NextShiftHeroCard(
                        workday = nextWorkday,
                        settings = state.settings,
                        totalArmedAlerts = state.plannedAlerts.size,
                        allPermissionsOk = state.healthStatus.allCriticalGranted
                    )
                } else {
                    EmptyScheduleCard(
                        hasIcsUrl = state.settings.icsUrl.isNotBlank(),
                        isSyncing = state.isSyncing,
                        onAction = if (state.settings.icsUrl.isNotBlank()) onSyncNow else onOpenSettings
                    )
                }
            }

            if (upcomingDays.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.section_upcoming_schedule),
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = stringResource(
                                R.string.schedule_summary_counts,
                                upcomingDays.count { !it.isDayOff },
                                state.plannedAlerts.size
                            ),
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                items(upcomingDays, key = { it.id }) { workday ->
                    if (workday.isDayOff) {
                        DayOffCard(workday)
                    } else {
                        WorkdayCard(
                            workday = workday,
                            settings = state.settings,
                            onToggleMute = { muted -> onToggleMute(workday.id, muted) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun NextShiftHeroCard(
    workday: Workday,
    settings: AppSettings,
    totalArmedAlerts: Int,
    allPermissionsOk: Boolean
) {
    val locale = remember { Locale.getDefault() }
    val timeFmt = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale) }
    val fullDateFmt = remember(locale) { DateTimeFormatter.ofPattern("EEEE d MMMM", locale) }
    val zone = ZoneId.of(workday.zoneId)
    val startZdt = workday.startZoned()
    val endZdt = workday.endZoned()

    val bedtimeStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.bedtimeMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)
    val wakeStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.wakeUpMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)
    val departStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.leaveMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)

    val hoursUntil = Duration.between(Instant.now(), Instant.ofEpochMilli(workday.startEpochMillis)).toHours()
    val countdownLabel = when {
        hoursUntil < 1 -> stringResource(R.string.countdown_under_hour)
        hoursUntil < 24 -> stringResource(R.string.countdown_hours, hoursUntil)
        else -> stringResource(R.string.countdown_days_hours, hoursUntil / 24, hoursUntil % 24)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.hero_next_shift),
                    color = AmberGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AmberGoldDim
                ) {
                    Text(
                        text = countdownLabel,
                        color = AmberGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = startZdt.format(fullDateFmt).replaceFirstChar { it.titlecase(locale) },
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = "${workday.title}  •  ${startZdt.format(timeFmt)} – ${endZdt.format(timeFmt)}",
                color = TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )

            if (workday.breaks.isNotEmpty() || workday.location.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                val breakParts = workday.breaks.map { brk ->
                    val bs = Instant.ofEpochMilli(brk.startEpochMillis).atZone(zone).format(timeFmt)
                    val be = Instant.ofEpochMilli(brk.endEpochMillis).atZone(zone).format(timeFmt)
                    stringResource(R.string.break_range, bs, be)
                }
                val metaLine = (listOf(workday.location) + breakParts)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                Text(
                    text = metaLine,
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(16.dp))

            if (workday.isAlarmMuted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AlarmOff, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.shift_muted_manually), color = TextMuted, fontSize = 13.sp)
                    }
                }
            } else {
                val offLabel = stringResource(R.string.label_off)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertPill(
                        icon = Icons.Rounded.Bedtime,
                        label = stringResource(R.string.label_bedtime),
                        time = if (settings.bedtimeEnabled) bedtimeStr else offLabel,
                        accent = SoftBlue,
                        bg = SoftBlueDim,
                        modifier = Modifier.weight(1f)
                    )
                    AlertPill(
                        icon = Icons.Rounded.Alarm,
                        label = stringResource(R.string.label_wakeup),
                        time = if (settings.wakeUpEnabled) wakeStr else offLabel,
                        accent = AmberGold,
                        bg = AmberGoldDim,
                        modifier = Modifier.weight(1f)
                    )
                    AlertPill(
                        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                        label = stringResource(R.string.label_departure),
                        time = if (settings.departureEnabled) departStr else offLabel,
                        accent = MintGreen,
                        bg = MintGreenDim,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (allPermissionsOk) MintGreen else CoralRed)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (allPermissionsOk) R.string.protection_active else R.string.protection_incomplete,
                        totalArmedAlerts
                    ),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun AlertPill(
    icon: ImageVector,
    label: String,
    time: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(text = time, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(text = label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun WorkdayCard(
    workday: Workday,
    settings: AppSettings,
    onToggleMute: (Boolean) -> Unit
) {
    val locale = remember { Locale.getDefault() }
    val timeFmt = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale) }
    val dateHeaderFmt = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val zone = ZoneId.of(workday.zoneId)
    val startZdt = workday.startZoned()
    val endZdt = workday.endZoned()

    val bedtimeStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.bedtimeMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)
    val wakeStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.wakeUpMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)
    val departStr = Instant.ofEpochMilli(workday.startEpochMillis - settings.leaveMinutesBefore * 60_000L)
        .atZone(zone).format(timeFmt)

    val hours = workday.totalWorkMinutes / 60
    val mins = workday.totalWorkMinutes % 60
    val durationStr = if (mins > 0) "${hours}h%02d".format(mins) else "${hours}h"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (workday.isAlarmMuted) DarkSurface.copy(alpha = 0.55f) else DarkSurface
        ),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = startZdt.format(dateHeaderFmt).replaceFirstChar { it.titlecase(locale) },
                            color = AmberGold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = DarkSurfaceElevated
                        ) {
                            Text(
                                text = workday.title,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = "${startZdt.format(timeFmt)} – ${endZdt.format(timeFmt)}  ($durationStr)",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (workday.breaks.isNotEmpty()) {
                        val breakInfo = workday.breaks.map { b ->
                            val bs = Instant.ofEpochMilli(b.startEpochMillis).atZone(zone).format(timeFmt)
                            val be = Instant.ofEpochMilli(b.endEpochMillis).atZone(zone).format(timeFmt)
                            stringResource(R.string.break_range, bs, be)
                        }.joinToString(", ")
                        Text(text = breakInfo, color = TextMuted, fontSize = 12.sp)
                    }
                }

                Switch(
                    checked = !workday.isAlarmMuted,
                    onCheckedChange = { enabled -> onToggleMute(!enabled) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1A1204),
                        checkedTrackColor = AmberGold
                    )
                )
            }

            if (!workday.isAlarmMuted) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (settings.bedtimeEnabled) {
                        MiniAlertBadge("🌙 $bedtimeStr", SoftBlue)
                    }
                    if (settings.wakeUpEnabled) {
                        MiniAlertBadge("⏰ $wakeStr", AmberGold)
                    }
                    if (settings.departureEnabled) {
                        MiniAlertBadge("🚶 $departStr", MintGreen)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAlertBadge(text: String, tint: Color) {
    Text(
        text = text,
        color = tint,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun DayOffCard(workday: Workday) {
    val locale = remember { Locale.getDefault() }
    val dateHeaderFmt = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val startZdt = workday.startZoned()
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, DarkOutline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Weekend,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = startZdt.format(dateHeaderFmt).replaceFirstChar { it.titlecase(locale) },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = workday.title,
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
            Text(
                text = stringResource(R.string.day_off_no_alarm),
                color = TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun EmptyScheduleCard(
    hasIcsUrl: Boolean,
    isSyncing: Boolean,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSyncing, onClick = onAction)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                isSyncing -> {
                    CircularProgressIndicator(color = AmberGold, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.empty_syncing), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
                !hasIcsUrl -> {
                    Text(
                        stringResource(R.string.empty_no_url_title),
                        color = AmberGold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.empty_no_url_subtitle),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
                else -> {
                    Text(
                        stringResource(R.string.empty_no_shifts_title),
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.empty_no_shifts_subtitle),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
