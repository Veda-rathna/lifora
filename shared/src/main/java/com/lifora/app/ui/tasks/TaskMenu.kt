package com.lifora.app.ui.tasks

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.OneDate
import com.lifora.app.domain.Steps
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.Anchor
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.deleteTask
import com.lifora.app.ui.shell.hideTask
import com.lifora.app.ui.shell.moveOneDate
import com.lifora.app.ui.shell.skipTask
import com.lifora.app.ui.shell.whenFree
import kotlinx.coroutines.launch

/** What the menu of a task opens over the page. Shown by [TaskAskHost], so that it stays when the row leaves the list. */
class TaskAsk(val task: Task, val what: What) { enum class What { EDIT, DETAILS, WAIT, DATE, ONE_DATE, AREA } }

/**
 * The "..." of a task, the same on every page: Tasks, Home, the summary and the hidden ones. [steps] opens and closes the steps of the row, null where a
 * row has none. A new action of a task goes in here; only what is needed often stands in the first five, all else is [MoreItem.rest]. An unsorted task ([tab] Inbox) starts with what sorts it.
 */
@Composable
internal fun TaskMenu(t: Task, tab: String = Inbox.TAB_ACTIVE, stepsOpen: Boolean = false, steps: (() -> Unit)? = null) {
    val app = LocalApp.current
    val active = t.status == TaskStatus.ACTIVE
    val inbox = tab == Inbox.TAB_INBOX
    val oneDate = t.waiting == null && OneDate.can(t, t.dueDate.orEmpty())
    val tomorrow = Dates.addDays(Dates.today(), 1)
    val due = (if (t.waiting != null) t.waiting.followUp else t.dueDate)
    fun ask(what: TaskAsk.What) { app.taskAsk = TaskAsk(t, what) }
    fun change(said: String, fn: (Task) -> Task) = changeTask(app, t.id, said, fn)
    MoreMenu("More actions for ${t.title}", listOf(
        MoreItem("Today", Icons.Outlined.Today, { putOff(app, t.id, Dates.today()) }, hidden = !inbox),
        MoreItem("Tomorrow", Icons.Outlined.Event, { putOff(app, t.id, tomorrow) }, hidden = !active || due == tomorrow),
        MoreItem("Pick date", Icons.Outlined.CalendarMonth, { ask(TaskAsk.What.DATE) }, hidden = !active || oneDate),
        MoreItem("Move this date", Icons.Outlined.CalendarMonth, { ask(TaskAsk.What.ONE_DATE) }, hidden = !oneDate),
        MoreItem("Someday", Icons.Outlined.Bedtime, { change("Moved to Someday") { Inbox.sortToSomeday(it) } }, hidden = !inbox, rest = true),
        MoreItem("Set area", Icons.Outlined.Category, { ask(TaskAsk.What.AREA) }, hidden = !inbox, rest = true),
        MoreItem("Done sorting", Icons.Outlined.Check, { change("Sorted") { Inbox.doneSorting(it) } }, hidden = !inbox || t.areaId.isNullOrEmpty(), rest = true),
        MoreItem("Bring back", Icons.Outlined.Undo, { change("Back on your lists") { Inbox.bringBack(it) } }, hidden = tab != Inbox.TAB_SOMEDAY),
        MoreItem("Reopen", Icons.Outlined.Undo, { reopen(app, t.id) }, hidden = t.status != TaskStatus.DONE),
        MoreItem("Restore", Icons.Outlined.Undo, { change("Restored") { it.copy(status = TaskStatus.ACTIVE) } }, hidden = t.status != TaskStatus.ARCHIVED),
        MoreItem("Edit", Icons.Outlined.Edit, { ask(TaskAsk.What.EDIT) }),
        MoreItem("Done with details", Icons.Outlined.TaskAlt, { app.whenFree(t) { ask(TaskAsk.What.DETAILS) } }, hidden = !active, rest = true),
        MoreItem(if (stepsOpen) "Hide steps" else "Show steps", Icons.Outlined.Checklist, { steps?.invoke() }, hidden = steps == null || Steps.stepProgress(t).total == 0, rest = true),
        MoreItem("Skip to next", Icons.Outlined.SkipNext, { app.skipTask(t.id) }, hidden = !(active && t.recurrence != null)),
        MoreItem(if (t.waiting != null) "No longer waiting" else "Waiting for\u2026", Icons.Outlined.Schedule, { if (t.waiting != null) notWaiting(app, t) else ask(TaskAsk.What.WAIT) }, hidden = inbox || !canWait(t), rest = true),
        MoreItem("Archive", Icons.Outlined.Inventory2, { change("Archived") { it.copy(status = TaskStatus.ARCHIVED) } }, hidden = inbox || t.status == TaskStatus.ARCHIVED, rest = true),
        (t.hidden == true).let { was -> MoreItem(if (was) "Show again" else "Hide", if (was) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, { app.hideTask(t, !was) }, rest = true) },
        MoreItem("Delete", Icons.Outlined.Delete, {
            app.scope.launch { if (app.ask("Delete this task?", ok = "Delete", danger = true)) app.deleteTask(t.id) }
        }, danger = true),
    ))
}

