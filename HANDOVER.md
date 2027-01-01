# Handover

State on 1 January 2027. This file is for whoever continues Lifora without the earlier conversations, for example a Claude session in another account. It holds what the code and the other documents do not say: where things stand, what the owner wants, and what was learned the hard way. Where another document covers a subject, this one only links to it.

**This repository is public.** Never commit keys, passwords or personal data, and do not write private plans here.

## Start here

1. [CLAUDE.md](CLAUDE.md): the short rules.
2. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): the design and its rules. Read it before changing anything.
3. [docs/inventory.md](docs/inventory.md): every feature.
4. [docs/BUILD.md](docs/BUILD.md): commands, tests, what GitHub runs and when.
5. [.claude/skills](.claude/skills/README.md): `lifora-design` before any change a person sees, `lifora-quick-check` while working, `lifora-release` before publishing.

| Subject | Document |
| --- | --- |
| Saving, merging, Google sign-in | [docs/GOOGLE_DRIVE.md](docs/GOOGLE_DRIVE.md) |
| Google Calendar, and who reminds | [docs/GOOGLE_CALENDAR.md](docs/GOOGLE_CALENDAR.md) |
| iPhone app and how people install it | [docs/IPHONE.md](docs/IPHONE.md) |
| Update button, What's new, test versions | [docs/UPDATES.md](docs/UPDATES.md) |
| Publishing with the owner's approval | [docs/PUBLISH.md](docs/PUBLISH.md) |
| AI assistants on the computer | [docs/ASSISTANTS.md](docs/ASSISTANTS.md) |
| Every version | [docs/CHANGELOG.md](docs/CHANGELOG.md) |

## Where things stand

Lifora is a life management app (tasks, calendar, money, habits, goals, focus timer, assets) for Android, iPhone, Windows, Mac and Linux. There is no server and no Lifora account.

