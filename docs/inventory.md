# Lifora — native Android port: feature inventory (definition of done)

> **Since 3.0.0** the app is separate from the web app. Sign-in and accounts (0.4 to 0.6), the cloud store, attachments on the server and Google Calendar (8.8, 13.4)
> as described here are the web's; the app has [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md) and [GOOGLE_CALENDAR.md](GOOGLE_CALENDAR.md) instead.
> **Lifora and Money.** Everything here about money (section 5, and amounts, bills and budgets in the others) is now in the app Money and no longer in Lifora: [MONEY_APP.md](MONEY_APP.md).

Source of truth: the web app in `src/` (React/Preact + TypeScript). This document lists every screen, sheet,
dialog, form, action, user-facing string and lib call that the Kotlin + Jetpack Compose app must reproduce.
Strings in `"double quotes"` or backticks are copied verbatim from the code and must be used as-is.
`State` = the single JSON data document (see section 0.1). "toast X / Undo" means a toast with an **Undo** button
(6 s); a plain toast lasts 3 s.

Conventions used below:
- `update(d => …)` = change to State (deep-cloned draft, then saved). Field names are the JSON names.
- `ask({title, body, ok, cancel, danger})` = the app's own confirm box. Default `ok` = "OK", default `cancel` = "Cancel".
  With `danger`, the safe button (cancel) gets focus and the OK button is red with a warning icon.
- `tell(title, body)` = message box with only an OK button.
- `go(tab, focus)` = navigate to a main tab with an optional focus string (a sub-tab id or an item id to open/scroll to).
- "lib: fn (file)" = function in `src/lib/<file>.ts`.

---

## 0. Global plumbing (must exist before any screen)

### 0.1 Data model and persistence
- `State` (src/lib/types.ts): `version:1`, lists `categories, tasks, assets, schedules, subscriptions, incomes,
  manualExpenses, received, budgets, plans, habits, focusSessions, savingsGoals, people, groups, trades, reviews,
  notifications, renewals, accounts, netWorthSnaps, goals, lifeAreas, templates`, and `settings`.
  Port every interface in types.ts 1:1 (Task, Completion, Recurrence, TaskStep, Waiting, Push, LifeArea, TaskTemplate,
  Attachment, Plan, Reading, Asset, ServiceRecord, Schedule, Payment, Subscription, IncomeSource, ReceivedMoney,
  ManualExpense, Budget, AppNotification, ItemRef, Settings, Habit, FocusSession, SavingsGoal, MoneyPerson,
  PersonEntry, ExpenseGroup, GroupMember, GroupExpense, Trade, WeekReview, Renewal, RenewalRecord, Account,
  NetWorthSnap, Goal). Enumerations: Priority low|medium|high|urgent; MeterUnit km|mi|hours|litres|cycles;
  AssetType vehicle|appliance|electronics|property|machine|other; SubStatus trial|active|paused|cancelled;
  IncomeType salary|business|freelance|rent|interest|other; ReceivedKind onetime|gift|refund|cashback|reimbursed;
  BudgetPeriod week|month|quarter|year|custom; ItemKind task|maintenance|subscription|warranty|income|budget|renewal|goal|account|backup;
  PersonEntryKind lent|repaid|borrowed|paid; TradeMarket stocks|fno|crypto|forex|commodity|mf|other;
  RenewalKind insurance|health|warranty|licence|rc|puc|passport|amc|fastag|rental|document|other;
  AccountKind bank|cash|fd|ppf|gold|loan|card|other; RepeatKind none|daily|weekly|weekdays|weekends;
  Unit (dates.ts) day|week|month|year.
