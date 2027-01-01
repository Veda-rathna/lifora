package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.DEVICE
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
    var tests by remember { mutableStateOf(Updates.tests(app.prefs)) }
    val test = remember { ReleaseNotes.isTest(APP_VERSION) }
    val here = if (test) "test version $APP_VERSION" else "version $APP_VERSION"
    val v = Updates.found
    val now = when {
        v == null -> if (Updates.looking) "Looking for a new version" else if (!Updates.newest) "This is $here" else if (test) "This is $here, and nothing newer is out" else "This is the newest version ($APP_VERSION)"
        Updates.step == Updates.Step.LOADING -> "Downloading ${v.version}, ${Updates.percent} %"
        Updates.step == Updates.Step.INSTALLING -> "Installing ${v.version}"
        Updates.step == Updates.Step.WAITING -> "${v.version} is ready"
        else -> "${if (v.test) "Test version" else "Version"} ${v.version} is ready, this is $APP_VERSION"
    }
    SRow("Updates", desc = now) {
        if (v != null) SecondaryButton("Update", { Updates.press(ctx) }, enabled = Updates.step == Updates.Step.READY)
        else SecondaryButton("Check now", { scope.launch { Updates.look(app.prefs, aloud = true) } }, enabled = !Updates.looking)
    }
    SwitchRow("Look for updates by itself", auto, { auto = it; Updates.setAuto(app.prefs, it) }, desc = "Asks GitHub, where $APP is published. Nothing about you is sent")
    SwitchRow(TEST_VERSIONS, tests, { tests = it; Updates.setTests(app.prefs, it) }, desc = "Try new things on this $DEVICE before everybody else. They may have faults")
}

/** The name of the switch, also in the search of Settings. */
internal const val TEST_VERSIONS = "Test versions"
