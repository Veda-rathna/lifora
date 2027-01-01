package com.lifora.app.domain

import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupExpense
import com.lifora.app.model.GroupMember
import com.lifora.app.model.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    private fun style(code: String) = MoneyStyle.of(code)
    /** Plain spaces, so that the expected texts can be read. */
    private fun String.sp() = replace('\u00a0', ' ')

    @Test fun `every currency in use is there once`() {
        assertEquals(Currencies.ALL.size, Currencies.ALL.map { it.code }.toSet().size)
        assertTrue("${Currencies.ALL.size}", Currencies.ALL.size >= 150)
        for (c in Currencies.ALL) { assertTrue(c.code, c.code.matches(Regex("[A-Z]{3}")) && c.name.isNotBlank() && c.symbol.isNotBlank() && c.digits in 0..3) }
        // every country with money of its own is covered
        for (cc in java.util.Locale.getISOCountries()) {
            runCatching { java.util.Currency.getInstance(java.util.Locale("", cc))?.currencyCode }.getOrNull() ?: continue
            assertNotNull("$cc has no currency", Currencies.ofCountry(cc))
        }
    }

    @Test fun `decimals follow the standard`() {
        val own = setOf("SLE", "XCG", "ZWG", "MRU", "STN", "VES")
        for (c in Currencies.ALL) if (c.code !in own) runCatching { java.util.Currency.getInstance(c.code) }.getOrNull()?.let {
            assertEquals(c.code, it.defaultFractionDigits, c.digits)
        }
    }

    @Test fun `amounts are written the way of the currency`() {
        val n = 1234567.5
        val want = mapOf(
            "INR" to "₹12,34,567.50", "USD" to "$1,234,567.50", "EUR" to "€1,234,567.50", "JPY" to "¥1,234,568", "KWD" to "KWD 1,234,567.500",
            "SEK" to "1 234 567,50 kr", "BRL" to "R$1.234.567,50", "CHF" to "CHF 1’234’567.50", "VND" to "1.234.568 ₫", "LKR" to "Rs 1,234,567.50", "AED" to "AED 1,234,567.50",
        )
        for ((c, t) in want) assertEquals(t, style(c).format(n).sp())
        assertEquals("₹500", style("INR").format(500.0)); assertEquals("-₹500", style("INR").format(-500.0)); assertEquals("—", style("INR").format(null))
        assertEquals("₹0", style("INR").format(0.0)); assertEquals("₹0.00", style("INR").format(-0.001))
        assertEquals("-500 kr", style("NOK").format(-500.0).sp())
        assertEquals("XYZ 5", style("XYZ").format(5.0).sp())
    }

    @Test fun `the person's own choices win`() {
        val s = Settings(currency = "EUR", moneySign = "code", moneyPlace = "after", moneyNumbers = "dot", moneyDecimals = "always")
        assertEquals("1.200,00 EUR", s.money.format(1200.0).sp())
        assertEquals("€1,201", Settings(currency = "EUR", moneyDecimals = "never").money.format(1200.5))
        assertEquals("12,00,000", Settings(moneySign = "symbol", moneyNumbers = "indian").money.plain(1200000.0))
        assertEquals("€1,200", Settings(currency = "EUR", moneyNumbers = "nonsense").money.format(1200.0))
    }

    @Test fun `short amounts`() {
        assertEquals("₹12.5L", style("INR").short(1250000.0)); assertEquals("₹3Cr", style("INR").short(3e7))
        assertEquals("$1.3M", style("USD").short(1250000.0)); assertEquals("$2.5B", style("USD").short(2.5e9)); assertEquals("$150K", style("USD").short(150000.0))
        assertEquals("1,5M kr", style("SEK").short(1.5e6).sp())
    }

    @Test fun `reads what is typed`() {
        val inr = style("INR"); val brl = style("BRL"); val kwd = style("KWD")
        for ((t, v) in listOf("1200" to 1200.0, "1,200" to 1200.0, "1,20,000" to 120000.0, "12,50" to 12.5, "12.50" to 12.5, "1,200.5" to 1200.5, "12." to 12.0, "-5" to -5.0)) assertEquals(t, v, inr.read(t))
        for ((t, v) in listOf("1200" to 1200.0, "1.200" to 1200.0, "1.200,5" to 1200.5, "12,50" to 12.5, "12.50" to 12.5, "1.234.567" to 1234567.0)) assertEquals(t, v, brl.read(t))
        assertEquals(1.255, kwd.read("1.255")); assertEquals(1.26, inr.read("1.256"))
        for (t in listOf("", "-", ".", "1.2.3")) assertNull(t, inr.read(t))
    }

    @Test fun `what an amount box shows is read back the same`() {
        for (c in Currencies.ALL) for (n in listOf(0.5, 99.0, 1234.5, 1234567.0, 1234567.25)) {
            val m = MoneyStyle(c)
            assertEquals("${c.code} raw", n, m.read(m.raw(n))); assertEquals("${c.code} plain", n, m.read(m.plain(n)))
        }
    }

    @Test fun `finds the currency's own marks in a sentence`() {
        fun amount(code: String, t: String) = Quick.findAmount(t, style(code))?.amount
        assertEquals(20.0, amount("USD", "Lunch $20")); assertEquals(20.0, amount("USD", "US$20 lunch")); assertEquals(20.0, amount("USD", "lunch 20 dollars at 5")); assertEquals(1500.0, amount("USD", "rent usd 1,500"))
        assertEquals(12.5, amount("EUR", "Coffee €12.50")); assertEquals(12.5, amount("SEK", "Coffee 12,50 kr")); assertEquals(1200.0, amount("BRL", "R$ 1.200 aluguel"))
        assertEquals(50.0, amount("AED", "Taxi AED 50")); assertEquals(50.0, amount("AED", "Taxi 50 dirhams")); assertEquals(500.0, amount("ZAR", "Fuel R500")); assertEquals(500.0, amount("LKR", "Rs. 500 bus"))
        assertEquals("Lunch", Quick.findAmount("Lunch $20", style("USD"))?.rest)
        // another currency's sign is not taken for one's own
        assertNull(amount("INR", "Lunch $20"))
        // a code that is also a word counts in capitals only
        assertEquals("try pushups", Quick.findAmount("try 20 pushups", style("TRY"))?.rest); assertEquals("pushups", Quick.findAmount("TRY 20 pushups", style("TRY"))?.rest)
        assertEquals(QuickExpense("Dinner", 18.5), Ledger.parseQuickExpense("Dinner €18.50", style("EUR")))
        assertEquals("Expense · $20 · 2026-12-18", Quick.summarize(Parsed.Expense(amount = 20.0, date = "2026-12-18", categoryId = null, note = ""), style("USD")))
    }

    @Test fun `search by code name sign and country`() {
        fun codes(q: String) = Currencies.search(q).map { it.code }
        assertEquals("USD", codes("usd").first()); assertEquals("INR", codes("indian").first()); assertTrue("EUR" in codes("germany")); assertTrue("PLN" in codes("zloty"))
        assertTrue("AED" in codes("united arab")); assertTrue("INR" in codes("₹")); assertTrue(codes("dollar").size > 15); assertTrue(codes("qqq").isEmpty())
        assertEquals("INR", Currencies.ofCountry("in")?.code); assertNull(Currencies.ofCountry("")); assertNull(Currencies.ofCountry("ZZ"))
    }

    @Test fun `starts with the currency of the person's country`() {
        fun guess(zone: String?, vararg regions: String?, sim: String? = null) = Currencies.guess(sim, regions.toList(), zone)?.code
        assertEquals("the SIM card comes first, also on a trip", "INR", guess("Asia/Dubai", "US", sim = "in"))
        assertEquals("GBP", guess("Asia/Kolkata", "GB")) // a region somebody chose
        assertEquals("nobody chose a region", "INR", guess("Asia/Calcutta", "US")); assertEquals("INR", guess("Asia/Kolkata", null, "")); assertEquals("INR", guess("Asia/Kolkata", "US", "FR"))
        assertEquals("USD", guess("America/New_York", "US", "FR")); assertEquals("USD", guess("UTC", "US")); assertEquals("INR", guess("UTC", "US", "IN"))
        assertEquals("EUR", guess("Europe/Berlin", "US")); assertEquals("SEK", guess("Europe/Stockholm", null)); assertEquals("LKR", guess("Asia/Colombo", "US", sim = ""))
        assertNull(guess("UTC")); assertNull(guess(null, "ZZ"))
    }

    @Test fun `time zones name their country`() {
        for ((z, c) in listOf("Asia/Kolkata" to "IN", "Asia/Calcutta" to "IN", "America/Argentina/Buenos_Aires" to "AR", "Europe/Kiev" to "UA", "US/Pacific" to "US")) assertEquals(z, c, Zones.country(z))
        for (z in listOf("UTC", "", "GMT+05:30", "Asia", "IN", null)) assertNull("$z", Zones.country(z))
    }

    @Test fun `stored reminder texts get the currency`() {
        // the year is only written when it is not this year
        val saved = Dates.clock
        Dates.clock = { java.time.LocalDate.of(2026, 12, 18) }
        try { assertEquals("$499 due on 22 Dec", style("USD").inSentence("499 due on 2026-12-22")) } finally { Dates.clock = saved }
        assertEquals("Spent €120 of €100", style("EUR").inSentence("Spent 120 of 100"))
        assertEquals("Cement needs service", style("EUR").inSentence("Cement needs service"))
    }

    @Test fun `three decimals add up in a group`() {
        val g = ExpenseGroup(id = "g", name = "Trip", members = listOf(GroupMember(Ledger.ME, "You"), GroupMember("a", "Ali")), expenses = listOf(GroupExpense("x", "2026-12-18", "Tea", 1.255, Ledger.ME, "expense")), createdAt = "2026-12-18")
        val s = Ledger.expenseShares(g.expenses[0], listOf(Ledger.ME, "a"))
        assertEquals(1.255, s.values.sum(), 1e-9)
        assertEquals(0.627, Ledger.groupBalances(g).getValue(Ledger.ME), 1e-9)
        // two decimals are still split in hundredths
        assertEquals(listOf(33.34, 33.33, 33.33), Ledger.expenseShares(g.expenses[0].copy(amount = 100.0), listOf(Ledger.ME, "a", "b")).values.toList())
    }
}
