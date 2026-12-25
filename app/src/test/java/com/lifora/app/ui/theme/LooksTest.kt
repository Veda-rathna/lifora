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

/** Every look must be easy to read, dark and light, plain and on a gradient, with every main colour. Where less than 4.5 is asked, it is what the first look (Glass, dark) has. */
class LooksTest {
    private val all = Look.entries.flatMap { l -> listOf(false, true).flatMap { light -> listOf(false, true).flatMap { gradient -> (listOf<Accent?>(null) + Accent.entries + anyColour).map { a -> "${l.id} ${if (light) "light" else "dark"} ${if (gradient) "gradient" else "plain"} ${a?.id ?: "grey"}" to lookColors(l, light, a, gradient) } } } }

    /** Colours of the wheel: all round it, pale and strong, light and dark. */
    private val anyColour get() = (0 until 360 step 30).flatMap { h -> listOf(.15f, .6f, 1f).flatMap { s -> listOf(.15f, .5f, .75f, 1f).map { v -> Accent.of(Hsv(h.toFloat(), s, v).color) } } } + Accent.of(Color.Black) + Accent.of(Color.White)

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
    /** The same on a row of tabs at the top of the page, where the lights behind the page are strongest: glass on glass on light. Drawn it is darker than counted here: 3.45 here is 4.5 in the pictures of EveryPageTest. */
    @Test fun theChosenTabIsReadAtTheTopOfThePage() = check(3.45f, { mapOf("ink" to it.ink) }, { c ->
        listOf("page" to c.bg, "light A" to c.glowA.compositeOver(c.bg), "light B" to c.glowB.compositeOver(c.bg)).associate { (n, p) -> "tab on $n" to listOf(c.glass, c.gloss, c.pill, c.gloss).fold(p) { below, f -> f.compositeOver(below) } }
    })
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

    /** A main colour is the colour of the whole app. Grey has none to give. */
    @Test fun aMainColourColoursTheWholeApp() {
        for (l in Look.entries) for (light in listOf(false, true)) {
            val before = lookColors(l, light)
            fun parts(c: LiforaColors) = mapOf("page" to c.bg, "sheet" to c.sheet, "bar" to c.glassBar, "words" to c.ink, "cards" to if (c.card.alpha > 0f) c.card else c.cardLine)
            for (a in Accent.entries) {
                val changed = parts(lookColors(l, light, a)).filter { (k, v) -> v != parts(before)[k] }.keys
                assertEquals("${l.id} $light ${a.id}", parts(before).keys, changed)
            }
            for (grey in listOf(Color.White, Color.Black, Color(0xFF808080))) assertEquals(parts(before), parts(lookColors(l, light, Accent.of(grey))))
        }
    }

    /** A plain page has no lights, a gradient has two that differ, in every look. */
    @Test fun aPageIsPlainOrAGradient() {
        for (l in Look.entries) for (light in listOf(false, true)) for (a in listOf<Accent?>(null) + Accent.entries) {
            val plain = lookColors(l, light, a, gradient = false); val lit = lookColors(l, light, a, gradient = true)
            assertEquals(0f, plain.glowA.alpha + plain.glowB.alpha, 0f)
            assertTrue("${l.id} ${a?.id}", lit.glowA.alpha > .1f && lit.glowB.alpha > .1f && lit.glowA != lit.glowB)
        }
    }

    /** Whoever wore one of the six looks that are gone gets the nearest of the three in its colour, once; a main colour they had picked stays. */
    @Test fun aLookThatIsGoneBecomesOneOfTheThree() {
        fun after(vararg kept: Pair<String, String>): UiPrefs = UiPrefs(null).also { p -> for ((k, v) in kept) p.set(k, v); Appearance.load(p) }
        fun now() = listOf(Appearance.look, Appearance.accent, Appearance.gradient)
        val gone = mapOf("paper" to Accent.ORANGE, "ocean" to Accent.TEAL, "aurora" to Accent.PURPLE, "forest" to Accent.GREEN, "sunset" to Accent.ORANGE, "royal" to Accent.BLUE)
        for ((id, color) in gone) { after("look" to id); val flat = id == "paper" || id == "royal"; assertEquals(id, listOf(if (flat) Look.FLAT else Look.GLASS, color, !flat), now()) }
        val prefs = after("look" to "ocean", "look.accent" to "blue", "look.shade" to "light")
        assertEquals(listOf(Look.GLASS, Accent.BLUE, true), now()); assertEquals(Shade.LIGHT, Appearance.shade)
        // it is kept, so a later choice of no colour stays
        Appearance.setAccent(prefs, null); Appearance.load(prefs); assertEquals(listOf(Look.GLASS, null, true), now())
        for (id in listOf("glass", "flat", "lines")) { after("look" to id); assertEquals(listOf(id, null, id == "glass"), listOf(Appearance.look.id, Appearance.accent, Appearance.gradient)) }
    }

