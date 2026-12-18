package com.lifora.app.ui.track

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Habits
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.HeatCell
import com.lifora.app.ui.components.HeatmapGrid
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Habits sub-tab (Track.tsx Habits): today's checks, a week strip per habit, and the heatmap card. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.habitsItems(
    state: State, showArchived: Boolean, setArchived: (Boolean) -> Unit, pick: String?, setPick: (String?) -> Unit, onEdit: (String?) -> Unit,
) {
    val ref = Dates.today()
    val habits = state.habits.filter { (it.archived == true) == showArchived }
    val todays = habits.filter { Habits.plannedOn(it, ref) }
    val doneCount = todays.count { Habits.doneOn(it, ref) }
    val week = (0 until 7).map { Dates.addDays(ref, it - 6) }

    item("habits-bar") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (habits.isNotEmpty()) {
                if (showArchived) Text("Archived", style = MaterialTheme.typography.titleMedium)
                else {
                    Text("Today", style = MaterialTheme.typography.titleMedium)
                    Text("  $doneCount/${todays.size}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
            }
            Box(Modifier.weight(1f))
            if (state.habits.any { it.archived == true }) GhostButton(if (showArchived) "Active" else "Archived", { setArchived(!showArchived) })
        }
    }
    if (habits.isEmpty()) {
        item("habits-empty") {
            if (showArchived) EmptyState("No archived habits", "Habits you archive are kept here.", icon = Icons.Outlined.Repeat)
            else TipEmpty("track-habits", { onEdit(NEW) })
        }
    } else {
        item("habits-cap") { Text("Last 7 days, ending today", style = MaterialTheme.typography.labelSmall, color = Lc.muted) }
        items(habits.size, key = { habits[it].id }) { k -> HabitRow(habits[k], ref, week, onEdit) }
        item("habits-heat") { HeatCard(habits, ref, pick, setPick) }
    }
}

internal const val NEW = "+"

private fun tap(app: AppController, h: Habit, d: String, step: Int = 1) =
    app.update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) Habits.checkIn(it, d, step) else it }) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitRow(h: Habit, ref: String, week: List<String>, onEdit: (String?) -> Unit) {
    val app = LocalApp.current
    val state = com.lifora.app.ui.shell.appState()
    val sk = Habits.streak(h, ref)
    val c = Habits.countOn(h, ref)
    val planned = Habits.plannedOn(h, ref)
    val done = Habits.doneOn(h, ref)
    val area = com.lifora.app.domain.Areas.areaById(state, h.areaId)
    val goal = state.goals.find { it.id == h.goalId }
    val parts = buildList<@Composable () -> Unit> {
        if (area != null) add { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Dot(parseHexColor(area.color), 8.dp); SubText(area.name) } }
        add { SubText(if (planned) (if (h.target > 1) "$c of ${h.target} today" else if (done) "Done today" else "Not yet today") else "Rest day") }
        if (!h.time.isNullOrEmpty()) add { SubText(CalendarRules.labelTime(ScheduleRules.toMin(h.time))) }
        if (!h.days.isNullOrEmpty()) add { SubText(h.days.joinToString(" ") { DAY_NAMES_SHORT[it] }) }
        if (goal != null) add { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Dot(parseHexColor(goal.color), 8.dp); SubText(goal.name) } }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel).padding(start = Space.sm, end = Space.xs, top = Space.xs, bottom = Space.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HabitCheck(h, c, done, planned || c > 0) { tap(app, h, ref) }
            Column(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { onEdit(h.id) }.padding(horizontal = Space.sm, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
                Text(h.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(0.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    parts.forEachIndexed { i, p -> if (i > 0) SubText("\u00b7"); p() }
                }
            }
            Row(
                Modifier.widthIn(min = 40.dp).semantics(mergeDescendants = true) { contentDescription = "Streak ${sk.current} days, best ${sk.best} days" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.size(18.dp), tint = if (sk.current > 0) Lc.ink else Lc.muted)
                Text("${sk.current}", style = MaterialTheme.typography.titleSmall)
            }
            MoreMenu("More actions for ${h.name}", listOf(
                MoreItem("One less", Icons.Outlined.Remove, { tap(app, h, ref, -1) }, hidden = !(h.target > 1 && planned && c > 0)),
                MoreItem("Edit", Icons.Outlined.Edit, { onEdit(h.id) }),
                MoreItem(if (h.archived == true) "Restore" else "Archive", Icons.Outlined.Inventory2, {
                    app.update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) it.copy(archived = !(it.archived == true)) else it }) }
                }),
            ))
        }
        WeekStrip(h, week) { d -> tap(app, h, d) }
    }
}

@Composable
private fun SubText(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Lc.muted)

/** Box with a tick (one a day) or a ring with the count (several a day). */
@Composable
private fun HabitCheck(h: Habit, c: Int, done: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val col = parseHexColor(h.color)
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onTap)
            .clearAndSetSemantics { role = Role.Button; contentDescription = if (done) "Undo ${h.name} today" else "Mark ${h.name} done today" },
        contentAlignment = Alignment.Center,
    ) {
        if (h.target > 1) RingProgress(c.toFloat() / h.target, "$c", size = 40.dp, stroke = 4.dp, color = col)
        else Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(if (done) col else Color.Transparent).border(1.5.dp, col, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = Lc.bg) }
    }
}

