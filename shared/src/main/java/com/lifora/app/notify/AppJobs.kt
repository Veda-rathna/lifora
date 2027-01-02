package com.lifora.app.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Edition
import com.lifora.app.domain.Engine
import com.lifora.app.domain.NetWorth
import com.lifora.app.ui.shell.AppController
import kotlinx.coroutines.delay
import java.time.ZoneId

/**
 * Jobs the web app runs while it is open (src/App.tsx, docs/inventory.md 0.3): 400 ms after start, every 60 s and when the
 * app comes back to the front:
 *  - the time zone setting follows the phone;
 *  - autopay bills and renewals whose date has come are recorded (toast "Recorded as paid: ...");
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
        // what is saved about money in Lifora rests; the app Money catches up when it opens it
        val paid = if (Edition.money) Bills.processAutopay(app.state, ref) else null
        if (paid != null && paid.paid.isNotEmpty()) {
            // a hidden bill is paid without saying so
            val said = Bills.processAutopay(app.seen, ref).paid
            app.update { it.copy(subscriptions = paid.state.subscriptions, tasks = paid.state.tasks, manualExpenses = paid.state.manualExpenses) }
            if (said.isNotEmpty()) app.toast(if (said.size == 1) "Recorded as paid: ${said[0].name}" else "Recorded as paid: ${said.size} payments")
        }
        val fresh = Engine.generateNotifications(app.seen, ref)
        if (fresh.isNotEmpty()) app.update { it.copy(notifications = (fresh + it.notifications).take(300)) }
    }

    fun snapshotOnce(app: AppController, ref: String = Dates.today()) {
        if (!Edition.money) return
        val snap = NetWorth.snapshotIfDue(app.state, ref) ?: return
        app.update { st -> if (st.netWorthSnaps.any { it.id == snap.id }) st else st.copy(netWorthSnaps = st.netWorthSnaps + snap) }
    }
}
