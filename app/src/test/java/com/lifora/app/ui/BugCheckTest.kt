package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Dates
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.domain.money
import com.lifora.app.launchInbox
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.shots.Harness
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.deleteTask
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
import java.time.LocalDate

/** Bugs found by going through every page (3.2.2); each one failed before its fix. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi")
class BugCheckTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) }; nowMinOverride = 10 * 60 + 40 }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    private val session: Session = Harness.session()
    private lateinit var store: StateStore

    private fun open(route: String, state: State) {
        store = Harness.store(state)
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store, startRoute = route) } }
        rule.waitForIdle()
    }
    private fun link(tab: String, focus: String) { rule.runOnUiThread { rule.activity.launchInbox!!.post(LaunchRequest(tab = tab, focus = focus)) }; rule.waitForIdle() }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun button(label: String) = rule.onAllNodes((hasText(label) or hasContentDescription(label)) and hasClickAction()).onLast()
    private fun shown(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test fun theSameItemOpensAgainAndStaysClosedOnBack() {
        open("home", State(tasks = listOf(Task(id = "t", title = "Pay tax", dueDate = "2026-12-22"))))
        link("tasks", "t"); assertTrue(shown("Edit task"))
        button("Cancel").performClick(); rule.waitForIdle(); assertTrue(!shown("Edit task"))
        link("tasks", "t"); assertTrue("asked for again", shown("Edit task"))
        button("Cancel").performClick(); rule.waitForIdle()
        link("money", "bills"); back()
        assertTrue("back on Tasks", !shown("Edit task"))
    }

    @Test fun aTapOnTheCalendarPlansOnTheDayShown() {
        open("calendar", State())
        fun tap(day: String) { rule.onNode(hasContentDescription("Add an event on ${Dates.nice(day)}")).performTouchInput { click(Offset(centerX, 200f)) }; rule.waitForIdle() }
        // the first tap is what used to be remembered
        tap("2026-12-22"); button("Cancel").performClick(); rule.waitForIdle()
        rule.onNode(hasContentDescription("Next") and hasClickAction()).performClick(); rule.waitForIdle()
        tap("2026-12-23")
        assertTrue(shown("New task"))
        val inForm = rule.onAllNodes(hasAnyAncestor(isDialog()) and (hasText(Dates.nice("2026-12-23"), substring = true) or hasContentDescription(Dates.nice("2026-12-23"), substring = true))).fetchSemanticsNodes()
        assertTrue("the form is for the day on screen", inForm.isNotEmpty())
    }

    @Test fun aFileTakenOffAFormIsOnlyDeletedOnSave() {
        val a = session.attach("bill.pdf", "application/pdf", byteArrayOf(1))
        open("home", State(tasks = listOf(Task(id = "t", title = "Pay tax", dueDate = "2026-12-22", attachments = listOf(a)))))
        fun takeOff() {
            link("tasks", "t")
            rule.onNode(hasContentDescription("Remove bill.pdf")).performScrollTo().performClick(); rule.waitForIdle()
            button("Remove").performClick(); rule.waitForIdle()
        }
        takeOff(); button("Cancel").performClick(); rule.waitForIdle()
        assertTrue(session.files.has(a.id)); assertEquals(1, store.state.value.tasks[0].attachments!!.size)
        takeOff(); button("Save").performClick(); rule.waitForIdle()
        assertTrue(!session.files.has(a.id)); assertTrue(store.state.value.tasks[0].attachments.isNullOrEmpty())
    }

    @Test fun undoOfADeletedTaskKeepsWhatWaitsForIt() {
        store = Harness.store(State(tasks = listOf(Task(id = "a", title = "Permit"), Task(id = "b", title = "Build", blockedBy = listOf("a")))))
        lateinit var app: AppController
        val bar = SnackbarHostState()
        rule.setContent { val nav = androidx.navigation.compose.rememberNavController(); val scope = rememberCoroutineScope(); app = remember { AppController(session, Harness.user, store, nav, bar, scope) } }
        rule.runOnIdle { app.deleteTask("a") }
        rule.waitForIdle()
        assertEquals(null, store.state.value.tasks.single().blockedBy)
        rule.runOnIdle { bar.currentSnackbarData!!.performAction() }; rule.waitForIdle()
        assertEquals(listOf("a"), store.state.value.tasks.first { it.id == "b" }.blockedBy)
    }

    @Test fun numbersBelowZeroCanBeTyped() {
        var n by mutableStateOf(0)
        rule.setContent { LiforaTheme { NumberField(n, { n = it ?: 0 }, label = "Days", min = -365, max = 365) } }
        val box = rule.onNode(hasSetTextAction())
        box.performTextReplacement("0-"); box.performTextReplacement("-5"); rule.waitForIdle()
        assertEquals(-5, n)
    }

    @Test fun aSpokenAmountShowsWhileTheBoxIsOpen() {
        var v by mutableStateOf<Double?>(null)
        rule.setContent { LiforaTheme { AmountField(v, { v = it }, label = "Amount", currency = State().settings.money) } }
        val box = rule.onNode(hasSetTextAction())
        box.performClick(); box.performTextReplacement("12."); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("12.")).assertIsDisplayed()
        v = 500.0; rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("500")).assertIsDisplayed()
    }

    @Test fun anotherMonthShowsADayOfThatMonth() {
        open("calendar", State(tasks = listOf(Task(id = "t", title = "New year call", dueDate = "2027-01-01"))))
        button("Month").performClick(); rule.waitForIdle()
        rule.onAllNodes(hasContentDescription("Next") and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        assertTrue(shown("New year call"))
    }
}