/** Changes one task and says so, with Undo. */
private fun changeTask(app: AppController, id: String, said: String, fn: (Task) -> Task) {
    val was = app.state.tasks.find { it.id == id } ?: return
    patchTask(app, id, fn)
    app.toast(said) { patchTask(app, id) { was } }
}

internal fun reopen(app: AppController, id: String) = changeTask(app, id, "Reopened") { it.copy(status = TaskStatus.ACTIVE) }

/** "No longer waiting": back on the lists, with Undo. */
internal fun notWaiting(app: AppController, t: Task) = changeTask(app, t.id, "Back on your lists") { it.copy(waiting = null) }

/**
 * "Tomorrow" and "Pick date". A task that waits for someone gets a new day to ask again; one that repeats keeps its days and is only left alone until
 * then ([TaskFlow.putOff]); any other task moves to that day. May offer help when a task keeps being moved.
 */
internal fun putOff(app: AppController, id: String, to: String) {
    val was = app.state.tasks.find { it.id == id } ?: return
    val day = Dates.relative(to).let { if (it == "today" || it == "tomorrow") it else Dates.nice(to) }
    changeTask(app, id, if (was.waiting != null) "Follow up $day" else if (was.recurrence != null) "Put off until $day" else "Moved to $day") { TaskFlow.putOff(it, to) }
    app.state.tasks.find { it.id == id }?.takeIf { (it.pushes?.size ?: 0) > (was.pushes?.size ?: 0) }?.let { app.offerAfterPush(it) }
}

/** The sheet or dialog a task's menu asked for, over whatever page is open. */
@Composable
internal fun TaskAskHost() {
    val app = LocalApp.current
    val ask = app.taskAsk ?: return
    val close = { app.taskAsk = null }
    val t = ask.task
    when (ask.what) {
        TaskAsk.What.EDIT -> TaskForm(t, close)
        TaskAsk.What.DETAILS -> CompleteModal(t, close)
        TaskAsk.What.WAIT -> WaitingDialog(t, close)
        TaskAsk.What.DATE -> PickDateDialog(close) { close(); putOff(app, t.id, it) }
        TaskAsk.What.ONE_DATE -> MoveOneDate(t, t.dueDate.orEmpty(), close)
        TaskAsk.What.AREA -> {
            val areas = Areas.visibleAreas(appState())
            OptionSheet("Area", listOf("" to "No area") + areas.map { it.id to it.name }, t.areaId ?: "", close, areas.associate { it.id to parseHexColor(it.color) }) { v ->
                close(); patchTask(app, t.id) { Inbox.setArea(it, v.ifEmpty { null }) }
            }
        }
    }
}

/** Asks for the new day and time of one [date] of a repeating task. */
@Composable
internal fun MoveOneDate(task: Task, date: String, onClose: () -> Unit) {
    val app = LocalApp.current
    var to by remember { mutableStateOf<String?>(date) }
    var time by remember { mutableStateOf(task.dueTime?.ifEmpty { null }) }
    val changed = to != null && (to != date || time != task.dueTime?.ifEmpty { null })
    TSheet("Move this date", onClose, footer = {
        FormFooter(onClose, "Move", { to?.let { app.moveOneDate(task.id, date, it, time); onClose() } }, changed, null, null, false, "Cancel", "Pick another day or time")
    }) {
        Note("${task.title}, ${Dates.nice(date, true)}. ${if (task.recurrence?.anchor == Anchor.COMPLETION) "The dates after it follow from the day you finish it." else "All other dates stay as they are."}")
        Grid2(
            { DateField(to, { to = it }, label = "New date") },
            { TimeField(time, { time = it }, label = "Time (optional)", optional = true) },
        )
    }
}
