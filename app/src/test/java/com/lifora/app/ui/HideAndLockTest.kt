package com.lifora.app.ui

import android.app.KeyguardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.lifora.app.domain.Dates
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.launchInbox
import com.lifora.app.model.Habit
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.LockGate
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Hiding a task and a habit by hand, seeing them again on their page, and the lock over the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class HideAndLockTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val prefs = UiPrefs(null)
    @Before fun fresh() = AppLock.clear(prefs)
    @After fun off() = AppLock.clear(prefs)

    private val store by lazy {
        Harness.store(State(
            tasks = listOf(Task("a", "Zebra", dueDate = Dates.today()), Task("b", "Giraffe", dueDate = Dates.today())),
            habits = listOf(Habit("h", "Stretch", "#4c78a8")), settings = Settings(guideDone = true),
        ))
    }
    private fun start(route: String) {
        val ses = Harness.session()
        rule.setContent { LiforaTheme { LockGate(ses) { AppShell(ses, Harness.user, store, startRoute = route) } } }
        rule.waitForIdle()
    }
    private fun seen(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun menu(of: String, item: String) {
        rule.onAllNodes(hasContentDescription("More actions for $of")).onFirst().performClick(); rule.waitForIdle()
        if (!seen(item)) { rule.onNode(hasText("More actions")).performClick(); rule.waitForIdle() }
        rule.onNode(hasText(item)).performClick(); rule.waitForIdle()
    }

    @Test fun `a hidden task leaves the list and is on its own page with a way back`() {
        start("tasks")
        assertTrue(seen("Zebra"))
        menu("Zebra", "Hide")
        assertTrue(!seen("Zebra") && seen("Giraffe"))
        assertEquals(true, store.state.value.tasks.first { it.id == "a" }.hidden)
        assertTrue(store.seen.value.tasks.none { it.id == "a" })
        rule.runOnUiThread { rule.activity.launchInbox!!.post(LaunchRequest(tab = "settings", focus = "lock")) }
        rule.waitForIdle()
        assertTrue(!seen("Zebra"))
        rule.onNode(hasText("Show them")).performClick(); rule.waitForIdle()
        assertTrue(seen("Zebra") && !seen("Giraffe"))
        menu("Zebra", "Show again")
        assertTrue(store.seen.value.tasks.any { it.id == "a" && it.hidden == null })
    }

    @Test fun `the eye on Tasks opens the hidden tasks and is only there when there are some`() {
        start("tasks")
        val eye = hasContentDescription("Show hidden tasks")
        assertTrue(rule.onAllNodes(eye).fetchSemanticsNodes().isEmpty())
        menu("Zebra", "Hide")
        rule.onNode(eye).performClick(); rule.waitForIdle()
        assertTrue(seen("Hidden tasks") && seen("Zebra") && !seen("Giraffe") && AppLock.hiddenOpen)
        rule.onNode(hasContentDescription("Back")).performClick(); rule.waitForIdle()
        assertTrue(!seen("Zebra") && seen("Giraffe") && !AppLock.hiddenOpen)
        // leaving Lifora closes it too
        rule.onNode(eye).performClick(); rule.waitForIdle()
        rule.runOnUiThread { AppLock.left() }; rule.waitForIdle()
        assertTrue(!seen("Zebra") && seen("Giraffe"))
        rule.onNode(eye).performClick(); rule.waitForIdle()
        menu("Zebra", "Show again")
        assertTrue(seen("Nothing is hidden."))
        rule.onNode(hasContentDescription("Back")).performClick(); rule.waitForIdle()
        assertTrue(seen("Zebra") && rule.onAllNodes(eye).fetchSemanticsNodes().isEmpty())
    }

    @Test fun `the eye on Habits opens the hidden habits and another page closes them`() {
        start("track?focus=habits")
        menu("Stretch", "Hide")
        rule.onNode(hasContentDescription("Show hidden habits")).performClick(); rule.waitForIdle()
        assertTrue(seen("Hidden habits") && seen("Stretch") && !seen("Zebra"))
        rule.runOnUiThread { rule.activity.launchInbox!!.post(LaunchRequest(tab = "home")) }; rule.waitForIdle()
        assertTrue(!seen("Stretch") && !AppLock.hiddenOpen)
    }

    @Test fun `a hidden habit leaves its list and Undo brings it back`() {
        start("track?focus=habits")
        menu("Stretch", "Hide")
        assertTrue(store.seen.value.habits.isEmpty())
        rule.onNode(hasText("Undo")).performClick(); rule.waitForIdle()
        assertTrue(store.seen.value.habits.single().hidden == null)
    }

    @Test fun `behind the lock nothing is drawn until it is opened and a link waits`() {
        shadowOf(rule.activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceSecure(true)
        AppLock.set(prefs, true); AppLock.load(prefs)
        rule.activity.launchInbox!!.post(LaunchRequest(tab = "tasks"))
        start("home")
        assertTrue(seen("Lifora is locked") && seen("Unlock"))
        assertTrue(!seen("Zebra"))
        rule.runOnUiThread { AppLock.open() }; rule.waitForIdle()
        assertTrue(!seen("Lifora is locked") && seen("Zebra"))
        // leaving and coming back: the cover lies over the app, which stays as it was
        rule.runOnUiThread { AppLock.left() }; rule.waitForIdle()
        assertTrue(seen("Lifora is locked"))
        rule.runOnUiThread { AppLock.open() }; rule.waitForIdle()
        assertTrue(!seen("Lifora is locked") && seen("Zebra"))
    }
}
