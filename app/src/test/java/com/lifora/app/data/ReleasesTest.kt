package com.lifora.app.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Finding a newer version on GitHub, and fetching its file. */
class ReleasesTest {
    private val server = MockWebServer()
    private val answers = HashMap<String, MockResponse>()
    private val asked = ArrayList<RecordedRequest>()
    private val dir: File = Files.createTempDirectory("update").toFile()
    init { server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse { asked += request; return answers[request.path] ?: MockResponse().setResponseCode(404) } } }
    @After fun stop() { server.shutdown(); dir.deleteRecursively() }

    private val home get() = server.url("/repo").toString()
    private fun tags(prefix: String, vararg t: String) { answers["/repo/git/matching-refs/tags/$prefix"] = MockResponse().setBody(t.joinToString(",", "[", "]") { """{"ref":"refs/tags/$it","node_id":"x"}""" }) }
    private fun release(tag: String, more: String = "", vararg files: String) {
        answers["/repo/releases/tags/$tag"] = MockResponse().setBody("""{"html_url":"https://github.com/x/$tag"$more,"assets":[${files.joinToString(",") { """{"name":"$it","size":10,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://github.com/$it"}""" }}]}""")
    }
    private fun look(than: String, prefix: String = "v") = runBlocking { Releases(home).newer(prefix, than) { n -> n.firstOrNull { it.endsWith(".apk") } } }

    @Test fun `versions are numbers, not words`() {
        assertTrue(Versions.newer("3.10.0", "3.9.0")); assertTrue(Versions.newer("3.10.1", "3.10")); assertTrue(Versions.newer("10.0", "9.9.9"))
        assertFalse(Versions.newer("3.10", "3.10.0")); assertFalse(Versions.newer("3.9.9", "3.10.0"))
        assertFalse("never by mistake", Versions.newer("", "1.0.0") || Versions.newer("4.0.0", "") || Versions.newer("4.0.0-beta", "3.0.0"))
        assertEquals("3.10.0", Versions.newest(listOf("v3.9.0", "v3.10.0", "v3.10.0-old", "v2.0.0", "computer-9.0.0", "vx"), "v"))
        assertNull(Versions.newest(emptyList(), "v"))
    }

    @Test fun `finds the newest with its file`() {
        tags("v", "v3.9.0", "v3.10.0", "v3.11.0"); release("v3.11.0", "", "Lifora-3.11.0.aab", "Lifora-3.11.0.apk")
        val v = look("3.10.0")!!
        assertEquals("3.11.0", v.version); assertEquals("Lifora-3.11.0.apk", v.file!!.name); assertEquals("a".repeat(64), v.file!!.sha256)
        assertNull("this one is the newest", look("3.11.0"))
    }

    @Test fun `asks only for the tags when nothing is newer`() { tags("v", "v3.10.0"); assertNull(look("3.10.0")); assertEquals(1, asked.size) }

    @Test fun `a tag without a release, a draft and a trial version are not offered`() {
        tags("v", "v4.0.0"); assertNull(look("3.10.0"))
        release("v4.0.0", ""","draft":true""", "a.apk"); assertNull(look("3.10.0"))
        release("v4.0.0", ""","prerelease":true""", "a.apk"); assertNull(look("3.10.0"))
    }

    @Test fun `a file without a fingerprint is never installed`() {
        tags("v", "v4.0.0")
        answers["/repo/releases/tags/v4.0.0"] = MockResponse().setBody("""{"html_url":"p","assets":[{"name":"a.apk","size":10,"digest":null,"browser_download_url":"u"}]}""")
        assertNull(look("3.10.0")!!.file)
    }

    @Test fun `a refusal is an error, not no update`() {
        answers["/repo/git/matching-refs/tags/v"] = MockResponse().setResponseCode(403).setBody("rate limit")
        assertEquals(403, (runCatching { look("3.10.0") }.exceptionOrNull() as ApiError).status)
    }

    private val bytes = ByteArray(300_000) { (it * 7).toByte() }
    private val sum = File(dir, "x").let { it.writeBytes(bytes); Download.sha256(it).also { _ -> it.delete() } }
    private fun file(name: String = "Lifora.apk", hash: String = sum) = ReleaseFile(name, server.url("/file").toString(), bytes.size.toLong(), hash)
    private fun serve(b: ByteArray, code: Int = 200) { answers["/file"] = MockResponse().setResponseCode(code).setBody(Buffer().write(b)) }
    private fun stopped(f: ReleaseFile) = (runCatching { runBlocking { Download.get(f, dir) } }.exceptionOrNull() as UpdateStopped).message!!

    @Test fun `downloads once and clears what is old`() {
        File(dir, "Lifora-old.apk").writeText("old"); serve(bytes)
        val said = ArrayList<Int>()
        val got = runBlocking { Download.get(file(), dir) { said += it } }
        assertArrayEquals(bytes, got.readBytes()); assertEquals(100, said.last()); assertEquals(listOf("Lifora.apk"), dir.list()!!.toList())
        runBlocking { Download.get(file(), dir) }; assertEquals("not a second time", 1, asked.size)
    }

    @Test fun `a changed file is thrown away`() {
        serve(bytes.copyOf().also { it[5] = 99 }); assertTrue("damaged" in stopped(file())); assertEquals(0, dir.list()!!.size)
        serve(bytes + 1); assertTrue("longer than it should be", runCatching { runBlocking { Download.get(file(hash = "b".repeat(64)), dir) } }.isFailure); assertEquals(0, dir.list()!!.size)
    }

    @Test fun `goes on where it broke off`() {
        serve(bytes.copyOf(100_000)); assertTrue("stopped" in stopped(file())); assertEquals(100_000, File(dir, "Lifora.apk.part").length())
        serve(bytes.copyOfRange(100_000, bytes.size), 206)
        assertArrayEquals(bytes, runBlocking { Download.get(file(), dir) }.readBytes()); assertEquals("bytes=100000-", asked.last().getHeader("Range"))
    }

    @Test fun `a server that starts over is fine too`() {
        File(dir, "Lifora.apk.part").writeBytes(ByteArray(50)); serve(bytes)
        assertArrayEquals(bytes, runBlocking { Download.get(file(), dir) }.readBytes())
    }

    @Test fun `a name cannot leave its folder`() { serve(bytes); assertEquals(dir, runBlocking { Download.get(file("../../evil.apk"), dir) }.parentFile) }
}
