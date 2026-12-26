package com.lifora.app

import com.lifora.app.ui.settings.OPTIONS
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.settings.SettingFound
import com.lifora.app.ui.settings.findSettings
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search of Settings: every option it knows is really there, in sight and marked, and everyday words lead to it. The phone's half is SettingsMapTest in app/. */
class SettingsMapTest {
    @Test fun everyOptionIsWhereTheSearchSays() = Shot(1240, 620).use { s ->
        for (o in OPTIONS) {
            s.onUi { s.app.go(Tab.SETTINGS, SettingFound(o.page, o.label).focus) }; s.quick(6)
            if (o.page == null) { assertTrue("the account", Look(s).find("Your name in Lifora") != null || Look(s).find("Add your name") != null); continue }
            // the page scrolls there by itself, after a moment
            fun there() = Look(s).find(o.label)?.let { it.height > 0 && it.top >= 0 && it.bottom <= 620 } == true
            var tries = 0
            while (!there() && tries++ < 40) s.quick(3)
            assertTrue("${o.page.label} has no \"${o.label}\" in sight", there())
        }
    }

    /** Beside the list of pages the first page holds the account alone; without the list its cards are the only way to the pages. */
    @Test fun everyPageIsOfferedOnce() {
        for ((w, h) in listOf(1600 to 1400, 800 to 1400, 700 to 2000)) Shot(w, h).use { s ->
            s.onUi { s.app.open(Place.SETTINGS) }; s.settle(); s.save("settings-once-$w")
            // the bell of the app itself says how many are unread
            for (p in SPage.shown) assertEquals("${p.label} at $w", 1, Look(s).buttons().count { it.name.startsWith(p.label) && "unread" !in it.name })
        }
    }

    @Test fun searchingOpensTheOption() = Shot(1240, 820).use { s ->
        s.onUi { s.app.open(Place.SETTINGS) }; s.settle(); s.save("settings-overview")
        Look(s).buttons().first { it.field }.box.center.let { s.click(it.x.toInt(), it.y.toInt()) }
        assertTrue(Look(s).type("erase")); s.settle(); s.save("settings-search")
        Look(s).buttons().first { it.name.startsWith("Erase all data") }.box.center.let { s.click(it.x.toInt(), it.y.toInt(), frames = 20) }
        s.save("settings-found")
        assertTrue(Look(s).find(SPage.BACKUP.about) != null); assertTrue(Look(s).find("Erase all data") != null)
    }

    @Test fun everydayWordsFindIt() {
        fun first(q: String) = findSettings(q).firstOrNull()?.label
        assertEquals("Light or dark", first("dark")); assertEquals("Background", first("gradient")); assertEquals("Themes and colours", first("how to change the theme"))
        assertEquals("Google Drive", first("sign out")); assertEquals("Lock and hidden", first("password")); assertEquals("Size on the screen", first("bigger"))
        assertEquals("AI assistants", first("chatgpt")); assertEquals("Money and currency", first("rupee"))
        assertEquals(emptyList<String>(), findSettings("  ").map { it.label }); assertEquals(emptyList<String>(), findSettings("xyzzy").map { it.label })
        assertTrue("other words do not fill the search over everything", findSettings("chatgpt", names = true).isEmpty())
    }
}
