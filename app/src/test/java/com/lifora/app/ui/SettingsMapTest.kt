package com.lifora.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.settings.OPTIONS
import com.lifora.app.ui.settings.findSettings
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The search of Settings on a phone: every option is found by its name, and its page scrolls to it. The computer's half is SettingsMapTest in desktop/. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi")
class SettingsMapTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun everyOptionIsWhereTheSearchSays() {
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(Sample.sampleState()), startRoute = "settings") } }
        rule.waitForIdle()
        for (o in OPTIONS) {
            rule.onNode(hasSetTextAction() and hasContentDescription("Search settings")).performScrollTo().performTextReplacement(o.label)
            rule.waitForIdle()
            assertTrue("${o.label} is not found first", findSettings(o.label).first().label == o.label)
            rule.onAllNodes(hasText(o.label) and hasClickAction() and !hasSetTextAction()).onFirst().performScrollTo().performClick()
            rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
            if (o.page == null) continue
            // no scrolling here: the page itself brings it into sight
            rule.onAllNodes(hasText(o.label) and !hasSetTextAction()).onLast().assertIsDisplayed()
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        }
    }
}
