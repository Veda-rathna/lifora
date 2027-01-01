package com.lifora.app.data

import com.lifora.app.platform.Updater

/** The three apps. Each counts its versions by itself; [tags] is what stands before the number on GitHub. */
enum class Edition(val tags: String) {
    ANDROID("v"), COMPUTER("computer-"), IPHONE("iphone-");

    companion object { val here get() = entries.first { it.tags == Updater.TAGS } }
}

/** One new thing: its name, and a sentence for a person who has never heard of it. [on]: only these apps have it. */
class NewThing(val name: String, val about: String? = null, val on: Set<Edition> = Edition.entries.toSet())

/** One day's release, with the number it has in each app it came out for. [test]: it was only out as a test version. */
class ReleaseNote(val date: String, val android: String? = null, val computer: String? = null, val iphone: String? = null, val things: List<NewThing>, val test: Boolean = false) {
    fun version(e: Edition) = when (e) { Edition.ANDROID -> android; Edition.COMPUTER -> computer; Edition.IPHONE -> iphone }
}

/** A release as one app sees it. */
class VersionNews(val version: String, val date: String, val things: List<NewThing>, val test: Boolean = false)

/**
 * What is new in each version, shown once after an update and in Settings > About and updates (ui/shell/WhatsNew.kt). It is part of the app, so it needs no connection.
 * A new version number needs its notes here, at the top: WhatsNewTest fails without them.
 */
object ReleaseNotes {
    /** The versions of one app, newest first. */
    fun of(e: Edition = Edition.here): List<VersionNews> = ALL.mapNotNull { r ->
        r.version(e)?.let { v -> VersionNews(v, r.date, r.things.filter { e in it.on }, r.test) }
    }

    /** Whether [version] of this app is a test version. */
    fun isTest(version: String): Boolean = of().any { it.version == version && it.test }

    /** What came after [seen], up to [now]. Without [seen] only [now], because nobody knows where the person comes from. */
    fun since(seen: String?, now: String, all: List<VersionNews> = of()): List<VersionNews> =
        all.filter { if (seen == null) it.version == now else Versions.newer(it.version, seen) && !Versions.newer(it.version, now) }

    private val A = setOf(Edition.ANDROID)
    private val C = setOf(Edition.COMPUTER)
    private val I = setOf(Edition.IPHONE)

