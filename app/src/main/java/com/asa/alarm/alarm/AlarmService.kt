package com.asa.alarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind
import com.asa.alarm.ui.AlarmActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var rampJob: Job? = null
    private var entryId: String = ""
    private var label: String = ""
    private var snoozeCount: Int = 0
    private var endingExpected = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var oneOffId: String? = null
    private var ringingStartedAt: Long = 0L
    private var dismissedSuccessfully: Boolean = false
    private var activeScheduledAt: Long = 0L
    private var activeEntryId: String = ""
    @Volatile private var ringStartInFlight: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SNOOZE -> {
                endingExpected = true
                val id = intent.getStringExtra(AlarmReceiver.EXTRA_ID).orEmpty().ifEmpty { entryId }
                val lbl = intent.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty().ifEmpty { label }
                val count = intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount + 1)
                val overrideMinutes = intent.getIntExtra(EXTRA_SNOOZE_OVERRIDE, -1)
                val state = runBlocking { RepoHolder.repo.awaitLoaded() }
                val minutes = if (overrideMinutes > 0) overrideMinutes else state.settings.snoozeMinutes
                RepoHolder.repo.recordSnooze()
                RepoHolder.repo.recordEvent(
                    RingEvent(
                        kind = RingKind.SNOOZED,
                        entryId = id,
                        label = lbl,
                        snoozeCount = count,
                        detail = "Snoozed for $minutes min"
                    )
                )
                AlarmScheduler.scheduleSnooze(this, id, lbl, minutes, count, oneOffId)
                stopSelf()
            }
            ACTION_STOP -> {
                endingExpected = true
                dismissedSuccessfully = true
                val type = intent.getStringExtra(EXTRA_CHALLENGE_TYPE).orEmpty()
                RepoHolder.repo.recordEvent(
                    RingEvent(
                        kind = RingKind.DISMISSED,
                        entryId = entryId,
                        label = label,
                        snoozeCount = snoozeCount,
                        detail = when {
                            type.isBlank() -> "Dismissed"
                            type == "Emergency stop" -> "Stopped from app (emergency stop)"
                            else -> "Solved: $type"
                        }
                    )
                )
                stopSelf()
            }
            else -> {
                if (intent == null) {
                    // Restarted by system after being killed: re-ring with saved IDs if still active.
                    if (entryId.isNotBlank() && !endingExpected) {
                        val now = System.currentTimeMillis()
                        val late = if (ringingStartedAt > 0) (now - ringingStartedAt) / 1000 else 0
                        RepoHolder.repo.recordEvent(
                            RingEvent(
                                kind = RingKind.RING_STARTED, entryId = entryId, label = label,
                                snoozeCount = snoozeCount,
                                detail = "Service restarted by system (was killed ${late}s ago) — resuming ring"
                            )
                        )
                        // Re-start playback with default handling; full re-init via startAlarm with synthetic intent.
                        val synthetic = Intent(this, AlarmService::class.java)
                            .setAction(ACTION_START)
                            .putExtra(AlarmReceiver.EXTRA_ID, entryId)
                            .putExtra(AlarmReceiver.EXTRA_LABEL, label)
                            .putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount)
                            .putExtra(AlarmReceiver.EXTRA_ONEOFF_ID, oneOffId)
                        startAlarm(synthetic)
                    }
                } else {
                    startAlarm(intent)
                }
            }
        }
        return START_STICKY
    }

    private fun startAlarm(intent: Intent?) {
        endingExpected = false
        ringingStartedAt = System.currentTimeMillis()
        // Single-ring guarantee: late main+backup+guard deliveries all land within
        // milliseconds; only the first starts a new ring, the rest are refreshed
        // into the same ongoing ring (no new challenge, no double log).
        val incomingScheduledAt = intent?.getLongExtra(AlarmReceiver.EXTRA_SCHEDULED_AT, 0L) ?: 0L
        val incomingId = intent?.getStringExtra(AlarmReceiver.EXTRA_ID).orEmpty()
        val isDuplicateRing = activeScheduledAt > 0L && incomingScheduledAt == activeScheduledAt && incomingId == activeEntryId
        if (isDuplicateRing) {
            AlarmRingState.set(RingingInfo(label = label, snoozeCount = snoozeCount, entryId = entryId, oneOffId = oneOffId))
            return
        }
        // Claim the ring synchronously, before any async work, so a second
        // delivery arriving during startup is deduped instead of racing.
        ringStartInFlight = true
        activeScheduledAt = incomingScheduledAt
        activeEntryId = incomingId
        entryId = intent?.getStringExtra(AlarmReceiver.EXTRA_ID).orEmpty()
        label = intent?.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty()
        snoozeCount = intent?.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, 0) ?: 0
        val scheduledAt = intent?.getLongExtra(AlarmReceiver.EXTRA_SCHEDULED_AT, 0L) ?: 0L
        val scheduledElapsed = intent?.getLongExtra(AlarmReceiver.EXTRA_SCHEDULED_ELAPSED, 0L) ?: 0L
        oneOffId = intent?.getStringExtra(AlarmReceiver.EXTRA_ONEOFF_ID)

        val state = runBlocking { RepoHolder.repo.awaitLoaded() }
        createChannel()

        val fullScreen = PendingIntent.getActivity(
            this, 10,
            AlarmActivity.intent(this, entryId, label, snoozeCount),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snooze = PendingIntent.getService(
            this, 11,
            Intent(this, AlarmService::class.java)
                .setAction(ACTION_SNOOZE)
                .putExtra(AlarmReceiver.EXTRA_ID, entryId)
                .putExtra(AlarmReceiver.EXTRA_LABEL, label)
                .putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount + 1),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 12,
            Intent(this, AlarmService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_CHALLENGE_TYPE, "Emergency stop"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (label.isNotBlank()) label else "Alarm")
            .setContentText(if (snoozeCount > 0) "Snoozed $snoozeCount time(s)" else "Wake up!")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .setOngoing(true)
        if (!state.settings.strictMode) builder.addAction(0, "Snooze", snooze)
        val notification = builder.addAction(0, "Stop", stop).build()

        startForeground(NOTIFICATION_ID, notification)
        acquireWakeLock()
        AlarmRingState.set(RingingInfo(label = label, snoozeCount = snoozeCount, entryId = entryId, oneOffId = oneOffId, scheduledAt = scheduledAt))
        val lateDetail = if (scheduledAt > 0L) {
            val wallLate = (System.currentTimeMillis() - scheduledAt) / 1000
            val elapsedLate = if (scheduledElapsed > 0)
                (android.os.SystemClock.elapsedRealtime() - scheduledElapsed) / 1000 else -1
            when {
                wallLate <= 2 -> "Fired on time"
                // Wall clock jumped (network time/USB correction) but elapsed time was on schedule.
                elapsedLate in 0..60 && wallLate > 60 -> "Fired on time (clock corrected ${wallLate - elapsedLate}s)"
                else -> "Fired ${wallLate}s late (elapsed ${elapsedLate}s)"
            }
        } else "Fired"
        RepoHolder.repo.recordEvent(
            RingEvent(
                kind = RingKind.RING_STARTED,
                entryId = entryId,
                label = label,
                snoozeCount = snoozeCount,
                scheduledAtMillis = scheduledAt,
                detail = lateDetail
            )
        )
        val resolvedSound = AlarmScheduler.resolveSoundUri(state, entryId)
        playSound(resolvedSound, state.settings.rampVolume)
        if (state.settings.vibrate) startVibration()
        ringStartInFlight = false
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun playSound(soundUri: String?, ramp: Boolean) {
        val primary: Uri = soundUri?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        if (!tryPlay(primary, ramp) && soundUri != null) {
            val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            if (fallback != null) tryPlay(fallback, ramp)
        }
        if (ramp && player != null) {
            rampJob = CoroutineScope(Dispatchers.Main).launch {
                var v = 0.2f
                while (v < 1f) {
                    delay(1500)
                    v = (v + 0.12f).coerceAtMost(1f)
                    player?.setVolume(v, v)
                }
            }
        }
    }

    private fun tryPlay(uri: Uri, ramp: Boolean): Boolean {
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                setVolume(if (ramp) 0.2f else 1f, if (ramp) 0.2f else 1f)
                start()
            }
            true
        } catch (e: Exception) {
            RepoHolder.repo.recordEvent(
                RingEvent(
                    kind = RingKind.SOUND_FAILED,
                    entryId = entryId,
                    label = label,
                    snoozeCount = snoozeCount,
                    detail = "Sound failed to play: ${e.message ?: e.javaClass.simpleName}"
                )
            )
            player = null
            false
        }
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "asa:alarm")?.apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
    }

    override fun onDestroy() {
        val wasRinging = entryId.isNotBlank() && ringingStartedAt > 0L
        AlarmRingState.clear()
        releaseWakeLock()
        if (!endingExpected && entryId.isNotBlank()) {
            RepoHolder.repo.recordEvent(
                RingEvent(
                    kind = RingKind.SERVICE_ENDED,
                    entryId = entryId,
                    label = label,
                    snoozeCount = snoozeCount,
                    detail = "Ringing stopped without snooze/dismiss (service killed or crashed)"
                )
            )
            if (wasRinging) {
                AlarmScheduler.scheduleWatchdogRetry(this, entryId, label, snoozeCount, oneOffId)
            }
        }
        if (oneOffId != null && dismissedSuccessfully) {
            RepoHolder.repo.removeOneOff(oneOffId!!)
        }
        rampJob?.cancel()
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        activeScheduledAt = 0L
        activeEntryId = ""
        ringStartInFlight = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        AlarmScheduler.reschedule(applicationContext, RepoHolder.repo.state.value)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "alarm_channel"
        const val NOTIFICATION_ID = 1
        const val ACTION_START = "com.asa.alarm.START"
        const val ACTION_SNOOZE = "com.asa.alarm.SNOOZE"
        const val ACTION_STOP = "com.asa.alarm.STOP"
        const val EXTRA_CHALLENGE_TYPE = "challenge_type"
        const val EXTRA_SNOOZE_OVERRIDE = "snooze_override"
    }
}
