# Crumb — Sourdough Baking Companion

**"Make loaf, not war"**

A clean, offline-first native **Android** (Kotlin + Jetpack Compose / Material 3) and **iOS** (SwiftUI + `CrumbCore`) sourdough baking app with reliable lock-screen alarms, dynamic Q10 bulk fermentation timing, multi-bake & per-loaf fridge splitting, expanded bake analytics, optional Google-authenticated leaderboards & Family Sharing, and an instant **FR / EN** language toggle.

## Key Features
- **X-Style Minimalist Divider UI**: Flat, calm sections separated by subtle horizontal dividers (zero cluttered card boxes), with **System / Light / Dark** themes and optional **Christmas mode**.
- **6-Stage Bake Workflow**: Preparation (optional 20m autolyse), Bulk Fermentation (6 stretch-and-folds + end milestone), Shaping (with theoretical per-loaf dough weight readout), Cold Proof (Banneton & Fridge chronometer with 8h–24h target window), Continuous 3-Phase Oven Baking (Closed / Open / Upside Down + overtime safety alarm & live `+/-1 min` phase adjustments), and Wire-Rack Cooling.
- **Dynamic Bulk Fermentation**: Adapts bulk duration and remaining fold milestones using piecewise Q10 integration over temperature samples and 12-hour Open-Meteo kitchen forecasts, refreshing on bulk start, stretch-and-fold checks, and every 15 minutes (or manually via `-1°C / +1°C` in bulk).
- **Multi-Bake & Per-Loaf Fridge Splitting**: Run up to 12 concurrent bakes independently and pull 1 loaf at a time from a multi-loaf cold proof into the oven without double-counting flour or ingredients in analytics.
- **Expanded Bake Statistics**: Weekly streaks & cadence, weekly loaf output chart, flour weight chart, temperature vs. bulk duration velocity, cold-proof window distribution, single vs. multi-loaf breakdown, hydration sweet spot, outcomes, and synced loaf photos.
- **Optional Google Sign-In, Leaderboards & Family Sharing**: Core baking and local sync work 100% offline without signing in. Optionally sign in with Google (no passwords stored) to join leaderboards (`All / 30d / 7d`), view other bakers' opt-in stats, or share active bakes, stretch-and-folds, timers, and oven adjustments in real time with your Family via invite code.
- **Reliable Native Alarms & Reboot Recovery**: Android uses `AlarmManager` (`setExactAndAllowWhileIdle`), foreground `AlarmPlaybackService` (`USAGE_ALARM`), persistent media-style ongoing timer notifications, `BootReceiver`, and daily starter feed reminders.

## Google Sign-In Configuration (Optional)
Core baking builds and runs with **zero credentials**. To enable Google Sign-In on Android:
1. Create a **Web application** and **Android** OAuth 2.0 Client ID in Google Cloud Console (see `../sourdough-server/docs/GOOGLE_AUTH_AND_FAMILY_SETUP.md`).
2. Add your Web Client ID to `local.properties` (gitignored) or as an environment variable before building:
   ```properties
   GOOGLE_WEB_CLIENT_ID=your-web-client-id.apps.googleusercontent.com
   ```
3. Configure matching `GOOGLE_CLIENT_IDS` in `../sourdough-server/.env` (or enable `CRUMB_ALLOW_DEV_MOCK_OAUTH=true` for local testing).

## Build & Test on Android

Requires **JDK 17** and **Android SDK (API 35)**.

```bash
# Run all JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Build debug APK (app/build/outputs/apk/debug/app-debug.apk)
./gradlew assembleDebug

# Install onto a connected device via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## iPhone / iOS App
The native SwiftUI iOS client lives in [`ios/`](ios/) with pure-Swift domain logic in `ios/Packages/CrumbCore`. See [`docs/IOS_SETUP.md`](docs/IOS_SETUP.md) for XcodeGen, parameterized signing (`Config/Signing.xcconfig`), Google OAuth iOS setup, and TestFlight/App Store instructions.
