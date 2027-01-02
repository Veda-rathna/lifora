package com.lifora.app

import com.lifora.app.domain.Focus
import com.lifora.app.platform.Glide
import com.lifora.app.ui.shell.Tab
import kotlin.math.abs
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** The small things for mouse and keyboard: smooth wheel, the wheel on the Focus dial, keys, the light under the mouse. */
class ComfortTest {
    @Test fun aNotchGlidesAndArrives() {
        val g = Glide(); g.add(1.0)
        val parts = generateSequence { if (g.active) g.step(1 / 60.0) else null }.toList()
        assertEquals(1.0, parts.sum(), 1e-9)
        assertTrue("${parts.size} pictures", parts.size in 15..45)
        assertTrue("no jump: ${parts.max()}", parts.all { it >= 0 } && parts.max() < .15)
    }

    @Test fun turningOnAddsUpAndTurningBackStops() {
        val g = Glide(); g.add(1.0); var sum = 0.0
        repeat(5) { sum += g.step(1 / 60.0) }
        g.add(1.0)
        while (g.active) sum += g.step(1 / 60.0)
        assertEquals(2.0, sum, 1e-9)
        g.add(3.0); g.step(.03); g.add(-1.0); sum = 0.0
        while (g.active) sum += g.step(1 / 60.0)
        assertTrue("$sum", abs(sum + 1.0) < 1e-9)
    }

    @Test fun wheelSteps() {
        assertEquals(30, Focus.wheelMinutes(25, 1, false)); assertEquals(20, Focus.wheelMinutes(25, -1, false))
        assertEquals(30, Focus.wheelMinutes(27, 1, false)); assertEquals(25, Focus.wheelMinutes(27, -1, false))
        assertEquals(26, Focus.wheelMinutes(25, 1, true)); assertEquals(9, Focus.wheelMinutes(10, -1, false)); assertEquals(10, Focus.wheelMinutes(9, 1, false))
        assertEquals(1, Focus.wheelMinutes(3, -9, false)); assertEquals(120, Focus.wheelMinutes(115, 4, false)); assertEquals(300, Focus.wheelMinutes(300, 1, false))
    }

    @Test fun focusDial() = Shot(1240, 820).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "timer") }; s.settle()
        val before = (s.onUi { s.app.focus.length } / 60_000).toInt()
        // down is more, up is less
        s.wheel(475, 210, 2f); s.save("comfort-dial-turning")
        Thread.sleep(500); s.settle()
        assertEquals(Focus.wheelMinutes(before, 2, false), (s.onUi { s.app.focus.length } / 60_000).toInt())
        s.wheel(475, 210, -1f); Thread.sleep(500); s.settle()
        assertEquals(Focus.wheelMinutes(before, 1, false), (s.onUi { s.app.focus.length } / 60_000).toInt())
        s.wheel(475, 210, 1f); Thread.sleep(500); s.settle()
        // the dial counts its 400 ms from the first picture after the key, so that comes before the wait
        s.key(java.awt.event.KeyEvent.VK_DOWN); s.settle(12); Thread.sleep(500); s.settle()
        assertEquals(Focus.wheelMinutes(before, 1, false), (s.onUi { s.app.focus.length } / 60_000).toInt())
        s.key(java.awt.event.KeyEvent.VK_SPACE); s.settle()
        assertTrue("Space starts", s.onUi { s.app.focus.timer.running })
        s.key(java.awt.event.KeyEvent.VK_SPACE); s.settle()
        assertTrue("and pauses", !s.onUi { s.app.focus.timer.running })
        s.onUi { s.app.focus.reset() }; s.settle()
        s.save("comfort-focus")
    }

    @Test fun choosingATask() = Shot(1920, 1030).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "timer") }; s.settle()
        s.click(1400, 155); s.save("comfort-tasks")
        s.move(960, 500); s.settle(); s.save("comfort-tasks-hover")
    }

    @Test fun choosingAnArea() = Shot(1240, 820).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "timer") }; s.settle()
        s.click(1150, 251); s.move(620, 420); s.settle(); s.save("comfort-area")
    }

    /** Looks at the light on every kind of row and card. */
    @Test fun light() = Shot(1240, 820).use { s ->
        val at = listOf(
            Tab.HOME to listOf(330 to 200, 330 to 420, 1000 to 200, 1000 to 480), Tab.TASKS to listOf(500 to 220, 900 to 330), Tab.CALENDAR to listOf(500 to 330, 1000 to 400),
            Tab.ASSETS to listOf(400 to 220, 400 to 500, 900 to 420),
        )
        for ((tab, spots) in at) { s.onUi { s.app.go(tab) }; s.settle(); spots.forEachIndexed { i, (x, y) -> s.move(x, y); s.settle(20); s.save("comfort-light-${tab.route}$i") } }
        for ((name, x, y) in listOf(Triple("goals", 500, 140), Triple("timer", 900, 458), Triple("habits", 500, 250), Triple("insights", 500, 250))) {
            s.onUi { s.app.go(Tab.TRACK, name) }; s.settle(); s.move(x, y); s.settle(20); s.save("comfort-light-$name")
        }
        for ((p, x, y) in listOf(Triple(com.lifora.app.ui.shell.Place.SETTINGS, 700, 260), Triple(com.lifora.app.ui.shell.Place.ASSETS, 400, 250))) {
            s.onUi { s.app.open(p) }; s.settle(); s.move(x, y); s.settle(20); s.save("comfort-light-${p.name.lowercase()}")
        }
    }
}
