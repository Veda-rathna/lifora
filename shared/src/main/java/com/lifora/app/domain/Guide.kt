package com.lifora.app.domain

import com.lifora.app.model.State

/** When the first-run guide shows by itself, ported from src/lib/guide.ts. */
object Guide {
    data class GuideArea(val id: String, val label: String, val hint: String)

    val AREAS = listOf(
        GuideArea("tasks", "Tasks and bills", "Rent, EMI, chores, reminders"),
        GuideArea("money", "Money", "Spending, salary, budgets, savings"),
        GuideArea("habits", "Habits", "Gym, reading, water, walks"),
        GuideArea("assets", "Vehicles and home", "Bike service, insurance, PUC"),
        GuideArea("goals", "Goals", "Ooty trip, emergency fund"),
    )

    /** Same test Home uses for its welcome card. */
    fun isEmptyAccount(s: State): Boolean = entries(s) == 0

    /** How many things the person has added, of every kind the guide can lead to. Nothing here is filled by Lifora itself. */
    fun entries(s: State): Int = s.tasks.size + s.habits.size + s.assets.size + s.renewals.size + s.subscriptions.size + s.incomes.size + s.received.size + s.manualExpenses.size +
        s.budgets.size + s.accounts.size + s.transfers.size + s.savingsGoals.size + s.goals.size + s.people.size + s.groups.size + s.trades.size + s.plans.size

    /**
     * Show the guide after sign-up: not finished, and either the account is still empty,
     * or the person is part-way through. People who already have data and never started it do not see it.
     */
    fun shouldShowGuide(s: State): Boolean {
        val g = s.settings
        if (g.guideDone == true) return false
        if ((g.guideStep ?: 0) >= 1) return true
        return isEmptyAccount(s) && !g.onboarded
    }

    /** The sections of Home (by the names HomeScreen gives them) that belong to each area. */
    private val HOME = mapOf(
        "tasks" to setOf("week", "later", "bills", "plans"), "money" to setOf("month", "watch", "bills"), "habits" to setOf("nudge"),
        "assets" to setOf("later", "bills"), "goals" to setOf("goals"),
    )

    /**
     * Home in the order that fits what the person said they want to track: Today stays at the top, then what belongs to the picked areas, then the rest, each in its
     * usual order. Only the starting order: tiles the person moved stay where they were put.
     */
    fun <T> homeOrder(s: State, sections: List<Pair<String, T>>): List<Pair<String, T>> {
        val first = s.settings.areas.orEmpty().flatMap { HOME[it].orEmpty() }.toSet()
        return sections.sortedBy { (name, _) -> if (name == "today") 0 else if (name in first) 1 else 2 }
    }
}
