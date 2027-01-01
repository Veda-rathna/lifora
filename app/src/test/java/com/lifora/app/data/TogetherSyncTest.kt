package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Together
import com.lifora.app.model.PersonRef
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.platform.LAB
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

/** The shared folder with two devices of the same person, a pretend Google Drive and a pretend Social Link. */
class TogetherSyncTest {
    private val hidden = FakeDrive()
    private val shared = Shared()
    @Before fun on() { Together.test = true }
    @After fun off() { Together.on = true; Together.test = LAB; hidden.server.shutdown() }

    /** The visible folder in Drive. */
    private class Shared : SharedFiles {
        val files = HashMap<String, ByteArray>()
        var offline = false
        var writes = 0
        var trashed = false
        var lost = ""
        var own = true
        var onWrite: () -> Unit = {}
        private fun there(id: String): ByteArray { if (offline) throw ApiError.offline(); return files[id] ?: throw ApiError(404, "gone") }
        override suspend fun make(mine: ByteArray, theirs: ByteArray): SharedFiles.Made { if (offline) throw ApiError.offline(); files["f1"] = mine; files["f2"] = theirs; return SharedFiles.Made("f1", "f2") }
        override suspend fun look(id: String) = there(id).let { SharedFiles.Look(it.size.toLong(), it.contentHashCode().toString(), trashed || id == lost, own) }
        override suspend fun read(id: String) = there(id)
        override suspend fun write(id: String, bytes: ByteArray): String { there(id); files[id] = bytes; if (id == "f1") writes++; onWrite(); return bytes.contentHashCode().toString() }
        fun json(id: String): JsonObject = LiforaJson.parseToJsonElement(files[id]!!.decodeToString()).jsonObject
    }

    private inner class Phone(name: String) {
        val dir = Files.createTempDirectory("lifora").toFile()
        val store = StateStore(dir.resolve("data.json"), CoroutineScope(Dispatchers.Unconfined), null, saveDelayMs = 3_600_000).apply { startEmpty() }
        init { runBlocking { store.connect(DriveCopy(hidden.drive(), name)) } }
        var sync = TogetherSync(store, dir.resolve("together")) { shared }
        fun restart() { sync = TogetherSync(store, dir.resolve("together")) { shared } }
        /** as Session.sync */
        fun step() = runBlocking { store.load(); store.flush(); sync.run() }
        fun edit(f: (State) -> State) = store.update(f)
        val state get() = store.state.value
    }
    private val social = PretendSocialLink(shared, "f1", "f2")
    private fun say(id: String, k: String) = (shared.json(id)[k] as? JsonPrimitive)?.contentOrNull
    private fun count(id: String, k: String) = (shared.json(id)[k] as? JsonArray)?.size
    private val water = Task("t", "Water the plants", people = listOf(PersonRef("c_ravi", "Ravi")), dueDate = "2027-01-01", recurrence = Recurrence(every = 1, unit = "week"))
    private fun refused(f: suspend () -> Unit): String = try { runBlocking { f() }; fail("should be refused"); "" } catch (e: ApiError) { e.message!! }

    @Test fun `connect, answer, tick both ways, disconnect`() = runBlocking {
        val a = Phone("a")
        a.edit { it.copy(tasks = listOf(water)) }
        a.sync.start(TogetherSync.Share())
        assertEquals("on", say("f1", "state")); assertEquals("new", say("f2", "state")); assertNull(a.sync.file.value)
        assertTrue(social.turn()); a.step()
        assertEquals(4, a.sync.file.value!!.people!!.size)
        // Social Link ticks the task
        assertTrue(social.tick()); a.step()
        assertEquals("2027-01-08", a.state.tasks[0].dueDate); assertEquals(1, count("f1", "answers")); social.turn(); a.step(); assertEquals(0, count("f1", "answers"))
        // Lifora ticks a reminder
        val r = a.sync.file.value!!.reminders!![0]; a.edit { Together.ask(it, r, true) }; a.step()
        assertEquals(1, count("f1", "requests")); social.turn(); a.step()
        assertTrue(a.sync.file.value!!.reminders!![0].done); assertTrue(a.state.togetherAsks.isEmpty())
        // the other device knows the connection without being told
        val b = Phone("b"); b.step(); assertEquals(4, b.sync.file.value!!.people!!.size)
        a.sync.disconnect(forget = false)
        assertEquals("off", say("f1", "state")); assertNull(shared.json("f1")["tasks"]); assertEquals(0, count("f1", "requests")); assertNull(a.sync.file.value); assertTrue(a.state.together.isEmpty())
        assertNotNull("kept, as asked", a.state.tasks[0].people)
        b.step(); assertNull(b.sync.file.value); assertTrue(b.state.together.isEmpty()); assertEquals("off", say("f1", "state"))
    }

