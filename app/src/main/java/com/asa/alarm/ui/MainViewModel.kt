package com.asa.alarm.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AppState
import com.asa.alarm.data.Profile
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.Settings
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = RepoHolder.repo
    val state: StateFlow<AppState> = repo.state

    private fun reschedule() {
        AlarmScheduler.reschedule(getApplication(), repo.state.value)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        repo.setEnabled(id, enabled)
        reschedule()
    }

    fun updateAlarmTime(id: String, hour: Int, minute: Int) {
        repo.updateAlarmTime(id, hour, minute)
        reschedule()
    }

    fun addAlarm(day: Int, hour: Int, minute: Int) {
        repo.addAlarm(day, hour, minute)
        reschedule()
    }

    fun deleteAlarm(id: String) {
        repo.deleteAlarm(id)
        reschedule()
    }

    fun updateAlarmLabel(id: String, label: String) = repo.updateAlarmLabel(id, label)

    fun updateAlarmSound(id: String, soundUri: String?) = repo.updateAlarmSound(id, soundUri)

    fun addOneOff(epochMillis: Long, label: String = "Nap") {
        repo.addOneOff(epochMillis, label)
        reschedule() // arms nextEffective, which includes this one-off if it's next
    }

    fun cancelOneOff(id: String) {
        repo.removeOneOff(id)
        reschedule()
    }

    fun pruneOneOffs() = repo.pruneOneOffs(System.currentTimeMillis())

    fun upsertAnkiDeck(deck: com.asa.alarm.data.AnkiDeck) = repo.upsertAnkiDeck(deck)

    fun deleteAnkiDeck(id: String) = repo.deleteAnkiDeck(id)

    fun applyProfile(profile: Profile) {
        repo.applyProfile(profile)
        reschedule()
    }

    fun saveProfile(profile: Profile) = repo.saveProfile(profile)

    fun deleteProfile(id: String) = repo.deleteProfile(id)

    fun addSavedTime(hour: Int, minute: Int, label: String) = repo.addSavedTime(hour, minute, label)

    fun deleteSavedTime(id: String) = repo.deleteSavedTime(id)

    fun updateSettings(transform: (Settings) -> Settings) = repo.updateSettings(transform)

    fun addSkip(day: Int, epochDay: Long) {
        repo.addSkip(day, epochDay)
        reschedule()
    }

    fun removeSkip(day: Int, epochDay: Long) {
        repo.removeSkip(day, epochDay)
        reschedule()
    }

    fun setPause(fromEpochDay: Long, untilEpochDay: Long) {
        repo.updateSettings { it.copy(pauseFromEpochDay = fromEpochDay, pauseUntilEpochDay = untilEpochDay) }
        reschedule()
    }

    fun clearPause() {
        repo.updateSettings { it.copy(pauseFromEpochDay = 0, pauseUntilEpochDay = 0) }
        reschedule()
    }

    fun resetStats() = repo.resetStats()

    fun clearHistory() = repo.clearHistory()

    fun exportJson(): String = repo.exportJson()

    fun importJson(raw: String): Boolean {
        val ok = repo.importJson(raw)
        if (ok) reschedule()
        return ok
    }
}
