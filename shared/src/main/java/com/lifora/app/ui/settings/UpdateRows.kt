package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.Updater
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Updates
import kotlinx.coroutines.launch

/** Settings > About and updates: new versions of Lifora. Not in an app that a store keeps up to date. */
@Composable
internal fun UpdateRows() {
    if (!Updater.on) return
    val app = LocalApp.current
    val ctx = platformContext
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(Updates.auto(app.prefs)) }
    val v = Updates.found
    val now = when {
        v == null -> if (Updates.looking) "Looking for a new version" else if (Updates.newest) "This is the newest version ($APP_VERSION)" else "This is version $APP_VERSION"
        Updates.step == Updates.Step.LOADING -> "Downloading ${v.version}, ${Updates.percent} %"
        Updates.step == Updates.Step.INSTALLING -> "Installing ${v.version}"
        Updates.step == Updates.Step.WAITING -> "${v.version} is ready"
        else -> "Version ${v.version} is ready, this is $APP_VERSION"
    }
    SRow("Updates", desc = now) {
        if (v != null) SecondaryButton("Update", { Updates.press(ctx) }, enabled = Updates.step == Updates.Step.READY)
        else SecondaryButton("Check now", { scope.launch { Updates.look(aloud = true) } }, enabled = !Updates.looking)
    }
    SwitchRow("Look for updates by itself", auto, { auto = it; Updates.setAuto(app.prefs, it) }, desc = "Asks GitHub, where Lifora is published. Nothing about you is sent")
}
