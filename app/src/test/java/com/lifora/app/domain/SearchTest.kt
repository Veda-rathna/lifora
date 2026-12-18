package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.GroupMember
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Task
import com.lifora.app.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    // describe('search') in ledger.test.ts
    @Test fun findsPeopleGroupsGroupExpensesAndTrades() {
        val st = StateRules.emptyState().copy(
            people = listOf(MoneyPerson(id = "p", name = "Ravi", entries = listOf(PersonEntry("lent500", "2026-12-01", "lent", 500.0)), createdAt = "2026-12-01")),
            groups = listOf(ExpenseGroup(id = "g", name = "Ooty trip", members = listOf("me", "a", "b").map { GroupMember(it, it) }, countMyShare = true, createdAt = "2026-12-01",
                expenses = listOf(GroupExpense(id = "x1800me", date = "2026-12-10", title = "Dinner at Ooty", amount = 1800.0, paidBy = "me", kind = "expense")))),
            trades = listOf(Trade(id = "tr", symbol = "RELIANCE", market = "stocks", side = "long", qty = 10.0, entryPrice = 100.0, entryDate = "2026-11-01", createdAt = "2026-11-01")),
        )
        assertEquals(listOf("person"), Search.searchAll(st, "ravi").map { it.kind })
        assertEquals(listOf("expense", "group"), Search.searchAll(st, "ooty").map { it.kind }.sorted())
        val h = Search.searchAll(st, "reliance")[0]
        assertEquals("trade", h.kind); assertEquals("money", h.tab); assertEquals("tr", h.focus)
    }

    // received.test.ts: shows up in search
    @Test fun receivedMoneyShowsUpInSearch() {
        val st = StateRules.emptyState().copy(received = listOf(
            ReceivedMoney(id = "r1", date = "2026-12-02", amount = 5000.0, kind = "gift", from = "Uncle", note = "Birthday", createdAt = "2026-12-02"),
            ReceivedMoney(id = "r2", date = "2026-12-10", amount = 1999.0, kind = "refund", from = "Amazon", createdAt = "2026-12-10")))
        val h = Search.searchAll(st, "uncle")[0]
        assertEquals("received", h.kind); assertEquals("r1", h.id); assertEquals("Gift from Uncle", h.title); assertEquals("money", h.tab); assertEquals("r1", h.focus)
        assertEquals("Received · 2 Dec 2026 · ₹5,000", h.sub)
    }

    // features.test.ts: search and tags
    @Test fun findsItemsAcrossTheAppAndFiltersByTag() {
        val st = StateRules.emptyState().copy(
            tasks = listOf(
                Task(id = "a", title = "Pay property tax", dueDate = "2026-12-14", createdAt = "2026-12-01", tags = listOf("home", "tax")),
                Task(id = "b", title = "Taxi booking", notes = "airport", dueDate = "2026-12-14", createdAt = "2026-12-01")),
            assets = listOf(Asset(id = "x", name = "Splendor bike", type = "vehicle", createdAt = "2026-12-14", identifier = "TN 38")),
        )
        assertEquals(listOf("a", "b"), Search.searchAll(st, "tax").map { it.id })
        assertEquals(listOf("a"), Search.searchAll(st, "#tax").map { it.id })
        assertEquals("b", Search.searchAll(st, "airport")[0].id)
        val h = Search.searchAll(st, "tn 38")[0]
        assertEquals("asset", h.kind); assertEquals("assets", h.tab)
        assertEquals("home-repair", Search.normTag("#Home Repair!"))
        assertEquals(TagCount("home", 1), Search.allTags(st)[0])
    }
}