    @Test fun `a request is carried out once by two devices, also when an answer is lost`() = runBlocking {
        val a = Phone("a"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        val b = Phone("b"); b.step()
        social.tick()
        // both read it before either has saved
        runBlocking { a.store.load(); b.store.load() }
        a.sync.run(); b.sync.run()
        a.step(); b.step(); a.step()
        for (p in listOf(a, b)) { assertEquals("2027-01-08", p.state.tasks[0].dueDate); assertEquals(1, p.state.tasks[0].history.size) }
        // Social Link never saw the answer: a third device, or this one after a restart, does not do it again
        a.restart(); a.step(); Phone("c").apply { step() }.let { assertEquals(1, it.state.tasks[0].history.size) }
        assertEquals("2027-01-08", a.state.tasks[0].dueDate)
    }

    @Test fun `two devices do not write for ever`() = runBlocking {
        val a = Phone("a"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        val b = Phone("b"); b.step(); a.step()
        val n = shared.writes
        repeat(3) { a.step(); b.step() }
        assertEquals(n, shared.writes)
        b.edit { it.copy(people = it.people + com.lifora.app.model.MoneyPerson("m", "Ravi")) }; b.step(); repeat(3) { a.step(); b.step() }
        assertEquals("one change is one write", n + 1, shared.writes)
    }

    @Test fun `an old device does not put old data there`() = runBlocking {
        val a = Phone("a"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); a.step()
        val b = Phone("b"); b.step()
        a.edit { s -> s.copy(tasks = s.tasks.map { it.copy(hidden = true) }) }; a.step(); assertEquals(0, count("f1", "tasks"))
        b.sync.run() // without looking at its own data first
        assertEquals("the task that is hidden now does not come back", 0, count("f1", "tasks")); assertEquals(true, b.state.tasks[0].hidden)
        // not saved yet: nothing is told to another app
        b.edit { it.copy(tasks = it.tasks + Task("n", "New", people = listOf(PersonRef("c_ravi", "Ravi")))) }; b.sync.run(); assertEquals(0, count("f1", "tasks")); b.step(); assertEquals(1, count("f1", "tasks"))
    }

    @Test fun `a broken file changes nothing, a deleted one is no disconnect`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.edit { it.copy(tasks = listOf(water)) }; a.step()
        val good = shared.files["f2"]!!
        for (bad in listOf("{}", "x", good.decodeToString().replace("\"test\":true", "\"test\":false"), good.decodeToString().replace("\"state\"", "\"pair\":\"other\",\"state\""))) {
            shared.files["f2"] = bad.encodeToByteArray(); a.step()
            assertEquals(TogetherSync.Step.PROBLEM, a.sync.status.value.step); assertEquals(4, a.sync.file.value!!.people!!.size); assertNull(a.state.tasks[0].people!![0].gone)
        }
        shared.files["f2"] = good.decodeToString().replace("\"version\":1", "\"version\":2").encodeToByteArray(); a.step(); assertEquals(TogetherSync.Step.UPDATE, a.sync.status.value.step)
        shared.files["f2"] = good; a.step(); assertEquals(TogetherSync.Step.IDLE, a.sync.status.value.step)
        shared.offline = true; a.step(); assertEquals(TogetherSync.Step.PROBLEM, a.sync.status.value.step); shared.offline = false
        shared.trashed = true; a.step(); assertEquals(TogetherSync.Step.LOST, a.sync.status.value.step); shared.trashed = false
        shared.files.remove("f2"); a.step()
        assertEquals(TogetherSync.Step.LOST, a.sync.status.value.step); assertNotNull(Together.link(a.state)); assertEquals(4, a.sync.file.value!!.people!!.size)
        a.restart(); a.step(); assertEquals("also after a restart", 4, a.sync.file.value!!.people!!.size)
        // disconnecting works without the files
        shared.files.clear(); a.sync.disconnect(forget = true); assertTrue(a.state.together.isEmpty()); assertNull(a.state.tasks[0].people)
    }

    @Test fun `Social Link ends it, erasing ends it, offline it is told later`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.step(); social.off(); a.step()
        assertTrue(a.state.together.isEmpty()); assertEquals("off", say("f1", "state")); assertEquals(1, a.sync.lines.value.size); assertNull(a.sync.file.value)
        a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        shared.offline = true; a.edit(Together::end); a.store.erase(State()); a.step(); assertEquals("on", say("f1", "state")); assertNull(Together.link(a.state))
        shared.offline = false; a.step(); assertEquals("off", say("f1", "state")); assertTrue(a.state.together.isEmpty())
    }

