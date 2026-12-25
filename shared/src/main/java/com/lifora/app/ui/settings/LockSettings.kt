package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.model.TaskStatus
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.UNLOCK_WAYS
import com.lifora.app.platform.rememberUnlock
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.DeviceUnlock
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.LocalShowHidden
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.finishAsking
import com.lifora.app.ui.shell.whenFree
import com.lifora.app.ui.tasks.TaskRow
import com.lifora.app.ui.tasks.WaitingDialog
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.track.HabitForm
import com.lifora.app.ui.track.HabitRow
import kotlinx.coroutines.launch

/** Settings > Lock and hidden: the lock of the app on this device, and the only place where hidden tasks and habits are shown. */
@Composable
internal fun LockSettings() {
    val app = LocalApp.current
    val unlock = rememberUnlock()
    SCard {
        SwitchRow("Lock Lifora", AppLock.on, { on ->
            // turning it off is asked as well, or anybody who finds Lifora open could do it
            app.scope.launch { if (unlock.prepare() && unlock.ask(if (on) "Lock Lifora" else "Turn off the lock")) AppLock.set(app.prefs, on) }
        }, desc = "Opens with $UNLOCK_WAYS")
        if (AppLock.on) SRow("Lock after", desc = LOCK_AFTER_WHAT, controlWidth = CONTROL_W) {
            SelectField(LOCK_AFTER, "${AppLock.after}", { AppLock.setAfter(app.prefs, it.toInt()) }, sheetTitle = "Lock after")
        }
        LockRows(unlock)
    }
    SNote("For this $DEVICE only. " + (if (IS_COMPUTER) "Reminders" else "Reminders and widgets") + " still show what you did not hide.")

    SHead("Hidden tasks and habits")
    DisposableEffect(Unit) { onDispose { AppLock.hiddenOpen = false } }
    if (AppLock.hiddenOpen) {
        CompositionLocalProvider(LocalShowHidden provides true) { HiddenList() }
        SecondaryButton("Close", { AppLock.hiddenOpen = false })
    } else SCard {
        ActionRow("Show them", {
            // a device without any lock has nothing to ask with
            app.scope.launch { if (!unlock.ready || unlock.ask("Show hidden tasks and habits")) AppLock.hiddenOpen = true }
        }, desc = if (unlock.ready) null else NO_LOCK)
    }
    SNote("To hide a task or a habit, open the three dots beside it and choose Hide. It leaves every page, search, the calendar" + (if (IS_COMPUTER) "" else ", widgets") + " and exports, and sends no reminders. What it cost stays in your totals.")
}

private val NO_LOCK get() = if (IS_COMPUTER) "Not protected yet: set a PIN first" else "Not protected: this $DEVICE has no screen lock"

/** The hidden things, with everything their rows can do elsewhere. */
@Composable
private fun HiddenList() {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val tasks = state.tasks.filter { it.hidden == true }.sortedWith(compareBy({ it.status != TaskStatus.ACTIVE }, { it.dueDate.isNullOrEmpty() }, { it.dueDate }))
    val habits = state.habits.filter { it.hidden == true }
    val stepsOpen = remember { mutableStateListOf<String>() }
    var task by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableStateOf<String?>(null) }
    var complete by remember { mutableStateOf<String?>(null) }
    var habit by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(bottom = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (tasks.isEmpty() && habits.isEmpty()) Text("Nothing is hidden.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        for (t in tasks) androidx.compose.runtime.key(t.id) {
            TaskRow(
                t, if (t.waiting != null) Inbox.TAB_WAITING else if (t.someday == true) Inbox.TAB_SOMEDAY else Inbox.TAB_ACTIVE, state, ref, paused = false, critReason = null, isCrit = false,
                areaLabel = Areas.visibleAreas(state).find { it.id == t.areaId }?.name.orEmpty(), stepsOpen = t.id in stepsOpen, onToggleSteps = { if (!stepsOpen.remove(t.id)) stepsOpen.add(t.id) },
                onOpen = { task = t.id }, onDone = { app.finishAsking(t) }, onDetails = { app.whenFree(t) { complete = t.id } }, onWait = { wait = t.id },
            )
        }
        val week = (6 downTo 0).map { Dates.addDays(ref, -it) }
        for (h in habits) androidx.compose.runtime.key(h.id) { HabitRow(h, ref, week) { habit = it } }
    }
    state.tasks.find { it.id == task }?.let { TaskForm(it, { task = null }) }
    state.tasks.find { it.id == wait }?.let { WaitingDialog(it) { wait = null } }
    state.tasks.find { it.id == complete }?.let { CompleteModal(it) { complete = null } }
    state.habits.find { it.id == habit }?.let { HabitForm(it, { habit = null }) }
}
