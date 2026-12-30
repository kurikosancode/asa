package com.asa.alarm.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class RingingInfo(
    val label: String = "",
    val snoozeCount: Int = 0,
    val entryId: String = "",
    val oneOffId: String? = null,
    val scheduledAt: Long = 0L
)

/** In-process signal that an alarm is currently ringing, so the main UI can show a stop control. */
object AlarmRingState {
    private val _ringing = MutableStateFlow<RingingInfo?>(null)
    val ringing: StateFlow<RingingInfo?> = _ringing

    fun set(info: RingingInfo) {
        _ringing.value = info
    }

    fun clear() {
        _ringing.value = null
    }
}
