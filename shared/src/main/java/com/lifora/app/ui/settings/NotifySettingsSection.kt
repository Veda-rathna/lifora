package com.lifora.app.ui.settings

import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
 * Settings > Notifications (inventory 8.2, `NotifySettings` in src/pages/SettingsMore.tsx). The section body only; the Settings
 * page draws the card and the heading. Every change is saved at once to `settings`.
 *
 * Not the same as the web: alerts are shown by the phone itself (no web push), so the switch asks for the Android notification
 * permission, "Send test" shows a test notification here, and "How to allow" opens the phone's notification settings.
 */
@Composable
fun NotifySettingsSection() {
    val app = LocalApp.current
    val st = appState()
    val s = st.settings
    val access = rememberNotifyAccess()
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }

    val morning = s.briefMorning ?: "07:30"
    val evening = s.briefEvening ?: ""

    Column(Modifier.fillMaxWidth()) {
        SwitchRow("Alerts on this device", access.state == AlertState.ON, { on -> if (on) access.turnOn() else access.turnOff() },
            desc = if (access.state == AlertState.DENIED) "Blocked on this $DEVICE" else null)
        when (access.state) {
            AlertState.ON -> ActionRow("Send test", access::sendTest)
            AlertState.DENIED -> ActionRow("How to allow", access::turnOn)
            AlertState.OFF -> {}
        }
        SwitchRow("Morning brief", morning.isNotEmpty(), { on -> set { it.copy(briefMorning = if (on) "07:30" else "") } })
        if (morning.isNotEmpty()) SRow("Brief time", controlWidth = CONTROL_W) {
            TimeField(morning, { v -> if (v != null) set { it.copy(briefMorning = v) } })
        }
        SwitchRow("Include money", s.briefMoney != false, { on -> set { it.copy(briefMoney = on) } })
        SwitchRow("Evening nudge", evening.isNotEmpty(), { on -> set { it.copy(briefEvening = if (on) "20:30" else "") } })
        if (evening.isNotEmpty()) SRow("Nudge time", controlWidth = CONTROL_W) {
            TimeField(evening, { v -> if (v != null) set { it.copy(briefEvening = v) } })
        }
        SRow("Finish early", desc = "Before deadlines", controlWidth = CONTROL_W) {
            SStepper(s.bufferDays ?: 2, { v -> set { it.copy(bufferDays = v) } }, min = 0, max = 30, unit = "days")
        }
        SRow("Alert before timed tasks", controlWidth = CONTROL_W) {
            SStepper(s.leadMin ?: Reminders.LEAD_MIN, { v -> set { it.copy(leadMin = v) } }, min = 0, max = 240, step = 5, unit = "min")
        }
        Text(
            "Quiet hours: no alerts from 10 PM to 7 AM (${s.timezone?.takeIf { it.isNotBlank() } ?: "your time zone"}).",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.fillMaxWidth().topLine().padding(vertical = Space.md),
        )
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
    SHead("What Lifora reminds you of")
    SCard {
        for (a in Reminders.About.entries) SwitchRow(a.label, a.name !in quiet, { on -> app.update { s -> s.copy(settings = s.settings.copy(quiet = (quiet - a.name + if (on) emptyList() else listOf(a.name)).ifEmpty { null })) } },
            desc = if (a == Reminders.About.TIMED && google) "Google Calendar reminds you of those it has" else a.desc)
    }
    SNote("What you switch off still appears on the Notifications page in Lifora.")
}
