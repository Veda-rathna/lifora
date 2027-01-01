package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.WindowFrame
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.SHORTCUTS
import com.lifora.app.ui.shell.SideMenu
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Look as Theme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import javax.imageio.ImageIO

/** The menu at the left behind Lifora's sign, and the scroll bar that fades away. */
class MenuTest {
    // a day late in a month: on the 1st the sample has no expense in "this month", and the page is too short to scroll
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun back() { Dates.clock = { LocalDate.now() } }

    private fun Look.button(name: String) = buttons().first { it.name == name }
    private fun Shot.press(name: String) = Look(this).button(name).box.center.let { click(it.x.toInt(), it.y.toInt()) }

    @Test fun opensClosesAndIsKept() {
        val ctx = PlatformContext(Files.createTempDirectory("lifora").toFile())
        Shot(ctx = ctx, menu = false).use { s ->
            val look = Look(s)
            s.save("menu-closed")
            assertTrue("icons only", look.button("Goals").box.width < 60)
            val b = look.button("Open the menu").box
            assertTrue("below the strip that moves the window: $b", b.top >= WindowFrame.HEIGHT.value)
            s.move(b.center.x.toInt(), b.center.y.toInt()); s.settle(); s.save("menu-closed-hover")
            s.press("Open the menu"); s.save("menu-open")
            assertTrue("with names", look.button("Goals").box.width > 150)
            s.press("Goals"); assertEquals(Place.GOALS, s.onUi { s.app.showing }); assertTrue("stays open", s.onUi { SideMenu.shown })
        }
        Shot(ctx = ctx, menu = false).use { s ->
            assertTrue("open again after a restart", s.onUi { SideMenu.shown })
            s.press("Close the menu"); assertTrue(Look(s).button("Goals").box.width < 60)
            s.onUi { SHORTCUTS.first { it.keys.endsWith("B") }.run(s.app, s.back) }; s.settle(); assertTrue("Ctrl+B", s.onUi { SideMenu.shown })
        }
    }

    private val away = 700 to 400
    /** The one in the menu: the page Goals has a tab with the same name. */
    private fun Shot.goalsWide() = Look(this).buttons().filter { it.name == "Goals" }.minBy { it.box.left }.box.width > 150

    @Test fun opensUnderTheMouse() = Shot(menu = false).use { s ->
        s.onUi { Appearance.set(s.app.prefs, Theme.GLASS); Appearance.setAccent(s.app.prefs, Accent.PINK) }; s.settle()
        val page = Look(s).button("Summary").box
        s.save("menu-hover-0"); val before = s.picture()
        s.move(30, 300); s.settle(3); assertFalse("a mouse that only passes does not open it", s.goalsWide())
        s.settle(); s.save("menu-hover-1"); assertTrue("open", s.goalsWide()); assertFalse("not kept", s.onUi { SideMenu.shown })
        assertEquals("the page stays where it is", page, Look(s).button("Summary").box)
        // the light of the window goes on behind it: an empty spot of the bar has the colour it had when it was closed
        val now = s.picture(); assertEquals(before[4, 400], now[4, 400])
        s.move(200, 400); s.settle(); assertTrue("as long as the mouse is on it", s.goalsWide())
        s.move(away.first, away.second); s.settle(); assertFalse("closed again", s.goalsWide())
        // a page picked from it opens, and it goes with the mouse
        s.move(30, 300); s.settle(); s.press("Goals"); assertEquals(Place.GOALS, s.onUi { s.app.showing }); assertTrue(s.goalsWide())
        s.move(away.first, away.second); s.settle(); assertFalse(s.goalsWide())
        // the sign keeps it open; closed by hand it stays closed until the mouse has been away
        s.move(30, 300); s.settle(); s.press("Open the menu"); s.move(away.first, away.second); s.settle(); assertTrue("kept", s.goalsWide())
        s.press("Close the menu"); assertFalse("closed by hand", s.goalsWide()); s.settle(); assertFalse(s.goalsWide())
        s.move(away.first, away.second); s.settle(); s.move(30, 300); s.settle(); assertTrue("opens again", s.goalsWide())
        // a box opened from it does not leave it standing there
        s.press("Search"); s.move(away.first, away.second); s.settle(); s.onUi { s.app.modal = null }; s.settle(); s.move(away.first + 5, away.second); s.settle(); assertFalse("after a box", s.goalsWide())
    }

