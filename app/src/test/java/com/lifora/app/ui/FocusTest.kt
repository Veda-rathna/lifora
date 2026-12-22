package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.NavHostController
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.components.dialValue
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.track.TrackScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The Focus page: any minute can be set, on the clock face and on the ring, and each kind of session can be run. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h2000dp")
class FocusTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: AppController

    private fun open() {
        app = AppController(Harness.session(), Harness.user, Harness.store(Sample.sampleState()), NavHostController(rule.activity), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
        rule.setContent { LiforaTheme { CompositionLocalProvider(LocalApp provides app) { TrackScreen(null, initialView = "focus") } } }
        rule.onNode(hasText("Timer") and hasClickAction()).performClick()
    }
    private fun left() = Focus.fmtClock(app.focus.left)

    /** A point on a dial or ring, [turn] of the way round and [r] of the half width from the middle. */
    private fun androidx.compose.ui.test.TouchInjectionScope.on(turn: Float, r: Float) =
        Offset(centerX + width / 2f * r * sin(turn * 2 * PI).toFloat(), centerY - width / 2f * r * cos(turn * 2 * PI).toFloat())

    @Test fun theClockFaceSetsAnyMinute() {
        open()
        rule.onNodeWithContentDescription("Custom length").performClick()
        rule.onNodeWithContentDescription("Minutes").performTouchInput { down(on(25 / 60f, .75f)); for (m in 26..37) moveTo(on(m / 60f, .75f)); up() }
        rule.onNodeWithText("OK").performClick()
        rule.runOnIdle { assertEquals("37:00", left()); assertEquals("Timer has its own length", 25, app.state.settings.focusMin ?: 25) }
        rule.onNodeWithContentDescription("Custom length").performClick()
        rule.onNodeWithContentDescription("0 hours").performClick()
        rule.onNodeWithContentDescription("Hours").performTouchInput { down(on(1 / 12f, .75f)); up() }
        rule.onNodeWithContentDescription("1 minute more").performClick()
        rule.onNodeWithText("OK").performClick()
        rule.runOnIdle { assertEquals("1:38:00", left()) }
    }

    @Test fun aTapMeansTheNumberUnderTheFinger() {
        assertEquals(35, dialValue(34.2f / 60, 60, 5, tap = true)); assertEquals(34, dialValue(34.2f / 60, 60, 5, tap = false))
        assertEquals(37, dialValue(37f / 60, 60, 5, tap = true)); assertEquals(0, dialValue(59.4f / 60, 60, 5, tap = true))
    }

    @Test fun theHandleDragsAndTheRestOfTheRingDoesNot() {
        open()
        rule.runOnIdle { app.focus.setLength(30) }
        val ring = rule.onNodeWithContentDescription("Focus, 30 min")
        ring.performTouchInput { down(on(.6f, .94f)); moveTo(on(.7f, .94f)); up() }
        rule.runOnIdle { assertEquals("30:00", left()) }
        ring.performTouchInput { down(on(.25f, .94f)); for (m in 31..43) moveTo(on(m / 120f, .94f)); up() }
        rule.runOnIdle { assertEquals("43:00", left()) }
        rule.onNodeWithText("Start session \u00b7 43 min").assertExists()
    }

    @Test fun aLengthCanBeSavedAndRemoved() {
        open()
        rule.runOnIdle { app.focus.setLength(33) }
        rule.onNodeWithContentDescription("Save 33 min timer").performClick()
        rule.runOnIdle { app.focus.setLength(25) }
        rule.onNodeWithContentDescription("Saved timer, 33 min").performClick()
        rule.runOnIdle { assertEquals("33:00", left()) }
        rule.onNodeWithContentDescription("Remove saved timer, 33 min").performClick()
        rule.runOnIdle { assertTrue(app.focus.saved.isEmpty()) }
    }

    @Test fun runningHidesTheSettingsAndTheTimerSurvivesARestart() {
        open()
        rule.runOnIdle { app.focus.setLength(48) }
        rule.onNodeWithText("Start session \u00b7 48 min").performClick()
        rule.onNodeWithText("Pause").assertExists()
        rule.onAllNodesWithText("Flowtime").assertCountEquals(0)
        rule.runOnIdle {
            // what the app reads back after it was closed
            val again = com.lifora.app.ui.shell.FocusController(app, app.prefs).timer
            assertTrue(again.running); assertEquals(app.focus.timer, again); assertEquals(48, again.timerMin)
        }
        rule.onNodeWithText("Reset").performClick()
        rule.runOnIdle { assertEquals("48:00", left()) }
    }

    @Test fun aSessionCanBeDeletedFromHistory() {
        open()
        val before = app.state.focusSessions
        rule.onNodeWithContentDescription("Focus history").performClick()
        rule.onAllNodes(hasContentDescription("More actions for", substring = true))[0].performClick()
        rule.onNode(hasText("Delete session")).performClick()
        rule.runOnIdle { assertEquals(before.size - 1, app.state.focusSessions.size) }
    }
}
