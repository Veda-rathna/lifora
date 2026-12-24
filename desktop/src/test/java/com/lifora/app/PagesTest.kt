package com.lifora.app

import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import org.junit.Test

/** Every page, form and box opens; the pictures are in desktop/build/shots. */
class PagesTest {
    private fun Shot.page(name: String, go: () -> Unit) { onUi(go); settle(); save(name) }

    @Test fun pages() = Shot().use { s ->
        for ((name, go) in SHORTCUT_PAGES) s.page("page-" + name.lowercase()) { go(s.app) }
        for (f in listOf("bills", "repeats", "income", "accounts", "budgets", "owed", "goals", "trading", "expenses", "subs", "networth", "report")) s.page("money-$f") { s.app.go(Tab.MONEY, f) }
        for (f in listOf("insights", "balance", "goals", "timer", "review")) s.page("track-$f") { s.app.go(Tab.TRACK, f) }
        s.page("page-notifications") { s.app.go(Tab.NOTIFICATIONS) }
        for (f in listOf(null, "notifications", "general", "backup", "currency")) s.page("settings-$f") { s.app.go(Tab.HOME); s.app.go(Tab.SETTINGS, f) }
    }

    @Test fun boxes() = Shot().use { s ->
        for (k in AddKind.entries) { s.page("add-" + k.name.lowercase()) { s.app.add = k }; s.onUi { s.app.add = null }; s.settle(10) }
        for ((n, m) in listOf("search" to ShellModal.Search, "today" to ShellModal.Today, "quick" to ShellModal.Quick("Gym 6am daily"), "autoplan" to ShellModal.AutoPlan())) { s.page("box-$n") { s.app.modal = m }; s.onUi { s.app.modal = null }; s.settle(10) }
    }

    @Test fun rightClickOpensTheMenuOfARow() = Shot().use { s ->
        s.onUi { s.app.go(Tab.TASKS) }; s.settle(); s.click(560, 260, right = true); s.save("menu-row")
    }

    @Test fun firstScreenAndSmallWindow() {
        Shot(state = null).use { it.save("first") }
        Shot(720, 520).use { it.save("small-home"); it.page("small-money") { it.app.go(Tab.MONEY) } }
        Shot(1900, 1000).use { it.save("large-home"); it.page("large-calendar") { it.app.go(Tab.CALENDAR) }; it.page("large-money") { it.app.go(Tab.MONEY) } }
    }
}
