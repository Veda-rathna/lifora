package com.lifora.app.domain

import com.lifora.app.model.Account
import com.lifora.app.model.Asset
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.NetWorthSnap
import com.lifora.app.model.Payment
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import com.lifora.app.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** networth.test.ts */
class NetWorthTest {
    private fun base(): State = StateRules.emptyState()
    private fun asset(type: String = "vehicle", purchaseDate: String? = null, purchasePrice: Double? = null, currentValue: Double? = null, noDepreciation: Boolean? = null) =
        Asset(id = "a", name = "A", type = type, purchaseDate = purchaseDate, purchasePrice = purchasePrice, currentValue = currentValue, noDepreciation = noDepreciation, createdAt = "2020-01-01")
    private fun acct(id: String, balance: Double, liability: Boolean = false, asOf: String = "2026-12-01", archived: Boolean? = null) =
        Account(id, id, if (liability) "loan" else "bank", balance, asOf, liability, archived, asOf)

    @Test fun addsEveryPart() {
        val st = base().copy(
            accounts = listOf(acct("b", 1000.0), acct("l", 300.0, true), acct("x", 99.0, archived = true)),
            savingsGoals = listOf(SavingsGoal("g", "g", 1.0, null, "#fff", listOf(Payment("1", "2026-01-01", 500.0), Payment("2", "2026-01-02", -100.0)), createdAt = "2026-01-01")),
            trades = listOf(Trade("t", "X", "stocks", "long", 10.0, 10.0, "2026-01-01", lastPrice = 12.0, createdAt = "2026-01-01")),
            people = listOf(
                MoneyPerson("p", "P", entries = listOf(PersonEntry("e", "2026-01-01", "lent", 200.0))),
                MoneyPerson("q", "Q", entries = listOf(PersonEntry("f", "2026-01-01", "borrowed", 50.0))),
            ),
            assets = listOf(asset("property", purchasePrice = 5000.0)),
        )
        val n = NetWorth.netWorth(st, "2026-12-16")
        assertEquals(NetWorth.Parts(1000.0, 400.0, 120.0, 200.0, 50.0, 5000.0, 300.0), n.parts)
        assertEquals(6720.0, n.assets, 0.0)
        assertEquals(350.0, n.liabilities, 0.0)
        assertEquals(6370.0, n.total, 0.0)
    }

    @Test fun doesNotDoubleCountAGoalKeptInAnAccount() {
        val st = base().copy(
            accounts = listOf(acct("b", 1000.0)),
            savingsGoals = listOf(SavingsGoal("g", "g", 1.0, null, "#fff", listOf(Payment("1", "2026-01-01", 500.0)), accountId = "b", createdAt = "2026-01-01")),
        )
        assertEquals(1000.0, NetWorth.netWorth(st, "2026-12-16").total, 0.0)
    }

    @Test fun countsAShortTradeAsProfitOrLossOnly() {
        val st = base().copy(trades = listOf(Trade("t", "X", "stocks", "short", 10.0, 100.0, "2026-01-01", lastPrice = 90.0, createdAt = "2026-01-01")))
        assertEquals(100.0, NetWorth.netWorth(st, "2026-12-16").parts.trading, 0.0)
    }

    @Test fun marksOldBalancesStale() {
        val st = base().copy(accounts = listOf(acct("b", 10.0, false, "2026-10-01"), acct("c", 10.0)))
        val r = NetWorth.netWorth(st, "2026-12-16").rows
        assertEquals(true, r.first { it.key == "b" }.stale)
        assertEquals(false, r.first { it.key == "c" }.stale)
    }

    private val car = asset(purchaseDate = "2024-01-01", purchasePrice = 100000.0)

    @Test fun depreciatesButNeverBelowZero() {
        val v = NetWorth.assetValue(car, "2026-01-01", true)
        assertTrue(v > 72000); assertTrue(v < 72500)
        assertTrue(NetWorth.assetValue(asset("electronics", "1990-01-01", 100.0), "2026-01-01", true) >= 0)
    }
    @Test fun keepsPropertyAtItsPrice() = assertEquals(500.0, NetWorth.assetValue(asset("property", "2010-01-01", 500.0), "2026-01-01", true), 0.0)
    @Test fun respectsNoDepreciationAndTheSetting() {
        assertEquals(100000.0, NetWorth.assetValue(car.copy(noDepreciation = true), "2026-01-01", true), 0.0)
        assertEquals(100000.0, NetWorth.assetValue(car, "2026-01-01", false), 0.0)
    }
    @Test fun usesCurrentValueFirst() = assertEquals(42.0, NetWorth.assetValue(car.copy(currentValue = 42.0), "2026-01-01", true), 0.0)
    @Test fun estimatedOnlyWhenGuessedFromAge() {
        assertTrue(NetWorth.isEstimated(car, true))
        assertFalse(NetWorth.isEstimated(car.copy(currentValue = 1.0), true))
        assertFalse(NetWorth.isEstimated(asset("property", "2010-01-01", 500.0), true))
        assertFalse(NetWorth.isEstimated(car, false))
    }

    @Test fun storesLastMonthOnce() {
        var st = base().copy(accounts = listOf(acct("b", 1000.0, false, "2026-11-15")))
        val s = NetWorth.snapshotIfDue(st, "2026-12-16")
        assertEquals("2026-11", s?.id); assertEquals(1000.0, s?.total!!, 0.0)
        st = st.copy(netWorthSnaps = st.netWorthSnaps + s)
        assertNull(NetWorth.snapshotIfDue(st, "2026-12-20"))
        assertEquals("2026-12", NetWorth.snapshotIfDue(st, "2027-01-02")?.id)
    }
    @Test fun storesNothingWithoutData() = assertNull(NetWorth.snapshotIfDue(base(), "2026-12-16"))
    @Test fun wrapsTheYear() {
        val st = base().copy(accounts = listOf(acct("b", 1.0)))
        assertEquals("2026-12", NetWorth.snapshotIfDue(st, "2027-01-05")?.id)
    }
    @Test fun buildsAnOrderedSeriesEndingWithTheLiveMonth() {
        fun mk(id: String, total: Double) = NetWorthSnap(id, "$id-01", total, total, 0.0)
        val st = base().copy(accounts = listOf(acct("b", 900.0)), netWorthSnaps = listOf(mk("2026-11", 800.0), mk("2026-09", 500.0), mk("2026-12", 1.0)))
        val s = NetWorth.monthlySeries(st, "2026-12-16")
        assertEquals(listOf("2026-09", "2026-11", "2026-12"), s.map { it.month })
        assertEquals(NetWorth.SeriesPoint("2026-12", 900.0, true), s[2])
        assertEquals(2, NetWorth.monthlySeries(st, "2026-12-16", 2).size)
    }

    @Test fun doesNotSaveLastMonthForABrandNewAccount() {
        var st = base().copy(accounts = listOf(Account("a", "Bank", "bank", 1000.0, "2026-12-10", false, null, "2026-12-10")))
        assertFalse(NetWorth.hadDataBefore(st, "2026-12-01"))
        assertNull(NetWorth.snapshotIfDue(st, "2026-12-16"))
        st = st.copy(accounts = listOf(st.accounts[0].copy(createdAt = "2026-11-20")))
        assertEquals("2026-11", NetWorth.snapshotIfDue(st, "2026-12-16")?.id)
    }
}
