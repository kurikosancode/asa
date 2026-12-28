package com.asa.alarm.tile

import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.asa.alarm.alarm.AlarmRingState
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.alarm.AlarmService
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.timeText
import kotlinx.coroutines.runBlocking

class AsaTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (AlarmRingState.ringing.value != null) {
            startService(
                Intent(this, AlarmService::class.java)
                    .setAction(AlarmService.ACTION_STOP)
                    .putExtra(AlarmService.EXTRA_CHALLENGE_TYPE, "Emergency stop")
            )
            updateTile()
            return
        }
        val state = runBlocking { RepoHolder.repo.awaitLoaded() }
        val now = System.currentTimeMillis()
        val existing = AlarmScheduler.nextOneOff(state, now)
        if (existing != null) {
            // Cycle 20m -> 1h -> 2h -> cancel
            val next = when (existing.label) {
                "Nap 20m" -> 60L to "Nap 1h"
                "Nap 1h" -> 120L to "Nap 2h"
                else -> null
            }
            RepoHolder.repo.removeOneOff(existing.id)
            if (next != null) {
                RepoHolder.repo.addOneOff(now + next.first * 60 * 1000L, next.second)
            }
            AlarmScheduler.reschedule(this, RepoHolder.repo.state.value)
        } else {
            val target = now + 20 * 60 * 1000L
            RepoHolder.repo.addOneOff(target, "Nap 20m")
            AlarmScheduler.reschedule(this, RepoHolder.repo.state.value)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        if (AlarmRingState.ringing.value != null) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = "Alarm ringing"
            tile.subtitle = "Tap to stop"
        } else {
            val state = runBlocking { RepoHolder.repo.awaitLoaded() }
            val next = AlarmScheduler.nextOneOff(state)
            if (next != null) {
                val t = java.time.Instant.ofEpochMilli(next.epochMillis)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Nap alarm"
                tile.subtitle = "Rings ${timeText(t.hour, t.minute, state.settings.use24h)} · tap to change"
            } else {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Nap alarm"
                tile.subtitle = "Tap for 20-min nap"
            }
        }
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_lock_idle_alarm)
        tile.updateTile()
    }
}
