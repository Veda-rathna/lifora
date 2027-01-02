package com.lifora.app.data

import com.lifora.app.core.toJson
import com.lifora.app.domain.*
import com.lifora.app.domain.Edition
import com.lifora.app.model.Asset
import com.lifora.app.model.Budget
import com.lifora.app.model.Completion
import com.lifora.app.model.Foreign
import com.lifora.app.model.Goal
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Renewal
import com.lifora.app.model.Task
import com.lifora.app.shots.Harness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lifora shows nothing about money, and nothing a person wrote about it before is ever lost (domain/LifeOnly.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LifeOnlyTest {
    private val full = Sample.sampleState()
    private fun store(s: com.lifora.app.model.State = full): StateStore = Harness.store(s, phoneOnly = true)

    /** Every amount that is saved, by where it stands. */
    private fun money(s: com.lifora.app.model.State) = listOf(
        s.subscriptions, s.incomes, s.manualExpenses, s.received, s.budgets, s.savingsGoals, s.people, s.groups, s.trades, s.accounts, s.transfers, s.netWorthSnaps, s.rates, s.hiddenCosts,
        s.tasks.associate { it.id to listOf(it.amount, it.foreign, it.accountId, it.autopay) + it.history.filter { c -> c.cost != null }.map { c -> listOf(c.id, c.cost, c.foreign, c.accountId) } },
        s.assets.associate { it.id to listOf(it.purchasePrice, it.currentValue, it.valueAsOf, it.noDepreciation) },
        s.schedules.associate { it.id to it.records.filter { r -> r.cost != null }.map { r -> r.id to r.cost } },
        s.renewals.associate { it.id to listOf(it.cost) + it.history.filter { h -> h.cost != null }.map { h -> h.id to h.cost } },
        s.goals.associate { it.id to it.savingsGoalId },
    )

    @Test fun `what is shown has no money in it`() {
        val v = LifeOnly.without(full)
        assertEquals(0, LifeOnly.records(v))
        assertTrue(Engine.expenses(v).isEmpty())
        assertEquals(0.0, NetWorth.netWorth(v, Dates.today()).total, 0.0)
        assertTrue(Engine.allItems(v).none { it.amount != null })
        assertTrue(Engine.generateNotifications(v).none { it.ref.kind in setOf("subscription", "income", "budget") })
        assertEquals("nothing else is missing", listOf(full.tasks.size, full.assets.size, full.renewals.size, full.goals.size, full.habits.size), listOf(v.tasks.size, v.assets.size, v.renewals.size, v.goals.size, v.habits.size))
        assertEquals("a rough cost stays", full.bucket, v.bucket)
        assertEquals("what has no money is not touched", v, LifeOnly.without(v))
    }

    @Test fun `the store shows the one and keeps the other`() {
        val s = store()
        assertEquals(0, LifeOnly.records(s.seen.value)); assertEquals(0, LifeOnly.records(s.all.value))
        assertTrue(s.all.value.tasks.size >= s.seen.value.tasks.size)
        assertEquals(money(full), money(s.state.value))
        assertEquals("a backup holds everything", money(full), money(StateRules.normalize(com.lifora.app.ui.settings.BackupFile.read(com.lifora.app.ui.settings.BackupFile.write(s.rawJson())))))
    }

    @Test fun `saving everything as it is shown loses no amount`() {
        val s = store()
        val seen = s.all.value
        // as every form does: it saves the thing it was given, with something changed
        s.update { st ->
            st.copy(
                tasks = st.tasks.map { t -> seen.tasks.first { it.id == t.id }.copy(title = t.title + " x") }, assets = st.assets.map { a -> seen.assets.first { it.id == a.id }.copy(name = a.name + " x") },
                schedules = st.schedules.map { c -> seen.schedules.first { it.id == c.id }.copy(title = c.title + " x") }, renewals = st.renewals.map { r -> seen.renewals.first { it.id == r.id }.copy(title = r.title + " x") },
                goals = st.goals.map { g -> seen.goals.first { it.id == g.id }.copy(name = g.name + " x") },
            )
        }
        assertEquals(money(full), money(s.state.value))
        assertTrue(s.state.value.tasks.all { it.title.endsWith(" x") })
        assertEquals(0, LifeOnly.records(s.seen.value))
    }

    @Test fun `a bill that is ticked, renewed or deleted`() {
        val bill = Task("rent", "Pay rent", amount = 100.0, foreign = Foreign("USD", 1.2, 100.0, "INR"), dueDate = "2026-12-05", history = listOf(Completion("c", "2026-11-05", "2026-11-05", cost = 90.0)))
        val s = store(StateRules.emptyState().copy(tasks = listOf(bill), renewals = listOf(Renewal(id = "r", title = "Insurance", expires = "2026-12-20", cost = 500.0))))
        s.update { st -> st.copy(tasks = st.tasks.map { Engine.completeTask(s.seen.value.tasks[0], "2026-12-05") }, renewals = st.renewals.map { Renewals.renew(s.seen.value.renewals[0], "2026-12-18", null, "2027-12-20") }) }
        val t = s.state.value.tasks[0]
        assertEquals(100.0, t.amount!!, 0.0); assertEquals("USD", t.foreign!!.code)
        assertEquals(listOf(null, 90.0), t.history.map { it.cost })
        assertEquals(500.0, s.state.value.renewals[0].cost!!, 0.0); assertEquals("2027-12-20", s.state.value.renewals[0].expires)
        s.update { it.copy(tasks = emptyList()) }
        assertTrue("deleting still deletes", s.state.value.tasks.isEmpty())
    }

    @Test fun `taking a tick back keeps what was paid, until the tick is back`() {
        val t = Task("gate", "Fix gate", status = "done", categoryId = "home", history = listOf(Completion("c", "2026-11-05", "2026-11-06", cost = 350.0, accountId = "a")))
        val s = store(StateRules.emptyState().copy(tasks = listOf(t)))
        val full = s.state.value.tasks[0]
        s.update { it.copy(tasks = listOf(Engine.untick(full))) }
        s.state.value.manualExpenses.single().let { assertEquals(listOf<Any?>("task:gate:c", "2026-11-06", 350.0, "home", "Fix gate", "a"), listOf(it.id, it.date, it.amount, it.categoryId, it.note, it.accountId)) }
        s.update { it.copy(tasks = listOf(full)) }
        assertTrue("not counted twice", s.state.value.manualExpenses.isEmpty()); assertEquals(350.0, s.state.value.tasks[0].history[0].cost!!, 0.0)
    }

    @Test fun `an account that is deleted does not come back`() {
        val s = store(); val a = full.accounts[0].id
        s.update { st -> st.copy(tasks = st.tasks.mapIndexed { n, t -> if (n == 0) t.copy(accountId = a) else t }) }
        s.update { st -> st.copy(accounts = st.accounts.drop(1), tasks = st.tasks.map { if (it.accountId == a) it.copy(accountId = null) else it }) }
        assertNull(s.state.value.tasks[0].accountId)
    }

    @Test fun `whose records are only about money has no empty account`() {
        assertFalse(Guide.shouldShowGuide(StateRules.emptyState().copy(manualExpenses = full.manualExpenses)))
    }

    @Test fun `Social Link may tick a bill here, and not take back a tick that was paid`() {
        val arun = com.lifora.app.model.PersonRef("c_arun", "Arun")
        val link = com.lifora.app.model.TogetherLink("p", "f1", "f2")
        val now = java.time.Instant.parse("2027-01-01T12:00:00Z")
        val s = StateRules.emptyState().copy(together = listOf(link), tasks = listOf(Task("t", "Rent", amount = 50.0, people = listOf(arun)), Task("d", "Gate", status = "done", people = listOf(arun), history = listOf(Completion("c", "2027-01-01", "2027-01-01", cost = 9.0)))))
        val said = Together.build(s, link, emptyList(), 1, now, "2027-01-01")["tasks"].toString()
        assertTrue(said, "\"id\":\"t\",\"title\":\"Rent\",\"people\":[\"c_arun\"],\"done\":false,\"tick\":true" in said); assertTrue(said, "\"done\":true,\"tick\":false" in said)
    }

    @Test fun `a goal lets go of savings that are gone`() {
        val was = full.copy(goals = listOf(Goal("g", "Trip", "#fff", savingsGoalId = "none")))
        assertNull(LifeOnly.keep(was, was.copy(goals = listOf(Goal("g", "Trip 2", "#fff")))).goals[0].savingsGoalId)
    }

    @Test fun `what did not change is the same object, so nothing is drawn again`() {
        val plain = StateRules.emptyState().copy(tasks = listOf(Task("a", "A")), assets = listOf(Asset("b", "B")))
        assertSame(plain.tasks, LifeOnly.without(plain).tasks); assertSame(plain.assets, LifeOnly.without(plain).assets)
        assertSame(full.tasks, LifeOnly.keep(full, full.copy(habits = emptyList())).tasks)
    }

    @Test fun `only what the person wrote counts`() {
        assertEquals(0, LifeOnly.own(full))
        assertEquals(2, LifeOnly.own(full.copy(manualExpenses = full.manualExpenses + ManualExpense("mine", "2026-12-01", 5.0), budgets = full.budgets + Budget("mine2", "All", amount = 10.0))))
        assertEquals("the sample of Lifora brings none", 0, LifeOnly.records(Guide.sample(StateRules.emptyState())))
    }

    @Test fun `a file of Money is not taken for one of Lifora without a word`() {
        assertEquals("", LifeOnly.about(full.toJson()))
        assertTrue("only money" in LifeOnly.about(MoneyOnly.of(full).toJson()))
    }

    @Test fun `in the app Money nothing of this happens`() {
        Edition.money = true
        try { assertSame(full, LifeOnly.without(full)); val n = full.copy(goals = emptyList()); assertSame(n, LifeOnly.keep(full, n)) } finally { Edition.money = false }
    }

    @Test fun `what is typed is a task or a habit, never money`() {
        for (x in listOf("Petrol 500", "Pay rent 15k on 5th every month", "Salary 45,000", "Received 500 from Kumar", "Lent Ravi 2000")) {
            val p = Quick.parseEntry(x, "2026-12-18", full)
            assertTrue("$x: $p", p is Parsed.TaskItem && p.amount == null)
            if (x == "Petrol 500") assertFalse("$x is not an entry by its number alone", Quick.looksLikeEntry(x, MoneyStyle.of("INR")))
        }
        assertEquals("15k stays in the name", true, "15k" in (Quick.parseEntry("Pay rent 15k on 5th every month", "2026-12-18", full) as Parsed.TaskItem).title)
        assertNotNull((Quick.parseEntry("Pay rent 15k on 5th every month", "2026-12-18", full) as Parsed.TaskItem).recurrence)
    }

    @Test fun `the export has no amounts but the rough costs`() {
        val sheets = ExportData.sheets(LifeOnly.without(full))
        assertEquals(listOf("Bucket list"), sheets.filter { s -> s.columns.any { it.type == "money" } }.map { it.name })
        assertTrue(sheets.none { it.name in setOf("Bills", "Expenses", "Net worth", "Accounts") })
    }
}
