# Asa (朝)

A minimal Android alarm app built around a **weekly wake schedule** instead of a messy alarm list.

## Why

Most alarm apps make you manage a pile of individual alarms. Asa treats your week as one grid: each day has a time (or several), tap a day to change it, and profiles let you swap the whole week in one tap.

## Features

- **Weekly schedule** - Monday to Sunday, one screen, tap a day to edit
- **Multiple alarms per day** - with per-alarm toggles, labels, and sounds
- **Profiles** - reusable templates like School / Vacation / Weekend; apply one (labels and sounds preserved) and keep editing
- **Time library** - save times you reuse ("School 6:30 AM") and apply them with one tap
- **Skip next / Skip today** - one-off skips without touching the schedule
- **Rings until dismissed** - looping sound until you snooze (with presets) or solve the challenge
- **Dismiss challenges** - type a phrase, math, hold the button, shake the phone, or a Japanese quiz (N5/N4, kana -> romaji, optional reverse mode)
- **Anki decks** - import an Anki plain-text export and dismiss with your own cards (type-answer or multiple choice)
- **Mercy rule** - challenge difficulty caps after 3 snoozes (toggleable)
- **Custom sounds** - global or per-alarm system tones or your own audio file, volume ramp, vibration
- **Nap tile** - Quick Settings tile for a 20-minute nap; doubles as an emergency stop while ringing
- **Reliability** - watchdog retry if the ringing service is killed, missed-alarm detection, full ring history log, in-app emergency stop, copyable diagnostics
- **Home-screen widget** - next alarm + the full week at a glance, tap a day to edit it
- **Stats** - dismissals, snoozes, and which challenge got you up
- **Backup / restore** - export your schedule and profiles as JSON
- **Display options** - 24-hour time and a Japanese UI

## Tech

- Kotlin + Jetpack Compose (Material 3)
- `AlarmManager.setAlarmClock()` for exact alarms
- Foreground service + full-screen notification for ringing
- DataStore (JSON via kotlinx.serialization) for persistence
- minSdk 26, targetSdk 34

## Build

Requirements: JDK 17+, Android SDK (compile SDK 34).

```sh
./gradlew :app:assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`. Or just open the project in Android Studio and press Run.

## Permissions

Asa asks for notifications, exact alarms and full-screen intents so the alarm actually rings on time - all handled in-app via the setup wizard and the Settings tab.
