package com.lifora.app.ui.shell

import com.lifora.app.ui.add.INSIDE
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.lifora.app.domain.Inbox
import com.lifora.app.ui.add.ITEMS
import com.lifora.app.ui.add.MONEY_ITEMS
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.settings.FILLER
import com.lifora.app.ui.settings.wordsOf
import com.lifora.app.ui.track.PROGRESS

/** A page or an action of the app itself that Search finds by its name or by other [words] for it. */
internal class Finding(val label: String, val sub: String, val icon: ImageVector, val words: String, val page: Boolean = true, val open: (AppController) -> Unit)

/** The app's own pages and actions for Search. They come from the lists the menus use, so a new page is found without more work; FinderTest asks for its everyday words. */
internal object Finder {
    /** What people call a page of Money, by its section id. */
    val MONEY_WORDS = mapOf(
        "overview" to "money cash flow finance", "expenses" to "spending spent spend cost", "report" to "expenses spending month summary analysis chart", "bills" to "upcoming due pay payments rent electricity emi autopay",
        "repeats" to "repeating expenses monthly rent emi", "subs" to "netflix streaming renew trial", "budgets" to "limit spending", "income" to "salary earnings pay rent business",
        "received" to "money gift refund cashback", "accounts" to "bank cash wallet card loan balance", "networth" to "wealth total own owe assets loan", "goals" to "savings goal save money emergency fund",
        "owed" to "debt lent borrowed loan people owe friends lend", "groups" to "split shared trip friends expenses", "trading" to "stocks shares trades invest investment profit",
    )
    /** What people call a list of tasks. "Hidden" ones are not here: they are behind the lock. */
    val TASK_WORDS = mapOf(
        Inbox.TAB_INBOX to "sort unsorted", Inbox.TAB_WAITING to "later follow up", Inbox.TAB_SOMEDAY to "later maybe ideas",
        Inbox.TAB_PLANS to "schedule study course", Inbox.TAB_DONE to "finished completed history", Inbox.TAB_ARCHIVED to "old",
    )
    private val PROGRESS_WORDS = mapOf("review" to "weekly progress", "balance" to "life areas progress", "insights" to "statistics stats trends analysis progress")
    private val PLACE_WORDS = mapOf(
        Place.HABITS to "routine daily streak check", Place.GOALS to "target dream aim", Place.FOCUS to "timer pomodoro concentrate stopwatch", Place.PROGRESS to "review statistics",
        Place.ASSETS to "assets asset bike car appliance service maintenance warranty ac", Place.RENEWALS to "insurance licence license passport puc expiry expire documents", Place.SETTINGS to "options preferences",
    )

    /** Money's pages under the names they are looked for: "Upcoming" says nothing away from its tab. */
    val money: List<Finding> = MONEY_VIEWS.map { (view, name) ->
        val label = when (view) { "overview" -> "Money overview"; "bills" -> "Bills"; "repeats" -> "Repeating expenses"; "received" -> "Received money"; "report" -> "Spending report"; "owed" -> "Money owed"; else -> name }
        Finding(label, "Money", Tab.MONEY.icon, MONEY_WORDS[view].orEmpty()) { it.go(Tab.MONEY, view) }
    }

    private val all: List<Finding> = listOf(
        Finding("Home", "", Tab.HOME.icon, "today start") { it.go(Tab.HOME) },
        Finding("Calendar", "", Tab.CALENDAR.icon, "schedule week month day events event") { it.go(Tab.CALENDAR) },
        Finding("Tasks", "", Tab.TASKS.icon, "to do todo list work") { it.go(Tab.TASKS, Inbox.TAB_ACTIVE) },
        Finding(Tab.NOTIFICATIONS.label, "", Tab.NOTIFICATIONS.icon, "bell alerts messages") { it.go(Tab.NOTIFICATIONS) },
    ) + Place.entries.map { p -> Finding(p.label, "", p.icon, PLACE_WORDS[p].orEmpty()) { it.open(p) } } +
        money +
        TASK_WORDS.map { (list, words) -> Finding(list.replaceFirstChar { it.uppercase() }, "Tasks", Tab.TASKS.icon, "$words tasks") { it.go(Tab.TASKS, list) } } +
        PROGRESS.map { (view, name) -> Finding(name, "Progress", Place.PROGRESS.icon, PROGRESS_WORDS[view].orEmpty()) { it.go(Tab.TRACK, view) } } +
        Finding("Today's summary", "Open", Icons.Outlined.WbSunny, "brief morning day", page = false) { it.modal = ShellModal.Today } +
        Finding("Auto-plan", "Plan your tasks into free time", Icons.Outlined.AutoAwesome, "autoplan schedule arrange spread organise organize", page = false) { it.modal = ShellModal.AutoPlan() } +
        (ITEMS + MONEY_ITEMS + INSIDE).distinctBy { it.kind }.map { i ->
            val name = when (i.kind) { AddKind.TEMPLATE -> "Add from template"; AddKind.IMPORT -> i.title; else -> "Add ${i.title.lowercase()}" }
            Finding(name, i.sub, Icons.Outlined.Add, "new create", page = false) { it.add = i.kind }
        }

    /** The best pages and actions for [q]: called so, then only meant by it. */
    fun find(q: String, most: Int = 3): List<Finding> {
        val typed = wordsOf(q)
        val terms = typed.filter { it !in FILLER }.ifEmpty { typed }
        if (terms.isEmpty()) return emptyList()
        return all.mapNotNull { f ->
            val name = wordsOf(f.label)
            fun fits(words: List<String>) = terms.all { t -> words.any { it.startsWith(t) } }
            val rank = if (name == terms) 0 else if (name.first().startsWith(terms.first()) && fits(name)) 1 else if (fits(name)) 2 else if (terms.all { it.length > 2 } && fits(name + wordsOf(f.words))) 3 else return@mapNotNull null
            rank to f
        }.sortedBy { it.first }.map { it.second }.take(most)
    }
}
