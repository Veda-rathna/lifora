package com.lifora.app.ui.shell

import com.lifora.app.ui.add.AddItem
import com.lifora.app.domain.Edition
import com.lifora.app.ui.money.MONEY_INSIDE
import com.lifora.app.domain.Todo
import com.lifora.app.ui.add.INSIDE
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.lifora.app.domain.Inbox
import com.lifora.app.ui.add.ITEMS
import com.lifora.app.ui.add.MONEY_ITEMS
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.settings.FILLER
import com.lifora.app.ui.settings.wordsOf
import com.lifora.app.ui.track.GOAL_TABS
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
        Inbox.TAB_INBOX to "inbox unsorted", Inbox.TAB_WAITING to "later follow up", Inbox.TAB_SOMEDAY to "later maybe ideas",
        Inbox.TAB_PLANS to "schedule study course", Inbox.TAB_DONE to "finished completed history", Inbox.TAB_ARCHIVED to "old",
    )
    private val PROGRESS_WORDS = mapOf("review" to "weekly progress", "insights" to "life areas balance score statistics stats trends analysis progress")
    private val GOAL_WORDS = mapOf("bucket" to "wish wishes dreams someday life list goals", "top" to "top 3 5 10 five ten favourite favorite best ranking ranked priorities list goals")
    private val PLACE_WORDS = mapOf(
        Place.HABITS to "routine daily streak check", Place.GOALS to "target dream aim", Place.FOCUS to "timer pomodoro concentrate stopwatch", Place.PROGRESS to "review statistics",
        Place.ASSETS to "assets asset vehicle vehicles bike car appliance service maintenance warranty ac", Place.RENEWALS to "insurance licence license passport puc expiry expire documents", Place.SETTINGS to "options preferences",
    )

    /** Money's pages, and what stands on them under a heading or behind a button. */
    val money: List<Finding> get() = (MONEY_VIEWS + MONEY_INSIDE.map { it.id to it.label }).map { (id, name) ->
        val page = MONEY_INSIDE.find { it.id == id }?.page?.let { p -> MONEY_VIEWS.first { it.first == p }.second }
        Finding(if (id == "overview") "Money overview" else name, if (Edition.money) page.orEmpty() else if (page != null) "Money, $page" else "Money", Tab.MONEY.icon, MONEY_WORDS[id].orEmpty()) { it.go(Tab.MONEY, id) }
    }

    /** All there is in the app Money. */
    private val inMoney: List<Finding> get() = money + Finding(Tab.NOTIFICATIONS.label, "", Tab.NOTIFICATIONS.icon, "bell alerts messages") { it.go(Tab.NOTIFICATIONS) } +
        Finding(Place.SETTINGS.label, "", Place.SETTINGS.icon, PLACE_WORDS[Place.SETTINGS].orEmpty()) { it.open(Place.SETTINGS) } + SUMMARY + (MONEY_ITEMS + INSIDE.filter { it.kind == AddKind.SUB || it.kind == AddKind.RECEIVED }).map(::adding)
    private val SUMMARY = Finding("Today's summary", "Open", Icons.Outlined.WbSunny, "brief morning day", page = false) { it.modal = ShellModal.Today }
    private fun adding(i: AddItem): Finding {
        val name = when (i.kind) { AddKind.TEMPLATE -> "Add from template"; AddKind.IMPORT -> i.title; else -> "Add ${i.title.lowercase()}" }
        return Finding(name, i.sub, Icons.Outlined.Add, "new create", page = false) { it.add = i.kind }
    }

    private val all: List<Finding> = listOf(
        Finding("Home", "", Tab.HOME.icon, "today start") { it.go(Tab.HOME) },
        Finding("Calendar", "", Tab.CALENDAR.icon, "schedule week month day events event") { it.go(Tab.CALENDAR) },
        Finding("Tasks", "", Tab.TASKS.icon, "to do todo list work") { it.go(Tab.TASKS, Inbox.TAB_ACTIVE) },
        Finding(Tab.NOTIFICATIONS.label, "", Tab.NOTIFICATIONS.icon, "bell alerts messages") { it.go(Tab.NOTIFICATIONS) },
    ) + Place.entries.map { p -> Finding(p.label, "", p.icon, PLACE_WORDS[p].orEmpty()) { it.open(p) } } +
        money +
        TASK_WORDS.map { (list, words) -> Finding(if (list == Inbox.TAB_INBOX) Todo.SORT.title else list.replaceFirstChar { it.uppercase() }, "Tasks", Tab.TASKS.icon, "$words tasks") { it.go(Tab.TASKS, list) } } +
        PROGRESS.map { (view, name) -> Finding(name, "Progress", Place.PROGRESS.icon, PROGRESS_WORDS[view].orEmpty()) { it.go(Tab.TRACK, view) } } +
        GOAL_TABS.drop(1).map { (view, name) -> Finding(name, "Goals", Place.GOALS.icon, GOAL_WORDS[view].orEmpty()) { it.go(Tab.TRACK, view) } } +
        SUMMARY +
        Finding("Auto-plan", "Plan your tasks into free time", Icons.Outlined.AutoAwesome, "autoplan schedule arrange spread organise organize", page = false) { it.modal = ShellModal.AutoPlan() } +
        Finding("Day types", "College day, free day and others", Icons.Outlined.EventNote, "kind of day work holiday busy hours college free routine", page = false) { it.modal = ShellModal.DayTypes() } +
        (ITEMS + MONEY_ITEMS + INSIDE).distinctBy { it.kind }.map(::adding)

    /** The best pages and actions for [q]: called so, then only meant by it. */
    fun find(q: String, most: Int = 3): List<Finding> {
        val typed = wordsOf(q)
        val terms = typed.filter { it !in FILLER }.ifEmpty { typed }
        if (terms.isEmpty()) return emptyList()
        return (if (Edition.money) inMoney else all).mapNotNull { f ->
            val name = wordsOf(f.label)
            fun fits(words: List<String>) = terms.all { t -> words.any { it.startsWith(t) } }
            val rank = if (name == terms) 0 else if (name.first().startsWith(terms.first()) && fits(name)) 1 else if (fits(name)) 2 else if (terms.all { it.length > 2 || it[0].isDigit() } && fits(name + wordsOf(f.words))) 3 else return@mapNotNull null
            rank to f
        }.sortedBy { it.first }.map { it.second }.take(most)
    }
}
