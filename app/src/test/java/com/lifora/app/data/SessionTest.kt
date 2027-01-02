package com.lifora.app.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.Attachment
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** A whole phone: starting without Google, connecting, signing out, attached files, and the update from the old account-based app. */
@RunWith(RobolectricTestRunner::class)
class SessionTest {
    private val drive = FakeDrive()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = ctx.getSharedPreferences("lifora.session", 0)
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = "t"
        override suspend fun forget(token: String) {}
    }

    /** the old Lifora server */
    private var oldDoc: String? = null
    private val oldFiles = mutableMapOf<String, String>()
    @Volatile private var oldDown = false
    private val oldCalls = mutableListOf<String>()
    private val old = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(oldCalls) { oldCalls += "${request.method} ${request.path} ${request.getHeader("Cookie")}" }
                if (oldDown) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                val id = request.requestUrl!!.queryParameter("id")
                return when {
                    request.path == "/api/state" -> oldDoc?.let { MockResponse().setBody("""{"data":$it,"rev":9}""") } ?: MockResponse().setResponseCode(401)
                    id in oldFiles -> MockResponse().setBody(oldFiles[id]!!)
                    else -> MockResponse().setResponseCode(404).setBody("{}")
                }
            }
        }
        start()
    }
    @After fun stop() { drive.server.shutdown(); old.shutdown() }

    private var before: Session? = null
    /** A start of the app. The one before has been left by then, and leaving waits for the file. */
    private fun session(): Session { before?.finishWriting(); return Session(ctx, google, OldAccount(ctx, old.url("/").toString())) { t, e -> drive.drive(t, e) }.also { before = it } }
    private fun Session.store() = (auth.value as Session.Auth.SignedIn).store
    private fun Session.user() = (auth.value as Session.Auth.SignedIn).user
    private fun Session.titles() = store().state.value.tasks.map { it.title }

    /** Runs [f] like the app does, on the main thread, and waits for it. */
    private fun <T> run(f: suspend () -> T): T {
        var r: Result<T>? = null
        CoroutineScope(Dispatchers.Main).launch { r = runCatching { f() } }
        val end = System.currentTimeMillis() + 20_000
        while (r == null && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }
        return r!!.getOrThrow()
    }

    @Test fun `start without Google, connect later, sign out, sign in again`() {
        val s = session()
        assertEquals(Session.Auth.SignedOut, s.auth.value)
        s.startOnPhone()
        s.store().update { it.copy(tasks = listOf(Task(id = "t", title = "Mine"))) }
        assertEquals("", s.user().email); assertFalse(run { s.signOut() }) // would lose everything
        val id = s.user().id
        run { s.connect("t") }
        assertEquals("asha@gmail.com", s.user().email); assertEquals("Asha Menon", s.user().name); assertEquals("the timer and other settings of this phone stay", id, s.user().id)
        // the same phone after a restart
        val again = session(); assertEquals("asha@gmail.com", again.user().email); assertEquals(listOf("Mine"), again.titles())
        assertTrue(run { again.signOut() })
        assertEquals(Session.Auth.SignedOut, session().auth.value)
        assertTrue(File(ctx.filesDir, "data").listFiles().orEmpty().isEmpty())
        val back = session(); run { back.connect("t") }
        assertEquals(listOf("Mine"), back.titles())
    }

    private fun sim(country: String) = org.robolectric.Shadows.shadowOf(ctx.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager).setSimCountryIso(country)
    private fun Session.currency() = store().state.value.settings.currency

    @Test fun `starts with the currency of the country, also after erasing`() {
        sim("ae")
        val s = session(); s.startOnPhone(); assertEquals("AED", s.currency())
        s.store().update { it.copy(settings = it.settings.copy(currency = "EUR")) }
        assertEquals("what the person chose stays", "EUR", session().currency())
        s.erase(); assertEquals("AED", s.currency())
    }

    @Test fun `an empty Google Drive gets the currency of the country, and a second phone takes it over`() {
        sim("in")
        val a = session(); run { a.connect("t") }; assertEquals("INR", a.currency())
        a.store().update { it.copy(settings = it.settings.copy(currency = "GBP")) }
        assertTrue(run { a.signOut() })
        sim("jp")
        val b = session(); run { b.connect("t") }; assertEquals("GBP", b.currency())
        assertTrue(run { b.signOut() })
        // started without Google first: the data in Drive still wins
        val c = session(); c.startOnPhone(); assertEquals("JPY", c.currency())
        run { c.connect("t") }; assertEquals("GBP", c.currency())
    }

    @Test fun `another Google account is refused while signed in`() {
        val s = session(); run { s.connect("t") }
        drive.email = "other@gmail.com"
        val e = runCatching { run { s.connect("t") } }.exceptionOrNull() as ApiError
        assertTrue(e.message!!.contains("asha@gmail.com")); assertEquals("asha@gmail.com", s.user().email)
    }

    @Test fun `a sign-in that fails leaves nothing behind`() {
        val s = session(); drive.refuse = 500 to "{}"
        assertTrue(runCatching { run { s.connect("t") } }.isFailure)
        assertEquals(Session.Auth.SignedOut, s.auth.value); assertEquals(Session.Auth.SignedOut, session().auth.value)
    }

    @Test fun `an attached file goes to Drive, opens on another phone, and is deleted there`() {
        val s = session(); s.startOnPhone()
        val a = s.attach("bill.pdf", "application/pdf", "abc".toByteArray())
        run { s.connect("t") }
        assertTrue("not used by anything yet", drive.ofKind("file").isEmpty())
        s.store().update { it.copy(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a)))) }
        assertEquals(setOf(a.id), s.files.waiting.value)
        assertTrue(run { s.sync() }); assertTrue(s.files.waiting.value.isEmpty())
        assertEquals(1, drive.ofKind("file").size)
        run { s.sync() }; assertEquals(1, drive.ofKind("file").size)

        val other = DriveFiles(File(ctx.cacheDir, "other"))
        assertArrayEquals("abc".toByteArray(), run { other.open(a, drive.drive()) }.readBytes())
        assertTrue(other.waiting.value.isEmpty())
        val n = drive.calls.size; run { other.open(a, drive.drive()) }; assertEquals("kept on the phone", n, drive.calls.size)

        s.files.remove(a.id); s.store().update { it.copy(tasks = emptyList()) }; run { s.sync() }
        assertTrue(drive.ofKind("file").isEmpty())
        assertEquals(404, (runCatching { run { s.files.open(a, s.drive) } }.exceptionOrNull() as ApiError).status)
    }

    @Test fun `a file that could not be sent goes later`() {
        val s = session(); run { s.connect("t") }
        val a = s.attach("p.jpg", "image/jpeg", byteArrayOf(1, 2))
        s.store().update { it.copy(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a)))) }
        drive.offline = true; assertFalse(run { s.sync() }); assertFalse("still waiting, so signing out asks first", run { s.signOut() })
        drive.offline = false; assertTrue(run { s.sync() }); assertEquals(1, drive.ofKind("file").size)
    }

    @Test fun `a file whose content is gone does not block signing out`() {
        val s = session(); run { s.connect("t") }
        val a = s.attach("p.jpg", "image/jpeg", byteArrayOf(1, 2))
        s.store().update { it.copy(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a)))) }
        assertTrue(File(ctx.filesDir, "attachments/${a.id}.bin").delete())
        assertTrue(run { s.sync() }); assertTrue(s.files.waiting.value.isEmpty()); assertTrue(run { s.signOut() })
    }

    // ---- the update from 2.7 ----

    private fun at(id: String, pending: Boolean? = null) = Attachment(id, "$id.pdf", "application/pdf", 3, "2026-12-01", pending)
    private val oldState = State(tasks = listOf(Task(id = "t", title = "From the account", attachments = listOf(at("f1"), at("w1", true)))))

    /** What 2.7.1 left on the phone, in its own format. */
    private fun oldPhone(state: State = oldState) {
        prefs.edit().putString("user", LiforaJson.encodeToString(User.serializer(), User("u1", "asha@example.com", "Asha"))).commit()
        val j = state.toJson()
        File(ctx.filesDir, "data").apply { mkdirs() }.resolve("cache-u1.json").writeText("""{"local":$j,"base":$j,"rev":7,"dirty":false,"pending":0,"lastSynced":"2026-12-22T10:00:00Z"}""")
        ctx.getSharedPreferences("lifora.cookies", 0).edit().putStringSet("all", setOf("${old.hostName}\tremember_session=abc; path=/; httponly")).commit()
        File(ctx.filesDir, "outbox").apply { mkdirs() }.let { it.resolve("w1.json").writeText("{}"); it.resolve("w1.bin").writeText("www") }
    }

    @Test fun `the update opens with the data on the phone, without a connection`() {
        oldPhone(); oldDown = true
        val s = session()
        assertEquals(listOf("From the account"), s.titles()); assertEquals("Asha", s.user().name); assertEquals("", s.user().email); assertEquals("u1", s.user().id)
        assertTrue(s.justMoved); assertEquals(SyncStatus.PHONE, s.store().status.value)
        assertTrue(s.files.has("w1")); assertNull(s.store().state.value.tasks[0].attachments!![1].pending)
        // edits made before the first connection survive a restart and the late fetch
        s.store().update { it.copy(tasks = it.tasks + Task(id = "n", title = "Added offline")) }
        run { s.sync() }
        val again = session(); assertEquals(listOf("From the account", "Added offline"), again.titles())
        oldDown = false; oldFiles["f1"] = "fff"
        oldDoc = oldState.copy(tasks = oldState.tasks + Task(id = "w", title = "Added on the web")).toJson().toString()
        run { again.sync() }
        assertEquals(setOf("From the account", "Added on the web", "Added offline"), again.titles().toSet())
        assertEquals("fff", run { again.files.open(at("f1"), null) }.readText())
    }

    @Test fun `what the old account had newer still comes in when Drive was connected first`() {
        oldPhone(); oldDown = true
        val s = session(); s.store().update { it.copy(tasks = it.tasks + Task(id = "gone", title = "Deleted later") + Task(id = "n", title = "New here")) }
        run { s.connect("t") }
        s.store().update { it.copy(tasks = it.tasks.filter { t -> t.id != "gone" }) }
        val again = session()
        oldDown = false; oldDoc = oldState.copy(tasks = oldState.tasks + Task(id = "w", title = "Added on the web")).toJson().toString()
        run { again.sync() }; run { again.sync() }
        assertEquals(setOf("From the account", "Added on the web", "New here"), again.titles().toSet())
        assertEquals(again.titles().toSet(), drive.newest().toState().tasks.map { it.title }.toSet())
    }

    @Test fun `the old account is only read, once, and then forgotten`() {
        oldPhone(); oldDoc = oldState.toJson().toString(); oldFiles["f1"] = "fff"
        val s = session()
        run { s.sync() }; run { s.sync() }
        assertEquals(listOf("GET /api/state remember_session=abc", "GET /api/attachments?id=f1 remember_session=abc"), oldCalls)
        assertTrue(ctx.getSharedPreferences("lifora.cookies", 0).all.isEmpty())
        assertFalse(File(ctx.filesDir, "data/cache-u1.json").exists()); assertFalse(File(ctx.filesDir, "outbox").exists())
        run { session().sync() }; assertEquals(2, oldCalls.size)
        // everything goes to Drive
        run { s.connect("t") }
        assertEquals(setOf("f1", "w1"), drive.ofKind("file").map { it.props["a"] }.toSet())
    }

    @Test fun `signed out in the old account keeps the phone's data`() {
        oldPhone(); oldDoc = null
        val s = session(); run { s.sync() }
        assertEquals(listOf("From the account"), s.titles()); assertFalse(prefs.contains("moving"))
    }

    @Test fun `without a copy on the phone the account's data comes in whole`() {
        oldPhone(); File(ctx.filesDir, "data/cache-u1.json").delete()
        oldDoc = oldState.copy(settings = oldState.settings.copy(currency = "USD")).toJson().toString()
        val s = session(); run { s.sync() }
        assertEquals(listOf("From the account"), s.titles()); assertEquals("USD", s.store().state.value.settings.currency)
    }

    @Test fun `erase does not let the old account bring anything back`() {
        oldPhone(); oldDown = true
        val s = session(); s.erase()
        oldDown = false; oldDoc = oldState.toJson().toString(); run { s.sync() }
        assertTrue(s.titles().isEmpty()); assertFalse(s.files.has("w1"))
    }

    @Test fun `Google's error numbers in plain words`() {
        assertEquals(0, PlayGoogleAccess.explain(7, null).status)
        assertEquals(PlayGoogleAccess.CANCELLED, PlayGoogleAccess.explain(16, null).status)
        assertEquals(PlayGoogleAccess.NOT_SET_UP, PlayGoogleAccess.explain(10, null).status)
        assertEquals(PlayGoogleAccess.NOT_SET_UP, PlayGoogleAccess.explain(8, "[28444] Developer console is not set up correctly.").status)
        assertEquals(ApiError.SIGN_IN, PlayGoogleAccess.explain(4, null).status)
        // a version for trying out shows everything
        fun all(code: Int, said: String?) = com.google.android.gms.common.api.ApiException(com.google.android.gms.common.api.Status(code, said)).let { PlayGoogleAccess.withDetails(PlayGoogleAccess.explain(code, it.message), it, "com.lifora.app.lab", "1C:31") }
        val e = all(8, "[28405] Not allowed")
        for (w in listOf("[28405] Not allowed", "Code: 8", "com.lifora.app.lab", "1C:31")) assertTrue(w, w in e.message!!)
        assertEquals("a refused account is not a closed page", 500, all(16, "[16] Account reauth failed.").status)
        assertEquals(PlayGoogleAccess.CANCELLED, all(12501, null).status)
    }
}
