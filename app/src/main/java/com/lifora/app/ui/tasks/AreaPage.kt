package com.lifora.app.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.AreaView
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.overdueText
import com.lifora.app.ui.home.whenText
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

@Composable
private fun Dot(color: Color) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) }

/** One life area: last done, this month, its open tasks, habits and goals (AreaPage.tsx). Back (button or phone back) calls [onBack]. */
@Composable
fun AreaPage(areaId: String, onBack: () -> Unit, pad: PaddingValues = PaddingValues()) {
    val state = appState()
    val ref = Dates.today()
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var all by rememberSaveable { mutableStateOf(false) }
    val app = LocalApp.current
    BackHandler(true, onBack)
    val s = AreaView.areaSummary(state, areaId, ref)
    val hours = Math.round(s.focusMinLast30 / 60.0 * 10) / 10.0
    val hoursText = if (hours == Math.floor(hours)) hours.toLong().toString() else hours.toString()
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (s.openTasks.isEmpty() && s.habits.isEmpty() && s.goals.isEmpty() && s.lastDone == null) item {
            EmptyState("Nothing here yet", "Tasks, habits and goals of this area show here.", icon = Icons.Outlined.Category)
        }
        if (s.doneLast30 > 0 || s.focusMinLast30 > 0) item { StatPanel(listOf(StatItem("Done this month", "${s.doneLast30}"), StatItem("Focus this month", "$hoursText h"))) }
        if (s.lastDone != null) item { Text("Last done ${Dates.relative(s.lastDone.date, ref)}: ${s.lastDone.title}", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (s.openTasks.isNotEmpty()) item { SectionHeader("Tasks", Modifier.semantics(mergeDescendants = true) { heading() }, count = s.openTasks.size) }
        for (t in if (all) s.openTasks else s.openTasks.take(8)) item("t:${t.id}") {
            val overdue = Engine.taskStatus(t, ref) == "overdue"
            ListRow(
                t.title, meta = if (t.dueDate.isNullOrEmpty()) "No date" else if (overdue) overdueText(t.dueDate, ref) else whenText(t.dueDate, t.dueTime, ref),
                metaColor = if (overdue) Lc.bad else Color.Unspecified, onClick = { editId = t.id },
            )
        }
        if (s.openTasks.size > 8 && !all) item { ListRow("Show all", onClick = { all = true }, amount = "${s.openTasks.size}", amountColor = Lc.muted) }
        if (s.habits.isNotEmpty()) item { SectionHeader("Habits", Modifier.semantics(mergeDescendants = true) { heading() }) }
        for (h in s.habits) item("h:${h.id}") { ListRow(h.name, leading = { Dot(parseHexColor(h.color)) }, onClick = { app.go(Tab.TRACK, h.id) }) }
        if (s.goals.isNotEmpty()) item { SectionHeader("Goals", Modifier.semantics(mergeDescendants = true) { heading() }) }
        for (g in s.goals) item("g:${g.id}") {
            ListRow(g.name, meta = if (!g.targetDate.isNullOrEmpty()) "By ${Dates.nice(g.targetDate)}" else null, leading = { Dot(parseHexColor(g.color)) }, onClick = { app.go(Tab.TRACK, g.id) })
        }
    }
    state.tasks.find { it.id == editId }?.let { TaskForm(it, { editId = null }) }
}
