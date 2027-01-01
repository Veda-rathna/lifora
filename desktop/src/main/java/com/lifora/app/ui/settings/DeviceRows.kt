package com.lifora.app.ui.settings

import androidx.compose.ui.unit.dp
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.keyText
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

/** The options only this kind of device has, for the search of Settings ([OPTIONS]). */
internal val DEVICE_OPTIONS: List<Option> get() = listOfNotNull(
    Option(SPage.ASSISTANTS, "What assistants may use", "ai allow permission money tasks habits read delete"),
    Option(SPage.GENERAL, "Size on the screen", "zoom bigger larger smaller text font"),
    Option(SPage.GENERAL, "Keep running when closed", "tray dock background").takeIf { hasTray || IS_MAC },
    Option(SPage.GENERAL, "Start with the computer", "startup boot open").takeIf { Startup.program != null },
    Option(SPage.GENERAL, "Keyboard shortcuts", "keys"),
)

/** Settings > Window and shortcuts: the rows only a computer has. */
@Composable
internal fun DeviceRows() {
    val app = LocalApp.current
    var keep by remember { mutableStateOf(app.prefs.get(KEEP_RUNNING) != "0") }
    var start by remember { mutableStateOf(Startup.on) }
    var keys by remember { mutableStateOf(false) }
    SRow("Size on the screen", desc = keyText("Ctrl++") + " and " + keyText("Ctrl+-") + " change it too", controlWidth = 120.dp) {
        SelectField(Zoom.STEPS.map { "$it" to "$it %" }, "${Zoom.percent}", { Zoom.set(app.prefs, it.toInt()) }, sheetTitle = "Size on the screen")
    }
    if (hasTray || IS_MAC) SwitchRow("Keep running when closed", keep, { keep = it; app.prefs.set(KEEP_RUNNING, if (it) null else "0") }, desc = if (IS_MAC) "Lifora stays in the Dock, so reminders still come" else "Lifora stays in the tray, so reminders still come")
    if (Startup.program != null) SwitchRow("Start with the computer", start, { Startup.on = it; start = Startup.on }, desc = if (IS_MAC) "Quietly, without its window" else if (hasTray) "Quietly, in the tray" else null)
    ActionRow("Keyboard shortcuts", { keys = true })
    if (keys) ShortcutsDialog { keys = false }
}

/** Only on the phones: a computer's installer removes Lifora itself (desktop/installer). */
@Composable
internal fun DeviceLastRows() {}
