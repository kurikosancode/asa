package com.asa.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind
import kotlinx.coroutines.runBlocking

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        val scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        val oneOffId = intent.getStringExtra(EXTRA_ONEOFF_ID)
        val isRetry = intent.getBooleanExtra(EXTRA_IS_RETRY, false)

        if (!isRetry) {
            RepoHolder.repo.recordEvent(
                RingEvent(
                    kind = RingKind.RING_STARTED,
                    entryId = id,
                    label = label,
                    snoozeCount = snoozeCount,
                    scheduledAtMillis = scheduledAt,
                    detail = "Receiver fired (starting service)"
                )
            )
        }

        val service = Intent(context, AlarmService::class.java)
            .setAction(AlarmService.ACTION_START)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_LABEL, label)
            .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
            .putExtra(EXTRA_ONEOFF_ID, oneOffId)
            .putExtra(EXTRA_IS_RETRY, isRetry)
        context.startForegroundService(service)
    }

    companion object {
        const val EXTRA_ID = "entry_id"
        const val EXTRA_LABEL = "entry_label"
        const val EXTRA_SNOOZE_COUNT = "snooze_count"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"
        const val EXTRA_ONEOFF_ID = "oneoff_id"
        const val EXTRA_IS_RETRY = "is_retry"

        fun intent(
            context: Context,
            id: String,
            label: String,
            snoozeCount: Int,
            scheduledAt: Long = 0L,
            oneOffId: String? = null,
            isRetry: Boolean = false
        ): Intent =
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
                .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
                .putExtra(EXTRA_ONEOFF_ID, oneOffId)
                .putExtra(EXTRA_IS_RETRY, isRetry)
    }
}
