package com.asa.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        val scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        val service = Intent(context, AlarmService::class.java)
            .setAction(AlarmService.ACTION_START)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_LABEL, label)
            .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
        context.startForegroundService(service)
    }

    companion object {
        const val EXTRA_ID = "entry_id"
        const val EXTRA_LABEL = "entry_label"
        const val EXTRA_SNOOZE_COUNT = "snooze_count"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"

        fun intent(context: Context, id: String, label: String, snoozeCount: Int, scheduledAt: Long = 0L): Intent =
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
                .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
    }
}
