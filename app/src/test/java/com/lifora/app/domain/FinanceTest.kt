package com.lifora.app.domain

import com.lifora.app.model.Budget
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Payment
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class FinanceTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private fun bud(
        id: String = "b1", name: String = "Food", categoryId: String? = "food", amount: Double = 10000.0, period: String = "month",
        warnAt: Double? = null, rollover: Boolean? = null,
    ) = Budget(id = id, name = name, categoryId = categoryId, amount = amount, period = period, createdAt = "2026-01-01", warnAt = warnAt, rollover = rollover)

    private fun withSpend(budgets: List<Budget>, spend: List<Triple<String, Double, String?>>): State =
        StateRules.emptyState().copy(
            budgets = budgets,
            manualExpenses = spend.mapIndexed { k, (date, amount, cat) -> ManualExpense("e$k", date, amount, cat ?: "food") },
        )
    private fun sp(date: String, amount: Double, cat: String? = null) = Triple(date, amount, cat)

    // describe('budget warning level')
    @Test fun warnsAtACustomLevel() {
        val st = withSpend(listOf(bud(warnAt = 0.6)), listOf(sp("2026-12-02", 6000.0)))
        assertEquals("warn", Finance.budgetInfo(st, st.budgets[0], "2026-12-31").state)
        val st2 = withSpend(listOf(bud()), listOf(sp("2026-12-02", 6000.0)))
        assertEquals("ok", Finance.budgetInfo(st2, st2.budgets[0], "2026-12-31").state)
    }
    @Test fun keepsTheOld80KeyWhenWarnAtIsNotSetAndUsesTheLevelOtherwise() {
        val st = withSpend(listOf(bud()), listOf(sp("2026-12-02", 8500.0)))
        assertTrue(Engine.generateNotifications(st, "2026-12-02").map { it.key }.contains("bud:b1:2026-12-01:80"))
        val st2 = withSpend(listOf(bud(warnAt = 0.6)), listOf(sp("2026-12-02", 6500.0)))
        assertTrue(Engine.generateNotifications(st2, "2026-12-02").map { it.key }.contains("bud:b1:2026-12-01:60"))
    }

    // describe('pace alert')
    @Test fun paceNeverFiresBeforeDay6() {
        val st = withSpend(listOf(bud()), listOf(sp("2026-12-03", 2000.0)))
        assertFalse(Finance.paceOver(Finance.budgetInfo(st, st.budgets[0], "2026-12-05"), "2026-12-05"))
        assertEquals(0, Engine.generateNotifications(st, "2026-12-05").size)
    }
    @Test fun paceFiresOncePerPeriod() {
        val st = withSpend(listOf(bud()), listOf(sp("2026-12-05", 5000.0)))
        val first = Engine.generateNotifications(st, "2026-12-10")
        assertEquals(1, first.size)
        assertEquals("bud:b1:2026-12-01:pace", first[0].key)
        assertEquals("Food: spending too fast", first[0].title)
        assertEquals(0, Engine.generateNotifications(st.copy(notifications = first), "2026-12-11").size)
    }

    // describe('rollover')
    @Test fun carriesUnspentMoneyFromLastMonthOnlyCappedAtOneMonth() {
        val st = withSpend(listOf(bud(rollover = true)), listOf(sp("2026-11-10", 6000.0), sp("2026-10-10", 0.01)))
        val info = Finance.budgetInfo(st, st.budgets[0], "2026-12-10")
        assertEquals(4000.0, info.carried, 0.0)
        assertEquals(14000.0, info.limit, 0.0)
        val none = withSpend(listOf(bud(rollover = true)), emptyList())
        assertEquals(20000.0, Finance.budgetInfo(none, none.budgets[0], "2026-12-10").limit, 0.0)
    }
    @Test fun doesNotCarryOverspendingAndIgnoresNonMonthlyBudgets() {
        val over = withSpend(listOf(bud(rollover = true)), listOf(sp("2026-11-10", 12000.0)))
        assertEquals(10000.0, Finance.budgetInfo(over, over.budgets[0], "2026-12-10").limit, 0.0)
        val wk = withSpend(listOf(bud(rollover = true, period = "week")), emptyList())
        assertEquals(10000.0, Finance.budgetInfo(wk, wk.budgets[0], "2026-12-10").limit, 0.0)
    }

    // describe('suggestBudgets')
    @Test fun averagesTheLast3FullMonthsSkipsSmallOnesAndRoundsUpTo500() {
        val st = withSpend(emptyList(), listOf(
            sp("2026-09-01", 3000.0), sp("2026-10-05", 3000.0), sp("2026-11-05", 3300.0), sp("2026-12-05", 99999.0),
            sp("2026-09-06", 300.0, "fuel"), sp("2026-10-06", 300.0, "fuel"), sp("2026-11-06", 300.0, "fuel"),
            sp("2026-11-07", 100.0, "health"),
        ))
        val (rows, fullMonths) = Finance.suggestBudgets(st, "2026-12-15")
        assertEquals(3, fullMonths)
        assertEquals(listOf("food", "fuel"), rows.map { it.categoryId })
        assertEquals(3100.0, rows[0].avg, 0.001)
        assertEquals(3500.0, rows[0].suggested, 0.0)
        assertEquals(500.0, rows[1].suggested, 0.0)
    }
    @Test fun reportsNoFullMonthsForFreshData() {
        val st = withSpend(emptyList(), listOf(sp("2026-12-05", 3000.0)))
        assertEquals(BudgetSuggestions(emptyList(), 0), Finance.suggestBudgets(st, "2026-12-15"))
    }

    // describe('budgetHint')
    @Test fun prefersTheCategoryBudgetOverTheAllSpendingOne() {
        val st = withSpend(listOf(bud("all", "Everything", null, 50000.0), bud(amount = 1000.0)), listOf(sp("2026-12-02", 360.0)))
        val h = Finance.budgetHint(st, "food", 200.0, "2026-12-10")!!
        assertEquals("Food", h.name)
        assertEquals(640.0, h.left, 0.0)
        assertEquals(440.0, h.after, 0.0)
        assertFalse(h.over)
        assertEquals(22, h.daysLeft)
        assertTrue(Finance.budgetHint(st, "food", 900.0, "2026-12-10")!!.over)
        assertEquals("Everything", Finance.budgetHint(st, "fuel", 100.0, "2026-12-10")!!.name)
        assertNull(Finance.budgetHint(withSpend(emptyList(), emptyList()), "food", 1.0, "2026-12-10"))
    }

    // received.test.ts: 'received money (not income)'
    private fun receivedState() = StateRules.emptyState().copy(received = listOf(
        ReceivedMoney("r1", "2026-12-02", 5000.0, "gift", "Uncle", "Birthday", "2026-12-02"),
        ReceivedMoney("r2", "2026-12-10", 1999.0, "refund", "Amazon", createdAt = "2026-12-10"),
        ReceivedMoney("r3", "2026-11-20", 300.0, "cashback", createdAt = "2026-11-20"),
    ))
    @Test fun listsReceivedEntriesInARangeNewestFirst() {
        assertEquals(listOf("r2", "r1"), Finance.receivedIn(receivedState(), Range("2026-12-01", "2026-12-31")).map { it.id })
    }
    @Test fun receivedMoneyIsKeptOutOfIncome() {
        assertEquals(emptyList<IncomeReceipt>(), Finance.incomeIn(receivedState(), Range("2026-01-01", "2026-12-31")))
    }

    // extra helpers without a web test
    @Test fun incomeInListsReceiptsWithNameAndType() {
        val i = IncomeSource("i", "Salary", "salary", 100.0, receipts = listOf(Payment("p1", "2026-12-01", 100.0), Payment("p2", "2026-12-20", 100.0)), createdAt = "")
        val st = StateRules.emptyState().copy(incomes = listOf(i))
        assertEquals(listOf(IncomeReceipt("p2", "2026-12-20", 100.0, "Salary", "salary")), Finance.incomeIn(st, Range("2026-12-10", "2026-12-31")))
    }
    @Test fun monthsBackIsOldestFirst() {
        assertEquals(listOf(Range("2026-11-01", "2026-11-30"), Range("2026-12-01", "2026-12-31")), Finance.monthsBack(2, "2026-12-15"))
    }
}
