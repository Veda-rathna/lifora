package com.lifora.app.ui.settings

import com.lifora.app.platform.DEVICE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.notify.FocusOver
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.voice.openAppSettings

/** Settings > General: the rows only a phone has. */
@Composable
internal fun DeviceRows() {
    var widgets by remember { mutableStateOf(false) }
    if (widgets) WidgetsSheet { widgets = false }
    ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
    FocusOverRow()
}

/** The timer over other apps. Android's permission is only asked for here, by the person who wants it. */
@Composable
private fun FocusOverRow() {
    val ctx = LocalContext.current
    var wanted by remember { mutableStateOf(FocusOver.wanted(ctx)) }
    var allowed by remember { mutableStateOf(FocusOver.allowed(ctx)) }
    var ask by remember { mutableStateOf(false) }
    // back from Android's page
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = FocusOver.allowed(ctx) }
    fun set(on: Boolean) { FocusOver.set(ctx, on); wanted = on }
    if (ask) ExplainDialog(
        "Timer over other apps", "Android asks for this on its own page. Find Lifora there and allow \"Display over other apps\", then come back. Lifora only shows its focus timer with it.",
        "Continue", "Not now", { ask = false; set(true); FocusOver.askAndroid(ctx) }, { ask = false },
    )
    SwitchRow("Focus timer over other apps", wanted && allowed, { on -> if (on && !allowed) ask = true else set(on) }, desc = "A small pill at the top while the timer runs")
}

/** The last row. Android installs and removes apps itself, so this opens its page for Lifora, which needs no permission. */
@Composable
internal fun DeviceLastRows() {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    if (ask) ExplainDialog(
        "Remove Lifora", "Android's page for Lifora opens next. Press Uninstall there. What is only on this $DEVICE goes with it; what is in your Google Drive stays.",
        "Continue", "Cancel", { ask = false; openAppSettings(ctx) }, { ask = false },
    )
    ActionRow("Remove Lifora", { ask = true }, desc = "Uninstall it from this $DEVICE", danger = true)
}
