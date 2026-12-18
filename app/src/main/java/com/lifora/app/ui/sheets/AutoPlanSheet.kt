package com.lifora.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.AutoSchedule
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.ui.components.ChoiceChips
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Auto-plan (AutoPlan.tsx): finds free slots for tasks without a time, urgent and earlier-due first. Nothing changes until Place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoPlanSheet(taskIds: List<String>?, startDays: Int?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val base = remember { AutoSchedule.defaultAutoOptions(app.state) }
    var days by remember { mutableStateOf(startDays ?: if (taskIds != null) 7 else base.days) }
    var ws by remember { mutableStateOf(base.workStart) }
    var we by remember { mutableStateOf(base.workEnd) }
    val r = remember(state, days, ws, we, taskIds) { AutoSchedule.autoSchedule(state, base.copy(days = days, workStart = ws, workEnd = we), taskIds) }
    var off by remember { mutableStateOf(setOf<String>()) }
    val chosen = r.placed.filter { it.taskId !in off }
    fun apply() {
        val before = app.state.tasks
        app.update { st -> st.copy(tasks = AutoSchedule.applyProposals(st.tasks, chosen), settings = st.settings.copy(workStart = ws, workEnd = we)) }
        app.toast("${chosen.size} task${if (chosen.size == 1) "" else "s"} placed in your calendar") { app.update { it.copy(tasks = before) } }
        onClose()
    }
    SheetFrame("Auto-plan", onClose, maxWidth = 640, footer = {
        Text("${chosen.size} of ${r.placed.size} selected", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.weight(1f))
        GhostButton("Cancel", onClose)
        PrimaryButton("Place ${if (chosen.isEmpty()) "" else "${chosen.size} "}task${if (chosen.size == 1) "" else "s"}", { apply() }, enabled = chosen.isNotEmpty())
    }) {
        Text("Tasks without a time are placed into free time, urgent and earlier-due first, with a short gap between things. Nothing changes until you press Place.", color = Lc.muted)
        ChoiceChips(listOf(1 to "Today", 3 to "3 days", 7 to "7 days", 14 to "14 days"), days, { days = it })
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            TimeField(ws, { if (it != null) ws = it }, Modifier.widthIn(min = 140.dp, max = 200.dp).weight(1f), label = "From")
            TimeField(we, { if (it != null) we = it }, Modifier.widthIn(min = 140.dp, max = 200.dp).weight(1f), label = "Until")
        }
        if (r.placed.isEmpty() && r.unplaced.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("Nothing to place", style = MaterialTheme.typography.titleSmall)
                Text("Every active task in this window already has a time. Tasks without a time (and without a repeat or bill amount) show up here.", color = Lc.muted, style = MaterialTheme.typography.bodyMedium)
            }
        } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            var last = ""
            for (p in r.placed) {
                if (p.date != last) { last = p.date; Text(Dates.nice(p.date), style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.padding(top = Space.sm)) }
                val on = p.taskId !in off
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lc.panel2).alpha(if (on) 1f else .55f)
                        .clickable(role = Role.Checkbox) { off = if (on) off + p.taskId else off - p.taskId }
                        .semantics(mergeDescendants = true) { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }
                        .heightIn(min = 52.dp).padding(horizontal = Space.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = Lc.accent, checkmarkColor = Lc.onAccent, uncheckedColor = Lc.muted))
                    Text(ScheduleRules.niceTime(p.time), style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(p.reason + if (p.late) " · after its due date" else "", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                }
            }
            for (u in r.unplaced) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lc.panel2).alpha(.55f).heightIn(min = 52.dp).padding(horizontal = Space.md, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Lc.warn)
                Column(Modifier.weight(1f)) {
                    Text(u.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(u.why, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
            }
        }
    }
}
