package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.CALM_AFTER
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.drift
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Shade
import com.lifora.app.widget.FocusRemote
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The timer alone on the screen: when it comes, what takes it away, and how it looks (build/outputs/roborazzi/focus-calm). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-420dpi")
class FocusCalmTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val f get() = FocusRemote.live!!
    private val calm = hasContentDescription("The time is", substring = true)
    private fun there() = rule.onAllNodes(calm).fetchSemanticsNodes().isNotEmpty()
    private fun wait(seconds: Int) { repeat(seconds) { rule.mainClock.advanceTimeBy(1000) }; rule.waitForIdle() }

    @After fun back() = Appearance.load(UiPrefs(null))

    private fun open() {
        val st = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        Harness.online()
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(st, synced = true), Tab.TRACK.route) } }
        rule.waitForIdle()
        wait(1)
        tap("More"); wait(2); tap("Focus"); wait(2)
    }
    private fun tap(name: String) = rule.onAllNodes(hasContentDescription(name).or(androidx.compose.ui.test.hasText(name)).and(androidx.compose.ui.test.hasClickAction()))[0].performClick()
    private fun start(task: String? = null) { rule.runOnUiThread { f.start(task) }; wait(1) }
    private fun awake() = keepsOn(rule.activity.window.decorView)
    private fun keepsOn(v: android.view.View): Boolean = v.keepScreenOn || ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).any { keepsOn(g.getChildAt(it)) } } ?: false)

    @Test fun comesByItselfAndATapOnlyTakesItAway() {
        open(); wait(CALM_AFTER + 5)
        assertFalse("no timer runs", there()); assertFalse(awake())
        start(); assertTrue("the screen stays on", awake())
        wait(CALM_AFTER - 5); assertFalse("too early", there())
        rule.onRoot().performTouchInput { down(Offset(10f, height * .5f)); up() }
        wait(CALM_AFTER - 5); assertFalse("it was touched", there())
        wait(10); assertTrue("nobody there", there()); assertTrue(awake())
        // where Pause stands on the page under it
        rule.onRoot().performTouchInput { for (y in listOf(.55f, .6f, .65f)) { down(Offset(width / 2f, height * y)); up() } }
        assertTrue("nothing under it was pressed", f.timer.running)
        wait(1); assertFalse("gone", there())
        wait(CALM_AFTER + 3); assertTrue("comes again", there())
        rule.runOnUiThread { f.pause() }; wait(1)
        assertFalse("paused", there()); assertFalse("may switch off", awake())
    }

    @Test fun staysAwayWhenSwitchedOffButTheButtonOpensIt() {
        UiPrefs(rule.activity).set("lifora.focus.calm", "0")
        open(); start(); wait(CALM_AFTER * 2)
        assertFalse(there()); assertFalse("as the phone is set", awake())
        tap("Show only the timer"); wait(1)
        assertTrue(there()); assertTrue(awake())
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; wait(2)
        assertFalse("back", there())
        UiPrefs(rule.activity).set("lifora.focus.calm", null)
    }

    @Test fun comingBackToLiforaShowsThePageFirst() {
        open(); start(); wait(5)
        // away and back before anything is drawn anew, as on an iPhone, whose timer goes on meanwhile
        for (away in listOf(1, CALM_AFTER * 2)) {
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            repeat(away) { rule.mainClock.advanceTimeBy(1000) }
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            wait(CALM_AFTER - 5); assertFalse("the page first, after $away s away", there())
            wait(8); assertTrue("then it comes again", there())
        }
    }

    @Test fun notOverABox() {
        open(); start(); tap("Timer options"); wait(CALM_AFTER * 2)
        assertFalse(there())
    }

    @Test fun moves() { val all = (0L until 8L).map { drift(it * 60_000) }; assertEquals(8, all.distinct().size) }

    private fun shoot(name: String, light: Boolean = false, kind: String = Focus.POMODORO) {
        if (light) Appearance.set(UiPrefs(rule.activity), Shade.LIGHT)
        open()
        rule.runOnUiThread { f.setKind(kind); if (kind == Focus.TIMER) f.setLength(90) }
        start(Sample.sampleState().tasks.first { it.title.startsWith("Site visit") }.id)
        captureScreenRoboImage("build/outputs/roborazzi/focus-calm/$name-page.png")
        tap("Show only the timer"); wait(2)
        assertTrue(there()); captureScreenRoboImage("build/outputs/roborazzi/focus-calm/$name.png")
        if (light) Appearance.set(UiPrefs(rule.activity), Shade.DARK)
    }
    @Test fun phone() = shoot("phone")
    @Test fun lightLook() = shoot("light", light = true)
    @Test @Config(sdk = [35], qualifiers = "w844dp-h390dp-land-420dpi") fun side() = shoot("side", kind = Focus.TIMER)
    @Test @Config(sdk = [35], qualifiers = "w320dp-h568dp-320dpi", fontScale = 2f) fun smallWithLargeWords() = shoot("small", kind = Focus.TIMER)
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h800dp-land-320dpi") fun tablet() = shoot("tablet")
}
