import com.lifora.app.LiforaMain
import com.lifora.app.platform.SwiftParts
import platform.UIKit.UIViewController

/** What only Swift can reach; the app hands it over at its start (ios/xcode/Lifora/Parts.swift). The same as [SwiftParts], in a form that Swift sees. */
interface LiforaParts {
    fun saveKey(key: String?)
    fun readKey(): String?
    fun widgetsFolder(): String?
    fun reloadWidgets()
    fun focusTimer(title: String?, detail: String?, start: Long, end: Long, countsUp: Boolean, paused: String?, part: Double, colors: List<String>)
}

/** The app, for Swift (ios/xcode/Lifora/LiforaApp.swift). Made once, before the first page: a notification that was tapped to start the app is waiting for it. */
class LiforaPhone(parts: LiforaParts) {
    private val app = LiforaMain(object : SwiftParts {
        override fun saveKey(key: String?) = parts.saveKey(key)
        override fun readKey() = parts.readKey()
        override fun widgetsFolder() = parts.widgetsFolder()
        override fun reloadWidgets() = parts.reloadWidgets()
        override fun focusTimer(title: String?, detail: String?, start: Long, end: Long, countsUp: Boolean, paused: String?, part: Double, colors: List<String>) = parts.focusTimer(title, detail, start, end, countsUp, paused, part, colors)
    })

    /** The page that is the whole app. */
    fun page(): UIViewController = app.page()

    /** A button of the focus timer in the Dynamic Island or on the lock screen; [done] when the timer has changed. */
    fun focusButton(end: Boolean, done: () -> Unit) { app.focusButton(end, done) }

    /** A widget was tapped: "lifora://open?tab=tasks". */
    fun open(url: String) = app.open(url)
}
