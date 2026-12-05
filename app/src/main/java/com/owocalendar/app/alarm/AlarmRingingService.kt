package com.owocalendar.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.owocalendar.app.OwOCalendarApp
import com.owocalendar.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class RingingAlarmState(
    val shiftTitle: String,
    val location: String,
    val shiftStartEpochMillis: Long,
    val departureEpochMillis: Long,
    val zoneId: String
)

/**
 * Foreground service responsible for ringing the wake-up alarm with:
 * - AudioAttributes.USAGE_ALARM (bypasses silent mode, vibrate mode & DND just like Samsung Clock)
 * - Smooth progressive fade-in volume ramp
 * - Rhythmic USAGE_ALARM vibration
 * - Full-screen intent launching [AlarmActivity] above the lock screen
 * - Safe 15-minute auto-timeout to avoid infinite battery drain if unattended
 */
class AlarmRingingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var fadeInJob: Job? = null
    private var timeoutJob: Job? = null
    private var currentAlarm: RingingAlarmState? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SNOOZE -> {
                val alarm = currentAlarm
                val app = application as OwOCalendarApp
                val snoozeMin = app.storage.getSettings().snoozeMinutes
                if (alarm != null) {
                    app.alertScheduler.scheduleSnooze(
                        shiftTitle = alarm.shiftTitle,
                        location = alarm.location,
                        shiftStartEpochMillis = alarm.shiftStartEpochMillis,
                        departureEpochMillis = alarm.departureEpochMillis,
                        zoneId = alarm.zoneId,
                        snoozeMinutes = snoozeMin
                    )
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            ACTION_START_ALARM, null -> {
                val state = RingingAlarmState(
                    shiftTitle = intent?.getStringExtra(AlarmReceiver.EXTRA_SHIFT_TITLE)
                        .orEmpty().ifBlank { getString(R.string.default_shift_title) },
                    location = intent?.getStringExtra(AlarmReceiver.EXTRA_LOCATION).orEmpty(),
                    shiftStartEpochMillis = intent?.getLongExtra(AlarmReceiver.EXTRA_SHIFT_START, 0L) ?: 0L,
                    departureEpochMillis = intent?.getLongExtra(AlarmReceiver.EXTRA_DEPARTURE_MILLIS, 0L) ?: 0L,
                    zoneId = intent?.getStringExtra(AlarmReceiver.EXTRA_ZONE_ID).orEmpty().ifBlank { "Europe/Paris" }
                )
                startRinging(state)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startRinging(state: RingingAlarmState) {
        NotificationChannels.ensureCreated(this)
        currentAlarm = state
        _activeAlarm.value = state

        // 1. Start foreground IMMEDIATELY to satisfy Android 12-15 FGS startup timeout
        val notification = buildAlarmNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_RINGING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID_RINGING, notification)
        }

        // 2. Keep CPU awake for the duration of the alarm (auto-releases after 15 min max)
        acquireWakeLock()

        // 3. Also launch AlarmActivity directly when screen is already awake
        runCatching {
            startActivity(buildFullScreenActivityIntent(state))
        }

        // 4. Start alarm audio + vibration
        val settings = (application as OwOCalendarApp).storage.getSettings()
        startAlarmAudio(fadeInSeconds = settings.alarmFadeInSeconds)
        if (settings.vibrateOnAlarm) {
            startVibration()
        }

        // 5. Auto-stop safety timeout (15 minutes)
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(AUTO_TIMEOUT_MS)
            postMissedAlarmNotification(state)
            stopAlarmAndSelf()
        }
    }

    private fun buildAlarmNotification(state: RingingAlarmState): Notification {
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            501,
            buildFullScreenActivityIntent(state),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPendingIntent = PendingIntent.getService(
            this,
            502,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val settings = (application as OwOCalendarApp).storage.getSettings()
        val snoozePendingIntent = PendingIntent.getService(
            this,
            503,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val zone = runCatching { ZoneId.of(state.zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
        val shiftStr = if (state.shiftStartEpochMillis > 0L) {
            Instant.ofEpochMilli(state.shiftStartEpochMillis).atZone(zone).format(TIME_FMT)
        } else {
            ""
        }

        val subtitle = buildString {
            append(state.shiftTitle)
            if (shiftStr.isNotBlank()) append(" • $shiftStr")
            if (state.location.isNotBlank()) append(" • ${state.location}")
        }

        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(getString(R.string.notif_alarm_title))
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, getString(R.string.notif_alarm_action_dismiss), dismissPendingIntent)
            .addAction(0, getString(R.string.notif_alarm_action_snooze, settings.snoozeMinutes), snoozePendingIntent)
            .build()
    }

    private fun buildFullScreenActivityIntent(state: RingingAlarmState): Intent {
        return Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(AlarmReceiver.EXTRA_SHIFT_TITLE, state.shiftTitle)
            putExtra(AlarmReceiver.EXTRA_LOCATION, state.location)
            putExtra(AlarmReceiver.EXTRA_SHIFT_START, state.shiftStartEpochMillis)
            putExtra(AlarmReceiver.EXTRA_DEPARTURE_MILLIS, state.departureEpochMillis)
            putExtra(AlarmReceiver.EXTRA_ZONE_ID, state.zoneId)
        }
    }

    private fun startAlarmAudio(fadeInSeconds: Int) {
        stopAudio()
        val audioManager = getSystemService(AudioManager::class.java)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(audioAttrs)
            .setWillPauseWhenDucked(false)
            .build()
        audioFocusRequest = focusReq
        audioManager.requestAudioFocus(focusReq)

        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (alarmUri == null) {
            Log.w(TAG, "No system alarm URI available")
            return
        }

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(audioAttrs)
                setDataSource(this@AlarmRingingService, alarmUri)
                isLooping = true
                prepare()
                val startVol = if (fadeInSeconds > 0) 0.15f else 1.0f
                setVolume(startVol, startVol)
                start()
            }
            mediaPlayer = player

            if (fadeInSeconds > 0) {
                fadeInJob?.cancel()
                fadeInJob = scope.launch {
                    val steps = (fadeInSeconds * 4).coerceAtLeast(1)
                    for (step in 1..steps) {
                        delay(250L)
                        val vol = (0.15f + 0.85f * (step.toFloat() / steps.toFloat())).coerceIn(0.15f, 1.0f)
                        runCatching { player.setVolume(vol, vol) }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play alarm audio", e)
        }
    }

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = vib ?: return
        if (!vib.hasVibrator()) return

        val pattern = longArrayOf(0L, 600L, 350L, 600L, 900L)
        val effect = VibrationEffect.createWaveform(pattern, 0)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vib.vibrate(effect, attrs)
        } else {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vib.vibrate(effect, attrs)
        }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OwOCalendar:RingingService").apply {
            acquire(AUTO_TIMEOUT_MS + 60_000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
    }

    private fun stopAudio() {
        fadeInJob?.cancel()
        fadeInJob = null
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        audioFocusRequest?.let { req ->
            runCatching { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun postMissedAlarmNotification(state: RingingAlarmState) {
        val zone = runCatching { ZoneId.of(state.zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
        val shiftStr = if (state.shiftStartEpochMillis > 0L) {
            Instant.ofEpochMilli(state.shiftStartEpochMillis).atZone(zone).format(TIME_FMT)
        } else ""
        val notif = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_DEPARTURE)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(getString(R.string.notif_missed_alarm_title))
            .setContentText(getString(R.string.notif_missed_alarm_body, state.shiftTitle, shiftStr))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID_MISSED, notif)
    }

    private fun stopAlarmAndSelf() {
        timeoutJob?.cancel()
        stopAudio()
        stopVibration()
        releaseWakeLock()
        currentAlarm = null
        _activeAlarm.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        timeoutJob?.cancel()
        stopAudio()
        stopVibration()
        releaseWakeLock()
        _activeAlarm.value = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmRingingService"
        private const val NOTIFICATION_ID_RINGING = 9001
        private const val NOTIFICATION_ID_MISSED = 9002
        private const val AUTO_TIMEOUT_MS = 15 * 60_000L
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

        const val ACTION_START_ALARM = "com.owocalendar.app.ACTION_START_ALARM"
        const val ACTION_DISMISS = "com.owocalendar.app.ACTION_DISMISS_ALARM"
        const val ACTION_SNOOZE = "com.owocalendar.app.ACTION_SNOOZE_ALARM"

        private val _activeAlarm = MutableStateFlow<RingingAlarmState?>(null)
        val activeAlarm: StateFlow<RingingAlarmState?> = _activeAlarm.asStateFlow()
    }
}
