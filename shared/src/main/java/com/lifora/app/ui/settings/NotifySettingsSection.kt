package com.lifora.app.ui.settings

import com.lifora.app.domain.Edition
import com.lifora.app.domain.APP
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.platform.DEVICE
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.lifora.app.model.Settings
import com.lifora.app.data.CalendarSync
import com.lifora.app.notify.AlertState
import com.lifora.app.notify.Reminders
import com.lifora.app.notify.rememberNotifyAccess
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/**
 * Settings > Reminders (inventory 8.2, `NotifySettings` in src/pages/SettingsMore.tsx). Every change is saved at once to `settings`.
 *
 * Not the same as the web: alerts are shown by the phone itself (no web push), so the switch asks for the Android notification
 * permission, "Send test" shows a test notification here, and "How to allow" opens the phone's notification settings.
 */
@Composable
fun NotifySettings() {
    val app = LocalApp.current
    val s = appState().settings
    val access = rememberNotifyAccess()
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }

    val morning = s.briefMorning ?: "07:30"
    val evening = s.briefEvening ?: ""

    SCard {
        SwitchRow("Alerts on this device", access.state == AlertState.ON, { on -> if (on) access.turnOn() else access.turnOff() },
            desc = if (access.state == AlertState.DENIED) "Blocked on this $DEVICE" else "Off: reminders are only inside $APP")
        when (access.state) {
            AlertState.ON -> ActionRow("Send test", access::sendTest, desc = "Shows one alert now, to see that it works")
            AlertState.DENIED -> ActionRow("How to allow", access::turnOn)
            AlertState.OFF -> {}
        }
    }

    Spacer(Modifier.padding(top = Space.md))
    RemindOfSection()

    QuietHoursSection()

    SHead("How early")
    SCard {
        if (!Edition.money) SRow("Tasks", desc = "Days before a task is due", controlWidth = CONTROL_W) { DaysBeforeField(s.taskReminders, { v -> set { it.copy(taskReminders = v) } }, description = "Remind me before tasks") }
        if (Edition.money) SRow("Bills", desc = "Days before a bill is due", controlWidth = CONTROL_W) { DaysBeforeField(s.subReminders, { v -> set { it.copy(subReminders = v) } }, description = "Remind me before bills") }
        if (!Edition.money) SRow("Alert before timed tasks", desc = "Minutes before they start", controlWidth = CONTROL_W) {
            SStepper(s.leadMin ?: Reminders.LEAD_MIN, { v -> set { it.copy(leadMin = v) } }, min = 0, max = 240, step = 5, unit = "min")
        }
    }

    SHead("Summaries")
    SCard {
        SwitchRow("Morning brief", morning.isNotEmpty(), { on -> set { it.copy(briefMorning = if (on) "07:30" else "") } }, desc = "The day ahead in one message")
        if (morning.isNotEmpty()) {
            SRow("Brief time", controlWidth = CONTROL_W) { TimeField(morning, { v -> if (v != null) set { it.copy(briefMorning = v) } }) }
        }
        if (morning.isNotEmpty() && Edition.money) SwitchRow("Include money", s.briefMoney != false, { on -> set { it.copy(briefMoney = on) } }, desc = "Amounts in the morning brief")
        SwitchRow("Evening nudge", evening.isNotEmpty(), { on -> set { it.copy(briefEvening = if (on) "20:30" else "") } }, desc = "What is still open today")
        if (evening.isNotEmpty()) SRow("Nudge time", controlWidth = CONTROL_W) {
            TimeField(evening, { v -> if (v != null) set { it.copy(briefEvening = v) } })
        }
        SwitchRow("Monthly review", s.monthReport != false, { on -> set { it.copy(monthReport = on) } }, desc = "A look back at last month, sent on the 1st")
    }
    access.Host()
}

/** Which things Lifora sends a reminder of. What is switched off still stands on the Notifications page. */
@Composable
internal fun RemindOfSection() {
    val app = LocalApp.current
    val st = appState()
    val quiet = st.settings.quiet.orEmpty()
    val turn by app.session.rings.changes.collectAsState()
    val google = remember(turn, st.googleCalendars) { app.session.rings.here && CalendarSync.active(st)?.remind == true }
    val all = Reminders.About.shown
    val on = all.count { it.name !in quiet }
    SFold("What $APP reminds you of", if (on == all.size) "All on" else if (on == 0) "All off" else "$on of ${all.size} on") {
        for (a in all) SwitchRow(a.label, a.name !in quiet, { on -> app.update { s -> s.copy(settings = s.settings.copy(quiet = (quiet - a.name + if (on) emptyList() else listOf(a.name)).ifEmpty { null })) } },
            desc = if (a == Reminders.About.TIMED && google) "Google Calendar reminds you of those it has" else a.desc)
        SBlock { Text("What you switch off still appears on the Notifications page in $APP.", style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
    }
}

/** The hours without reminders ([Reminders.quietHours]). */
@Composable
internal fun QuietHoursSection() {
    val app = LocalApp.current
    val s = appState().settings
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    SHead("Quiet hours")
    val from = s.quietFrom ?: Reminders.QUIET_FROM
    val to = s.quietTo ?: Reminders.QUIET_TO
    SCard {
        SwitchRow("No reminders in these hours", from.isNotEmpty(), { on -> set { it.copy(quietFrom = if (on) null else "") } }, desc = "They wait until the quiet hours end")
        if (from.isNotEmpty()) {
            SRow("Quiet from", controlWidth = CONTROL_W) { TimeField(from, { v -> if (v != null) set { it.copy(quietFrom = v) } }) }
            SRow("Quiet until", controlWidth = CONTROL_W) { TimeField(to, { v -> if (v != null) set { it.copy(quietTo = v) } }) }
            if (!Edition.money) SwitchRow("Except tasks with a time", s.quietTimed != true, { on -> set { it.copy(quietTimed = if (on) null else true) } }, desc = "Tasks and habits with a time still remind you, such as a 6 AM walk")
        }
    }
    if (from.isNotEmpty()) SNote(if (Reminders.quietHours(s) == null) "The quiet hours start and end at the same time, so no hour is quiet." else "A summary you set to a time in the quiet hours still comes then.")
}
