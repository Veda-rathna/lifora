# Lifora for iPhone

The same pages, rules and Google Drive copy as on Android, in Kotlin (Compose Multiplatform, compiled to a native iPhone program). Swift starts the app, keeps the key of Google's sign-in
in the Keychain and draws the widgets.

## Install it from Windows, without a paid Apple account

Apple lets everybody put a few apps of their own on their own iPhone. An app installed so works for **7 days**, then it has to be refreshed; the data stays. At most 3 such apps fit on an iPhone.

1. Download the `.ipa` file from the newest iPhone version on the [releases page](https://github.com/Veda-rathna/lifora/releases).
2. On the PC install iTunes from [Apple's site](https://support.apple.com/en-us/106372) (not from the Microsoft Store) and [Sideloadly](https://sideloadly.io).
3. Connect the iPhone by cable, unlock it and press Trust.
4. Open Sideloadly, drag the file into it, type your Apple account and press Start.
5. On the iPhone: Settings, General, VPN & Device Management, your Apple account, Trust.
6. On iOS 16 and newer also: Settings, Privacy & Security, Developer Mode, on. The iPhone starts again.

Refresh: Sideloadly's automatic refresh does it while the PC is on and the iPhone is connected by cable or in the same Wi-Fi. Never delete Lifora to refresh it: that deletes data which is not in Google Drive.
Apple gives a free account 10 app names a week; Lifora takes two (the app and its widgets).

## Google Drive

The app needs a client of type **iOS** in the **same** Google Cloud project as the Android one ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)): bundle ID `com.lifora.app`. Its client ID goes to GitHub, Settings, Secrets and variables,
Actions, as `LIFORA_GOOGLE_IOS_CLIENT_ID`. It is no secret (every copy of the app holds it), it is only kept out of the code. Without it the app works and says that sign-in is not set up.

## What is where

| Folder | What it is |
| --- | --- |
| `shared/`, `phone/` | The pages, rules and sync; `phone/` is only for Android and iPhone. Compiled as they are. |
| `ios/src/main/kotlin` | What only an iPhone has, in files with the same names as on Android: `platform/`, `notify/PhoneNotes`, `ui/voice/SpeechSession`, `data/GoogleAccess`, `widget/PhoneWidgets`. |
| `ios/src/java` | The few Java classes the common code uses (`java.time`, `java.io`, `java.util.zip`, OkHttp, SAX...), written again on top of the iPhone's own parts. Only what is used is there: a new call from `shared/` may need a line here. |
| `ios/src/backdrop` | The glass library, a copy; see its README. The version Android uses is for Android only. |
| `ios/kit` | The little that Swift sees of all this. |
| `ios/xcode` | Swift, and `project.yml`, from which [XcodeGen](https://github.com/yonaskolb/XcodeGen) makes the Xcode project. |

- **Checking the code needs no Mac:** `./gradlew :ios:compileTestKotlinIosArm64` compiles all of the Kotlin on Linux and Windows too. Do that after every change in `shared/` or `phone/`.
- **Building needs one:** the GitHub workflow "iPhone app" runs the tests of the rules on a simulator, walks through the app and takes pictures (artifacts `pictures-pages` and `pictures-rest`), and makes the `.ipa`.
  The app is built once; two Macs then walk through it at the same time (`.github/iphone/walk.sh`). A new test in `WalkTest.swift` runs by itself in the group `rest`. Start it with `start()`, because each Mac
  begins with an empty iPhone. When GitHub runs all this: [BUILD.md](BUILD.md), "Tests on GitHub".
- **Reminders** are handed to the iPhone in advance (`PhoneNotes`), two weeks and at most 60: an iPhone gives an app no sure time to work while it is closed.
- **Widgets** read one file the app writes (`PhoneWidgets`, `Snapshot.swift`), seven days ahead. They only open the app, they do not tick.
- **The controls** (iOS 18: Control Center, lock screen, Action button) are in `Controls.swift`. A control may not open `lifora://` links, so `OpenLiforaIntent` opens the app, runs inside it and hands the link
  over; for that it is in `Shared/`, part of the app and of the widgets. They need nothing from a paid Apple account.
- **The focus timer** is a Live Activity (`FocusActivity.swift`, iOS 16.2): in the Dynamic Island from iPhone 14 Pro on, on the lock screen of the others. It is started by the app itself, not by
  a server, so it needs no right that Apple keeps for paid accounts. Its buttons need iOS 17. The iPhone does not let Lifora work when the time is up: it then says "Done" until Lifora is opened.
- **The shared folder** of app and widgets (app group) gets another name when a free account signs the app; `AppGroup.swift` finds it.
- **The lock** asks for Face ID, Touch ID or the passcode (`platform/Unlock.kt`, LocalAuthentication). `LockWatch` covers the app in the list of open apps.
- **Back** is a swipe from the left edge. There is nothing that closes the app.
- **Tamil by voice** depends on Apple's list of languages; when Tamil is not on it the app says so.
- With `-Xallow-kotlin-package` some of `ios/src/java` stands in package `kotlin`, because the common code uses `Math`, `System` and `String.format` without an import.