    private val ALL = listOf(
        ReleaseNote("2027-01-01", "3.23.0", "1.21.0", "1.18.0", listOf(
            NewThing("See Social Link in the sample data", "Try with sample data now shows what connecting Social Link brings: birthdays, a reminder and events on Home and in the calendar."),
            NewThing("The same sample people in both apps", "They are on tasks, in Money owed and on a trip. Nobody made up is ever shared, and Remove sample data takes them all away."),
            NewThing("Updates on a Mac", "Lifora offers an update only when the file for your Mac is there.", C),
        )),
        ReleaseNote("2027-01-01", "3.22.0", "1.20.0", "1.17.0", listOf(
            NewThing("Lifora with Social Link", "If you also use the app Social Link, the two can share people, tasks and money owed. Connect them in Settings > Social Link. There is no server: they use a folder in your own Google Drive."),
            NewThing("Birthdays on Home and in the calendar", "Birthdays, reminders and events from Social Link show in Lifora. Only Social Link reminds you of them."),
            NewThing("People on a task", "Give a task one of your people, and Social Link shows it with them. Hidden tasks are never shared."),
        )),
        ReleaseNote("2027-01-01", "3.21.0", "1.19.0", "1.16.0", listOf(
            NewThing("Day types", "Name your kinds of days, such as College day or Free day, and give them to dates in the calendar. Each brings its own tasks and hours, and leaves out the repeating tasks that do not fit."),
            NewThing("Numbers on goals", "Measure a goal in kilos, kilometres or pages. Write down how it is now, and see how far you have come."),
            NewThing("A weekly score for each goal", "How much of what you planned for a goal you did that week, over the last 4, 8 or 12 weeks."),
            NewThing("Assistants can delete, if you allow it", "A new switch, off at first. Lifora asks before more than three things go, and you can put back everything an assistant deleted.", C),
            NewThing("Your lists, with an assistant", "AI assistants can fill and change your bucket list and top lists, and make a goal of something on the bucket list.", C),
            NewThing("Bring back what an assistant deleted", "If you let an AI assistant on your computer delete, Backup and export shows what it deleted, and puts it back.", A + I),
        )),
        ReleaseNote("2027-01-01", "3.20.0", "1.18.0", "1.15.0", listOf(
            NewThing("Bucket list", "Goals has a new tab for what you want to do one day, this year or someday. Tick it off, or make it a goal when you are ready to start."),
            NewThing("Top lists", "Your own top 3, 5 or 10 of anything, in your order: books, places, or what matters most this year. Also a tab of Goals."),
            NewThing("Habits that follow each other", "A habit can come after another one, or after something you already do, like waking up. Tick one, and Lifora names the next."),
            NewThing("Change just one date", "Skip or move a single date of a repeating task, in the calendar or from its three dots. All its other dates stay."),
            NewThing("Add tasks from Google Calendar", "A new event in your Lifora calendar, from you or an assistant such as Claude Duet, is offered in Tasks. It becomes a task only when you add it."),
            NewThing("Reminders leave with the item", "Delete something, and a reminder of it that is already showing goes away too.", A + I),
        )),
        ReleaseNote("2026-12-29", "3.19.0", "1.17.0", "1.14.0", listOf(
            NewThing("Always-on focus timer", "Leave the Focus page alone for 20 seconds while the timer runs, and only the time and your timer stay on a black screen. Touch it to go back. Settings can switch it off."),
            NewThing("A clearer gradient", "In the dark, the colours of a gradient now reach across the whole page."),
            NewThing("The menu opens under the mouse", "Closed, the left bar opens while the mouse is on it and closes when it leaves. A click on the Lifora sign keeps it open.", C),
            NewThing("Search comes and goes gently", "It fades in when you open it and out when you leave."),
        )),
        ReleaseNote("2026-12-29", "3.18.0", "1.16.0", "1.13.0", listOf(
            NewThing("Choose your features", "A new Lifora asks one thing at a time: the features you need, those of Money, your theme and colour. The pages glide from one to the next."),
            NewThing("Lifora without Money", "Settings > What you use can now switch off Money too. It waits under Not used yet, and nothing is deleted."),
            NewThing("Assets again", "Vehicles and home is now called Assets."),
            NewThing("Keyboard shortcuts at a glance", "Settings > Window and shortcuts > Keyboard shortcuts shows them in groups side by side, with larger keys.", C),
            NewThing("No timer where you don't need one", "Without Focus, the timer beside Home is gone too.", A + C),
        )),
        ReleaseNote("2026-12-29", "3.17.0", "1.15.0", "1.12.0", listOf(
            NewThing("The same on every phone", "A smaller phone, or one with a larger font, shows every page as it is meant to look. Very large words still make Lifora's words larger.", A + I),
            NewThing("Take back a ticked step", "Open Steps done on a goal and tap a tick to open that step again."),
            NewThing("The calendar's List opens smoothly", "It fades in like the other views."),
            NewThing("The keyboard stays away", "It no longer opens by itself when you go to Tasks.", A),
            NewThing("Easier to read", "A long date stays on one line, and the number after a name is a small round mark."),
        )),
        ReleaseNote("2026-12-28", "3.16.0", "1.14.0", "1.11.0", listOf(
            NewThing("Only the pages you use", "Settings > What you use puts the others under \"Not used yet\". Nothing is deleted, and opening one brings it back."),
            NewThing("Money in fewer pages", "Overview has one line for each page. Subscriptions are in Bills, net worth in Accounts, groups in Owed and shared."),
            NewThing("Pay in any currency", "Press the sign in front of an amount to pick another currency. Lifora shows what it is in your own, and you can change that. Accounts and trips can have their own currency too."),
            NewThing("The search finds pages too", "Type what you want to do, such as \"dark\" or \"fuel\"."),
            NewThing("Tidier pages", "Headings, lists and spaces are the same on every page, forms are shorter, and what is finished folds away under one line."),
            NewThing("Some things have a new place", "Assets is now Vehicles and home. Waiting and Someday are headings in Tasks, To do. Rare choices are under More details and More actions."),
            NewThing("Erase all data also clears notifications", "Reminders that were showing and the focus timer go away with the data."),
        )),
        ReleaseNote("2026-12-28", "3.15.0", "1.13.0", "1.10.0", listOf(
            NewThing("Test versions, if you want them", "Settings > About and updates has a switch for trying new things before everybody else. It is off until you turn it on."),
        )),
        ReleaseNote("2026-12-26", "3.14.0", "1.12.0", "1.9.0", listOf(
            NewThing("Nothing typed gets lost", "A form with something in it asks before it closes, and says what is missing while Save is off."),
            NewThing("Undo after every delete", "Press Undo in the message at the bottom, and only what you deleted comes back."),
            NewThing("Done and Snooze on reminders", "Finish a task or a bill from the notification itself, or let it come again later.", A + I),
            NewThing("Quiet hours of your own", "Choose when Lifora stays silent, in Settings > Reminders."),
            NewThing("A category for each group expense", "Food, travel and tickets of one trip count under their own names, and the group has a chart."),
            NewThing("Your categories in the chart", "Choose up to five with the button beside the chart. The rest goes together as others."),
            NewThing("Calmer and simpler", "Tiles no longer jump while you move them, a task has the same menu on every page, and a bill has one short form."),
            NewThing("A friendlier first start", "A new installation asks for your backup, theme and colour before it opens."),
        )),
        ReleaseNote("2026-12-26", "3.13.0", "1.11.0", "1.8.0", listOf(
            NewThing("Opens faster, takes less room", "The download is about a third smaller. On Windows it gets quicker from the second start on.", C),
            NewThing("Buttons in Quick Settings", "Add an expense or a task, speak, or start the focus timer from the panel at the top of the screen. Put them there in the panel itself: tap the pencil.", A),
            NewThing("Buttons in the Control Center", "Add an expense or a task, speak, or start the focus timer from there, on iOS 18 or newer. Hold an empty place there and tap Add a Control.", I),
            NewThing("Habit map by year", "Arrows lead to earlier years, and to the next one with the days you have planned."),
            NewThing("Hidden things are easier to find", "Tasks and Habits have a button for what you hid on that page. It opens after your fingerprint, face or PIN."),
            NewThing("Focus timer with the wheel", "Scroll down for more time, up for less.", C),
            NewThing("Settings without repeats", "In a wide window every page of Settings stands once, in the list at the left.", C),
            NewThing("Quick with years of data", "Changes are saved in the background, so the screen does not wait for them."),
            NewThing("News after every update", "Lifora tells you once what changed. All versions are in Settings > About and updates."),
        )),
        ReleaseNote("2026-12-26", "3.12.0", "1.10.0", "1.7.0", listOf(
            NewThing("Three themes", "Glass, Flat and Lines, in any colour, plain or as a gradient. They are in Settings > Themes and colours."),
            NewThing("Clearer Settings", "The pages stand in groups, and you can search for an option by everyday words such as \"dark\" or \"sign out\"."),
            NewThing("How to use Lifora", "A page in Settings that says what every page does and what is easily missed."),
            NewThing("Habit map in its own colour", "Pick one habit and the squares take its colour."),
            NewThing("AI assistants made easier", "Claude connects with one press, and Grok Bot can use Lifora too. They still see only what you allow.", C),
            NewThing("One list of notifications", "With tabs for tasks, money, assets and other things.", C),
        )),
        ReleaseNote("2026-12-25", "3.11.0", "1.9.0", "1.6.0", listOf(
            NewThing("Lifora updates itself", "When a new version is out you see \"Update\". One press downloads and installs it.", A + C),
            NewThing("New versions are announced", "Lifora tells you when a new version is out and opens its page.", I),
            NewThing("AI assistants", "Claude, ChatGPT and Gemini can work with Lifora if you let them. You choose what they see, and you can undo what they did.", C),
            NewThing("Your colour everywhere", "The main colour fills pages, cards and bars, not only the buttons."),
            NewThing("One reminder per task", "With Google Calendar on, Google reminds you of what has a time and Lifora of everything else."),
            NewThing("Your own name", "Change how Lifora greets you in Settings."),
            NewThing("Saved or not", "You always see where your data is and whether the last change is saved."),
            NewThing("Smoother focus timer", "It grows into its card and shrinks back."),
        )),
        ReleaseNote("2026-12-25", "3.10.0", "1.8.0", "1.5.0", listOf(
            NewThing("Every change is kept on Windows", "Without Google Drive, some changes were lost after a restart. That is repaired.", C),
            NewThing("Google Calendar", "See your plans there too, in a calendar of their own. One button takes them all out again."),
            NewThing("Colours of your own", "Pick them from a colour wheel."),
            NewThing("The same on all your devices", "Your theme, colours and order of tiles go along through your Google Drive."),
            NewThing("Reminder days from a list", "Pick \"7 days, 1 day\" instead of typing it."),
            NewThing("Focus timer over other apps", "The first timer you start asks if it may stay in sight.", A),
            NewThing("A small focus timer", "It opens into a card with a click, and both can be dragged.", C),
        )),
        ReleaseNote("2026-12-25", "3.9.0", "1.7.0", "1.4.0", listOf(
            NewThing("Lock Lifora", "With your fingerprint or face.", A),
            NewThing("Lock Lifora", "With a PIN, Windows Hello or Touch ID.", C),
            NewThing("Lock Lifora", "With Face ID or Touch ID.", I),
            NewThing("Hidden tasks and habits", "They are only on a page behind the lock."),
            NewThing("Repeating expenses", "Rent, EMI, fees and others that come again and are not subscriptions."),
            NewThing("Donut charts", "The Money pages show how a sum splits into its parts."),
        )),
        ReleaseNote("2026-12-24", "3.8.0", "1.6.0", "1.3.0", listOf(
            NewThing("Focus timer as a pill", "It stays at the top and opens into a card.", A + I),
            NewThing("New Dynamic Island", "The timer there has the colours of your theme.", I),
            NewThing("A clearer focus timer window", "Larger, with pause, stop and the time it ends.", C),
        )),
        ReleaseNote("2026-12-24", "3.7.0", "1.5.0", "1.2.0", listOf(
            NewThing("Tiles you can move", "Drag them into your own order on every page."),
            NewThing("Floating focus timer", "With a live notification while it runs.", A),
            NewThing("Floating focus timer", "It stays above every program.", C),
            NewThing("Focus timer in the Dynamic Island", on = I),
            NewThing("A calendar that follows your finger", on = A + I),
            NewThing("Sideways scrolling in the calendar", on = C),
            NewThing("A menu behind the Lifora sign", "Open or close it with Ctrl+B.", C),
            NewThing("Week notes with Save", "And Insights in percent."),
        )),
        ReleaseNote("2026-12-24", "3.6.0", "1.4.0", "1.1.0", listOf(NewThing("Your own task templates", "Make new ones and edit every one of them."))),
        ReleaseNote("2026-12-24", iphone = "1.0.0", things = listOf(NewThing("The first Lifora for iPhone", "With every page of the Android app."))),
        ReleaseNote("2026-12-24", "3.5.0", "1.3.0", things = listOf(
            NewThing("Themes, dark or light", "And your own main colour."),
            NewThing("Drag on the calendar to plan", "\"+2 more\" opens in place."),
            NewThing("Wide windows filled with useful cards", on = C),
            NewThing("Repaired", "The calendar filters no longer close Lifora.", C),
        )),
        ReleaseNote("2026-12-23", computer = "1.2.0", things = listOf(
            NewThing("Smooth scrolling"), NewThing("Mouse wheel and keys on the Focus timer"), NewThing("A better way to pick a task"), NewThing("A new Windows setup"),
        )),
        ReleaseNote("2026-12-23", computer = "1.1.0", things = listOf(
            NewThing("Lifora for Mac"), NewThing("Google Drive", "Keep your data there and use it on all your devices."), NewThing("Opens in less than half the time"), NewThing("Pages that fill the window"),
        )),
        ReleaseNote("2026-12-23", "3.4.0", "1.0.0", things = listOf(
            NewThing("Ready for the computer app", "Your phone's data can be used there too.", A),
            NewThing("The first Lifora for computers", "For Windows and Linux.", C),
        )),
        ReleaseNote("2026-12-23", "3.3.0", things = listOf(
            NewThing("Add by voice", "Say several money entries at once, in English or Tamil, check the list and save."),
            NewThing("Lengths picked on a clock"), NewThing("A Summary button on Home"),
        )),
        ReleaseNote("2026-12-23", "3.2.2", things = listOf(NewThing("Many repairs", "Safer saving, Undo in more places, and forms that keep what you type."))),
        ReleaseNote("2026-12-23", "3.2.1", things = listOf(NewThing("Calmer pages", "Every page fades in, and the open one no longer blinks."))),
        ReleaseNote("2026-12-23", "3.2.0", things = listOf(NewThing("Add from the widgets", "Money, tasks and more, without opening Lifora."))),
        ReleaseNote("2026-12-23", "3.1.0", things = listOf(NewThing("Every currency of the world", "Written the way you like."))),
        ReleaseNote("2026-12-23", "3.0.1", things = listOf(NewThing("Saves by itself while Lifora is closed"))),
        ReleaseNote("2026-12-23", "3.0.0", things = listOf(NewThing("Your data is yours", "It is on your phone and in your own Google Drive. There is no Lifora account or server any more."))),
    )
}
