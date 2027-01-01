package com.lifora.app.shots

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.data.FakeCalendar
import com.lifora.app.data.FakeDrive
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.OldAccount
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.settings.SettingsScreen
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

/** Settings > Google Calendar before it is on, on, with a pile that waits, and while everything goes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GoogleCalendarShots {
    private val drive = FakeDrive()
    private val cal = FakeCalendar()
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = "t"
        override suspend fun forget(token: String) {}
    }
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) }; java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata")) }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; drive.server.shutdown(); cal.server.shutdown() }

    private fun main(f: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.Main).launch { runCatching { f() } }
        val end = System.currentTimeMillis() + 20_000
        while (!job.isCompleted && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }
    }

    /** The sample as if it were the person's own. */
    private fun data(tasks: Int = 99) = Sample.sampleState().let { s -> s.copy(tasks = s.tasks.map { it.copy(sample = null) }.take(tasks)) }

    private fun shoot(name: String, state: State, page: String = "google-calendar", f: suspend (Session) -> Unit = {}) {
        Harness.online()
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val s = Session(ctx, google, OldAccount(ctx, "http://127.0.0.1:9/"), { t, e -> cal.api(t, e) }) { t, e -> drive.drive(t, e) }
        main { s.connect("t") }
        val a = s.auth.value as Session.Auth.SignedIn
        a.store.update { state }
        main { s.sync(); f(s) }
        for (d in Device.entries) Harness.shoot(d, name) {
            val app = remember { AppController(s, a.user, a.store, NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
            CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { Surface(Modifier.fillMaxSize(), color = Lc.bg) { if (page == "tasks") com.lifora.app.ui.tasks.TasksScreen(null) else SettingsScreen(page) } }
        }
    }

    @Test fun off() = shoot("google_calendar_off", data())
    @Test fun sample() = shoot("google_calendar_sample", Sample.sampleState())
    @Test fun on() = shoot("google_calendar_on", data()) { it.rings.here = true; it.calendar!!.turnOn(true, true, "Asia/Kolkata") }
    /** What Lifora reminds of, with Google Calendar doing its part. */
    @Test fun notifications() = shoot("google_calendar_notifications", data(), "notifications") { it.rings.here = true; it.calendar!!.turnOn(true, true, "Asia/Kolkata") }
    @Test fun waiting() = shoot("google_calendar_waiting", data(3)) { s ->
        s.calendar!!.turnOn(true, false, "Europe/London")
        (s.auth.value as Session.Auth.SignedIn).store.update { st -> st.copy(tasks = data().tasks.let { t -> t + t.map { it.copy(id = it.id + "b") } + t.map { it.copy(id = it.id + "c") } }) }
        s.sync()
    }
    @Test fun removing() = shoot("google_calendar_removing", data(3)) { s -> s.calendar!!.turnOn(true, false, "Asia/Kolkata"); cal.offline = true; s.calendar!!.remove() }
    /** Two events of somebody else, one of which can only stay in Google. */
    @Test fun offers() = shoot("google_calendar_offers", data(3), "tasks") { s ->
        s.calendar!!.turnOn(true, false, "Asia/Kolkata")
        fun put(id: String, title: String, more: String = "") { cal.calendars.values.single().events[id] = com.lifora.app.core.LiforaJson.parseToJsonElement(
            """{"id":"$id","summary":"$title","status":"confirmed","start":{"dateTime":"2026-12-19T17:00:00+05:30"},"end":{"dateTime":"2026-12-19T18:00:00+05:30"}$more}""") as kotlinx.serialization.json.JsonObject }
        put("d1", "Call Ravi about the slab"); put("d2", "Book the train tickets"); put("d3", "Site meeting", ""","recurrence":["RRULE:FREQ=WEEKLY;COUNT=4"]""")
        s.calendar!!.retry()
    }
}
