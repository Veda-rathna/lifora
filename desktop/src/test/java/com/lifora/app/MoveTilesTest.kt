package com.lifora.app

import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tiles in the person's own order, moved with the mouse. */
class MoveTilesTest {
    private fun Shot.at(text: String) = checkNotNull(Look(this).find(text)) { "$text is not on the page" }
    private fun Shot.take(text: String, to: String, below: Int = 0, hold: Boolean = false) {
        val a = at(text); val b = at(to)
        drag(a.left.toInt() + 4, a.center.y.toInt(), b.left.toInt() + 4, b.center.y.toInt() + below, hold)
    }

    @Test fun aGoalGoesWhereItIsDropped() = Shot(1600, 900).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "goals") }; s.settle()
        val goals = s.app.state.goals.filter { it.done != true }
        val last = goals.last(); val first = goals.first()
        val a = s.at(last.name)
        s.move(a.left.toInt(), a.center.y.toInt()); s.settle(); s.save("tiles-0-mouse-over")
        s.take(last.name, first.name, hold = true); s.settle(); s.save("tiles-1-in-the-hand")
        s.take(last.name, last.name); s.settle(); s.save("tiles-2-dropped")
        assertEquals(listOf(last.id) + goals.dropLast(1).map { it.id }, s.app.tiles["goals"])
        assertTrue(s.at(last.name).left < s.at(first.name).left)
        assertEquals("no goal was opened", 0, Look(s).layers)

        // on a light page
        s.onUi { com.lifora.app.ui.theme.Appearance.set(s.app.prefs, com.lifora.app.ui.theme.Shade.LIGHT) }
        s.take(first.name, last.name, below = 60, hold = true); s.settle(); s.save("tiles-1-light")
        s.onUi { com.lifora.app.ui.theme.Appearance.set(s.app.prefs, com.lifora.app.ui.theme.Shade.DARK) }
        s.take(first.name, first.name); s.settle()
        s.onUi { s.app.tiles["goals"] = listOf(last.id) + goals.dropLast(1).map { it.id } }

        // the same page opened again
        s.onUi { s.app.go(Tab.HOME) }; s.settle(); s.onUi { s.app.go(Tab.TRACK, "goals") }; s.settle()
        assertTrue(s.at(last.name).left < s.at(first.name).left)
        s.click(s.at(last.name).center.x.toInt(), s.at(last.name).center.y.toInt())
        assertTrue("a click still opens it", Look(s).layers > 0)
    }

    @Test fun kept() {
        val s = Shot(1240, 820)
        s.onUi { s.app.tiles["goals"] = listOf("b", "a") }
        val again = s.onUi { com.lifora.app.ui.shell.TileOrder(com.lifora.app.ui.shell.UiPrefs(s.ctx)) }
        assertEquals(listOf("b", "a"), again["goals"])
        s.onUi { val was = again.clear(); assertFalse(again.changed); again.restore(was) }
        assertEquals(listOf("b", "a"), again["goals"])
        s.close()
    }

    @Test fun anAccountMovesInItsGroupAndTheGroupByItsName() = inMoney { Shot(1600, 1000).use { s ->
        s.onUi { s.app.go(Tab.MONEY, "accounts") }; s.settle(); s.save("tiles-3-accounts")
        val two = com.lifora.app.domain.Accounts.receivable(s.app.state).take(2)
        s.take(two[1].name, two[0].name)
        assertEquals(two.map { it.id }.reversed(), s.app.tiles["accounts"].take(2))
        assertTrue("the group stayed", s.app.tiles["account-groups"].isEmpty())
        s.take("Cards and loans", "Cash and bank"); s.save("tiles-4-accounts-moved")
        assertEquals("Cards and loans", s.app.tiles["account-groups"].first())
    } }

    @Test fun thePageScrollsAlong() = Shot(940, 620).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "goals") }; s.settle()
        val goals = s.app.state.goals.filter { it.done != true }
        val a = s.at(goals[0].name)
        s.drag(a.left.toInt() + 4, a.center.y.toInt(), a.left.toInt() + 4, 612, hold = true); s.settle(150); s.save("tiles-5-scrolled")
        val now = Look(s).find(goals[0].name)
        assertTrue("the tile is still in sight", now != null && now.top > 60 && now.top < 620)
        // what is out of sight is cut off at the top of the page
        val next = Look(s).find(goals[1].name)
        assertTrue("the page went along: ${a.top} to ${next?.top}", next == null || next.top < a.top)
        s.drag(a.left.toInt() + 4, 612, a.left.toInt() + 4, 612); s.settle()
        assertEquals(goals[0].id, s.app.tiles["goals"].last())
    }

    @Test fun theFocusRingKeepsItsHandle() = Shot(1240, 820).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "timer") }; s.settle(); s.save("tiles-6-focus")
        s.take("Latest sessions", "Focused today"); s.save("tiles-7-focus-moved")
        assertTrue(s.app.tiles["focus"].indexOf("latest") < 2)
    }

    @Test fun theUsualOrderComesBack() = Shot(1240, 820).use { s ->
        s.onUi { s.app.tiles["goals"] = listOf("x"); s.app.go(Tab.SETTINGS, "look") }; s.settle()
        repeat(6) { s.wheel(800, 600, 10f) }; s.save("tiles-8-settings")
        val b = Look(s).buttons().first { it.name == "Usual order" }.box.center
        s.click(b.x.toInt(), b.y.toInt()); s.save("tiles-9-settings-reset")
        assertFalse(s.app.tiles.changed)
    }
}
