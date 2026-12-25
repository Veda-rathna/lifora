package com.lifora.app.shots

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.widget.FocusRemote
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The small timer bar over a page: where it starts, paused and moved. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-420dpi")
class FocusFloatShots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun bar() {
        val st = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        Harness.online()
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(st, synced = true), Tab.TASKS.route) } }
        rule.runOnIdle { FocusRemote.live!!.start() }
        rule.mainClock.autoAdvance = false
        fun shoot(name: String) { rule.mainClock.advanceTimeBy(1200); captureScreenRoboImage("build/outputs/roborazzi/focus-bar/$name.png") }
        shoot("running")
        val pill = rule.onNode(hasContentDescription("Focus timer:", substring = true))
        pill.performTouchInput { down(center); up() }
        shoot("open")
        rule.runOnUiThread { FocusRemote.live!!.pause() }
        shoot("paused")
        rule.onNode(hasContentDescription("Close")).performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(1200)
        pill.performTouchInput { down(center); repeat(20) { moveBy(Offset(14f, 60f)) }; up() }
        shoot("moved")
    }

    @Test fun offer() {
        org.robolectric.Shadows.shadowOf(rule.activity.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val st = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        Harness.online()
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, Harness.store(st, synced = true), Tab.TASKS.route) } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { FocusRemote.live!!.start() }
        rule.mainClock.advanceTimeBy(1500); captureScreenRoboImage("build/outputs/roborazzi/focus-bar/offer.png")
    }
}
