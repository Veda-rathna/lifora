package com.lifora.app.data

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.domain.Edition
import com.lifora.app.domain.StateRules
import com.lifora.app.domain.Together
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/**
 * Lifora and Money, connected to the same Google account. Google gives all apps of one project one hidden folder, so both keep their data in the same place:
 * whatever one of them does, what the other saved must stay as it is, byte for byte (docs/MONEY_APP.md).
 */
@RunWith(RobolectricTestRunner::class)
class TwoAppsInDriveTest {
    private val drive = FakeDrive()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val google = object : GoogleAccess {
        override suspend fun begin(email: String?, calendar: Boolean) = GoogleAccess.Step.Token("t")
        override fun finish(answer: Intent?) = "t"
        override suspend fun token(email: String) = "t"
        override suspend fun calendarToken(email: String) = "t"
        override suspend fun forget(token: String) {}
    }
    @After fun stop() { Edition.money = false; Together.test = com.lifora.app.platform.LAB; drive.server.shutdown() }

    /** Runs [f] like the app does, on the main thread, and waits for it. */
    private fun <T> run(f: suspend () -> T): T {
        var r: Result<T>? = null
        CoroutineScope(Dispatchers.Main).launch { r = runCatching { f() } }
        val end = System.currentTimeMillis() + 20_000
        while (r == null && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }
        return r!!.getOrThrow()
    }

    private fun Session.store() = (auth.value as Session.Auth.SignedIn).store
    private val Session.data get() = store().state.value

    /** One of the two apps on a phone where it was never used: signs in, does [f], saves and signs out. */
    private fun <T> app(money: Boolean, f: (Session) -> T): T {
        Edition.money = money
        val s = Session(ctx, google) { t, e -> drive.drive(t, e) }
        run { s.connect("t") }
        val r = f(s)
        assertTrue("everything was saved", run { s.signOut() })
        return r
    }
    private fun <T> life(f: (Session) -> T) = app(false, f)
    private fun <T> money(f: (Session) -> T) = app(true, f)

    private fun kept(kinds: Set<String>) = synchronized(drive) { drive.files.values.filter { it.props["t"] in kinds }.map { listOf(it.id, it.name, it.props.toString(), it.open.toString(), it.bytes.contentHashCode().toString()) } }
    private val ofLife get() = kept(setOf("state", "file"))
    private val ofMoney get() = kept(setOf("money-state", "money-file"))

    private fun expense(id: String, amount: Double) = ManualExpense(id, "2026-12-18", amount, null, "Spent $id")

    private fun startBoth() {
        life { s ->
            val a = s.files.add("bill.pdf", "application/pdf", byteArrayOf(1, 2, 3), "2026-12-18")
            s.store().update { it.copy(tasks = listOf(Task(id = "t", title = "Call the plumber", attachments = listOf(a))), manualExpenses = listOf(expense("old", 90.0))) }
        }
        money { s ->
            assertTrue("Money starts empty beside the data of Lifora", s.data.tasks.isEmpty() && s.data.manualExpenses.isEmpty())
            s.store().update { it.copy(manualExpenses = listOf(expense("new", 40.0))) }
        }
    }

    @Test fun `each app finds its own data again and not the other's`() {
        startBoth()
        assertEquals("nothing in the folder belongs to nobody", drive.files.size, ofLife.size + ofMoney.size)
        life { s -> assertEquals(listOf("Call the plumber"), s.data.tasks.map { it.title }); assertEquals("money records from before stay in Lifora's data", listOf("old"), s.data.manualExpenses.map { it.id }) }
        money { s -> assertEquals(listOf("new"), s.data.manualExpenses.map { it.id }); assertTrue(s.data.tasks.isEmpty()) }
    }

    @Test fun `erasing everything in one leaves the other alone`() {
        startBoth()
        val life = ofLife
        money { s -> s.erase(); assertTrue(s.data.manualExpenses.isEmpty()) }
        assertEquals("the copies with what was erased are gone", 1, ofMoney.size)
        assertEquals(life, ofLife)
        money { s -> assertTrue("erased for good", s.data.manualExpenses.isEmpty()); s.store().update { it.copy(manualExpenses = listOf(expense("again", 5.0))) } }
        val money = ofMoney
        life { it.erase() }
        assertEquals("only the empty data is left, without its file", 1, ofLife.size)
        assertEquals(money, ofMoney)
        money { s -> assertEquals(listOf("again"), s.data.manualExpenses.map { it.id }) }
    }

