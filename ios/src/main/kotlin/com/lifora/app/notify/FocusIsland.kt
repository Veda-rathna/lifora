package com.lifora.app.notify

import androidx.compose.ui.graphics.toArgb
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import com.lifora.app.platform.PlatformContext
import com.lifora.app.ui.shell.FocusHand
import com.lifora.app.ui.shell.FocusNotice
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.lookColors
import platform.UIKit.UIScreen
import platform.UIKit.UIUserInterfaceStyle

/**
 * The focus timer outside Lifora: in the Dynamic Island of iPhones that have one, and on the lock screen of all with iOS 16.2 or newer (a "Live Activity", drawn by
 * ios/xcode/Widgets/FocusActivity.swift). The iPhone counts by itself. Its buttons (iOS 17) come back here through [toggle] and [end], also when Lifora was ended meanwhile.
 */
object FocusIsland {
    /** Shows [t], or takes it away when the timer is not in use. Call whenever the timer changes. */
    fun sync(ctx: PlatformContext, t: Focus.Timer, settings: Settings, task: Task?) {
        val n = FocusNotice.of(t, settings, task?.title)
        ctx.swift?.focusTimer(n?.title, n?.detail, n?.start ?: 0, n?.end ?: 0, n?.countsUp == true, n?.paused, n?.part?.toDouble() ?: 0.0, colors(t))
    }

    fun hide(ctx: PlatformContext) { ctx.swift?.focusTimer(null, null, 0, 0, false, null, 0.0, emptyList()) }

    /**
     * The look picked in Settings for Swift: main colour, what stands on it, words, quiet words. First as on a dark page, because Apple keeps the island black, then
     * the ground and the same four for the lock screen, light or dark like the app. A break has green for its main colour.
     */
    fun colors(t: Focus.Timer): List<String> {
        fun four(c: LiforaColors) = listOf(if (t.mode == Focus.FOCUS) c.accent else c.ok, if (t.mode == Focus.FOCUS) c.onAccent else c.bg, c.ink, c.muted)
        val dark = UIScreen.mainScreen.traitCollection.userInterfaceStyle != UIUserInterfaceStyle.UIUserInterfaceStyleLight
        val page = Appearance.colors(dark)
        return (four(lookColors(Appearance.look, light = false, Appearance.accent)) + page.bg + four(page)).map { "#" + (it.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0') }
    }

    fun toggle(ctx: PlatformContext, s: Session) = change(ctx, s) { a, prefs -> FocusHand.toggle(prefs, a.user.id, a.store) }
    fun end(ctx: PlatformContext, s: Session) = change(ctx, s) { a, prefs -> FocusHand.end(prefs, a.user.id, a.store) }

    private fun change(ctx: PlatformContext, s: Session, act: (Session.Auth.SignedIn, UiPrefs) -> Focus.Timer?) {
        val a = s.auth.value as? Session.Auth.SignedIn ?: return hide(ctx)
        val prefs = UiPrefs(ctx)
        // the end that an earlier run of the app handed to the iPhone is only known again once it is told
        if (FocusHand.live == null) PhoneNotes.focusWas(FocusStore.load(prefs, a.user.id, a.store.seen.value.settings))
        val t = act(a, prefs) ?: FocusHand.live?.timer ?: return
        val st = a.store.seen.value
        val task = st.tasks.find { it.id == t.taskId }
        PhoneNotes.focus(t, st.settings, task)
        sync(ctx, t, st.settings, task)
    }
}
