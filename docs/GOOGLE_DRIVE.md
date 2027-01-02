# Google Drive: how the data is kept, and the one-time setup

Since 3.0.0 Lifora has no server and no Lifora account. The data is on the phone. When the person connects their Google account, a copy also goes to
their own Google Drive, into the hidden app data folder that only Lifora can open (scope `drive.appdata`; the app cannot see their other files).
The web app (`remember-app`) is a separate product now: nothing is shared with it.

## One-time setup in Google Cloud (needed before "Continue with Google" works)

Google only answers an app it knows. Until this is done the app says "Google sign-in is not set up for this version of Lifora yet"
and works without Google.

1. [Google Cloud Console](https://console.cloud.google.com/projectcreate): make a new project, for example "Lifora Android". Keep it apart from the web app's project.
2. [Enable the Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com) for it.
3. [Google Auth Platform](https://console.cloud.google.com/auth/overview): app name Lifora, your email, audience **External**.
   Under Data access add the scope `https://www.googleapis.com/auth/drive.appdata`. For Google Calendar two more steps: [GOOGLE_CALENDAR.md](GOOGLE_CALENDAR.md).
4. [Clients](https://console.cloud.google.com/auth/clients), Create client, type **Android**:
   - Package name: `com.lifora.app`
   - SHA-1: `CA:12:84:01:DE:13:DE:8C:5B:68:C2:01:44:5F:40:AD:1A:6D:94:AB` (the Lifora upload key)
5. [Audience](https://console.cloud.google.com/auth/audience): add the Gmail addresses that may use it as test users.

No key or client ID goes into the Android app: Google recognises it by package name and signature.

### The two test apps, Life and Money
"Lifora Test" and Money may be tried out in this same project. Only step 4 is new, twice, type **Android**:
- Package names `com.lifora.app.lab` and `com.lifora.app.money`.
- SHA-1: that of the key the file was signed with (`apksigner verify --print-certs app.apk`). What GitHub builds of "Lifora Test" has the Lifora upload key; a file signed with another key needs that key's SHA-1.

All apps of a project share **one hidden folder** and one permission. What keeps them apart there is only the names of their files (`Drive.STATE`, `FILE`, `STATE_NAME`): `state` for Lifora, `test-state` for
"Lifora Test", `money-state` for Money. `TwoAppsInDriveTest` has all three in one folder. Use no build of "Lifora Test" from before these names: in an empty folder it saves under Lifora's own.
The two test apps never make a calendar in Google (`Edition.googleCalendar`). Removing the access on Google's own page, or "delete hidden app data" there, hits the real Lifora too.

### For Windows, Linux and Mac

The computer app needs a client of its own **in the same project** as the Android one. A second project would have its own hidden folder, and the computer would not see the phone's data.

1. [Clients](https://console.cloud.google.com/auth/clients), Create client, type **Desktop app**, name "Lifora for computers".
2. Put the two values Google shows into `google-desktop.properties` in the project folder (never commit it, it is in `.gitignore`):
   ```
   clientId=....apps.googleusercontent.com
   clientSecret=...
   ```
   For builds on GitHub: repository Settings, Secrets and variables, Actions: `LIFORA_GOOGLE_CLIENT_ID` and `LIFORA_GOOGLE_CLIENT_SECRET`.

Google says itself that the "secret" of a desktop program is not secret, since it is inside every installer. What protects a sign-in is the one-time proof (PKCE) made for each one.

### For iPhone

Also a client of its own in the same project: type **iOS**, bundle ID `com.lifora.app`. Where its client ID goes: [IPHONE.md](IPHONE.md).

### Notes
- **Testing or published:** while the project is in "Testing", only the test users can connect, and Google asks them to sign in again every 7 days. "Publish app" on
  the Audience page ends that. `drive.appdata` is not a sensitive scope, but Google may ask for a home page and a privacy policy first.
- **Google Play:** Play signs the app with its own key. Add a second Android client with the SHA-1 from Play Console, App integrity.
- **Debug and "Lifora Test" builds** have another signature or package name, so they need clients of their own to connect. A debug build saves under the names of the real Lifora: never connect one to an account with real data.

## How saving works (`data/`)

| File | What it does |
| --- | --- |
| `StateStore` | The data on the phone. Every edit is written there at once, and 2.5 s later to the `Remote` when there is one. |
| `DriveCopy` | The `Remote` in Google Drive. |
| `Drive` | The few Drive REST calls, and Google's errors in plain words. |
| `DriveFiles` | Attached files: on the phone, sent to Drive, fetched on another phone when first opened. |
| `GoogleAccess` | Permission from Google. Android: Play services; nothing is stored by us. Computer: Google's page in the normal browser, the answer comes back to a listener on `127.0.0.1`, and one key (refresh token) is kept with Windows DPAPI or the Linux keyring (without a keyring: a file only the person's own account can read). |
| `Session` | Starts with or without Google, connects, signs out, `sync()`. |
| `OldAccount` | The one-time move from 2.7 (below). |

Drive documents no safe "replace only if unchanged", so **a save never replaces a file**. Each save adds a new `lifora.json.gz` with labels:
`k` its key, `p` the key(s) it was made from, `g` a running number, `d` the phone, `o` the old account it came from.

Labels are written twice, as `appProperties` and as `properties`. Google keeps `appProperties` private to the OAuth client that wrote them, and the phone and the computer are two clients.
Versions up to 3.3.0 wrote only the private ones, so the phone adds the open ones once at its first start of a newer version (`Drive.openLabels`). A computer that meets a copy without labels
it can read stops with "Open Lifora on your phone first" (`ApiError.OLD_COPY`); it never takes the folder for empty. `DriveLabelsTest`.

Signing out on a computer only forgets the key there. Taking the permission back at Google would sign out the phone too: Google keeps one permission for the whole project.

- The newest copy is the one nobody built upon. A phone may only build upon the copy it knows; otherwise it reads, merges (`StateMerge`, three-way) and tries again.
- Two phones saving in the same moment leave two newest copies. Whoever sees them first merges them, with the copy both came from as the base. Both phones give that
  merge the same key, so doing it twice is harmless.
- A save whose answer got lost is recognised by the phone's own name, so something deleted since does not come back.
- A list from Google that lags behind is recognised by `g` and ignored.
- Copies can come from different versions of the app. Before a merge every field this version knows is filled in on all sides (`StateMerge.copies`), so the usual value of a field
  that is new here never counts as a change and wins over what another device chose.
- At least 20 copies stay; older ones are deleted oldest first. "Erase all data" deletes them all, and the files.
- Someone deleted Lifora's data in Drive (Drive settings, Manage apps): the phone puts its copy back.

Each edit is first written beside the data file and then takes its place (`moveOver`). Never use `File.renameTo` for that: on Windows it refuses when the file exists. The computer app up to
1.7.0 did, so there every edit after the first stayed in `phone-....json.tmp`; `StateStore` reads that file first when it finds one. `KeptTest` runs on Windows at GitHub.

Choices like the look, the main colour, the order of tiles, saved focus lengths and what the calendar hides are kept on the device and also travel with the data (`State.choices`,
`ui/shell/SharedChoices.kt`). An update changes none of them: two devices that already differ stay so until the person changes one. "Same on all my devices" in Settings, Themes and colours
switches this off for the look, colours and tiles. Never sent: the lock, reminders on or off, the size on the screen, where windows stand, the calendar's view, widgets.

Connecting a phone that already has data keeps everything from both sides; where both have the same item, Drive's version is taken.

It syncs at start, when the app comes back, every minute while open, when the connection returns, and when the app is left with unsaved edits.
While the app is closed `AutoSync` does it: waiting edits go up as soon as there is a connection (a failed try is repeated), and changes from other phones are fetched about every hour. Android may delay these jobs to save battery.

## The move from 2.7

An updated phone opens with the data it has, without asking anything (`Session.moveFromAccount`). Then, once, with the old sign-in: the latest copy is read from the old server and
merged, and attached files are fetched. The server is only read, never written. After that (or after two weeks without success) the old sign-in is deleted and the app never contacts it again.

## Tests

`FakeDrive` answers like Google. `StateStoreTest` covers two and three phones, lost answers, lagging lists and hundreds of random edits; `SessionTest` covers a whole phone, attached files
and the update from 2.7. `GoogleTest` (computer) plays Google's sign-in page and answers. Real Google sign-in needs a real phone and a real computer.
