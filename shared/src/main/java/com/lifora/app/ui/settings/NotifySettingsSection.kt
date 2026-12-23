package com.lifora.app.ui.settings

import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lifora.app.model.Settings
import com.lifora.app.notify.AlertState
import com.lifora.app.notify.rememberNotifyAccess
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

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        ToggleRow("Alerts on this device", access.state == AlertState.ON, { on -> if (on) access.turnOn() else access.turnOff() },
            sub = if (access.state == AlertState.DENIED) "Blocked on this $DEVICE" else null)
        when (access.state) {
            AlertState.ON -> ActionRow("Send test", access::sendTest, line = false)
            AlertState.DENIED -> ActionRow("How to allow", access::turnOn, line = false)
            AlertState.OFF -> {}
        }
        ToggleRow("Morning brief", morning.isNotEmpty(), { on -> set { it.copy(briefMorning = if (on) "07:30" else "") } })
        if (morning.isNotEmpty()) SRow("Brief time", controlWidth = CONTROL_W, line = false) {
            TimeField(morning, { v -> if (v != null) set { it.copy(briefMorning = v) } })
        }
        ToggleRow("Include money", s.briefMoney != false, { on -> set { it.copy(briefMoney = on) } })
        ToggleRow("Evening nudge", evening.isNotEmpty(), { on -> set { it.copy(briefEvening = if (on) "20:30" else "") } })
        if (evening.isNotEmpty()) SRow("Nudge time", controlWidth = CONTROL_W, line = false) {
            TimeField(evening, { v -> if (v != null) set { it.copy(briefEvening = v) } })
        }
        SRow("Finish early", desc = "Before deadlines", controlWidth = CONTROL_W, line = false) {
            SStepper(s.bufferDays ?: 2, { v -> set { it.copy(bufferDays = v) } }, min = 0, max = 30, unit = "days")
        }
        SRow("Alert before timed tasks", controlWidth = CONTROL_W, line = false) {
            SStepper(s.leadMin ?: 15, { v -> set { it.copy(leadMin = v) } }, min = 0, max = 240, step = 5, unit = "min")
        }
        Text(
            "Quiet hours: no alerts from 10 PM to 7 AM (${s.timezone?.takeIf { it.isNotBlank() } ?: "your time zone"}).",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(vertical = Space.sm),
        )
    }
    access.Host()
}
