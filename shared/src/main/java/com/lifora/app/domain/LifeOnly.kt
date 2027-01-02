package com.lifora.app.domain

import com.lifora.app.core.toState
import com.lifora.app.model.Foreign
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.State
import kotlinx.serialization.json.JsonObject

/**
 * Lifora is about life; money has an app of its own (docs/MONEY_APP.md). What people wrote about money before stays saved here, in the copy in Google Drive and in
 * every backup, and nothing in Lifora shows it: pages, reminders, widgets, search and exports work on [without], so nothing has to remember to leave it out.
 * Like [Hidden.without], that is for showing only. Because forms save what they were given, [keep] puts the amounts back into everything that is saved.
 */
object LifeOnly {
    /** How many things about money are saved here; 0 when there is nothing to take to the app Money. */
    fun records(s: State): Int = s.subscriptions.size + s.manualExpenses.size + s.incomes.size + s.received.size + s.budgets.size + s.savingsGoals.size + s.people.size +
        s.groups.size + s.trades.size + s.accounts.size + s.transfers.size + s.tasks.count { (it.amount ?: 0.0) != 0.0 }

    /** Those the person wrote, without the sample. */
    fun own(s: State): Int = if (s.settings.sampleIds.isNullOrEmpty()) records(s) else records(Sample.remove(s))

    /** What to know before a file is opened here: one of the app Money has nothing that Lifora shows. "" when there is nothing to say. */
    fun about(raw: JsonObject): String {
        val s = StateRules.normalize(raw.toState())
        return if (records(s) > 0 && !MoneyOnly.hasLife(s)) " It holds only money, which Lifora keeps but does not show: your tasks, habits and the rest would be gone. Open it in the app Money instead." else ""
    }

    private val ABOUT_MONEY = setOf("subscription", "income", "budget")

    /** [s] without money. In the app Money it is [s] itself. */
    fun without(s: State): State {
        if (Edition.money) return s
        return s.copy(
            subscriptions = emptyList(), incomes = emptyList(), manualExpenses = emptyList(), received = emptyList(), budgets = emptyList(), savingsGoals = emptyList(),
            people = emptyList(), groups = emptyList(), trades = emptyList(), accounts = emptyList(), transfers = emptyList(), netWorthSnaps = emptyList(), rates = emptyList(), hiddenCosts = emptyList(),
            notifications = s.notifications.filter { it.ref.kind !in ABOUT_MONEY },
            tasks = s.tasks.each { t ->
                val paid = t.history.any { it.cost != null || it.foreign != null || it.accountId != null }
                if (t.amount == null && t.foreign == null && t.accountId == null && t.autopay == null && !paid) t
                else t.copy(amount = null, foreign = null, accountId = null, autopay = null, history = if (paid) t.history.map { it.copy(cost = null, foreign = null, accountId = null) } else t.history)
            },
            assets = s.assets.each { if (it.purchasePrice == null && it.currentValue == null && it.valueAsOf == null && it.noDepreciation == null) it else it.copy(purchasePrice = null, currentValue = null, valueAsOf = null, noDepreciation = null) },
            schedules = s.schedules.each { x -> if (x.records.none { it.cost != null }) x else x.copy(records = x.records.map { it.copy(cost = null) }) },
            renewals = s.renewals.each { r -> if (r.cost == null && r.history.none { it.cost != null }) r else r.copy(cost = null, history = r.history.map { it.copy(cost = null) }) },
            goals = s.goals.each { if (it.savingsGoalId == null) it else it.copy(savingsGoalId = null) },
        )
    }

    /** [now] with the amounts [was] had, where a form or a tick saved a thing as [without] shows it. Lifora itself can neither enter nor clear them. */
    fun keep(was: State, now: State): State {
        if (Edition.money) return now
        // an account that was just deleted does not come back
        fun account(id: String?) = id?.takeIf { a -> now.accounts.any { it.id == a } || was.accounts.none { it.id == a } }
        return now.copy(
            manualExpenses = paid(was, now),
            tasks = back(was.tasks, now.tasks, { it.id }) { old, t ->
                val costs = old.history.associateBy { it.id }
                t.copy(
                    amount = t.amount ?: old.amount, accountId = t.accountId ?: account(old.accountId), autopay = t.autopay ?: old.autopay, foreign = t.foreign ?: old.foreign.fits(t.amount ?: old.amount),
                    history = t.history.each { c -> costs[c.id]?.let { o -> c.copy(cost = c.cost ?: o.cost, accountId = c.accountId ?: account(o.accountId), foreign = c.foreign ?: o.foreign.fits(c.cost ?: o.cost)) } ?: c },
                )
            },
            assets = back(was.assets, now.assets, { it.id }) { old, a ->
                a.copy(purchasePrice = a.purchasePrice ?: old.purchasePrice, currentValue = a.currentValue ?: old.currentValue, valueAsOf = a.valueAsOf ?: old.valueAsOf, noDepreciation = a.noDepreciation ?: old.noDepreciation)
            },
            schedules = back(was.schedules, now.schedules, { it.id }) { old, x ->
                val costs = old.records.associateBy { it.id }
                x.copy(records = x.records.map { it.copy(cost = it.cost ?: costs[it.id]?.cost) })
            },
            renewals = back(was.renewals, now.renewals, { it.id }) { old, r ->
                val costs = old.history.associateBy { it.id }
                r.copy(cost = r.cost ?: old.cost, history = r.history.map { it.copy(cost = it.cost ?: costs[it.id]?.cost) })
            },
            goals = back(was.goals, now.goals, { it.id }) { old, g -> g.copy(savingsGoalId = g.savingsGoalId ?: old.savingsGoalId?.takeIf { id -> now.savingsGoals.any { it.id == id } }) },
        )
    }

    /** When the tick of a task is taken back, what was paid with it stays as an expense, under the id [MoneyOnly] gives it. It goes again when the tick comes back (Undo). */
    private fun paid(was: State, now: State): List<ManualExpense> {
        if (was.tasks === now.tasks) return now.manualExpenses
        val new = now.tasks.associateBy { it.id }
        var out = now.manualExpenses
        for (o in was.tasks) {
            val t = new[o.id] ?: continue
            if (t.history === o.history) continue
            val before = o.history.mapTo(HashSet()) { it.id }; val after = t.history.mapTo(HashSet()) { it.id }
            for (c in o.history) if (c.id !in after && (c.cost ?: 0.0) != 0.0) "task:${o.id}:${c.id}".let { id ->
                if (out.none { it.id == id }) out = listOf(ManualExpense(id, c.doneDate, c.cost!!, o.categoryId, if (o.hidden == true) Hidden.COST_NAME else o.title, c.accountId, foreign = c.foreign)) + out
            }
            for (c in t.history) if (c.id !in before) "task:${o.id}:${c.id}".let { id -> if (out.any { it.id == id }) out = out.filter { it.id != id } }
        }
        return out
    }

    private fun Foreign?.fits(amount: Double?) = this?.takeIf { it.holds(amount) }

    /** The same list when nothing in it changes, so that what has not changed is not drawn again. */
    private inline fun <T> List<T>.each(f: (T) -> T): List<T> { var other = false; val out = map { x -> f(x).also { if (it !== x) other = true } }; return if (other) out else this }

    /** [now] with [f] on everything that is not as it was. */
    private fun <T> back(was: List<T>, now: List<T>, id: (T) -> String, f: (old: T, new: T) -> T): List<T> {
        if (now === was) return now
        val old = was.associateBy(id)
        return now.each { x -> val o = old[id(x)]; if (o == null || o === x) x else f(o, x).let { if (it == x) x else it } }
    }
}
