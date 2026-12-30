package com.asa.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind


class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        val scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        val oneOffId = intent.getStringExtra(EXTRA_ONEOFF_ID)
        val isRetry = intent.getBooleanExtra(EXTRA_IS_RETRY, false)
        val isGuard = intent.getBooleanExtra(EXTRA_IS_GUARD, false)
        val scheduledElapsed = intent.getLongExtra(EXTRA_SCHEDULED_ELAPSED, 0L)

        // Ring logging happens once, in AlarmService.startAlarm().
        val service = Intent(context, AlarmService::class.java)
            .setAction(AlarmService.ACTION_START)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_LABEL, label)
            .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
            .putExtra(EXTRA_ONEOFF_ID, oneOffId)
            .putExtra(EXTRA_IS_RETRY, isRetry)
            .putExtra(EXTRA_IS_GUARD, isGuard)
            .putExtra(EXTRA_SCHEDULED_ELAPSED, scheduledElapsed)
        // Duplicate-delivery guard: on OEMs that defer alarms, main + backup +
        // guard can all arrive at once; only the first should ring/log. Check the
        // in-memory active ring first (history is written async and races).
        if (scheduledAt > 0) {
            val active = AlarmRingState.ringing.value
            if (active != null && active.scheduledAt == scheduledAt) return
            val nowWall = System.currentTimeMillis()
            val dup = RepoHolder.repo.state.value.history.any {
                it.kind == RingKind.RING_STARTED && it.scheduledAtMillis == scheduledAt &&
                    nowWall - it.epochMillis < 120_000L
            }
            if (dup) return
        }
        context.startForegroundService(service)
    }

    companion object {
        const val EXTRA_ID = "entry_id"
        const val EXTRA_LABEL = "entry_label"
        const val EXTRA_SNOOZE_COUNT = "snooze_count"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"
        const val EXTRA_ONEOFF_ID = "oneoff_id"
        const val EXTRA_IS_RETRY = "is_retry"
        const val EXTRA_IS_GUARD = "is_guard"
        const val EXTRA_SCHEDULED_ELAPSED = "scheduled_elapsed"

        fun intent(
            context: Context,
            id: String,
            label: String,
            snoozeCount: Int,
            scheduledAt: Long = 0L,
            oneOffId: String? = null,
            isRetry: Boolean = false,
            scheduledElapsed: Long = 0L,
            isGuard: Boolean = false
        ): Intent =
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
                .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
                .putExtra(EXTRA_ONEOFF_ID, oneOffId)
                .putExtra(EXTRA_IS_RETRY, isRetry)
                .putExtra(EXTRA_SCHEDULED_ELAPSED, scheduledElapsed)
                .putExtra(EXTRA_IS_GUARD, isGuard)
    }
}
