package com.lifora.app.notify

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

private const val ASKED = "lifora.focus.asked"

/**
 * What the signed-in app does for notifications, in one call from AppShell:
 *  - opens the link of a tapped notification (`lifora.open`);
 *  - sets the focus timer's end alarm and shows its notifications (the running time, the end);
 *  - runs the jobs the web app runs while it is open (see [AppJobs]).
 */
@Composable
fun NotifyHooks(app: AppController) {
    val ctx = LocalContext.current.applicationContext

    LaunchedEffect(app) {
        OpenLinks.pending.collect { url ->
            if (url != null) { OpenLinks.pending.value = null; app.awaitScreens(); OpenLinks.open(app, url) }
        }
    }

    val st by rememberUpdatedState(app.seen)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { app.focus.timer.let { t -> FocusLive.sync(ctx, t, app.state.settings, app.seen.tasks.find { it.id == t.taskId }) }; NotifyRuntime.rescheduleNow(ctx) }
    }
    DisposableEffect(app) {
        FocusRemote.live = app.focus
        app.focus.onNotify = { title, body -> FocusAlarm.notifyFinished(ctx, FocusAlarm.armedKey, title, body) }
        onDispose { app.focus.onNotify = null; if (FocusRemote.live === app.focus) FocusRemote.live = null }
    }
    LaunchedEffect(app) {
        snapshotFlow { app.focus.timer }.collect { t ->
            val task = st.tasks.find { it.id == t.taskId }
            FocusAlarm.sync(ctx, t, st.settings, task)
            if (t.running && Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(ctx) && app.prefs.get(ASKED) == null) {
                // without it the timer cannot be seen outside Lifora; asked once, at the moment it is needed
                app.prefs.set(ASKED, "1"); ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            FocusLive.sync(ctx, t, st.settings, task)
            Widgets.refreshSoon(ctx)
        }
    }

    AppJobs(app)
}
