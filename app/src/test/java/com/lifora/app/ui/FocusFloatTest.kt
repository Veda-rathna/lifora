package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.FloatSpot
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.widget.FocusRemote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The small timer bar over the other pages of the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class FocusFloatTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val bar = hasContentDescription("Focus timer:", substring = true)
    private val focus get() = FocusRemote.live!!

    private fun open() {
        val st = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(st)) } }
        rule.waitForIdle()
        rule.onNode(bar).assertDoesNotExist()
        // the clock of a running timer never rests, so the tests look at a paused one
        rule.runOnIdle { focus.start(); focus.pause() }
    }

    @Test fun itShowsAwayFromTheFocusPageOnly() {
        open()
        rule.onNode(bar).assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNode(bar).assertDoesNotExist()
        rule.onNodeWithContentDescription("Tasks").performClick()
        rule.onNode(bar).assertIsDisplayed()
        rule.onNodeWithContentDescription("End and save").performClick()
        rule.onNode(bar).assertDoesNotExist()
        rule.runOnIdle { assertTrue(!focus.active) }
    }

    @Test fun aFingerMovesItAndItStays() {
        open()
        val from = rule.onNode(bar).getBoundsInRoot()
        assertTrue("low on the right, above the tab bar: $from", from.right > 330.dp && from.bottom < 720.dp && from.top > 600.dp)
        rule.onNode(bar).performTouchInput { down(center); repeat(20) { moveBy(Offset(-10f, -20f)) }; up() }
        val to = rule.onNode(bar).getBoundsInRoot()
        // the first few pixels tell a drag from a tap
        assertTrue("$from to $to", (from.left - to.left).value in 170f..200f && (from.top - to.top).value in 350f..400f)
        rule.runOnIdle { assertTrue("moving is no tap", !focus.timer.running); assertTrue(FloatSpot.of(UiPrefs(rule.activity).get(FloatSpot.KEY)).y < .5f) }
        rule.onNode(bar).performTouchInput { down(center); repeat(30) { moveBy(Offset(-30f, -40f)) }; up() }
        val end = rule.onNode(bar).getBoundsInRoot()
        assertTrue("never off the screen: $end", end.left >= 14.dp && end.top >= 0.dp)
    }

    @Test fun places() {
        assertEquals(FloatSpot.START, FloatSpot.of(null)); assertEquals(FloatSpot.START, FloatSpot.of("7,x")); assertEquals(FloatSpot(.5f, 0f), FloatSpot.of("0.5,0.0"))
        assertEquals(FloatSpot(.5f, 1f), FloatSpot(.25f, .9f).moved(50f, 400f, 200, 600)); assertEquals(FloatSpot(0f, .5f), FloatSpot(0f, .5f).moved(0f, 0f, 0, 0))
    }
}
