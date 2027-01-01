# Updating from inside the app

Lifora looks for a newer version of itself on GitHub and shows a button, "Update": on a computer beside the window's minimise button, on a phone in the header of Home, on both also in
Settings, About and updates. One press downloads, checks and installs it. Data and settings are never touched: they are in another place than the program ([ARCHITECTURE.md](ARCHITECTURE.md)).

## What each system allows
| | After the press | What cannot be avoided |
| --- | --- | --- |
| Windows | The setup runs by itself with only its progress bar, and Lifora opens again. No warning, because the file did not come from a browser. | |
| Mac | The new Lifora takes the place of the old one and opens. No "Open Anyway", for the same reason. | Where macOS does not allow it, the old one stays and the opened download shows what to drag. |
| Linux (.deb, .rpm) | The package is installed and Lifora opens again. | The system asks for the password. Without `pkexec`, or installed some other way: the page on GitHub opens. |
| Android 12 and newer | Lifora closes and is replaced. A notification says it is ready; with "Display over other apps" allowed it opens by itself. | The first time Android wants "Allow from this source" for Lifora. |
| Android 8 to 11 | The same. | Android asks "Update this app?" each time as well. |
| iPhone | Says that there is a new version and opens its page. | Apple lets no app outside its store install itself: it is done from a computer, with iLoader ([IPHONE.md](IPHONE.md)). |
| Play Store (later) | Nothing of this is in the app; the store updates it. | Google allows no other way. |

## How it works
- `shared/.../data/Releases.kt` asks GitHub for the tags of this app (`v`, `computer-`, `iphone-`) and, only when one is newer, for that release: 4 seconds after the start, then every 6 hours. Nothing
  about the person is sent; GitHub sees the internet address, like every website. The switch "Look for updates by itself" ends it. Drafts and pre-releases are not offered. A Mac is offered a release only when the file for it is there: it can come a little later than the others.
- "Test versions", off at first and kept per device, also looks at the tags `test-`: the number of each app is in the names of the files there, because the tag has only Android's. The higher number is offered,
  and with equal numbers the official one. A box says what a test version is, and to make a backup, before one is installed. Switched off, an offer goes away at once; an installed test version stays until a
  higher official number is out, because Android installs nothing older over it.
- `shared/src/jvm/.../data/Download.kt` (Android and computer) fetches the file, goes on where it broke off, and compares size and SHA-256 with what GitHub says about the file. Anything else is deleted. Android
  also refuses an APK that is not signed with the same key. The programs for computers have no paid signature, so whoever could publish on this GitHub account could also publish an update: keep it locked with two-step sign-in.
- `ui/shell/Updates.kt` is the state of it all, the button and the messages. While a form is open or week notes are not saved, the update waits.
- `platform/Updater.kt` of each app installs. Nothing is replaced before the whole file is there and checked.

## What's new
After every update, however it came, "What's new in Lifora" shows once what changed (`ui/shell/WhatsNew.kt`): all versions since the last one read on this device. It waits for the lock and for open forms, comes
again until it is closed, and says nothing where Lifora is new. Settings > About and updates keeps the notes of every version. The words are in `data/ReleaseNotes.kt`, part of the app, so no connection is needed.

## When publishing
- A new version number needs its notes at the top of `data/ReleaseNotes.kt`, or WhatsNewTest fails.
- The tag must be the app's letters and the version (`computer-1.9.0`), and the names of the files must end as they do now: `.apk`, `-Windows.exe`, `-Linux.deb`, `-Linux.rpm`, `-Mac-Apple-chip.dmg`, `-Mac-Intel.dmg`.
  Everybody is offered it within 6 hours. The files for Macs come a little later than the others ([PUBLISH.md](PUBLISH.md)): until then a Mac that looks opens the page, which says so. An iPhone is offered nothing before its own release is out.
- The first version with this has to be installed by hand once. From then on it goes by itself.
- A **test version** goes out as a pre-release with a tag that begins with none of the three (`test-3.14.1`), all files on one page. Lifora offers it only where "Test versions" in Settings, About and updates is
  on; versions before 3.15.0 do not have that switch and never offer it. The page must be a pre-release and the files must be named as on test-3.14.1 (`Lifora-<number>-test.apk`, `-test-Windows.exe`, `-test-iPhone.ipa` ...),
  because the apps read their own number there. In `data/ReleaseNotes.kt` its notes have `test = true`. Never give a test version a `v...` tag: apps would look at that one, see a pre-release and miss the official one below it. It replaces the installed Lifora and keeps its data, and the
  next official version reaches it by the button when its number is higher. So the number of a test version is used up; its notes move to the next official number.
- For the Play Store build `./gradlew bundlePlay`, not `bundleRelease`: it leaves out the permissions for installing (`app/src/play/AndroidManifest.xml`).

## Tests
`ReleasesTest` and `UpdaterTest` in `app`, `UpdateTest` in `desktop`. On GitHub's Windows, Linux and Mac machines a small program plays GitHub (`.github/desktop/feed.py`), the button is pressed with the mouse in the
installed Lifora, and the real installer runs (`windows-setup.ps1`, `linux-update.sh`, `mac-update.sh`). Never tried there: a Mac outside GitHub, whose macOS may be stricter, and a real Android phone.
