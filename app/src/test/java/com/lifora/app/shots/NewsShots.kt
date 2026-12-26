package com.lifora.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.shell.WhatsNewSheet
import com.lifora.app.ui.theme.Lc
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The release notes in the pop-up after an update. Their page is in SettingsShots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NewsShots {
    @Test fun popUp() {
        for (d in Device.entries) for ((name, count) in listOf("news_one" to 1, "news_two" to 2)) Harness.shoot(d, name) {
            Box(Modifier.fillMaxSize().background(Lc.bg)) { CompositionLocalProvider(LocalInlineSheets provides true) { WhatsNewSheet(ReleaseNotes.of().take(count), {}, {}) } }
        }
    }
}
