package com.lifora.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TipsTest {
    @Test
    fun entryCountMatchesWebTips() {
        // The 29 of remember-app/src/tips.ts, plus money-accounts and money-repeats (not on the web).
        assertEquals(31, Tips.TIPS.size)
    }

    @Test
    fun homeTodayTipMatchesWeb() {
        val tip = Tips.TIPS.getValue("home-today")
        assertEquals("Nothing due today", tip.title)
        assertEquals("Things due today show up here. Add a task or a bill and Lifora reminds you.", tip.text)
        assertEquals("Pay electricity bill on the 10th", tip.example)
        assertEquals("check", tip.icon)
        assertEquals("New task", tip.actionLabel)
    }

    @Test
    fun searchTipKeepsEscapedQuotesAsPlainText() {
        val tip = Tips.TIPS.getValue("search")
        assertEquals("Nothing found", tip.title)
        assertEquals("Try a shorter word, or type a sentence like 'Petrol 500' to add it.", tip.text)
        assertEquals(null, tip.actionLabel)
    }

    @Test
    fun moneyNetworthExampleMatchesWeb() {
        val tip = Tips.TIPS.getValue("money-networth")
        assertEquals("See what you own and owe", tip.title)
        assertEquals("Savings account 1,85,000", tip.example)
        assertEquals("New account", tip.actionLabel)
    }
}