    @Test fun opensUnderTheMouseInASmallWindow() = Shot(760, 560, menu = false).use { s ->
        s.move(30, 300); s.settle(); s.save("menu-small-hover"); assertTrue(s.goalsWide())
        s.move(600, 300); s.settle(); assertFalse(s.goalsWide())
    }

    /** Search comes and goes: half way there it is neither the page alone nor the finished box. */
    @Test fun searchFades() = Shot().use { s ->
        fun at() = s.picture().let { p -> listOf(p[620, 60], p[620, 300], p[1000, 700]) }
        val page = at()
        s.onUi { s.app.modal = ShellModal.Search }; s.settle(6); s.save("search-coming"); val coming = at()
        s.settle(); s.save("search-open"); val open = at(); assertEquals(1, Look(s).layers)
        s.onUi { s.app.modal = null }; s.settle(5); s.save("search-going"); val going = at(); assertEquals("still drawn", 1, Look(s).layers)
        s.settle(); assertEquals(page, at()); assertEquals("gone", 0, Look(s).layers)
        for (i in page.indices) { assertTrue("coming $i", coming[i] != page[i] && coming[i] != open[i]); assertTrue("going $i", going[i] != page[i] && going[i] != open[i]) }
    }

    @Test fun liesOverASmallWindow() = Shot(760, 560, menu = false).use { s ->
        s.press("Open the menu"); s.save("menu-small-open"); assertTrue(s.onUi { SideMenu.shown })
        s.press("Money"); assertFalse("a choice closes it", s.onUi { SideMenu.shown }); assertTrue(Look(s).button("Money").chosen)
        s.press("Open the menu"); assertTrue("Esc", s.onUi { s.back.back() }); s.settle(); assertFalse(s.onUi { SideMenu.shown })
        s.press("Open the menu"); s.click(600, 300); assertFalse("a click beside it closes it", s.onUi { SideMenu.shown })
    }

    @Test fun everySystem() {
        for (kind in WindowFrame.Kind.entries) Shot(frame = WindowFrame(kind), menu = false).use { s ->
            s.onUi { s.app.go(Tab.MONEY) }; s.settle(); s.save("menu-${kind.name.lowercase()}-closed")
            assertTrue(kind.name, Look(s).button("Open the menu").box.top >= s.frame.height.value)
            s.press("Open the menu"); s.save("menu-${kind.name.lowercase()}-open"); assertTrue(kind.name, s.onUi { SideMenu.shown })
        }
    }

    /** How much the right edge of the window, where the bar is, differs from the empty strip beside it. */
    private fun Shot.bar(name: String): Int {
        save(name)
        val i: BufferedImage = ImageIO.read(File("build/shots/$name.png"))
        return (60 until height - 10).count { y -> kotlin.math.abs(java.awt.Color(i.getRGB(width - 7, y)).green - java.awt.Color(i.getRGB(width - 13, y)).green) > 12 }
    }

    @Test fun theScrollBarFades() = Shot(1240, 600, state = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }).use { s ->
        s.onUi { s.app.go(Tab.MONEY, "expenses") }; s.settle()
        fun rest() { Thread.sleep(1100); s.settle(60); Thread.sleep(100); s.settle(40) }
        rest(); assertEquals("gone at rest", 0, s.bar("scroll-rest"))
        s.wheel(700, 400, 2f); assertTrue("there while moving", s.bar("scroll-moving") > 20)
        rest(); assertEquals("gone again", 0, s.bar("scroll-after"))
        s.move(1233, 400); s.settle(20); assertTrue("there under the mouse", s.bar("scroll-mouse") > 20)
        rest(); assertTrue("as long as the mouse is on it", s.bar("scroll-mouse") > 20)
        s.move(700, 300); rest(); assertEquals("gone when the mouse leaves", 0, s.bar("scroll-left"))
    }
}
