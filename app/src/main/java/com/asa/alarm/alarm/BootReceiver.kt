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
            AlarmScheduler.reschedule(context, state)
            state.oneOffs.filter { it.epochMillis > System.currentTimeMillis() }.forEach { o ->
                AlarmScheduler.scheduleOneOff(context, o.epochMillis, o.label)
            }
        }
    }
}
