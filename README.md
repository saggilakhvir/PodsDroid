# PodsDroid

A sleek, Material 3 Android companion app for monitoring and controlling Apple AirPods (and viewing basic battery status on other Bluetooth headsets).

> **Disclaimer:** PodsDroid is an independent, unofficial project and is not affiliated with, endorsed by, or sponsored by Apple Inc. "AirPods" is a trademark of Apple Inc.

## Features

- **Live Battery & Case Status**
  - Exact **1%-granularity** Left, Right, and Charging Case battery over Apple Accessory Protocol (AAP / L2CAP PSM `0x1001`).
  - Fallback **BLE proximity pairing** scanning (`0x004C` / type `0x07`, 10% steps) when AAP is unavailable.
  - Persists last-known battery levels (shown dimmed as **Last seen**) when the charging case is closed and asleep.
- **Listening Mode Control**
  - Switch between **Off**, **Noise Cancellation (ANC)**, **Transparency (Aware)**, and **Adaptive** directly from Overview or Controls.
  - Enforces iPhone-style **One-Bud ANC** locking when only one earbud is worn, with a one-tap unlock.
  - Strictly displays only features confirmed by your connected device's firmware (or standard Bluetooth battery for non-Apple headsets).
- **Smart Audio Automation**
  - **Conversation Awareness (`0x4B`)**: Instantly ducks media volume on speech detection and smoothly restores your exact previous volume after 2 seconds (or immediately on `0x08`/`0x09`).
  - **Automatic Ear Detection Play/Pause**: Pauses playback only when both pods are removed and resumes automatically when reinserted (toggleable in Settings).
  - **Auto-Reconnect**: Automatically reconnects AAP when your AirPods pair/connect over Bluetooth or when returning to the app.
- **System Audio Monitor**: Displays live Android **Spatial Audio** (`AudioManager.spatializer`), **Head Tracking**, **Dolby Atmos**, and **OReality/Dirac** status with a quick link to system Sound settings.
- **Interactive UI & Home-Screen Widget**
  - Custom Light & Dark studio AirPods hero visuals with 3D drag tilt, floating breath motion, and mode-reactive acoustic wave rings.
  - Interactive Pod / Case detail bottom sheets and haptics.
  - Resizable `4×1` home-screen battery & mode widget + Android 13+ adaptive themed icon.
  - **Demo / Preview Mode** in Settings to explore the full UI without AirPods hardware.

## Technical Notes & Limitations

- **AAP over L2CAP PSM `0x1001`**: Works natively on devices whose Bluetooth stack supports it (tested on OnePlus 13s / Android 17). Older stock Android stacks may reject PSM `0x1001` due to an upstream FCR negotiation bug; BLE battery scanning continues to work without it.
- **Charging Case Battery**: The AirPods case has no Bluetooth radio. It reports live battery only while the lid is open or an awake pod is seated inside.
- **Dolby Atmos & Spatial Audio**: Apple renders Dolby Atmos, Spatial Audio, and head tracking on iOS. On Android, these effects are controlled in your phone's Sound settings.
- **Non-Apple Brands**: Proprietary ANC/EQ protocols differ per manufacturer; other Bluetooth earbuds fall back to standard Bluetooth battery where available.

## Building

Requires **JDK 17** and **Android SDK 35**.

```bash
# Debug build
./gradlew assembleDebug

# Production release APK & Play Store App Bundle (.aab)
./gradlew assembleRelease bundleRelease
```

To sign releases, create `keystore.properties` in the project root (excluded from Git via `.gitignore`):

```properties
storeFile=app/upload-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```

## Privacy

PodsDroid collects **no data**, makes **no network requests**, and contains **no analytics or ads**. See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