    @Test fun `Money started without Google keeps what is on both phones when it is connected`() {
        startBoth()
        val life = ofLife
        Edition.money = true
        val s = Session(ctx, google) { t, e -> drive.drive(t, e) }
        s.startOnPhone()
        s.store().update { it.copy(manualExpenses = listOf(expense("here", 7.0))) }
        drive.refuse = 500 to "{}"
        assertTrue("a sign-in that fails", runCatching { run { s.connect("t") } }.isFailure)
        assertEquals("loses nothing", listOf("here"), s.data.manualExpenses.map { it.id })
        drive.refuse = null
        run { s.connect("t") }
        assertEquals(setOf("here", "new"), s.data.manualExpenses.map { it.id }.toSet())
        assertTrue(run { s.signOut() })
        assertEquals(life, ofLife)
        money { m -> assertEquals(setOf("here", "new"), m.data.manualExpenses.map { it.id }.toSet()) }
    }

    /** A file of somebody who used Lifora for money only, with the bills shown in Google Calendar. */
    @Test fun `Money leaves Lifora's Google calendar alone`() {
        Edition.money = true
        val file = com.lifora.app.domain.StateRules.emptyState().copy(manualExpenses = listOf(expense("old", 90.0)), googleCalendars = listOf(com.lifora.app.model.GoogleCalendar("cal", on = true, bills = true, zone = "Asia/Kolkata")))
        val s = Session(ctx, google) { t, e -> drive.drive(t, e) }
        s.startFromBackup(file.toJson())
        run { s.connect("t") }
        assertEquals(listOf("old"), s.data.manualExpenses.map { it.id })
        assertTrue("its calendar is not taken over", s.data.googleCalendars.isEmpty())
        assertTrue("and never written", s.calendar == null && !s.usesCalendar)
        assertTrue(run { s.signOut() })
    }

    @Test fun `two phones that both record an autopay bill before they sync count it once`() = com.lifora.app.inMoney {
        val s = com.lifora.app.domain.StateRules.emptyState().copy(
            tasks = listOf(Task(id = "rent", title = "Rent", amount = 900.0, dueDate = "2026-12-01", autopay = true, recurrence = com.lifora.app.model.Recurrence(1, "month"))),
            subscriptions = listOf(com.lifora.app.model.Subscription(id = "gym", name = "Gym", amount = 30.0, nextRenewal = "2026-12-01", cycleEvery = 1, cycleUnit = "month", autopay = true)),
        )
        fun phone(d: com.lifora.app.model.State = s) = com.lifora.app.domain.Bills.processAutopay(d, "2026-12-18").state
        val both = com.lifora.app.core.StateMerge.merge(s.toJson(), phone().toJson(), phone().toJson()).toState()
        assertEquals(listOf(900.0), both.tasks.single().history.map { it.cost })
        assertEquals(listOf(30.0), both.subscriptions.single().payments.map { it.amount })
        assertEquals("2027-01-01", both.tasks.single().dueDate); assertEquals("2027-01-01", both.subscriptions.single().nextRenewal)
        // the price was changed on the phone that saved first; the other one still had the old one
        val newer = phone(s.copy(tasks = s.tasks.map { it.copy(amount = 1000.0) }, subscriptions = s.subscriptions.map { it.copy(amount = 35.0, accountId = "bank") }))
        val late = com.lifora.app.core.StateMerge.merge(s.toJson(), phone().toJson(), newer.toJson()).toState()
        assertEquals(listOf(1000.0), late.tasks.single().history.map { it.cost }); assertEquals(1000.0, late.tasks.single().amount!!, 0.0)
        assertEquals(listOf(35.0 to "bank"), late.subscriptions.single().payments.map { it.amount to it.accountId })
        // the date is set back by hand after the price changed: what was paid then stays
        val back = com.lifora.app.domain.Bills.processAutopay(newer.copy(tasks = newer.tasks.map { it.copy(amount = 1200.0, dueDate = "2026-12-01") }, subscriptions = newer.subscriptions.map { it.copy(amount = 50.0, nextRenewal = "2026-12-01") }), "2026-12-18")
        assertEquals(emptyList<Any>(), back.paid)
        assertEquals(listOf(1000.0), back.state.tasks.single().history.map { it.cost }); assertEquals(listOf(35.0), back.state.subscriptions.single().payments.map { it.amount })
        assertEquals("2027-01-01", back.state.tasks.single().dueDate)
    }

