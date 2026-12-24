package com.lifora.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.LiforaTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Point
import java.awt.Rectangle
import java.io.File

/** The small window with the focus timer: when it is there, where it stands and how it looks. */
class FocusWindowTest {
    @Test fun awayFromTheFocusPageOnly() = Shot().use { s ->
        assertFalse("not in use", s.onUi { s.app.focusAway })
        s.onUi { s.app.focus.start() }; s.settle()
        assertTrue("Home is open", s.onUi { s.app.focusAway })
        s.onUi { s.app.go(Tab.TRACK, "timer") }; s.settle()
        assertFalse("its own page is open", s.onUi { s.app.focusAway })
        s.onUi { s.app.go(Tab.TRACK, "goals") }; s.settle()
        assertTrue("another page of the same tab", s.onUi { s.app.focusAway })
        s.onUi { s.app.focus.pause() }; s.settle(); assertTrue("paused", s.onUi { s.app.focusAway })
        s.onUi { s.app.focus.end() }; s.settle(); assertFalse("ended", s.onUi { s.app.focusAway })
    }

    @Test fun pictures() = Shot().use { s ->
        val k = 3f
        fun shoot(name: String) = s.onUi {
            val scene = ImageComposeScene((FOCUS_BAR_WIDTH.value * k).toInt(), (FOCUS_BAR_HEIGHT.value * k).toInt(), Density(k)) {
                CompositionLocalProvider(LocalPlatform provides s.ctx) { LiforaTheme(true) { FocusWidget(s.app, true, {}, {}, {}, {}) } }
            }
            scene.render(0).close(); File("build/shots").mkdirs(); File("build/shots/$name.png").writeBytes(scene.render(500_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
        s.onUi { s.app.focus.setLength(90); s.app.focus.start() }; shoot("focus-window")
        s.onUi { s.app.focus.pause() }; shoot("focus-window-paused")
    }

    @Test fun places() {
        val main = Rectangle(0, 0, 1920, 1040); val all = listOf(Rectangle(0, 0, 1920, 1080), Rectangle(1920, 0, 1280, 1024))
        assertEquals("low on the right", Point(1684, 976), FocusWindowPlace.fit(null, 216, 44, all, main))
        assertEquals("where it was", Point(2000, 40), FocusWindowPlace.fit(Point(2000, 40), 216, 44, all, main))
        assertEquals("the second screen is gone", Point(1684, 976), FocusWindowPlace.fit(Point(2000, 40), 216, 44, all.take(1), main))
        assertEquals("all of it on the screen", Point(1704, 0), FocusWindowPlace.fit(Point(1800, -10), 216, 44, all.take(1), main))
    }
}
