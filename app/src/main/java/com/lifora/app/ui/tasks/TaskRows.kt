package com.lifora.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Buffer
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.Steps
import com.lifora.app.domain.TaskFlow
import com.lifora.app.domain.WaitingRules
import com.lifora.app.model.LifeArea
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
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

/** One task in a list: round check, title and meta line, ... menu, and (when asked) steps or the inbox sorting buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskRow(
    t: Task, tab: String, state: State, ref: String, paused: Boolean, critReason: String?, isCrit: Boolean, areaLabel: String,
    stepsOpen: Boolean, onToggleSteps: () -> Unit, onOpen: () -> Unit, onDone: () -> Unit, onWait: () -> Unit,
) {
    val app = LocalApp.current
    val st = Engine.taskStatus(t, ref)
    val bad = Lc.bad
    val blockers = TaskFlow.openBlockers(t, state.tasks)
    val prog = Steps.stepProgress(t)
    val wide = LocalConfiguration.current.screenWidthDp >= 900
    val pill: String? = if (paused) "Paused" else if (Buffer.bufferState(t, ref) == "buffer") "Buffer used" else if (st == "overdue") "Overdue" else null
    // the Overdue pill only shows on wide screens; on phones the red date says it
    val pillShown = pill != null && (pill != "Overdue" || wide)
    Column(
        Modifier.fillMaxWidth().alpha(if (blockers.isNotEmpty()) 0.6f else 1f).clip(RoundedCornerShape(14.dp)).background(Lc.panel),
    ) {
        Row(Modifier.fillMaxWidth().drawBehind {
            if (st == "overdue") drawRoundRect(bad, androidx.compose.ui.geometry.Offset(0f, 10.dp.toPx()), androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height - 20.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()))
        }) {
            Row(Modifier.weight(1f).padding(start = Space.xs + 3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (t.status == TaskStatus.ACTIVE && tab != Inbox.TAB_INBOX) {
                    Box(Modifier.size(Space.tap).clickable(role = Role.Button, onClickLabel = null) { onDone() }.semantics { contentDescription = "Mark ${t.title} done" }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(28.dp).border(1.5.dp, Lc.line2, CircleShape))
                    }
                } else {
                    Box(Modifier.size(Space.tap), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = Lc.muted) }
                }
                Column(
                    Modifier.weight(1f).heightIn(min = Space.row).clickable(role = Role.Button, onClick = onOpen).padding(horizontal = Space.xs, vertical = Space.sm),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val title = buildAnnotatedString {
                        append(t.title)
                        if ((t.priority == "urgent" || t.priority == "high") && !isCrit) withStyle(SpanStyle(color = Lc.bad, fontWeight = FontWeight.Bold)) { append(" !") }
                        if (isCrit) withStyle(SpanStyle(color = Lc.accent, fontWeight = FontWeight.Bold)) { append(" !") }
                    }
                    Text(
                        title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = if (isCrit) Modifier.semantics { contentDescription = "${t.title}, critical" + (if (critReason != null) ": $critReason" else "") } else Modifier,
                    )
                    FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                        val w = t.waiting
                        val due: String
                        var bad = false
                        if (tab == Inbox.TAB_WAITING && w != null) due = Inbox.waitingLine(w) { Dates.nice(it) }
                        else if (!t.dueDate.isNullOrEmpty()) {
                            bad = st == "overdue"
                            due = if (bad) "Overdue \u00b7 ${Dates.relative(t.dueDate, ref)}"
                            else "${Dates.nice(t.dueDate)}${if (!t.dueTime.isNullOrEmpty()) " " + ScheduleRules.niceTime(t.dueTime) else ""}${if (st == "due") " \u00b7 today" else ""}"
                        } else due = "No date"
                        // the repeat icon stays beside the date: with large text a lone icon used to take a line of its own
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (t.recurrence != null) Icon(Icons.Outlined.Repeat, "Repeats", Modifier.padding(end = 4.dp).size(13.dp), tint = Lc.muted)
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = if (bad) Lc.bad else Lc.muted)) { append(due) }
                                    if (areaLabel.isNotEmpty()) append(" \u00b7 $areaLabel")
                                },
                                style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (prog.total > 0) {
                            Row {
                                Text(" \u00b7 ", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                                Text(
                                    "${prog.done}/${prog.total} steps", style = MaterialTheme.typography.bodySmall, color = Lc.muted, textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.clickable(role = Role.Button) { onToggleSteps() }
                                        .semantics { contentDescription = "${prog.done} of ${prog.total} steps, show or hide"; stateDescription = if (stepsOpen) "Open" else "Closed" },
                                )
                            }
                        }
                    }
                    if (blockers.isNotEmpty()) Text(Blocking.blockerLine(t, state.tasks), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    if (pillShown && !wide) Box(Modifier.padding(top = 4.dp)) { RowPill(pill!!) }
                }
                if (pillShown && wide) Box(Modifier.padding(end = Space.xs)) { RowPill(pill!!) }
                if (tab != Inbox.TAB_INBOX) MoreMenu("More actions for ${t.title}", listOf(
                    MoreItem("Skip to next", Icons.Outlined.SkipNext, {
                        patchTask(app, t.id) { x -> Engine.completeTask(x, ref) { it.copy(skipped = true) } }
                        app.toast("Skipped to next occurrence")
                    }, hidden = !(t.status == TaskStatus.ACTIVE && t.recurrence != null)),
                    MoreItem(if (t.waiting != null) "Got it" else "Waiting for\u2026", Icons.Outlined.Schedule, { if (t.waiting != null) gotIt(app, t) else onWait() }, hidden = !canWait(t)),
                    MoreItem("Bring back", Icons.Outlined.Undo, { patchTask(app, t.id) { Inbox.bringBack(it) } }, hidden = tab != Inbox.TAB_SOMEDAY),
                    MoreItem("Reopen", Icons.Outlined.Undo, { patchTask(app, t.id) { it.copy(status = TaskStatus.ACTIVE) } }, hidden = t.status != TaskStatus.DONE),
                    MoreItem("Archive", Icons.Outlined.Inventory2, {
                        val prev = t.status
                        patchTask(app, t.id) { it.copy(status = TaskStatus.ARCHIVED) }
                        app.toast("Archived") { patchTask(app, t.id) { it.copy(status = prev) } }
                    }, hidden = t.status == TaskStatus.ARCHIVED),
                    MoreItem("Restore", Icons.Outlined.Undo, { patchTask(app, t.id) { it.copy(status = TaskStatus.ACTIVE) } }, hidden = t.status != TaskStatus.ARCHIVED),
                ))
            }
        }
        if (prog.total > 0 && stepsOpen) CardSteps(t)
        if (tab == Inbox.TAB_INBOX) InboxTools(t)
    }
}

@Composable
private fun RowPill(text: String) {
    when (text) {
        "Overdue" -> Pill(text, color = Lc.bad, background = Lc.badBg)
        "Paused" -> Pill(text)
        else -> Pill(text, color = Lc.warn, background = Lc.warnBg)
    }
}

/** The step list inside a task row; ticking a step may finish the task (toggleStep). */
@Composable
internal fun CardSteps(t: Task) {
    val app = LocalApp.current
    Column(Modifier.fillMaxWidth().padding(start = 52.dp, end = Space.md, bottom = Space.sm)) {
        for (s in t.steps.orEmpty()) Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Checkbox) { patchTask(app, t.id) { Steps.toggleStep(it, s.id) } }.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(s.done, null, colors = CheckboxDefaults.colors(checkedColor = Lc.accent, checkmarkColor = Lc.onAccent, uncheckedColor = Lc.muted), modifier = Modifier.padding(end = Space.sm))
            Text(
                s.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (s.done) Lc.muted else Lc.ink,
                textDecoration = if (s.done) TextDecoration.LineThrough else null,
            )
        }
    }
}

