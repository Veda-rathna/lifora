package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Edition
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

/**
 * Taps through the whole app offline with the sample data: every page, its header button and "..." menus, the main
 * things one does, and the back button. The screen is very tall so lazy lists compose all their rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h4000dp")
class TapThroughTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var store: StateStore
    private val problems = ArrayList<String>()
    private val oldClock = Dates.clock

    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) }; nowMinOverride = 10 * 60 + 40 }
    @After fun unpin() { Dates.clock = oldClock; nowMinOverride = null; money.after() }
    /** [startMoney]: the code runs as the app Money, whose pages are in the bar and under More. */
    private val money = com.lifora.app.InMoney()
    private fun startMoney() { money.before(); start() }

    private fun start(synced: Boolean? = null) {
        store = if (synced == null) Harness.store(Sample.sampleState()) else Harness.store(Sample.sampleState(), synced)
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
        closeAll()
    }

    private val state get() = store.state.value
    private fun dialogs() = rule.onAllNodes(isDialog()).fetchSemanticsNodes().size

    /** Android's back button, sent to whatever is on top (a sheet or dialog has its own window). */
    private fun back() {
        rule.runOnUiThread {
            val d = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }
            if (d is ComponentDialog) d.onBackPressedDispatcher.onBackPressed()
            else if (d != null) @Suppress("DEPRECATION") d.onBackPressed()
            else rule.activity.onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
    }

    private fun closeAll() { var n = 0; while (dialogs() > 0 && n++ < 4) back() }

    private fun tap(m: SemanticsMatcher) {
        rule.onAllNodes(m).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun exists(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun named(label: String) = hasText(label) or hasContentDescription(label)
    private fun barTab(label: String) = isTab and hasContentDescription(label)
    private fun cd(label: String) = hasContentDescription(label) and hasClickAction()
    private fun button(label: String) = named(label) and hasClickAction()
    private fun inDialog(m: SemanticsMatcher) = m and hasAnyAncestor(isDialog())
    private val SemanticsNode.descriptions get() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    /** Every word on screen, to tell pages apart. */
    private fun words(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            out += n.descriptions
            n.children.forEach(::walk)
        }
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
        return out
    }

    /** Every place under More, by name. */
    private val PLACES = listOf("Habits", "Goals", "Focus", "Progress", "Assets", "Renewals", "Settings")

    /** A tab of the bar, or a place under More. */
    private fun goTab(label: String) {
        closeAll()
        if (Edition.money && label == "Money") return tap(barTab("Overview"))
        if (label in PLACES) {
            tap(barTab("More"))
            tap(inDialog(hasText(label) and hasClickAction()))
        } else tap(barTab(label))
        assertEquals("sheet still open after going to $label", 0, dialogs())
    }

    /** A section tab by its label; sections that do not fit are in the "More" sheet. */
    private fun goSection(label: String) {
        closeAll()
        if (Edition.money) {
            val page = MONEY_VIEWS.first { it.second == label || it.first == "goals" && label == "Savings" }.let { if (exists(barTab(it.second))) it.second else if (it.first == "goals") "Goals" else it.second }
            if (exists(barTab(page))) { tap(barTab(page)); rule.onNode(barTab(page)).assertIsSelected() } else { tap(barTab("More")); tap(inDialog(hasText(page) and hasClickAction())); rule.onNode(barTab("More")).assertIsSelected() }
            return assertEquals("More still open after $label", 0, dialogs())
        }
        val direct = isTab and hasText(label)
        if (exists(direct)) tap(direct)
        else {
            tap(cd("More sections"))
            assertTrue("More sections did not open", dialogs() > 0)
            tap(inDialog(hasText(label, substring = true) and hasClickAction()))
        }
        assertEquals("More sections sheet still open after $label", 0, dialogs())
        rule.onNode(isTab and hasText(label)).assertIsSelected()
    }

    /** Down a list until [m] is there: what is far below is not drawn yet. */
    private fun scrollTo(m: SemanticsMatcher) {
        if (!exists(m)) rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(m)
        rule.waitForIdle()
        assertTrue("not on the page", exists(m))
    }

    /** Every "..." on the page (first two of a kind) and the header button open something that Back closes. */
    private fun pokePage(page: String, headerButtons: List<String>) {
        assertTrue("$page shows nothing", words().size > 8)
        val menu = SemanticsMatcher("a ... menu") { n -> n.descriptions.any { it.startsWith("More ") && it != "More sections" } } and hasClickAction()
        val seen = HashMap<String, Int>()
        val count = rule.onAllNodes(menu).fetchSemanticsNodes().size
        for (i in 0 until count) {
            val nodes = rule.onAllNodes(menu)
            if (i >= nodes.fetchSemanticsNodes().size) break
            val name = nodes.fetchSemanticsNodes()[i].descriptions.first()
            val kind = name.split(' ').take(2).joinToString(" ")
            if ((seen.merge(kind, 1, Int::plus) ?: 1) > 2) continue
            nodes[i].performClick()
            rule.waitForIdle()
            if (dialogs() == 0) problems += "$page: '$name' opened nothing"
            back()
            if (dialogs() != 0) { problems += "$page: Back did not close '$name'"; closeAll() }
        }
        val found = headerButtons.filter { exists(cd(it)) }
        if (headerButtons.isNotEmpty() && found.isEmpty()) problems += "$page: no header button $headerButtons"
        for (b in found.take(1)) {
            tap(cd(b))
            if (dialogs() == 0) problems += "$page: '$b' opened nothing"
            back()
            if (dialogs() != 0) { problems += "$page: Back did not close '$b'"; closeAll() }
        }
    }

    private fun report() = assertTrue(problems.joinToString("\n"), problems.isEmpty())

    @Test fun `every bottom bar and More page opens, and its menus`() {
        start()
        val pages = listOf(
            "Home" to listOf("Add"), "Calendar" to listOf("New task"), "Tasks" to listOf("New task"), 
            "Habits" to listOf("New habit"), "Goals" to listOf("New goal"), "Focus" to emptyList(), "Progress" to emptyList(),
            "Assets" to listOf("New asset"), "Renewals" to listOf("New renewal"), "Settings" to emptyList(), "Home" to emptyList(),
        )
        var last = emptyList<String>()
        for ((page, header) in pages) {
            goTab(page)
            val now = words()
            assertNotEquals("$page looks like the page before", last, now)
            last = now
            pokePage(page, header)
        }
        tap(SemanticsMatcher("notifications") { n -> n.descriptions.any { it.startsWith("Notifications") } } and hasClickAction())
        pokePage("Notifications", emptyList())
        back()
        tap(cd("Search everything"))
        assertTrue("search did not open", dialogs() > 0)
        back()
        assertEquals(0, dialogs())
        report()
    }

    @Test fun `tasks sections`() {
        start(); goTab("Tasks")
        for (tab in listOf("Plans", "Done", "To do")) { goSection(tab); pokePage("Tasks/$tab", listOf(if (tab == "Plans") "Import schedule" else "New task")) }
        // Waiting and Someday are closed headings on To do, Archived on Done
        val waiting = Inbox.listFor(Inbox.TAB_WAITING, state.tasks).first().title
        assertFalse("Waiting is open", exists(hasText(waiting) and hasClickAction()))
        scrollTo(hasText("Waiting") and hasClickAction()); tap(hasText("Waiting") and hasClickAction()); scrollTo(hasText(waiting) and hasClickAction())
        report()
    }

    @Test fun `money sections`() {
        startMoney(); goTab("Money")
        val adds = listOf(
            "Overview" to "Add to Money", "Expenses" to "Add expense", "Bills" to "New bill", "Budgets" to "New budget", "Income" to "Add income",
            "Accounts" to "New account", "Goals" to "New savings goal", "Owed and shared" to "Add money owed", "Trading" to "New trade",
        )
        assertEquals(MONEY_VIEWS.map { it.second }, adds.map { it.first })
        for ((tab, add) in adds) { goSection(tab); pokePage("Money/$tab", listOf(add)) }
        // what stands inside a page
        goSection("Bills"); tap(hasText("Subscriptions only") and hasClickAction()); pokePage("Money/Bills/subscriptions", listOf("New subscription"))
        goSection("Expenses"); scrollTo(hasText("Month report") and hasClickAction()); tap(hasText("Month report") and hasClickAction())
        assertTrue(exists(cd("All expenses"))); back(); assertFalse("Back did not close the month report", exists(cd("All expenses")))
        report()
    }

    @Test fun `places under More`() {
        start(); goTab("Progress")
        for (s in listOf("Insights", "Week review")) { goSection(s); pokePage("Progress/$s", emptyList()) }
        // from one place to another of the same kind, and Back goes Home, not through each of them
        goTab("Goals"); goTab("Habits")
        assertTrue(exists(cd("New habit")))
        back()
        rule.onNode(barTab("Home")).assertIsSelected()
        goTab("Renewals"); goTab("Assets")
        // one asset's own page, and back
        tap(hasText("Swift car") and hasClickAction())
        pokePage("Asset page", listOf("New schedule"))
        back()
        assertTrue("Back from an asset page did not return to the list", exists(cd("New asset")))
        report()
    }

    @Test fun `every Add menu item opens its form and Close closes it`() {
        start()
        for (item in listOf("Task", "Habit", "Goal", "Renewal", "Asset")) {
            goTab("Home")
            tap(cd("Add"))
            assertTrue("Add menu did not open", dialogs() > 0)
            tap(inDialog(hasText(item) and hasClickAction()))
            if (dialogs() == 0) { problems += "$item: no form"; continue }
            if (!exists(inDialog(cd("Close")))) problems += "$item: no Close button" else tap(inDialog(cd("Close")))
            if (dialogs() != 0) { problems += "$item: Close left ${dialogs()} window(s) open"; closeAll() }
        }
        report()
    }

    @Test fun `a template can be made, edited and used`() {
        start(); goTab("Home")
        fun openPicker() { tap(cd("Add")); tap(inDialog(hasText("Task") and hasClickAction())); tap(inDialog(button("From template"))) }
        fun field(label: String) = inDialog(hasSetTextAction() and hasContentDescription(label))
        openPicker()
        tap(inDialog(button("New template")))
        rule.onNode(field("Template name")).performTextInput("Monthly shopping")
        rule.onNode(field("New step")).performTextInput("Rice")
        tap(inDialog(cd("Add step")))
        // typed, but the plus was not pressed
        rule.onNode(field("New step")).performTextInput("Oil")
        tap(inDialog(button("Save")))
        val made = state.templates.single { it.name == "Monthly shopping" }
        assertEquals(listOf("Rice", "Oil"), made.steps)
        // back in the list; a ready-made one can be edited there
        tap(inDialog(cd("Edit Trip packing")))
        rule.onAllNodes(field("Step name")).onFirst().performTextReplacement("Shirts")
        tap(inDialog(button("Save")))
        assertEquals("Shirts", state.templates.single { it.name == "Trip packing" }.steps[0])
        assertEquals(1, com.lifora.app.domain.Templates.allTemplates(state).count { it.name == "Trip packing" })
        // a tap on the row adds the task
        tap(inDialog(hasText("Monthly shopping") and hasClickAction()))
        assertEquals(0, dialogs())
        val task = state.tasks.first()
        assertEquals("Monthly shopping", task.title)
        assertEquals(listOf("Rice", "Oil"), task.steps?.map { it.title })
    }

    /**
     * Ticks the first [upTo] things on the page whose tick is named like [name]. Each must be struck out at once, change the data,
     * and offer an Undo that puts everything back exactly.
     */
    private fun tickAndUndo(page: String, name: Regex, upTo: Int = 3) {
        val tick = SemanticsMatcher("a tick $name") { n -> n.descriptions.any { name.matches(it) } } and hasClickAction()
        val names = rule.onAllNodes(tick).fetchSemanticsNodes().map { n -> n.descriptions.first { name.matches(it) } }.distinct().take(upTo)
        assertTrue("$page has nothing to tick like $name", names.isNotEmpty())
        for (n in names) {
            val before = state
            val struck = struckOut()
            rule.mainClock.autoAdvance = false
            rule.onAllNodes(cd(n)).onFirst().performClick()
            rule.mainClock.advanceTimeBy(200)
            assertTrue("$page: \"$n\" is not struck out", struckOut() > struck)
            rule.mainClock.autoAdvance = true
            rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
            assertTrue("$page: \"$n\" changed nothing", state != before)
            val undo = if (dialogs() > 0) inDialog(button("Undo")) else button("Undo")
            assertTrue("$page: no Undo after \"$n\"", exists(undo))
            tap(undo)
            assertEquals("$page: Undo after \"$n\" did not put it back", before, state)
        }
    }
    private fun struckOut() = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Done") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun `ticks on Home and in the day summary`() {
        start(); tickAndUndo("Home", Regex("Mark .* done"), 4)
        if (exists(button("Summary"))) {
            tap(button("Summary"))
            tickAndUndo("Day summary", Regex("Mark .* done"))
            tickAndUndo("Day summary", Regex("Check in (Read|No sugar|Meditate).*"))
        }
    }

    @Test fun `ticks on Tasks and Goals`() {
        start(); goTab("Tasks"); tickAndUndo("Tasks", Regex("Mark .* done"), 4)
        goTab("Goals"); tickAndUndo("Goals", Regex("Mark .* done"))
    }

    @Test fun `a step ticked by mistake on a goal is taken back later`() {
        start(); goTab("Goals")
        val mark = SemanticsMatcher("a step to tick") { n -> n.descriptions.any { it.startsWith("Mark ") } } and hasClickAction()
        val title = rule.onAllNodes(mark).fetchSemanticsNodes().first().descriptions.first { it.startsWith("Mark ") }.removePrefix("Mark ").removeSuffix(" done")
        val before = state
        tap(cd("Mark $title done")); rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
        assertTrue("nothing was ticked", state != before)
        // the message with Undo is long gone
        rule.mainClock.advanceTimeBy(20_000); rule.waitForIdle()
        val folds = rule.onAllNodes(hasText("Steps done") and hasClickAction())
        for (i in folds.fetchSemanticsNodes().indices) folds[i].performClick()
        rule.waitForIdle()
        tap(cd("Reopen $title"))
        assertEquals("the step is not as it was", before.tasks, state.tasks)
    }

    @Test fun `ticks on Habits`() {
        start(); goTab("Habits"); tickAndUndo("Habits", Regex("Mark (?!Drink).* done today"))
    }

    @Test fun `ticks on Money`() {
        startMoney(); goTab("Money")
        goSection("Bills"); tickAndUndo("Bills", Regex("Mark .* paid"))
        // the circle stands beside a subscription only in the week it is due
        tap(hasText("Subscriptions only") and hasClickAction())
        val sub = state.subscriptions.first { !it.isExpense && it.status == "active" }
        fun due(date: String) { rule.runOnUiThread { store.update { st -> st.copy(subscriptions = st.subscriptions.map { if (it.id == sub.id) it.copy(nextRenewal = date, autopay = null) else it }) } }; rule.waitForIdle() }
        due("2027-03-01"); assertTrue("a circle months before the date", !exists(cd("Mark ${sub.name} paid")))
        due("2026-12-22"); tickAndUndo("Subscriptions", Regex("Mark .* paid"))
        goSection("Income"); tickAndUndo("Income", Regex("Mark .* received"))
    }

    @Test fun `the page stays put when the connection goes and comes back`() {
        Harness.online()
        // a new installation has its first look written down and passes it on as soon as the data is in Drive, which would be one more thing to save here
        com.lifora.app.ui.shell.UiPrefs(rule.activity).set("look", null)
        start(synced = false)
        fun status(s: com.lifora.app.data.SyncStatus, waiting: Int) {
            fun <T> set(name: String, v: T) { @Suppress("UNCHECKED_CAST") (com.lifora.app.data.StateStore::class.java.getDeclaredField(name).apply { isAccessible = true }.get(store) as kotlinx.coroutines.flow.MutableStateFlow<T>).value = v }
            rule.runOnUiThread { set("_pending", waiting); set("_status", s) }
        }
        fun title() = rule.onAllNodes(hasText("Home")).fetchSemanticsNodes().minOf { it.positionInRoot.y }
        val y = title()
        rule.mainClock.autoAdvance = false
        for ((s, n, text) in listOf(Triple(com.lifora.app.data.SyncStatus.OFFLINE, 2, "Offline"), Triple(com.lifora.app.data.SyncStatus.SAVED, 0, "All changes saved"))) {
            status(s, n)
            var seen = false
            repeat(40) { rule.mainClock.advanceTimeBy(100); assertEquals("the page moved ($s)", y, title(), 0.5f); seen = seen || exists(hasText(text, substring = true)) }
            assertTrue("no note says \"$text\"", seen)
        }
        rule.mainClock.advanceTimeBy(6000)
        assertTrue("the note stays for ever", !exists(hasText("All changes saved")))
    }

    @Test fun `add a task, complete it, undo`() {
        start(); goTab("Tasks")
        tap(cd("New task"))
        rule.onAllNodes(inDialog(hasSetTextAction())).onFirst().performTextInput("Tap test task")
        rule.waitForIdle()
        tap(inDialog(button("Save")))
        closeAll()
        val added = state.tasks.filter { it.title == "Tap test task" }
        assertEquals("task not added", 1, added.size)
        assertTrue(added[0].history.isEmpty())

        tap(cd("Mark Tap test task done"))
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() // the row shows its tick and leaves first
        fun task() = state.tasks.first { it.title == "Tap test task" }
        assertEquals("task not completed", 1, task().history.size)
        assertTrue("no Undo after completing", exists(button("Undo")))
        tap(button("Undo"))
        assertTrue("Undo did not reopen the task", task().history.isEmpty())
    }

    @Test fun `add an expense`() {
        startMoney(); goTab("Money")
        val before = state.manualExpenses.size
        tap(cd("Add to Money"))
        tap(inDialog(button("Expense")))
        rule.onAllNodes(inDialog(hasSetTextAction())).onFirst().performTextReplacement("1234")
        rule.waitForIdle()
        tap(inDialog(button("Save")))
        assertEquals(before + 1, state.manualExpenses.size)
        assertTrue("amount not saved", state.manualExpenses.any { it.amount == 1234.0 })
        assertEquals("form stayed open", 0, dialogs())
    }

    @Test fun `an expense can repeat`() {
        startMoney(); goTab("Money")
        val before = state
        tap(cd("Add to Money")); tap(inDialog(button("Expense")))
        rule.onAllNodes(inDialog(hasSetTextAction())).onFirst().performTextReplacement("1500")
        rule.waitForIdle()
        tap(inDialog(hasText("Repeats", substring = true) and hasClickAction()))
        tap(inDialog(button("Save")))
        assertEquals("form stayed open", 0, dialogs())
        val rule = state.subscriptions.single { s -> before.subscriptions.none { it.id == s.id } }
        assertTrue(rule.isExpense); assertEquals(1500.0, rule.amount, 0.0); assertTrue(rule.nextRenewal > com.lifora.app.domain.Dates.today())
        assertEquals(rule.id, state.manualExpenses.single { e -> before.manualExpenses.none { it.id == e.id } }.repeatId)
    }

    private fun type(i: Int, text: String) { rule.onAllNodes(inDialog(hasSetTextAction()))[i].performTextReplacement(text); rule.waitForIdle() }

    @Test fun `a bill comes once or again`() {
        startMoney(); goTab("Money"); goSection("Bills")
        val before = state
        tap(cd("New bill")); type(0, "Property tax"); type(1, "2400")
        tap(inDialog(hasText("Once") and hasClickAction())); tap(inDialog(button("Save")))
        assertEquals(0, dialogs())
        val once = state.tasks.single { t -> before.tasks.none { it.id == t.id } }
        assertEquals(2400.0, once.amount!!, 0.0); assertEquals(null, once.recurrence); assertEquals(before.subscriptions.size, state.subscriptions.size)
        // it opens as a bill, with its amount in sight
        tap(hasText("Property tax") and hasClickAction()); assertTrue(exists(inDialog(hasText("Edit bill"))))
        type(1, "2500"); tap(inDialog(button("Save")))
        assertEquals(2500.0, state.tasks.single { it.id == once.id }.amount!!, 0.0)

        tap(cd("New bill")); type(0, "Water"); type(1, "300"); tap(inDialog(button("Save")))
        val again = state.subscriptions.single { s -> before.subscriptions.none { it.id == s.id } }
        assertTrue(again.isExpense && again.autopay != true); assertEquals("Water", again.name)
    }

    @Test fun `a subscription is a kind of bill, and what was typed stays`() {
        startMoney(); goTab("Money")
        val before = state
        tap(cd("Add to Money")); tap(inDialog(button("Bill"))); type(0, "Netflix"); type(1, "199")
        tap(inDialog(hasText("Subscription") and hasClickAction()))
        assertTrue(exists(inDialog(hasText("New subscription"))))
        tap(inDialog(hasText("Free trial") and hasClickAction())); tap(inDialog(button("Save")))
        val s = state.subscriptions.single { s -> before.subscriptions.none { it.id == s.id } }
        assertEquals("Netflix", s.name); assertEquals(199.0, s.amount, 0.0); assertTrue(!s.isExpense)
        assertEquals("trial", s.status); assertEquals(com.lifora.app.domain.Dates.addMonths(com.lifora.app.domain.Dates.today(), 1), s.nextRenewal)
        // and back again
        tap(cd("Add to Money")); tap(inDialog(button("Bill"))); type(0, "Milk"); type(1, "60")
        tap(inDialog(hasText("Subscription") and hasClickAction())); tap(inDialog(hasText("Bill") and hasClickAction())); tap(inDialog(button("Save")))
        val b = state.subscriptions.single { x -> x.id != s.id && before.subscriptions.none { it.id == x.id } }
        assertEquals("Milk", b.name); assertTrue(b.isExpense); assertEquals(com.lifora.app.domain.Dates.today(), b.nextRenewal)
    }

    @Test fun `received money is a kind of income, and the amount stays`() {
        startMoney(); goTab("Money")
        val before = state
        tap(cd("Add to Money")); tap(inDialog(button("Income"))); type(1, "500")
        tap(inDialog(hasText("Received money") and hasClickAction())); tap(inDialog(button("Save")))
        assertEquals(500.0, state.received.single { r -> before.received.none { it.id == r.id } }.amount, 0.0)
        assertEquals(before.incomes, state.incomes)
    }

    @Test fun `a new task shows how often and the reminder at once`() {
        start(); goTab("Tasks")
        val before = state
        fun make(name: String, repeat: String): com.lifora.app.model.Task {
            tap(cd("New task")); type(0, name)
            assertTrue(exists(inDialog(hasContentDescription("Remind me before", substring = true))))
            tap(inDialog(hasContentDescription("Repeat: Never"))); tap(inDialog(hasText(repeat) and hasClickAction())); tap(inDialog(button("Save"))); 
            if (dialogs() > 0) tap(inDialog(button("Keep both")))
            return state.tasks.single { t -> t.title == name && before.tasks.none { it.id == t.id } }
        }
        val w = make("Water plants", "Every week").recurrence!!
        assertEquals(1 to "week", w.every to w.unit)
        val o = make("Haircut", "Other").recurrence!!
        assertEquals(1 to "month", o.every to o.unit)
    }

    @Test fun `income that repeats is not received until the person says so`() {
        startMoney(); goTab("Money"); goSection("Income")
        val had = state.incomes.map { it.id }
        tap(cd("Add income")); type(1, "45000"); tap(inDialog(button("Save")))
        assertTrue(state.incomes.single { it.id !in had }.receipts.isEmpty())
        val two = state.incomes.map { it.id }
        tap(cd("Add income")); type(1, "700"); tap(inDialog(hasText("Repeats") and hasClickAction())); tap(inDialog(button("Save")))
        assertEquals(700.0, state.incomes.single { it.id !in two }.receipts.single().amount, 0.0)
    }

    @Test fun `an expense in a group gets its own category`() {
        startMoney(); goTab("Money"); goSection("Owed and shared")
        val g = state.groups.first { it.members.size > 1 }
        scrollTo(hasText(g.name) and hasClickAction())
        tap(hasText(g.name) and hasClickAction())
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Snacks"); rule.onAllNodes(hasSetTextAction())[1].performTextReplacement("80"); rule.waitForIdle()
        tap(SemanticsMatcher("the category") { n -> n.descriptions.any { it.startsWith("Category: ") } } and hasClickAction())
        tap(inDialog(hasText("Shopping") and hasClickAction())); tap(button("Add"))
        val x = state.groups.first { it.id == g.id }.expenses.last()
        assertEquals("Snacks" to "shopping", x.title to x.categoryId)
        // and it can be changed
        tap(hasText("Snacks") and hasClickAction()); tap(inDialog(hasContentDescription("Category: Shopping"))); tap(inDialog(hasText("Health") and hasClickAction())); tap(inDialog(button("Save")))
        assertEquals("health", state.groups.first { it.id == g.id }.expenses.last().categoryId)
    }

    @Test fun `the person chooses what the pie chart shows`() {
        startMoney(); goTab("Money"); goSection("Expenses")
        tap(cd("Choose categories")); tap(inDialog(hasText("My choice") and hasClickAction()))
        val box = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
        assertEquals(5, rule.onAllNodes(inDialog(box and isOn())).fetchSemanticsNodes().size)
        // five are chosen: no sixth until one goes
        val first = rule.onAllNodes(inDialog(box and isOn())).onFirst().fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        assertTrue(rule.onAllNodes(inDialog(box and isOff())).fetchSemanticsNodes().all { it.config.contains(SemanticsProperties.Disabled) })
        tap(inDialog(box and hasText(first))); tap(inDialog(button("Save")))
        val chosen = state.settings.chartCategories!!
        assertEquals(4, chosen.size); assertTrue(state.categories.first { it.name == first }.id !in chosen)
        tap(cd("Choose categories")); tap(inDialog(hasText("The largest") and hasClickAction())); tap(inDialog(button("Save")))
        assertEquals(null, state.settings.chartCategories)
    }

    @Test fun `the plus on Money adds everything that moves money`() {
        startMoney(); goTab("Money")
        for (item in listOf("Expense", "Bill", "Income", "Transfer", "Budget", "Account")) {
            tap(cd("Add to Money")); tap(inDialog(button(item)))
            assertTrue("$item opened nothing", dialogs() > 0)
            back(); closeAll()
        }
    }

    @Test fun `an account opens, and an expense paid from it moves its balance`() {
        startMoney(); goTab("Money"); goSection("Accounts")
        val cash = state.accounts.first { it.kind == "cash" }
        val was = com.lifora.app.domain.Accounts.balance(state, cash)
        tap(hasText(cash.name) and hasClickAction())
        assertTrue(exists(button("Set balance")))
        tap(cd("Add to Money")); tap(inDialog(button("Expense")))
        rule.onAllNodes(inDialog(hasSetTextAction())).onFirst().performTextReplacement("120")
        rule.waitForIdle()
        tap(inDialog(button("Save")))
        val e = state.manualExpenses.first()
        assertTrue("the expense has no account", e.accountId != null)
        val a = state.accounts.first { it.id == e.accountId }
        val moved = com.lifora.app.domain.Accounts.balance(state, a)
        val before = com.lifora.app.domain.Accounts.balance(state.copy(manualExpenses = state.manualExpenses.drop(1)), a)
        assertEquals(before - 120, moved, 0.001)
        if (a.id == cash.id) assertEquals(was - 120, moved, 0.001)
        back()
        assertTrue("Back did not return to the list", exists(button("Transfer between accounts")))
    }

    @Test fun `tick a habit`() {
        start(); goTab("Habits")
        val log = state.habits.map { it.log }
        val tick = SemanticsMatcher("habit tick") { n -> n.descriptions.any { it.startsWith("Mark ") && it.endsWith(" done today") } } and hasClickAction()
        tap(tick)
        assertNotEquals("habit tick did nothing", log, state.habits.map { it.log })
    }

    @Test fun `mark a bill paid`() {
        startMoney(); goSection("Bills")
        val paid = SemanticsMatcher("mark paid") { n -> n.descriptions.any { it.startsWith("Mark ") && it.endsWith(" paid") } } and hasClickAction()
        assertTrue("no bill can be marked paid", exists(paid))
        val before = state.tasks to state.subscriptions
        tap(paid)
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        closeAll()
        assertNotEquals("Mark paid changed nothing", before, state.tasks to state.subscriptions)
    }

    @Test fun `toggle a settings switch`() {
        start(); goTab("Settings"); tap(button("Life areas"))
        val was = state.settings.areaNudge != false
        val row = hasText("Life area nudges") and hasClickAction()
        // bring the row up from under the floating tab bar, as a thumb would
        rule.onNode(row).performScrollTo()
        rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipeUp(startY = centerY + 300f, endY = centerY - 300f) }
        rule.waitForIdle()
        tap(row)
        assertEquals(!was, state.settings.areaNudge != false)
        tap(row)
        assertEquals(was, state.settings.areaNudge != false)
    }

    @Test fun `choose another currency`() {
        startMoney(); goTab("Settings"); tap(button("Money and currency"))
        tap(button("Indian rupee"))
        tap(button("US dollar"))
        assertEquals("there are amounts, so it asks first", "INR", state.settings.currency); tap(button("Keep the numbers"))
        assertEquals("USD", state.settings.currency)
        assertEquals(0, dialogs())
        assertTrue(exists(hasText("$123,456.50")))
        // a choice of one's own, then a new currency starts from its usual look
        tap(button("How amounts look")); tap(hasText("After") and hasClickAction())
        assertEquals("after", state.settings.moneyPlace)
        tap(button("US dollar")); tap(button("Euro")); tap(button("Keep the numbers"))
        assertEquals("EUR" to null, state.settings.currency to state.settings.moneyPlace)
    }

    @Test fun `a page that is not used waits at the end, and opening it brings it back`() {
        start(); goTab("Settings"); tap(button("What you use"))
        tap(hasText("Assets") and hasClickAction()); tap(hasText("Renewals") and hasClickAction())
        assertEquals(setOf("assets", "renewals"), state.settings.unused!!.toSet())
        // not in the Add menu, not in More
        goTab("Home"); tap(cd("Add")); assertFalse(exists(inDialog(button("Renewal")))); closeAll()
        tap(isTab and hasContentDescription("More")); assertFalse(exists(inDialog(button("Renewals"))))
        tap(inDialog(button("Not used yet"))); tap(inDialog(button("Renewals")))
        assertTrue(exists(cd("New renewal"))); assertEquals(listOf("assets"), state.settings.unused)
        tap(button("Undo")); assertEquals(setOf("assets", "renewals"), state.settings.unused!!.toSet())
    }

    @Test fun `in Money a page that is not used does the same`() {
        startMoney(); goTab("Settings"); tap(button("What you use"))
        tap(hasText("Trading") and hasClickAction()); assertEquals(listOf("trading"), state.settings.unused)
        goTab("Money"); tap(barTab("More")); assertFalse(exists(inDialog(button("Trading"))))
        tap(inDialog(button("Not used yet"))); tap(inDialog(button("Trading")))
        assertTrue(exists(cd("New trade"))); assertEquals(emptyList<String>(), state.settings.unused)
        tap(button("Undo")); assertEquals(listOf("trading"), state.settings.unused)
    }

    @Test fun `every page of Settings opens, and Back returns to the list`() {
        start(); goTab("Settings")
        val pages = mapOf(
            "What you use" to listOf("Habits", "Assets", "Renewals"),
            "Reminders" to listOf("Alerts on this device", "Morning brief", "Evening nudge", "Monthly review", "What Lifora reminds you of", "All on", "How early", "Alert before timed tasks", "Tasks"),
            "Planning" to listOf("Day starts", "Day ends", "Break between tasks", "Planning days", "Finish early", "Use my real task lengths"),
            "Life areas" to listOf("Career", "Add area", "Life area nudges"), "Categories" to listOf("Vehicle", "Add category"), "Templates" to listOf("Site visit"),
            "Currency" to listOf("Indian rupee", "How amounts look", "The usual way for this currency"),
            "How to use Lifora" to listOf("Start here: add your first thing", "Remember a task"),
            "Widgets and voice" to listOf("Home screen widgets", "Focus timer over other apps", "Voice language"), "About and updates" to listOf("Privacy policy", "Remove Lifora"),
            "Backup and export" to listOf("Download backup", "Download Excel", "Restore from file", "Backup reminder", "Erase all data"),
        )
        for ((page, has) in pages) {
            tap(button(page))
            assertTrue("$page has no way back", exists(cd("Back")))
            for (x in has) assertTrue("Settings/$page has no \"$x\"", exists(hasText(x)))
            pokePage("Settings/$page", emptyList())
            back()
            assertTrue("Back from $page did not return to the list", exists(button("Backup and export")) && !exists(cd("Back")))
        }
        report()
    }

    @Test fun `change calendar through all views`() {
        start(); goTab("Calendar")
        val seen = HashSet<List<String>>()
        fun look() { seen += words(); for (step in listOf("Next", "Previous")) tap(cd(step)) }
        for (v in listOf("Day", "3 days", "List", "Month")) {
            tap(isTab and hasText(v))
            rule.onNode(isTab and hasText(v)).assertIsSelected()
            look()
        }
        // a phone keeps the week and the year inside the month: a line folds it, the date above leads to the year
        tap(cd("Show one week")); look()
        rule.onNode(isTab and hasText("Month")).assertIsSelected()
        fun title(leads: String) = SemanticsMatcher(leads) { it.config.getOrNull(SemanticsActions.OnClick)?.label == leads }
        tap(title("Show the year")); look()
        tap(title("Show the month")); assertTrue(exists(cd("Show one week")))
        assertEquals("some views look the same", 6, seen.size)
        tap(cd("New task"))
        assertTrue(dialogs() > 0)
        back()
        assertEquals(0, dialogs())
    }

    @Test fun `back closes a sheet first, then goes Home`() {
        start(); goTab("Tasks")
        tap(cd("New task"))
        assertTrue(dialogs() > 0)
        back()
        assertEquals(0, dialogs())
        rule.onNode(barTab("Tasks")).assertIsSelected()
        back()
        rule.onNode(barTab("Home")).assertIsSelected()
        assertFalse(rule.activity.isFinishing)

        goTab("Settings")
        back()
        rule.onNode(barTab("Home")).assertIsSelected()
        assertFalse(rule.activity.isFinishing)
    }

    /** The mic in the Money header: several entries in one sentence, one corrected by hand, one more said later, one Save, one Undo. */
    @Test fun addsMoneyByVoice() {
        startMoney()
        goTab("Money")
        tap(cd("Add money by voice"))
        assertTrue(dialogs() > 0)
        while (exists(button("Not now"))) tap(button("Not now"))
        val before = state
        fun say(t: String) { rule.onNode(inDialog(hasSetTextAction() and hasContentDescription("What you said"))).performTextReplacement(t); rule.waitForIdle() }
        say("petrol 500 and lent Suresh 700")
        assertTrue(words().toString(), "Petrol" in words() && "Suresh" in words())
        tap(inDialog(cd("Remove Petrol")))
        assertFalse("Petrol" in words()); assertTrue("Suresh" in words())
        say("milk")
        assertTrue("Add the amount" in words())
        rule.onNode(inDialog(button("Save 2 entries"))).assertIsNotEnabled()
        say("milk 60")
        tap(inDialog(hasText("Milk") and hasClickAction() and !hasSetTextAction()))
        assertTrue("its fields are open", "Paid from" in words())
        tap(inDialog(button("Save 2 entries")))
        assertEquals(0, dialogs())
        assertEquals(before.manualExpenses.size + 1, state.manualExpenses.size)
        assertEquals(60.0, state.manualExpenses.first().amount, 0.0)
        assertEquals(700.0, state.people.first { it.name == "Suresh" }.entries.single().amount, 0.0)
        tap(button("Undo"))
        assertEquals(before.manualExpenses, state.manualExpenses); assertEquals(before.people, state.people)
    }
}