/** Last 7 days: seven 40dp buttons from 600dp wide; on phones a compact strip that opens a sheet of bigger buttons. */
@Composable
private fun WeekStrip(h: Habit, week: List<String>, onTap: (String) -> Unit) {
    val roomy = LocalConfiguration.current.screenWidthDp >= 600
    var open by remember { mutableStateOf(false) }
    fun letter(d: String) = DAY_LETTERS[Dates.weekday(d)]
    fun desc(d: String) = "${Dates.nice(d)}: ${if (Habits.doneOn(h, d)) "done" else "not done"}"
    @Composable fun day(d: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier) {
        val on = Habits.doneOn(h, d)
        val part = !on && Habits.countOn(h, d) > 0
        val rest = !Habits.plannedOn(h, d)
        val today = d == week.last()
        Box(
            modifier.heightIn(min = size).clip(RoundedCornerShape(8.dp))
                .background(if (on) Lc.ink.copy(alpha = .14f) else Color.Transparent)
                .border(1.dp, if (part || today) Lc.ink else if (rest && !on) Lc.line2.copy(alpha = .6f) else if (size > 40.dp) Lc.line else Color.Transparent, RoundedCornerShape(8.dp))
                .clickable(role = Role.Checkbox) { onTap(d) }
                .semantics { contentDescription = desc(d); stateDescription = if (on) "Done" else "Not done" },
            contentAlignment = Alignment.Center,
        ) {
            Text(letter(d), style = MaterialTheme.typography.labelSmall, color = if (on || part || today) Lc.ink else Lc.muted, fontWeight = if (on || today) FontWeight.Bold else FontWeight.Normal)
        }
    }
    if (roomy) {
        Row(Modifier.padding(start = 56.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (d in week) day(d, 40.dp, Modifier.size(40.dp)) }
    } else {
        Row(
            Modifier.padding(start = 56.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, Lc.line, RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { open = true }.semantics { contentDescription = "Edit last 7 days" }.padding(horizontal = Space.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (d in week) {
                val on = Habits.doneOn(h, d)
                val part = !on && Habits.countOn(h, d) > 0
                val rest = !Habits.plannedOn(h, d)
                Column(Modifier.widthIn(min = 20.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(letter(d), style = MaterialTheme.typography.labelSmall, color = if (d == week.last()) Lc.ink else Lc.muted, fontWeight = if (d == week.last()) FontWeight.Bold else FontWeight.Normal)
                    Box(
                        Modifier.size(8.dp).clip(CircleShape).background(if (on) Lc.ink else Color.Transparent)
                            .border(1.dp, if (on || part) Lc.ink else Lc.line2.copy(alpha = if (rest) .6f else 1f), CircleShape),
                    )
                }
            }
        }
        if (open) TSheet(h.name, { open = false }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (d in week) day(d, 44.dp, Modifier.weight(1f)) }
            Text("Tap a day to check it in or take it back.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}

private fun heatColor(level: Int): Color = when (level) { 0 -> Color(0xFF303035); 1 -> Color(0xFFF2F2F3).copy(alpha = .28f); 2 -> Color(0xFFF2F2F3).copy(alpha = .5f); 3 -> Color(0xFFF2F2F3).copy(alpha = .75f); else -> Color(0xFFF2F2F3) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatCard(habits: List<Habit>, ref: String, pick: String?, setPick: (String?) -> Unit) {
    val weeks = if (LocalConfiguration.current.screenWidthDp >= 600) 18 else 12
    val shown = if (pick != null && habits.any { it.id == pick }) pick else null
    val heatFor = if (shown != null) habits.filter { it.id == shown } else habits
    val cols = remember(heatFor, ref, weeks) {
        Habits.heatmap(heatFor, ref, weeks).map { col -> col.map { HeatCell(it.date, it.level, it.ratio.toFloat(), it.planned, it.future, it.date == ref) } }
    }
    LCard(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Last $weeks weeks", style = MaterialTheme.typography.titleSmall)
            SelectField(listOf("" to "All habits") + habits.map { it.id to it.name }, shown ?: "", { setPick(it.ifEmpty { null }) }, Modifier.widthIn(min = 150.dp, max = 240.dp), placeholder = "All habits", sheetTitle = "Habit")
        }
        Box(Modifier.padding(top = Space.sm)) { HeatmapGrid(cols, description = "Habit heatmap for the last $weeks weeks") }
        FlowRow(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Less", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            for (l in 0..4) Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(heatColor(l)))
            Text("More", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            val h = habits.find { it.id == shown }
            if (h != null) {
                val s = Habits.streak(h, ref)
                Text("   Current streak ${s.current} \u00b7 best ${s.best}", style = MaterialTheme.typography.bodySmall, color = Lc.ink)
            }
        }
    }
}
