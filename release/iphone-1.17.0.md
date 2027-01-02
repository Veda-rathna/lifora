**Lifora and Social Link work together: your people, their birthdays, tasks and money owed in both apps, with no server between them.**

An older version. **[Newest version and all versions by device](https://github.com/Veda-rathna/lifora/releases/latest)**

<details>
<summary><b>What changed</b></summary>
<br>

![Home with birthdays from Social Link, and the page where the two apps are connected](https://raw.githubusercontent.com/Veda-rathna/lifora/main/docs/screenshots/new-in-3.22.webp)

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
| SHA-256 | `3b9efc1bb1b0fe34da1805c00d17339c3f33862abafd3e5b0016494ccc182bfe` |

</details>
