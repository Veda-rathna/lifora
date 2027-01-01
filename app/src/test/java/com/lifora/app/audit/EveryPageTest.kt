package com.lifora.app.audit

import com.lifora.app.ui.login.SetupPages
import com.lifora.app.ui.login.SetupStep
import com.lifora.app.ui.login.LoginScreen
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.data.NewVersion
import com.lifora.app.data.ReleaseFile
import com.lifora.app.platform.DEVICE
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.LockGate
import com.lifora.app.ui.shell.Updates
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.contrast
import com.lifora.app.ui.theme.fitScale
import com.lifora.app.ui.theme.fitWords
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.LocalDate

/**
 * Opens every page of the phone app, every section, every side of a section and every form behind a "New..." or "Add..." button,
 * and checks the rules of docs/ARCHITECTURE.md, "Every page is checked". It finds the pages by itself, from the tabs, the More
 * sheet and the settings list, so a new page is checked from the day it is added, without a change here.
 *
 * Four phones: a usual one, a smaller one with larger words, a narrow one with large words, and one with the words twice as large. Then a tablet, a folding phone
 * that is open, and a phone on its side.
 * With recordRoborazziDebug it also takes a picture of each page and measures how well its words stand out;
 * LIFORA_LOOK=glass-light does that in another look. LIFORA_PAGES=money,add opens only the pages with these words in their name
 * (tools/quick-check). Everything found is in app/build/audit.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EveryPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val found = LinkedHashSet<String>()
    private val pages = LinkedHashSet<String>()
    private var size = ""
    /** The names in the bar at the bottom, or at the side of a tablet. */
    private var bar = emptyList<String>()

    @Before fun pin() { Harness.wearLook(); Dates.clock = { LocalDate.of(2026, 12, 18) }; nowMinOverride = 10 * 60 + 40; update(true) }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null; update(false) }
    /** With a newer Lifora waiting there is more on the pages. */
    private fun update(there: Boolean) {
        com.lifora.app.platform.Updater.shown = if (there) true else null; Updates.asks = !there
        Updates.found = if (there) NewVersion("9.9.9", "https://example.com", ReleaseFile("Lifora-9.9.9.apk", "https://example.com/x", 4_776_965, "0".repeat(64))) else null
    }

    @Test @Config(sdk = [35], qualifiers = "w412dp-h2600dp-xhdpi") fun `a usual phone`() = check("usual")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h2600dp-xhdpi", fontScale = 1.15f) fun `a smaller phone with larger words`() = check("small")
    @Test @Config(sdk = [35], qualifiers = "w320dp-h2600dp-xhdpi", fontScale = 1.3f) fun `a narrow phone with large words`() = check("narrow")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h3600dp-xhdpi", fontScale = 2f) fun `words twice as large`() = check("huge")
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h2000dp-xhdpi") fun `a tablet`() = check("tablet")
    @Test @Config(sdk = [35], qualifiers = "w673dp-h2000dp-xhdpi", fontScale = 1.3f) fun `an open folding phone with large words`() = check("fold")
    @Test @Config(sdk = [35], qualifiers = "w851dp-h393dp-land-xhdpi") fun `a phone on its side`() = check("side")

    /** One dp of the page and the size of its words: a smaller phone shows the usual page smaller (ui/theme/SameSize.kt), so it is measured in its own dp. */
    private val config get() = rule.activity.resources.configuration
    private val dp get() = rule.activity.resources.displayMetrics.density * fitScale(config.screenWidthDp, config.smallestScreenWidthDp)
    private val words get() = fitWords(config.fontScale)

    private fun check(name: String) {
        size = name + (Harness.LOOK?.let { "-$it" } ?: "")
        try { walk() } finally {
            File("build/audit").mkdirs()
            File("build/audit/$size.tsv").writeText(found.joinToString("\n"))
            File("build/audit/$size-pages.txt").writeText(pages.joinToString("\n"))
        }
        assertTrue("only ${pages.size} pages were opened: $pages", pages.size >= if (ONLY == null) 70 else 1)
        assertEquals("see docs/ARCHITECTURE.md, \"Every page is checked\"", "", found.joinToString("\n"))
    }

    // ---------- the walk ----------

    private fun walk() {
        // one task and one habit are hidden, so their page has something to show
        val store = Harness.store(Sample.sampleState().let { s -> s.copy(tasks = s.tasks.mapIndexed { i, t -> if (i == 1) t.copy(hidden = true) else t }, habits = s.habits.mapIndexed { i, h -> if (i == 1) h.copy(hidden = true) else h },
            bin = listOf(com.lifora.app.model.Binned("bin", "2026-12-17T10:00:00Z", "Claude", tasks = s.tasks.take(6).map { it.copy(id = "gone-${it.id}") }, habits = s.habits.take(1).map { it.copy(id = "gone-${it.id}") }))) }, true)
        val session = Harness.session()
        Harness.online()
        // the pages of a new installation, then the app
        val new = Harness.store(com.lifora.app.domain.StateRules.emptyState(), false)
        var start by mutableStateOf("First start")
        rule.setContent { LiforaTheme { when (start) { "First start" -> LoginScreen(session); in STEPS -> androidx.compose.runtime.key(start) { SetupPages(new, STEPS[start]) }; USE_STEP -> AppShell(session, Harness.user, new); else -> LockGate(session) { AppShell(session, Harness.user, store) } } } }
        for (p in listOf("First start") + STEPS.keys + USE_STEP) { rule.runOnUiThread { start = p }; rule.waitForIdle(); if (wanted(p)) look(p) }
        rule.runOnUiThread { start = "" }; rule.waitForIdle(); closeAll()
        bar = nodes(isTab).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        if (wanted("Home")) look("Home")
        if (wanted("Add")) step("Add") {
            tap(named("Add"))
            look("Add")
            val kinds = choices()
            closeAll()
            for (k in kinds) form("Add $k", named("Add"), inDialog(hasText(k) and hasClickAction()))
        }
        if (wanted("Search")) form("Search", named("Search everything"))
        if (wanted("Voice")) form("Voice", SemanticsMatcher("voice") { n -> names(n).any { "voice" in it.lowercase() } } and hasClickAction())
        if (wanted("Notifications")) step("Notifications") { tap(SemanticsMatcher("bell") { n -> names(n).any { it.startsWith("Notifications,") } } and hasClickAction()); look("Notifications"); back() }
        for (t in bar) if (t != "Home" && t != "More" && wanted(t)) step(t) { val open = { tap(isTab and hasContentDescription(t)) }; open(); page(t, open) }
        step("More") {
            tap(isTab and hasContentDescription("More")); if (ONLY == null) look("More")
            val places = choices()
            closeAll()
            for (p in places) if (wanted(p) || p == "Settings" && wanted("Locked")) step(p) { closeAll(); val open = { tap(isTab and hasContentDescription("More")); tap(inDialog(hasText(p) and hasClickAction())) }; open(); if (p == "Settings") settings() else page(p, open) }
        }
        if (wanted("Asset page")) step("Asset page") { closeAll(); tap(isTab and hasContentDescription("More")); tap(inDialog(hasText("Assets") and hasClickAction())); tap(hasText("Swift car") and hasClickAction()); look("Asset page"); back() }
    }

    /** The last section tab, which opens the ones that have no room. */
    private val MORE = listOf("More sections", "All money pages")

    private val STEPS = SetupStep.entries.associateBy { "First start, ${it.name.lowercase()}" }
    private val USE_STEP = "First start, an empty account"
    private fun wanted(name: String) = ONLY == null || ONLY.any { name.contains(it, ignoreCase = true) }

    /** One place: all its sections, the two sides some of them have, and what its add button opens. */
    private fun page(name: String, open: () -> Unit) {
        val sections = nodes(isTab).filter { it.config.contains(SemanticsProperties.Text) && names(it).none { n -> n in MORE } && names(it).none { n -> n in bar } }.map { it.config[SemanticsProperties.Text].first().text }.toMutableList()
        for (m in MORE) if (exists(named(m))) { tap(named(m)); sections += choices(); closeAll() }
        if (sections.isEmpty()) { look(name); adds(name); rows(name, open) }
        val eye = SemanticsMatcher("the eye") { n -> names(n).any { it.startsWith("Show hidden") } } and hasClickAction()
        if (exists(eye)) step("$name hidden") { tap(eye); look("$name hidden"); back() }
        for (s in sections.distinct()) step("$name $s") {
            fun go() { val direct = isTab and hasText(s); if (exists(direct)) tap(direct) else { tap(named(MORE.first { exists(named(it)) })); tap(inDialog(hasText(s, substring = true) and hasClickAction())) } }
            go()
            look("$name $s")
            adds("$name $s")
            rows("$name $s") { open(); go() }
            val sides = nodes(isRadio).filter { it.boundsInRoot.top < it.root().size.height * (if (rule.activity.resources.configuration.screenHeightDp < 500) .5f else .12f) }.map { names(it).first() to (it.config.getOrNull(SemanticsProperties.Selected) == true) }
            for ((side, on) in sides) if (!on && !side.first().isDigit()) step("$name $s $side") { tap(isRadio and hasText(side)); look("$name $s $side"); adds("$name $s $side") }
            // where the sides do not fit beside each other they are a list to choose from, with the open one's name on it
            val list = SemanticsMatcher("sides as a list") { n -> names(n).any { it == "Choose: $s" } } and hasClickAction()
            if (exists(list)) {
                tap(list); val all = choices(); closeAll()
                for (side in all) if (side != s) step("$name $s $side") { open(); go(); tap(list); tap(inDialog(hasText(side) and hasClickAction())); look("$name $s $side"); adds("$name $s $side") }
            }
        }
    }

    private fun settings() {
        look("Settings")
        for (p in SPage.shown) step("Settings ${p.label}") { tap(hasText(p.label) and hasClickAction()); look("Settings ${p.label}"); back() }
        step("What's new, the pop-up") {
            rule.runOnUiThread { WhatsNew.open = ReleaseNotes.of().take(2) }; rule.waitForIdle()
            assertTrue("nothing opened", dialogs() > 0); look("What's new, the pop-up"); closeAll()
        }
        step("Settings colour wheel") { tap(hasText(SPage.LOOK.label) and hasClickAction()); form("Settings colour wheel", named("Add a colour of your own")); back() }
        step("Settings hidden things") { tap(hasText(SPage.LOCK.label) and hasClickAction()); tap(hasText("Show them") and hasClickAction()); look("Settings hidden things"); back() }
        step("Locked") {
            try { rule.runOnUiThread { AppLock.lock() }; rule.waitForIdle(); look("Locked") } finally { rule.runOnUiThread { AppLock.open() }; rule.waitForIdle() }
        }
    }

    private val opened = HashSet<String>()
    private fun adds(page: String) {
        val all = nodes(hasClickAction()).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        for (add in all) if ((add.startsWith("New ") || add.startsWith("Add ")) && "voice" !in add && opened.add(add)) form("$page, $add", named(add))
    }

    /** What a tap on a row opens, and the menu at its end: the boxes for things that are there already. Each kind of box once. */
    private fun rows(page: String, home: () -> Unit) {
        val title = title()
        val pressable = nodes(hasClickAction()).filter { n -> n.config.getOrNull(SemanticsProperties.Role) == Role.Button && n.boundsInRoot.top > n.root().size.height * .06f }
        val rows = pressable.filter { it.config.contains(SemanticsProperties.Text) }.map { hasText(it.config[SemanticsProperties.Text].first().text) and hasClickAction() }.take(ROWS)
        val menus = pressable.flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.filter { it.startsWith("More ") || it.startsWith("Options") }.take(1).map(::named)
        for (m in rows + menus) step("$page, a row") {
            if (!exists(m)) return@step
            tap(m)
            if (dialogs() > 0) { val box = nodes(inDialog(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))).firstOrNull()?.let { names(it).firstOrNull() } ?: "menu"; if (opened.add("box $box ${if (box == "menu") page else ""}")) look("$page, $box"); closeAll() }
            // the row led to another page
            if (title() != title) home()
        }
    }
    private fun title() = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).firstOrNull()?.let { names(it).firstOrNull() }

    private fun form(page: String, vararg taps: SemanticsMatcher) = step(page) { taps.forEach(::tap); assertTrue("nothing opened", dialogs() > 0); look(page); closeAll() }

    private fun step(what: String, run: () -> Unit) {
        try { run() } catch (e: Throwable) { found += "COULD NOT OPEN\t$what\t${e.message?.lineSequence()?.firstOrNull()?.take(160)}"; closeAll() }
    }

    // ---------- the rules ----------

    private fun look(page: String) {
        pages += page
        val roots = rule.onAllNodes(isRoot()).fetchSemanticsNodes()
        val root = roots.last()
        each(root) { control(page, it, root) }
        val plain = rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().last()
        var title = false
        each(plain) { if (it.config.contains(SemanticsProperties.Heading)) title = true }
        if (!title && !page.endsWith(", menu")) found += "NO TITLE\t$page\tno words marked as heading()"
        // the calendar's title is the date between its arrows
        if (dialogs() == 0 && !page.startsWith("Calendar")) level(page)
        val picture = picture(page)
        each(plain) { words(page, it, picture) }
    }

    /** The title of a page stands over the left edge of what is below it, also on a wide screen. */
    private fun level(page: String) {
        val title = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).firstOrNull { !it.boundsInRoot.isEmpty } ?: return
        val first = nodes(isTab).filter { it.config.contains(SemanticsProperties.Text) && names(it).none { n -> n in bar } }.minOfOrNull { it.boundsInRoot.left } ?: return
        val apart = ((title.boundsInRoot.left - first) / dp).toInt()
        if (kotlin.math.abs(apart) > 24) found += "TITLE ASIDE\t$page\t$apart dp from the left edge of the tabs"
    }

    /** What can be pressed: big enough, inside the screen, with a name and a role for TalkBack. */
    private fun control(page: String, n: SemanticsNode, root: SemanticsNode) {
        val c = n.config
        val press = c.contains(SemanticsActions.OnClick)
        val seen = n.boundsInRoot
        if (!press && !c.contains(SemanticsActions.SetText) || seen.isEmpty) return
        val d = dp
        val name = names(n).joinToString(" | ").replace('\n', ' ').take(80)
        val touch = n.touchBoundsInRoot
        val whole = seen.height >= n.size.height - 1 && seen.width >= n.size.width - 1
        if (whole && (touch.width < 43.5f * d || touch.height < 43.5f * d)) found += "TOO SMALL\t$page\t$name\t${(touch.width / d).toInt()} x ${(touch.height / d).toInt()} dp"
        if (name.isBlank()) found += "NO NAME\t$page\t${n.boundsInRoot}"
        if (press && !c.contains(SemanticsActions.SetText) && c.getOrNull(SemanticsProperties.Role) == null && name !in SHEET && !name.endsWith("o'clock")) found += "NO ROLE\t$page\t$name"
        if (seen.right > root.size.width + 1 || seen.left < -1) found += "OUTSIDE\t$page\t$name"
    }

    /** Words: never cut, never broken in the middle, never tiny, and easy to tell from what is behind them. */
    private fun words(page: String, n: SemanticsNode, picture: Bitmap?) {
        val r = ArrayList<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
        val l = r.firstOrNull() ?: return
        val b = n.boundsInRoot
        if (b.width <= 1 || b.height <= 1 || generateSequence(n) { it.parent }.any { !it.layoutInfo.isPlaced }) return
        val text = l.layoutInput.text.text
        val short = text.replace('\n', ' ').take(80)
        if (DEVICE != "phone" && Regex("""\b(this|your|the) phone\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) found += "WRONG DEVICE\t$page\t$short"
        val sp = l.layoutInput.style.fontSize.value
        val lines = 0 until l.lineCount
        val whole = b.height >= n.size.height - 1 && b.width >= n.size.width - 1
        val wide = lines.maxOf { l.getLineRight(it) - l.getLineLeft(it) }
        // a block in the calendar's hours is as big as its time; it says its whole name to TalkBack and opens with a tap
        val hours = page.startsWith("Calendar")
        // "5 steps: Pay rent, Pay..." is a taste of what is in a template
        val taste = Regex("""\d+ steps: """).containsMatchIn(text)
        if (!hours && !taste) if (lines.any { l.isLineEllipsized(it) } || l.multiParagraph.didExceedMaxLines || whole && (wide > b.width + 3 || l.multiParagraph.height > b.height + 6)) found += "CUT\t$page\t$short"
        if (sp * words < 10.9f) found += "TINY\t$page\t$short\t$sp sp"
        if (!hours) for (i in lines) { val e = l.getLineEnd(i); if (i < l.lineCount - 1 && e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit()) found += "BROKEN\t$page\t$short" }
        // what cannot be used now may be faint, and what is half scrolled away fades
        // a small window stands somewhere in the picture, not at its corner; its colours are those of a sheet
        if (!whole || picture == null || n.root().size.width < rule.activity.window.decorView.width * .98f || n.root().size.height < rule.activity.window.decorView.height * .9f || short.isBlank() || generateSequence(n) { it.parent }.any { it.config.contains(SemanticsProperties.Disabled) }) return
        // under the tab bar at the bottom
        if (n.root().size.height - b.bottom < 110 * dp) return
        val best = standsOut(picture, n)
        val bold = (l.layoutInput.style.fontWeight?.weight ?: 400) >= 600
        // 3 and 4.5, less a little for thin letters whose edges are half drawn
        val need = if (sp >= 18f || bold && sp >= 14f) 2.9f else 4.4f
        if (best < need) found += "FAINT\t$page\t$short\t${"%.2f".format(best)}"
    }

    /** The contrast between the most common colour where [n] is and the words on it. */
    private fun standsOut(picture: Bitmap, n: SemanticsNode): Float {
        val b = n.boundsInRoot
        val k = picture.width.toFloat() / n.root().size.width
        val x0 = (b.left * k).toInt().coerceIn(0, picture.width - 1); val x1 = (b.right * k).toInt().coerceIn(x0 + 1, picture.width)
        val y0 = (b.top * k).toInt().coerceIn(0, picture.height - 1); val y1 = (b.bottom * k).toInt().coerceIn(y0 + 1, picture.height)
        val px = IntArray((x1 - x0) * (y1 - y0)); picture.getPixels(px, 0, x1 - x0, x0, y0, x1 - x0, y1 - y0)
        val ground = Appearance.colors(true).bg
        for (i in px.indices) if (px[i] ushr 24 != 255) px[i] = Color(px[i]).compositeOver(ground).toArgb()
        val behind = Color(px.toList().groupingBy { it }.eachCount().maxBy { it.value }.key)
        val all = px.map { contrast(Color(it), behind) }.sortedDescending()
        // one short word in a wide field has few pixels of its own
        return all[(all.size * .004).toInt().coerceAtMost(20)]
    }

    /** Only recordRoborazziDebug takes pictures. */
    private fun picture(page: String): Bitmap? {
        val file = File("build/outputs/roborazzi/audit/$size/${page.replace(Regex("[^A-Za-z0-9]+"), "-")}.png")
        file.parentFile!!.mkdirs(); file.delete()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(file.path)
        return if (file.exists()) BitmapFactory.decodeFile(file.path) else null
    }

    // ---------- hands ----------

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private val isRadio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private fun named(name: String) = hasContentDescription(name) and hasClickAction()
    private fun inDialog(m: SemanticsMatcher) = m and hasAnyAncestor(isDialog())
    private fun nodes(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes()
    private fun exists(m: SemanticsMatcher) = nodes(m).isNotEmpty()
    private fun dialogs() = nodes(isDialog()).size + nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.IsPopup)).size
    private fun tap(m: SemanticsMatcher) {
        val n = rule.onAllNodes(m).onFirst()
        // a phone on its side shows only part of a page
        runCatching { n.performScrollTo() }
        n.performClick(); rule.mainClock.advanceTimeBy(2500); rule.waitForIdle() }
    private fun closeAll() { var n = 0; while (nodes(isDialog()).isNotEmpty() && n++ < 5) back() }
    private fun back() {
        rule.runOnUiThread {
            val d = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }
            if (d is ComponentDialog) d.onBackPressedDispatcher.onBackPressed() else rule.activity.onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
    }

    /** The names of the choices in the open sheet or menu. */
    private fun choices(): List<String> = nodes(inDialog(hasClickAction())).filter { !it.config.contains(SemanticsActions.SetText) }.mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }

    private fun names(n: SemanticsNode): List<String> = ArrayList<String>().also { l ->
        each(n) { x ->
            x.config.getOrNull(SemanticsProperties.ContentDescription)?.let { l += it }
            x.config.getOrNull(SemanticsProperties.Text)?.forEach { l += it.text }
            x.config.getOrNull(SemanticsProperties.EditableText)?.let { l += it.text }
        }
    }

    private fun each(n: SemanticsNode, f: (SemanticsNode) -> Unit) { f(n); n.children.forEach { each(it, f) } }
    private fun SemanticsNode.root(): SemanticsNode = generateSequence(this) { it.parent }.last()

    private companion object {
        /** Null: every page, as before a merge. */
        val ONLY = System.getenv("LIFORA_PAGES")?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
        /** The system's own dimmed area behind a sheet. */
        val SHEET = setOf("Close sheet")
        /** How many rows of a page are pressed. */
        const val ROWS = 6
    }
}
