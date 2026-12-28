package com.lifora.app.shots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Things that only show in the running app: the "Archived, Undo" message over the list, and the Money page across a new year. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MessageShots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun open(route: String) {
        val store = Harness.store(Sample.sampleState())
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store, startRoute = route) } }
        rule.waitForIdle()
    }

    private fun save(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/$name.png")

    private fun archive(name: String) {
        open("tasks")
        rule.onAllNodes(hasContentDescription("Morning walk", substring = true) and hasContentDescription("ore", substring = true) and hasClickAction()).onLast().performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasText("More actions") and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodes(hasText("Archive") and hasClickAction()).onFirst().performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasText("Undo")).onFirst().assertExists()
        save(name)
    }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun messageOnAPhone() = archive("message_phone")
    @Test @Config(sdk = [30], qualifiers = "w360dp-h800dp-port-xhdpi") fun messageOnAnOldPhone() = archive("message_old_phone")
    @Test @Config(sdk = [35], qualifiers = "w800dp-h1000dp-port-hdpi") fun messageOnATablet() = archive("message_tablet")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h2300dp-port-xhdpi") fun moneyInLateDecember() { open("money"); save("money_december") }
    @Test @Config(sdk = [35], qualifiers = "w360dp-h2300dp-port-xhdpi", fontScale = 1.3f) fun moneyInLateDecemberLargeText() { open("money"); save("money_december_large") }

    /** Pictures of a movement, [step] ms apart. */
    private fun film(name: String, frames: Int, step: Long) { for (f in 0 until frames) { save("${name}_$f"); rule.mainClock.advanceTimeBy(step) } }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun tickOnHome() {
        open("home")
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription("Mark Pay electricity bill done")).onFirst().performClick()
        film("tick", 8, 110)
    }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun switchTabs() {
        open("home")
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription("Money") and hasClickAction()).onLast().performClick()
        film("switch", 14, 32)
    }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun moneyScrolled() {
        open("money")
        for (i in 0 until 4) { rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(center, center.copy(y = center.y - 200f), 400) }; rule.waitForIdle(); save("scrolled_$i") }
    }

    /** Offline and back: the note floats over the page, the cloud stays in the header. */
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun syncNote() {
        Harness.online()
        val store = Harness.store(Sample.sampleState(), synced = false)
        fun <T> set(name: String, v: T) { @Suppress("UNCHECKED_CAST") (com.lifora.app.data.StateStore::class.java.getDeclaredField(name).apply { isAccessible = true }.get(store) as kotlinx.coroutines.flow.MutableStateFlow<T>).value = v }
        fun status(s: com.lifora.app.data.SyncStatus, n: Int) = rule.runOnUiThread { set("_pending", n); set("_status", s) }
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store, startRoute = "home") } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        status(com.lifora.app.data.SyncStatus.OFFLINE, 2); rule.mainClock.advanceTimeBy(2500); save("sync_offline")
        status(com.lifora.app.data.SyncStatus.SAVED, 0); rule.mainClock.advanceTimeBy(800); save("sync_saved")
    }

    private fun tickOn(route: String, what: String, name: String, section: String? = null) {
        open(route)
        if (section != null) { rule.onAllNodes(hasContentDescription("All money pages") and hasClickAction()).onFirst().performClick(); rule.waitForIdle(); rule.onAllNodes(hasText(section, substring = true) and hasClickAction()).onLast().performClick(); rule.waitForIdle() }
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription(what, substring = true) and hasClickAction()).onFirst().performClick()
        rule.mainClock.advanceTimeBy(130); save("${name}_0"); rule.mainClock.advanceTimeBy(250); save("${name}_1"); rule.mainClock.advanceTimeBy(1200); save("${name}_2")
    }
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun tickABill() = tickOn("money", " paid", "tick_bill", "Bills")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun tickAHabit() = tickOn("track", "Mark No sugar done", "tick_habit")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun tickATask() = tickOn("tasks", "Mark ", "tick_task")
    /** The day summary is a window of its own: its message has to float inside it. */
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun tickInTheDaySummary() {
        open("home")
        rule.onAllNodes(hasText("Summary") and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription("Mark ", substring = true) and hasClickAction()).onLast().performClick()
        rule.mainClock.advanceTimeBy(1600)
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/tick_summary.png")
    }

    private fun year(name: String) {
        open("calendar")
        // on a phone the date above the month leads to the year
        rule.onAllNodes(hasText("Month") and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        rule.onNode(androidx.compose.ui.test.SemanticsMatcher("leads to the year") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the year" }).performClick(); rule.waitForIdle()
        save(name)
    }
    @Test @Config(sdk = [35], qualifiers = "w360dp-h800dp-port-xhdpi") fun yearOnAPhone() = year("year_phone")
}
