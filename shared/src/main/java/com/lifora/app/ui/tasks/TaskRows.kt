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
import com.lifora.app.ui.components.FormFooter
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

/** One task in a list: round check, title, one meta line, ... menu, and (when asked) its steps. A done task's check reopens it. */
@Composable
internal fun TaskRow(
    t: Task, tab: String, state: State, ref: String, paused: Boolean, critReason: String?, isCrit: Boolean, areaLabel: String,
    stepsOpen: Boolean, onToggleSteps: () -> Unit, onOpen: () -> Unit, underHeading: Boolean = false, onDone: () -> Unit,
) {
    val app = LocalApp.current
    val inbox = tab == Inbox.TAB_INBOX
    val active = t.status == TaskStatus.ACTIVE
    // left alone until a later day from the menu: not late before that
    val off = t.snoozedUntil?.takeIf { active && it > ref }
    val overdue = off == null && Engine.taskStatus(t, ref) == "overdue"
    val blockers = TaskFlow.openBlockers(t, state.tasks)
    val prog = Steps.stepProgress(t)
    val w = t.waiting
    val doneOn = if (t.status == TaskStatus.DONE) t.history.lastOrNull { it.skipped != true }?.doneDate else null
    val due = when {
        tab == Inbox.TAB_WAITING && w != null -> (if (!w.followUp.isNullOrEmpty()) "Follow up ${Dates.nice(w.followUp)}" else "Since ${Dates.nice(w.since)}") + " \u00b7 ${w.who.ifEmpty { "Someone" }}"
        doneOn != null -> "Done ${Dates.nice(doneOn)}"
        off != null -> "Put off until ${whenText(off, null, ref).replaceFirstChar { it.lowercase() }}"
        t.dueDate.isNullOrEmpty() -> if (inbox || tab == Inbox.TAB_SOMEDAY || underHeading) null else "No date"
        overdue -> overdueText(t.dueDate, ref)
        else -> whenText(t.dueDate, t.dueTime, ref)
    }
    val buffer = Buffer.bufferState(t, ref) == "buffer"
    val large = screen().fontScale > 1.1f // less fits on the line
    val high = active && (isCrit || t.priority == "urgent" || t.priority == "high")
    val meta = listOfNotNull(
        if (paused) "Paused" else if (buffer) "Using spare days" else null, due,
        Blocking.blockerLine(t, state.tasks).takeIf { blockers.isNotEmpty() },
        (if (high) "${prog.done}/${prog.total}" else "${prog.done}/${prog.total} steps").takeIf { prog.total > 0 }, shortCategory(areaLabel).takeIf { !overdue && !large && tab != Inbox.TAB_WAITING },
    ).take(if (large && high) 1 else 2).joinToString(" \u00b7 ")
    val done = t.status == TaskStatus.DONE
    ListRow(
        t.title,
        if (isCrit) Modifier.semantics { stateDescription = "Critical" + (if (critReason != null) ": $critReason" else "") } else Modifier,
        meta = meta.ifEmpty { null }, metaColor = if (paused) Color.Unspecified else if (overdue) Lc.bad else if (buffer) Lc.warn else Color.Unspecified,
        metaLines = if (blockers.isNotEmpty()) 2 else 1, quiet = blockers.isNotEmpty(), onClick = onOpen, done = done, leaving = t.id in app.finishing,
        leading = if (active || done) ({ GlassCheck(done || t.id in app.finishing, Modifier.rowCheck().semantics { contentDescription = if (done) "Reopen ${t.title}" else "Mark ${t.title} done" }, onChange = { if (done) reopen(app, t.id) else onDone() }) }) else null,
        trailing = {
            if (t.recurrence != null) Icon(Icons.Outlined.Repeat, "Repeats", Modifier.padding(end = Space.xs).size(14.dp), tint = Lc.muted)
            if (high && !inbox) Pill("High")
            TaskMenu(t, tab, stepsOpen, onToggleSteps)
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

/** The date picker by itself, opened from a menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickDateDialog(onClose: () -> Unit, onPick: (String) -> Unit) {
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
    TSheet("Waiting for\u2026", onClose, footer = { FormFooter(onClose, "Save", { save() }, who.isNotBlank(), null, null, false, "Cancel", "Say who or what") }) {
        Note(task.title)
        LTextField(who, { who = it }, label = "Waiting for", placeholder = "Who or what")
        DateField(on, { on = it }, label = "Follow up on", optional = true, min = Dates.today())
    }
}
