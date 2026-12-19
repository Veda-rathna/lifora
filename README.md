<div align="center">

<img src="docs/screenshots/icon.png" width="96" alt="Lifora icon">

# Lifora for Android

**Tasks, bills, habits, money and reminders in one place.**<br>
A fully native Android app, built with Kotlin and Jetpack Compose.

[![Version](https://img.shields.io/badge/version-2.0.0-f2f2f3?style=flat-square&labelColor=1e1e22)](https://github.com/Veda-rathna/lifora-android/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=1e1e22)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=1e1e22)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=1e1e22)](https://developer.android.com/compose)
[![Tests](https://img.shields.io/badge/tests-600%2B-2ea043?style=flat-square&logo=junit5&logoColor=white&labelColor=1e1e22)](#testing)

[Download](#download) · [Features](#features) · [Screenshots](#screenshots) · [Build](#build-from-source) · [Architecture](#architecture)

<br>

<img src="docs/screenshots/hero.png" alt="Lifora on Android: Home, Money and Calendar" width="100%">

</div>

---

## Overview

Lifora keeps the everyday things of life in one calm, dark app: what to do today, which bills are due, how the money
went this month, which habits are on track, and when the bike needs its next service.

This repository is the **native Android app**. It signs in to the same Lifora account as the web app and keeps the
data in sync both ways, so the phone and the computer always show the same thing.

> [!NOTE]
> No WebView and no web code. Every screen is drawn in Jetpack Compose, and the app's rules (dates, repeats, bills,
> budgets, reminders) are ported one to one from the web app and covered by unit tests.

## Features

<table>
<tr>
<td width="50%" valign="top">

### Plan the day
- **Home** with today's list, overdue items, this week's load and a month at a glance
- **Tasks** with Inbox, Active, Waiting, Someday, steps, life areas and templates
- **Calendar** in Day, 3 days, Week, Month, Year and List views
- **Quick add** in plain words: *"Pay rent 15k on 5th every month"*
- **Voice** entry for tasks and expenses

</td>
<td width="50%" valign="top">

### Keep money in view
- **Overview** of income, spending, savings and savings rate
- **Bills and subscriptions** with autopay and due dates
- **Budgets, savings goals** and a monthly **report**
- **Net worth**, accounts, loans and cards
- **Owed money, shared trips** and **trading** notes

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Build good habits
- **Habits** with streaks and a 12-week heat map
- **Focus** timer with sessions linked to tasks
- **Goals** with progress
- **Insights** and a weekly **review**

</td>
<td width="50%" valign="top">

### Look after things
- **Assets** such as vehicles and appliances, with meter readings
- **Maintenance** by kilometres or by date
- **Renewals** for insurance, licence, PUC, warranty and more
- **Reminders** as Android notifications, with a morning brief

</td>
</tr>
</table>

**Also built in:** works offline and syncs later, merges edits from two devices, search across everything, export to
PDF and Excel, backup and restore, and a real back button that closes sheets first.

## Screenshots

<table>
<tr>
<td align="center"><img src="docs/screenshots/phone/home.png" width="200" alt="Home"><br><sub><b>Home</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/tasks.png" width="200" alt="Tasks"><br><sub><b>Tasks</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/calendar-week.png" width="200" alt="Calendar week"><br><sub><b>Calendar, week</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/calendar-month.png" width="200" alt="Calendar month"><br><sub><b>Calendar, month</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/phone/money-overview.png" width="200" alt="Money overview"><br><sub><b>Money</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/money-report.png" width="200" alt="Money report"><br><sub><b>Monthly report</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/money-bills.png" width="200" alt="Bills"><br><sub><b>Bills</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/add-menu.png" width="200" alt="Add menu"><br><sub><b>Add anything</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/phone/habits.png" width="200" alt="Habits"><br><sub><b>Habits</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/focus.png" width="200" alt="Focus timer"><br><sub><b>Focus</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/insights.png" width="200" alt="Insights"><br><sub><b>Insights</b></sub></td>
<td align="center"><img src="docs/screenshots/phone/assets.png" width="200" alt="Assets"><br><sub><b>Assets</b></sub></td>
</tr>
</table>

<details>
<summary><b>Tablets and sideways phones</b></summary>
<br>

On wider screens the bottom bar turns into a side rail and pages use the extra room.

<table>
<tr>
<td align="center"><img src="docs/screenshots/tablet/tablet-home.png" width="260" alt="Tablet home"><br><sub><b>Home</b></sub></td>
<td align="center"><img src="docs/screenshots/tablet/tablet-calendar.png" width="260" alt="Tablet calendar"><br><sub><b>Calendar</b></sub></td>
<td align="center"><img src="docs/screenshots/tablet/tablet-money.png" width="260" alt="Tablet money"><br><sub><b>Money</b></sub></td>
</tr>
</table>

<img src="docs/screenshots/tablet/landscape-home.png" width="100%" alt="Sideways phone">

</details>

> [!TIP]
> The pictures are made by the test suite, not by hand. See [Screenshots from the tests](#screenshots-from-the-tests).

## Download

Signed builds are on the [**Releases**](https://github.com/Veda-rathna/lifora-android/releases) page.

| Version | What it is | Files |
| :-- | :-- | :-- |
| **2.0.0** | Fully native app (this repository) | `Lifora-2.0.0.apk`, `Lifora-2.0.0.aab` |
| 1.0.0 | First build, a thin wrapper around the web app | `Lifora-1.0.0.apk`, `Lifora-1.0.0.aab` |

- **`.apk`**: install directly on a phone (allow "Install unknown apps" for your browser or file manager).
- **`.aab`**: the bundle for the Google Play Console.

Both versions use the same package name and signing key, so 2.0.0 installs as an update over 1.0.0.

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 (API 26) or newer, built for API 36 |
| Screens | 320 dp phones to tablets, sideways phones, and large text (font scale 1.3) |
| Account | A Lifora account (the same one as the web app) |
| Internet | Needed the first time on a new device; after that the app works offline |

## Build from source

> [!IMPORTANT]
> You need **JDK 17 or newer** and the **Android SDK** with platform 36 and build tools 36 (Android Studio installs these).

```bash
git clone https://github.com/Veda-rathna/lifora-android.git
cd lifora-android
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
    Store <-->|"offline copy"| Disk[("phone storage")]
    Store <-->|"/api/state<br>rev + merge"| Server[("Lifora server<br>shared with the web app")]
    Domain --> Notify["notify/<br>Android reminders"]
```

| Package | What lives there |
| :-- | :-- |
| `model/` | `State` and every data class, field for field with the web app's data |
| `core/` | JSON setup, unknown-field keeping, and the two-device merge |
| `data/` | Server calls, cookie sign-in, `StateStore` (data, offline copy, saving, merge) |
| `domain/` | The app's rules: dates, repeats, bills, finance, calendar, quick add and more. No Android imports |
| `ui/` | Theme, shared widgets, the app shell, and one package per tab |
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
| Networking | OkHttp 4 |
| Background work | WorkManager, AlarmManager |
| Storage | JSON file cache, SharedPreferences |
| Tests | JUnit 4, Robolectric 4.16, Roborazzi 1.50 |
| Build | Android Gradle Plugin 8.13, Gradle 8.14 |

</details>

## Testing

The rules in `domain/` are ported from the web app together with their tests, so both apps give the same answers for
dates, repeats, bills and budgets. Run them with:

```bash
./gradlew testDebugUnitTest
```

### Screenshots from the tests

Every screen is drawn by [Roborazzi](https://github.com/takahirom/roborazzi) on seven devices, from a 320 dp phone to
a tablet, a sideways phone and a phone with large text. This catches cut-off text and broken layouts without an
emulator.

```bash
./gradlew recordRoborazziDebug                                        # every screen, every device
LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --tests '*Readme*'  # the README pictures
```

Pictures are written to `app/build/outputs/roborazzi/<device>/`.

## Status

| | |
| :-- | :-- |
| Done | All tabs, forms, sheets and settings from the web app; offline use and sync; reminders |
| Coming | "Continue with Google" sign-in and connecting Google Calendar from the app (needs server work, see [docs/GOOGLE_SIGNIN.md](docs/GOOGLE_SIGNIN.md)) |
| Coming | Testing on real devices and a Play Store listing |

## Project notes

- Saved names on the server and in the data keep the app's old name, **remember** (for example the
  `remember_session` cookie). They are kept on purpose so existing accounts keep working.
- The app has no emojis and no browser-style pop-ups; questions and pickers are the app's own dialogs and sheets.

---

<div align="center">
<sub>Lifora · native Android · Kotlin and Jetpack Compose</sub>
</div>
