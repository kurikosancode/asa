package com.asa.alarm.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asa.alarm.alarm.AlarmReceiver
import com.asa.alarm.alarm.AlarmService
import com.asa.alarm.challenge.Challenge
import com.asa.alarm.challenge.JaWord
import com.asa.alarm.challenge.generateChallenge
import com.asa.alarm.challenge.normalizeRomaji
import com.asa.alarm.data.ChallengeType
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.data.timeText
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.sqrt

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        dismissKeyguardIfNeeded()
        val label = intent.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty()
        val snoozeCount = intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, 0)
        setContent {
            AsaTheme(dark = true) {
                AlarmScreen(
                    label = label,
                    snoozeCount = snoozeCount,
                    onSnooze = { minutes ->
                        snooze(minutes)
                        finish()
                    },
                    onDismiss = { type ->
                        RepoHolder.repo.recordDismiss(type)
                        dismiss(type.name)
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        // Retry after returning from a credential prompt: the keyboard only
        // becomes available once the keyguard is actually gone.
        dismissKeyguardIfNeeded()
    }

    private fun dismissKeyguardIfNeeded() {
        val keyguard = getSystemService(KeyguardManager::class.java) ?: return
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {}
            )
        }
    }

    private fun snooze(minutes: Int?) {
        val i = Intent(this, AlarmService::class.java)
            .setAction(AlarmService.ACTION_SNOOZE)
            .putExtra(AlarmReceiver.EXTRA_ID, intent.getStringExtra(AlarmReceiver.EXTRA_ID).orEmpty())
            .putExtra(AlarmReceiver.EXTRA_LABEL, intent.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty())
            .putExtra(
                AlarmReceiver.EXTRA_SNOOZE_COUNT,
                intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, 0) + 1
            )
        if (minutes != null) i.putExtra(AlarmService.EXTRA_SNOOZE_OVERRIDE, minutes)
        startService(i)
    }

    private fun dismiss(typeName: String) {
        startService(
            Intent(this, AlarmService::class.java)
                .setAction(AlarmService.ACTION_STOP)
                .putExtra(AlarmService.EXTRA_CHALLENGE_TYPE, typeName)
        )
    }

    companion object {
        fun intent(context: Context, entryId: String, label: String, snoozeCount: Int): Intent =
            Intent(context, AlarmActivity::class.java)
                .putExtra(AlarmReceiver.EXTRA_ID, entryId)
                .putExtra(AlarmReceiver.EXTRA_LABEL, label)
                .putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
fun AlarmScreen(label: String, snoozeCount: Int, onSnooze: (Int?) -> Unit, onDismiss: (ChallengeType) -> Unit) {
    val fullState = RepoHolder.repo.state.collectAsStateWithLifecycle().value
    val settings = fullState.settings
    val ankiCards = if (settings.japaneseSource == "ANKI") {
        fullState.ankiDecks.firstOrNull { it.id == settings.ankiDeckId }?.cards ?: emptyList()
    } else emptyList()
    val ankiMode = fullState.ankiDecks.firstOrNull { it.id == settings.ankiDeckId }?.mode ?: "TYPE"
    val challenge = remember(snoozeCount) {
        generateChallenge(
            settings.challenges, snoozeCount, settings.japaneseLevel, settings.japaneseQuestions,
            mercyRule = settings.mercyRule,
            ankiCards = ankiCards,
            ankiMode = ankiMode,
            japaneseReverse = settings.japaneseReverse
        )
    }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var keyguardLocked by remember {
        mutableStateOf(context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                keyguardLocked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var time by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            time = LocalTime.now()
            delay(1000)
        }
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1B1E23), Color(0xFF0C0E10)))
        )
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                timeText(time.hour, time.minute, settings.use24h),
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                if (label.isNotBlank()) label else "Alarm",
                fontSize = 20.sp,
                color = Color.White.copy(alpha = 0.7f)
            )
            if (snoozeCount > 0) {
                Spacer(Modifier.height(4.dp))
                Text("Snoozed $snoozeCount time(s)", color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(32.dp))
            Text("To dismiss, complete this:", color = Color.White.copy(alpha = 0.6f))
            if (keyguardLocked) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Phone locked — type with the keys below (system keyboard is unavailable here).",
                    color = Color(0xFFFFC46B),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                ChallengeContent(challenge, keyguardLocked, onSolved = { onDismiss(challenge.type) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                settings.snoozePresets.forEach { preset ->
                    OutlinedButton(
                        onClick = { onSnooze(preset) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) { Text("Snooze $preset min") }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onSnooze(null) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White.copy(alpha = 0.7f))
            ) { Text("Snooze ${settings.snoozeMinutes} min (default)") }
        }
    }
}

