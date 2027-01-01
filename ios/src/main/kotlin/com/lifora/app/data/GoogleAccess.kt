@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.data

import com.lifora.app.platform.DEVICE
import com.lifora.app.core.LiforaJson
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
    /** A token for the two files shared with Social Link. Only Lifora Test for Android has them so far (docs/TOGETHER.md). */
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
        if (!clientId.endsWith(CLIENT_END)) throw ApiError(501, "Google sign-in is not set up for this version of Lifora yet. You can use Lifora on this $DEVICE meanwhile.")
        val scheme = "com.googleusercontent.apps." + clientId.removeSuffix(CLIENT_END)
        val back = "$scheme:/signin"
        val verifier = random(); val state = random()
        val url = "https://accounts.google.com/o/oauth2/v2/auth".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId).addQueryParameter("redirect_uri", back).addQueryParameter("response_type", "code").addQueryParameter("scope", if (calendar) "$SCOPE $CALENDAR" else SCOPE)
            .addQueryParameter("state", state).addQueryParameter("code_challenge", challenge(verifier)).addQueryParameter("code_challenge_method", "S256")
            .apply { if (email != null) addQueryParameter("login_hint", email) else addQueryParameter("prompt", "select_account") }.build().toString()
        val answer = CompletableDeferred<String?>()
        val s = ASWebAuthenticationSession(NSURL.URLWithString(url)!!, scheme) { to, _ -> answer.complete(to?.absoluteString) }
        s.presentationContextProvider = anchor
        page = s
        try {
            if (!s.start()) throw ApiError(500, "Could not start signing in. Please try again.")
            val q = params(answer.await().orEmpty().substringAfter('?', "").substringBefore('#'))
            val code = q["code"]
            if (code == null || q["state"] != state) throw ApiError(ApiError.CANCELLED, "Google Drive was not connected.")
            val o = post(mapOf("client_id" to clientId, "code" to code, "code_verifier" to verifier, "grant_type" to "authorization_code", "redirect_uri" to back))
            // Google's page has a tick box for the folder; without it nothing can be saved
            if (SCOPE !in o.text("scope").split(' ')) throw ApiError(403, "Lifora was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
            return tokens(o, o.text("refresh_token").ifEmpty { throw ApiError(500, "Google did not answer as expected. Please try again.") }).also { fresh = it }.access
        } finally {
            if (!answer.isCompleted) s.cancel()
            page = null
        }
    }

    override fun keep() { fresh?.let { now = it; swift?.saveKey(it.refresh) }; fresh = null }
    override fun drop() { fresh = null }
    override suspend fun leave() { now = null; fresh = null; swift?.saveKey(null) }

    override suspend fun token(email: String): String {
        val t = fresh ?: now
        if (t != null && t.until > System.currentTimeMillis()) return t.access
        val key = t?.refresh ?: swift?.readKey() ?: throw ApiError.signIn()
        val o = post(mapOf("client_id" to clientId, "refresh_token" to key, "grant_type" to "refresh_token"))
        return tokens(o, o.text("refresh_token").ifEmpty { key }).also { if (fresh != null) fresh = it else { now = it; if (it.refresh != key) swift?.saveKey(it.refresh) } }.access
    }

    override suspend fun calendarToken(email: String): String {
        val t = token(email)
        if ((fresh ?: now)?.calendar == false) throw ApiError.signIn()
        return t
    }

    override suspend fun forget(token: String) {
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
