package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.State
import com.lifora.app.model.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The data on the phone and its copy in Google Drive: saving, two phones at once, lost answers, and joining. */
@OptIn(ExperimentalCoroutinesApi::class)
class StateStoreTest {
    private val drive = FakeDrive()
    @After fun stop() = drive.server.shutdown()

    private fun file() = File.createTempFile("phone", ".json").apply { delete() }
    private fun remote(device: String) = DriveCopy(drive.drive(), device)
    /** Saves by itself nowhere: the tests say when a phone saves. */
    private val still = CoroutineScope(Job().apply { cancel() })
    private fun phone(device: String, cache: File = file()) = StateStore(cache, still) to remote(device)
    private suspend fun joined(device: String, cache: File = file()): StateStore { val (s, r) = phone(device, cache); s.connect(r); return s }

    private fun StateStore.add(id: String, title: String = id) = update { it.copy(tasks = it.tasks + Task(id = id, title = title)) }
    private fun StateStore.drop(id: String) = update { st -> st.copy(tasks = st.tasks.filter { it.id != id }) }
    private fun StateStore.rename(id: String, title: String) = update { st -> st.copy(tasks = st.tasks.map { if (it.id == id) it.copy(title = title) else it }) }
    private fun StateStore.ids() = state.value.tasks.map { it.id }.toSet()
    private fun inDrive() = drive.newest().toState().tasks.map { it.id }.toSet()
    private fun obj(s: String) = LiforaJson.parseToJsonElement(s).jsonObject

    @Test fun `without Google the data stays on the phone and survives a restart`() = runTest(StandardTestDispatcher()) {
        val cache = file()
        val (s, _) = phone("a", cache)
        s.startEmpty(); s.add("t"); advanceUntilIdle()
        assertEquals(SyncStatus.PHONE, s.status.value); assertEquals(0, s.pending.value); assertTrue(s.flush())
        assertEquals(setOf("t"), StateStore(cache, still).ids())
        assertEquals(0, drive.calls.size)
    }

    @Test fun `a damaged file falls back to the copy of the last start`() = runTest(StandardTestDispatcher()) {
        val cache = file()
        StateStore(cache, still).apply { startEmpty(); add("t") }
        StateStore(cache, still) // a start keeps a second copy
        cache.writeText("{\"local\":{\"tas")
        assertEquals(setOf("t"), StateStore(cache, still).ids())
    }

    @Test fun `what an older version could only write beside the file is read, and not half a file`() = runTest(StandardTestDispatcher()) {
        // up to computer 1.7.0 on Windows: the file stays as it was first written, the newest data waits in .tmp
        val cache = file(); val waiting = File(cache.path + ".tmp")
        StateStore(cache, still).startEmpty()
        val first = cache.readText()
        StateStore(cache, still).add("t")
        cache.copyTo(waiting); cache.writeText(first)
        assertEquals(setOf("t"), StateStore(cache, still).ids())
        assertFalse(waiting.exists()); assertEquals("and it is in its place now", setOf("t"), StateStore(cache, still).ids())
        waiting.writeText("{\"local\":{\"tas")
        assertEquals(setOf("t"), StateStore(cache, still).ids())
    }

