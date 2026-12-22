package com.lifora.app.domain

import com.lifora.app.core.LiforaJson
import com.lifora.app.core.StateMerge
import com.lifora.app.model.*
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Same cases as src/lib/accounts.test.ts on the web. */
class AccountsTest {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val ref = "2026-12-22"
    private fun acct(id: String, kind: String, bal: Double, asOf: String = "2026-12-20", owe: Boolean = false) = Account(id, id, kind, bal, asOf, owe, createdAt = "2026-01-01")
    private fun base() = StateRules.emptyState().copy(accounts = listOf(acct("bank", "bank", 10000.0), acct("cash", "cash", 500.0), acct("card", "card", 1000.0, owe = true)))
    private fun State.bal(id: String) = Accounts.balance(this, accounts.first { it.id == id }, ref)
    private fun exp(id: String, date: String, n: Double, acc: String?) = ManualExpense(id, date, n, "food", null, acc)

    @Test fun `an account nothing is linked to keeps its figure`() {
        val st = base().copy(manualExpenses = listOf(exp("e", ref, 50.0, null)))
        assertEquals(10000.0, st.bal("bank"), 0.0)
        assertTrue(Accounts.entries(st, "bank").isEmpty())
    }

    @Test fun `expenses, income, received money and subscriptions move it`() {
        val st = base().copy(
            manualExpenses = listOf(exp("e1", "2026-12-21", 200.0, "bank"), exp("e2", ref, 100.55, "cash")),
            incomes = listOf(IncomeSource("i", "Salary", amount = 5000.0, accountId = "bank", receipts = listOf(Payment("r", ref, 5000.0, "bank"), Payment("old", "2026-12-21", 900.0)))),
            received = listOf(ReceivedMoney("g", ref, 300.0, accountId = "cash")),
            subscriptions = listOf(Subscription("s", "Mobile", 399.0, nextRenewal = ref, accountId = "bank")).map { Engine.renewSub(it, ref) },
        )
        assertEquals(10000 - 200 + 5000 - 399.0, st.bal("bank"), 0.0)
        assertEquals(699.45, st.bal("cash"), 0.0)
        assertEquals(15100.45, Accounts.inHand(st, ref), 0.0)
        assertEquals(15100.45 - 1000, NetWorth.netWorth(st, ref).total, 0.0)
    }

    @Test fun `a bill paid from an account takes its cost, a tick without a cost does not`() {
        val t = Task("t", "Rent", dueDate = ref, amount = 8000.0, accountId = "bank")
        assertEquals(2000.0, base().copy(tasks = listOf(Engine.completeTask(t, ref) { it.copy(cost = 8000.0) })).bal("bank"), 0.0)
        assertEquals(10000.0, base().copy(tasks = listOf(Engine.completeTask(t, ref))).bal("bank"), 0.0)
        val auto = Bills.processAutopay(base().copy(tasks = listOf(t.copy(autopay = true))), ref).state
        assertEquals(2000.0, auto.bal("bank"), 0.0)
    }

    @Test fun `spending on a card grows what you owe, paying its bill shrinks it`() {
        var st = base().copy(manualExpenses = listOf(exp("e", ref, 250.0, "card")))
        assertEquals(1250.0, st.bal("card"), 0.0)
        st = st.copy(transfers = listOf(Transfer("t", ref, 1250.0, "bank", "card")))
        assertEquals(0.0, st.bal("card"), 0.0)
        assertEquals(8750.0, st.bal("bank"), 0.0)
        assertEquals(1, Engine.expenses(st).size) // a transfer is not spending
    }

    @Test fun `a transfer moves both sides and not the total`() {
        val st = base().copy(transfers = listOf(Transfer("t", ref, 2000.0, "bank", "cash")))
        assertEquals(8000.0, st.bal("bank"), 0.0); assertEquals(2500.0, st.bal("cash"), 0.0)
        assertEquals(10500.0, Accounts.inHand(st, ref), 0.0)
        assertEquals("To cash", Accounts.entries(st, "bank").single().title)
    }

