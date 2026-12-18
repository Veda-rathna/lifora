package com.lifora.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.CookieJar
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Google Calendar calls against a fake server: paths, bodies and how answers and errors are read. */
@OptIn(ExperimentalCoroutinesApi::class)
class GoogleApiTest {
    private val server = MockWebServer().apply { start() }
    private val api = Api(server.url("/").toString(), CookieJar.NO_COOKIES)
    @After fun stop() = server.shutdown()

    private fun reply(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    @Test fun `status is read with every field`() = runTest {
        reply("""{"configured":true,"connected":true,"email":"a@b.c","lastSync":"2026-12-18T10:00:00.000Z","lastError":null,"mode":"review","needsReconnect":true,"calendar":"Lifora","hasCalendar":true,"last":{"id":7,"at":"2026-12-18T09:00:00Z","summary":{"pulled":1,"pushed":2,"removed":3},"undone":false}}""")
        val s = api.googleStatusTyped()
        val r = server.takeRequest()
        assertEquals("GET", r.method); assertEquals("/api/google/status", r.path)
        assertTrue(s.connected); assertEquals("review", s.effectiveMode); assertEquals(true, s.needsReconnect)
        assertEquals(2, s.last!!.summary.pushed); assertFalse(s.syncing)
    }

    @Test fun `a connected account with no mode is syncing and an id given as text is fine`() = runTest {
        reply("""{"configured":true,"connected":true,"email":"","last":{"id":"12","at":"x","summary":{"pulled":0,"pushed":0,"removed":0},"undone":true}}""")
        val s = api.googleStatusTyped()
        assertTrue(s.syncing); assertTrue(s.last!!.undone)
    }

    @Test fun `sync start undo remove pause disconnect use the web paths and bodies`() = runTest {
        reply("""{"pulled":1,"pushed":2,"removed":0,"changed":true}""")
        val run = api.googleSyncTyped()
        assertEquals(1, run.pulled); assertTrue(run.changed); assertNull(run.paused)
        server.takeRequest().let { assertEquals("POST", it.method); assertEquals("/api/google/sync", it.path); assertEquals("{}", it.body.readUtf8()) }

        reply("""{"pulled":0,"pushed":4,"removed":0,"changed":false,"paused":"More than 20 new events. Check them first."}""")
        assertEquals("More than 20 new events. Check them first.", api.googleStartTyped(4).paused)
        server.takeRequest().let { assertEquals("/api/google/start", it.path); assertEquals("""{"allow":4}""", it.body.readUtf8()) }

        reply("""{"google":3,"local":2}""")
        assertEquals(2, api.googleUndoTyped().local)
        assertEquals("/api/google/undo", server.takeRequest().path)

        reply("""{"removed":5,"tasks":2}""")
        assertEquals(2, api.googleRemoveTyped(true).tasks)
        server.takeRequest().let { assertEquals("/api/google/remove", it.path); assertEquals("""{"tasks":true}""", it.body.readUtf8()) }

        reply("""{"ok":true}"""); api.googlePause()
        assertEquals("/api/google/pause", server.takeRequest().path)
        reply("""{"ok":true}"""); api.googleDisconnect()
        assertEquals("/api/google/disconnect", server.takeRequest().path)
    }

    @Test fun `preview is read`() = runTest {
        reply("""{"toGoogle":{"create":3,"update":1,"remove":0,"move":2,"titles":["a","b"]},"fromGoogle":{"add":4,"update":0,"titles":["c"]},"calendar":"Lifora","needsReconnect":false}""")
        val p = api.googlePreviewTyped()
        assertEquals("/api/google/preview", server.takeRequest().path)
        assertEquals(3, p.toGoogle.create); assertEquals(2, p.toGoogle.move); assertEquals(listOf("c"), p.fromGoogle.titles)
    }

    @Test fun `browser hand-off calls`() = runTest {
        reply("""{"ticket":"T1.sig"}""")
        assertEquals("T1.sig", api.googleConnectTicket())
        assertEquals("/api/google/connect-link", server.takeRequest().path)
        assertEquals(server.url("/api/google/connect?app=1&ticket=T1.sig").toString(), GoogleAuth.connectUrl(api, "T1.sig"))

        reply("""{"user":{"id":"u1","email":"a@b.c","name":"Asha"}}""")
        assertEquals("u1", api.googleSignInExchange("CODE", "VERIFIER").id)
        server.takeRequest().let { assertEquals("/api/auth/google/exchange", it.path); assertEquals("""{"code":"CODE","verifier":"VERIFIER"}""", it.body.readUtf8()) }
    }

    @Test fun `server errors keep their message and status`() = runTest {
        reply("""{"error":"Google Calendar is not connected."}""", 404)
        val e = runCatching { api.googleStartTyped(0) }.exceptionOrNull() as ApiError
        assertEquals(404, e.status); assertEquals("Google Calendar is not connected.", e.message)
    }

    private fun controller(scope: TestScope, online: Boolean = true, onRefresh: () -> Unit = {}) =
        GoogleController(api, scope, isOnline = { online }, refreshData = onRefresh, now = { "NOW" })
    private val connectedStatus = """{"configured":true,"connected":true,"email":"a@b.c","mode":"on","lastError":"old"}"""

    @Test fun `auto sync marks the time, clears the error and refreshes data when something changed`() = runTest(StandardTestDispatcher()) {
        var refreshed = 0
        val c = controller(this, onRefresh = { refreshed++ })
        reply(connectedStatus); c.reload(); server.takeRequest()
        reply("""{"pulled":1,"pushed":0,"removed":0,"changed":true}""")
        c.syncOnce()
        assertEquals(1, refreshed); assertEquals("NOW", c.status.value!!.lastSync); assertNull(c.status.value!!.lastError)
    }

    @Test fun `auto sync that the server paused reloads the real status`() = runTest(StandardTestDispatcher()) {
        val c = controller(this)
        reply(connectedStatus); c.reload()
        reply("""{"pulled":0,"pushed":0,"removed":0,"changed":false,"paused":"Paused."}""")
        reply("""{"configured":true,"connected":true,"email":"a@b.c","mode":"paused"}""")
        c.syncOnce()
        assertEquals("paused", c.status.value!!.mode)
    }

    @Test fun `423 reloads the status, other errors are kept as the last error, offline ones are ignored`() = runTest(StandardTestDispatcher()) {
        val c = controller(this)
        reply(connectedStatus); c.reload()
        reply("""{"error":"paused"}""", 423)
        reply("""{"configured":true,"connected":true,"email":"a@b.c","mode":"review"}""")
        c.syncOnce()
        assertEquals("review", c.status.value!!.mode)

        reply("""{"error":"Google Calendar error 500"}""", 502)
        c.syncOnce()
        assertEquals("Google Calendar error 500", c.status.value!!.lastError)

        val before = server.requestCount
        controller(this, online = false).syncOnce()
        assertEquals(before, server.requestCount) // offline: not even tried
    }

    @Test fun `a failed status call keeps what was known`() = runTest(StandardTestDispatcher()) {
        val c = controller(this)
        reply(connectedStatus); c.reload()
        reply("{}", 500); c.reload()
        assertTrue(c.status.value!!.connected)
    }
}
