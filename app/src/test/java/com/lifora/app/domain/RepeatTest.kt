package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.model.Account
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.State
import com.lifora.app.model.SubKind
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Repeating expenses that are not subscriptions: rent, fees, milk. */
class RepeatTest {
    private val saved = Dates.clock
    private val ref = "2026-12-24"
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 24) } }
    @After fun restore() { Dates.clock = saved }

    private fun rent(next: String = "2026-12-05", auto: Boolean = true, ends: String? = null, unit: String = "month") = Subscription(
        "r", "Rent", 12000.0, nextRenewal = next, cycleUnit = unit, anchorDay = Engine.anchorDayOf(next), autopay = auto, categoryId = "home", accountId = "bank", kind = SubKind.EXPENSE, ends = ends,
    )
    private fun st(s: Subscription, spent: List<ManualExpense> = emptyList()): State = StateRules.emptyState().copy(subscriptions = listOf(s), manualExpenses = spent)

    @Test fun autopayMakesOrdinaryExpenses() {
        val r = Bills.processAutopay(st(rent("2026-11-05")).copy(accounts = listOf(Account("bank", "Bank", balance = 50000.0, asOf = "2026-11-01"))), ref)
        assertEquals(listOf("2026-12-05", "2026-11-05"), r.state.manualExpenses.map { it.date })
        assertEquals("2027-01-05", r.state.subscriptions[0].nextRenewal)
        assertTrue(r.state.subscriptions[0].payments.isEmpty())
        assertEquals(26000.0, Accounts.balance(r.state.accounts[0], Accounts.moved(r.state)), 0.0)
        assertEquals(12000.0, Bills.monthReport(r.state, "2026-12").bySource["repeat"]!!, 0.0)
        assertEquals(0, Bills.processAutopay(r.state, ref).paid.size)
    }

    @Test fun twoDevicesThatAddItBothAddItOnce() {
        val json = Json { encodeDefaults = false }
        fun j(s: State) = json.encodeToJsonElement(State.serializer(), s).jsonObject
        val base = st(rent())
        val merged = StateMerge.merge(j(base), j(Bills.processAutopay(base, ref).state), j(Bills.processAutopay(base, ref).state))
        assertEquals(1, json.decodeFromJsonElement(State.serializer(), merged).manualExpenses.size)
    }

    @Test fun aTickIsUndoneWithItsExpense() {
        val before = st(rent(auto = false))
        assertEquals(0, Bills.processAutopay(before, ref).paid.size)
        val paid = Bills.pay(before, "r", ref)
        assertEquals(ref, paid.manualExpenses.single().date); assertEquals("r", paid.manualExpenses.single().repeatId)
        assertEquals("2027-01-05", paid.subscriptions[0].nextRenewal)
        assertEquals(before, Bills.unpay(paid, before.subscriptions[0]))
    }

    @Test fun endsAfterItsLastDate() {
        val s = rent(ends = "2027-01-20")
        assertEquals(listOf("2027-01-05"), Outlook.billsUntil(st(s.copy(nextRenewal = "2027-01-05")), "2027-06-30", ref).map { it.date })
        val done = Bills.processAutopay(st(s), "2027-03-01").state
        assertEquals(listOf("2027-01-05", "2026-12-05"), done.manualExpenses.map { it.date })
        assertEquals(SubStatus.CANCELLED, done.subscriptions[0].status)
        assertTrue(Bills.bills(done).isEmpty())
    }

    @Test fun anExpenseStartsToRepeat() {
        val rule = rent().copy(id = "n")
        // the old dates in between are not made up; the 31st stays the 31st
        val old = ManualExpense("e", "2026-08-31", 500.0, "food", "Tiffin")
        val a = Bills.startRepeating(st(rent(), listOf(old)), old, rule, ref)
        assertEquals("2026-12-31", a.subscriptions[0].nextRenewal)
        assertEquals(listOf("n"), a.manualExpenses.map { it.repeatId }); assertEquals(500.0, a.subscriptions[0].amount, 0.0)
        // a date to come: nothing is spent before it
        val later = ManualExpense("e", "2026-12-30", 500.0)
        val b = Bills.startRepeating(st(rent(), listOf(later)), later, rule, ref)
        assertTrue(b.manualExpenses.isEmpty()); assertEquals("2026-12-30", b.subscriptions[0].nextRenewal)
        val c = Bills.startRepeating(st(rent(), listOf(old)), old, rule.copy(ends = "2026-09-30"), ref)
        assertEquals(SubStatus.CANCELLED, c.subscriptions[0].status)
    }

    @Test fun onlyWhatNeedsATickIsBroughtUp() {
        assertTrue(Engine.allItems(st(rent()), ref).isEmpty())
        assertTrue(Engine.generateNotifications(st(rent()), ref).isEmpty())
        assertEquals("Rent due", Engine.allItems(st(rent(auto = false)), ref).single().title)
        assertEquals("Rent is not marked paid", Engine.generateNotifications(st(rent(auto = false)), ref).single().title)
    }

    @Test fun milkEveryMorningDoesNotFillTheLists() {
        val milk = st(rent("2026-12-25", unit = "day"))
        assertTrue(CalendarRules.buildEvents(milk, "2026-12-24", "2027-01-24", ref).none { it.kind == "subscription" })
        val all = Outlook.billsUntil(milk, "2027-01-23", ref)
        assertEquals(30, all.size); assertEquals(1, Outlook.onceIfOften(all).size)
    }
}
