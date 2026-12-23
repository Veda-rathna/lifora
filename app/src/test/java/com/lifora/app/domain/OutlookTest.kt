package com.lifora.app.domain

import com.lifora.app.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlookTest {
    private val ref = "2026-12-23"
    private val rent = Subscription("s1", "Rent", 100.0, nextRenewal = "2026-12-20", anchorDay = 20)
    private val year = Subscription("s2", "Cloud", 1200.0, cycleUnit = "year", nextRenewal = "2027-04-23")

    @Test fun `a late bill counts once, for today, and goes on from its own day`() {
        val st = State(subscriptions = listOf(rent))
        assertEquals(listOf("2026-12-23", "2027-01-20", "2027-02-20"), Outlook.billsUntil(st, "2027-03-01", ref).map { it.date })
    }

    @Test fun `bills by month hold subscriptions and tasks with an amount, not what is cancelled or done`() {
        val tax = Task("t1", "Tax", dueDate = "2027-01-05", amount = 50.0)
        val st = State(
            subscriptions = listOf(rent, year, rent.copy(id = "s3", status = SubStatus.CANCELLED), rent.copy(id = "s4", status = SubStatus.PAUSED)),
            tasks = listOf(tax, tax.copy(id = "t2", status = TaskStatus.DONE), Task("t3", "Milk", dueDate = "2026-12-24", amount = 10.0, recurrence = Recurrence(1, "week"))),
        )
        val m = Outlook.billMonths(st, 5, ref)
        assertEquals(listOf("2026-12", "2027-01", "2027-02", "2027-03", "2027-04"), m.map { it.month })
        // Milk on 24 and 31 Dec; four Thursdays in January, February and March, five in April
        assertEquals(listOf(120.0, 190.0, 140.0, 140.0, 1350.0), m.map { it.amount })
    }

    @Test fun `renewals repeat by their own rule and leave out what is not renewed`() {
        val puc = Renewal("r1", "PUC", expires = "2027-01-10", cost = 80.0, every = 6, unit = "month")
        val st = State(renewals = listOf(puc, puc.copy(id = "r2", title = "Old", notRenewing = true), Renewal("r3", "Once", expires = "2027-02-01", cost = 5.0)))
        assertEquals(listOf("PUC" to "2027-01-10", "Once" to "2027-02-01", "PUC" to "2027-07-10"), Outlook.renewalsUntil(st, "2027-12-01", ref).map { it.label to it.date })
        assertEquals(85.0 + 80.0, Outlook.renewalMonths(st, 12, ref).sumOf { it.amount }, 0.0)
    }

    @Test fun `savings add up month by month, money taken out too`() {
        val g = SavingsGoal("g", "Trip", 1000.0, color = "#fff", deposits = listOf(Payment("a", "2025-05-01", 100.0), Payment("b", "2026-11-02", 50.0), Payment("c", "2026-12-02", -30.0)))
        assertEquals(listOf(100.0, 150.0, 120.0), Outlook.savedMonths(State(savingsGoals = listOf(g)), 3, ref).map { it.amount })
    }

    @Test fun `spending without a budget is what no running budget watches`() {
        val st = State(
            categories = listOf(Category("food", "Food", "#fff"), Category("fuel", "Fuel", "#fff")),
            manualExpenses = listOf(ManualExpense("1", "2026-12-02", 40.0, "food"), ManualExpense("2", "2026-12-03", 60.0, "fuel"), ManualExpense("3", "2026-12-04", 5.0), ManualExpense("4", "2026-11-04", 500.0, "fuel")),
            budgets = listOf(Budget("b", "Food", "food", 100.0)),
        )
        assertEquals(listOf("Fuel" to 60.0, "No category" to 5.0), Outlook.unbudgeted(st, ref).map { it.name to it.amount })
        assertTrue(Outlook.unbudgeted(st.copy(budgets = st.budgets + Budget("all", "All", null, 900.0)), ref).isEmpty())
        // a budget that has ended watches nothing
        val old = Budget("o", "Fuel in May", "fuel", 10.0, "custom", "2026-05-01", "2026-05-31")
        assertEquals("Fuel", Outlook.unbudgeted(st.copy(budgets = st.budgets + old), ref).first().name)
    }

    @Test fun `services come most urgent first`() {
        val car = Asset("a", "Car")
        fun plan(id: String, base: String) = Schedule(id, "a", id, timeEvery = 6, timeUnit = "month", baselineDate = base)
        val st = State(assets = listOf(car), schedules = listOf(plan("later", "2026-12-01"), plan("late", "2026-05-01"), plan("soon", "2026-06-26"), plan("lost", "2026-05-01").copy(assetId = "gone")))
        assertEquals(listOf("late", "soon", "later"), Outlook.services(st, ref).map { it.schedule.id })
    }

    @Test fun `the latest activity shows a transfer once and leaves archived accounts out`() {
        val acc = { id: String -> Account(id, id, "bank", 0.0, asOf = "2026-01-01") }
        val st = State(
            accounts = listOf(acc("bank"), acc("cash"), acc("old").copy(archived = true)), transfers = listOf(Transfer("t", "2026-12-02", 100.0, "bank", "cash"), Transfer("u", "2026-12-04", 7.0, "old", "cash")),
            manualExpenses = listOf(ManualExpense("1", "2026-12-03", 40.0, accountId = "cash"), ManualExpense("2", "2026-12-03", 40.0, accountId = "old")),
        )
        assertEquals(listOf("u" to 7.0, "1" to -40.0, "t" to -100.0), Accounts.latest(st, ref).map { it.id to it.delta })
    }
}
