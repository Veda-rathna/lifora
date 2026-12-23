package com.lifora.app.shots

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.ui.add.LocalInlineSheets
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

/** The money pages with the widest amounts there are (a code instead of a sign, three decimals, always shown) and with the sign after the number. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CurrencyShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val sample by lazy { dataState() }
    private val wide get() = sample.copy(settings = sample.settings.copy(currency = "KWD", moneyDecimals = "always"))
    private val after get() = sample.copy(settings = sample.settings.copy(currency = "SEK"))

    private fun shoot(name: String, state: State, content: @Composable () -> Unit) {
        for (d in listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360)) Harness.shoot(d, name) {
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
            CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
        }
    }

    @Test fun overview() { shoot("currency_wide_overview", wide) { MoneyScreen(null, initialView = "overview") }; shoot("currency_after_overview", after) { MoneyScreen(null, initialView = "overview") } }
    @Test fun lists() { for (t in listOf("accounts", "budgets", "bills", "networth")) shoot("currency_wide_$t", wide) { MoneyScreen(null, initialView = t) } }
    @Test fun more() { for (t in listOf("trading", "groups", "owed", "income")) shoot("currency_wide_$t", wide) { MoneyScreen(null, initialView = t) } }
    @Test fun group() = shoot("currency_wide_group", wide) { com.lifora.app.ui.money.more.GroupDetail("g1", {}) }
    @Test fun home() = shoot("currency_wide_home", wide) { com.lifora.app.ui.home.HomeScreen(null) }
    @Test fun forms() {
        shoot("currency_after_form", after) { com.lifora.app.ui.add.ExpenseForm(sample.manualExpenses.first().copy(amount = 1250.5), {}) }
        shoot("currency_wide_form", wide) { com.lifora.app.ui.add.ExpenseForm(sample.manualExpenses.first().copy(amount = 1250.5), {}) }
    }
}
