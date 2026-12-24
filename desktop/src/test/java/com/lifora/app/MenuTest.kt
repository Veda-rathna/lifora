package com.lifora.app

import com.lifora.app.domain.Sample
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.WindowFrame
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.SHORTCUTS
import com.lifora.app.ui.shell.SideMenu
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** The menu at the left behind Lifora's sign, and the scroll bar that fades away. */
class MenuTest {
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
