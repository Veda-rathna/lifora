package com.lifora.app.shots

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.lifora.app.domain.Sample
import com.lifora.app.ui.components.BOX_IN_MS
import com.lifora.app.ui.components.BOX_OUT_MS
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Search fades in and out on a phone, and the page behind it gets dark with it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class SearchFadeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun boxes() = rule.onAllNodes(isDialog()).fetchSemanticsNodes().size
    private fun dark() = rule.runOnUiThread { ShadowDialog.getLatestDialog().window!!.attributes.dimAmount }
    private fun press(name: String) = rule.onAllNodes(hasContentDescription(name) and hasClickAction()).onFirst().performClick()

    @Test fun comesAndGoes() {
        val store = Harness.store(Sample.sampleState()); val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
        repeat(2) {
            rule.mainClock.autoAdvance = false
            press("Search everything"); rule.mainClock.advanceTimeBy(BOX_IN_MS / 2L)
            assertEquals(1, boxes()); val half = dark()
            rule.mainClock.advanceTimeBy(BOX_IN_MS.toLong()); val full = dark()
            assertTrue("half way in: $half of $full", half > 0f && half < full)
            press("Close"); rule.mainClock.advanceTimeBy(BOX_OUT_MS / 2L)
            assertEquals("still there while it goes", 1, boxes()); assertTrue(dark() < full)
            rule.mainClock.autoAdvance = true; rule.waitForIdle()
            assertEquals("gone", 0, boxes())
        }
    }
}
