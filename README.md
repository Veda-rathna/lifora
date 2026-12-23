<div align="center">

<img src="docs/screenshots/hero.webp" alt="Lifora on Android: the Home, Money and Focus screens" width="100%">

<h1>Lifora for Android</h1>

**One calm place for your day, your money, your habits and the things you own.**<br>
Fully native, built with Kotlin and Jetpack Compose.

[![Version](https://img.shields.io/badge/version-3.4.0-f2f2f3?style=flat-square&labelColor=1e1e22)](https://github.com/Veda-rathna/lifora/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=1e1e22)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=1e1e22)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=1e1e22)](https://developer.android.com/compose)
[![Tests](https://img.shields.io/badge/tests-700%2B-2ea043?style=flat-square&logo=junit5&logoColor=white&labelColor=1e1e22)](#testing)

[**Download**](#download) &nbsp;·&nbsp; [Features](#features) &nbsp;·&nbsp; [Design](#design) &nbsp;·&nbsp; [Build](#build-from-source) &nbsp;·&nbsp; [Architecture](#architecture) &nbsp;·&nbsp; [Testing](#testing)

</div>

---

## Overview

Lifora answers the everyday questions in one app: what is due today, which bills are coming, where the money went this
month, which habits are on track, and when the bike needs its next service.

- **Yours alone.** There is no Lifora server and no Lifora account. The data is on your phone and, if you like, in your own Google Drive.
- **Works offline.** Everything opens at once from the phone and syncs when the connection is back.
- **Same data on every phone.** Sign in with the same Google account; edits made on two phones are merged.
- **Quick to fill.** Type or say *"Pay rent 15k on 5th every month"* and the bill is ready to save.
- **Truly native.** No WebView and no web code. Every screen is drawn in Jetpack Compose.

## Features

### Plan the day

<img src="docs/screenshots/plan.webp" alt="Home, Tasks, Calendar in 3 days view and Calendar in month view" width="100%">

- **Home** shows today's list, what is overdue, the week's load and the month at a glance
- **Tasks** have an inbox, waiting and someday lists, steps, repeats, life areas and templates
- **Calendar** has Day, 3 days, Week, Month, Year and List views
- **One tap finishes** a task, step, habit or bill, and Undo and puts it back

### Keep money in view

<img src="docs/screenshots/money.webp" alt="Money overview, Bills, Budgets and Net worth" width="100%">

- **Overview and monthly report** of income, spending, savings and where the money went
- **Bills and subscriptions** with due dates and autopay
- **Budgets** that warn early when the pace is too fast, and **savings goals**
- **Net worth** across accounts, gold, loans and cards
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
- **Reminders** as Android notifications, with a morning brief

### On the home screen

<img src="docs/screenshots/widgets.webp" alt="The 22 Lifora widgets on a home screen" width="100%">

- **22 widgets** in the same look, many made for 4 and 5 columns: an overview, tasks next to habits, calendar next to plans, this week, a habit map, spending, budgets, goals, net worth and more
- **Options for each one**: which list or area, how far ahead, which numbers or buttons, hidden amounts, glass, solid or see-through, and text size
- **Add without opening the app**: the add buttons open a small form over the home screen, which closes after Save
- **Tick, check in, or start the timer** without opening the app, with Undo for tasks and bills
- Place them from **Settings > Home screen widgets**

### On a bigger screen

<img src="docs/screenshots/tablet.webp" alt="Calendar and Money on a tablet" width="100%">

On tablets and sideways phones the tab bar becomes a side rail and pages use the extra room.

### On Windows, Linux and Mac

A real program for the computer, made from the same code: a side bar with every page, keyboard shortcuts, right-click menus, reminders while it is closed, and the same data
through your own Google Drive. How to build it: [docs/BUILD.md](docs/BUILD.md#windows-linux-and-mac).

> [!TIP]
> Also built in: search across everything, voice entry in English and Tamil, schedule import, export to PDF and Excel, and backup and restore.

## Design

Content sits on calm, plain panels, and only the controls are glass. The tab bar, section tabs and header buttons bend
and blur the page as it moves behind them.

| Phone | What you see |
| :-- | :-- |
| Android 13 or newer | Glass that bends and blurs the page |
| Android 12 | Blurred glass |
| Android 8 to 11 | A painted version of the same look |

The rules behind it are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#look-liquid-glass).

## Download

Get the latest signed build from the [**Releases**](https://github.com/Veda-rathna/lifora/releases/latest) page.

| File | Use it to |
| :-- | :-- |
| `Lifora-3.4.0.apk` | Install on a phone. Allow "Install unknown apps" for your browser or file manager |
| `Lifora-3.4.0.aab` | Upload to the Google Play Console |
| `Lifora-1.2.0-Windows.exe` | Install on Windows 10 or 11. It is not signed: at the warning press More info, then Run anyway |
| `Lifora-1.2.0-Windows.msi` | The same, for people who install programs on many computers |
| `Lifora-1.2.0-Linux.deb` | Install on Ubuntu 22.04, Mint 21 or newer |
| `Lifora-1.2.0-Linux.rpm` | Install on Fedora |
| `Lifora-1.2.0-Mac-Apple-chip.dmg` | Install on a Mac with an Apple chip (M1 or newer), macOS 12 or newer |
| `Lifora-1.2.0-Mac-Intel.dmg` | The same for a Mac with an Intel processor |

On a Mac: open the file, drag Lifora to Applications and open it. It is not signed with an Apple account, so the Mac warns: press Done, then in System Settings, Privacy & Security, press Open Anyway.
Before you connect a computer to Google Drive, open Lifora 3.4.0 or newer once on your phone.

Every Android version is signed with the same key, so a new one installs as an update and keeps your data.

<details>
<summary><b>What changed in each version</b></summary>
<br>

| Version | Highlights |
| :-- | :-- |
| **Computer 1.2.0** | Smooth scrolling, the mouse wheel and keys on the Focus timer, a better task picker, a new Windows setup |
| **Computer 1.1.0** | A Mac version, no title bar, pages that fill the window, opens in less than half the time, Google Drive |
| **3.4.0** | First Lifora for Windows and Linux (1.0.0); the phone gets your data ready for it |
| **3.3.0** | Add by voice: say several money entries at once, in English or Tamil, check the list, save; lengths picked on a clock; "Summary" button on Home |
| **3.2.2** | Bug fixes from a full check of every page: safer sync, Undo in more places, forms that keep what you type |
| **3.2.1** | Every page fades in, Settings too; tapping the open tab no longer makes the page blink |
| **3.2.0** | Add money, tasks and more from the widgets without opening the app |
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

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 (API 26) or newer, built for API 36 |
| Screens | 320 dp phones to tablets, sideways phones, and large text (font scale 1.3) |
| Account | None. A Google account if you want a copy in Google Drive (needs Google Play services) |
| Internet | Only for Google Drive |

## Build from source

> [!IMPORTANT]
> You need **JDK 17 or newer** and the **Android SDK** with platform 36 and build tools 36 (Android Studio installs these).

```bash
git clone https://github.com/Veda-rathna/lifora.git
cd lifora
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew testDebugUnitTest assembleDebug        # test, then build a debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

| Command | Result |
| :-- | :-- |
| `./gradlew assembleDebug` | Debug APK in `app/build/outputs/apk/debug/` |
| `./gradlew testDebugUnitTest` | All unit tests (rules, sync, merge) |
| `./gradlew recordRoborazziDebug` | Screenshots of every screen on 7 device sizes |
| `./gradlew assembleRelease` | Signed release APK (needs `keystore.properties`) |
| `./gradlew bundleRelease` | Play Store bundle (`.aab`) |

<details>
<summary><b>Signing a release</b></summary>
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

Full details are in [docs/BUILD.md](docs/BUILD.md).

## Architecture

```mermaid
flowchart LR
    UI["ui/<br>Compose screens"] -->|"update { state -> ... }"| Store["data/StateStore<br>one copy of the data"]
    Store -->|"StateFlow"| UI
    UI --> Domain["domain/<br>rules, pure Kotlin"]
    Store <-->|"every edit"| Disk[("phone storage")]
    Store <-->|"copies + merge"| Drive[("the person's own<br>Google Drive")]
    Domain --> Notify["notify/<br>Android reminders"]
```

| Package | What lives there |
| :-- | :-- |
| `model/` | `State` and every data class |
| `core/` | JSON setup, unknown-field keeping, and the two-phone merge |
| `data/` | `StateStore` (the data on the phone, saving, merge), Google Drive, attached files |
| `domain/` | The app's rules: dates, repeats, bills, finance, calendar, quick add and more. No Android imports |
| `ui/` | Theme, shared widgets, the app shell, and one package per tab |
| `widget/` | Home screen widgets, drawn with RemoteViews |
| `notify/` | Reminders worked out on the phone (WorkManager and exact alarms) |

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the rules every change follows, and
[docs/inventory.md](docs/inventory.md) for the full feature checklist.

<details>
<summary><b>Tech stack</b></summary>
<br>

| Area | Library |
| :-- | :-- |
| Language | Kotlin 2.2.21, coroutines, kotlinx.serialization |
| UI | Jetpack Compose (BOM 2025.11), Material 3, Navigation Compose |
| Glass | Backdrop 1.0.6 (`io.github.kyant0:backdrop`) |
| Google Drive | Drive REST API with OkHttp 4, Google Identity (`play-services-auth` 22) |
| Background work | WorkManager, AlarmManager |
| Storage | JSON file cache, SharedPreferences |
| Tests | JUnit 4, Robolectric 4.16, Roborazzi 1.50 |
| Build | Android Gradle Plugin 8.13, Gradle 8.14 |

</details>

## Testing

The rules in `domain/` cover dates, repeats, bills and budgets, each with its tests. Saving to Google Drive is tested against a
stand-in for Drive, with several phones at once. Run them with:

```bash
./gradlew testDebugUnitTest
```

### Screenshots from the tests

Every screen is drawn by [Roborazzi](https://github.com/takahirom/roborazzi) on seven devices, from a 320 dp phone to
a tablet, a sideways phone and a phone with large text. This catches cut-off text and broken layouts without an
emulator.

```bash
./gradlew recordRoborazziDebug      # every screen, every device
```

Pictures are written to `app/build/outputs/roborazzi/<device>/`. The pictures on this page come from the same tests,
with sample data; [docs/BUILD.md](docs/BUILD.md#readme-pictures) shows how to draw them again.

## Status

- [x] Offline use, and a copy in the person's own Google Drive with two-phone merge ([how it works and setup](docs/GOOGLE_DRIVE.md))
- [x] Reminders as Android notifications
- [ ] Play Store listing

> [!NOTE]
> Some saved names on the phone keep the app's old name, **remember** (for example `remember.focus`). This is on purpose, so
> updates keep people's settings.

---

<div align="center">
<sub><b>Lifora</b> · native Android · Kotlin and Jetpack Compose</sub>
</div>
