package com.lifora.app.ui.calendar

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Going from Home to a list: quick to build, so that its fade is seen, and without the keyboard. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], qualifiers = "w360dp-h800dp-port-mdpi")
class OpenListTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun open() {
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(Sample.sampleState()), startRoute = "home") } }
        rule.waitForIdle()
    }
    private fun bar(label: String) = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasContentDescription(label)).onLast()
    private fun composeView(v: View): View? = if (v.javaClass.simpleName == "AndroidComposeView") v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { composeView(g.getChildAt(it)) } }

    /** The sample's month has about 200 rows. Built all at once they take a real phone longer than the fade lasts, and the page snaps in. */
    @Test fun calendarListBuildsOnlyWhatIsSeen() {
        CalPrefs(rule.activity).setView("agenda")
        open()
        bar("Calendar").performClick(); rule.waitForIdle()
        val n = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size
        assertTrue("$n buttons and rows were built", n in 15..70)
    }

    /** Some phones hand the focus to the first thing that takes it; that must not be the search box of the tasks. */
    @Test fun focusGivenByThePhoneOpensNoKeyboard() {
        open()
        bar("Tasks").performClick(); rule.waitForIdle()
        rule.runOnUiThread { composeView(rule.activity.window.decorView)!!.requestFocus() }
        rule.waitForIdle()
        val box = rule.onNode(hasSetTextAction())
        box.assertIsNotFocused()
        box.performClick()
        box.assertIsFocused()
    }
}
