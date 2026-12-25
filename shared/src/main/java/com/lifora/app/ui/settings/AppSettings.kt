package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

/** Settings > Widgets and voice (phones) or Window and shortcuts (computers): what only this device has. */
@Composable
fun AppSettings() {
    val app = LocalApp.current
    SCard {
        DeviceRows()
        if (!IS_COMPUTER) SRow("Voice language", desc = "What you speak to add things", controlWidth = CONTROL_W) {
            SelectField(
                listOf("en-IN" to "English (India)", "ta-IN" to "Tamil"), appState().settings.voiceLang ?: "en-IN",
                { v -> app.update { it.copy(settings = it.settings.copy(voiceLang = v)) } }, sheetTitle = "Voice language",
            )
        }
    }
}
