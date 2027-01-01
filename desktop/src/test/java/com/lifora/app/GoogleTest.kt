package com.lifora.app

import com.lifora.app.data.ApiError
import com.lifora.app.data.DesktopGoogle
import com.lifora.app.data.PrivateFile
import com.lifora.app.data.SecretStore
import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.PlatformContext
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** Signing in with Google on a computer, against a pretend Google on this machine. */
class GoogleTest {
    private class Memory : SecretStore { @Volatile var key: String? = null; @Volatile var reads = 0; override fun read() = key.also { reads++ }; override fun write(secret: String?) { key = secret } }

    private val store = Memory()
    private val asked = mutableListOf<Map<String, String>>()
    private var answer: (Map<String, String>) -> Pair<Int, String> = { 200 to """{"access_token":"a${asked.size}","expires_in":3600,"refresh_token":"r1","scope":"openid ${DesktopGoogle.SCOPE}"}""" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/token") { x ->
            val f = String(x.requestBody.readBytes()).split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            asked += f
            val (code, body) = answer(f)
            x.sendResponseHeaders(code, body.length.toLong()); x.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }
    private lateinit var page: HttpUrl
    private fun google(browser: (HttpUrl) -> Unit = { agree(it) }, id: String = "client") = DesktopGoogle(store, id, "secret", "https://google.test/auth", "http://127.0.0.1:${server.address.port}/token") { page = it.toHttpUrl(); browser(page); true }

    private fun get(u: String): Int = (URI(u).toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).responseCode
    private fun back(p: HttpUrl, q: String) = get(p.queryParameter("redirect_uri") + "/?" + q)
    private fun agree(p: HttpUrl) { assertEquals(200, back(p, "state=${p.queryParameter("state")}&code=c1")) }
    private fun error(f: suspend () -> Unit): Int = runBlocking { try { f(); -1 } catch (e: ApiError) { e.status } }
    private fun eventually(f: () -> Boolean) { repeat(200) { if (f()) return; Thread.sleep(10) }; assertTrue(f()) }

    @After fun stop() = server.stop(0)

    @Test fun signsInWithProofAndKeepsTheKeyOnlyWhenTold() = runBlocking {
        val g = google()
        assertEquals("a1", g.signIn(null))
        assertEquals(DesktopGoogle.SCOPE, page.queryParameter("scope"))
        assertEquals("S256", page.queryParameter("code_challenge_method"))
        assertEquals("offline", page.queryParameter("access_type"))
        assertTrue(page.queryParameter("redirect_uri")!!.startsWith("http://127.0.0.1:"))
        // what Google gets proves it was this program that asked
        assertEquals(page.queryParameter("code_challenge"), DesktopGoogle.challenge(asked[0].getValue("code_verifier")))
        assertEquals("c1", asked[0]["code"]); assertEquals(page.queryParameter("redirect_uri"), asked[0]["redirect_uri"])
        Thread.sleep(50); assertNull(store.key)
        g.keep(); eventually { store.key == "r1" }
        assertEquals("a1", g.token("x")); assertEquals(1, asked.size)
    }

    @Test fun aDroppedSignInLeavesTheOldKey() = runBlocking {
        store.key = "old"
        val g = google(); g.signIn("a@b.c"); assertEquals("a@b.c", page.queryParameter("login_hint")); g.drop()
        g.token("x"); assertEquals("old", asked.last()["refresh_token"])
    }

    @Test fun strangersCannotAnswer() = runBlocking {
        val g = google({ p -> assertEquals(404, back(p, "state=wrong&code=evil")); assertEquals(404, back(p, "code=evil")); agree(p) })
        g.signIn(null); assertEquals("c1", asked.single()["code"])
    }

    @Test fun sayingNoOrClosingIsCancelled() {
        assertEquals(ApiError.CANCELLED, error { google({ back(it, "state=${it.queryParameter("state")}&error=access_denied") }).signIn(null) })
        runBlocking {
            val g = google({})
            val s = async { error { g.signIn(null) } }
            while (!::page.isInitialized || page.queryParameter("state") == null) delay(5)
            delay(100); g.cancel(); assertEquals(ApiError.CANCELLED, s.await())
        }
    }

    @Test fun theFolderBoxMustBeTicked() {
        answer = { 200 to """{"access_token":"a","refresh_token":"r","scope":"openid"}""" }
        assertEquals(403, error { google().signIn(null) }); assertNull(store.key)
    }

    @Test fun theCalendarIsAskedForOnlyWhenWantedAndMayBeRefused() = runBlocking {
        val g = google()
        g.signIn(null); g.keep()
        assertFalse(page.queryParameter("scope")!!.contains("calendar")); assertEquals(ApiError.SIGN_IN, error { g.calendarToken("x") })
        // the box for the calendar was left empty: Drive works, the calendar does not
        g.signIn("x", calendar = true); g.keep()
        assertEquals("${DesktopGoogle.SCOPE} ${DesktopGoogle.CALENDAR}", page.queryParameter("scope"))
        assertEquals(ApiError.SIGN_IN, error { g.calendarToken("x") }); g.token("x")
        answer = { 200 to """{"access_token":"c","expires_in":3600,"refresh_token":"r2","scope":"${DesktopGoogle.CALENDAR} ${DesktopGoogle.SCOPE}"}""" }
        g.signIn("x", calendar = true); g.keep(); assertEquals("c", g.calendarToken("x"))
        // and after a restart, from the key alone
        eventually { store.key == "r2" }; assertEquals("c", google().calendarToken("x"))
    }

