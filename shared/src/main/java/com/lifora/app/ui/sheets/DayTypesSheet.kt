package com.lifora.app.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.core.StateMerge
import com.lifora.app.domain.Dates
import com.lifora.app.domain.DayTypes
import com.lifora.app.domain.Ids
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.DayTask
import com.lifora.app.model.DayType
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.add.formEdit
import com.lifora.app.ui.calendar.CalLayout
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.ColorField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GroupTitle
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** "Day types": which kind of day a date is ("College day", "Free day"), and the kinds themselves. A tap on a kind gives it to the date above. */
@Composable
fun DayTypesSheet(start: String?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val today = Dates.today()
    var date by rememberSaveable { mutableStateOf(start?.takeIf { it >= today } ?: today) }
    var editing by remember { mutableStateOf<DayType?>(null) }
    var adding by remember { mutableStateOf(false) }
    if (adding) { DayTypeForm(null) { adding = false }; return }
    editing?.let { DayTypeForm(it) { editing = null }; return }
    val now = DayTypes.on(state, date)
    TSheet("Day types", onClose, footer = { SecondaryButton("New day type", { adding = true }, icon = Icons.Outlined.Add) }) {
        if (state.dayTypes.isEmpty()) EmptyState("No day types yet", "Save how a college day or a free day looks: its busy hours and its tasks. Then pick it for any date.", icon = Icons.Outlined.EventNote)
        else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                DateField(date, { if (it != null) date = it }, Modifier.weight(1f), label = weekday(date), min = today)
                IconButton({ date = Dates.addDays(date, 1) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.ChevronRight, "Next day", tint = Lc.muted) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                TypeRow("Usual day", "Your repeating tasks and planning hours", now == null, { app.setDayType(date, null) })
                for (t in state.dayTypes) key(t.id) {
                    TypeRow(t.name, DayTypes.summary(state, t), now?.id == t.id, { app.setDayType(date, t.id) }) {
                        IconButton({ editing = t }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Edit, "Edit ${t.name}", Modifier.size(20.dp), tint = Lc.muted) }
                    }
                }
            }
            val coming = state.days.filter { it.id >= today }.mapNotNull { m -> DayTypes.find(state, m.type)?.let { m.id to it } }.take(SHOWN)
            if (coming.isNotEmpty()) {
                GroupTitle("Coming up")
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { for ((d, t) in coming) key(d) { ListRow("${weekday(d)}, ${Dates.nice(d)}", meta = t.name, onClick = { date = d }) } }
            }
        }
    }
}

private const val SHOWN = 14
/** Days of a type are often irregular, so the name of the day matters more than the date. */
private fun weekday(date: String) = CalLayout.WD_LONG[(Dates.weekday(date) + 6) % 7]

@Composable
private fun TypeRow(name: String, about: String, on: Boolean, onPick: () -> Unit, edit: (@Composable () -> Unit)? = null) = ListRow(
    name, Modifier.semantics { role = Role.RadioButton; selected = on }, meta = about, metaLines = 2, onClick = onPick,
    leading = { com.lifora.app.ui.components.GlassCheck(on) }, accent = if (on) Lc.accent else null, trailing = edit?.let { e -> { e() } },
)

internal fun AppController.setDayType(date: String, type: String?) {
    val before = state
    if (DayTypes.on(before, date)?.id == type) return
    update { DayTypes.set(it, date, type) }
    val after = state
    toast("${Dates.nice(date)}: ${DayTypes.find(after, type)?.name ?: "usual day"}") { update { StateMerge.back(before, after, it) } }
}

