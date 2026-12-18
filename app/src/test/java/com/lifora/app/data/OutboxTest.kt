package com.lifora.app.data

import com.lifora.app.model.Attachment
import com.lifora.app.model.Renewal
import com.lifora.app.model.State
import com.lifora.app.model.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.CookieJar
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/** Files waiting to upload: the pure rules (outbox.test.ts) and the queue on disk against a fake server. */
@OptIn(ExperimentalCoroutinesApi::class)
class OutboxTest {
    private val server = MockWebServer().apply { start() }
    private val api = Api(server.url("/").toString(), CookieJar.NO_COOKIES)
    private val dir = File.createTempFile("outbox", "").apply { delete(); mkdirs() }
    private var clock = Instant.parse("2026-12-18T10:00:00Z")
    private val outbox = Outbox(dir, api, now = { clock })
    @After fun stop() { server.shutdown(); dir.deleteRecursively() }

    private fun att(id: String, pending: Boolean? = true) = Attachment(id, "$id.pdf", "application/pdf", 3, "x", pending)
    private fun store(state: State) = StateStore(api, File.createTempFile("cache", ".json").apply { delete() },
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined), saveDelayMs = Long.MAX_VALUE / 4).also { it.replace(state) }
    private val uploadedJson = """{"id":"srv1","name":"bill.pdf","type":"application/pdf","size":3,"addedAt":"2026-12-18T10:00:01Z"}"""

    @Test fun `base64 size`() {
        assertEquals(3, OutboxRules.base64Size("YWJj")); assertEquals(2, OutboxRules.base64Size("YWI=")); assertEquals(1, OutboxRules.base64Size("YQ=="))
    }

    @Test fun `applyUploaded swaps the waiting attachment on tasks and renewals, dropAttachment removes it`() {
        val s = State(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(att("w1"), att("keep", null)))),
            renewals = listOf(Renewal(id = "r", title = "R", expires = "2027-01-01", attachments = listOf(att("w2")))))
        val up = OutboxRules.applyUploaded(s, "w1", Attachment("srv", "a.pdf", "application/pdf", 9, "y"))
        assertEquals(listOf("srv", "keep"), up.tasks[0].attachments!!.map { it.id }); assertNull(up.tasks[0].attachments!![0].pending)
        assertEquals("w2", up.renewals[0].attachments!![0].id)
        assertTrue(OutboxRules.hasAttachment(s, "w2")); assertFalse(OutboxRules.hasAttachment(s, "nope"))
        val dropped = OutboxRules.dropAttachment(OutboxRules.dropAttachment(s, "w2"), "w1")
        assertEquals(listOf("keep"), dropped.tasks[0].attachments!!.map { it.id }); assertNull(dropped.renewals[0].attachments)
        assertNull(OutboxRules.dropAttachment(State(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(att("w1"))))), "w1").tasks[0].attachments)
    }

    @Test fun `queue copies the file into the outbox and describes it as waiting`() {
        val a = outbox.queue("u1", "bill.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        assertEquals(true, a.pending); assertEquals(3, a.size); assertEquals("bill.pdf", a.name)
        assertEquals(listOf(a.id), outbox.list("u1").map { it.id }); assertTrue(outbox.list("u2").isEmpty())
        assertEquals(1, outbox.waiting.value)
        assertEquals(3, File(dir, "${a.id}.bin").length())
        outbox.remove(a.id); outbox.refreshCount("u1")
        assertEquals(0, outbox.waiting.value); assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun `drain uploads in order and replaces the waiting attachment`() = runTest(StandardTestDispatcher()) {
        val a = outbox.queue("u1", "bill.pdf", "application/pdf", "abc".toByteArray())
        val st = store(State(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a)))))
        server.enqueue(MockResponse().setBody(uploadedJson))
        val r = outbox.drainTo("u1", st)
        assertEquals(1, r.uploaded); assertEquals(0, r.left)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/attachments", req.path)
        assertEquals("""{"name":"bill.pdf","type":"application/pdf","data":"YWJj"}""", req.body.readUtf8())
        val now = st.state.value.tasks[0].attachments!!
        assertEquals(listOf("srv1"), now.map { it.id }); assertNull(now[0].pending)
        assertTrue(outbox.list("u1").isEmpty()); assertEquals(0, outbox.waiting.value)
    }

    @Test fun `a lost connection stops the drain and keeps the files`() = runTest(StandardTestDispatcher()) {
        val a = outbox.queue("u1", "a.pdf", "application/pdf", byteArrayOf(1)); clock = clock.plusSeconds(1)
        val b = outbox.queue("u1", "b.pdf", "application/pdf", byteArrayOf(2))
        val st = store(State(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a, b)))))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val r = outbox.drainTo("u1", st)
        assertEquals(0, r.uploaded); assertEquals(2, r.left)
        assertEquals(2, outbox.list("u1").size); assertEquals(true, st.state.value.tasks[0].attachments!![0].pending)
    }

    @Test fun `server trouble and sign-out also stop, a 4xx drops that file and goes on`() = runTest(StandardTestDispatcher()) {
        val a = outbox.queue("u1", "a.pdf", "application/pdf", byteArrayOf(1)); clock = clock.plusSeconds(1)
        val b = outbox.queue("u1", "b.pdf", "application/pdf", byteArrayOf(2))
        val st = store(State(tasks = listOf(Task(id = "t", title = "T", attachments = listOf(a, b)))))
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"down"}"""))
        assertEquals(2, outbox.drainTo("u1", st).left)
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Please sign in."}"""))
        assertEquals(2, outbox.drainTo("u1", st).left)

        val dropped = mutableListOf<Pair<String, String>>()
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"That file type is not allowed."}"""))
        server.enqueue(MockResponse().setBody(uploadedJson))
        val r = outbox.drainTo("u1", st, onDropped = { e, why -> dropped += e.name to why })
        assertEquals(1, r.uploaded)
        assertEquals(listOf("a.pdf" to "That file type is not allowed."), dropped)
        assertEquals(listOf("srv1"), st.state.value.tasks[0].attachments!!.map { it.id })
        assertTrue(outbox.list("u1").isEmpty())
    }

    @Test fun `a file no item refers to is removed, unless it is brand new`() = runTest(StandardTestDispatcher()) {
        val a = outbox.queue("u1", "a.pdf", "application/pdf", byteArrayOf(1))
        val st = store(State())
        assertEquals(1, outbox.drainTo("u1", st).left)
        assertEquals(1, outbox.list("u1").size) // the form it was picked in may still be open
        assertEquals(0, server.requestCount)
        clock = clock.plusSeconds(16 * 60)
        outbox.drainTo("u1", st)
        assertTrue(outbox.list("u1").isEmpty()); assertEquals(0, server.requestCount)
    }

    @Test fun `clear forgets one person's files`() {
        outbox.queue("u1", "a", "x/y", byteArrayOf(1)); val keep = outbox.queue("u2", "b", "x/y", byteArrayOf(1))
        outbox.clear("u1")
        assertTrue(outbox.list("u1").isEmpty()); assertEquals(listOf(keep.id), outbox.list("u2").map { it.id })
    }
}
