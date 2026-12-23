package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A length is picked, never typed; and Home's Summary button opens the day's summary. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi")
class LengthFieldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var len by mutableStateOf<Int?>(null)

    private fun open(value: Int?, max: Int = 1440) {
        len = value
        rule.setContent { LiforaTheme { DurationField(len, { len = it }, label = "Length", start = "15:00", max = max) } }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }
    private fun SemanticsNodeInteraction.tapAt(turn: Float) = performTouchInput {
        val r = width / 2f * .75f
        down(Offset(centerX + r * sin(turn * 2 * PI).toFloat(), centerY - r * cos(turn * 2 * PI).toFloat())); up()
    }

    @Test fun customOpensTheClockAndSetsAnyLength() {
        open(null)
        tap("Custom")
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onNodeWithContentDescription("Hours").tapAt(3 / 12f)
        rule.onNodeWithContentDescription("Minutes").tapAt(20 / 60f)
        rule.onNodeWithText("Ends 6:20 PM").assertExists()
        tap("OK")
        assertEquals(200, len)
        // the box opens the clock again on the same length; Cancel leaves it
        rule.onNodeWithContentDescription("Custom length: 3 h 20 min").performClick()
        tap("45m"); tap("Cancel"); assertEquals(200, len)
        rule.onNodeWithContentDescription("Custom length: 3 h 20 min").performClick()
        tap("45m"); tap("OK"); assertEquals(45, len)
        rule.onNodeWithContentDescription("Clear length").performClick()
        assertEquals(null, len)
    }

    @Test fun readyLengthsStillTakeOneTapAndASecondTapClears() {
        open(null)
        tap("30m"); assertEquals(30, len)
        tap("30m"); assertEquals(null, len)
    }

    @Test fun longLengthsAreKeptAndStopAtTheLimit() {
        open(690, max = 720)
        rule.onNodeWithContentDescription("Custom length: 11 h 30 min").performClick()
        rule.onNodeWithContentDescription("1 hour less").performClick()
        rule.onNodeWithContentDescription("1 hour more").performClick()
        rule.onNodeWithContentDescription("30 minutes").performClick()
        repeat(35) { rule.onNodeWithContentDescription("1 minute more").performClick() }
        tap("OK"); assertEquals(720, len)
    }

    @Test fun veryLongLengthsOpenAsTheyAre() {
        open(14 * 60 + 5)
        rule.onNodeWithContentDescription("Custom length: 14 h 5 min").performClick()
        tap("OK"); assertEquals(845, len)
    }

    @Test fun summaryOnHomeOpensTheSummary() {
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(Sample.sampleState()), startRoute = "home") } }
        rule.waitForIdle()
        tap("Summary")
        rule.onNodeWithText("Today's summary").assertExists()
    }
}
