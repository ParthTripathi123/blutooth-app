# SoilSense Android app

Native Kotlin Android app for live soil-moisture readings from a Wemos D1 mini over an HC-05 Bluetooth Classic serial connection.

## Fastest APK build (no Android Studio installation)

1. Download and extract this project ZIP.
2. Sign in to GitHub and create a new **private** repository named `SoilSense`.
3. In the empty repository, choose **Add file → Upload files**.
4. Upload the CONTENTS of this folder (including the hidden `.github` folder), then commit to the `main` branch.
5. Open the repository's **Actions** tab. The `Build SoilSense APK` workflow starts automatically after the commit.
6. Open the completed workflow run, scroll to **Artifacts**, and download `SoilSense-debug-APK`.
7. Extract the downloaded artifact ZIP. Install `app-debug.apk` on your Android phone. Android may ask you to allow installation from the browser/file manager.

You can also start a build manually from **Actions → Build SoilSense APK → Run workflow**.

The APK is a debug-signed APK suitable for direct installation/testing. It is not a Play Store release.

## App features
- Dark dashboard with live moisture gauge
- Raw ADC reading
- Connect to an already-paired HC-05
- Dry/wet status and recent alert history
- No internet, account, API key, or paid service required

## Bluetooth setup
1. Pair HC-05 in Android Settings → Bluetooth. Common PINs are `1234` or `0000`.
2. Power the Wemos and HC-05.
3. Open SoilSense, grant Nearby devices/Bluetooth permission, then tap **CONNECT HC-05**.
4. Choose the paired HC-05.

## Wemos serial protocol
The app expects newline-terminated text at 9600 baud:
```text
MOISTURE:65
RAW:490
ALERT: SOIL IS DRY
ALERT: SOIL IS WET AGAIN
```
Use `bluetooth.begin(9600)` and `println()` in the Wemos sketch.

## Build configuration
Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, Android SDK 35, min Android API 23.
