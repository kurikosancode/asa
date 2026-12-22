package com.asa.alarm.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.asa.alarm.MainActivity
import com.asa.alarm.R
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AppState
import com.asa.alarm.data.DAY_SHORT
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.timeText
import kotlinx.coroutines.runBlocking

class AsaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val state = runBlocking { RepoHolder.repo.awaitLoaded() }
        appWidgetIds.forEach { update(context, appWidgetManager, it, state) }
    }

    companion object {
        private val ROW_IDS = intArrayOf(
            R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3,
            R.id.widget_row_4, R.id.widget_row_5, R.id.widget_row_6
        )
        private val DAY_IDS = intArrayOf(
            R.id.widget_day_0, R.id.widget_day_1, R.id.widget_day_2, R.id.widget_day_3,
            R.id.widget_day_4, R.id.widget_day_5, R.id.widget_day_6
        )
        private val TIME_IDS = intArrayOf(
            R.id.widget_time_0, R.id.widget_time_1, R.id.widget_time_2, R.id.widget_time_3,
            R.id.widget_time_4, R.id.widget_time_5, R.id.widget_time_6
        )

        fun updateAll(context: Context, state: AppState) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AsaWidgetProvider::class.java))
            ids.forEach { update(context, manager, it, state) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int, state: AppState) {
            val views = RemoteViews(context.packageName, R.layout.widget_asa)
            val next = AlarmScheduler.nextEffective(state)
            views.setTextViewText(
                R.id.widget_next,
                if (next == null) "No alarm set"
                else "Next: ${timeText(next.entry.hour, next.entry.minute, state.settings.use24h)} · ${DAY_SHORT[next.entry.day]}"
            )
            for (day in 0..6) {
                val alarms = state.alarms.filter { it.day == day }.sortedBy { it.hour * 60 + it.minute }
                views.setTextViewText(DAY_IDS[day], DAY_SHORT[day])
                views.setTextViewText(
                    TIME_IDS[day],
                    if (alarms.isEmpty()) "Off" else alarms.joinToString(" · ") { timeText(it.hour, it.minute, state.settings.use24h) }
                )
                val pi = PendingIntent.getActivity(
                    context, 100 + day,
                    Intent(context, MainActivity::class.java)
                        .putExtra("edit_day", day)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(ROW_IDS[day], pi)
            }
            manager.updateAppWidget(id, views)
        }
    }
}
