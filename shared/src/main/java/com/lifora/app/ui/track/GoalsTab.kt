package com.lifora.app.ui.track

import com.lifora.app.ui.components.MoveWall
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import com.lifora.app.ui.components.hasRoom
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Goals
import com.lifora.app.domain.money
import com.lifora.app.model.Goal
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.RingProgress
import com.lifora.app.ui.components.StrikeText
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.finishAsking
import com.lifora.app.ui.shell.untickGoalStep
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlin.math.ceil

/** Index in the Track list of goal [id] (for scrolling to the goal named by `focus`), or -1. */
internal fun goalListIndex(goals: List<Goal>, id: String, showDone: Boolean): Int =
    // the cards are one wall, and the card itself comes into view; only the wall of the done ones may still be out of sight
    if (showDone && goals.any { it.id == id && it.done == true }) (if (goals.any { it.done != true }) 2 else 1) else -1

/** Goals sub-tab (Goals.tsx `Goals`): goal cards, then the "Done N" toggle. */
internal fun LazyListScope.goalsItems(columns: Int, state: State, focus: String?, showDone: Boolean, setShowDone: (Boolean) -> Unit, onEdit: (String?) -> Unit) {
    val active = state.goals.filter { it.done != true }
    val done = state.goals.filter { it.done == true }
    if (state.goals.isEmpty()) {
        item("goals-empty") { TipEmpty("track-goals", { onEdit(NEW) }) }
        return
    }
    fun cards(list: List<Goal>) {
        if (list.isEmpty()) return
        if (hasRoom(columns)) return item("wall-" + (list[0].done == true)) { GoalWall(list, state, focus, columns, onEdit) }
        item("wall-" + (list[0].done == true)) { MoveWall("goals", list.map { g -> g.id to { GoalCard(g, focus == g.id) { onEdit(g.id) } } }, columns, gap = Space.sm, lines = true) }
    }
    cards(active)
    if (done.isNotEmpty()) {
        item("goals-done") {
            FoldHeader("Done", done.size, showDone) { setShowDone(!showDone) }
        }
        if (showDone) cards(done)
    }
    if (hasRoom(columns)) item("goals-room") { GoalsRoom(state, columns) }
}

internal fun dueText(g: Goal, daysLeft: Int?): String {
    if (g.targetDate.isNullOrEmpty()) return "No target date"
    val l = daysLeft ?: 0
    return when {
        l < 0 -> "${-l} day${if (l == -1) "" else "s"} late"
        l == 0 -> "Due today"
        l <= 30 -> "$l day${if (l == 1) "" else "s"} left"
        else -> "Due ${Dates.nice(g.targetDate, true)}"
    }
}

/** Money, steps and habits of a goal in words: the card joins them, the edit form lists them with the monthly amount. */
internal fun progressLines(state: State, goal: Goal, monthly: Boolean = true): List<String> {
    val p = Goals.goalProgress(state, goal, Dates.today())
    val cur = state.settings.money
    return listOfNotNull(
        p.money?.let { m ->
            "${fmtMoney(m.saved, cur)} of ${fmtMoney(m.target, cur)}" +
                if (monthly && m.perMonth != null && m.perMonth != 0.0) " \u00b7 ${fmtMoney(ceil(m.perMonth), cur)} a month to go" else ""
        },
        p.steps?.let { "${it.done} of ${it.total} steps done" },
        p.habits?.let { "${Math.round(it.pct * 100)}% habits kept" + if (monthly) ", last 30 days" else "" },
    )
}

@Composable
private fun GoalCard(goal: Goal, on: Boolean, onOpen: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val p = Goals.goalProgress(state, goal, ref)
    val col = parseHexColor(goal.color)
    var all by rememberSaveable(goal.id) { mutableStateOf(false) }
    val into = remember { BringIntoViewRequester() }
    val room = with(LocalDensity.current) { 120.dp.toPx() }
    // clear of the header and the tab bar, which float over the page
    LaunchedEffect(on) { if (on) into.bringIntoView(Rect(0f, -room, 1f, 2 * room)) }
    LCard(Modifier.fillMaxWidth().bringIntoViewRequester(into).alpha(if (goal.done == true) .7f else 1f).then(if (on) Modifier.border(1.dp, col, Corners.Box) else Modifier), onClick = if (IS_COMPUTER) onOpen else null) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (IS_COMPUTER) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen)).clearAndSetSemantics {
                role = Role.Button; contentDescription = "Open ${goal.name}"; stateDescription = "${Math.round(p.overall * 100)}%, ${dueText(goal, p.daysLeft)}"
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RingProgress(p.overall.toFloat(), "${Math.round(p.overall * 100)}%", size = 64.dp, stroke = 6.dp, color = col)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(goal.name, style = MaterialTheme.typography.titleSmall.copy(fontSize = 17.sp), fontWeight = FontWeight.SemiBold)
                Cap(dueText(goal, p.daysLeft), color = if ((p.daysLeft ?: 0) < 0 && goal.done != true && !goal.targetDate.isNullOrEmpty()) Lc.bad else Lc.muted)
            }
        }
        val line = progressLines(state, goal, monthly = false).joinToString(" \u00b7 ").ifEmpty { if (p.numbers == null) "Nothing linked yet" else "" }
        if (line.isNotEmpty()) Cap(line, Modifier.padding(top = Space.sm))
        GoalNumberRows(goal, col, Modifier.padding(top = Space.sm))
        GoalScoreRow(goal, state, col)
        val next = p.steps?.next
        if (goal.done != true && !next.isNullOrEmpty()) Column(Modifier.padding(top = Space.sm).semantics { contentDescription = "Next steps" }) {
            val more = next.size - 1
            (if (all) next else next.take(1)).forEachIndexed { k, t ->
                NextStep(app, t, if (k > 0 || more == 0) null else ({
                    IconButton({ all = !all }) {
                        Icon(if (all) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (all) "Hide steps" else "Show $more more step${if (more == 1) "" else "s"}", tint = Lc.muted)
                    }
                }))
            }
        }
        DoneSteps(app, goal, p.steps?.ticked.orEmpty())
    }
}

/** The finished steps of a goal, folded away in its card. A tick set by mistake comes off here, also days later. */
@Composable
internal fun DoneSteps(app: AppController, goal: Goal, ticked: List<Task>) {
    if (ticked.isEmpty()) return
    var open by rememberSaveable(goal.id) { mutableStateOf(false) }
    Column(Modifier.padding(top = Space.xs)) {
        FoldHeader("Steps done", ticked.size, open, inCard = true) { open = !open }
        if (open) for (t in ticked) key(t.id) {
            StepRow(t, true, "Reopen ${t.title}", Goals.doneOn(t)?.let { "Done ${Dates.nice(it)}" }, { app.untickGoalStep(t.id) })
        }
    }
}

@Composable
internal fun NextStep(app: AppController, t: Task, trailing: (@Composable () -> Unit)? = null) {
    StepRow(t, t.id in app.finishing, "Mark ${t.title} done", t.dueDate?.ifEmpty { null }?.let { Dates.nice(it) }, { app.finishAsking(t) }, trailing)
}

@Composable
private fun StepRow(t: Task, ticked: Boolean, does: String, sub: String?, onTick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassCheck(ticked, Modifier.padding(end = Space.sm).semantics { contentDescription = does }, onChange = { onTick() })
        Column(Modifier.weight(1f)) {
            StrikeText(t.title, ticked, style = MaterialTheme.typography.bodyMedium)
            if (sub != null) Cap(sub)
        }
        trailing?.invoke()
    }
}
