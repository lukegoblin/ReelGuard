# ReelGuard

ReelGuard is a free, offline, zero-tracking Android app (Kotlin + Jetpack Compose + Material 3) that removes and blocks Instagram Reels, non-friend homepage Reels, and Facebook Reels directly inside the official Play Store apps without patching APKs or requiring root.

## Core Architecture ("Zero-Patch Native Illusion" Engine)

`ReelBlockerService` extends `AccessibilityService` and is strictly scoped in `res/xml/accessibility_service_config.xml` to `com.instagram.android`, `com.facebook.katana`, and `com.facebook.lite`. The app requests **zero internet permission**.

1. **Zero-Flash Reels Tab Masking:** Locates the Reels / Video tab bounds in Instagram's or Facebook's navigation bar and pins a system-theme-aware `TYPE_ACCESSIBILITY_OVERLAY` window (`FLAG_NOT_FOCUSABLE`, touch-absorbing) directly over that `Rect`. Supports a 1-tap **"Friends"** / **"Feeds"** pivot pill or a silent blank dead zone.
2. **Auto-Pivot to Chronological Feeds:**
   - **Instagram:** Once per session on Home, shows a brief themed curtain, taps the top-left Instagram logo, waits ~210 ms, clicks **Following**, and dismisses the curtain.
   - **Facebook:** Optional per-session auto-click of the **Feeds** tab on launch.
3. **Safety-Net Blocking & 12-Second DM Grace Window:** Detects selected Reels/Video/Explore tabs and fullscreen players (`clips_viewer_view_pager`, `reels_viewer_container`, `fb_shorts`, plus label heuristics) and exits cleanly to Home/Feeds or `GLOBAL_ACTION_BACK`, while keeping a 12-second grace window for Reels opened from Instagram DMs.
4. **Friend / Family / Community-Safe Homepage Filtering:** Scans feed cards for inline Reels, `"Reels and short videos"` shelves, and user-editable keywords while allowing friend Reels and joined Facebook group videos unless strict "Hide ALL Homepage Reels" mode is active. Supports **Auto-Scroll Past** (`GestureDescription`), **Overlay Shield** (non-touchable `TYPE_ACCESSIBILITY_OVERLAY`), and **Back Out** (`GLOBAL_ACTION_BACK`) with a 250–1500 ms cooldown.
5. **Throttled Live UI Debug Inspector:** Captures visible View IDs, text, content descriptions, bounds, and selection flags every 1.5 seconds into `SharedPreferences`.

## Setup on Android 13+

1. Install `ReelGuard-debug.apk`.
2. Open **ReelGuard** → tap **Open Accessibility Settings** → **Installed Apps** → **ReelGuard** → turn **ON**.
3. If the toggle is greyed out on Android 13+, tap **App Info (Android 13+)** in ReelGuard → tap the **⋮** menu → **Allow restricted settings**, then return to Accessibility Settings.

## Building

```bash
./gradlew assembleDebug
```

A GitHub Actions workflow is included at `.github/workflows/build-apk.yml` to build and upload `ReelGuard-debug.apk` directly as a non-archived artifact.