    @Test fun `a setting switched off stays off when another device changed something else`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.update { it.copy(settings = it.settings.copy(briefEvening = "20:00", moneySign = "code")) }; a.flush()
        val b = joined("b")
        a.update { it.copy(settings = it.settings.copy(leadMin = 15)) }; a.flush()
        b.update { it.copy(settings = it.settings.copy(briefEvening = null)) }; b.flush(); a.load()
        for (s in listOf(a, b)) s.state.value.settings.let { assertNull(it.briefEvening); assertEquals(15, it.leadMin); assertEquals("code", it.moneySign) }
    }

    @Test fun `a device that was just updated does not put the usual value over what another one chose`() = runTest(StandardTestDispatcher()) {
        // as if subReminders and the habit's target were new in this version: the copy both know was written without them
        val old = obj("""{"tasks":[],"habits":[{"id":"h","name":"Walk","color":"#fff"}],"settings":{"currency":"EUR"}}""")
        val a = joined("a"); a.replaceRaw(old); a.flush()
        val cache = file(); val b = joined("b", cache)
        a.update { st -> st.copy(habits = st.habits.map { it.copy(target = 3) }, settings = st.settings.copy(subReminders = listOf(14))) }; a.flush()
        b.add("fromB"); b.flush(); a.load()
        for (s in listOf(a, b)) { assertEquals(listOf(14), s.state.value.settings.subReminders); assertEquals(3, s.state.value.habits[0].target); assertEquals(setOf("fromB"), s.ids()) }
        val before = drive.files.size
        a.load(); b.load(); assertTrue(a.flush() && b.flush()); assertEquals("and then it is quiet", before, drive.files.size)
    }

    @Test fun `the file is written beside the screen, and leaving the app waits for the last edit`() {
        val scope = CoroutineScope(Job() + Dispatchers.Default); val cache = file()
        try {
            val s = StateStore(cache, scope).apply { startEmpty() }
            repeat(300) { s.add("t$it") }
            s.finishWriting()
            assertEquals(300, StateStore(cache, still).ids().size)
            // without anybody waiting it gets there too
            s.add("last")
            val end = System.currentTimeMillis() + 10_000
            while ("last" !in StateStore(cache, still).ids() && System.currentTimeMillis() < end) Thread.sleep(20)
            assertTrue("last" in StateStore(cache, still).ids())
        } finally { scope.coroutineContext[Job]!!.cancel() }
    }

    @Test fun `a write that still waits does not bring the data back after signing out`() {
        val scope = CoroutineScope(Job() + Dispatchers.Default)
        try {
            repeat(50) {
                val cache = file()
                StateStore(cache, scope).apply { startEmpty(); add("t"); clearCache() }
                Thread.sleep(4)
                assertFalse(cache.exists() || File(cache.path + ".tmp").exists())
            }
        } finally { scope.coroutineContext[Job]!!.cancel() }
    }

    @Test fun `nothing is written again after signing out`() = runTest(StandardTestDispatcher()) {
        val cache = file()
        val s = joined("a", cache); s.add("t")
        s.clearCache(); s.add("late"); s.flush()
        assertTrue(listOf("", ".last", ".tmp").none { File(cache.path + it).exists() })
    }

    @Test fun `saves a moment after an edit, and another phone gets it`() = runTest(StandardTestDispatcher()) {
        val a = StateStore(file(), this, saveDelayMs = 10); a.connect(remote("a"))
        a.add("t"); assertEquals(1, a.pending.value)
        advanceTimeBy(50); withContext(Dispatchers.Default) { withTimeout(10_000) { a.status.first { it == SyncStatus.SAVED && a.pending.value == 0 } } }
        assertEquals(SyncStatus.SAVED, a.status.value); assertEquals(0, a.pending.value)
        val b = joined("b")
        assertEquals(setOf("t"), b.ids()); assertEquals(SyncStatus.SAVED, b.status.value)
        val before = drive.files.size
        b.load(); a.load()
        assertEquals("looking saves nothing", before, drive.files.size)
    }

    @Test fun `edits on two phones are merged, field by field`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.add("t", "Old"); a.flush()
        val b = joined("b")
        a.rename("t", "New name"); a.add("fromA"); a.flush()
        b.update { st -> st.copy(tasks = st.tasks.map { it.copy(notes = "note from b") }) }; b.add("fromB"); b.flush()
        a.load()
        for (s in listOf(a, b)) {
            assertEquals(setOf("t", "fromA", "fromB"), s.ids())
            val t = s.state.value.tasks.first { it.id == "t" }
            assertEquals("New name", t.title); assertEquals("note from b", t.notes)
        }
    }

    @Test fun `two phones saving in the same moment lose nothing, and a delete stays deleted`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.add("t"); a.add("gone"); a.flush()
        val b = joined("b")
        a.add("fromA"); a.drop("gone")
        // b looked at the list before a's file arrived, so both build on the same copy
        b.add("fromB")
        drive.before = { runBlocking { a.flush() } }
        b.flush()
        a.load(); b.load(); a.load()
        assertEquals(setOf("t", "fromA", "fromB"), a.ids()); assertEquals(a.ids(), b.ids()); assertEquals(a.ids(), inDrive())
        assertEquals(SyncStatus.SAVED, a.status.value)
    }

    @Test fun `a save whose answer got lost is recognised, so what was deleted since does not come back`() = runTest(StandardTestDispatcher()) {
        val a = joined("a")
        a.add("x"); drive.loseAnswer = true
        assertFalse(a.flush()); assertEquals(SyncStatus.OFFLINE, a.status.value)
        a.drop("x"); a.add("y")
        assertTrue(a.flush()); assertEquals(setOf("y"), a.ids()); assertEquals(setOf("y"), inDrive())
        // the same when it only looks first
        a.add("z"); drive.loseAnswer = true; a.flush(); a.drop("z"); a.load()
        assertEquals(setOf("y"), a.ids()); assertEquals(setOf("y"), inDrive())
    }

    @Test fun `a list that lags behind does not bring old data back`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.add("one"); a.flush(); a.add("two"); a.flush()
        drive.hidden = drive.files.keys.last()
        a.load(); assertEquals(setOf("one", "two"), a.ids())
        a.add("three"); a.flush(); drive.hidden = null
        assertEquals(setOf("one", "two", "three"), joined("b").ids())
    }

    @Test fun `offline edits wait, also over a restart`() = runTest(StandardTestDispatcher()) {
        val cache = file()
        val a = joined("a", cache)
        drive.offline = true
        a.add("t"); assertFalse(a.flush()); assertEquals(SyncStatus.OFFLINE, a.status.value)
        drive.offline = false
        val again = StateStore(cache, still, remote("a"))
        assertEquals(setOf("t"), again.ids()); assertEquals(1, again.pending.value)
        again.load(); assertEquals(setOf("t"), inDrive()); assertEquals(0, again.pending.value)
    }

    @Test fun `joining keeps what is on both sides, and Drive's version of the same thing`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.add("same", "In Drive"); a.add("onlyDrive"); a.flush()
        val (b, r) = phone("b")
        b.startEmpty(); b.add("same", "On phone"); b.add("onlyPhone")
        b.connect(r)
        assertEquals(setOf("same", "onlyDrive", "onlyPhone"), b.ids())
        assertEquals("In Drive", b.state.value.tasks.first { it.id == "same" }.title)
        assertEquals(b.ids(), inDrive())
    }

    @Test fun `joining without a connection changes nothing`() = runTest(StandardTestDispatcher()) {
        val (b, r) = phone("b"); b.startEmpty(); b.add("t")
        drive.offline = true
        assertEquals(0, runCatching { b.connect(r) }.exceptionOrNull().let { (it as ApiError).status })
        assertEquals(SyncStatus.PHONE, b.status.value); assertEquals(setOf("t"), b.ids())
    }

    @Test fun `two phones from the same old account do not bring back what one deleted or an old version`() = runTest(StandardTestDispatcher()) {
        val old = State(tasks = listOf(Task(id = "t", title = "Old"), Task(id = "gone", title = "x"))).toJson()
        val (a, ra) = phone("a"); a.startFrom(old, old, "acc"); a.rename("t", "New"); a.drop("gone"); a.connect(ra)
        val (b, rb) = phone("b"); b.startFrom(old, old, "acc"); b.add("fromB"); b.connect(rb)
        assertEquals(setOf("t", "fromB"), b.ids()); assertEquals("New", b.state.value.tasks.first { it.id == "t" }.title)
    }

    @Test fun `what the old account had last is added to the edits since the update`() = runTest(StandardTestDispatcher()) {
        val old = State(tasks = listOf(Task(id = "t", title = "Old"), Task(id = "u", title = "U")))
        val (a, r) = phone("a"); a.startFrom(old.toJson(), old.toJson(), "acc"); a.rename("t", "Edited here")
        a.addFromOldAccount(old.copy(tasks = old.tasks.map { if (it.id == "u") it.copy(title = "Edited on the web") else it } + Task(id = "w", title = "New on the web")).toJson())
        assertEquals(listOf("Edited here", "Edited on the web", "New on the web"), a.state.value.tasks.map { it.title })
        a.connect(r); assertEquals(setOf("t", "u", "w"), inDrive())
    }

    @Test fun `Google wanting a new sign-in and a full Drive are told, and nothing is lost`() = runTest(StandardTestDispatcher()) {
        val a = joined("a")
        drive.refuse = 401 to """{"error":{"code":401}}"""
        a.add("t"); a.flush(); assertEquals(SyncStatus.SIGN_IN, a.status.value)
        drive.refuse = 403 to """{"error":{"code":403,"errors":[{"reason":"storageQuotaExceeded"}]}}"""
        a.flush(); assertEquals(SyncStatus.ERROR, a.status.value); assertTrue(a.problem.value!!.contains("Drive is full"))
        drive.refuse = null
        assertTrue(a.flush()); assertNull(a.problem.value); assertEquals(setOf("t"), inDrive())
    }

    @Test fun `a refused token is replaced once`() = runTest(StandardTestDispatcher()) {
        drive.badTokens += "old"
        val asked = ArrayDeque(listOf("old", "new", "new", "new", "new"))
        val thrown = mutableListOf<String>()
        val d = drive.drive({ asked.removeFirst() }, { thrown += it })
        assertEquals("Asha Menon" to "asha@gmail.com", d.about()); assertEquals(listOf("old"), thrown)
    }

    @Test fun `when Lifora's data was deleted in Drive, the phone puts it back`() = runTest(StandardTestDispatcher()) {
        var wiped = 0
        val a = StateStore(file(), still, onWiped = { wiped++ }); a.connect(remote("a")); a.add("t"); a.flush()
        drive.files.clear()
        a.load()
        assertEquals(setOf("t"), a.ids()); assertEquals(setOf("t"), inDrive()); assertEquals(1, wiped)
    }

    @Test fun `erase empties every phone and leaves no older copy or file in Drive`() = runTest(StandardTestDispatcher()) {
        val a = joined("a"); a.add("t"); a.flush()
        val b = joined("b")
        drive.drive().create("bill.pdf", "application/pdf", byteArrayOf(1), mapOf("t" to "file", "a" to "x"))
        a.erase(State()); a.flush()
        assertEquals(1, drive.files.size); assertTrue(inDrive().isEmpty())
        b.load(); assertTrue(b.ids().isEmpty())
        b.add("new"); b.flush(); a.load(); assertEquals(setOf("new"), a.ids())
    }

    @Test fun `old copies are cleaned up`() = runTest(StandardTestDispatcher()) {
        val a = joined("a")
        repeat(60) { a.add("t$it"); drive.now = drive.now.plusSeconds(60); a.flush() }
        assertTrue("${drive.files.size}", drive.files.size in DriveCopy.KEEP..DriveCopy.KEEP + 2)
        assertEquals(60, joined("b").ids().size)
    }

    @Test fun `data this version cannot read is never overwritten`() = runTest(StandardTestDispatcher()) {
        val bad = obj("""{"version":1,"tasks":[],"netWorthSnaps":[{"id":"n1","date":"2026-01-01","total":null,"assets":1,"liabilities":0}]}""")
        remote("x").write(bad, null, null)
        val a = joined("a")
        assertEquals(SyncStatus.ERROR, a.status.value); assertFalse(a.readable)
        a.add("t"); a.flush(); advanceUntilIdle()
        assertEquals(1, drive.files.size); assertEquals(bad, drive.newest())
    }

    @Test fun `unknown fields are kept, and restoring a backup drops the old ones`() = runTest(StandardTestDispatcher()) {
        remote("x").write(obj("""{"version":1,"tasks":[{"id":"a","title":"A","priority":"medium","status":"active","reminders":[],"history":[],"createdAt":"x","newer":true}]}"""), null, null)
        val s = joined("a"); s.rename("a", "B"); s.flush()
        assertTrue(drive.newest().toString().contains("\"newer\":true"))
        s.replaceRaw(obj("""{"version":1,"tasks":[{"id":"a","title":"From file","priority":"low","status":"active","reminders":[],"history":[],"createdAt":"x","fileOnly":1}],"newTop":[1]}"""))
        s.flush()
        val now = drive.newest().toString()
        assertTrue(now.contains("\"fileOnly\":1") && now.contains("\"newTop\":[1]") && !now.contains("newer"))
    }

    /** Three phones, hundreds of random edits, saves at the same moment, dropped connections and lost answers: in the end all agree and nothing is missing. */
    @Test fun `many random edits on three phones end up the same everywhere`() = runTest(StandardTestDispatcher()) {
        for (seed in 1..6) {
            synchronized(drive) { drive.files.clear() }
            val rnd = java.util.Random(seed.toLong())
            val phones = listOf("a", "b", "c").map { joined("$it$seed") }
            val alive = mutableSetOf<String>()
            var n = 0
            repeat(80) {
                val p = phones[rnd.nextInt(3)]
                when (rnd.nextInt(8)) {
                    0, 1, 2 -> { val id = "s$seed-${n++}"; p.add(id); alive += id }
                    3 -> p.ids().filter { it in alive }.minOrNull()?.let { p.drop(it); alive -= it }
                    4 -> p.load()
                    5 -> { val q = phones[rnd.nextInt(3)]; if (q !== p) drive.before = { runBlocking { q.flush() } }; p.flush(); drive.before = null }
                    6 -> { drive.loseAnswer = true; p.flush(); drive.loseAnswer = false }
                    else -> { drive.offline = true; p.flush(); drive.offline = false }
                }
            }
            repeat(3) { phones.forEach { it.load() } }
            for (p in phones) assertEquals("seed $seed", alive, p.ids())
            assertEquals(alive, inDrive())
        }
    }
}
