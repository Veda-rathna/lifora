package com.lifora.app

import com.lifora.app.domain.Dates
import com.lifora.app.ui.calendar.nowMinOverride
import com.lifora.app.ui.shell.SHORTCUT_PAGES
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Shade
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.math.abs

/**
 * The computer pictures of the README, on the same day and time as the phone's (app: ReadmeShots). Only drawn with
 * LIFORA_CLEAN_SHOTS=1; tools/readme-images puts them in a window (see docs/BUILD.md).
 */
class ReadmeShots {
    private val zone = TimeZone.getDefault()
    @Before fun pin() {
        assumeTrue(System.getenv("LIFORA_CLEAN_SHOTS") == "1")
        Dates.clock = { LocalDate.of(2026, 12, 18) }; nowMinOverride = 10 * 60 + 40
        val utc = LocalTime.now(ZoneOffset.UTC)
        val ahead = Math.floorMod(10 * 60 + 40 - (utc.hour * 60 + utc.minute), 1440).let { if (it > 14 * 60) it - 1440 else it }
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%s%02d:%02d".format(if (ahead < 0) "-" else "+", abs(ahead) / 60, abs(ahead) % 60)))
    }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; nowMinOverride = null; TimeZone.setDefault(zone) }

    @Test fun pages() = Shot(1440, 900, 2f).use { s ->
        for ((name, go) in SHORTCUT_PAGES) { s.onUi { go(s.app) }; s.settle(); s.save("readme-${name.lowercase()}") }
    }

    /** Home in the six looks of the phone pictures (docs/BUILD.md): the website changes the computer and the phone together. */
    @Test fun looks() = Shot(1440, 900, 2f).use { s ->
        for (name in listOf("glass-dark-teal-gradient", "flat-light-pink-plain", "lines-dark-green-plain", "glass-light-purple-gradient", "flat-dark-orange-plain", "lines-dark-blue-gradient")) {
            val (look, shade, accent, page) = name.split("-")
            s.onUi {
                val prefs = UiPrefs(s.ctx)
                Appearance.set(prefs, Look.entries.first { it.id == look })
                Appearance.set(prefs, Shade.entries.first { it.id == shade })
                Appearance.setAccent(prefs, Accent.entries.first { it.id == accent })
                Appearance.setGradient(prefs, page == "gradient")
            }
            s.settle(); s.save("look-$name")
        }
    }
}
