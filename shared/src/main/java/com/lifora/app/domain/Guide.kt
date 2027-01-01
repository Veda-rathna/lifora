package com.lifora.app.domain

import com.lifora.app.model.State

/** When a new installation asks what the person uses, and the order of Home for who once said what they track (3.14 and older asked that). */
object Guide {
    /** Same test Home uses for its welcome card. */
    fun isEmptyAccount(s: State): Boolean = entries(s) == 0

    /** How many things the person has added, of every kind the guide can lead to. Nothing here is filled by Lifora itself. */
    fun entries(s: State): Int = s.tasks.size + s.habits.size + s.assets.size + s.renewals.size + s.subscriptions.size + s.incomes.size + s.received.size + s.manualExpenses.size +
        s.budgets.size + s.accounts.size + s.transfers.size + s.savingsGoals.size + s.goals.size + s.bucket.size + s.topLists.size + s.people.size + s.groups.size + s.trades.size + s.plans.size

    /** Ask what the person uses: once, in an account with nothing in it. */
    fun shouldShowGuide(s: State): Boolean = s.settings.guideDone != true && !s.settings.onboarded && isEmptyAccount(s)

    /** The first start is over: only [picked] is shown (domain/Uses.kt). */
    fun start(s: State, picked: Set<Use>): State = s.copy(settings = Uses.pick(s.settings, picked).copy(guideDone = true))

    /** The sample data in place of an empty account, with the currency that was chosen. Everything in it is there to be seen, so every page is shown. */
    fun sample(was: State): State {
        val sample = Sample.sampleState().let { if (Edition.money) MoneyOnly.of(it) else it }; val s = was.settings
        return sample.copy(googleCalendars = was.googleCalendars, together = was.together, togetherAsks = was.togetherAsks, togetherDone = was.togetherDone, settings = sample.settings.copy(currency = s.currency, moneySign = s.moneySign, moneyPlace = s.moneyPlace, moneyNumbers = s.moneyNumbers, moneyDecimals = s.moneyDecimals, guideDone = true))
    }

    /** The sections of Home (by the names HomeScreen gives them) that belong to each area. */
    private val HOME = mapOf(
        "tasks" to setOf("week"), "money" to setOf("month", "watch"), "goals" to setOf("goals"),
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
