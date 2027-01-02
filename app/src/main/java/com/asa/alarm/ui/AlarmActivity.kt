package com.asa.alarm.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            keyguard.requestDismissKeyguard(this, null)
        }
        val label = intent.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty()
        val snoozeCount = intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, 0)
        val scheduledAt = intent.getLongExtra(AlarmReceiver.EXTRA_SCHEDULED_AT, 0L)
        setContent {
            AsaTheme(dark = true) {
                AlarmScreen(
                    label = label,
                    snoozeCount = snoozeCount,
                    ringKey = scheduledAt,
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
fun AlarmScreen(label: String, snoozeCount: Int, ringKey: Long = 0L, onSnooze: (Int?) -> Unit, onDismiss: (ChallengeType) -> Unit) {
    val fullState = RepoHolder.repo.state.collectAsStateWithLifecycle().value
    val settings = fullState.settings
    val ankiCards = if (settings.japaneseSource == "ANKI") {
        fullState.ankiDecks.firstOrNull { it.id == settings.ankiDeckId }?.cards ?: emptyList()
    } else emptyList()
    val ankiMode = fullState.ankiDecks.firstOrNull { it.id == settings.ankiDeckId }?.mode ?: "TYPE"
    val photoRef = remember(settings.photoRefBase64) {
        settings.photoRefBase64?.let { encoded ->
            runCatching {
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
    val challenge = remember(snoozeCount, ringKey) {
        generateChallenge(
            settings.challenges, snoozeCount, settings.japaneseLevel, settings.japaneseQuestions,
            mercyRule = settings.mercyRule,
            ankiCards = ankiCards,
            ankiMode = ankiMode,
            japaneseReverse = settings.japaneseReverse,
            walkBaseMeters = settings.walkMeters,
            customPhrase = settings.customPhrase,
            hasPhotoRef = settings.photoRefBase64 != null
        )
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
            ChallengeContent(challenge, photoRef, onSolved = { onDismiss(challenge.type) })
            Spacer(Modifier.weight(1f))
            if (!settings.strictMode) {
                OutlinedButton(
                    onClick = { onSnooze(null) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Snooze ${settings.snoozeMinutes} min") }
            }
        }
    }
}

@Composable
private fun ChallengeContent(challenge: Challenge, photoRef: Bitmap?, onSolved: () -> Unit) {
    when (challenge.type) {
        ChallengeType.PHRASE -> TextChallenge(
            prompt = challenge.prompt,
            hint = "Type it exactly",
            check = { it.trim().equals(challenge.answer, ignoreCase = true) },
            onSolved = onSolved
        )
        ChallengeType.MATH -> TextChallenge(
            prompt = challenge.prompt,
            hint = "Type the result",
            check = { it.trim() == challenge.answer },
            onSolved = onSolved,
            numeric = true
        )
        ChallengeType.JAPANESE -> {
            if (challenge.ankiQuestions.isEmpty()) JapaneseChallenge(challenge.jaQuestions, challenge.reverse, onSolved)
            else AnkiChallenge(challenge.ankiQuestions, onSolved)
        }
        ChallengeType.HOLD -> HoldChallenge(challenge.holdSeconds, onSolved)
        ChallengeType.SHAKE -> ShakeChallenge(challenge.shakeCount, onSolved)
        ChallengeType.WALKING -> WalkingChallenge(challenge.walkMeters, onSolved)
        ChallengeType.PHOTO -> PhotoChallenge(photoRef, onSolved)
    }
}

@Composable
private fun JapaneseChallenge(questions: List<JaWord>, reverse: Boolean = false, onSolved: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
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
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                error = false
            },
            singleLine = true,
            isError = error,
            modifier = Modifier.fillMaxWidth(0.85f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                cursorColor = MaterialTheme.colorScheme.primary
            )
        )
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

@Composable
private fun AnkiChallenge(questions: List<com.asa.alarm.challenge.AnkiQuestion>, onSolved: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val question = questions.getOrNull(index) ?: return onSolved()
    val isChoice = question.choices.isNotEmpty()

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
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = false },
                singleLine = true,
                isError = error,
                modifier = Modifier.fillMaxWidth(0.85f),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = Color.White.copy(alpha = 0.3f), cursorColor = MaterialTheme.colorScheme.primary)
            )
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

@Composable
private fun TextChallenge(
    prompt: String,
    hint: String,
    check: (String) -> Boolean,
    onSolved: () -> Unit,
    numeric: Boolean = false
) {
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
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                error = false
            },
            singleLine = true,
            isError = error,
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(0.85f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                cursorColor = MaterialTheme.colorScheme.primary
            )
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { if (check(input)) onSolved() else error = true }) { Text("Unlock") }
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text("Not quite - try again", color = Color(0xFFFF6B6B))
        }
    }
}

