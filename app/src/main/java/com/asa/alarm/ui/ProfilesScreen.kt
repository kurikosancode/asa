package com.asa.alarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asa.alarm.data.AlarmEntry
import com.asa.alarm.data.AppState
import com.asa.alarm.data.DAY_FULL
import com.asa.alarm.data.DAY_SHORT
import com.asa.alarm.data.Profile
import com.asa.alarm.data.newId
import com.asa.alarm.data.timeText

@Composable
fun ProfilesScreen(
    state: AppState,
    vm: MainViewModel,
    onEdit: (Profile) -> Unit,
    onNew: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Profiles",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onNew) { Text("New") }
            }
        }
        items(state.profiles, key = { it.id }) { profile ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(profile.name, style = MaterialTheme.typography.titleMedium)
                    val summary = (0..6).mapNotNull { day ->
                        profile.entries.filter { it.day == day }
                            .minByOrNull { it.hour * 60 + it.minute }
                            ?.let { "${DAY_SHORT[day]} ${timeText(it.hour, it.minute, state.settings.use24h)}" }
                    }
                    Text(
                        if (summary.isEmpty()) "No alarms" else summary.joinToString("  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.applyProfile(profile) }) { Text("Apply") }
                        OutlinedButton(onClick = { onEdit(profile) }) { Text("Edit") }
                        TextButton(onClick = { vm.deleteProfile(profile.id) }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorSheet(profile: Profile?, vm: MainViewModel, onClose: () -> Unit) {
    val uiState by vm.state.collectAsStateWithLifecycle()
    val use24h = uiState.settings.use24h
    var name by remember(profile) { mutableStateOf(profile?.name ?: "") }
    var entries by remember(profile) { mutableStateOf(profile?.entries ?: emptyList()) }
    var editingDay by remember { mutableStateOf<Int?>(null) }
    var settingAll by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().imePadding()) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                if (profile == null) "New profile" else "Edit profile",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            TextButton(onClick = { settingAll = true }) { Text("Set all days to…") }
            (0..6).forEach { day ->
                val dayEntries = entries.filter { it.day == day }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editingDay = day }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DAY_FULL[day], Modifier.weight(1f))
                    Text(
                        if (dayEntries.isEmpty()) "Off"
                        else dayEntries.joinToString(" · ") { timeText(it.hour, it.minute, use24h) },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (dayEntries.isNotEmpty()) {
                        IconButton(onClick = { entries = entries.filterNot { it.day == day } }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear")
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 16.dp)
        ) {
            TextButton(onClick = onClose) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        vm.saveProfile(
                            Profile(
                                id = profile?.id ?: newId(),
                                name = name.trim(),
                                entries = entries
                            )
                        )
                        onClose()
                    }
                ) { Text("Save") }
            }
        }
        editingDay?.let { day ->
            val existing = entries.firstOrNull { it.day == day }
            TimePickerDialog(
                title = DAY_FULL[day],
                initialHour = existing?.hour ?: 7,
                initialMinute = existing?.minute ?: 0,
                showSaveOption = false,
                use24h = use24h,
                onDismiss = { editingDay = null },
                onConfirm = { h, m, _ ->
                    // Append instead of replacing: tapping a day adds another alarm for it.
                    entries = entries + AlarmEntry(day = day, hour = h, minute = m)
                    editingDay = null
                }
            )
        }
        if (settingAll) {
            val first = entries.firstOrNull()
            TimePickerDialog(
                title = "All days",
                initialHour = first?.hour ?: 7,
                initialMinute = first?.minute ?: 0,
                showSaveOption = false,
                use24h = use24h,
                onDismiss = { settingAll = false },
                onConfirm = { h, m, _ ->
                    entries = (0..6).map { AlarmEntry(day = it, hour = h, minute = m) }
                    settingAll = false
                }
            )
        }
    }
}
