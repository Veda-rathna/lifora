# Building Lifora

## Needs
- JDK 17 or newer (21 works)
- Android SDK with platform 36 and build tools 36 (Android Studio installs these)

Create `local.properties` in the project folder with your SDK path:
```
sdk.dir=/path/to/Android/Sdk
```

```bash
git clone https://github.com/Veda-rathna/lifora.git
cd lifora
```

## Everyday commands
| Command | What it does |
| --- | --- |
| `./gradlew assembleDebug` | Debug APK: `app/build/outputs/apk/debug/app-debug.apk` |
| `tools/quick-check/run.py` | While working: only the tests of what was changed, phone and computer, and only the failures (skill `lifora-quick-check`). `run.py money` checks one page |
| `./gradlew testDebugUnitTest` | All unit tests (rules, sync, merge) |
| `./gradlew :app:testDebugUnitTest --tests '*EveryPageTest*'` | Opens every page at seven sizes and looks for cut, faint or unreadable words and buttons without a name (ARCHITECTURE.md, "Every page is checked") |
| `./gradlew recordRoborazziDebug` | Screenshots of every screen on 7 device sizes: `app/build/outputs/roborazzi/` |
| `./gradlew assembleRelease` | Signed release APK (needs `keystore.properties`) |
| `./gradlew assembleMoney` | The test version of the app Money ([MONEY_APP.md](MONEY_APP.md)) |
| `./gradlew bundlePlay` | Play Store bundle (`.aab`), without the update button: the store does that ([UPDATES.md](UPDATES.md)) |

Install on a phone with USB debugging on: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## Windows, Linux and Mac
| Command | What it does |
| --- | --- |
| `./gradlew :desktop:run` | Starts the computer app from the source code |
| `./gradlew :desktop:test` | Its tests, up to three files at a time; pictures of every page go to `desktop/build/shots`, so give each picture a name of its own |
| `LIFORA_BUTTONS=all ./gradlew :desktop:test --tests '*EveryButton*'` | Presses every button of every page of the computer app (about ten minutes); a few names (`money,tasks`) press only those |
| `./gradlew :desktop:packageSetup` | The Windows setup (only on Windows, with [Inno Setup](https://jrsoftware.org) 6.7): `desktop/installer/lifora.iss` |
| `./gradlew :desktop:packageMsi` | The .msi for administrators (only on Windows) |
| `./gradlew :desktop:packageDeb :desktop:packageRpm` | Linux packages (only on Linux; needs `dpkg-deb`, `fakeroot`, `rpmbuild`) |
| `./gradlew :desktop:packageDmg` | Mac installer (only on a Mac, for its own kind of processor, with JDK 18 or newer) |

Installers land in `desktop/build/compose/binaries/main/`. The GitHub workflow "Computer app" (`.github/workflows/desktop.yml`) makes all of them, one Mac installer for each kind of processor, and starts each program on its own system (`.github/desktop`).
The version is `appVersion` in `desktop/build.gradle.kts`; it must grow for Windows to replace the old one. Connecting to Google needs `google-desktop.properties` ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)).
The program opens quickly because its classes come ready-made (`lifora.jsa`, made from the list in `desktop/startup-classes.txt`). Java 21 takes that file only when the jars lie at the path where it was made, with the same size and date.
So `createDistributable` makes it for `/opt/lifora` and `/Applications/Lifora.app` (it needs to write in `/opt` or `/Applications` for a moment, and Lifora may not be installed there), the Linux packages keep the dates with
`SOURCE_DATE_EPOCH` (see the workflow), and on Windows Lifora makes it itself 20 seconds into the first start after a setup (`platform/QuickStart.kt`). Always measure the start of an installed Lifora, never in the build folder. The list only makes it quicker: a class that is not
there is loaded the usual way. After large changes make it again: start the built program with `java-options=-Xshare:off` and `java-options=-XX:DumpLoadedClassList=/tmp/classes.txt` at the end of its `Lifora.cfg`
(and without the `SharedArchiveFile` line).
The library with all icons is cut down to the ones Lifora draws (`usedIcons` in `desktop/build.gradle.kts`); a new icon needs nothing more than its use.
The Mac app is not signed with an Apple account. Drag it to Applications and open it; at the warning press Done, then System Settings, Privacy & Security, Open Anyway. Once for each version.
The Windows installers are not signed, so Windows shows "Windows protected your PC" at the first start: More info, Run anyway.

## iPhone
`./gradlew :ios:compileTestKotlinIosArm64` checks all of its Kotlin, on any computer. The app itself, its tests on a simulator and the file to install come from the GitHub workflow "iPhone app": [IPHONE.md](IPHONE.md).

## Tests on GitHub
GitHub lends at most 20 machines at a time, and only five of them Macs, for all pull requests together. `.github/what.py` cuts the tests into parts and says which of them a change needs;
`python3 .github/what.py show` tells it for the change on your computer.

| Pull request | Linux | Macs and Windows |
| --- | --- | --- |
| Draft | Android's tests, the iPhone's code (compiled only), the computer app's tests and Linux installer | none |
| Ready, common code (`shared/`, `phone/`) | the same | the iPhone's rules, a quick check of about six minutes |
| Ready, the iPhone's own code (`ios/`, `.github/iphone/`) or the libraries | the same | the iPhone's rules and pages |
| Ready, the computer app's own code or its build | the same | also its tests on Windows and a Mac, and the installers for Windows and both Macs |
| Ready, the iPhone's Swift or its build | the same | the iPhone's pages, and the file to install |
| New version number of an app, also in a draft; or the workflow started by hand | the same | **everything of that app** |

Text only (`docs/`, `README.md`) starts none of them.

