package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Amounts in other currencies. */
class ForeignsTest {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val ref = "2026-12-22"
    private fun table(day: String, inr: Double = 85.0) = RateTable(day, mapOf("USD" to 1.0, "INR" to inr, "EUR" to 0.9, "THB" to 34.0, "JPY" to 150.0))
    private val now = table(ref)
    private fun usd(n: Double, value: Double, about: Boolean? = null, into: String = "INR", own: Boolean? = null) = Foreign("USD", n, value, into, about, own)
    private fun spent(id: String, date: String, n: Double, f: Foreign? = null, acc: String? = null) = ManualExpense(id, date, n, "food", null, acc, foreign = f)
    private fun acct(id: String, bal: Double, code: String? = null, owe: Boolean = false) = Account(id, id, if (owe) "card" else "bank", bal, "2026-12-20", owe, createdAt = "2026-01-01", currency = code)
    private fun base() = StateRules.emptyState()
    private fun State.settle(of: (String) -> RateTable? = { if (it == ref) now else null }) = Foreigns.settle(this, ref, now, of)
    private fun State.bal(id: String) = Accounts.balance(this, accounts.first { it.id == id }, ref)

    @Test fun `a rate goes both ways and keeps the decimals of the currency`() {
        assertEquals(1700.0, Foreigns.turn(20.0, now.rate("USD", "INR")!!, "INR"), 0.0)
        assertEquals(94.44, Foreigns.turn(1.0, now.rate("EUR", "INR")!!, "INR"), 0.0)
        assertEquals("no part of a yen", 176.0, Foreigns.turn(100.0, now.rate("INR", "JPY")!!, "JPY"), 0.0)
        assertNull(now.rate("USD", "KPW"))
    }

    @Test fun `somebody with one currency never needs a rate`() {
        val st = base().copy(manualExpenses = listOf(spent("e", ref, 50.0)), accounts = listOf(acct("a", 10.0)))
        assertTrue(Foreigns.none(st)); assertEquals(st, st.settle())
    }

    @Test fun `a payment without its rate gets the one of its day and an old one is never touched`() {
        val st = base().copy(manualExpenses = listOf(spent("late", "2026-12-10", 1700.0, usd(20.0, 1700.0, about = true)), spent("fixed", "2026-12-10", 1600.0, usd(20.0, 1600.0)), spent("bank", "2026-12-10", 1750.0, usd(20.0, 1750.0, own = true))))
        assertEquals(setOf("2026-12-10"), Foreigns.days(st, ref))
        assertEquals("its day is not known yet", st, st.settle())
        val s = st.settle { table(it, 80.0) }
        assertEquals(listOf(1600.0, 1600.0, 1750.0), s.manualExpenses.map { it.amount })
        assertEquals(usd(20.0, 1600.0), s.manualExpenses[0].foreign)
        assertTrue(Foreigns.days(s, ref).isEmpty()); assertSame(s.manualExpenses[2], s.settle { table(it, 80.0) }.manualExpenses[2])
    }

    @Test fun `an older Lifora changed the amount so what was typed there counts`() {
        val st = base().copy(manualExpenses = listOf(spent("e", ref, 999.0, usd(20.0, 1700.0, about = true))))
        assertNull(Foreigns.text(st.manualExpenses[0].foreign, 999.0)); assertTrue(Foreigns.days(st, ref).isEmpty())
        assertEquals(999.0, st.settle().manualExpenses[0].amount, 0.0)
    }

    @Test fun `a subscription follows the rate and each payment keeps that of its day`() {
        val sub = Subscription("s", "Cloud", 800.0, nextRenewal = ref, autopay = true, foreign = usd(10.0, 800.0))
        val st = base().copy(subscriptions = listOf(sub)).settle()
        assertEquals(850.0, st.subscriptions[0].amount, 0.0); assertEquals(listOf(Rate("USD", "INR", 85.0, ref)), st.rates)
        assertEquals("a tiny change is not written", st, Foreigns.settle(st, ref, now.copy(per = now.per + ("INR" to 85.2))) { null }.copy(rates = st.rates))
        val paid = Bills.processAutopay(st, ref).state
        assertEquals(true, paid.subscriptions[0].payments[0].foreign!!.about)
        val done = paid.settle { table(it, 84.0) }
        assertEquals(840.0, done.subscriptions[0].payments[0].amount, 0.0); assertEquals(840.0, Engine.expenses(done)[0].amount, 0.0)
        assertEquals("\$10", Foreigns.text(Engine.expenses(done)[0].foreign, 840.0))
    }

