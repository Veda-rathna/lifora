package com.lifora.app.notify

import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.IS_WINDOWS

/** Messages of the system itself, outside Lifora's window. */
object SystemNotes {
    /** Shows a message from the tray icon; set by the window (Main.kt) when there is a tray. */
    @Volatile var fromTray: ((title: String, body: String) -> Unit)? = null

    private val notifySend by lazy { !IS_WINDOWS && !IS_MAC && System.getenv("PATH").orEmpty().split(':').any { java.io.File(it, "notify-send").canExecute() } }

    val possible: Boolean get() = fromTray != null || notifySend || IS_MAC

    // the words go in as arguments, never as part of the script
    private val macScript = listOf("osascript", "-e", "on run argv", "-e", "display notification (item 2 of argv) with title (item 1 of argv)", "-e", "end run", "--")

    /** Linux desktops show notifications through notify-send, also where they have no tray; a Mac through its script program; Windows shows them from the tray icon. */
    fun show(title: String, body: String): Boolean {
        if (notifySend || IS_MAC) {
            val ok = runCatching { ProcessBuilder(if (IS_MAC) macScript + listOf(title, body) else listOf("notify-send", "--app-name=Lifora", "--", title, body)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }.isSuccess
            if (ok) return true
        }
        fromTray?.let { it(title, body); return true }
        return false
    }
}
