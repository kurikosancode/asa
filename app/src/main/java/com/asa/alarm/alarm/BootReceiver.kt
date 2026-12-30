package com.asa.alarm.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.asa.alarm.MainActivity
import com.asa.alarm.data.AppState
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.RingKind
import com.asa.alarm.data.wakeStreak
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_PREWAKE) {
            // Hold the CPU awake across the alarm window so it can't defer.
            runCatching {
                val pm = context.getSystemService(PowerManager::class.java)
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "asa:prewake")?.acquire(5 * 60 * 1000L)
            }
            return
        }
        val isNightly = intent.action == ACTION_NIGHTLY_CHECK
        if (isNightly ||
            intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            val state = runBlocking { RepoHolder.repo.awaitLoaded() }
            // reschedule() arms the next effective alarm (weekly or earliest one-off);
            // later one-offs get armed when the current one fires/is dismissed.
            AlarmScheduler.reschedule(context, state)
            if (isNightly) maybePostSundaySummary(context, state)
        }
    }

    private fun maybePostSundaySummary(context: Context, state: AppState) {
        if (LocalDate.now().dayOfWeek != DayOfWeek.SUNDAY) return
        val cutoff = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        val dismissed = state.history.count { it.kind == RingKind.DISMISSED && it.epochMillis >= cutoff }
        val snoozed = state.history.count { it.kind == RingKind.SNOOZED && it.epochMillis >= cutoff }
        val streak = wakeStreak(state.history)

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(SUMMARY_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(SUMMARY_CHANNEL, "Weekly summary", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            context, 43,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SUMMARY_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Your wake week")
            .setContentText("Dismissed $dismissed · Snoozed $snoozed · Streak $streak day(s)")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(42, notification) }
    }

    companion object {
        const val ACTION_NIGHTLY_CHECK = "com.asa.alarm.NIGHTLY_CHECK"
        const val ACTION_PREWAKE = "com.asa.alarm.PREWAKE"
        private const val SUMMARY_CHANNEL = "summary_channel"
    }
}
