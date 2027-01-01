package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Together
import com.lifora.app.platform.BUILD
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.openOutside
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Permission from Google to use Lifora's own hidden folder in the person's Drive. */
interface GoogleAccess {
    /** Google's page in the person's own browser; returns a token once they agreed. [email]: the account to use again; null lets them pick one. [calendar]: ask for Google Calendar as well. */
    suspend fun signIn(email: String?, calendar: Boolean = false): String
    /** The account of the last [signIn] is in use now: its key is kept. */
    fun keep()
    /** The last [signIn] came to nothing: forget it, the key from before stays. */
    fun drop()
    /** Stops waiting for the browser. */
    fun cancel()
    /** Forgets the key (sign out). The permission itself stays: Google keeps one for all of Lifora, so taking it back would sign out the phone too. */
    suspend fun leave()
    /** A token for [email] without showing anything. Throws [ApiError.SIGN_IN] when the person has to agree again. */
    suspend fun token(email: String): String
    /** As [token], and it may be used for Lifora's calendar. Throws [ApiError.SIGN_IN] when the person has not allowed that on this device. */
    suspend fun calendarToken(email: String): String
    /**
     * Google's page for the two files shared with Social Link (docs/TOGETHER.md): the permission alone, or with the ids of the files to pick. That permission is asked for alone, as
     * Google takes no other one together with its file page. Returns a token, to see whose account it is before [keepShared], and the ids that were picked.
     */
    suspend fun allowShared(email: String, files: List<String>): Pair<String, List<String>> = throw ApiError.signIn()
    /** The account of the last [allowShared] is the right one. */
    fun keepShared() {}
    /** A token for these two files. Throws [ApiError.SIGN_IN] when the person has not allowed that on this device. */
    suspend fun sharedToken(email: String): String = throw ApiError.signIn()
    /** Google refused [token]: the next one must be new. */
    suspend fun forget(token: String)
}

/**
 * Google's way for programs on a computer (https://developers.google.com/identity/protocols/oauth2/native-app): the normal browser shows Google's page, and
 * its answer comes back to a small listener that exists only on this computer and only while signing in. Nobody else can use that answer: it needs a
 * secret made for this one sign-in (PKCE). What stays is one key (refresh token), in the system's own protected store ([SecretStore]).
 */
