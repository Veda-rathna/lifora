package com.lifora.app.ui.tasks

import com.lifora.app.platform.screen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Buffer
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.Steps
import com.lifora.app.domain.TaskFlow
import com.lifora.app.domain.WaitingRules
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.StrikeText
import com.lifora.app.ui.home.overdueText
import com.lifora.app.ui.home.rowCheck
import com.lifora.app.ui.home.shortCategory
import com.lifora.app.ui.home.whenText
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.hideTask
import com.lifora.app.ui.shell.deleteTask
import com.lifora.app.ui.shell.skipTask
import com.lifora.app.ui.shell.tickStep
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/** Replaces one task in the data with fn(task). */
internal fun patchTask(app: AppController, id: String, fn: (Task) -> Task) {
    app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) fn(it) else it }) }
}

/** Can this task be put on "waiting" (or taken off it) from a menu? (canWait in TaskWaiting.tsx) */
internal fun canWait(t: Task): Boolean = t.status == TaskStatus.ACTIVE && !((t.recurrence != null || (t.amount ?: 0.0) != 0.0) && t.waiting == null)

/** "Got it": clears waiting, with undo. */
internal fun gotIt(app: AppController, t: Task) {
    val prev = t.waiting
    patchTask(app, t.id) { it.copy(waiting = null) }
    app.toast("Got it, back on your lists") { patchTask(app, t.id) { it.copy(waiting = prev) } }
}

/** "Hide", or "Show again" on the page of the hidden ones. */
private fun hideItem(app: AppController, t: Task) = (t.hidden == true).let { was -> MoreItem(if (was) "Show again" else "Hide", if (was) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, { app.hideTask(t, !was) }) }

