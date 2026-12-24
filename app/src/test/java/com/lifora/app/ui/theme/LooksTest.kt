package com.lifora.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.ui.shell.UiPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every look must be easy to read, dark and light, with every main colour. Where less than 4.5 is asked, it is what the first look (Glass, dark) has. */
class LooksTest {
    private val all = Look.entries.flatMap { l -> listOf(false, true).flatMap { light -> (listOf<Accent?>(null) + Accent.entries).map { a -> "${l.id} ${if (light) "light" else "dark"} ${a?.id ?: "own"}" to lookColors(l, light, a) } } }

    @After fun back() = Appearance.load(UiPrefs(null))

    /** The page itself, the page where its lights are strongest, and everything words stand on. */
    private fun grounds(c: LiforaColors): Map<String, Color> {
        val pages = mapOf("page" to c.bg, "light A" to c.glowA.compositeOver(c.bg), "light B" to c.glowB.compositeOver(c.bg))
        return pages + pages.mapKeys { "card on ${it.key}" }.mapValues { c.card.compositeOver(it.value) } + mapOf(
            "panel" to c.panel, "sheet" to c.sheet, "bar" to c.glassBar, "field" to c.field.compositeOver(c.sheet), "button" to c.glass.compositeOver(c.card.compositeOver(c.bg)),
        )
    }

    private fun check(least: Float, what: (LiforaColors) -> Map<String, Color>, on: (LiforaColors) -> Map<String, Color> = ::grounds) {
        val bad = all.flatMap { (name, c) -> what(c).flatMap { (w, fg) -> on(c).mapNotNull { (g, bg) -> contrast(fg.compositeOver(bg), bg).takeIf { it < least }?.let { "$name: $w on $g is %.2f".format(it) } } } }
        assertTrue(bad.distinct().joinToString("\n"), bad.isEmpty())
    }

    @Test fun wordsAreEasyToRead() = check(4.5f, { mapOf("ink" to it.ink, "muted" to it.muted) })
    @Test fun faintWordsAreStillRead() = check(3.4f, { mapOf("faint" to it.faint) })
    @Test fun meaningIsRead() = check(4.5f, { mapOf("ok" to it.ok, "warn" to it.warn, "bad" to it.bad) }, { c -> grounds(c).filterKeys { it != "button" } })
    @Test fun theMainColourIsSeen() = check(3f, { mapOf("accent" to it.accent) })
    @Test fun theChosenTabIsRead() = check(4.5f, { mapOf("ink" to it.ink) }, { c -> mapOf("pill" to c.pill.compositeOver(c.glassBar)) })
    @Test fun wordsOnTheMainButton() = check(4.5f, { mapOf("onAccent" to it.onAccent) }, { mapOf("accent" to it.accent) })

    /** Placeholders, tabs that are not chosen and counts stand on glass that is lighter (or darker) than any card. */
    @Test fun quietWordsAreReadOnGlass() = check(4.5f, { mapOf("quiet" to it.quiet) }, { c ->
        listOf("page" to c.bg, "card" to c.card.compositeOver(c.bg), "sheet" to c.sheet).flatMap { (n, p) -> listOf("glass" to c.glass, "field" to c.field).map { (g, f) -> "$g on $n" to c.gloss.compositeOver(f.compositeOver(p)) } }.toMap()
    })

    @Test fun calendarEntriesAreRead() = check(4.5f, { mapOf("ink" to it.ink, "quiet" to it.quiet) }, { c ->
        listOf("#6fd6ff", "#6be3b0", "#ffc15e", "#ff8fa3", "#b69cff", "#8fbcff", "#f2a0c0").associateWith { h -> lerp(c.panel2, c.seen(Color(("ff" + h.drop(1)).toLong(16))), .16f) }
    })

    @Test fun palePersonalColoursGetDarkerOnlyOnLightPages() {
        val pale = Color(0xFFFFF59D)
        assertEquals(pale, lookColors(Look.GLASS, false).seen(pale))
        for (l in Look.entries) lookColors(l, true).let { c -> assertTrue(contrast(c.seen(pale), c.panel) >= 2.6f) }
        val strong = Color(0xFF1F5FC4)
        assertEquals(strong, lookColors(Look.GLASS, true).seen(strong))
    }

    @Test fun theUsualLookIsUnchanged() {
        assertEquals(LiforaColors(), lookColors(Look.GLASS, false))
        assertEquals(Color(0xFF151517).toArgb(), Appearance.colors(systemDark = false).bg.toArgb())
    }

    @Test fun theChoiceIsKept() {
        val prefs = UiPrefs(null)
        Appearance.set(prefs, Look.PAPER); Appearance.set(prefs, Shade.AUTO); Appearance.setAccent(prefs, Accent.TEAL)
        Appearance.load(UiPrefs(null)); assertEquals(Look.GLASS, Appearance.look)
        Appearance.load(prefs)
        assertEquals(listOf(Look.PAPER, Shade.AUTO, Accent.TEAL), listOf(Appearance.look, Appearance.shade, Appearance.accent))
        assertTrue(Appearance.isLight(systemDark = false)); assertTrue(!Appearance.isLight(systemDark = true))
        prefs.set("look", "a look of a later version"); Appearance.load(prefs); assertEquals(Look.GLASS, Appearance.look)
    }
}
