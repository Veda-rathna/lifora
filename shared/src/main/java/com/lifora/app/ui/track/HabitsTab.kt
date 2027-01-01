package com.lifora.app.ui.track

import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.lifora.app.ui.components.PeriodBar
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
import androidx.compose.ui.semantics.heading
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
import com.lifora.app.ui.shell.appState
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
    val habits = Habits.stacked(state.habits).filter { (it.archived == true) == showArchived }
    val todays = habits.filter { Habits.plannedOn(it, ref) }
    val doneCount = todays.count { Habits.doneOn(it, ref) }
    val week = (0 until 7).map { Dates.addDays(ref, it - 6) }

    item("habits-bar") {
        Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
            if (habits.isNotEmpty()) {
                Text(if (showArchived) "Archived" else "Today", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (!showArchived) Text("  $doneCount of ${todays.size}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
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
    // the area and the note are in the edit form
    val stack = Habits.stackText(h, appState().habits)
    val meta = listOfNotNull(
        if (planned) null else "Rest day",
        stack,
        "${sk.current} day streak",
        h.time?.takeIf { it.isNotEmpty() }?.let { CalendarRules.labelTime(ScheduleRules.toMin(it)).replace(' ', '\u00a0') },
    ).joinToString(" \u00b7 ")
    ListRow(
        h.name, meta = meta, onClick = { onEdit(h.id) }, metaLines = if (stack != null) 2 else 1, done = done,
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

/** The widest a group of months can be, in weeks, for a year in 1, 2, 3 or 4 rows. */
private val YEAR_ROWS = listOf(1 to 54, 2 to 28, 3 to 19, 4 to 14)

/** Habit map: one calendar year of check-ins, back to any earlier year and on to the next one, which shows what is planned. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatCard(habits: List<Habit>, ref: String, pick: String?, setPick: (String?) -> Unit) {
    val thisYear = Dates.parse(ref).first
    var offset by rememberSaveable { mutableStateOf(0) }
    val year = thisYear + offset
    val h = habits.find { it.id == pick }
    // the archived list has a map too
    val heatFor = remember(habits, h) { (if (h != null) listOf(h) else habits).map { it.copy(archived = null) } }
    val rate = remember(heatFor, year, ref) { Habits.habitRate(heatFor, "$year-01-01", "$year-12-31", if (offset > 0) "$year-12-31" else ref) }
    val sum = when {
        rate.planned == 0 -> if (offset > 0) "Nothing planned in $year" else "Nothing recorded in $year"
        offset > 0 -> "${rate.planned} check-in${if (rate.planned == 1) "" else "s"} planned"
        else -> "${rate.done} of ${rate.planned} check-in${if (rate.planned == 1) "" else "s"} done"
    }
    // all habits together are in the main colour, one habit in its own
    val tint = if (h != null) parseHexColor(h.color) else Lc.accent
    val dots = mapOf("" to Lc.accent) + habits.associate { it.id to parseHexColor(it.color) }
    LCard(Modifier.fillMaxWidth()) {
        CardTitle("Habit map", Modifier.padding(bottom = Space.md))
        SelectField(listOf("" to "All habits") + habits.map { it.id to it.name }, h?.id ?: "", { setPick(it.ifEmpty { null }) }, Modifier.fillMaxWidth(), placeholder = "All habits", sheetTitle = "Habit", dots = dots)
        PeriodBar("$year", { offset-- }, { offset++ }, "Previous year", "Next year", canNext = offset < 1)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // the whole year is always in view: in one row where it fits, else in two, three or four
            val (rows, fit) = YEAR_ROWS.firstOrNull { (_, weeks) -> (maxWidth - 16.dp) / weeks >= 14.dp } ?: YEAR_ROWS.last()
            val map = remember(heatFor, year, rows, ref) {
                Habits.yearMap(heatFor, year, rows, ref).map { row -> row.map { col -> col.map { c -> c?.let { HeatCell(it.date, it.level, it.ratio.toFloat(), it.planned, it.future, it.date == ref) } } } }
            }
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Habit map for $year, $sum" }, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (row in map) HeatmapGrid(row, Modifier.clearAndSetSemantics { }, tint = tint, fit = fit)
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (offset <= 0) {
                Text("Less", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                for (l in 0..4) Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(heatColor(l, tint)))
                Text("More", Modifier.padding(end = Space.sm), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            if (offset >= 0) {
                Box(Modifier.size(12.dp).border(1.dp, heatColor(2, tint), RoundedCornerShape(3.dp)))
                Text("Planned", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        Text(sum, Modifier.padding(top = Space.sm), style = MaterialTheme.typography.bodySmall, color = Lc.ink)
        if (h != null && offset == 0) {
            val s = Habits.streak(h, ref)
            Text("Current streak ${s.current} \u00b7 best ${s.best}", style = MaterialTheme.typography.bodySmall, color = Lc.ink)
        }
    }
}
