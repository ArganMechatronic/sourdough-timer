# Crumb iOS Setup, Signing & Deployment Guide

Crumb's iOS client is built with **Swift 5.9+**, **SwiftUI (iOS 17+)**, **XcodeGen**, and a pure-Swift domain package (`ios/Packages/CrumbCore`).

All Apple Developer Team IDs, bundle identifiers, and Google OAuth iOS credentials are **strictly parameterized** via `.xcconfig` files — zero secrets are committed to Git or CI.

---

## 1. Prerequisites
- **macOS** with **Xcode 16+** (iOS 17+ SDK)
- **XcodeGen** (`brew install xcodegen`)
- Optional for Linux/macOS domain testing: Swift 5.9+ toolchain (`swift test` in `ios/Packages/CrumbCore`)

---

## 2. Quick Start (Simulator / Local Development)

1. Generate the Xcode project from `ios/project.yml`:
   ```bash
   cd ios
   xcodegen generate
   ```
2. Open `ios/CrumbApp.xcodeproj` in Xcode, select the **CrumbApp** scheme and an iPhone Simulator, and press **Cmd+R**.
3. Without any `Signing.xcconfig`, Xcode uses `ios/Config/Base.xcconfig` (valid placeholder OAuth URL scheme and empty team ID for simulator builds).
4. **Core baking works 100% offline without signing in.**

---

## 3. Parameterized Signing for Personal / Family iPhones (`Signing.xcconfig`)

1. Copy the template:
   ```bash
   cp ios/Config/Signing.xcconfig.example ios/Config/Signing.xcconfig
   ```
   (`ios/Config/Signing.xcconfig` is listed in `.gitignore` and will never be committed.)
2. Edit `ios/Config/Signing.xcconfig`:
   ```xcconfig
   DEVELOPMENT_TEAM = YOUR_10_CHAR_TEAM_ID
   PRODUCT_BUNDLE_IDENTIFIER = com.yourname.crumb.sourdough
   GOOGLE_IOS_CLIENT_ID = your-ios-client-id.apps.googleusercontent.com
   GOOGLE_IOS_URL_SCHEME = com.googleusercontent.apps.your-ios-client-id
   ```
3. Regenerate the project if you changed build-setting bindings and run on your connected iPhone:
   ```bash
   cd ios && xcodegen generate && open CrumbApp.xcodeproj
   ```

> **Note on Personal (Free) Apple Accounts vs Paid Apple Developer Program**:
> - A free Apple ID works for installing directly via USB to your personal/family iPhones (apps expire every 7 days and require re-running from Xcode; Time-Sensitive Notifications entitlement is restricted on free provisioning profiles, though standard local notifications still work).
> - A paid Apple Developer membership ($99/year) enables 1-year provisioning, **TestFlight** distribution for family members (up to 100 internal/external testers without 7-day expiry), and App Store release.

---

## 4. Optional Google Sign-In Setup (iOS OIDC PKCE)

Crumb uses `ASWebAuthenticationSession` with OAuth 2.0 PKCE directly against Google's OIDC endpoints (zero third-party binary SDK lock-in).

1. In [Google Cloud Console](https://console.cloud.google.com/) -> **APIs & Services -> Credentials**:
   - Create an **OAuth client ID** of type **iOS**.
   - Enter your `PRODUCT_BUNDLE_IDENTIFIER` (e.g., `com.yourname.crumb.sourdough`).
2. Copy the **Client ID** (e.g. `123456-abcdef.apps.googleusercontent.com`) and the **iOS URL scheme** (reversed client ID, `com.googleusercontent.apps.123456-abcdef`) into `ios/Config/Signing.xcconfig`.
3. On your `sourdough-server` host, include the same iOS Client ID in `GOOGLE_CLIENT_IDS` (comma-separated alongside your Android/Web Client IDs) so the server accepts ID tokens issued to the iOS app.

---

## 5. Connecting to `sourdough-server` (LAN / HTTPS)

1. `CrumbApp/Resources/Info.plist` enables `NSAllowsLocalNetworking = true` and `NSLocalNetworkUsageDescription` so the app can reach your home server over LAN IP (e.g. `http://192.168.1.42:8765`) or `.local` hostname without weakening App Transport Security for public internet traffic.
2. In Crumb iOS -> **Settings (gear icon)** -> **Server URL**, enter your server's LAN address (`http://<host-lan-ip>:8765`) and tap **Save & Test**.
3. For remote access outside your home Wi-Fi or App Store release, expose `sourdough-server` behind an HTTPS reverse proxy (e.g. Caddy, Nginx, or Tailscale Funnel) using `https://...`.

---

## 6. Automated CI & Public Release Checklist (TestFlight / App Store)

- **CI**: `.github/workflows/build-ios.yml` runs `swift test` on `CrumbCore`, `xcodegen generate`, `plutil -lint`, and `xcodebuild test` (`CODE_SIGNING_ALLOWED=NO`) on `macos-15`.
- **Before TestFlight / App Store submission**:
  1. Set a unique `PRODUCT_BUNDLE_IDENTIFIER` and paid `DEVELOPMENT_TEAM` in `Signing.xcconfig` (or CI Xcode Cloud / Fastlane `match` secrets).
  2. Supply a 1024×1024 PNG app icon in `ios/CrumbApp/Resources/Assets.xcassets/AppIcon.appiconset/`.
  3. Archive (`Product -> Archive`) in Xcode and upload to App Store Connect for internal family TestFlight or App Review.
