package com.lifora.app.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone app and the computer app are two clients to Google, and each cannot read the other's private labels ([DriveFile]). */
class DriveLabelsTest {
    private val google = FakeDrive()
    private val phone = google.drive({ "phone-t" })
    private val computer = google.drive({ "pc-t" })
    @After fun stop() = google.server.shutdown()

    private fun doc(v: String) = JsonObject(mapOf("title" to JsonPrimitive(v)))
    private fun Copy.title() = ((this as Copy.Doc).data["title"] as JsonPrimitive).content

    @Test fun `phone and computer build on each other's copies`() = runBlocking {
        val p = DriveCopy(phone, "p"); val c = DriveCopy(computer, "c")
        val first = p.write(doc("from the phone"), null, null)!!
        val seen = c.read(null) as Copy.Doc
        assertEquals("from the phone", seen.title())
        c.write(doc("from the computer"), seen.rev, null)!!
        assertEquals("from the computer", p.read(first).title())
    }

    @Test fun `a copy of an older phone version is never mistaken for an empty Drive`() = runBlocking {
        google.oldVersion = true
        val p = DriveCopy(phone, "p"); val c = DriveCopy(computer, "c")
        p.write(doc("old"), null, null)
        phone.create("bill.pdf", "application/pdf", byteArrayOf(1), mapOf(Drive.KIND to Drive.FILE, DriveFiles.ID to "a1"))
        google.oldVersion = false
        for (go in listOf<suspend () -> Any?>({ c.read(null) }, { c.write(doc("new"), null, null) }))
            assertEquals(ApiError.OLD_COPY, (runCatching { go() }.exceptionOrNull() as ApiError).status)
        assertEquals("nothing was added beside it", 1, google.ofKind("state").size)
        // the updated phone opens once
        phone.openLabels()
        assertEquals("old", c.read(null).title())
        assertEquals("a1", computer.list(Drive.FILE).single().props[DriveFiles.ID])
        google.calls.clear(); phone.openLabels()
        assertTrue("done only once", google.calls.none { it.startsWith("PATCH") })
    }
}
