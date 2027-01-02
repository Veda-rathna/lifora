package com.lifora.app.domain

import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.NetWorthSnap
import com.lifora.app.model.State
import com.lifora.app.model.Task
import kotlinx.serialization.json.JsonObject

/**
 * The money in the data of Lifora, for the app Money. What was spent stays the same to the last coin: what a task or a service cost becomes an expense, because
 * the tasks and the things themselves stay behind. What the things are worth is not taken.
 */
object MoneyOnly {
    /** A backup file as this app takes it, and a sentence about what is left out ("" when nothing is). Lifora takes every file as it is (its test version without the calendar in Google, which is the real one's), and a file with nothing but money stays as it is here too. */
    fun read(raw: JsonObject): Pair<JsonObject, String> {
        if (!Edition.money) return (if (Edition.googleCalendar || "googleCalendars" !in raw) raw else JsonObject(raw - "googleCalendars")) to ""
        val s = StateRules.normalize(raw.toState())
        // the calendar in Google that it names is Lifora's: Money would clear it out
        if (!hasLife(s)) return (if (s.googleCalendars.isEmpty()) raw else JsonObject(raw - "googleCalendars")) to ""
        val hidden = s.tasks.count { it.hidden == true && isBill(it) && it.status == "active" }
        return of(s).toJson() to " This is a file of Lifora, so only its money is taken. Tasks, habits, assets and the rest stay in the file, and so does what your things are worth." +
            if (hidden == 0) "" else " Hidden bills are not taken either, only what they cost so far."
    }

    private fun isBill(t: Task) = t.amount != null && t.amount != 0.0

    /** Is there anything the app Money has no page for? */
    fun hasLife(s: State): Boolean = s.tasks.any { it.hidden == true || !isBill(it) } || s.habits.isNotEmpty() || s.assets.isNotEmpty() || s.schedules.isNotEmpty() || s.renewals.isNotEmpty() ||
        s.goals.isNotEmpty() || s.bucket.isNotEmpty() || s.topLists.isNotEmpty() || s.plans.isNotEmpty() || s.focusSessions.isNotEmpty() || s.reviews.isNotEmpty() || s.together.isNotEmpty()

    /** A month of the net worth without what the things were worth, else the line falls on the day the file is opened here. A month without its parts gets what the things were worth by their price then. */
    private fun withoutThings(s: State, n: NetWorthSnap): NetWorthSnap {
        val things = n.parts["assets"] ?: s.assets.filter { (it.purchaseDate ?: "") <= n.date }.sumOf { NetWorth.assetValue(it, n.date, s.settings.netWorthDepreciation != false) }
        if (things == 0.0) return n
        return n.copy(total = roundMoney(n.total - things), assets = roundMoney(n.assets - things), parts = if (n.parts.isEmpty()) n.parts else n.parts + ("assets" to 0.0))
    }

    fun of(s: State): State {
        val (bills, rest) = s.tasks.partition { isBill(it) && it.hidden != true }
        val sample = s.settings.sampleIds.orEmpty().toSet()
        val sampled = mutableListOf<String>()
        val spent = mutableListOf<ManualExpense>()
        for (t in rest) for (c in t.history) c.cost?.takeIf { it != 0.0 }?.let {
            val id = "task:${t.id}:${c.id}"
            spent += ManualExpense(id, c.doneDate, it, t.categoryId, if (t.hidden == true) Hidden.COST_NAME else t.title, c.accountId, foreign = c.foreign)
            if (t.id in sample) sampled += id
        }
        val things = s.assets.associateBy { it.id }
        for (p in s.schedules) for (r in p.records) r.cost?.takeIf { it != 0.0 }?.let {
            val id = "service:${p.id}:${r.id}"
            val thing = things[p.assetId]
            spent += ManualExpense(id, r.date, it, thing?.categoryId, listOfNotNull(p.title, thing?.name).joinToString(" \u00b7 "))
            if (p.id in sample || p.assetId in sample) sampled += id
        }
        val set = s.settings
        return State(
            version = s.version, categories = s.categories, lifeAreas = s.lifeAreas,
            tasks = bills.map {
                it.copy(
                    assetId = null, goalId = null, areaId = null, planId = null, planRepeat = null, planOrder = null, blockedBy = null, waiting = null, someday = null, inbox = null, people = null,
                    // the files stay with Lifora
                    attachments = null,
                )
            },
            subscriptions = s.subscriptions, incomes = s.incomes, manualExpenses = s.manualExpenses + spent, received = s.received, budgets = s.budgets, savingsGoals = s.savingsGoals,
            people = s.people, groups = s.groups, trades = s.trades, accounts = s.accounts, transfers = s.transfers, netWorthSnaps = s.netWorthSnaps.map { withoutThings(s, it) }, rates = s.rates, choices = s.choices,
            settings = set.copy(
                lastBackup = null, lastExport = null, dismissedWarranty = emptyList(), hiddenStarters = null,
                unused = set.unused?.filter { id -> Uses.money(id) != null }, sampleIds = set.sampleIds?.plus(sampled),
            ),
        )
    }
}