/** One task in a list: round check, title, one meta line, ... menu, and (when asked) its steps. A done task's check reopens it. */
@Composable
internal fun TaskRow(
    t: Task, tab: String, state: State, ref: String, paused: Boolean, critReason: String?, isCrit: Boolean, areaLabel: String,
    stepsOpen: Boolean, onToggleSteps: () -> Unit, onOpen: () -> Unit, onDone: () -> Unit, onDetails: () -> Unit, onWait: () -> Unit,
) {
    val app = LocalApp.current
    val inbox = tab == Inbox.TAB_INBOX
    val active = t.status == TaskStatus.ACTIVE
    val overdue = Engine.taskStatus(t, ref) == "overdue"
    val blockers = TaskFlow.openBlockers(t, state.tasks)
    val prog = Steps.stepProgress(t)
    val w = t.waiting
    val doneOn = if (t.status == TaskStatus.DONE) t.history.lastOrNull { it.skipped != true }?.doneDate else null
    val due = when {
        tab == Inbox.TAB_WAITING && w != null -> (if (!w.followUp.isNullOrEmpty()) "Follow up ${Dates.nice(w.followUp)}" else "Since ${Dates.nice(w.since)}") + " \u00b7 ${w.who.ifEmpty { "Someone" }}"
        doneOn != null -> "Done ${Dates.nice(doneOn)}"
        t.dueDate.isNullOrEmpty() -> if (inbox || tab == Inbox.TAB_SOMEDAY) null else "No date"
        overdue -> overdueText(t.dueDate, ref)
        else -> whenText(t.dueDate, t.dueTime, ref)
    }
    val buffer = Buffer.bufferState(t, ref) == "buffer"
    val large = screen().fontScale > 1.1f // less fits on the line
    val high = active && (isCrit || t.priority == "urgent" || t.priority == "high")
    val meta = listOfNotNull(
        if (paused) "Paused" else if (buffer) "Buffer used" else null, due,
        Blocking.blockerLine(t, state.tasks).takeIf { blockers.isNotEmpty() },
        (if (high) "${prog.done}/${prog.total}" else "${prog.done}/${prog.total} steps").takeIf { prog.total > 0 }, shortCategory(areaLabel).takeIf { !overdue && !large && tab != Inbox.TAB_WAITING },
    ).take(if (large && high) 1 else 2).joinToString(" \u00b7 ")
    fun reopen() {
        patchTask(app, t.id) { it.copy(status = TaskStatus.ACTIVE) }
        app.toast("Reopened") { patchTask(app, t.id) { it.copy(status = TaskStatus.DONE) } }
    }
    val done = t.status == TaskStatus.DONE
    ListRow(
        t.title,
        if (isCrit) Modifier.semantics { stateDescription = "Critical" + (if (critReason != null) ": $critReason" else "") } else Modifier,
        meta = meta.ifEmpty { null }, metaColor = if (paused) Color.Unspecified else if (overdue) Lc.bad else if (buffer) Lc.warn else Color.Unspecified,
        metaLines = if (blockers.isNotEmpty()) 2 else 1, quiet = blockers.isNotEmpty(), onClick = onOpen, done = done, leaving = t.id in app.finishing,
        leading = if (active || done) ({ GlassCheck(done || t.id in app.finishing, Modifier.rowCheck().semantics { contentDescription = if (done) "Reopen ${t.title}" else "Mark ${t.title} done" }, onChange = { if (done) reopen() else onDone() }) }) else null,
        trailing = {
            if (t.recurrence != null) Icon(Icons.Outlined.Repeat, "Repeats", Modifier.padding(end = Space.xs).size(14.dp), tint = Lc.muted)
            if (high && !inbox) Pill("High")
            val steps = MoreItem(if (stepsOpen) "Hide steps" else "Show steps", Icons.Outlined.Checklist, onToggleSteps, hidden = prog.total == 0)
            val details = MoreItem("Done with details", Icons.Outlined.TaskAlt, onDetails, hidden = !active)
            if (inbox) InboxTools(t, steps, details)
            else MoreMenu("More actions for ${t.title}", listOf(
                details, steps,
                MoreItem("Skip to next", Icons.Outlined.SkipNext, {
                    app.skipTask(t.id)
                }, hidden = !(active && t.recurrence != null)),
                MoreItem(if (w != null) "Got it" else "Waiting for\u2026", Icons.Outlined.Schedule, { if (w != null) gotIt(app, t) else onWait() }, hidden = !canWait(t)),
                MoreItem("Bring back", Icons.Outlined.Undo, { patchTask(app, t.id) { Inbox.bringBack(it) }; app.toast("Back on your lists") { patchTask(app, t.id) { t } } }, hidden = tab != Inbox.TAB_SOMEDAY),
                MoreItem("Reopen", Icons.Outlined.Undo, { reopen() }, hidden = !done),
                MoreItem("Archive", Icons.Outlined.Inventory2, {
                    val prev = t.status
                    patchTask(app, t.id) { it.copy(status = TaskStatus.ARCHIVED) }
                    app.toast("Archived") { patchTask(app, t.id) { it.copy(status = prev) } }
                }, hidden = t.status == TaskStatus.ARCHIVED),
                MoreItem("Restore", Icons.Outlined.Undo, { patchTask(app, t.id) { it.copy(status = TaskStatus.ACTIVE) }; app.toast("Restored") { patchTask(app, t.id) { t } } }, hidden = t.status != TaskStatus.ARCHIVED),
                hideItem(app, t),
            ))
        },
        below = if (prog.total > 0 && stepsOpen) ({ CardSteps(t) }) else null,
    )
}

