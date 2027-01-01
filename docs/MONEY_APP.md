# The app Money

Lifora is to become two apps: **Life** (today's Lifora, renamed when both are released) and **Money**. They are separate apps with their own data, which will
talk to each other the way Lifora does with Social Link ([TOGETHER.md](TOGETHER.md)). Money is a test version for Android so far. Lifora itself has not changed: it still has its money pages.

## Build it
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
- It is on the phone only, apart from Lifora's. Neither app can read the other's.
- A backup file of Lifora can be opened. `MoneyOnly` takes its money: bills, subscriptions, expenses, income, budgets, accounts, goals, money owed, groups and trades.
  What tasks and services cost becomes expenses, so that every total and balance stays the same. What things are worth is left out of the net worth, in its past months too. Hidden bills stay in the file; their past costs come along without a name.
- Names in Google Drive are its own already (`money-state`, `money-file`, `money.json.gz`), so the two can never overwrite each other.

## Not there yet
- Google Drive and sign-in: the app has to be registered with Google first. `Edition.google` is the switch.
- The connection with Life: steps and habits of a goal, renewals and things in the net worth, marking a bill of the other app.
- Updates from inside the app, an icon of its own, a release, the computer and the iPhone.
- Moving hidden bills and attached files over from Lifora.

## Tests
`MoneyAppTest` opens every page and fails when one speaks of what only Lifora has. `MoneyOnlyTest` compares the totals before and after. `GuideTextTest` checks the names in Money's guide.
