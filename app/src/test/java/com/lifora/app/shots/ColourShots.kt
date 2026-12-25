package com.lifora.app.shots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.ui.components.ColourPanel
import com.lifora.app.ui.components.GlassPanel
import com.lifora.app.ui.settings.LookSettings
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Appearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The main colours in Settings, with nothing of one's own yet and with a few, and the colour wheel. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ColourShots {
    private val devices = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360)
    @After fun back() = Appearance.load(UiPrefs(null))

    private fun page(name: String) {
        for (d in devices) Harness.shoot(d, name) {
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val app = remember { AppController(Harness.session(), Harness.user, Harness.store(dataState()), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
            val scroll = rememberScrollState()
            LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            CompositionLocalProvider(LocalApp provides app) { Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) { LookSettings() } }
        }
    }

    @Test fun rows() {
        page("colours_start")
        val prefs = UiPrefs(null)
        for (c in listOf(0xFF2A7BFF, 0xFF0B1F66, 0xFFE4572E)) Appearance.keep(prefs, Color(c))
        page("colours_own")
    }

    @Test fun wheel() { for (d in devices) Harness.shoot(d, "colours_wheel") { Column(Modifier.padding(16.dp)) { GlassPanel { ColourPanel("Change colour", Color(0xFFE4572E), {}, {}) {} } } } }
}
