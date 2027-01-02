package com.lifora.app.ui.settings

import com.lifora.app.domain.Edition
import com.lifora.app.domain.APP
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.UNLOCK_WAYS
import com.lifora.app.platform.rememberUnlock
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.EYE
import com.lifora.app.ui.shell.HiddenAt
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.LocalShowHidden
import com.lifora.app.ui.tasks.HiddenList
import com.lifora.app.ui.tasks.showHidden
import kotlinx.coroutines.launch

/** Settings > Lock and hidden: the lock of the app on this device, and all hidden tasks and habits together (Tasks and Habits show their own, ui/tasks/HiddenPage.kt). */
@Composable
internal fun LockSettings() {
    val app = LocalApp.current
    val unlock = rememberUnlock()
    SCard {
        SwitchRow("Lock $APP", AppLock.on, { on ->
            // turning it off is asked as well, or anybody who finds Lifora open could do it
            app.scope.launch { if (unlock.prepare() && unlock.ask(if (on) "Lock $APP" else "Turn off the lock")) AppLock.set(app.prefs, on) }
        }, desc = "Opens with $UNLOCK_WAYS")
        if (AppLock.on) SRow("Lock after", desc = LOCK_AFTER_WHAT, controlWidth = CONTROL_W) {
            SelectField(LOCK_AFTER, "${AppLock.after}", { AppLock.setAfter(app.prefs, it.toInt()) }, sheetTitle = "Lock after")
        }
        LockRows(unlock)
    }
    SNote("For this $DEVICE only. " + (if (IS_COMPUTER) "Reminders" else "Reminders and widgets") + " still show " + (if (Edition.money) "your amounts." else "what you did not hide."))
    if (Edition.money) return

    SHead("Hidden tasks and habits")
    DisposableEffect(Unit) { onDispose { if (AppLock.hiddenAt == HiddenAt.SETTINGS) AppLock.hiddenAt = null } }
    if (AppLock.hiddenAt == HiddenAt.SETTINGS) {
        CompositionLocalProvider(LocalShowHidden provides true) { HiddenList(HiddenAt.SETTINGS) }
        SecondaryButton("Close", { AppLock.hiddenAt = null })
    } else SCard {
        ActionRow("Show them", {
            app.scope.launch { unlock.showHidden(HiddenAt.SETTINGS) }
        }, desc = if (unlock.ready) null else NO_LOCK)
    }
    SNote("To hide a task or a habit, open the three dots beside it and choose Hide. It leaves every page, search, the calendar" + (if (IS_COMPUTER) "" else ", widgets") + " and exports, and sends no reminders. " + EYE + " at the top of Tasks and Habits shows what is hidden there. What it cost stays in your totals.")
}

private val NO_LOCK get() = if (IS_COMPUTER) "Not protected yet: set a PIN first" else "Not protected: this $DEVICE has no screen lock"