class DesktopGoogle(
    private val secrets: SecretStore,
    private val clientId: String,
    private val clientSecret: String,
    private val authUrl: String = "https://accounts.google.com/o/oauth2/v2/auth",
    private val tokenUrl: String = "https://oauth2.googleapis.com/token",
    private val browse: (String) -> Boolean = ::openOutside,
) : GoogleAccess {
    constructor(ctx: PlatformContext) : this(SecretStore.ofSystem(ctx), BUILD.getProperty("clientId", ""), BUILD.getProperty("clientSecret", ""))

    /** [calendar]: may be used for Google Calendar; also true when Google does not say */
    private class Tokens(val access: String, val until: Long, val refresh: String, val calendar: Boolean)
    /** in use, and from a sign-in that is not finished yet */
    @Volatile private var now: Tokens? = null
    @Volatile private var fresh: Tokens? = null
    @Volatile private var waiting: CompletableDeferred<Map<String, String>>? = null

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

    override suspend fun signIn(email: String?, calendar: Boolean): String {
        val (_, o) = ask(email, if (calendar) "$SCOPE $CALENDAR" else SCOPE)
        // Google's page has a tick box for the folder; without it nothing can be saved
        if (SCOPE !in o.text("scope").split(' ')) throw ApiError(403, "Lifora was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return tokens(o, refreshOf(o)).also { fresh = it }.access
    }

    private fun refreshOf(o: JsonObject) = o.text("refresh_token").ifEmpty { throw ApiError(500, "Google did not answer as expected. Please try again.") }

    /** Google's page for [scopes]: what its address said at the end, and the answer with the tokens. */
    private suspend fun ask(email: String?, scopes: String, more: Map<String, String> = emptyMap()): Pair<Map<String, String>, JsonObject> {
        if (clientId.isBlank()) throw ApiError(501, "Google sign-in is not set up for this version of Lifora yet. You can use Lifora on this computer meanwhile.")
        val verifier = random(); val state = random()
        val answer = CompletableDeferred<Map<String, String>>()
        waiting?.cancel(); waiting = answer
        val server = try { HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0) } catch (_: IOException) { throw ApiError(500, "Could not start signing in. Please try again.") }
        try {
            server.createContext("/") { x ->
                val q = params(x.requestURI.rawQuery.orEmpty())
                // anything else that knocks (a second tab, another program) is not the answer
                val ours = x.requestURI.path == "/" && q["state"] == state && ("code" in q || "error" in q)
                val page = (if (!ours) "Nothing to see here." else if ("code" in q) "Lifora is connected. You can close this page and go back to Lifora." else "Google Drive was not connected. You can close this page.")
                    .let { "<!doctype html><meta charset=utf-8><title>Lifora</title><body style=\"font:18px system-ui;background:#151517;color:#f2f2f3;display:grid;place-items:center;height:90vh;margin:0 24px;text-align:center\"><p>$it" }.toByteArray()
                x.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                x.responseHeaders.add("Cache-Control", "no-store")
                x.sendResponseHeaders(if (ours) 200 else 404, page.size.toLong())
                x.responseBody.use { it.write(page) }
                if (ours) answer.complete(q)
            }
            server.start()
            val back = "http://127.0.0.1:${server.address.port}"
            val url = authUrl.toHttpUrl().newBuilder()
                .addQueryParameter("client_id", clientId).addQueryParameter("redirect_uri", back).addQueryParameter("response_type", "code").addQueryParameter("scope", scopes)
                .addQueryParameter("code_challenge", challenge(verifier)).addQueryParameter("code_challenge_method", "S256").addQueryParameter("state", state)
                .addQueryParameter("access_type", "offline").addQueryParameter("prompt", if (email == null) "select_account consent" else "consent")
                .apply { if (email != null) addQueryParameter("login_hint", email); for ((k, v) in more) addQueryParameter(k, v) }.build().toString()
            if (!withContext(Dispatchers.IO) { browse(url) }) throw ApiError(500, "Could not open your browser. Open it once and try again.")
            val q = try { withTimeout(SIGN_IN_MS) { answer.await() } }
            catch (_: TimeoutCancellationException) { throw ApiError(ApiError.CANCELLED, "Google Drive was not connected.") }
            val code = q["code"] ?: throw ApiError(ApiError.CANCELLED, "Google Drive was not connected.")
            return q to post(tokenUrl, mapOf("client_id" to clientId, "client_secret" to clientSecret, "code" to code, "code_verifier" to verifier, "grant_type" to "authorization_code", "redirect_uri" to back))
        } catch (e: CancellationException) {
            // cancel() here, or the whole app closing
            if (answer.isCancelled) throw ApiError(ApiError.CANCELLED, "Google Drive was not connected.") else throw e
        } finally {
            if (waiting === answer) waiting = null
            // a moment for the page's last bytes, away from the screen's thread
            Thread { server.stop(1) }.apply { isDaemon = true }.start()
        }
    }

    /** One after the other and not on the screen's thread: a Linux keyring may first ask for its password. */
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "google-key") }
    private fun store(key: String?) = writer.submit { runCatching { secrets.write(key) } }

    // The key for the files shared with Social Link stands behind the main one in the same protected place; Google's keys have no spaces in them
    @Volatile private var shared: Tokens? = null
    @Volatile private var freshShared: Tokens? = null
    private fun storeBoth(main: String?) = store(if (main == null) null else listOfNotNull(main, shared?.refresh).joinToString(" "))
    /** Both keys, as they were kept. Looked up once: some systems ask the person each time. */
    private suspend fun kept(): List<String> = withContext(Dispatchers.IO) { secrets.read() }.orEmpty().split(' ').filter { it.isNotEmpty() }
        .also { l -> if (l.isNotEmpty()) { read = true; if (shared == null) shared = l.getOrNull(1)?.let { Tokens("", 0, it, false) } } }
    @Volatile private var read = false
    private suspend fun sharedKey(): Tokens? = shared ?: if (read || !Together.on) null else { kept(); shared }

    override suspend fun allowShared(email: String, files: List<String>): Pair<String, List<String>> {
        val (q, o) = ask(email, SHARED, if (files.isEmpty()) emptyMap() else mapOf("trigger_onepick" to "true", "allow_multiple" to "true", "file_ids" to files.joinToString(",")))
        if (SHARED !in o.text("scope").split(' ')) throw ApiError(403, "Lifora was not allowed to use the shared files. Try again and leave that box ticked.")
        val t = tokens(o, refreshOf(o)).also { freshShared = it }
        return t.access to q["picked_file_ids"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
    override fun keepShared() {
        val new = freshShared ?: return
        shared = new; freshShared = null
        val main = now?.refresh
        writer.submit { runCatching { (main ?: secrets.read()?.substringBefore(' '))?.let { secrets.write("$it ${new.refresh}") } } }
    }
    override suspend fun sharedToken(email: String): String {
        val t = sharedKey() ?: throw ApiError.signIn()
        if (t.until > System.currentTimeMillis()) return t.access
        val o = post(tokenUrl, mapOf("client_id" to clientId, "client_secret" to clientSecret, "refresh_token" to t.refresh, "grant_type" to "refresh_token"))
        return tokens(o, t.refresh).also { shared = it }.access
    }

    override fun cancel() { waiting?.cancel() }
    override fun keep() { fresh?.let { now = it; storeBoth(it.refresh) }; fresh = null }
    override fun drop() { fresh = null }

    override suspend fun leave() {
        now = null; fresh = null; shared = null; freshShared = null
        withContext(Dispatchers.IO) { store(null).get() }
    }

    override suspend fun token(email: String): String {
        val t = fresh ?: now
        if (t != null && t.until > System.currentTimeMillis()) return t.access
        val key = t?.refresh ?: kept().firstOrNull() ?: throw ApiError.signIn()
        sharedKey() // or a new main key would be written without it
        val o = post(tokenUrl, mapOf("client_id" to clientId, "client_secret" to clientSecret, "refresh_token" to key, "grant_type" to "refresh_token"))
        return tokens(o, o.text("refresh_token").ifEmpty { key }).also { if (fresh != null) fresh = it else { now = it; if (it.refresh != key) storeBoth(it.refresh) } }.access
    }

    override suspend fun calendarToken(email: String): String {
        val t = token(email)
        if ((fresh ?: now)?.calendar == false) throw ApiError.signIn()
        return t
    }

    override suspend fun forget(token: String) {
        shared?.let { if (it.access == token) shared = Tokens("", 0, it.refresh, it.calendar) }
        now?.let { if (it.access == token) now = Tokens("", 0, it.refresh, it.calendar) }
        fresh?.let { if (it.access == token) fresh = Tokens("", 0, it.refresh, it.calendar) }
    }

    /** used a minute less than Google says, so it does not end on the way */
    private fun tokens(o: JsonObject, refresh: String) =
        Tokens(o.text("access_token").ifEmpty { throw ApiError.offline() }, System.currentTimeMillis() + ((o.text("expires_in").toLongOrNull() ?: 3600) - 60) * 1000, refresh, o.text("scope").let { it.isEmpty() || CALENDAR in it.split(' ') })

    private suspend fun post(url: String, fields: Map<String, String>): JsonObject = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().apply { for ((k, v) in fields) if (v.isNotEmpty()) add(k, v) }.build()
        val (code, body) = try { http.newCall(Request.Builder().url(url).post(form).build()).execute().use { it.code to it.body?.string().orEmpty() } } catch (_: IOException) { throw ApiError.offline() }
        val o = runCatching { LiforaJson.parseToJsonElement(body).jsonObject }.getOrNull()
        when {
            code in 200..299 -> o ?: JsonObject(emptyMap())
            // the permission was taken back, or ended (after 7 days while the Google project is in "Testing")
            o?.text("error") == "invalid_grant" -> throw ApiError.signIn()
            o?.text("error") in listOf("invalid_client", "unauthorized_client") -> throw ApiError(501, "Google does not know this version of Lifora. Your data on this computer is safe.")
            o == null -> throw ApiError.offline() // not Google: a Wi-Fi sign-in page, a proxy
            else -> throw ApiError(code, "Google did not answer as expected ($code). Please try again.")
        }
    }

    companion object {
        /** Only Lifora's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        /** Only files Lifora makes, or the person picks for it on Google's own page. For the two files shared with Social Link. */
        const val SHARED = "https://www.googleapis.com/auth/drive.file"
        /** Making calendars of its own and filling them. It does not open any other calendar of the person, not even for reading. */
        const val CALENDAR = "https://www.googleapis.com/auth/calendar.app.created"
        private const val SIGN_IN_MS = 10 * 60_000L
        private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun random() = ByteArray(32).also { SecureRandom().nextBytes(it) }.let(::url64)
        private fun url64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        internal fun challenge(verifier: String) = url64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        private fun params(q: String) = q.split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    }
}
