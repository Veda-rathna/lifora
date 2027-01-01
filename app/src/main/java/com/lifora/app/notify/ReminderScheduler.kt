package com.lifora.app.notify

import android.content.Context
import com.lifora.app.data.GoogleRings
import com.lifora.app.model.State

/**
 * Keeps the phone's alarms in step with the data: works out the coming reminders ([ReminderActions.coming]) and sets one
 * alarm for each, cancelling those that no longer apply, and takes reminders of deleted items off the screen. Safe to call as often as needed.
 */
class ReminderScheduler(context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val ctx = context.applicationContext
    private val log = ReminderLog(ctx)

    /** Sets the alarms for [st]. Without data (signed out), or with alerts off or not allowed, every alarm is removed. */
    fun reschedule(st: State?): List<Reminders.Reminder> = synchronized(LOCK) { doReschedule(st) }

    private fun doReschedule(st: State?): List<Reminders.Reminder> {
        val am = Alarms.manager(ctx)
        val wanted = if (st == null || !log.enabled || !Notifier.allowed(ctx)) emptyList()
        else ReminderActions.coming(st, now(), log, google = GoogleRings(ctx).of(st, Reminders.zoneOf(st))).take(MAX_ALARMS)
        val keys = wanted.map { it.key }.toSet()
        for (old in log.scheduled - keys) cancel(am, old)
        for (r in wanted) {
            val pi = Alarms.pending(ctx, ReminderReceiver.intent(ctx, r), r.key, create = true)!!
            Alarms.set(am, r.atMs, pi)
        }
        log.scheduled = keys
        if (st != null) runCatching { Notifier.dropGone(ctx, st) }
        return wanted
    }

    fun cancelAll() = reschedule(null)

    private fun cancel(am: android.app.AlarmManager, key: String) {
        val pi = Alarms.pending(ctx, Alarms.intent(ctx, ReminderReceiver::class.java, ReminderReceiver.ACTION, key), key, create = false) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    companion object {
        /** One lock for every scheduler (the data watcher, the refresh job, Settings): each reads and rewrites the list of set alarms. */
        private val LOCK = Any()

        /** Android allows 500 alarms per app; reminders for the next two days are far fewer. */
        const val MAX_ALARMS = 60
    }
}
