package com.lifora.app.ui.track

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.LocalDay
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun startTime(iso: String): String = try {
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(java.time.OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()))
} catch (_: Exception) {
    try { DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.parse(iso).atZone(ZoneId.systemDefault())) } catch (_: Exception) { "" }
}

/** Focus sub-tab (Track.tsx FocusView), driven by the app's [FocusController]. */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.focusItems(state: State, app: AppController) {
    item("focus-card") { FocusCard(state, app) }
    item("focus-stats") {
        val ref = Dates.today()
        val sessions = state.focusSessions
        val weekFrom = CalendarRules.weekStart(ref)
        val weekMin = sessions.filter { LocalDay.of(it.start) >= weekFrom }.sumOf { it.minutes }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for ((label, v) in listOf("Focused today" to Focus.focusToday(sessions, ref), "This week" to weekMin)) {
                LCard(Modifier.weight(1f), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(Focus.fmtDuration(v), style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp))
                }
            }
        }
    }
    item("focus-today") {
        val ref = Dates.today()
        val sessions = state.focusSessions
        val list = sessions.filter { LocalDay.of(it.start) == ref }
        LCard(Modifier.fillMaxWidth()) {
            Text("Today's sessions", style = MaterialTheme.typography.titleSmall)
            if (list.isEmpty()) {
                if (sessions.isEmpty()) CompactTip("track-focus") { app.focus.start() }
                else Text("Sessions you finish (or stop early) are logged here with the real time spent.", style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.xs))
            } else Column(Modifier.padding(top = Space.xs)) {
                for (x in list) Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(startTime(x.start), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    Text(x.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(Focus.fmtDuration(x.minutes) + if (x.completed) "" else " (stopped)", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
            }
        }
    }
    item("focus-lengths") { TimerLengths(state, app) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusCard(state: State, app: AppController) {
    val f = app.focus
    val s = state.settings
    val ref = Dates.today()
    val mode = f.timer.mode
    val total = Focus.lengthMs(mode, s)
    val tasks = state.tasks.filter { it.status == TaskStatus.ACTIVE }.sortedWith { a, b -> JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999") }.take(80)
    val task = state.tasks.find { it.id == f.timer.taskId }
    val byTask = Focus.minutesByTask(state.focusSessions)
    val small = LocalConfiguration.current.screenWidthDp < 360
    val ringSize = if (small) 190.dp else 232.dp
    val label = if (mode == Focus.FOCUS) "Focus" else if (mode == Focus.SHORT) "Short break" else "Long break"
    val tone = if (mode == Focus.FOCUS) Lc.accent else Lc.ok
    LCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (small) 12.dp else 18.dp, vertical = if (small) 14.dp else 22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 10.dp else 14.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = tone)
            Box(Modifier.size(ringSize).semantics(mergeDescendants = true) { contentDescription = "$label, ${Focus.fmtClock(f.left)} left" }, contentAlignment = Alignment.Center) {
                val track = Lc.line2
                val pct = f.progress
                Canvas(Modifier.fillMaxSize()) {
                    val st = 6.dp.toPx(); val d = size.minDimension - st
                    drawArc(track, 0f, 360f, false, Offset(st / 2, st / 2), Size(d, d), style = Stroke(st))
                    if (pct > 0f) drawArc(tone, -90f, 360f * pct, false, Offset(st / 2, st / 2), Size(d, d), style = Stroke(st, cap = StrokeCap.Round))
                }
                Column(Modifier.widthIn(max = 170.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Focus.fmtClock(f.left), fontSize = if (small) 44.sp else 56.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text(task?.title ?: if (mode == Focus.FOCUS) "No task picked" else "Stand up, stretch, drink water", style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!f.active) LengthPicker(mode, Math.round(total / 60_000.0).toInt(), f)
            Row(Modifier.semantics { contentDescription = "Round ${(f.timer.round % Focus.ROUNDS) + 1} of ${Focus.ROUNDS}" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until Focus.ROUNDS) Box(Modifier.width(22.dp).heightIn(min = 4.dp).background(if (i < f.timer.round % Focus.ROUNDS) tone else Lc.muted.copy(alpha = .4f)))
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                if (f.timer.running) PrimaryButton("Pause", { f.pause() }, icon = Icons.Outlined.Pause, modifier = Modifier.heightIn(min = 54.dp))
                else PrimaryButton(if (f.active) "Resume" else "Start", { f.start() }, icon = Icons.Outlined.PlayArrow, modifier = Modifier.heightIn(min = 54.dp))
                if (mode == Focus.FOCUS && f.active) SecondaryButton("Stop and save", { f.stop() }, icon = Icons.Outlined.Stop)
                if (mode != Focus.FOCUS) SecondaryButton("Skip break", { f.skip() }, icon = Icons.Outlined.SkipNext)
                if (f.active) SecondaryButton("Reset", { f.reset() })
            }
            SelectField(
                listOf("" to "No task (just focus)") + tasks.map { t -> t.id to (t.title + (byTask[t.id]?.takeIf { it > 0 }?.let { " (${Focus.fmtDuration(it)})" } ?: "")) },
                f.timer.taskId ?: "", { f.setTask(it.ifEmpty { null }) }, label = "Working on", placeholder = "No task (just focus)", sheetTitle = "Working on",
            )
            if (task != null && mode != Focus.FOCUS) SecondaryButton("Mark \u201c${task.title}\u201d done", {
                app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == task.id) Engine.completeTask(it, ref) else it }) }
                f.setTask(null)
            }, icon = Icons.Outlined.Check)
        }
    }
}

