package com.lifora.app.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.launchInbox
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.components.PAGE_FADE_MS
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Every page fades into the next one, and picking the page that is open already leaves it still. Looks at the pixels of the page (above the tab
 * bar) while the clock is stepped: a fade has a picture half way that is neither the old page nor the new one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w360dp-h800dp-port-mdpi")
class PageFadeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) }; nowMinOverride = 10 * 60 + 40 }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null }

    private fun open(route: String) {
        val store = Harness.store(Sample.sampleState())
        val session = Harness.session()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store, startRoute = route) } }
        rule.waitForIdle()
    }

    /** The page without the tab bar and without its header (the header's own pills glide). */
    private fun page(): IntArray {
        val b = rule.runOnUiThread { rule.activity.findViewById<View>(android.R.id.content).let { v -> Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } } }
        val top = 130
        return IntArray(b.width * (660 - top)).also { b.getPixels(it, 0, b.width, 0, top, b.width, 660 - top) }
    }

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun bar(label: String) = rule.onAllNodes(isTab and hasContentDescription(label)).onLast()
    private fun button(label: String) = rule.onAllNodes((hasText(label) or hasContentDescription(label)) and hasClickAction()).onFirst()
    private fun more(label: String) = rule.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog())).onFirst()

    /** Taps and steps through the fade: the pictures at a quarter, at half and at the end. */
    private fun film(name: String, tap: () -> Unit): List<IntArray> {
        rule.mainClock.autoAdvance = false
        tap()
        val out = ArrayList<IntArray>()
        for (part in 1..5) {
            rule.mainClock.advanceTimeBy(PAGE_FADE_MS / 4L)
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/fade/${name}_$part.png")
            out += page()
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        out += page()
        return out
    }

    private fun fades(name: String, tap: () -> Unit) {
        val before = page()
        val shots = film(name, tap)
        val after = shots.last()
        assertTrue("$name: the page changed", !before.contentEquals(after))
        assertTrue("$name: fades", shots.take(3).any { !it.contentEquals(before) && !it.contentEquals(after) })
        // where the old and the new page differ, the picture half way lies between them
        val mid = shots[1]
        val between = before.indices.count { i -> before[i] != after[i] && mid[i] != before[i] && mid[i] != after[i] }
        val differ = before.indices.count { before[it] != after[it] }
        assertTrue("$name: both pages are drawn half way ($between of $differ)", between > differ * .3)
    }

    private fun stays(name: String, tap: () -> Unit) {
        val before = page()
        film(name, tap).forEachIndexed { i, shot -> assertEquals("$name, picture $i: pixels that changed", 0, before.indices.count { before[it] != shot[it] }) }
    }

    @Test fun openTabStaysStill() {
        open("home")
        stays("home_again") { bar("Home").performClick() }
        for (t in listOf("Calendar", "Tasks", "Money")) {
            fades(t.lowercase()) { bar(t).performClick() }
            stays("${t.lowercase()}_again") { bar(t).performClick() }
        }
        fades("home") { bar("Home").performClick() }
        stays("home_again2") { bar("Home").performClick() }
    }

    @Test fun openTabKeepsItsList() {
        open("home")
        fades("tasks_plain") { bar("Tasks").performClick() }
        fades("tasks_done") { button("Done").performClick() }
        stays("tasks_done_again") { bar("Tasks").performClick() }
        // a link to a list of the open tab changes the list, once
        fun link() = rule.runOnUiThread { rule.activity.launchInbox!!.post(LaunchRequest(tab = "tasks", focus = "plans")) }
        fades("tasks_link") { link() }
        stays("tasks_link_again") { link() }
    }

    @Test fun placeThatIsOpenStaysStill() {
        open("home")
        for (p in listOf("Habits", "Goals", "Progress", "Vehicles and home", "Renewals", "Settings")) {
            bar("More").performClick(); rule.waitForIdle()
            fades("place_$p") { more(p).performClick() }
            bar("More").performClick(); rule.waitForIdle()
            stays("place_${p}_again") { more(p).performClick() }
        }
    }

    @Test fun settingsPagesFade() {
        open("settings")
        for (p in listOf("Reminders", "Planning", "Life areas", "Categories", "Templates", "Money and currency", "Widgets and voice", "About and updates", "Backup and export")) {
            // the last ones lie under the tab bar until the page is scrolled
            rule.onAllNodes(hasText(p) and hasClickAction()).onLast().performScrollTo(); rule.waitForIdle()
            fades("settings_$p") { rule.onAllNodes(hasText(p) and hasClickAction()).onLast().performClick() }
            fades("settings_${p}_back") { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } }
        }
    }

    @Test fun sectionsFade() {
        open("money")
        fades("money_expenses") { button("Expenses").performClick() }
        fades("money_bills") { button("Bills").performClick() }
    }

    @Test fun calendarViewsFade() {
        open("calendar")
        // narrow phones keep some views under "More"
        if (rule.onAllNodes(hasText("Month") and hasClickAction()).fetchSemanticsNodes().isEmpty()) { button("More sections").performClick(); rule.waitForIdle() }
        fades("calendar_month") { button("Month").performClick() }
    }

    @Test fun calendarFadesInEveryView() {
        open("home")
        for (v in listOf("day", "3day", "month", "year", "agenda")) {
            CalPrefs(rule.activity).setView(v)
            fades("home_to_$v") { bar("Calendar").performClick() }
            fades("${v}_to_home") { bar("Home").performClick() }
        }
    }

    @Test fun progressFades() {
        open("home")
        bar("More").performClick(); rule.waitForIdle()
        more("Progress").performClick(); rule.waitForIdle()
        fades("progress_insights") { button("Insights").performClick() }
    }

    @Test fun anAssetFades() {
        open("assets")
        fades("asset") { rule.onAllNodes(hasText(Sample.sampleState().assets.first().name, substring = true) and hasClickAction()).onFirst().performClick() }
        fades("asset_back") { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } }
    }

    @Test fun anAccountFades() {
        val name = Sample.sampleState().accounts.first().name
        open("money")
        button("All money pages").performClick(); rule.waitForIdle()
        more("Accounts").performClick(); rule.waitForIdle()
        fades("account") { rule.onAllNodes(hasText(name, substring = true) and hasClickAction()).onFirst().performClick() }
    }
}
