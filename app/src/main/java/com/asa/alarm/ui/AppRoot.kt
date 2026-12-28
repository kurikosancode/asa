package com.asa.alarm.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asa.alarm.alarm.AlarmRingState
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.alarm.AlarmService
import com.asa.alarm.data.Profile

enum class Tab { WEEK, PROFILES, HISTORY, SETTINGS }

@Composable
fun AppRoot(vm: MainViewModel, initialDay: Int? = null) {
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    var tab by remember { mutableStateOf(Tab.WEEK) }
    var editingDay by remember { mutableStateOf(initialDay) }
    var editingProfile by remember { mutableStateOf<Profile?>(null) }
    var creatingProfile by remember { mutableStateOf(false) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.WEEK,
                    onClick = { tab = Tab.WEEK },
                    icon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
                    label = { Text(strings.week) }
                )
                NavigationBarItem(
                    selected = tab == Tab.PROFILES,
                    onClick = { tab = Tab.PROFILES },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text(strings.profiles) }
                )
                NavigationBarItem(
                    selected = tab == Tab.HISTORY,
                    onClick = { tab = Tab.HISTORY },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text(strings.history) }
                )
                NavigationBarItem(
                    selected = tab == Tab.SETTINGS,
                    onClick = { tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(strings.settings) }
                )
            }
        }
    ) { padding ->
        val ringing by AlarmRingState.ringing.collectAsStateWithLifecycle()
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (ringing != null) {
                val info = ringing!!
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (info.label.isNotBlank()) info.label else "Alarm ringing",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "The full-screen alarm isn't showing. Tap stop to silence it now.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        EmergencyStopButton()
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    Tab.WEEK -> WeekScreen(state, vm, onEditDay = { editingDay = it })
                    Tab.PROFILES -> ProfilesScreen(
                        state, vm,
                        onEdit = { editingProfile = it },
                        onNew = { creatingProfile = true }
                    )
                    Tab.HISTORY -> HistoryScreen(state, vm)
                    Tab.SETTINGS -> SettingsScreen(state, vm)
                }
            }
        }
    }

    editingDay?.let { day ->
        DayEditorSheet(day = day, state = state, vm = vm, onClose = { editingDay = null })
    }
    if (creatingProfile || editingProfile != null) {
        ProfileEditorSheet(
            profile = editingProfile,
            vm = vm,
            onClose = {
                creatingProfile = false
                editingProfile = null
            }
        )
    }
    if (!state.settings.wizardDone) {
        SetupDialog(vm)
    }
}

@Composable
private fun EmergencyStopButton() {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }

    Button(
        onClick = { confirm = true },
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    ) { Text("Stop alarm") }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Stop the ringing alarm?") },
            text = {
                Text("This silences the currently ringing alarm without solving the challenge. It will be recorded in History as an emergency stop.")
            },
            confirmButton = {
                TextButton(onClick = {
                    context.startService(
                        Intent(context, AlarmService::class.java)
                            .setAction(AlarmService.ACTION_STOP)
                            .putExtra(AlarmService.EXTRA_CHALLENGE_TYPE, "Emergency stop")
                    )
                    confirm = false
                }) { Text("Stop it") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("Keep ringing") }
            }
        )
    }
}

private fun brandBatteryTip(): String = when (android.os.Build.MANUFACTURER.lowercase()) {
    "samsung" -> "Samsung: Settings → Battery → Background usage limits → Never sleeping apps → add Asa."
    "xiaomi", "redmi", "poco" -> "Xiaomi: Settings → Apps → Asa → Autostart ON, Battery saver → No restrictions."
    "oppo", "oneplus", "realme" -> "Oppo/OnePlus: Settings → Battery → Asa → Allow background activity."
    "vivo" -> "Vivo: Settings → Battery → Asa → Allow background power consumption."
    "huawei", "honor" -> "Huawei: Settings → Battery → Asa → Manage manually, enable autostart."
    else -> "Tip: set battery to Unrestricted so Android can't delay your alarm (Settings → Apps → Asa → Battery)."
}

@Composable
private fun SetupDialog(vm: MainViewModel) {
    val context = LocalContext.current
    val perms = rememberAlarmPermissions()
    AlertDialog(
        onDismissRequest = { },
        title = { Text("Set up Asa") },
        text = {
            Column {
                Text(
                    "Allow these so your alarms actually ring:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                PermissionRow("Notifications", perms.notifications, "Allow", perms.requestNotifications)
                PermissionRow("Exact alarms", perms.exactAlarms, "Open settings", perms.openExactAlarmSettings)
                PermissionRow("Full-screen alarms", perms.fullScreen, "Open settings", perms.openFullScreenSettings)
                PermissionRow("Battery · Unrestricted", perms.batteryUnrestricted, "Open settings", perms.openBatterySettings)
                Text(
                    brandBatteryTip(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { AlarmScheduler.scheduleTest(context) }) {
                    Text("Test alarm in 1 minute")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.updateSettings { it.copy(wizardDone = true) } }) { Text("Done") }
        }
    )
}
