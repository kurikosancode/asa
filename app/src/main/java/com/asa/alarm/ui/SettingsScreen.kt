package com.asa.alarm.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Base64
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.AppState
import com.asa.alarm.data.ChallengeType
import com.asa.alarm.data.RingKind
import com.asa.alarm.data.timeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val CHALLENGE_LABELS = mapOf(
    ChallengeType.PHRASE to "Type phrase",
    ChallengeType.MATH to "Math",
    ChallengeType.HOLD to "Hold button",
    ChallengeType.SHAKE to "Shake",
    ChallengeType.JAPANESE to "日本語 quiz",
    ChallengeType.WALKING to "Walking",
    ChallengeType.PHOTO to "Photo match"
)

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 28.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingRow(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f))
        content()
    }
}

/** One-line summary row that opens a popup dialog with the full controls. */
@Composable
private fun PopupRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text("›", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: AppState, vm: MainViewModel) {
    val context = LocalContext.current
    val perms = rememberAlarmPermissions()
    val scope = rememberCoroutineScope()
    var showAnkiImport by remember { mutableStateOf(false) }
    var editingAnki by remember { mutableStateOf<com.asa.alarm.data.AnkiDeck?>(null) }
    var showChallengePicker by remember { mutableStateOf(false) }
    var showSnoozePicker by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var showSavedTimesPicker by remember { mutableStateOf(false) }
    var showPermissionsPicker by remember { mutableStateOf(false) }
    var showStatsPicker by remember { mutableStateOf(false) }
    var showBackupPicker by remember { mutableStateOf(false) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        bmp?.let { bitmap ->
            val scaled = Bitmap.createScaledBitmap(bitmap, 256, 256, true)
            val stream = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, stream)
            val encoded = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            vm.updateSettings { it.copy(photoRefBase64 = encoded) }
        }
    }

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

    val soundName = if (state.settings.soundUri == null) "Default alarm sound"
    else Uri.parse(state.settings.soundUri).lastPathSegment ?: state.settings.soundUri

    val ja = state.settings.japaneseUi

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Text(if (ja) "設定" else "Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(8.dp))

        SectionHeader(if (ja) "表示" else "Display")
        SettingRow(if (ja) "24時間表記" else "24-hour time") {
            Switch(checked = state.settings.use24h, onCheckedChange = { on -> vm.updateSettings { it.copy(use24h = on) } })
        }
        SettingRow(if (ja) "日本語UI" else "Japanese UI") {
            Switch(checked = state.settings.japaneseUi, onCheckedChange = { on -> vm.updateSettings { it.copy(japaneseUi = on) } })
        }

        SectionHeader("Alarm")
        PopupRow(
            title = "Snooze",
            summary = "${state.settings.snoozeMinutes} min · presets ${state.settings.snoozePresets.joinToString(", ")} min"
        ) { showSnoozePicker = true }
        PopupRow(
            title = "Sound & vibration",
            summary = soundName
        ) { showSoundPicker = true }
        SettingRow("Mercy rule — cap difficulty after 3 snoozes") {
            Switch(checked = state.settings.mercyRule, onCheckedChange = { on -> vm.updateSettings { it.copy(mercyRule = on) } })
        }
        SettingRow("Test alarm in 1 minute") {
            TextButton(onClick = { AlarmScheduler.scheduleTest(context) }) { Text("Test") }
        }

        if (showSnoozePicker) {
            AlertDialog(
                onDismissRequest = { showSnoozePicker = false },
                title = { Text("Snooze") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        SettingRow("Snooze interval") {
                            TextButton(onClick = { vm.updateSettings { it.copy(snoozeMinutes = (it.snoozeMinutes - 1).coerceAtLeast(1)) } }) { Text("−") }
                            Text("${state.settings.snoozeMinutes} min")
                            TextButton(onClick = { vm.updateSettings { it.copy(snoozeMinutes = (it.snoozeMinutes + 1).coerceAtMost(30)) } }) { Text("+") }
                        }
                        Text(
                            "Snooze presets on ringing screen",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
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
                        SettingRow("Strict mode (no snooze)") {
                            Switch(checked = state.settings.strictMode, onCheckedChange = { on -> vm.updateSettings { it.copy(strictMode = on) } })
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSnoozePicker = false }) { Text("Done") } }
            )
        }

        if (showSoundPicker) {
            AlertDialog(
                onDismissRequest = { showSoundPicker = false },
                title = { Text("Sound & vibration") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        SettingRow("Vibrate") {
                            Switch(checked = state.settings.vibrate, onCheckedChange = { on -> vm.updateSettings { it.copy(vibrate = on) } })
                        }
                        SettingRow("Volume ramp") {
                            Switch(checked = state.settings.rampVolume, onCheckedChange = { on -> vm.updateSettings { it.copy(rampVolume = on) } })
                        }
                        SettingRow("Alarm volume") {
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
                        Text(soundName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val intent = android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
                                    state.settings.soundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                                }
                                ringtoneLauncher.launch(intent)
                            }) { Text("System sound") }
                            OutlinedButton(onClick = { fileLauncher.launch(arrayOf("audio/*")) }) { Text("Custom file") }
                            if (state.settings.soundUri != null) {
                                TextButton(onClick = { vm.updateSettings { it.copy(soundUri = null) } }) { Text("Default") }
                            }
                        }
                        Text(
                            "Per-alarm sounds: tap the ♪ button in a day's editor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { showSoundPicker = false }) { Text("Done") } }
            )
        }

        SectionHeader("Dismiss challenge")
        PopupRow(
            title = "Challenges",
            summary = state.settings.challenges.joinToString(", ") { CHALLENGE_LABELS[it] ?: it.name }
        ) { showChallengePicker = true }
        Text(
            "One comes up at random each time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (showChallengePicker) {
            AlertDialog(
                onDismissRequest = { showChallengePicker = false },
                title = { Text("Dismiss challenges") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ChallengeType.entries.forEach { type ->
                            val selected = type in state.settings.challenges
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { on ->
                                        if (on && type == ChallengeType.WALKING && !hasLocationPermission()) {
                                            locationLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        }
                                        vm.updateSettings { s ->
                                            val list = if (on) s.challenges + type else s.challenges - type
                                            s.copy(challenges = if (list.isEmpty()) s.challenges else list.distinct())
                                        }
                                    }
                                )
                                Text(CHALLENGE_LABELS[type] ?: type.name)
                            }
                        }
                        if (ChallengeType.PHRASE in state.settings.challenges) {
                            Spacer(Modifier.height(16.dp))
                            Text("Typing phrase", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = state.settings.customPhrase,
                                onValueChange = { value -> vm.updateSettings { s -> s.copy(customPhrase = value.take(80)) } },
                                label = { Text("Your phrase (blank = random)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            )
                        }
                        if (ChallengeType.WALKING in state.settings.challenges && !hasLocationPermission()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Walking needs location permission to count your distance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }) { Text("Allow location") }
                        }
                        if (ChallengeType.WALKING in state.settings.challenges) {
                            Spacer(Modifier.height(16.dp))
                            Text("Walking", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            SettingRow("Base distance") {
                                TextButton(onClick = { vm.updateSettings { it.copy(walkMeters = (it.walkMeters - 25).coerceAtLeast(25)) } }) { Text("−") }
                                Text("${state.settings.walkMeters}m")
                                TextButton(onClick = { vm.updateSettings { it.copy(walkMeters = (it.walkMeters + 25).coerceAtMost(500)) } }) { Text("+") }
                            }
                            Text(
                                "Grows by 25m with each snooze (mercy rule caps it).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (ChallengeType.JAPANESE in state.settings.challenges) {
                            Spacer(Modifier.height(16.dp))
                            Text("Japanese quiz", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            SettingRow("Level") {
                                FilterChip(selected = state.settings.japaneseLevel == "N5", onClick = { vm.updateSettings { it.copy(japaneseLevel = "N5") } }, label = { Text("N5") })
                                Spacer(Modifier.width(8.dp))
                                FilterChip(selected = state.settings.japaneseLevel == "N4", onClick = { vm.updateSettings { it.copy(japaneseLevel = "N4") } }, label = { Text("N4") })
                            }
                            SettingRow("Questions per dismiss") {
                                TextButton(onClick = { vm.updateSettings { it.copy(japaneseQuestions = (it.japaneseQuestions - 1).coerceAtLeast(1)) } }) { Text("−") }
                                Text("${state.settings.japaneseQuestions}")
                                TextButton(onClick = { vm.updateSettings { it.copy(japaneseQuestions = (it.japaneseQuestions + 1).coerceAtMost(5)) } }) { Text("+") }
                            }
                            SettingRow("Source") {
                                FilterChip(selected = state.settings.japaneseSource == "BUILTIN", onClick = { vm.updateSettings { it.copy(japaneseSource = "BUILTIN") } }, label = { Text("Built-in") })
                                Spacer(Modifier.width(8.dp))
                                FilterChip(selected = state.settings.japaneseSource == "ANKI", onClick = { vm.updateSettings { it.copy(japaneseSource = "ANKI") } }, label = { Text("My Anki deck") })
                            }
                            SettingRow("Reverse quiz (meaning → word)") {
                                Switch(checked = state.settings.japaneseReverse, onCheckedChange = { on -> vm.updateSettings { it.copy(japaneseReverse = on) } })
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Anki decks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            state.ankiDecks.forEach { deck ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                    TextButton(onClick = { showChallengePicker = false; editingAnki = deck; showAnkiImport = true }) { Text("Edit") }
                                    TextButton(onClick = {
                                        vm.deleteAnkiDeck(deck.id)
                                        if (state.settings.ankiDeckId == deck.id) vm.updateSettings { it.copy(ankiDeckId = null) }
                                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                            OutlinedButton(onClick = { showChallengePicker = false; editingAnki = null; showAnkiImport = true }) { Text("Import Anki deck…") }
                        }
                        if (ChallengeType.PHOTO in state.settings.challenges) {
                            Spacer(Modifier.height(16.dp))
                            Text("Photo match", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                if (state.settings.photoRefBase64 != null) "Reference photo set."
                                else "No reference photo yet — photo match needs one (falls back to typing phrase until set).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { photoLauncher.launch(null) }) {
                                    Text(if (state.settings.photoRefBase64 != null) "Retake reference" else "Set reference photo")
                                }
                                if (state.settings.photoRefBase64 != null) {
                                    TextButton(onClick = { vm.updateSettings { it.copy(photoRefBase64 = null) } }) { Text("Clear") }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showChallengePicker = false }) { Text("Done") }
                }
            )
        }

        PopupRow(
            title = "Saved times",
            summary = if (state.savedTimes.isEmpty()) "None saved" else "${state.savedTimes.size} saved · tap a chip to delete"
        ) { showSavedTimesPicker = true }

        if (showSavedTimesPicker) {
            AlertDialog(
                onDismissRequest = { showSavedTimesPicker = false },
                title = { Text("Saved times") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (state.savedTimes.isEmpty()) {
                            Text("Nothing saved yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.savedTimes.forEach { st ->
                                    AssistChip(
                                        onClick = { vm.deleteSavedTime(st.id) },
                                        label = {
                                            Text(
                                                if (st.label.isBlank()) timeText(st.hour, st.minute, state.settings.use24h)
                                                else "${st.label} · ${timeText(st.hour, st.minute, state.settings.use24h)}"
                                            )
                                        },
                                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Delete", Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSavedTimesPicker = false }) { Text("Done") } }
            )
        }

        PopupRow(
            title = "Permissions",
            summary = "${listOf(perms.notifications, perms.exactAlarms, perms.fullScreen, perms.batteryUnrestricted).count { it }} of 4 granted"
        ) { showPermissionsPicker = true }

        if (showPermissionsPicker) {
            AlertDialog(
                onDismissRequest = { showPermissionsPicker = false },
                title = { Text("Permissions") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        PermissionRow("Notifications", perms.notifications, "Allow", perms.requestNotifications)
                        PermissionRow("Exact alarms", perms.exactAlarms, "Open settings", perms.openExactAlarmSettings)
                        PermissionRow("Full-screen alarms", perms.fullScreen, "Open settings", perms.openFullScreenSettings)
                        PermissionRow("Battery · Unrestricted", perms.batteryUnrestricted, "Open settings", perms.openBatterySettings)
                    }
                },
                confirmButton = { TextButton(onClick = { showPermissionsPicker = false }) { Text("Done") } }
            )
        }

        PopupRow(
            title = "Stats",
            summary = "Dismissed ${state.stats.dismissals} · Snoozed ${state.stats.snoozes}"
        ) { showStatsPicker = true }

        if (showStatsPicker) {
            AlertDialog(
                onDismissRequest = { showStatsPicker = false },
                title = { Text("Stats") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        StatsChart(state)
                        Text("Dismissed ${state.stats.dismissals} · Snoozed ${state.stats.snoozes}")
                        state.stats.byChallenge.forEach { (name, count) ->
                            val label = runCatching { CHALLENGE_LABELS[ChallengeType.valueOf(name)] }.getOrNull() ?: name
                            Text("$label: $count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = {
                    Row {
                        if (state.stats.dismissals > 0 || state.stats.snoozes > 0) {
                            TextButton(onClick = { vm.resetStats() }) { Text("Reset stats") }
                        }
                        TextButton(onClick = { showStatsPicker = false }) { Text("Done") }
                    }
                }
            )
        }

        PopupRow(
            title = "Backup & diagnostics",
            summary = "Export, import, diagnostics"
        ) { showBackupPicker = true }

        if (showBackupPicker) {
            AlertDialog(
                onDismissRequest = { showBackupPicker = false },
                title = { Text("Backup & diagnostics") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { exportLauncher.launch("asa-backup.json") }) { Text("Export") }
                            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) { Text("Import") }
                        }
                        TextButton(onClick = {
                            val last = state.history.take(8).joinToString("\n") { "- ${it.kind} ${Instant.ofEpochMilli(it.epochMillis)} ${it.detail}" }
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
                    }
                },
                confirmButton = { TextButton(onClick = { showBackupPicker = false }) { Text("Done") } }
            )
        }

        Spacer(Modifier.height(32.dp))
        Text(
            if (ja) "Asa · 起きる" else "Asa · wake up your way",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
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
    val events = state.history.filter { it.kind == RingKind.SNOOZED || it.kind == RingKind.RING_STARTED }
    if (events.isEmpty()) return
    val days = (6 downTo 0).map { offset ->
        val d = LocalDate.now().minusDays(offset.toLong())
        events.count {
            Instant.ofEpochMilli(it.epochMillis).atZone(ZoneId.systemDefault()).toLocalDate() == d
        }
    }
    val max = days.maxOrNull()?.coerceAtLeast(1) ?: 1
    val primary = MaterialTheme.colorScheme.primary
    Column {
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val barW = size.width / 7f
            days.forEachIndexed { i, count ->
                val h = (count.toFloat() / max) * size.height
                drawRect(color = primary, topLeft = Offset(i * barW + 4f, size.height - h), size = Size(barW - 8f, h))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            val todayIdx = LocalDate.now().dayOfWeek.value - 1
            (6 downTo 0).forEach { offset ->
                val idx = (todayIdx - offset + 7) % 7
                Text(labels[idx], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
