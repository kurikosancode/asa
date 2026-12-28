package com.asa.alarm

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asa.alarm.alarm.AlarmScheduler
import com.asa.alarm.data.RepoHolder
import com.asa.alarm.ui.AppRoot
import com.asa.alarm.ui.AsaTheme
import com.asa.alarm.ui.LocalStrings
import com.asa.alarm.ui.MainViewModel
import com.asa.alarm.ui.stringsFor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialDay = intent.getIntExtra("edit_day", -1).takeIf { it in 0..6 }
        when (intent.getStringExtra("shortcut")) {
            "nap20", "nap60" -> {
                val minutes = if (intent.getStringExtra("shortcut") == "nap60") 60L else 20L
                val label = if (minutes == 60L) "Nap 1h" else "Nap 20m"
                RepoHolder.repo.addOneOff(System.currentTimeMillis() + minutes * 60 * 1000L, label)
                AlarmScheduler.reschedule(applicationContext, RepoHolder.repo.state.value)
                Toast.makeText(this, "$label alarm set", Toast.LENGTH_SHORT).show()
            }
            "test" -> {
                AlarmScheduler.scheduleTest(this)
                Toast.makeText(this, "Test alarm in 1 minute", Toast.LENGTH_SHORT).show()
            }
        }
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            AsaTheme {
                CompositionLocalProvider(LocalStrings provides stringsFor(state.settings.japaneseUi)) {
                    AppRoot(vm, initialDay = initialDay)
                }
            }
        }
    }
}
