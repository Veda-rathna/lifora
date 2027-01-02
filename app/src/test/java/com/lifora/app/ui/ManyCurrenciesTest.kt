package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Dates
import com.lifora.app.domain.StateRules
import com.lifora.app.model.*
import com.lifora.app.shots.Harness
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.ExpenseForm
import com.lifora.app.ui.add.SubscriptionForm
import com.lifora.app.ui.money.more.AccountForm
import com.lifora.app.ui.money.more.GroupDetail
import com.lifora.app.ui.money.more.TransferForm
import com.lifora.app.ui.settings.CurrencySettings
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Goes through the forms with an amount in another currency. The rates of the day are already on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h2400dp-port-mdpi")
class ManyCurrenciesTest {
    @get:Rule(order = -1) val money = com.lifora.app.InMoney()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val today = "2026-12-22"
    private lateinit var store: StateStore
    private val st get() = store.state.value

    private fun open(state: State, rates: Boolean = true, content: @Composable () -> Unit) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        if (rates) File(ctx.filesDir, "rates.json").writeText("""{"day":"$today","per":{"USD":1.0,"INR":85.0,"EUR":0.9}}""")
        store = Harness.store(state)
        val session = Harness.session()
        rule.setContent {
            LiforaTheme {
                val app = remember { AppController(session, Harness.user, store, NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
                CompositionLocalProvider(LocalApp provides app) { content() }
            }
        }
        rule.waitForIdle()
    }
    private fun button(label: String) = rule.onAllNodes((hasText(label) or hasContentDescription(label)) and hasClickAction()).onLast()
    private fun press(label: String) { button(label).performClick(); rule.waitForIdle() }
    private fun shown(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun type(box: String, text: String) { rule.onAllNodes(hasContentDescription(box) and hasSetTextAction()).onFirst().performTextReplacement(text); rule.waitForIdle() }
    private fun pick(name: String, now: String = "Indian rupee") {
        press("Currency: $now"); type("Search currencies", name)
        rule.onAllNodes(hasText(name) and hasClickAction() and !hasSetTextAction()).onFirst().performClick(); rule.waitForIdle()
    }

    private val bank = Account("bank", "My bank", "bank", 1000.0, "2026-12-20")
    private val dollars = Account("usd", "Dollar card", "bank", 100.0, "2026-12-20", currency = "USD")
    private fun state(vararg a: Account) = StateRules.emptyState().let { it.copy(accounts = a.toList(), settings = it.settings.copy(currency = "INR")) }

    @Test fun anExpenseInDollars() {
        open(state(bank)) { ExpenseForm(null, {}) }
        type("Amount", "20"); assertFalse("nothing more to see with one currency", shown("rate"))
        pick("US dollar")
        assertTrue(shown("About \u20b91,700 at today's rate"))
        type("Amount", "10"); assertTrue(shown("About \u20b9850 at today's rate"))
        press("Save")
        val e = st.manualExpenses.single()
        assertEquals(850.0, e.amount, 0.0); assertEquals(Foreign("USD", 10.0, 850.0, "INR"), e.foreign); assertEquals("bank", e.accountId)
        assertEquals(150.0, Accounts.balance(st, st.accounts[0], today), 0.0)
    }

    @Test fun whatTheBankTookCanBeEntered() {
        open(state()) { ExpenseForm(null, {}) }
        type("Amount", "10"); pick("US dollar"); press("Change"); type("Amount in Indian rupee", "880"); press("Save")
        assertEquals(880.0, st.manualExpenses.single().amount, 0.0); assertEquals(true, st.manualExpenses.single().foreign!!.own)
    }

    @Test fun withoutAnyRateThePersonIsAsked() {
        open(state(), rates = false) { ExpenseForm(null, {}) }
        type("Amount", "10"); pick("US dollar")
        assertTrue(shown("There is no rate for US dollar here yet"))
        type("Amount in Indian rupee", "860"); press("Save")
        assertEquals(860.0, st.manualExpenses.single().amount, 0.0)
    }

    @Test fun backToTheMainCurrency() {
        open(state()) { ExpenseForm(null, {}) }
        type("Amount", "10"); pick("US dollar"); pick("Indian rupee", now = "US dollar"); press("Save")
        assertEquals(10.0, st.manualExpenses.single().amount, 0.0); assertNull(st.manualExpenses.single().foreign)
    }

    @Test fun theAccountInThatCurrencyIsTaken() {
        open(state(bank, dollars)) { ExpenseForm(null, {}) }
        type("Amount", "10"); pick("US dollar"); press("Save")
        assertEquals("usd", st.manualExpenses.single().accountId)
        assertEquals(90.0, Accounts.balance(st, dollars, today), 0.0); assertEquals(1000.0, Accounts.balance(st, bank, today), 0.0)
    }

    @Test fun aSubscriptionFollowsTheRate() {
        open(state()) { SubscriptionForm(null, {}) }
        type("Name", "Cloud"); type("Amount", "10"); pick("US dollar")
        assertTrue(shown("Each payment counts with the rate of its day")); press("Save")
        assertEquals(850.0, st.subscriptions.single().amount, 0.0); assertEquals("USD", st.subscriptions.single().foreign!!.code)
    }

    @Test fun anAccountInDollars() {
        open(state()) { AccountForm(null, onClose = {}) }
        type("Name", "Dollar card"); pick("US dollar"); type("Balance", "100"); press("Save")
        assertEquals("USD", st.accounts.single().currency); assertEquals(100.0, st.accounts.single().balance, 0.0)
    }

    @Test fun aTransferHasTwoAmounts() {
        open(state(bank, dollars)) { TransferForm(null, {}, from = "usd") }
        type("Amount sent", "10"); assertTrue(shown("Worked out with the rate")); type("Amount received", "840"); press("Save")
        assertEquals(Arrived(840.0, 10.0), st.transfers.single().arrived)
        assertEquals(1840.0, Accounts.balance(st, bank, today), 0.0); assertEquals(90.0, Accounts.balance(st, dollars, today), 0.0)
    }

    @Test fun aGroupExpenseInAnotherCurrency() {
        val g = ExpenseGroup("g", "Trip", listOf(GroupMember("me", "You"), GroupMember("a", "Asha")))
        open(state().copy(groups = listOf(g))) { GroupDetail("g", {}) }
        type("What it was for", "Dinner"); pick("US dollar"); type("Amount", "10"); press("Add")
        val x = st.groups.single().expenses.single()
        assertEquals(850.0, x.amount, 0.0); assertEquals(10.0, x.foreign!!.amount, 0.0)
        assertTrue("both amounts are in the list", shown("\$10") && shown("\u20b9850"))
    }

    @Test fun anotherMainCurrencyAsksFirst() {
        val s = state(bank).copy(manualExpenses = listOf(ManualExpense("e", today, 850.0)))
        open(s) { CurrencySettings() }
        press("Indian rupee"); type("Search currencies", "US dollar")
        rule.onAllNodes(hasText("US dollar") and hasClickAction() and !hasSetTextAction()).onFirst().performClick(); rule.waitForIdle()
        assertEquals("nothing happens before the answer", s, st)
        press("Convert amounts")
        assertEquals("USD", st.settings.currency); assertEquals(10.0, st.manualExpenses.single().amount, 0.0); assertEquals("INR", st.accounts.single().currency)
    }
}
