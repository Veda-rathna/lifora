package com.lifora.app.ui.home

import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.CardTitle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Stuck
import com.lifora.app.domain.TaskFlow
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Stuck tasks for the weekly review (StuckSection.tsx): pushed again and again, long overdue, or long waiting. Used by the Track tab's Review. */
@Composable
fun StuckSection(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val items = remember(state, ref) { Stuck.stuckTasks(state, ref) }
    var dating by remember { mutableStateOf<String?>(null) }
    fun change(id: String, msg: String, undo: Boolean, fn: (Task) -> Task) {
        val before = app.state.tasks.find { it.id == id } ?: return
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) fn(it) else it }) }
        app.toast(msg, if (undo) ({ app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) before else it }) } }) else null)
    }
    LCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle("Stuck")
            Text("  ${items.size}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        if (items.isEmpty()) Text("Nothing stuck. Nice.", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.xs))
        else Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((task, _, label) in items) {
                val words: @Composable (Modifier) -> Unit = { m ->
                    Column(m) {
                        Text(task.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                }
                val tight = tight()
                if (tight) words(Modifier.padding(top = Space.sm))
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.End)) {
                    if (!tight) words(Modifier.weight(1f))
                    GhostButton("New date", { dating = if (dating == task.id) null else task.id })
                    MoreMenu(
                        "More actions for ${task.title}",
                        listOf(
                            MoreItem("Keep", Icons.Outlined.Check, { change(task.id, "Hidden from Stuck for 30 days", true) { it.copy(stuckOkUntil = Dates.addDays(ref, 30)) } }),
                            MoreItem("Someday", Icons.Outlined.Schedule, { change(task.id, "Moved to Someday", true) { it.copy(someday = true) } }),
                            MoreItem("Drop", Icons.Outlined.Close, { change(task.id, "Dropped", true) { it.copy(status = TaskStatus.ARCHIVED) } }),
                        ),
                    )
                }
                if (dating == task.id) DateField(null, { v ->
                    if (v != null) {
                        dating = null
                        val n = TaskFlow.moveTask(task, v, "review")
                        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == task.id) n else it }) }
                        app.toast("Moved to ${Dates.nice(v)}") { app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == task.id) task else it }) } }
                    }
                }, Modifier.fillMaxWidth().padding(bottom = Space.sm), label = "New date for ${task.title}", min = ref)
            }
        }
    }
}