| App | Newest official version | Internal number | Next one |
| --- | --- | --- | --- |
| Android | [3.21.0](https://github.com/Veda-rathna/lifora/releases/tag/v3.21.0) | `versionCode` 43 | higher in both |
| Computer | [1.19.0](https://github.com/Veda-rathna/lifora/releases/tag/computer-1.19.0), the "latest" on GitHub | | higher |
| iPhone | [1.16.0](https://github.com/Veda-rathna/lifora/releases/tag/iphone-1.16.0) | build 21 | higher in both |

- Everything finished is in `main` and published. The last published app change is [PR 138](https://github.com/Veda-rathna/lifora/pull/138). [PR 136](https://github.com/Veda-rathna/lifora/pull/136) makes 3.22.0, computer 1.20.0 and iPhone 1.17.0 (Lifora together with Social Link); these numbers are taken.
- The newest test version is `test-3.17.2`. It is older than the official ones, so nobody is offered it.
- The README and the [website](https://veda-rathna.github.io/lifora/) point to the versions above.

The many `claude/project-thread-...` branches belong to earlier work that went out long ago. Git calls some of them "not merged", because several were joined into one pull request first. Start new work from `main`, never from one of them.

## What the owner wants

These are decisions made in earlier conversations. They still hold until the owner says otherwise. They describe wishes; they are not an approval for a new merge or release.

### Working together
- Answer in English, in plain words, and short.
- Work with few tokens: look code up with `tools/codegraph/run.sh`, test with `tools/quick-check/run.py`, and use a smaller model where it is good enough, but the best one where the result is better for it.
- No mistakes matters more than speed. Say plainly what was not tried on a real device.
- After a usage limit, pick unfinished work up again without asking.
- Merging and publishing each need the owner's word. "Test version" means a pre-release, never an official one.
- Finish and join several changes first, then publish once.
- Clear faults may be repaired. Changes to how the app works go to the owner as a list first.

### The app
- **Fully native.** No web view, and the computer app is not a stretched phone page.
- **Separate from the web app** (`remember-app`): no shared data, server or account, and no changes there for Lifora's sake.
- **Easy and uncluttered.** People should not have to search for an option or forget that it exists. An option stands only once on a screen. New features go to the place ARCHITECTURE.md gives them ("Where things are").
- **Nothing breaks when something is added.** A new page goes into the app's own lists, so that `EveryPageTest` opens it.
- **Same look on every phone** (`SameSize`), and every page and section fades in. Tapping the page that is already open animates nothing.
- **Everything that can be ticked or deleted can be undone.**
- **Settings and data survive** every update and sync. An update never changes a look somebody chose.
- **Three themes only**: Glass, Flat, Lines. The colour makes the difference, and gradients stay moderate. A new installation starts flat, white and dark.
- **Nobody types a value in a special format**: dates, lengths and reminder days are picked.
- **No double reminders**: Google Calendar comes first where it is sure to remind.
- **Names**: the page is "Assets" (not "Vehicles and home"). Settings do not mention Quick Settings or Control Center; the buttons themselves stay.
- **iPhone without a paid Apple account.** Every feature must work with a free one. The installer we recommend is iLoader.
- **No collecting of data.** AI assistants connect only on the computer, start switched off, and never see hidden things.

### README and website
- After **every official release** the README and the website point to it, without asking again. Test versions change neither. How: "After a release" below.
- The README is a product page: no developer detail, no link to the web app, only released features. Change README and website together.
- The website should feel like a product page: smooth scrolling, little text, every picture and sentence only once, no parts that stick or pop in, working without JavaScript and with reduced motion.
- Release pages stay tidy and sorted by device. Old versions are never hidden or deleted.

## Releases

[docs/PUBLISH.md](docs/PUBLISH.md) and the skill `lifora-release` have the steps. In short: raise the numbers, write `ReleaseNotes.kt`, put the pages in `release/`, merge, and give the owner the link of the "Publish" run. **Only the owner approves it.**

What those documents do not say:

- **The "newest kit in the project's files"** that the skill mentions was in the earlier account's storage and is not here. Use the folder [release/](release) as the model instead: `v3.20.0.md`, `computer-1.18.0.md` and `iphone-1.15.0.md` show the newest layout, the other three the short layout of a replaced page. Move the list of versions to the new page and add its row.
- **The "Publish" workflow has done two real releases**, 3.19.0 and 3.20.0, and all files were right.
- **Cloud sessions of Claude could not** create releases, download workflow files or change GitHub's About box (403). The workflow solves the first two for official versions.
- **Test versions** still need a computer where `gh` is signed in as the owner: download the installers of the green runs, rename them to `Lifora-<number>-test...`, and create one pre-release with the tag `test-<Android number>` and `--latest=false`. [docs/UPDATES.md](docs/UPDATES.md), "When publishing", has the rules for the names.
- **A green "Everything this change needs has passed" can mean "replaced by a newer run".** Its log must list every part.
- **An official release without everything that is on main**: commit on the last official state in a branch and start the three workflows there by hand. A pull request would test it merged with main.
- **While "Publish" waits for the owner, main may go on.** The run publishes the commit it started from.

### After a release
1. `README.md`: the download buttons at the top and the table. `docs/CHANGELOG.md`: a row for each app. Merge only once the release is out, or the links lead nowhere.
2. Website: the branch `gh-pages` is the website itself, plain HTML without a build. Change the section Download in `index.html`, check that each link answers, and push. It is online about a minute later.
3. After a change to `style.css` or a `.js` file there, raise the `?v=` behind its name.
4. If the app handles data in a new way, `privacy.html` on `gh-pages` must say so **before** the release.

## What has to stay as it is

- The package and bundle name `com.lifora.app`, and the Android signing key. Without that key no installed Lifora can be updated.
- The Google Cloud project. People's hidden Drive folder belongs to it; another project would not see their data. All clients (Android, desktop, iOS) are in that one project.
- The repository's address. Installed apps look for updates at `Veda-rathna/lifora` and open the privacy page at `veda-rathna.github.io/lifora`.
- Tags (`v`, `computer-`, `iphone-`, `test-`) and the ends of the file names: installed apps read them.
- Old saved names with "remember", and the names of widget and tile classes.

## Setting up a new account or machine

- **Repository**: `Veda-rathna/lifora`. It was called `lifora-android` before, and some tools still use that name.
- **GitHub secrets** are already in the repository and stay there: `LIFORA_GOOGLE_CLIENT_ID`, `LIFORA_GOOGLE_CLIENT_SECRET`, `LIFORA_GOOGLE_IOS_CLIENT_ID`, and `LIFORA_SIGNING_KEY` in the environment `release`. Normal work and official releases need no key on the machine.
- **Network of a cloud container**: besides the usual hosts it needs `dl.google.com` (Android SDK) and, to try real exchange rates, `api.frankfurter.dev`. Libraries come from Google's mirror, because Maven Central answered 429.
- **Android SDK**: `tools/quick-check/run.py` installs it in a new container.
- **No Mac is needed** to check the iPhone's Kotlin. Linking, the simulator and the `.ipa` come from GitHub.
- There is no emulator in a cloud container. Pages are checked with pictures (Robolectric and Roborazzi).

## Lessons

### Tests
- A test that reads dates pins `Dates.clock`. On 1 January 2027 several failed without it: the sample data has no expenses on the 1st, the month review comes that day, and a date of another year shows its year.
- `testDebugUnitTest` does not draw pixels. To check drawing or movement use `recordRoborazziDebug`; movement needs frame-by-frame pictures, as in `MessageShots`.
- Robolectric's compiler for Android 13 and 14 shaders is too old for our glass. A failure there proves nothing about a phone.
- Run a release build and the full tests one after the other, not together: memory runs out.
- Never run `./gradlew --stop` while another test run is going. After an Android SDK folder was deleted, `--stop` cures thousands of "Unresolved reference" errors.
- `StateStore` writes in the background: a test that opens a second store on the same file calls `finishWriting()` first.
- `LIFORA_CLEAN_SHOTS=1` with all of `DriveShots` never ends. Draw only `*DriveShots.firstLook`.
- To prove that a test catches a fault, take the repair out once and see it fail.
- Reading a GitHub job log: drop lines over 400 characters first. Pictures are in it as base64.
- "Tests (linux, rest)" stood still once for 45 minutes, and `LockTest` failed once on Windows. Neither cause is known.

### iPhone
- Android, Windows and Linux are published first; the Mac and the iPhone follow in the same run ([docs/PUBLISH.md](docs/PUBLISH.md)). Common code walks through the iPhone app only before a release.
- A draft pull request only **compiles** the iPhone's code. Faults while running show once the pull request is ready and GitHub's Mac walks through the app.
- The iPhone has its own small `java.time` and other classes in `ios/src/java`. A date pattern they do not know (`EEEE` was one) ends the app. So does `\p{N}` in a regular expression.
- No commas in the names of tests: they do not compile for the iPhone.
- GitHub's Macs are slow: a press can take up to a minute there. That is not a fault of Lifora.

### Android and pages
- Opening the page that is already open with `launchSingleTop` makes it grow from nothing. Change its `focus` instead (ARCHITECTURE.md, "How data flows").
- `AnimatedContent` inside `GlassPage` gives one empty frame. Use `GlassPage(section, ...)`.
- Long lists are a `LazyColumn`, or the page opens with a jerk.
- The dark gradient is at its limit of brightness: `LooksTest` fails with anything brighter. Give it more reach or colour, not more light.
- Changing the first start also means changing `setUp` in `WalkTest.swift`, the clicks in `.github/desktop/windows.ps1`, both `EveryPageTest` and `SetupTest`.
- A changed feature or button also changes its lesson in `GuidePage.kt`; a new option goes into `SettingsMap.kt`; a new page gets search words in `Finder.kt`.

### Computer
- On Windows `File.renameTo` does not replace a file. It once lost data; use `moveOver`.
- Measure the start of an installed Lifora, never of the build folder.

### Website
- Test phones with Playwright's `isMobile` and check that `innerWidth` equals the width of the device. Comparing `scrollWidth` with `innerWidth` hides a page that is too wide.

## Not checked yet

Automatic tests pass on every system, but these were never confirmed on real devices, as far as we know:

- The always-on timer, the timer over other apps, Done and Snooze on reminders, Quick Settings and Control Center buttons.
- The lock with Windows Hello and Touch ID.
- The Update button on a real Android phone.
- Google Calendar and Drive sync on several devices with a real account. The events offered as tasks (Claude Duet) were only tried with a simulated Google Calendar.
- ChatGPT, Antigravity and Grok Bot as assistants. Claude's own app does show Lifora's tools, so the sentence "not yet with the real assistants" in the README and on the website can be made more exact once the owner has tried it.

## Open points

- **When deleting by AI assistants is released**, three texts are no longer true: "It can never delete anything" in `README.md`, the picture beside it, and "It cannot delete anything" in `privacy.html` on `gh-pages`. The new texts are ready in `docs/NEXT_RELEASE.md`. The privacy page has to change **before** the release.

- **iLoader:** the owner says that it refreshes Lifora by itself. Its code (version 2.4.8) shows no refresh, so our pages still say to install again within 7 days. Ask what happened on day 8 before changing them.
- **Google sign-in for everybody:** it is not known here whether the Google Cloud project is set to "In production". While it is in "Testing", only listed test users can sign in, and they must do it again every 7 days.
- **No licence file:** the code is public, but nothing says how others may use it. That is for the owner to decide.
- **Small things left out on purpose or for later:** other boxes of the computer app open without the fade that search has; Owed, budgets, savings, trading, renewals, voice and quick add use only the main currency.
