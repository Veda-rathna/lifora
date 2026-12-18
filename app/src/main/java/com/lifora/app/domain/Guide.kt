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
    fun isEmptyAccount(s: State): Boolean = s.tasks.isEmpty() && s.assets.isEmpty() && s.subscriptions.isEmpty() && s.incomes.isEmpty()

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

    /** Order Home shelves lightly: areas the person picked come first. */
    fun areaPicked(s: State, id: String): Boolean = s.settings.areas?.contains(id) == true
}
