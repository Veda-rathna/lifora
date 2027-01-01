package com.lifora.app.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.AutoSchedule
import com.lifora.app.domain.Dates
import com.lifora.app.domain.DayTypes
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Auto-plan (AutoPlan.tsx): finds free slots for tasks without a time, urgent and earlier-due first. Nothing changes until Place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoPlanSheet(taskIds: List<String>?, startDays: Int?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val base = remember { AutoSchedule.defaultAutoOptions(app.seen) }
    var days by remember { mutableStateOf(startDays ?: if (taskIds != null) 7 else base.days) }
    var ws by remember { mutableStateOf(base.workStart) }
    var we by remember { mutableStateOf(base.workEnd) }
    val r = remember(state, days, ws, we, taskIds) { AutoSchedule.autoSchedule(state, base.copy(days = days, workStart = ws, workEnd = we), taskIds) }
    var off by remember { mutableStateOf(setOf<String>()) }
    val chosen = r.placed.filter { it.taskId !in off }
    fun apply() {
        val placed = chosen.mapTo(HashSet()) { it.taskId }
        val before = app.state.tasks.filter { it.id in placed }.associateBy { it.id }
        app.update { st -> st.copy(tasks = AutoSchedule.applyProposals(st.tasks, chosen), settings = st.settings.copy(workStart = ws, workEnd = we)) }
        app.toast("${chosen.size} task${if (chosen.size == 1) "" else "s"} placed in your calendar") { app.update { st -> st.copy(tasks = st.tasks.map { before[it.id] ?: it }) } }
        onClose()
    }
    val due = remember(state) { state.tasks.associate { it.id to ScheduleRules.effectiveDue(it)?.take(10) } }
    fun meta(p: AutoSchedule.Proposal): String {
        val d = due[p.taskId]
        val first = if (p.late) "After its due date" else if (d.isNullOrEmpty()) "No due date" else if (d < Dates.today()) "Overdue" else "Due ${Dates.nice(d)}"
        return "$first \u00B7 ${p.durationMin} min"
    }
    SheetFrame("Auto-plan", onClose, maxWidth = 640, footer = {
        FormFooter(onClose, "Place ${if (chosen.isEmpty()) "" else "${chosen.size} "}task${if (chosen.size == 1) "" else "s"}", { apply() }, chosen.isNotEmpty(), null, null, false, "Cancel")
    }) {
        Text("Nothing changes until you press Place.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        val ranges = listOf(1, 3, 7, 14).let { if (days in it) it else (it + days).sorted() }
        SelectField(ranges.map { "$it" to if (it == 1) "Today" else "$it days" }, "$days", { days = it.toInt() }, label = "Days to plan")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            TimeField(ws, { if (it != null) ws = it }, Modifier.widthIn(min = 140.dp, max = 200.dp).weight(1f), label = "From")
            TimeField(we, { if (it != null) we = it }, Modifier.widthIn(min = 140.dp, max = 200.dp).weight(1f), label = "Until")
        }
        val own = (0 until days).mapNotNull { DayTypes.on(state, Dates.addDays(base.from, it)) }.filter { it.noPlan == true || it.planFrom != null }.distinctBy { it.id }
        if (own.isNotEmpty()) Note("Own hours from your day types: ${own.joinToString { it.name }}.")
        if (r.placed.isEmpty() && r.unplaced.isEmpty()) EmptyState("Nothing to place", "Tasks without a time show up here.", icon = Icons.Outlined.EventAvailable)
        else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            var last = ""
            for (p in r.placed) {
                if (p.date != last) { last = p.date; Text(Dates.nice(p.date), style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.padding(top = Space.sm)) }
                val on = p.taskId !in off
                ListRow(
                    p.title, Modifier.alpha(if (on) 1f else .55f).semantics { role = Role.Checkbox; toggleableState = if (on) ToggleableState.On else ToggleableState.Off },
                    meta = meta(p), metaColor = if (p.late) Lc.warn else Lc.muted, onClick = { off = if (on) off + p.taskId else off - p.taskId },
                    leading = { GlassCheck(on) }, amount = ScheduleRules.niceTime(p.time),
                )
            }
            for (u in r.unplaced) ListRow(u.title, meta = u.why, leading = { Icon(Icons.Outlined.WarningAmber, null, tint = Lc.warn) })
        }
    }
}
