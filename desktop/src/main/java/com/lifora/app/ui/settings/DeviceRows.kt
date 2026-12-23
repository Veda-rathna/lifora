package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.hasTray
import com.lifora.app.platform.Startup
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShortcutsDialog

/** UiPrefs: "0" when closing the window ends Lifora. */
const val KEEP_RUNNING = "desktop.keepRunning"

/** Settings > General: the rows only a computer has. */
@Composable
internal fun DeviceRows() {
    val app = LocalApp.current
    var keep by remember { mutableStateOf(app.prefs.get(KEEP_RUNNING) != "0") }
    var start by remember { mutableStateOf(Startup.on) }
    var keys by remember { mutableStateOf(false) }
    if (hasTray) SwitchRow("Keep running when closed", keep, { keep = it; app.prefs.set(KEEP_RUNNING, if (it) null else "0") }, desc = "Lifora stays in the tray, so reminders still come")
    if (Startup.program != null) SwitchRow("Start with the computer", start, { Startup.on = it; start = Startup.on }, desc = if (hasTray) "Quietly, in the tray" else null)
    ActionRow("Keyboard shortcuts", { keys = true })
    if (keys) ShortcutsDialog { keys = false }
}
