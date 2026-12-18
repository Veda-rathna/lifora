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

private val DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360, Device.TABLET_800, Device.LAND_851)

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
    @Test fun pushOffer() = sheet("sheet_push_offer", modal = null, setup = { app ->
        val t = Task(id = "p1", title = "Renew home insurance", dueDate = "2026-12-20", pushes = listOf(Push("2026-12-15", "2026-12-16", "2026-12-15T09:00:00Z", "snooze"), Push("2026-12-16", "2026-12-17", "2026-12-16T09:00:00Z", "snooze"), Push("2026-12-17", "2026-12-18", "2026-12-18T09:00:00Z", "tomorrow")))
        app.pushOffer = t
    })
}
