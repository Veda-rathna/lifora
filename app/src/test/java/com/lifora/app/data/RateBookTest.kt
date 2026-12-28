package com.lifora.app.data

import com.lifora.app.domain.Dates
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** Asking for exchange rates: what is sent, what is kept, and what happens without the internet. */
class RateBookTest {
    private val server = MockWebServer()
    private val asked = ArrayList<String>()
    private var answer: (String) -> MockResponse = { ok(85.0) }
    private val dir: File = Files.createTempDirectory("rates").toFile()
    private val file = File(dir, "rates.json")
    init { server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse { asked += request.path!!; return answer(request.path!!) } } }
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 22) } }
    @After fun stop() { Dates.clock = { LocalDate.now() }; server.shutdown(); dir.deleteRecursively() }

    private fun ok(inr: Double) = MockResponse().setBody("""[{"date":"2026-12-21","base":"USD","quote":"EUR","rate":0.9},{"date":"2026-12-21","base":"USD","quote":"INR","rate":$inr,"more":1},{"date":"2026-12-21","base":"USD","quote":"USD","rate":1.0}]""")
    private fun book() = RateBook(file, server.url("/v2").toString())

    @Test fun `asks once a day and only for a day`() = runBlocking {
        val b = book()
        assertEquals(85.0, b.on("2026-12-22")!!.rate("USD", "INR")!!, 0.0); b.on("2026-12-22"); b.on("2027-01-05")
        answer = { ok(80.0) }
        assertEquals(80.0, b.on("2026-12-01")!!.rate("USD", "INR")!!, 0.0); b.on("2026-12-01T10:00")
        assertEquals(listOf("/v2/rates?base=USD", "/v2/rates?base=USD&date=2026-12-01"), asked)
        assertEquals("the last one stays the newest", 85.0, b.last.value!!.rate("USD", "INR")!!, 0.0)
    }

    @Test fun `keeps the last table for a day without the internet`() = runBlocking {
        book().on("2026-12-22")
        Dates.clock = { LocalDate.of(2026, 12, 23) }
        answer = { MockResponse().setResponseCode(503) }
        val b = book()
        assertEquals("2026-12-22", b.last.value!!.day); assertNull("but does not take it for today's", b.on("2026-12-23"))
        b.on("2026-12-23"); assertEquals("not again at once", 2, asked.size)
        answer = { ok(86.0) }
        assertNotNull(b.on("2026-12-23", again = true)); assertEquals("2026-12-23", b.last.value!!.day)
    }

    @Test fun `an answer that is not one changes nothing`() = runBlocking {
        for (body in listOf("<html>", "[]", "{}")) { answer = { MockResponse().setBody(body) }; assertNull(book().on("2026-12-22")) }
        assertNull(book().last.value)
        file.writeText("broken"); assertNull(book().last.value)
    }
}