- `emptyState()` / `normalize()` (lib/state.ts): default categories (ids/names/colours: vehicle "Vehicle" #1f77b4,
  home "Home" #2ca02c, bills "Bills" #d62728, health "Health" #e377c2, insurance "Insurance" #9467bd,
  entertainment "Entertainment" #ff7f0e, education "Education" #17becf, food "Food & groceries" #8c564b,
  transport "Fuel & transport" #bcbd22, shopping "Shopping" #f2a0c0, other "Other" #7f7f7f); default settings
  `{currency:'INR', taskReminders:[0], subReminders:[7,1], dismissedWarranty:[], onboarded:false}`; default life areas
  (`DEFAULT_AREAS`, lib/areas.ts). normalize fills missing lists, converts every `asset.warrantyUntil` into a Renewal
  `warranty-<assetId>` (kind warranty, reminders [30,7,1], notRenewing if dismissed), re-creates default life areas
  if empty and not `areasMapped`, and runs `mapCategoriesToAreas`.
- Cloud store (lib/store.ts `useCloudStore`): server is source of truth; local cache per user
  (`remember.cache.<userId>`: data, base, rev, dirty, pending, lastSynced) so app opens instantly/offline.
  Edits: save 1.2 s after last edit (`PUT /api/state` with `baseRev`); on 409 merge with lib/sync.ts `mergeStates(base, local, server)`
  and retry; 401 → signed out; network error → status `offline`, other → `error`; retry every 20 s while offline/error;
  pull every 60 s, on visibility-change and on `online` event. Legacy migration: data in `remember.v1` is moved into
  the account on first sign-in and toast "Your data saved on this device has been moved into your account."
  First-load failure text: "No internet connection. Your data needs the internet the first time on a new device."
  Service-worker mirror (lib/swsync.ts) lets background sync push edits while the app is closed — on Android use
  WorkManager for this.
- Sync status values: loading | saved | saving | offline | error. `pending` = number of unsaved edits.
- `refresh()` = push if dirty else pull. `flush()` = save now (used before sign-out).

### 0.2 Root / authentication (src/Root.tsx, src/pages/Login.tsx)
- On start: `api.me()`; 200 → app; 401 → Login; network error with a saved user (`remember.user`) → go straight in
  (offline); else Splash with error "No internet connection. Connect and try again." (or server message) + "Try again".
- Links opened while signed out are parked (`remember.pendingUrl`) and replayed after sign-in.
- **Splash** (App.tsx `Splash`): brand "Lifora" + logo; text "Loading your data…"; on load error: error text,
  buttons "Try again" (retry) and "Sign out".
- **Login** screen (`Login`): brand "Lifora", tagline "Bills, tasks, assets and money, in one place."
  Tabs "Sign in" (default) | "Create account".
  Fields: (signup only) "Your name" text, placeholder "Optional"; "Email" (email keyboard, required);
  "Password" (password, Show/Hide toggle button "Show"/"Hide"; signup hint "At least 8 characters.").
  Validation: email regex `^[^\s@]+@[^\s@]+\.[^\s@]+$` else "Enter a valid email address, like name@example.com.";
  signup password < 8 → "Password must be at least 8 characters."; server error message shown in red.
  Submit button: "Please wait…" while busy, else "Create account" / "Sign in"; disabled if busy or email/password empty.
  If old local data exists: hint "Data already saved in this browser will be moved into the account you sign in to, so it is safe on every device."
  lib: `api.signup(email,password,name)`, `api.login(email,password)` (sync.ts).
- **Sign out** (from Settings): `flush()`; if not saved → `ask({title:'Sign out and lose unsaved changes?', body: lostChangesBody(pending), ok:'Sign out anyway', cancel:'Stay signed in', danger:true})`.
  lostChangesBody (offline.ts): "N change(s) has/have not reached the server yet. Maybe there is no internet. If you sign out now, it is/they are lost."
  (or "Some changes have not reached the server yet. Maybe there is no internet. If you sign out now, they are lost.").
  Then `api.logout()`, clear cache and queued attachments.

### 0.3 Background jobs while the app is open (App.tsx)
- Every 60 s, 400 ms after start, and on returning to foreground:
  - set `settings.timezone` to the device IANA zone if different;
  - `processAutopay(draft, today)` (lib/bills.ts) → updates `subscriptions` and `tasks`; toast
    "Autopay recorded: <name>" or "Autopay recorded for N bills";
  - `generateNotifications(state, today)` (lib/engine.ts) → prepend to `notifications` (cap 300); if push is not on,
    show up to 3 local notifications via `notify(title, body, key)`.
- Once per run: `snapshotIfDue(state, today)` (lib/networth.ts) → push a `NetWorthSnap` for last month if missing.
- Offline-attachment drain (lib/outbox.ts): on start and on `online`, upload queued files (`api.uploadFile`);
  success → `applyUploaded`; failure → `dropAttachment` + toast "<file name> could not be uploaded: <why>".
- Google Calendar auto-sync (see §13.4).
- Keyboard: Ctrl/Cmd+K or "/" opens Search (hardware keyboards; optional on Android).
- Back button (lib/back.ts): order = close overlays (newest first) → page-level steps (a non-default sub-tab returns
  to the first one; guide step back) → previous screen in the trail (max 20; going Home clears it) → Home → in the installed
  app a second press within 2 s exits, first press toast "Press back again to close Lifora".

### 0.4 Deep links / launch parameters (App.tsx `takeUrl`, lib/urlActions.ts)
- `?tab=<home|calendar|tasks|track|assets|money|settings|notifications>` (legacy `tab=more` → notifications, or
  settings when `focus=settings`), `?focus=<sub-tab or item id>`.
- `?action=task|expense|income|asset|sub` opens that form; `?action=quick` opens the Add menu with the box focused;
  `&voice=1` also starts the mic. These are the home-screen shortcut actions (Android app shortcuts).
- `?view=today` opens the Today summary sheet.
- `?google=connected|cancelled|failed|not-configured` → toast:
  connected "Google Calendar connected. Check what will sync, then start it."; cancelled "Google Calendar was not connected.";
  failed "Could not connect Google Calendar. Please try again."; not-configured "Google sync is not set up on the server yet.";
  other "Google Calendar updated".
- Notification taps open URLs of the same form (service worker `open` message) — map to Android notification intents.
- `source=twa` marks the Android TWA (not needed natively).

---

## 1. App shell

### 1.1 Navigation (src/Shell.tsx `TABS`, `TabBar`, `MoreSheet`, `SideNav`)
Tabs in order (id, label, icon): home "Home", calendar "Calendar", tasks "Tasks", track "Track" (flame icon),
money "Money", assets "Assets", settings "Settings"; plus notifications "Notifications" (bell; not in menus).
- **Phone bottom bar**: Home, Calendar, Tasks, Money, then a **More** button. When the current tab is Track/Assets/Settings
  the More button shows that tab's icon and label (aria "<label>, more pages"). The current tab briefly expands to show its
  name for 1.7 s after a change.
- **More sheet** (`MoreSheet`, title "More"): rows with subtitle —
  Track "Habits, goals, focus timer and week review"; Assets "Bike, car, appliances and renewals";
  Settings "Account, alerts, categories and backups". Close button. Picking a row navigates and closes.
- **Tablet/wide side nav** (`SideNav`): collapse toggle ("Expand menu"/"Collapse menu", remembered in `remember.nav`),
  brand "Lifora", "Search" item (Ctrl K), all 7 tabs, "Pinned" section: up to 6 non-paused plans
  ("<plan name>" / "Plan · N% done", where % = done or any non-skipped completion over non-archived plan tasks) → `go('tasks','plans')`;
  empty text "Your plans show up here"; fixed pins "Bills" / "Money · autopay and due dates" → `go('money','bills')` and
  "Focus timer" / "Track · sessions and breaks" → `go('track','timer')`.
- **Right side panel** (wide screens ≥1200 dp; `SidePanel`): tabs "Today" (shows BriefCard, §2.6) | "Focus" (FocusPanel):
  ring with mm:ss left, mode label "Focus" / "Short break" / "Long break", task title or "No task picked", buttons
  Reset ("Reset timer"), Play/Pause ("Start focus"/"Pause"), Skip ("Skip to next"); "Stop and save" (only while active),
  "Pick task and settings" → `go('track','timer')`. Panel toggle remembered (`remember.panel`); closed by default.
  On Calendar the panel opens only on request.

### 1.2 Header (App.tsx)
- Title = current tab label (animated).
- **Sync chip** (only when the offline bar is not showing): loading "Loading", saving "Saving", offline "Offline"
  (tooltip "Changes are kept on this device and saved when you are back online"), error "Not saved", saved = hidden.
- **Search button** ("Search everything") → Search dialog (§1.5).
- **Bell** ("Notifications, N unread"), hidden on the notifications page; badge = unread count of
  `visibleNotifications(state.notifications)` (lib/engine.ts) with `read=false`; shows "99+" above 99. → `go('notifications')`.
- Panel toggle (wide only).
- **Add button** (FAB on phones): label/action per page. Defaults before the page sets its own:
  Home "Add" → Add menu; Tasks "New task" → TaskForm; Assets "New asset" → AssetForm; Money "Add expense" → ExpenseForm.
  Pages override with `usePageAdd(label, run)` (listed per page below); `null` hides it.
- **Sync note** (web: an offline bar under the header; the app floats it above the tab bar so the page never moves): after 1.5 s offline,
  for 5 s: `offlineText(pending)` (phones: "Offline. N change(s) will sync later." / "Offline. Changes will sync later."). A cloud in the
  header stays while offline. "All changes saved" for 3 s once changes made offline are saved.

### 1.3 Toasts (App.tsx `Toast`)
One at a time; text + optional "Undo" link; 3 s, or 6 s when undo is present. Undo runs the callback and hides it.

### 1.4 Add menu (App.tsx `AddMenu`, sheet title "Add new")
Top: Quick add box (§1.6). Then eight boxes (title / what it is for → form):
1. "Task" → TaskForm (a new one has "From template" → TemplatePicker, §3.9)
2. "Expense" → ExpenseForm
3. "Bill" → BillForm; "Bill | Subscription" on top changes to SubscriptionForm
4. "Income" → IncomeForm; "Income | Received money" on top changes to ReceivedForm
5. "Habit", 6. "Goal", 7. "Renewal", 8. "Asset" → their forms
Money's own menu: Expense, Bill, Income, Transfer, Budget, Account. The search also finds "Add subscription", "Add received money", "Add from template", "Import schedule".
Footer "Cancel". Any page can open a form by dispatching `lifora:add` with the kind (task|asset|sub|expense|income|received|import|template|menu).

### 1.5 Search (src/Search.tsx; lib: `searchAll`, `allTags` (search.ts); `looksLikeEntry`, `parseEntry`, `summarize` (quick.ts))
- Field placeholder "Search everything". Close button.
- Empty query: hint "Tasks, bills, assets, habits or #tag" (+ " · Ctrl+K opens this from anywhere" on keyboards);
  "Go to" list of all 7 tabs; "Recent" (last 5 searches, `remember.recentSearch`, saved when a hit is opened) → fills query;
  "Tags" chips "#tag <count>" (top 12) → query `#tag`.
- Results: if query looks like an entry, first row "Add: <summary>" / "Check it, then save in one tap", kind label "Quick add"
  → opens QuickModal ("Add it", §1.6) with the text. Other hits: icon, title, sub, kind label:
  Task, Asset, Subscription, Income, Received, Expense, Plan, Habit, Savings (savings goal), Owed (person), Group, Trade,
  Renewal, Account, Goal (life goal). Tap → `go(hit.tab, hit.focus)` and close. Arrow keys move selection, Enter opens.
- No hits: "Nothing found for “<q>”. Try a shorter word, or type a sentence like 'Petrol 500' to add it."

### 1.6 Quick add — plain-words entry (src/QuickAdd.tsx, `QuickModal`; lib: `parseEntry`, `describeRepeat`, `receivedName`, `KIND_LABEL` (quick.ts))
Used in: Add menu, Home ("Quick add" section, compact), Guide step 3, Search "Add:" result (modal titled "Add it").
- Text box placeholder "e.g. Pay rent 15k on 5th every month", aria "Type it"; mic button (§13.3). Parsed 150 ms after typing.
- Preview card: kind label with icon (`KIND_LABEL`: task/bill/habit/expense/income/received) + summary line
  (amount · when · habit days). If confidence is low: question "<Kind>, <kind> or <kind>?" with chips to force the kind.
- Editable fields by kind:
  - task: "What" text, "Date" DateInput optional, "Time" TimeInput optional, "Category" CategorySelect.
  - bill: "Name", "Amount" AmountInput, "Due" DateInput (required), "Category".
  - habit: "Habit", "Time" TimeInput optional (setting a time sets durationMin 30 by default).
  - expense: "Amount", "Date" (past mode), "Category" (empty label "Other"), "Note".
  - income: "Name", "Amount", "Date" (past).
  - received: "From" (placeholder "Anyone"), "Amount", "Kind" select (One-time, Gift, Refund, Cashback, Reimbursed), "Date" (past);
    note "One-time, kept apart from regular income".
  - bill/task/habit: line "Repeat: <describeRepeat>" (+ ", N payments" for bills with a count).
- Buttons: "Open full form" (opens TaskForm/ExpenseForm/IncomeForm/ReceivedForm/HabitForm prefilled) and "Save"
  (disabled unless valid: amount > 0 for bill/expense/income/received; title/name non-empty for task/bill/habit/income).
  Enter in the box saves when valid.
- Save effects (all with toast "Added: <title>" / Undo that removes the item):
  - task/bill → new Task at top of `tasks`: priority (task: parsed, bill: medium), status active, dueDate, dueTime (task only),
    recurrence, categoryId, reminders = settings.taskReminders, goalId, areaId (task), `inbox: true` if task has no date and no repeat,
    amount, steps (task), notes "N payments in all" (bill with count).
  - expense → `manualExpenses` (categoryId default 'other', note).
  - income → IncomeSource {type salary if name matches /salary/i else other, active:false, receipts:[{date, amount}]}.
  - received → `received` entry.
  - habit → Habit {colour cycles through #6fd6ff,#6be3b0,#ffc15e,#ff8fa3,#b69cff,#8fbcff,#f2a0c0, target 1, days, time, durationMin, goalId, areaId}.

### 1.7 Today summary sheet (src/pages/Today.tsx; opened by Home "Today's summary", BriefCard "Full summary", `?view=today`)
lib: `dailyBrief` (brief.ts), `completeTask` (engine.ts), `checkIn` (habits.ts), `moveTask` (taskflow.ts), `notifyDone` (blocking.ts), `offerAfterPush` (PushOffer).
- Marks `remember.todaySeen` = today. Header greeting "Good morning" (<12h) / "Good afternoon" (<17h) / "Good evening", date line.
- Sections (each only if non-empty):
  - "Scheduled": timed items not done (title, time) with "Done".
  - "Due and overdue": overdue rows sub "Overdue since <date>", due rows "Due today"; buttons "Tomorrow" (only for non-repeating
    tasks; `moveTask(t, tomorrow, 'tomorrow')`, toast "Moved to tomorrow", may open push offer) and "Done" (`completeTask`,
    toast "Marked done", plus blocked-task notice).
  - "Bills in the next 7 days" + total; rows label, "Today"/date, " · Autopay", amount; link "Open bills" → `go('money','bills')`.
  - "Habits": chips; tap = `checkIn` (tooltip "Tap to check in").
  - "Money this month" (if `settings.briefMoney !== false` and any income/spend/bills): big "<left> left" (with income) or
    "<spent> spent"; stats Income, Spent, "Bills to pay"; "<amount> a day to stay on budget".
  - "Budgets near the limit": name, "<x> left"/"<x> over", " · on pace to run over", bar.
  - "Renewals soon": "Expired <date>" / "Expires today" / "Expires in N day(s) · <date>".
  - "Goal": ring + name + "N% there" → `go('track', goalId)`.
- Empty: "Nothing planned. A good day to get ahead." Footer "Close".

### 1.8 Auto-plan (src/pages/AutoPlan.tsx, modal "Auto-plan"; opened from WorkloadMeter "Spread it", BriefCard overdue row (taskIds + 3 days), Calendar/Tasks)
lib: `autoSchedule`, `applyProposals`, `defaultAutoOptions` (autoschedule.ts).
- Intro: "Tasks without a time are placed into free time, urgent and earlier-due first, with a short gap between things. Nothing changes until you press Place."
- Options: segmented days "Today" | "3 days" | "7 days" | "14 days" (default from caller, else 7 when taskIds given, else settings default);
  "From" TimeInput (workStart), "Until" TimeInput (workEnd).
- List grouped by day: checkbox (all on by default), time, title, reason (+ " · after its due date"); unplaced rows with warning icon and reason.
- Empty: "Nothing to place" / "Every active task in this window already has a time. Tasks without a time (and without a repeat or bill amount) show up here."
- Footer: "N of M selected", "Cancel", "Place N task(s)" (disabled if none) → `tasks = applyProposals(...)`, `settings.workStart/workEnd` saved;
  toast "N task(s) placed in your calendar" / Undo (restores previous tasks).

### 1.9 "This keeps slipping" push offer (src/PushOffer.tsx; lib: `shouldOffer` (pushes.ts), `dropBlocker` (blocking.ts))
Opened after any push/snooze/move when a task has been pushed 3+ times (once per day). Modal title "This keeps slipping".
Text "<title> has been pushed N times. What would help?" Buttons: "Break into steps" and "Mark waiting" (both → `go('tasks', taskId)`),
"Move to Someday" (`someday=true`, toast "Moved to Someday"), "Delete" (ask: title "Delete this task?", body "Its history is deleted too.",
ok "Delete", danger → remove task + `dropBlocker`, toast "Task deleted"), "Keep it" (close).

### 1.10 Focus timer engine (src/focusTimer.tsx `FocusProvider`; lib/focus.ts)
- Global timer that survives navigation and app restart (stored per user `remember.focus.<userId>`).
- Timer {mode focus|short|long, running, leftMs, ranMs, round, endsAt, startedAt, taskId}; 4 rounds before a long break (`ROUNDS`).
- Lengths from settings focusMin / shortBreakMin / longBreakMin (`lengthMs`).
- Actions: start(taskId?), pause, stop (save partial session, toast "Saved <duration> of focus"), skip, reset, setTask,
  setLength(min 1–240; writes the matching setting and resets the period).
- On finish: `advance()` → FocusSession prepended to `focusSessions` (cap 3000); toast "Focus done: <dur>. Time for a (long )break." or
  "Break over. Ready to focus?"; system notification title "Focus session done"/"Break over", tag "focus", opens `/?tab=track&focus=timer`.
  Android: needs a foreground service / exact alarm so it finishes while backgrounded.

### 1.11 Shared input widgets (src/inputs.tsx, src/select.tsx, src/popover.tsx, src/subnav.tsx, src/ui.tsx)
Native equivalents required (behaviour, not look):
- **TimeInput** ("HH:mm"): typing parser `parseTimeText` ("7", "730pm", "19:30"); clock-face dial (hour then minutes; taps snap to 5 min,
  drag 1 min), AM/PM, "Pick the hour"/"Pick the minutes", "No time" (optional), "Done"; placeholder "Any time" (optional) / "Pick a time";
  up/down = ±15 min; clear button "Clear time".
- **DurationInput** (minutes, min 5, max 1440): parser `parseDurationText` ("45", "1h30", "1.5h"); −/+ (5 min under 30, else 15);
  presets 15, 30, 45, 60, 90, 120, 180, 240; header shows "Ends <time>" when a start is known; tip "Or type it, like 1h 30m or 90";
  placeholder "Length".
- **NumberInput**: −/+ with min/max/step and unit suffix.
- **DateInput** ("YYYY-MM-DD"): parser `parseDateText` ("16/12", "16 dec", "tomorrow", "fri"); quick picks "Today", "Tomorrow",
  "Next week", "In a month" (or in past mode: "Today", "Yesterday", "A week ago"); month grid Mo–Su with prev/next month;
  "No date" (optional); min/max; placeholder "No date"/"Pick a date"; clear "Clear date".
- **DateTimeInput**: date + time stored as "YYYY-MM-DDTHH:mm" (default time 23:59).
- **AmountInput**: currency symbol prefix (`currencySymbol`), Indian digit grouping (`groupAmount`), parses "45k", "1.2 lakh", "2 cr"
  (`parseAmountText`) and shows "= <amount>" when words were used; placeholder "0".
- **DateButton**: button that opens the date panel.
- **ColorInput**: palette of 18 colours (#1f77b4 #4c78a8 #8fbcff #6fd6ff #17becf #2ca02c #6be3b0 #bcbd22 #ffc15e #ff7f0e #d62728
  #ff8fa3 #e377c2 #f2a0c0 #9467bd #b69cff #8c564b #7f7f7f).
- **Select**: own list (popover / bottom sheet on phones), type-ahead.
- **CategorySelect**: "No category" (or custom empty label) + all categories. **CatDot**: colour dot + name.
- **OffsetsInput**: comma-separated reminder day offsets (0–365, deduped, sorted descending), placeholder "e.g. 7, 1, 0".
- **SubNav**: sub-tab row; overflow goes into a "More" menu ("More sections"); optional count badge; back returns to the first sub-tab.
- **MoreMenu**: ⋯ button opening an action list (bottom sheet on phones), items can be danger/hidden.
- **Empty** state: icon, title, text, "For example: <example>", one primary button. Texts come from `src/tips.ts` (see §14).
- **Pill** status labels: overdue "Overdue", due "Due today", soon "Due soon", ok "On track".
- `money(n, currency)` formatting: en-IN locale currency, 0 decimals unless fractional, "—" for undefined.
- Ring / Progress / AnimatedNumber visuals.

---

## 2. Home tab (src/pages/Home.tsx `Home`; default tab)
> In the app now: Today, "This month", "Budgets to watch" and Goals; the rows for planning only when the week is at least 15 minutes too full. The nudge, "Due this week", "Bills coming up" and "Schedule health" are gone from Home: they are under Reminders, Tasks > To do, Money > Overview and Tasks > Plans.


Header add button: default "Add" → Add menu (§1.4).
lib: `allItems`, `needsAttention`, `upcomingObligations`, `monthlyEquivalent`, `completeTask`, `undoComplete`, `renewSub` (engine.ts);
`budgetInfo`, `incomeIn`, `spentIn`, `paceOver`, `periodRange`, `receiveIncome` (finance.ts); `scheduleHealth` (schedule.ts);
`snoozeTask` (taskflow.ts); `workload` (workload.ts); `goalProgress` (goals.ts); `inboxCount` (inbox.ts); `bufferState` (buffer.ts);
`criticalTasks` (critical.ts); `nudgeArea` (balance.ts); `nudgeText` (brief.ts); `notifyDone` (blocking.ts); `relative`, `nice`, `addDays` (dates.ts).

Order of content (top to bottom):
1. **Greeting** "Good morning"/"Good afternoon"/"Good evening" + ", <first name>" (from user.name). Line:
   - overdue>0: "N thing(s) overdue, W due this week."
   - else W>0: "W thing(s) due this week. You're on track."
   - else "Nothing urgent. Enjoy your day."
   followed by link "Today's summary" → Today sheet (§1.7). (overdue = items with status overdue; W = items with date in [today, today+7]).
2. **Quick add** box (compact, §1.6).
3. **"Today" shelf** with count: items from `needsAttention(allItems)` with status overdue/due or date = today. Actions in header:
   "N to sort" (only if inbox count>0) → `go('tasks','inbox')`; "All tasks" → `go('tasks')`. Phones show max 4 rows.
   Empty: TIPS `home-today` — "Nothing due today" / "Things due today show up here. Add a task or a bill and Lifora reminds you." /
   example "Pay electricity bill on the 10th" / button "New task" (opens TaskForm).
   **Row (`ItemRow`, compact)**: kind icon, title (+ " !" for high/urgent when not critical; CritMark "!" with reason for critical tasks),
   sub line: "Buffer used" (task in buffer per `bufferState`) / "Overdue" / "Task" / item detail, " · <amount>", " · <relative date>",
   " · Pushed N times" (≥2 pushes); critical reason line. Tap → open item (task → `go('tasks',id)`; subscription/income/budget →
   `go('money',id)`; maintenance → `go('assets', assetId)`; others → `go('assets', id)`).
   Actions — touch devices: ⋯ menu, for a task `TaskMenu`, else "Snooze until tomorrow", "Snooze 3 days", "Snooze 1 week" (hidden for warranty/budget), "Edit" (open item),
   <done label>; mouse: clock icon popup (Tomorrow / In 3 days / In 1 week) + check icon.
   Done label by kind: maintenance "Record service", subscription "Keep" (trial) / "Paid", warranty "Dismiss", income "Received",
   budget "View", waiting follow-up "No longer waiting", else "Done".
   Done effects:
   - follow-up (`key` starts with `waiting:`): clear `task.waiting`; toast "Back on your lists" / Undo.
   - task: `completeTask(task, today)`; toast "Done. Next occurrence scheduled." (recurring) or "Marked done" / Undo (`undoComplete`);
     then `notifyDone` → toast "Now you can start: <title> (+N more)" when it unblocked tasks.
   - maintenance: opens RecordServiceModal (§7.6).
   - subscription: trial → status active, nextRenewal = trialEnds, trialEnds cleared; else `renewSub(s, today)`; toast "Subscription updated".
   - income: `receiveIncome(income, today)`; toast "Income received".
   - budget: `go('money', budgetId)`.
   - warranty: push asset id into `settings.dismissedWarranty`; toast "Warranty reminder dismissed".
   Snooze effects: follow-up → `waiting.followUp = until`, toast "Follow up on <date>"; task → `snoozeTask(task, until)` (records a push),
   toast "Snoozed until <date>", may open push offer (§1.9); schedule/subscription/income → `snoozedUntil = until`, same toast.
4. **"This week" card** (if planned minutes > 0): WorkloadMeter row (§2.2).
5. **Life-area nudge** (if `nudgeArea` returns one and not dismissed today): text `nudgeText` = "<Area>: nothing done in N day(s). Add one small step?"
   (or "<Area>: nothing done yet. Add one small step?"); buttons "Add a step" (TaskForm preset areaId) and close ("Dismiss for today",
   remembered per date in local storage `bal-nudge-<date>`).
6. **Stat strip** "This month at a glance": "Income this month" (sum `incomeIn(month)`), "Spent this month" (sum `spentIn(month)`),
   "Left"/"Over" (|income − spent|), (not on phones) "Renewals, 30 days" (sum `upcomingObligations(30)`), "Subscriptions / month"
   (sum `monthlyEquivalent` of active+trial subs). If a monthly overall budget exists (no category, period month): ring
   "N% of budget" + "<perDay>/day left" or "Over budget" → `go('money', budgetId)`. Phones: link "Renewals and subscriptions: details" → `go('money','bills')`.
7. **Further sections** (on narrow screens only the first 2 shown + "Show more"/"Show less" toggle, remembered `home-more`):
   a. "Goals" (active life goals, max 3): chip with colour + name, "N%", progress → `go('track', goalId)`; "See all" → `go('track','goals')`.
   b. "Budgets to watch" (max 3 budgets not ok or on pace to go over, sorted by %): name, progress, "<x> left" / "<x> over" → `go('money','budgets')`.
   c. "Due this week" + count: other attention items (not today, not budget). Phones: list; larger: first 6 grouped by day header
      "<Wkd> <day>" / "No date", "See all" (>6) → `go('tasks')`. Each card: date tile, title, sub ("Buffer used · " + detail + amount + relative date) → open item.
   d. "Active plans" + count, "Manage" → `go('tasks','plans')`: tile with ring %, name, "Paused" or "D of T done".
   e. "Bills coming up" + count (`upcomingObligations(30)`), "All bills" → `go('money','bills')`: date, label, "<amount> · <relative>".
   f. **Schedule health card** (`HealthCard`; shown if any plans or any active timed task): title "Schedule health", text
      "How packed your plans are. The marker moves right as things overlap or pile up. Tap a row to see why."
      Two meters "Today" and "This week" (`scheduleHealth`): label, level label (`healthLevel`), sub "N overlap(s)" / "N issue(s)" / "No clashes".
      Tap → modal "<Today|This week>: <label>": "Score N of 100. Lower is better.", causes list or "Nothing overlaps and no day is overloaded.",
      hint "Counts: overlapping items, more than 8 hours planned, 3+ hours with no break, 3+ deadlines on one day, and overdue tasks. Items without a time are not checked for overlaps."

Non-compact `ItemRow` (used on Notifications / elsewhere): title, sub, Pill (or "Buffer used" pill), primary done button, WaitingAction
(task, §3.6), "Cancel it" for trial subscriptions (status cancelled, cancelledAt today, toast "Marked cancelled"), Snooze button →
"Tomorrow" / "3 days" / "1 week" (not for warranty/budget).

### 2.2 WorkloadMeter (src/WorkloadMeter.tsx; lib `workload`, `hoursText` (workload.ts))
Hidden if nothing planned. Text: over → "Next 7 days: <h> more than your free time", else "Next 7 days: <h> planned, <h> free".
Button "Spread it" → Auto-plan (§1.8). Bar = planned / (planned+free).

### 2.6 BriefCard (src/pages/Brief.tsx; right panel "Today"; lib `dailyBrief`, `completeTask`, `checkIn`)
- The app shows here only what Home itself does not: "Your day so far" with Tasks and Habits ("D of T done", a bar each), focus time, and
  "Habits left" (first 6 with check-in button, "N more"). The day's tasks and bills stand on Home beside it.
  Button "Full summary" → Today sheet.

---

## 3. Tasks tab (src/pages/Tasks.tsx `Tasks`)

Header add button: on Plans sub-tab "Import schedule" → ImportPlan; otherwise "New task" → TaskForm.
Focus handling: `focus='plans'` → Plans sub-tab; `focus='inbox'` → Inbox; `focus='area:<id>'` → area filter; `focus=<taskId>` → opens that task in TaskForm.
lib: `listFor`, `TASK_TABS`, `inboxCount`, `waitingCount`, `waitingLine`, `bringBack` (inbox.ts); `taskStatus`, `completeTask`, `undoComplete`, `uid`, `anchorDayOf` (engine.ts);
`criticalTasks`, `scoreTask` (critical.ts); `bufferState`, `aimDate`, `bufferOf` (buffer.ts); `openBlockers`, `moveTask`, `pushCount` (taskflow.ts);
`blockerLine`, `dropBlocker`, `notifyDone` (blocking.ts); `stepProgress` (steps.ts); `allTags` (search.ts); `visibleAreas` (areas.ts);
`clashesForTask`, `describeClash`, `nextFreeSlot`, `niceTime`, `recurrenceToRepeat` (schedule.ts); `describePush` (pushes.ts); `focusMinutesFor` (estimates.ts).

### 3.1 Sub-tabs (SubNav "Task lists"; order; default "Active")
> In the app now three tabs: "To do" (headings To sort, Overdue, Today, Next 7 days, Later, No date; closed: Waiting, Someday), "Plans", "Done" (closed: Archived). The lists and ids below are unchanged.

`Inbox` (badge = inbox count), `Active` (default), `Waiting` (badge = waiting count), `Someday`, `Done`, `Archived`, `Plans`.
Show caps: phone 3, tablet 4, wide 7 (rest under "More").
List rules (`listFor`): Inbox = active & inbox; Waiting = active & waiting; Someday = active & someday; Active = active & not inbox/waiting/someday;
Done = status done; Archived = status archived.

### 3.2 Tools row (hidden on Plans, and on empty Done/Archived with no filters/search)
- Search box "Search tasks" (matches title, notes, tags).
- (wide) Category filter select "All categories"; (wide, Active) sort select "Sort: Date" | "Sort: Importance".
- Button "Filters" with badge count → **Filter and sort** modal: "Category" (All categories), "Plan" (All plans; only if plans exist),
  "Sort" (Date | Importance; Active only), "Tag" chips "#tag" (top 14), "Area" chips "All" + areas that have tasks; "Open area" (opens AreaPage §3.10).
  Footer "Clear filters" (when any set), "Done".
- ⋯ "More task actions": "From template" (Active only → TemplatePicker), "Import schedule" (Active only → §3.8), "Auto-plan" (Active only → §1.8), "Export" (→ PdfModal with "Task list" preselected, §12.3).
- A line "Only" with the active filters (removable): category name, plan name, area name, "#tag", and "Clear". In the sheet Plan and Tag are under "More filters".
- Sorting: by importance (`scoreTask` desc, Active + importance) then due date asc (no date last).

### 3.3 Task row
- Check button (active tasks, not in Inbox) "Mark <title> done": if open blockers → `ask({title:'Still waiting', body:'This task is still waiting on <blocker>. Mark done anyway?', ok:'Mark done'})`; then CompleteModal (§3.5).
- Title + " !" (high/urgent, not critical) or CritMark (critical reason, `criticalTasks`, Active tab only).
- Sub line: repeat icon (if recurrence); Waiting tab: `waitingLine` "Waiting for <who|someone> since <date>, follow up <date>";
  else "Overdue · <relative>" / "<date> <time>" + " · today" when due today / "No date"; " · <area name or category name>";
  " · d/n steps" (tap toggles inline step list `CardSteps`, ticking a step = `toggleStep` which may complete the task); blocker line
  "Starts after: <title> (+N more)".
- Pill: "Paused" (plan paused) / "Buffer used" / "Overdue".
- Tap row → TaskForm (edit).
- ⋯ "More actions for <title>": `TaskMenu` (ui/tasks/TaskMenu.kt), the same on Tasks, Home, the summary and the hidden ones: "Tomorrow", "Pick date" (`TaskFlow.putOff`), "Edit", "Skip to next", "Delete", then "More actions" for the rest,
  "Done with details", "Hide", "Delete" (Undo); "Skip to next" (active recurring; `OneDate.skip`, toast "Skipped. Next on <date>"); "Move this date" stands in place of "Pick date" when the task repeats (`MoveOneDate`: new date and time; the other dates stay);
  "Waiting for…" (opens WaitingDialog) / "No longer waiting" (clear waiting; toast "Back on your lists" / Undo) — only if `canWait`;
  "Bring back" (Someday tab; `bringBack`: undated → inbox); "Reopen" (done → active); "Archive" (toast "Archived" / Undo); "Restore" (archived → active).
- Inbox rows show **InboxTools** (src/pages/Inbox.tsx; lib `sortToDate`, `setArea`, `sortToSomeday`, `doneSorting`):
  "Today" (dueDate today, leaves inbox; toast "Sorted" / Undo), "Pick date" (inline DateInput → same), area select (placeholder "Area"; keeps it in inbox),
  "Someday" (toast "Moved to Someday" / Undo), "Done sorting" (only when an area is set; toast "Sorted" / Undo),
  "Delete" (ask title "Delete this task?", ok "Delete", danger; toast "Deleted" / Undo).
- Empty states (TIPS): Active `tasks-active` "No tasks yet" / "Keep chores, bills and calls in one list, and get reminded before they are due." /
  "Pay rent 15k on 5th every month" / "New task"; Inbox `tasks-inbox` "Inbox is clear" / "Nothing to sort. Quick add without a date lands here." /
  "Call the plumber" (no button label → no button); Done `tasks-done` "Nothing done yet" / "Tasks you finish are kept here, so you can look back or bring one back." /
  "Finish a task and it moves here" / "New task"; Archived `tasks-archived` "Nothing archived" / "Tasks you archive land here."; Waiting/Someday use `tasks-active`.

### 3.4 TaskForm (exported `TaskForm`; modal "New task" / "Edit task"; opened from Add menu, header, row tap, Home nudge, QuickAdd full form, templates, Calendar, Assets)
Props: task (edit), presetAssetId, preset (partial Task). New defaults: priority medium, status active, dueDate today, reminders = settings.taskReminders, createdAt today.
Fields:
- "What needs doing?" text, placeholder "e.g. Pay property tax" (required; Save disabled when blank).
- "Due date" DateInput optional. "Time (optional)" TimeInput optional.
- "Length" DurationInput (placeholder = settings.defaultDurationMin ?? 60); hint "Ends <time>, used to warn you about clashes" when a time is set, else "Add a time to check clashes".
- "Deadline (optional)" DateTimeInput (date-only deadlines shown with 23:59). Hint "Shows overdue once this passes"; on a new task whose due date is empty/today
  and bufferDays>0, setting a deadline also sets dueDate = `aimDate(deadline, bufferDays)` and hint becomes "Aim date is set N days earlier".
- "Repeat" (Never, Every day, Every week, Every month, Other) and "Remind me before" stand above; "Other" shows the interval below.
- Collapsible "More details" (starts open with notes, steps, files, a deadline, waiting or an amount; else its row names what is set):
  - "Category" CategorySelect; "Area" AreaSelect ("No area" + visible areas); "Priority" Low | Medium | High | Urgent.
  - Waiting box: checkbox "Waiting on someone" → "Waiting for" (placeholder "Who or what") + "Follow up on" date (default `defaultFollowUp()`); lib `startWaiting` (waiting.ts).
  - Checkbox "Repeats" → "Every" NumberInput (1–999) + unit select days|weeks|months|years + anchor select "on a fixed schedule" | "after I complete it";
    when every=1 & unit=day: "every day" | "weekdays only" ([1..5]) | "weekends only" ([0,6]). Default recurrence {every 1, month, schedule}; anchorDay from due date.
  - "Remind me (days before)" OffsetsInput, hint "0 = on the day. Several allowed, e.g. 30, 7, 1".
  - "Linked asset" select "None" + assets.
  - "Starts after" (TaskBlockers): chips of blockers ("Removed task" if missing) with remove; search "Search tasks to wait for" (active tasks, max 6 hits);
    "No matching active tasks."; loop guard (`wouldCycle`) message "\"<title>\" already waits on this task, so it would loop."
  - "Goal" select ("None" + not-done goals; hidden when no goals) (GoalField, src/goalBits.tsx).
  - "Notes" textarea (3 rows).
  - "Steps" (TaskSteps): list with checkbox, editable name, move up/down, delete; "Add a step" input + add; checkbox "Mark the task done when all steps are ticked" (`doneWithSteps`).
    lib `addStep`, `moveStep`, `toggleStep` (steps.ts).
  - TaskExtras: "Tags" (TagInput: chips "#tag", placeholder "e.g. home, office, urgent"/"Add tag", comma/space/Enter adds, max 12, suggestions of known tags; `normTag`);
    "Bill amount (optional)" AmountInput placeholder "e.g. 1,200", hint "Shows under Money > Bills and is recorded when paid";
    checkbox "Autopay (bank or card pays it; marked paid on the due date)" (disabled without amount);
    "Attachments" (§13.5); focus line "Time spent focusing: <dur>." / "No focus time logged yet." + link "Open focus timer" → `go('track','timer')`.
- Save logic: a time without date → dueDate today; recurrence weekdays only kept for daily; moving due date later on edit records a push (`moveTask(...,'edit')`);
  plan tasks update `planRepeat`. Clash check (`clashesForTask`) for active tasks → **ClashDialog** (single):
  title "This clashes with your schedule", body "Overlaps <describeClash> (and N more time(s))." buttons "Keep both" (save anyway),
  "Move to next free slot" (`nextFreeSlot`; none → toast "No free slot found in the next 2 weeks"; else toast "Moved to <date> <time>" and save), "Cancel".
  Toast "Task saved" / "Task added"; after a push may show the push offer.
- Footer: "Delete" (edit only; ask title "Delete this task?", body "Its history is deleted too.", ok "Delete", danger; removes + `dropBlocker`; toast "Task deleted"),
  "Save as template" (inline name input placeholder "Template name", "Save template", "Cancel"; lib `fromTask`; toast "Template saved"), "Cancel", "Save".
- "History" (edit, if history or pushes): pushes as `describePush` "Moved from <date> to <date>, <how>"; completions "Done|Skipped <date> (due <date>) · <cost> · missed N · <notes>".

### 3.5 CompleteModal ("Complete: <title>")
Fields: "Done on" DateInput (past, max today, default today); "Cost (optional)" AmountInput; "Notes" text; if the task has a length:
"How long did it take? (optional)" DurationInput (ActualTime), default = focus minutes logged for this task.
"Mark done" → `completeTask(task, date, {cost, notes, estimateMin, actualMin})`; toast "Marked done" / Undo; `notifyDone`. "Cancel".

### 3.6 Waiting (src/pages/TaskWaiting.tsx)
- `WaitingDialog` modal "Waiting for…": task title, "Waiting for" (placeholder "Who or what"), "Follow up on" (min today, default `defaultFollowUp()`); "Cancel", "Save" (disabled if blank)
  → `waiting = startWaiting(who, on)`; toast "Waiting for <who>" / Undo.
- `WaitingAction` (on non-compact rows): only for active tasks without repeat/amount: "Waiting" opens inline input "Waiting for who?" + date + "Save"/"Cancel"; "Got it" clears.

### 3.7 Plans sub-tab (src/pages/Plans.tsx `PlansSection`, `PlanCard`)
lib: `planProgress`, `applyPlanSwitches`, `shiftPlan`, `exportPlanCSV` (planImport.ts).
- Intro "Plans are schedules you import from CSV or Excel. Their items show up in Tasks and Home, and missed ones stay overdue until you do them."
- Empty TIPS `tasks-plans`: "No plans yet" / "A plan is a schedule of many tasks, like a study or training plan. Ask ChatGPT or Claude for a CSV, then import it." /
  "A 30-day DSA practice plan" / button "Import schedule".
- PlanCard: name (+ "Paused" pill), "<first date> – <last date>" or "No dated items", " · N items", " · loops every N days"; % done; progress (warn tone if overdue);
  "D of T done" + " · N overdue". Switches: "Row repeats" (toast "Row repeats on"/"Row repeats off"), "Loop plan" (toast "Plan will loop"/"Loop off"), "every N days" (cycleDays).
  Changing a switch re-applies `applyPlanSwitches`. Buttons: "Pause"/"Resume" (toast "Plan paused. Its reminders are hidden."/"Plan resumed");
  shift NumberInput "days" + "Shift days" (toast "Open items moved later|earlier by N day(s)"); "Export CSV" (file `<name>.csv`);
  "Delete plan" (ask title "Delete the plan “<name>”?", body "Its N items are deleted too. You can undo this right after.", ok "Delete plan", danger;
  toast "Plan deleted" / Undo restoring plans+tasks).

### 3.8 ImportPlan (modal "Import a schedule" → "Check and edit before importing"; from Add menu, Tasks Plans header, Tasks empty state)
lib: `parseCSV`, `readFileToRows` (CSV/XLSX), `tableToRows`, `resolveRow`, `buildPlan`, `defaultOptions`, `planCycleDays`, `shiftRows`, `findReplace`, `blankRow`,
`AI_PROMPT`, `TEMPLATE_CSV`, `COLS` (planImport.ts); `stateBlocks`, `taskBlocks`, `findClashes`, `nextFreeSlot`, `planRecurrence`, `HORIZON_DAYS` (schedule.ts).
Step 1:
- Text "Bring a plan from a CSV or Excel file, for example a DSA prep schedule from ChatGPT or Claude. You can check and change everything before anything is saved."
- File picker "Choose a CSV or Excel (.xlsx) file" / "or drop it here" (accept .csv .xlsx .xlsm .txt). Errors: "No rows found. The first row should be the column names, e.g. title, day, time." / "Could not read that file."
- "Use an AI app" (closed): "Copy the text" (clipboard; toast "Copied. Paste it into ChatGPT or Claude.") and "Read it first" (AI_PROMPT verbatim from planImport.ts).
- "Or paste CSV text" textarea, hint "Paste what the AI replied, including the header row.", placeholder "title,day,time,duration_min,deadline,repeat,category,notes\nArrays,1,07:00,90,23:00,none,DSA,".
- Buttons "Preview pasted rows" (strips ``` fences), "Try an example", "Download an empty table" (`lifora-plan-template.csv`, only the column names), "Type it row by row".
Step 2 (editable grid):
- Note "Read N rows from <file>. Columns added to notes: <unknown headers>."
- Settings: "Plan name" (placeholder "e.g. DSA placement prep"; defaults to file name), "Start date" (hint "Day 1 falls on this date"),
  "Default time" (hint "For rows with no time. Empty = any time"), "Default length" (default settings.defaultDurationMin ?? 60),
  "Deadlines" select "Off, no deadlines" | "Only rows that give one" | "Every row (default below if empty)" (auto "column" when file has a deadline column);
  when "Every row": "Default deadline" = days-after NumberInput (0–60) + time.
- Switches: "Use row repeats (daily, weekly…)" (default on), "Loop the whole plan when it ends" + "restart every N days" (default computed `planCycleDays`).
- "Bulk edit tools" (select, set, shift, find, rows, undo): Select All/None, "By category…"; Set <column> = value "Apply";
  Shift days (−365..365) / hours (−48..48, step 0.5) "Shift"; Find (All columns | column) / replace with "Replace" (toast "N replaced");
  "+ Row", "Duplicate", Move up/down, "Skip / unskip", "Delete", "Skip N invalid", "Undo"/"Redo" (80 steps). Text "N selected" / "Actions apply to all rows".
- Grid columns (COLS): Title, Day ("1, 2, 3… or Mon, Sat"), Date ("Overrides Day"), Time, Mins, Deadline ("18:00, +1 18:00 or a date"), Repeat (select none/daily/weekly/weekdays/weekends), Category, Notes, Check.
  Check column: "Skipped" / first error (red) / "Clashes with <clash> +N more" (amber) / "<date> <time> · by <deadline>" (green).
- Footer: "Back", "N ready · N need fixing · N clash", "Import N items" (disabled if any invalid or none; tooltip "Fix or skip the red rows first").
- Clashes → ClashDialog (multi): "N item(s) clash with your schedule", "Overlaps <sample>.", "Keep both" / "Move to next free slot" / "Cancel".
- Import: `buildPlan` → append plan, new categories, tasks; toast "Plan “<name>” added with N items"; `go('tasks','plans')`.

### 3.9 Templates (src/pages/Templates.tsx; lib `allTemplates`, `toTask`, `fromTask`, `STARTER_TEMPLATES` (templates.ts))
- **TemplatePicker** modal "Task from template": list of user templates then non-hidden starters (name, "N step(s)"); the line under the name shows the steps. Tap → task added with `inbox:true`,
  toast "Added to Inbox" with Undo. Pencil → TemplateForm. ⋯ "Choose a date first" (TaskForm prefilled), "Edit template", "Delete". Footer "New template".
- **TemplateForm** ("New template" / "Edit template"): "Template name", "Task name" (empty: the template name), steps (add, rename, move, delete; a step typed but not added is saved too),
  More details: notes, length, category, area, priority, tags. Saving an edited starter keeps it in `templates` under the starter's id and hides the starter.
- Starter templates: "Month-end bills" (Pay month-end bills: Pay rent, Pay electricity bill, Pay phone bill, Pay credit card bill, Pay EMI);
  "Trip packing" (Pack for the trip: Clothes, Phone charger, ID cards, Tickets, Medicines, Cash); "Car service" (Get the car serviced: Book a service slot,
  Check insurance, Note the odometer reading, Collect the bill); "Site visit" (Visit the site: Check the drawings, Measure the site, Take photos, Note any issues,
  Update the client); "New month money check" (Check money for the new month: Update account balances, Check budgets, Pay credit card, Move savings).
- **TemplateSettings** (Settings): list name + "N steps"; tap or ⋯ "Edit" → TemplateForm; "New template"; "Bring back deleted starters" when a starter was deleted;
  ⋯ "Delete" (ask title "Delete \"<name>\"?", body "Tasks already made from it are not changed.", ok "Delete", danger; starters go into `settings.hiddenStarters`; toast "Template deleted").
  Empty: "No templates yet."

### 3.10 AreaPage (src/pages/AreaPage.tsx; from Tasks filter "Open area" or `focus=area:<id>`; back returns)
lib `areaSummary` (areaView.ts), `areaById` (areas.ts). Back button, colour dot, area name.
Lines: "Last done: <title>, <relative>" or "Nothing done here yet"; "This month: N done, H h focus".
Sections "Tasks" (first 8 open: title + date/"No date", tap → TaskForm; "and N more"; empty "No open tasks."), "Habits" (empty "No habits."), "Goals" (name + target date; empty "No goals.").

---

## 4. Calendar tab (src/pages/Calendar.tsx `CalendarPage`)

No header add button (the calendar has its own "New" button). Side panel opens only on request.
lib: `buildEvents`, `viewRange`, `stepView`, `layoutDay`, `hourRange`, `isTimed`, `isoWeek`, `KIND_COLOR`, `labelHour`, `labelTime`, `fmtMin`,
`moveTask` (calendar.ts — moves a task/series to a date and optional minute), `parseQuickAdd` (calendar.ts); `checkIn`, `countOn` (habits.ts);
`completeTask`, `taskStatus`, `uid` (engine.ts); `withDragPush` (pushes.ts); `visibleAreas` (areas.ts); `dropBlocker` (blocking.ts).

### 4.1 Views and persisted UI state
- Views (tabs, order): "Day", "3 days", "Week", "Month", "Year", "List" (agenda). Default: Day on phones (<700 dp), Week otherwise.
  Remembered: view (`remember.cal.view`), 24h toggle (`remember.cal.full`), hidden calendars (`remember.cal.hidden`), show completed (`remember.cal.done`).
- Event kinds & colours (KIND_COLOR): task #6fd6ff, habit #8c9bff, maintenance #ffc15e, subscription #b69cff, income #6be3b0, warranty #9aa8b4,
  budget #ff6b6b, renewal #9aa8b4, goal #8c9bff, account #6be3b0, backup #9aa8b4 (a task with a category uses the category colour).
  Kind labels: Tasks, Habits, Subscriptions, Income, Servicing, Warranties, Budgets, Renewals, Goals, Accounts, Backup.
- Habits: in Week and Month, a day's habits collapse into one all-day chip "N habit(s)" (tapping opens Day view); habits with the same title as a task that day are dropped.
- Keyboard (hardware): d/x/w/m/y/a switch view, t today, ←/j and →/k step, n new event, / search.

### 4.2 Toolbar
- Prev / Next ("Previous"/"Next"), "Today" button (jumps to today and scrolls today's list into view). On phones tapping the title also goes to today ("Go to today").
- Title: Year "2026"; Month "December 2026" (phone "Dec", + year if not current); Day "Fri, 18 Dec 2026" (phone "Fri 18"); List "From <date>" (phone "18 Dec");
  Week/3 days "14–20 Dec 2026" (phone "14–20 Dec"); week view adds "W<ISO week>". While searching: "Search".
- Search: magnifier "Search events" → input placeholder "Search events" with close. Results (`SearchResults`): events from 60 days ago to 365 days ahead
  matching title/detail (habits only next occurrence), max 80: "N(+) matches from 2 months ago to a year ahead" / "No matches.", each with date + row.
- Filter popover (tablet/desktop; badge = number hidden + show-completed (+ active search when folded)): title "Show or hide" + CalFilters.
  On phones ⋯ "More calendar options": "Search events", "Show or hide" (CalFilters with the open tasks below), "Show all 24 hours".
- **CalFilters**: checkboxes for kinds Tasks, Habits, Subscriptions, Income, Servicing, Warranties; "Show completed";
  closed below, "Areas and categories": each area and category in use, one box for two of the same name. Hidden keys `kind:<k>`, `cat:<id>`, `area:<id>`.
- "New" button ("New event") → New event sheet (§4.6).
- Empty notice when no events in range: "<b>Nothing in this view.</b> Tasks with a date and time appear on the calendar. For example: Doctor appointment tomorrow 4:30pm." + button "New task" (opens New event sheet).

### 4.3 Time grid (Day, 3 days, Week on tablet+)
- Header: day buttons (weekday name, day number; today highlighted; weekends tinted) → Day view of that date.
- Gutter toggle "24h" / "Fit" (tooltips "Show all 24 hours" / "Fit the day to the screen"); default fits to `hourRange` of events.
- "All day" row: untimed events as chips; overflow "+N more" opens the whole row in place, "Show less" folds it (3 rows in Day before it folds, 2 in 3 days).
- Hour labels, now-line with time on today. Auto-scroll to the first event (or now).
- Timed event blocks: title (repeat icon in Day/3-day), time "h:mm AM – h:mm PM" when tall enough; overlapping events side by side (max 3, ~90 dp each), rest shown as "+N" on a block
  (tapping it in multi-day opens Day view, in Day a list "N at the same time").
- Gestures:
  - Tap block → Event detail (§4.7). Tap empty slot (no scroll in progress) → TaskForm preset {dueDate, dueTime = slot rounded to 30 min, durationMin 60}.
  - Drag on empty hours (mouse at once; a finger holds first, so a swipe scrolls) → picks a time in 15-min steps, shown as "New task" with its two times beside the hours; near the upper or lower end
    the hours move along. It stays on the grid: edges change the length, the middle moves it, a tap on it or "Add task" (Enter) opens TaskForm with date, time and length; X, Back, Esc or a tap beside it lets go.
  - Long-press (380 ms, vibrate 10 ms) then drag a task block → move (15-min snap); drop on all-day row → untimed. Toast "Moved to <date>, <time>" (+ " (whole series)" for repeating) / Undo;
    records a push if later (`withDragPush`); may open push offer.
  - Drag bottom edge → resize: toast "Now N min long" / Undo (task `durationMin`, or habit `durationMin`).
  - Timed habits: drag only in time grid → `habit.time`; toast "Habit moved to <time> on every day it is planned" / Undo.
  - Only open tasks and not-done habits are movable.
### 4.4 Month
- 6×7 grid with weekday headers (phones single letter). Desktop: up to 2–3 chips per cell (one-off first, then all-day, then by time; timed chips show "7a"/"6:30p"),
  "+N more" → Day view; double-click empty cell → TaskForm with that date; day number → Day view; chips draggable to another day.
- Compact (phones/touch tablets): cells show day number + up to 3 coloured dots; first tap selects the day, second opens Day view. Below the grid: selected day heading
  "<date>" (→ Day view) and its event list (AgendaRow) or "Nothing planned. Plan something" (→ TaskForm with that date).
### 4.5 Phone week, Year, List
> In the app now a phone has four views: Day, 3 days, Month, List. "Show one week" folds the month, a tap on the date opens the year.

- **Phone week**: 7-day strip (weekday, number, dots); tap selects, second tap opens Day; list for the selected day as above.
- **Year** (phones: one full-width month per row): 12 mini-months with per-day heat (count of non-habit events, 3 levels) and "N event(s)" per month; tap day/month → Day view (touch: whole month card → Day view of the 1st; auto-scroll to current month).
- **List (agenda)**: next 30 days from cursor, only days with events: day number, weekday, month; rows: "All day" or time + length ("30 min", "1 h", "1 h 30"),
  repeat icon, title, detail, "Overdue" pill. Empty "Nothing in the next 30 days." Button "Next 30 days" (moves cursor +30).
### 4.6 New event sheet ("New event") and task panel
- **QuickAddInput**: placeholder "Quick add: Gym tomorrow 7pm 1h"; hint "Try “Team call fri 10-11am”, “Pay rent 5 jan !”, “Walk every day 6:30am 30 min #health”.";
  live preview chips: title (or "Untitled"), date or "No date", time · N min, repeat ("weekdays" / "every [N] unit(s)"), category. Buttons "More options" (→ TaskForm prefilled) and "Add".
  Add → task (priority from "!" else medium; inbox when no date & no repeat; reminders = settings.taskReminders); toast "Added <title> on <date>, <time>" / Undo.
- "More options" with nothing typed: TaskForm with dueDate = Day-view date or today.
- **"Show or hide"** (phones/tablets): CalFilters, then the TaskPanel.
- **TaskPanel**: header "Tasks" (tooltip "Drag a task onto the calendar to plan it"); input "Add a task" (+) → `parseQuickAdd` → task; toast "Added for <date>" or
  "Added. Drag it onto the calendar to plan it."; groups "Overdue", "Today", "No date", "Next 7 days" (counts; first 8 each; active, non-someday tasks):
  checkbox (complete → toast "<title> done"), title + sub ("<date> · <time> · repeats"), grip; drag onto grid/day to schedule; tap → TaskForm.
  Empty "No open tasks. Add one above."
### 4.7 Event detail (modal titled with the event title)
- In the app, each date still to come of a repeating task has "Move this date" and "Skip this date" (`domain/OneDate.kt`). The task form lists the dates left out under "Not on these dates"; a tap brings one back.
- "Day types" (`ui/sheets/DayTypesSheet.kt`; from Calendar, Settings > Planning and search): kinds of days such as "College day" with a colour, busy hours, own planning hours or none, own tasks and repeating tasks
  that are left out. A tap gives the chosen date a type or makes it a usual day (Undo); the calendar shows the type first under "All day", and a tap on it opens the sheet at that date. Habits are not left out, and the types are not sent to Google Calendar.
- Task/other: when line "<date> · <Wkd> · <start> – <end>" or " · All day"; "Repeats every [N] unit(s)[ on weekdays]"; category; detail; notes;
  status pill ("Done" or Pill); "Finish the <date> one first." (when an earlier occurrence is open);
  tips "Tip: drag a block to move it, or drag its bottom edge to change the length." (+ " Moving a repeating task moves the whole series."), "This is in the past and still open."
  Footer: "Delete" (task; ask title "Delete this repeating task?" body "All its future dates are deleted too." or title "Delete this task?", ok "Delete", danger; toast "Deleted" / Undo),
  "Edit" (task → TaskForm), "Open" (non-task: habit → `go('track', habitId)`; subscription/income → `go('money')`; renewal → `go('assets', id)`; others → `go('assets')`),
  "Done" (only when the occurrence is the task's current due date; `completeTask`, toast "Marked done" / Undo).
- **HabitDetail** (timed habit): when line; "Habit · <days or Every day>"; "c of target[ today]"; pill; tips "Tip: drag the block to change its time, or its bottom edge to change the length. It changes every day the habit is planned." / "You can check this in on the day." (future).
  Footer: "Open in Track", "Undo one" (target>1 and count>0; `checkIn(h, date, -1)`), "Add one" (target>1; disabled when done) or "Done"/"Undo" (target 1). Not available for future dates.

---

## 5. Money tab (src/pages/Money.tsx `Money`)

lib: `spentIn`, `incomeIn`, `receivedIn`, `expectedIncome`, `monthlyIncome`, `monthsBack`, `periodRange`, `shiftRange`, `budgetInfo`, `budgetHint`, `paceOver`,
`suggestBudgets`, `receiveIncome` (finance.ts); `upcomingObligations`, `monthlyEquivalent`, `renewSub`, `subDue`, `subStatus`, `anchorDayOf`, `uid` (engine.ts);
`netWorth` (networth.ts); `goalInfo` (bills.ts); `peopleTotals`, `tradeStats` (ledger.ts); `unitLabel`, `relative`, `nice`, `addDays`, `addMonths` (dates.ts); `rangeLabel` (pages/rangeLabel.ts).

### 5.1 Sub-tabs (SubNav "Money sections"; order; default Overview; show caps phone 3, tablet 5, wide 7)
> In the app now nine pages: Overview, Expenses, Bills, Budgets, Income, Accounts, Savings, "Owed and shared", Trading. Inside them: Month report (Expenses), Repeating expenses and Subscriptions (Bills), Received money (Income), Net worth (Accounts), Groups (Owed and shared).

`Overview`, `Expenses`, `Accounts`, `Budgets`, `Bills`, `Subscriptions`, `Income`, `Received`, `Savings` (id goals), `Net worth`, `Report`, `Owed`, `Groups`, `Trading`.
Focus routing (`go('money', x)`): subscription id → Subscriptions + edit form; income id → Income; received id → Received + edit; budget id → Budgets; savings goal id → Savings;
person id → Owed; group id or group-expense id → Groups with that group open; trade id → Trading; account id → Accounts with it open; literal `accounts|bills|budgets|report|owed|groups|trading|goals|networth|received` → that tab.
Re-tapping Groups while a group is open closes it.

Header add button by sub-tab: Savings "New savings goal"; Owed "Add money owed"; Groups "New group" (hidden while a group is open); Trading "New trade";
Net worth "New account"; Budgets "New budget"; Income "Add income"; Received "Add received money"; Subscriptions "New subscription"; Bills "New bill" (opens SubscriptionForm);
Overview/Expenses/Report "Add expense".

Overview "Add to Money": a menu with Expense, Income, Received money, Transfer, Subscription, Account. Accounts "New account" (an open account: the same menu).

### 5.1a Accounts
- "In hand" (cash, bank and wallets), "Transfer between accounts", then "Cash and bank", "Cards and loans", "Deposits and gold" with each balance now.
- Open account: balance, "Set balance", "Transfer", "Activity" (tap an expense, received money or a transfer to edit it). Entries dated before the day the balance was set are listed apart.
- Expense, subscription and bill forms have "Paid from"; income and received money have "Into". They start with the account used last.
- Overview card "Cash and bank accounts": In hand and up to 4 accounts.

### 5.2 PeriodPicker (Overview, Expenses, Received)
Select "Period": Week | Month (default) | Quarter | Year | Custom. Non-custom: prev/next arrows and label `rangeLabel` ("December 2026", "14–20 Dec", "2026", "1 Dec – 31 Dec").
Custom: From/To DateInputs (default last 30 days).

### 5.3 Overview
> In the app now: this month (Income, Spent, Left), "Due next" (5 lines) and one row for each page. The period is chosen on Expenses, the round chart is there too.

- Empty (no income and no spend in range): TIPS `money-overview` "Nothing here yet" / "Add your salary and what you spend, and this page shows where your money goes." / "Petrol 500" / "Add expense".
- Stat cards: "Income", "Spent", "Left"/"Overspent" with "N% of income" (tone ok ≥20%, warn ≥0, over <0).
- "Cash flow, last 6 months": paired bars income/spending per month, legend "Income", "Spending"; empty "No income or spending in the last 6 months yet."
- "Where the money went": donut of the categories with their amounts and percentages (Android and computer; bars on the web); empty "No spending in this period."
- "Next 30 days": merged expected income (+) and upcoming obligations (−), first 10 by date; empty "No bills or income due in the next 30 days."
- "Beyond spending" rows (tap → sub-tab): "Net worth" (`netWorth().total`) → Net worth; "Received, not income" (+sum in range) → Received; "People owe you" (peopleTotals.owedToMe) → Owed;
  "You owe" (iOwe) → Owed; "In savings goals" (sum goalInfo.saved) → Savings; "Trading, booked" (± realized) → Trading.
- "Budgets now": first 5 budgets name, progress, "%"; empty "No budgets yet. Create one" → Budgets.

### 5.4 Expenses
PeriodPicker; stats "Spent in period", "Entries". List from `spentIn(range)` (sources: manual, service, subscription, task/bill paid, group share): icon by source, label,
category dot + date + " · your share" (group) / " · from <source>"; amount "−x". Tap: manual → ExpenseForm edit; group → open that group.
Empty TIPS `money-expenses` "No expenses in this period" / "Write down what you spend, and see it by day and by category." / "Petrol 500" / "Add expense".

### 5.5 ExpenseForm (exported; "Add expense" / "Edit expense"; from Add menu, header, QuickAdd full form, `?action=expense`)
Defaults: date today, amount 0, categoryId 'food' (or initial). Fields: "Amount" big AmountInput; (new only) MicButton "Say it, e.g. Petrol 500" + hint "Or say it, e.g. \"Petrol 500\""
(speech parsed with `parseEntry`; fills amount/date/category/note when it reads as an expense); **CatChips** (5 most used categories + "More…" menu "All categories");
budget hint (`budgetHint`): "This puts <cat> <x> over budget" (red) or "<cat> budget: <x> left, N day(s) to go"; "Date" (past); "Note" placeholder "e.g. Vegetables".
Save (disabled unless amount>0) → upsert `manualExpenses` (new at top); toast "Expense added"/"Expense saved". Delete (edit; no confirm) → toast "Expense deleted".

### 5.6 Budgets
- Empty TIPS `money-budgets` "No budgets yet" / "Set a spending limit for a week or month, for everything or one category." / "Food and groceries 3,500 a month" / "New budget", plus button "Set up from my spending".
- Else heading "Budgets" + "Set up from my spending"; cards sorted by % used desc (**BudgetCard**): ring "N% used"; name + tag "Spending too fast" (`paceOver`);
  "<Weekly|Monthly|Quarterly|Yearly|Custom dates> · <from> to <to>"; "<spent> of <limit>" (+ "(<amount> + <carried> carried over)"); "<left> left · <perDay>/day for N days" or "<x> over budget";
  "At this pace: <projected> by <end>". Tap → BudgetForm.
- **BudgetForm** ("New budget"/"Edit budget"): "Time period" segmented Weekly | Monthly (default) | Quarterly | Yearly | Custom dates; custom → "From"/"To" (default today..+29);
  "Applies to" select "All spending" + categories; "Limit" AmountInput; "Name (optional)" placeholder "e.g. Diwali shopping"; under "More details" "Warn me at" 50|60|70|80 (default)|90|95 %;
  monthly only: checkbox "Carry over unspent money to next month" (`rollover`); hint "You'll get an alert at N% and when the limit is crossed. Spending counts expenses you add, services, paid bills and subscription payments."
  Save (amount>0, custom needs start≤end) → name defaults to category name or "All spending"; toast "Budget saved". Delete (no confirm) toast "Budget deleted".
- **SuggestBudgets** ("Set up from my spending"; lib `suggestBudgets`): <1 full month: "Add expenses for a month first, then Lifora can suggest budgets."; no rows: "No category has enough spending to suggest a budget yet.";
  else hint "Based on your average over the last N full month(s). Change any amount before you create them." rows: checkbox (default on unless it already has a budget), "<name> · you spend about <avg>/month · has a budget", AmountInput.
  "Create N budget(s)" → monthly budgets; toast "N budget(s) created".

### 5.7 Subscriptions
- Stats "Per month" (sum monthly equivalents of active+trial; caption "N active"), "Per year", "Trials" (caption "running").
- List sorted by due date: name + "<amount> / <unit>", category · "Trial ends <date> (<relative>)" / "Cancelled <date>" / "Paused" / "Renews <date> (<relative>)" · paymentLabel; pill "Trial"/"Cancelled"/status.
  Actions: "Paid" (active; `renewSub`, toast "Payment recorded, next renewal moved"); ⋯ "Edit", "Mark cancelled" (danger; status cancelled + cancelledAt; toast "Marked cancelled").
- Empty TIPS `money-subscriptions` "No subscriptions yet" / "Keep streaming, mobile, broadband and gym payments in one place, with a reminder before each renewal." / "Mobile postpaid 399 a month" / "New subscription".
- **SubscriptionForm** (exported; "New subscription"/"Edit subscription"): defaults amount 0, every 1 month, nextRenewal today+1 month, status active, reminders = settings.subReminders, categoryId 'entertainment'.
  Fields: "Name" placeholder "e.g. Netflix, gym, broadband"; "Amount"; a new one has the switch "Free trial", an old one "Status" Free trial | Active | Paused | Cancelled (cancelled sets cancelledAt today);
  "Billed every" N (1–99) + days|weeks|months|years + hint "(3 months = quarterly)"; "Next renewal date"; (trial) "Trial ends" optional (also sets nextRenewal);
  "Category"; "Paid with" placeholder "e.g. HDFC card, UPI" hint "A label only, never a full card number" (strips 9+ digit runs);
  checkbox "Autopay: paid automatically by bank or card (recorded as paid on the renewal date)"; "Remind me (days before)" OffsetsInput; (edit) "Payments" history "<date> · <amount>".
  Save (name, amount≥0, date) → anchorDay from nextRenewal; toast "Subscription saved". Delete: ask title "Delete this subscription?", body "Its payment history is deleted too.", ok "Delete", danger.

### 5.8 Income
- Stats "Regular / month" (sum `monthlyIncome`), "Received this month", "Next payday" (first expected date or "—").
- List: icon by type, "<name> <amount> / <unit>", "Next <date> (<relative>)" or "One-time", " · last received <date>"; "Received" button (active with next date; `receiveIncome`; toast "<name> received"). Tap → IncomeForm.
- "Received <from> – <to>" history list "<date> · <name> · <amount>" (range = current period state).
- Empty TIPS `money-income` "No income added" / "Add your salary so Lifora can show what you save each month." / "Salary 65,000 on the 1st" / "Add income".
- **IncomeForm** (exported; "Add income"/"Edit income"): type segmented Salary | Business | Freelance | Rent | Interest | Other income (switching renames a default name);
  "Name" (default "Salary"), "Amount" placeholder "e.g. 45,000"; checkbox "Repeats (salary, rent, interest)" (default on for a fresh form, off when prefilled from quick add) →
  "Every" N (1–99) weeks|months|years "next on" DateInput "Next payment date" (default 1st of next month); (new) checkbox "Already received on" (default on) + date (past, max today) → adds a receipt.
  Non-repeating → every/unit/nextDate cleared, active false. Save (name & amount>0) toast "Income added"/"Income saved". Delete: ask "Delete this income?" / "Its history is deleted too." / "Delete" danger.
  (edit) "Received" list (24 latest).

### 5.9 Received (one-time money, not income)
PeriodPicker; stats "Received in period", "Entries", "All time"; "By kind" donut (only if >1 kind). List: kind icon, `receivedTitle` ("One-time money", "<Kind>", "From <from>", "<Kind> from <from>"), "<date> · <note>", "+amount".
Empty TIPS `money-received` "No received money yet" / "Note money you got one time, from anyone, that does not repeat. It is kept apart from your regular income." / "Dad sent me 5,000" / "Add received money".
**ReceivedForm** (exported; "Add received money"/"Edit received money"): intro "For money you got one time, from anyone, that does not repeat. It is kept apart from your regular income and does not change your savings rate."
"Amount" big; "Type (optional)" segmented One-time | Gift | Refund | Cashback | Reimbursed; "From" placeholder by kind (onetime "Anyone, e.g. Dad, a friend, a client", gift "e.g. Uncle, friends",
refund "e.g. Amazon, IRCTC", cashback "e.g. Credit card, Paytm", reimbursed "e.g. Office"); "Date" (past); "Note" placeholder "e.g. For college fees, sold old bike".
Save (amount>0) toast "Received money added"/"Saved". Delete (no confirm) toast "Received money deleted" / Undo.

### 5.10 Bills (src/pages/MoneyMore.tsx `BillsView`; lib `bills` (bills.ts), `renewSub`, `completeTask` (engine.ts))
- Stats: "Bills per month" (sum monthly), "On autopay" "N / M" + caption "<amount> a month", "Due in 7 days" (sum) + "N bill(s)", "Pay yourself" N + "need you to pay".
- Hint "Autopay bills are recorded as paid on their date."
- Rows (subscriptions + tasks with an amount): icon (card if autopay), "<name> <amount>", category · cycle text ("Daily/Weekly/Monthly/Yearly" or "Every N …") ·
  "next <date> (<relative>)" or "was due <date>" (late rows red). Tap: subscription → SubscriptionForm; task → `go('tasks', id)`.
  Switch "Autopay" (tooltip "Paid automatically by bank or card") toggles `autopay`; toast "<name> set to autopay" / "<name>: you pay it yourself".
  "Paid" (not autopay, due within 7 days or late): sub → `renewSub`; task → `completeTask(..., {cost: amount})`; toast "Payment recorded".
- Empty TIPS `money-bills` "No bills yet" / "Bills and EMIs you add as tasks or subscriptions are listed here with their due dates." / "Home loan EMI 18,500 on 5th every month" / "Add a bill" (opens SubscriptionForm).

### 5.11 Report (`ReportView`; lib `reportMonths`, `monthReport` (bills.ts))
- Month navigator "Older month"/"Newer month" + label "December 2026"; "Export" → ExcelModal preset "This month" (§12.2).
- Stats: "Income"; "Spent" + "+N% vs last month" / "No data last month"; "Saved"/"Overspent" + "N% of income"; "3-month average" + "Below average"/"Above average".
- "Spending by day" bar chart (1..days, axis 1/mid/last); empty "No spending recorded this month."
- "By category" (vs last month): paired bars current/previous, value, delta "+N%" or "new"; empty "No spending recorded this month."
- "By type": sources "Everyday spending", "Subscriptions", "Bills and tasks", "Servicing", "Your share in groups" with amount and %; "Biggest expenses" (date, label, amount);
  empty "Nothing spent this month."

### 5.12 Savings (`GoalsView`, `GoalForm`, `DepositForm`; lib `goalInfo` (bills.ts))
- Stats (if any): "Saved so far", "Still to save".
- Cards: ring %, name, "<saved> of <target>", "Reached. Well done." / "<perMonth>/month to reach it by <date>" / "At this pace: <eta>" / "Add money to see when you will get there";
  "Part of <life goal>" when linked; "Behind: at this pace you reach it on <eta>". Buttons "Add money" and ⋯ "Take out". Tap → GoalForm.
- Empty TIPS `money-savings` "No savings goals" / "Save towards something. Add money each time you put some aside and see how much to save each month." / "Ooty trip 40,000 by October" / "New savings goal".
- **GoalForm** ("New savings goal"/"Edit goal"): "Saving for" placeholder "e.g. Japan trip 2027, emergency fund, new bike"; "Target"; "By (optional)" date;
  "Kept in account" (only if a non-archived asset account exists; "Not in an account" + accounts; hint "So it is not counted twice in net worth"); (new) "Already saved (optional)" → first deposit.
  Colour auto-cycles #6fd6ff,#6be3b0,#ffc15e,#b69cff,#ff8fa3. (edit) "Money in and out" list: date, "Added"/"Taken out", ±amount, remove ("Remove this entry"); hint "Removed entries are gone once you press Save."
  Save (name & target>0) toast "Goal saved". Delete: ask title "Delete this goal?", ok "Delete", danger.
- **DepositForm** ("Add to <name>" / "Take out of <name>"): "Amount" (Enter saves), "Date" (past, max today); deposit (negative for withdrawal) unshifted; toast "Added to <name>" / "Withdrawal saved".

### 5.13 Owed (src/pages/MoneyPeople.tsx `OwedView`, `PersonForm`, `PersonDetail`, `EntryForm`, `PersonEdit`)
lib: `personBalance`, `peopleTotals`, `sortedEntries`, `settleKind`, `ENTRY_SIGN` (ledger.ts). Balance > 0 = they owe you.
- Stats "People owe you" (+ "N person/people"), "You owe" (+ count).
- Active list sorted (non-zero first, by balance): avatar initial, name, "Owes you"/"You owe" + " · was due <date>" (late, red) / " · by <date>" / " · last <date>"; amount. Tap → PersonDetail.
  "Everyone is settled up." when none active. The rest folds under "Settled N" → settled rows "Settled · last <date>".
- Empty TIPS `money-owed` "Nobody owes you yet" / "Keep track of money you lent or borrowed, and when it should come back." / "Ravi borrowed 2,000 for petrol" / button "Add money owed".
- **PersonForm** ("Add money owed"): segmented "They owe me" (default) | "I owe them"; "Person" placeholder "e.g. Ravi" (existing match hint "Already in your list (<balance text>). This adds to it.");
  quick-pick chips of up to 8 existing people; "Amount" big (Enter saves); "Given on"/"Taken on" (past, default today); "Pay back by (optional)"; "Note (optional)" placeholder "e.g. Hospital bill, hand loan".
  Save: entry kind lent/borrowed appended to an existing person (and dueDate updated) or new person unshifted; toast "<name> owes you <amt>[ more]" / "You owe <name> <amt>[ more]".
- **PersonDetail** (modal titled with name): hero "Owes you"/"You owe"/"Balance" + amount; "Was due"/"Pay back by" <date> (<relative>); note.
  Primary "Paid back in full" (b>0) / "I paid it all back" (b<0) → entry kind `settleKind(b)`, amount |b|, note "Settled in full"; toast "Settled with <name>" / Undo.
  ⋯ "More ways to record": "Got some back" (b>0 → repaid), "Paid some back" (b<0 → paid), "Gave more" (lent), "Borrowed" (borrowed) → EntryForm.
  "History": "<date>", line text (lent "You gave", repaid "Paid you back", borrowed "You borrowed", paid "You paid back") + note, ±amount; tap → EntryForm edit. Empty "No entries yet."
  Hint "+ means they owe you more, − means they owe you less (or you owe them)." Footer "Edit person", "Close".
- **EntryForm** (title = person name, or "Edit entry"): segmented "I gave them" | "They paid me back" | "They gave me" | "I paid them back"; "Amount" big; "Date" (past); "Note (optional)" placeholder "e.g. GPay";
  live "After this: <balance text>" ("<name> owes you <x>" / "You owe <name> <x>" / "All settled"). Save toast "<line> <amount>" or "Saved". Delete (edit): ask "Delete this entry?", ok "Delete", danger; toast "Entry deleted".
- **PersonEdit** ("Edit person"): "Name", "Pay back by (optional)", "Note (optional)" placeholder "e.g. Cousin, office friend"; Save toast "Saved"; Delete: ask "Delete <name>?" body "All their entries are deleted too." ok "Delete" danger; toast "<name> deleted".

### 5.14 Groups (`GroupsView`, `GroupForm`, `GroupDetail`, `GroupExpenseForm`)
lib: `groupBalances`, `settleUp`, `groupTotal`, `myGroupShare`, `memberSummary`, `memberInUse`, `expenseShares`, `parseQuickExpense`, `ME` (ledger.ts).
- List: explainer "Split costs for trips and shared homes. Settle up when you are back."; cards for open groups: name, members ("Just you" or "You, A, B"), "Spent <total>",
  "You get back <x>" / "You owe <x>" / "All square" (or "N expense(s)" for solo); tile "New group". "No open groups." The rest folds under "Finished N".
- Empty TIPS `money-groups` title "No groups yet", custom text "Going on a trip or sharing a flat? Make a group, add your friends and type each expense as it happens. Lifora works out who owes whom. A \"Just me\" group keeps your own spending for one thing together.", example "Ooty trip with 4 friends", button "New group".
- **GroupForm** ("New group"/"Edit group"): segmented "With others" | "Just me" (disabled "Others already have expenses in this group"); "Group name" placeholder "e.g. Ooty trip, flat expenses" (solo: "e.g. Wedding shopping, house repair, Goa trip");
  solo hint "A solo group keeps your own spending for one thing together, like a trip or a project. You can add people later."; "People" chips (You locked; members with expenses locked), input "Add a friend"/"Add more"
  (Enter/comma adds; comma-separated; ignores "you"/"me"), hint "Type a name and press Enter. Separate several with commas."; suggestion chips "+ <name>" from Owed people;
  "Category for your share" / "Category"; checkbox "Count my share as my spending (shows in reports and budgets)" / solo "Count these as my spending (shows in reports and budgets)" (default on);
  (edit) checkbox "Finished (moves it to the finished list)" (archived). Save "Create group"/"Save" (needs name and ≥2 members unless solo) toast "<name> created"/"Group saved".
  Delete: ask "Delete <name>?" body "All its expenses are deleted too." ok "Delete" danger; toast "Group deleted".
- **GroupDetail**: back "Groups", title (+ " · finished"), "Edit group".
  Stats (shared): "Group spent" (N people), "Your share" ("You paid <x>"), "You get back"/"You owe"/"Your balance" ("All square"/"from the others"/"to the others").
  Stats (solo): "Spent" (N expense(s)), "Biggest" (title or "Nothing yet"), "Per day" ("over N day(s)").
  Quick add (not finished): input placeholder "e.g. Dinner 1800" + "Add"; "Paid by" chips; "Split" chips "Everyone" + members; hint "Adds <title> <amt>, paid by <who>, <each> each for <everyone|names>." /
  solo "Adds <title> <amt> for today." / error "Type what it was and the amount, e.g. Petrol 2500." / default "Type what it was and how much. Amounts like 2.5k work."; link "More options" → GroupExpenseForm.
  Toast "<title> <amt> added" / Undo.
  "Settle up" (shared): transfers "<A> pay(s) <B> <amt>" with "Paid" (adds settle expense "Settled"; toast "<A> paid <B> <amt>" / Undo); empty "Everyone is square." / "Add expenses to see who owes whom.";
  "Not paying now? Move your part to Owed" → ask title "Move to Owed?", body "Your part (<A> to <B> <amt>, …) moves to the Owed list, and is marked settled here.", ok "Move" → person entries (note = group name, groupId) + settle rows "Moved to Owed"; toast "N moved to Owed".
  "Each person" table Person/Paid/Share/Balance; hint "+ gets money back, − still has to pay."
  "Expenses" (count) grouped by date: "<title>" / "<payer> paid · exact split|everyone|k of n · your part <x>" or settle "<A> paid <B>"; tap → edit. Empty "Nothing added yet. Type the first one above, like \"Train tickets 3200\"."
  "Record a payment" (shared, not finished).
- **GroupExpenseForm** ("Add to <group>" / "Record a payment" / "Edit expense" / "Edit payment"): type "Expense" | "Payment between people" (new, shared);
  "What" placeholder "e.g. Dinner, petrol, room" (expense); "Amount"; "Date" (past); "Who paid"/"Paid by" chips; settle: "Paid to" chips; expense: "Split equally" | "Exact amounts";
  equal: "Split between" chips with each share; exact: per-member AmountInput "<name>'s part" + status "Enter the total amount first." / "Parts add up to the total." / "<x> still to share out" / "<x> more than the total".
  Save toast "Expense added"/"Payment recorded"/"Saved" (default titles "Expense"/"Payment"). Delete: ask "Delete this expense?"/"Delete this payment?", ok "Delete", danger; toast "Deleted".

### 5.15 Trading (src/pages/Trading.tsx `TradingView`, `TradeForm`, `CloseForm`, `PriceForm`)
lib: `tradeStats`, `tradePnl`, `tradeReturn`, `closeTrade`, `invested`, `isOpen` (ledger.ts). Markets: Stocks, F&O, Crypto, Forex, Commodity, Mutual fund, Other.
- Empty: TIPS `money-trading` title "No trades yet", text "Keep a journal of your trades in stocks, F&O or crypto. Add the buy, then close it when you sell, to see your profit and win rate.", example "Bought 10 Infosys at 1,450", button "New trade".
- Stats: "Closed trades" (±; "N closed trade(s)"), "Open trades" ("N open · <invested> invested · N without a price"), "Win rate" ("N%"/"—"; "W won, L lost"), "Charges paid".
- Filter tabs "Open (N)" | "Closed (N)" | "All" (default Open if any open, else All). Sorted newest (entry date for open, exit for closed).
- Row: "<SYMBOL> Buy|Sell" (+ "Open" tag in All), "<qty> at <price> · now <last>" / " · out <exit>", "<market> · <date> · <strategy>"; P&L ± or invested amount + "%"/"invested";
  open rows: "Price" → PriceForm, "Close" → CloseForm. Empty filtered: "No open trades." / "No closed trades yet."
- Insights (if any closed): "Profit of closed trades by month" bars (last 12; up/down); "How you trade": "Average win", "Average loss", "Best trade", "Worst trade", "Profit factor (won ÷ lost)" ("No losses" when ∞);
  "By symbol" (top 3 + bottom 2; "N trade(s)").
- Footer hint "Prices are what you type in; Lifora does not fetch live prices. Profit is after the charges you enter."
- **TradeForm** ("New trade"/"Edit trade"): "Symbol or name" placeholder "e.g. RELIANCE, NIFTY 24500 CE, BTC" (saved upper-case); "Direction" "Buy (long)" | "Sell (short)"; market chips;
  "Quantity" placeholder "e.g. 10"; "Buy price"/"Sell price"; "Date" (past); "Charges (optional)" hint "Brokerage, taxes, fees"; checkbox "Already closed" →
  "Sell price"/"Buy back price" + "Closed on" (min entry date) else "Price now (optional)" hint "To see profit on paper. Update it any time."; preview "Profit after charges: ±x";
  "Setup (optional)" placeholder "e.g. Breakout, swing"; "Notes (optional)" placeholder "Why you took it, what you learnt". Valid: symbol, qty>0, price>0, (closed: exit>0 & date≥entry).
  Toast "<SYMBOL> added"/"Trade saved". Delete: ask "Delete this <SYMBOL> trade?", ok "Delete", danger; toast "Trade deleted".
- **CloseForm** ("Close <SYMBOL>"): "Quantity (of N)" (≤ held; warning "You hold N."), "Sell price"/"Buy back price", "Date" (≥ entry), "Exit charges (optional)";
  partial close hint "Closes part of the trade: N stays open."; preview "Profit after charges: ±x (±y%)". "Close trade" → `closeTrade` (splits into closed + remaining open); toast "<SYMBOL> closed: ±x".
- **PriceForm** ("<SYMBOL> price now"): "Price now" (Enter saves); "On paper: ±x (±y%)"; toast "Price updated".

### 5.16 Net worth (src/pages/NetWorth.tsx `NetWorthView`)
lib: `netWorth`, `monthlySeries` (24 months), `isEstimated`, `prevMonth` (networth.ts). Account kinds: Bank account, Cash, Fixed deposit, PPF / EPF, Gold, Loan, Credit card, Other.
- Empty TIPS `money-networth` "See what you own and owe" / "Add your bank balance, cash and loans. Lifora adds your savings, trades and assets, and tracks the total each month." / "Savings account 1,85,000" / "New account".
- Top card: "Net worth" total; "Owned <x> · Owed <y>"; "±<diff> since <Mon>"; line chart of monthly snapshots (labels "Mon", "Jan YY", last "Now"),
  or "Your history starts this month. Lifora saves your net worth at the start of each month."; link "Add an older figure".
- "Accounts" (own) and "Loans and cards" (owe): name, "<kind> · as of <date>", "Update?" when stale, balance, "Update" → UpdateModal; tap → AccountForm. Empty "No accounts yet."
- "From the rest of Lifora": savings ("Savings goals not kept in an account"), trading ("Open trades at the last price"), owed to you, you owe.
- "Assets": name, "Estimated" / "Value as of <date>" / "Price paid", amount; tap → AssetValueModal.
- **AccountForm** ("New account"/"Edit account"): "Name" placeholder "e.g. Salary account, home loan"; "Kind" (new loan/card defaults liability on); "Balance"/"Amount owed"; "As of" (past, max today);
  checkbox "This is money I owe". Save toast "Account saved". "Archive" (edit; toast "Account archived"). Delete: ask "Delete this account?" body "Past months in the chart are kept." ok "Delete" danger (also unlinks savings goals).
- **UpdateModal** ("Update <name>"): "Balance"/"Amount owed", "As of" → toast "Balance updated".
- **AssetValueModal** ("Value of <asset>"): "Current value" hint "Leave empty to estimate from the price you paid" → `currentValue`, `valueAsOf`; toast "Value saved".
- **OlderFigure** ("Add an older figure"): hint "What you owned minus what you owed at the end of that month, as best you remember."; "Month" (January..December, default last month), "Year" (last 10), "Net worth";
  must be before this month ("Pick a month before this one."); replacing an automatic snapshot asks title "Replace <Month> <Year>?" body "Lifora saved a figure for that month on its own." ok "Replace"; saves manual snap; toast "Figure saved".

---

## 6. Track tab (src/pages/Track.tsx `Track`)

Sub-tabs (SubNav "Track sections"; order; default Habits; show caps phone 3, tablet/wide 6): `Habits`, `Goals`, `Focus`, `Week review`, `Balance`, `Insights`.
Focus routing: `insights` → Insights; `timer` → Focus; `review` → Week review; `goals` or a life-goal id → Goals; a habit id → Habits with that habit's heatmap selected.
Header add button: Habits → "New habit" (hidden when viewing archived); Goals → "New goal" (see 6.4); other sub-tabs keep the previous/none.
lib: `checkIn`, `countOn`, `doneOn`, `heatmap`, `plannedOn`, `streak` (habits.ts); `focusToday`, `fmtClock`, `fmtDuration`, `lengthMs`, `minutesByTask`, `ROUNDS` (focus.ts);
`weekReview` (review.ts); `labelTime`, `weekStart` (calendar.ts); `HABIT_DURATION`, `toMin` (schedule.ts); `moveTask` (taskflow.ts); `completeTask` (engine.ts); `stuckTasks` (stuck.ts).

### 6.1 Habits
- Toolbar: "Today d/n" (done/planned today) or "Archived"; toggle button "Archived"/"Active" (only if any archived).
- Caption "Last 7 days, ending today".
- Habit row: check button (target 1: box with tick; target>1: ring with count) — "Mark <name> done today"/"Undo <name> today" (`checkIn(h, today)`; disabled on rest days with no count);
  name; sub: area dot · "c of target today" / "Done today" / "Not yet today" / "Rest day" · time · days ("Mon Wed …") · goal chip; streak flame with current count (tooltip "Best: N days");
  ⋯ "One less" (target>1, count>0; step −1), "Edit", "Archive"/"Restore"; week strip of last 7 days (each day toggles check-in; on phones a compact strip opening a sheet
  "Tap a day to check it in or take it back.").
- Habit stacking (app only): a row says "After <habit>" or the cue, here, on Home and in Today; stacked habits stand one after the other; the message after a tick of today ends with "Next: <habit>".
- "Habit map" card: one calendar year, "Previous year" and "Next year" (up to next year, which shows the planned days outlined), select "All habits" | each habit; the whole year in one row, or 2 to 4 rows on narrow screens; legend "Less … More", "Planned"; "N of M check-ins done" (next year "N check-ins planned"); when a habit is selected, this year also "Current streak N · best M".
- Empty: TIPS `track-habits` "Build a habit" / "Add something you want to do regularly. Tap it each day to keep your streak going." / "Gym 6am daily" / "New habit";
  archived empty "No archived habits" / "Habits you archive are kept here."
- **HabitForm** (exported; "New habit"/"Edit habit"; from header, QuickAdd full form): "Habit" placeholder "e.g. Gym, Reading 20 pages, Water"; "Which days" 7 toggles S M T W T F S (at least one; all 7 saved as undefined);
  "Time (optional)" hint "Shows it on the calendar"; "Length" (disabled until a time; max 720; placeholder 30) hint "How long it blocks on the calendar"/"Add a time first";
  "Comes after" (habit stacking, app only): "Nothing" | "Something I already do" (then "Your cue", placeholder "e.g. After waking up, After lunch") | each habit that does not come after this one; "Note" under More details; "Goal" (GoalField);
  "Area"; "Times per day" NumberInput 1–50 hint "e.g. 8 for glasses of water"; "Colour" 7 swatches (#6fd6ff #6be3b0 #ffc15e #ff8fa3 #b69cff #8fbcff #f2a0c0; default cycles).
  Save toast "Habit added"/"Habit saved" + ", shown on the calendar" when timed. Footer: Delete (ask "Delete this habit?" / "Its check-ins and streaks are deleted too." / "Delete" danger), "Archive"/"Restore", "Cancel", "Save".

### 6.2 Focus (`FocusView`; uses global timer §1.10)
(The app differs since 2.3.0: see "Not the same as the web" in ARCHITECTURE.md.)
- Card: mode label "Focus"/"Short break"/"Long break"; ring with mm:ss and task title or "No task picked" (focus) / "Stand up, stretch, drink water" (break).
- When not active: LengthPicker: −/+ 5 min ("5 minutes less"/"5 minutes more"), "<N> min", chips focus 15/25/45/60 ("1 h"), short 3/5/10, long 10/15/20/30 → `setLength`.
- Round dots (4). Buttons: "Start"/"Resume"/"Pause"; "Stop and save" (focus & active); "Skip break" (breaks); "Reset" (active).
- "Working on" select "No task (just focus)" + up to 80 active tasks by due date (+ " (<focused time>)").
- During a break with a task: "Mark “<title>” done" → `completeTask`, clears task.
- Side: stats "Focused today", "This week"; "Today's sessions" (time, title, duration, " (stopped)"); empty: no sessions ever → TIPS `track-focus` compact
  "No focus sessions yet" / "Run a timer on one task at a time. Each finished session is counted here." / "25 minutes on Ooty trip booking" / "Start a focus session";
  else "Sessions you finish (or stop early) are logged here with the real time spent."
- Expandable "Timer lengths": "Focus" (default 25), "Short break" (5), "Long break" (15) NumberInputs 1–180 "min" → settings.focusMin/shortBreakMin/longBreakMin;
  hint "A long break comes after every 4 focus sessions. The timer keeps running when you switch pages; you get an alert when it ends."

### 6.3 Week review (`ReviewView`)
- Week navigator ("Previous week"/"Next week", not beyond current) with `rangeLabel(..., 'week')`.
- Empty (nothing planned/no sessions/no spend/no habits): TIPS `track-review` "No reviews yet" / "Once a week, look back at what you finished and plan the next week." / "Sunday evening, 5 minutes" / "Add task" (opens TaskForm; the web says "Start this week review").
- Stats: "Done of planned" % + "±N vs last week" or "d of p"; "Done" d / p + "N on time · N skipped"; "Focus time" + "N session(s)"; "Habits" % + "d of p check-ins".
- "Time by category": stacked bars (solid focus, faded finished timed tasks) + hint "Solid: focus timer. Faded: scheduled tasks you finished."; empty "Finish timed tasks or use the focus timer to see your time here.";
  "Spent this week" + "±N% vs last week".
- "Missed N": "Auto-plan all" (Auto-plan with these ids, 7 days); rows title + "Was due <date>": "Tomorrow" (`moveTask(...,'review')`; toast "Moved to tomorrow"),
  "Pick date" (DateButton / phones: menu → modal "Move to a new date"; toast "Moved to <date>"), ⋯ "Someday" (toast "Moved to Someday"), "Done" (toast "Marked done"). Empty "Nothing missed. Well done."
- **Stuck** (src/pages/StuckSection.tsx; lib `stuckTasks`): "Stuck N"; rows title + label; "New date" (inline DateInput min today → `moveTask(...,'review')`, toast "Moved to <iso date>" / Undo);
  ⋯ "Keep" (`stuckOkUntil` = today+30; toast "Hidden from Stuck for 30 days" / Undo), "Someday" (toast "Moved to Someday" / Undo), "Drop" (archive; toast "Dropped" / Undo). Empty "Nothing stuck. Nice."
- "Notes for this week" textarea placeholder "What went well? What will you change next week?" with "Save" → `reviews` entry {id = week start Monday, notes} (removed when empty, with Undo). Saved notes show as text with "Edit"; then "Cancel" and "Save". Text not saved yet stays when another week or page is opened.

### 6.4 Goals (life goals; src/pages/Goals.tsx `Goals`, `GoalForm`)
Header add "New goal". lib: `goalProgress` (goals.ts), `completeTask` (engine.ts).
- Empty TIPS `track-goals` "Set a goal" / "A goal brings together the money you save, the steps to take and the habits that help." / "Japan 2027" / "New goal".
- Active goal cards (scrolls to the focused one): ring overall %, name, due text "By <date> · N day(s) left" / "today" / "N day(s) late" / "No target date".
  Bars: "Money" "<saved> of <target>" + "<perMonth> a month to go"; "Steps" "d of n done"; "Habits" "N% kept, last 30 days"; none → "Nothing linked yet. Open it to link a savings goal, tasks or habits."
  "Next steps" list with tick buttons ("Mark <title> done" → `completeTask`) and due dates. Tap header → GoalForm.
- "Done N" toggle shows finished goals.
- **Numbers** (`domain/GoalNumbers.kt`, `ui/track/GoalNumberSheets.kt`): a goal can have things that are measured, each with a unit, a start and a target (also a lower one). Added in GoalForm under "Numbers". On the card each has a bar; a tap opens its sheet: "How is it now?", day, a line of how it went, and what was written down (remove, Undo). One number for a day. Together they count as one part of the goal's percent.
- **Weekly score** (`domain/GoalWeeks.kt`, `ui/track/GoalWeeksSheet.kt`): of what was planned for the goal in a week (days of its habits, dates of its tasks), how much was done in that week; the score is the average of the weeks. Worked out from past ticks, nothing new is saved but the number of weeks. Skipped on purpose does not count, and today counts once it is done. On the card when something was planned; a tap shows each week and the choice of 4 (usual), 8 or 12 weeks.
- **GoalForm** ("New goal"/"Edit goal"): "Goal" placeholder "e.g. Japan 2027"; "Target date (optional)"; "Colour" ColorInput (default cycles 7 colours); "Area";
  "Savings goal" select "None" + unlinked savings goals + "Create a new savings goal" → "Amount to save" hint "A savings goal with this name, colour and date is created"; "Note" textarea.
  (edit) "Linked tasks" list with remove (unlinks goalId) / "No tasks linked." + "Link tasks" → Picker modal "Link tasks" (checkbox list of active tasks; "Nothing to pick."; Save sets/clears goalId);
  "Linked habits" / "No habits linked." + "Link habits" → Picker "Link habits".
  Footer: "Delete" (ask "Delete this goal?" / "Its tasks, habits and savings goal are kept, just no longer linked." / "Delete" danger), "Mark done" (if linked habits: ask title "Archive its habits too?",
  body "N linked habit(s) will move to Archived. Their streaks are kept.", ok "Archive habits", cancel "Keep habits"; sets done/doneAt; toast "Goal done. Well done."), "Reopen" (done goals), "Cancel", "Save"
  (toast "Goal added"/"Goal saved").

### 6.4b Bucket list and Top lists (new in the app, not in the web app)
Tabs on Goals: `Goals`, `Bucket list`, `Top lists`. Header add: "New goal", "Add to bucket list", "New list".
- **Bucket list**: "This year N", "Someday N" (no headings while all are for someday), "Done N" folded. Row: tick (Undo), name, goal percent, "About <cost>", first line of the note. Menu: "Make it a goal" / "Open the goal", "Plan for this year" / "Move to Someday", "Delete" (Undo).
- **WishForm** ("Add to bucket list" / "Edit bucket list item"): one wish on each line; "When" This year or Someday; More details: "Rough cost", "Note", attachments; "Done on" for a done one.
- **Top lists**: a card for each list with its items in order; cards can be moved. **TopListForm** ("New list" / "Edit list"): "Name" with ideas, "How many" Top 3, 5 or 10, one line for each place with up and down; "Delete".
- Both are in the search, the Excel export, the backup and the sample data.

### 6.5 Balance (src/pages/Balance.tsx; lib `areaBalance` (balance.ts))
> In the app now under the heading "Life balance" on Insights, not a page of its own.

Intro "How much attention each part of your life got in the last 30 days."; toggle "How the score works" → "Half of the score comes from tasks finished on time, a quarter from habits you kept, and a quarter from progress on goals. It looks at the last 30 days and only counts what you have set up for that area."
Rows (neglected first, then lowest score): colour dot, name, "Neglected" pill, score or "Nothing planned", bar, "Last activity today/yesterday/N days ago" or "No activity yet"; tap → `go('tasks','area:<id>')` (AreaPage).
Folded under "Areas with nothing yet N".

### 6.6 Insights (src/pages/Insights.tsx; lib `insights`, `compare`, `periodRange`, `prevRange` (insights.ts), `areaBalance`; `buildPdf`, `saveBlob` (exportFiles.ts))
- Period tabs "Week" (default) | "Month" | "Year"; prev/next ("Previous week" …; next disabled at current); label from lib.
- Month/Year: "Download PDF" ("Making PDF" while busy) → insights PDF; error toast "Could not make the PDF. Try again."
- Tiles with the difference from the previous period in percent of what it was, and that number ("+33%, was 60%"; "Was 0" when it was nothing; "Same as before"), also in the PDF: "Tasks done", "On time" (% or "No data"), "Postponed" (lower is good), "Habit consistency", "Goals reached", "Focus time".
- "Nothing recorded for this period yet." when quiet.
- Cards: "Time by area" bars (empty "No focus time or timed tasks in this period."); "Trend" chart tasks done + habit rate, legend "Tasks done", "Habit rate" (empty "Nothing to chart in this period.");
  "Routines" ("Repeating tasks", "Habits": "N% (d of p)"; empty "No repeating tasks or habits in this period."); "Estimates" ("You take about <b>Nx</b> your estimate (from N tasks)." when ≥5,
  else "Not enough timed tasks yet to compare estimates (N so far, 5 needed)."); "Most postponed" (title, "Nx", "Open" → TaskForm; empty "Nothing was postponed in this period.");
  "Life balance" (areas with a score, lowest first; empty "No life areas with anything planned yet.") + "Open Balance".


---

## 7. Assets tab (`src/pages/Assets.tsx` `Assets`, `src/pages/Renewals.tsx`)

Reached: More sheet → "Assets" (phone), side nav (desktop), search results, Home items (schedules/renewals), deep links `go('assets', id)`.

### 7.1 Sub-tabs
SubNav (aria "Assets sections"): **Assets** (default) | **Renewals**.
- `focus` = a renewal id → opens Renewals tab with that row highlighted (`hlId`, scrolled into view, class `hl`).
- `focus` = an asset id → opens `AssetDetail` for that asset.
- Header add button: "New asset" (Assets tab), "New renewal" (Renewals tab), "New schedule" (inside AssetDetail).

### 7.2 Asset grid (Assets tab)
Card per asset:
- Type icon: vehicle → bike, appliance → plug, electronics → laptop, property → home, machine → assets, other → box.
- Name; latest reading "<value> <unit>" (if meter).
- Worst schedule line: "<title>: <relative date>" or "<N> <unit> left"; or "No schedules".
- Pill with status (overdue / soon / ok) from `maintInfo`.
- ⋯ menu: "Log reading" (only meter assets) → ReadingModal.
- Tap card → AssetDetail.
- Empty (TIPS `assets`): title "No assets yet", text "Add your bike, car, AC or water purifier. Templates set up the usual service schedules for you.", example "Splendor bike, oil change every 3,000 km", button "New asset".
- lib: `maintInfo`, `latestReading`, `dailyUsage`, `checkReading` (engine.ts), `TEMPLATES` (store.ts).

### 7.3 AssetForm (modal "New asset" / "Edit asset")
Defaults (new): type `vehicle`, categoryId `vehicle`, meterUnit `km`.
Fields:
- (new only) "Template (optional)" — hint "Adds maintenance schedules". Options "No template" + one per template "<label>: <item titles joined>". Choosing sets type/meter unit/category (vehicle or home)/name if blank, and opens "More details".
- "Name" — text, placeholder "e.g. My Splendor bike". Required.
- "Type" — Select: Vehicle, Appliance, Electronics, Property, Machine, Other.
- "Category" — expense category select.
- Collapsible "More details":
  - "Meter (for usage-based service)" — No meter / Kilometres / Miles / Engine hours / Litres / Cycles.
  - (new + meter) "Current reading" → stored as first reading (today).
  - (new + template) "Last serviced on" — hint "Schedules count from this date" (baseline date for template schedules).
  - "Make", "Model", "Registration / serial no." (identifier).
  - "Purchase date" (date), "Purchase price" (amount).
  - "Current value" (amount) — hint "Leave empty to estimate from the price you paid"; setting it stamps `valueAsOf` = today.
  - "Warranty ends" (date) → creates/updates Renewal id `warranty-<assetId>`, kind warranty, reminders [30,7,1]; also sets `asset.warrantyUntil`.
  - Checkbox "Don't reduce value over time" (`noDepreciation`).
  - "Notes" (textarea).
- Template schedules created with reminderDays 7, reminderUnits = 10% of meterEvery; baseline = "Last serviced on" + current reading.
- Footer: Cancel / Save (disabled if name empty). Toast "Asset added" / "Asset saved". After save → `go('assets', id)` (opens detail).

Asset templates (store.ts `TEMPLATES`):
| Template | Meter | Schedules |
|---|---|---|
| Two-wheeler | km | Engine oil change 3000 km / 6 mo; General service 3000 km / 4 mo; Air filter clean / replace 6000 km / 12 mo; Chain clean and lube 600 km |
| Car | km | Periodic service (oil + filter) 10000 km / 12 mo; Tyre rotation 10000 km; AC service 12 mo; Wheel alignment 5000 km / 6 mo |
| RO water purifier | – | Filter change 6 mo; Membrane check 12 mo |
| Air conditioner | – | Filter clean 1 mo; AC service 6 mo |
| Inverter battery | – | Distilled water top-up 2 mo |
| Generator | hours | Engine oil change 250 h / 6 mo; Air filter 500 h |

### 7.4 ReadingModal ("Log reading: <asset name>")
- "Reading" (number, suffix unit; hint "Last: <value> on <date>").
- "Date" (past only, max today, default today).
- `checkReading` warning text shown inline when the value is lower than the last / implausibly high; Save button then reads "Yes, save it"; a lower value is saved with `reset: true` (meter reset).
- Toast "Reading saved".

### 7.5 ScheduleForm ("New maintenance schedule" / "Edit maintenance schedule")
Defaults: every 6 months; meterEvery 3000 if asset has a meter; baseline date today + latest reading; reminderDays 7.
- "Service name" — placeholder "e.g. Engine oil change" (required).
- Hint: "Set one or both. The service is due at whichever comes first."
- "Every" — optional number (placeholder "—") + unit days/weeks/months/years.
- "or every" — number of <meter unit> (step 500) (only meter assets).
- "Last done on" (date), "Reading then" (number, meter only).
- "Remind before" — N days (0–365).
- "Remind when this much is left" — <unit> (meter only).
- Valid when title and at least one interval. Toast "Schedule saved".
- Edit mode: Delete → ask title "Delete this schedule?", body "Its service history is deleted too.", ok "Delete" (danger), cancel default "Cancel".

### 7.6 RecordServiceModal ("Record service: <schedule title>")
Reached from AssetDetail row button "Record service" and from Home when marking a maintenance item done.
- "Date" (past, default today), "Reading" (default latest), "Cost" (amount), "Service provider" placeholder "Garage or technician" (default last used provider), "Notes".
- Effect: unshift service record into schedule history, clear `snoozedUntil`, add reading if higher than latest; cost counts as upkeep.
- Toast "Service recorded. Next due recalculated."

### 7.7 AssetDetail
- Back link "All assets".
- Header: type icon + name; subtitle "make · model · identifier" or type label.
- Facts: "Meter" "<v> <unit> (<relative date>)" or "No reading yet"; "Average use" "<x> <unit>/day"; "Bought" (date · price); "Warranty" "Ended <date>" / "Until <date>"; "Spent on upkeep" (sum of service costs + linked task costs).
- Buttons: "Log reading" (meter), "+ Task" (TaskForm with `presetAssetId`), ⋯ menu: "Edit" (AssetForm), "Delete" → ask title "Delete <name>?", body "Its schedules and service history are deleted too. Linked tasks are kept.", ok "Delete" danger → toast "Asset deleted", back to grid.
- Section "Maintenance": per schedule: title; "Every <rule> · last <date> at <reading>"; "Next: <reading> or <date> · N left / N over · est. <date>" (or " · log readings to estimate a date"); Pill; button "Record service"; tap row → ScheduleForm (edit). Empty (TIPS `asset-schedules`): "No service schedules" / "A schedule reminds you when a service is due, by kilometres or by date." / example "Splendor service every 3,000 km or 6 months" / button "New schedule".
- Section "Tasks": active tasks linked to asset; "Due <date>".
- Section "Renewals" (`AssetRenewals`): header button "+ Add renewal" (RenewalForm preset asset); empty text "No insurance, PUC or warranty added yet."; else RenewalList.
- Section "Service history": rows "date · reading · provider · notes" + cost; empty "No services recorded yet."
- Section "Readings": list "<value> <unit>" + date ("(meter reset)" suffix when reset), ⋯ "Remove".

### 7.8 Renewals tab (`Renewals`)
- Empty (TIPS `renewals`): "No renewals yet" / "Never miss insurance, PUC or a licence renewal. Lifora reminds you 30, 7 and 1 day before." / example "Bike insurance, expires 12 March" / button "New renewal".
- `RenewalList` groups (`groupRenewals`, each sorted by expiry): "Expired", "Next 30 days", "Later"; the rest folds under "Not renewing N".
- Row: kind icon; title + cost (muted); sub "<kind label> · <provider> · expires|expired <date> (<in N days | relative>)" (relative shown when <14 days; "in N days" for 14–59). Row class overdue/soon/ok/none.
- Row actions: primary "Renew" → RenewDialog; ⋯ "Edit", "Not renewing" / "Renewing again" (toggle `notRenewing`), "Delete" → ask "Delete <title>?" / "Its renewal history is deleted too." / "Delete" danger.
- Tap row → RenewalForm (edit).

Renewal kinds (`RENEWAL_KINDS`, default length): Vehicle insurance (1 yr), Health insurance (1 yr), Warranty (–), Driving licence (20 yr), RC (registration) (15 yr), PUC certificate (6 mo), Passport (10 yr), AMC (service contract) (1 yr), FASTag (–), Rental agreement (11 mo), Document (–), Other (–).

### 7.9 RenewalForm ("New renewal" / "Edit renewal")
Defaults: kind insurance, expires today, reminders [30,7,1], every 1 year, assetId preset.
- "Kind" (Select) — sets every/unit and auto title via `suggestTitle` (e.g. "Activa insurance") unless user typed one.
- "Linked asset" — "None" + assets (also re-suggests title).
- "Title" — placeholder "e.g. Activa insurance" (required).
- "Provider" placeholder "Company or office"; "Policy or document number".
- "Expires on" (date, required); "Cost" (amount).
- "Renews every" — hint "Used to suggest the next expiry. Leave empty to choose it each time."; optional number (1–99, placeholder "—") + days/weeks/months/years.
- "Remind me (days before)" — OffsetsInput, hint "0 = on the day. Several allowed, e.g. 30, 7, 1".
- "Notes"; "Attachments" (Attachments widget, target kind renewal).
- Save → toast "Renewal added" / "Renewal saved". If id `warranty-<assetId>` → also updates asset.warrantyUntil.

### 7.10 RenewDialog ("Renew: <title>")
- Text "Current expiry: <date>".
- "New expiry" (default `nextExpiry` = expires + every/unit, may be empty), "Renewed on" (past, default today), "Cost" hint "Added to your expenses" (default last cost).
- "Renew" (disabled without expiry): `renew()` pushes history {date, old expires, cost}, clears snoozedUntil/notRenewing; if cost → manual expense (category insurance for insurance/health kinds, else bills; note "Renewed: <title>"); warranty renewals update asset. Toast "Renewed till <date>".

---

## 8. Settings page (`src/pages/More.tsx` `Settings` + `src/pages/SettingsMore.tsx` + `AreaSettings` in `src/AreaBits.tsx` + `TemplateSettings` in `src/pages/Templates.tsx`)

Reached: More sheet → "Settings" (phone), side nav (desktop), `?tab=settings`, backup-reminder notification (ref kind `backup`). No sub-tabs, one long scroll; no header add button.
Building blocks: `SHead` (section heading), `SRow` (label + one-line desc left, control right; `wide` control drops below text on narrow phones), `SwitchRow` (whole row toggles a switch). Every change is written immediately to `state.settings` (no Save button).

Order of sections on the page (top → bottom):

### 8.1 Account
- Name (or email if no name); email (if name present, ellipsised).
- Status line "<status> · synced <ago>" (refreshes every 60 s). Status strings: saved "Saved", saving "Saving…", loading "Loading…", offline "Offline, changes wait on this device", error "Could not save, retrying soon". `agoText` (lib/offline.ts).
- Buttons: "Sync now" ("Syncing…" while busy; disabled while loading) → `refresh()` (re-GET /api/state + merge); "Sign out" → signOut flow (§0, warns if pending changes).

### 8.2 Notifications (`NotifySettings`)
- "Alerts on this device" — desc by push state: on "On, even when Lifora is closed"; denied "Blocked in this browser"; unsupported "Add Lifora to your Home Screen first" (iOS) / "Not supported in this browser"; else "Off".
  - Off → primary "Turn on" (disabled while busy/unsupported). If permission not yet asked: ask title "Turn on alerts for this device?", body "Lifora sends reminders, the morning brief and bill alerts, even when the app is closed." + "Next, your browser shows its own small box asking to allow notifications for this site. Choose **Allow**. This is asked only once.", ok "Continue", cancel "Not now". Then `enablePush()`; toast error text or "Notifications are on for this device".
  - On → "Send test" (offline toast "You are offline. Try again when you are back online."; `api.pushTest()` → toast "Test sent. It should arrive in a few seconds." or "Could not send. Turn notifications on first.") and "Turn off" (`disablePush()`, toast "Notifications off for this device").
  - Denied → "How to allow" → tell "Allow notifications" / "Open this site's settings in your browser (the icon beside the address), set Notifications to Allow, then come back and turn alerts on." (Android native: deep-link to app notification settings.)
- Switch "Morning brief" desc "Your day at a glance" → `briefMorning` = '07:30' / '' (default on, 07:30). When on: sub-row "Brief time" TimeInput (`briefMorning`).
- Switch "Include money" desc "Spending and upcoming bills in the morning brief" → `briefMoney` (default true).
- Switch "Evening nudge" desc "What is still left for today" → `briefEvening` = '20:30' / '' (default off). When on: "Nudge time" TimeInput.
- "Finish early" desc "Days before a deadline to aim for" → NumberInput 0–30 "days" → `bufferDays` (default 2).
- "Alert before timed tasks" desc "How early the alert comes" → NumberInput 0–240 step 5 "min" → `leadMin` (default 15).
- Own section "Quiet hours" (native only): switch "No reminders in these hours", "Quiet from" → `quietFrom` (null = 22:00, "" = off), "Quiet until" → `quietTo` (null = 07:00), switch "Except tasks with a time" (on by default; off → `quietTimed` true).

### 8.3 Planning (`PlanSettings`)
- "Day starts" TimeInput → `workStart` (default 09:00).
- "Day ends" TimeInput → `workEnd` (default 21:00).
- "Break between tasks" desc "Free time Auto-plan leaves after each task" → 0–120 step 5 "min" → `gapMin` (default 10).
- "Planning days" desc "Days Auto-plan may fill" → 7 toggle buttons Sun..Mon..Sat (aria group "Planning days"); at least one must stay on; all 7 stored as `workDays = undefined`.
- Switch "Use my real task lengths" desc "Auto-plan stretches estimates by how long tasks really take" + second line `ratioLine(state)` (lib/estimates.ts, e.g. ratio of actual/estimate) → `estimatePad`.

### 8.4 Money and reminders
- (Android since 3.1.0: a page of its own with every currency and how amounts look, see docs/ARCHITECTURE.md "Currency".) "Currency" desc "Used for every amount" → Select INR, USD, EUR, GBP, AED, SGD, AUD, CAD, LKR, MYR → `currency` (default INR; the apps start with the currency of the person's country).
- (Apps only, since test version 3.15.2.) Other currencies in Money: the sign in the amount box opens the list (expense, income, received, bill, subscription, repeating expense, group expense, account balance); the line under it says the amount in the main currency, with "Correct". Lists show both amounts. Accounts in another currency, transfers with "Amount sent" and "Amount received". Another main currency: "Convert amounts", "Keep the numbers", "Cancel". See docs/ARCHITECTURE.md "Amounts in other currencies".
- "Task reminders" desc "Days before the due date, e.g. 1 or 3, 1" → OffsetsInput → `taskReminders`.
- "Bill reminders" desc "Days before a subscription renews, e.g. 7, 1" → OffsetsInput → `subReminders`.

### 8.5 Life areas (`AreaSettings`)
- Per area row: ColorInput ("<name> colour"), inline name text field (aria "Area name"; blank on blur → "New area"), pill "Hidden" if hidden, ⋯ menu: "Hide"/"Show" (toggle `hidden`), "Delete" → ask "Delete <name>?" / "Tasks, habits, goals and plans in it stay, but lose this area." / "Delete" danger → `deleteArea` (lib/areas.ts), toast "Area deleted".
- Button "+ Add area" → push {name "New area", color #4c78a8}.

### 8.6 Categories
- Chips: ColorInput ("<name> colour"), name, × "Remove <name>" (no confirm; removes from `categories`).
- Add row: text input placeholder "New category" + "Add" (disabled if blank) → push {name, color #4c78a8}.

### 8.7 Templates (`TemplateSettings`, see §3.9)

### 8.8 Google Calendar (`GoogleSettings`, full flow in §13.4)

### 8.8a Lock and hidden (`LockSettings`, not in the web app)
- "Lock Lifora": opens with fingerprint, face or the phone's screen lock; on a computer with a PIN, Windows Hello or Touch ID. "Lock after" chooses when. Turning it on and off asks too.
- Computer: "Set a PIN" / "Change the PIN" (4 to 12 digits, waits after 5 wrong tries); "Forgot PIN?" on the lock page signs out, or erases this computer when there is no Google Drive.
- "Hide" in the menu of every task and habit, with Undo. "Show them" (asks first) lists what is hidden; "Show again" brings it back.
- An eye ("Hidden" on a computer) at the top of Tasks and of Habits, only while something there is hidden: asks first, then "Hidden tasks" / "Hidden habits" with Back.

### 8.8b AI assistants (`AssistantSettings`, computer app only, not in the web app)
- Until one is connected: what it is good for, and the assistants to choose from. Then also the switch "Let AI assistants use Lifora" (off stops all at once) and what they did.
- Connect / Remove for Claude, ChatGPT, Gemini (through Google Antigravity) and Grok (Grok Bot). Claude is closed and opened again by Lifora after a question; for the others a box says the last step, and changes to "connected" by itself. An app that is not on the computer gets a "Get" button.
- What assistants may use: "Tasks and habits" (on; also calendar, goals, bucket list and top lists), "Delete" (off, only there with the first one on), "Add money entries" (off; also writing rough costs on the bucket list), "Read money" (off; also seeing those).
- More than 3 deletes in an hour ask first: "Let Claude delete 6 items?" with their names, "Delete 6 items" / "Keep them".
- "Deleted by assistants", only while there is something: "Put back" on each, "Put all back" on each delete of several, "Delete these for good" (asks). On a phone it stands in Backup and export.
- What they did: every look and change of 30 days, Undo on each change, "Rewind" on a delete of more than 3 (asks; takes back what assistants did after it too), "Undo all from today". More than 10 changes in a minute ask first.

### 8.9 App (`AppSettings`)
- "Quick guide" desc "A short tour of Lifora" → "Show guide" (sets guideDone=false, guideStep=0, fires `lifora:guide` → §10).
- Install row: label "Installed on this device" / "Install Lifora"; desc installed "Works offline"; iOS "In Safari, tap Share, then Add to Home Screen"; canInstall "Opens full screen and works offline"; else "In your browser menu, choose Install app or Add to Home Screen". Button "Install" (only when canInstall) → ask "Install Lifora on this device?" / "It opens in its own window, works offline and gets a home screen icon. Next, your browser shows its own small box to confirm. Choose **Install**." / ok "Continue" / cancel "Not now" → `install()`. (Native app: row not needed; always "installed".)
- "Voice language" desc "For adding things with the mic. Tamil is saved as a plain task." → Select "English (India)" en-IN / "Tamil" ta-IN → `voiceLang` (default en-IN).

### 8.10 Extras
- Switch "Estimate asset values" desc "Lower values as assets get older" → `netWorthDepreciation` (default true).
- Switch "Life area nudges" desc "A reminder when an area has been quiet for a while" → `areaNudge` (default true).
- Switch "Monthly review" desc "A look back at last month, sent on the 1st" → `monthReport` (default true).

### 8.11 Backup (see §12)
- Text "Your data is saved in your account. You can also keep a copy (last one: <date>). Only the backup file can be restored."
- Buttons: primary "Download backup", "Download Excel" (§12.2), "Download PDF" (§12.3), "Restore from file" (§12.1).
- "Backup reminder" desc "How often to remind you to download a copy" → Select "Every 2 weeks" 14 / "Monthly" 30 (default) / "Every 3 months" 90 / "Never" 0 → `backupEvery`.
- "Erase all data" desc "Removes everything on every device. This cannot be undone." → danger "Erase" → ask "Erase all data?" / "Everything in your account is erased, on every device. This cannot be undone. Download a backup first if you may need it." / ok "Erase everything" danger → `replace(emptyState())`, toast "All data erased".
- Footer: "Lifora · signed in as <email> · <today>".

---

## 9. Notifications page (`src/pages/More.tsx` `NotificationsPage` / `Notifications`)

Reached: header bell (badge = unread visible count), `?tab=notifications`, legacy `tab=more`. Not in the tab bar (TABS entry `notifications`, nav:false).
- Toolbar (only if unread > 0): "<N> unread" + "Mark all read" (sets read=true on all).
- List = `visibleNotifications(state.notifications, now)` (hides snoozed until time passes), sorted unread first then newest; max 60 shown.
- Groups: "New" (unread) and "Earlier" (read).
- Row: unread dot (+ sr "Unread: "), title; sub = body + " · <relative date>" if not created today.
- Tap row → mark read and navigate by `ref.kind`: backup → settings; task → tasks(focus id); subscription/income/budget → money(focus id); maintenance → assets(focus = schedule's assetId); everything else (renewal, warranty, asset…) → assets(focus id).
- ⋯ "More for <title>": "Snooze 1 hour", "Snooze until tomorrow" (24 h; sets snoozedUntil, read=false), "Mark read" (hidden if read).
- Empty (TIPS `notifications`): "No notifications" / "Reminders, bill alerts and your morning brief are kept here." / example "Bike insurance expires in 7 days" (no button).
- Notifications are generated client-side by `generateNotifications` (lib/engine.ts) every engine tick (§0.3) and server-side as push.

---

## 10. First-run guide and sample data (`src/Guide.tsx`, `src/lib/guide.ts`, `src/lib/sample.ts`)
> In the app now pages of the first start: "Choose your features" (six, Money is one of them), "What do you need in Money?" (six and the currency), the look, and what was picked with "Open Lifora" or "Try with sample data". Settings > What you use has the same list. Reminders are asked for when the first thing with a date is there. There is no "Quick guide" row in Settings any more. See ARCHITECTURE.md, "The first start".


Shown (full-screen sheet, aria "Quick guide") when `shouldShowGuide(state)`: not `guideDone`, and (`guideStep ≥ 1` or (empty account and not `onboarded`)). Empty account = no tasks, assets, subscriptions, incomes (in the app: nothing added of any kind). Also opened by Settings "Show guide" (event `lifora:guide`). Current step persisted in `settings.guideStep` (0–3). Back button steps back through the guide.
Top: 4 progress dots (aria "Step n of 4"), link "Skip" → guideDone=true, close.
Bottom nav: "Back" (step>0); "Next" (steps 1–2); "Done" (step 3 → guideDone=true).

- **Step 0** "Welcome to Lifora" / "Tasks, bills, habits, money and renewals in one place. Lifora reminds you before things are due."
  - "Try with sample data" (only when account is empty) → `replace(sampleState())` with guideDone=false, guideStep=1. **This is the only sample-data entry point.** The app also has Settings > Backup and export > "Remove sample data".
  - "Start fresh" → step 1.
- **Step 1** "What do you want to keep track of?" / "Pick any. Nothing is hidden, you can use everything later." Checkbox cards (toggle ids in `settings.areas`, used by Home to order shelves via `areaPicked`):
  Tasks and bills — "Rent, EMI, chores, reminders"; Money — "Spending, salary, budgets, savings"; Habits — "Gym, reading, water, walks"; Assets — "Bike service, insurance, PUC"; Goals — "Ooty trip, emergency fund".
- **Step 2** "Add your first thing" / "Type it in plain words and press Enter. Try: Pay rent 15k on 5th every month, or Gym 6am daily" + compact QuickAdd (§1.6) + link "Skip this". Auto-advances to step 3 once the item count grows.
- **Step 3** "Get reminders" / "Lifora can nudge you on this device before a bill, renewal or task is due, even when the app is closed."
  - push on: "Reminders are on for this device."; supported: "Turn on reminders" (same ask as §8.2; disabled if denied); unsupported: iOS "On iPhone: tap Share, then Add to Home Screen, open Lifora from there, and turn reminders on in Settings." else "This browser cannot send reminders."; denied extra line "Blocked in the browser. Allow notifications for this site in the browser settings."
  - Android only: "Install Lifora on your home screen, then long-press its icon for quick actions like Add expense." + "Installed on this device." or "Install" (same ask as §8.9). Native app: replace with POST_NOTIFICATIONS permission request; skip install block.

Sample data (`sampleState()`): a deterministic believable person — onboarded=true, brief 07:00/21:00, work 09:00–18:00 Mon–Sat; assets (bike, RO, AC, car with schedules/readings), tasks with completion history, habits with streaks, focus sessions, expenses, incomes, subscriptions, plans, goals, etc. Items carry `sample: true` (never sent to Google Calendar). No "remove sample data" button exists; "Erase all data" (§8.11) clears it.

---

## 11. Settings keys (`Settings` in lib/types.ts) — where each is edited

| Key | Default | Edited in |
|---|---|---|
| currency | 'INR' | Settings › Money and reminders › Currency |
| taskReminders | [0] | Settings › Task reminders |
| subReminders | [7, 1] | Settings › Bill reminders |
| dismissedWarranty | [] | legacy; migrated to renewals `notRenewing` in normalize (state.ts) |
| myName | – (the Google account's name) | Settings › the name on top (not in the web app) |
| onboarded | false | set true by sampleState; read by guide |
| lastBackup | – | set by "Download backup" |
| lastExport | – | set by backup / Excel / PDF downloads; drives backup reminder notification |
| backupEvery | 30 | Settings › Backup reminder |
| defaultDurationMin | 60 | not editable in UI (used by schedule/insights/review) |
| timezone | device | auto-set on app start (App.tsx) |
| briefMorning | '07:30' ('' = off) | Settings › Morning brief / Brief time |
| briefEvening | '' (off) | Settings › Evening nudge / Nudge time |
| briefMoney | true | Settings › Include money |
| leadMin | 15 | Settings › Alert before timed tasks |
| bufferDays | 2 | Settings › Finish early |
| workStart / workEnd | '09:00' / '21:00' | Settings › Planning |
| workDays | all (undefined) | Settings › Planning days |
| gapMin | 10 | Settings › Break between tasks |
| estimatePad | false | Settings › Use my real task lengths |
| focusMin / shortBreakMin / longBreakMin | 25 / 5 / 15 | Track › Focus timer length steppers (Track.tsx) and focusTimer.tsx |
| guideDone / guideStep | – / 0 | Guide (§10); Settings › Show guide |
| areas | [] | Guide step 1 |
| voiceLang | 'en-IN' | Settings › Voice language |
| netWorthDepreciation | true | Settings › Estimate asset values |
| areaNudge | true | Settings › Life area nudges |
| monthReport | true | Settings › Monthly review |
| areasMapped | – | internal migration flag (lib/areas.ts) |
| hiddenStarters | [] | Templates: deleting a starter template (Templates.tsx) |

Other per-device (not synced) values: `localStorage` "remember.micExplained" (mic explained once), local cache of state per user (lib/store.ts), outbox IndexedDB "remember-outbox"/"files", PushOffer dismissal (§1.9), back-trail.

---

## 12. Backup, export and import

### 12.1 JSON backup / restore (Settings › Backup)
- "Download backup": file `lifora-backup-<YYYY-MM-DD>.json` = full State JSON (pretty-printed). Sets lastBackup & lastExport = today. (Native: SAF CreateDocument / share sheet.)
- "Restore from file": picker accepts application/json → `validateImport(JSON.parse(text))` (lib/store.ts). Invalid → tell "This file cannot be restored" + error message. Valid → ask "Restore this backup?" / "All current data in your account is replaced with the data in the file." / ok "Replace my data" danger → `replace(s)`, toast "Backup restored".

### 12.2 ExcelModal ("Download Excel"; from Settings, Money Expenses "Export" preset "This month")
- Text "Money sheets use the dates you choose. Other sheets always include everything."
- Chips (aria "Dates to include"): All time (default) | This month | Last 3 months | This year | Custom. Custom shows "From" (default today−30) / "To" (default today); invalid if missing or from > to.
- Footer Cancel / "Download" ("Making the file…" + spinner). `downloadExcel(state, range)` (lib/exportFiles.ts, built from lib/exportData.ts) → toast "Excel file made", lastExport=today. Error → tell "Could not make the Excel file" / message or "Please try again."

### 12.3 PdfModal ("Download PDF report"; from Settings, Tasks ⋯ Export preset "Task list", Net worth)
- Chips (aria "Report type"): Month report (default) | Task list | Net worth.
- Month report: "Month" Select (January…December, default current), "Year" Select (current year and 7 previous).
- Footer Cancel / "Download". `downloadPdf(state, kind, { month })` → toast "PDF made", lastExport=today. Error → tell "Could not make the PDF".

### 12.4 Other imports
- Plan CSV import (§3.8, `planImport.ts`), "Try the sample DSA plan".

---

## 13. Device features

### 13.1 Push notifications (lib/device.ts)
- `pushState()` → 'unsupported' | 'denied' | 'on' | 'off'.
- `enablePush()`: request permission (error strings: "This browser cannot receive notifications. On iPhone, first add Lifora to the Home Screen." / "Notifications are blocked. Allow them for this site in the browser settings." / "Could not start the background service."), GET /api/push/key (VAPID publicKey), subscribe, POST /api/push/subscribe {subscription}.
- `disablePush()`: POST /api/push/unsubscribe {endpoint}, unsubscribe.
- `notify(title, body, tag, url='/')`: local system notification via service worker (icon /icon-192.png, data.url used on tap to open deep link). Used by the in-app engine when push is off (max 3 per tick).
- Push payloads open URLs with `?tab=&focus=` (§0.4). Server sends reminders, morning brief, evening nudge, bill alerts, monthly report, respecting quiet hours 22:00–07:00 in `settings.timezone`.
- Native: replace Web Push with FCM (new subscribe endpoint needed) or local AlarmManager/WorkManager scheduling; keep "Send test".
- Entry points: Settings §8.2, Guide step 3, PushOffer card (§1.9).

### 13.2 Install / service worker
- `registerSW('/sw.js')`: offline app shell + push; on new version takes over → reloads when no dialog open; checks for update when app returns to foreground.
- Install prompt (`canInstall`, `install`, `onInstallChange`, `isInstalled`, `isIOS`, `isAndroid`). Not needed natively. Home-screen shortcuts → `?action=` (§0.4) → map to Android app shortcuts (Add task, Add expense, Add income, New asset, New subscription, Quick add, Quick add with voice).
- Installed app back-button "Press back again to close Lifora" (§0.3).

### 13.3 Voice entry (`src/MicButton.tsx`, `src/voice.tsx`, `src/lib/voice.ts`)
> The web's way. Since 3.3.0 the app has its own voice sheet: see "Adding by voice" in ARCHITECTURE.md.
- Mic button (aria "Speak" / "Stop listening"), hidden while offline. Used in QuickAdd (§1.6), Search, Add menu (`&voice=1` autostart).
- First use ever: ask "Use the microphone?" / "Your phone will ask to use the microphone. Lifora turns your words into text; on Chrome the browser's speech service (Google) does this." / ok "Continue" / cancel "Not now" (remembered in localStorage "remember.micExplained").
- Not supported → hint "Use the mic key on your keyboard to speak" and focus the text box.
- While listening: "Listening… Stop" (role status); words stream into the box (`onText`, interim results).
- Stops by itself: 2 s silence after speech, 6 s if nothing heard at start, 20 s max (`SILENCE_MS`, `START_MS`, `MAX_MS`, `checkStop`).
- Problems (`errorKind`): quiet → hint "Didn't catch that, try again"; denied → tell "Microphone is blocked" / "To use your voice, allow the microphone for this site: open the site settings in your browser (the lock or tune icon next to the address), set Microphone to Allow, then try again."; other → "Voice entry did not work. You can type instead."
- Language = `settings.voiceLang` (en-IN default, ta-IN Tamil: Tamil text is saved as a plain task, not parsed).
- Native: Android SpeechRecognizer with RECORD_AUDIO permission, same timeouts and texts.

### 13.4 Google Calendar (Settings › Google Calendar, `GoogleSettings`; auto-sync in App.tsx)
State from `api.googleStatus()` (`GoogleStatus`: configured, connected, email, lastSync, lastError, mode review|on|paused, needsReconnect, calendar, hasCalendar, last {id, at, summary{pulled,pushed,removed}, undone}). Loaded on app start and when Settings opens.
Card states:
- Loading: "Google Calendar" / "Checking…".
- Not configured: "Not available yet" / "Google Calendar is not set up for this website".
- Not connected: "Not connected" / "See Google events here and your timed tasks there" + "Connect" → ask "Connect Google Calendar" / "You are taken to Google's own sign-in page. Pick your account and allow Lifora to use its own calendar. Then Google sends you back here." + "Nothing is synced until you check the list and start it yourself." / ok "Go to Google" → navigate to `/api/google/connect` (server OAuth; returns to app with `?google=connected|cancelled|failed|not-configured`, toasts in §0.4). Native: open Custom Tab, return via app link.
- Connected: row "Connected as <email>" with desc = status text + " Timed tasks go to a “<calendar or Lifora>” calendar in Google." Status text: lastError (shown as warning) / review "Waiting for you to check what will sync." / paused "Paused. Nothing is synced until you start it again." / "Last synced <d MMM, h:mm>." / "Not synced yet."
  - needsReconnect: row "One more permission needed" / "Connect again to use a separate calendar" + link button "Connect again" (/api/google/connect).
  - Buttons: mode on → "Sync now" ("Working…") and "Pause"; mode review/paused → primary "Check and start sync" (review) / "Check and resume" (paused) (disabled if needsReconnect) → PreviewDialog. Always: "Undo last sync" (if last && !last.undone), "Remove from Google" → RemoveDialog, "Disconnect".
  - Line under buttons (if last && !undone): "Last sync with changes, <when>: <pushed> sent, <removed> removed in Google, <pulled> changed in Lifora."
- Actions (all show result as toast; errors toast message; status reloaded after):
  - Sync now → POST /api/google/sync → refresh state if changed → toast `paused` text or "Synced: <pulled> from Google, <pushed> sent, <removed> removed".
  - Pause → POST /api/google/pause → "Google sync paused".
  - Undo → ask "Undo the last sync?" / "Its changes are taken back in Google and in Lifora, and sync is paused so you can check things." / ok "Undo sync" → POST /api/google/undo → "Undone: <n change(s)> in Google, <n task(s)> in Lifora. Sync is paused."
  - Disconnect → ask "Disconnect Google Calendar?" / "Events already in Google stay there. To delete them, use Remove from Google first." / ok "Disconnect" danger → POST /api/google/disconnect → toast "Google Calendar disconnected".
- **PreviewDialog** "Check before syncing": loads POST /api/google/preview; while loading "Working out what would change. Nothing is changed yet…"; error shown as warning.
  - needsReconnect warning "Connect Google Calendar again first, so Lifora can use its own separate calendar."
  - Section "To Google, in a separate calendar named “<calendar>”" + "Your main calendar is not written to. To get rid of everything later, use Remove from Google, or delete the “<calendar>” calendar in Google." + bold "<N new event(s)>", ", N change(s)", ", N removal(s)", ", N event(s) moved out of your main calendar" + title list (max 8, then "and N more").
  - Section "Into Lifora, from your main Google calendar": "<N event(s)> copied as tasks", ", N update(s)" + title list.
  - Footer note "Sample data is never sent. Only tasks with a time are sent. " + ("Right now nothing needs to change." | "If something looks wrong, press Not now and fix it in Lifora first.").
  - Buttons "Not now" / "Start sync" ("Starting…") → POST /api/google/start {allow: toGoogle.create} → refresh if changed → toast `paused` or "Sync started: <pushed> sent to Google, <pulled> copied into Lifora".
- **RemoveDialog** "Remove from Google Calendar": "This deletes every event Lifora added to your Google Calendar: the separate “Lifora” calendar, and anything it put in your main calendar before. Your own Google events are not touched." + "Sync stops afterwards. Your tasks stay in Lifora, and you can start syncing again any time." + checkbox (only if tasks with source 'google' exist) "Also remove the <N event(s)> copied from Google into Lifora". Buttons "Cancel" / danger "Remove" ("Removing…") → POST /api/google/remove {tasks} → toast "Removed <N event(s)> from Google[ and <N copied task(s)> from Lifora]. Sync is stopped."
- Auto-sync (App.tsx): only when connected and mode 'on'. Runs on start, every 5 min while visible, on `online`, and 6 s after tasks change once state is saved. Offline errors ignored; HTTP 423 (paused/review on server) → reload status; other errors stored as lastError (shown in Settings). Google events appear as tasks with `source: 'google'`.

### 13.5 Attachments (`Attachments` in `src/pages/TaskExtras.tsx`, `src/lib/outbox.ts`)
Used in TaskForm (target task) and RenewalForm (target renewal).
- List rows: icon (file for images, clip otherwise); uploaded → link to `/api/attachments?id=<id>` (opens new tab) + size; pending → name + "Waiting to upload"; × "Remove <name>".
- Button "Attach file or photo" ("Uploading…" while busy); picker multiple, accept image/*, PDF, .doc, .docx, .xls, .xlsx, .csv, .txt; hint "Bills, receipts, warranty cards. Up to 3 MB each."
- Max 5 files per pick; >3 MB → toast "<name> is over 3 MB". Read as base64 → online: POST /api/attachments {name,type,data} → Attachment; offline or network failure (status 0) → queue in IndexedDB outbox and add pending attachment; other errors toast message or "Could not upload <name>".
- Remove → ask "Remove <name>?" / pending: "The file is removed from this phone before it is uploaded." else "The file is deleted from your account." / ok "Remove" danger → remove queued or DELETE /api/attachments?id=.
- Drain on start and on reconnect (§0.3): upload, replace pending with real attachment; 4xx failures drop with toast "<name> could not be uploaded: <why>"; 0/401/5xx stop and retry later. Queue cleared on sign-out (Root.tsx `clearQueued`).
- Native: document picker; files copied to the app's own storage (`data/Outbox.kt`), drained from `ui/shell/ShellHooks.kt` at start and when the connection returns (ConnectivityManager, `data/NetWatch.kt`), not WorkManager. Done.
- Deep links and shortcuts: `domain/Launch.kt`, `LaunchInbox.kt`, `res/xml/shortcuts.xml`, extra `lifora.open`.

---

## 14. Empty-state tips (`src/tips.ts` `TIPS`; rendered by `Empty` with "For example: <example>")

| Key | Title | Text | Example | Button |
|---|---|---|---|---|
| home-today | Nothing due today | Things due today show up here. Add a task or a bill and Lifora reminds you. | Pay electricity bill on the 10th | New task |
| calendar | Nothing in this view | Tasks with a date and time appear on the calendar. | Doctor appointment tomorrow 4:30pm | New task |
| tasks-active | No tasks yet | Keep chores, bills and calls in one list, and get reminded before they are due. | Pay rent 15k on 5th every month | New task |
| tasks-inbox | Inbox is clear | Nothing to sort. Quick add without a date lands here. | Call the plumber | – |
| tasks-done | Nothing done yet | Tasks you finish are kept here, so you can look back or bring one back. | Finish a task and it moves here | New task |
| tasks-archived | Nothing archived | Tasks you archive land here. | – | – |
| tasks-plans | No plans yet | A plan is a schedule of many tasks, like a study or training plan. Ask ChatGPT or Claude for a CSV, then import it. | A 30-day DSA practice plan | Import schedule |
| track-habits | Build a habit | Add something you want to do regularly. Tap it each day to keep your streak going. | Gym 6am daily | New habit |
| track-focus | No focus sessions yet | Run a timer on one task at a time. Each finished session is counted here. | 25 minutes on Ooty trip booking | Start a focus session |
| track-review | No reviews yet | Once a week, look back at what you finished and plan the next week. | Sunday evening, 5 minutes | Add task |
| track-goals | Set a goal | A goal brings together the money you save, the steps to take and the habits that help. | Japan 2027 | New goal |
| assets | No assets yet | Add your bike, car, AC or water purifier. Templates set up the usual service schedules for you. | Splendor bike, oil change every 3,000 km | New asset |
| asset-schedules | No service schedules | A schedule reminds you when a service is due, by kilometres or by date. | Splendor service every 3,000 km or 6 months | New schedule |
| renewals | No renewals yet | Never miss insurance, PUC or a licence renewal. Lifora reminds you 30, 7 and 1 day before. | Bike insurance, expires 12 March | New renewal |
| money-overview | Nothing here yet | Add your salary and what you spend, and this page shows where your money goes. | Petrol 500 | Add expense |
| money-report | No spending to report | The report shows spending by category once you add a few expenses. | Groceries 2400 | Add expense |
| money-bills | No bills yet | Bills and EMIs you add as tasks or subscriptions are listed here with their due dates. | Home loan EMI 18,500 on 5th every month | Add a bill |
| money-budgets | No budgets yet | Set a spending limit for a week or month, for everything or one category. | Food and groceries 3,500 a month | New budget |
| money-savings | No savings goals | Save towards something. Add money each time you put some aside and see how much to save each month. | Ooty trip 40,000 by October | New savings goal |
| money-owed | Nobody owes you yet | Keep track of money you lent or borrowed, and when it should come back. | Ravi borrowed 2,000 for petrol | Add money owed |
| money-groups | No groups yet | Split trip or flat expenses with friends and see who owes whom. | Ooty trip with 4 friends | New group |
| money-trading | No trades yet | Note your buys and sells to see profit and loss in one place. | Bought 10 Infosys at 1,450 | New trade |
| money-income | No income added | Add your salary so Lifora can show what you save each month. | Salary 65,000 on the 1st | Add income |
| money-received | No received money yet | Note money you got one time, from anyone, that does not repeat. It is kept apart from your regular income. | Dad sent me 5,000 | Add received money |
| money-expenses | No expenses in this period | Write down what you spend, and see it by day and by category. | Petrol 500 | Add expense |
| money-subscriptions | No subscriptions yet | Keep streaming, mobile, broadband and gym payments in one place, with a reminder before each renewal. | Mobile postpaid 399 a month | New subscription |
| money-networth | See what you own and owe | Add your bank balance, cash and loans. Lifora adds your savings, trades and assets, and tracks the total each month. | Savings account 1,85,000 | New account |
| notifications | No notifications | Reminders, bill alerts and your morning brief are kept here. | Bike insurance expires in 7 days | – |
| search | Nothing found | Try a shorter word, or type a sentence like 'Petrol 500' to add it. | Petrol 500 | – |

---

## 15. Lib modules (`src/lib/*.ts`, non-test) — one line each + exports

Most modules are pure TypeScript and should be ported 1:1 to a Kotlin `domain` package (they carry the business rules). Browser-only modules are marked (browser).

- **areaView.ts** — everything one life area holds, for the Area page. `areaSummary`
- **areas.ts** — life areas (separate from money categories), defaults and category→area migration. `DEFAULT_AREAS, CATEGORY_TO_AREA, mapCategoriesToAreas, visibleAreas, areaById, deleteArea, matchArea`
- **autoschedule.ts** — Auto-plan: places untimed tasks into free slots, most important first. `defaultAutoOptions, autoCandidates, autoSchedule, applyProposals`
- **back.ts** (browser) — phone back button / history layering. `addBackStep, canGoBack, goBack, useBackStep, installed, startBackButton`
- **balance.ts** — life balance: attention per area, neglected area. `NEGLECT_DAYS, scoreOf, areaBalance, balanceHistory, nudgeArea`
- **bills.ts** — bills & subscriptions with autopay, monthly spending report, savings goals. `bills, processAutopay, monthReport, reportMonths, goalInfo`
- **blocking.ts** — task dependencies ("Starts after"). `wouldCycle, addBlocker, removeBlocker, unlockedBy, dependents, dropBlocker, unlockMessage, notifyUnlocked, notifyDone, blockerLine`
- **brief.ts** — morning brief and evening nudge (same text server-side for push). `dailyBrief, nudgeText, briefText, daysLate`
- **buffer.ts** — aim date vs real deadline ("Finish early"). `DEFAULT_BUFFER, bufferOf, aimDate, bufferState`
- **calendar.ts** — calendar model: events from tasks/subs/income/maintenance/warranties/habits, day layout, view ranges, quick-add parse, move. `KIND_COLOR, isTimed, weekStart, monthStart, isoWeek, viewRange, stepView, buildEvents, layoutDay, hourRange, DAY_WORD, parseQuickAdd, moveTask, fmtMin, labelHour, labelTime`
- **critical.ts** — rule-based "critical" score for active tasks. `CRITICAL_MIN, scoreTask, criticalTasks`
- **dates.ts** — local 'YYYY-MM-DD' date helpers. `fmt, parse, today, daysInMonth, addDays, addMonths, addInterval, diffDays, minDate, nice, relative, monthKey, unitLabel`
- **device.ts** (browser) — service worker, push subscription, install prompt, system notifications. `swSupported, pushSupported, registerSW, pushState, enablePush, disablePush, notify, canInstall, onInstallChange, isInstalled, install, isIOS, isAndroid`
- **engine.ts** — scheduling engine (PRD §13 rules): task status/completion, maintenance, subscriptions, renewals, attention list, notifications, backups, expenses, obligations. `uid, taskStatus, completeTask, undoComplete, shiftStamp, latestReading, dailyUsage, maintInfo, checkReading, subDue, subStatus, renewSub, monthlyEquivalent, renewalStatus, allItems, needsAttention, generateNotifications, backupDue, visibleNotifications, expenses, upcomingObligations, anchorDayOf`
- **estimates.ts** — estimate vs actual time. `focusMinutesFor, estimateStats, estimateStatsAll, padFactor, ratioLine`
- **exportData.ts** — state → plain tables for Excel/PDF. `repeatText, sheets, monthReport`
- **exportFiles.ts** (browser) — builds and downloads .xlsx and PDF (lazy libs + font). `currencySymbol, excelSheets, saveBlob, downloadExcel, monthName, buildPdf, downloadPdf`
- **exportFixture.ts** — small test account for export tests (not needed in app). `fixture`
- **finance.ts** — income, budgets and period maths. `periodRange, shiftRange, inRange, spentIn, incomeIn, receivedIn, budgetInfo, paceOver, suggestBudgets, budgetHint, receiveIncome, monthlyIncome, expectedIncome, monthsBack`
- **focus.ts** — Pomodoro timer as pure persisted state. `ROUNDS, lengthMs, newTimer, remaining, start, pause, ranSoFar, advance, fmtClock, fmtDuration, minutesByTask, focusToday`
- **goals.ts** — goal progress from money, steps and habits. `HABIT_WINDOW, stepDone, goalProgress`
- **guide.ts** — when the first-run guide shows; guide areas. `AREAS, isEmptyAccount, shouldShowGuide, areaPicked` (in the app `entries` and `homeOrder` instead of `areaPicked`)
- **habits.ts** — habit done rules, streaks, heatmap. `plannedOn, countOn, doneOn, checkIn, streak, heatmap, habitRate`
- **inbox.ts** — inbox and task list tabs. `TASK_TABS, listFor, inboxCount, waitingCount, sortToDate, setArea, sortToSomeday, doneSorting, bringBack, isUndatedCapture, waitingLine`
- **inputs.ts** — parse/format for time, duration, date, amount inputs (lakh/crore). `hmToMin, minToHm, formatTime, parseTimeText, formatDuration, shortDuration, parseDurationText, isoOf, dateOf, addDaysIso, formatDate, parseDateText, monthGrid, parseAmountText, groupAmount, currencySymbol`
- **insights.ts** — week/month/year look-back. `periodRange, prevRange, insights, compare`
- **ledger.ts** — money between people: owed, groups/splits, trading journal. `ME, ENTRY_SIGN, personBalance, peopleTotals, settleKind, sortedEntries, expenseShares, groupBalances, settleUp, groupTotal, myGroupShare, memberSummary, memberInUse, parseQuickExpense, isOpen, invested, tradePnl, tradeReturn, closeTrade, tradeStats`
- **networth.ts** — net worth, depreciation, monthly snapshots. `DEPRECIATION, STALE_DAYS, isEstimated, assetValue, netWorth, prevMonth, snapshotIfDue, monthlySeries, hadDataBefore`
- **offline.ts** — pending-edit counting, "synced N ago", SW copy adoption. `bumpPending, pendingAfterPush, plural, offlineText, offlineShort, agoText, lostChangesBody, shouldAdoptSw`
- **outbox.ts** — offline attachment queue (pure part + IndexedDB). `makeEntry, pendingAttachment, base64Size, hasAttachment, applyUploaded, dropAttachment, drain, queueFile, removeQueued, clearQueued, listQueued`
- **planImport.ts** — CSV/Excel schedule import → plan tasks; export; AI prompt. `COLS, blankRow, parseCSV, toCSV, mapHeaders, tableToRows, sheetToTable, readFileToRows, parseDate, parseTime, parseDuration, parseRepeat, dayToDate, defaultOptions, parseDeadline, resolveRow, shiftRows, findReplace, matchCategory, planCycleDays, buildPlan, exportPlanCSV, TEMPLATE_CSV, AI_PROMPT, applyPlanSwitches, shiftPlan, planProgress`
- **pushes.ts** — postpone history. `pushesIn, mostPushed, shouldOffer, describePush, withDragPush`
- **quick.ts** — plain-words entry parser (bill, habit, expense, income, received, task). `KIND_LABEL, nextDayOfMonth, findAmount, parseEntry, looksLikeEntry, describeRepeat, summarize, receivedName`
- **renewals.ts** — renewal kinds, renew, grouping. `RENEWAL_KINDS, RENEWAL_KIND_LIST, suggestTitle, nextExpiry, renew, groupRenewals`
- **review.ts** — weekly review data. `weekReview`
- **sample.ts** — sample account for the guide. `sampleState`
- **schedule.ts** — time blocks, recurrence, clash checks, free slot, schedule health. `DEFAULT_DURATION, HABIT_DURATION, HABIT_BLOCK, habitDates, habitBlocks, weekday, stepRecurrence, repeatToRecurrence, recurrenceToRepeat, planRecurrence, toMin, fromMin, niceTime, pausedPlanIds, occurrences, taskBlocks, stateBlocks, overlaps, findClashes, HORIZON_DAYS, clashesForTask, describeClash, nextFreeSlot, healthLevel, dayPenalty, scheduleHealth, effectiveDue, niceStamp` (healthLevel labels: <15 "Well organised", <40 "A little tight", <70 "Crowded", else "Overloaded")
- **search.ts** — global search, "#tag". `normTag, allTags, searchAll`
- **state.ts** — empty document + normaliser/migrations. `DEFAULT_CATEGORIES, emptyState, normalize`
- **steps.ts** — checklist steps inside a task. `addStep, toggleStep, moveStep, stepProgress`
- **store.ts** (browser + pure) — cloud store hook (cache, PUT with rev, 409 merge, offline), import validation, asset templates. `clearCache, useCloudStore, validateImport, TEMPLATES`
- **stuck.ts** — pushed/overdue/forgotten tasks. `stuckTasks`
- **swsync.ts** (browser) — IndexedDB mirror of unsaved state for SW Background Sync. `mirror, readMirror, clearMirror, requestBackgroundPush`
- **sync.ts** — HTTP API client + three-way merge. `ApiError, api, mergeStates`
- **taskflow.ts** — shared task helpers. `moveTask, snoozeTask, pushCount, openBlockers, isParked`
- **templates.ts** — task/checklist templates + starters. `fromTask, toTask, STARTER_TEMPLATES, allTemplates`
- **types.ts** — all data types (State, Task, Habit, Asset, Renewal, Settings, …). (types only)
- **urlActions.ts** — accepted `?action=`/`?view=` values. `URL_ACTIONS, URL_VIEWS, PENDING_URL_KEY`
- **voice.ts** — voice stop timing state machine. `SILENCE_MS (2000), START_MS (6000), MAX_MS (20000), startClock, heard, checkStop, joinTranscript, errorKind`
- **waiting.ts** — follow-ups for waiting tasks. `defaultFollowUp, startWaiting, waitingItems`
- **workload.ts** — workload meter. `workload, hoursText`

---

## 16. Server API used by the client (`src/lib/sync.ts` `api`; server in `api/`)

Auth: cookie session `remember_session` (HttpOnly, Secure, SameSite=Lax, 90 days), sent with `credentials: 'same-origin'`. Native client needs a cookie jar (or the server needs a bearer-token variant). JSON bodies (`content-type: application/json`). Errors: non-2xx with `{ error: string }`; client turns it into `ApiError(status, error, body)`; network failure → `ApiError(0, 'No internet connection.')`. GET /api/me and /api/state may be pre-fetched by index.html (`__boot`), not relevant natively.

| Client fn | Method & path | Request body | Response (2xx) | Notable errors |
|---|---|---|---|---|
| `me()` | GET /api/me | – | `{ user: {id, email, name} }` | 401 (not signed in / "Account not found.", clears cookie) |
| `signup(email, password, name)` | POST /api/auth/signup | `{ email, password, name }` | 201 `{ user }` + Set-Cookie | 400 "Please enter a valid email address." / "Password must be at least 8 characters." / "Password is too long."; 409 "An account with this email already exists. Please sign in." |
| `login(email, password)` | POST /api/auth/login | `{ email, password }` | `{ user }` + Set-Cookie | 401 "Wrong email or password."; 429 "Too many wrong attempts. Please wait 15 minutes and try again." |
| `logout()` | POST /api/auth/logout | `{}` | `{ ok: true }` (clears cookie) | – |
| `getState()` | GET /api/state | – | `{ data: State \| null, rev: number }` (rev 0 = none yet) | 401 |
| `putState(data, baseRev)` | PUT /api/state | `{ data: State, baseRev }` (baseRev 0 = first insert) | `{ rev }` | 400 "Invalid data." (needs tasks & assets arrays); body max 4 MB; **409** `{ error: 'Changed on another device', data, rev }` → client runs `mergeStates(base, local, server)` and retries with new rev |
| `pushKey()` | GET /api/push/key | – | `{ publicKey }` (VAPID) | – |
| `pushSubscribe(sub)` | POST /api/push/subscribe | `{ subscription: PushSubscriptionJSON }` | `{ ok: true, devices: n }` | 400 "Invalid subscription" |
| `pushUnsubscribe(endpoint)` | POST /api/push/unsubscribe | `{ endpoint }` | `{ ok: true }` | – |
| `pushTest()` | POST /api/push/test | `{}` | `{ sent: n }` | – |
| `googleStatus()` | GET /api/google/status | – | `GoogleStatus` `{ configured, connected, email, lastSync, lastError, mode?, needsReconnect?, calendar?, hasCalendar?, last? }` | – |
| (link) | GET /api/google/connect | – | 302 to Google OAuth (scopes offline, consent); not configured → 302 `/?tab=settings&google=not-configured` | – |
| (server) | GET /api/google/callback | OAuth `code`, `state` | 302 `/?tab=settings&google=connected` (mode set to review) / `failed` / `cancelled` | – |
| `googleSync()` | POST /api/google/sync | `{}` | `{ pulled, pushed, removed, changed, paused? }` | 423 when paused / waiting for review; 401/403/404/409/503 passthrough, else 502 |
| `googlePreview()` | POST /api/google/preview | `{}` | `GooglePreview` `{ toGoogle: {create, update, remove, move, titles[]}, fromGoogle: {add, update, titles[]}, calendar, needsReconnect }` | same |
| `googleStart(allow)` | POST /api/google/start | `{ allow: number }` (max new events allowed = preview create count) | `{ pulled, pushed, removed, changed, paused? }` (mode → on) | 404 "Google Calendar is not connected." |
| `googlePause()` | POST /api/google/pause | `{}` | `{ ok: true }` | – |
| `googleUndo()` | POST /api/google/undo | `{}` | `{ google: n, local: n }` (mode → paused) | – |
| `googleRemove(tasks)` | POST /api/google/remove | `{ tasks: boolean }` | `{ removed: n, tasks: n }` (sync stops) | – |
| `googleDisconnect()` | POST /api/google/disconnect | `{}` | `{ ok: true }` | – |
| `uploadFile(name, type, data)` | POST /api/attachments | `{ name, type, data: base64 }` | 201 `Attachment { id, name, type, size, addedAt }` | 400 "No file"; 413 "Files can be up to 3 MB." / "Attachment storage is full (200 MB). Remove some files first." |
| (link) | GET /api/attachments?id=<uuid> | – | the file bytes (opened in browser/viewer) | 400 "Bad id"; 404 "File not found" |
| `deleteFile(id)` | DELETE /api/attachments?id=<uuid> | – | `{ ok: true }` | 404 |

Also: the service worker (`sw/sw.js`, Background Sync tag `remember-push`) does `PUT /api/state { data, baseRev }` from the IndexedDB mirror when the app is closed; natively replace with a WorkManager job doing the same PUT. Server-side cron (`api/cron.ts`) sends push reminders/briefs (not called by the client).

## Together with Social Link (docs/TOGETHER.md)
- First start: "Do you use Social Link too?" opens Settings > Social Link afterwards.
- Settings > Social Link: Allow, Pick the two files (after a link from Social Link), what is shared (People, Tasks, Money owed), Use a pretend Social Link (only in "Lifora Test"); connected: how it goes, Try again, Open Social Link, The same person?, Play Social Link (pretend only), Disconnect with "Remove its people from my entries".
- Task form: People. Money owed: "In Social Link" when adding or editing a person.
- Home: "From Social Link" (due reminders with a tick, today's events, birthdays of the next seven days). Calendar: the same days in every view, in search and as a kind to hide; a sheet with Open in Social Link, Done or Reopen, Add a task.
- Links: `action=connect&files=`, `action=task&person=`.
- Sample data: made-up people from Social Link on three tasks, in Money owed and on the trip; "From Social Link (sample)" on Home, and its days in the calendar. Gone with "Remove sample data".
