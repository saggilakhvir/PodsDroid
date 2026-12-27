# Google Play Store Listing & Submission Checklist

## Recommended Store Metadata
- **App name (≤30 chars):** `PodsDroid — Earbud Companion`
  *(Avoid putting Apple trademarks like "AirPods" in the app title.)*
- **Package ID (`applicationId`):** `com.podsdroid.app`
- **Version:** `1.0.0` (`versionCode 2`)
- **Category:** Tools (or Music & Audio)
- **Short description (≤80 chars):**
  `Live battery levels, ANC/Transparency modes, auto play/pause & home widget.`
- **Full description:**
  > PodsDroid is a clean, lightweight companion app for wireless earbuds on Android.
  >
  > Features:
  > - Live Left, Right, and Charging Case battery percentages (1% precision over AAP when supported by your device, or BLE proximity fallback)
  > - Switch between Off, Noise Cancellation, Transparency, and Adaptive listening modes (shows only modes supported by your connected model)
  > - iPhone-style One-Bud ANC lock with one-tap enable
  > - Conversation Awareness volume ducking with smooth 2-second auto-restore
  > - Automatic play/pause when removing both earbuds and reinserting
  > - Live Android Spatial Audio, Head Tracking, and Dolby Atmos status monitor with quick link to system Sound settings
  > - Interactive Light & Dark UI with 3D hero banner, pod detail sheets, and resizable 4×1 home-screen widget
  > - Demo / Preview mode to explore the interface anytime
  >
  > Privacy first: No ads, no trackers, no internet permission, and zero data collected.
  >
  > Compatibility notes:
  > - Full noise control and 1% battery require a device whose Bluetooth stack allows L2CAP PSM 0x1001.
  > - Dolby Atmos and Spatial Audio effects are managed by your phone's OS audio settings.
  > - Disclaimer: PodsDroid is an independent app and is not affiliated with or endorsed by Apple Inc.

## Data Safety Form Answers
- Does your app collect or share any required user data types? **No**
- Does your app contain ads? **No**
- Target audience: **All ages (13+ recommended)**

## Required Assets Before Uploading to Play Console
1. **App bundle (`.aab`)**: `app/build/outputs/bundle/release/app-release.aab` (signed with `app/upload-keystore.jks` — **back up `app/upload-keystore.jks` and `keystore.properties` securely; never lose them or commit them to Git!**).
2. **Hi-res app icon:** `512 × 512` PNG (no alpha).
3. **Feature graphic:** `1024 × 500` PNG/JPEG.
4. **Phone screenshots:** At least 2 screenshots (recommended: Overview Light, Overview Dark, Controls / Capabilities, Spatial & Dolby card).
5. **Privacy Policy URL:** Enable GitHub Pages (or link raw `PRIVACY_POLICY.md`) after pushing to GitHub.

## Important Policy Warning (Review Before Submitting)
- PodsDroid uses **`org.lsposed.hiddenapibypass:hiddenapibypass`** and reflection on `BluetoothSocket` / `BluetoothDevice.getBatteryLevel()` to access Apple's L2CAP PSM `0x1001` control channel and standard HFP battery.
- Google Play Console automated reviews **may flag hidden-API bypass libraries or non-SDK Bluetooth interfaces** under Play's *Device and Network Abuse / Non-SDK Interface* policy. You may be asked to justify it in review or publish on GitHub Releases / F-Droid if Google Play rejects hidden-API usage.
- Before publishing publicly, remember to update `signingConfigs.release` with a real personal/company `dname` if you prefer (current upload cert uses `CN=PodsDroid, C=IN`).