    @Test fun `many saves, two phones at once and old copies that go stay within each app`(): Unit = runBlocking {
        startBoth()
        fun doc(v: String) = JsonObject(mapOf("title" to JsonPrimitive(v)))
        for (mine in listOf(true, false)) {
            Edition.money = mine
            fun theirs() = if (mine) ofLife else ofMoney
            val before = theirs()
            val a = DriveCopy(drive.drive(), "a"); val b = DriveCopy(drive.drive(), "b")
            var rev = (a.read(null) as Copy.Doc).rev
            // two phones save in the same moment, so the next one has to merge
            drive.before = { runBlocking { b.write(doc("b"), rev, null) } }
            a.write(doc("a"), rev, null)
            rev = (a.read(null) as Copy.Doc).rev
            repeat(45) { drive.now = drive.now.plusSeconds(30L * 24 * 3600); rev = a.write(doc("$it"), rev, null)!! }
            assertTrue("old copies were cleared away", (if (mine) ofMoney else ofLife).size < 45)
            assertEquals("those of the other app were not", before, theirs())
        }
    }

    /** All three in the one Google project: the real Lifora with everything a person has, and the two test apps. */
    @Test fun `the test apps never touch the real Lifora, and it never sees them`() {
        fun lab(f: (Session) -> Unit) { Together.test = true; try { life(f) } finally { Together.test = false } }
        fun real() = kept(setOf("state", "file"))
        // the test version first, in an empty folder: the real Lifora must not take its data for its own
        lab { s -> val a = s.files.add("x.pdf", "application/pdf", byteArrayOf(9), "2026-12-18"); s.store().update { it.copy(tasks = listOf(Task(id = "try", title = "Only a try", attachments = listOf(a)))) } }
        assertEquals(emptyList<Any>(), real())
        life { s -> assertTrue("the real Lifora starts empty", s.data.tasks.isEmpty()) }
        startBoth()
        val before = real()
        lab { s -> assertEquals(listOf("Only a try"), s.data.tasks.map { it.title }); s.store().update { it.copy(tasks = it.tasks + Task(id = "b", title = "Another")) } }
        lab { s -> s.erase() }
        lab { s -> assertTrue(s.data.tasks.isEmpty()) }
        money { s -> s.erase() }
        assertEquals("byte for byte as it was", before, real())
        assertEquals("nothing of an unknown kind", drive.files.size, real().size + ofMoney.size + kept(setOf("test-state", "test-file")).size)
        lab { s -> s.store().update { it.copy(tasks = listOf(Task(id = "c", title = "Later"))) } }
        val test = kept(setOf("test-state", "test-file"))
        life { s -> assertEquals(listOf("Call the plumber"), s.data.tasks.map { it.title }); s.erase() }
        assertEquals(test, kept(setOf("test-state", "test-file")))
    }

    /** A backup of the real Lifora opened in the test version names the real calendar, and Google would let it in: the permission counts for the whole project. */
    @Test fun `the test version leaves the calendar of the real Lifora alone`() {
        val file = StateRules.emptyState().copy(tasks = listOf(Task(id = "t", title = "Mine")), googleCalendars = listOf(GoogleCalendar("cal", zone = "Asia/Kolkata")))
        Together.test = true
        try {
            life { s ->
                s.store().replaceRaw(com.lifora.app.domain.MoneyOnly.read(file.toJson()).first)
                assertEquals(listOf("Mine"), s.data.tasks.map { it.title })
                assertTrue(s.data.googleCalendars.isEmpty() && s.calendar == null && !s.usesCalendar)
                // one that an earlier test version took over already
                s.store().update { it.copy(googleCalendars = file.googleCalendars) }
                assertTrue(s.calendar == null && !s.usesCalendar && CalendarSync.active(s.data) == null)
            }
            life { s ->
                assertTrue("forgotten at the next start, so no backup carries it back", s.data.googleCalendars.isEmpty())
                s.erase()
            }
        } finally { Together.test = false }
        assertEquals("the real Lifora takes its file as it is", file.toJson(), com.lifora.app.domain.MoneyOnly.read(file.toJson()).first)
    }
}
