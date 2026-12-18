package com.lifora.app.shots

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.State
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.track.GoalForm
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

private val TRACK_DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360, Device.TABLET_800, Device.LAND_851)

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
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

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) { for (d in TRACK_DEVICES) Harness.shoot(d, name) { Host(state, content) } }

    private fun view(v: String) {
        shoot("track_${v}_empty", empty) { TrackScreen(null, initialView = v) }
        shoot("track_${v}_data", sample) { TrackScreen(null, initialView = v) }
    }

    @Test fun habits() = view("habits")
    @Test fun goals() = view("goals")
    @Test fun focus() = view("focus")
    @Test fun review() = view("review")
    @Test fun balance() = view("balance")
    @Test fun insights() = view("insights")
    @Test fun habitFormNew() = shoot("track_habitform_new", sample) { HabitForm(null, {}) }
    @Test fun habitFormEdit() = shoot("track_habitform_edit", sample) { HabitForm(sample.habits.first(), {}) }
    @Test fun goalFormNew() = shoot("track_goalform_new", sample) { GoalForm(null, {}) }
    @Test fun goalFormEdit() = shoot("track_goalform_edit", sample) { GoalForm(sample.goals.first(), {}) }
}
