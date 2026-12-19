package com.lifora.app.ui.settings

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.lifora.app.model.Settings
import com.lifora.app.notify.AlertState
import com.lifora.app.notify.rememberNotifyAccess
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/**
 * Settings > Notifications (inventory 8.2, `NotifySettings` in src/pages/SettingsMore.tsx). The section body only; the Settings
 * page draws the card and the heading. Every change is saved at once to `settings`.
 *
 * Not the same as the web: alerts are shown by the phone itself (no web push), so "Turn on" asks for the Android notification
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

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SettingRow(
            "Alerts on this device", stacked = true, desc =
            when (access.state) {
                AlertState.ON -> "On, even when Lifora is closed"
                AlertState.DENIED -> "Blocked on this phone"
                AlertState.OFF -> "Off"
            },
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                when (access.state) {
                    AlertState.OFF -> PrimaryButton("Turn on", access::turnOn)
                    AlertState.ON -> { SecondaryButton("Send test", access::sendTest); GhostButton("Turn off", access::turnOff) }
                    AlertState.DENIED -> SecondaryButton("How to allow", access::turnOn)
                }
            }
        }
        ToggleRow("Morning brief", morning.isNotEmpty(), { on -> set { it.copy(briefMorning = if (on) "07:30" else "") } }, sub = "Your day at a glance")
        if (morning.isNotEmpty()) SettingRow("Brief time", null) {
            TimeField(morning, { v -> if (v != null) set { it.copy(briefMorning = v) } })
        }
        ToggleRow("Include money", s.briefMoney != false, { on -> set { it.copy(briefMoney = on) } }, sub = "Spending and upcoming bills in the morning brief")
        ToggleRow("Evening nudge", evening.isNotEmpty(), { on -> set { it.copy(briefEvening = if (on) "20:30" else "") } }, sub = "What is still left for today")
        if (evening.isNotEmpty()) SettingRow("Nudge time", null) {
            TimeField(evening, { v -> if (v != null) set { it.copy(briefEvening = v) } })
        }
        SettingRow("Finish early", "Days before a deadline to aim for") {
            NumberField(s.bufferDays ?: 2, { v -> set { it.copy(bufferDays = v ?: 2) } }, label = null, min = 0, max = 30, unit = "days")
        }
        SettingRow("Alert before timed tasks", "How early the alert comes") {
            NumberField(s.leadMin ?: 15, { v -> set { it.copy(leadMin = v ?: 15) } }, label = null, min = 0, max = 240, step = 5, unit = "min")
        }
        Text(
            "Quiet hours: no alerts from 10 PM to 7 AM (${s.timezone?.takeIf { it.isNotBlank() } ?: "your time zone"}).",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.sm),
        )
    }
    access.Host()
}

/** Label and one-line description on the left, the control on the right; a [wide] control drops below the text on narrow phones. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingRow(label: String, desc: String?, stacked: Boolean = false, control: @Composable () -> Unit) {
    // same layout as the other Settings rows (SRow): control on the right when there is room, under the text on phones
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val below = stacked || maxWidth < 368.dp
        val text: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        val pad = Modifier.fillMaxWidth().heightIn(min = Space.row).padding(vertical = Space.xs)
        if (below) Column(pad, verticalArrangement = Arrangement.spacedBy(Space.sm)) { text(Modifier.fillMaxWidth()); Box(if (stacked) Modifier else Modifier.widthIn(max = CONTROL_W).fillMaxWidth()) { control() } }
        else Row(pad, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            text(Modifier.weight(1f)); Box(Modifier.width(CONTROL_W)) { control() }
        }
    }
}
