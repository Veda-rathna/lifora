package com.lifora.app.shots

import com.lifora.app.data.NewVersion
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.platform.Updater
import com.lifora.app.ui.shell.Updates
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** "Update" in the header of Home. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class UpdateShots {
    @Before fun there() { Dates.clock = { LocalDate.of(2026, 12, 18) }; Updater.shown = true; Updates.asks = false; Updates.found = NewVersion("9.9.9", "https://example.com", null) }
    @After fun gone() { Dates.clock = { LocalDate.now() }; Updater.shown = null; Updates.asks = true; Updates.found = null; Updates.step = Updates.Step.READY }

    @Test fun home() { for (d in Device.entries) { Harness.online(); Harness.shootApp(d, "update_home", Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }, "home") } }
}
