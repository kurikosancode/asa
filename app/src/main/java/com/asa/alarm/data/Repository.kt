package com.asa.alarm.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference

private val Context.dataStore by preferencesDataStore(name = "asa")

object RepoHolder {
    lateinit var repo: AlarmRepository
}

class AlarmRepository(context: Context) {
    private val appContext = context.applicationContext
    private val key = stringPreferencesKey("state")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Latest locally-written state whose DataStore emission hasn't been collected yet. */
    private val pendingLocal = AtomicReference<AppState?>(null)

    private val _state = MutableStateFlow(AppState.defaults())
    val state: StateFlow<AppState> = _state

    init {
        scope.launch {
            appContext.dataStore.data.collect { prefs ->
                val raw = prefs[key] ?: return@collect
                val decoded = runCatching { json.decodeFromString(AppState.serializer(), raw) }
                    .getOrNull() ?: return@collect
                val pending = pendingLocal.get()
                if (pending != null && decoded != pending) return@collect // stale emission; newer local write still queued
                if (decoded == pending) pendingLocal.set(null)
                _state.value = decoded
            }
        }
        scope.launch {
            appContext.dataStore.edit { prefs ->
                if (prefs[key] == null) {
                    prefs[key] = json.encodeToString(AppState.serializer(), AppState.defaults())
                }
            }
        }
    }

    /** Reads the persisted state directly from disk (usable before the flow loads, e.g. at boot). */
    suspend fun awaitLoaded(): AppState {
        val prefs = appContext.dataStore.data.first()
        val raw = prefs[key] ?: return AppState.defaults()
        return runCatching { json.decodeFromString(AppState.serializer(), raw) }
            .getOrDefault(AppState.defaults())
    }

    fun update(transform: (AppState) -> AppState) {
        val next = transform(_state.value)
        pendingLocal.set(next)
        _state.value = next
        val encoded = json.encodeToString(AppState.serializer(), next)
        scope.launch {
            appContext.dataStore.edit { it[key] = encoded }
        }
    }

    // ---- alarms ----
    fun setEnabled(id: String, enabled: Boolean) = update { s ->
        s.copy(alarms = s.alarms.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun updateAlarmTime(id: String, hour: Int, minute: Int) = update { s ->
        s.copy(alarms = s.alarms.map { if (it.id == id) it.copy(hour = hour, minute = minute) else it })
    }

    fun addAlarm(day: Int, hour: Int, minute: Int) = update { s ->
        s.copy(alarms = s.alarms + AlarmEntry(day = day, hour = hour, minute = minute))
    }

    fun deleteAlarm(id: String) = update { s ->
        s.copy(alarms = s.alarms.filterNot { it.id == id })
    }

    fun updateAlarmLabel(id: String, label: String) = update { s ->
        s.copy(alarms = s.alarms.map { if (it.id == id) it.copy(label = label) else it })
    }

    fun updateAlarmSound(id: String, soundUri: String?) = update { s ->
        s.copy(alarms = s.alarms.map { if (it.id == id) it.copy(soundUri = soundUri) else it })
    }

    // ---- one-off / nap alarms ----
    fun addOneOff(epochMillis: Long, label: String = "Nap"): OneOffAlarm {
        val created = OneOffAlarm(epochMillis = epochMillis, label = label)
        update { s -> s.copy(oneOffs = s.oneOffs + created) }
        return created
    }

    fun removeOneOff(id: String) = update { s ->
        s.copy(oneOffs = s.oneOffs.filterNot { it.id == id })
    }

    fun pruneOneOffs(nowMillis: Long) = update { s ->
        s.copy(oneOffs = s.oneOffs.filter { it.epochMillis >= nowMillis })
    }

    // ---- anki decks ----
    fun upsertAnkiDeck(deck: AnkiDeck) = update { s ->
        s.copy(
            ankiDecks = if (s.ankiDecks.any { it.id == deck.id }) {
                s.ankiDecks.map { if (it.id == deck.id) deck else it }
            } else {
                s.ankiDecks + deck
            }
        )
    }

    fun deleteAnkiDeck(id: String) = update { s ->
        s.copy(ankiDecks = s.ankiDecks.filterNot { it.id == id })
    }

    // ---- profiles ----
    fun applyProfile(profile: Profile) = update { s ->
        s.copy(
            alarms = profile.entries.map {
                AlarmEntry(
                    id = newId(), day = it.day, hour = it.hour, minute = it.minute,
                    enabled = it.enabled, label = it.label, soundUri = it.soundUri
                )
            }
        )
    }

    fun saveProfile(profile: Profile) = update { s ->
        s.copy(
            profiles = if (s.profiles.any { it.id == profile.id }) {
                s.profiles.map { if (it.id == profile.id) profile else it }
            } else {
                s.profiles + profile
            }
        )
    }

    fun deleteProfile(id: String) = update { s ->
        s.copy(profiles = s.profiles.filterNot { it.id == id })
    }

    // ---- saved times ----
    fun addSavedTime(hour: Int, minute: Int, label: String = "") = update { s ->
        s.copy(savedTimes = s.savedTimes + SavedTime(label = label, hour = hour, minute = minute))
    }

    fun deleteSavedTime(id: String) = update { s ->
        s.copy(savedTimes = s.savedTimes.filterNot { it.id == id })
    }

    // ---- settings ----
    fun updateSettings(transform: (Settings) -> Settings) = update { s ->
        s.copy(settings = transform(s.settings))
    }

    // ---- skip next ----
    fun addSkip(day: Int, epochDay: Long) = update { s ->
        s.copy(skips = s.skips.filterNot { it.day == day && it.epochDay == epochDay } + SkipItem(day, epochDay))
    }

    fun removeSkip(day: Int, epochDay: Long) = update { s ->
        s.copy(skips = s.skips.filterNot { it.day == day && it.epochDay == epochDay })
    }

    // ---- stats ----
    fun recordSnooze() = update { s ->
        s.copy(stats = s.stats.copy(snoozes = s.stats.snoozes + 1))
    }

    fun recordDismiss(type: ChallengeType) = update { s ->
        s.copy(
            stats = s.stats.copy(
                dismissals = s.stats.dismissals + 1,
                byChallenge = s.stats.byChallenge + (type.name to (s.stats.byChallenge[type.name] ?: 0) + 1)
            )
        )
    }

    fun resetStats() = update { s -> s.copy(stats = Stats()) }

    // ---- ring history ----
    fun recordEvent(event: RingEvent) = update { s ->
        s.copy(history = (listOf(event) + s.history).take(200))
    }

    fun clearHistory() = update { s -> s.copy(history = emptyList()) }

    // ---- backup ----
    fun exportJson(): String = json.encodeToString(AppState.serializer(), _state.value)

    fun importJson(raw: String): Boolean {
        val decoded = runCatching { json.decodeFromString(AppState.serializer(), raw) }.getOrNull() ?: return false
        pendingLocal.set(decoded)
        _state.value = decoded
        scope.launch {
            appContext.dataStore.edit { it[key] = json.encodeToString(AppState.serializer(), decoded) }
        }
        return true
    }
}
