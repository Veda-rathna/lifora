package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Shares
import com.lifora.app.domain.Shares.Share
import com.lifora.app.ui.components.Donut
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A finger on the ring of a donut chart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class DonutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ring get() = rule.onNode(hasContentDescription("Spent", substring = true))
    private fun middle(text: String, there: Boolean) = rule.onAllNodes(hasText(text), useUnmergedTree = true).assertCountEquals(if (there) 1 else 0)

    private fun show() = rule.setContent { LiforaTheme { Box(Modifier.width(320.dp)) { Donut(Shares.split(listOf(Share("Rent", 75.0), Share("Food", 25.0))), "Spent", { "Rs ${it.toInt()}" }) } } }

    @Test fun aTapAsksASliceAndASecondTapEndsIt() {
        show(); middle("Spent", true)
        // the smaller slice is the last quarter, up to the top from the left
        fun tap() { ring.performTouchInput { val at = Offset(width * .18f, height * .18f); down(at); up() }; rule.waitForIdle() }
        tap(); middle("Spent", false); middle("25%", true)
        tap(); middle("Spent", true)
    }

    @Test fun aSwipeOverItDoesNot() {
        show()
        ring.performTouchInput { down(Offset(width * .18f, height * .18f)); repeat(5) { moveBy(Offset(0f, 30f)) }; up() }; rule.waitForIdle()
        middle("Spent", true)
    }
}
