# Building Lifora for Android

## Needs
- JDK 17 or newer (21 works)
- Android SDK with platform 36 and build tools 36 (Android Studio installs these)

Create `local.properties` in the project folder with your SDK path:
```
sdk.dir=/path/to/Android/Sdk
```

## Everyday commands
| Command | What it does |
| --- | --- |
| `./gradlew assembleDebug` | Debug APK: `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew testDebugUnitTest` | All unit tests (rules, sync, merge) |
| `./gradlew recordRoborazziDebug` | Screenshots of every screen on 7 device sizes: `app/build/outputs/roborazzi/` |
| `./gradlew assembleRelease` | Signed release APK (needs `keystore.properties`) |
| `./gradlew bundleRelease` | Play Store bundle (`.aab`) |

Install on a phone with USB debugging on: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## Signing
`keystore.properties` (never commit it, it is in `.gitignore`):
```
storeFile=/path/to/lifora-upload.jks
storePassword=...
keyAlias=lifora
keyPassword=...
```
Keep the key file and passwords safe: every Play Store update must be signed with the same key.

## Server
The app talks to `API_BASE` in `app/build.gradle.kts` (the Lifora server on Vercel, the same one the web app uses).
Accounts and data are shared with the web app.

## Network note
Dependencies come from Google's Maven and Google's mirror of Maven Central (see `settings.gradle.kts`), which
avoids Maven Central's rate limits on busy networks.
