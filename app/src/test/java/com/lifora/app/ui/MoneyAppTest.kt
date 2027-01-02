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
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Edition
import com.lifora.app.domain.MoneyOnly
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.domain.Together
import com.lifora.app.domain.Use
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.launchInbox
import com.lifora.app.model.Task
import com.lifora.app.shots.Harness
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.login.SetupPages
import com.lifora.app.ui.login.SetupStep
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The app Money (docs/MONEY_APP.md), which is the same code with [Edition.money]: every page of it opens, and none of them speaks of what only Lifora has. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class MoneyAppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val was = WhatsNew.shows

    @Before fun on() { Edition.money = true; Together.on = false; WhatsNew.shows = false; Dates.clock = { LocalDate.of(2026, 12, 18) }; Harness.online() }
    @After fun off() { Edition.money = false; Together.on = true; WhatsNew.shows = was; Dates.clock = { LocalDate.now() } }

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

    /** Looks at what is on the screen; with recordRoborazziDebug it is also a picture. */
    private fun look(name: String) {
        rule.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/money-app/$name.png")
        for (w in words()) if (Regex("\\b(Lifora|[Hh]abits?|[Tt]asks?|[Ff]ocus|[Cc]alendar|[Aa]ssets?|on Home|Social Link)\\b").containsMatchIn(w)) found += "$name: $w"
    }

    private lateinit var store: com.lifora.app.data.StateStore
    private fun link(r: LaunchRequest) { rule.runOnUiThread { rule.activity.launchInbox!!.post(r) }; rule.waitForIdle() }
    private fun start(sample: Boolean = true, connected: Boolean = false) {
        val state = if (sample) MoneyOnly.of(Sample.sampleState().let { it.copy(tasks = it.tasks + Task("once", "School fees", amount = 4500.0, dueDate = "2026-12-20")) }) else StateRules.emptyState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        store = Harness.store(state, synced = connected, phoneOnly = !connected); val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
    }

    @Test fun `every page opens from the bar or More, and Back leads to the first one`() {
        start()
        title("Overview"); tab("Overview").assertIsSelected(); look("overview")
        for (p in listOf("Expenses", "Bills", "Budgets")) { click(isTab and hasContentDescription(p)); title(p); tab(p).assertIsSelected(); look(p.lowercase()); back(); title("Overview") }
        click(isTab and hasContentDescription("More")); look("more"); back()
        for (p in listOf("Income", "Accounts", "Goals", "Owed and shared", "Trading")) { inMore(p); title(p); tab("More").assertIsSelected(); look(p.lowercase().replace(' ', '-')); back(); title("Overview") }
        inMore("Settings"); title("Settings"); look("settings")
        for (p in SPage.shown) { click(hasText(p.label)); look("settings-${p.key}"); back() }
        back(); title("Overview")
        back(); assertFalse("the first press only warns", rule.activity.isFinishing)
        back(); assertTrue(rule.activity.isFinishing)
        assertEquals("words of Lifora", "", found.joinToString("\n"))
    }

    @Test fun `what is added and looked for is about money`() {
        start()
        click(hasContentDescription("Add to Money")); look("add"); back()
        click(hasContentDescription("Search everything")); look("search"); back()
        link(LaunchRequest(view = "today")); look("summary"); back()
        link(LaunchRequest(tab = "notifications")); look("notifications"); back()
        assertEquals("words of Lifora", "", found.joinToString("\n"))
    }

    @Test fun `a link to a place only Lifora has leads to money`() {
        start()
        link(LaunchRequest(tab = "tasks", focus = "once"))
        title("Bills"); title("Edit bill"); look("bill-once")
        back()
        for (t in Tab.LIFE) { link(LaunchRequest(tab = t.route)); title("Overview") }
        assertEquals("words of Lifora", "", found.joinToString("\n"))
    }

    @Test fun `a page that is put away leaves the bar and comes back`() {
        start(sample = false)
        look("empty")
        for (p in listOf("expenses", "bills", "budgets", "income", "accounts", "goals", "owed", "trading")) { link(LaunchRequest(tab = "money", focus = p)); look("empty-$p") }
        link(LaunchRequest(tab = "notifications")); look("empty-notifications")
        assertEquals("words of Lifora", "", found.joinToString("\n"))
        rule.runOnUiThread { store.update { it.copy(settings = com.lifora.app.domain.Uses.set(it.settings, Use.BUDGETS, false)) } }; rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(isTab and hasContentDescription("Budgets")).fetchSemanticsNodes().size)
        link(LaunchRequest(tab = "money", focus = "budgets"))
        title("Budgets"); tab("Budgets").assertIsSelected()
    }

    @Test fun `the first start asks only about money`() {
        assertEquals(listOf(SetupStep.MONEY, SetupStep.LOOK, SetupStep.READY), SetupStep.shown)
        val session = Harness.session(); val new = Harness.store(StateRules.emptyState(), false)
        var at by androidx.compose.runtime.mutableStateOf<SetupStep?>(null)
        rule.setContent { LiforaTheme { androidx.compose.runtime.key(at) { if (at == null) LoginScreen(session) else SetupPages(new, at) } } }
        look("start")
        assertTrue("it can be kept in Google Drive", words().any { it == "Continue with Google" })
        found.clear() // a backup of Lifora is named here
        for (s in SetupStep.shown) { rule.runOnUiThread { at = s }; look("start-${s.name.lowercase()}") }
        assertEquals("words of Lifora", "", found.joinToString("\n"))
    }

    @Test fun `connected to Google Drive it says so, and the questions are about Money`() {
        start(connected = true)
        link(LaunchRequest(tab = "settings"))
        assertTrue(words().any { it == "Google Drive" } && words().any { it == Harness.user.email })
        look("settings-connected")
        click(hasText("Sign out")); look("sign-out")
        assertTrue(words().any { "Everything stays in the Google Drive of" in it })
        assertEquals("words of Lifora", "", found.joinToString("\n"))
    }

    @Test fun `it keeps nothing under the names Lifora uses in Google Drive`() {
        val mine = listOf(com.lifora.app.data.Drive.STATE, com.lifora.app.data.Drive.FILE, com.lifora.app.data.Drive.STATE_NAME)
        Edition.money = false
        val theirs = listOf(com.lifora.app.data.Drive.STATE, com.lifora.app.data.Drive.FILE, com.lifora.app.data.Drive.STATE_NAME)
        assertEquals("people's data is saved under these", listOf("state", "file", "lifora.json.gz"), theirs)
        assertEquals(emptySet<String>(), mine.intersect(theirs.toSet()))
        Together.test = true
        val test = try { listOf(com.lifora.app.data.Drive.STATE, com.lifora.app.data.Drive.FILE, com.lifora.app.data.Drive.STATE_NAME) } finally { Together.test = false }
        assertEquals("the test version neither", emptySet<String>(), test.intersect((mine + theirs).toSet()))
    }
}
