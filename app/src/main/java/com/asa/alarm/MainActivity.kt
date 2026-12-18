package com.asa.alarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asa.alarm.ui.Accent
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
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val accent = runCatching { Accent.valueOf(state.settings.accent) }.getOrDefault(Accent.BLUE)
            AsaTheme(accent = accent) {
                CompositionLocalProvider(LocalStrings provides stringsFor(state.settings.japaneseUi)) {
                    AppRoot(vm, initialDay = initialDay)
                }
            }
        }
    }
}
