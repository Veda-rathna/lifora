package com.lifora.app.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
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

/** A finger moves the calendar to the side, and Today brings it back in one movement, in every view. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class SlideTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun pin() { Dates.clock = { LocalDate.parse("2026-12-24") }; nowMinOverride = 10 * 60 }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    private fun open(view: String) {
        CalPrefs(ApplicationProvider.getApplicationContext()).setView(view)
        val state: State = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(state), startRoute = "calendar") } }
        rule.waitForIdle()
    }
    private fun day(d: String) = rule.onAllNodes(hasContentDescription("Add an event on ${Dates.nice(d)}")).fetchSemanticsNodes().isNotEmpty()
    private val today get() = hasContentDescription("Today") and hasClickAction()
    private fun offered() = rule.onAllNodes(today).fetchSemanticsNodes().isNotEmpty()
    private fun picture(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun page() = rule.onAllNodes(isRoot()).onFirst()
    /** a finger that goes [part] of the width to the side in [ms] */
    private fun swipe(part: Float, ms: Long = 160) { page().performTouchInput { val a = Offset(width * if (part < 0) .85f else .15f, height * .55f); down(a); repeat(8) { moveBy(Offset(width * part / 8, 0f), ms / 8) }; up() }; rule.waitForIdle() }

    @Test fun theDayFollowsTheFinger() {
        open("day")
        page().performTouchInput { down(Offset(width * .85f, height * .55f)); repeat(8) { moveBy(Offset(-width * .05f, 0f)) } }; rule.waitForIdle()
        picture("cal_slide_day_held")
        assertTrue("both days can be seen", day("2026-12-24") && day("2026-12-25"))
        page().performTouchInput { advanceEventTime(400); move(); up() }; rule.waitForIdle()
        assertTrue(day("2026-12-25")); assertFalse(day("2026-12-24")); assertTrue(offered())
    }

    @Test fun aFlickIsOneDayAndASmallDragComesBack() {
        open("day")
        swipe(-.3f); assertTrue(day("2026-12-25")); assertFalse(day("2026-12-26"))
        swipe(.6f); assertTrue(day("2026-12-24"))
        swipe(-.12f, 2000); assertTrue(day("2026-12-24"))
        assertFalse(offered())
    }

    @Test fun todayMovesAndDoesNotJump() {
        open("day")
        repeat(4) { swipe(-.3f) }; assertTrue(day("2026-12-28"))
        rule.mainClock.autoAdvance = false
        rule.onNode(today).performClick(); rule.mainClock.advanceTimeBy(200)
        assertTrue("on its way", day("2026-12-28") && day("2026-12-24")); picture("cal_slide_today")
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertTrue(day("2026-12-24")); assertFalse(day("2026-12-28")); assertFalse(offered())
    }

    @Test fun theListOffersTodayOnceItIsOutOfSight() {
        open("agenda"); assertFalse(offered())
        repeat(3) { page().performTouchInput { swipeUp(height * .75f, height * .3f) }; rule.waitForIdle() }
        assertTrue(offered()); picture("cal_slide_list_down")
        rule.onNode(today).performClick(); rule.waitForIdle()
        assertFalse(offered()); picture("cal_slide_list_today")
        swipe(-.5f); assertTrue(offered())
        rule.onNode(today).performClick(); rule.waitForIdle(); assertFalse(offered())
    }

    private fun comesBack(view: String) {
        open(view); assertFalse(offered())
        swipe(-.5f); assertTrue(offered()); picture("cal_slide_$view")
        rule.onNode(today).performClick(); rule.waitForIdle(); assertFalse(offered())
    }
    @Test fun monthComesBack() = comesBack("month")
    @Test fun weekComesBack() = comesBack("week")
    @Test fun yearComesBack() = comesBack("year")
    @Test fun threeDaysComeBack() = comesBack("3day")

    @Test fun anotherDayOfThisMonthOffersToday() {
        open("month")
        rule.onAllNodes(hasContentDescription("10 Dec 2026", substring = true) and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        assertTrue(offered())
        rule.onNode(today).performClick(); rule.waitForIdle()
        assertFalse(offered()); picture("cal_slide_month_today")
    }
}
