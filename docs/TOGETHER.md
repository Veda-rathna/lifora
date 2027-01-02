# Lifora and Social Link together

Somebody who has both apps, and says yes in both, shares people, birthdays, tasks and money owed between them through two small files in their **own** Google Drive.

> Money owed is no longer shared: it is in the app Money now ([MONEY_APP.md](MONEY_APP.md)), which has no connection with Social Link yet. What is said about it below is for when it has one.
There is no server. Each app works alone as before. Until somebody connects, Lifora only offers it (Settings > Social Link, and a question at the first start): nothing is sent or read.

"Lifora Test" is an app of its own for Android, iPhone and computers (`LAB` in `platform/Platform.kt`, `Together.test`). It works with the test version of Social Link only, and the normal apps only with each other:

| | Normal | Lifora Test |
| --- | --- | --- |
| Folder in Drive | `Social Link and Lifora` | `Social Link and Lifora (test)` |
| `"test": true` in the files | left out; a file that has it is refused | there; a file without it is refused |
| Opens the other app with | `sociallink://` | `sociallink-test://` |
| Opened by | `lifora://` | `lifora-test://` |
| Pretend Social Link | no | yes |

The format is written down in the other repository and holds for both apps: `docs/together/FORMAT.md` of `Veda-rathna/social-link`. **Never change it on one side only.**

## What holds
- Money is changed only in Lifora. Only Social Link reminds of birthdays, reminders and events: Lifora shows them on Home and in the calendar, never in a notification, a widget or Google Calendar.
- **Hidden tasks never reach the shared file.** `Together.build` itself starts with `Hidden.without`, so no caller can forget it. Tasks without a person, notes about a person, accounts and everything else stay out too.
- Each app writes only its own file. What it wants changed in the other one it asks for (`requests`), and the home answers once (`answers`), also with two devices or a lost answer.
- A file that cannot be read, is newer than this version, or has too much in it changes nothing: what was known stays.
- Nobody is tied to a person without a yes. Equal names are only offered.
- A link from Social Link only opens a page.
- **Sample data stays out of the real files.** "Try with sample data" shows what the connection brings (`domain/SampleLink.kt`): the same made-up people, birthdays and plans as in Social Link's own sample, so change them in both. Neither app writes its sample into the files or offers to match it, and a real connection takes its place.

## Where it is
| File | What |
| --- | --- |
| `domain/Together.kt` | the rules: reading and writing the format, requests, matches, birthdays. No files, no network |
| `data/SharedFiles.kt` | the two files: in Google Drive (`SharedDrive`), or on the device with a pretend Social Link (`PretendDrive`, `PretendSocialLink`) |
| `data/TogetherSync.kt` | when they are read and written, connecting, disconnecting, what went wrong |
| `ui/together/` | Settings > Social Link, people in the task form and in Money owed, the tile on Home, the days in the calendar |
| `model/State.kt` | `Task.people`, `MoneyPerson.person`, `GroupMember.person`, and `together`, `togetherAsks`, `togetherDone`. Old versions keep what they do not know |

Backups leave the connection out (`Together.withoutLink`), so bringing one back never connects by itself.

The lab build saves in Google Drive under names of its own (`Drive.STATE`), so it never touches the data of the real Lifora in the same Google project, and the real one never sees what was only a try.

## "Lifora Test" on each device
| | Made with | Its own |
| --- | --- | --- |
| Android | `./gradlew assembleLab` | app `com.lifora.app.lab`, links `lifora-test://`, brown icon |
| iPhone | `LIFORA_LAB=1 .github/iphone/ipa.sh Lifora-Test.ipa` | app `com.lifora.app.lab`, group `group.com.lifora.app.lab`, links `lifora-test://` |
| Windows, Mac, Linux | `LIFORA_LAB=1 ./gradlew :desktop:packageTest` | one file to unpack, no installer; folder `LiforaTestData`, `Lifora Test` or `lifora-test`; its own key and autostart. No links yet, and no "AI assistants" page, which would put it in the place of the real Lifora there |

It never asks for updates, and the normal Lifora never offers it. The builds do not take the real app's Google clients, also when those are set.
The workflow "Lifora Test" (`.github/workflows/lab.yml`) makes all of them and starts the computer versions once; with "publish" ticked it waits for the owner's approval and puts them on a release page with a tag `social-link-test-1`, `-2` and so on, marked as a test. The text of the page is `.github/lab.md`.

## Trying it without Google
Settings > Social Link > **Use a pretend Social Link**. Made-up people appear, and "Play Social Link" below ticks a task, matches a name or ends it from the other side. Nothing leaves the device.

## One-time setup in Google Cloud, for the test with real accounts
Lifora's real project will do ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md), "The two test apps"); then only the clients of step 3 are new, and `drive.file` if it is missing. Or make a new project for it:
1. Switch on the Google Drive API (and the Google Picker API if Google asks for it).
2. Audience: External, in testing, with the testers' Google accounts as test users. Data access: `.../auth/drive.appdata` and `.../auth/drive.file`.
3. Clients: an Android client with the package `com.lifora.app.lab` and the SHA-1 of the key that signed the file you install (`apksigner verify --print-certs app-lab.apk`). What the workflow publishes is signed with the real Lifora's key: `CA:12:84:01:DE:13:DE:8C:5B:68:C2:01:44:5F:40:AD:1A:6D:94:AB`.
4. For Android nothing goes into the code: Google knows the app by its package and key. For the others make a client of the type "Desktop app" and one of the type "iOS" (bundle ID `com.lifora.app.lab`) and give them to the build as `LIFORA_LAB_GOOGLE_CLIENT_ID`, `LIFORA_LAB_GOOGLE_CLIENT_SECRET` and `LIFORA_LAB_GOOGLE_IOS_CLIENT_ID`. On GitHub: repository Settings, Secrets and variables, Actions, as secrets with these names; the workflow "Lifora Test" puts them in.

Lifora asks for `drive.file` in a request of its own, apart from the one for its data, and only when somebody connects. Joining files that Social Link made shows Google's own file picker; only the picked files can be opened.

The normal Lifora needs the same in its real project: the Picker API on and `drive.file` under Data access. Its clients stay as they are, and `drive.file` is not a sensitive permission.

**Not tried yet:** any of this with a real Google account or a real phone. What that test shows may still change the format a little.

## Tests
`TogetherTest` (rules), `TogetherSyncTest` (two devices, lost answers, broken and deleted files, disconnecting), `SocialLinkTest` (every page by hand), `LaunchTest` (links), `GoogleTest` (the computer's second key). `TogetherExamples` holds the examples of the other repository.
