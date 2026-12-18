package com.asa.alarm.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AppState
import com.asa.alarm.data.ChallengeType
import com.asa.alarm.data.timeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CHALLENGE_LABELS = mapOf(
    ChallengeType.PHRASE to "Type phrase",
    ChallengeType.MATH to "Math",
    ChallengeType.HOLD to "Hold button",
    ChallengeType.SHAKE to "Shake",
    ChallengeType.JAPANESE to "日本語 quiz"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: AppState, vm: MainViewModel) {
    val context = LocalContext.current
    val perms = rememberAlarmPermissions()
    val scope = rememberCoroutineScope()
    var showAnkiImport by remember { mutableStateOf(false) }
    var editingAnki by remember { mutableStateOf<com.asa.alarm.data.AnkiDeck?>(null) }

    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var alarmVol by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0) }
    val maxVol = remember { audio?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 1 }

    fun previewSound() {
        val uri = state.settings.soundUri?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (uri == null) return
        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                start()
            }
        }.getOrNull()
        scope.launch {
            delay(3000)
            runCatching {
                player?.stop()
                player?.release()
            }
        }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri: Uri? = if (android.os.Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            vm.updateSettings { it.copy(soundUri = uri?.toString()) }
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            vm.updateSettings { s -> s.copy(soundUri = it.toString()) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(it)?.use { out ->
                        out.write(vm.exportJson().toByteArray())
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }.getOrNull()
                if (text != null) {
                    withContext(Dispatchers.Main) { vm.importJson(text) }
                }
            }
        }
    }

    val soundName = when {
        state.settings.soundUri == null -> "Default alarm sound"
        else -> Uri.parse(state.settings.soundUri).lastPathSegment ?: state.settings.soundUri
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        val ja = state.settings.japaneseUi
        Text(if (ja) "設定" else "Settings", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        Text(if (ja) "外観" else "Appearance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (ja) "24時間表記" else "24-hour time", Modifier.weight(1f))
            Switch(checked = state.settings.use24h, onCheckedChange = { on -> vm.updateSettings { it.copy(use24h = on) } })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (ja) "日本語UI" else "Japanese UI", Modifier.weight(1f))
            Switch(checked = state.settings.japaneseUi, onCheckedChange = { on -> vm.updateSettings { it.copy(japaneseUi = on) } })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (ja) "アクセント色" else "Accent color", Modifier.weight(1f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Accent.entries.forEach { acc ->
                    FilterChip(
                        selected = state.settings.accent == acc.name,
                        onClick = { vm.updateSettings { it.copy(accent = acc.name) } },
                        label = { Text(if (ja) acc.labelJa else acc.label) }
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Alarm", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Snooze interval", Modifier.weight(1f))
            TextButton(onClick = {
                vm.updateSettings { it.copy(snoozeMinutes = (it.snoozeMinutes - 1).coerceAtLeast(1)) }
            }) { Text("−") }
            Text("${state.settings.snoozeMinutes} min")
            TextButton(onClick = {
                vm.updateSettings { it.copy(snoozeMinutes = (it.snoozeMinutes + 1).coerceAtMost(30)) }
            }) { Text("+") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Vibrate", Modifier.weight(1f))
            Switch(
                checked = state.settings.vibrate,
                onCheckedChange = { on -> vm.updateSettings { it.copy(vibrate = on) } }
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Volume ramp", Modifier.weight(1f))
            Switch(
                checked = state.settings.rampVolume,
                onCheckedChange = { on -> vm.updateSettings { it.copy(rampVolume = on) } }
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Alarm volume", Modifier.weight(1f))
            TextButton(onClick = {
                audio?.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_LOWER, 0)
                alarmVol = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: alarmVol
            }) { Text("−") }
            Text("$alarmVol/$maxVol")
            TextButton(onClick = {
                audio?.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_RAISE, 0)
                alarmVol = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: alarmVol
            }) { Text("+") }
            TextButton(onClick = { previewSound() }) { Text("Preview") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Snooze presets (ringing screen)", Modifier.weight(1f))
            Text(
                state.settings.snoozePresets.joinToString(", ") { "$it" } + " min",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 5, 10, 15, 20, 30).forEach { m ->
                val selected = m in state.settings.snoozePresets
                FilterChip(
                    selected = selected,
                    onClick = {
                        vm.updateSettings { s ->
                            val list = if (selected) s.snoozePresets - m else (s.snoozePresets + m).sorted()
                            s.copy(snoozePresets = if (list.isEmpty()) s.snoozePresets else list)
                        }
                    },
                    label = { Text("$m min") }
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mercy rule (cap challenge difficulty after 3 snoozes)", Modifier.weight(1f))
            Switch(checked = state.settings.mercyRule, onCheckedChange = { on -> vm.updateSettings { it.copy(mercyRule = on) } })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Test alarm in 1 minute", Modifier.weight(1f))
            TextButton(onClick = { AlarmScheduler.scheduleTest(context) }) { Text("Test") }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Dismiss challenge", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(
            "Pick one or more - one is chosen at random each time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChallengeType.entries.forEach { type ->
                FilterChip(
                    selected = type in state.settings.challenges,
                    onClick = {
                        vm.updateSettings { s ->
                            val list = if (type in s.challenges) s.challenges - type else s.challenges + type
                            s.copy(challenges = if (list.isEmpty()) s.challenges else list)
                        }
                    },
                    label = { Text(CHALLENGE_LABELS[type] ?: type.name) }
                )
            }
        }
        if (ChallengeType.JAPANESE in state.settings.challenges) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Japanese level", Modifier.weight(1f))
                FilterChip(
                    selected = state.settings.japaneseLevel == "N5",
                    onClick = { vm.updateSettings { it.copy(japaneseLevel = "N5") } },
                    label = { Text("N5") }
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = state.settings.japaneseLevel == "N4",
                    onClick = { vm.updateSettings { it.copy(japaneseLevel = "N4") } },
                    label = { Text("N4") }
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Questions per dismiss", Modifier.weight(1f))
                TextButton(onClick = {
                    vm.updateSettings { it.copy(japaneseQuestions = (it.japaneseQuestions - 1).coerceAtLeast(1)) }
                }) { Text("−") }
                Text("${state.settings.japaneseQuestions}")
                TextButton(onClick = {
                    vm.updateSettings { it.copy(japaneseQuestions = (it.japaneseQuestions + 1).coerceAtMost(5)) }
                }) { Text("+") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Japanese source", Modifier.weight(1f))
                FilterChip(selected = state.settings.japaneseSource == "BUILTIN", onClick = { vm.updateSettings { it.copy(japaneseSource = "BUILTIN") } }, label = { Text("Built-in N5/N4") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = state.settings.japaneseSource == "ANKI", onClick = { vm.updateSettings { it.copy(japaneseSource = "ANKI") } }, label = { Text("My Anki deck") })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Reverse quiz (meaning → word)", Modifier.weight(1f))
                Switch(checked = state.settings.japaneseReverse, onCheckedChange = { on -> vm.updateSettings { it.copy(japaneseReverse = on) } })
            }
        }
        if (ChallengeType.JAPANESE in state.settings.challenges) {
            Text("Anki decks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            state.ankiDecks.forEach { deck ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(deck.name)
                        Text(
                            "${deck.cards.size} cards · ${if (deck.mode == "CHOICE") "Multiple choice" else "Type answer"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.settings.ankiDeckId == deck.id) {
                        Text("Active", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    } else {
                        TextButton(onClick = { vm.updateSettings { it.copy(ankiDeckId = deck.id, japaneseSource = "ANKI") } }) { Text("Use") }
                    }
                    TextButton(onClick = { editingAnki = deck; showAnkiImport = true }) { Text("Edit") }
                    TextButton(onClick = {
                        vm.deleteAnkiDeck(deck.id)
                        if (state.settings.ankiDeckId == deck.id) vm.updateSettings { it.copy(ankiDeckId = null) }
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
            OutlinedButton(onClick = { editingAnki = null; showAnkiImport = true }) { Text("Import Anki deck…") }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Sound", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(soundName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val intent = android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
                    state.settings.soundUri?.let {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it))
                    }
                }
                ringtoneLauncher.launch(intent)
            }) { Text("System sound") }
            OutlinedButton(onClick = { fileLauncher.launch(arrayOf("audio/*")) }) {
                Text("Custom file")
            }
            if (state.settings.soundUri != null) {
                TextButton(onClick = { vm.updateSettings { it.copy(soundUri = null) } }) {
                    Text("Default")
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Saved times", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.savedTimes.forEach { st ->
                AssistChip(
                    onClick = { vm.deleteSavedTime(st.id) },
                    label = {
                        Text(
                            if (st.label.isBlank()) timeText(st.hour, st.minute)
                            else "${st.label} · ${timeText(st.hour, st.minute)}"
                        )
                    },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Delete", Modifier.size(14.dp))
                    }
                )
            }
        }
        if (state.savedTimes.isEmpty()) {
            Text("Nothing saved yet.", style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Stats", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        StatsChart(state)
        Text("Dismissed ${state.stats.dismissals} · Snoozed ${state.stats.snoozes}")
        state.stats.byChallenge.forEach { (name, count) ->
            val label = runCatching { CHALLENGE_LABELS[ChallengeType.valueOf(name)] }.getOrNull() ?: name
            Text(
                "$label: $count",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.stats.dismissals > 0 || state.stats.snoozes > 0) {
            TextButton(onClick = { vm.resetStats() }) { Text("Reset stats") }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Diagnostics", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        TextButton(onClick = {
            val last = state.history.take(8).joinToString("\n") { "- ${it.kind} ${java.time.Instant.ofEpochMilli(it.epochMillis)} ${it.detail}" }
            val text = """
                Asa diagnostics
                Notifications: ${perms.notifications}
                Exact alarms: ${perms.exactAlarms}
                Full-screen: ${perms.fullScreen}
                Battery unrestricted: ${perms.batteryUnrestricted}
                Next: ${AlarmScheduler.nextEffective(state)?.let { timeText(it.entry.hour, it.entry.minute, state.settings.use24h) } ?: "none"}
                Last events:
                $last
            """.trimIndent()
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Asa diagnostics", text))
        }) { Text("Copy diagnostics to clipboard") }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Backup", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("asa-backup.json") }) { Text("Export") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) { Text("Import") }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Text("Permissions", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        PermissionRow("Notifications", perms.notifications, "Allow", perms.requestNotifications)
        PermissionRow("Exact alarms", perms.exactAlarms, "Open settings", perms.openExactAlarmSettings)
        PermissionRow("Full-screen alarms", perms.fullScreen, "Open settings", perms.openFullScreenSettings)
        PermissionRow("Battery · Unrestricted", perms.batteryUnrestricted, "Open settings", perms.openBatterySettings)

        Spacer(Modifier.height(24.dp))
        Text(
            if (ja) "Asa · 起きる" else "Asa · wake up your way",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (showAnkiImport) {
        AnkiImportDialog(existing = editingAnki, vm = vm) {
            showAnkiImport = false
            editingAnki = null
        }
    }
}

@Composable
private fun StatsChart(state: AppState) {
    val events = state.history.filter {
        it.kind == com.asa.alarm.data.RingKind.SNOOZED || it.kind == com.asa.alarm.data.RingKind.RING_STARTED
    }
    if (events.isEmpty()) return
    val days = (6 downTo 0).map { offset ->
        val d = java.time.LocalDate.now().minusDays(offset.toLong())
        events.count {
            val dt = java.time.Instant.ofEpochMilli(it.epochMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            dt == d
        }
    }
    val max = days.maxOrNull()?.coerceAtLeast(1) ?: 1
    val primary = MaterialTheme.colorScheme.primary
    Column {
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val barW = size.width / 7f
            days.forEachIndexed { i, count ->
                val h = (count.toFloat() / max) * size.height
                drawRect(
                    color = primary,
                    topLeft = Offset(i * barW + 4f, size.height - h),
                    size = Size(barW - 8f, h)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").let { labels ->
                val todayIdx = java.time.LocalDate.now().dayOfWeek.value - 1
                (6 downTo 0).forEach { offset ->
                    val idx = (todayIdx - offset + 7) % 7
                    Text(labels[idx], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
