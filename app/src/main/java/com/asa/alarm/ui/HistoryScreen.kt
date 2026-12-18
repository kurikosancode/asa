package com.asa.alarm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asa.alarm.data.AppState
import com.asa.alarm.data.RingEvent
import com.asa.alarm.data.RingKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EVENT_TIME = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm:ss", Locale.US)
private val SCHEDULED_TIME = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.US)

fun kindLabelJa(kind: RingKind): String = when (kind) {
    RingKind.SCHEDULED -> "予定"
    RingKind.RING_STARTED -> "鳴った"
    RingKind.SOUND_FAILED -> "音声エラー"
    RingKind.SNOOZED -> "スヌーズ"
    RingKind.DISMISSED -> "解除"
    RingKind.SERVICE_ENDED -> "強制終了"
}

private fun kindLabel(kind: RingKind): String = when (kind) {
    RingKind.SCHEDULED -> "Scheduled"
    RingKind.RING_STARTED -> "Alarm rang"
    RingKind.SOUND_FAILED -> "Sound failed"
    RingKind.SNOOZED -> "Snoozed"
    RingKind.DISMISSED -> "Dismissed"
    RingKind.SERVICE_ENDED -> "Stopped unexpectedly"
}

@Composable
private fun kindColor(kind: RingKind): Color = when (kind) {
    RingKind.SCHEDULED -> MaterialTheme.colorScheme.onSurfaceVariant
    RingKind.RING_STARTED -> MaterialTheme.colorScheme.primary
    RingKind.SOUND_FAILED -> MaterialTheme.colorScheme.error
    RingKind.SNOOZED -> MaterialTheme.colorScheme.primary
    RingKind.DISMISSED -> MaterialTheme.colorScheme.secondary
    RingKind.SERVICE_ENDED -> MaterialTheme.colorScheme.error
}

@Composable
fun HistoryScreen(state: AppState, vm: MainViewModel) {
    val japaneseUi = state.settings.japaneseUi
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (japaneseUi) "履歴" else "History",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            if (state.history.isNotEmpty()) {
                TextButton(onClick = { vm.clearHistory() }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        HorizontalDivider()
        if (state.history.isEmpty()) {
            Text(
                "Nothing here yet. When an alarm is scheduled, rings, gets snoozed or dismissed, it will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp)
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.history, key = { it.id }) { event ->
                    HistoryItem(event, japaneseUi)
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(event: RingEvent, japaneseUi: Boolean = false) {
    val time = Instant.ofEpochMilli(event.epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (japaneseUi) kindLabelJa(event.kind) else kindLabel(event.kind),
                    fontWeight = FontWeight.Bold,
                    color = kindColor(event.kind),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    EVENT_TIME.format(time),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val details = buildList {
                if (event.label.isNotBlank()) add(event.label)
                if (event.detail.isNotBlank()) add(event.detail)
                if (event.snoozeCount > 0) add("snooze #${event.snoozeCount}")
                if (event.scheduledAtMillis > 0) {
                    val target = Instant.ofEpochMilli(event.scheduledAtMillis)
                        .atZone(ZoneId.systemDefault()).toLocalDateTime()
                    add("for ${SCHEDULED_TIME.format(target)}")
                }
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (event.kind == RingKind.SERVICE_ENDED) {
                Text(
                    "This usually means Android or the battery saver killed the ringing service.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
