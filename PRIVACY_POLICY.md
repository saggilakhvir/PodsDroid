# Privacy Policy for PodsDroid

**Last updated:** December 27, 2026

PodsDroid is built to respect your privacy. We do not collect, store, sell, or share any personal information.

## Data Collection & Storage
- **Personal data:** PodsDroid does **not** collect names, email addresses, location history, contacts, usage analytics, crash logs, or advertising identifiers.
- **Network access:** PodsDroid does **not** request internet permission and sends **no data** to any external server or third party.
- **On-device storage:** Preferences (theme, selected device address, auto-connect toggle, auto play/pause toggle, low-battery threshold) and last-known battery levels are stored strictly on your device using Android `SharedPreferences` and are deleted when you uninstall the app.

## Permissions Used
- **Nearby devices (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`)** on Android 12+ — used solely to detect nearby AirPods battery broadcasts (`neverForLocation`) and connect to your paired headset over Bluetooth.
- **Notifications (`POST_NOTIFICATIONS`, optional)** on Android 13+ — used only to show a silent ongoing notification while connected so Android keeps Conversation Awareness, automatic ear-detection play/pause, and live battery updates active when your phone is locked or in the background.
- **Foreground service (`FOREGROUND_SERVICE_CONNECTED_DEVICE`) & wake lock (`WAKE_LOCK`)** — keeps the local Bluetooth control connection alive while monitoring your connected headset and ensures Conversation Awareness restores your media volume reliably when the screen is off.
- **Location (`ACCESS_FINE_LOCATION`)** on Android 10–11 only — required by older Android OS versions to perform Bluetooth LE scanning. PodsDroid never reads, saves, or transmits your GPS location.

## Third-Party Services
PodsDroid contains no advertising SDKs, trackers, or third-party analytics libraries.

## Children's Privacy
PodsDroid does not knowingly collect any information from anyone, including children under 13.

## Changes to This Policy
If this privacy policy changes, the updated version will be posted in this repository with a revised date.

## Contact
For questions about this privacy policy, open an issue in the PodsDroid GitHub repository.
