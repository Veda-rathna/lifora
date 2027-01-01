package com.lifora.app.ui

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.data.FakeDrive
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.OldAccount
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Together
import com.lifora.app.model.ExpenseGroup
import com.lifora.app.model.GroupMember
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.ui.login.SetupPages
import com.lifora.app.ui.login.SetupStep
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.platform.LAB
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lifora and Social Link by hand, with the pretend Social Link: connect, see its people everywhere, match, tick there, end it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1400dp-xhdpi")
class SocialLinkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val drive = FakeDrive()
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = "t"
        override suspend fun forget(token: String) {}
    }
    private var page by mutableStateOf("settings")

    @Before fun on() { com.lifora.app.ui.shell.WhatsNew.shows = false; Together.test = true }
    @After fun off() { Together.on = true; Together.test = LAB; drive.server.shutdown() }

    private fun nodes(t: String) = rule.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes()
    private fun shown(t: String) = nodes(t).isNotEmpty()
    private fun press(t: String) { rule.onAllNodes(hasText(t) and hasClickAction()).onLast().apply { runCatching { performScrollTo() } }.performClick(); rule.waitForIdle() }
    private fun picture(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/social/$name.png")
    private fun wait(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "$what: ${nodes("").map { it.config.toString().take(120) }}" }
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle(); Thread.sleep(5)
        }
    }

    private fun start(state: State): Session.Auth.SignedIn {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val s = Session(ctx, google, OldAccount(ctx, "http://127.0.0.1:9/")) { t, e -> drive.drive(t, e) }
        s.startOnPhone()
        val a = s.auth.value as Session.Auth.SignedIn
        if (page != "first") a.store.update { state.copy(settings = Settings(guideDone = true)) }
        rule.setContent { LiforaTheme { androidx.compose.runtime.key(page) { if (page == "first") SetupPages(a.store, SetupStep.SOCIAL) else AppShell(s, a.user, a.store, startRoute = page) } } }
        return a
    }
    private fun open(p: String) { rule.runOnUiThread { page = p }; rule.waitForIdle() }

    @Test fun `connect, match, tick there, disconnect`() {
        val today = Dates.today()
        val a = start(State(
            tasks = listOf(Task("t", "Buy a gift", dueDate = today)),
            people = listOf(MoneyPerson("m", "arun kumar"), MoneyPerson("n", "Nobody there")),
            groups = listOf(ExpenseGroup("g", "Goa", members = listOf(GroupMember("me", "You"), GroupMember("r", "Ravi")))),
        ))
        press("Social Link")
        assertTrue(shown("Never shared: hidden tasks")); picture("1-off")
        press("Use a pretend Social Link")
        wait("connecting") { shown("The same person?") }
        assertEquals("nobody is tied before a yes", null, a.store.state.value.people[0].person); picture("2-on")
        press("Match 2 people")
        assertEquals(listOf("c_arun", null), a.store.state.value.people.map { it.person }); assertEquals("c_ravi", a.store.state.value.groups[0].members[1].person)
        assertFalse(shown("The same person?"))

        open("home")
        wait("Home") { shown("Call about the trip") }
        assertTrue(shown("Meena Lakshmi's birthday")); assertTrue(shown("Arun Kumar's birthday")); picture("3-home")
        rule.onNode(hasContentDescription("Mark Call about the trip done")).performScrollTo().performClick()
        wait("the tick") { a.store.state.value.togetherAsks.any { it.of == "e_call" } }
        // the answer takes seconds of real time, and on a fast machine the test's clock would run past the end of "Undo" in them
        rule.mainClock.autoAdvance = false
        wait("its answer") { a.store.state.value.togetherAsks.isEmpty() }
        rule.mainClock.autoAdvance = true
        press("Undo"); wait("the opposite") { a.store.state.value.togetherAsks.any { it.what == "untick" } || shown("Call about the trip") }
        press("Arun Kumar's birthday"); assertTrue(shown("turns")); picture("4-birthday")
        press("Add a task")
        wait("the form") { shown("No longer") || rule.onAllNodes(hasContentDescription("Remove Arun Kumar")).fetchSemanticsNodes().isNotEmpty() }; picture("5-task")
        rule.onNode(hasContentDescription("Find a person in Social Link") and hasSetTextAction()).performScrollTo().performTextInput("meenu"); rule.waitForIdle()
        press("Meena Lakshmi")
        press("Save")
        wait("saving") { a.store.state.value.tasks.size == 2 }
        assertEquals(listOf("c_arun", "c_meena"), a.store.state.value.tasks.first { it.id != "t" }.people!!.map { it.id })

        open("calendar"); wait("the calendar") { shown("birthday") || shown("Dinner") || rule.onAllNodes(hasContentDescription("birthday", substring = true)).fetchSemanticsNodes().isNotEmpty() }; picture("6-calendar")

        open("settings"); press("Social Link")
        press("Tick a shared task there")
        wait("the tick there") { a.store.state.value.tasks.first { it.id != "t" }.status == com.lifora.app.model.TaskStatus.DONE }
        press("Disconnect"); picture("7-leave")
        press("Remove its people from my entries")
        press("Disconnect")
        wait("the end") { shown("Use Lifora with Social Link") }
        a.store.state.value.let { s -> assertTrue(s.together.isEmpty()); assertTrue(s.people.all { it.person == null }); assertTrue(s.tasks.all { it.people == null }); assertEquals(2, s.tasks.size) }
    }

    @Test fun `without it Lifora looks as before`() {
        Together.on = false
        start(State(tasks = listOf(Task("t", "Buy a gift", dueDate = Dates.today()))))
        assertFalse(shown("Social Link"))
        open("home"); assertFalse(shown("Social Link"))
    }

    @Test fun `the normal Lifora has no pretend Social Link`() {
        Together.test = false
        start(State()); press("Social Link")
        assertTrue(shown("Use Lifora with Social Link")); assertFalse(shown("pretend")); assertTrue(shown("Never shared: hidden tasks"))
    }

    @Test fun `the sample shows what Social Link brings`() {
        Together.test = false
        val a = start(State()); rule.runOnUiThread { a.store.update { com.lifora.app.domain.Guide.sample(it) } }
        open("home")
        rule.onAllNodes(hasText("From Social Link (sample)")).onFirst().performScrollTo()
        assertTrue(shown("Dinner with friends")); assertTrue(shown("Selvi Prakash's birthday")); picture("10-sample-home")
        press("Dinner with friends"); assertTrue(shown("Besant Nagar")); assertTrue(shown("Sample: this is how")); assertFalse(shown("Open in Social Link")); picture("10-sample-event")
    }

    @Test fun `asked at the first start`() {
        page = "first"; start(State())
        assertTrue(shown("Do you use Social Link too?")); picture("8-first")
        press("I use Social Link"); assertTrue(com.lifora.app.ui.login.Setup.social); com.lifora.app.ui.login.Setup.social = false
    }

    @Test @Config(qualifiers = "w320dp-h1400dp-xhdpi") fun `large words on a small phone`() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        start(State(people = listOf(MoneyPerson("m", "Arun Kumar"))))
        press("Social Link"); picture("9-off-large")
        press("Use a pretend Social Link"); wait("connecting") { shown("The same person?") }; picture("9-on-large")
    }
}
