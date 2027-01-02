package com.lifora.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.lifora.app.domain.Dates
import com.lifora.app.model.Binned
import com.lifora.app.ui.money.MONEY_INSIDE
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.HiddenAt
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.login.Setup
import com.lifora.app.domain.Edition
import com.lifora.app.domain.Use
import com.lifora.app.ui.login.SetupStep
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Shade
import com.lifora.app.ui.theme.contrast
import com.lifora.app.ui.track.GOAL_TABS
import com.lifora.app.ui.track.PROGRESS
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Every page, section, settings page, form and box of the computer app. It reads the app's own lists, so a new one is in here by itself. */
internal fun everyPlace(): List<Pair<String, (AppController) -> Unit>> = buildList {
    for ((name, go) in SHORTCUT_PAGES) add(name.lowercase() to go)
    if (Edition.money) {
        for ((id, _) in MONEY_VIEWS) if (id != "overview") add("money-$id" to { it.go(Tab.MONEY, id) })
        for (x in MONEY_INSIDE) add("money-${x.id}" to { it.go(Tab.MONEY, x.id) })
        add("one-account" to { it.go(Tab.MONEY, it.state.accounts.first().id) })
        add("one-group" to { it.go(Tab.MONEY, it.state.groups.first().id) })
        for (k in AddKind.entries) add("add-" + k.name.lowercase() to { it.add = k })
        return@buildList
    }
    for ((id, _) in PROGRESS) if (id != "review") add("progress-$id" to { it.go(Tab.TRACK, id) })
    for ((id, _) in GOAL_TABS.drop(1)) add("goals-$id" to { it.go(Tab.TRACK, id) })
    add("notifications" to { it.go(Tab.NOTIFICATIONS) })
    for (p in SPage.shown) add("settings-${p.key}" to { it.go(Tab.SETTINGS, p.key) })
    add("settings-hidden" to { it.go(Tab.SETTINGS, SPage.LOCK.key); AppLock.hiddenAt = HiddenAt.SETTINGS })
    add("tasks-hidden" to { it.go(Tab.TASKS); AppLock.hiddenAt = HiddenAt.TASKS })
    add("habits-hidden" to { it.go(Tab.TRACK, "habits"); AppLock.hiddenAt = HiddenAt.HABITS })
    add("locked" to { AppLock.lock() })
    // one asset opened from its list
    add("one-asset" to { it.go(Tab.ASSETS, it.state.assets.first().id) })
    // the bar at the side, the forms of the Add menu and the shell's own boxes
    add("bar" to { it.go(Tab.HOME) })
    for (k in AddKind.entries) add("add-" + k.name.lowercase() to { it.add = k })
    add("box-search" to { it.modal = ShellModal.Search }); add("box-today" to { it.modal = ShellModal.Today }); add("box-autoplan" to { it.modal = ShellModal.AutoPlan() }); add("box-daytypes" to { it.modal = ShellModal.DayTypes() })
    add("box-news" to { WhatsNew.open = ReleaseNotes.of().take(2) })
}

/**
 * The rules of docs/ARCHITECTURE.md, "Every page is checked", on every page of the computer app, in a usual and in a small window
 * and on a light page. LIFORA_PAGES=money,add opens only the pages with these words in their name (tools/quick-check). What is found is in build/pages-*.txt, with LIFORA_PAGE_PICTURES=1 the pictures are build/shots/page-*. The phone's half is EveryPageTest in app/.
 */
class EveryPageTest {
    private val found = LinkedHashSet<String>()
    /** the 28dp of fadeEnds */
    private val FADE = 28f

