package com.lifora.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.model.Task

/**
 * The focus timer ends at a fixed time. An alarm at that time shows "Focus session done" / "Break over" even when the
 * app is in the background or was closed (src/focusTimer.tsx notifies with tag "focus", opening `/?tab=track&focus=timer`).
 * The in-app timer and the alarm share a key, so the notification is shown once.
 */
object FocusAlarm {
    const val ACTION = "com.lifora.app.FOCUS_END"
    const val URL = "/?tab=track&focus=timer"

    /** The key of the alarm that is set now, if any. */
    @Volatile var armedKey: String? = null
        private set

    fun keyOf(endsAt: Long) = "focus:$endsAt"

    /** Title and body shown when [t] finishes by itself at [endsAt] (the same words as the toast in FocusController). */
    fun finishedText(t: Focus.Timer, settings: Settings, task: Task?, endsAt: Long): Pair<String, String> {
        val adv = Focus.advance(t, settings, endsAt, true, task)
        return (if (t.mode == Focus.FOCUS) "Focus session done" else "Break over") to Focus.doneText(t, adv)
    }

    /** Sets (running timer) or removes (paused, stopped, finished) the end alarm. Call whenever the timer changes. */
    fun sync(context: Context, t: Focus.Timer, settings: Settings, task: Task?) {
        val am = Alarms.manager(context)
        val end = t.endsAt
        val old = armedKey
        if (!t.running || end == null || end <= System.currentTimeMillis()) {
            if (old != null) cancel(context, am, old)
            armedKey = null
            return
        }
        val key = keyOf(end)
        if (old != null && old != key) cancel(context, am, old)
        val (title, body) = finishedText(t, settings, task, end)
        val i = Alarms.intent(context, FocusReceiver::class.java, ACTION, key).putExtra("key", key).putExtra("title", title).putExtra("body", body)
        Alarms.set(am, end, Alarms.pending(context, i, key, create = true)!!)
        armedKey = key
    }

    private fun cancel(context: Context, am: android.app.AlarmManager, key: String) {
        val pi = Alarms.pending(context, Alarms.intent(context, FocusReceiver::class.java, ACTION, key), key, create = false) ?: return
        am.cancel(pi); pi.cancel()
    }

    /** Shows the "finished" notification unless the alarm (or the app) already did. [key] null = no alarm was set. */
    fun notifyFinished(context: Context, key: String?, title: String, body: String) {
        if (key != null && !ReminderLog(context).claim(key)) return
        if (!ReminderLog(context).enabled) return
        Notifier.show(context, Notifier.CH_FOCUS, "focus", title, body, URL)
    }
}

class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FocusLive.TOGGLE -> return com.lifora.app.widget.FocusRemote.toggle(context)
            FocusLive.END -> return com.lifora.app.widget.FocusRemote.end(context)
            FocusAlarm.ACTION -> Unit
            else -> return
        }
        FocusAlarm.notifyFinished(context, intent.getStringExtra("key"), intent.getStringExtra("title") ?: "Focus session done", intent.getStringExtra("body") ?: "")
        com.lifora.app.widget.FocusRemote.ended(context)
    }
}