@Composable
private fun ChallengeContent(challenge: Challenge, useKeypad: Boolean, onSolved: () -> Unit) {
    when (challenge.type) {
        ChallengeType.PHRASE -> TextChallenge(
            prompt = challenge.prompt,
            hint = "Type it exactly",
            check = { it.trim().equals(challenge.answer, ignoreCase = true) },
            onSolved = onSolved,
            useKeypad = useKeypad
        )
        ChallengeType.MATH -> TextChallenge(
            prompt = challenge.prompt,
            hint = "Type the result",
            check = { it.trim() == challenge.answer },
            onSolved = onSolved,
            numeric = true,
            useKeypad = useKeypad
        )
        ChallengeType.JAPANESE -> {
            if (challenge.ankiQuestions.isEmpty()) JapaneseChallenge(challenge.jaQuestions, challenge.reverse, useKeypad, onSolved)
            else AnkiChallenge(challenge.ankiQuestions, useKeypad, onSolved)
        }
        ChallengeType.HOLD -> HoldChallenge(challenge.holdSeconds, onSolved)
        ChallengeType.SHAKE -> ShakeChallenge(challenge.shakeCount, onSolved)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun JapaneseChallenge(questions: List<JaWord>, reverse: Boolean = false, useKeypad: Boolean = false, onSolved: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (!useKeypad) { focusRequester.requestFocus(); keyboardController?.show() } }
    val question = questions.getOrNull(index) ?: return onSolved()

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (questions.size > 1) {
            Text(
                "${index + 1} / ${questions.size}",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            if (reverse) question.meaning else question.kana,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(if (reverse) "type the romaji" else "${question.meaning} · type the romaji", color = Color.White.copy(alpha = 0.55f))
        Spacer(Modifier.height(20.dp))
        if (useKeypad) {
            LockInputDisplay(input, "type the romaji")
            Spacer(Modifier.height(12.dp))
            LockKeypad(numeric = false, onKey = { input += it; error = false }, onBackspace = { if (input.isNotEmpty()) input = input.dropLast(1); error = false })
        } else {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = false
                },
                singleLine = true,
                isError = error,
                modifier = Modifier.fillMaxWidth(0.85f).focusRequester(focusRequester),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    cursorColor = MaterialTheme.colorScheme.primary
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (normalizeRomaji(input) == normalizeRomaji(question.romaji)) {
                    if (index == questions.lastIndex) {
                        onSolved()
                    } else {
                        index++
                        input = ""
                        error = false
                    }
                } else {
                    error = true
                }
            }
        ) { Text(if (index == questions.lastIndex) "Unlock" else "Next") }
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text("Not quite - try again", color = Color(0xFFFF6B6B))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AnkiChallenge(questions: List<com.asa.alarm.challenge.AnkiQuestion>, useKeypad: Boolean = false, onSolved: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val question = questions.getOrNull(index) ?: return onSolved()
    val isChoice = question.choices.isNotEmpty()
    LaunchedEffect(Unit) { if (!isChoice && !useKeypad) { focusRequester.requestFocus(); keyboardController?.show() } }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (questions.size > 1) {
            Text(
                "${index + 1} / ${questions.size}",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            question.prompt,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        if (isChoice) {
            question.choices.forEach { choice ->
                Button(
                    onClick = {
                        error = false
                        if (choice == question.answer) {
                            if (index == questions.lastIndex) onSolved() else { index++; input = "" }
                        } else error = true
                    },
                    modifier = Modifier.fillMaxWidth(0.85f).padding(vertical = 4.dp)
                ) { Text(choice) }
            }
        } else {
            if (useKeypad) {
                LockInputDisplay(input, "type the answer")
                Spacer(Modifier.height(12.dp))
                LockKeypad(numeric = false, onKey = { input += it; error = false }, onBackspace = { if (input.isNotEmpty()) input = input.dropLast(1); error = false })
            } else {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = false },
                    singleLine = true,
                    isError = error,
                    modifier = Modifier.fillMaxWidth(0.85f).focusRequester(focusRequester),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = Color.White.copy(alpha = 0.3f), cursorColor = MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (normalizeRomaji(input) == normalizeRomaji(question.answer)) {
                        if (index == questions.lastIndex) onSolved() else { index++; input = ""; error = false }
                    } else error = true
                }
            ) { Text(if (index == questions.lastIndex) "Unlock" else "Next") }
        }
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text("Not quite - try again", color = Color(0xFFFF6B6B))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TextChallenge(
    prompt: String,
    hint: String,
    check: (String) -> Boolean,
    onSolved: () -> Unit,
    numeric: Boolean = false,
    useKeypad: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (!useKeypad) { focusRequester.requestFocus(); keyboardController?.show() } }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            prompt,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(hint, color = Color.White.copy(alpha = 0.55f))
        Spacer(Modifier.height(20.dp))
        if (useKeypad) {
            LockInputDisplay(input, hint)
            Spacer(Modifier.height(12.dp))
            LockKeypad(numeric = numeric, onKey = { input += it; error = false }, onBackspace = { if (input.isNotEmpty()) input = input.dropLast(1); error = false })
        } else {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = false
                },
                singleLine = true,
                isError = error,
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(0.85f).focusRequester(focusRequester),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    cursorColor = MaterialTheme.colorScheme.primary
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { if (check(input)) onSolved() else error = true }) { Text("Unlock") }
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text("Not quite - try again", color = Color(0xFFFF6B6B))
        }
    }
}

