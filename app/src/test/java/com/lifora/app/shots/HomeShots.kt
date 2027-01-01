package com.lifora.app.shots

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.Push
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.sheets.ModalHost
import com.lifora.app.ui.sheets.SearchSheet
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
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

private val DEVICES = Device.entries.toList()

@Composable
private fun Sheet(state: State, modal: ShellModal?, setup: (AppController) -> Unit = {}, content: @Composable () -> Unit = { ModalHost() }) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember {
        AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), ctx)
            .also { it.modal = modal; setup(it) }
    }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun app(name: String, state: State) { for (d in DEVICES) Harness.shootApp(d, name, state, "home") }
    private fun sheet(name: String, state: State = Sample.sampleState(), modal: ShellModal?, setup: (AppController) -> Unit = {}, content: @Composable () -> Unit = { ModalHost() }) {
        for (d in DEVICES) Harness.shoot(d, name) { Sheet(state, modal, setup, content) }
    }

    @Test fun homeEmpty() = app("home_empty", State())
    @Test fun homeSample() = app("home_sample", Sample.sampleState())

    @Test fun search() = sheet("sheet_search", modal = ShellModal.Search)
    @Test fun searchResults() = sheet("sheet_search_results", modal = null, content = { SearchSheet({}, "rent") })
    @Test fun searchEntry() = sheet("sheet_search_entry", modal = null, content = { SearchSheet({}, "Petrol 500") })
    @Test fun quick() = sheet("sheet_quick", modal = ShellModal.Quick("Pay rent 15k on 5th every month"))
    @Test fun quickExpense() = sheet("sheet_quick_expense", modal = ShellModal.Quick("Petrol 500"))
    @Test fun today() = sheet("sheet_today", modal = ShellModal.Today)
    @Test fun todayEmpty() = sheet("sheet_today_empty", state = State(), modal = ShellModal.Today)
    @Test fun autoPlan() = sheet("sheet_autoplan", modal = ShellModal.AutoPlan())
    @Test fun dayTypesEmpty() = sheet("sheet_daytypes_empty", modal = ShellModal.DayTypes())
    @Test fun dayTypes() = sheet("sheet_daytypes", withDays(), ShellModal.DayTypes())
    @Test fun dayTypeForm() = sheet("sheet_daytype_form", withDays(), null) { withDays().let { com.lifora.app.ui.sheets.DayTypeForm(it.dayTypes[0]) {} } }

    @Test fun dayTypeInCalendar() = sheet("cal_daytype", withDays(), null) { com.lifora.app.ui.calendar.CalendarScreen(null, 600) }

    private fun withDays(): State {
        val college = com.lifora.app.model.DayType("c", "College day", busyFrom = "06:00", busyTo = "17:00", planFrom = "18:00", planTo = "22:00", tasks = listOf(com.lifora.app.model.DayTask("b", "Pack my bag", "05:30", 15)))
        val free = com.lifora.app.model.DayType("f", "Free day", "#6be3b0", noPlan = true)
        val st = Sample.sampleState(); val t = com.lifora.app.domain.Dates.today()
        return com.lifora.app.domain.DayTypes.set(com.lifora.app.domain.DayTypes.set(st.copy(dayTypes = listOf(college, free)), t, "c"), com.lifora.app.domain.Dates.addDays(t, 2), "f")
    }
    @Test fun pushOffer() = sheet("sheet_push_offer", modal = null, setup = { app ->
        val t = Task(id = "p1", title = "Renew home insurance", dueDate = "2026-12-20", pushes = listOf(Push("2026-12-15", "2026-12-16", "2026-12-15T09:00:00Z", "snooze"), Push("2026-12-16", "2026-12-17", "2026-12-16T09:00:00Z", "snooze"), Push("2026-12-17", "2026-12-18", "2026-12-18T09:00:00Z", "tomorrow")))
        app.pushOffer = t
    })
}
