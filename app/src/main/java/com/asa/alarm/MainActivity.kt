package com.asa.alarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asa.alarm.ui.AppRoot
import com.asa.alarm.ui.AsaTheme
import com.asa.alarm.ui.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialDay = intent.getIntExtra("edit_day", -1).takeIf { it in 0..6 }
        setContent {
            AsaTheme {
                val vm: MainViewModel = viewModel()
                AppRoot(vm, initialDay = initialDay)
            }
        }
    }
}
