package com.asa.alarm

import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AlarmEntry
import com.asa.alarm.data.AppState
import com.asa.alarm.data.Settings
import com.asa.alarm.data.SkipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmSchedulerTest {
    // 2026-12-28 is a Monday.
    private val mondayMorning: LocalDateTime = LocalDateTime.of(2026, 12, 28, 5, 0)

    private fun stateWith(vararg alarms: AlarmEntry, settings: Settings = Settings(), skips: List<SkipItem> = emptyList()) =
        AppState(alarms = alarms.toList(), settings = settings, skips = skips)

    @Test
    fun nextAlarmPicksEarliestToday() {
        val state = stateWith(
            AlarmEntry(day = 0, hour = 7, minute = 30),
            AlarmEntry(day = 0, hour = 6, minute = 30)
        )
        val next = AlarmScheduler.nextAlarm(state, mondayMorning)
        assertEquals(LocalDateTime.of(2026, 12, 28, 6, 30), next?.time)
    }

    @Test
    fun nextAlarmSkipsDisabledAndPast() {
        val state = stateWith(
            AlarmEntry(day = 0, hour = 4, minute = 0), // past
            AlarmEntry(day = 0, hour = 6, minute = 30, enabled = false),
            AlarmEntry(day = 1, hour = 6, minute = 30)
        )
        val next = AlarmScheduler.nextAlarm(state, mondayMorning)
        assertEquals(LocalDateTime.of(2026, 12, 29, 6, 30), next?.time)
    }

    @Test
    fun nextAlarmHonorsOneOffSkip() {
        val monday = LocalDate.of(2026, 12, 28)
        val state = stateWith(
            AlarmEntry(day = 0, hour = 6, minute = 30),
            skips = listOf(SkipItem(day = 0, epochDay = monday.toEpochDay()))
        )
        val next = AlarmScheduler.nextAlarm(state, mondayMorning)
        assertEquals(LocalDateTime.of(2027, 1, 4, 6, 30), next?.time)
    }

    @Test
    fun vacationPauseSkipsWholeRange() {
        val monday = LocalDate.of(2026, 12, 28)
        val settings = Settings(
            pauseFromEpochDay = monday.toEpochDay(),
            pauseUntilEpochDay = monday.plusDays(2).toEpochDay()
        )
        val daily = (0..6).map { AlarmEntry(day = it, hour = 7, minute = 0) }
        val state = stateWith(*daily.toTypedArray(), settings = settings)
        val next = AlarmScheduler.nextAlarm(state, mondayMorning)
        assertEquals(LocalDateTime.of(2026, 12, 31, 7, 0), next?.time)
        assertTrue(AlarmScheduler.isPausedOn(state, monday.plusDays(1)))
        assertTrue(AlarmScheduler.isPausedOn(state, monday.plusDays(2)))
    }

    @Test
    fun noAlarmsReturnsNull() {
        assertNull(AlarmScheduler.nextAlarm(AppState(), mondayMorning))
    }
}
