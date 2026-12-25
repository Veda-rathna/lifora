package com.lifora.app

import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Shade
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > Themes and colours > Your own colours, with the mouse: make a colour, change it, remove it and take that back. */
class ColourWheelTest {
    @After fun back() = Appearance.load(UiPrefs(null))

    @Test fun aColourIsMadeChangedAndRemoved() = Shot(height = 1500).use { s ->
        val look = Look(s)
        fun button(name: String) = look.buttons().last { it.name.startsWith(name) }
        fun press(name: String) = button(name).box.center.let { s.click(it.x.toInt(), it.y.toInt()) }
        s.onUi { s.app.go(Tab.SETTINGS, "look") }; s.settle()
        s.save("colours-start")

        press("Add a colour of your own"); assertEquals(1, look.layers); s.save("colours-wheel")
        // the wheel is in the middle of the window's width, above the button that saves
        val save = button("Save").box
        s.drag(620, (save.top - 330).toInt(), 560, (save.top - 300).toInt()); s.save("colours-wheel-dragged")
        press("Save")
        assertEquals(0, look.layers); assertEquals(1, Appearance.own.size); assertEquals(Appearance.own[0], Appearance.accent)
        val first = Appearance.own[0]
        s.save("colours-one")

        press("Your colour"); assertEquals("a tap on the chosen colour opens it", 1, look.layers)
        s.drag(620, (save.top - 330).toInt(), 690, (save.top - 330).toInt()); s.save("colours-change"); press("Save")
        assertEquals(1, Appearance.own.size); assertNotEquals(first, Appearance.accent)

        press("Blue"); assertEquals("blue", Appearance.accent?.id); assertEquals(1, Appearance.own.size)
        for (b in look.buttons().filter { it.name == "Blue" || it.name.startsWith("Your colour") }) assertTrue("${b.name}: the ring has room to be round", b.box.height >= minOf(b.box.width, 46f) - 1f)
        press("Your colour"); press("Your colour"); press("Remove")
        assertTrue(Appearance.own.isEmpty()); assertEquals(null, Appearance.accent)
        press("Undo"); assertEquals(1, Appearance.own.size); assertEquals(Appearance.own[0], Appearance.accent)

        s.onUi { for (c in listOf(0xFF2A7BFF, 0xFFE4572E, 0xFF0B1F66)) Appearance.keep(s.app.prefs, androidx.compose.ui.graphics.Color(c)); Appearance.set(s.app.prefs, Shade.LIGHT) }
        s.settle(); s.save("colours-light")
    }
}
