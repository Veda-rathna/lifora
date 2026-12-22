package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.lifora.app.ui.components.OptionSheet
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Pop-up sheets stay still under the status bar. A list almost as tall as the screen ("More sections" on Money) used to
 * bounce up and down for ever: the sheet's gap for the status bar depended on its place, and its place on its height.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class SheetTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val statusBar = 76 // px, 38dp

    private fun titleTops(rows: Int): List<Float> {
        rule.setContent { LiforaTheme { OptionSheet("More sections", (1..rows).map { "$it" to "Section $it" }, "4", {}) {} } }
        rule.waitForIdle()
        rule.runOnUiThread {
            val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48)).build()
            ViewCompat.dispatchApplyWindowInsets(ShadowDialog.getShownDialogs().last().window!!.decorView, bars)
        }
        rule.mainClock.autoAdvance = false
        repeat(60) { rule.mainClock.advanceTimeByFrame() }
        fun top() = rule.onNode(hasText("More sections")).fetchSemanticsNode().positionInWindow.y
        val at = ArrayList<Float>()
        repeat(3) {
            rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onLast().performTouchInput { swipeUp(startY = height * .8f, endY = height * .2f, durationMillis = 80) }
            repeat(40) { rule.mainClock.advanceTimeByFrame(); at += top() }
        }
        return at
    }

    private fun check(rows: Int) {
        val at = titleTops(rows)
        println("SHEET $rows: ${at.min()}..${at.max()} ${at.distinct().size} places")
        assertTrue("the sheet of $rows rows went under the status bar: ${at.min()}", at.min() >= statusBar)
        assertEquals("the sheet of $rows rows moved while its list was scrolled", 0f, at.max() - at.min(), 1f)
    }

    /** The whole path the marked recording showed: a flick on the title must not throw the sheet up either. */
    @Test fun flickOnTheTitle() {
        titleTops(13)
        fun top() = rule.onNode(hasText("More sections")).fetchSemanticsNode().positionInWindow.y
        val rest = top()
        rule.onNode(hasText("More sections")).performTouchInput { swipeUp(startY = 20f, endY = -500f, durationMillis = 80) }
        val at = List(40) { rule.mainClock.advanceTimeByFrame(); top() }
        println("SHEET title: $rest ${at.min()}..${at.max()}")
        assertEquals(rest, at.min(), 1f)
    }

    @Test fun draggingDownStillCloses() {
        var closed = false
        rule.setContent { LiforaTheme { OptionSheet("More sections", (1..13).map { "$it" to "Section $it" }, "4", { closed = true }) {} } }
        rule.waitForIdle()
        rule.onNode(hasText("More sections")).performTouchInput { swipeDown(startY = 10f, endY = 1200f, durationMillis = 150) }
        rule.waitForIdle()
        assertTrue(closed)
    }

    @Test fun shortList() = check(5)
    @Test fun almostFullHeight12() = check(12)
    @Test fun almostFullHeight13() = check(13)
    @Test fun almostFullHeight14() = check(14)
    @Test fun longList() = check(30)
}
