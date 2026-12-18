package com.lifora.app.shots

import com.lifora.app.domain.StateRules
import com.lifora.app.ui.login.LoginScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the shell and sign-in on every device. Run: ./gradlew recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShellShots {
    @Test fun login() { for (d in Device.entries) Harness.shoot(d, "login") { LoginScreen(Harness.session()) } }
    @Test fun home() { for (d in Device.entries) Harness.shootApp(d, "home", StateRules.emptyState(), "home") }
}
