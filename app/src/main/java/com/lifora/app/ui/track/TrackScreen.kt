package com.lifora.app.ui.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.CalendarRules
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space

private val VIEWS = listOf("habits" to "Habits", "goals" to "Goals", "focus" to "Focus", "review" to "Week review", "balance" to "Balance", "insights" to "Insights")

/**
 * The Track tab (Track.tsx): Habits, Goals, Focus, Week review, Balance and Insights.
 * [focus] as the web: "insights", "timer", "review", "goals", a goal id (opens Goals on that goal) or a habit id (Habits, heatmap on it).
 */
@Composable
fun TrackScreen(focus: String?, initialView: String? = null) {
    val app = LocalApp.current
    val state = appState()
    fun viewFor(f: String?): String = when {
        f == "insights" -> "insights"
        f == "timer" -> "focus"
        f == "review" -> "review"
        f == "goals" || (f != null && state.goals.any { it.id == f }) -> "goals"
        else -> "habits"
    }
    var view by rememberSaveable { mutableStateOf(initialView ?: viewFor(focus)) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var pick by rememberSaveable { mutableStateOf<String?>(focus?.takeIf { f -> f !in setOf("timer", "review", "goals") && state.habits.any { it.id == f } }) }
    var showDone by rememberSaveable { mutableStateOf(state.goals.find { it.id == focus }?.done == true) }
    var editHabit by rememberSaveable { mutableStateOf<String?>(null) }
    var editGoal by rememberSaveable { mutableStateOf<String?>(null) }
    var from by rememberSaveable { mutableStateOf(CalendarRules.weekStart(Dates.today())) }
    var picking by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    val list = rememberLazyListState()

    LaunchedEffect(focus) {
        if (focus == null) return@LaunchedEffect
        view = viewFor(focus)
        if (state.habits.any { it.id == focus }) pick = focus
        state.goals.find { it.id == focus }?.let { g -> if (g.done == true) showDone = true }
    }
    LaunchedEffect(focus, view) {
        if (focus != null && view == "goals") {
            val i = goalListIndex(state.goals, focus, showDone || state.goals.find { it.id == focus }?.done == true)
            if (i >= 0) list.animateScrollToItem(i)
        }
    }

    GlassPage(header = {
        when {
            view == "habits" && !showArchived -> PageHeader("Track", "New habit", { editHabit = NEW })
            view == "goals" -> PageHeader("Track", "New goal", { editGoal = NEW })
            else -> PageHeader("Track")
        }
        // like the web's SubNav `show`: what does not fit goes behind "More"
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { com.lifora.app.ui.money.MoneySubNav(VIEWS, view, { view = it }, tabletCap = 6, wideCap = 6) }
    }) { pad ->
        LazyColumn(
            Modifier.widthIn(max = TrackMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
            state = list,
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            when (view) {
                "habits" -> habitsItems(state, showArchived, { showArchived = it }, pick, { pick = it }, { editHabit = it })
                "goals" -> goalsItems(state, focus, showDone, { showDone = it }, { editGoal = it })
                "focus" -> focusItems(state, app)
                "review" -> reviewItems(state, app, from, { from = it }, picking, { picking = it })
                "balance" -> balanceItems(state, app)
                else -> item("insights") { InsightsView(state, app, onBalance = { view = "balance" }) }
            }
        }
    }
    editHabit?.let { id -> HabitForm(state.habits.find { it.id == id }, { editHabit = null }) }
    editGoal?.let { id -> GoalForm(state.goals.find { it.id == id }, { editGoal = null }) }
}
