package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.TileOrder
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tiles under a finger: hold and drag moves one, a swipe scrolls, a tap opens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class MoveTilesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val state = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
    private val saved get() = TileOrder(UiPrefs(rule.activity.applicationContext))

    @Before fun fresh() { TileOrder(UiPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext())).clear() }

    @Test fun anOrderSavedUnderTheOldNameStillHolds() {
        UiPrefs(rule.activity.applicationContext).set(TileOrder.KEY, "more\tVehicles and home\tHabits")
        assertEquals(listOf("Assets", "Habits"), saved["more"])
    }

    private fun open(route: String) {
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(state), startRoute = route) } }
        rule.waitForIdle()
    }
    private val page get() = rule.onAllNodes(isRoot()).onLast()
    private fun top(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().last().boundsInRoot
    private fun picture(name: String) = page.captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun hold(p: Offset) { page.performTouchInput { down(p); advanceEventTime(700); move() }; rule.waitForIdle() }
    private fun dragBy(x: Float, y: Float) { page.performTouchInput { repeat(10) { moveBy(Offset(x / 10, y / 10)) } }; rule.waitForIdle() }
    private fun lift() { page.performTouchInput { up() }; rule.waitForIdle() }

    @Test fun holdAndDrag() {
        open("track"); val habits = state.habits.filter { it.archived != true }
        val a = top(habits[0].name); val b = top(habits[1].name)
        hold(a.center); dragBy(0f, (b.top - a.top) * .8f); picture("tiles_1_in_the_hand"); lift(); picture("tiles_2_dropped")
        assertEquals(listOf(habits[1].id, habits[0].id), saved["habits"].take(2))
        assertTrue(top(habits[1].name).top < top(habits[0].name).top)
        rule.onAllNodes(hasText("Edit habit")).fetchSemanticsNodes().let { assertTrue("nothing was opened", it.isEmpty()) }
        rule.onAllNodes(hasText(habits[0].name)).onFirst().performClick(); rule.waitForIdle()
        assertTrue("a tap still opens it", rule.onAllNodes(hasText("Edit habit")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aSwipeScrolls() {
        open("track"); val first = state.habits.first { it.archived != true }.name
        val before = top(first)
        page.performTouchInput { down(Offset(before.center.x, 1000f)); repeat(8) { moveBy(Offset(0f, -40f)) }; up() }; rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasText(first)).fetchSemanticsNodes().firstOrNull()?.let { it.boundsInRoot.top < before.top } ?: true)
        assertTrue(saved["habits"].isEmpty())
    }

    @Test fun thePlacesUnderMore() {
        open("home")
        rule.onNode(hasContentDescription("More") and hasClickAction()).performClick(); rule.waitForIdle()
        val a = top("Renewals"); val b = top("Habits")
        hold(a.center); dragBy(b.center.x - a.center.x, b.center.y - a.center.y); picture("tiles_3_more_in_the_hand"); lift(); picture("tiles_4_more")
        assertEquals("Renewals", saved["more"].first())
    }

    @Test fun homeScrollsAlong() {
        open("home")
        val a = top("Today")
        hold(a.center); dragBy(0f, 1640f - a.center.y); rule.mainClock.advanceTimeBy(1500); picture("tiles_5_home_scrolled"); lift(); picture("tiles_6_home")
        assertTrue(saved["home"].indexOf("today") > 1)
    }
}
