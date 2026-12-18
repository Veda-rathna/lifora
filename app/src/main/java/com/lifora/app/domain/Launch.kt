package com.lifora.app.domain

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * What a link or launcher shortcut asks the app to open (the "?tab= &focus= &action= &view= &google=" parameters of
 * the web app, App.tsx takeUrl). [signInCode] / [signInError] come from the Google sign-in return link (docs/GOOGLE_SIGNIN.md).
 */
data class LaunchRequest(
    val tab: String? = null,
    val focus: String? = null,
    val action: String? = null,
    val voice: Boolean = false,
    val view: String? = null,
    val google: String? = null,
    val signInCode: String? = null,
    val signInError: String? = null,
) {
    /** The part for the main screen (everything except the sign-in return). */
    val forShell: LaunchRequest get() = copy(signInCode = null, signInError = null)
    val isSignIn: Boolean get() = signInCode != null || signInError != null
    val isEmpty: Boolean get() = this == LaunchRequest()

    /** The query string form (what is parked while signed out). */
    fun toQuery(): String = listOfNotNull(
        tab?.let { "tab" to it }, focus?.let { "focus" to it }, action?.let { "action" to it }, if (voice) "voice" to "1" else null,
        view?.let { "view" to it }, google?.let { "google" to it },
    ).joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
}

object Launch {
    /** Tabs a link may name (src/App.tsx `isTab`, plus the legacy "more"). */
    val TABS = listOf("home", "calendar", "tasks", "track", "assets", "money", "settings", "notifications", "more")

    /** Toast text for ?google=... (App.tsx GOOGLE_MSG). */
    val GOOGLE_MSG = mapOf(
        "connected" to "Google Calendar connected. Check what will sync, then start it.",
        "cancelled" to "Google Calendar was not connected.",
        "failed" to "Could not connect Google Calendar. Please try again.",
        "not-configured" to "Google sync is not set up on the server yet.",
    )
    fun googleMessage(code: String): String = GOOGLE_MSG[code] ?: "Google Calendar updated"

    /** Old links still say tab=more: that means Notifications, or Settings when focus=settings (App.tsx fromUrl). */
    fun tabOf(tab: String?, focus: String?): String? = when {
        tab == "more" -> if (focus == "settings") "settings" else "notifications"
        tab != null && tab in TABS -> tab
        else -> null
    }

    private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun params(query: String): Map<String, String> {
        var q = query.trim()
        q = q.substringBefore('#')
        if (q.contains('?')) q = q.substringAfter('?')
        return q.split('&').filter { it.isNotEmpty() }.associate { kv ->
            val i = kv.indexOf('=')
            if (i < 0) decode(kv) to "" else decode(kv.substring(0, i)) to decode(kv.substring(i + 1))
        }
    }

    /** Parses the web-style parameters. Null when nothing in them means anything to the app. */
    fun fromQuery(query: String?): LaunchRequest? {
        if (query.isNullOrBlank()) return null
        val p = params(query)
        val focus = p["focus"]?.takeIf { it.isNotEmpty() }
        val action = p["action"]?.takeIf { it in UrlActions.URL_ACTIONS }
        val r = LaunchRequest(
            tab = tabOf(p["tab"], focus), focus = focus, action = action,
            voice = action == "quick" && p["voice"] == "1",
            view = p["view"]?.takeIf { it in UrlActions.URL_VIEWS },
            google = p["google"]?.takeIf { it.isNotEmpty() },
        )
        return r.takeUnless { it.isEmpty }
    }

    /**
     * A link the app was opened with. `lifora://open?...` and the website's own links use the web parameters;
     * `lifora://google?result=connected|cancelled|failed|not-configured` is the return from connecting Google Calendar;
     * `lifora://auth?code=...|error=...` is the return from Google sign-in.
     */
    fun fromUri(scheme: String?, host: String?, query: String?, webHost: String? = null): LaunchRequest? {
        when (scheme?.lowercase()) {
            "lifora" -> when (host?.lowercase()) {
                "google" -> {
                    val result = params(query ?: "")["result"]?.takeIf { it.isNotEmpty() } ?: return null
                    return LaunchRequest(tab = "settings", google = result)
                }
                "auth" -> {
                    val p = params(query ?: "")
                    val code = p["code"]?.takeIf { it.isNotEmpty() }
                    return if (code != null) LaunchRequest(signInCode = code)
                    else if (p["error"] != null) LaunchRequest(signInError = p["error"]) else null
                }
                else -> return fromQuery(query)
            }
            "http", "https" -> return if (webHost == null || host.equals(webHost, ignoreCase = true)) fromQuery(query) else null
        }
        return null
    }

    /** The "lifora.open" extra of the main intent (notifications): a query string, or a whole link like "/?tab=tasks&focus=ID". */
    fun fromOpenExtra(value: String?): LaunchRequest? = fromQuery(value)
}
