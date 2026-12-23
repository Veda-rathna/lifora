package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.lifora.app.ui.shell.AppController
import com.lifora.app.widget.FocusRemote
import com.lifora.app.widget.Widgets

/**
 * What the signed-in app does for notifications, in one call from AppShell:
 *  - opens the link of a tapped notification (`lifora.open`);
 *  - sets the focus timer's end alarm and shows its notification;
 *  - runs the jobs the web app runs while it is open (see [AppJobs]).
 */
@Composable
fun NotifyHooks(app: AppController) {
    val ctx = LocalContext.current.applicationContext

    LaunchedEffect(app) {
        OpenLinks.pending.collect { url ->
            if (url != null) { OpenLinks.pending.value = null; OpenLinks.open(app, url) }
        }
    }

    val st by rememberUpdatedState(app.state)
    DisposableEffect(app) {
        FocusRemote.live = app.focus
        app.focus.onNotify = { title, body -> FocusAlarm.notifyFinished(ctx, FocusAlarm.armedKey, title, body) }
        onDispose { app.focus.onNotify = null; if (FocusRemote.live === app.focus) FocusRemote.live = null }
    }
    LaunchedEffect(app) {
        snapshotFlow { app.focus.timer }.collect { t ->
            FocusAlarm.sync(ctx, t, st.settings, st.tasks.find { it.id == t.taskId })
            Widgets.refreshSoon(ctx)
        }
    }

    AppJobs(app)
}
