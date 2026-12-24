package com.lifora.app.ui.track

import com.lifora.app.ui.components.MoveWall
import com.lifora.app.ui.components.WallTile
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Habits
import com.lifora.app.domain.LocalDay
import com.lifora.app.domain.money
import com.lifora.app.model.FocusSession
import com.lifora.app.model.Goal
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.ui.components.BarsCard
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.RoomCard
import com.lifora.app.ui.components.RoomLine
import com.lifora.app.ui.components.RoomWall
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// What Focus, Goals and Habits of the computer app show in a wide window (see ui/components/RoomCards.kt).

/** A name, its words and a bar under them. */
@Composable
private fun Measure(name: String, value: String, part: Double, color: Color) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1)
    }
    ProgressBar(part.toFloat(), color, height = 6.dp, description = "$name, $value")
}

// ---------- Focus ----------

/** The last two weeks day by day, and what the time of the last month went to. */
@Composable
internal fun FocusDaysCard(state: State) {
    val ref = Dates.today()
    val byDay = remember(state.focusSessions) { state.focusSessions.groupBy { LocalDay.of(it.start) }.mapValues { (_, l) -> l.sumOf { it.minutes } } }
    val days = (13 downTo 0).map { Dates.addDays(ref, -it) }
    val mins = days.map { byDay[it] ?: 0 }
    BarsCard("Last 14 days", Focus.fmtDuration(mins.sum()), mins.map { it.toDouble() }, days.map { DAY_LETTERS[Dates.weekday(it)] }, days.zip(mins) { d, m -> "${Dates.short(d)}, ${Focus.fmtDuration(m)}" })
}

@Composable
internal fun FocusTopCard(state: State) {
    val from = Dates.addDays(Dates.today(), -29)
    val top = remember(state.focusSessions, from) {
        state.focusSessions.filter { LocalDay.of(it.start) >= from }.groupBy { it.title }.map { (k, v) -> k to v.sumOf { it.minutes } }.sortedByDescending { it.second }.take(6)
    }
    RoomCard("Most time", "Last 30 days") {
        if (top.isEmpty()) Cap("No sessions in the last 30 days.")
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { for ((name, m) in top) Measure(name, Focus.fmtDuration(m), m.toDouble() / top[0].second.coerceAtLeast(1), Lc.accent) }
    }
}

/** The newest sessions; [onAll] opens the whole history. */
@Composable
internal fun FocusLatestCard(state: State, app: AppController, onAll: () -> Unit) {
    val all = remember(state.focusSessions) { newestFirst(state.focusSessions) }
    RoomCard("Latest sessions") {
        for (x in all.take(7)) key(x.id) {
            val day = LocalDay.of(x.start)
            val when0 = if (day == Dates.today()) "Today" else if (day == Dates.addDays(Dates.today(), -1)) "Yesterday" else Dates.nice(day)
            RoomLine(x.title, "$when0, ${startTime(x.start)}" + if (x.completed) "" else " \u00b7 stopped early", Focus.fmtDuration(x.minutes), trailing = {
                MoreMenu("More actions for ${x.title}", listOf(MoreItem("Delete session", Icons.Outlined.Delete, { deleteSession(app, x) }, danger = true)))
            })
        }
        if (all.size > 7) com.lifora.app.ui.components.GhostButton("All ${all.size} sessions", onAll)
    }
}

// ---------- Goals ----------

/** The goals as a wall of open cards: what each one is made of, and its next steps. The one named by [focus] is scrolled into view. */
@Composable
internal fun GoalWall(list: List<Goal>, state: State, focus: String?, columns: Int, onEdit: (String?) -> Unit) =
    MoveWall("goals", list.map { g -> g.id to { OpenGoalCard(g, state, focus == g.id) { onEdit(g.id) } } }, columns)

@Composable
private fun OpenGoalCard(goal: Goal, state: State, on: Boolean, onOpen: () -> Unit) {
    val app = LocalApp.current
    val ref = Dates.today()
    val p = Goals.goalProgress(state, goal, ref)
    val col = parseHexColor(goal.color)
    val cur = state.settings.money
    val into = remember { BringIntoViewRequester() }
    LaunchedEffect(on) { if (on) into.bringIntoView() }
    LCard(Modifier.fillMaxWidth().bringIntoViewRequester(into).alpha(if (goal.done == true) .7f else 1f).then(if (on) Modifier.border(1.dp, col, Corners.Box) else Modifier), onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RingProgress(p.overall.toFloat(), "${Math.round(p.overall * 100)}%", size = 64.dp, stroke = 6.dp, color = col)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                Cap(dueText(goal, p.daysLeft), color = if ((p.daysLeft ?: 0) < 0 && goal.done != true && !goal.targetDate.isNullOrEmpty()) Lc.bad else Lc.muted)
            }
        }
        goal.note?.trim()?.takeIf { it.isNotEmpty() }?.let { Text(it, Modifier.padding(top = Space.md), style = MaterialTheme.typography.bodyMedium, color = Lc.muted, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        val habits = state.habits.filter { it.goalId == goal.id && it.archived != true }
        if (p.money == null && p.steps == null && habits.isEmpty()) Cap("Nothing linked yet", Modifier.padding(top = Space.md))
        else Column(Modifier.padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            p.money?.let { m ->
                Measure("Money", "${fmtMoney(m.saved, cur)} of ${fmtMoney(m.target, cur)}", m.pct, col)
                val month = m.perMonth
                if (month != null && month != 0.0) Cap("${fmtMoney(kotlin.math.ceil(month), cur)} a month to go")
            }
            p.steps?.let { Measure("Steps", "${it.done} of ${it.total} done", it.pct, col) }
            for (h in habits) { val r = rate(h, ref); if (r.planned > 0) Measure(h.name, "${r.done} of ${r.planned} days", r.done.toDouble() / r.planned, col) }
        }
        val next = p.steps?.next
        if (goal.done != true && !next.isNullOrEmpty()) Column(Modifier.padding(top = Space.md).semantics { contentDescription = "Next steps" }) {
            Cap("Next")
            for (t in next) key(t.id) { NextStep(app, t) }
        }
    }
}

