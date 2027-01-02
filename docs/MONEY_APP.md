# Two apps: Lifora and Money

Lifora becomes two apps: **Life** (Lifora, renamed when both are released) and **Money**. They are separate apps with their own data, which will talk to each other
the way Lifora does with Social Link ([TOGETHER.md](TOGETHER.md)). Each works without the other. Money is a test version for Android so far.

**Do not release Lifora without money before Money is released**: who keeps money in Lifora on a computer or an iPhone would have no app for it.

## Lifora has no money
`domain/LifeOnly.kt`. Lifora shows no amount, bill, subscription, income, budget, account, savings goal, debt or trade, on any device, in widgets, reminders, the search, exports or to AI assistants.
- **Nothing is deleted.** The records stay in the data, in backups and in Google Drive. The pages read `appState()`, which is `LifeOnly.without(state)`. Code that reads `store.state` sees everything, so what it shows has to go through `without` too.
- A change is made on all of the data (`StateStore.update`), and `LifeOnly.keep` puts an amount back when a form of Lifora saved a task, service or renewal without it. `LifeOnlyTest` is about this; add to it when a form gets a new field.
- Autopay and the monthly net worth rest in Lifora; Money catches up when it opens the file. Taking back a tick that held a cost leaves the cost as an expense (`LifeOnly.paid`).
- What both apps need stays on the life side without its amount: a bill that is a task is a task (auto-plan may place it too), a renewal is a date, a goal has its steps and habits. A wish on the bucket list keeps its rough cost, the only amount there is, so there is a page Currency.
- Home says once where the money went (`MoneyMovedCard`), and Settings > Backup and export > "Save them for Money" (`MoneyRecords.kt`) makes the file that Money opens. Both are there only when there are money records that are not from the sample. "Erase all data" says that it takes them too.
- Old links, shortcuts and widgets of money open Home or the Add menu. The widgets of money are declared only by the app Money.
- What is owed is no longer shared with Social Link, by neither app, until Money has a connection of its own.
- The money pages are still in the code, for Money. Their tests run with `InMoney` or `inMoney { }`. `LifeAppTest` opens every page of Lifora with somebody's old money records and fails on a word or a sign of money.

## Build Money
`./gradlew assembleMoney` makes `app/build/outputs/apk/money/app-money.apk` (`com.lifora.app.money`). It installs next to Lifora. Without `keystore.properties` it is signed
with the debug key of the computer that builds it; an app on the phone is updated only by a file with the same key. Nothing on GitHub publishes it.

## How it is made
- One code, one switch: `Edition.money` (`domain/Edition.kt`), true only in the build type `money`. It is a `var` so that tests can set it. They set it back.
- What only Money has as Android files is in `app/src/money/`: name, icon colour, shortcuts, and a manifest that takes out the widgets, tiles and permissions of the life side.
- `APP` is the name of the app in sentences. Write `"$APP is locked"`, never `"Lifora is locked"`. Text in a constant says "Lifora" and is shown with `named()`. Empty places use `Tips.of()`.
- The pages are those of the Money tab. The bar has Overview, Expenses, Bills, Budgets and More (`MONEY_BAR`); a link to a life page opens the Overview (`Tab.LIFE`).
- A bill paid once is still a `Task` with an amount, as in Lifora. Money has its own form for it and calls it a bill everywhere.
- A new page of Lifora that is not about money has to be kept out: `Tab.LIFE`, `SettingsMap`, `Quick.LIFE`, `Use`, `WidgetKind.here`, `Finder`.

## Its data
- It is on the phone and, when connected, in the person's Google Drive, apart from Lifora's. Neither app shows the other's.
- A backup file of Lifora can be opened. `MoneyOnly` takes its money: bills, subscriptions, expenses, income, budgets, accounts, goals, money owed, groups and trades.
  What tasks and services cost becomes expenses, so that every total and balance stays the same. What things are worth is left out of the net worth, in its past months too. Hidden bills stay in the file; their past costs come along without a name.
- Drive works as in Lifora ([GOOGLE_DRIVE.md](GOOGLE_DRIVE.md)). Google gives all apps of one project **one hidden folder**, so the two lie side by side there. Money has names of its own
  (`money-state`, `money-file`, `money.json.gz`), and each app lists, merges, clears away and erases only its own. Never change these names. `TwoAppsInDriveTest` has both apps in one folder.
- Money that somebody kept in Lifora does not come over by signing in. It comes with the file from "Save them for Money".
- Signing out of one leaves the other signed in. Taking the permission away on Google's own page ends it for both, and "delete hidden app data" there deletes the data of both. Before the release it has to be decided
  whether Money gets a Google project of its own instead: moving later leaves the data behind.
- Google Calendar is Lifora's alone: Money never makes a `CalendarSync` and drops the calendar from a file it opens.
- What autopay records has the same id on every phone (`Bills.autoId`), so two phones that do it before they have synced do not count a bill twice.

## Not there yet
- Money has to be registered with Google for the key its release is signed with. What is saved in the test version is there in the released one too, when both use the same Google project. For trying it out: [GOOGLE_DRIVE.md](GOOGLE_DRIVE.md), "The two test apps".
- The connection with Life: steps and habits of a goal, renewals and things in the net worth, marking a bill of the other app.
- Updates from inside the app, an icon of its own, a release, the computer and the iPhone.
- Moving hidden bills and attached files over from Lifora.

## Tests of Money
`MoneyAppTest` opens every page and fails when one speaks of what only Lifora has. `MoneyOnlyTest` compares the totals before and after. `GuideTextTest` checks the names in Money's guide.
