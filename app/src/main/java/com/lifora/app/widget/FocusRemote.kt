package com.lifora.app.widget

import android.content.Context
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.notify.FocusAlarm
import com.lifora.app.session
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs

/**
 * The focus timer from outside the app's screens (the Focus widget, the end alarm). While the app is open its own timer
 * ([live]) does the work; otherwise the timer kept on the phone is changed and its end alarm set. Main thread only.
 */
object FocusRemote {
    /** The running app's timer, set while its screens exist. */
    var live: FocusController? = null

    private fun signedIn(ctx: Context) = ctx.session.auth.value as? Session.Auth.SignedIn

    /** Start or pause. */
    fun toggle(ctx: Context) {
        live?.let { if (it.timer.running) it.pause() else it.start(); return }
        val a = signedIn(ctx) ?: return
        val st = a.store.state.value
        val prefs = UiPrefs(ctx)
        val t = FocusStore.load(prefs, a.user.id, st.settings)
        if (t.running && Focus.remaining(t) <= 0) { ended(ctx); return }
        // an alarm set by an earlier run of the app is only known again once it is set again
        if (t.running) FocusAlarm.sync(ctx, t, st.settings, st.tasks.find { it.id == t.taskId })
        val next = if (t.running) Focus.pause(t) else Focus.start(if (t.active) t else Focus.fresh(t, st.settings))
        FocusStore.save(prefs, a.user.id, next)
        FocusAlarm.sync(ctx, next, st.settings, st.tasks.find { it.id == next.taskId })
    }

    /** The time ran out while the app was closed: the session is saved and the timer moves on, as the open app would do. */
    fun ended(ctx: Context) {
        if (live == null) signedIn(ctx)?.let { a ->
            val st = a.store.state.value
            val prefs = UiPrefs(ctx)
            val t = FocusStore.load(prefs, a.user.id, st.settings)
            // the alarm may come a moment early
            if (t.running && Focus.remaining(t) <= 1000) {
                val adv = Focus.advance(t, st.settings, t.endsAt ?: System.currentTimeMillis(), true, st.tasks.find { it.id == t.taskId })
                FocusStore.save(prefs, a.user.id, adv.timer)
                adv.session?.let { s -> a.store.update { x -> x.copy(focusSessions = (listOf(s) + x.focusSessions).take(3000)) } }
            }
        }
        Widgets.refreshSoon(ctx)
    }
}
