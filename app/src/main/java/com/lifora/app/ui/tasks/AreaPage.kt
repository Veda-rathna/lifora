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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.AreaView
import com.lifora.app.domain.Critical
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.TaskFlow
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.StatItem
import com.lifora.app.ui.components.StatPanel
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
private fun Dot(color: Color) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) }

/** One life area: last done, this month, its open tasks, habits and goals (AreaPage.tsx). Back (button or phone back) calls [onBack]. */
@Composable
fun AreaPage(areaId: String, onBack: () -> Unit, pad: PaddingValues = PaddingValues()) {
    val state = appState()
    val ref = Dates.today()
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var completeId by rememberSaveable { mutableStateOf<String?>(null) }
    var waitId by rememberSaveable { mutableStateOf<String?>(null) }
    val stepsOpen = remember { mutableStateListOf<String>() }
    val paused = state.plans.filter { it.paused }.map { it.id }.toSet()
    val crit = remember(state, ref) { Critical.criticalTasks(state, ref).associate { it.task.id to it.reasons.firstOrNull() } }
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
        val stats = listOfNotNull(
            StatItem("Done this month", "${s.doneLast30}").takeIf { s.doneLast30 > 0 || s.focusMinLast30 > 0 },
            StatItem("Focus this month", "$hoursText h").takeIf { s.doneLast30 > 0 || s.focusMinLast30 > 0 },
            s.lastDone?.let { StatItem("Last done", Dates.relative(it.date, ref).replaceFirstChar { c -> c.uppercase() }, it.title) },
        )
        if (stats.isNotEmpty()) item { StatPanel(stats) }
        if (s.openTasks.isNotEmpty()) item { SectionHeader("Tasks", Modifier.semantics(mergeDescendants = true) { heading() }, count = s.openTasks.size) }
        for (t in if (all) s.openTasks else s.openTasks.take(8)) item("t:${t.id}") {
            val tab = when { t.inbox == true -> Inbox.TAB_INBOX; t.waiting != null -> Inbox.TAB_WAITING; t.someday == true -> Inbox.TAB_SOMEDAY; else -> Inbox.TAB_ACTIVE }
            TaskRow(
                t, tab, state, ref, paused = !t.planId.isNullOrEmpty() && t.planId in paused, critReason = crit[t.id]?.takeIf { it != "High" }, isCrit = crit.containsKey(t.id), areaLabel = "",
                stepsOpen = t.id in stepsOpen, onToggleSteps = { if (t.id in stepsOpen) stepsOpen.remove(t.id) else stepsOpen.add(t.id) }, onOpen = { editId = t.id },
                onDone = {
                    app.scope.launch {
                        val w = TaskFlow.openBlockers(t, app.state.tasks).firstOrNull()
                        if (w == null || app.ask("Still waiting", "This task is still waiting on ${w.title}. Mark done anyway?", ok = "Mark done")) completeId = t.id
                    }
                },
                onWait = { waitId = t.id },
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
    state.tasks.find { it.id == waitId }?.let { WaitingDialog(it) { waitId = null } }
    state.tasks.find { it.id == completeId }?.let { CompleteModal(it) { completeId = null } }
}
