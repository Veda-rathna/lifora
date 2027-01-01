package com.lifora.app.ui.track

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.lifora.app.domain.Dates
import com.lifora.app.domain.GoalWeeks
import com.lifora.app.model.Goal
import com.lifora.app.model.State
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Space

private fun span(weeks: Int) = if (weeks == 1) "1 week" else "$weeks weeks"
private fun percent(part: Double) = "${Math.round(part * 100)}%"

/** The weekly score of [goal] on its card, once something was planned for it. A tap shows each week. */
@Composable
internal fun GoalScoreRow(goal: Goal, state: State, color: Color, modifier: Modifier = Modifier) {
    val ref = Dates.today()
    val weeks = remember(state, goal, ref) { GoalWeeks.weeks(state, goal, ref) }
    val score = GoalWeeks.score(weeks)
    var open by remember { mutableStateOf(false) }
    if (score != null) Box(modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Show each week") { open = true }.heightIn(min = Space.tap), contentAlignment = Alignment.CenterStart) {
        Measure("Weekly score", "${percent(score)} in ${span(weeks.size)}", score, color)
    }
    if (open) GoalScoreSheet(goal.id) { open = false }
}

/** How much of what was planned for a goal was done, week by week, and how many weeks to look at. */
@Composable
internal fun GoalScoreSheet(goalId: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val goal = state.goals.find { it.id == goalId } ?: return
    val ref = Dates.today()
    val n = GoalWeeks.length(goal)
    val weeks = remember(state, goal, ref) { GoalWeeks.weeks(state, goal, ref) }
    val color = parseHexColor(goal.color)
    TSheet("Weekly score", onClose) {
        Note("${goal.name}: how much of its planned habits and tasks you did in the week they were for. What you skip on purpose does not count.")
        // an assistant can set another number of weeks
        Segmented((GoalWeeks.CHOICES + n).distinct().sorted().map { "$it" to span(it) }, "$n", { v -> app.update { st -> st.copy(goals = st.goals.map { if (it.id == goalId) it.copy(scoreWeeks = v.toInt()) else it }) } })
        GoalWeeks.score(weeks)?.let { Measure(if (n == 1) "This week" else "All $n weeks", percent(it), it, color) }
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            for ((i, w) in weeks.asReversed().withIndex()) key(w.from) {
                val name = if (i == 0) "This week so far" else if (i == 1) "Last week" else "Week of ${Dates.nice(w.from)}"
                Measure(name, w.part?.let { "${w.done} of ${w.planned}, ${percent(it)}" } ?: "Nothing planned", w.part ?: 0.0, color)
            }
        }
    }
}
