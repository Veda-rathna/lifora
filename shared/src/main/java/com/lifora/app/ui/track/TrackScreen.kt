package com.lifora.app.ui.track

import com.lifora.app.ui.components.scrollToKey
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import com.lifora.app.ui.components.goTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageFade
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.kept
import com.lifora.app.ui.components.pageColumns
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.HiddenAt
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.tasks.HiddenButton
import com.lifora.app.ui.tasks.HiddenPage
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Showing
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Space

/** The page "Progress": what to do about last week, and how it went. Habits, Goals and Focus are pages of their own (see Place). */
internal val PROGRESS = listOf("review" to "Week review", "insights" to "Insights")

/**
 * What the web has in its Track tab (Track.tsx), as four pages: Habits, Goals, Focus and Progress.
 * [focus] as the web: "habits", "insights", "timer", "review", "goals", a goal id (opens Goals on that goal) or a habit id (Habits, heatmap on it).
 */
@Composable
fun TrackScreen(focus: String?, initialView: String? = null) {
    val app = LocalApp.current
    val state = appState()
    fun viewFor(f: String?): String = when {
        f == "insights" -> "insights"
        f == "timer" -> "focus"
        f == "review" -> "review"
        f == "balance" -> "insights"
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
    var toBalance by remember { mutableStateOf(false) }
    OnFocus(focus) { f ->
        toBalance = f == "balance"
        AppLock.hiddenAt = null
        view = viewFor(f)
        if (state.habits.any { it.id == f }) pick = f
        state.goals.find { it.id == f }?.let { g -> if (g.done == true) showDone = true }
    }
    val place = when (view) { "habits" -> Place.HABITS; "goals" -> Place.GOALS; "focus" -> Place.FOCUS; else -> Place.PROGRESS }
    val hidden = view == "habits" && AppLock.hiddenAt == HiddenAt.HABITS
    Showing(place.takeIf { if (view == "habits") !showArchived && !hidden else view != "insights" })

    PageFade(place.takeIf { !hidden }) { onPlace ->
    if (onPlace == null) { HiddenPage(HiddenAt.HABITS, TrackMaxWidth); return@PageFade }
    val shownView = kept(onPlace == place, view)
    GlassPage(shownView, header = {
        when {
            onPlace == Place.HABITS && !showArchived -> PageHeader("Habits", "New habit", { editHabit = NEW }, width = TrackMaxWidth, extra = { HiddenButton(HiddenAt.HABITS) })
            onPlace == Place.GOALS -> PageHeader("Goals", "New goal", { editGoal = NEW }, width = TrackMaxWidth)
            onPlace == Place.HABITS -> PageHeader("Habits", width = TrackMaxWidth)
            onPlace == Place.FOCUS -> PageHeader("Focus", width = TrackMaxWidth)
            else -> PageHeader("Progress", width = TrackMaxWidth)
        }
        if (onPlace == Place.PROGRESS) Box(Modifier.widthIn(max = TrackMaxWidth).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { com.lifora.app.ui.money.MoneySubNav(PROGRESS, shownView, { view = it }) }
    }) { at, pad ->
        val list = rememberLazyListState()
        val columns = pageColumns()
        if (at == "goals") OnFocus(focus) { f ->
            val i = goalListIndex(state.goals, f, showDone || state.goals.find { it.id == f }?.done == true)
            if (i >= 0) list.goTo(i)
        }
        LaunchedEffect(toBalance) { if (toBalance && at == "insights") { list.scrollToKey("balance"); toBalance = false } }
        ScrollBar(list)
        LazyColumn(
            Modifier.widthIn(max = TrackMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
            state = list,
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            when (at) {
                "habits" -> habitsItems(columns, state, showArchived, { showArchived = it }, pick, { pick = it }, { editHabit = it })
                "goals" -> goalsItems(columns, state, focus, showDone, { showDone = it }, { editGoal = it })
                "focus" -> focusItems(columns, state, app)
                "review" -> reviewItems(state, app, from, { from = it }, { picking = it })
                else -> { item("insights") { InsightsView(state, app) }; balanceItems(columns, state, app) }
            }
        }
    }
    }
    // not in the list: its last row is only there once it is scrolled into view
    picking?.let { p -> PickNewDate(app, p) { picking = null } }
    editHabit?.let { id -> HabitForm(state.habits.find { it.id == id }, { editHabit = null }) }
    editGoal?.let { id -> GoalForm(state.goals.find { it.id == id }, { editGoal = null }) }
}
