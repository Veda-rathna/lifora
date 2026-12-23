package com.lifora.app

import com.lifora.app.data.Session
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Presses every button of every page with the mouse, then every button of the box it opened. A button must do something, nothing may break, and
 * Escape must close each box. Of buttons that differ only in the name of their row, two are pressed. The found problems are written to build/buttons-*.txt.
 * LIFORA_BUTTONS=money,tasks presses only those pages; LIFORA_BUTTONS=all presses them all (about ten minutes).
 */
class EveryButtonTest {
    private val only = System.getenv("LIFORA_BUTTONS")

    // these open a box of the system or the browser
    private val outside = Regex("(?i)download|export|restore from|attach|add file|photo|google|drive|browser|privacy|erase|choose file|import a file|minimi|maximi|restore|close window|^close$|quit|play sound|microphone|speak")
    private val places: List<Pair<String, (com.lifora.app.ui.shell.AppController) -> Unit>> = buildList {
        for ((name, go) in SHORTCUT_PAGES) add(name.lowercase() to go)
        for (f in listOf("expenses", "report", "bills", "subs", "budgets", "income", "received", "accounts", "networth", "goals", "owed", "groups", "trading")) add("money-$f" to { it.go(Tab.MONEY, f) })
        for (f in listOf("insights", "balance")) add("progress-$f" to { it.go(Tab.TRACK, f) })
        add("notifications" to { it.go(Tab.NOTIFICATIONS) })
        for (f in listOf("general", "notifications", "planning", "areas", "categories", "templates", "currency", "backup")) add("settings-$f" to { it.go(Tab.SETTINGS, f) })
    }

    @Test fun everyButton() {
        val all = places.filter { (n, _) -> if (only == null) n in setOf("focus", "goals", "renewals") else only == "all" || n in only.split(',') }
        val bad = mutableListOf<String>()
        for ((name, go) in all) try { page(name, go, bad) } catch (e: Throwable) { bad += "$name broke: $e" }
        java.io.File("build/buttons-${(only ?: "few").take(40)}.txt").writeText(bad.joinToString("\n"))
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** "More actions for Gym" and "More actions for Site report" are one kind. */
    private fun kind(name: String, names: Set<String>): String { var k = name; for (n in names) k = k.replace(n, "*"); return k.replace(Regex("[0-9]+"), "0").replace(Regex("\\*.*"), "*").take(40) }

    private fun page(name: String, go: (com.lifora.app.ui.shell.AppController) -> Unit, bad: MutableList<String>) = Shot(1240, 1700, .4f).use { s ->
        val look = Look(s)
        val start = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        val store = (s.session.auth.value as Session.Auth.SignedIn).store
        val names = (start.tasks.map { it.title } + start.habits.map { it.name } + start.goals.map { it.name } + start.assets.map { it.name } + start.subscriptions.map { it.name } + start.renewals.map { it.title } +
            start.people.map { it.name } + start.groups.map { it.name } + start.accounts.map { it.name } + start.budgets.map { it.name } + start.incomes.map { it.name } + start.savingsGoals.map { it.name } + start.schedules.map { it.title } +
            start.categories.map { it.name } + start.lifeAreas.orEmpty().map { it.name }).filter { it.length > 2 }.sortedByDescending { it.length }.toSet()
        fun rest(n: Int = 14) = s.quick(n)
        fun closeAll(where: String) {
            var n = 0
            while (look.layers > 0 && n++ < 6) { s.key(java.awt.event.KeyEvent.VK_ESCAPE); rest() }
            if (look.layers > 0) { bad += "$name: Escape does not close $where"; throw IllegalStateException("stuck") }
        }
        fun home() { s.onUi { store.update { start }; s.app.add = null; s.app.modal = null; go(s.app) }; rest(20) }
        fun press(b: Look.Button) = s.click(b.box.center.x.toInt(), b.box.center.y.toInt(), frames = 0).also { rest() }
        fun list(layer: Int) = look.buttons().filter { it.layer == layer && it.enabled && it.box.width > 2 && it.box.height > 2 && it.box.center.y < s.height - 2 && it.box.center.y > 0 && !outside.containsMatchIn(it.name) && !(it.box.left < 235 && layer == 0) }
        fun some(l: List<Look.Button>): List<Look.Button> { val seen = HashMap<String, Int>(); return l.filter { (seen.merge(kind(it.name, names), 1, Int::plus) ?: 1) <= 2 } }

        home()
        val done = HashSet<String>()
        for (b in some(list(0))) {
            home()
            val now = list(0).minByOrNull { (it.box.center - b.box.center).getDistance() + (if (it.name == b.name) 0f else 10000f) }?.takeIf { it.name == b.name } ?: run { bad += "$name: \"${b.name}\" is gone the second time"; null } ?: continue
            val before = look.words() to s.onUi { store.state.value }
            press(now)
            val top = look.layers
            if (top == 0) { if (look.words() to s.onUi { store.state.value } == before) bad += "$name: \"${b.name}\" does nothing" ; continue }
            // the box: each of its buttons once in the whole run of this page
            val inside = some(list(top)).filter { done.add(kind(b.name, names).take(18) + ">" + kind(it.name, names)) }
            for (x in inside) {
                if (look.layers != top) { closeAll("\"${b.name}\""); home(); val again = list(0).firstOrNull { it.name == b.name } ?: break; press(again); if (look.layers != top) break }
                val y = list(top).firstOrNull { it.name == x.name } ?: continue
                val was = look.words() to s.onUi { store.state.value }
                press(y)
                if (look.words() to s.onUi { store.state.value } == was) bad += "$name: \"${b.name}\" > \"${x.name}\" does nothing"
                if (look.layers > top) { s.key(java.awt.event.KeyEvent.VK_ESCAPE); rest(); if (look.layers > top) { bad += "$name: \"${b.name}\" > \"${x.name}\": Escape does not go back"; closeAll(x.name) } }
            }
            closeAll("\"${b.name}\"")
        }
        println("$name: ${done.size} inside")
    }
}
