package com.lifora.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.lifora.app.domain.Focus
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.ui.shell.FocusController
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Shade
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
        val k = 3f; val prefs = UiPrefs(s.ctx)
        val task = s.app.state.tasks.first { it.title.startsWith("Site visit") }.id
        // a timer that has run for [ran] of its [of] minutes
        fun shoot(name: String, ran: Int, of: Int = 25, paused: Boolean = false, on: String? = task, mode: String = Focus.FOCUS, open: Boolean = true) = s.onUi {
            val now = System.currentTimeMillis(); val left = (of - ran) * 60_000L - 28_000
            FocusStore.save(prefs, s.app.user.id, Focus.Timer(mode, !paused, if (paused) null else now + left, left, ran * 60_000L, now - ran * 60_000L, 0, on, Focus.TIMER, timerMin = of))
            val f = FocusController(s.app, prefs)
            val scene = ImageComposeScene(((if (open) FOCUS_BAR_WIDTH else pillWidth(f.clock)).value * k).toInt(), ((if (open) FOCUS_BAR_HEIGHT else FOCUS_PILL_HEIGHT).value * k).toInt(), Density(k)) {
                CompositionLocalProvider(LocalPlatform provides s.ctx) { LiforaTheme(true) { FocusWidget(s.app, true, open, {}, { androidx.compose.ui.unit.IntOffset.Zero }, {}, {}, {}, {}, f) {} } }
            }
            scene.render(now).close(); File("build/shots").mkdirs(); File("build/shots/$name.png").writeBytes(scene.render(500_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
            f.reset()
        }
        shoot("focus-pill", 9, open = false); shoot("focus-pill-long", 2, 90, on = null, open = false); shoot("focus-pill-paused", 9, paused = true, open = false)
        shoot("focus-window", 9); shoot("focus-window-long", 40, 90, on = null); shoot("focus-window-paused", 9, paused = true)
        s.onUi { Appearance.setAccent(prefs, Accent.BLUE) }; shoot("focus-window-colour", 9); s.onUi { Appearance.setAccent(prefs, null) }
        s.onUi { Appearance.set(prefs, Shade.LIGHT) }; shoot("focus-window-light", 9); s.onUi { Appearance.set(prefs, Shade.DARK) }
    }

    /** A click on the pill opens the card, whose small button closes it again; the timer runs on. */
    @Test fun opensAndCloses() = Shot().use { s ->
        s.onUi { s.app.focus.start() }; s.settle()
        var open by androidx.compose.runtime.mutableStateOf(false); var page = 0; var hidden = 0; var now = 0L
        val scene = s.onUi { ImageComposeScene(320, 140, Density(1f)) { CompositionLocalProvider(LocalPlatform provides s.ctx) { LiforaTheme(true) { FocusWidget(s.app, true, open, { open = it }, { androidx.compose.ui.unit.IntOffset.Zero }, {}, {}, {}, { hidden++ }) { page++ } } } } }
        fun click(x: Float, y: Float) = s.onUi {
            val at = androidx.compose.ui.geometry.Offset(x, y)
            scene.render(now).close()
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            // the frames of the animation
            repeat(60) { now += 16_000_000; scene.render(now).close() }
        }
        click(100f, 24f); assertTrue("the card", open)
        click(260f, 26f); assertFalse("the pill again", open); assertEquals("not hidden", 0, hidden)
        click(100f, 24f); click(100f, 70f); assertEquals("the Focus page", 1, page)
        click(292f, 26f); assertEquals("the cross hides it", 1, hidden)
        assertTrue(s.onUi { s.app.focus.active }); s.onUi { scene.close() }
    }

    @Test fun grows() {
        val all = listOf(Rectangle(0, 0, 1920, 1080), Rectangle(1920, 0, 1280, 1024)); val card = java.awt.Dimension(320, 140)
        assertEquals("low on the right, up and to the left", Rectangle(1580, 880, 320, 140), FocusWindowPlace.grown(Rectangle(1764, 972, 136, 48), card, all))
        assertEquals("top left, down and to the right", Rectangle(10, 10, 320, 140), FocusWindowPlace.grown(Rectangle(10, 10, 136, 48), card, all))
        assertEquals("on the second screen", Rectangle(2860, 10, 320, 140), FocusWindowPlace.grown(Rectangle(3044, 10, 136, 48), card, all))
        assertEquals("the card back to the pill", Rectangle(1764, 972, 136, 48), FocusWindowPlace.grown(Rectangle(1580, 880, 320, 140), java.awt.Dimension(136, 48), all))
    }

    @Test fun places() {
        val main = Rectangle(0, 0, 1920, 1040); val all = listOf(Rectangle(0, 0, 1920, 1080), Rectangle(1920, 0, 1280, 1024))
        assertEquals("low on the right", Point(1684, 976), FocusWindowPlace.fit(null, 216, 44, all, main))
        assertEquals("where it was", Point(2000, 40), FocusWindowPlace.fit(Point(2000, 40), 216, 44, all, main))
        assertEquals("the second screen is gone", Point(1684, 976), FocusWindowPlace.fit(Point(2000, 40), 216, 44, all.take(1), main))
        assertEquals("all of it on the screen", Point(1704, 0), FocusWindowPlace.fit(Point(1800, -10), 216, 44, all.take(1), main))
    }
}
