package com.asa.alarm.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

data class UiStrings(
    val week: String,
    val profiles: String,
    val history: String,
    val settings: String,
    val nextAlarm: String,
    val noAlarm: String,
    val off: String,
    val addAlarm: String,
    val editAlarms: String,
    val skipNext: String,
    val unskipNext: String,
    val skipToday: String,
    val unskipToday: String,
    val savedTimes: String
)

val EN = UiStrings(
    week = "Week", profiles = "Profiles", history = "History", settings = "Settings",
    nextAlarm = "Next alarm", noAlarm = "No alarm set", off = "Off",
    addAlarm = "Add alarm", editAlarms = "Edit alarms",
    skipNext = "Skip next alarm", unskipNext = "Unskip next alarm",
    skipToday = "Skip today", unskipToday = "Unskip today", savedTimes = "Saved times"
)

val JA = UiStrings(
    week = "週間", profiles = "プロフィール", history = "履歴", settings = "設定",
    nextAlarm = "次のアラーム", noAlarm = "アラームなし", off = "オフ",
    addAlarm = "アラームを追加", editAlarms = "アラームを編集",
    skipNext = "次のアラームをスキップ", unskipNext = "スキップを取り消す",
    skipToday = "今日はスキップ", unskipToday = "スキップを取り消す", savedTimes = "保存した時刻"
)

val LocalStrings = staticCompositionLocalOf { EN }

@Composable
fun stringsFor(japaneseUi: Boolean): UiStrings = if (japaneseUi) JA else EN
