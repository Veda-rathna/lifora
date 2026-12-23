package com.lifora.app.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.sheets.QuickSheet
import com.lifora.app.ui.sheets.SearchSheet
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nothing that opens may bring the keyboard with it: a text box takes the focus only when it is tapped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class NoKeyboardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun check(content: @androidx.compose.runtime.Composable () -> Unit) {
        val app = AppController(Harness.session(), Harness.user, Harness.store(Sample.sampleState()), NavHostController(rule.activity), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), rule.activity)
        rule.setContent { LiforaTheme { CompositionLocalProvider(LocalApp provides app) { content() } } }
        rule.waitForIdle()
        val box = rule.onAllNodes(hasSetTextAction()).onFirst()
        box.assertIsNotFocused()
        box.performClick()
        box.assertIsFocused()
    }

    @Test fun newEvent() = check { NewEventSheet("", {}, {}, {}, {}) }
    @Test fun addIt() = check { QuickSheet("Petrol 500") {} }
    @Test fun search() = check { SearchSheet({}) }
}
