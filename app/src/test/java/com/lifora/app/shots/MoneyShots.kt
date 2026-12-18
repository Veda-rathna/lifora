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
import com.lifora.app.ui.money.DepositForm
import com.lifora.app.ui.money.GoalForm
import com.lifora.app.ui.money.MoneyScreen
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

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MoneyShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val empty get() = StateRules.emptyState()
    private val sample get() = Sample.sampleState()

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(state, content) } }

    private fun tab(t: String) {
        shoot("money_${t}_empty", empty) { MoneyScreen(null, initialView = t) }
        shoot("money_${t}_data", sample) { MoneyScreen(null, initialView = t) }
    }

    @Test fun overview() = tab("overview")
    @Test fun expenses() = tab("expenses")
    @Test fun budgets() = tab("budgets")
    @Test fun bills() = tab("bills")
    @Test fun subs() = tab("subs")
    @Test fun income() = tab("income")
    @Test fun received() = tab("received")
    @Test fun goals() = tab("goals")
    @Test fun report() = tab("report")
    @Test fun goalForm() = shoot("money_goal_form", sample) { GoalForm(null) {} }
    @Test fun depositForm() = shoot("money_deposit_form", sample) { DepositForm(sample.savingsGoals.first(), false) {} }
}
