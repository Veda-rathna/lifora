package com.lifora.app

import com.lifora.app.data.ReleaseNotes
import com.lifora.app.ui.shell.Tab
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.ui.settings.NEWS
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.shell.WhatsNew
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The release notes on the computer. The rules are in WhatsNewTest in app/. */
class WhatsNewTest {
    @After fun off() { WhatsNew.shows = false; WhatsNew.open = emptyList() }

    @Test fun comesUpOnceAndIsInSettings() = Shot(scale = 2f, news = true).use { s ->
        assertEquals("write what is new in data/ReleaseNotes.kt", APP_VERSION, ReleaseNotes.of().first().version)
        fun shown() = Look(s).words().any { it.endsWith("What's new in Lifora") }
        for (i in 0..200) { if (shown()) break; s.settle(5) }
        assertTrue(shown()); s.settle(); s.save("news-pop-up")
        val ok = Look(s).buttons().first { it.name == "Got it" }.box.center
        s.click(ok.x.toInt(), ok.y.toInt())
        assertFalse(shown()); assertEquals(APP_VERSION, s.app.prefs.get(WhatsNew.SEEN))
        s.onUi { s.app.go(Tab.SETTINGS, "${SPage.ABOUT.key}:$NEWS") }; s.settle(); s.save("news-settings")
        assertTrue(Look(s).words().any { APP_VERSION in it })
    }
}
