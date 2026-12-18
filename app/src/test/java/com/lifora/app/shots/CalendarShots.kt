package com.lifora.app.shots

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.model.State
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.calendar.EventDetail
import com.lifora.app.ui.calendar.LocalCalInline
import com.lifora.app.ui.calendar.NewEventSheet
import com.lifora.app.ui.calendar.TasksAndCalendarsSheet
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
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

private val DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360, Device.TABLET_800, Device.LAND_851)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CalendarShots {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var sample: State

    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) }; nowMinOverride = 10 * 60 + 40; sample = Sample.sampleState() }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    private fun view(v: String, state: State, name: String, full: Boolean = false, done: Boolean = false) {
        for (d in DEVICES) {
            CalPrefs(ctx).apply { setView(v); setFull(full); setDone(done); setHidden(emptyList()) }
            Harness.shootApp(d, "cal_${name}_${if (state === sample) "data" else "empty"}", state, "calendar")
        }
    }
    private fun both(v: String, name: String = v) { view(v, StateRules.emptyState(), name); view(v, sample, name) }

    @Test fun day() = both("day")
    @Test fun threeDays() = both("3day")
    @Test fun week() = both("week")
    @Test fun month() = both("month")
    @Test fun year() = both("year")
    @Test fun list() = both("agenda")
    @Test fun dayFull() = view("day", sample, "dayfull", full = true)
    @Test fun weekDone() = view("week", sample, "weekdone", done = true)

    @Composable
    private fun Host(state: State, content: @Composable () -> Unit) {
        val app = androidx.compose.runtime.remember {
            AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
        }
        CompositionLocalProvider(LocalApp provides app, LocalCalInline provides true) { content() }
    }
    private fun sheet(name: String, state: State, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(state, content) } }

    private fun events() = CalendarRules.buildEvents(sample, "2026-12-14", "2027-01-31", "2026-12-18", true)

    @Test fun newEvent() = sheet("cal_new_event", sample) { NewEventSheet("", {}, {}, {}, {}) }
    @Test fun newEventText() = sheet("cal_new_event_text", sample) { NewEventSheet("Gym tomorrow 7pm 1h every week", {}, {}, {}, {}) }
    @Test fun tasksDrawer() = sheet("cal_tasks_drawer", sample) { TasksAndCalendarsSheet(emptyList(), {}, false, {}, true, {}, {}) }
    @Test fun detailTask() { val ev = events().first { it.kind == "task" && it.start != null && it.recurring }; sheet("cal_detail_task", sample) { EventDetail(ev, "2026-12-18", {}, {}, {}, {}, {}) } }
    @Test fun detailOverdue() { val ev = events().first { it.kind == "task" && it.status == "overdue" }; sheet("cal_detail_overdue", sample) { EventDetail(ev, "2026-12-18", {}, {}, {}, {}, {}) } }
    @Test fun detailOther() { val ev = events().first { it.kind != "task" && it.kind != "habit" }; sheet("cal_detail_other", sample) { EventDetail(ev, "2026-12-18", {}, {}, {}, {}, {}) } }
    @Test fun detailHabit() { val ev = events().firstOrNull { it.kind == "habit" }; if (ev != null) sheet("cal_detail_habit", sample) { EventDetail(ev, "2026-12-18", {}, {}, {}, {}, {}) } }
}
