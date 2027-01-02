package com.lifora.app

import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cards under the lists of a wide window: there when there is something to say, away when there is not and in a small window. */
class RoomTest {
    private val sample = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
    private val pages = listOf(
        Triple(Tab.TRACK, "timer", "Last 14 days"), Triple(Tab.TRACK, "goals", "Steps done lately"), Triple(Tab.TRACK, "habits", "By weekday"), Triple(Tab.ASSETS, "assets", "Service due"),
    )
    private val money = listOf(
        Triple(Tab.MONEY, "bills", "Last payments"), Triple(Tab.MONEY, "subs", "Last payments"), Triple(Tab.MONEY, "income", "Income by month"), Triple(Tab.MONEY, "accounts", "Latest activity"),
        Triple(Tab.MONEY, "budgets", "All spending by month"), Triple(Tab.MONEY, "goals", "Saved in all"), Triple(Tab.MONEY, "owed", "To be settled by"), Triple(Tab.MONEY, "groups", "To settle up"),
    )

    private fun shows(w: Int, state: State, save: String? = null): Map<String, Boolean> = on(pages, w, state, save) + inMoney { on(money, w, state, save) }
    private fun on(these: List<Triple<Tab, String, String>>, w: Int, state: State, save: String?): Map<String, Boolean> = Shot(w, 1800, .5f, state).use { s ->
        val look = Look(s)
        these.associate { (tab, f, title) -> s.onUi { s.app.go(tab, f) }; s.quick(16); if (save != null) s.save("room-$save-$tab-$f"); "$tab $f" to look.words().any { it.endsWith(" $title") || it.contains(" $title:") } }
    }

    @Test fun wideWindowsHaveThem() = shows(1600, sample).forEach { (f, on) -> assertTrue(f, on) }
    @Test fun aNarrowOneDoesNot() = shows(700, sample).forEach { (f, on) -> assertFalse(f, on) }
    @Test fun anEmptyAppHasNone() = shows(1600, State(settings = sample.settings), "empty").forEach { (f, on) -> assertFalse(f, on) }

    @Test fun veryLargeAmountsAndLongNamesFit() {
        val long = "A very long name that goes on and on until nobody can read it any more on one line"
        val s = sample.copy(
            settings = sample.settings.copy(currency = "KWD"),
            subscriptions = sample.subscriptions.map { x -> x.copy(name = x.name + long, amount = x.amount * 1e7, payments = x.payments.map { it.copy(amount = it.amount * 1e7) }) },
            incomes = sample.incomes.map { x -> x.copy(name = x.name + long, amount = x.amount * 1e7, receipts = x.receipts.map { it.copy(amount = it.amount * 1e7) }) },
            manualExpenses = sample.manualExpenses.map { it.copy(amount = it.amount * 1e7, note = long) }, goals = sample.goals.map { it.copy(name = it.name + long, note = long + long + long + long) },
            savingsGoals = sample.savingsGoals.map { g -> g.copy(name = g.name + long, deposits = g.deposits.map { it.copy(amount = it.amount * 1e7) }) }, renewals = sample.renewals.map { it.copy(title = it.title + long, cost = (it.cost ?: 1.0) * 1e7) },
            focusSessions = sample.focusSessions.map { it.copy(title = it.title + long) }, habits = sample.habits.map { it.copy(name = it.name + long) }, people = sample.people.map { p -> p.copy(name = p.name + long, entries = p.entries.map { it.copy(amount = it.amount * 1e7) }) },
        )
        shows(1100, s, "large").forEach { (f, on) -> assertTrue(f, on) }
    }
}