    @Test fun `repeating expenses incomes and bills pass it on`() {
        val s = Subscription("r", "Rent", 850.0, nextRenewal = ref, kind = SubKind.EXPENSE, foreign = usd(10.0, 850.0))
        assertEquals(usd(10.0, 850.0, true), Bills.pay(base().copy(subscriptions = listOf(s)), "r", ref).manualExpenses[0].foreign)
        val i = IncomeSource("i", "Client", amount = 850.0, every = 1, unit = "month", nextDate = ref, foreign = usd(10.0, 850.0))
        assertEquals(usd(10.0, 850.0, true), Finance.receiveIncome(i, ref).receipts[0].foreign)
        assertNull("another amount came", Finance.receiveIncome(i, ref, 900.0).receipts[0].foreign)
        val t = Bills.once(Task("t", "x"), s)
        assertEquals(s.foreign, t.foreign)
        assertEquals(usd(10.0, 850.0, true), Engine.completeTask(t, ref) { it.copy(cost = 850.0) }.history[0].foreign)
    }

    @Test fun `an ended one is left as it was`() {
        val st = base().copy(subscriptions = listOf(Subscription("s", "Old", 500.0, nextRenewal = ref, status = SubStatus.CANCELLED, foreign = usd(10.0, 500.0))))
        assertEquals(st, st.settle())
    }

    @Test fun `an account in dollars moves by dollars and counts in rupees`() {
        val st = base().copy(accounts = listOf(acct("usd", 100.0, "USD"), acct("bank", 1000.0)), manualExpenses = listOf(spent("e", ref, 1600.0, usd(20.0, 1600.0), "usd"), spent("f", ref, 1600.0, usd(20.0, 1600.0), "bank")),
            subscriptions = listOf(Subscription("s", "x", 850.0, nextRenewal = ref, foreign = usd(10.0, 850.0), accountId = "usd")).map { Engine.renewSub(it, ref) }).settle()
        assertEquals(70.0, st.bal("usd"), 0.0); assertEquals(-600.0, st.bal("bank"), 0.0)
        assertEquals(70 * 85.0 - 600, Accounts.inHand(st, ref), 0.0); assertEquals(70 * 85.0 - 600, NetWorth.netWorth(st, ref).total, 0.0)
        assertEquals("bank", Accounts.defaultFrom(st)); assertEquals("usd", Accounts.defaultFrom(st, "USD"))
    }

    @Test fun `without a rate an account waits instead of counting wrongly`() {
        val st = base().copy(accounts = listOf(acct("usd", 100.0, "USD"), acct("bank", 1000.0)))
        assertNull(Accounts.worth(st, st.accounts[0], emptyMap())); assertEquals(1000.0, NetWorth.netWorth(st, ref).total, 0.0)
    }

    @Test fun `a transfer between two currencies has two amounts`() {
        val t = Transfer("t", ref, 100.0, "usd", "bank", arrived = Arrived(8400.0, 100.0))
        val st = base().copy(accounts = listOf(acct("usd", 300.0, "USD"), acct("bank", 0.0)), transfers = listOf(t)).settle()
        assertEquals(200.0, st.bal("usd"), 0.0); assertEquals(8400.0, st.bal("bank"), 0.0)
        assertEquals("changed by an older Lifora: the rate", 17000.0, st.copy(transfers = listOf(t.copy(amount = 200.0))).bal("bank"), 0.0)
        assertEquals(17000.0 + 0, Accounts.arrived(st, t.copy(amount = 200.0)), 0.0)
    }

    @Test fun `the parts of a group expense always add up`() {
        val parts = Foreigns.split(mapOf("me" to 10.0, "a" to 10.0, "b" to 10.0), 100.0, "INR")
        assertEquals(100.0, parts.values.sum(), 1e-9); assertEquals(33.33, parts.getValue("b"), 0.0)
        val x = GroupExpense("x", "2026-12-10", "Dinner", 1000.0, "me", shares = mapOf("me" to 750.0, "a" to 250.0), foreign = Foreign("THB", 400.0, 1000.0, "INR", about = true), parts = mapOf("me" to 300.0, "a" to 100.0))
        val g = ExpenseGroup("g", "Trip", listOf(GroupMember("me", "You"), GroupMember("a", "A")), listOf(x))
        val done = base().copy(groups = listOf(g)).settle { table(it, 68.0) }.groups[0].expenses[0]
        assertEquals(800.0, done.amount, 0.0); assertEquals(mapOf("me" to 600.0, "a" to 200.0), done.shares); assertEquals(x.parts, done.parts)
        assertEquals(200.0, Ledger.groupBalances(g.copy(expenses = listOf(done))).getValue("me"), 0.0)
    }

