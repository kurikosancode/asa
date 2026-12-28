package com.asa.alarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.asa.alarm.MainActivity
import com.asa.alarm.data.AlarmEntry
import com.asa.alarm.data.AppState
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind
import com.asa.alarm.data.timeText
import com.asa.alarm.widget.AsaWidgetProvider
import java.time.Instant
import kotlin.math.abs
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {

    data class NextAlarm(val entry: AlarmEntry, val time: LocalDateTime, val oneOffId: String? = null)

    fun nextOneOff(state: AppState, nowMillis: Long = System.currentTimeMillis()): com.asa.alarm.data.OneOffAlarm? =
        state.oneOffs.filter { it.epochMillis > nowMillis }.minByOrNull { it.epochMillis }

    fun nextEffective(state: AppState, now: LocalDateTime = LocalDateTime.now()): NextAlarm? {
        val weekly = nextAlarm(state, now)
        val oneOff = nextOneOff(state, System.currentTimeMillis())
        if (oneOff == null) return weekly
        val oneOffTime = Instant.ofEpochMilli(oneOff.epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val synthetic = NextAlarm(
            AlarmEntry(id = oneOff.id, day = oneOffTime.dayOfWeek.value - 1, hour = oneOffTime.hour, minute = oneOffTime.minute, label = oneOff.label),
            oneOffTime,
            oneOffId = oneOff.id
        )
        return if (weekly == null || oneOffTime.isBefore(weekly.time)) synthetic else weekly
    }

    fun resolveSoundUri(state: AppState, entryId: String): String? {
        val entry = state.alarms.firstOrNull { it.id == entryId }
        return entry?.soundUri ?: state.settings.soundUri
    }

    data class MissedAlarm(val entryLabel: String, val scheduledMillis: Long)

    fun missedYesterday(state: AppState, nowMillis: Long = System.currentTimeMillis()): MissedAlarm? {
        val now = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val history = state.history
        for (offset in 1..3) {
            val date = now.toLocalDate().minusDays(offset.toLong())
            if (state.skips.any { it.epochDay == date.toEpochDay() }) continue
            if (isPausedOn(state, date)) continue
            val day = date.dayOfWeek.value - 1
            state.alarms.filter { it.day == day && it.enabled }.forEach { alarm ->
                val dueMillis = millis(date.atTime(alarm.hour, alarm.minute))
                if (dueMillis >= nowMillis) return@forEach
                val rang = history.any { it.kind == RingKind.RING_STARTED && abs(it.epochMillis - dueMillis) < 120_000 }
                if (!rang) {
                    return MissedAlarm(alarm.label.ifBlank { "Alarm" }, dueMillis)
                }
            }
        }
        return null
    }

    /** True when alarms are paused (vacation) on [date]. Ranges are epoch days, inclusive both ends. */
    fun isPausedOn(state: AppState, date: LocalDate): Boolean {
        val from = state.settings.pauseFromEpochDay
        val until = state.settings.pauseUntilEpochDay
        return from > 0 && until >= from && date.toEpochDay() in from..until
    }

    fun nextAlarm(state: AppState, now: LocalDateTime = LocalDateTime.now()): NextAlarm? {
        for (offset in 0..62) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val day = date.dayOfWeek.value - 1
            if (state.skips.any { it.day == day && it.epochDay == date.toEpochDay() }) continue
            if (isPausedOn(state, date)) continue
            val candidates = state.alarms
                .filter { it.day == day && it.enabled }
                .map { NextAlarm(it, date.atTime(it.hour, it.minute)) }
                .filter { it.time.isAfter(now) }
            if (candidates.isNotEmpty()) return candidates.minBy { it.time }
        }
        return null
    }

    private fun millis(time: LocalDateTime): Long =
        time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun showIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            flags()
        )

    fun reschedule(context: Context, state: AppState) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        pruneSkips(state)
        AsaWidgetProvider.updateAll(context, state)

        val next = nextEffective(state)
        val targetMillis = next?.let { millis(it.time) } ?: 0L
        logScheduled(state, next, targetMillis)
        scheduleNightlyCheck(context)
        val trigger = if (next == null) {
            PendingIntent.getBroadcast(context, 1, AlarmReceiver.intent(context, "", "", 0), flags())
        } else {
            PendingIntent.getBroadcast(
                context, 1,
                AlarmReceiver.intent(context, next.entry.id, next.entry.label, 0, targetMillis, next.oneOffId),
                flags()
            )
        }

        if (next == null) {
            am.cancel(trigger)
            return
        }
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(targetMillis, showIntent(context)), trigger)
        } catch (_: SecurityException) {
            // Exact-alarm permission missing; user can grant it in Settings.
        }
    }

    fun scheduleTest(context: Context, minutes: Int = 1) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val time = LocalDateTime.now().plusMinutes(minutes.toLong())
        val trigger = PendingIntent.getBroadcast(
            context, 3,
            AlarmReceiver.intent(context, "test", "Test alarm", 0, millis(time)),
            flags()
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis(time), showIntent(context)), trigger)
        } catch (_: SecurityException) {
        }
    }

    fun scheduleSnooze(context: Context, entryId: String, label: String, snoozeMinutes: Int, snoozeCount: Int, oneOffId: String? = null) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val time = LocalDateTime.now().plusMinutes(snoozeMinutes.toLong())
        val trigger = PendingIntent.getBroadcast(
            context, 2,
            AlarmReceiver.intent(context, entryId, label, snoozeCount, millis(time), oneOffId),
            flags()
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis(time), showIntent(context)), trigger)
        } catch (_: SecurityException) {
        }
    }

    fun scheduleWatchdogRetry(context: Context, entryId: String, label: String, snoozeCount: Int, oneOffId: String? = null, delaySeconds: Int = 15) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val time = LocalDateTime.now().plusSeconds(delaySeconds.toLong())
        val trigger = PendingIntent.getBroadcast(
            context, 4,
            AlarmReceiver.intent(context, entryId, label, snoozeCount, millis(time), oneOffId, isRetry = true),
            flags()
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis(time), showIntent(context)), trigger)
        } catch (_: SecurityException) {
        }
    }

    /** Daily 3am self-check: re-arms the next alarm in case anything cleared it, and posts the Sunday summary. */
    fun scheduleNightlyCheck(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(3, 0)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val trigger = PendingIntent.getBroadcast(
            context, 6,
            Intent(context, BootReceiver::class.java).setAction(BootReceiver.ACTION_NIGHTLY_CHECK),
            flags()
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis(target), showIntent(context)), trigger)
        } catch (_: SecurityException) {
        }
    }

    private fun logScheduled(state: AppState, next: NextAlarm?, targetMillis: Long) {
        val entryId = next?.entry?.id ?: ""
        val first = state.history.firstOrNull()
        if (first != null && first.kind == RingKind.SCHEDULED &&
            first.entryId == entryId && first.scheduledAtMillis == targetMillis
        ) return
        RepoHolder.repo.recordEvent(
            RingEvent(
                kind = RingKind.SCHEDULED,
                entryId = entryId,
                label = next?.entry?.label.orEmpty(),
                scheduledAtMillis = targetMillis,
                detail = if (next == null) "No upcoming alarm" else "Scheduled"
            )
        )
    }

    private fun pruneSkips(state: AppState) {
        val today = LocalDate.now().toEpochDay()
        if (state.skips.any { it.epochDay < today }) {
            RepoHolder.repo.update { s -> s.copy(skips = s.skips.filterNot { it.epochDay < today }) }
        }
    }
}