- **What has passed stays passed.** Each part knows the files it is made of. After a fix, only the parts with changed files run again, and a part that is still running for the same files is left alone. So push
  a fix at once, without waiting and without `[skip ci]`. The job **"Everything this change needs has passed"** is the one answer: it counts earlier runs too, and its log names the run that holds
  each installer. When main has moved, a part runs again only if one of its files changed there too. Started by hand, a workflow runs everything again: do that after a change that is in no file, such as a new secret.
- **Several changes at once:** leave each pull request a draft, join them on one branch, and make only the joined pull request ready. So the Macs run once and not once for each change.
- **The walks through the iPhone app** are the slowest tests, so common code does without them until a release. A fault that shows only on an iPhone can come up that late: then mend it there.
- **Before a release** every page and rule is tested on every system: raise the version numbers in the joined pull request, or start the workflows by hand. Android, Windows and Linux do not wait for the Macs: [PUBLISH.md](PUBLISH.md).
- **A new or changed test** first runs up to ten times on Linux ("Changed tests, several times"), because one that fails now and then costs a whole round on the Macs.
- **The computer app's tests** run on two machines on Linux and Windows, on one Mac: `LIFORA_HALF=pages` runs the five slowest files, `LIFORA_HALF=rest` everything else.
- **The iPhone walk** runs a test once more only when GitHub's Mac did not answer Xcode (`.github/iphone/lost.sh` knows the messages). A crash or a missing button is never tried again.
- **Libraries** are kept once for all pull requests by the workflow "Libraries", on main, when `gradle/libs.versions.toml` changes. Without them linking for the iPhone takes ten minutes more.
- **A new part, or a test that reads files from another folder:** add it to `PARTS` in `.github/what.py`, or it will not run when those files change.

## Trying something out next to the real app
`./gradlew assembleLab` makes `app/build/outputs/apk/lab/app-lab.apk`: the release build under its own name ("Lifora Test", `com.lifora.app.lab`), so it
installs beside the real app. It has its own data on the phone, and needs its own Android client to connect Google Drive, in a Google project of its own ("Lifora Test").
It has a brown icon, answers links with `lifora-test://`, and connects only with the test version of Social Link: [TOGETHER.md](TOGETHER.md).

## Signing
`keystore.properties` (never commit it, it is in `.gitignore`):
```
storeFile=/path/to/lifora-upload.jks
storePassword=...
keyAlias=lifora
keyPassword=...
```
Keep the key file and passwords safe: every Play Store update must be signed with the same key. Releases are signed on GitHub, after the owner's approval: [PUBLISH.md](PUBLISH.md).

## Google Drive
The signed app needs a one-time setup in Google Cloud before "Continue with Google" works: [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md).

## Network note
Dependencies come from Google's Maven and Google's mirror of Maven Central (see `settings.gradle.kts`), which
avoids Maven Central's rate limits on busy networks.

## README pictures
```
LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --tests '*ReadmeShots*'   # the screens, about a minute
LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --tests '*GoogleCalendarShots*' --tests '*UpdateShots*'   # Settings > Google Calendar, the Update button
LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --tests '*DriveShots.firstLook'   # the first start
LIFORA_CLEAN_SHOTS=1 ./gradlew :desktop:test --tests '*ReadmeShots*' --tests '*SizesTest.shortcutsInColumns'          # the computer pages, the box of shortcuts
LIFORA_CLEAN_SHOTS=1 ./gradlew :desktop:test --tests '*FocusWindowTest.pictures' --tests '*UpdateTest*' --tests '*AssistTest*'   # the floating timer, the Update button, AI assistants
for l in glass-dark-teal-gradient flat-light-pink-plain lines-dark-green-plain glass-light-purple-gradient flat-dark-orange-plain lines-dark-blue-gradient; do   # Home in the three themes
  LIFORA_LOOK=$l LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --no-build-cache --tests '*ReadmeShots.home'; done
LIFORA_CLEAN_SHOTS=1 ./gradlew :desktop:test --tests '*ReadmeShots.looks'     # Home of the computer app in the same six looks, for the website (desktop/build/shots/look-*.png, there 1600 wide as img/computer-look-*.webp)
node tools/readme-images/compose.cjs                                          # frames them, writes docs/screenshots/*.webp
```
With `LIFORA_CLEAN_SHOTS=1` everything is drawn flat and dark, as a new installation starts (`Harness.NEW`, `Shot`). `ReadmeShots` opens the running app with the sample data, as if just synced (no "Loading" chip, no offline note; the test
rig has no server). The last step needs Node with Playwright and Chromium. The clock, signal and battery at the top of
each phone are added there. To change which screens are shown, edit `panels` and `html` in `compose.cjs`.

## Widget pictures
```
./gradlew recordRoborazziDebug --tests '*HomeWidgetShots*'   # every widget: usual, small, four and five columns, every option, large text, empty, signed out, and the options page
python3 tools/widget-pictures/make.py                        # the widget picker's pictures and docs/screenshots/widgets.webp
```

## What it is built with
| Area | Library |
| :-- | :-- |
| Language | Kotlin 2.2.21, coroutines, kotlinx.serialization |
| UI on Android | Jetpack Compose (BOM 2025.11), Material 3, Navigation Compose |
| UI on computers | Compose Multiplatform 1.9.3 |
| Glass on Android | Backdrop 1.0.6 (`io.github.kyant0:backdrop`) |
| Google Drive | Drive REST API with OkHttp 4; sign-in with Google Identity (`play-services-auth` 22) on Android, in the browser on a computer |
| Background work on Android | WorkManager, AlarmManager |
| Storage | JSON files on the device |
| Tests | JUnit 4, Robolectric 4.16, Roborazzi 1.50 |
| Build | Android Gradle Plugin 8.13, Gradle 8.14, GitHub Actions for the computer installers |
