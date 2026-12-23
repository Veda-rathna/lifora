package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.model.Settings
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.guide.GuideLauncher
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

private val CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED", "SGD", "AUD", "CAD", "LKR", "MYR")

/**
 * Settings > General: currency, App and Extras (SettingsMore.tsx AppSettings). The install row of the web is left out: the app is always installed.
 */
@Composable
fun AppSettings() {
    val app = LocalApp.current
    val s = appState().settings
    fun set(f: (Settings) -> Settings) = app.update { it.copy(settings = f(it.settings)) }
    var widgets by remember { mutableStateOf(false) }
    if (widgets) WidgetsSheet { widgets = false }
    SCard {
        SRow("Currency", controlWidth = CONTROL_W) {
            SelectField(CURRENCIES.map { it to it }, s.currency, { v -> set { it.copy(currency = v) } }, sheetTitle = "Currency")
        }
        ActionRow("Home screen widgets", { widgets = true }, desc = "Today, habits, bills and more")
        SRow("Quick guide") {
            SecondaryButton("Show guide", {
                set { it.copy(guideDone = false, guideStep = 0) }
                GuideLauncher.open()
            })
        }
        SRow("Voice language", desc = "Tamil is saved as a plain task", controlWidth = CONTROL_W) {
            SelectField(listOf("en-IN" to "English (India)", "ta-IN" to "Tamil"), s.voiceLang ?: "en-IN", { v -> set { it.copy(voiceLang = v) } }, sheetTitle = "Voice language")
        }
    }
    SHead("Extras")
    SCard {
        SwitchRow("Estimate asset values", s.netWorthDepreciation != false, { on -> set { it.copy(netWorthDepreciation = on) } }, desc = "Lower values as assets get older")
        SwitchRow("Life area nudges", s.areaNudge != false, { on -> set { it.copy(areaNudge = on) } }, desc = "A reminder when an area has been quiet for a while")
        SwitchRow("Monthly review", s.monthReport != false, { on -> set { it.copy(monthReport = on) } }, desc = "A look back at last month, sent on the 1st")
    }
}
