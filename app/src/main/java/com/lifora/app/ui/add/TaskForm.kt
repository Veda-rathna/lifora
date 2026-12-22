package com.lifora.app.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Buffer
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Ids
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.Pushes
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.TaskFlow
import com.lifora.app.domain.WaitingRules
import com.lifora.app.domain.Areas
import com.lifora.app.model.Anchor
import com.lifora.app.model.Priority
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskTemplate
import com.lifora.app.model.TimeUnit
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.ChoiceChips
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

private val UNITS = listOf(TimeUnit.DAY to "days", TimeUnit.WEEK to "weeks", TimeUnit.MONTH to "months", TimeUnit.YEAR to "years")
private val ANCHORS = listOf(Anchor.SCHEDULE to "on a fixed schedule", Anchor.COMPLETION to "after I complete it")
private val DAILY_KINDS = listOf("" to "every day", "wd" to "weekdays only", "we" to "weekends only")

/**
 * The task form ("New task" / "Edit task"), field for field like the web TaskForm.
 * [task] is the task to edit (null = a new one). [prefill] is a ready draft for a new task (quick add, templates, calendar);
 * [presetAssetId] links a new task to an asset.
 */
@Composable
fun TaskForm(task: Task?, onClose: () -> Unit, prefill: Task? = null, presetAssetId: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val s = state.settings
    var t by remember {
        mutableStateOf(
            task ?: prefill?.let { p -> p.copy(id = p.id.ifBlank { Ids.uid() }, assetId = p.assetId ?: presetAssetId, createdAt = p.createdAt.ifEmpty { today() }) } ?: Task(
                id = Ids.uid(), title = "", priority = Priority.MEDIUM, status = TaskStatus.ACTIVE, dueDate = today(), reminders = s.taskReminders,
                history = emptyList(), createdAt = today(), assetId = presetAssetId,
            ),
        )
    }
    var repeat by remember { mutableStateOf(t.recurrence != null) }
    var rec by remember { mutableStateOf(t.recurrence ?: Recurrence(1, TimeUnit.MONTH, Anchor.SCHEDULE)) }
    var aimed by remember { mutableStateOf(false) }
    // "More details" starts open when any optional field already has a value, so nothing filled in is hidden
    var moreOpen by remember {
        mutableStateOf(
            !t.categoryId.isNullOrEmpty() || !t.areaId.isNullOrEmpty() || t.priority != Priority.MEDIUM || t.waiting != null || t.recurrence != null || !t.assetId.isNullOrEmpty() ||
                !t.blockedBy.isNullOrEmpty() || !t.goalId.isNullOrEmpty() || !t.notes.isNullOrEmpty() || !t.steps.isNullOrEmpty() || !t.tags.isNullOrEmpty() ||
                (t.amount ?: 0.0) != 0.0 || !t.attachments.isNullOrEmpty() || t.reminders != s.taskReminders,
        )
    }
    var clash by remember { mutableStateOf<Pair<Task, String>?>(null) }
    val scope = app.scope

    fun build(): Task {
        var r: Recurrence? = if (repeat) rec.copy(anchorDay = t.dueDate?.takeIf { it.isNotEmpty() }?.let { Engine.anchorDayOf(it) }) else null
        if (r != null && !(r.every == 1 && r.unit == TimeUnit.DAY)) r = r.copy(weekdays = null)
        // a time without a date would never show on the calendar, so it goes on today
        val dueDate = if (!t.dueTime.isNullOrEmpty() && t.dueDate.isNullOrEmpty()) today() else t.dueDate
        // editing to a later date counts as a push
        val pushed = if (task != null && !task.dueDate.isNullOrEmpty() && !dueDate.isNullOrEmpty() && dueDate > task.dueDate) TaskFlow.moveTask(task, dueDate, "edit").pushes else t.pushes
        return t.copy(pushes = pushed, dueDate = dueDate, title = t.title.trim(), recurrence = r, planRepeat = if (t.planId != null) ScheduleRules.recurrenceToRepeat(r) else t.planRepeat)
    }

    fun save(force: Task? = null) {
        if (t.title.trim().isEmpty()) return
        val out = force ?: build()
        if (force == null) {
            val c = if (out.status == TaskStatus.ACTIVE) ScheduleRules.clashesForTask(app.state, out) else emptyList()
            if (c.isNotEmpty()) {
                clash = out to (ScheduleRules.describeClash(c[0]) + if (c.size > 1) " (and ${c.size - 1} more time${if (c.size > 2) "s" else ""})" else "")
                return
            }
        }
        app.update { st ->
            val i = st.tasks.indexOfFirst { it.id == out.id }
            st.copy(tasks = if (i >= 0) st.tasks.toMutableList().also { it[i] = out } else listOf(out) + st.tasks)
        }
        app.toast(if (task != null) "Task saved" else "Task added")
        if (task != null && out.pushes != task.pushes) app.offerAfterPush(out)
        onClose()
    }

    fun onDeadline(v: String?) {
        val fill = v != null && task == null && (t.dueDate.isNullOrEmpty() || t.dueDate == today()) && Buffer.bufferOf(s.bufferDays) > 0
        if (fill) aimed = true
        t = if (fill) t.copy(deadline = v, dueDate = Buffer.aimDate(v!!, s.bufferDays)) else t.copy(deadline = v)
    }

    AddSheet(
        title = if (task != null) "Edit task" else "New task", onClose = onClose, onSave = { save() }, saveEnabled = t.title.trim().isNotEmpty(),
        deleteLabel = if (task != null) "Delete" else null,
        onDelete = if (task != null) ({
            scope.launch {
                if (app.ask("Delete this task?", "Its history is deleted too.", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != t.id }, t.id)) }
                    app.toast("Task deleted"); onClose()
                }
            }
        }) else null,
    ) {
        LTextField(t.title, { t = t.copy(title = it) }, label = "What needs doing?", placeholder = "e.g. Pay property tax")
        Grid2(
            { DateField(t.dueDate, { t = t.copy(dueDate = it) }, label = "Due date", optional = true) },
            { TimeField(t.dueTime, { t = t.copy(dueTime = it) }, label = "Time (optional)", optional = true) },
            {
                val len = t.durationMin ?: s.defaultDurationMin ?: 60
                DurationField(
                    t.durationMin, { t = t.copy(durationMin = it) }, label = "Length",
                    hint = if (!t.dueTime.isNullOrEmpty()) "Ends ${InputsParse.formatTime(InputsParse.minToHm(InputsParse.hmToMin(t.dueTime!!) + len))}, used to warn you about clashes" else "Add a time to check clashes",
                )
            },
            {
                val dl = t.deadline?.let { if (it.length == 10) it + "T23:59" else it }
                Field("Deadline (optional)", hint = if (aimed) "Aim date is set ${Buffer.bufferOf(s.bufferDays)} days earlier" else "Shows overdue once this passes") {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        DateField(dl?.take(10), { d -> onDeadline(d?.let { it + "T" + (dl?.drop(11) ?: "23:59") }) }, optional = true, placeholder = "No deadline")
                        if (dl != null) TimeField(dl.drop(11), { tm -> onDeadline(dl.take(10) + "T" + (tm ?: "23:59")) })
                    }
                }
            },
        )
        MoreDetails(moreOpen, { moreOpen = it }) {
            Grid2(
                { CategoryField(state, t.categoryId, { t = t.copy(categoryId = it) }) },
                {
                    val cur = Areas.areaById(state, t.areaId)
                    val list = Areas.visibleAreas(state)
                    SelectField(
                        listOf("" to "No area") + (if (cur?.hidden == true) listOf(cur.id to cur.name) else emptyList()) + list.map { it.id to it.name },
                        t.areaId ?: "", { t = t.copy(areaId = it.ifEmpty { null }) }, label = "Area", placeholder = "No area",
                    )
                },
            )
            SelectField(listOf(Priority.LOW to "Low", Priority.MEDIUM to "Medium", Priority.HIGH to "High", Priority.URGENT to "Urgent"), t.priority, { t = t.copy(priority = it) }, label = "Priority")
            // Waiting on someone (TaskWaiting)
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                val w = t.waiting
                CheckRow("Waiting on someone", w != null, { on -> t = t.copy(waiting = if (on) WaitingRules.startWaiting("", WaitingRules.defaultFollowUp()) else null) })
                if (w != null) {
                    LTextField(w.who, { v -> t = t.copy(waiting = w.copy(who = v)) }, label = "Waiting for", placeholder = "Who or what")
                    DateField(w.followUp, { v -> t = t.copy(waiting = w.copy(followUp = v)) }, label = "Follow up on", optional = true)
                }
            }
            CheckRow("Repeats", repeat, { repeat = it })
            if (repeat) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                NumberField(rec.every, { rec = rec.copy(every = it ?: 1) }, label = "Every", min = 1, max = 999)
                SelectField(UNITS, rec.unit, { rec = rec.copy(unit = it) }, sheetTitle = "Repeat unit")
                SelectField(ANCHORS, rec.anchor, { rec = rec.copy(anchor = it) }, sheetTitle = "Repeat from")
                if (rec.every == 1 && rec.unit == TimeUnit.DAY) {
                    val kind = if (rec.weekdays?.size == 5) "wd" else if (rec.weekdays?.size == 2) "we" else ""
                    SelectField(DAILY_KINDS, kind, { k -> rec = rec.copy(weekdays = if (k == "wd") listOf(1, 2, 3, 4, 5) else if (k == "we") listOf(0, 6) else null) }, sheetTitle = "Days")
                }
            }
            OffsetsField(t.reminders, { t = t.copy(reminders = it) }, "Remind me (days before)", "0 = on the day. Several allowed, e.g. 30, 7, 1")
            SelectField(listOf("" to "None") + state.assets.map { it.id to it.name }, t.assetId ?: "", { t = t.copy(assetId = it.ifEmpty { null }) }, label = "Linked asset", placeholder = "None")
            BlockersField(t, state.tasks) { t = t.copy(blockedBy = it) }
            val goals = state.goals.filter { it.done != true || it.id == t.goalId }
            if (goals.isNotEmpty()) SelectField(listOf("" to "None") + goals.map { it.id to it.name }, t.goalId ?: "", { t = t.copy(goalId = it.ifEmpty { null }) }, label = "Goal", placeholder = "None")
            LTextField(t.notes ?: "", { t = t.copy(notes = it.ifEmpty { null }) }, label = "Notes", singleLine = false, minLines = 3)
            StepsField(t.steps, t.doneWithSteps, { t = t.copy(steps = it) }, { t = t.copy(doneWithSteps = it) })
            // TaskExtras
            TagField(t.tags.orEmpty(), { v -> t = t.copy(tags = v.ifEmpty { null }) }, allTagNames(state))
            Grid2(
                { AmountField(t.amount, { t = t.copy(amount = it) }, label = "Bill amount (optional)", hint = "Shows under Money > Bills and is recorded when paid", currency = s.currency, placeholder = "e.g. 1,200") },
                {
                    CheckRow("Autopay (bank or card pays it; marked paid on the due date)", t.autopay == true, { t = t.copy(autopay = if (it) true else null) }, enabled = (t.amount ?: 0.0) != 0.0)
                },
            )
            AttachmentsField(t.attachments.orEmpty(), { t = t.copy(attachments = it) })
            val spent = state.focusSessions.filter { it.taskId == t.id }.sumOf { it.minutes }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (spent > 0) "Time spent focusing: ${fmtMinutes(spent)}." else "No focus time logged yet.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lc.faint)
            }
            GhostButton("Open focus timer", { app.go(Tab.TRACK, "timer"); onClose() }, Modifier.align(Alignment.Start))
        }
        SaveAsTemplate(t)
        if (task != null && (task.history.isNotEmpty() || (task.pushes?.size ?: 0) > 0)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("History", style = MaterialTheme.typography.titleSmall)
                for (p in task.pushes.orEmpty()) Note(Pushes.describePush(p) { Dates.nice(it, true) })
                for (c in task.history) Note(
                    "${if (c.skipped == true) "Skipped" else "Done"} ${Dates.nice(c.doneDate, true)} (due ${Dates.nice(c.dueDate, true)})" +
                        (if ((c.cost ?: 0.0) != 0.0) " \u00B7 ${money(c.cost, s.currency)}" else "") +
                        (if ((c.missed ?: 0) != 0) " \u00B7 missed ${c.missed}" else "") + (if (!c.notes.isNullOrEmpty()) " \u00B7 ${c.notes}" else ""),
                )
            }
        }
    }

    clash?.let { (out, text) ->
        ClashDialog(
            text,
            onKeep = { clash = null; save(out) },
            onMove = {
                clash = null
                val slot = ScheduleRules.nextFreeSlot(app.state, out)
                if (slot == null) { app.toast("No free slot found in the next 2 weeks"); return@ClashDialog }
                t = t.copy(dueDate = slot.date, dueTime = slot.time)
                app.toast("Moved to ${Dates.nice(slot.date)} ${ScheduleRules.niceTime(slot.time)}")
                save(out.copy(dueDate = slot.date, dueTime = slot.time))
            },
            onCancel = { clash = null },
        )
    }
}

