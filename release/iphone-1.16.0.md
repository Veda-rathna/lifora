**Kinds of days for your calendar, numbers and a weekly score for your goals, and a way back for everything an AI assistant deletes.**

An older version. **[Newest version and all versions by device](https://github.com/Veda-rathna/lifora/releases/latest)**

<details>
<summary><b>What changed</b></summary>
<br>

![A goal with its numbers and weekly score, and the score week by week](https://raw.githubusercontent.com/Veda-rathna/lifora/main/docs/screenshots/new-in-3.21.webp)

### Every new thing in full

- **Day types** are in the calendar, in Settings > Planning and in the search. A type can have a colour, busy hours, its own planning hours and its own tasks. Take the type off a date, and the date is as it was. What you ticked or changed stays
- **Numbers**: add them in the form of a goal, each with a unit, a start and a target, also one that goes down. There is one number for a day, and together they count as one part of the goal
- **The weekly score** counts the days of a goal's habits and the dates of its tasks. What you skip on purpose does not count. It also knows the weeks before this version
- **Deleted by assistants** is in Settings > Backup and export, once an assistant on your computer has deleted something. Put back one thing or all, or delete it for good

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
- Update all your devices. An older version does not show day types, goal numbers and what an assistant deleted. Nothing is lost, except a change made offline there to something an assistant has deleted since
- Deleting by assistants was tested with a stand-in, not yet with the real Claude app or a real Google Drive

</details>

<details>
<summary><b>Files and technical details</b></summary>
<br>

| File | Use it to |
| :-- | :-- |
| `Lifora-1.16.0-iPhone.ipa` | Install on an iPhone with iOS 16 or newer |

Lifora for Android, Windows, Mac and Linux is on the [latest release](https://github.com/Veda-rathna/lifora/releases/latest) page.

| | |
| :-- | :-- |
| iPhone app | `com.lifora.app`, 1.16.0 (build 21), iOS 16 or newer |
| Signature | None of Apple's. iLoader signs it with your own account |
| SHA-256 | `60cc59ba471631992c351a198e9c4fd752fdfc6fe5bd3c2af209b664297a15e9` |

</details>
