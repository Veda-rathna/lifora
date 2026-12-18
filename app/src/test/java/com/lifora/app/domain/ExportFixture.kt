package com.lifora.app.domain

import com.lifora.app.model.*

/** A small account used by the export tests (exportFixture.ts). */
object ExportFixture {
    fun fixture(): State = StateRules.emptyState().copy(
        categories = listOf(Category("c1", "Food", "#fff"), Category("c2", "Travel", "#000")),
        tasks = listOf(
            Task(id = "t1", title = "Pay rent", priority = "high", status = "active", dueDate = "2026-12-20", amount = 9000.0, autopay = true, recurrence = Recurrence(1, "month", "schedule"), reminders = emptyList(),
                history = listOf(Completion("h1", "2026-11-20", "2026-12-02", cost = 9000.0)), createdAt = "2026-01-01", categoryId = "c1", tags = listOf("home")),
            Task(id = "t2", title = "Call bank", priority = "low", status = "done", reminders = emptyList(), history = emptyList(), createdAt = "2026-01-01", notes = "Ask about card"),
        ),
        subscriptions = listOf(Subscription(id = "s1", name = "Music", amount = 119.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = "2026-12-28", status = "active", reminders = emptyList(),
            payments = listOf(Payment("p1", "2026-12-05", 119.0)), createdAt = "2026-01-01")),
        incomes = listOf(IncomeSource(id = "i1", name = "Salary", type = "salary", amount = 50000.0, active = true, receipts = listOf(Payment("r1", "2026-12-01", 50000.0), Payment("r2", "2026-10-01", 50000.0)), createdAt = "2026-01-01")),
        manualExpenses = listOf(
            ManualExpense("m1", "2026-12-03", 500.0, "c1", "Groceries"),
            ManualExpense("m2", "2026-12-10", 1500.0, "c2", "Taxi"),
            ManualExpense("m3", "2026-10-10", 300.0, null, "Old"),
        ),
        budgets = listOf(Budget(id = "b1", name = "Food budget", categoryId = "c1", amount = 2000.0, period = "month", createdAt = "2026-01-01")),
        savingsGoals = listOf(SavingsGoal(id = "g1", name = "Bike", target = 10000.0, color = "#fff", deposits = listOf(Payment("d1", "2026-11-01", 2500.0)), createdAt = "2026-01-01")),
        people = listOf(MoneyPerson(id = "pe1", name = "Asha", entries = listOf(PersonEntry("e1", "2026-12-01", "lent", 400.0), PersonEntry("e2", "2026-12-05", "repaid", 100.0)), createdAt = "2026-01-01")),
        groups = listOf(ExpenseGroup(id = "gr1", name = "Ooty", members = listOf(GroupMember("me", "You"), GroupMember("x", "Ravi")), countMyShare = true, createdAt = "2026-01-01",
            expenses = listOf(GroupExpense("ge1", "2026-12-08", "Hotel", 2000.0, "me", "expense", listOf("me", "x"))))),
        trades = listOf(Trade(id = "tr1", symbol = "INFY", market = "stocks", side = "long", qty = 10.0, entryPrice = 100.0, entryDate = "2026-12-01", exitPrice = 120.0, exitDate = "2026-12-09", fees = 10.0, createdAt = "2026-12-01")),
        assets = listOf(Asset(id = "a1", name = "Activa", type = "vehicle", make = "Honda", readings = emptyList(), purchasePrice = 80000.0, purchaseDate = "2024-01-01", currentValue = 60000.0, createdAt = "2024-01-01")),
        renewals = listOf(Renewal(id = "rn1", title = "Activa insurance", kind = "insurance", assetId = "a1", expires = "2027-01-10", cost = 1500.0, reminders = emptyList(), history = emptyList(), createdAt = "2026-01-01")),
        habits = listOf(Habit(id = "hb1", name = "Walk", color = "#fff", target = 1, log = mapOf("2026-12-15" to 1, "2026-12-14" to 1), createdAt = "2026-11-01")),
        goals = listOf(Goal(id = "go1", name = "Buy a bike", color = "#fff", savingsGoalId = "g1", createdAt = "2026-01-01")),
        accounts = listOf(Account("ac1", "Bank", "bank", 20000.0, "2026-12-10", false, createdAt = "2026-01-01")),
        netWorthSnaps = listOf(NetWorthSnap("2026-11", "2026-12-01", 70000.0, 75000.0, 5000.0, emptyMap())),
    )
}
