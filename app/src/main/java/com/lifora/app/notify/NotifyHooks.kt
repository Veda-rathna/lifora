package com.lifora.app.notify

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.NetWorth
import com.lifora.app.ui.shell.AppController
import com.lifora.app.widget.FocusRemote
import com.lifora.app.widget.Widgets
import kotlinx.coroutines.delay
import java.time.ZoneId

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

/**
 * Jobs the web app runs while it is open (src/App.tsx, docs/inventory.md 0.3): 400 ms after start, every 60 s and when the
 * app comes back to the front:
 *  - the time zone setting follows the phone;
 *  - autopay bills and renewals whose date has come are recorded (toast "Autopay recorded: ...");
 *  - new in-app notifications (the Notifications page) are generated, newest first, at most 300.
 * Once per run: last month's net worth snapshot. (Reminders on the lock screen come from [ReminderScheduler], not from here.)
 */
@Composable
fun AppJobs(app: AppController) {
    LaunchedEffect(app) {
        delay(400)
        AppJobsRun.snapshotOnce(app)
        while (true) {
            AppJobsRun.tick(app)
            delay(60_000)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { AppJobsRun.tick(app) }
}

/** The work of one tick, apart from the Compose plumbing so it can be tested. */
object AppJobsRun {
    fun tick(app: AppController, ref: String = Dates.today(), zone: String = ZoneId.systemDefault().id) {
        if (app.state.settings.timezone != zone) app.update { it.copy(settings = it.settings.copy(timezone = zone)) }
        val paid = Bills.processAutopay(app.state, ref)
        if (paid.paid.isNotEmpty()) {
            app.update { it.copy(subscriptions = paid.state.subscriptions, tasks = paid.state.tasks) }
            app.toast(if (paid.paid.size == 1) "Autopay recorded: ${paid.paid[0].name}" else "Autopay recorded for ${paid.paid.size} bills")
        }
        val fresh = Engine.generateNotifications(app.state, ref)
        if (fresh.isNotEmpty()) app.update { it.copy(notifications = (fresh + it.notifications).take(300)) }
    }

    fun snapshotOnce(app: AppController, ref: String = Dates.today()) {
        val snap = NetWorth.snapshotIfDue(app.state, ref) ?: return
        app.update { st -> if (st.netWorthSnaps.any { it.id == snap.id }) st else st.copy(netWorthSnaps = st.netWorthSnaps + snap) }
    }
}