/** "This clashes with your schedule": keep both, move to the next free slot, or cancel. */
@Composable
internal fun ClashDialog(sample: String, onKeep: () -> Unit, onMove: () -> Unit, onCancel: () -> Unit) {
    com.lifora.app.ui.components.GlassDialog(onCancel, properties = androidx.compose.ui.window.DialogProperties()) {
        androidx.compose.foundation.layout.Box {
            Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(22.dp), tint = Lc.warn)
                    Text("This clashes with your schedule", style = MaterialTheme.typography.titleMedium)
                }
                Text("Overlaps $sample.", style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    PrimaryButton("Move to next free slot", onMove)
                    GhostButton("Keep both", onKeep)
                    GhostButton("Cancel", onCancel)
                }
            }
        }
    }
}

/** Footer action of the task form: "Save as template" asks for a name inline, then keeps the task as a template. */
@Composable
private fun SaveAsTemplate(task: Task) {
    val app = LocalApp.current
    var open by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    if (task.title.trim().isEmpty()) return
    if (!open) {
        GhostButton("Save as template", { name = task.title.trim(); open = true }, Modifier.fillMaxWidth())
        return
    }
    fun save() {
        val tpl = TaskTemplate(
            id = Ids.uid(), name = name.trim().ifEmpty { task.title.trim() }, title = task.title.trim(), steps = task.steps.orEmpty().map { it.title },
            notes = task.notes?.takeIf { it.isNotEmpty() }, areaId = task.areaId?.takeIf { it.isNotEmpty() }, categoryId = task.categoryId?.takeIf { it.isNotEmpty() },
            tags = task.tags?.takeIf { it.isNotEmpty() }, durationMin = task.durationMin?.takeIf { it != 0 }, priority = task.priority, createdAt = today(),
        )
        app.update { it.copy(templates = it.templates + tpl) }
        app.toast("Template saved")
        open = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        LTextField(name, { name = it }, placeholder = "Template name", description = "Template name")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Save template", { save() }, enabled = name.trim().isNotEmpty())
            GhostButton("Cancel", { open = false })
        }
    }
}
