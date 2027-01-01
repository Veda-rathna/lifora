package com.lifora.app.domain

import com.lifora.app.platform.LINK_SCHEME
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * What a link, widget or launcher shortcut asks the app to open: `lifora://open?tab= &focus= &action= &view=`.
 */
data class LaunchRequest(
    val tab: String? = null,
    val focus: String? = null,
    val action: String? = null,
    val voice: Boolean = false,
    val view: String? = null,
    /** whom a new task is about, by the id in Social Link */
    val person: String? = null,
    /** the two files Social Link made, by their ids in Google Drive */
    val files: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = this == LaunchRequest()

    /** The query string form (what is parked while signed out). */
    fun toQuery(): String = listOfNotNull(
        tab?.let { "tab" to it }, focus?.let { "focus" to it }, action?.let { "action" to it }, if (voice) "voice" to "1" else null,
        view?.let { "view" to it }, person?.let { "person" to it }, files.ifEmpty { null }?.let { "files" to it.joinToString(",") },
    ).joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
}

object Launch {
    /** Tabs a link may name (src/App.tsx `isTab`, plus the legacy "more"). */
    val TABS = listOf("home", "calendar", "tasks", "track", "assets", "money", "settings", "notifications", "more")

    /** Old links still say tab=more: that means Notifications, or Settings when focus=settings (App.tsx fromUrl). */
    fun tabOf(tab: String?, focus: String?): String? = when {
        tab == "more" -> if (focus == "settings") "settings" else "notifications"
        tab != null && tab in TABS -> tab
        else -> null
    }

    private val FILE_ID = Regex("[A-Za-z0-9_-]{8,120}")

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

    /** Parses the parameters. Null when nothing in them means anything to the app. */
    fun fromQuery(query: String?): LaunchRequest? {
        if (query.isNullOrBlank()) return null
        val p = params(query)
        val focus = p["focus"]?.takeIf { it.isNotEmpty() }
        val action = p["action"]?.takeIf { it in UrlActions.URL_ACTIONS || it == UrlActions.CONNECT && Together.on }
        val r = LaunchRequest(
            tab = tabOf(p["tab"], focus), focus = focus, action = action,
            voice = action == "quick" && p["voice"] == "1",
            view = p["view"]?.takeIf { it in UrlActions.URL_VIEWS },
            person = p["person"]?.takeIf { action == "task" && Together.on && it.length in 1..120 },
            files = if (action == UrlActions.CONNECT) p["files"].orEmpty().split(',').filter { FILE_ID.matches(it) }.distinct().take(2) else emptyList(),
        )
        return r.takeUnless { it.isEmpty }
    }

    /** A link the app was opened with: `lifora://open?...` (the test version has a beginning of its own). Nothing else is opened. */
    fun fromUri(scheme: String?, host: String?, query: String?): LaunchRequest? =
        if (scheme.equals(LINK_SCHEME, ignoreCase = true) && host.equals("open", ignoreCase = true)) fromQuery(query) else null

    /** The "lifora.open" extra of the main intent (notifications): a query string, or a whole link like "/?tab=tasks&focus=ID". */
    fun fromOpenExtra(value: String?): LaunchRequest? = fromQuery(value)
}