/** Under the goals: which steps were done last, and which goal got the focus time. */
@Composable
internal fun GoalsRoom(state: State, columns: Int) {
    val ref = Dates.today()
    val names = state.goals.associate { it.id to it }
    val done = remember(state) {
        state.tasks.filter { it.goalId in names }.flatMap { t -> t.history.filter { it.skipped != true }.map { t to it.doneDate } }.sortedByDescending { it.second }.distinctBy { it.first.id }.take(6)
    }
    val time = remember(state, ref) {
        val goalOf = state.tasks.filter { it.goalId in names }.associate { it.id to it.goalId }
        val from = Dates.addDays(ref, -29)
        state.focusSessions.filter { goalOf[it.taskId] != null && LocalDay.of(it.start) >= from }.groupBy { goalOf[it.taskId] }.map { (g, l) -> names.getValue(g!!) to l.sumOf { it.minutes } }.sortedByDescending { it.second }
    }
    RoomWall("goals-room", columns, buildList<WallTile> {
        if (done.isNotEmpty()) add("steps-done-lately" to {
            RoomCard("Steps done lately") { for ((t, day) in done) RoomLine(t.title, names[t.goalId]?.name, if (day == ref) "Today" else Dates.nice(day)) }
        })
        if (time.isNotEmpty()) add("focus-time" to {
            RoomCard("Focus time", "Last 30 days") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { for ((g, m) in time.take(6)) Measure(g.name, Focus.fmtDuration(m), m.toDouble() / time[0].second.coerceAtLeast(1), parseHexColor(g.color)) }
            }
        })
    })
}

// ---------- Habits ----------

private fun rate(h: Habit, ref: String): Habits.Rate = Habits.habitRate(listOf(h.copy(archived = null)), Dates.addDays(ref, -29), ref, ref)

/** Under the heatmap: how each habit went in 30 days, the streaks, and which weekdays go well. */
@Composable
internal fun HabitsRoom(habits: List<Habit>, ref: String, columns: Int) {
    val rates = remember(habits, ref) { habits.map { it to rate(it, ref) }.filter { it.second.planned > 0 }.sortedByDescending { it.second.done.toDouble() / it.second.planned } }
    val week = remember(habits, ref) {
        // Monday first, over the last 12 weeks
        listOf(1, 2, 3, 4, 5, 6, 0).map { wd ->
            val r = (0 until 84).map { Dates.addDays(ref, -it) }.filter { Dates.weekday(it) == wd }.map { Habits.habitRate(habits.map { h -> h.copy(archived = null) }, it, it, ref) }
            wd to Habits.Rate(r.sumOf { it.planned }, r.sumOf { it.done })
        }
    }
    val pct = week.map { (_, r) -> if (r.planned > 0) r.done * 100.0 / r.planned else 0.0 }
    val best = week.zip(pct).filter { it.first.second.planned > 0 }.maxByOrNull { it.second }
    RoomWall("habits-room", columns, buildList<WallTile> {
        if (rates.isNotEmpty()) add("kept-in-the-last-30-days" to {
            RoomCard("Kept in the last 30 days") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { for ((h, r) in rates.take(8)) Measure(h.name, "${r.done} of ${r.planned} days", r.done.toDouble() / r.planned, parseHexColor(h.color)) }
            }
        })
        if (best != null && best.second > 0) add("by-weekday" to {
            BarsCard("By weekday", "Best on ${LONG_DAYS[best.first.first]}", pct, week.map { DAY_NAMES_SHORT[it.first] }, week.zip(pct) { (d, r), n -> "${LONG_DAYS[d]}, ${Math.round(n)}% (${r.done} of ${r.planned})" })
        })
        add("streaks" to {
            RoomCard("Streaks", "Now and best") {
                for ((h, s) in habits.map { it to Habits.streak(it, ref) }.sortedByDescending { it.second.current }.take(8)) RoomLine(h.name, "Best ${s.best} day${if (s.best == 1) "" else "s"}", "${s.current}")
            }
        })
    })
}

private val LONG_DAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

internal fun newestFirst(l: List<FocusSession>): List<FocusSession> = l.sortedByDescending { LocalDay.of(it.start) + startKey(it.start) }
