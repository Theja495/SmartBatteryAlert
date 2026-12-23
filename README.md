# Smart Battery Alert

Lightweight native Android battery alerts for Android 7.0+ (API 24+).

## Features
- Battery level, charging state, temperature, health and power source dashboard.
- Configurable low (default 20%), critical (default 10%) and full (default 100%) alerts.
- Alert once per threshold crossing / charging cycle to avoid repeated notifications.
- Background monitoring through a foreground service, including while the screen is off.
- Boot and power connection broadcasts.
- Optional overlay alert mode. Android requires the user to grant **Display over other apps** permission; the app falls back to notifications when permission is unavailable.
- Local settings using SharedPreferences. No account, internet permission, ads or cloud service.

## Build APK online
Push to `main` or run the **Build Android APK** workflow from the Actions tab. The APK is uploaded as the `smart-battery-alert-apk` workflow artifact.

## Install
Download the APK artifact, transfer it to the tablet and install it. Enable installation from the file manager/source when Android prompts. On first launch, grant notification permission where requested. Enable overlay permission in Settings only if you want popups over other apps.

## Compatibility
Minimum Android 7.0 (API 24). Tested build target: compile/target SDK 35. Device/OEM battery-management policies can still restrict background execution; allow the app to run in the background / disable battery optimization for reliable alerts.

## Note
This repository contains source code and a CI build workflow. An APK is not included until GitHub Actions completes successfully.
