package com.asa.alarm.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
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
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.Profile

enum class Tab { WEEK, PROFILES, HISTORY, SETTINGS }

@Composable
fun AppRoot(vm: MainViewModel, initialDay: Int? = null) {
    val state by vm.state.collectAsStateWithLifecycle()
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
                    label = { Text("Week") }
                )
                NavigationBarItem(
                    selected = tab == Tab.PROFILES,
                    onClick = { tab = Tab.PROFILES },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text("Profiles") }
                )
                NavigationBarItem(
                    selected = tab == Tab.HISTORY,
                    onClick = { tab = Tab.HISTORY },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = tab == Tab.SETTINGS,
                    onClick = { tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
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
