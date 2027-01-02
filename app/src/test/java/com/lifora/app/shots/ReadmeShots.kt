package com.lifora.app.shots

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.widget.FocusRemote
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.math.abs
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w412dp-h880dp-port-420dpi"
private const val TABLET = "w1100dp-h760dp-land-xhdpi"

/**
 * The README pictures: the whole running app (tab bar included) with the sample data, reached by tapping like a person does.
 * Run with LIFORA_CLEAN_SHOTS=1, then frame them with tools/readme-images (see docs/BUILD.md).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ReadmeShots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val zone = TimeZone.getDefault()
    private val folder = Harness.LOOK?.let { "looks/$it" } ?: "readme"
    /** Always 10:40 in the morning: the greeting and "Ends at" read the real clock, so the time zone is moved to match. */
    @Before fun pin() {
        Harness.wearLook(Harness.NEW)
        Dates.clock = { LocalDate.of(2026, 12, 18) }; nowMinOverride = 10 * 60 + 40
        val utc = LocalTime.now(ZoneOffset.UTC)
        val ahead = Math.floorMod(10 * 60 + 40 - (utc.hour * 60 + utc.minute), 1440).let { if (it > 14 * 60) it - 1440 else it }
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%s%02d:%02d".format(if (ahead < 0) "-" else "+", abs(ahead) / 60, abs(ahead) % 60)))
    }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null; TimeZone.setDefault(zone); money.after() }
    /** The pages of the app Money. */
    private val money = com.lifora.app.InMoney()

    private val sample by lazy { Sample.sampleState() }
    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m).onFirst().performClick(); rule.waitForIdle() }

    private fun open(route: String, section: String? = null) {
        if (route == "money") money.before()
        val store = Harness.store(sample)
        val session = Harness.session()
        Harness.online()
        rule.setContent { LiforaTheme { AppShell(session, Harness.user, store, startRoute = route) } }
        rule.waitForIdle()
        if (section == null) return
        if (route == "money") {
            val inBar = isTab and hasContentDescription(section)
            if (rule.onAllNodes(inBar).fetchSemanticsNodes().isNotEmpty()) tap(inBar) else { tap(isTab and hasContentDescription("More")); tap(hasText(section) and hasClickAction() and hasAnyAncestor(isDialog())) }
            rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); return
        }
        val direct = isTab and hasText(section)
        if (rule.onAllNodes(direct).fetchSemanticsNodes().isNotEmpty()) tap(direct)
        else {
            tap(hasContentDescription("More sections") and hasClickAction())
            tap(hasText(section, substring = true) and hasClickAction() and hasAnyAncestor(isDialog()))
        }
        rule.mainClock.advanceTimeBy(3000) // the tab name in the bar folds away, sheets are gone
        rule.waitForIdle()
    }

    private fun save(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/$folder/$name.png")

    /** With the pop-up that is open: it is a window of its own. */
    private fun saveScreen(name: String) = captureScreenRoboImage("build/outputs/roborazzi/$folder/$name.png")

    private fun page(name: String, route: String, section: String? = null) { open(route, section); save(name) }

    private fun openMore() { open("home"); tap(isTab and hasContentDescription("More")) }

    /** A page under More, and one of its tabs. */
    private fun place(name: String, label: String, section: String? = null) {
        openMore()
        tap(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))
        if (section != null) tap(isTab and hasText(section))
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        save(name)
    }

    private fun calendar(name: String, view: String) {
        CalPrefs(rule.activity).apply { setView(view); setFull(false); setDone(false); setHidden(emptyList()) }
        page(name, "calendar")
    }

    @Test fun home() = page("home", "home")
    @Test fun tasks() = page("tasks", "tasks")
    @Test fun threeDays() = calendar("calendar-3-days", "3day")
    @Test fun month() = calendar("calendar-month", "month")

    @Test fun money() = page("money", "money")
    @Test fun bills() = page("bills", "money", "Bills")
    @Test fun budgets() = page("budgets", "money", "Budgets")
    @Test fun netWorth() { open("money", "Accounts"); save("net-worth") }

    @Test fun expenses() = page("expenses", "money", "Expenses")
    @Test fun repeating() { open("money", "Bills"); tap(hasText("Subscriptions only") and hasClickAction()); save("repeating") }
    @Test fun lock() {
        place("settings-top", "Settings")
        rule.onAllNodes(hasText("Lock and hidden") and hasClickAction()).onFirst().performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        save("lock")
    }

    @Test fun habits() = place("habits", "Habits")
    @Test fun goals() = place("goals", "Goals")
    @Test fun goalScore() { place("goals", "Goals"); tap(hasText("96% in 4 weeks", substring = true) and hasClickAction()); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); saveScreen("goal-score") }
    /** With the pretend Social Link, whose people look like real ones. */
    private fun withSocialLink(route: String) {
        val google = object : com.lifora.app.data.GoogleAccess {
            override suspend fun begin(email: String?, calendar: Boolean) = throw com.lifora.app.data.ApiError.signIn()
            override fun finish(answer: android.content.Intent?) = ""
            override suspend fun token(email: String) = throw com.lifora.app.data.ApiError.signIn()
            override suspend fun calendarToken(email: String) = throw com.lifora.app.data.ApiError.signIn()
            override suspend fun forget(token: String) {}
        }
        val s = com.lifora.app.data.Session(rule.activity.applicationContext, google, com.lifora.app.data.OldAccount(rule.activity.applicationContext, "http://127.0.0.1:9/"))
        s.startOnPhone()
        val a = s.auth.value as com.lifora.app.data.Session.Auth.SignedIn
        a.store.update { sample }
        if (route == "home") {
            val job = CoroutineScope(Dispatchers.Main).launch { s.together!!.start(com.lifora.app.data.TogetherSync.Share(), pretending = true) }
            val end = System.currentTimeMillis() + 10_000
            while (!job.isCompleted) { check(System.currentTimeMillis() < end); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }
        }
        Harness.online()
        rule.setContent { LiforaTheme { AppShell(s, Harness.user, a.store, startRoute = route) } }
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
    }
    @Test fun socialHome() {
        withSocialLink("home")
        rule.onAllNodes(hasText("From Social Link")).onFirst().performScrollTo(); rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(center, center.copy(y = center.y - 1100f), 1500) }; rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); save("social-home")
    }
    @Test fun socialSettings() {
        withSocialLink("settings")
        rule.onAllNodes(hasText("Social Link") and hasClickAction()).onFirst().performScrollTo().performClick(); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); save("social-settings")
    }
    /** What the sample data shows of Social Link, and one event opened. */
    @Test fun socialSample() {
        open("home")
        rule.onAllNodes(hasText("From Social Link (sample)")).onFirst().performScrollTo(); rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(center, center.copy(y = center.y - 1100f), 1500) }; rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); save("social-sample")
        tap(hasText("Dinner with friends") and hasClickAction()); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); saveScreen("social-sample-event")
    }
    @Test fun bucket() = place("bucket", "Goals", "Bucket list")
    @Test fun focus() = place("focus", "Focus")
    @Test fun focusRunning() {
        val task = sample.tasks.first { it.title == "Finish structural drawings" }
        val t = JSONObject().put("mode", Focus.FOCUS).put("kind", Focus.TIMER).put("timerMin", 50).put("running", true).put("round", 0).put("taskId", task.id)
            .put("leftMs", 50 * 60_000L).put("ranMs", 0L).put("startedAt", System.currentTimeMillis() - 18 * 60_000L).put("endsAt", System.currentTimeMillis() + 32 * 60_000L)
        UiPrefs(rule.activity).set("remember.focus.${Harness.user.id}", t.toString())
        place("focus-running", "Focus")
        tap(hasContentDescription("Show only the timer") and hasClickAction()); rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
        save("focus-alone")
    }
    @Test fun insights() = place("insights", "Progress", "Insights")

    @Test fun asset() { open("assets"); tap(hasText("Splendor bike") and hasClickAction()); save("asset") }
    @Test fun renewals() = place("renewals", "Renewals")

    @Test fun more() { openMore(); saveScreen("more") }
    @Test fun moreInMoney() { open("money"); tap(isTab and hasContentDescription("More")); saveScreen("more-money") }
    @Test @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 1.3f) fun moreLargeText() { openMore(); saveScreen("more-large-text") }
    @Test fun tasksDone() = page("tasks-done", "tasks", "Done")
    @Test @Config(qualifiers = "w360dp-h780dp-port-xhdpi") fun tasksSmallPhone() {
        page("tasks-360", "tasks")
        // all three lists have a tab on a small phone (measured with real letters, which only these tests have)
        rule.onAllNodes(hasContentDescription("More sections")).assertCountEquals(0)
    }
    @Test @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 1.3f) fun tasksLargeText() = page("tasks-large-text", "tasks")
    @Test fun progress() = place("progress", "Progress")
    @Test fun settings() = place("settings", "Settings")
    private fun themes() {
        place("settings", "Settings")
        // it lies behind the bar at the bottom, where a tap would press the bar
        rule.onAllNodes(hasText("Themes and colours") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }
    @Test fun look() { themes(); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); save("look") }
    /** Colours of one's own under the ready ones above the looks, and the colour wheel. */
    @Test fun colours() {
        val prefs = UiPrefs(rule.activity)
        for (c in listOf(0xFF2A7BFF, 0xFFE4572E, 0xFF12A594)) Appearance.keep(prefs, Color(c))
        themes()
        val add = hasContentDescription("Add a colour of your own")
        rule.onNode(add).performScrollTo(); rule.mainClock.advanceTimeBy(3000); rule.waitForIdle(); save("colours")
        tap(add); rule.mainClock.advanceTimeBy(3000); saveScreen("colour-wheel")
        Appearance.setAccent(prefs, null)
    }
    /** The timer's pill, opened, while another page is on. */
    @Test fun timerAway() {
        open("tasks"); rule.mainClock.autoAdvance = false
        rule.runOnUiThread { FocusRemote.live!!.start() }; rule.mainClock.advanceTimeBy(1500)
        rule.onNode(hasContentDescription("Focus timer:", substring = true)).performClick()
        rule.mainClock.advanceTimeBy(1500); saveScreen("timer-away")
    }
    @Test @Config(qualifiers = TABLET) fun tabletHome() = page("tablet-home", "home")
    @Test @Config(qualifiers = TABLET) fun tabletMore() { openMore(); saveScreen("tablet-more") }

    @Test fun addMenu() { open("home"); tap(hasContentDescription("Add") and hasClickAction()); saveScreen("add-menu") }

    @Test @Config(qualifiers = TABLET) fun tabletCalendar() = calendar("tablet-calendar", "week")
    @Test @Config(qualifiers = TABLET) fun tabletMoney() = page("tablet-money", "money")
}
