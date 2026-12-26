package com.lifora.app.ui.settings

import com.lifora.app.platform.DEVICE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.ui.components.ExplainDialog

/** The options only this kind of device has, for the search of Settings ([OPTIONS]). */
internal val DEVICE_OPTIONS: List<Option> get() = listOf(
    Option(SPage.GENERAL, "Home screen widgets", "widget"),
    Option(SPage.GENERAL, "Control Center buttons", "quick settings panel lock screen action button swipe"),
    Option(SPage.GENERAL, "Voice language", "speak speech microphone tamil english"),
    Option(SPage.ABOUT, "Remove Lifora", "uninstall delete app"),
)

/** Settings > Widgets and voice: the rows only an iPhone has. Apple lets nobody but the person place a widget, so this says how. */
@Composable
internal fun DeviceRows() {
    var widgets by remember { mutableStateOf(false) }
    if (widgets) ExplainDialog(
        "Home screen widgets", "Hold an empty place on your home screen, tap Edit, then Add Widget, and search for Lifora. The small ones also fit on the lock screen: hold it and tap Customize.",
        "Done", null, { widgets = false }, { widgets = false },
    )
    ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
    var controls by remember { mutableStateOf(false) }
    if (controls) ExplainDialog(
        "Control Center buttons", "They need iOS 18 or newer. Swipe down from the top right corner, hold an empty place, tap Add a Control and search for Lifora. " +
            "They also fit at the bottom of the lock screen: hold it, tap Customize, then a button there.",
        "Done", null, { controls = false }, { controls = false },
    )
    ActionRow("Control Center buttons", { controls = true }, desc = "Add an expense or start the timer from any app")
}

/** The last row. An iPhone removes an app only from its home screen, so this says how. */
@Composable
internal fun DeviceLastRows() {
    var ask by remember { mutableStateOf(false) }
    if (ask) ExplainDialog(
        "Remove Lifora", "Hold Lifora's icon on your home screen, tap Remove App, then Delete App. What is only on this $DEVICE goes with it; what is in your Google Drive stays.",
        "Done", null, { ask = false }, { ask = false },
    )
    ActionRow("Remove Lifora", { ask = true }, desc = "How to delete it from this $DEVICE", danger = true)
}

/** Settings > AI assistants. Only a computer has that page ([SPage.shown]). */
@Composable
internal fun AssistantSettings() {}
