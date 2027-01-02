# Lifora: architecture and rules

The Android app, and since 3.4.0 the computer app beside it ("Phone and computer" below). A fully native app (Kotlin, Jetpack Compose, Material 3). No WebView, no web code. Since 3.0.0 there is no Lifora server or account: the
data is on the phone and, when the person connects it, in their own Google Drive ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)). The web app is a
separate product; the app began as a port of it, which is why names and rules below still point to its files.

Lifora is about life and shows nothing about money. The app Money is built from the same code with a switch, `Edition.money`: [MONEY_APP.md](MONEY_APP.md). What is said below about bills, accounts, budgets and the other money pages is about Money. Text a person sees says `$APP`, not "Lifora".

## Layers

| Package | What lives there |
| --- | --- |
| `model/` | `State` and every data class. |
| `core/` | JSON setup (`LiforaJson`), `JsonOverlay` (keeps unknown fields on save), `StateMerge` (two-phone merge). |
| `data/` | `StateStore` (the data on the phone, saving, merge), `DriveCopy` and `Drive` (the copy in Google Drive), `DriveFiles` (attachments), `CalendarSync` (plans shown in Google Calendar, [GOOGLE_CALENDAR.md](GOOGLE_CALENDAR.md)), `Session` (start, connect, sign out, sync). |
| `domain/` | The app's rules, ported one-to-one from `src/lib/*.ts` (dates, engine, bills, finance, calendar, quick add...). Pure Kotlin, no Android imports, fully unit-tested. |
| `ui/theme`, `ui/components` | Colours (three themes, see "Looks and colours"), type, shared widgets (cards, buttons, SubNav, rows, empty states, page header). |
| `ui/shell` | `AppShell` (bottom bar / rail, navigation, More sheet, dialogs, toasts), `AppController` (`LocalApp`). |
| `ui/<feature>/` | One package per tab: `home`, `calendar`, `tasks`, `money`, `track`, `assets`, `settings`, `notifications`, `search`, `add` (Add menu and forms), `guide`. |
| `widget/` | Home screen widgets (see below). |
| `tile/` | Buttons for the phone's Quick Settings (see below). |
| `notify/` | Reminders as Android notifications (WorkManager + alarms), computed on the device. |

```mermaid
flowchart LR
    UI["ui/<br>Compose screens"] -->|"update { state -> ... }"| Store["data/StateStore<br>one copy of the data"]
    Store -->|"StateFlow"| UI
    UI --> Domain["domain/<br>rules, pure Kotlin"]
    Store <-->|"every edit"| Disk[("your device")]
    Store <-->|"copies + merge"| Drive[("your own<br>Google Drive")]
    Domain --> Notify["notify/<br>reminders"]
```

## Phone and computer

| Folder | What it is |
| --- | --- |
| `shared/` | The code all apps have in common: rules, data, sync, and the pages. A plain source folder that `app`, `ios` and `desktop` each compile; not a module of its own. |
| `shared/src/jvm/` | The little that only Android and the computer have in common, because they run on Java. |
| `phone/` | The code only the phones have in common (Android and iPhone): tab bar, glass, voice sheet, what the widgets say. Also a plain folder, compiled by `app` and `ios`; the same rules as `shared/`. |
| `app/` | The Android app: its shell (tab bar, rail), glass that bends the page behind it, widgets, alarms, voice, Google Play services. |
| `ios/` | The iPhone app: its glass, reminders, voice, files and sign-in, Java classes rewritten for it, and the Swift side with the widgets ([IPHONE.md](IPHONE.md)). |
| `desktop/` | The Windows, Linux and Mac app: its window with a side bar, shortcuts, tray, reminders, sign-in through the browser. Compose Multiplatform for desktop; no browser inside. |

- `shared/` never imports `android.*` or `java.awt.*`. What differs between the devices has the same name in every app: `platform/Platform.kt`, `platform/Mouse.kt`,
  `ui/components/Glass.kt` and `GlassDevice.kt`, `ui/components/PageScaffold.kt`, `ui/shell/AppShell.kt`, `ui/settings/DeviceRows.kt`, `data/GoogleAccess.kt` and a few more. Add a function to all or none,
  and compile all: `./gradlew :app:compileDebugKotlin :desktop:compileKotlin :ios:compileKotlinIosArm64`.
- The iPhone has no Java. `shared/` and `phone/` may use only the Java classes that `ios/src/java` has; the compiler says when one is missing.
- `Space.tap` and `Space.row` are smaller on a computer and text is one step smaller (`TOUCH`, `ROW`, `TEXT_STEP`). Use them, not 48.dp.
- Read the size with `screen()`. On a computer it is the room beside the side bar and follows the window.
- Texts say `$DEVICE` where they would say "phone" ("tablet" on a tablet, "iPhone" or "iPad" there). It is not a `const`: a text with it is a `get()`.
- A computer page is not a stretched phone page: two columns (`pageColumns()`, `Columns`), a `ScrollBar`, Settings with its pages on the left. `ListRow` opens the menu of its three
  dots with a right click; other rows get that with `LocalRowMenu` and `Modifier.rowMenu`.
- The menu at the left (`SideBar`, `SideMenu` in `AppShell.kt`) starts as a strip of icons. Lifora's sign at its top opens and closes it (Ctrl+B); under the mouse the sign turns into the usual three lines. A wide window
  keeps the choice (`desktop.menu`); below 980dp the open menu lies over the page and closes after a click. The sign must stay below `WindowFrame.room`: the strip above it belongs to the window and takes every click.
  Closed, it also opens while the mouse is on it (`SideMenu.peeks`): then it lies over the page, which stays where it is, and closes when the mouse leaves. A click on the sign keeps it open; closed by hand it
  stays closed until the mouse has been away. Tests open it unless `Shot(menu = false)`.
- Scroll bars (`ScrollBar` in `platform/Mouse.kt`) show while something moves or the mouse is on them, and fade away after that.
- The window has no title bar of its own; the app starts at its very top and `WindowBar` draws the three buttons there. How that is done differs (`WindowFrame.Kind`):
  Windows keeps its real window and only the bar goes (`WindowsFrame`: `WM_NCCALCSIZE`, `WM_NCHITTEST`), so window layouts, shadows and snapping stay; Linux opens without a frame and hands
  dragging to the window manager (`LinuxFrame`); a Mac lets the page reach under its own three buttons. Every box over the page calls `BlurBehind()`, which also keeps the top of the window in reach.
- Every page starts and ends on the same two lines: `Space.pageX`, wider in a very wide window. Cards of different heights go in a `MoveWall`, rows of a list in `cardRows` or `CardRows`,
  all with `pageColumns()` (1, 2 or 3). A change of layout for the computer is behind `IS_COMPUTER`: the phone's pages must not move.
