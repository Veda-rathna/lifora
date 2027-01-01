# Google Calendar

Settings, Google Calendar shows Lifora's plans in the person's Google Calendar and takes all of them away again with one button. For those Lifora is right and Google shows it: a change made to one of these events in Google does not come back.
Nothing is read from the person's own calendars. A new event that somebody else puts into the Lifora calendar is offered as a task (below).

## Why an accident stays small

An early version of the web app once wrote test tasks into its user's main calendar. So here:

- **A calendar of its own.** Everything goes into a calendar named "Lifora" that Lifora makes. The permission is `calendar.app.created`: Google itself refuses Lifora any calendar it did not make.
  `GoogleCalendarApi` also refuses every id that does not end like an added calendar.
- **Nothing before a yes.** Until it is turned on nothing is sent; the page lists what would be added first.
- **Many at once ask again.** More than 20 new events in one go (an imported plan, a restored backup) wait for "Add them". Changes and deletions go on meanwhile.
- **Never sent:** sample data (and bills while sample tasks are there), hidden tasks, amounts, tasks that came from Google Calendar in the web app's days.
- **"Remove everything from Google Calendar"** deletes the calendar with all its events. If the person put events of their own into it, only Lifora's are deleted and the calendar stays. Nothing in Lifora changes.
  Without a connection the wish is kept (`GoogleCalendar.remove`) and carried out later, by any device. "Erase all data" does the same.
- **Deleting the calendar in Google** counts as a no: Lifora stops and does not make it again.

## How it works

| File | What it does |
| --- | --- |
| `domain/CalendarOut` | Which events there should be, in Google's words. No network, tested alone. |
| `data/GoogleCalendarApi` | The few Calendar REST calls and Google's errors in plain words. |
| `data/CalendarSync` | Compares what should be there with what is there and writes the difference. Turning on, yes to many, removing. |
| `data/Session` | Starts it: a few seconds after an edit, and after each sync with Drive (so also while the app is closed, on Android). |
| `ui/settings/GoogleCalendarSettings` | The page. |

- There is no list of what was sent. Each event carries two marks: what it stands for and a fingerprint of what was written. Its id is made from the task's id, so writing it twice makes one event.
- It writes only when the data is saved in Google Drive, so a device with old data does not undo what another one did.
- `State.googleCalendars` is a list with ids and part of the data: every device knows the calendar and can remove it. Lifora's permission does not allow it to look for a calendar whose id is lost,
  so replacing the data (restore, sample data, erase) keeps these entries (`StateStore.replaceRaw`).
- Repeating tasks are one repeating event. The 31st means the last day in shorter months, as in Lifora. A repeat that counts from the day it was done shows only its next date. Dates left out of a repeat (`Task.skips`) are left out there too (EXDATE).
- Done tasks leave Google Calendar. Overdue ones stay for 30 days.
- The time zone is fixed when it is turned on; the page offers the device's own when they differ.

## Events of somebody else: Claude Duet and the person

Claude Duet has no way to Lifora itself: it cannot start the program on the computer that Claude's own app uses ([ASSISTANTS.md](ASSISTANTS.md)), and Lifora has no server.
But it can use Google Calendar, so the Lifora calendar is the meeting place. Seen on 2027-01-01: Duet read the calendar and added an event to it.

- `CalendarSync.offers` are the events in it without Lifora's marks; `domain/CalendarIn` reads them. They are not part of the data, and every look at Google renews them.
- Tasks, To do, "From Google Calendar" shows them. **Nothing becomes a task before the person says so**: what is written there can come from anybody's words that an assistant read.
- The task's id is made from the event and what it says, so two devices that take the same one make one task, and an event changed since is offered anew. When the task is saved in Drive and Lifora's own event is written, the other one is deleted, never before.
- "Keep only in Google" is kept in `GoogleCalendar.left`, for all devices.
- An event with guests, over several days, or with a repeat that Lifora would put on other days (an end, "first Monday", a moved day, another time zone) can only stay in Google. What is over is not offered.
- Lifora looks every five minutes while open, and when "Look for new events now" is pressed in Settings.
- Before the release with this, the privacy page (`privacy.html` on `gh-pages`) must say that Lifora reads what others put into its own calendar.
- Not possible this way: ticking off, habits, goals, money, things without a date.

## Who reminds

The same task must not ring twice, and it must never not ring at all. Google Calendar comes first:

- **Google reminds of what has a time**, as many minutes before as Lifora would (`GoogleCalendar.remind`, on until switched off; the same for all devices). Every event says so itself; the calendar's own default reminders are never used.
- **Google does not remind of things without a time.** Its interface only knows "so many minutes before midnight", never "at 8 on the day". Those, habits and the briefs stay with Lifora.
- **Lifora leaves out a reminder only when Google's is sure to come** (`data/GoogleRings`, used by `Reminders.compute`): this device saw the event in Google exactly as it should be now, at least 5 minutes before the reminder,
  at the same moment in both time zones. Just changed, offline, refused, waiting for a yes, paused, or no permission on this device: Lifora reminds.
- **Each device says whether Google's reminders arrive there** (`GoogleRings.here`). Until the person chooses: yes where the Google Calendar app is installed, no on a computer, where it is a page in a browser.
- Settings, Notifications has a switch for each kind of thing Lifora reminds of (`Reminders.About`, `Settings.quiet`).

Versions before 3.11 (computer 1.9, iPhone 1.6) write events without reminders, and two versions at work would undo each other for ever. So the newer one sets the old `on` to false, which the old ones read as "Paused", and uses `live` instead.

## One-time setup in Google Cloud

In the same project as Google Drive ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)); no new client is needed.

1. [Enable the Google Calendar API](https://console.cloud.google.com/apis/library/calendar-json.googleapis.com).
2. [Data access](https://console.cloud.google.com/auth/scopes): add the scope `https://www.googleapis.com/auth/calendar.app.created`.
   Google lists it as non-sensitive (seen on 2026-12-25), so it needs no check by Google and has no limit of 100 users.
3. The privacy policy must say that Lifora writes to Google Calendar before a version with this goes out.

Without step 1 the page says "Google Calendar is not switched on for Lifora yet"; Google Drive goes on working.

## Permission

It is asked for when the calendar is turned on, not at the first sign-in. On a computer and an iPhone the key belongs to one device, so each asks once; a device without it does not write and leaves that to the others.

## Tests

`CalendarOutTest` (what is sent), `CalendarInTest` (what is offered), `CalendarSyncTest` (whole devices against `FakeCalendar`: accidents, broken connections, two devices, removing, who reminds), `RemindersTest` (what is switched off), `GoogleCalendarTest` (the page by hand), `GoogleTest` on the computer (the permission).
Real Google needs a real account.
