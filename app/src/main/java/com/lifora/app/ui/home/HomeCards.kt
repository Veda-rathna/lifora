package com.lifora.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.LocalFireDepartment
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Brief
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Health
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.Workload
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.sheets.SheetFrame
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.sheets.TODAY_SEEN_KEY
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One compact block: planned against free time for the next 7 days, with a way to spread the load (WorkloadMeter.tsx). */
@Composable
fun WorkloadMeter(asRow: Boolean = false, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val w = remember(state, ref) { Workload.workload(state, ref, 7, minuteNow()) }
    if (w.plannedMin <= 0) return
    val pct = minOf(100, Math.round(w.plannedMin.toDouble() / (w.plannedMin + w.freeMin) * 100).toInt())
    val over = w.overBy > 0
    Column(
        modifier.fillMaxWidth().then(if (asRow) Modifier else Modifier.border(1.dp, if (over) Lc.warn else Lc.line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(
                if (over) "Next 7 days: ${Workload.hoursText(w.overBy)} more than your free time" else "Next 7 days: ${Workload.hoursText(w.plannedMin)} planned, ${Workload.hoursText(w.freeMin)} free",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (over) Lc.warn else Lc.ink,
            )
            SecondaryButton("Spread it", { app.modal = ShellModal.AutoPlan() }, icon = Icons.Outlined.AutoFixHigh)
        }
        ProgressBar(pct / 100f, color = if (over) Lc.warn else Lc.accent, height = 4.dp, description = "Planned share of planned plus free time, $pct percent")
    }
}

/** The life-area nudge: "<Area>: nothing done in N days. Add one small step?" (Home.tsx bal-nudge). */
@Composable
fun AreaNudge(text: String, onAdd: () -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Lc.panel).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        GhostButton("Add a step", onAdd)
        IconButton(onClick = onDismiss, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Dismiss for today", Modifier.size(18.dp)) }
    }
}

/* ---------- Schedule health ---------- */

@Composable
private fun HealthMeter(label: String, h: Health, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "$label: ${h.label}, score ${h.score} of 100. Show causes" }.padding(vertical = 10.dp, horizontal = 2.dp),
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
        Text("Schedule health", style = MaterialTheme.typography.titleSmall)
        Text("How packed your plans are. The marker moves right as things overlap or pile up. Tap a row to see why.", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = 2.dp, bottom = Space.sm))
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

/* ---------- Brief (right panel "Today") ---------- */

@Composable
private fun BriefSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Lc.muted, modifier = Modifier.padding(top = Space.sm))
        content()
    }
}

@Composable
private fun BriefRow(lead: @Composable () -> Unit, title: String, sub: String? = null, titleColor: androidx.compose.ui.graphics.Color = Lc.ink, dim: Boolean = false, onClick: (() -> Unit)? = null, trail: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).then(if (onClick != null) Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Box(Modifier.width(52.dp), contentAlignment = Alignment.CenterStart) { lead() }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = if (dim) Lc.faint else titleColor)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        trail()
    }
}

/** The daily brief: the morning plan, or after 5 PM what is left today (Brief.tsx). */
@Composable
fun BriefCard(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val nowMin = minuteNow()
    val b = remember(state, ref) { Brief.dailyBrief(state, ref) }
    val evening = nowMin >= 17 * 60
    var more by remember { mutableStateOf(false) }
    val timed = if (evening) b.timed.filter { it.done != true && (it.end ?: 0) > nowMin } else b.timed
    val due = b.dueToday.filter { it.done != true }
    val total = b.timed.size + b.dueToday.size
    val done = b.timed.count { it.done == true } + b.dueToday.count { it.done == true }
    val cur = state.settings.currency
    val seen = remember(app.modal) { app.prefs.get(TODAY_SEEN_KEY) == ref }
    val m = b.money
    val showMoney = state.settings.briefMoney != false && m.hasIncome
    val left = timed.count { it.done != true } + due.size + b.overdue.size
    val nothing = timed.isEmpty() && due.isEmpty() && b.overdue.isEmpty() && b.habitsLeft.isEmpty()
    fun finish(id: String) {
        val before = state.tasks
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) Engine.completeTask(it, ref) else it }) }
        app.toast("Marked done")
        Blocking.notifyDone(before, id, { msg, u -> app.toast(msg, u) })
    }
    if (seen && !evening) {
        LCard(modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Column(Modifier.weight(1f)) {
                    Text("Your day", style = MaterialTheme.typography.labelLarge, color = Lc.muted)
                    Text("$left left" + if (showMoney) " · ${fmtMoney(m.left, cur)} left this month" else "", style = MaterialTheme.typography.bodyMedium)
                }
                GhostButton("Full summary", { app.modal = ShellModal.Today })
            }
        }
        return
    }
    LCard(modifier.fillMaxWidth()) {
        Text(if (evening) "What's left today" else "Your day", style = MaterialTheme.typography.labelLarge, color = Lc.muted)
        if (total > 0 || b.focusMin > 0) Text(
            (if (total > 0) "$done of $total done" else "") + (if (total > 0 && b.focusMin > 0) " · " else "") + (if (b.focusMin > 0) "${b.focusMin} min focus" else ""),
            style = MaterialTheme.typography.bodySmall, color = Lc.muted,
        )
        if (nothing) Text(if (evening) "All done for today. Rest well." else "Nothing planned yet. Pick something from your tasks.", color = Lc.muted, modifier = Modifier.padding(vertical = Space.md))
        else {
            if (timed.isNotEmpty()) BriefSection("Schedule") {
                val shown = if (more) timed else timed.take(4)
                for (t in shown) BriefRow(
                    { Text(ScheduleRules.niceTime(t.time), style = MaterialTheme.typography.labelMedium, color = Lc.muted) }, t.title,
                    dim = t.done == true || (t.end ?: 0) <= nowMin,
                    trail = { if (t.done != true) IconButton(onClick = { finish(t.id) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Check, contentDescription = "Mark ${t.title} done") } },
                )
                if (timed.size > 4) GhostButton(if (more) "Show less" else "${timed.size - 4} more", { more = !more })
            }
            if (due.isNotEmpty() || b.overdue.isNotEmpty()) BriefSection("Tasks") {
                if (due.isNotEmpty()) BriefRow({ Icon(Icons.Outlined.CheckBox, null, Modifier.size(16.dp), tint = Lc.muted) }, "${due.size} due today", onClick = { app.go(Tab.TASKS) }, trail = { Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = Lc.muted) })
                if (b.overdue.isNotEmpty()) BriefRow(
                    { Icon(Icons.Outlined.WarningAmber, null, Modifier.size(16.dp), tint = Lc.bad) }, "${b.overdue.size} overdue", "Plan them into the next 3 days", titleColor = Lc.bad,
                    onClick = { app.modal = ShellModal.AutoPlan(b.overdue.map { it.id }, 3) }, trail = { Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = Lc.muted) },
                )
            }
            if (b.habitsLeft.isNotEmpty()) BriefSection("Habits left") {
                for (h in b.habitsLeft.take(3)) BriefRow(
                    { Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.size(16.dp), tint = Lc.muted) }, h.name,
                    trail = {
                        IconButton(onClick = { app.update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) Habits.checkIn(it, ref) else it }) } }, Modifier.size(Space.tap)) {
                            Icon(Icons.Outlined.Check, contentDescription = "Check in ${h.name}")
                        }
                    },
                )
                if (b.habitsLeft.size > 3) GhostButton("${b.habitsLeft.size - 3} more", { app.go(Tab.TRACK) })
            }
        }
        if (!evening && b.bills.isNotEmpty()) BriefSection("Bills this week") {
            for (x in b.bills.take(3)) BriefRow(
                { Text(if (x.date == ref) "Today" else Dates.nice(x.date), style = MaterialTheme.typography.labelMedium, color = Lc.muted) }, x.label, if (x.autopay) "Autopay" else null,
                trail = { Text(fmtMoney(x.amount, cur), style = MaterialTheme.typography.bodyMedium) },
            )
            if (b.bills.size > 3) GhostButton("${b.bills.size - 3} more", { app.go(Tab.MONEY, "bills") })
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.Start) {
            SecondaryButton("Full summary", { app.modal = ShellModal.Today })
        }
    }
}

