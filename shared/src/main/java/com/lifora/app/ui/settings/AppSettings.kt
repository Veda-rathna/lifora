package com.lifora.app.ui.settings

import com.lifora.app.domain.Edition
import androidx.compose.runtime.Composable
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.CALM_AFTER
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

/** Settings > Widgets and voice (phones) or Window and shortcuts (computers): what only this device has. */
@Composable
fun AppSettings() {
    val app = LocalApp.current
    SCard {
        DeviceRows()
        if (!Edition.money) SwitchRow(ALWAYS_ON, app.calm.auto, app.calm::allow, desc = "On the Focus page, $CALM_AFTER seconds after the last touch" + if (IS_COMPUTER) "" else ". The screen stays on")
        if (!IS_COMPUTER) SRow("Voice language", desc = "What you speak to add things", controlWidth = CONTROL_W) {
            SelectField(
                listOf("en-IN" to "English (India)", "ta-IN" to "Tamil"), appState().settings.voiceLang ?: "en-IN",
                { v -> app.update { it.copy(settings = it.settings.copy(voiceLang = v)) } }, sheetTitle = "Voice language",
            )
        }
    }
}
