package com.lifora.app.shots

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.model.*
import com.lifora.app.ui.add.ExpenseForm
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.add.SubscriptionForm
import com.lifora.app.ui.money.MoneyScreen
import com.lifora.app.ui.money.more.AccountForm
import com.lifora.app.ui.money.more.GroupDetail
import com.lifora.app.ui.money.more.GroupExpenseForm
import com.lifora.app.ui.money.more.TransferForm
import com.lifora.app.ui.settings.ChangeBody
import com.lifora.app.ui.settings.CurrencySettings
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
import java.io.File
import java.time.LocalDate

/** Amounts in other currencies: the forms, the lists, accounts and a trip. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ManyCurrenciesShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val today = "2026-12-18"
    private val lunch = ManualExpense("fx1", today, 1700.0, null, "Lunch in New York", "usd", foreign = Foreign("USD", 20.0, 1700.0, "INR"))
    private val dinner = GroupExpense("gx", today, "Dinner in Bangkok", 2500.0, "me", shares = null, foreign = Foreign("THB", 1000.0, 2500.0, "INR"))
    private val netflix = Subscription("fxs", "Cloud storage", 850.0, nextRenewal = "2026-12-20", foreign = Foreign("USD", 10.0, 850.0, "INR"), accountId = "usd")
    private val state by lazy {
        dataState().let { s ->
            s.copy(
                accounts = s.accounts + Account("usd", "Travel card", "bank", 300.0, today, currency = "USD"), rates = listOf(Rate("USD", "INR", 85.0, today)),
                manualExpenses = listOf(lunch, ManualExpense("fx2", today, 950.0, null, "Taxi", foreign = Foreign("EUR", 10.0, 950.0, "INR", about = true))) + s.manualExpenses,
                subscriptions = listOf(netflix) + s.subscriptions, groups = s.groups.map { g -> if (g.id == "g1") g.copy(expenses = listOf(dinner) + g.expenses) else g },
            )
        }
    }

    private fun shoot(name: String, content: @Composable () -> Unit) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        File(ctx.filesDir, "rates.json").writeText("""{"day":"$today","per":{"USD":1.0,"INR":85.0,"EUR":0.9,"THB":34.0}}""")
        for (d in listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360)) Harness.shoot(d, "fx_$name") {
            val app = remember { AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
            CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { Column { content() } }
        }
    }

    @Test fun forms() {
        shoot("expense") { ExpenseForm(lunch, {}) }
        shoot("expense_plain") { ExpenseForm(null, {}) }
        shoot("subscription") { SubscriptionForm(netflix, {}) }
        shoot("transfer") { TransferForm(Transfer("t", today, 100.0, "usd", state.accounts.first().id, arrived = Arrived(8400.0, 100.0)), {}) }
        shoot("account") { AccountForm(null, onClose = {}) }
        shoot("group_form") { GroupExpenseForm(state.groups.first { it.id == "g1" }, dinner, null) {} }
    }
    @Test fun lists() { for (t in listOf("expenses", "accounts", "bills")) shoot(t) { MoneyScreen(null, initialView = t) } }
    @Test fun group() = shoot("group") { GroupDetail("g1", {}) }
    @Test fun settings() {
        shoot("settings") { CurrencySettings() }
        shoot("change") { ChangeBody("Change to US dollar?", "Lifora can convert everything you entered at the latest rate, 1 USD = \u20b985. What you really paid stays beside each entry, and accounts stay in their own currency.", {}, {}, {}) }
    }
}
