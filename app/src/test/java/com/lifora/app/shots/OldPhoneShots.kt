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

/** The glass on older phones: painted on Android 9 and 11, blurred on 12. Must draw, never crash. The simulator's
 * shader compiler for 13 and 14 is too old to bend, so those two check the fallback; 15 (all other shots) bends. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OldPhoneShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun shoot(v: Int) = Harness.shootApp(Device.GALAXY_360, "old_android$v", Sample.sampleState(), "tasks")
    @Test @Config(sdk = [28]) fun android9() = shoot(9)
    @Test @Config(sdk = [30]) fun android11() = shoot(11)
    @Test @Config(sdk = [31]) fun android12() = shoot(12)
    @Test @Config(sdk = [33]) fun android13() = shoot(13)
    @Test @Config(sdk = [34]) fun android14() = shoot(14)
}
