package com.lifora.app.ui.shell

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.lifora.app.model.State
import com.lifora.app.shots.Harness
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.launchInbox
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The back button walks the screens; on Home the first press only warns and the second one closes. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ShellBackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun tab(label: String) = rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and (hasText(label) or androidx.compose.ui.test.hasContentDescription(label)))

    @Test fun `back from a tab goes Home, then Home needs two presses`() {
        val store = Harness.store(State())
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
        tab("Tasks").performClick()
        rule.waitForIdle()
        tab("Tasks").assertIsSelected()
        back()
        assertFalse(rule.activity.isFinishing)
        tab("Home").assertIsSelected()
        back()
        assertFalse("first press on Home only warns", rule.activity.isFinishing)
        back()
        assertTrue("second press on Home closes", rule.activity.isFinishing)
    }

    @Test fun `a notification link waiting at start opens its tab, and back then goes Home`() {
        val inbox = rule.activity.launchInbox!!
        inbox.post(LaunchRequest(tab = "tasks"))
        val store = Harness.store(State())
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store) } }
        rule.waitForIdle()
        tab("Tasks").assertIsSelected()
        assertNull(inbox.pending.value)
        back()
        tab("Home").assertIsSelected()
        assertFalse(rule.activity.isFinishing)
    }
}
