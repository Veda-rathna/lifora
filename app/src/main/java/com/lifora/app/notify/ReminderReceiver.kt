package com.lifora.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
        Notifier.show(context, Notifier.channelFor(shown.kind), shown.tag, shown.title, shown.body, shown.url)
    }

    /**
     * The reminder as it is now. A timed task that was finished or moved since the alarm was set is dropped (null);
     * the brief text is rebuilt from the latest saved data.
     */
    private fun fresh(context: Context, r: Reminder, log: ReminderLog): Reminder? {
        val st = NotifyRuntime.currentState(context) ?: return r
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

        fun intent(context: Context, r: Reminder): Intent =
            Alarms.intent(context, ReminderReceiver::class.java, ACTION, r.key)
                .putExtra("key", r.key).putExtra("kind", r.kind.name).putExtra("at", r.atMs)
                .putExtra("title", r.title).putExtra("body", r.body).putExtra("url", r.url).putExtra("tag", r.tag)
                .putExtra("also", r.alsoMark.toTypedArray())

        fun read(i: Intent): Reminder? {
            val key = i.getStringExtra("key") ?: return null
            return Reminder(
                key, runCatching { Kind.valueOf(i.getStringExtra("kind") ?: "") }.getOrDefault(Kind.DAY), i.getLongExtra("at", 0L),
                i.getStringExtra("title") ?: "Lifora", i.getStringExtra("body") ?: "", i.getStringExtra("url") ?: "/",
                i.getStringExtra("tag") ?: key, i.getStringArrayExtra("also")?.toList() ?: emptyList(),
            )
        }
    }
}
