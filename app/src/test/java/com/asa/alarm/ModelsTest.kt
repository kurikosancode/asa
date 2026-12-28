package com.asa.alarm

import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind
import com.asa.alarm.data.timeText
import com.asa.alarm.data.wakeStreak
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ModelsTest {

    @Test
    fun timeTextFormats12h() {
        assertEquals("12:00 AM", timeText(0, 0))
        assertEquals("12:00 PM", timeText(12, 0))
        assertEquals("1:05 PM", timeText(13, 5))
        assertEquals("11:59 PM", timeText(23, 59))
    }

    @Test
    fun timeTextFormats24h() {
        assertEquals("00:00", timeText(0, 0, use24h = true))
        assertEquals("13:05", timeText(13, 5, use24h = true))
    }

    private fun dismissedOn(date: LocalDate): RingEvent =
        RingEvent(
            epochMillis = date.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            kind = RingKind.DISMISSED
        )

    @Test
    fun streakCountsConsecutiveDays() {
        val today = LocalDate.now()
        val history = listOf(
            dismissedOn(today),
            dismissedOn(today.minusDays(1)),
            dismissedOn(today.minusDays(2)),
            dismissedOn(today.minusDays(4)) // gap breaks the run
        )
        assertEquals(3, wakeStreak(history, today))
    }

    @Test
    fun streakSurvivesMissingToday() {
        val today = LocalDate.now()
        val history = listOf(dismissedOn(today.minusDays(1)), dismissedOn(today.minusDays(2)))
        assertEquals(2, wakeStreak(history, today))
    }

    @Test
    fun streakZeroWithoutDismissals() {
        val today = LocalDate.now()
        val snoozedOnly = RingEvent(
            epochMillis = today.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            kind = RingKind.SNOOZED
        )
        assertEquals(0, wakeStreak(listOf(snoozedOnly), today))
        assertEquals(0, wakeStreak(emptyList(), today))
    }

    @Test
    fun nextDateForDayWrapsWeek() {
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(monday, com.asa.alarm.data.nextDateForDay(0, monday))
        assertEquals(monday.plusDays(6), com.asa.alarm.data.nextDateForDay(6, monday))
        @Suppress("UNUSED_EXPRESSION")
        LocalDateTime.now() // keep java.time import anchored for readers
    }
}
