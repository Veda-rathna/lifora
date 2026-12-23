package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Settings > General: the rows only a phone has. */
@Composable
internal fun DeviceRows() {
    var widgets by remember { mutableStateOf(false) }
    if (widgets) WidgetsSheet { widgets = false }
    ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
}