@Composable
private fun WalkingChallenge(targetMeters: Int, onSolved: () -> Unit) {
    val context = LocalContext.current

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasLocationPermission()) }
    var walked by remember { mutableFloatStateOf(0f) }
    var hasFix by remember { mutableStateOf(false) }
    var locationOff by remember { mutableStateOf(false) }
    var stepsWalked by remember { mutableFloatStateOf(0f) }
    var stepSensorMissing by remember { mutableStateOf(false) }
    var stepPermNeeded by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> granted = result.values.any { it } }

    DisposableEffect(granted) {
        val lm = if (granted) context.getSystemService(LocationManager::class.java) else null
        if (lm == null) {
            onDispose { }
        } else {
            var last: Location? = null
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    val prev = last
                    if (prev != null) {
                        val d = prev.distanceTo(loc)
                        // Ignore GPS jitter (<2m) and teleports (>50m in one update).
                        if (d in 2f..50f) walked += d
                    }
                    last = loc
                    hasFix = true
                    locationOff = false
                }

                override fun onProviderEnabled(provider: String) {
                    locationOff = false
                }

                override fun onProviderDisabled(provider: String) {
                    // Re-check: another provider may still be live.
                    locationOff = !lm.allProviders.any { lm.isProviderEnabled(it) }
                }
            }
            fun tryRegister(provider: String): Boolean = try {
                lm.getLastKnownLocation(provider)?.let { last = it }
                lm.requestLocationUpdates(provider, 2000L, 1f, listener, Looper.getMainLooper())
                true
            } catch (e: SecurityException) {
                false
            } catch (e: IllegalArgumentException) {
                false
            }
            // Register on every provider we can: requesting GPS alone while only
            // Approximate permission was granted throws SecurityException on many
            // OEMs (Infinix included), which previously left the screen stuck.
            var anyProvider = false
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                if (lm.isProviderEnabled(p) && tryRegister(p)) anyProvider = true
            }
            if (!anyProvider) {
                // All providers disabled right now (Location toggle off): keep the
                // listener registered so turning Location on mid-ring starts fixes.
                for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                    tryRegister(p)
                }
                locationOff = true
            }
            onDispose { lm.removeUpdates(listener) }
        }
    }

    // Steps: hardware counter first, accelerometer fallback second. The accel
    // path needs no permission at all, which matters on OEMs that gate the
    // counter behind ACTIVITY_RECOGNITION.
    var stepPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 29 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        )
    }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val counter = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseline: Float? = null
        val counterListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val total = event.values[0]
                val base = baseline
                if (base == null) baseline = total
                else stepsWalked = maxOf(stepsWalked, (total - base).coerceAtLeast(0f) * 0.75f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        // Accelerometer step detector: magnitude crossing a walking threshold with cooldown.
        var lastStepAt = 0L
        var accelSteps = 0f
        val accelListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]; val y = event.values[1]; val z = event.values[2]
                val mag = kotlin.math.sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (mag > 2.5f && now - lastStepAt > 300L) {
                    lastStepAt = now
                    accelSteps += 0.75f
                    stepsWalked = maxOf(stepsWalked, accelSteps)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        var usingCounter = false
        if (counter != null && sm.registerListener(counterListener, counter, SensorManager.SENSOR_DELAY_UI)) {
            usingCounter = true
        }
        if (!usingCounter && accel != null) {
            sm.registerListener(accelListener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        if (counter == null && accel == null) stepSensorMissing = true
        onDispose {
            sm?.unregisterListener(counterListener)
            sm?.unregisterListener(accelListener)
        }
    }
    val stepPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok -> stepPermissionGranted = ok }

    val totalWalked = maxOf(walked, stepsWalked)
    LaunchedEffect(totalWalked) {
        if ((hasFix && walked >= targetMeters) || stepsWalked >= targetMeters) onSolved()
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Walk", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text(
            "${totalWalked.toInt()}m / ${targetMeters}m",
            fontSize = 40.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                stepSensorMissing && !hasFix -> "No GPS fix and no step sensor on this device — turn Location on and go outside."
                locationOff && !hasFix -> "Location is off — turn on Location (steps still count if supported)."
                !granted -> "Counting steps. Grant location for GPS distance too."
                !hasFix -> "Finding GPS… keep walking (steps count in the meantime)."
                else -> "Keep walking to dismiss"
            },
            color = Color.White.copy(alpha = 0.55f)
        )
        if (stepSensorMissing && !hasFix) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }) { Text("Open location settings") }
        }
        if (!hasFix && Build.VERSION.SDK_INT >= 29 && !stepPermissionGranted && !stepSensorMissing) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { stepPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) {
                Text("Allow step counting")
            }
        }
        if (!granted) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }) { Text("Allow location") }
            TextButton(onClick = {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}")
                    )
                )
            }) { Text("Open app settings") }
        }
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(
            progress = { (totalWalked / targetMeters).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(0.7f)
        )
    }
}

@Composable
private fun PhotoChallenge(reference: Bitmap?, onSolved: () -> Unit) {
    var error by remember { mutableStateOf(false) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null && reference != null) {
            if (com.asa.alarm.challenge.photoMatches(bmp, reference)) onSolved() else error = true
        }
    }
    // No reference photo (cleared mid-ring): never trap the user.
    LaunchedEffect(reference) { if (reference == null) onSolved() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Match the photo", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        if (reference != null) {
            Image(
                bitmap = reference.asImageBitmap(),
                contentDescription = "Reference photo",
                modifier = Modifier.fillMaxWidth(0.7f).height(180.dp).clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.height(16.dp))
        }
        Text(
            if (error) "Doesn't match — try again" else "Take a photo like the reference",
            color = if (error) Color(0xFFFF6B6B) else Color.White.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { error = false; cameraLauncher.launch(null) }) { Text("Take photo") }
    }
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
