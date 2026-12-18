package com.lifora.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * The two Google hand-offs to the system browser (docs/GOOGLE_SIGNIN.md):
 *  - "Continue with Google" on the sign-in screen, and
 *  - "Connect" for Google Calendar in Settings.
 * The browser comes back through the `lifora://` link, which MainActivity turns into a LaunchRequest.
 */
class GoogleAuth(context: Context, private val api: Api, private val open: (Uri) -> Boolean = { uri -> openInBrowser(context, uri) }) {
    private val prefs = context.getSharedPreferences("lifora.oauth", Context.MODE_PRIVATE)

    /** Starts Google sign-in in the browser. Returns false when no browser could be opened. */
    fun startSignIn(): Boolean {
        val verifier = Pkce.newVerifier()
        prefs.edit().putString("verifier", verifier).putLong("at", System.currentTimeMillis()).apply()
        return open(Uri.parse(signInUrl(api, Pkce.challenge(verifier))))
    }

    /** The verifier saved by [startSignIn], once (null when there is none or it is older than 15 minutes). */
    fun takeVerifier(): String? {
        val v = prefs.getString("verifier", null)
        val at = prefs.getLong("at", 0)
        prefs.edit().clear().apply()
        return v?.takeIf { System.currentTimeMillis() - at < 15 * 60_000 }
    }

    /** Starts connecting Google Calendar: gets a ticket (needs the person to be signed in) and opens the browser. */
    suspend fun startConnect(): Boolean = open(Uri.parse(connectUrl(api, api.googleConnectTicket())))

    companion object {
        /**
         * Shows "Continue with Google" on the sign-in screen. The website has no Google sign-in (only Google Calendar), so the server
         * endpoints this needs do not exist yet; turn this on once the server change in docs/GOOGLE_SIGNIN.md is deployed.
         */
        const val SIGN_IN_ENABLED = false

        fun signInUrl(api: Api, challenge: String) = api.url("/api/auth/google/start?challenge=" + URLEncoder.encode(challenge, "UTF-8"))
        fun connectUrl(api: Api, ticket: String) = api.url("/api/google/connect?app=1&ticket=" + URLEncoder.encode(ticket, "UTF-8"))

        fun openInBrowser(context: Context, uri: Uri): Boolean =
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}

/** PKCE (RFC 7636, method S256): the code the browser brings back is only good together with the secret this phone kept. */
object Pkce {
    fun newVerifier(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
    fun challenge(verifier: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}
