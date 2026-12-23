package com.lifora.app

import com.lifora.app.data.Session
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Presses every button of every page with the mouse, then every button of the box it opened. A button must do something, nothing may break, and
 * Escape must close each box. Of buttons that differ only in the name of their row, two are pressed. The found problems are written to build/buttons-*.txt.
 * LIFORA_BUTTONS=money,tasks presses only those pages; LIFORA_BUTTONS=all presses them all (about ten minutes).
 */
class EveryButtonTest {
    // LIFORA_BUTTONS_SIZE=760x560 presses what a small window shows
    private val size = (System.getenv("LIFORA_BUTTONS_SIZE") ?: "1240x1700").split('x').map { it.toInt() }
    private val bar = if (size[0] >= 1000) 235f else 70f
    private val only = System.getenv("LIFORA_BUTTONS")

    // these open a box of the system or the browser
    private val outside = Regex("(?i)download|export|restore from|attach|add file|photo|google|drive|browser|privacy|erase|choose file|choose a csv|import a file|minimi|maximi|restore|close window|^close$|quit|play sound|microphone|speak")
    private val places: List<Pair<String, (com.lifora.app.ui.shell.AppController) -> Unit>> = buildList {
        for ((name, go) in SHORTCUT_PAGES) add(name.lowercase() to go)
        for (f in listOf("expenses", "report", "bills", "subs", "budgets", "income", "received", "accounts", "networth", "goals", "owed", "groups", "trading")) add("money-$f" to { it.go(Tab.MONEY, f) })
        for (f in listOf("insights", "balance")) add("progress-$f" to { it.go(Tab.TRACK, f) })
        add("notifications" to { it.go(Tab.NOTIFICATIONS) })
        for (f in listOf("general", "notifications", "planning", "areas", "categories", "templates", "currency", "backup")) add("settings-$f" to { it.go(Tab.SETTINGS, f) })
        // one asset, account and group opened from their lists
        add("one-asset" to { it.go(Tab.ASSETS, it.state.assets.first().id) })
        add("one-account" to { it.go(Tab.MONEY, it.state.accounts.first().id) })
        add("one-group" to { it.go(Tab.MONEY, it.state.groups.first().id) })
        // the bar at the side, the forms of the Add menu and the shell's own boxes
        add("bar" to { it.go(Tab.HOME) })
        for (k in AddKind.entries) add("add-" + k.name.lowercase() to { it.add = k })
        add("box-search" to { it.modal = ShellModal.Search }); add("box-today" to { it.modal = ShellModal.Today }); add("box-autoplan" to { it.modal = ShellModal.AutoPlan() })
    }

    @Test fun everyButton() {
        val all = places.filter { (n, _) -> if (only == null) n in setOf("focus", "goals", "renewals") else only == "all" || n in only.split(',') }
        val bad = mutableListOf<String>()
        for ((name, go) in all) try { page(name, go, bad) } catch (e: Throwable) { bad += "$name broke after \"$last\": ${e.stackTraceToString().lines().take(3).joinToString(" ") { it.take(160) }}"; e.printStackTrace() }
        java.io.File("build/buttons-${size[0]}-${(only ?: "few").take(40)}.txt").writeText(bad.joinToString("\n"))
        println("$presses presses")
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    private var last = ""
    private var presses = 0

    /** "More actions for Gym" and "More actions for Site report" are one kind. */
    private fun kind(name: String, names: Set<String>): String { var k = name; for (n in names) k = k.replace(n, "*"); return k.replace(Regex("[0-9]+"), "0").replace(Regex("\\*.*"), "*").take(40) }

    private fun page(name: String, go: (com.lifora.app.ui.shell.AppController) -> Unit, bad: MutableList<String>) {
        var s = Shot(size[0], size[1], .4f)
        var look = Look(s)
        val start = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        fun store() = (s.session.auth.value as Session.Auth.SignedIn).store
        val names = (start.tasks.map { it.title } + start.habits.map { it.name } + start.goals.map { it.name } + start.assets.map { it.name } + start.subscriptions.map { it.name } + start.renewals.map { it.title } +
            start.people.map { it.name } + start.groups.map { it.name } + start.accounts.map { it.name } + start.budgets.map { it.name } + start.incomes.map { it.name } + start.savingsGoals.map { it.name } + start.schedules.map { it.title } +
            start.categories.map { it.name } + start.lifeAreas.orEmpty().map { it.name }).filter { it.length > 2 }.sortedByDescending { it.length }.toSet()
        fun rest(n: Int = 14) = s.quick(n)
        fun closeAll(where: String) {
            var n = 0
            while (look.layers > 0 && n++ < 6) { s.key(java.awt.event.KeyEvent.VK_ESCAPE); rest() }
            if (look.layers > 0) { bad += "$name: Escape does not close $where"; throw IllegalStateException("stuck") }
        }
        fun home() { s.onUi { store().update { start }; s.app.add = null; s.app.modal = null; go(s.app) }; rest(20) }
        fun press(b: Look.Button) { last = b.name; presses++; s.click(b.box.center.x.toInt(), b.box.center.y.toInt(), frames = 0); rest() }
        fun list(layer: Int) = look.buttons().filter { it.layer == layer && it.enabled && !it.field && !it.chosen && it.box.width > 2 && it.box.height > 2 && it.box.center.y < s.height - 2 && it.box.center.y > 0 && !outside.containsMatchIn(it.name) && (layer > 0 || (it.box.left < bar) == (name == "bar")) }
        fun some(l: List<Look.Button>): List<Look.Button> { val seen = HashMap<String, Int>(); return l.filter { (seen.merge(kind(it.name, names), 1, Int::plus) ?: 1) <= 2 } }

        home()
        // a form is itself the first box
        val base = look.layers
        val done = HashSet<String>()
        for (b in some(list(base))) {
            home()
            fun find() = list(base).filter { it.name == b.name }.minByOrNull { (it.box.center - b.box.center).getDistance() }
            // a tab or a timer that was changed keeps its choice: then from a new start
            val now = find() ?: run { s.close(); s = Shot(size[0], size[1], .4f); look = Look(s); home(); find() } ?: continue
            val before = look.words() to s.onUi { store().state.value }
            press(now)
            val top = look.layers
            if (top <= base) { if (look.words() to s.onUi { store().state.value } == before) bad += "$name: \"${b.name}\" does nothing" ; continue }
            // the box: each of its buttons once in the whole run of this page
            val inside = some(list(top)).filter { done.add(kind(b.name, names).take(18) + ">" + kind(it.name, names)) }
            for (x in inside) {
                if (look.layers != top) { closeAll("\"${b.name}\""); home(); val again = list(base).firstOrNull { it.name == b.name } ?: break; press(again); if (look.layers != top) break }
                val y = list(top).firstOrNull { it.name == x.name } ?: continue
                val was = look.words() to s.onUi { store().state.value }
                press(y)
                if (look.words() to s.onUi { store().state.value } == was) bad += "$name: \"${b.name}\" > \"${x.name}\" does nothing"
                if (look.layers > top) { s.key(java.awt.event.KeyEvent.VK_ESCAPE); rest(); if (look.layers > top) { bad += "$name: \"${b.name}\" > \"${x.name}\": Escape does not go back"; closeAll(x.name) } }
            }
            closeAll("\"${b.name}\"")
        }
        s.close()
    }
}