- Under its list a page of a wide window shows what comes next and what happened: `RoomCard`, `BarsCard` and `RoomLine` (`ui/components/RoomCards.kt`) in `RoomWall`, behind `hasRoom(columns)`.
  Their numbers come from `domain/Outlook.kt`. A card without anything to say is left out. What a menu (`DropdownMenu`) holds may not use `BoxWithConstraints`: that breaks the app.
- "Size on the screen" (`Zoom`) scales the pages, not the window's buttons. On Linux it also carries the scale of the desktop that Java does not see.
- Mouse and keyboard: `platform/Wheel.kt` smooths the wheel for the whole window (never animate the wheel in a page). `Modifier.onWheel` lets one element use the wheel itself, `Modifier.onSideWheel` the sideways wheel and touchpad, `Modifier.pageKeys` gives a
  page Space and the arrow keys. What lights up under the mouse is `ClickLook`: a soft round light, so a row needs no `clip` for it.
- A list to choose from is `OptionSheet`; on a computer it draws a `ChoiceBox` (search in long lists, arrow keys, groups).
- The Windows setup is `desktop/installer/lifora.iss`. It asks a running copy to end with `Lifora.exe --quit` and takes the older .msi away. CI installs 1.1.0, updates it and removes it on a real Windows.
- Removing Lifora is part of every installer. Windows: the button "Remove Lifora" on the setup's page when a Lifora is there (`RemoveLifora` in `lifora.iss`); the .msi has Windows' own Remove.
  Mac: "Remove Lifora.app" in the .dmg (`desktop/installer/mac`, Gradle task `macRemover`). Linux: an action in the menu of the icon (`desktop/installer/linux`).
  A phone installs and removes apps itself, so there it is a row in Settings, About and updates (`DeviceLastRows`). CI presses the buttons on Windows and on a Mac.
- "Update" beside the minimise button, and how each device installs a new version: [UPDATES.md](UPDATES.md). On Windows the button lies in the strip that belongs to the system; `WindowFrame.extra` gives it the mouse.
- Only one copy of the computer app runs (`OneCopy`): two would write over each other's data.
- Data on a computer: `%LOCALAPPDATA%\LiforaData` on Windows, `~/.local/share/lifora` on Linux, `~/Library/Application Support/Lifora` on a Mac. Uninstalling leaves it there.

## How data flows

- A screen reads `appState()` and changes data with `LocalApp.current.update { state -> state.copy(...) }`.
  Never keep a second copy of the data. Never call Google Drive from a screen; `app.session` does that. For Google Calendar a screen uses `app.withCalendar { }`, which asks for the permission when it is missing.
- `update` is immediate on screen. The file on the device follows within a moment, written beside the main thread (`StateStore.writeNow`): with years of data that takes longer than a frame. Whoever leaves
  the app, or notes down something that relies on the file, calls `finishWriting()` first. Google Drive follows a moment later. Offline edits are kept and sent later.
- One date of a repeating task is skipped or moved with `domain/OneDate`. A date left out stands in `Task.skips`; a moved one becomes a task of its own that does not repeat. Step a task's dates with
  `ScheduleRules.occurrences(task, ...)` or `stepRecurrence(date, rule, task.skips)`, never without the skips. Versions before this one show those dates still.
- Kinds of days (`domain/DayTypes`): `State.dayTypes` are the kinds, `State.days` says which date is which. `DayTypes.set` writes real tasks (ids made from the date, so two devices make the same one) and
  `OneDate.hide`; the mark of the date remembers both, so they can be taken back. Anything that plans into free time asks `DayTypes.hours` for a date, not `settings.workStart`. Busy hours are blocks of
  `ScheduleRules.stateBlocks`, with `DayTypes.BUSY_BLOCK` in front, and are no work in Workload and the schedule health.
- All dates are `'YYYY-MM-DD'` strings and times `'HH:mm'`. Use `domain/Dates`.
- New ids: `Ids.uid()` (domain).
- A form saves with `formEdit(opened, edited, live)` (`ui/add/AddParts.kt`), never the whole object it opened: only the fields changed in the
  form are written, so a tick or a sync that arrived while it was open is kept. `FormEditTest`.
- A screen reacts to its `focus` with `OnFocus(focus) { ... }`, never `LaunchedEffect(focus)`: it runs once per request, also when the same
  link is opened twice, and not again after Back.
- Removing an attachment in a form takes it off the form only. The file goes with Save, through `app.dropFiles`, when nothing else uses it.
- Turning or folding the phone does not start the activity again (`configChanges` in the manifest), so an open form keeps its text. Read sizes
  from `LocalConfiguration`, never once from resources.
- The phone's data is written by one `StateStore` at a time. A store that was closed (sign out, connect to Drive) never writes again.
- A choice that is needed before the data is open, or belongs to the screen, is in `UiPrefs`. When it should also reach the person's other devices, add its key to `SharedChoices`
  ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md), "How saving works"). Do not rename a key: an update would forget the choice.

## Hidden things and the lock

- **Hidden tasks and habits** (`Task.hidden`, `Habit.hidden`) are saved like all others. `domain/Hidden.without` makes the copy without them, `StateStore.seen`
  holds it, and `appState()` gives it to every page. Rule: what is **shown or said** (pages, reminders, widgets, search, exports, messages) comes from
  `appState()`, `app.seen` or `store.seen`; what is **found by id and saved** uses `app.state`, `store.state` and `app.update`. Never save `seen`. A new feature that
  uses `appState()` is right without doing anything.
- Costs of hidden tasks stay in the totals under the name "Hidden" (`State.hiddenCosts`, never saved). Time focused on them stays too, as "Focus".
- Three pages show them, after asking who is there: the eye at the top of Tasks and of Habits (`ui/tasks/HiddenPage.kt`, there only while something is hidden) and Settings,
  **Lock and hidden**. Inside them `LocalShowHidden` is true. `AppLock.hiddenAt` says which one is open; leaving the page or the app closes it.
- **The lock** is `ui/shell/AppLock.kt`, for each device by itself (`UiPrefs`, keys `lock.*`). `LockGate` lies around the app; links and notifications wait in
  `awaitScreens()`. Whoever opens another page of the phone (files, Google) calls `AppLock.errand()` first, so that coming back does not lock.
- `platform/Unlock.kt` of each app asks who is there: Android's BiometricPrompt, the iPhone's LocalAuthentication, and on a computer Windows Hello or Touch ID
  (`SystemUnlock.kt`) and Lifora's own PIN (`Pin.kt`). The lock covers the pages; it does not encrypt the files.

## Together with Social Link
Lifora can share people and tasks with the app Social Link, through two files in the person's own Google Drive: [TOGETHER.md](TOGETHER.md). `Together.test` is "Lifora Test", which never mixes with the real ones. Its days are added only where Home and the calendar are drawn, never in `CalendarRules.buildEvents`, which reminders, widgets and Google Calendar use.