/** The small sorting buttons under one inbox item (Inbox.tsx InboxTools). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxTools(task: Task) {
    val app = LocalApp.current
    val state = com.lifora.app.ui.shell.appState()
    var picking by remember { mutableStateOf(false) }
    val restore = { patchTask(app, task.id) { task } }
    fun date(v: String) { patchTask(app, task.id) { Inbox.sortToDate(it, v) }; app.toast("Sorted", restore) }
    val areas = com.lifora.app.domain.Areas.visibleAreas(state)
    FlowRow(
        Modifier.fillMaxWidth().padding(start = Space.sm, end = Space.sm, bottom = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(0.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        GhostButton("Today", { date(Dates.today()) })
        if (picking) DateField(null, { v -> if (v != null) { picking = false; date(v) } }, Modifier.width(190.dp), optional = true, placeholder = "Pick a date")
        else GhostButton("Pick date", { picking = true })
        SelectField(
            listOf("" to "Area") + areas.map { it.id to it.name }, task.areaId ?: "", { v -> patchTask(app, task.id) { Inbox.setArea(it, v.ifEmpty { null }) } },
            Modifier.width(170.dp), placeholder = "Area", sheetTitle = "Area",
        )
        GhostButton("Someday", { patchTask(app, task.id) { Inbox.sortToSomeday(it) }; app.toast("Moved to Someday", restore) })
        if (!task.areaId.isNullOrEmpty()) GhostButton("Done sorting", { patchTask(app, task.id) { Inbox.doneSorting(it) }; app.toast("Sorted", restore) })
        GhostButton("Delete", {
            app.scope.launch {
                if (app.ask("Delete this task?", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != task.id }, task.id)) }
                    app.toast("Deleted") { app.update { st -> st.copy(tasks = listOf(task) + st.tasks) } }
                }
            }
        })
    }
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
        patchTask(app, task.id) { it.copy(waiting = WaitingRules.startWaiting(who, on)) }
        app.toast("Waiting for $name") { patchTask(app, task.id) { it.copy(waiting = null) } }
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
