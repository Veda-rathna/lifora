# Lifora for iPhone

The same pages, rules and Google Drive copy as on Android, in Kotlin (Compose Multiplatform, compiled to a native iPhone program). Swift starts the app, keeps the key of Google's sign-in
in the Keychain and draws the widgets.

<a id="install-it-from-windows-without-a-paid-apple-account"></a>

## Install it with iLoader

Apple lets everybody put a few apps of their own on their own iPhone, without a paid account. An app installed so works for **7 days**, then it has to be refreshed; the data stays. At most 3 such apps fit on an iPhone.

We recommend [iLoader](https://iloader.app), a free, open program for Windows, Mac and Linux. It is made by [others](https://github.com/nab138/iloader), not by Lifora or Apple. Download it only from these two pages.

1. Download the `.ipa` file from the newest iPhone version on the [releases page](https://github.com/Veda-rathna/lifora/releases).
2. Install iLoader. On Windows also install iTunes from [Apple's site](https://support.apple.com/en-us/106372). On Linux install `usbmuxd` if it is not there. A Mac needs nothing more.
3. Connect the iPhone by cable, unlock it and press Trust.
4. Open iLoader, sign in with your Apple account, type the code Apple sends you and choose your iPhone.
5. Press **Import IPA** and pick the Lifora file. Not "Install SideStore": that is another app, and Lifora does not need it.
6. On the iPhone: Settings, General, VPN & Device Management, your Apple account, Trust.
7. Also: Settings, Privacy & Security, Developer Mode, on. The iPhone starts again.

**Refresh:** iLoader does not do it by itself. Do steps 3 to 5 again before the 7 days are over, with the same Apple account and over the Lifora you have. A new version is installed the same way.
Never delete Lifora to refresh it: that deletes data which is not in Google Drive.

**If you want it refreshed by itself:** [Sideloadly](https://sideloadly.io) (Windows and Mac) can do that while the computer is on and the iPhone is connected by cable or in the same Wi-Fi. Drag the file into it, type your Apple account and press Start.

**Stay with one program.** Each gives the app a name of its own at Apple, so after a change a second, empty Lifora may appear beside the first. Before changing, save your data to Google Drive.

Apple gives a free account 10 app names a week; Lifora takes one or two (the app and its widgets).

Lifora has been installed with iLoader on three real devices. The steps follow iLoader's own instructions and code (version 2.4.8).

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
