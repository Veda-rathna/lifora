@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.data

import com.lifora.app.platform.DEVICE
import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Together
import com.lifora.app.platform.SwiftParts
import com.lifora.app.platform.info
import com.lifora.app.platform.window
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.Foundation.NSURL
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault
import platform.UIKit.UIWindow
import platform.darwin.NSObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.io.encoding.Base64

/** Permission from Google to use Lifora's own hidden folder in the person's Drive. */
interface GoogleAccess {
    /** Google's page over the app; returns a token once they agreed. [email]: the account to use again; null lets them pick one. [calendar]: ask for Google Calendar as well. */
    suspend fun signIn(email: String?, calendar: Boolean = false): String
    /** The account of the last [signIn] is in use now: its key is kept. */
    fun keep()
    /** The last [signIn] came to nothing: forget it, the key from before stays. */
    fun drop()
    /** Forgets the key (sign out). The permission itself stays: Google keeps one for all of Lifora, so taking it back would sign out the other devices too. */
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
 * Google's way for apps on an iPhone (https://developers.google.com/identity/protocols/oauth2/native-app): the iPhone's own sign-in window shows Google's page,
 * and only this app gets its answer, which is worth nothing without a secret made for this one sign-in (PKCE). A client of the type "iOS" has no password of its
 * own. What stays is one key (refresh token), in the Keychain. The client's id is in the Info.plist (docs/IPHONE.md).
 */
class PhoneGoogle(private val swift: SwiftParts?, private val clientId: String = info("LiforaGoogleClientID"), private val tokenUrl: String = "https://oauth2.googleapis.com/token") : GoogleAccess {
    /** [calendar]: may be used for Google Calendar; also true when Google does not say */
    private class Tokens(val access: String, val until: Long, val refresh: String, val calendar: Boolean)
    /** in use, and from a sign-in that is not finished yet */
    private var now: Tokens? = null
    private var fresh: Tokens? = null
    /** kept while its window is open */
    private var page: ASWebAuthenticationSession? = null

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

    private class Anchor : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor = window() ?: UIWindow()
    }

    /** The iPhone keeps only a weak hold of it. */
    private val anchor = Anchor()

    override suspend fun signIn(email: String?, calendar: Boolean): String {
        val (_, o) = ask(email, if (calendar) "$SCOPE $CALENDAR" else SCOPE)
        // Google's page has a tick box for the folder; without it nothing can be saved
        if (SCOPE !in o.text("scope").split(' ')) throw ApiError(403, "Lifora was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return tokens(o, refreshOf(o)).also { fresh = it }.access
    }

    private fun refreshOf(o: JsonObject) = o.text("refresh_token").ifEmpty { throw ApiError(500, "Google did not answer as expected. Please try again.") }

    /** Google's page for [scopes]: what its address said at the end, and the answer with the tokens. */
    private suspend fun ask(email: String?, scopes: String, more: Map<String, String> = emptyMap()): Pair<Map<String, String>, JsonObject> {
        if (!clientId.endsWith(CLIENT_END)) throw ApiError(501, "Google sign-in is not set up for this version of Lifora yet. You can use Lifora on this $DEVICE meanwhile.")
        val scheme = "com.googleusercontent.apps." + clientId.removeSuffix(CLIENT_END)
        val back = "$scheme:/signin"
        val verifier = random(); val state = random()
        val url = "https://accounts.google.com/o/oauth2/v2/auth".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId).addQueryParameter("redirect_uri", back).addQueryParameter("response_type", "code").addQueryParameter("scope", scopes)
            .addQueryParameter("state", state).addQueryParameter("code_challenge", challenge(verifier)).addQueryParameter("code_challenge_method", "S256")
            .apply { if (email != null) addQueryParameter("login_hint", email) else addQueryParameter("prompt", "select_account"); for ((k, v) in more) addQueryParameter(k, v) }.build().toString()
        val answer = CompletableDeferred<String?>()
        val s = ASWebAuthenticationSession(NSURL.URLWithString(url)!!, scheme) { to, _ -> answer.complete(to?.absoluteString) }
        s.presentationContextProvider = anchor
        page = s
        try {
            if (!s.start()) throw ApiError(500, "Could not start signing in. Please try again.")
            val q = params(answer.await().orEmpty().substringAfter('?', "").substringBefore('#'))
            val code = q["code"]
            if (code == null || q["state"] != state) throw ApiError(ApiError.CANCELLED, "Google Drive was not connected.")
            return q to post(mapOf("client_id" to clientId, "code" to code, "code_verifier" to verifier, "grant_type" to "authorization_code", "redirect_uri" to back))
        } finally {
            if (!answer.isCompleted) s.cancel()
            page = null
        }
    }

