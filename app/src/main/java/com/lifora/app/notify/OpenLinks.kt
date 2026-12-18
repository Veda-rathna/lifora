package com.lifora.app.notify

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.URLDecoder

/**
 * The links a notification (or a home-screen shortcut) opens, in the web app's form: `/?tab=tasks&focus=ID`,
 * `/?action=expense`, `/?action=quick&voice=1`, `/?view=today` (src/App.tsx `takeUrl`, docs/inventory.md 0.4).
 * MainActivity hands the intent extra `lifora.open` to [offer]; the signed-in app picks it up with [NotifyHooks].
 */
object OpenLinks {
    data class Target(val tab: String? = null, val focus: String? = null, val action: String? = null, val voice: Boolean = false, val view: String? = null)

    /** Reads the query part of a web-style link. */
    fun parse(url: String): Target {
        val q = url.substringAfter('?', "").substringBefore('#')
        val m = HashMap<String, String>()
        for (p in q.split('&')) {
            if (p.isEmpty()) continue
            val k = p.substringBefore('=')
            val v = p.substringAfter('=', "")
            m[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
        }
        return Target(m["tab"], m["focus"]?.ifEmpty { null }, m["action"], m["voice"] == "1", m["view"])
    }

    /** The tab a `tab=` value names; the old `more` tab became Notifications (or Settings with focus=settings). */
    fun tabOf(tab: String?, focus: String?): Tab? = when (tab) {
        null, "" -> null
        "more" -> if (focus == "settings") Tab.SETTINGS else Tab.NOTIFICATIONS
        else -> Tab.entries.firstOrNull { it.route == tab }
    }

    fun addKind(action: String?): AddKind? = when (action) {
        "task" -> AddKind.TASK; "expense" -> AddKind.EXPENSE; "income" -> AddKind.INCOME
        "asset" -> AddKind.ASSET; "sub" -> AddKind.SUB; "quick" -> AddKind.MENU
        else -> null
    }

    /** A link waiting for the app to open it (set by MainActivity, cleared when handled). */
    val pending = MutableStateFlow<String?>(null)

    /** `&voice=1` on `?action=quick`: the Add menu starts the microphone by itself, once. */
    var voiceStart by mutableStateOf(false)

    fun offer(intent: Intent?) {
        val url = intent?.getStringExtra(Notifier.EXTRA_OPEN) ?: return
        intent.removeExtra(Notifier.EXTRA_OPEN)
        pending.value = url
    }

    /** Opens what [url] names in the running app. Tab first, then a form or sheet on top, as the web does. */
    fun open(app: AppController, url: String) {
        val t = parse(url)
        val tab = tabOf(t.tab, t.focus)
        if (tab != null) app.go(tab, t.focus)
        if (t.view == "today") app.modal = ShellModal.Today
        addKind(t.action)?.let {
            voiceStart = it == AddKind.MENU && t.voice
            app.add = it
        }
    }
}
