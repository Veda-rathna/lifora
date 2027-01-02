package com.lifora.app.ui

import com.lifora.app.ui.money.MONEY_INSIDE
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.settings.findSettings
import com.lifora.app.ui.shell.Finder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search knows the app's own pages: by their names, and by the words people use for them. */
class FinderTest {
    @Test fun everydayWordsLeadToThePage() {
        // the words for money lead nowhere in Lifora
        for (t in listOf("budget", "trading", "net worth", "salary", "stocks", "new expense", "loan")) assertEquals(t, emptyList<String>(), Finder.find(t).map { it.label })
        for ((typed, page) in listOf(
            "inbox" to "To sort", "habits" to "Habits", "auto-plan" to "Auto-plan", "autoplan" to "Auto-plan",
            "timer" to "Focus", "car" to "Assets", "asset" to "Assets", "insurance" to "Renewals", "where is my calendar" to "Calendar", "todo" to "Tasks",
            "bucket list" to "Bucket list", "top 5" to "Top lists", "add habit" to "Add habit",
        )) assertEquals(typed, page, Finder.find(typed).firstOrNull()?.label)
        com.lifora.app.inMoney { for ((typed, page) in listOf("budget" to "Budgets", "trading" to "Trading", "net worth" to "Net worth", "groups" to "Groups", "salary" to "Income", "stocks" to "Trading", "new expense" to "Add expense")) assertEquals(typed, page, Finder.find(typed).firstOrNull()?.label)
        assertTrue("loan", Finder.find("loan").map { it.label }.containsAll(listOf("Accounts", "Net worth", "Owed and shared"))) }
        assertTrue("dark mode", findSettings("dark mode").any { it.label == "Light or dark" })
    }

    @Test fun nothingIsFoundForNothing() {
        assertEquals(emptyList<String>(), Finder.find(" ").map { it.label })
        assertEquals(emptyList<String>(), Finder.find("ramesh house").map { it.label })
    }

    @Test fun everyMoneyPageHasItsWords() = assertEquals((MONEY_VIEWS.map { it.first } + MONEY_INSIDE.map { it.id }).toSet(), Finder.MONEY_WORDS.keys)
}
