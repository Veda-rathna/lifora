package com.lifora.app.widget

import android.content.Context
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.notify.FocusAlarm
import com.lifora.app.notify.FocusLive
import com.lifora.app.session
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FocusHand
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs

/**
 * The focus timer from outside the app's screens (the Focus widget, the notification, the end alarm): [FocusHand] changes it, this keeps Android's alarm,
 * notification and widgets in step. Main thread only.
 */
object FocusRemote {
    /** The running app's timer, set while its screens exist. */
    var live: FocusController? by FocusHand::live

    private fun signedIn(ctx: Context) = ctx.session.auth.value as? Session.Auth.SignedIn

    /** Start or pause. */
    fun toggle(ctx: Context) = change(ctx) { a, prefs -> FocusHand.toggle(prefs, a.user.id, a.store) }

    /** End the period early and save it, or skip the break. */
    fun end(ctx: Context) = change(ctx) { a, prefs -> FocusHand.end(prefs, a.user.id, a.store) }

    /** The time ran out while the app was closed. */
    fun ended(ctx: Context) = change(ctx) { a, prefs -> FocusHand.ended(prefs, a.user.id, a.store) }

    private fun change(ctx: Context, act: (Session.Auth.SignedIn, UiPrefs) -> Focus.Timer?) {
        val a = signedIn(ctx) ?: return FocusLive.hide(ctx)
        val prefs = UiPrefs(ctx)
        if (live == null) {
            val st = a.store.state.value
            val t = FocusStore.load(prefs, a.user.id, st.settings)
            // an alarm set by an earlier run of the app is only known again once it is set again
            if (t.running) FocusAlarm.sync(ctx, t, st.settings, st.tasks.find { it.id == t.taskId })
        }
        (act(a, prefs) ?: live?.timer)?.let { t ->
            val st = a.store.state.value
            val task = st.tasks.find { it.id == t.taskId }
            FocusAlarm.sync(ctx, t, st.settings, task)
            FocusLive.sync(ctx, t, st.settings, task)
        }
        Widgets.refreshSoon(ctx)
    }
}
