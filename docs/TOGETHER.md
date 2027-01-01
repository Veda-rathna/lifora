# Lifora and Social Link together (test version only)

Somebody who has both apps, and says yes in both, shares people, birthdays, tasks and money owed between them through two small files in their **own** Google Drive.
There is no server. Each app works alone as before. Only the lab build ("Lifora Test") has any of this: `TOGETHER_BUILD` is false everywhere else, and then nothing of it is drawn, sent or read.

The format is written down in the other repository and holds for both apps: `docs/together/FORMAT.md` of `Veda-rathna/social-link`. **Never change it on one side only.**

## What holds
- Money is changed only in Lifora. Only Social Link reminds of birthdays, reminders and events: Lifora shows them on Home and in the calendar, never in a notification, a widget or Google Calendar.
- **Hidden tasks never reach the shared file.** `Together.build` itself starts with `Hidden.without`, so no caller can forget it. Tasks without a person, notes about a person, accounts and everything else stay out too.
- Each app writes only its own file. What it wants changed in the other one it asks for (`requests`), and the home answers once (`answers`), also with two devices or a lost answer.
- A file that cannot be read, is newer than this version, or has too much in it changes nothing: what was known stays.
- Nobody is tied to a person without a yes. Equal names are only offered.
- A link from Social Link only opens a page.

## Where it is
| File | What |
| --- | --- |
| `domain/Together.kt` | the rules: reading and writing the format, requests, matches, birthdays. No files, no network |
| `data/SharedFiles.kt` | the two files: in Google Drive (`SharedDrive`), or on the device with a pretend Social Link (`PretendDrive`, `PretendSocialLink`) |
| `data/TogetherSync.kt` | when they are read and written, connecting, disconnecting, what went wrong |
| `ui/together/` | Settings > Social Link, people in the task form and in Money owed, the tile on Home, the days in the calendar |
| `model/State.kt` | `Task.people`, `MoneyPerson.person`, `GroupMember.person`, and `together`, `togetherAsks`, `togetherDone`. Old versions keep what they do not know |

Backups leave the connection out (`Together.withoutLink`), so bringing one back never connects by itself.

The lab build marks its own copy in Google Drive and refuses one without the mark (`data/DriveCopy.kt`), so it never touches the data of the real Lifora, even if it were signed in with the real app's Google project by mistake.

## Trying it without Google
Settings > Social Link > **Use a pretend Social Link**. Made-up people appear, and "Play Social Link" below ticks a task, matches a name or ends it from the other side. Nothing leaves the device.

## One-time setup in Google Cloud, for the test with real accounts
Make a **new project named "Lifora Test"**. Never use Lifora's real one.
1. Switch on the Google Drive API (and the Google Picker API if Google asks for it).
2. Audience: External, in testing, with the testers' Google accounts as test users. Data access: `.../auth/drive.appdata` and `.../auth/drive.file`.
3. Clients: an Android client with the package `com.lifora.app.lab` and the SHA-1 of the key that signed the file you install (`apksigner verify --print-certs app-lab.apk`).
4. Nothing goes into the code: Google knows the app by its package and key.

Lifora asks for `drive.file` in a request of its own, apart from the one for its data, and only when somebody connects. Joining files that Social Link made shows Google's own file picker; only the picked files can be opened.

**Not tried yet:** any of this with a real Google account or a real phone. What that test shows may still change the format a little.

## Tests
`TogetherTest` (rules), `TogetherSyncTest` (two devices, lost answers, broken and deleted files, disconnecting), `SocialLinkTest` (every page by hand), `LaunchTest` (links). The examples of the other repository are in `app/src/test/resources/together`.
