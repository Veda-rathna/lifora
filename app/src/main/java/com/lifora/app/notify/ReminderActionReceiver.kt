package com.lifora.app.notify

import com.lifora.app.domain.APP
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.lifora.app.LiforaApplication
import com.lifora.app.core.LiforaJson
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.model.State
import com.lifora.app.notify.Reminders.Reminder
import com.lifora.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** The buttons on a reminder ([ReminderActions]): the first one ticks it, Snooze shows it again later. Lifora does not open for either. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val r = ReminderReceiver.read(intent) ?: return
        val store = ((app as? LiforaApplication)?.session?.auth?.value as? Session.Auth.SignedIn)?.store
        if (store == null) { Notifier.hide(app, r.tag); return }
        when (intent.action) {
            DONE -> {
                // looked up in what may be seen, changed in all of it
                val did = if (ReminderActions.holds(store.seen.value, r, sameTime = false)) ReminderActions.done(store.state.value, r) else null
                if (did == null) {
                    Notifier.show(app, Notifier.channelFor(r.kind), r.tag, r.title, "This has changed or is already done. Tap to see it.", r.url, silent = true, forMs = SHOWN_MS)
                    return
                }
                store.update { did.first }
                undo[r.tag] = did.second.undo
                Notifier.show(app, Notifier.channelFor(r.kind), r.tag, did.second.text, "Saved in $APP", r.url, listOf(button(app, UNDO, "Undo", r)), silent = true, forMs = SHOWN_MS)
                save(app, store)
            }
            UNDO -> {
                Notifier.hide(app, r.tag)
                store.update(undo.remove(r.tag) ?: return)
                save(app, store)
            }
            SNOOZE -> {
                Notifier.hide(app, r.tag)
                ReminderActions.snooze(ReminderLog(app), r, zone = Reminders.zoneOf(store.seen.value))
                NotifyRuntime.rescheduleNow(app)
            }
        }
    }

    /** Lifora may be closed: Android gives a tapped button about 10 seconds, enough to write the data down and send it. */
    private fun save(app: Context, store: StateStore) {
        val hold = goAsync()
        Widgets.scope.launch {
            try {
                NotifyRuntime.rescheduleNow(app)
                Widgets.refreshSoon(app)
                withContext(Dispatchers.IO) { store.finishWriting() }
                val saved = withTimeoutOrNull(7_000) { withContext(Dispatchers.Main) { store.flush() } }
                if (saved != true) AutoSync.saveWhenOnline(app)
            } finally { hold?.finish() }
        }
    }

    companion object {
        const val DONE = "com.lifora.app.REMINDER_DONE"
        const val SNOOZE = "com.lifora.app.REMINDER_SNOOZE"
        const val UNDO = "com.lifora.app.REMINDER_UNDO"
        /** How long "done" with its Undo stays. */
        private const val SHOWN_MS = 10_000L

        /** How to take back what was ticked a moment ago, by the tag of its notification. */
        private val undo = ConcurrentHashMap<String, (State) -> State>()

        fun buttons(context: Context, r: Reminder): List<NotificationCompat.Action> = listOfNotNull(
            r.done?.let { button(context, DONE, it, r) },
            ReminderActions.snoozeMin(r)?.let { button(context, SNOOZE, ReminderActions.snoozeLabel(it), r) },
        )

        fun intent(context: Context, action: String, r: Reminder): Intent =
            Intent(context, ReminderActionReceiver::class.java).setAction(action).setData(Uri.parse("lifora://reminder/${Uri.encode(r.key)}"))
                .putExtra(ReminderReceiver.EXTRA, LiforaJson.encodeToString(Reminder.serializer(), r))

        private fun button(context: Context, action: String, label: String, r: Reminder) = NotificationCompat.Action.Builder(
            0, label, PendingIntent.getBroadcast(context, r.key.hashCode(), intent(context, action, r), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        ).build()
    }
}
