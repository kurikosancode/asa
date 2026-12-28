package com.asa.alarm.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

val DAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
val DAY_FULL = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun newId(): String = UUID.randomUUID().toString()

fun timeText(hour: Int, minute: Int, use24h: Boolean = false): String {
    return if (use24h) {
        "%02d:%02d".format(hour, minute)
    } else {
        val h = ((hour + 11) % 12) + 1
        val suffix = if (hour < 12) "AM" else "PM"
        "%d:%02d %s".format(h, minute, suffix)
    }
}

fun nextDateForDay(day: Int, from: LocalDate): LocalDate {
    val current = from.dayOfWeek.value - 1
    val diff = ((day - current) + 7) % 7
    return from.plusDays(diff.toLong())
}

/** Consecutive days with at least one dismissal, ending today (or yesterday if today has none yet). */
fun wakeStreak(history: List<RingEvent>, today: LocalDate = LocalDate.now()): Int {
    val days = history.filter { it.kind == RingKind.DISMISSED }
        .map { java.time.Instant.ofEpochMilli(it.epochMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
        .toSet()
    var cursor = today
    if (cursor !in days) cursor = cursor.minusDays(1)
    var streak = 0
    while (cursor in days) {
        streak++
        cursor = cursor.minusDays(1)
    }
    return streak
}

@Serializable
data class AlarmEntry(
    val id: String = newId(),
    val day: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val label: String = "",
    val soundUri: String? = null
)

@Serializable
data class Profile(
    val id: String = newId(),
    val name: String,
    val entries: List<AlarmEntry> = emptyList()
)

@Serializable
data class SavedTime(
    val id: String = newId(),
    val label: String = "",
    val hour: Int,
    val minute: Int
)

@Serializable
enum class ChallengeType { PHRASE, MATH, HOLD, SHAKE, JAPANESE, WALKING, PHOTO }

@Serializable
data class OneOffAlarm(
    val id: String = newId(),
    val epochMillis: Long,
    val label: String = "Nap"
)

@Serializable
data class AnkiCard(val front: String, val back: String)

@Serializable
data class AnkiDeck(
    val id: String = newId(),
    val name: String = "",
    val frontField: Int = 0,
    val backField: Int = 1,
    val mode: String = "TYPE",
    val cards: List<AnkiCard> = emptyList()
)

@Serializable
data class Settings(
    val snoozeMinutes: Int = 5,
    val challenges: List<ChallengeType> = listOf(ChallengeType.PHRASE, ChallengeType.JAPANESE),
    val soundUri: String? = null,
    val rampVolume: Boolean = true,
    val vibrate: Boolean = true,
    val japaneseLevel: String = "N5",
    val japaneseQuestions: Int = 1,
    val wizardDone: Boolean = false,
    val use24h: Boolean = false,
    val dismissedMissedMillis: Long = 0,
    val japaneseUi: Boolean = false,
    val mercyRule: Boolean = true,
    val snoozePresets: List<Int> = listOf(5, 10, 15),
    val japaneseSource: String = "BUILTIN",
    val ankiDeckId: String? = null,
    val japaneseReverse: Boolean = false,
    val walkMeters: Int = 75,
    val strictMode: Boolean = false,
    val customPhrase: String = "",
    val photoRefBase64: String? = null,
    val pauseFromEpochDay: Long = 0,
    val pauseUntilEpochDay: Long = 0
)

@Serializable
data class Stats(
    val snoozes: Int = 0,
    val dismissals: Int = 0,
    val byChallenge: Map<String, Int> = emptyMap()
)

@Serializable
enum class RingKind { SCHEDULED, RING_STARTED, SOUND_FAILED, SNOOZED, DISMISSED, SERVICE_ENDED }

@Serializable
data class RingEvent(
    val id: String = newId(),
    val epochMillis: Long = System.currentTimeMillis(),
    val kind: RingKind,
    val entryId: String = "",
    val label: String = "",
    val snoozeCount: Int = 0,
    val scheduledAtMillis: Long = 0,
    val detail: String = ""
)

@Serializable
data class SkipItem(val day: Int, val epochDay: Long)

@Serializable
data class AppState(
    val alarms: List<AlarmEntry> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    val savedTimes: List<SavedTime> = emptyList(),
    val settings: Settings = Settings(),
    val skips: List<SkipItem> = emptyList(),
    val stats: Stats = Stats(),
    val history: List<RingEvent> = emptyList(),
    val oneOffs: List<OneOffAlarm> = emptyList(),
    val ankiDecks: List<AnkiDeck> = emptyList()
) {
    companion object {
        fun defaults(): AppState = AppState(
            alarms = listOf(
                AlarmEntry(day = 0, hour = 6, minute = 30),
                AlarmEntry(day = 1, hour = 6, minute = 30),
                AlarmEntry(day = 2, hour = 6, minute = 30),
                AlarmEntry(day = 3, hour = 6, minute = 30),
                AlarmEntry(day = 4, hour = 6, minute = 30)
            ),
            profiles = listOf(
                Profile(
                    name = "School",
                    entries = (0..4).map { AlarmEntry(day = it, hour = 6, minute = 30) }
                ),
                Profile(
                    name = "Vacation",
                    entries = (0..6).map { AlarmEntry(day = it, hour = 9, minute = 0) }
                ),
                Profile(
                    name = "Weekend",
                    entries = listOf(
                        AlarmEntry(day = 5, hour = 9, minute = 0),
                        AlarmEntry(day = 6, hour = 9, minute = 0)
                    )
                )
            ),
            savedTimes = listOf(
                SavedTime(label = "School", hour = 6, minute = 30),
                SavedTime(label = "Weekend", hour = 9, minute = 0),
                SavedTime(label = "Early", hour = 5, minute = 45)
            )
        )
    }
}
