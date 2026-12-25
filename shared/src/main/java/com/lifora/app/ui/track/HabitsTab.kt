package com.lifora.app.ui.track

import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Habits
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.HeatCell
import com.lifora.app.ui.components.HeatmapGrid
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.heatColor
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.archiveHabit
import com.lifora.app.ui.shell.hideHabit
import com.lifora.app.ui.shell.checkHabit
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Habits sub-tab (Track.tsx Habits): today's checks, a week strip per habit, and the heatmap card. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.habitsItems(
    room: Int, state: State, showArchived: Boolean, setArchived: (Boolean) -> Unit, pick: String?, setPick: (String?) -> Unit, onEdit: (String?) -> Unit,
) {
    val columns = room.coerceAtMost(2)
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
        item("habits-wall") { MoveWall("habits", habits.map { h -> h.id to { HabitRow(h, ref, week, onEdit) } }, columns, gap = Space.sm, lines = true) }
        item("habits-heat") { HeatCard(habits, ref, pick, setPick) }
        if (hasRoom(room)) item("habits-room") { HabitsRoom(habits, ref, room) }
    }
}

internal const val NEW = "+"

private fun tap(app: AppController, h: Habit, d: String, step: Int = 1) =
    app.checkHabit(h.id, d, step)

@Composable
internal fun HabitRow(h: Habit, ref: String, week: List<String>, onEdit: (String?) -> Unit) {
    val app = LocalApp.current
    val sk = Habits.streak(h, ref)
    val c = Habits.countOn(h, ref)
    val planned = Habits.plannedOn(h, ref)
    val done = Habits.doneOn(h, ref)
    // two facts at most; the area is in the edit form
    val meta = listOfNotNull(
        if (planned) null else "Rest day",
        "${sk.current} day streak",
        h.time?.takeIf { it.isNotEmpty() }?.let { CalendarRules.labelTime(ScheduleRules.toMin(it)) },
    ).joinToString(" \u00b7 ")
    ListRow(
        h.name, meta = meta, onClick = { onEdit(h.id) }, done = done,
        leading = { HabitCheck(h, c, done, planned || c > 0) { tap(app, h, ref) } },
        trailing = {
            MoreMenu("More actions for ${h.name}", listOf(
                MoreItem("One less", Icons.Outlined.Remove, { tap(app, h, ref, -1) }, hidden = !(h.target > 1 && planned && c > 0)),
                MoreItem("Edit", Icons.Outlined.Edit, { onEdit(h.id) }),
                MoreItem(if (h.archived == true) "Restore" else "Archive", Icons.Outlined.Inventory2, {
                    app.archiveHabit(h)
                }),
                MoreItem(if (h.hidden == true) "Show again" else "Hide", if (h.hidden == true) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, { app.hideHabit(h, h.hidden != true) }),
            ))
        },
        below = { WeekStrip(h, week) { d -> tap(app, h, d) } },
    )
}

/** Round tick in the habit's colour (one a day) or a ring with the count (several a day). */
@Composable
private fun HabitCheck(h: Habit, c: Int, done: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val col = parseHexColor(h.color)
    val touch = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        Modifier.size(if (IS_COMPUTER) 40.dp else 48.dp).clip(CircleShape).clickable(enabled = enabled) { if (!done) touch.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); onTap() }
            .clearAndSetSemantics { role = Role.Button; contentDescription = if (done) "Undo ${h.name} today" else "Mark ${h.name} done today" },
        contentAlignment = Alignment.Center,
    ) {
        if (h.target > 1) RingProgress(c.toFloat() / h.target, "$c", size = if (IS_COMPUTER) 34.dp else 40.dp, stroke = 4.dp, color = col)
        else Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (done) col else Color.Transparent).border(1.5.dp, col, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = Lc.bg) }
    }
}

/** The last 7 days, today last: done is filled, today is ringed, missed is only the letter. */
@Composable
private fun WeekStrip(h: Habit, week: List<String>, onTap: (String) -> Unit) {
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
        for (d in week) {
            val on = Habits.doneOn(h, d)
            val part = !on && Habits.countOn(h, d) > 0
            val rest = !Habits.plannedOn(h, d)
            val today = d == week.last()
            Box(
                Modifier.weight(1f).heightIn(min = if (IS_COMPUTER) 36.dp else 48.dp).clip(CircleShape).clickable(role = Role.Checkbox) { onTap(d) }
                    .semantics { contentDescription = "${Dates.nice(d)}: ${if (on) "done" else "not done"}"; stateDescription = if (on) "Done" else "Not done" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (on) Lc.pill else Color.Transparent)
                        .then(if (today) Modifier.border(1.2.dp, Lc.ink, CircleShape) else if (part) Modifier.border(1.2.dp, Lc.faint, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(DAY_LETTERS[Dates.weekday(d)], Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall,
                        color = if (on || part || today) Lc.ink else if (rest) Lc.faint else Lc.muted, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatCard(habits: List<Habit>, ref: String, pick: String?, setPick: (String?) -> Unit) {
    val weeks = if (IS_COMPUTER) ((screen().screenWidthDp - 2 * Space.pageX.value - 48) / 30).toInt().coerceIn(12, 52) else if (screen().screenWidthDp >= 600) 18 else 12
    val shown = if (pick != null && habits.any { it.id == pick }) pick else null
    val heatFor = if (shown != null) habits.filter { it.id == shown } else habits
    val cols = remember(heatFor, ref, weeks) {
        Habits.heatmap(heatFor, ref, weeks).map { col -> col.map { HeatCell(it.date, it.level, it.ratio.toFloat(), it.planned, it.future, it.date == ref) } }
    }
    // all habits together are in the main colour, one habit in its own
    val h = habits.find { it.id == shown }
    val tint = if (h != null) parseHexColor(h.color) else Lc.accent
    val dots = mapOf("" to Lc.accent) + habits.associate { it.id to parseHexColor(it.color) }
    LCard(Modifier.fillMaxWidth()) {
        CardTitle("Last $weeks weeks", Modifier.padding(bottom = Space.md))
        SelectField(listOf("" to "All habits") + habits.map { it.id to it.name }, shown ?: "", { setPick(it.ifEmpty { null }) }, Modifier.fillMaxWidth(), placeholder = "All habits", sheetTitle = "Habit", dots = dots)
        Box(Modifier.padding(top = Space.md)) { HeatmapGrid(cols, description = "Habit heatmap for the last $weeks weeks", tint = tint) }
        FlowRow(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Less", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            for (l in 0..4) Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(heatColor(l, tint)))
            Text("More", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            if (h != null) {
                val s = Habits.streak(h, ref)
                Text("   Current streak ${s.current} \u00b7 best ${s.best}", style = MaterialTheme.typography.bodySmall, color = Lc.ink)
            }
        }
    }
}