    @Test fun `editing and deleting an expense gives the money back`() {
        var st = base().copy(manualExpenses = listOf(exp("e", ref, 200.0, "bank")))
        st = st.copy(manualExpenses = listOf(st.manualExpenses[0].copy(amount = 50.0, accountId = "cash")))
        assertEquals(10000.0, st.bal("bank"), 0.0); assertEquals(450.0, st.bal("cash"), 0.0)
        assertEquals(500.0, st.copy(manualExpenses = emptyList()).bal("cash"), 0.0)
    }

    @Test fun `setting the balance counts what is already there`() {
        var st = base().copy(manualExpenses = listOf(exp("e", ref, 200.0, "bank")))
        st = st.copy(accounts = st.accounts.map { if (it.id == "bank") Accounts.withBalance(st, it, 9500.0, ref) else it })
        assertEquals(9500.0, st.bal("bank"), 0.0)
        // later the same day it moves on from there
        st = st.copy(manualExpenses = st.manualExpenses + exp("e2", ref, 100.0, "bank"))
        assertEquals(9400.0, st.bal("bank"), 0.0)
        // a forgotten expense from before that day is already in the figure
        st = st.copy(manualExpenses = st.manualExpenses + exp("e3", "2026-12-15", 70.0, "bank"))
        assertEquals(9400.0, st.bal("bank"), 0.0)
        assertTrue(Accounts.beforeBalance(st.accounts[0], "2026-12-15")); assertFalse(Accounts.beforeBalance(st.accounts[0], ref))
    }

    @Test fun `a balance as of an earlier day still loses what was spent since`() {
        val st = base().copy(manualExpenses = listOf(exp("e", "2026-12-21", 200.0, "bank")))
        assertEquals(6800.0, st.copy(accounts = listOf(Accounts.withBalance(st, st.accounts[0], 7000.0, "2026-12-19"))).bal("bank"), 0.0)
    }

    @Test fun `an expense dated ahead waits for its day`() {
        val st = base().copy(manualExpenses = listOf(exp("e", "2026-12-25", 200.0, "bank")))
        assertEquals(10000.0, st.bal("bank"), 0.0)
        assertEquals(9800.0, Accounts.balance(st, st.accounts[0], "2026-12-25"), 0.0)
    }

    @Test fun `new entries start with the account used last`() {
        assertNull(Accounts.defaultFrom(StateRules.emptyState())); assertNull(Accounts.defaultInto(StateRules.emptyState()))
        assertEquals("bank", Accounts.defaultFrom(base())); assertEquals("bank", Accounts.defaultInto(base()))
        val st = base().copy(manualExpenses = listOf(exp("a", ref, 1.0, null), exp("b", ref, 1.0, "card"), exp("c", ref, 1.0, "bank")), received = listOf(ReceivedMoney("g", ref, 1.0, accountId = "cash")))
        assertEquals("card", Accounts.defaultFrom(st)); assertEquals("cash", Accounts.defaultInto(st))
        // an archived account is not offered
        assertEquals("bank", Accounts.defaultFrom(st.copy(accounts = st.accounts.map { if (it.id == "card") it.copy(archived = true) else it })))
    }

    @Test fun `two devices adding expenses at once both count`() {
        fun j(s: State) = LiforaJson.encodeToJsonElement(s).jsonObject
        val b = base()
        val merged = StateMerge.merge(j(b), j(b.copy(manualExpenses = listOf(exp("p", ref, 100.0, "bank")))), j(b.copy(manualExpenses = listOf(exp("w", ref, 30.0, "bank")))))
        assertEquals(9870.0, LiforaJson.decodeFromJsonElement<State>(merged).bal("bank"), 0.0)
    }

    @Test fun `a balance typed in on the web on a later day is used as it is`() {
        val spent = base().copy(manualExpenses = listOf(exp("e", ref, 500.0, "bank")))
        val typed = Accounts.withBalance(spent, spent.accounts.first { it.id == "bank" }, 9500.0, ref)
        assertEquals(-500.0, typed.counted!!, 0.0)
        // the web app changes only these two and leaves counted behind
        val web = typed.copy(balance = 7000.0, asOf = "2026-12-28")
        val st = spent.copy(accounts = spent.accounts.map { if (it.id == "bank") web else it })
        assertEquals(7000.0, Accounts.balance(st, web, "2026-12-28"), 0.0)
    }
}
