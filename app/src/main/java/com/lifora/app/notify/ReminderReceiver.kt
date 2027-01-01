package com.lifora.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifora.app.core.LiforaJson
import com.lifora.app.data.GoogleRings
import com.lifora.app.notify.Reminders.Kind
import com.lifora.app.notify.Reminders.Reminder

/** An alarm for one reminder went off: show the notification (the text is refreshed from the saved data first). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val r = read(intent) ?: return
        val log = ReminderLog(context)
        if (!log.enabled || !log.claim(r.key)) return
        log.markFired(r.alsoMark)
        val shown = fresh(context, r, log) ?: return
        Notifier.show(context, Notifier.channelFor(shown.kind), shown.tag, shown.title, shown.body, shown.url, ReminderActionReceiver.buttons(context, shown), item = shown.item)
    }

    /**
     * The reminder as it is now. A timed task that was finished or moved since the alarm was set is dropped (null);
     * the brief text is rebuilt from the latest saved data.
     */
    private fun fresh(context: Context, r: Reminder, log: ReminderLog): Reminder? {
        val st = NotifyRuntime.currentState(context) ?: return r
        if (r.first != null) return r.takeIf { ReminderActions.holds(st, it) }
        val now = System.currentTimeMillis()
        val again = try { Reminders.compute(st, now - 1, log.firedKeys(now) - r.key, google = GoogleRings(context).of(st, Reminders.zoneOf(st))).firstOrNull { it.key == r.key } } catch (_: Exception) { return r }
        return when {
            again != null -> again.copy(atMs = r.atMs)
            r.kind == Kind.START || r.kind == Kind.EVENING -> null
            else -> r
        }
    }

    companion object {
        const val ACTION = "com.lifora.app.REMINDER"
        const val EXTRA = "reminder"

        fun intent(context: Context, r: Reminder): Intent =
            Alarms.intent(context, ReminderReceiver::class.java, ACTION, r.key)
                .putExtra(EXTRA, LiforaJson.encodeToString(Reminder.serializer(), r))

        fun read(i: Intent): Reminder? = i.getStringExtra(EXTRA)?.let { runCatching { LiforaJson.decodeFromString(Reminder.serializer(), it) }.getOrNull() }
    }
}
