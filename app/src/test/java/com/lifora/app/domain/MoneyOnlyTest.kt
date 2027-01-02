package com.lifora.app.domain

import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.Completion
import com.lifora.app.model.NetWorthSnap
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The app Money takes the money out of a backup of Lifora: nothing of it may be lost or counted twice. */
class MoneyOnlyTest {
    @Before fun on() { Edition.money = true }
    @After fun off() { Edition.money = false }

    private fun all(s: State) = Engine.expenses(s).map { Triple(it.date, it.amount, it.categoryId) }.sortedBy { it.toString() }

    private val sample: State get() = Sample.sampleState().let { s ->
        val cost = { id: String -> Completion(id, "2026-12-01", "2026-12-02", cost = 120.5, accountId = s.accounts.first().id) }
        s.copy(tasks = s.tasks + listOf(
            Task("repair", "Repair the tap", categoryId = s.categories.first().id, history = listOf(cost("c1"))),
            Task("secret", "A surprise", amount = 900.0, hidden = true, history = listOf(cost("c2"))),
        ))
    }

    @Test fun everyCoinThatWasSpentIsStillThere() {
        val was = sample; val now = MoneyOnly.of(was)
        assertTrue("the sample has costs of tasks and services", Engine.expenses(was).any { it.source == "task" } && Engine.expenses(was).any { it.source == "service" })
        assertEquals(all(was), all(now))
        assertEquals("every balance", was.accounts.map { Accounts.balance(was, it) }, now.accounts.map { Accounts.balance(now, it) })
        assertEquals("every budget", was.budgets.map { Finance.budgetInfo(was, it, Dates.today()).spent }, now.budgets.map { Finance.budgetInfo(now, it, Dates.today()).spent })
        assertEquals("every bill that is not hidden", Bills.bills(Hidden.without(was)).map { it.id }, Bills.bills(now).map { it.id })
        assertEquals(Finance.incomeIn(was, Range("0000-01-01", "9999-12-31")).sumOf { it.amount }, Finance.incomeIn(now, Range("0000-01-01", "9999-12-31")).sumOf { it.amount }, 0.0)
        assertEquals(listOf(was.people, was.groups, was.trades, was.savingsGoals, was.transfers), listOf(now.people, now.groups, now.trades, now.savingsGoals, now.transfers))
    }

    @Test fun netWorthHasNoFallFromTheThingsLeftBehind() {
        val month = NetWorthSnap("2026-01", "2026-02-01", total = 900.0, assets = 1000.0, liabilities = 100.0, parts = mapOf("accounts" to 300.0, "assets" to 700.0, "loans" to 100.0))
        val was = sample.let { it.copy(netWorthSnaps = it.netWorthSnaps + month) }; val now = MoneyOnly.of(was)
        assertEquals(listOf(200.0, 300.0, 100.0), now.netWorthSnaps.last().let { listOf(it.total, it.assets, it.liabilities) })
        val line = NetWorth.monthlySeries(now, Dates.today())
        assertTrue("no month falls by half: $line", line.zipWithNext().filter { it.first.month != "2026-01" && it.second.month != "2026-01" }.all { (a, b) -> b.total > a.total / 2 })
    }

    @Test fun nothingElseComesAlong() {
        val now = MoneyOnly.of(sample)
        assertFalse(MoneyOnly.hasLife(now))
        val text = now.toJson().toString()
        assertFalse("the name of a hidden task", "A surprise" in text)
        for (h in sample.habits) assertFalse(h.name, now.habits.any { it.id == h.id })
        assertEquals("taken once more it stays the same", now, MoneyOnly.of(now))
    }

    @Test fun aFileOfMoneyIsTakenAsItIs() {
        val mine = MoneyOnly.of(sample).toJson()
        assertEquals(mine to "", MoneyOnly.read(mine))
        val (data, left) = MoneyOnly.read(sample.toJson())
        assertEquals(all(sample), all(data.toState()))
        assertTrue(left, "Lifora" in left && "Hidden bills" in left)
    }

    @Test fun liforaTakesEveryFileAsItIs() {
        Edition.money = false
        val file = sample.toJson()
        assertEquals(file to "", MoneyOnly.read(file))
    }

    @Test fun theSampleCanBeRemoved() {
        val s = Guide.sample(StateRules.emptyState())
        assertFalse(MoneyOnly.hasLife(s))
        assertEquals(emptyList<Any>(), Engine.expenses(Sample.remove(s)))
    }

    @Test fun whatIsTypedIsAboutMoney() {
        for ((typed, kind) in listOf("Petrol 500" to "expense", "Pay rent 15k on 5th every month" to "bill", "Call the plumber tomorrow 4pm" to "expense", "Gym 6am daily" to "expense"))
            assertEquals(typed, kind, Quick.parseEntry(typed, "2026-12-26", StateRules.emptyState()).kind)
    }

    @Test fun moneyIsAlwaysUsed() {
        val s = StateRules.emptyState().settings.copy(unused = listOf("money", "budgets"))
        assertTrue(Uses.used(s, Use.MONEY) && Uses.used(s, Use.INCOME)); assertFalse(Uses.used(s, Use.BUDGETS))
        assertEquals("Goals", Use.SAVINGS.label)
    }
}
