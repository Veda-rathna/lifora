package com.lifora.app.domain

import com.lifora.app.model.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** The sampleState() cases of guide.test.ts. Besides these, the output was compared field by field with the web's sampleState() on the same date (no differences). */
class SampleTest {
    private val saved = Dates.clock
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun restore() { Dates.clock = saved }

    private fun withSettings(s: State = StateRules.emptyState(), f: (com.lifora.app.model.Settings) -> com.lifora.app.model.Settings) = s.copy(settings = f(s.settings))

    // describe('shouldShowGuide') cases that use sample data
    @Test fun doesNotShowToExistingUsersWithData() {
        val s = withSettings(Sample.sampleState()) { it.copy(onboarded = false) }
        assertFalse(Guide.shouldShowGuide(s))
        assertFalse(Guide.shouldShowGuide(withSettings(StateRules.emptyState().copy(tasks = Sample.sampleState().tasks)) { it }))
    }

    // describe('sample data for the newer features')
    @Test fun hasAccountsRenewalsASavingsGoalAndALinkedGoal() {
        val s = Sample.sampleState()
        assertEquals(listOf("loan", "card"), s.accounts.filter { it.liability }.map { it.kind })
        assertTrue("puc" in s.renewals.map { it.kind })
        val g = s.goals.first { it.name == "Japan 2027" }
        assertEquals(3, s.savingsGoals.first { it.id == g.savingsGoalId }.deposits.size)
        assertTrue("Apply for passport renewal" in s.tasks.filter { it.goalId == g.id }.map { it.title })
        assertTrue(s.tasks.all { it.sample == true })
        assertEquals(82000.0, s.assets[0].purchasePrice!!, 0.0)
    }

    @Test fun fillsEveryListSoEachPageHasSomethingToShow() {
        val s = Sample.sampleState()
        val lists = mapOf(
            "tasks" to s.tasks, "assets" to s.assets, "schedules" to s.schedules, "subscriptions" to s.subscriptions, "incomes" to s.incomes, "manualExpenses" to s.manualExpenses,
            "received" to s.received, "budgets" to s.budgets, "plans" to s.plans, "habits" to s.habits, "focusSessions" to s.focusSessions, "savingsGoals" to s.savingsGoals,
            "people" to s.people, "groups" to s.groups, "trades" to s.trades, "reviews" to s.reviews, "renewals" to s.renewals, "accounts" to s.accounts,
            "netWorthSnaps" to s.netWorthSnaps, "goals" to s.goals, "templates" to s.templates,
        )
        for ((k, v) in lists) assertTrue(k, v.isNotEmpty())
    }

    @Test fun showsTheTaskFeatures() {
        val s = Sample.sampleState()
        val ids = s.tasks.map { it.id }.toSet()
        assertTrue(s.tasks.any { !it.steps.isNullOrEmpty() })
        assertTrue(s.tasks.any { it.inbox == true })
        assertTrue(s.tasks.any { it.waiting != null })
        assertTrue(s.tasks.any { it.someday == true })
        assertTrue(s.tasks.any { it.deadline != null })
        assertTrue(s.tasks.any { (it.amount ?: 0.0) != 0.0 && it.autopay == true })
        assertTrue(s.tasks.filter { it.blockedBy != null }.all { t -> t.blockedBy!!.all { it in ids } })
        assertTrue(s.tasks.count { it.planId == s.plans[0].id } > 3)
        assertTrue(s.tasks.any { t -> t.history.any { (it.actualMin ?: 0) != 0 } })
        // every goal, habit and focus link points at something real
        val goals = s.goals.map { it.id }.toSet()
        assertTrue(s.tasks.mapNotNull { it.goalId }.all { it in goals })
        assertTrue(s.habits.mapNotNull { it.goalId }.all { it in goals })
        assertTrue(s.focusSessions.mapNotNull { it.taskId }.all { it in ids })
        // nothing dated in the future that should only be in the past
        val t = Dates.today()
        assertTrue(s.manualExpenses.all { it.date <= t })
        assertTrue(s.received.all { it.date <= t })
        assertTrue(s.habits.all { h -> h.log.keys.all { it < t } })
    }

