package com.lifora.app.audit

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.platform.Screen
import com.lifora.app.platform.screen
import com.lifora.app.shots.Harness
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.GlassSheet
import com.lifora.app.ui.components.PeriodBar
import com.lifora.app.ui.components.PeriodChoice
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.fitScale
import com.lifora.app.ui.theme.fitWords
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Every phone shows the same page (docs/ARCHITECTURE.md, "The same on every phone"), on the days with the longest dates. */
@OptIn(ExperimentalRoborazziApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SameSizeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun pin() { Harness.wearLook("flat-dark"); Dates.clock = { LocalDate.of(2026, 12, 29) }; nowMinOverride = 10 * 60 + 40 }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    @Test fun rules() {
        assertEquals(1f, fitScale(393, 393)); assertEquals(1f, fitScale(390, 390)); assertEquals(1f, fitScale(1100, 800))
        assertEquals(360 / 390f, fitScale(360, 360)); assertEquals("turned on its side", 360 / 390f, fitScale(780, 360))
        assertEquals("never too small to read", .8f, fitScale(280, 280))
        assertEquals(.9f, fitWords(.9f)); assertEquals(1f, fitWords(1.15f)); assertEquals(1f, fitWords(1.3f)); assertEquals(2f / 1.3f, fitWords(2f))
    }

    @Test @Config(sdk = [35], qualifiers = "w393dp-h873dp-xhdpi") fun usual() = pages("393")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 1.15f) fun small() = pages("360")
    @Test @Config(sdk = [35], qualifiers = "w320dp-h711dp-xhdpi", fontScale = 1.3f) fun narrow() = pages("320")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun twiceTheWords() = pages("360-double")

    private fun pages(name: String) {
        Harness.online()
        val store = Harness.store(Sample.sampleState(), true)
        val session = Harness.session()
        val route = androidx.compose.runtime.mutableStateOf("tasks")
        rule.setContent { LiforaTheme { androidx.compose.runtime.key(route.value) { AppShell(session, Harness.user, store, startRoute = route.value) } } }
        rule.waitForIdle(); shoot("$name-tasks")
        rule.runOnUiThread { route.value = "notifications" }; rule.waitForIdle(); shoot("$name-notifications")
        rule.runOnUiThread { route.value = "calendar" }; rule.waitForIdle(); shoot("$name-calendar")
        oneLine("Tue 29 Dec")
    }

    @Test @Config(sdk = [35], qualifiers = "w393dp-h400dp-xhdpi") fun rangeUsual() = range("393")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h400dp-xhdpi", fontScale = 1.15f) fun rangeSmall() = range("360")
    @Test @Config(sdk = [35], qualifiers = "w320dp-h400dp-xhdpi", fontScale = 1.3f) fun rangeNarrow() = range("320")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h400dp-xhdpi", fontScale = 2f) fun rangeDouble() = range("360-double")
    private fun range(name: String) {
        rule.setContent { LiforaTheme { PeriodBar(RANGE, {}, {}, choice = PeriodChoice("Quarter") {}) } }
        rule.waitForIdle(); shoot("$name-range"); oneLine(RANGE)
    }

    /** A dialog and a sheet are windows of their own, which start with the phone's own size. */
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 1.15f) fun `a window over the page is the same size as the page`() {
        val seen = HashMap<String, Pair<Density, Screen>>()
        @Composable fun note(what: String) { seen[what] = LocalDensity.current to screen() }
        rule.setContent { LiforaTheme { note("page"); GlassDialog({}) { note("dialog"); GlassSheet({}) { note("sheet") } } } }
        rule.waitForIdle()
        assertEquals(setOf("page", "dialog", "sheet"), seen.keys)
        for ((what, s) in seen) {
            assertEquals(what, 2f * 360 / 390, s.first.density, .001f); assertEquals(what, 1f, s.first.fontScale)
            assertEquals(what, Screen(390, 867, 1f), s.second)
        }
    }

    private fun oneLine(text: String) {
        val n: SemanticsNode = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        val r = ArrayList<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
        assertEquals("lines of $text", 1, r.first().lineCount)
        assertEquals("$text is cut", false, r.first().hasVisualOverflow || r.first().isLineEllipsized(0))
    }
    private fun shoot(name: String) = rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/same-size/$name.png")

    private companion object { const val RANGE = "28 Dec 2026 \u2013 3 Jan 2027" }
}
