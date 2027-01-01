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
    private fun look(than: String, prefix: String = "v", tests: Boolean = false, end: String = ".apk") = runBlocking { Releases(home).newer(prefix, than, tests) { n -> n.firstOrNull { it.endsWith(end) } } }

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

    /** A page like that of test-3.14.1, for all three apps. */
    private fun testPage(android: String, computer: String, iphone: String) = release("test-$android", ""","prerelease":true""", "Lifora-$computer-test-Linux.deb", "Lifora-$computer-test-Mac-Intel.dmg", "Lifora-$computer-test-Windows.exe", "Lifora-$iphone-test-iPhone.ipa", "Lifora-$android-test.apk")

    @Test fun `test versions only for those who want them, each app with its own number`() {
        tags("v", "v3.14.0"); tags("computer-", "computer-1.12.0"); tags("iphone-", "iphone-1.9.0"); tags("test-", "test-3.9.1", "test-3.14.1"); testPage("3.14.1", "1.12.1", "1.9.1")
        assertNull("not asked for", look("3.14.0")); assertTrue("nor is GitHub asked about them", asked.none { "test-" in it.path!! })
        val phone = look("3.14.0", tests = true)!!
        assertTrue(phone.test); assertEquals("3.14.1", phone.version); assertEquals("Lifora-3.14.1-test.apk", phone.file!!.name)
        val pc = look("1.12.0", "computer-", true, "Windows.exe")!!
        assertEquals("1.12.1", pc.version); assertEquals("Lifora-1.12.1-test-Windows.exe", pc.file!!.name)
        val iphone = look("1.9.0", "iphone-", true, "none")!!
        assertEquals("1.9.1", iphone.version); assertNull(iphone.file)
        assertNull("this one is the newest", look("1.12.1", "computer-", true, "Windows.exe"))
    }

    @Test fun `an official version as new as the test version wins`() {
        tags("test-", "test-3.14.1"); testPage("3.14.1", "1.12.1", "1.9.1"); tags("v", "v3.15.0"); release("v3.15.0", "", "Lifora-3.15.0.apk")
        for (tests in listOf(true, false)) look("3.14.1", tests = tests)!!.let { assertEquals("3.15.0", it.version); assertFalse(it.test) }
        // somebody behind both gets the newer one
        tags("test-", "test-3.16.0"); testPage("3.16.0", "1.14.0", "1.11.0"); assertEquals("3.16.0", look("3.14.0", tests = true)!!.version)
        tags("test-", "test-3.15.0"); testPage("3.15.0", "1.13.0", "1.10.0"); assertFalse(look("3.14.0", tests = true)!!.test)
    }

    @Test fun `a test version that leaves this app out, a draft and one without its mark are passed over`() {
        tags("v", "v3.14.0"); tags("test-", "test-3.14.1", "test-3.14.2", "test-3.14.3"); testPage("3.14.1", "1.12.1", "1.9.1")
        release("test-3.14.2", ""","prerelease":true""", "Lifora-1.12.2-test-Windows.exe"); release("test-3.14.3", "", "Lifora-3.14.3-test.apk")
        assertEquals("3.14.1", look("3.14.0", tests = true)!!.version)
        assertNull(Versions.ofTest("Lifora-3.14.0.apk", "v")); assertNull(Versions.ofTest("Lifora-3..1-test.apk", "v")); assertNull(Versions.ofTest("Lifora-3.14.1-test.apk", "computer-"))
    }

    @Test fun `trouble with the test versions does not hide an official one`() {
        tags("v", "v3.15.0"); release("v3.15.0", "", "a.apk"); answers["/repo/git/matching-refs/tags/test-"] = MockResponse().setResponseCode(403)
        assertEquals("3.15.0", look("3.14.0", tests = true)!!.version)
        assertTrue(runCatching { look("3.15.0", tests = true) }.isFailure)
    }

    @Test fun `nothing is offered while the file for this device is still to come`() {
        tags("computer-", "computer-2.0.0"); release("computer-2.0.0", "", "Lifora-2.0.0-Windows.exe")
        fun mac() = runBlocking { Releases(home).newer("computer-", "1.0.0") { n -> n.firstOrNull { it.endsWith("Mac-Intel.dmg") } ?: throw FileComesLater() } }
        assertNull(mac())
        release("computer-2.0.0", "", "Lifora-2.0.0-Windows.exe", "Lifora-2.0.0-Mac-Intel.dmg")
        assertEquals("Lifora-2.0.0-Mac-Intel.dmg", mac()!!.file!!.name)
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
