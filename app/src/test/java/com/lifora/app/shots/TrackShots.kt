package com.lifora.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.State
import com.lifora.app.model.WeekReview
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.components.GlassPanel
import com.lifora.app.ui.components.LengthPanel
import com.lifora.app.ui.components.TimePanel
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.track.FocusHistory
import com.lifora.app.ui.track.FocusStats
import com.lifora.app.ui.track.GoalForm
import com.lifora.app.ui.track.TopListForm
import com.lifora.app.ui.track.WishForm
import com.lifora.app.ui.track.HabitForm
import com.lifora.app.ui.track.TrackScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private val TRACK_DEVICES = Device.entries.toList()

@Composable
private fun Host(state: State, setup: (AppController) -> Unit = {}, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)).also(setup) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TrackShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val empty get() = StateRules.emptyState()
    private val sample get() = Sample.sampleState()

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) { for (d in TRACK_DEVICES) Harness.shoot(d, name) { Host(state, content = content) } }

    private fun view(v: String) {
        shoot("track_${v}_empty", empty) { TrackScreen(null, initialView = v) }
        shoot("track_${v}_data", sample) { TrackScreen(null, initialView = v) }
    }

    @Test fun habits() = view("habits")
    /** The habit map of this year, high enough to be in the picture. */
    @Test fun habitMap() = shoot("track_habits_map", sample.copy(habits = sample.habits.take(1))) { TrackScreen(null, initialView = "habits") }
    @Test fun goals() = view("goals")
    @Test fun bucket() = view("bucket")
    @Test fun topLists() = view("top")
    @Test fun wishFormNew() = shoot("track_wishform_new", sample) { WishForm(null, {}) }
    @Test fun topListFormNew() = shoot("track_toplistform_new", sample) { TopListForm(null, {}) }
    @Test fun topListFormEdit() = shoot("track_toplistform_edit", sample) { TopListForm(sample.topLists.last(), {}) }
    @Test fun focus() = view("focus")
    @Test fun focusStates() {
        fun one(name: String, setup: (AppController) -> Unit) { for (d in TRACK_DEVICES) Harness.shoot(d, "track_focus_$name") { Host(sample, setup) { TrackScreen(null, initialView = "focus") } } }
        one("timer37") { it.focus.setKind(Focus.TIMER); it.focus.saveLength(50); it.focus.setLength(37) }
        one("running") { it.focus.setKind(Focus.TIMER); it.focus.setLength(90); it.focus.setTask(it.state.tasks.first { t -> t.status == "active" }.id); it.focus.start() }
        one("flow") { it.focus.setKind(Focus.FLOW) }
    }
    @Test fun focusPanels() {
        fun panel(name: String, content: @Composable (AppController) -> Unit) = shoot("track_focus_$name", sample) { Box(Modifier.fillMaxSize().background(Lc.bg), contentAlignment = Alignment.Center) { content(LocalApp.current) } }
        panel("dial") { GlassPanel { LengthPanel("Focus length", 37, {}, { "Ends at 12:20 PM" }) {} } }
        panel("length") { GlassPanel { LengthPanel("Choose length", 90, {}, { "Ends 9:00 PM" }, least = 5, most = 1440, quick = listOf(45, 90, 180), hoursFirst = true) {} } }
        panel("time") { GlassPanel { TimePanel("Start time", "18:35", false, {}, {}) {} } }
        panel("stats") { GlassForm("Focus stats", {}, inline = true) { FocusStats(sample) } }
        panel("history") { a -> GlassForm("Focus history", {}, inline = true) { FocusHistory(sample, a) } }
    }
    @Test fun review() = view("review")
    /** The notes of the week, high enough to be in the picture: saved, and being changed. */
    @Test fun reviewNotes() {
        val monday = "2026-12-14"
        val st = empty.copy(reviews = listOf(WeekReview(monday, "Columns poured on time. Kept pushing the estimates review, do it first thing Monday.")))
        shoot("track_review_notes", st) { TrackScreen(null, initialView = "review") }
        for (d in TRACK_DEVICES) Harness.shoot(d, "track_review_notes_edit") { Host(st, { it.noteDrafts[monday] = "Columns poured on time. Slab next." }) { TrackScreen(null, initialView = "review") } }
    }
    @Test fun insights() = view("insights")
    @Test fun habitFormNew() = shoot("track_habitform_new", sample) { HabitForm(null, {}) }
    @Test fun habitFormEdit() = shoot("track_habitform_edit", sample) { HabitForm(sample.habits.first(), {}) }
    @Test fun goalFormNew() = shoot("track_goalform_new", sample) { GoalForm(null, {}) }
    @Test fun goalScore() { val st = sample; shoot("track_goal_score", st) { com.lifora.app.ui.track.GoalScoreSheet(st.goals.first { !it.numbers.isNullOrEmpty() }.id) {} } }
    @Test fun goalNumber() { val st = sample; val g = st.goals.first { !it.numbers.isNullOrEmpty() }; shoot("track_goal_number", st) { com.lifora.app.ui.track.LogNumberSheet(g.id, g.numbers!![0].id) {} } }
    @Test fun goalNumberNew() = shoot("track_goal_number_new", sample) { com.lifora.app.ui.track.GoalNumberForm(null, {}, {}, {}) }
    @Test fun goalFormEdit() = shoot("track_goalform_edit", sample) { GoalForm(sample.goals.first(), {}) }
}
