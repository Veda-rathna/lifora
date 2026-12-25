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
            fun page(name: String, go: () -> Unit) { s.onUi(go); s.settle(30); s.save("look-${look.id}-${shade.id}-$name") }
            page("home") { s.app.go(Tab.HOME) }
            page("calendar") { s.app.go(Tab.CALENDAR) }
            page("settings") { s.app.go(Tab.SETTINGS, "look") }
            page("form") { s.app.add = AddKind.TASK }
            s.onUi { s.app.add = null }; s.settle(10)
        }
    }

    /** The three themes in a few colours, plain and as a gradient: home and the page where they are chosen. */
    @Test fun everyBackground() = Shot().use { s ->
        val some = listOf(Look.GLASS to Accent.TEAL, Look.GLASS to Accent.ORANGE, Look.FLAT to Accent.PURPLE, Look.LINES to Accent.GREEN)
        for ((look, accent) in some) for (shade in listOf(Shade.DARK, Shade.LIGHT)) for (gradient in listOf(false, true)) {
            s.onUi { val p = s.app.prefs; Appearance.set(p, look); Appearance.setAccent(p, accent); Appearance.set(p, shade); Appearance.setGradient(p, gradient); s.app.go(Tab.HOME) }; s.settle(30)
            val name = "background-${look.id}-${accent.id}-${shade.id}-${if (gradient) "gradient" else "plain"}"
            s.save("$name-home"); s.onUi { s.app.go(Tab.SETTINGS, "look") }; s.settle(30); s.save("$name-settings")
        }
    }

    /** The choice changes the page at once and is there again at the next start. */
    @Test fun theChoiceIsKept() {
        val ctx = Shot().use { s ->
            s.onUi { Appearance.set(s.app.prefs, Look.LINES); Appearance.set(s.app.prefs, Shade.LIGHT); Appearance.setAccent(s.app.prefs, Accent.PINK) }
            s.settle(); s.save("look-lines-light-pink"); s.ctx
        }
        Appearance.load(UiPrefs(null)); assertEquals(Look.GLASS, Appearance.look)
        Appearance.load(UiPrefs(ctx))
        assertEquals(listOf(Look.LINES, Shade.LIGHT, Accent.PINK), listOf(Appearance.look, Appearance.shade, Appearance.accent))
    }

    /** A colour written in a page is right in one look and wrong in the others. */
    @Test fun noPageHasColoursOfItsOwn() {
        // dark layers behind pop-ups, the colour wheel, the shadow under a tile in the hand, colours given by the person, the red of Windows' close button
        val fine = setOf("ExplainDialog.kt", "GuideHost.kt", "GlassParts.kt", "MoveWall.kt", "CalUi.kt", "Pickers.kt", "ColourWheel.kt", "WindowBar.kt", "Glass.kt", "WidgetOptionsActivity.kt")
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "settings.gradle.kts").exists() }
        val files = listOf("app/src/main/java", "shared/src/main/java", "phone/src/main/java", "ios/src/main/kotlin", "desktop/src/main/java").flatMap { java.io.File(root, it).walkTopDown().filter { f -> f.extension == "kt" && f.parentFile.name != "theme" } }
        assertTrue("looked in the wrong folder", files.size > 100)
        val own = files.filter { it.name !in fine }.flatMap { f -> f.readLines().filter { Regex("""\bColor\(0x|Color\.(White|Black)\b""").containsMatchIn(it) && "DstIn" !in it && "Lc.light" !in it }.map { "${f.name}: ${it.trim()}" } }
        assertEquals(emptyList<String>(), own)
    }

    @Test fun whatGnomeSays() {
        assertTrue(SystemShade.isLight("'default'\n")); assertTrue(SystemShade.isLight("'prefer-light'"))
        assertFalse(SystemShade.isLight("'prefer-dark'")); assertFalse(SystemShade.isLight("No such schema"))
    }

    @Test fun windowsColoursAreTurnedRound() = assertEquals(0x00171515, WindowsFrame.bgr(Color(0xFF151517)))
}