    // dates are relative to today, exactly as the web builds them
    @Test fun datesFollowToday() {
        val s = Sample.sampleState()
        assertTrue(s.settings.onboarded)
        assertEquals("07:00", s.settings.briefMorning)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), s.settings.workDays)
        val bill = s.tasks.first { it.title == "Pay electricity bill" }
        assertEquals("2026-12-17", bill.dueDate)
        assertEquals("2026-10-17", bill.history[0].dueDate); assertEquals("2026-10-19", bill.history[0].doneDate)
        assertEquals("2027-03-18", s.tasks.first { it.title == "Book Japan flight tickets" }.dueDate)
        assertEquals("2026-12-22T17:00", s.tasks.first { it.title == "Finish structural drawings" }.deadline)
        assertEquals("Ramesh house: slab week", s.plans[0].name); assertEquals("2026-12-11", s.plans[0].startDate)
        assertEquals(listOf("2026-12-11", "2026-12-13", "2026-12-16", "2026-12-20", "2026-12-23", "2026-12-24"), s.tasks.filter { it.planId != null }.map { it.dueDate })
        assertEquals("2026-12-01", s.incomes[0].receipts[0].date)
        assertEquals("2027-01-01", s.incomes[0].nextDate)
        assertEquals("2026-12-14T09:00:00.000Z", s.tasks.first { it.title == "Review site estimates" }.pushes!![0].at)
        assertEquals(listOf("2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11"), s.netWorthSnaps.map { it.id })
        assertEquals("2026-06", s.netWorthSnaps[0].id)
        assertEquals(1020000.0, s.netWorthSnaps[0].total, 0.0); assertEquals(98000.0, s.netWorthSnaps[0].liabilities, 0.0)
        assertNotNull(s.focusSessions[0].taskId)
        assertEquals("2026-12-18T05:00:00.000Z", s.focusSessions[0].start)
    }

    // the "random" numbers are fixed, so the sample looks the same every time
    @Test fun sameEveryTime() {
        val a = Sample.sampleState(); val b = Sample.sampleState()
        assertEquals(a.habits.map { it.log }, b.habits.map { it.log })
        assertEquals(a.tasks.first { it.title == "Morning walk" }.history.map { it.skipped to it.actualMin }, b.tasks.first { it.title == "Morning walk" }.history.map { it.skipped to it.actualMin })
    }

    /** "Remove sample data" takes all of the sample and nothing of the person's. */
    @Test fun canBeTakenAwayAgain() {
        val s = Sample.sampleState()
        assertTrue(Sample.has(s))
        val empty = Sample.remove(s)
        assertFalse(Sample.has(empty)); assertTrue(Guide.isEmptyAccount(empty)); assertEquals(StateRules.emptyState().templates, empty.templates)
        assertEquals(StateRules.emptyState().copy(settings = empty.settings), empty)

        val mine = s.tasks.first().copy(id = "mine", title = "Wash the bike", assetId = s.assets.first().id, goalId = s.goals.first().id, sample = null)
        val spent = s.manualExpenses.first().copy(id = "spent", accountId = s.accounts.first().id)
        val left = Sample.remove(s.copy(tasks = s.tasks + mine, manualExpenses = s.manualExpenses + spent))
        assertEquals(listOf(mine.copy(assetId = null, goalId = null, planId = null, blockedBy = null)), left.tasks.map { it.copy(accountId = mine.accountId) })
        assertEquals(listOf(spent.copy(accountId = null)), left.manualExpenses)
        assertEquals("nothing to do without a sample", left, Sample.remove(left))
    }

    /** The warranty of a thing is a renewal, made when the data is read: it goes with the sample, also with one from before it was named in it. */
    @Test fun removingTheSampleTakesItsWarranties() {
        val s = StateRules.normalize(Sample.sampleState()); val w = s.renewals.filter { it.id.startsWith("warranty-") }.map { it.id }
        assertTrue(w.isNotEmpty())
        assertEquals(emptyList<String>(), Sample.remove(s).renewals.map { it.id })
        val older = s.copy(settings = s.settings.copy(sampleIds = s.settings.sampleIds!! - w.toSet()))
        assertEquals(emptyList<String>(), Sample.remove(older).renewals.map { it.id })
    }
}
