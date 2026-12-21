# Sourdough Fermentation Timer & Recipe — Native Android App

Build a clean, offline-first native **Android app (Kotlin + Jetpack Compose)** for tracking sourdough bulk fermentation with reliable lock-screen alarms, full state persistence, an integrated recipe tab, a **French / English (FR/EN)** language toggle, and a **GitHub Actions** workflow that automatically builds a downloadable `.apk`.

## 1. Core Technical Requirements (Must-Haves)
- **Reliable lock-screen / background alarms**: Use `AlarmManager` (`setExactAndAllowWhileIdle`) + `BroadcastReceiver` + a high-priority alarm notification channel (`IMPORTANCE_HIGH`, alarm audio stream, vibration, full-screen intent / acknowledge action) so alerts ring reliably even when the phone is locked or the app is closed. Request `POST_NOTIFICATIONS` and exact alarm permissions cleanly on Android 13+.
- **Full state persistence**: Save session state (`status`, `startTimestamp`, `pausedElapsedMs`, checked folds, checked ingredients, loaf multiplier, selected language, mute state) in `DataStore` / `SharedPreferences`. Always compute elapsed/remaining time from wall-clock timestamps (`System.currentTimeMillis()`) so timers never drift and survive app closure or device reboot (`RECEIVE_BOOT_COMPLETED` to reschedule pending alarms).
- **Bilingual (FR / EN)**: In-app FR / EN toggle in the header that translates the entire UI, notification titles/bodies, and recipe content.

## 2. Timer Tab (5h Bulk Fermentation)
8 default milestones (300 minutes total):
1. `+0h40` (40 min) — Rabat 1 / Stretch & Fold 1
2. `+1h20` (80 min) — Rabat 2 / Stretch & Fold 2
3. `+2h00` (120 min) — Rabat 3 / Stretch & Fold 3
4. `+2h40` (160 min) — Rabat 4 / Stretch & Fold 4
5. `+3h20` (200 min) — Rabat 5 / Stretch & Fold 5
6. `+4h00` (240 min) — Rabat 6 / Stretch & Fold 6
7. `+4h40` (280 min) — Rabat 7 / Stretch & Fold 7
8. `+5h00` (300 min) — Fin de fermentation / End of Bulk Fermentation

Features:
- Large, kitchen-readable countdown to the next milestone + wall-clock time (`HH:MM`) + overall 5h progress bar (elapsed / remaining).
- **Start / Pause / Resume** and **Reset** (with confirmation dialog).
- **"Already started?" / "Déjà commencé ?"** quick-shift buttons (`-5m`, `-10m`, `-15m`, `-30m`, `-1h`) plus an exact start-time picker (`HH:MM`) that recalculates and reschedules remaining alarms without firing past ones.
- Interactive checklist of all 8 milestones showing wall-clock time, status (`Upcoming`, `Up next`, `Due now`, `Done`), and manual check-off.
- **Test sound** button, **Mute** toggle, and an active alarm banner / notification action (**Done / Silence**) to stop the alarm and mark the fold complete.

## 3. Recipe & Ingredients Tab (Tom Cooks Sourdough Recipe)
- **Loaf scaler**: `1 loaf` / `2 loaves` (`1 pain` / `2 pains`) scaling all weights automatically.
- **Checkable ingredients (per loaf)**:
  - `500g` flour (recommended: `230g` white wheat, `230g` wholemeal/spelt, `40g` rye)
  - `350–370g` room-temperature water
  - `11g` salt
  - `100g` active sourdough starter (prepared the same morning: `15–20g` mature starter + `50g` water + `50g` flour)
- **8 preparation steps** (in both FR and EN):
  1. Prepare starter: mix 15–20g mature starter + 50g water + 50g flour; ferment 4–5h to peak.
  2. Mix dough (autolyse): mix flour, water, and salt until homogeneous; rest 15–30 min.
  3. Incorporate starter: add 100g active starter and mix well.
  4. Bulk fermentation & folds (5h): ferment 5h with folds every 40 min (include a quick button to jump to the Timer tab).
  5. Shaping: shape into a ball, rest, shape a second time; place in a floured banneton (rice flour preferred).
  6. Cold proof: refrigerate overnight (8–24h).
  7. Baking: preheat oven to 260°C with a Dutch oven inside; transfer dough, score, bake 20 min covered, then uncover and bake 20–30 min at 240°C until golden.
  8. Cooling: cool on a wire rack for at least 1 hour before slicing.

## 4. Design & CI/CD
- Warm, high-contrast artisan bakery palette (cream `#FAF6F0`, warm brown `#2C1E16`, crust amber `#B86B27`, sage green `#2F7347`, terracotta alert `#C4452B`) with large tabular countdown numbers.
- Include `.github/workflows/build-apk.yml` using JDK 17 + Gradle (`./gradlew assembleDebug`) to build and upload the `.apk` as a GitHub Actions artifact on every push to `main`.