    @Test fun theFilesSharedWithSocialLinkHaveAKeyOfTheirOwn() = runBlocking {
        fun says(scope: String, key: String) { answer = { f -> 200 to """{"access_token":"a${asked.size}","expires_in":3600,${if (f["grant_type"] == "refresh_token") "" else "\"refresh_token\":\"$key\","}"scope":"$scope"}""" } }
        val g = google({ p -> assertEquals(200, back(p, "state=${p.queryParameter("state")}&code=c1" + if (p.queryParameter("trigger_onepick") == null) "" else "&picked_file_ids=f1,f2")) })
        says(DesktopGoogle.SCOPE, "main"); g.signIn(null); g.keep(); eventually { store.key == "main" }
        assertEquals(ApiError.SIGN_IN, error { g.sharedToken("a@b.c") })
        says(DesktopGoogle.SHARED, "shared")
        val (token, picked) = g.allowShared("a@b.c", listOf("f1", "f2"))
        assertEquals("asked for alone, or Google shows no file page", DesktopGoogle.SHARED, page.queryParameter("scope"))
        assertEquals("f1,f2", page.queryParameter("file_ids")); assertEquals(listOf("f1", "f2"), picked); assertEquals("a@b.c", page.queryParameter("login_hint"))
        assertEquals("not used before the account is checked", ApiError.SIGN_IN, error { g.sharedToken("a@b.c") })
        g.keepShared(); assertEquals(token, g.sharedToken("a@b.c")); eventually { store.key == "main shared" }
        // the next start knows both, and each goes its own way
        val later = google()
        later.sharedToken("a@b.c"); assertEquals("shared", asked.last()["refresh_token"])
        later.token("a@b.c"); assertEquals("main", asked.last()["refresh_token"])
        says(DesktopGoogle.SCOPE, "main2"); later.signIn("a@b.c"); later.keep(); eventually { store.key == "main2 shared" }
        later.leave(); assertNull(store.key); assertEquals(ApiError.SIGN_IN, error { later.sharedToken("a@b.c") })
    }

    @Test fun withoutSocialLinkTheKeyIsReadOnceAStart() = runBlocking {
        store.key = "main"; answer = { 200 to """{"access_token":"a${asked.size}","expires_in":1}""" }
        val g = google(); repeat(3) { g.token("a@b.c") }
        assertEquals(3, asked.size); assertEquals("some systems ask the person each time", 1, store.reads); assertEquals(ApiError.SIGN_IN, error { g.sharedToken("a@b.c") }); assertEquals(1, store.reads)
    }

    @Test fun theTestVersionHasItsOwnPlace() {
        assertEquals("this is not Lifora Test", false, com.lifora.app.platform.LAB)
        assertTrue(com.lifora.app.platform.PlatformContext.ofSystem(true).filesDir != com.lifora.app.platform.PlatformContext.ofSystem(false).filesDir)
    }

    @Test fun aNewTokenComesFromTheKey() = runBlocking {
        store.key = "k"
        answer = { 200 to """{"access_token":"new${asked.size}","expires_in":3600}""" }
        val g = google()
        assertEquals("new1", g.token("x")); assertEquals("refresh_token", asked[0]["grant_type"]); assertEquals("k", asked[0]["refresh_token"])
        g.forget("new1"); assertEquals("new2", g.token("x"))
        g.leave(); assertNull(store.key); assertEquals(ApiError.SIGN_IN, error { g.token("x") })
    }

    @Test fun troubleIsToldApart() {
        store.key = "k"
        answer = { 400 to """{"error":"invalid_grant"}""" }; assertEquals(ApiError.SIGN_IN, error { google().token("x") })
        answer = { 200 to "<html>Wi-Fi login" }; assertEquals(0, error { google().token("x") })
        answer = { 503 to "busy" }; assertEquals(0, error { google().token("x") })
        assertEquals("k", store.key)
        assertEquals(501, error { google(id = "").signIn(null) })
    }

    /** Windows: locked to the person's account. Linux: here the file that stands in for a missing keyring. */
    @Test fun theKeyIsKeptPrivately() {
        val dir = File(Files.createTempDirectory("lifora").toFile(), "sub")
        val f = File(dir, "google.key")
        val s = if (IS_WINDOWS) SecretStore.ofSystem(PlatformContext(dir)) else PrivateFile(f)
        s.write("one"); s.write("two"); assertEquals("two", s.read())
        if (IS_WINDOWS) assertFalse("two" in f.readText(Charsets.ISO_8859_1))
        else assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath())))
        s.write(null); assertNull(s.read()); assertFalse(f.exists())
    }
}
