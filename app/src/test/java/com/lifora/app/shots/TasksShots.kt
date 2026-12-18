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
import com.lifora.app.ui.tasks.AreaPage
import com.lifora.app.ui.tasks.ImportPlan
import com.lifora.app.ui.tasks.TasksScreen
import com.lifora.app.ui.tasks.TemplatePicker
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
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TasksShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val empty get() = StateRules.emptyState()
    private val sample get() = Sample.sampleState()

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(state, content) } }

    private fun tab(t: String) {
        shoot("tasks_${t}_empty", empty) { TasksScreen(null, initialTab = t) }
        shoot("tasks_${t}_data", sample) { TasksScreen(null, initialTab = t) }
    }

    @Test fun inbox() = tab("inbox")
    @Test fun active() = tab("active")
    @Test fun waiting() = tab("waiting")
    @Test fun someday() = tab("someday")
    @Test fun done() = tab("done")
    @Test fun archived() = tab("archived")
    @Test fun plans() = tab("plans")
    @Test fun importStep1() = shoot("tasks_import_1", sample) { ImportPlan({}) }
    @Test fun importStep2() = shoot("tasks_import_2", sample) { ImportPlan({}, startWithSample = true) }
    @Test fun templates() = shoot("tasks_templates", sample) { TemplatePicker({}) }
    @Test fun area() = shoot("tasks_area", sample) { TasksScreen(null, openArea = sample.lifeAreas.first().id) }
    @Test fun shell() { for (d in DEVICES) Harness.shootApp(d, "tasks_app", sample, "tasks") }
}
