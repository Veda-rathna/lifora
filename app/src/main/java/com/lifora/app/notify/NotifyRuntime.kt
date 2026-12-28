package com.lifora.app.notify

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lifora.app.LiforaApplication
import com.lifora.app.data.Session
import com.lifora.app.model.State
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Started once from [LiforaApplication]: creates the channels, keeps the reminder alarms in step with the data
 * (a moment after every change, and when the app or the phone starts) and sets the 6-hourly refresh job.
 */
object NotifyRuntime {
    /** How long after the last change the alarms are recomputed. */
    const val DEBOUNCE_MS = 1500L
    const val PERIODIC_WORK = "lifora.reminders.refresh"

    private var scope: CoroutineScope? = null

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start(app: Application, session: Session, debounceMs: Long = DEBOUNCE_MS) {
        session.onGone = { out -> clear(app, if (out) null else currentState(app)) }
        if (scope != null) return
        Notifier.createChannels(app)
        runCatching { enqueuePeriodic(app) }
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = s
        val scheduler = ReminderScheduler(app)
        s.launch { session.emptied.collect { clear(app, currentState(app)) } }
        s.launch {
            val states: Flow<State?> = session.auth.flatMapLatest { a ->
                when (a) {
                    is Session.Auth.SignedIn -> combine(a.store.seen, session.rings.changes) { st, _ -> st }.debounce(debounceMs)
                    Session.Auth.SignedOut -> flowOf(null)
                }
            }
            // the timer's pill is a window: only the main thread may take it away
            states.collect { if (it == null) s.launch(Dispatchers.Main) { FocusLive.hide(app) }; runCatching { scheduler.reschedule(it) } }
        }
    }

    /** The data is gone: first the alarms, so none goes off meanwhile, then what is on the screen already. */
    private fun clear(context: Context, st: State?) {
        runCatching { ReminderScheduler(context).reschedule(st) }
        runCatching { Notifier.clear(context) }
    }

    /** For tests: forget the running collector so [start] can run again. */
    @Synchronized
    internal fun stop() { scope?.let { (it.coroutineContext[kotlinx.coroutines.Job])?.cancel() }; scope = null }

    /** The saved copy of the signed-in person's data, or null when signed out or not known yet. */
    fun currentState(context: Context): State? =
        ((context.applicationContext as? LiforaApplication)?.session?.auth?.value as? Session.Auth.SignedIn)?.store?.seen?.value

    /** Recomputes the alarms right now from what is saved (after turning alerts on or off). */
    fun rescheduleNow(context: Context) {
        runCatching { ReminderScheduler(context).reschedule(currentState(context)) }
    }

    private fun enqueuePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