/* ---------- Focus: right panel and the "now" bar ---------- */

private fun modeLabel(mode: String) = if (mode == Focus.FOCUS) "Focus" else if (mode == Focus.SHORT) "Short break" else "Long break"

/** The big timer (Shell.tsx FocusPanel): ring, clock, task, reset / start-pause / skip, and Stop and save. */
@Composable
fun FocusPanel(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val f = app.focus
    val task = state.tasks.find { it.id == f.timer.taskId }
    Column(modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Box(Modifier.size(220.dp).semantics(mergeDescendants = true) { contentDescription = "${modeLabel(f.timer.mode)}, ${Focus.fmtClock(f.left)} left" }, contentAlignment = Alignment.Center) {
            val track = Lc.line2
            val ink = Lc.accent
            val pct = f.progress
            Canvas(Modifier.fillMaxSize()) {
                val s = 5.dp.toPx(); val d = size.minDimension - s
                drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), Size(d, d), style = Stroke(s))
                if (pct > 0f) drawArc(ink, -90f, 360f * pct, false, Offset(s / 2, s / 2), Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Focus.fmtClock(f.left), fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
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

/** A slim bar at the top of Home while a focus period is running or paused: time left, task, start/pause. Tap opens the timer. */
@Composable
fun NowBar(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val state = appState()
    val f = app.focus
    if (!f.active) return
    val task = state.tasks.find { it.id == f.timer.taskId }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Lc.panel).clickable(role = Role.Button) { app.go(Tab.TRACK, "timer") }.padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(Icons.Outlined.Timer, null, tint = if (f.timer.running) Lc.ink else Lc.muted)
        Column(Modifier.weight(1f)) {
            Text("${modeLabel(f.timer.mode)} ${Focus.fmtClock(f.left)}", style = MaterialTheme.typography.labelLarge)
            Text(task?.title ?: if (f.timer.running) "Running" else "Paused", style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        IconButton(onClick = { if (f.timer.running) f.pause() else f.start() }, Modifier.size(Space.tap)) {
            Icon(if (f.timer.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = if (f.timer.running) "Pause" else "Start focus")
        }
    }
}

/** The web's right panel on wide screens: tabs "Today" (the brief) and "Focus" (the timer). */
@Composable
fun SidePanel(modifier: Modifier = Modifier) {
    var view by remember { mutableStateOf("today") }
    Row(modifier.fillMaxSize().background(Lc.bg)) {
        Box(Modifier.width(1.dp).fillMaxSize().background(Lc.line))
        Column(Modifier.weight(1f).fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            for ((v, label) in listOf("today" to "Today", "focus" to "Focus")) {
                val on = view == v
                Text(
                    label, style = MaterialTheme.typography.labelLarge, color = if (on) Lc.ink else Lc.muted,
                    modifier = Modifier.clip(CircleShape).background(if (on) Lc.panel2 else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(role = Role.Tab) { view = v }.heightIn(min = 40.dp).padding(horizontal = 16.dp).wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg, vertical = Space.sm)) {
            if (view == "today") BriefCard(Modifier.fillMaxWidth()) else FocusPanel()
        }
        }
    }
}
