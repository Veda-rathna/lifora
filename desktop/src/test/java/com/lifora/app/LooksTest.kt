package com.lifora.app

import com.lifora.app.platform.SystemShade
import com.lifora.app.platform.WindowsFrame
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Shade
import androidx.compose.ui.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every look on the computer. The pictures (desktop/build/shots/look-*) are for looking at. */
class LooksTest {
    @After fun back() = Appearance.load(UiPrefs(null))

    @Test fun everyLook() = Shot().use { s ->
        for (look in Look.entries) for (shade in listOf(Shade.DARK, Shade.LIGHT)) {
            s.onUi { Appearance.set(s.app.prefs, look); Appearance.set(s.app.prefs, shade) }
            fun page(name: String, go: () -> Unit) { s.onUi(go); s.settle(12); s.save("look-${look.id}-${shade.id}-$name") }
            page("home") { s.app.go(Tab.HOME) }
            page("calendar") { s.app.go(Tab.CALENDAR) }
            page("settings") { s.app.go(Tab.SETTINGS, "look") }
            page("form") { s.app.add = AddKind.TASK }
            s.onUi { s.app.add = null }; s.settle(10)
        }
    }

    /** The choice changes the page at once and is there again at the next start. */
    @Test fun theChoiceIsKept() {
        val ctx = Shot().use { s ->
            s.onUi { Appearance.set(s.app.prefs, Look.OCEAN); Appearance.set(s.app.prefs, Shade.LIGHT); Appearance.setAccent(s.app.prefs, Accent.PINK) }
            s.settle(); s.save("look-ocean-light-pink"); s.ctx
        }
        Appearance.load(UiPrefs(null)); assertEquals(Look.GLASS, Appearance.look)
        Appearance.load(UiPrefs(ctx))
        assertEquals(listOf(Look.OCEAN, Shade.LIGHT, Accent.PINK), listOf(Appearance.look, Appearance.shade, Appearance.accent))
    }

    @Test fun whatGnomeSays() {
        assertTrue(SystemShade.isLight("'default'\n")); assertTrue(SystemShade.isLight("'prefer-light'"))
        assertFalse(SystemShade.isLight("'prefer-dark'")); assertFalse(SystemShade.isLight("No such schema"))
    }

    @Test fun windowsColoursAreTurnedRound() = assertEquals(0x00171515, WindowsFrame.bgr(Color(0xFF151517)))
}
