package com.lifora.app

import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.Zoom
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.Tab
import org.junit.Test

/**
 * Every page at the window sizes and display scales people have. The pictures (desktop/build/shots/size-*) are for looking at. More sizes:
 * LIFORA_SIZES=720x520,1024x700,1240x820,1536x826,1919x1008,2560x1400
 */
class SizesTest {
    private val sizes = (System.getenv("LIFORA_SIZES") ?: "720x520,1919x1008").split(',').map { s -> s.split('x').map { it.toInt() } }

    @Test fun everyPageAtEverySize() {
        for ((w, h) in sizes) Shot(w, h).use { s ->
            fun page(name: String, go: () -> Unit) { s.onUi(go); s.settle(30); s.save("size-$w-$name") }
            for ((name, go) in SHORTCUT_PAGES) page(name.lowercase()) { go(s.app) }
            for (f in listOf("bills", "income", "accounts", "budgets", "owed", "goals", "trading", "expenses", "networth", "report", "groups", "subs")) page("money-$f") { s.app.go(Tab.MONEY, f) }
            for (f in listOf("insights", "balance")) page("track-$f") { s.app.go(Tab.TRACK, f) }
            page("notifications") { s.app.go(Tab.NOTIFICATIONS) }
            page("settings") { s.app.go(Tab.SETTINGS, "general") }
        }
    }

    /** The same window on screens set to 125, 150 and 200 %: nothing may move, only get sharper. */
    @Test fun displayScales() {
        for (scale in listOf(1.25f, 1.5f, 2f)) Shot(1240, 820, scale).use { s ->
            s.save("scale-$scale-home"); s.onUi { s.app.go(Tab.MONEY) }; s.settle(); s.save("scale-$scale-money")
        }
    }

    /** The top of the window on each system, and the app drawn larger and smaller. */
    @Test fun systemsAndZoom() {
        for (kind in WindowFrame.Kind.entries) for ((w, h) in listOf(1240 to 820, 760 to 560)) Shot(w, h, frame = WindowFrame(kind)).use { s ->
            s.onUi { s.app.go(Tab.MONEY) }; s.settle(); s.save("frame-${kind.name.lowercase()}-$w")
        }
        Shot(1240, 820).use { s ->
            for (z in Zoom.STEPS) { s.onUi { Zoom.set(s.app.prefs, z) }; s.settle(); s.save("zoom-$z") }
            s.onUi { s.app.add = AddKind.TASK }; s.settle(); s.save("zoom-150-form")
            s.onUi { Zoom.set(s.app.prefs, 100) }
        }
    }
}
