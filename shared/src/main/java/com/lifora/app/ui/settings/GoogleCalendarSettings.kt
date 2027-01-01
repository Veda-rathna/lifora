package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ApiError
import com.lifora.app.data.CalendarSync
import com.lifora.app.domain.CalendarOut
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.Offline
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.notify.Reminders
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.calendarOffers
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Settings > Google Calendar. Off: what would be added, before anything is. On: how it is going, what to add, and one button that takes everything
 * out of Google again ([CalendarSync]).
 */
@Composable
internal fun GoogleCalendarSettings() {
    val app = LocalApp.current
    val state = appState()
    val cal = CalendarSync.active(state)
    val removing = state.googleCalendars.any { it.remove == true }
    // app.user changes when an account is connected, and with it the calendar
    val status by remember(app.user, app.session.calendar) { app.session.calendar?.status ?: MutableStateFlow(CalendarSync.Status()) }.collectAsState()
    var busy by remember { mutableStateOf(false) }

    /** Runs something the person asked for and says how it ended. */
    fun go(what: suspend () -> String) {
        if (busy) return
        busy = true
        app.scope.launch {
            val said = try { what() } catch (e: ApiError) { if (e.status == ApiError.CANCELLED) "Google Calendar was not connected." else e.message.orEmpty() } finally { busy = false }
            app.toast(said)
        }
    }

    when {
        removing && cal == null -> SCard {
            Said("Removing from Google Calendar", if (status.step == CalendarSync.Step.REMOVING) "Please wait\u2026" else listOfNotNull(status.problem, "Lifora goes on with it by itself.").joinToString(" "), status.step == CalendarSync.Step.SIGN_IN) {
                PrimaryButton(if (busy) "Please wait" else "Remove now", { go { removed(app.withCalendar { it.remove() }) } }, enabled = !busy)
            }
        }
        cal == null -> Off(status, busy) { days, bills ->
            go { app.withCalendar { it.turnOn(days, bills, ZoneId.systemDefault().id) }; "Lifora is in your Google Calendar" }
        }
        else -> On(cal, status, busy, ::go)
    }
}

