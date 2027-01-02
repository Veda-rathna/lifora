package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.launchInbox
import com.lifora.app.shots.Harness
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.login.SetupPages
import com.lifora.app.ui.login.SetupStep
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.LiforaTheme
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
import java.time.LocalDate

/** Lifora without money (domain/LifeOnly.kt), with the data of somebody who had it all in Lifora before: every page opens, and none of them shows an amount or speaks of money. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class LifeAppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val was = WhatsNew.shows

    @Before fun on() { WhatsNew.shows = false; Dates.clock = { LocalDate.of(2026, 12, 18) }; Harness.online() }
    @After fun off() { WhatsNew.shows = was; Dates.clock = { LocalDate.now() } }

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun tab(name: String) = rule.onNode(isTab and hasContentDescription(name))
    private fun click(m: SemanticsMatcher) { rule.onAllNodes(m and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun inMore(name: String) { click(isTab and hasContentDescription("More")); click(hasText(name) and hasAnyAncestor(isDialog())) }
    /** What the phone does with Back: an open sheet gets it, else the page. */
    private fun back() {
        val sheet = org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }
        if (sheet is ComponentDialog) { rule.runOnUiThread { sheet.onBackPressedDispatcher.onBackPressed() }; rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); return }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
    }

    private fun words(): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) { n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }; n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { out += it }; n.children.forEach(::walk) }
        rule.onAllNodes(isRoot()).fetchSemanticsNodes().forEach(::walk)
        return out
    }
    private val found = mutableListOf<String>()
    private fun title(name: String) = assertTrue("$name is not open: ${words()}", rule.onAllNodes(hasText(name) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().isNotEmpty())

    /** Looks at what is on the screen; with recordRoborazziDebug it is also a picture. [fine]: words that may stand there. */
    private fun look(name: String, vararg fine: String) {
        rule.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/life-app/$name.png")
        // a bill is still something to do, so the tasks a person called so keep their names
        for (w in words().map { OWN.fold(it) { t, own -> t.replace(own, "") } }) if ((MONEY.containsMatchIn(w) || "\u20B9" in w) && fine.none { it in w } && "Money has an app of its own" !in w && "Lifora no longer shows" !in w) found += "$name: $w"
    }
    private val MONEY = Regex("\\b(money|expenses?|income|budgets?|spent|spend|savings?|subscriptions?|amounts?|net worth|owed|accounts|bills|rupees?|price)\\b", RegexOption.IGNORE_CASE)
    /** The one thing with a cost is a wish: it can have a rough one, so there is a currency. */
    private val RATES = arrayOf("\u20B91,23,456.50", "Indian rupee", "Your amounts are never sent", "How amounts look")
    /** What was new in the versions before this one. */
    private val NOTES = arrayOf("in Money owed and on a trip", "share people, tasks and money owed")
    private val mine = Sample.sampleState()
    private val OWN = (mine.tasks.map { it.title } + mine.tasks.mapNotNull { it.notes } + mine.categories.map { it.name } + mine.lifeAreas.map { it.name } + Areas.visibleAreas(mine).map { it.name }).toSet().sortedByDescending { it.length }

    private lateinit var store: com.lifora.app.data.StateStore
    private fun link(r: LaunchRequest) { rule.runOnUiThread { rule.activity.launchInbox!!.post(r) }; rule.waitForIdle() }
    private fun start(sample: Boolean = true) {
        // without the list of what is sample: these are then the person's own records
        val state = if (sample) mine.let { it.copy(settings = it.settings.copy(guideDone = true, sampleIds = null)) } else StateRules.emptyState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        store = Harness.store(state, phoneOnly = true); val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
    }

    @Test fun `every page opens, and none has money`() {
        start()
        title("Home"); look("home")
        assertEquals("Money is not in the bar", 0, rule.onAllNodes(isTab and hasContentDescription("Money")).fetchSemanticsNodes().size)
        for (p in listOf("Calendar", "Tasks")) { click(isTab and hasContentDescription(p)); rule.onNode(isTab and hasContentDescription(p)).assertIsSelected(); look(p.lowercase()); back(); title("Home") }
        click(isTab and hasContentDescription("More")); look("more"); back()
        for (p in Place.entries.filter { it != Place.SETTINGS }) { inMore(p.label); look(p.label.lowercase().replace(' ', '-'), "Cost") ; back(); title("Home") }
        inMore("Settings"); title("Settings"); look("settings")
        for (p in SPage.shown) { click(hasText(p.label)); look("settings-${p.key}", "money records", "the app Money", "before, kept here", "Save them for Money", "Restore", "Month-end bills", *RATES, *NOTES); back() }
        assertEquals("words of money", "", found.joinToString("\n"))
    }

    @Test fun `what is added, looked for and opened is not about money`() {
        start()
        click(hasContentDescription("Add")); look("add"); back()
        click(hasContentDescription("Search everything")); look("search"); back()
        link(LaunchRequest(view = "today")); look("summary"); back()
        link(LaunchRequest(tab = "notifications")); look("notifications"); back()
        val bill = mine.tasks.first { (it.amount ?: 0.0) > 0 && it.status == "active" }
        link(LaunchRequest(tab = "tasks", focus = bill.id)); look("bill-is-a-task"); back()
        link(LaunchRequest(tab = "assets", focus = mine.assets[0].id)); look("asset"); back()
        for (a in listOf("expense", "income", "sub")) { link(LaunchRequest(action = a)); look("add-$a"); back() }
        link(LaunchRequest(tab = "money", focus = "bills")); title("Home")
        assertEquals("words of money", "", found.joinToString("\n"))
        assertEquals("looking changes nothing", mine.manualExpenses.size, store.state.value.manualExpenses.count { e -> mine.manualExpenses.any { it.id == e.id } })
    }

    @Test fun `who had money here is told once where it went, and how to take it along`() {
        start()
        click(hasText("Show me how")); title("Backup and export"); look("settings-backup-records", "money records", "the app Money", "Save them for Money", "Restore")
        assertTrue(words().any { "Save them for Money" in it })
        back(); back()
        assertTrue("it is said once", words().none { "Money has an app of its own" in it })
    }

    @Test fun `who starts now hears nothing of money`() {
        start(sample = false)
        look("empty")
        for (t in Tab.entries.filter { it != Tab.MONEY && it != Tab.SETTINGS }) { link(LaunchRequest(tab = t.route)); look("empty-${t.route}") }
        link(LaunchRequest(tab = "settings", focus = "backup")); look("empty-backup")
        assertEquals("words of money", "", found.joinToString("\n"))
    }

    @Test fun `the first start asks about life`() {
        assertEquals(listOf(SetupStep.FEATURES, SetupStep.LOOK, SetupStep.SOCIAL, SetupStep.READY), SetupStep.shown)
        val session = Harness.session(); val new = Harness.store(StateRules.emptyState(), false)
        var at by androidx.compose.runtime.mutableStateOf<SetupStep?>(null)
        rule.setContent { LiforaTheme { androidx.compose.runtime.key(at) { if (at == null) LoginScreen(session) else SetupPages(new, at) } } }
        look("start")
        for (s in SetupStep.shown) { rule.runOnUiThread { at = s }; look("start-${s.name.lowercase()}") }
        assertEquals("words of money", "", found.joinToString("\n"))
    }
}
