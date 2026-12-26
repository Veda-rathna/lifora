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
import com.lifora.app.notify.FocusOverAsk
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.voice.openAppSettings

/** The options only this kind of device has, for the search of Settings ([OPTIONS]). */
internal val DEVICE_OPTIONS: List<Option> get() = listOf(
    Option(SPage.GENERAL, "Home screen widgets", "widget"),
    Option(SPage.GENERAL, "Quick Settings buttons", "tile panel notification shade pull down control"),
    Option(SPage.GENERAL, "Focus timer over other apps", "floating pill bubble"),
    Option(SPage.GENERAL, "Voice language", "speak speech microphone tamil english"),
    Option(SPage.ABOUT, "Remove Lifora", "uninstall delete app"),
)

/** Settings > Widgets and voice: the rows only an Android phone has. */
@Composable
internal fun DeviceRows() {
    var widgets by remember { mutableStateOf(false) }
    if (widgets) WidgetsSheet { widgets = false }
    ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
    var tiles by remember { mutableStateOf(false) }
    if (tiles) TilesSheet { tiles = false }
    ActionRow("Quick Settings buttons", { tiles = true }, desc = "Add an expense or start the timer from the panel at the top")
    FocusOverRow()
}

/** The timer over other apps. Lifora also offers it when the first timer is started. */
@Composable
private fun FocusOverRow() {
    val ctx = LocalContext.current
    var wanted by remember { mutableStateOf(FocusOver.wanted(ctx)) }
    var allowed by remember { mutableStateOf(FocusOver.allowed(ctx)) }
    var ask by remember { mutableStateOf(false) }
    // back from Android's page
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = FocusOver.allowed(ctx) }
    fun set(on: Boolean) { FocusOver.set(ctx, on); wanted = on }
    if (ask) FocusOverAsk({ ask = false; set(true); FocusOver.askAndroid(ctx) }) { ask = false }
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

/** Settings > AI assistants. Only a computer has that page ([SPage.shown]). */
@Composable
internal fun AssistantSettings() {}