/** Before it is turned on: what it does and exactly what would be added. */
@Composable
private fun Off(status: CalendarSync.Status, busy: Boolean, turnOn: (days: Boolean, bills: Boolean) -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var days by rememberSaveable { mutableStateOf(true) }
    var bills by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    val events = remember(state, days, bills, Dates.today()) { CalendarOut.events(state, GoogleCalendar("", days = days, bills = bills, zone = "UTC")) }
    SCard {
        Said(
            "Show Lifora in Google Calendar",
            status.problem ?: ("Your plans go into a calendar of their own, named Lifora. Your other calendars stay as they are: Lifora cannot see or change them." +
                if (app.user.email.isEmpty()) " This also connects Google Drive, which keeps a safe copy of your data." else ""),
            status.problem != null,
        ) {
            PrimaryButton(if (busy) "Please wait" else if (events.isEmpty()) "Turn on" else "Add ${count(events.size)}", { turnOn(days, bills) }, enabled = !busy)
        }
        Choices(days, bills, { days = it }, { bills = it })
    }
    SNote("You can take everything out of Google again with one button here. Google Calendar will remind you of tasks with a time" + (if (app.session.rings.here) ", and Lifora leaves out the same reminder on this $DEVICE" else "") + ". You can change that here afterwards.")
    SHead("What will be added")
    SCard {
        if (events.isEmpty()) SBlock { Text(if (state.tasks.any { it.sample == true }) "Nothing. Sample data is never sent to Google." else "Nothing yet. Plans you make later are added by themselves.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        for (e in if (all) events else events.take(FEW)) androidx.compose.runtime.key(e.id) {
            SRow(e.title, desc = listOfNotNull(Dates.nice(e.date), e.time?.let(ScheduleRules::niceTime), if ("recurrence" in e.body) "repeats" else null).joinToString(", "))
        }
        if (events.size > FEW) SBlock { SecondaryButton(if (all) "Show fewer" else "Show all ${events.size}", { all = !all }) }
    }
}

@Composable
private fun On(cal: GoogleCalendar, status: CalendarSync.Status, busy: Boolean, go: (suspend () -> String) -> Unit) {
    val app = LocalApp.current
    fun set(f: (GoogleCalendar) -> GoogleCalendar) { app.session.calendar?.set(f) ?: return }
    val trouble = status.step == CalendarSync.Step.SIGN_IN || status.step == CalendarSync.Step.PROBLEM
    val said = when {
        status.step == CalendarSync.Step.SIGN_IN -> "Google needs your permission again on this $DEVICE."
        status.step == CalendarSync.Step.PROBLEM -> status.problem.orEmpty()
        status.step == CalendarSync.Step.WORKING -> "Updating, ${status.done} of ${status.total}"
        !cal.running -> "Paused. What is in Google Calendar stays as it is."
        status.waiting > 0 -> "${count(status.waiting, "new event")} at once. Lifora asks before it adds that many."
        status.events == null -> "Checking\u2026"
        else -> "${count(status.events)} there, checked ${Offline.agoText(status.at, System.currentTimeMillis())}" + if (status.refused > 0) ". Google did not take ${status.refused}." else ""
    }
    SCard {
        Said("Lifora is in Google Calendar", said, trouble, if (!trouble && status.waiting == 0) null else ({
            PrimaryButton(
                if (busy) "Please wait" else if (status.step == CalendarSync.Step.SIGN_IN) "Allow" else if (trouble) "Try again" else "Add them",
                { go { app.withCalendar { if (trouble) it.retry() else it.allow() }; "Google Calendar is up to date" } }, enabled = !busy,
            )
        }))
        SwitchRow("Keep it up to date", cal.running, { v -> set { it.keep(v) } })
        Choices(cal.days, cal.bills, { v -> set { it.copy(days = v) } }, { v -> set { it.copy(bills = v) } })
        val here = ZoneId.systemDefault().id
        if (here != cal.zone) ActionRow("Use the time zone of this $DEVICE", { set { it.copy(zone = here) } }, desc = "Times are for ${cal.zone.replace('_', ' ')} now")
    }
    SNote("What is done or deleted in Lifora leaves Google Calendar too. Changing one of Lifora's events in Google does not change the task.")
    SHead("Add from Google Calendar")
    val offers = calendarOffers()
    SCard {
        if (offers.isNotEmpty()) ActionRow("${count(offers.size, "new event")} to look at", { app.go(Tab.TASKS, Inbox.TAB_ACTIVE) }, desc = "Choose in Tasks which ones become tasks")
        else SBlock { Text("A new event in the calendar named Lifora is offered in Tasks. It becomes a task only when you add it.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        if (cal.running && !trouble) ActionRow("Look for new events now", { go { app.withCalendar { it.retry() }; "Google Calendar is up to date" } })
    }
    Spacer(Modifier.height(Space.sm))
    SFold(DUET, "Claude's assistant can read this calendar and add to it") {
        SBlock {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for ((i, step) in DUET_STEPS.withIndex()) Text("${i + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                Text("Duet reads what is in this calendar, and Anthropic handles it. Hidden tasks and amounts are never there.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
    }
    Remind(cal, ::set)
    Spacer(Modifier.height(Space.md))
    SCard {
        ActionRow("Remove everything from Google Calendar", {
            app.scope.launch {
                val n = status.events?.takeIf { it > 0 }?.let { "all ${count(it)}" } ?: "everything"
                if (app.ask("Remove everything from Google Calendar?", "The Lifora calendar and $n Lifora added are deleted there. Nothing in Lifora changes, and your other calendars are not touched.", ok = "Remove everything", danger = true))
                    go { removed(app.withCalendar { it.remove() }) }
            }
        }, desc = "Every event Lifora added. Your tasks here stay.", danger = true)
    }
}

/** Who reminds: the same task must not ring twice, and never not at all ([com.lifora.app.data.GoogleRings]). */
@Composable
private fun Remind(cal: GoogleCalendar, set: ((GoogleCalendar) -> GoogleCalendar) -> Unit) {
    val app = LocalApp.current
    val rings = app.session.rings
    val turn by rings.changes.collectAsState()
    val here = remember(turn) { rings.here }
    val lead = appState().settings.leadMin ?: Reminders.LEAD_MIN
    SHead("Reminders")
    SCard {
        SwitchRow("Google Calendar reminds you", cal.remind, { v -> set { it.copy(remind = v) } }, desc = if (lead == 0) "When a task with a time starts" else "$lead min before a task with a time")
        if (cal.remind) SwitchRow("No second reminder from Lifora", here, { rings.here = it }, desc = if (here) "On this $DEVICE, Lifora leaves out what Google reminds you of" else "On this $DEVICE, Lifora reminds you too")
        ActionRow("What Lifora reminds you of", { app.go(Tab.SETTINGS, SPage.NOTIFY.key) }, desc = "Habits, bills, budgets and more")
    }
    if (cal.remind && here) SNote("Google Calendar must be signed in${app.user.email.ifEmpty { null }?.let { " as $it" }.orEmpty()} and allowed to notify you on this $DEVICE. Lifora still reminds you of habits, of things without a time, and of a task that has not reached Google yet.")
    else if (cal.remind && IS_COMPUTER) SNote("On a computer, Google Calendar reminds you only while it is open in the browser.")
}

@Composable
private fun Choices(days: Boolean, bills: Boolean, onDays: (Boolean) -> Unit, onBills: (Boolean) -> Unit) {
    SwitchRow("Tasks without a time", days, onDays, desc = "Shown at the top of their day")
    SwitchRow("Bills and renewals", bills, onBills, desc = "Services and warranties too, never amounts")
}

/** The first block of the card: what is going on, and the one button for it. */
@Composable
private fun Said(title: String, text: String, trouble: Boolean, button: (@Composable () -> Unit)? = null) = SBlock {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CardTitle(title)
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (trouble) Lc.warn else Lc.muted)
    }
    if (button != null) BtnRow { button() }
}

private fun count(n: Int, one: String = "event") = Offline.plural(n, one)

private fun removed(r: CalendarSync.Removed) =
    if (r.own > 0) "Lifora's events are removed. The calendar stays, with ${count(r.own)} of your own." else if (r.events > 0) "${count(r.events)} removed from Google Calendar" else "Everything is removed from Google Calendar"

private const val FEW = 5

private const val DUET = "Use Claude Duet"
private val DUET_STEPS = listOf(
    "In Claude, open the settings for connectors and connect Google Calendar with the same Google account as here.",
    "In Claude Duet, ask: What is in my Lifora calendar this week?",
    "To add something, say: Add a call with Ravi to my Lifora calendar tomorrow at 5 pm.",
    "Open Tasks in Lifora a few minutes later and add it from there.",
)
