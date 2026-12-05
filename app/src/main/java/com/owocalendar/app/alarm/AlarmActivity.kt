package com.owocalendar.app.alarm

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.owocalendar.app.OwOCalendarApp
import com.owocalendar.app.R
import com.owocalendar.app.ui.theme.AmberGold
import com.owocalendar.app.ui.theme.DarkBg
import com.owocalendar.app.ui.theme.DarkSurface
import com.owocalendar.app.ui.theme.OwOCalendarTheme
import com.owocalendar.app.ui.theme.TextMuted
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Full-screen wake-up alarm Activity displayed directly over the Samsung S22 Ultra lock screen.
 * Features a slide-to-dismiss control to prevent accidental sleepy dismissal, plus a Snooze button.
 */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val keyguardManager = getSystemService(KeyguardManager::class.java)
        keyguardManager.requestDismissKeyguard(this, null)

        val fallbackTitle = intent.getStringExtra(AlarmReceiver.EXTRA_SHIFT_TITLE)
            .orEmpty().ifBlank { getString(R.string.default_shift_title) }
        val fallbackLocation = intent.getStringExtra(AlarmReceiver.EXTRA_LOCATION).orEmpty()
        val fallbackShiftStart = intent.getLongExtra(AlarmReceiver.EXTRA_SHIFT_START, 0L)
        val fallbackDeparture = intent.getLongExtra(AlarmReceiver.EXTRA_DEPARTURE_MILLIS, 0L)
        val fallbackZone = intent.getStringExtra(AlarmReceiver.EXTRA_ZONE_ID).orEmpty().ifBlank { "Europe/Paris" }
        val snoozeMinutes = (application as OwOCalendarApp).storage.getSettings().snoozeMinutes

        setContent {
            OwOCalendarTheme {
                val activeAlarm by AlarmRingingService.activeAlarm.collectAsState()
                var hadActiveAlarm by remember { mutableStateOf(false) }

                LaunchedEffect(activeAlarm) {
                    if (activeAlarm != null) {
                        hadActiveAlarm = true
                    } else if (hadActiveAlarm) {
                        finish()
                    }
                }

                val state = activeAlarm ?: RingingAlarmState(
                    shiftTitle = fallbackTitle,
                    location = fallbackLocation,
                    shiftStartEpochMillis = fallbackShiftStart,
                    departureEpochMillis = fallbackDeparture,
                    zoneId = fallbackZone
                )

                AlarmRingingScreen(
                    state = state,
                    snoozeMinutes = snoozeMinutes,
                    onDismiss = { sendServiceAction(AlarmRingingService.ACTION_DISMISS) },
                    onSnooze = { sendServiceAction(AlarmRingingService.ACTION_SNOOZE) }
                )
            }
        }
    }

    private fun sendServiceAction(actionName: String) {
        val intent = Intent(this, AlarmRingingService::class.java).apply {
            action = actionName
        }
        startService(intent)
        finish()
    }
}

@Composable
private fun AlarmRingingScreen(
    state: RingingAlarmState,
    snoozeMinutes: Int,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit
) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    var currentTime by remember { mutableStateOf(LocalTime.now().format(timeFmt)) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalTime.now().format(timeFmt)
            delay(5_000L)
        }
    }

    val zone = remember(state.zoneId) {
        runCatching { ZoneId.of(state.zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
    }
    val shiftTimeStr = remember(state.shiftStartEpochMillis, zone) {
        if (state.shiftStartEpochMillis > 0L) {
            Instant.ofEpochMilli(state.shiftStartEpochMillis).atZone(zone).format(timeFmt)
        } else ""
    }
    val departureTimeStr = remember(state.departureEpochMillis, zone) {
        if (state.departureEpochMillis > 0L) {
            Instant.ofEpochMilli(state.departureEpochMillis).atZone(zone).format(timeFmt)
        } else ""
    }

    val pulse = rememberInfiniteTransition(label = "alarm_pulse")
    val iconScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A140B),
                        DarkBg,
                        Color(0xFF0A0D12)
                    )
                )
            )
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top shift info
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = AmberGold.copy(alpha = 0.16f),
                    modifier = Modifier
                        .size(76.dp)
                        .scale(iconScale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.alarm_screen_header),
                    color = AmberGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = currentTime,
                    color = Color.White,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-2).sp
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DarkSurface.copy(alpha = 0.9f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (shiftTimeStr.isNotBlank()) {
                                "${state.shiftTitle} • $shiftTimeStr"
                            } else {
                                state.shiftTitle
                            },
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        if (state.location.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = state.location,
                                color = TextMuted,
                                fontSize = 14.sp
                            )
                        }
                        if (departureTimeStr.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.alarm_screen_departure, departureTimeStr),
                                color = AmberGold,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Bottom controls: Snooze + Slide to Dismiss
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OutlinedButton(
                    onClick = onSnooze,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Snooze,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.alarm_screen_snooze_btn, snoozeMinutes),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(28.dp))

                SlideToDismissControl(onDismiss = onDismiss)
            }
        }
    }
}

@Composable
private fun SlideToDismissControl(onDismiss: () -> Unit) {
    val thumbSize = 64.dp
    val trackHeight = 76.dp
    val padding = 6.dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(RoundedCornerShape(38.dp))
            .background(Color(0xFF1F2937))
            .padding(padding),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxOffsetPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(1f) }
        var offsetPx by remember { mutableFloatStateOf(0f) }
        val progress = (offsetPx / maxOffsetPx).coerceIn(0f, 1f)

        Text(
            text = stringResource(R.string.alarm_screen_slide_dismiss),
            color = Color.White.copy(alpha = (1f - progress * 1.4f).coerceIn(0f, 0.85f)),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(1f - progress),
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(AmberGold)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        offsetPx = (offsetPx + delta).coerceIn(0f, maxOffsetPx)
                    },
                    onDragStopped = {
                        if (offsetPx >= maxOffsetPx * 0.78f) {
                            onDismiss()
                        } else {
                            offsetPx = 0f
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = stringResource(R.string.alarm_screen_dismiss_cd),
                tint = Color(0xFF121212),
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