    override fun keep() { fresh?.let { now = it; save(it.refresh) }; fresh = null }
    override fun drop() { fresh = null }
    override suspend fun leave() { now = null; fresh = null; shared = null; freshShared = null; swift?.saveKey(null) }

    // The key for the files shared with Social Link stands behind the main one in the Keychain; Google's keys have no spaces in them
    private var shared: Tokens? = null
    private var freshShared: Tokens? = null
    /** Both keys, looked up once. */
    private fun kept(): List<String> = swift?.readKey().orEmpty().split(' ').filter { it.isNotEmpty() }
        .also { l -> if (l.isNotEmpty()) { read = true; if (shared == null) shared = l.getOrNull(1)?.let { Tokens("", 0, it, false) } } }
    private var read = false
    private fun sharedKey(): Tokens? = shared ?: if (read || !Together.on) null else { kept(); shared }
    private fun save(main: String) { swift?.saveKey(listOfNotNull(main, shared?.refresh).joinToString(" ")) }

    override suspend fun allowShared(email: String, files: List<String>): Pair<String, List<String>> {
        val (q, o) = ask(email, SHARED, mapOf("prompt" to "consent") + if (files.isEmpty()) emptyMap() else mapOf("trigger_onepick" to "true", "allow_multiple" to "true", "file_ids" to files.joinToString(",")))
        if (SHARED !in o.text("scope").split(' ')) throw ApiError(403, "Lifora was not allowed to use the shared files. Try again and leave that box ticked.")
        val t = tokens(o, refreshOf(o)).also { freshShared = it }
        return t.access to q["picked_file_ids"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
    override fun keepShared() {
        shared = freshShared ?: return
        freshShared = null
        (now?.refresh ?: kept().firstOrNull())?.let(::save)
    }
    override suspend fun sharedToken(email: String): String {
        val t = sharedKey() ?: throw ApiError.signIn()
        if (t.until > System.currentTimeMillis()) return t.access
        val o = post(mapOf("client_id" to clientId, "refresh_token" to t.refresh, "grant_type" to "refresh_token"))
        return tokens(o, t.refresh).also { shared = it }.access
    }

    override suspend fun token(email: String): String {
        val t = fresh ?: now
        if (t != null && t.until > System.currentTimeMillis()) return t.access
        val key = t?.refresh ?: kept().firstOrNull() ?: throw ApiError.signIn()
        sharedKey() // or a new main key would be written without it
        val o = post(mapOf("client_id" to clientId, "refresh_token" to key, "grant_type" to "refresh_token"))
        return tokens(o, o.text("refresh_token").ifEmpty { key }).also { if (fresh != null) fresh = it else { now = it; if (it.refresh != key) save(it.refresh) } }.access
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

    private suspend fun post(fields: Map<String, String>): JsonObject = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().apply { for ((k, v) in fields) add(k, v) }.build()
        val (code, body) = try { http.newCall(Request.Builder().url(tokenUrl).post(form).build()).execute().use { it.code to it.body?.string().orEmpty() } } catch (_: IOException) { throw ApiError.offline() }
        val o = runCatching { LiforaJson.parseToJsonElement(body).jsonObject }.getOrNull()
        when {
            code in 200..299 -> o ?: JsonObject(emptyMap())
            // the permission was taken back, or ended (after 7 days while the Google project is in "Testing")
            o?.text("error") == "invalid_grant" -> throw ApiError.signIn()
            o?.text("error") in listOf("invalid_client", "unauthorized_client") -> throw ApiError(501, "Google does not know this version of Lifora. Your data on this $DEVICE is safe.")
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
        private const val CLIENT_END = ".apps.googleusercontent.com"
        private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun random() = ByteArray(32).also { b -> check(b.usePinned { SecRandomCopyBytes(kSecRandomDefault, b.size.convert(), it.addressOf(0)) } == 0) }.let(::url64)
        private fun url64(b: ByteArray) = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(b)
        internal fun challenge(verifier: String) = url64(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()))
        private fun params(q: String) = q.split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    }
}