/** Timer length before you start: -/+ in 5 minute steps plus quick picks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LengthPicker(mode: String, value: Int, f: FocusController) {
    val picks = if (mode == Focus.FOCUS) listOf(15, 25, 45, 60) else if (mode == Focus.SHORT) listOf(3, 5, 10) else listOf(10, 15, 20, 30)
    fun step(d: Int) = f.setLength(if (d > 0) value / 5 * 5 + 5 else maxOf(1, (value + 4) / 5 * 5 - 5))
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Timer length" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            IconButton({ step(-1) }, Modifier.size(48.dp), enabled = value > 1) { Icon(Icons.Outlined.Remove, "5 minutes less") }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$value", style = MaterialTheme.typography.titleMedium)
                Text(" min", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            }
            IconButton({ step(1) }, Modifier.size(48.dp), enabled = value < 240) { Icon(Icons.Outlined.Add, "5 minutes more") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally)) {
            for (m in picks) LChip(if (m >= 60 && m % 60 == 0) "${m / 60} h" else if (m > 60) "${m / 60} h ${m % 60}" else "$m min", m == value, { f.setLength(m) })
        }
    }
}

@Composable
private fun TimerLengths(state: State, app: AppController) {
    val s = state.settings
    var open by rememberSaveable { mutableStateOf(false) }
    LCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { open = !open }.semantics { contentDescription = "Timer lengths, ${if (open) "open" else "closed"}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Timer lengths", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
        }
        if (open) Column(Modifier.padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            val fields: List<@Composable () -> Unit> = listOf(
                { NumberField(s.focusMin ?: 25, { v -> app.update { it.copy(settings = it.settings.copy(focusMin = v ?: 25)) } }, label = "Focus", min = 1, max = 180, unit = "min") },
                { NumberField(s.shortBreakMin ?: 5, { v -> app.update { it.copy(settings = it.settings.copy(shortBreakMin = v ?: 5)) } }, label = "Short break", min = 1, max = 180, unit = "min") },
                { NumberField(s.longBreakMin ?: 15, { v -> app.update { it.copy(settings = it.settings.copy(longBreakMin = v ?: 15)) } }, label = "Long break", min = 1, max = 180, unit = "min") },
            )
            if (LocalConfiguration.current.screenWidthDp >= 600) Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) { for (f in fields) Box(Modifier.weight(1f)) { f() } }
            else for (f in fields) f()
            Text("A long break comes after every ${Focus.ROUNDS} focus sessions. The timer keeps running when you switch pages; you get an alert when it ends.", style = MaterialTheme.typography.bodySmall, color = Lc.faint)
        }
    }
}
