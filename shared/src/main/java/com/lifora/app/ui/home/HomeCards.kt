package com.lifora.app.ui.home

import com.lifora.app.ui.components.CardTitle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Balance
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Health
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.Workload
import com.lifora.app.domain.money
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.ScrollBar
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.StrikeText
import com.lifora.app.ui.sheets.SheetFrame
import com.lifora.app.ui.sheets.TODAY_SEEN_KEY
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.checkHabit
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.shell.habitKey
import com.lifora.app.ui.theme.pressRow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Planned against free time for the next 7 days, with a way to spread the load (WorkloadMeter.tsx). */
@Composable
fun WorkloadMeter(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val w = remember(state, ref) { Workload.workload(state, ref, 7, minuteNow()) }
    if (w.plannedMin <= 0) return
    // a few minutes too many is not worth a warning, and would read "0 h over"
    val over = w.overBy >= 15
    ListRow(
        if (over) "Your next 7 days are too full" else "Your next 7 days have room", modifier,
        meta = if (over) "${Workload.hoursText(w.overBy)} more than your free time. Spread the tasks out" else "${Workload.hoursText(w.plannedMin)} planned in ${Workload.hoursText(w.freeMin)} of free time. Spread them evenly",
        metaColor = if (over) Lc.warn else Color.Unspecified, metaLines = 2, onClick = { app.modal = ShellModal.AutoPlan() },
        trailing = { MoreMenu("More for the next 7 days", listOf(MoreItem("Spread it", Icons.Outlined.AutoAwesome, { app.modal = ShellModal.AutoPlan() }))) },
    )
}

/** The life-area nudge: an area with nothing done lately, and a way to add one small step (Home.tsx bal-nudge). */
@Composable
fun AreaNudge(nudge: Balance.NudgeArea, onAdd: () -> Unit, onDismiss: () -> Unit) {
    ListRow(
        if (nudge.days > 0) "Nothing done for ${nudge.name} in ${nudge.days} day${if (nudge.days == 1) "" else "s"}" else "Nothing done yet for ${nudge.name}", meta = "Add one small step", onClick = onAdd,
        trailing = {
            MoreMenu("More for ${nudge.name}", listOf(MoreItem("Add a step", Icons.Outlined.Add, onAdd), MoreItem("Dismiss for today", Icons.Outlined.Close, onDismiss)))
        },
    )
}

/* ---------- Schedule health ---------- */

@Composable
private fun HealthMeter(label: String, h: Health, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressRow(Modifier.clickable(role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "$label: ${h.label}, score ${h.score} of 100. Show causes" }).padding(vertical = 10.dp, horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(h.label, style = MaterialTheme.typography.labelLarge, color = Lc.muted)
        }
        HealthBar(h.score, pin = true)
        Text(
            if (h.overlaps > 0) "${h.overlaps} overlap${if (h.overlaps > 1) "s" else ""}" else if (h.causes.isNotEmpty()) "${h.causes.size} issue${if (h.causes.size > 1) "s" else ""}" else "No clashes",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted,
        )
    }
}

/** The bar fills from the left to the score; the marker moves right as plans overlap or pile up. */
@Composable
private fun HealthBar(score: Int, pin: Boolean) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
        val w = maxWidth
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(6.dp).clip(CircleShape).background(Lc.panel3)) {
            Box(Modifier.fillMaxSize().padding(end = w * (1f - maxOf(4, score) / 100f)).clip(CircleShape).background(Lc.line2.copy(alpha = .5f)))
        }
        if (pin) Box(Modifier.align(Alignment.CenterStart).offset(x = (w - 12.dp) * (maxOf(2, minOf(98, score)) / 100f)).size(12.dp).clip(CircleShape).background(Lc.accent).border(2.dp, Lc.panel, CircleShape))
    }
}

