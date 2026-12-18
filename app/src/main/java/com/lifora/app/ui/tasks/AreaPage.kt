package com.lifora.app.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.AreaView
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

@Composable
private fun Dot(color: Color) { Box(Modifier.size(12.dp).clip(CircleShape).background(color)) }

/** One life area: last done, this month, its open tasks, habits and goals (AreaPage.tsx). Back (button or phone back) calls [onBack]. */
@Composable
fun AreaPage(areaId: String, onBack: () -> Unit) {
    val state = appState()
    val ref = Dates.today()
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(true, onBack)
    val area = Areas.areaById(state, areaId)
    val s = AreaView.areaSummary(state, areaId, ref)
    val hours = Math.round(s.focusMinLast30 / 60.0 * 10) / 10.0
    val hoursText = if (hours == Math.floor(hours)) hours.toLong().toString() else hours.toString()
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = Space.xs, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                IconButton(onBack, Modifier.size(Space.tap)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                Dot(area?.let { parseHexColor(it.color) } ?: Lc.muted)
                Text(area?.name ?: "Area", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
            }
        }
        item { Text(if (s.lastDone != null) "Last done: ${s.lastDone.title}, ${Dates.relative(s.lastDone.date, ref)}" else "Nothing done here yet", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        item { Text("This month: ${s.doneLast30} done, $hoursText h focus", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        item { Text("Tasks", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.md).semantics { heading() }) }
        if (s.openTasks.isEmpty()) item { Text("No open tasks.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        else for (t in s.openTasks.take(8)) item("t:${t.id}") {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Space.tap).clickable(role = Role.Button) { editId = t.id }.padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(if (!t.dueDate.isNullOrEmpty()) Dates.nice(t.dueDate) else "No date", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        if (s.openTasks.size > 8) item { Text("and ${s.openTasks.size - 8} more", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        item { Text("Habits", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.md).semantics { heading() }) }
        if (s.habits.isEmpty()) item { Text("No habits.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        else for (h in s.habits) item("h:${h.id}") {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Dot(parseHexColor(h.color)); Text(h.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
        item { Text("Goals", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.md).semantics { heading() }) }
        if (s.goals.isEmpty()) item { Text("No goals.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
        else for (g in s.goals) item("g:${g.id}") {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Dot(parseHexColor(g.color)); Text(g.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (!g.targetDate.isNullOrEmpty()) Text(Dates.nice(g.targetDate), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
    }
    state.tasks.find { it.id == editId }?.let { TaskForm(it, { editId = null }) }
}