    @Test fun aColourOfOnesOwnStaysAsItIsWhereItIsSeen() {
        val orange = Color(0xFFFF8800)
        assertEquals(orange, lookColors(Look.GLASS, false, Accent.of(orange)).accent)
        val navy = Color(0xFF0B1F66)
        assertEquals(navy, lookColors(Look.GLASS, true, Accent.of(navy)).accent)
        assertTrue(lookColors(Look.GLASS, false, Accent.of(navy)).accent != navy)
    }

    @Test fun theWheelReadsAColourBack() {
        for (a in anyColour) { val back = Accent.of(Hsv.of(a.dark).color); assertEquals(a.id, back.id) }
        assertEquals(listOf("Blue", "Dark blue", "Light pink", "Brown", "Grey", "White", "Red"), listOf(0xFF1F6FE0, 0xFF0B1F66, 0xFFFFB0D8, 0xFF8C5A2B, 0xFF7F7F7F, 0xFFFFFFFF, 0xFFE01020).map { Accent.of(Color(it)).label })
    }

    @Test fun ownColoursAreKeptChangedAndRemoved() {
        val prefs = UiPrefs(null)
        Appearance.load(prefs)
        Appearance.keep(prefs, Color(0xFF3A7BD5)); Appearance.keep(prefs, Color(0xFFFF8800)); Appearance.keep(prefs, Color(0xFF3A7BD5))
        fun now() = Appearance.own.map { it.id } to Appearance.accent?.id
        assertEquals(listOf("#3a7bd5", "#ff8800") to "#3a7bd5", now())
        Appearance.load(UiPrefs(null)); assertEquals(emptyList<String>() to null, now())
        Appearance.load(prefs); assertEquals(listOf("#3a7bd5", "#ff8800") to "#3a7bd5", now())
        Appearance.keep(prefs, Color(0xFF00AA88), Appearance.own[0]); assertEquals(listOf("#00aa88", "#ff8800") to "#00aa88", now())
        val back = Appearance.remove(prefs, Appearance.own[0]); assertEquals(listOf("#ff8800") to null, now())
        back(); assertEquals(listOf("#00aa88", "#ff8800") to "#00aa88", now())
        // the ready colours do not touch one's own
        Appearance.setAccent(prefs, Accent.TEAL); Appearance.load(prefs); assertEquals(listOf("#00aa88", "#ff8800") to "teal", now())
        // what cannot be read is left out, and a chosen colour that is not in the list joins it
        prefs.set("look.custom", "#00aa88,rubbish,,#12"); prefs.set("look.accent", "#ff8800"); Appearance.load(prefs); assertEquals(listOf("#00aa88", "#ff8800") to "#ff8800", now())
        prefs.set("look.accent", "#nonsense"); Appearance.load(prefs); assertEquals(listOf("#00aa88") to null, now())
        for (i in 0..11) Appearance.keep(prefs, Color(0xFF101010 + i)); assertEquals(Appearance.ROOM, Appearance.own.size)
    }

    @Test fun theChoiceIsKept() {
        val prefs = UiPrefs(null)
        Appearance.set(prefs, Look.LINES); Appearance.setGradient(prefs, true); Appearance.set(prefs, Shade.AUTO); Appearance.setAccent(prefs, Accent.TEAL)
        Appearance.load(UiPrefs(null)); assertEquals(Look.GLASS, Appearance.look); assertTrue(Appearance.gradient)
        Appearance.load(prefs); assertTrue(Appearance.gradient)
        Appearance.setGradient(prefs, false); Appearance.set(prefs, Look.GLASS); assertTrue("what the person chose counts in every look", !Appearance.gradient); Appearance.set(prefs, Look.LINES)
        assertEquals(listOf(Look.LINES, Shade.AUTO, Accent.TEAL), listOf(Appearance.look, Appearance.shade, Appearance.accent))
        assertTrue(Appearance.isLight(systemDark = false)); assertTrue(!Appearance.isLight(systemDark = true))
        prefs.set("look", "a look of a later version"); Appearance.load(prefs); assertEquals(Look.GLASS, Appearance.look)
    }
}
