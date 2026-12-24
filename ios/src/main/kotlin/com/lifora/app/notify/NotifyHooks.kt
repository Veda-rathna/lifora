package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusHand

/** What the signed-in app does for notifications: opens the links of tapped ones and of the widgets, and hands the focus timer to the iPhone: its end as a notification, its time to the Dynamic Island. */
@Composable
fun NotifyHooks(app: AppController) {
    val ctx = platformContext
    LaunchedEffect(app) {
        OpenLinks.pending.collect { url ->
            if (url != null) { OpenLinks.pending.value = null; app.awaitScreens(); OpenLinks.open(app, url) }
        }
    }
    LaunchedEffect(app) {
        // a new main colour goes to the Dynamic Island too
        snapshotFlow { app.focus.timer to FocusIsland.tint(app.focus.timer) }.collect { (t, _) ->
            val task = app.state.tasks.find { it.id == t.taskId }
            PhoneNotes.focus(t, app.state.settings, task)
            FocusIsland.sync(ctx, t, app.state.settings, task)
        }
    }
    DisposableEffect(app) {
        FocusHand.live = app.focus
        // the pages only go when the person signs out
        onDispose { if (FocusHand.live === app.focus) FocusHand.live = null; FocusIsland.hide(ctx) }
    }
    AppJobs(app)
}