## AI assistants (computer)
Claude, ChatGPT and Antigravity can use Lifora on the same computer once the person connects them (Settings > AI assistants). Off at first, nothing hidden, nothing while locked, and every change can be undone. What they delete (own switch, asks above three) goes into `State.bin`, which only the person empties: `domain/Bin.kt`. Rules and how to add an action: docs/ASSISTANTS.md.

## Home screen widgets

Twenty-two widgets in `widget/`; `WidgetKind` in `Widgets.kt` lists them with their size, group and options. A launcher draws them, so they are
RemoteViews with layouts in `res/layout/w_*.xml`: no Compose, no Inter (launchers refuse an app's fonts), no real blur, only painted glass (`w_bg`).

- `WidgetData`: what each one says. No Android, uses the rules in `domain/`, tested. `WidgetViews` hands it to Android, `WidgetDraw` fills the
  layouts by the size the launcher gives, `WidgetCharts` paints the pictures in them (rings, bars, the habit map).
- `WidgetOptions`: the options of one placed widget (look, text size, which list, how far ahead...), kept on the phone by widget number in
  `lifora.widgets`. `WidgetKind.opts` says which a kind has; `WidgetOptionsActivity` is the page for them, opened by the launcher or from Settings.
- Five cells wide means `targetCellWidth="5"` with `minWidth="250dp"`: a home screen with four columns then still takes it at full width. Such a
  widget is about 380dp wide on a phone, 300dp when it gets four of five columns; `HomeWidgetShots` draws both.
- A new widget needs: a provider class and `WidgetKind`, `xml/w_*.xml`, a receiver in the manifest, a size in `HomeWidgetShots` and a preview picture.
- `Widgets`: redraws after every data change, at midnight and when something timed ends. `notify/AutoSync` keeps the data in step with Google Drive while the app is closed.
- `WidgetTicks`: ticks go straight to `StateStore`; the row stays struck out with Undo for 6 seconds. A tap carries what the row showed (`Act.was`), so
  a tap on an outdated row changes nothing. Offline ticks are sent by `RefreshWorker` when the connection is back.
- `WidgetClickActivity`: a list allows one target for all taps, so it passes them on (tick or open). It never shows.
- `WidgetAddActivity`: every add button (links that start with `action=`) opens the app's own Add menu or form in a see-through activity over the home
  screen, with an `AppController` that has no pages (`inApp` is false), and closes after Save. A launcher allows no typing inside a widget itself.
- `FocusRemote`: start and pause without the app. The open app's timer does it when there is one, else the timer kept by `FocusStore`.
- Give a shape a fill, or use a vector: a shape with only an outline is painted solid once it gets a colour filter.
- Pictures for the picker (`drawable-nodpi/w_preview_*.webp`) come from `HomeWidgetShots`, folder `home-widgets/preview`, at 75%.

## Quick Settings buttons

Six buttons for the panel at the top of the phone, in `tile/Tiles.kt`: `TileKind` lists them with what a tap and what touching and holding open. The person adds them in the panel itself (the pencil). Settings does
not mention them, nor the iPhone's controls: that was asked for on 2026-12-29.
- A new button needs: a class and `TileKind`, a name in `values/tiles.xml` and a service in the manifest. Never rename a class: Android knows a placed button by it.
- The add buttons open `WidgetAddActivity`, so the form stands over whatever app is open. The timer's goes through `FocusRemote` and opens nothing. A locked phone shows the panel to anybody, so no button says
  what is in the data.
- The iPhone has the same six as controls (iOS 18): `ios/xcode/Widgets/Controls.swift`, [IPHONE.md](IPHONE.md).

## Accounts (cash, banks, cards)

`domain/Accounts.kt`. A balance is worked out, never written when something is added:
the figure typed in (`Account.balance`, true for the day `asOf`) plus everything linked since. `accountId` links an expense, a receipt,
received money, a subscription payment and a paid bill; `State.transfers` moves money between two accounts and is neither spending nor
income. Always show `Accounts.balance(...)`, never `account.balance`; to type in a new figure use `Accounts.withBalance`.
Not linked: service costs, Owed, Groups and savings deposits.

## Repeating expenses

Rent, school fees, house help, milk: what comes back and is not a subscription. It is a `Subscription` with `kind = "expense"` (`isExpense`), so bills, reminders, the calendar and widgets know it without
more work. `domain/Bills.kt`, `ui/add/RepeatForm.kt`, `RepeatTest`.

- Each payment is an ordinary `ManualExpense` with `repeatId`, so it can be corrected or deleted alone; `payments` stays empty. Its id is made from the due date (`Bills.expenseId`), so two devices that
  add it by themselves add it once. Always tick with `Bills.pay` and take back with `Bills.unpay`, never `renewSub` directly.
- Autopay adds it on its day and then it asks for nothing (no reminder, not on Home); without autopay it waits for a tick. After `ends` it is "Ended".
- Money, Bills, Repeating lists these and also the tasks with an amount that come back. "Repeats" in the expense form starts one (`Bills.startRepeating`).
- A daily one stays out of the calendar, and lists of what is to come show it once (`Outlook.onceIfOften`).

## Bills
"New bill" (`ui/add/BillForm.kt`, `AddKind.BILL`) is one form for both kinds. One that repeats is kept as a repeating expense, one that comes once as a task with an amount and a date (`Bills.once`); on Bills > Upcoming it opens as a bill again. The circle for "paid" stands beside a bill or a subscription only in the week it is due and when it does not pay itself.

## Groups
Each expense in a group can have its own category (`GroupExpense.categoryId`); without one it counts as the group's. Always ask `ExpenseGroup.categoryOf(x)`.

## Bucket list and top lists
Two tabs of the page Goals (`GOAL_TABS`; focus `bucket` and `top`). Rules in `domain/Lists.kt`, pages in `ui/track/BucketTab.kt` and `TopListsTab.kt`, `ListsTest`, `BucketTest`.

- `State.bucket` holds wishes: for this year (`Wish.year`) or someday, with a rough cost, a note and photos. One planned for a year that is over still counts as this year's until it is done or moved.
- "Make it a goal" opens the goal form with its name, note and cost (as a savings goal). From then on `Wish.goalId` names the goal: reaching the goal ticks the wish (`Wishes.withGoal`), deleting the goal leaves it.
- `State.topLists` are short lists in an order (3, 5 or 10). The order is `TopItem.rank`, not the order in the file: merging two devices does not keep that one. A list made shorter keeps the rest under "Just below".
- Whatever can have files must be in `DriveFiles.all`, or its files never reach Google Drive.

## Currency

`domain/Money.kt`. One main currency for the whole app (`Settings.currency`), which every total is in, plus four optional choices about how amounts look. Changing it asks
whether to convert what is there (next part). `settings.money` gives the `MoneyStyle`: pass that on and call `format` (or `fmtMoney`), `short` for widgets, `full` for reports, `read` for
typed numbers, `marked` for sentences. Never format from the code or write a sign by hand. `Currencies` lists every currency with its sign, decimals
(0 to 3) and usual look. Sums are kept to a thousandth (`roundMoney`), because some currencies have three decimals.
Somebody new starts with the currency of their country (`Session.fresh`, `Currencies.guess`): the SIM card, then the region the device is set to, then its time zone (`Zones`), which
also decides when the region is "United States", because devices say that when nobody chose. No permission, no request to a server. Google tells an app nothing about a person's country without
an extra permission. Data already in Google Drive keeps its currency. When nothing is known it is INR.

## Amounts in other currencies

`domain/Foreigns.kt` (rules), `data/RateBook.kt` (rates), `ui/add/MoneyField.kt` (the box in the forms).
- The `amount` of an entry is always in the main currency, so totals, budgets and charts know nothing of this. What was really paid stands beside it: `foreign` (`Foreign`: currency, amount, its
  value, into which currency). It counts only while `holds(amount)`: an older Lifora keeps fields it does not know, but can change the amount. Write it with `Foreigns.text` or `meta`.
- A payment gets the rate of its day once and never changes again. Without the internet it gets the last rate and `about = true`; `RateBook.look` puts that right later. `own = true` is what the person entered
  ("Correct"), and is never touched. A subscription, a bill to come or an income follows the rate, from half a percent on.
- An account may be kept in its own currency (`Account.currency`). Its balance and entries are in that one; `Accounts.worth` gives the main currency at the last rate (`State.rates`), or null when there is none, and
  then it is left out of a sum rather than counted wrongly. Such an account is only linked to amounts in its own currency; the forms see to that. A transfer between two currencies has two amounts (`Arrived`).
- A group is counted in the main currency; an exact split keeps the parts as they were typed (`GroupExpense.parts`).
- Another main currency: "Convert amounts" (`Foreigns.convert`, one rate for everything, accounts stay in their own currency) or "Keep the numbers".
- Rates come from https://frankfurter.dev, without a key. A question holds a day and nothing else, no currency and no amount, and none is asked while everything is in one currency and nobody opens the list. Tests never ask (`RateBook.asks`).
- Only in the main currency: Owed, budgets, savings, trading, renewals, service costs, voice, quick add, widgets and the AI assistants.

## Adding by voice

Every mic (`VoiceButton`: Home, Add menu, Money header, expense form, launcher shortcut `action=quick&voice=1`) opens one sheet, `ui/sheets/VoiceSheet.kt`,
already listening. It lists what it understood, each row can be opened and corrected, one Save adds all, one Undo takes all back.

- `ui/voice/SpeechSession`: Android's recogniser ends at the first short pause whatever it is asked, so this starts it again and joins the pieces until the
  words are a whole entry (`MoneyTalk.complete`). It asks for five guesses and takes the one that reads best (`MoneyTalk.best`), never loses words that were
  already shown, and prefers Google's speech service over a weaker default, falling back to the phone's own.
- `domain/Spoken`: number words to figures ("two fifty" is 250), slips like "patrol 500", Tamil words to the English ones the rules know.
- `domain/MoneyTalk`: the rules. Several entries in one sentence; expense, income, received money, transfers and ATM cash, Owed, savings goals; accounts, days
  and people by name. Plans and repeats go to `Quick`. When a sentence is read wrongly, add it to `MoneyTalkTest` first, in the words the phone wrote.

## Porting rules (for everyone working on this)

1. **What was ported follows the web app; new things need not.** The web app is no longer changed along with this one. Ported: behaviour, wording and numbers exactly from `src/` of
   `Veda-rathna/remember-app` (checked out at `/home/user/remember-app`). `docs/inventory.md` lists every screen,
   button, label and rule; tick off what you port. Same user-facing text and defaults; for where things are, see "Where things are" below.
2. **Domain functions keep the web names** (`taskStatus`, `completeTask`, `nextDue`...) in an `object` named after the
   file (`engine.ts` -> `object Engine`). Pure functions taking and returning `State`/model values (immutable `copy`).
3. **Port the tests too.** Every `src/lib/*.test.ts` case becomes a JUnit test in `app/src/test/.../domain/`.
   Pin today with `Dates.clock = { LocalDate.of(...) }` and reset it in `@After`.
4. **No emojis** anywhere in the UI. Use Material outlined icons (`Icons.Outlined.*`).
5. **No browser-style pop-ups.** Questions use `app.ask(...)`; pickers are Compose dialogs/sheets.
6. **Phone first.** Minimum touch target 48dp. Text never cut off; long labels wrap. Every screen must work from
   320dp wide to tablets, sideways phones (height under 500dp), and words twice as large (see "Large words and narrow screens").
7. **Back button**: navigation uses the real back stack. Sheets and dialogs close on back (Compose does this). A
   section tab (`SubNav`) returns to the section the page opened on before leaving the page.
8. **Keep files you own.** Each helper owns the packages it was given. Shared files (`ui/components`, `ui/shell`,
   `ScreenRegistry`, `model`, `core`, `data`) change only when the coordinator says so; ask for what you need.
9. **Screenshots**: add a test in `app/src/test/.../shots/` for each screen and state you build
   (`Harness.shootApp(device, name, state, route)` on every `Device`). Run `./gradlew recordRoborazziDebug --tests '*YourShots*'`.
10. Build and test before you hand back: `./gradlew testDebugUnitTest assembleDebug`.

## Look: liquid glass

After https://liquidglass.onemorethink.dev. Content sits on calm, plain panels (`LCard`, `ListRow`, `StatPanel`); only controls are glass.

- `Modifier.liquidGlass()` (`ui/components/Glass.kt`): real glass for what floats over a moving page (header buttons, section tabs, the
  tab bar). Blurs and bends the page (library `io.github.kyant0:backdrop`): bends on Android 13+ if the phone can compile the shader (checked once, `CAN_BEND`), blurs on 12, painted below that.
- Corners come from `ui/theme/Shapes.kt` and nowhere else, the same on the phone and the computer. One line you press or type in is a full pill (`Corners.Pill`), what holds
  more is a box (`Corners.Box`: cards, rows, fields, menus), what floats over the page is a window (`Corners.Window`, `Corners.Sheet`), events in the calendar are
  `Corners.Event`. A pressable row whose words stand on the page's left line uses `Modifier.pressRow`, so the round light never cuts a letter. `ShapesTest` looks for others.
- "Search everything" finds the app's own pages and actions first (`ui/shell/Finder.kt`). They come from the lists the menus use; a new page also gets the everyday words for it there.
- The chosen tab is always `glassPill` (tab bar, section tabs), never solid white. Each tab always shows its name under its icon.
  Dim an icon with `ModulateAlpha`: a plain
  layer alpha drops it for one frame when it leaves 1.
- Everything that can be ticked goes through `ui/shell/Ticks.kt` (`finishTask`, `tickStep`, `checkHabit`, `paySub`, `receiveIncome`): the row
  strikes its name out (`StrikeText`, `ListRow(done=)`, or `leaving=` when the row goes away), then the data changes, then a message offers
  Undo, which puts the old object back. Never change the data from a tick directly.
  Deleting is the same: every delete goes through `AppController.delete(message, files) { change }`, whose Undo restores only what was removed (`StateMerge.back`).
  The "..." of a task is `TaskMenu`, the same on every page; what it opens is shown by `TaskAskHost`. A new action of a task goes in there: five that are used often, the rest `rest = true`, which comes after "More actions". "Done with details" (cost, notes, date) is in the "..." menu.
- Pop-ups are windows of their own. A pop-up with ticks inside passes `messages = true` so the Undo message floats in it, not behind it.
- `GlassSheet` always ends below the status bar and ignores upward flicks. Without that Material's sheet bounces when it is nearly as tall as
  the screen (`SheetTest`). Do not use `ModalBottomSheet` directly.
- Where the data is and whether it is saved comes from `saveState`: a line in the computer's side bar, above Notifications, and under Settings in the phone's More. On a computer the note also stands above the message about an edit while it is being saved and when it is; an edit without a message changes only the line. The sync note (`syncNote`, `SyncPill`) floats over the page for a few seconds; a cloud in the header stays while offline. Nothing may push the page.
- No squashed pills: `tabWidths` gives tabs equal widths (long labels take what they need, none under 44dp), text buttons are at least 68dp wide
  and chips 60dp. A row whose labels are too tight moves its last ones under "More".
- Nothing below a control may appear or go while a finger is dragging it; it follows once on release, with a short fade.
- Picking a time by dragging is `Planner` (`ui/calendar/DragPlan.kt`). One gesture handler on the day's column does taps, new drags and changes, because only the column stands still while the
  picked time grows. Its tests: `DragPlanTest` (finger), `CalendarDragTest` (mouse).
- The calendar moves to the side with one `Slide` (`ui/calendar/Slide.kt`), whatever asks for it: finger, touchpad, Alt or Shift with the wheel, the arrows, Today. The page of the cursor is
  always the one mostly seen; neighbours exist only while something moves. Never set the cursor to go to another day from a button: call `slide.step` or `slide.travel`, so nothing jumps.
  The hours at the left and the hour at the top stay still. A view that can scroll today out of sight reports it (`onSeen`), and the Today button comes back. Tests: `SlideTest` (finger), `CalendarSlideTest` (mouse).
- Columns of dates or amounts take their width from `columnWidth(texts, style)`, never a fixed dp. A bare `TextStyle(` must name `Inter`.
- `Modifier.glass()` (`Theme.kt`): painted glass for buttons, fields and chips inside a page. Cheap enough for long lists.
- A form with something entered in it asks "Close without saving?" (`GlassForm(asks = true)`; `AddSheet`, `FormSheet` and a `TSheet` with a footer do). The fields tell it
  (`tellsForm`), so an input of a new kind has to call that too. Its Cancel is `FormFooter`, and `missing` says there what is still needed while Save is off.
- `GlassForm`, `GlassSheet`, `GlassDialog`, `GlassAsk`: every pop-up. The phone blurs the page behind (Android 12+, off in battery saver, then solid).
- `GlassPage`: a page whose content scrolls under its header. Add its padding to the scrolling content.
- Page changes (`ui/components/Motion.kt`): every page fades into the next, all with `pageEnter`/`pageExit`. Tabs do it in the `NavHost`, sections under
  a header with `GlassPage(section, ...)`, pages opened from a page (Settings, one asset, a life area) with `PageFade` around their `GlassPage`. Both
  pages are drawn for a moment: draw the page you are given and use `kept` for data of the current one. A new page or section must do the same.
- A page is built within its first picture, so a long list is a `LazyColumn`: hundreds of rows in a plain `Column` hold the phone up until the fade is over
  and the page snaps in (`OpenListTest`). The empty spot at the start of `AppShell` takes the focus some phones give by themselves, so no search box gets it.
- Search is opened from every page, so it comes and goes: `FadingDialog(open, ...)` rises a little and fades in, and fades out. It is told that it is not open any more instead of being left out.
  The calendar's own search box fades in and out with the same times (`BOX_IN_MS`, `BOX_OUT_MS`).
- What slides, grows or bounces takes its spec through `move(...)`, and a list goes to a line with `goTo(i)`: with the iPhone's "Reduce Motion" they are there at once.
  Fades and colours do not need it. Android does the same by itself. Material's own sheet still slides: it does not let an app change that.
- `PageHeader(width = ...)` gets the width of the page below it, so on a tablet the title and the buttons stand over its two edges.
- The page that is open never animates when it is picked again. `app.go` to the open tab only changes its `focus`, it does not navigate (`NavHost` would
  redraw the page from nothing); screens behind More report themselves with `Showing`. `PageFadeTest` checks both rules.
- One row (`ListRow`): title, one meta line, one control or amount, then "...". At most one white button per screen. 2-3 choices are
  `Segmented`, more are `SelectField`. Red only for overdue, negative and delete.
- `TapThroughTest` opens every page, menu and add form; keep it passing.

## The same on every phone

Lifora is drawn for a phone 390dp wide. A smaller phone shows the same page smaller, not with less room, so nothing breaks there that is right on the usual one (`ui/theme/SameSize.kt`).

- `LiforaTheme` does it: on a screen under 390dp one dp is made smaller by the same share (never under 80 %), also when the phone is turned. Wider phones, tablets and computers keep their own size.
- Words set up to 1.3 times as large on the phone look like everybody's. Beyond it they grow from there (2 becomes 1.5), for people who need large words to read.
- A dialog, sheet or menu is a window of its own and starts with the phone's size again. `GlassSheet`, `GlassDialog` and `MoreMenu` put it right; a window of another kind puts its content into `SameSize { }`.
- Ask `screen()` for the size, never `LocalConfiguration`: it counts in the page's own dp.
- `SameSizeTest` compares four phones, and `EveryPageTest` opens every page on them.

## Large words and narrow screens

People set the words of their phone up to twice as large. Then a page gets longer; its words are never cut or broken. The parts are in `ui/components/Fit.kt`:

- `tight()` says that a name and what stands beside it no longer fit on one line. The shared parts ask it (`ListRow`, `StatPanel`, `SectionHeader`, `NameBar`, `ProgressCard`, `PeriodBar`, `SRow`), so a page made of them needs nothing.
  A row of your own puts the second thing under the first, or uses `EndOrBelow`. A computer is never tight.
- Headings: `SectionHeader` names a part of a page and `FoldHeader` one that opens and closes; both are equally high, with or without a button, and bring their own space above. `GroupTitle` is the smaller one for a group
  inside such a part. What is finished or set aside (settled, done, archived, not renewing) folds under a `FoldHeader`, never behind a "Show" button. Icons in front of rows stand in `RowLead`, so all names begin on one line.
- `FixedWords` is for a calendar grid, a chart, or the timer with its choices, whose places have a fixed size: its words grow only a little. Never for lists, forms or text to read.
- One line that must stay one line (a page's title, a number in a ring or a panel) gets smaller with `TextAutoSize` before anything is cut. The date in `PeriodBar` and in the calendar's header is such a line.
- A count after the name of a tab or a heading is `CountMark`, a small round mark.
- Words on glass (placeholders, tabs, counts, times on a tint) are `Lc.quiet`. It is worked out from the look's own glass so that it can always be read; a new look gets it by itself.
  `Lc.faint` is for lines and marks. Never fade a whole row; `ListRow(quiet = true)` makes its name grey.
- One line that steps through time is `PeriodBar`, on every page that has one. A change in percent is `signedPercent`, with the real minus sign. A chart draws no line for days to come.

## Every page is checked

`EveryPageTest` (one in `app`, one in `desktop`) opens every page, section, settings page and form and looks for: cut or broken words, words too small or too faint, buttons too small, outside the screen, without a name
or without a role, a page without a `heading()`, and pages that do not open. The phone's runs on a usual phone, a smaller one with larger words, a narrow one with large words, and with words twice as large; the computer's in a usual and a small window and on a light page.

- It finds the pages itself: the tabs, the More sheet, `SPage`, `MONEY_VIEWS`, `PROGRESS`, `AddKind`, and every "New..." or "Add..." button. A new page belongs in these lists, then it is checked from its first day.
- What it finds is in `app/build/audit/*.tsv` and `desktop/build/pages-*.txt`. Fix the shared part, not the check. The few exceptions are written in the test, each with its reason.
- `LIFORA_PAGES=money,add` opens only the pages with these words in their name; `tools/quick-check/run.py` sets it from what was changed. Without it, as in the full tests and on GitHub, every page is opened.
- GitHub runs it on every pull request (workflows "Phone app" and "Computer app"). The skills `lifora-design` and `lifora-design-audit` in `.claude/skills` say how to add to the design and how to check it by eye.

## Tiles people can move

Cards that have no order of their own stand in a `MoveWall` (`ui/components/MoveWall.kt`): the mouse drags one at once, a finger holds first, so a swipe still scrolls and a tap still opens.

- Give each wall a `place` and each tile a name that never changes (the id of a goal, `"cash-flow"`), never its number in the list. `AppController.tiles` (`TileOrder`) remembers the order by them
  (`UiPrefs`: `tiles`, shared with the person's other devices). Renaming one loses its place.
- Lists with an order that means something stay as they are: tasks, bills, expenses, renewals, notifications (by date), Balance (by score).
- Budgets and people who owe money start in the order of their numbers and keep the person's order once one was moved.
- Where a tile stands is worked out in `domain/Arrange.kt`, without any drawing (`ArrangeTest`). `MoveTilesTest` moves them: with a finger in `app`, with the mouse in `desktop`.
- What inside a tile consumes the pointer keeps it (the handle of the focus ring). A wall may stand in a tile of another wall; the inner one takes the touch.
- Settings > Themes and colours > Tiles says how it works and puts everything back.

## Donut charts

How a sum splits (spending by category, income by source, what is owned) is a `Donut` (`ui/components/Donut.kt`). The ones in Money are all in `ui/money/MoneyDonuts.kt`: one function each, null when there are not two parts to compare.

- `domain/Shares.kt` cuts the sum: six slices at most, the smallest ones go together as "4 others" and unfold; the percentages add up to 100 (`SharesTest`).
- In the chart of spending by category (Expenses) the person can choose up to five categories (`settings.chartCategories`, null = the largest); all others go together (`Shares.splitChosen`). The phone's spending widget follows the same choice.
- The list beside the ring says everything the ring shows. A tap or the mouse on a slice only points it out; nothing may be told by colour or by the ring alone.
- Categories and savings goals keep the colour the person gave them. Everything else takes `Lc.slices` in its order, which people who see colours differently can tell apart too. Do not add a seventh.
- A list that is a diary of a period (Expenses, Received) has its chart on top; a page with things to do (Bills, Income, Savings) has it under the list; a wide window has it among the cards.
- A limit that is being used up (a budget, a goal) is a bar, not a donut. Parts that can be negative, or that overlap, are no donut either.
- Pictures of all of them: `./gradlew :app:recordRoborazziDebug --tests '*DonutShots*'`, and `DonutTest` for the computer.

## The first start

`ui/login/Setup.kt` and `SetupPages.kt`: every app calls `Setup.begin` once at its start, after `Appearance.load`. Only a new installation (nobody signed in, no look saved, no release notes read) goes this way:

1. `LoginScreen`: what Lifora is, then Google Drive, only this device, or a backup file (`Session.startFromBackup`). `StartGate` lets it fade over what comes next.
2. `SetupGate` lays `SetupPages` over the app until the last button is pressed, one question on each page (`SetupStep`): the features (in Money its pages and the currency), the look, and what was
   picked, with "Open Lifora" or the sample data. The open page and the picks are kept in `UiPrefs`, so a restart goes on where the person was.
3. Data that was there before (Google Drive, a backup) is asked for the look alone, and the page starts with the look it brings. The choice made here never goes to the person's other devices: `Setup.finish` notes in
   the data what they never chose. Later choices are shared as usual (`SharedChoices`). The page has the `LookChoices` of Settings without own colours and background (`first`).

An account that is empty again (everything erased, another account) gets the same choice in one box, `GuideSheet`. Both use `FeatureGrid` (`ui/guide/Features.kt`).

Movement: a page glides in from the side it lies on, its cards come up one after the other (`Modifier.rise` in `Motion.kt`), the main button stays where it is. All of it is over in about half a second, waits for nobody, is
drawn without laying the page out again, and follows "Reduce Motion". `rise` is only for pages seen once; what is opened every day fades.
Changing these pages also means `WalkTest.swift`, `.github/desktop/windows.ps1` (it clicks by position), `SetupTest` and both `EveryPageTest`.

Reminders are not asked for here. `ReminderAsk` (in `GuideHost.kt`) asks once, when the first thing with a date is there (`Uses.dated`), and only on an installation that came this way (`ASK_REMINDERS`).

On a computer the menu starts open for a new installation. `Sample.sampleState` keeps the ids of everything it made (`settings.sampleIds`), and Settings > Backup and export > Remove sample data takes away exactly that.
People who took the sample before that list existed do not see the row.

## Pages one does not use

`domain/Uses.kt`: `Use` lists the pages a person can do without, `settings.unused` the ones they said no to (null = never asked, everything shows; so nothing changed for who had Lifora before).
Unused pages leave More, the computer's menu, the tabs of Money, its Overview and the Add menu, and stand under "Not used yet" (`NotUsed`) at the end of More and of the Overview. The search always has them.
`Use.offered` has those of this app. `Use.MONEY` stays only so that an earlier choice can be read.
Opening one brings it back with an Undo (`AppController.bringBack`), and so does adding something that belongs to it (`Uses.woken`, in `AppController.update`). Settings > What you use has all the switches.
A new page: give it a `Use` when many people will not need it, with the name of its `Place` or money page (`UsesTest`).

## Habit stacking

A habit can come after another one (`Habit.after`, an id) or after a cue in the person's words (`Habit.cue`), never both. Rules in `domain/Habits.kt`: `before`, `stackText`, `stacked`, `canFollow`, `next`.
Deleting, hiding or archiving the first habit leaves the link as it is, so Undo brings it back; always ask `Habits.before` with the habits of `appState()`, never show `after` directly. Lists of habits go through `Habits.stacked`.

## One folder on a task

A task shows an Area. Its Category (made for money) is asked only with an amount, or when it has one from before; the data is unchanged, and so are bills and expenses.

## Looks and colours

Settings > Themes and colours: three themes (`Look` in the code: Glass, Flat, Lines), each dark and light or following the device (`Shade`), an optional main colour (`Accent`) and a page that is plain or a
gradient (`Appearance.gradient`). `ui/theme/Looks.kt`.

- A look is only a set of `LiforaColors`. Glass in the dark is `LiforaColors()` itself. Shapes and places are the same in every look.
- A new installation starts with Flat, dark, without a colour. Where no look is saved it is Glass: that is what people had who never chose one, so an update changes nothing for them. `Setup` below
  writes Flat down for a new installation.
- All three are grey until the person picks a main colour, which then colours everything, words and lines too (`tinted` in `ui/theme/Tint.kt`). Each part takes the hue but stays as
  light as it was (`dyed`), so what could be read before can still be read. Grey, black and white have no hue and leave the page grey.
- Gradient: two lights behind the page (`glowA`, `glowB`), in the main colour and in the one beside it on the wheel (`beside`). On a dark page they stand in opposite corners and reach the middle
  (`Modifier.ambient`); `LooksTest` says how bright they may be. Nothing on a page may paint `Lc.bg` over them: use `pageLight()`. Plain: no lights, and a little more of the colour in the page itself. Until the person
  chooses, Glass is a gradient and the other two are plain; the choice then counts in all three.
- Six more looks existed up to Android 3.11 and computer 1.9 (Paper, Ocean, Aurora, Forest, Sunset, Royal). `Appearance.load` turns one that is still kept, or that arrives from a device with an older version, into the
  nearest of the three with its colour (`GONE`). A main colour the person had picked stays.
- A page never asks which look is on and never writes a colour: no `Color(0x...)`, no `Color.White`. Take it from `Lc`; for a soft tint or a thin line `Lc.line`, `Lc.line2` or
  `Lc.wash(alpha)`, which is white on dark pages and black on light ones. Fades that cut something off (`BlendMode.DstIn`) may stay black.
- The face of a card is `Modifier.cardFace(Lc, shape)`, not `background(Lc.card)`: the look Lines draws its edge there.
- `Lc.flat`: nothing bends or blurs the page behind it, `liquidGlass` is then a plain shape.
- Colours people give to habits, areas and categories come through `parseHexColor` (or `hex` in the calendar), which makes pale ones darker on a light page. Widgets are always on their own
  background and use `hexColor`.
- The main colour is one of the ready ones (`Accent.entries`) or one the person made on the colour wheel (`ColourDialog`, up to eight, `Appearance.own`). Any colour can be made there, so `lookColors` moves one that
  could not be seen towards white (dark pages) or black (light ones) and picks the words on it. That is why `Lc.onAccent` belongs only on `Lc.accent`; on `Lc.ink` and `Lc.ok` the words are `Lc.bg`.
- The choice is `Appearance`, kept on the device (`UiPrefs`: `look`, `look.shade`, `look.accent`, `look.custom`, `look.background`) and passed on to the person's other devices (`SharedChoices`). It is loaded before the first page is drawn.
- Around the page: `dress` (`PhoneWindow.kt`) gives the phone's status bar its dark or light signs and the start picture its colour; on a computer `Main.kt` colours the window and
  `WindowsFrame.paint` its border. `SystemShade` asks the computer whether it is dark.
- A new look: an entry in `Look`, its dark and its light colours in grey. `LooksTest` measures whether everything can be read. Then look at the pages:
  `LIFORA_LOOK=flat-dark-teal-gradient LIFORA_CLEAN_SHOTS=1 ./gradlew recordRoborazziDebug --tests '*ReadmeShots*'` (folder `looks/`), and `desktop/build/shots/look-*` and `background-*`.

## Where things are (More, Money, Settings)

Nothing the web can do is left out, but it is reached in fewer steps. Never put a "More" inside a page that was opened from More.

- The bar has Home, Calendar, Tasks and More (`Tab.MAIN`), on tablets too. More is a sheet of six tiles and Settings: `Place` (`ui/shell/Places.kt`).
  Each place is a page about one thing. Behind them are the old routes (`track`, `assets`) with a `focus`, so links, widgets and notifications
  keep working. `app.open(place)` starts a place afresh; `app.go(tab, focus)` is for links to one item.
- Habits, Goals, Focus and Progress (Week review, Insights; the life balance is a heading on Insights) are the web's Track tab. Assets and Renewals are its Assets tab.
- Money has nine pages (`MONEY_TABS`) for the web's 14 sections and no switch on top of any. What belongs to a page stands on it (`MONEY_INSIDE`): the month report behind a row on
  Expenses, repeating expenses and subscriptions in the one list of Bills (chip "Subscriptions only"), received money under Income, the net worth on top of Accounts, groups under
  "Owed and shared". The old ids still open: `go(Tab.MONEY, "networth")` leads to Accounts. A new section goes under a heading of the page it belongs to before it becomes a tenth page.
- Money's Overview is the map: this month in three numbers, what is due next, and one row for each page with a few words of what is on it. No chart and no list of another page there.
- Tasks has three tabs: To do, Plans, Done. To do groups every open task once under headings (`Inbox.todo`): To sort, Overdue, Today, Next 7 days, Later, No date, and closed at the end
  Waiting and Someday; Archived is a closed heading on Done. A closed heading is `FoldHeader`: name, number, arrow. The data still calls "To sort" the inbox.
- Home shows today, habits and goals, and nothing that has a page of its own one tap away.
- The calendar on a phone has Day, 3 days, Month and List. The week is the folded month, the year opens from the date above it; tablets and computers show all six views.
- On a phone the Focus page is the timer, what to focus on and two rows: Timer options, History and stats.
- Settings is a list of pages in six groups (`SPage`, `SGroup` in `ui/settings/SettingsMap.kt`), one subject each, made for somebody who opens it for the first time: every page has
  a line that says what it is for (`about`), and the first one, How to use Lifora, is a guide to read: lessons of numbered steps (`GuidePage.kt`), never rows that open pages.
  Words between `**` in a lesson are the names on the screen; `GuideTextTest` looks each one up in the code, so rename both together.
  The release notes (`News`) are the last part of About and updates.
  A page is offered once: where the list of pages stands at the left (a computer window with room), the first page holds the account alone; elsewhere its cards are that list.
  A link opens a page with its key as focus, for example `tab=settings&focus=backup`; `backup:Erase all data` also scrolls to that option and marks it (`Modifier.found`).
- The search on top of Settings finds options by name and by other words people use (`OPTIONS`, for one kind of device `DEVICE_OPTIONS`); the search over everything finds them by name.
  A new option goes into that list, onto the page of its subject, and gets a line under its name when the name does not say it all.
- A new feature goes into the page it belongs to. A seventh tile needs a very good reason.

## Not the same as the web (on purpose)

- Tasks, Money and other rows keep extra actions behind "...", and labels in the Add menu are shorter than on the web.
- A "..." never holds a single action: that is a button with its name, or a tap on the row. The Add menu has eight entries; a subscription is a choice in the form of a bill, received money one in the form of income (`ui/add/MoneyKinds.kt`), a template and an import stand in New task and Tasks. The search still finds them (`INSIDE` in `AddMenu.kt`).
- A form shows what most people fill in; the rest is under one "More details", which says on its closed row what is in it and opens by itself when notes, steps, files, a deadline or an amount are there.

- Focus: the web has only Pomodoro. The app adds Timer (one session, own length, no break) and Count up ("Flowtime" in the code: counts up, then a
  break of a fifth of the time). `Focus.Timer.kind`, the Timer length, saved lengths and the chosen life area stay on the
  phone; saved sessions and the Pomodoro lengths sync as before. Lengths are any whole minute, up to 11 h 59 min, set with
  `LengthDialog` (`ui/components/LengthPicker.kt`), the clock face for a length. Only the ring's handle takes a drag, so the page scrolls.
- Lengths in forms (`DurationField`) are never typed: "Custom" opens the same `LengthDialog`, 5 minutes to 24 hours.
- Nothing has to be typed in a special way. Reminder days are switched on and off (`DaysBeforeField`, `domain/DaysBefore.kt`; saved as whole numbers like before, so `[7, 1]` stays `[7, 1]`), and the cells of an
  imported schedule have the input that fits their column (`PlanInput`), which reads and writes the text of the file. What is typed is a name, a note, an amount or a plain number. Quick add takes whole sentences on purpose.
- The timer away from its page (`app.focusAway`): `ui/shell/FocusBar.kt`, made like a Dynamic Island. `FocusPill` is a ring and the clock, a tap opens it into `FocusCard` (task, end time,
  large clock, End, Pause, a bar that fills up). Both draw a `FocusFace` and know nothing of where they are. On phones `FocusFloat` lays the pill over the page: at the top in the middle the
  pages make room for it (`LocalTopRoom`), and a finger moves it anywhere (`FloatSpot`, parts of the free room). On a computer `FocusWindow` is the same pill in a small window above every program,
  also while Lifora is minimised or in the tray; a click opens the card, which has a button to make it small again.
  `FocusIsland` is the animation between the two on every device. On a computer the card has a window of its own over the pill's, and over other apps on Android the window is as
  large as the card while it moves, because a window that changes its size in every frame jerks.
  Outside the app Android has a silent notification that counts by itself (`notify/FocusLive`, a Live Update on Android 16: a chip beside the clock) and the same pill over
  other apps (`notify/FocusOver`). That needs "Display over other apps", so Lifora offers it once when a timer is started, and Settings > Widgets and voice has the switch. The iPhone has a Live Activity (`notify/FocusIsland`, `FocusActivity.swift`: Dynamic
  Island and lock screen) in the colours of the look; Apple keeps the island itself black. The notification and the Live Activity take their words from `FocusNotice`; all buttons go through
  `FocusHand`, which also works while the app is closed.
- The timer alone on the screen (`ui/shell/FocusCalm.kt`), like an Always On Display: the time and date, the ring with the clock, the task and the focus time of today, on black in every look. It comes 20 seconds after the
  last touch, mouse movement or key while the timer runs and the Focus page is open with nothing over it, or at once with the button on the timer. The touch or key that takes it away does nothing else.
  Each shell draws `FocusCalm` last, over everything, and puts `noticesTouch` on its outermost part. A new kind of pop-up must call `OverPage()`, or the timer comes over the page while the pop-up is open.
  `platform/Calm.kt` of each app keeps the screen on: a phone from the moment the timer runs on its page, or the screen would be off before the 20 seconds; Windows and a Mac while this is shown and Lifora is in front; Linux
  follows the desktop's own setting. Android hides its bars, an iPhone keeps its clock and battery. The picture moves a little every minute so nothing burns in. The switch is Settings > Widgets and voice, or Window and shortcuts.
- Reminders: the web uses web push from the server; the app schedules Android notifications itself from the same
  rules (`engine.generateNotifications`, brief times, lead minutes).
- Quiet hours are the person's own (Settings > Notifications, `Reminders.quietHours`). What falls into them waits until they end. A summary at a time chosen inside them still comes, and so do tasks and habits with a time
  until the person switches that off.
- A reminder on a phone has buttons (`notify/ReminderActions`, for both phones): Done, Paid, Keep or Received where one tap can finish it, and Snooze (10 minutes for something with a time, 1 hour for the others). Snooze is only on
  this device and leaves the task as it is. Android then shows Undo for 10 seconds. The messages of a computer have no buttons.
- When the data goes ("Erase all data" here or on another device, signing out), the phones also take back the notifications on the screen (`Session.onGone`, `Session.emptied`), and erasing here ends the focus timer.
  The same goes for one item: when it is deleted (or hidden), here or on another device, its reminder leaves the screen with the next look at the data (`ReminderActions.gone`). Undo brings the item back, not the message.
  A computer cannot take back a message its system already shows.
- Accounts and Google Calendar: the web's sign-in, server and Google Calendar sync do not exist here since 3.0.0. Tasks that once came from Google Calendar stay as ordinary tasks.
- Install banners, service worker and keyboard shortcuts do not apply.