    private fun full() = base().copy(
        accounts = listOf(acct("bank", 8500.0), acct("usd", 100.0, "USD"), acct("eur", 10.0, "EUR")),
        manualExpenses = listOf(spent("plain", ref, 850.0, null, "bank"), spent("dollar", ref, 1600.0, usd(20.0, 1600.0), "usd"), spent("euro", ref, 900.0, Foreign("EUR", 10.0, 900.0, "INR")), spent("card", ref, 1600.0, usd(20.0, 1600.0), "bank")),
        budgets = listOf(Budget("b", "Food", amount = 8500.0)), savingsGoals = listOf(SavingsGoal("g", "Car", 85000.0, color = "#fff", deposits = listOf(Payment("p", ref, 850.0)))),
        people = listOf(MoneyPerson("p", "A", entries = listOf(PersonEntry("e", ref, PersonEntryKind.LENT, 170.0)))),
        subscriptions = listOf(Subscription("s", "Mobile", 425.0, nextRenewal = ref)),
        notifications = listOf(AppNotification("n", "k", ItemRef("subscription", "s"), "Mobile", "425 due on 2026-12-22", ref)),
    )

    @Test fun `another main currency converts everything and keeps what was paid`() {
        val st = Foreigns.convert(full(), "USD", now.rate("INR", "USD")!!).let { Foreigns.settle(it, ref, now) { d -> now.takeIf { d == ref } } }
        assertEquals("USD", st.settings.currency)
        val e = st.manualExpenses.associateBy { it.id }
        assertEquals(10.0, e.getValue("plain").amount, 0.0); assertEquals(Foreign("INR", 850.0, 10.0, "USD"), e.getValue("plain").foreign)
        assertEquals("what was paid in dollars is that very amount", 20.0, e.getValue("dollar").amount, 0.0); assertNull(e.getValue("dollar").foreign)
        assertEquals(Foreign("EUR", 10.0, 10.59, "USD"), e.getValue("euro").foreign)
        assertEquals(listOf("INR", null, "EUR"), st.accounts.map { it.currency })
        val was = full().copy(rates = listOf(Rate("USD", "INR", 85.0, ref), Rate("EUR", "INR", 94.44, ref)))
        for (a in listOf("bank", "usd", "eur")) assertEquals("no account changes its balance", was.bal(a), st.bal(a), 0.0)
        assertEquals(100.0, st.budgets[0].amount, 0.0); assertEquals(1000.0, st.savingsGoals[0].target, 0.0); assertEquals(10.0, st.savingsGoals[0].deposits[0].amount, 0.0); assertEquals(2.0, st.people[0].entries[0].amount, 0.0)
        assertEquals("a bill in rupees stays one", Foreign("INR", 425.0, 5.0, "USD"), st.subscriptions[0].foreign)
        assertEquals("5 due on 2026-12-22", st.notifications[0].body)
    }

    @Test fun `there and back again nothing is lost`() {
        val there = Foreigns.convert(full(), "USD", now.rate("INR", "USD")!!)
        val back = Foreigns.convert(there, "INR", 85.0)
        assertEquals(listOf(850.0, 1700.0, 900.15, 1600.0), back.manualExpenses.map { it.amount })
        assertEquals(full().accounts, back.accounts); assertEquals(425.0, back.subscriptions[0].amount, 0.0); assertNull(back.subscriptions[0].foreign)
    }

    @Test fun `keeping the numbers still puts right what was paid in another currency`() {
        val st = full().let { it.copy(settings = it.settings.copy(currency = "EUR")) }.settle()
        val e = st.manualExpenses.associateBy { it.id }
        assertEquals(850.0, e.getValue("plain").amount, 0.0); assertEquals(18.0, e.getValue("dollar").amount, 0.0); assertEquals(10.0, e.getValue("euro").amount, 0.0); assertNull(e.getValue("euro").foreign)
    }

    @Test fun `saving loading and merging with another device keep it`() {
        val st = full().settle(); assertEquals(st, st.toJson().toState())
        val mine = st.copy(manualExpenses = st.manualExpenses + spent("new", ref, 85.0, usd(1.0, 85.0)))
        val theirs = st.copy(manualExpenses = st.manualExpenses.map { if (it.id == "dollar") it.copy(note = "Lunch") else it })
        val both = StateMerge.copies(st.toJson(), mine.toJson(), theirs.toJson()).toState()
        assertEquals("Lunch", both.manualExpenses.first { it.id == "dollar" }.note); assertEquals(usd(20.0, 1600.0), both.manualExpenses.first { it.id == "dollar" }.foreign)
        assertEquals(usd(1.0, 85.0), both.manualExpenses.first { it.id == "new" }.foreign)
    }

    @Test fun `the file for Excel gets a column only when there is something to say`() {
        fun columns(s: State) = com.lifora.app.inMoney { ExportData.sheets(s) }.first { it.name == "Expenses" }.columns.map { it.key }
        assertTrue("paid" in columns(full())); assertFalse("paid" in columns(full().copy(manualExpenses = listOf(spent("e", ref, 5.0)))))
    }
}
