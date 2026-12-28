package com.asa.alarm.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AlarmEntry
import com.asa.alarm.data.AppState
import com.asa.alarm.data.DAY_FULL
import com.asa.alarm.data.nextDateForDay
import com.asa.alarm.data.timeText
import com.asa.alarm.data.wakeStreak
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun WeekScreen(state: AppState, vm: MainViewModel, onEditDay: (Int) -> Unit) {
    val strings = LocalStrings.current
    val use24h = state.settings.use24h
    val context = androidx.compose.ui.platform.LocalContext.current
    var pickingPause by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        vm.pruneOneOffs()
        while (true) {
            now = LocalDateTime.now()
            delay(30_000)
        }
    }
    val next = remember(state, now) { AlarmScheduler.nextEffective(state, now) }
    val missedRaw = remember(state, now) { AlarmScheduler.missedYesterday(state) }
    val missed = if (missedRaw != null && state.settings.dismissedMissedMillis >= missedRaw.scheduledMillis) null else missedRaw
    val today = LocalDate.now()
    val todayDay = today.dayOfWeek.value - 1
    val todaySkipped = state.skips.any { it.day == todayDay && it.epochDay == today.toEpochDay() }
    val hasToday = state.alarms.any { it.day == todayDay }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    strings.nextAlarm,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (next != null) {
                    val d = Duration.between(now, next.time)
                    val h = d.toHours()
                    val m = d.toMinutes() % 60
                    Text(
                        timeText(next.entry.hour, next.entry.minute, use24h),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${DAY_FULL[next.entry.day]} · in ${if (h > 0) "${h}h " else ""}${m}m",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        strings.noAlarm,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val streak = remember(state.history) { wakeStreak(state.history) }
                if (streak >= 2) {
                    Text("$streak-day wake streak", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (hasToday) {
                TextButton(onClick = {
                    if (todaySkipped) vm.removeSkip(todayDay, today.toEpochDay())
                    else vm.addSkip(todayDay, today.toEpochDay())
                }) { Text(if (todaySkipped) strings.unskipToday else strings.skipToday) }
            }
        }
        val paused = AlarmScheduler.isPausedOn(state, LocalDate.now())
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (paused) {
                Text(
                    "Paused until ${LocalDate.ofEpochDay(state.settings.pauseUntilEpochDay).format(DateTimeFormatter.ofPattern("d MMM"))}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { vm.clearPause() }) { Text("Resume") }
            } else {
                TextButton(onClick = { pickingPause = true }) { Text("Pause alarms…") }
            }
        }
        if (pickingPause) {
            VacationPauseDialog(
                onDismiss = { pickingPause = false },
                onConfirm = { from, until ->
                    vm.setPause(from, until)
                    pickingPause = false
                }
            )
        }
        if (missed != null) {
            val missedTime = Instant.ofEpochMilli(missed.scheduledMillis)
                .atZone(ZoneId.systemDefault()).toLocalDateTime()
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "⚠️ ${missed.entryLabel} was scheduled for ${timeText(missedTime.hour, missedTime.minute, use24h)} but never rang. Check Settings → Permissions (battery).",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(12.dp)
                    )
                    TextButton(onClick = {
                        AlarmScheduler.scheduleTest(context, minutes = 0)
                        vm.updateSettings { it.copy(dismissedMissedMillis = missed.scheduledMillis) }
                    }) { Text("Ring now") }
                    IconButton(onClick = {
                        vm.updateSettings { it.copy(dismissedMissedMillis = missed.scheduledMillis) }
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                    }
                }
            }
        }
        HorizontalDivider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            for (day in 0..6) {
                DayRow(day, state, vm, onEditDay)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayRow(day: Int, state: AppState, vm: MainViewModel, onEditDay: (Int) -> Unit) {
    val alarms = state.alarms.filter { it.day == day }.sortedBy { it.hour * 60 + it.minute }
    val enabled = alarms.any { it.enabled }
    val nextDate = remember(day) { nextDateForDay(day, LocalDate.now()) }
    val skipped = state.skips.any { it.day == day && it.epochDay == nextDate.toEpochDay() }
    var menu by remember { mutableStateOf(false) }

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { onEditDay(day) }, onLongClick = { menu = true })
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(DAY_FULL[day], style = MaterialTheme.typography.titleMedium)
                    if (skipped) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "skipped",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    if (alarms.isEmpty()) LocalStrings.current.off
                    else alarms.joinToString(" · ") { timeText(it.hour, it.minute, state.settings.use24h) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (alarms.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    if (on) alarms.forEach { if (!it.enabled) vm.setEnabled(it.id, true) }
                    else alarms.forEach { if (it.enabled) vm.setEnabled(it.id, false) }
                }
            )
        }
        HorizontalDivider()
    }

    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
            text = { Text(if (skipped) LocalStrings.current.unskipNext else LocalStrings.current.skipNext) },
            onClick = {
                if (skipped) vm.removeSkip(day, nextDate.toEpochDay())
                else vm.addSkip(day, nextDate.toEpochDay())
                menu = false
            }
        )
        DropdownMenuItem(
            text = { Text(LocalStrings.current.editAlarms) },
            onClick = {
                menu = false
                onEditDay(day)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayEditorSheet(day: Int, state: AppState, vm: MainViewModel, onClose: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickerFor by remember { mutableStateOf<AlarmEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    var labelFor by remember { mutableStateOf<AlarmEntry?>(null) }
    var soundFor by remember { mutableStateOf<AlarmEntry?>(null) }
    val ringtoneLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri: android.net.Uri? = if (android.os.Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            soundFor?.let { vm.updateAlarmSound(it.id, uri?.toString()) }
            soundFor = null
        }
    }
    val alarms = state.alarms.filter { it.day == day }.sortedBy { it.hour * 60 + it.minute }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(DAY_FULL[day], style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            alarms.forEach { alarm ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        TextButton(onClick = { pickerFor = alarm }) {
                            Text(
                                timeText(alarm.hour, alarm.minute, state.settings.use24h),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (alarm.label.isNotBlank()) {
                            Text(
                                alarm.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { labelFor = alarm }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Label")
                    }
                    IconButton(onClick = { soundFor = alarm }) {
                        Text("♪", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Switch(checked = alarm.enabled, onCheckedChange = { vm.setEnabled(alarm.id, it) })
                    IconButton(onClick = { vm.deleteAlarm(alarm.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            }
            TextButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(LocalStrings.current.addAlarm)
            }
            Spacer(Modifier.height(16.dp))
            Text(LocalStrings.current.savedTimes, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.savedTimes.forEach { st ->
                    AssistChip(
                        onClick = { vm.addAlarm(day, st.hour, st.minute) },
                        label = {
                            Text(
                                if (st.label.isBlank()) timeText(st.hour, st.minute, state.settings.use24h)
                                else "${st.label} · ${timeText(st.hour, st.minute, state.settings.use24h)}"
                            )
                        }
                    )
                }
            }
        }
        if (pickerFor != null || adding) {
            TimePickerDialog(
                title = if (adding) "New alarm" else "Edit alarm",
                initialHour = pickerFor?.hour ?: 7,
                initialMinute = pickerFor?.minute ?: 0,
                showSaveOption = adding,
                use24h = state.settings.use24h,
                onDismiss = {
                    pickerFor = null
                    adding = false
                },
                onConfirm = { h, m, saveLabel ->
                    val editing = pickerFor
                    if (editing != null) vm.updateAlarmTime(editing.id, h, m) else vm.addAlarm(day, h, m)
                    if (saveLabel != null) vm.addSavedTime(h, m, saveLabel)
                    pickerFor = null
                    adding = false
                }
            )
        }
        labelFor?.let { alarm ->
            var text by remember(alarm.id) { mutableStateOf(alarm.label) }
            AlertDialog(
                onDismissRequest = { labelFor = null },
                title = { Text("Alarm label") },
                text = {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        label = { Text("Label") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.updateAlarmLabel(alarm.id, text.trim())
                        labelFor = null
                    }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = { labelFor = null }) { Text("Cancel") }
                }
            )
        }
        soundFor?.let { alarm ->
            AlertDialog(
                onDismissRequest = { soundFor = null },
                title = { Text("Alarm sound") },
                text = {
                    Column {
                        TextButton(onClick = {
                            vm.updateAlarmSound(alarm.id, null)
                            soundFor = null
                        }) { Text("Use global default") }
                        TextButton(onClick = {
                            val intent = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALARM)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
                            }
                            ringtoneLauncher.launch(intent)
                        }) { Text("Choose system sound…") }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { soundFor = null }) { Text("Cancel") }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VacationPauseDialog(onDismiss: () -> Unit, onConfirm: (Long, Long) -> Unit) {
    var step by remember { mutableStateOf(0) } // 0 = from, 1 = until
    var fromDay by remember { mutableLongStateOf(0L) }
    val today = LocalDate.now()
    key(step) {
        val initial = if (step == 0) today else LocalDate.ofEpochDay(fromDay).plusDays(7)
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDay() * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = {
                    val epochDay = (pickerState.selectedDateMillis ?: initial.toEpochDay() * 86_400_000L) / 86_400_000L
                    if (step == 0) {
                        fromDay = epochDay
                        step = 1
                    } else {
                        onConfirm(minOf(fromDay, epochDay), maxOf(fromDay, epochDay))
                    }
                }) { Text(if (step == 0) "Next" else "Pause") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    showSaveOption: Boolean,
    use24h: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int, String?) -> Unit
) {
    val timeState = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = use24h)
    var save by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = { onConfirm(timeState.hour, timeState.minute, if (save) label else null) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        text = {
            Column {
                TimePicker(state = timeState)
                if (showSaveOption) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = save, onCheckedChange = { save = it })
                        Text("Save to time library")
                    }
                    if (save) {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Label (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    )
}
