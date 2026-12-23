package com.lifora.app.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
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

/** A finger on the calendar: hold and drag picks a time for a new task, a swipe still scrolls, and nothing stays hidden behind "+2 more". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class DragPlanTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var store: StateStore
    private val day = "2026-12-23"

    @Before fun pin() { Dates.clock = { LocalDate.parse(day) }; nowMinOverride = 8 * 60 }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    private fun open(vararg tasks: Task) {
        store = Harness.store(State(tasks = tasks.toList(), settings = com.lifora.app.model.Settings(guideDone = true)))
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, store, startRoute = "calendar") } }
        rule.waitForIdle()
    }
    private fun allDay(n: Int) = Array(n) { Task(id = "a$it", title = "Errand ${it + 1}", dueDate = day) }
    private fun column() = rule.onNode(hasContentDescription("Add an event on ${Dates.nice(day)}"))
    private fun shown(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun plan() = rule.onAllNodes(hasContentDescription("New task, ", substring = true)).fetchSemanticsNodes().firstOrNull()?.config?.get(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.first()?.removePrefix("New task, ")
    private fun picture(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/$name.png")
    private val hour get() = column().fetchSemanticsNode().size.height / 17f // 6 AM to 11 PM
    /** where an hour is on the part of the column that can be seen; that is what touches count from */
    private fun at(h: Float) = column().fetchSemanticsNode().let { it.positionInRoot.y + (h - 6) * hour - it.boundsInRoot.top }
    private fun press(h: Float) { val y = at(h); column().performTouchInput { down(Offset(centerX, y)) } }
    private fun hold(h: Float) { val y = at(h); column().performTouchInput { down(Offset(centerX, y)); advanceEventTime(700); move() }; rule.waitForIdle() }
    private fun dragBy(hours: Float) { val dy = hours * hour; column().performTouchInput { repeat(8) { moveBy(Offset(0f, dy / 8)) } }; rule.waitForIdle() }
    private fun lift() { column().performTouchInput { up() }; rule.waitForIdle() }

    @Test fun holdAndDragPicksATimeThatCanBeChanged() {
        open()
        hold(10f); dragBy(1.5f); picture("cal_drag_1_dragging"); lift()
        assertEquals("10 AM – 11:30 AM", plan()); picture("cal_drag_2_picked")
        // the lower edge
        press(11.5f); dragBy(1f); lift()
        assertEquals("10 AM – 12:30 PM", plan())
        // the upper edge
        press(10f); dragBy(.5f); lift()
        assertEquals("10:30 AM – 12:30 PM", plan())
        // the whole
        press(11.5f); dragBy(-.5f); lift()
        assertEquals("10 AM – 12 PM", plan())
        rule.onNode(hasText("Add task") and hasClickAction()).performClick(); rule.waitForIdle()
        assertTrue(shown("New task"))
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Site visit"); rule.waitForIdle()
        rule.onNode(hasText("Save") and hasClickAction()).performClick(); rule.waitForIdle()
        store.state.value.tasks.single().let { assertEquals(listOf(day, "10:00", 120), listOf(it.dueDate, it.dueTime, it.durationMin)) }
        assertEquals(null, plan())
    }

    @Test fun upwardAndHeldStill() {
        open()
        hold(11f); dragBy(-1f); lift(); assertEquals("10 AM – 11 AM", plan())
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); assertEquals("back leaves it", null, plan())
        hold(11f); lift(); assertEquals("11 AM – 12 PM", plan())
        // a tap beside it lets go, and opens nothing
        press(9f); lift(); rule.waitForIdle()
        assertEquals(null, plan()); assertFalse(shown("Length"))
    }

    @Test fun aSwipeScrollsAndPicksNothing() {
        open()
        fun top() = column().fetchSemanticsNode().positionInRoot.y
        val before = top()
        val y = at(11f)
        column().performTouchInput { down(Offset(centerX, y)); repeat(10) { moveBy(Offset(0f, -30f)) }; up() }; rule.waitForIdle()
        assertTrue("scrolled", top() < before - 100); assertEquals(null, plan()); assertFalse(shown("New task"))
    }

    @Test fun theHoursMoveAlongAtTheEnd() {
        open()
        val startTop = column().fetchSemanticsNode().positionInRoot.y
        val y = at(12f); val low = column().fetchSemanticsNode().boundsInRoot.height - 20f
        rule.mainClock.autoAdvance = false
        column().performTouchInput { down(Offset(centerX, y)); advanceEventTime(700); move() }
        rule.mainClock.advanceTimeBy(700)
        column().performTouchInput { moveTo(Offset(centerX, low)) }
        rule.mainClock.advanceTimeBy(1000)
        assertTrue("scrolled along", column().fetchSemanticsNode().positionInRoot.y < startTop - 200)
        rule.mainClock.autoAdvance = true
        lift()
        assertTrue("${plan()}", plan()!!.startsWith("12 PM"))
    }

    @Test fun allDayItemsAreAllWithinReach() {
        open(*allDay(6))
        assertFalse(shown("Errand 6"))
        picture("cal_more_1_closed")
        rule.onNode(hasContentDescription("Show 4 more all-day")).performClick(); rule.waitForIdle()
        for (i in 1..6) assertTrue(shown("Errand $i")); picture("cal_more_2_open")
        rule.onNode(hasContentDescription("Open Errand 6") or (hasText("Errand 6") and hasClickAction())).performClick(); rule.waitForIdle()
        assertTrue("its details", shown("All day") && shown("Edit"))
    }

    @Test fun threeAllDayItemsNeedNoButton() { open(*allDay(3)); for (i in 1..3) assertTrue(shown("Errand $i")); assertFalse(shown("more")) }

    @Test fun aCrowdedHourOpensAsAList() {
        open(*Array(5) { Task(id = "t$it", title = "Call ${it + 1}", dueDate = day, dueTime = "09:00", durationMin = 60) })
        rule.onAllNodes(hasContentDescription("more at this time", substring = true)).onLast().performClick(); rule.waitForIdle()
        for (i in 1..5) assertTrue(shown("Call $i")); assertTrue(shown("5 at the same time")); picture("cal_more_3_crowd")
    }
}
