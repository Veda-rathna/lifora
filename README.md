<div align="center">

<img src="docs/screenshots/hero.webp" alt="Lifora on a computer, showing Home, and on an Android phone, showing Money" width="100%">

<h1>Lifora</h1>

**One calm place for your day, your money, your habits and the things you own.**<br>
A native app for Android, Windows, Linux and Mac. No account, no server, no ads.

[![Android](https://img.shields.io/badge/Android-3.9.0-f2f2f3?style=flat-square&logo=android&logoColor=white&labelColor=1e1e22)](https://github.com/Veda-rathna/lifora/releases/tag/v3.9.0)
[![Computer](https://img.shields.io/badge/Computer-1.7.0-f2f2f3?style=flat-square&labelColor=1e1e22)](https://github.com/Veda-rathna/lifora/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=1e1e22)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Compose-Multiplatform-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=1e1e22)](#architecture)
[![Tests](https://img.shields.io/badge/Tests-850%2B-2ea043?style=flat-square&logo=junit5&logoColor=white&labelColor=1e1e22)](#testing)

[**Download**](#download) &nbsp;·&nbsp; [Features](#features) &nbsp;·&nbsp; [Your data](#your-data) &nbsp;·&nbsp; [Build](#build-from-source) &nbsp;·&nbsp; [Architecture](#architecture) &nbsp;·&nbsp; [Testing](#testing)

</div>

---

## Overview

Lifora answers the everyday questions in one app: what is due today, which bills are coming, where the money went this
month, which habits are on track, and when the bike needs its next service.

- **Yours alone.** There is no Lifora account and no Lifora server. Your data is on your device and, if you like, in your own Google Drive.
- **Works offline.** Everything opens from the device itself and syncs when the connection is back.
- **Phone and computer together.** Connect the same Google account on each one. Edits made on two devices are merged.
- **Quick to fill.** Type *"Pay rent 15k on 5th every month"* and the bill is ready to save.
- **Truly native.** Every screen is drawn in Compose. There is no web page inside.

## Download

The computer files are on the [**latest release**](https://github.com/Veda-rathna/lifora/releases/latest) page, and Android has a [**page of its own**](https://github.com/Veda-rathna/lifora/releases/tag/v3.9.0).

| Your device | File | Works on |
| :-- | :-- | :-- |
| **Android** | [`Lifora-3.9.0.apk`](https://github.com/Veda-rathna/lifora/releases/download/v3.9.0/Lifora-3.9.0.apk) | Android 8.0 or newer, phones and tablets |
| **Windows** | `Lifora-1.7.0-Windows.exe` | Windows 10 or 11, 64-bit |
| **Mac, Apple chip** | `Lifora-1.7.0-Mac-Apple-chip.dmg` | M1 or newer, macOS 12 or newer |
| **Mac, Intel** | `Lifora-1.7.0-Mac-Intel.dmg` | macOS 12 or newer |
| **Ubuntu, Mint** | `Lifora-1.7.0-Linux.deb` | Ubuntu 22.04, Mint 21 or newer, 64-bit |
| **Fedora** | `Lifora-1.7.0-Linux.rpm` | 64-bit |

The release also has a `.msi` for people who install programs on many Windows computers, and an `.aab` for the Google Play Console.

### The first start

The computer installers are not signed with a paid certificate, so Windows and macOS show a warning once for each version.

- **Android:** allow "Install unknown apps" for your browser or file manager when it asks.
- **Windows:** at the warning press **More info**, then **Run anyway**.
- **Mac:** drag Lifora to Applications and open it. At the warning press **Done**, then go to System Settings, Privacy & Security, and press **Open Anyway**.

> [!IMPORTANT]
> To see your phone's data on a computer, first open Lifora 3.4.0 or newer once on the phone while it is online. Then connect the same Google account on the computer.

A new version installs over the old one and keeps your data.

### Remove Lifora

- **Windows:** start the setup again and press **Remove Lifora**, or use the Windows settings under Apps. The `.msi` has **Remove** when you start the same version again.
- **Mac:** open the `.dmg` and then **Remove Lifora**, beside Lifora. macOS warns about it the same way as about the app.
- **Linux:** right-click Lifora's icon and choose **Remove Lifora**.
- **Android:** Settings, General, **Remove Lifora**.
- **iPhone:** hold Lifora's icon, then **Remove App**.

On a computer your data stays unless you choose to delete it. On a phone the data on it goes with the app. What is in your Google Drive always stays.

## Features

### Plan the day

<img src="docs/screenshots/plan.webp" alt="Home, Tasks, Calendar in 3 days view and Calendar in month view" width="100%">

- **Home** shows today's list, what is overdue, the week's load and the month at a glance
- **Tasks** have an inbox, waiting and someday lists, steps, repeats, life areas and templates
- **Calendar** has Day, 3 days, Week, Month, Year and List views
- **One tap finishes** a task, step, habit or bill, and Undo puts it back

### Keep money in view

<img src="docs/screenshots/money.webp" alt="Money overview, Bills, Budgets and Net worth" width="100%">

- **Overview and monthly report** of income, spending, savings and where the money went
- **Bills, repeating expenses and subscriptions** with due dates and autopay
- **Budgets** that warn early when the pace is too fast, and **savings goals**
- **Cash and bank accounts** with transfers, and **net worth** across accounts, gold, loans and cards
- **Any currency**, with your own choice of sign, place, number style and decimals
- **Money owed, shared trips** and **trading** notes

### Build habits and focus

<img src="docs/screenshots/habits.webp" alt="Habits, the Focus timer, Goals and Insights" width="100%">

- **Habits** with streaks and a 12-week heat map
- **Focus** as a Timer or Pomodoro of any length to the minute, or as Flowtime that simply counts up
- **Goals** that add up linked steps, habits and savings
- **Insights**, life balance and a guided **week review**

### Look after things

<img src="docs/screenshots/assets.webp" alt="A bike's service page, Renewals and the Add menu" width="100%">

- **Assets** such as vehicles and appliances, with meter readings and upkeep cost
- **Maintenance** by kilometres or by date, whichever comes first
- **Renewals** for insurance, licence, PUC, passport, warranty and more
- **Reminders** as notifications, with a morning brief

### On the computer

<img src="docs/screenshots/computer.webp" alt="Calendar and Money in the computer app" width="100%">

The same Lifora, laid out for a window, a mouse and a keyboard.

- **A menu at the left** behind the Lifora sign (Ctrl+B): icons only, or open with every name, and pages that use the whole window
- **Keyboard shortcuts**: Ctrl+N adds, Ctrl+K searches, Ctrl+1 to Ctrl+0 open the pages (Command on a Mac). The full list is in Settings > General
- **Right-click menus** on tasks, bills and other rows
- **Focus timer** set with the mouse wheel, started and paused from any page with Ctrl+Space
- **Reminders while the window is closed**, as long as Lifora keeps running in the background

### On the Android home screen

<img src="docs/screenshots/widgets.webp" alt="The 22 Lifora widgets on a home screen" width="100%">

- **22 widgets** in the same look, many made for 4 and 5 columns: an overview, tasks next to habits, calendar next to plans, this week, a habit map, spending, budgets, goals, net worth and more
- **Options for each one**: which list or area, how far ahead, which numbers or buttons, hidden amounts, glass, solid or see-through, and text size
- **Add without opening the app**: the add buttons open a small form over the home screen, which closes after Save
- **Tick, check in, or start the timer** without opening the app, with Undo for tasks and bills
- Place them from **Settings > Home screen widgets**

### On a tablet

<img src="docs/screenshots/tablet.webp" alt="Calendar and Money on a tablet" width="100%">

On tablets and sideways phones the tab bar becomes a side rail and pages use the extra room.

> [!TIP]
> Also built in: search across everything, voice entry in English and Tamil (on Android), schedule import, export to PDF and Excel, and backup and restore.

## Your data

| Where | What is there |
| :-- | :-- |
| **Your device** | Everything you enter. Lifora works fully without Google |
| **Your own Google Drive**, if you connect it | A copy in a hidden folder that only Lifora can open. Lifora cannot see your other files |
| **A Lifora server** | There is none |

Backup and restore, PDF and Excel export, and "Erase all data" are in Settings. How saving and merging work:
[docs/GOOGLE_DRIVE.md](docs/GOOGLE_DRIVE.md). The Android app also has a [privacy policy](https://veda-rathna.github.io/lifora/privacy.html).

## Design

Content sits on calm, plain panels, and only the controls are glass. On Android the tab bar, section tabs and header
buttons bend and blur the page as it moves behind them.

| Android version | What you see |
| :-- | :-- |
| 13 or newer | Glass that bends and blurs the page |
| 12 | Blurred glass |
| 8 to 11 | A painted version of the same look |

The rules behind it are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#look-liquid-glass).

## Build from source

> [!IMPORTANT]
> You need **JDK 17 or newer** and the **Android SDK** with platform 36 and build tools 36 (Android Studio installs these).

```bash
git clone https://github.com/Veda-rathna/lifora.git
cd lifora
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew testDebugUnitTest assembleDebug        # test, then build a debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk

./gradlew :desktop:run                           # start the computer app
```

| Command | Result |
| :-- | :-- |
| `./gradlew :desktop:run` | Starts the computer app |
| `./gradlew :desktop:test` | Tests of the computer app, with pictures in `desktop/build/shots/` |
| `./gradlew assembleDebug` | Debug APK in `app/build/outputs/apk/debug/` |
| `./gradlew testDebugUnitTest` | All unit tests of the Android app and the shared rules |
| `./gradlew recordRoborazziDebug` | Pictures of every Android screen on 7 device sizes |
| `./gradlew assembleRelease` | Signed release APK (needs `keystore.properties`) |
| `./gradlew bundleRelease` | Play Store bundle (`.aab`) |

> [!NOTE]
> A build of your own runs fully on the device. To connect it to Google Drive it needs its own Google client, because Google only answers apps it knows:
> [docs/GOOGLE_DRIVE.md](docs/GOOGLE_DRIVE.md).

<details>
<summary><b>Signing an Android release</b></summary>
<br>

Create `keystore.properties` in the project folder. It is in `.gitignore`; never commit it or the key file.

```properties
storeFile=/path/to/lifora-upload.jks
storePassword=...
keyAlias=lifora
keyPassword=...
```

Every Play Store update must be signed with the same key, so keep the key file and passwords safe.

</details>

Full details, and how the Windows, Linux and Mac installers are made, are in [docs/BUILD.md](docs/BUILD.md).

## Architecture

```mermaid
flowchart LR
    UI["ui/<br>Compose screens"] -->|"update { state -> ... }"| Store["data/StateStore<br>one copy of the data"]
    Store -->|"StateFlow"| UI
    UI --> Domain["domain/<br>rules, pure Kotlin"]
    Store <-->|"every edit"| Disk[("your device")]
    Store <-->|"copies + merge"| Drive[("your own<br>Google Drive")]
    Domain --> Notify["notify/<br>reminders"]
```

One set of code for the rules, the data and the pages, and two apps around it:

| Folder | What it is |
| :-- | :-- |
| `shared/` | Rules, data, sync and the pages, used by both apps |
| `app/` | The Android app: tab bar, glass, widgets, alarms, voice |
| `desktop/` | The Windows, Linux and Mac app: window, side bar, shortcuts, tray |

Inside them:

| Package | What lives there |
| :-- | :-- |
| `model/` | `State` and every data class |
| `core/` | JSON setup, unknown-field keeping, and the merge of edits from two devices |
| `data/` | `StateStore` (the data on the device, saving, merge), Google Drive, attached files |
| `domain/` | The app's rules: dates, repeats, bills, finance, calendar, quick add and more. No Android imports |
| `ui/` | Theme, shared widgets, the app shell, and one package per tab |
| `widget/` | Android home screen widgets, drawn with RemoteViews |
| `notify/` | Reminders worked out on the device |

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the rules every change follows, and
[docs/inventory.md](docs/inventory.md) for the full feature checklist.

<details>
<summary><b>Tech stack</b></summary>
<br>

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

</details>

## Testing

The rules in `domain/` cover dates, repeats, bills and budgets, each with its tests. Saving to Google Drive is tested against a
stand-in for Drive, with several devices at once. Run them with:

```bash
./gradlew testDebugUnitTest      # Android and the shared rules
./gradlew :desktop:test          # the computer app
```

GitHub Actions also builds each computer installer and starts the program on Windows, Linux and both kinds of Mac.

### Screenshots from the tests

Every Android screen is drawn by [Roborazzi](https://github.com/takahirom/roborazzi) on seven devices, from a 320 dp phone to
a tablet, a sideways phone and a phone with large text. This catches cut-off text and broken layouts without an
emulator.

```bash
./gradlew recordRoborazziDebug      # every screen, every device
```

Pictures are written to `app/build/outputs/roborazzi/<device>/`. The pictures on this page come from the same tests,
with sample data; [docs/BUILD.md](docs/BUILD.md#readme-pictures) shows how to draw them again.

## Versions

The phone app and the computer app have their own version numbers.

<details>
<summary><b>What changed in each version</b></summary>
<br>

| Version | Highlights |
| :-- | :-- |
| [Computer 1.7.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.7.0) | A PIN with Windows Hello or Touch ID, hidden tasks and habits, repeating expenses such as rent and EMI, donut charts on the Money pages, a design check of every page |
| [3.9.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.9.0) | Fingerprint or face lock, hidden tasks and habits, repeating expenses such as rent and EMI, donut charts on the Money pages, a design check of every page |
| [Computer 1.6.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.6.0) | A larger, clearer focus timer window above every program, with pause, stop and the time it ends |
| [3.8.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.8.0) | The focus timer as a pill at the top that opens into a card, also over other apps if you like |
| [Computer 1.5.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.5.0) | Tiles you can move, a floating focus timer above every program, a menu behind the Lifora sign, sideways scrolling in the calendar, Remove Lifora in every installer |
| [3.7.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.7.0) | Tiles you can move, a floating focus timer and a live notification, a calendar that follows the finger, week notes with Save, Insights in percent, your country's currency from the start |
| [Computer 1.4.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.4.0) | Make your own task templates and edit every one of them |
| [3.6.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.6.0) | Make your own task templates and edit every one of them |
| [Computer 1.3.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.3.0) | Wide windows filled with useful cards, looks and colours, drag on the calendar to plan, a crash in the calendar filters fixed |
| [3.5.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.5.0) | Six looks, dark or light, and your own main colour; drag on the calendar to plan; "+2 more" opens in place |
| [Computer 1.2.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.2.0) | Smooth scrolling, the mouse wheel and keys on the Focus timer, a better task picker, a new Windows setup |
| [Computer 1.1.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.1.0) | A Mac version, no title bar, pages that fill the window, opens in less than half the time, Google Drive |
| [3.4.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.4.0) | First Lifora for Windows and Linux (1.0.0); the phone gets your data ready for it |
| [3.3.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.3.0) | Add by voice: say several money entries at once, in English or Tamil, check the list, save; lengths picked on a clock; "Summary" button on Home |
| [3.2.2](https://github.com/Veda-rathna/lifora/releases/tag/v3.2.2) | Bug fixes from a full check of every page: safer sync, Undo in more places, forms that keep what you type |
| [3.2.1](https://github.com/Veda-rathna/lifora/releases/tag/v3.2.1) | Every page fades in, Settings too; tapping the open tab no longer makes the page blink |
| [3.2.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.2.0) | Add money, tasks and more from the widgets without opening the app |
| [3.1.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.1.0) | Every currency of the world, written the way you like (Settings > Currency) |
| [3.0.1](https://github.com/Veda-rathna/lifora/releases/tag/v3.0.1) | Syncs by itself while the app is closed too |
| [3.0.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.0.0) | Your data on your phone and in your own Google Drive; no Lifora account or server any more |
| [2.7.1](https://github.com/Veda-rathna/lifora/releases/tag/v2.7.1) | All task lists in five tabs |
| [2.7.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.7.0) | Simpler More, Money and Settings |
| [2.6.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.6.0) | Wallet cash, bank accounts and transfers |
| [2.5.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.5.0) | 13 more home screen widgets for 4 and 5 columns, and options for all 22 |
| [2.4.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.4.0) | Nine home screen widgets: Today, Quick add, My day, Focus, Habits, Money, Bills, Coming up and Calendar |
| [2.3.1](https://github.com/Veda-rathna/lifora/releases/tag/v2.3.1) | Even, full-size buttons on every page and a smoother Focus ring |
| [2.3.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.3.0) | New Focus page: Timer, Pomodoro and Flowtime, any length to the minute |
| [2.2.2](https://github.com/Veda-rathna/lifora/releases/tag/v2.2.2) | Steady pop-ups, a floating sync note, Undo on everything you tick |
| [2.2.1](https://github.com/Veda-rathna/lifora/releases/tag/v2.2.1) | Polish after the redesign |
| [2.2.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.2.0) | Liquid glass redesign of every page |
| [2.1.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.1.0) | Inter font, glass buttons, floating tab bar |
| [2.0.0](https://github.com/Veda-rathna/lifora/releases/tag/v2.0.0) | First fully native app |
| [1.0.0](https://github.com/Veda-rathna/lifora/releases/tag/v1.0.0) | First build, a thin wrapper around the web app |

</details>

> [!NOTE]
> Some saved names keep the app's old name, **remember** (for example `remember.focus`). This is on purpose, so
> updates keep people's settings.

---

<div align="center">
<sub><b>Lifora</b> · Android, Windows, Linux and Mac · Kotlin and Compose</sub>
</div>
