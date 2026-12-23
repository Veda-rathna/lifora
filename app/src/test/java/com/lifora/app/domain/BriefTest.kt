package com.lifora.app.domain

import com.lifora.app.model.Budget
import com.lifora.app.model.Habit
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.Recurrence
import com.lifora.app.model.Renewal
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** brief.test.ts and features.test.ts 'daily brief'. */
class BriefTest {
    private val saved = Dates.clock
    private val REF = "2026-12-14" // Monday
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 14) } }
    @After fun restore() { Dates.clock = saved }

    private var n = 0
    private fun task(title: String = "x", dueDate: String? = null, dueTime: String? = null, durationMin: Int? = null, amount: Double? = null,
                     autopay: Boolean? = null, recurrence: Recurrence? = null) =
        Task(id = "bt${n++}", title = title, dueDate = dueDate, dueTime = dueTime, durationMin = durationMin, amount = amount, autopay = autopay, recurrence = recurrence, createdAt = "2026-12-01")
    private fun income(receipts: List<Payment> = emptyList(), every: Int? = null, unit: String? = null, nextDate: String? = null) =
        IncomeSource("i${n++}", "Salary", "salary", 100000.0, every, unit, nextDate, active = true, receipts = receipts, createdAt = "2026-01-01")
    private fun spend(st: State, vararg rows: Triple<String, Double, String>): State =
        st.copy(manualExpenses = rows.mapIndexed { k, (date, amount, cat) -> ManualExpense("x$k", date, amount, cat) })
    private fun sp(date: String, amount: Double, cat: String = "food") = Triple(date, amount, cat)
    private val empty get() = StateRules.emptyState()
    private fun renewal(expires: String = "2026-12-19") = Renewal(id = "r", title = "Bike insurance", kind = "insurance", expires = expires, createdAt = "2026-01-01")
    private fun foodBudget() = Budget("b", "Food", "food", 10000.0, "month", createdAt = "2026-01-01")

    // describe('morning money')
    @Test fun showsMoneyLeftWhenThereIsIncome() {
        var st = empty.copy(incomes = listOf(income(listOf(Payment("p1", "2026-12-01", 100000.0)))))
        st = spend(st, sp("2026-12-05", 20000.0)).copy(tasks = listOf(task("Rent", dueDate = "2026-12-20", amount = 10000.0)))
        val b = Brief.dailyBrief(st, REF)
        assertEquals(100000.0, b.money.income, 0.0); assertEquals(20000.0, b.money.spent, 0.0); assertEquals(10000.0, b.money.billsLeft, 0.0)
        assertEquals(70000.0, b.money.left, 0.0); assertTrue(b.money.hasIncome)
        assertTrue(Regex("Money left this month: .*70,000").containsMatchIn(Brief.briefText(b, "morning")!!.body))
    }

    @Test fun usesSpentWordingWithoutIncome() {
        val st = spend(empty, sp("2026-12-05", 4500.0))
        val b = Brief.dailyBrief(st, REF)
        assertFalse(b.money.hasIncome)
        assertTrue(Regex("Spent this month: .*4,500").containsMatchIn(Brief.briefText(b, "morning")!!.body))
    }

    @Test fun countsASalaryNotYetReceivedAsExpected() {
        val st = empty.copy(incomes = listOf(income(every = 1, unit = "month", nextDate = "2026-12-28")))
        val b = Brief.dailyBrief(st, REF)
        assertEquals(100000.0, b.money.income, 0.0); assertEquals(100000.0, b.money.incomeExpected, 0.0)
    }

    @Test fun includesAutopayBillsAndStopsAtMonthEnd() {
        var st = empty.copy(tasks = listOf(
            task("EB bill", dueDate = "2026-12-20", amount = 1200.0, autopay = true),
            task("Next month", dueDate = "2027-01-02", amount = 5000.0),
        ))
        assertEquals(1200.0, Brief.dailyBrief(st, REF).money.billsLeft, 0.0)
        st = st.copy(tasks = listOf(st.tasks[0].copy(dueDate = "2026-12-31")) + st.tasks.drop(1))
        assertEquals(1200.0, Brief.dailyBrief(st, "2026-12-31").money.billsLeft, 0.0)
    }

    @Test fun givesAPerDayAmountFromTheAllSpendingBudget() {
        val st = empty.copy(budgets = listOf(Budget("b", "All", null, 16000.0, "month", createdAt = "2026-01-01")))
        assertEquals(1000.0, Brief.dailyBrief(st, "2026-12-16").money.perDay!!, 0.0)
    }

    @Test fun hidesMoneyWhenShowMoneyIsFalse() {
        val b = Brief.dailyBrief(spend(empty, sp("2026-12-05", 4500.0)), REF)
        assertFalse(Regex("month").containsMatchIn(Brief.briefText(b, "morning", 0, MoneyStyle.INR, false)!!.body))
    }

    // describe('morning lines')
    @Test fun keepsAtMost4LinesInPriorityOrder() {
        var st = empty.copy(tasks = listOf(
            task("Site visit", dueDate = REF, dueTime = "09:30", durationMin = 30),
            task("Call bank", dueDate = REF),
            task("EB bill", dueDate = "2026-12-16", amount = 1200.0),
        ))
        st = spend(st, sp("2026-12-05", 9200.0)).copy(budgets = listOf(foodBudget()), renewals = listOf(renewal()))
        val b = Brief.dailyBrief(st, REF)
        assertEquals("Food", b.budgets[0].name); assertEquals(92, b.budgets[0].pct); assertEquals("warn", b.budgets[0].state)
        assertEquals("Bike insurance", b.renewals[0].title); assertEquals(5, b.renewals[0].days)
        val lines = Brief.briefText(b, "morning")!!.body.split("\n")
        assertEquals(4, lines.size)
        assertTrue(lines[0].contains("scheduled"))
        assertTrue(lines[1].contains("due today"))
        assertTrue(lines[2].contains("Bills this week"))
        assertTrue(lines[3].contains("Spent this month"))
    }

    @Test fun listsBudgetsAndRenewalsWhenThereIsRoom() {
        val st = spend(empty, sp("2026-12-05", 9200.0)).copy(budgets = listOf(foodBudget()), renewals = listOf(renewal()))
        val body = Brief.briefText(Brief.dailyBrief(st, REF), "morning")!!.body
        assertTrue(body.contains("Food budget 92% used"))
        assertTrue(body.contains("Bike insurance expires in 5 days"))
    }

    // features.test.ts: describe('daily brief')
    @Test fun summarisesTheDayAndWhatIsLeft() {
        var st = empty.copy(
            tasks = listOf(
                task("Stand-up", dueDate = REF, dueTime = "09:30", durationMin = 30),
                task("Site visit", dueDate = REF, dueTime = "15:00", durationMin = 60),
                task("Call plumber", dueDate = REF),
                task("Old thing", dueDate = "2026-12-10"),
                task("EB bill", dueDate = "2026-12-16", amount = 1200.0, autopay = true, recurrence = Recurrence(1, "month", "schedule")),
            ),
            habits = listOf(Habit("h${n++}", "Reading", "#0ff", target = 1, createdAt = "2026-11-01")),
        )
        val b = Brief.dailyBrief(st, REF)
        assertEquals(listOf("09:30", "15:00"), b.timed.map { it.time })
        assertEquals("Old thing", b.overdue[0].title)
        assertEquals("EB bill", b.bills[0].label); assertTrue(b.bills[0].autopay)
        val m = Brief.briefText(b, "morning")!!
        assertTrue(Regex("2 scheduled: 9:30").containsMatchIn(m.body))
        assertTrue(m.body.contains("1 on autopay"))
        val e = Brief.briefText(b, "evening", 14 * 60)!!
        assertTrue(e.body.contains("Site visit"))
        assertFalse(e.body.contains("Stand-up"))
        assertTrue(e.body.contains("Reading"))
        st = st.copy(tasks = emptyList(), habits = emptyList())
        assertNull(Brief.briefText(Brief.dailyBrief(st, REF), "evening"))
    }

    @Test fun nothingPlannedAndNudgeWording() {
        assertEquals("Nothing planned. A good day to get ahead.", Brief.briefText(Brief.dailyBrief(empty, REF), "morning")!!.body)
        assertEquals("Home: nothing done yet. Add one small step?", Brief.nudgeText(Balance.NudgeArea("home", "Home", 0)))
        assertEquals("Home: nothing done in 1 day. Add one small step?", Brief.nudgeText(Balance.NudgeArea("home", "Home", 1)))
    }

    @Test fun billsMoneyIsWrittenWithIndianGroupingAndTheCurrencySymbol() {
        val st = empty.copy(tasks = listOf(task("Rent", dueDate = "2026-12-16", amount = 1234567.0)))
        val body = Brief.briefText(Brief.dailyBrief(st, REF), "morning")!!.body
        assertTrue(body, body.contains("Rent \u20B912,34,567 16 Dec"))
    }
}
