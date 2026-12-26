package com.lifora.app.domain

import com.lifora.app.model.Completion
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.Recurrence
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** features.test.ts: 'bills, report and goals'. */
class BillsTest {
    private val saved = Dates.clock
    private val REF = "2026-12-14"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(id: String = "t${n++}", title: String = "x", status: String = "active", dueDate: String? = null, amount: Double? = null,
                     autopay: Boolean? = null, recurrence: Recurrence? = null) =
        Task(id = id, title = title, status = status, dueDate = dueDate, amount = amount, autopay = autopay, recurrence = recurrence, createdAt = "2026-12-01")
    private fun sub(name: String = "Broadband", autopay: Boolean? = null, status: String = "active") =
        Subscription(id = "s${n++}", name = name, amount = 700.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = "2026-11-05", status = status, autopay = autopay, createdAt = "2026-01-01")
    private val monthly = Recurrence(1, "month", "schedule")

    @Test fun aBillThatComesOnceIsATaskAndKeepsWhatElseTheTaskHas() {
        val old = com.lifora.app.model.Task(id = "t", title = "Tax", dueDate = "2026-12-20", priority = "high", notes = "Receipt in the drawer", amount = 900.0)
        val s = com.lifora.app.model.Subscription(id = "x", name = " Property tax ", amount = 1200.0, nextRenewal = "2026-12-28", categoryId = "home", accountId = "bank", autopay = false, reminders = listOf(3))
        val out = Bills.once(old, s)
        assertEquals(old.copy(title = "Property tax", amount = 1200.0, dueDate = "2026-12-28", categoryId = "home", accountId = "bank", reminders = listOf(3), pushes = out.pushes), out)
        assertEquals("2026-12-20" to "2026-12-28", out.pushes!!.single().let { it.from to it.to })
        assertEquals(null, Bills.once(old, s.copy(nextRenewal = "")).dueDate)
        assertEquals("one time", Bills.bills(com.lifora.app.model.State(tasks = listOf(out))).single().cycle)
    }

    @Test fun recordsAutopayRenewalsAndBillsThatCameDue() {
        var st = StateRules.emptyState().copy(
            subscriptions = listOf(sub(autopay = true), sub("Manual")),
            tasks = listOf(task(title = "EB", amount = 1200.0, autopay = true, dueDate = "2026-12-05", recurrence = monthly)),
        )
        val r = Bills.processAutopay(st, REF)
        assertEquals(listOf("2026-11-05", "2026-12-05", "2026-12-05"), r.paid.map { it.date })
        st = r.state
        assertEquals("2027-01-05", st.subscriptions[0].nextRenewal)
        assertEquals(0, st.subscriptions[1].payments.size)
        assertEquals("2027-01-05", st.tasks[0].dueDate)
        assertEquals(1200.0, st.tasks[0].history[0].cost!!, 0.0)
        assertEquals("Autopay", st.tasks[0].history[0].notes)
        assertEquals(0, Bills.processAutopay(st, REF).paid.size)
        assertEquals(listOf("Manual", "Broadband", "EB"), Bills.bills(st).map { it.name })
    }

    @Test fun billsLabelsCyclesAndMonthlyAmounts() {
        val st = StateRules.emptyState().copy(
            subscriptions = listOf(sub(), sub("Old", status = "cancelled"), sub("Held", status = "paused")),
            tasks = listOf(task(title = "Once", amount = 100.0, dueDate = "2026-12-20"), task(title = "No amount"), task(title = "Rent", amount = 3043.75, recurrence = Recurrence(1, "month"))),
        )
        val b = Bills.bills(st)
        assertEquals(listOf("Once", "Broadband", "Held", "Rent").sorted(), b.map { it.name }.sorted()) // cancelled and amount-less ones are left out
        val once = b.first { it.name == "Once" }
        assertEquals("one time", once.cycle); assertEquals(0.0, once.monthly, 0.0)
        assertEquals("every 1 month", b.first { it.name == "Broadband" }.cycle)
        assertEquals(0.0, b.first { it.name == "Held" }.monthly, 0.0)
        assertEquals(3043.75, b.first { it.name == "Rent" }.monthly, 1e-9)
        assertEquals(null, b.first { it.name == "Rent" }.next)
        assertEquals("Rent", b.last().name) // no date sorts last
    }

    @Test fun buildsAMonthlyReportWithCategoryChanges() {
        val st = StateRules.emptyState().copy(
            manualExpenses = listOf(
                ManualExpense("a", "2026-12-02", 500.0, "food"),
                ManualExpense("b", "2026-12-03", 300.0, "transport"),
                ManualExpense("c", "2026-11-10", 200.0, "food"),
            ),
            incomes = listOf(IncomeSource(id = "i", name = "Salary", type = "salary", amount = 1000.0, active = true, receipts = listOf(Payment("r", "2026-12-01", 1000.0)), createdAt = REF)),
        )
        val r = Bills.monthReport(st, "2026-12")
        assertEquals(1000.0, r.income, 0.0); assertEquals(800.0, r.spent, 0.0); assertEquals(200.0, r.saved, 0.0); assertEquals(200.0, r.prevSpent, 0.0)
        assertEquals("food", r.byCat[0].id); assertEquals(500.0, r.byCat[0].amount, 0.0); assertEquals(200.0, r.byCat[0].prev, 0.0)
        assertEquals(31, r.daily.size)
        assertEquals(500.0, r.daily[1], 0.0)
        assertEquals(800.0, r.bySource["manual"]!!, 0.0)
        assertEquals(0.2, r.rate, 1e-12)
        assertEquals(2, r.top.size)
    }

    @Test fun reportMonthsListsMonthsWithDataNewestFirst() {
        val st = StateRules.emptyState().copy(
            manualExpenses = listOf(ManualExpense("a", "2026-10-02", 5.0), ManualExpense("b", "2027-02-02", 5.0)),
            incomes = listOf(IncomeSource(id = "i", name = "S", amount = 1.0, receipts = listOf(Payment("r", "2026-08-01", 1.0)))),
        )
        assertEquals(listOf("2026-12", "2026-10", "2026-08"), Bills.reportMonths(st, REF))
    }

    @Test fun worksOutWhatAGoalNeedsPerMonth() {
        val g = SavingsGoal("g", "Bike", 60000.0, "2027-06-14", "#0ff", listOf(Payment("d", "2026-12-01", 12000.0)), createdAt = REF)
        val i = Bills.goalInfo(g, REF)
        assertEquals(12000.0, i.saved, 0.0); assertEquals(48000.0, i.left, 0.0)
        assertEquals(8000.0, i.perMonth!!, 0.0)
        assertFalse(i.late); assertNull(i.eta) // too new to judge pace
        val old = g.copy(deposits = listOf(Payment("d", "2026-10-01", 3000.0)))
        assertTrue(Bills.goalInfo(old, REF).late)
    }

    @Test fun completedGoalHasNoPerMonthAndIsDone() {
        val g = SavingsGoal("g", "Bike", 100.0, "2027-06-14", "#0ff", listOf(Payment("d", "2026-10-01", 100.0)), createdAt = REF)
        val i = Bills.goalInfo(g, REF)
        assertTrue(i.done); assertNull(i.perMonth); assertEquals(REF, i.eta); assertEquals(1.0, i.pct, 0.0)
    }
}