    @Test fun `a file that cannot be read does not bring an older one back`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.step(); val b = Phone("b"); b.step()
        // somebody new there, whom only the first device has seen
        shared.files["f2"] = shared.files["f2"]!!.decodeToString().replace("\"people\":[", "\"people\":[{\"id\":\"c_new\",\"name\":\"New\"},").encodeToByteArray()
        a.step(); a.edit { it.copy(people = listOf(com.lifora.app.model.MoneyPerson("m", "New", person = "c_new")), tasks = listOf(Task("t", "A", people = listOf(PersonRef("c_new", "New"))))) }; a.step()
        shared.files["f2"] = shared.files["f2"]!!.decodeToString().replace("\"version\":1", "\"version\":2").encodeToByteArray()
        b.step(); assertEquals(TogetherSync.Step.UPDATE, b.sync.status.value.step)
        assertEquals("c_new", b.state.people[0].person); assertNull(b.state.tasks[0].people!![0].gone)
    }

    @Test fun `without the file of Social Link Lifora still takes back what is hidden`() = runBlocking {
        val a = Phone("a"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); social.turn(); a.step(); assertEquals(1, count("f1", "tasks"))
        shared.lost = "f2"; a.edit { s -> s.copy(tasks = s.tasks.map { it.copy(hidden = true) }) }; a.step()
        assertEquals(0, count("f1", "tasks")); assertEquals(TogetherSync.Step.LOST, a.sync.status.value.step)
    }

    @Test fun `what is hidden during a run is taken back right after it`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        a.edit { it.copy(tasks = listOf(water)) }; runBlocking { a.store.flush() }
        shared.onWrite = { shared.onWrite = {}; a.edit { s -> s.copy(tasks = s.tasks.map { it.copy(hidden = true) }) }; runBlocking { a.store.flush(); a.sync.run() } }
        a.sync.run(); assertEquals(0, count("f1", "tasks"))
    }

    @Test fun `trying it out never ends a real connection, and an end that did not work is said`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        val real = Together.link(a.state)!!
        a.edit { it.copy(together = it.together + com.lifora.app.model.TogetherLink("0", Together.PRETEND + "1", Together.PRETEND + "2")) }; a.step()
        assertEquals(listOf(real), a.state.together); assertEquals("on", say("f1", "state"))
        shared.offline = true; assertFalse(a.sync.disconnect(forget = false)); assertEquals(TogetherSync.Step.PROBLEM, a.sync.status.value.step); assertNull(a.sync.file.value)
        shared.offline = false; a.step(); assertEquals("off", say("f1", "state")); assertEquals(TogetherSync.Step.IDLE, a.sync.status.value.step)
    }

    @Test fun `an older Lifora that erases everything ends it too, also after a restart`() = runBlocking {
        for (offline in listOf(false, true)) {
            val a = Phone("a$offline"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); social.turn(); a.step(); assertEquals(1, count("f1", "tasks"))
            // it does not know the connection, so nothing says that it ended
            a.edit { State() }; shared.offline = offline; a.step(); assertNull(a.sync.file.value)
            if (offline) { assertEquals("on", say("f1", "state")); a.restart(); shared.offline = false; a.step() }
            assertEquals("off", say("f1", "state")); assertNull(shared.json("f1")["tasks"])
            val n = shared.writes; a.step(); a.step(); assertEquals(n, shared.writes)
            a.sync.start(TogetherSync.Share()); assertEquals("on", say("f1", "state")); a.sync.disconnect(true)
        }
    }

    @Test fun `trying again does not say that it worked while it did not`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        hidden.offline = true; a.sync.disconnect(false)
        assertTrue(refused { a.sync.retry() }.isNotEmpty()); assertEquals("on", say("f1", "state"))
        hidden.offline = false; a.sync.retry(); assertEquals("off", say("f1", "state"))
    }

    @Test fun `a device that cannot read Social Link's file leaves the answers of another one`() = runBlocking {
        val a = Phone("a"); a.edit { it.copy(tasks = listOf(water)) }; a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        social.tick(); a.step(); assertEquals(1, count("f1", "answers"))
        val good = shared.files["f2"]!!; shared.files["f2"] = good.decodeToString().replace("\"version\":1", "\"version\":2").encodeToByteArray()
        val b = Phone("b"); b.step(); b.edit { it.copy(tasks = it.tasks + Task("n", "New", people = listOf(PersonRef("c_ravi", "Ravi")))) }; b.step()
        assertEquals(2, count("f1", "tasks")); assertEquals(1, count("f1", "answers"))
        // a newer Lifora wrote ours: this one is too old to replace it
        val newer = shared.files["f1"]!!.decodeToString().replace("\"version\":1", "\"version\":2").encodeToByteArray(); shared.files["f1"] = newer; shared.files["f2"] = good
        b.step(); assertEquals(TogetherSync.Step.UPDATE, b.sync.status.value.step); assertTrue(newer.contentEquals(shared.files["f1"]!!))
    }

    @Test fun `files of somebody else are refused, and nothing is cut off`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); a.sync.disconnect(false)
        shared.own = false; assertTrue("somebody else" in refused { a.sync.join(listOf("f1", "f2"), TogetherSync.Share()) }); shared.own = true
        a.sync.start(TogetherSync.Share()); social.turn(); a.step()
        a.edit { it.copy(tasks = List(2001) { n -> Task("t$n", "T", people = listOf(PersonRef("c_ravi", "Ravi"))) }) }; a.step()
        assertEquals(TogetherSync.Step.PROBLEM, a.sync.status.value.step); assertEquals(0, count("f1", "tasks"))
    }

    @Test fun `a restored backup keeps the connection of now`() = runBlocking {
        val a = Phone("a"); a.sync.start(TogetherSync.Share()); val link = a.state.together
        a.store.replaceRaw(LiforaJson.parseToJsonElement("""{"tasks":[],"together":[{"id":"old","mine":"x","theirs":"y"}]}""").jsonObject)
        assertEquals(link, a.state.together)
    }

    @Test fun `joining what Social Link made`() = runBlocking {
        val a = Phone("a")
        fun put(id: String, app: String, pair: String = "p", state: String = "new") { shared.files[id] = Together.bytes(Together.envelope(pair, app, state, 0)) }
        put("s", Together.THEIRS, state = "on"); put("l", Together.MINE); put("o", Together.MINE, pair = "q"); put("e", Together.MINE, state = "off"); shared.files["x"] = "hello".encodeToByteArray()
        fun join(vararg ids: String) = refused { a.sync.join(ids.toList(), TogetherSync.Share()) }
        assertTrue("from-lifora.json is missing" in join("s")); assertTrue("from-social-link.json is missing" in join("l")); assertTrue("not the two files" in join("x")); assertTrue("not the two files" in join())
        assertTrue("do not belong together" in join("s", "o")); assertTrue("has ended" in join("s", "e")); assertTrue(a.state.together.isEmpty())
        a.sync.join(listOf("l", "x", "s"), TogetherSync.Share(money = false))
        assertEquals("p", a.state.together.single().id); assertEquals("on", say("l", "state")); assertNull(shared.json("l")["owed"])
    }

    @Test fun `without Google, with the pretend Drive`() = runBlocking {
        val dir = Files.createTempDirectory("lifora").toFile()
        val store = StateStore(dir.resolve("d.json"), CoroutineScope(Dispatchers.Unconfined), null).apply { startEmpty(); update { it.copy(tasks = listOf(water)) } }
        val s = TogetherSync(store, dir.resolve("together")) { null }
        assertEquals(ApiError.SIGN_IN, try { s.start(TogetherSync.Share()); 0 } catch (e: ApiError) { e.status })
        s.start(TogetherSync.Share(), pretending = true)
        assertEquals("it has answered already", 4, s.file.value!!.people!!.size); assertTrue(TogetherSync.pretending(store.state.value))
        assertTrue(s.play { tick() }); assertEquals("2027-01-08", store.state.value.tasks[0].dueDate); assertFalse(s.play { match() })
        s.disconnect(true); assertTrue(store.state.value.together.isEmpty())
    }

    @Test fun `Lifora Test stays away from the data of the normal Lifora`() {
        runBlocking { hidden.drive().let { DriveCopy(it, "normal", test = false).write(LiforaJson.parseToJsonElement("""{"tasks":[]}""").jsonObject, null, null) } }
        val before = hidden.files.keys.toList()
        assertTrue("normal Lifora" in refused { DriveCopy(hidden.drive(), "lab", test = true).read(null) }); assertTrue("normal Lifora" in refused { DriveCopy(hidden.drive(), "lab", test = true).write(JsonObject(emptyMap()), null, null) })
        assertEquals(before, hidden.files.keys.toList())
    }

    // ---- the calls to Google ----

    @Test fun `the folder and the files as Google wants them`() = runBlocking {
        val g = MockWebServer(); g.start()
        val d = SharedDrive({ "t" }, {}, g.url("/").toString())
        for (id in listOf("folder", "a", "b")) g.enqueue(MockResponse().setBody("""{"id":"$id"}"""))
        assertEquals(SharedFiles.Made("a", "b"), d.make("{}".toByteArray(), "{}".toByteArray()))
        g.takeRequest().let { assertEquals("POST /drive/v3/files?fields=id HTTP/1.1", it.requestLine); assertEquals("""{"name":"Social Link and Lifora (test)","mimeType":"application/vnd.google-apps.folder"}""", it.body.readUtf8()) }
        g.takeRequest().let { assertEquals("/upload/drive/v3/files?uploadType=multipart&fields=id", it.path); assertTrue("""{"name":"from-lifora.json","mimeType":"application/json","parents":["folder"]}""" in it.body.readUtf8()) }; g.takeRequest()
        g.enqueue(MockResponse().setBody("""{"size":"12","md5Checksum":"m","trashed":true,"ownedByMe":true}""")); assertEquals(SharedFiles.Look(12, "m", true), d.look("a")); assertEquals("/drive/v3/files/a?fields=size%2Cmd5Checksum%2Ctrashed%2CownedByMe", g.takeRequest().path)
        g.enqueue(MockResponse().setBody("""{"size":"1"}""")); assertFalse("not said to be the person's own", d.look("a").own); g.takeRequest()
        g.enqueue(MockResponse().setBody("""{"md5Checksum":"n"}""")); assertEquals("n", d.write("a", "{}".toByteArray())); assertEquals("PATCH /upload/drive/v3/files/a?uploadType=media&fields=md5Checksum HTTP/1.1", g.takeRequest().requestLine)
        // half a folder is taken away again
        g.enqueue(MockResponse().setBody("""{"id":"f"}""")); g.enqueue(MockResponse().setResponseCode(500)); g.enqueue(MockResponse().setResponseCode(204))
        try { d.make(ByteArray(0), ByteArray(0)); fail() } catch (_: ApiError) {}
        g.takeRequest(); g.takeRequest(); assertEquals("DELETE /drive/v3/files/f HTTP/1.1", g.takeRequest().requestLine)
        g.shutdown()
    }
}
