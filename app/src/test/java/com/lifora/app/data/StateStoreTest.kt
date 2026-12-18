package com.lifora.app.data

import com.lifora.app.model.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.CookieJar
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Sync against a fake server: first load, saving, and a clash with another device. */
@OptIn(ExperimentalCoroutinesApi::class)
class StateStoreTest {
    private val server = MockWebServer()
    private var doc = """{"version":1,"tasks":[{"id":"a","title":"From web","priority":"medium","status":"active","reminders":[],"history":[],"createdAt":"x","webOnly":true}],"assets":[]}"""
    private var rev = 5
    private val puts = mutableListOf<String>()

    /** a Wi-Fi sign-in page answers every request with 200 and HTML */
    @Volatile private var portal = false
    /** when set, the first PUT waits here (a slow network) after counting down [putArrived] */
    @Volatile private var holdPut: java.util.concurrent.CountDownLatch? = null
    private val putArrived = java.util.concurrent.CountDownLatch(1)

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = if (portal) MockResponse().setBody("<html><body>Sign in to the Wi-Fi</body></html>") else when (request.method + " " + request.path) {
                "GET /api/state" -> MockResponse().setBody("""{"data":$doc,"rev":$rev}""")
                "PUT /api/state" -> {
                    val body = request.body.readUtf8(); puts += body
                    holdPut?.let { holdPut = null; putArrived.countDown(); it.await(10, java.util.concurrent.TimeUnit.SECONDS) }
                    val base = Regex("\"baseRev\":(\\d+)").find(body)!!.groupValues[1].toInt()
                    if (base != rev) MockResponse().setResponseCode(409).setBody("""{"error":"Changed on another device","data":$doc,"rev":$rev}""")
                    else { rev += 1; doc = Regex("\"data\":(\\{.*\\}),\"baseRev\"").find(body)!!.groupValues[1]; MockResponse().setBody("""{"rev":$rev}""") }
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }
    @After fun stop() = server.shutdown()

    private fun store(scope: TestScope, cache: File = File.createTempFile("cache", ".json").apply { delete() }) =
        StateStore(Api(server.url("/").toString(), CookieJar.NO_COOKIES), cache, scope, saveDelayMs = 10)

    @Test fun `loads, saves edits, and keeps web-only fields`() = runTest(StandardTestDispatcher()) {
        val s = store(this)
        s.load()
        assertEquals("From web", s.state.value.tasks[0].title)
        s.update { it.copy(tasks = it.tasks + Task(id = "b", title = "From phone")) }
        s.flush()
        assertEquals(SyncStatus.SAVED, s.status.value)
        assertEquals(6, rev)
        assertTrue(doc.contains("\"webOnly\":true"))
        assertTrue(doc.contains("From phone"))
    }

    @Test fun `a clash with another device merges both`() = runTest(StandardTestDispatcher()) {
        val s = store(this)
        s.load()
        // the web app saves meanwhile
        doc = doc.replace("\"tasks\":[", "\"tasks\":[{\"id\":\"w\",\"title\":\"Added on web\",\"priority\":\"low\",\"status\":\"active\",\"reminders\":[],\"history\":[],\"createdAt\":\"x\"},"); rev = 9
        s.update { it.copy(tasks = it.tasks + Task(id = "b", title = "From phone")) }
        s.flush()
        val titles = s.state.value.tasks.map { it.title }.toSet()
        assertEquals(setOf("Added on web", "From web", "From phone"), titles)
        assertEquals(10, rev)
    }

    @Test fun `an edit while a save is on its way does not cancel it, so a quick delete is not undone`() = runTest(StandardTestDispatcher()) {
        val s = store(this)
        s.load()
        val release = java.util.concurrent.CountDownLatch(1)
        holdPut = release
        s.update { it.copy(tasks = it.tasks + Task(id = "b", title = "From phone")) }
        advanceTimeBy(50); runCurrent() // the save of the new task starts and waits for the server
        assertTrue(putArrived.await(10, java.util.concurrent.TimeUnit.SECONDS))
        s.update { st -> st.copy(tasks = st.tasks.filter { it.id != "b" }) } // deleted again right away
        release.countDown()
        s.flush()
        advanceUntilIdle()
        assertEquals(SyncStatus.SAVED, s.status.value)
        assertTrue(doc, !doc.contains("From phone"))
        assertEquals(listOf("a"), s.state.value.tasks.map { it.id })
        assertTrue("no clash with itself", puts.size == 2)
    }

    @Test fun `a Wi-Fi sign-in page is not taken for a new, empty account`() = runTest(StandardTestDispatcher()) {
        val cache = File.createTempFile("cache", ".json").apply { delete() }
        val s = store(this, cache)
        s.load()
        portal = true
        s.load()
        advanceUntilIdle()
        assertEquals(SyncStatus.OFFLINE, s.status.value)
        assertEquals(0, puts.size)
        assertEquals(0, s.pending.value)
        // the copy on the phone still knows the server's revision
        portal = false
        s.update { it.copy(tasks = it.tasks + Task(id = "b", title = "From phone")) }
        s.flush()
        assertEquals(1, puts.size)
        assertEquals(6, rev)
    }

    @Test fun `data this version cannot read is never overwritten by an edit`() = runTest(StandardTestDispatcher()) {
        // JSON.stringify(NaN) is null: a number the app needs is missing
        doc = doc.replace("\"assets\":[]", "\"assets\":[],\"netWorthSnaps\":[{\"id\":\"n1\",\"date\":\"2026-01-01\",\"total\":null,\"assets\":1,\"liabilities\":0}]")
        val before = doc
        val s = store(this)
        s.load()
        assertEquals(SyncStatus.ERROR, s.status.value)
        s.update { it.copy(settings = it.settings.copy(timezone = "Asia/Kolkata")) } // what the app does by itself at start
        s.flush()
        advanceUntilIdle()
        assertEquals(0, puts.size)
        assertEquals(before, doc)
    }

    @Test fun `restoring a backup keeps the file's unknown fields and drops the old ones`() = runTest(StandardTestDispatcher()) {
        val s = store(this)
        s.load()
        val file = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"version":1,"tasks":[{"id":"a","title":"From file","priority":"low","status":"active","reminders":[],"history":[],"createdAt":"x","fileOnly":1}],"assets":[],"subscriptions":[],"newTopLevel":[1]}""",
        ) as kotlinx.serialization.json.JsonObject
        s.replaceRaw(file)
        s.flush()
        assertEquals("From file", s.state.value.tasks[0].title)
        assertTrue(doc.contains("\"fileOnly\":1"))
        assertTrue(doc.contains("\"newTopLevel\":[1]"))
        assertTrue(!doc.contains("webOnly"))
    }
}
