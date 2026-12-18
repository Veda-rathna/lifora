package com.lifora.app.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.model.*
import com.lifora.app.ui.money.more.*
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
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

private fun dataState(): State {
    val s = Sample.sampleState()
    val people = listOf(
        MoneyPerson("p1", "Ravi Kumar", dueDate = "2026-12-10", note = "Lent for the bike repair", entries = listOf(
            PersonEntry("pe1", "2026-11-20", "lent", 5000.0, "Bike repair"), PersonEntry("pe2", "2026-12-01", "repaid", 1500.0))),
        MoneyPerson("p2", "Meena", entries = listOf(PersonEntry("pe3", "2026-12-05", "borrowed", 2500.0, "Groceries"))),
        MoneyPerson("p3", "Arun", entries = listOf(PersonEntry("pe4", "2026-10-05", "lent", 800.0), PersonEntry("pe5", "2026-10-20", "repaid", 800.0))),
    )
    val trip = ExpenseGroup("g1", "Goa trip", members = listOf(GroupMember("me", "You"), GroupMember("m1", "Karthik"), GroupMember("m2", "Divya"), GroupMember("m3", "Sam")), expenses = listOf(
        GroupExpense("x1", "2026-12-12", "Hotel", 12000.0, "me", among = listOf("me", "m1", "m2", "m3")),
        GroupExpense("x2", "2026-12-13", "Scooter rental", 2400.0, "m1", among = listOf("me", "m1", "m2")),
        GroupExpense("x3", "2026-12-14", "Dinner", 3600.0, "m2", among = listOf("me", "m1", "m2", "m3")),
        GroupExpense("x4", "2026-12-15", "Payment", 1000.0, "m3", kind = "settle", to = "me"),
    ), createdAt = "2026-12-10")
    val trades = listOf(
        Trade("t1", "INFY", "stocks", "long", 10.0, 1500.0, "2026-12-01", lastPrice = 1620.0, strategy = "Swing", createdAt = "2026-12-01"),
        Trade("t2", "NIFTY 24500 CE", "fno", "long", 50.0, 120.0, "2026-11-10", exitPrice = 150.0, exitDate = "2026-11-18", fees = 40.0, createdAt = "2026-11-10"),
        Trade("t3", "TCS", "stocks", "long", 5.0, 4100.0, "2026-10-04", exitPrice = 3900.0, exitDate = "2026-10-20", createdAt = "2026-10-04"),
        Trade("t4", "BTC", "crypto", "long", 0.05, 6000000.0, "2026-09-02", exitPrice = 6300000.0, exitDate = "2026-09-25", createdAt = "2026-09-02"),
    )
    val accounts = listOf(
        Account("ac1", "Salary account", "bank", 185000.0, "2026-12-15", createdAt = "2026-01-01"),
        Account("ac2", "Cash", "cash", 4200.0, "2026-09-01", createdAt = "2026-01-01"),
        Account("ac3", "Home loan", "loan", 240000.0, "2026-12-01", true, createdAt = "2026-01-01"),
    )
    val snaps = (1..11).map { m -> NetWorthSnap("2026-%02d".format(m), "2026-%02d-01".format(m), 400000.0 + m * 9000 - (if (m == 6) 20000 else 0), 0.0, 0.0) }
    return s.copy(people = people, groups = s.groups + trip, trades = trades, accounts = accounts, netWorthSnaps = snaps)
}

@Composable
private fun Host(state: State, content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = remember {
        AppController(Harness.session(), Harness.user, Harness.store(state), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), ctx)
    }
    CompositionLocalProvider(LocalApp provides app, com.lifora.app.ui.add.LocalInlineSheets provides true) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) { content() }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MoneyMoreShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun shoot(name: String, state: State = dataState(), content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(state, content) } }
    private val data get() = dataState()

    @Test fun owedEmpty() = shoot("more_owed_empty", State()) { OwedView() }
    @Test fun owedData() = shoot("more_owed_data") { OwedView() }
    @Test fun personForm() = shoot("more_owed_form") { PersonForm({}) }
    @Test fun personDetail() = shoot("more_owed_detail") { PersonDetail("p1", {}) }
    @Test fun entryForm() = shoot("more_owed_entry") { EntryForm(data.people[0], null, "repaid", {}) }
    @Test fun personEdit() = shoot("more_owed_edit") { PersonEdit(data.people[0], {}, {}) }

    @Test fun groupsEmpty() = shoot("more_groups_empty", State()) { GroupsView() }
    @Test fun groupsData() = shoot("more_groups_data") { GroupsView() }
    @Test fun groupForm() = shoot("more_groups_form") { GroupForm(null, {}) }
    @Test fun groupDetail() = shoot("more_groups_detail") { GroupDetail("g1", {}) }
    @Test fun groupExpense() = shoot("more_groups_expense") { GroupExpenseForm(data.groups.last(), null, null, {}) }

    @Test fun tradingEmpty() = shoot("more_trading_empty", State()) { TradingView() }
    @Test fun tradingData() = shoot("more_trading_data") { TradingView() }
    @Test fun tradeForm() = shoot("more_trading_form") { TradeForm(null, {}) }
    @Test fun closeForm() = shoot("more_trading_close") { CloseForm(data.trades[0], {}) }
    @Test fun priceForm() = shoot("more_trading_price") { PriceForm(data.trades[0], {}) }

    @Test fun netEmpty() = shoot("more_networth_empty", State()) { NetWorthView() }
    @Test fun netData() = shoot("more_networth_data") { NetWorthView() }
    @Test fun accountForm() = shoot("more_networth_account") { AccountForm(null, {}) }
    @Test fun olderForm() = shoot("more_networth_older") { OlderFigure({}) }
}
