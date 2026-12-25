package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.lifora.app.data.GoogleRings
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.shell.AppController
import kotlinx.coroutines.delay

/** What the signed-in app does for notifications while it runs, also when its window is closed and only the tray icon is left. */
@Composable
fun NotifyHooks(app: AppController) {
    val ctx = platformContext
    DisposableEffect(app) {
        app.focus.onNotify = { title, body -> if (ReminderLog(ctx).enabled) SystemNotes.show(title, body) }
        onDispose { app.focus.onNotify = null }
    }
    LaunchedEffect(app) {
        while (true) { DesktopReminders.showDue(ctx, app); delay(15_000) }
    }
    AppJobs(app)
}

/** Shows the reminders whose time has come. The same rules as on the phone choose them ([Reminders]); here they are looked up instead of set as alarms. */
object DesktopReminders {
    fun due(st: com.lifora.app.model.State, log: ReminderLog, now: Long, rings: GoogleRings? = null): List<Reminders.Reminder> =
        if (!log.enabled) emptyList() else Reminders.compute(st, now, log.firedKeys(now), google = rings?.of(st, Reminders.zoneOf(st))).filter { it.atMs <= now + Reminders.SOON_MS }

    fun showDue(ctx: PlatformContext, app: AppController, now: Long = System.currentTimeMillis(), show: (Reminders.Reminder) -> Boolean = { SystemNotes.show(it.title, it.body) }) {
        val log = ReminderLog(ctx)
        for (r in due(app.seen, log, now, app.session.rings)) if (show(r)) log.markFired(r.alsoMark + r.key, now)
    }
}