/**
 * In-app keypad for typing challenges while the phone is locked.
 * Android blocks the system keyboard (IME) over a secure lockscreen, but plain
 * button taps reach a showWhenLocked activity — so the challenge stays solvable
 * without unlocking the phone.
 */
@Composable
private fun LockInputDisplay(text: String, placeholder: String) {
    Box(
        Modifier.fillMaxWidth(0.85f).clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            if (text.isEmpty()) placeholder else text,
            color = if (text.isEmpty()) Color.White.copy(alpha = 0.40f) else Color.White,
            fontSize = 20.sp
        )
    }
}

@Composable
private fun LockKeypad(numeric: Boolean, onKey: (String) -> Unit, onBackspace: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(0.92f)
    ) {
        if (numeric) {
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { ch -> KeyButton(ch.toString(), Modifier.weight(1f)) { onKey(ch.toString()) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("0", Modifier.weight(1f)) { onKey("0") }
                KeyButton("⌫", Modifier.weight(2f)) { onBackspace() }
            }
        } else {
            listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEachIndexed { idx, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { ch -> KeyButton(ch.toString(), Modifier.weight(1f)) { onKey(ch.toString()) } }
                    if (idx == 2) KeyButton("⌫", Modifier.weight(1.6f)) { onBackspace() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("space", Modifier.weight(1f)) { onKey(" ") }
            }
        }
    }
}

@Composable
private fun KeyButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF2A2F36),
            contentColor = Color.White
        )
    ) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun HoldChallenge(seconds: Int, onSolved: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(holding) {
        if (!holding) {
            progress = 0f
            return@LaunchedEffect
        }
        val step = 100L
        val inc = step / 1000f / seconds
        while (progress < 1f) {
            delay(step)
            progress = (progress + inc).coerceAtMost(1f)
        }
        onSolved()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Hold the button for $seconds seconds", color = Color.White)
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .size(130.dp)
                .clip(CircleShape)
                .background(
                    if (holding) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        holding = true
                        waitForUpOrCancellation()
                        holding = false
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text("HOLD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(0.7f))
    }
}

@Composable
private fun ShakeChallenge(target: Int, onSolved: () -> Unit) {
    val context = LocalContext.current
    var shakes by remember { mutableIntStateOf(0) }
    var lastShake by remember { mutableLongStateOf(0L) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (abs(magnitude) > 8f && now - lastShake > 350) {
                    lastShake = now
                    shakes++
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(listener) }
    }
    LaunchedEffect(shakes) {
        if (shakes >= target) onSolved()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Shake the phone", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(16.dp))
        Text(
            "${(target - shakes).coerceAtLeast(0)} more",
            fontSize = 40.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { (shakes.toFloat() / target).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(0.6f)
        )
    }
}
