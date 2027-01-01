**Lifora and Social Link work together: your people, their birthdays, tasks and money owed in both apps, with no server between them.**

**Download:** [`Lifora-1.17.0-iPhone.ipa`](https://github.com/Veda-rathna/lifora/releases/download/iphone-1.17.0/Lifora-1.17.0-iPhone.ipa) for iOS 16 or newer. It is installed from a computer, see the steps below.

> [!IMPORTANT]
> Apple makes free accounts refresh the app every 7 days. Never delete Lifora to refresh it: that also deletes what is not in Google Drive yet. It has been installed on three real devices.

Other devices: [Android, Windows, Mac and Linux](https://github.com/Veda-rathna/lifora/releases/latest)

## What's new

- **Lifora with Social Link**: if you use both apps, connect them in Settings > Social Link. They share through a folder in your own Google Drive
- **Birthdays from Social Link** show on Home and in the calendar, with reminders and events
- **People on a task**: give a task one of your people, and Social Link shows it with them
- **You choose what is shared**: people, tasks and money owed each have a switch. Hidden tasks are never shared

![Home with birthdays from Social Link, and the page where the two apps are connected](https://raw.githubusercontent.com/Veda-rathna/lifora/main/docs/screenshots/new-in-3.22.webp)

<details>
<summary><b>How to install it from a computer</b></summary>
<br>

1. Download `Lifora-1.17.0-iPhone.ipa` from this page
2. Install iTunes from [Apple's site](https://support.apple.com/en-us/106372) and [iLoader](https://iloader.app). A Mac needs only iLoader
3. Connect the iPhone by cable, unlock it and press Trust
4. Open iLoader, sign in with your Apple account, choose your iPhone, press Import IPA and pick the file
5. On the iPhone: Settings > General > VPN & Device Management > your Apple account > Trust
6. Turn on Settings > Privacy & Security > Developer Mode. The iPhone restarts

</details>

<details>
<summary><b>All changes and good to know</b></summary>
<br>

### Every new thing in full

- **Connecting** asks for a yes in both apps. Google then asks once more, for the two shared files only. Until you connect, the only new things are a row in Settings and one question at the first start
- **The folder** is called "Social Link and Lifora", and you can see it in your Google Drive. Each app writes only its own file in it
- **Only Social Link reminds you** of birthdays, reminders and events that come from it. Lifora shows them, so nothing rings twice
- **Money owed** is changed only in Lifora. Social Link shows it
- **Ticks go both ways**: tick a shared task in Social Link or one of its reminders in Lifora, and the other app follows
- **The same person** is never joined by itself. Lifora offers equal names, and you say yes
- **Disconnect** at any time in Settings > Social Link. Lifora then empties its file

### Good to know

- Tested with automatic tests, not yet on a real phone, Windows PC or Mac
- The lock covers the pages of Lifora. It does not encrypt the data. Reminders and widgets still show what you did not hide
- The island needs iOS 16.2, and its buttons need iOS 17
- Pause in the island can take a while to show, or not show until you open Lifora. On the slow Mac we test on it took 12 to 46 seconds; how it is on a real iPhone is not known yet
- **Coming from an earlier version**: install this file over the old app, with the same program and the same Apple account as before. Your data stays
- When a timer ends while Lifora is closed, you get the usual notification, and the Dynamic Island says "Done" until you open Lifora
- **It has to be refreshed every 7 days.** That is Apple's rule for free accounts. Install it again with iLoader, over the old app. Your data stays
- **Never delete Lifora to refresh it.** That also deletes what is not in Google Drive yet
- **Installed on three real devices** with iLoader. The automatic tests run on Apple's iPhone simulator. The Dynamic Island, Google sign-in, widgets, reminders and voice have not been checked one by one on a real iPhone
- Widgets show your data and open the app. Things cannot be ticked off in them
- Tamil by voice works only if Apple offers it on your iPhone
- Budgets, savings, money owed, trading, renewals and voice use only your main currency
- You need [Social Link](https://github.com/Veda-rathna/social-link/releases/latest) 0.14.0 or newer, and the same Google account in both apps
- The two real apps have not been tried together yet. The way through Google Drive was tested with two small test apps and real files, the rest with a stand-in for Social Link. Please tell us if something looks wrong
- Update all your devices before you connect. An older version does not show this, and erasing everything there ends the connection
- The picture above shows an Android phone

</details>

<details>
<summary><b>Files and technical details</b></summary>
<br>

| File | Use it to |
| :-- | :-- |
| `Lifora-1.17.0-iPhone.ipa` | Install on an iPhone with iOS 16 or newer |

Lifora for Android, Windows, Mac and Linux is on the [latest release](https://github.com/Veda-rathna/lifora/releases/latest) page.

| | |
| :-- | :-- |
| iPhone app | `com.lifora.app`, 1.17.0 (build 22), iOS 16 or newer |
| Signature | None of Apple's. iLoader signs it with your own account |
| SHA-256 | `IPA_SHA256` |

</details>

<details>
<summary><b>All iPhone versions</b></summary>
<br>

| Version | Highlights |
| :-- | :-- |
| [1.17.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.17.0) | Lifora together with the app Social Link: people, birthdays, tasks and money owed in both, through your own Google Drive |
| [1.16.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.16.0) | Day types such as College day, with their own tasks and hours; numbers and a weekly score for each goal; what an AI assistant deleted can be put back |
| [1.15.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.15.0) | A bucket list and your own top lists on Goals; habits that come after each other; skip or move one date of a repeating task; events from your Lifora calendar in Google offered as tasks |
| [1.14.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.14.0) | The focus timer alone on a black screen while it runs, with the time and your task; a gradient that covers the whole dark page; search fades in and out |
| [1.13.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.13.0) | A new first start: choose your features one page at a time; Money can be switched off as a whole; "Vehicles and home" is called Assets |
| [1.12.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.12.0) | Every page looks the same on smaller phones and with a larger font; a ticked step of a goal can be taken back; the List of the calendar opens smoothly |
| [1.11.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.11.0) | A simpler Lifora: only the pages you use, Money in fewer pages, shorter forms and tidier lists; amounts, accounts and trips in any currency, converted into yours; the search finds pages too |
| [1.10.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.10.0) | A switch in Settings for trying test versions before everybody else |
| [1.9.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.9.0) | Forms ask before losing what you typed; Undo after every delete; Done and Snooze on reminders; quiet hours of your own; a category for each group expense and your own choice for the chart; one form for bills; a first start that asks for your backup, theme and colour |
| [1.8.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.8.0) | Buttons in the Control Center to add things or start the timer; a habit map for every year; hidden tasks and habits open from their own pages; what is new shown after each update; changes saved in the background, so Lifora stays quick with years of data |
| [1.7.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.7.0) | Three themes (Glass, Flat, Lines) in any colour, plain or as a gradient; Settings in clear groups with a search and a guide; the habit map in the colour of the habit |
| [1.6.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.6.0) | Lifora tells you when a new version is out; a main colour that fills the whole app, three new looks (Forest, Sunset, Royal), one reminder per task with Google Calendar, your own name, a sign that shows whether your data is saved, a focus timer that grows and shrinks smoothly |
| [1.5.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.5.0) | Your plans in Google Calendar, with a button that removes them all; your own main colours from a colour wheel, look and tiles the same on all your devices, reminder days picked instead of typed |
| [1.4.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.4.0) | Face ID or Touch ID lock, hidden tasks and habits, repeating expenses such as rent and EMI, donut charts on the Money pages, a design check of every page |
| [1.3.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.3.0) | A new Dynamic Island in the colours of your look, and the focus timer as a pill at the top |
| [1.2.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.2.0) | Tiles you can move, the focus timer in the Dynamic Island, a calendar that follows the finger |
| [1.1.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.1.0) | Make your own task templates and edit every one of them |
| [1.0.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.0.0) | First version, with every page of the Android app |

</details>