/** The step list inside a task row; ticking a step may finish the task (toggleStep). */
@Composable
internal fun CardSteps(t: Task) {
    val app = LocalApp.current
    Column(Modifier.fillMaxWidth()) {
        for (s in t.steps.orEmpty()) Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(Corners.Box)
                .clickable(role = Role.Checkbox) { app.tickStep(t.id, s.id) }.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val done = s.done || t.id in app.finishing
            GlassCheck(done, Modifier.padding(end = Space.sm))
            StrikeText(s.title, done, Modifier.weight(1f), MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Sorts one inbox item (Inbox.tsx InboxTools), "Today" first. [steps] and [details] are the row's own menu items. */
@Composable
internal fun InboxTools(task: Task, steps: MoreItem, details: MoreItem) {
    val app = LocalApp.current
    val state = com.lifora.app.ui.shell.appState()
    var picking by remember { mutableStateOf(false) }
    var areaOpen by remember { mutableStateOf(false) }
    val restore = { patchTask(app, task.id) { task } }
    fun date(v: String) { patchTask(app, task.id) { Inbox.sortToDate(it, v) }; app.toast("Sorted", restore) }
    MoreMenu("More actions for ${task.title}", listOf(
        MoreItem("Today", Icons.Outlined.Today, { date(Dates.today()) }),
        MoreItem("Pick date", Icons.Outlined.CalendarMonth, { picking = true }),
        MoreItem("Set area", Icons.Outlined.Category, { areaOpen = true }),
        MoreItem("Someday", Icons.Outlined.Bedtime, { patchTask(app, task.id) { Inbox.sortToSomeday(it) }; app.toast("Moved to Someday", restore) }),
        MoreItem("Done sorting", Icons.Outlined.Check, { patchTask(app, task.id) { Inbox.doneSorting(it) }; app.toast("Sorted", restore) }, hidden = task.areaId.isNullOrEmpty()),
        details, steps, hideItem(app, task),
        MoreItem("Delete", Icons.Outlined.Delete, {
            app.scope.launch {
                if (app.ask("Delete this task?", ok = "Delete", danger = true)) app.deleteTask(task.id)
            }
        }, danger = true),
    ))
    if (picking) PickDateDialog({ picking = false }) { picking = false; date(it) }
    if (areaOpen) OptionSheet("Area", listOf("" to "No area") + com.lifora.app.domain.Areas.visibleAreas(state).map { it.id to it.name }, task.areaId ?: "", { areaOpen = false }, com.lifora.app.domain.Areas.visibleAreas(state).associate { it.id to com.lifora.app.ui.components.parseHexColor(it.color) }) { v ->
        areaOpen = false
        patchTask(app, task.id) { Inbox.setArea(it, v.ifEmpty { null }) }
    }
}

/** The date picker by itself, opened from a menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDateDialog(onClose: () -> Unit, onPick: (String) -> Unit) {
    val picked = rememberDatePickerState(initialSelectedDateMillis = Dates.toLocal(Dates.today()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onClose, colors = DatePickerDefaults.colors(containerColor = Lc.panel),
        confirmButton = { GhostButton("OK", { picked.selectedDateMillis?.let { onPick(Dates.of(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) } ?: onClose() }) },
        dismissButton = { GhostButton("Cancel", onClose) },
    ) { DatePicker(picked, colors = DatePickerDefaults.colors(containerColor = Lc.panel)) }
}

/** "Waiting for\u2026": who and a follow-up date. */
@Composable
internal fun WaitingDialog(task: Task, onClose: () -> Unit) {
    val app = LocalApp.current
    var who by remember { mutableStateOf("") }
    var on by remember { mutableStateOf<String?>(WaitingRules.defaultFollowUp()) }
    fun save() {
        if (who.isBlank()) return
        val name = who.trim()
        val was = app.state.tasks.find { it.id == task.id }?.waiting
        patchTask(app, task.id) { it.copy(waiting = WaitingRules.startWaiting(who, on)) }
        app.toast("Waiting for $name") { patchTask(app, task.id) { it.copy(waiting = was) } }
        onClose()
    }
    TSheet("Waiting for\u2026", onClose, footer = {
        GhostButton("Cancel", onClose)
        PrimaryButton("Save", { save() }, enabled = who.isNotBlank())
    }) {
        Note(task.title)
        LTextField(who, { who = it }, label = "Waiting for", placeholder = "Who or what")
        DateField(on, { on = it }, label = "Follow up on", optional = true, min = Dates.today())
    }
}