/** "Schedule health": how packed the plans are today and this week; tap a row to see why (Home.tsx HealthCard). */
@Composable
fun HealthCard(modifier: Modifier = Modifier) {
    val state = appState()
    val ref = Dates.today()
    val day = remember(state, ref) { ScheduleRules.scheduleHealth(state, ref, ref, ref) }
    val week = remember(state, ref) { ScheduleRules.scheduleHealth(state, ref, Dates.addDays(ref, 6), ref) }
    var open by remember { mutableStateOf<String?>(null) }
    LCard(modifier.fillMaxWidth()) {
        CardTitle("Schedule health")
        HealthMeter("Today", day) { open = "day" }
        HealthMeter("This week", week) { open = "week" }
    }
    val which = open
    if (which != null) {
        val h = if (which == "day") day else week
        SheetFrame("${if (which == "day") "Today" else "This week"}: ${h.label}", { open = null }) {
            HealthBar(h.score, pin = false)
            Text("Score ${h.score} of 100. Lower is better.", color = Lc.muted)
            if (h.causes.isEmpty()) Text("Nothing overlaps and no day is overloaded.")
            else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (c in h.causes) Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.Top) {
                    Icon(if (c.kind == "overlap") Icons.Outlined.WarningAmber else if (c.kind == "overdue") Icons.Outlined.Schedule else Icons.Outlined.Circle, null, Modifier.size(18.dp).offset(y = 2.dp), tint = Lc.muted)
                    Text(c.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Counts: overlapping items, more than 8 hours planned, 3+ hours with no break, 3+ deadlines on one day, and overdue tasks. Items without a time are not checked for overlaps.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
        }
    }
}

/* ---------- The day (right panel "Today") ---------- */

/** Beside Home on a wide window: how far the day is and the habits that are left. The tasks and bills themselves stand on Home, so they are not said again here. */
@Composable
fun BriefCard(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val b = remember(state, ref) { Brief.dailyBrief(state, ref) }
    var more by remember { mutableStateOf(false) }
    val total = b.timed.size + b.dueToday.size
    val done = b.timed.count { it.done == true } + b.dueToday.count { it.done == true }
    val kept = b.habitsPlanned - b.habitsLeft.size
    LCard(modifier.fillMaxWidth()) {
        Text("Your day so far", style = MaterialTheme.typography.labelLarge, color = Lc.muted)
        if (total > 0) DayLine("Tasks", "$done of $total done", done.toFloat() / total)
        if (b.habitsPlanned > 0) DayLine("Habits", "$kept of ${b.habitsPlanned} done", kept.toFloat() / b.habitsPlanned)
        if (b.focusMin > 0) DayLine("Focus", Focus.fmtDuration(b.focusMin))
        if (total == 0 && b.habitsPlanned == 0 && b.focusMin == 0) Text("Nothing planned for today.", color = Lc.muted, modifier = Modifier.padding(vertical = Space.md))
        if (b.habitsLeft.isNotEmpty()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Habits left", style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.padding(top = Space.md))
            for (h in if (more) b.habitsLeft else b.habitsLeft.take(6)) androidx.compose.runtime.key(h.id) { HabitLine(h.id, h.name) }
            if (b.habitsLeft.size > 6) GhostButton(if (more) "Show less" else "${b.habitsLeft.size - 6} more", { more = !more })
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.Start) {
            SecondaryButton("Full summary", { app.modal = ShellModal.Today })
        }
    }
}

@Composable
private fun DayLine(name: String, how: String, part: Float? = null) = Column(Modifier.fillMaxWidth().padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(how, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    }
    if (part != null) ProgressBar(part, height = 6.dp, description = "$name: $how")
}

@Composable
private fun HabitLine(id: String, name: String) {
    val app = LocalApp.current
    val going = habitKey(id) in app.finishing
    Row(Modifier.fillMaxWidth().heightIn(min = if (IS_COMPUTER) 36.dp else 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        GlassCheck(going, Modifier.rowCheck().semantics { contentDescription = "Check in $name" }, onChange = { app.checkHabit(id, leaves = true) })
        StrikeText(name, going, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

/* ---------- Focus: right panel ---------- */

private fun modeLabel(mode: String) = if (mode == Focus.FOCUS) "Focus" else if (mode == Focus.SHORT) "Short break" else "Long break"

/** The big timer (Shell.tsx FocusPanel): ring, clock, task, reset / start-pause / skip, and Stop and save. */
@Composable
fun FocusPanel(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val f = app.focus
    val task = state.tasks.find { it.id == f.timer.taskId }
    Column(modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Box(Modifier.size(220.dp).semantics(mergeDescendants = true) { contentDescription = "${modeLabel(f.timer.mode)}, ${f.spoken}" }, contentAlignment = Alignment.Center) {
            val track = Lc.line2
            val ink = Lc.accent
            val pct = f.progress
            Canvas(Modifier.fillMaxSize()) {
                val s = 5.dp.toPx(); val d = size.minDimension - s
                drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), Size(d, d), style = Stroke(s))
                if (pct > 0f) drawArc(ink, -90f, 360f * pct, false, Offset(s / 2, s / 2), Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(f.clock, fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
                Text(modeLabel(f.timer.mode), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        Text(task?.title ?: "No task picked", style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
            IconButton(onClick = { f.reset() }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Replay, contentDescription = "Reset timer") }
            IconButton(
                onClick = { if (f.timer.running) f.pause() else f.start() }, Modifier.size(64.dp).clip(CircleShape).background(Lc.accent),
            ) { Icon(if (f.timer.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = if (f.timer.running) "Pause" else "Start focus", Modifier.size(28.dp), tint = Lc.onAccent) }
            IconButton(onClick = { f.skip() }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.SkipNext, contentDescription = "Skip to next") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (f.active) GhostButton("Stop and save", { f.stop() })
            GhostButton("Pick task and settings", { app.go(Tab.TRACK, "timer") })
        }
    }
}

/** The web's right panel on wide screens: tabs "Today" (the brief) and "Focus" (the timer). */
@Composable
fun SidePanel(modifier: Modifier = Modifier) {
    var view by remember { mutableStateOf("today") }
    // ends on the line where every page ends
    val end = if (IS_COMPUTER) Space.pageX else Space.lg
    Row(modifier.fillMaxSize().then(if (IS_COMPUTER) Modifier else Modifier.background(Lc.bg))) {
        Box(Modifier.width(1.dp).fillMaxSize().background(Lc.line))
        Column(Modifier.weight(1f).fillMaxSize()) {
        Segmented(listOf("today" to "Today", "focus" to "Focus"), view, { view = it }, Modifier.padding(start = Space.lg, end = end, top = Space.sm, bottom = Space.sm))
        val scroll = rememberScrollState()
        Box(Modifier.weight(1f)) {
            ScrollBar(scroll)
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Space.lg, end = end, top = Space.sm, bottom = Space.sm)) {
                if (view == "today") BriefCard(Modifier.fillMaxWidth()) else FocusPanel()
            }
        }
        }
    }
}