/** "New day type" ([type] is null) and "Edit day type". What changes here also changes on the dates still to come that have it. */
@Composable
fun DayTypeForm(type: DayType?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    var t by remember { mutableStateOf(type ?: DayType(Ids.uid(), "", createdAt = nowIsoString())) }
    var leaving by remember { mutableStateOf(!t.leaveOut.isNullOrEmpty()) }
    fun wrong(from: String?, to: String?) = (from == null) != (to == null) || from != null && to != null && to <= from
    val busyWrong = wrong(t.busyFrom, t.busyTo); val planWrong = t.noPlan != true && wrong(t.planFrom, t.planTo)
    val missing = if (t.name.isBlank()) "Add a name" else if (busyWrong || planWrong) "Each start needs a later end" else null
    fun save() {
        if (missing != null) return
        val out = t.copy(name = t.name.trim(), tasks = t.tasks.filter { it.title.isNotBlank() }.map { it.copy(title = it.title.trim()) }, leaveOut = t.leaveOut?.ifEmpty { null })
        app.update { st -> DayTypes.save(st, formEdit(type, out, DayTypes.find(st, out.id))) }
        app.toast(if (type != null) "Day type saved" else "Day type added")
        onClose()
    }
    fun remove() {
        app.scope.launch {
            if (!app.ask("Delete \"${type!!.name}\"?", "Dates still to come that have it are usual days again.", ok = "Delete", danger = true)) return@launch
            app.delete("Day type deleted") { DayTypes.remove(it, type.id) }
            onClose()
        }
    }
    AddSheet(if (type != null) "Edit day type" else "New day type", onClose, { save() }, missing == null, missing = missing,
        deleteLabel = if (type != null) "Delete" else null, onDelete = if (type != null) ({ remove() }) else null) {
        Grid2({ LTextField(t.name, { t = t.copy(name = it) }, label = "Name", placeholder = "e.g. College day") }, { ColorField(t.color, { t = t.copy(color = it) }, label = "Colour") })
        GroupTitle("Busy hours")
        Note("When you are away or taken. Auto-plan keeps clear of them.")
        Grid2(
            { TimeField(t.busyFrom, { t = t.copy(busyFrom = it) }, label = "Busy from", optional = true, placeholder = "Not busy") },
            { TimeField(t.busyTo, { t = t.copy(busyTo = it) }, label = "Busy until", optional = true, placeholder = "Not busy") },
        )
        ToggleRow("Plan tasks on this day", t.noPlan != true, { on -> t = t.copy(noPlan = if (on) null else true) }, sub = "Auto-plan may use it")
        if (t.noPlan != true) Grid2(
            { TimeField(t.planFrom, { t = t.copy(planFrom = it) }, label = "Plan from", optional = true, placeholder = "As usual") },
            { TimeField(t.planTo, { t = t.copy(planTo = it) }, label = "Plan until", optional = true, placeholder = "As usual") },
        )
        GroupTitle("Tasks of this day")
        for ((i, d) in t.tasks.withIndex()) key(d.id) {
            fun change(new: DayTask) { t = t.copy(tasks = t.tasks.map { if (it.id == d.id) new else it }) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Box(Modifier.weight(1f)) { LTextField(d.title, { change(d.copy(title = it)) }, label = "Task ${i + 1}", placeholder = "e.g. Pack my bag") }
                IconButton({ t = t.copy(tasks = t.tasks.filter { it.id != d.id }) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, "Remove task ${i + 1}", Modifier.size(20.dp), tint = Lc.muted) }
            }
            Grid2({ TimeField(d.time, { change(d.copy(time = it)) }, label = "Time", optional = true) }, { DurationField(d.durationMin, { change(d.copy(durationMin = it)) }, label = "Length", start = d.time) })
        }
        SecondaryButton("Add a task", { t = t.copy(tasks = t.tasks + DayTask(Ids.uid(), "")) }, icon = Icons.Outlined.Add)
        // one that was chosen stays in the list, so it can be taken out again
        val repeating = state.tasks.filter { DayTypes.canLeave(it) }.sortedBy { it.title.lowercase() }
        if (repeating.isNotEmpty()) MoreDetails(leaving, { leaving = it }, label = "Leave out repeating tasks", sub = "They skip this day and come back on the next") {
            Column { for (r in repeating) key(r.id) { CheckRow(r.title, t.leaveOut?.containsKey(r.id) == true, { on -> t = t.copy(leaveOut = if (on) t.leaveOut.orEmpty() + (r.id to 1) else t.leaveOut.orEmpty() - r.id) }) } }
        }
    }
}
