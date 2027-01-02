package com.lifora.app.domain

import com.lifora.app.domain.ExportFixture.fixture
import com.lifora.app.model.Recurrence
import com.lifora.app.model.ManualExpense
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class ExportDataTest {
    @Before fun inMoney() { Edition.money = true }
    @After fun inLifora() { Edition.money = false }
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 16) } }
    @After fun restore() { Dates.clock = saved }

    private val REF = "2026-12-16"
    private fun by(list: List<Sheet>, name: String) = list.firstOrNull { it.name == name }
    private val list get() = ExportData.sheets(fixture(), null, REF)

    /** toMatchObject: every listed field must equal (numbers compared as numbers). */
    private fun match(row: Map<String, Any?>, vararg want: Pair<String, Any?>) {
        for ((k, v) in want) { val got = row[k]; assertEquals(k, if (v is Number) v.toDouble() else v, if (got is Number) got.toDouble() else got) }
    }

    // ---- describe('export sheets') ----
    @Test fun skipsEmptySheets() {
        assertTrue("Tasks" in list.map { it.name })
        assertEquals(emptyList<Sheet>(), ExportData.sheets(StateRules.emptyState(), null, REF))
        val st = fixture().copy(renewals = emptyList(), trades = emptyList())
        assertTrue("Renewals" !in ExportData.sheets(st, null, REF).map { it.name })
    }
    @Test fun shapesTasksAndBills() {
        val t = by(list, "Tasks")!!
        assertEquals(2, t.rows.size)
        match(t.rows[0], "title" to "Pay rent", "category" to "Food", "priority" to "High", "due" to "2026-12-20", "repeat" to "Monthly", "amount" to 9000, "tags" to "home")
        val b = by(list, "Bills")!!
        assertEquals(listOf("Pay rent", "Music"), b.rows.map { it["name"] })
        assertEquals("Yes", b.rows[0]["autopay"])
    }
    @Test fun listsEveryKindOfSpending() {
        val e = by(list, "Expenses")!!
        // task cost, subscription payment, 3 manual, group share
        assertEquals(6, e.rows.size)
        match(e.rows.first { it["source"] == "Group share" }, "amount" to 1000)
        assertEquals("money", e.columns.first { it.key == "amount" }.type)
    }
    @Test fun shapesTheOtherSheets() {
        val l = list
        assertEquals(2, by(l, "Income")!!.rows.size)
        match(by(l, "Subscriptions")!!.rows[0], "name" to "Music", "cycle" to "1 month")
        match(by(l, "Budgets")!!.rows[0], "limit" to 2000, "spent" to 9500, "left" to -7500, "warn" to 80)
        match(by(l, "Savings")!!.rows[0], "saved" to 2500, "target" to 10000)
        match(by(l, "Owed")!!.rows[0], "person" to "Asha", "balance" to 300)
        assertEquals(2, by(l, "Owed entries")!!.rows.size)
        match(by(l, "Groups")!!.rows[0], "group" to "Ooty", "paidBy" to "You", "kind" to "Expense")
        match(by(l, "Trading")!!.rows[0], "symbol" to "INFY", "pnl" to 190)
        match(by(l, "Assets")!!.rows[0], "make" to "Honda", "value" to 60000)
        match(by(l, "Renewals")!!.rows[0], "kind" to "Vehicle insurance", "asset" to "Activa", "status" to "Active")
        match(by(l, "Habits")!!.rows[0], "name" to "Walk", "done" to 2)
        match(by(l, "Goals")!!.rows[0], "name" to "Buy a bike", "pct" to 25)
        assertEquals(listOf("2026-11", "2026-12"), by(l, "Net worth")!!.rows.map { it["month"] })
    }
    @Test fun honoursTheDateRangeOnMoneySheetsOnly() {
        val r = ExportData.sheets(fixture(), Range("2026-12-01", "2026-12-31"), REF)
        assertTrue(by(r, "Expenses")!!.rows.all { (it["date"] as String).startsWith("2026-12") })
        assertEquals(5, by(r, "Expenses")!!.rows.size)
        assertEquals(1, by(r, "Income")!!.rows.size)
        assertEquals(2, by(r, "Tasks")!!.rows.size)
        val none = ExportData.sheets(fixture(), Range("2020-01-01", "2020-01-31"), REF)
        assertNull(by(none, "Expenses"))
        assertNotNull(by(none, "Tasks"))
    }
    @Test fun describesRepeats() {
        assertEquals("Every 2 weeks", ExportData.repeatText(Recurrence(2, "week", "schedule")))
        assertEquals("Weekdays", ExportData.repeatText(Recurrence(1, "day", "schedule", weekdays = listOf(1, 2, 3, 4, 5))))
        assertEquals("", ExportData.repeatText(null))
        assertEquals("Weekends", ExportData.repeatText(Recurrence(1, "day", "schedule", weekdays = listOf(0, 6))))
        assertEquals("Mon, Wed, Fri", ExportData.repeatText(Recurrence(1, "day", "schedule", weekdays = listOf(1, 3, 5))))
        assertEquals("Weekends", ExportData.repeatText(Recurrence(1, "day", "schedule", weekdays = listOf(1, 3)))) // the web calls any two days "Weekends"
        assertEquals("Yearly", ExportData.repeatText(Recurrence(1, "year", "schedule")))
    }
    @Test fun incomeAndReceivedSortNewestFirstAndTiesFollowV8() {
        val st = fixture().let { f -> f.copy(incomes = listOf(f.incomes[0].copy(receipts = listOf(
            com.lifora.app.model.Payment("a", "2026-12-01", 1.0), com.lifora.app.model.Payment("b", "2026-12-05", 2.0), com.lifora.app.model.Payment("c", "2026-12-01", 3.0), com.lifora.app.model.Payment("d", "2026-11-01", 4.0)))) ) }
        // V8 sorts [Dec1(a), Dec5(b), Dec1(c), Nov1(d)] with (a < b ? 1 : -1) as: b, c, a, d (equal dates swap)
        assertEquals(listOf(2.0, 3.0, 1.0, 4.0), by(ExportData.sheets(st, null, REF), "Income")!!.rows.map { it["amount"] })
    }

    // ---- describe('month report') ----
    @Test fun addsUp() {
        val r = ExportData.monthReport(fixture(), "2026-12", REF)
        // rent 9000 + music 119 + groceries 500 + taxi 1500 + hotel share 1000
        assertEquals(12119.0, r.spent, 0.0)
        assertEquals(50000.0, r.income, 0.0)
        assertEquals(r.spent, r.byCategory.sumOf { it.amount }, 0.01)
        assertEquals("Food", r.byCategory[0].name); assertEquals(9500.0, r.byCategory[0].amount, 0.0)
        assertEquals(9000.0, r.topExpenses[0].amount, 0.0)
        assertEquals("Food budget", r.budgets[0].name); assertEquals(9500.0, r.budgets[0].spent, 0.0)
        assertEquals(listOf("Pay rent", "Music"), r.billsPaid.map { it.name })
        assertEquals(listOf("Pay rent", "Music"), r.billsDue.map { it.name })
        assertEquals(83800.0, r.netWorth!!, 0.0)
    }
    @Test fun usesTheSavedSnapshotForPastMonths() {
        assertEquals(70000.0, ExportData.monthReport(fixture(), "2026-11", REF).netWorth!!, 0.0)
        assertNull(ExportData.monthReport(fixture(), "2026-10", REF).netWorth)
    }

    // ---- describe('backup reminder') ----
    @Test fun asksOnceAMonthWhenTheLastBackupIsOld() {
        var st = fixture().let { it.copy(settings = it.settings.copy(lastBackup = "2026-10-01")) }
        val n = Engine.generateNotifications(st, REF).filter { it.ref.kind == "backup" }
        assertEquals(1, n.size)
        assertEquals("backup:2026-12", n[0].key); assertEquals("Download a backup", n[0].title); assertEquals("It has been 76 days since your last backup.", n[0].body)
        st = st.copy(notifications = n)
        assertEquals(0, Engine.generateNotifications(st, REF).filter { it.ref.kind == "backup" }.size)
    }
    @Test fun usesTheNewestOfBackupAndExportHonoursNeverAndSkipsEmptyAccounts() {
        var st = fixture().let { it.copy(settings = it.settings.copy(lastBackup = "2026-10-01", lastExport = "2026-12-10")) }
        assertNull(Engine.backupDue(st, REF))
        st = st.copy(settings = st.settings.copy(lastExport = null, backupEvery = 0))
        assertNull(Engine.backupDue(st, REF))
        st = st.copy(settings = st.settings.copy(backupEvery = 14, lastBackup = null))
        assertNull(Engine.backupDue(st, REF)) // no backup date at all: no reminder
        st = st.copy(settings = st.settings.copy(lastBackup = "2026-10-01"))
        assertEquals(76, Engine.backupDue(st, REF))
        assertNull(Engine.backupDue(StateRules.emptyState(), REF))
    }

    // ---- describe('performance') ----
    @Test fun shapes5000ExpensesInUnder500Ms() {
        val extra = (0 until 5000).map { i -> ManualExpense("x$i", "2026-${((i % 12) + 1).toString().padStart(2, '0')}-${((i % 27) + 1).toString().padStart(2, '0')}", (i + 1).toDouble(), if (i % 2 != 0) "c1" else "c2", "n$i") }
        val st = fixture().let { it.copy(manualExpenses = it.manualExpenses + extra) }
        val t0 = System.nanoTime()
        val out = ExportData.sheets(st, null, REF)
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue(by(out, "Expenses")!!.rows.size > 5000)
        assertTrue("took $ms ms", ms < 500)
    }
}
