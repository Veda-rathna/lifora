package com.lifora.app.shots

import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Whole-app pictures (with the tab bar) of the main tabs for the README, on a phone and a tablet.
 * Run with LIFORA_CLEAN_SHOTS=1 (see docs/BUILD.md) so no sync chip or offline bar shows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ReadmeShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun app(route: String) {
        for (d in listOf(Device.PIXEL_412, Device.TABLET_800)) Harness.shootApp(d, "readme_$route", Sample.sampleState(), route)
    }

    @Test fun tasks() = app("tasks")
    @Test fun money() = app("money")
    @Test fun track() = app("track")
    @Test fun assets() = app("assets")
}