    @Before fun pin() { waitingUpdate(); Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun back() { noUpdate(); AppLock.open(); WhatsNew.open = emptyList(); Dates.clock = { LocalDate.now() }; Appearance.load(UiPrefs(null)) }

    @Test fun usualWindow() = check("usual", 1240, 820)
    /** The pages of money, which are no longer in Lifora, as they will be when Money comes to the computer. */
    @Test fun moneyPages() = inMoney { check("money", 1240, 820) }
    @Test fun smallWindow() = check("small", 720, 520)
    @Test fun lightPage() = check("light", 1240, 820) { Appearance.set(it.prefs, Shade.LIGHT) }

    private fun check(size: String, w: Int, h: Int, before: (AppController) -> Unit = {}) {
        val only = System.getenv("LIFORA_PAGES")?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        val places = everyPlace().filter { (name, _) -> only.isEmpty() || only.any { name.contains(it, ignoreCase = true) } }
        assertTrue("no page is called $only", places.isNotEmpty())
        if (!Edition.money && (only.isEmpty() || only.any { "first start".contains(it, ignoreCase = true) })) for ((name, step) in listOf<Pair<String, (Shot) -> Unit>>(
            "first start" to {}, *SetupStep.shown.map { step -> "first start, ${step.name.lowercase()}" to { s: Shot -> s.onUi { Setup.keep(UiPrefs(s.ctx), step, Use.entries.toSet()); Setup.ask(); s.session.startOnPhone() } } }.toTypedArray(), "first start, an empty account" to { s -> s.onUi { Setup.asked(); s.session.startOnPhone() } },
        )) Shot(w, h, state = null).use { s ->
            try {
                s.onUi { if (size == "light") Appearance.set(UiPrefs(s.ctx), Shade.LIGHT) }; step(s); s.quick(16)
                if (System.getenv("LIFORA_PAGE_PICTURES") != null) s.save("page-$size-$name")
                inspect(s, name, size, w)
            } finally { s.onUi { Setup.asked() } }
        }
        Shot(w, h).use { s ->
            s.onUi { before(s.app) }
            // one task and one habit are hidden, so their page has something to show
            s.onUi { s.app.update { st -> st.copy(tasks = st.tasks.mapIndexed { i, t -> if (i == 1) t.copy(hidden = true) else t }, habits = st.habits.mapIndexed { i, h -> if (i == 1) h.copy(hidden = true) else h },
                bin = listOf(Binned("bin", "2026-12-17T10:00:00Z", "Claude", tasks = st.tasks.take(6).map { it.copy(id = "gone-${it.id}") }, habits = st.habits.take(1).map { it.copy(id = "gone-${it.id}") }))) } }
            for ((name, go) in places) {
                s.onUi { s.app.add = null; s.app.modal = null; WhatsNew.open = emptyList(); AppLock.open(); go(s.app) }; s.quick(16)
                if (System.getenv("LIFORA_PAGE_PICTURES") != null) s.save("page-$size-$name")
                inspect(s, name, size, w)
            }
        }
        File("build/pages-$size.txt").writeText(found.joinToString("\n"))
        assertEquals("see docs/ARCHITECTURE.md, \"Every page is checked\"", "", found.joinToString("\n"))
    }

    private fun inspect(s: Shot, name: String, size: String, w: Int) {
        val look = Look(s)
        look.controls { n, words -> control(name, n, words, w) }
        var title = false
        // a small window has the same colours, and more that is half scrolled away
        val picture = if (size == "small") null else s.picture()
        look.pieces { n -> if (SemanticsProperties.Heading in n.config) title = true; words(name, n, picture) }
        if (!title) found += "NO TITLE\t$name"
    }

    private fun control(page: String, n: SemanticsNode, words: String, width: Int) {
        val b = n.boundsInWindow
        if (b.isEmpty) return
        val whole = b.height >= n.size.height - 1 && b.width >= n.size.width - 1
        val name = words.replace('\n', ' ').take(80)
        if (name.isBlank()) found += "NO NAME\t$page\t$b"
        if (SemanticsActions.SetText !in n.config && n.config.getOrNull(SemanticsProperties.Role) == null) found += "NO ROLE\t$page\t$name"
        if (whole && (b.width < 20 || b.height < 20)) found += "TOO SMALL\t$page\t$name\t${b.width.toInt()} x ${b.height.toInt()}"
        if (b.right > width + 1 || b.left < -1) found += "OUTSIDE\t$page\t$name"
    }

    private fun words(page: String, n: SemanticsNode, picture: PixelMap?) {
        val r = ArrayList<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
        val l = r.firstOrNull() ?: return
        val b = n.boundsInWindow
        if (b.width <= 1 || b.height <= 1 || generateSequence(n) { it.parent }.any { !it.layoutInfo.isPlaced }) return
        val text = l.layoutInput.text.text
        val short = text.replace('\n', ' ').take(80)
        if (short.isBlank()) return
        val lines = 0 until l.lineCount
        // a block in the calendar's hours is as big as its time; "5 steps: Pay rent, Pay..." is a taste of a template
        if (page != "calendar" && !Regex("""\d+ steps: """).containsMatchIn(text) && (lines.any { l.isLineEllipsized(it) } || l.multiParagraph.didExceedMaxLines)) found += "CUT\t$page\t$short"
        if (page != "calendar") for (i in lines) { val e = l.getLineEnd(i); if (i < l.lineCount - 1 && e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit()) found += "BROKEN\t$page\t$short" }
        val sp = l.layoutInput.style.fontSize.value
        if (sp < 9.9f) found += "TINY\t$page\t$short\t$sp"
        // what cannot be used now may be faint, and so is what is half scrolled away
        if (picture == null || short.length < 2 || b.height < n.size.height - 1 || generateSequence(n) { it.parent }.any { SemanticsProperties.Disabled in it.config }) return
        // a line that ends in the strip where a scrolling box melts away is on its way out of sight, as much as one that is cut (SheetScaffold.fadeEnds)
        if (page.startsWith("box-")) generateSequence(n.parent) { it.parent }.firstOrNull { SemanticsProperties.VerticalScrollAxisRange in it.config }?.let { box ->
            val at = box.config[SemanticsProperties.VerticalScrollAxisRange]; val edge = box.boundsInWindow
            if (at.value() < at.maxValue() && b.bottom > edge.bottom - FADE || at.value() > 0f && b.top < edge.top + FADE) return
        }
        val px = ArrayList<Color>()
        for (y in b.top.toInt().coerceAtLeast(0) until b.bottom.toInt().coerceAtMost(picture.height)) for (x in b.left.toInt().coerceAtLeast(0) until b.right.toInt().coerceAtMost(picture.width)) px += picture[x, y]
        if (px.isEmpty()) return
        val behind = px.groupingBy { it }.eachCount().maxBy { it.value }.key
        val best = px.map { contrast(it, behind) }.sortedDescending()[(px.size * .004).toInt()]
        val bold = (l.layoutInput.style.fontWeight?.weight ?: 400) >= 600
        // 3 and 4.5 of the colours themselves; letters this small are drawn with half-filled edges and measure about a quarter less
        val need = if (sp >= 18f || bold && sp >= 14f) 2.4f else 3.42f
        if (best < need) found += "FAINT\t$page\t$short\t${"%.2f".format(best)}"
    }
}
