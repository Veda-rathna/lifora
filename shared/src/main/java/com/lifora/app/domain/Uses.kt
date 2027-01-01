package com.lifora.app.domain

import com.lifora.app.model.Settings
import com.lifora.app.model.State

/**
 * A page a person can do without. What is not used stands under "Not used yet", at the end of More and of Money's Overview; the search finds it all the same.
 * Home, Calendar, Tasks and Progress are always there, and Expenses and Bills as long as [MONEY] is used. [inMoney]: a page of Money, there only while Money is.
 * [first] says whether it is ticked when a new installation asks.
 */
enum class Use(val id: String, private val called: String, val about: String, val inMoney: Boolean, val first: Boolean) {
    HABITS("habits", "Habits", "Gym, reading, water, walks", false, true),
    GOALS("life-goals", "Goals", "Ooty trip, an exam, weight", false, true),
    FOCUS("focus", "Focus", "A timer for work and study", false, false),
    ASSETS("assets", "Assets", "Bike service, AC, water filter", false, false),
    RENEWALS("renewals", "Renewals", "Insurance, licence, passport", false, true),
    MONEY("money", "Money", "Expenses, bills, subscriptions", false, true),
    BUDGETS("budgets", "Budgets", "A limit for what you spend", true, true),
    INCOME("income", "Income", "Salary, business, rent, gifts", true, true),
    ACCOUNTS("accounts", "Accounts", "Bank, cash, cards and net worth", true, true),
    SAVINGS("goals", "Savings", "Put money aside for something", true, false),
    OWED("owed", "Owed and shared", "Money lent, trips with friends", true, false),
    TRADING("trading", "Trading", "Shares you buy and sell", true, false);

    /** The app Money has no goals besides those one saves for, so that page is simply called Goals there. */
    val label get() = if (this == SAVINGS && Edition.money) "Goals" else called

    companion object {
        /** What can be chosen in this app. In Money, Money itself is not a choice. */
        val offered get() = if (Edition.money) entries.filter { it.inMoney } else entries
    }
}

/** Which pages the person uses (`settings.unused`; null = never asked, everything is shown). */
object Uses {
    fun used(s: Settings, u: Use): Boolean = Edition.money && u == Use.MONEY || u.id !in s.unused.orEmpty() && (!u.inMoney || Edition.money || Use.MONEY.id !in s.unused.orEmpty())
    fun unused(s: Settings, inMoney: Boolean): List<Use> = Use.entries.filter { it.inMoney == inMoney && !used(s, it) }
    /** The page of Money called [view]. */
    fun money(view: String): Use? = Use.entries.find { it.inMoney && it.id == view }

    /** A page of Money that is switched on brings Money with it. */
    fun set(s: Settings, u: Use, on: Boolean): Settings =
        s.copy(unused = if (on) s.unused.orEmpty() - u.id - (if (u.inMoney) setOf(Use.MONEY.id) else emptySet()) else (s.unused.orEmpty() - u.id) + u.id)
    /** What the first start asks: only [picked] is used. */
    fun pick(s: Settings, picked: Set<Use>): Settings = s.copy(unused = Use.entries.filter { it !in picked }.map { it.id })

    /** Something was added that belongs to a page that was not used, by the search or by voice: from now on it is. */
    fun woken(was: State, now: State): State {
        val back = Use.entries.filter { !used(now.settings, it) && !used(was.settings, it) && count(now, it) > count(was, it) }
        return if (back.isEmpty()) now else now.copy(settings = back.fold(now.settings) { s, u -> set(s, u, true) })
    }

    private fun count(s: State, u: Use): Int = when (u) {
        Use.HABITS -> s.habits.size
        Use.GOALS -> s.goals.size + s.bucket.size + s.topLists.size
        Use.FOCUS -> s.focusSessions.size
        Use.ASSETS -> s.assets.size
        Use.RENEWALS -> s.renewals.size
        Use.MONEY -> s.manualExpenses.size + s.subscriptions.size + s.incomes.size + s.received.size + s.budgets.size + s.accounts.size + s.savingsGoals.size + s.people.size + s.groups.size + s.trades.size
        Use.BUDGETS -> s.budgets.size
        Use.INCOME -> s.incomes.size + s.received.size
        Use.ACCOUNTS -> s.accounts.size
        Use.SAVINGS -> s.savingsGoals.size
        Use.OWED -> s.people.size + s.groups.size
        Use.TRADING -> s.trades.size
    }

    /** Has the person something Lifora can remind of at a time? The sample does not count. */
    fun dated(s: State): Boolean {
        val sample = s.settings.sampleIds.orEmpty().toSet()
        return s.tasks.any { !it.dueDate.isNullOrEmpty() && it.id !in sample } || s.subscriptions.any { it.id !in sample } || s.renewals.any { it.id !in sample } ||
            s.habits.any { !it.time.isNullOrEmpty() && it.id !in sample }
    }
}
