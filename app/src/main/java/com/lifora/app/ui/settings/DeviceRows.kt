package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.voice.openAppSettings

/** Settings > General: the rows only a phone has. */
@Composable
internal fun DeviceRows() {
    var widgets by remember { mutableStateOf(false) }
    if (widgets) WidgetsSheet { widgets = false }
    ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
}

/** The last row. Android installs and removes apps itself, so this opens its page for Lifora, which needs no permission. */
@Composable
internal fun DeviceLastRows() {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    if (ask) ExplainDialog(
        "Remove Lifora", "Android's page for Lifora opens next. Press Uninstall there. What is only on this phone goes with it; what is in your Google Drive stays.",
        "Continue", "Cancel", { ask = false; openAppSettings(ctx) }, { ask = false },
    )
    ActionRow("Remove Lifora", { ask = true }, desc = "Uninstall it from this phone", danger = true)
}
