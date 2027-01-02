package com.lifora.app.ui

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.ApiError
import com.lifora.app.data.FakeCalendar
import com.lifora.app.data.FakeDrive
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.OldAccount
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.model.Settings
import com.lifora.app.model.Task
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings > Google Calendar by hand: from a phone without Google to events in the calendar, and all of them out again. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class GoogleCalendarTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val drive = FakeDrive()
    private val cal = FakeCalendar()
    private var asked = false
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean): GoogleAccess.Step { asked = calendar; return GoogleAccess.Step.Token("t") }
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = if (asked) "t" else throw ApiError.signIn()
        override suspend fun forget(token: String) {}
    }
    @After fun stop() { drive.server.shutdown(); cal.server.shutdown() }

    private fun shown(t: String) = rule.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun press(t: String) { rule.onNode(hasText(t) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle() }

    /** Answers from the network come back on the main thread, which only runs here when told to. */
    private fun wait(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "$what: ${cal.titles()} ${cal.calls} ${rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { it.config.toString().take(90) }}" }
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle(); Thread.sleep(5)
        }
    }

    /** The run is over and everything is saved: until then the page is drawn again and again, and what is about to be pressed can be replaced under the finger. */
    private fun quiet(s: Session) = (s.auth.value as Session.Auth.SignedIn).store.let { it.pending.value == 0 && it.status.value == com.lifora.app.data.SyncStatus.SAVED } && s.calendar?.status?.value?.step == com.lifora.app.data.CalendarSync.Step.IDLE

    @Test fun `add, see it there, remove everything`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val s = Session(ctx, google, OldAccount(ctx, "http://127.0.0.1:9/"), { t, e -> cal.api(t, e) }) { t, e -> drive.drive(t, e) }
        s.startOnPhone()
        val a = s.auth.value as Session.Auth.SignedIn
        a.store.update { st -> st.copy(tasks = List(3) { Task("t$it", "Task $it", dueDate = Dates.today()) }, settings = Settings(guideDone = true)) }
        rule.setContent { LiforaTheme { AppShell(s, a.user, a.store, startRoute = "settings") } }
        press("Google Calendar")
        assertTrue(shown("This also connects Google Drive")); assertTrue(shown("Task 1")); assertTrue(cal.calls.isEmpty())
        press("Add 3 events")
        wait("adding") { cal.titles().size == 3 && shown("3 events there") && quiet(s) }
        press("Remove everything from Google Calendar")
        assertTrue(shown("your other calendars are not touched")); assertEquals("only asked so far", 3, cal.titles().size)
        rule.onNode(hasText("Remove everything") and hasClickAction()).performClick()
        wait("removing") { cal.calendars.isEmpty() && shown("Show Lifora in Google Calendar") }
        assertEquals(3, a.store.state.value.tasks.size)
    }

    @Test fun `an event of somebody else is offered in Tasks and added by hand`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val s = Session(ctx, google, OldAccount(ctx, "http://127.0.0.1:9/"), { t, e -> cal.api(t, e) }) { t, e -> drive.drive(t, e) }
        s.startOnPhone()
        val a = s.auth.value as Session.Auth.SignedIn
        a.store.update { st -> st.copy(tasks = listOf(Task("t", "Task", dueDate = Dates.today())), settings = Settings(guideDone = true)) }
        rule.setContent { LiforaTheme { AppShell(s, a.user, a.store, startRoute = "settings") } }
        press("Google Calendar"); press("Add 1 event")
        wait("adding") { cal.titles().size == 1 && shown("1 event there") && quiet(s) }
        val day = Dates.addDays(Dates.today(), 1)
        cal.calendars.values.single().events["duet1"] = com.lifora.app.core.LiforaJson.parseToJsonElement(
            """{"id":"duet1","summary":"Call Ravi","status":"confirmed","start":{"date":"$day"},"end":{"date":"${Dates.addDays(day, 1)}"}}""") as kotlinx.serialization.json.JsonObject
        kotlinx.coroutines.MainScope().launch { s.calendar!!.retry() }
        wait("offering") { shown("1 new event to look at") && quiet(s) }
        press("1 new event to look at")
        wait("the page") { shown("From Google Calendar") && shown("Call Ravi") }
        assertEquals(1, a.store.state.value.tasks.size)
        press("Add task")
        wait("taking over") { a.store.state.value.tasks.any { it.title == "Call Ravi" && it.dueDate == day } && "duet1" !in cal.calendars.values.single().events && cal.titles().size == 2 }
    }
}
