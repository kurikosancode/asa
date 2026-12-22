package com.asa.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.asa.alarm.data.RepoHolder
import kotlinx.coroutines.runBlocking

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            val state = runBlocking { RepoHolder.repo.awaitLoaded() }
            // reschedule() arms the next effective alarm (weekly or earliest one-off);
            // later one-offs get armed when the current one fires/is dismissed.
            AlarmScheduler.reschedule(context, state)
        }
    }
}
