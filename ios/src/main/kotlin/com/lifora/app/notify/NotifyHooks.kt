package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.lifora.app.ui.shell.AppController

/** What the signed-in app does for notifications: opens the links of tapped ones and of the widgets, and hands the end of the focus timer to the iPhone. */
@Composable
fun NotifyHooks(app: AppController) {
    LaunchedEffect(app) {
        OpenLinks.pending.collect { url ->
            if (url != null) { OpenLinks.pending.value = null; app.awaitScreens(); OpenLinks.open(app, url) }
        }
    }
    LaunchedEffect(app) {
        snapshotFlow { app.focus.timer }.collect { t -> PhoneNotes.focus(t, app.state.settings, app.state.tasks.find { it.id == t.taskId }) }
    }
    AppJobs(app)
}
