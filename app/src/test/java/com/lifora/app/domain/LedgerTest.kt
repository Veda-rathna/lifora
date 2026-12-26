package com.lifora.app.domain

import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.GroupMember
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LedgerTest {
    private fun person(entries: List<PersonEntry>, id: String = "p") = MoneyPerson(id = id, name = "Ravi", entries = entries, createdAt = "2026-12-01")
    private fun e(kind: String, amount: Double, date: String = "2026-12-01") = PersonEntry(kind + amount + date, date, kind, amount)

    // describe('people')
    @Test fun lentAndRepaid() {
        assertEquals(3000.0, Ledger.personBalance(person(listOf(e("lent", 5000.0), e("repaid", 2000.0)))), 0.0)
    }
    @Test fun borrowedMakesYouOweThemPayingBackClearsIt() {
        assertEquals(-1500.0, Ledger.personBalance(person(listOf(e("borrowed", 1500.0)))), 0.0)
        assertEquals(0.0, Ledger.personBalance(person(listOf(e("borrowed", 1500.0), e("paid", 1500.0)))), 0.0)
    }
    @Test fun bothWaysNetOut() {
        assertEquals(700.0, Ledger.personBalance(person(listOf(e("lent", 1000.0), e("borrowed", 300.0)))), 0.0)
    }
    @Test fun totalsSplitOwedToMeAndIOwe() {
        val a = person(listOf(e("lent", 1000.0)))
        val b = person(listOf(e("borrowed", 400.0)), "q")
        val c = person(listOf(e("lent", 50.0), e("repaid", 50.0)), "r")
        assertEquals(OwedTotals(1000.0, 400.0), Ledger.peopleTotals(listOf(a, b, c)))
    }
    @Test fun keepsPaiseExact() {
        assertEquals(0.3, Ledger.personBalance(person(listOf(e("lent", 0.1), e("lent", 0.2)))), 0.0)
    }

    private fun grp(expenses: List<GroupExpense>, members: List<String> = listOf("me", "a", "b")) =
        ExpenseGroup(id = "g", name = "Ooty trip", members = members.map { GroupMember(it, it) }, expenses = expenses, countMyShare = true, createdAt = "2026-12-01")
    private fun x(amount: Double, paidBy: String, among: List<String>? = null, shares: Map<String, Double>? = null, title: String = "Thing") =
        GroupExpense(id = "x$amount$paidBy", date = "2026-12-10", title = title, amount = amount, paidBy = paidBy, kind = "expense", among = among, shares = shares)
    private fun settle(amount: Double, paidBy: String, to: String) =
        GroupExpense(id = "s", date = "2026-12-11", title = "Settle", amount = amount, paidBy = paidBy, to = to, kind = "settle")

    // describe('groups')
    @Test fun splitsEquallyAmongEveryoneByDefaultPartsAddUp() {
        val s = Ledger.expenseShares(x(100.0, "me"), listOf("me", "a", "b"))
        assertEquals(mapOf("me" to 33.34, "a" to 33.33, "b" to 33.33), s)
        assertEquals(100.0, s.values.sum(), 1e-6)
    }
    @Test fun splitsAmongChosenMembersOnly() {
        assertEquals(mapOf("a" to 450.0, "b" to 450.0), Ledger.expenseShares(x(900.0, "a", among = listOf("a", "b")), listOf("me", "a", "b")))
    }
    @Test fun exactSharesWin() {
        assertEquals(mapOf("me" to 700.0, "a" to 300.0), Ledger.expenseShares(x(1000.0, "me", shares = mapOf("me" to 700.0, "a" to 300.0)), listOf("me", "a", "b")))
    }
    @Test fun balancesPayerIsOwedOthersOwe() {
        val g = grp(listOf(x(3000.0, "me"), x(600.0, "a")))
        assertEquals(mapOf("me" to 1800.0, "a" to -600.0, "b" to -1200.0), Ledger.groupBalances(g))
        assertEquals(0.0, Ledger.groupBalances(g).values.sum(), 1e-6)
    }
    @Test fun settlementMovesMoneyBetweenTwoPeople() {
        val g = grp(listOf(x(3000.0, "me"), settle(1000.0, "b", "me")))
        assertEquals(mapOf("me" to 1000.0, "a" to -1000.0, "b" to 0.0), Ledger.groupBalances(g))
    }
    @Test fun settleUpUsesFewPaymentsAndClearsEveryone() {
        val net = mapOf("me" to 1800.0, "a" to -600.0, "b" to -1200.0)
        val t = Ledger.settleUp(net)
        assertEquals(listOf(Transfer("b", "me", 1200.0), Transfer("a", "me", 600.0)), t)
        val after = net.toMutableMap()
        for (p in t) { after[p.from] = after.getValue(p.from) + p.amount; after[p.to] = after.getValue(p.to) - p.amount }
        assertTrue(after.values.all { abs(it) < 0.001 })
    }
    @Test fun settleUpWithSeveralCreditors() {
        val t = Ledger.settleUp(mapOf("me" to 500.0, "a" to 500.0, "b" to -700.0, "c" to -300.0))
        assertEquals(1000.0, t.sumOf { it.amount }, 0.0)
        assertTrue(t.size <= 3)
    }
    @Test fun settleUpOnUnevenPaise() {
        val g = grp(listOf(x(100.0, "me")))
        val t = Ledger.settleUp(Ledger.groupBalances(g))
        assertEquals(66.66, t.sumOf { it.amount }, 0.005)
    }
    @Test fun totalsMyShareAndMemberSummary() {
        val g = grp(listOf(x(3000.0, "me"), x(600.0, "a", among = listOf("a", "me")), settle(500.0, "b", "me")))
        assertEquals(3600.0, Ledger.groupTotal(g), 0.0)
        assertEquals(1300.0, Ledger.myGroupShare(g), 0.0)
        assertEquals(
            MemberSummary(mapOf("me" to 3000.0, "a" to 600.0), mapOf("me" to 1300.0, "a" to 1300.0, "b" to 1000.0)),
            Ledger.memberSummary(g),
        )
    }
    @Test fun aSoloGroupIsAllYoursWithNothingToSettle() {
        val g = grp(listOf(x(1200.0, "me"), x(300.0, "me")), listOf("me"))
        assertEquals(1500.0, Ledger.myGroupShare(g), 0.0)
        assertEquals(emptyList<Transfer>(), Ledger.settleUp(Ledger.groupBalances(g)))
        val st = StateRules.emptyState().copy(groups = listOf(g))
        assertEquals(1500.0, Engine.expenses(st).filter { it.source == "group" }.sumOf { it.amount }, 0.0)
    }
    @Test fun knowsWhenAMemberIsInUse() {
        val g = grp(listOf(x(600.0, "a", among = listOf("a", "me"))))
        assertTrue(Ledger.memberInUse(g, "a"))
        assertFalse(Ledger.memberInUse(g, "b"))
    }
    @Test fun anExpenseInAGroupKeepsItsOwnCategory() {
        val g = com.lifora.app.model.ExpenseGroup(id = "g", name = "Trip", members = listOf(com.lifora.app.model.GroupMember(Ledger.ME, "You")), categoryId = "entertainment",
            expenses = listOf(GroupExpense("a", "2026-12-10", "Petrol", 300.0, Ledger.ME, categoryId = "transport"), GroupExpense("b", "2026-12-11", "Boat", 200.0, Ledger.ME)))
        assertEquals(mapOf("a" to "transport", "b" to "entertainment"), Engine.expenses(com.lifora.app.model.State(groups = listOf(g))).associate { it.id to it.categoryId })
    }

    @Test fun myShareCountsAsSpendingOnlyWhenTheGroupSays() {
        var st = StateRules.emptyState().copy(groups = listOf(grp(listOf(x(3000.0, "a")))))
        assertEquals(listOf(1000.0), Engine.expenses(st).filter { it.source == "group" }.map { it.amount })
        st = st.copy(groups = listOf(st.groups[0].copy(countMyShare = false)))
        assertFalse(Engine.expenses(st).any { it.source == "group" })
    }

    // describe('quick entry')
    @Test fun readsTitleAndAmountEitherWayRound() {
        assertEquals(QuickExpense("Dinner", 1800.0), Ledger.parseQuickExpense("Dinner 1800"))
        assertEquals(QuickExpense("dinner at hotel", 1800.0), Ledger.parseQuickExpense("1800 dinner at hotel"))
        assertEquals(QuickExpense("Petrol", 2500.0), Ledger.parseQuickExpense("Petrol 2.5k"))
        assertEquals(QuickExpense("Room", 4500.0), Ledger.parseQuickExpense("Room \u20B9 4,500"))
        assertEquals(QuickExpense("Hotel", 120000.0), Ledger.parseQuickExpense("Hotel 1.2 lakh"))
        assertEquals(QuickExpense("Bus for 4 people", 800.0), Ledger.parseQuickExpense("Bus for 4 people 800"))
        assertEquals(QuickExpense("Expense", 450.0), Ledger.parseQuickExpense("450"))
    }
    @Test fun refusesTextWithNoAmount() {
        assertNull(Ledger.parseQuickExpense("dinner"))
        assertNull(Ledger.parseQuickExpense("  "))
        assertNull(Ledger.parseQuickExpense("dinner 0"))
    }

    // describe('trading')
    private fun trade(
        id: String = "t", side: String = "long", exitPrice: Double? = null, exitDate: String? = null, fees: Double? = null,
        lastPrice: Double? = null, symbol: String = "TCS",
    ) = Trade(id = id, symbol = symbol, market = "stocks", side = side, qty = 10.0, entryPrice = 100.0, entryDate = "2026-11-01", createdAt = "2026-11-01",
        exitPrice = exitPrice, exitDate = exitDate, fees = fees, lastPrice = lastPrice)

    @Test fun longAndShortProfitAfterCharges() {
        assertEquals(180.0, Ledger.tradePnl(trade(exitPrice = 120.0, fees = 20.0))!!, 0.0)
        assertEquals(90.0, Ledger.tradePnl(trade(side = "short", exitPrice = 90.0, fees = 10.0))!!, 0.0)
        assertEquals(-100.0, Ledger.tradePnl(trade(side = "short", exitPrice = 110.0))!!, 0.0)
    }
    @Test fun openTradeUsesTheLastPriceOrNothingWithoutOne() {
        assertEquals(50.0, Ledger.tradePnl(trade(lastPrice = 105.0))!!, 0.0)
        assertNull(Ledger.tradePnl(trade()))
    }
    @Test fun closingPartOfATradeSplitsItAndKeepsChargesFair() {
        val r = Ledger.closeTrade(trade(fees = 20.0), 4.0, 130.0, "2026-12-01", 5.0, "new")
        val closed = r.closed
        val open = r.open!!
        assertEquals("new", closed.id); assertEquals(4.0, closed.qty, 0.0); assertEquals(130.0, closed.exitPrice!!, 0.0); assertEquals(13.0, closed.fees!!, 0.0)
        assertEquals("t", open.id); assertEquals(6.0, open.qty, 0.0); assertEquals(12.0, open.fees!!, 0.0)
        assertEquals(107.0, Ledger.tradePnl(closed)!!, 0.0)
    }
    @Test fun closingTheWholeTradeKeepsItsId() {
        val r = Ledger.closeTrade(trade(fees = 20.0, lastPrice = 99.0), 10.0, 90.0, "2026-12-01", 5.0, "new")
        assertNull(r.open)
        assertEquals("t", r.closed.id); assertEquals(90.0, r.closed.exitPrice!!, 0.0); assertEquals(25.0, r.closed.fees!!, 0.0); assertNull(r.closed.lastPrice)
    }
    @Test fun stats() {
        val s = Ledger.tradeStats(listOf(
            trade("1", exitPrice = 120.0, exitDate = "2026-11-20"),
            trade("2", exitPrice = 90.0, exitDate = "2026-12-02"),
            trade("3", exitPrice = 150.0, exitDate = "2026-12-05", symbol = "infy"),
            trade("4", lastPrice = 110.0),
            trade("5"),
        ))
        assertEquals(600.0, s.realized, 0.0)
        assertEquals(100.0, s.unrealized, 0.0)
        assertEquals(1, s.unpriced)
        assertEquals(2, s.openCount)
        assertEquals(2000.0, s.openInvested, 0.0)
        assertEquals(2.0 / 3, s.winRate, 1e-9)
        assertEquals(500.0, s.best, 0.0)
        assertEquals(-100.0, s.worst, 0.0)
        assertEquals(7.0, s.profitFactor, 0.0)
        assertEquals(listOf(MonthPnl("2026-11", 200.0), MonthPnl("2026-12", 400.0)), s.byMonth)
        assertEquals(SymbolStat("INFY", 500.0, 1), s.bySymbol[0])
    }
}
