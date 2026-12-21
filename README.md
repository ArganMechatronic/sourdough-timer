# Sourdough Timer (Fermentation au levain)

A clean, offline-first native Android app built with **Kotlin** and **Jetpack Compose (Material 3)** for tracking 5-hour sourdough bulk fermentation with reliable lock-screen alarms, persistent session state, an integrated Tom Cooks sourdough recipe tab, and an instant **FR / EN** language toggle.

## Features
- **Reliable native lock-screen alarms**: Uses `AlarmManager` (`setExactAndAllowWhileIdle`), `BroadcastReceiver`, a foreground `AlarmPlaybackService` on `AudioAttributes.USAGE_ALARM` + vibration, an `IMPORTANCE_HIGH` alarm notification channel with **Done** / **Silence** actions, and a full-screen lock-screen alarm screen (`AlarmActivity`).
- **Drift-free persistence & reboot recovery**: Persists timer state, folds, ingredients, loaf scale, language, and mute state in Jetpack **DataStore**. Elapsed/remaining times are always derived from wall-clock timestamps (`System.currentTimeMillis()`), and `BootReceiver` reschedules remaining alarms after device reboot.
- **5h Bulk Fermentation Timer**: 8 milestones (`+0h40` through `+5h00`), Start/Pause/Resume, Reset with confirmation dialog, **"Already started?"** quick-shift buttons (`-5m`, `-10m`, `-15m`, `-30m`, `-1h`), exact start-time picker (`HH:MM`), interactive checklist, Test Sound, and Mute toggle.
- **Tom Cooks Sourdough Recipe**: `1 loaf` / `2 loaves` (`1 pain` / `2 pains`) weight scaler, checkable ingredients, and 8 bilingual preparation steps with a quick jump to the Timer tab.

## Install on Android

### Option 1: Download from GitHub Actions (Recommended)
1. Push to `main` (or run the **Build Android Debug APK** workflow manually in GitHub Actions).
2. Open the completed workflow run and download the **`sourdough-timer-debug-apk`** artifact.
3. Unzip the archive and transfer `app-debug.apk` to your Android phone.
4. Open `app-debug.apk` on your phone (enable **"Install unknown apps"** if prompted) and tap **Install**.
5. On first launch, allow **Notifications** (and **Alarms & reminders** if prompted) so fold alerts ring reliably when the screen is locked.

### Option 2: Build Locally
Requires **JDK 17** and **Android SDK (API 35)**.

```bash
./gradlew assembleDebug
```

The APK is generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

To install directly onto a connected device via ADB:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
