**A new Lifora now asks which features you need, one page at a time. You can also leave out Money.**

An older version. **[Newest version and all versions by device](https://github.com/Veda-rathna/lifora/releases/latest)**

<details>
<summary><b>What changed</b></summary>
<br>

![The first start of Lifora: the features, then the theme and colour](https://raw.githubusercontent.com/Veda-rathna/lifora/main/docs/screenshots/new-in-3.18.webp)

### Every new thing in full

- **The first start** is for new installations. If you have Lifora already, everything stays as it is
- **Money** in the first start has a page of its own, with the features of Money and your currency
- **Sample data**: a new Lifora can start with sample data, which you can remove again in one step

### How to install it from a computer

1. Download `Lifora-1.13.0-iPhone.ipa` from this page
2. Install iTunes from [Apple's site](https://support.apple.com/en-us/106372) and [iLoader](https://iloader.app). A Mac needs only iLoader
3. Connect the iPhone by cable, unlock it and press Trust
4. Open iLoader, sign in with your Apple account, choose your iPhone, press Import IPA and pick the file
5. On the iPhone: Settings > General > VPN & Device Management > your Apple account > Trust
6. Turn on Settings > Privacy & Security > Developer Mode. The iPhone restarts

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
- A device that still has an older version still shows Money when it is switched off here, because it does not know that choice yet
- The picture above shows an Android phone

</details>

<details>
<summary><b>Files and technical details</b></summary>
<br>

| File | Use it to |
| :-- | :-- |
| `Lifora-1.13.0-iPhone.ipa` | Install on an iPhone with iOS 16 or newer |

Lifora for Android, Windows, Mac and Linux is on the [latest release](https://github.com/Veda-rathna/lifora/releases/latest) page.

| | |
| :-- | :-- |
| iPhone app | `com.lifora.app`, 1.13.0 (build 18), iOS 16 or newer |
| Signature | None of Apple's. iLoader signs it with your own account |
| SHA-256 | `6d30a8b9bc20242bd0894c6c91f83423c1c5679196bb9bf205d7a18b3c0d107e` |

</details>
