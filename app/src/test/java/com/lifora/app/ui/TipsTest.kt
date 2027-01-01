package com.lifora.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TipsTest {
    @Test
    fun entryCountMatchesWebTips() {
        // The 29 of remember-app/src/tips.ts without the five of pages that are now part of another one, plus money-accounts, bucket and top-lists (not on the web).
        assertEquals(27, Tips.TIPS.size)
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
    fun moneyReceivedExampleMatchesWeb() {
        val tip = Tips.TIPS.getValue("money-received")
        assertEquals("No received money yet", tip.title)
        assertEquals("Dad sent me 5,000", tip.example)
        assertEquals("Add received money", tip.actionLabel)
    }
}
