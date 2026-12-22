package com.lifora.app.shots

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.core.widget.RemoteViewsCompat
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.R
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Sample
import com.lifora.app.domain.StateRules
import com.lifora.app.widget.Act
import com.lifora.app.widget.WidgetInput
import com.lifora.app.widget.WidgetKind
import com.lifora.app.widget.WidgetTicks
import com.lifora.app.widget.WidgetViews
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * The home screen widgets, inflated the way a launcher does it, over a wallpaper, in the sizes a launcher gives them.
 * `preview/` holds each one alone: the pictures in the widget picker (res/drawable-nodpi/w_preview_*) come from there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-port-420dpi")
class HomeWidgetShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() }; WidgetTicks.forget() }

    /** The sample person's day, part of the way through. */
    private val sample by lazy {
        val s = Sample.sampleState()
        val done = setOf("Water the plants", "Morning walk")
        s.copy(
            tasks = s.tasks.map { if (it.title in done) Engine.completeTask(it) else it },
            habits = s.habits.mapIndexed { n, h -> if (h.target > 1) Habits.checkIn(h, Dates.today(), 5) else if (n % 2 == 0) Habits.checkIn(h, Dates.today()) else h },
        )
    }
    private val idle get() = Focus.newTimer(sample.settings)

    private val sizes = mapOf(
        WidgetKind.TODAY to (364 to 290), WidgetKind.QUICK to (364 to 64), WidgetKind.DAY to (172 to 172), WidgetKind.FOCUS to (172 to 172), WidgetKind.HABITS to (364 to 290),
        WidgetKind.MONEY to (364 to 172), WidgetKind.BILLS to (364 to 290), WidgetKind.AGENDA to (364 to 290), WidgetKind.MONTH to (364 to 380),
    )

    private fun draw(name: String, kind: WidgetKind, w: Int, h: Int, input: WidgetInput?, wallpaper: Boolean = true) {
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        val d = act.resources.displayMetrics.density
        val rows = input?.let { WidgetViews.list(kind, it) }
        val rv: RemoteViews = WidgetViews.build(act, kind, 7, input, WidgetViews.Box(w, h), rows)
        if (rows != null) RemoteViewsCompat.setRemoteAdapter(act, rv, 7, R.id.w_list, WidgetViews.items(act, rows, WidgetViews.Box(w, h)))
        val host = FrameLayout(act)
        val pad = if (wallpaper) (12 * d).toInt() else 0
        if (wallpaper) host.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF7FB2C9.toInt(), 0xFFE9C9A3.toInt(), 0xFF6B5B8C.toInt()))
        host.setPadding(pad, pad, pad, pad)
// a list takes its rows only inside the launcher's own kind of view; Robolectric's stand-in for updateAppWidget leaves them out
        val view = AppWidgetHostView(act).apply { addView(rv.apply(act, this)) }
        host.addView(view, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
        act.setContentView(host, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        repeat(3) { shadowOf(Looper.getMainLooper()).idle() }
        host.captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** Settings > Home screen widgets. */
    @Test fun settingsList() {
        shadowOf(android.appwidget.AppWidgetManager.getInstance(androidx.test.core.app.ApplicationProvider.getApplicationContext())).setRequestPinAppWidgetSupported(true)
        for (d in listOf(Device.GALAXY_360, Device.FONT_LARGE_360)) Harness.shoot(d, "widget-settings") {
            val st = Harness.store(sample)
            val nav = androidx.navigation.compose.rememberNavController()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val app = androidx.compose.runtime.remember { com.lifora.app.ui.shell.AppController(Harness.session(), Harness.user, st, nav, androidx.compose.material3.SnackbarHostState(), scope) }
            androidx.compose.runtime.CompositionLocalProvider(com.lifora.app.ui.shell.LocalApp provides app, com.lifora.app.ui.add.LocalInlineSheets provides true) { com.lifora.app.ui.settings.WidgetsSheet {} }
        }
    }

    private fun input(timer: Focus.Timer = idle) = WidgetInput(sample, timer)

    @Test fun usual() { for ((k, s) in sizes) draw("home-widgets/${k.name.lowercase()}", k, s.first, s.second, input()) }
    @Test fun previews() { for ((k, s) in sizes) draw("home-widgets/preview/${k.name.lowercase()}", k, s.first, s.second, input(), wallpaper = false) }

    /** The smallest size each can be made, on a narrow phone. */
    @Test fun small() {
        val small = mapOf(WidgetKind.QUICK to (130 to 56), WidgetKind.DAY to (130 to 130), WidgetKind.FOCUS to (130 to 130), WidgetKind.MONEY to (150 to 130), WidgetKind.MONTH to (220 to 230))
        for (k in WidgetKind.entries) { val s = small[k] ?: (220 to 150); draw("home-widgets/small-${k.name.lowercase()}", k, s.first, s.second, input()) }
    }

    @Test fun largeText() { RuntimeEnvironment.setFontScale(1.3f); for ((k, s) in sizes) draw("home-widgets/large-${k.name.lowercase()}", k, s.first, s.second, input()) }

    @Test fun empty() { for ((k, s) in sizes) draw("home-widgets/empty-${k.name.lowercase()}", k, s.first, s.second, WidgetInput(StateRules.emptyState(), idle)) }

    @Test fun signedOut() { for (k in listOf(WidgetKind.TODAY, WidgetKind.QUICK, WidgetKind.DAY)) draw("home-widgets/out-${k.name.lowercase()}", k, sizes.getValue(k).first, sizes.getValue(k).second, null) }

    @Test fun running() {
        val task = sample.tasks.first { it.title == "Finish structural drawings" }
        val t = Focus.start(idle.copy(taskId = task.id))
        draw("home-widgets/focus-running", WidgetKind.FOCUS, 172, 172, input(t))
    }

    /** A task ticked a moment ago stays, struck out, with Undo. */
    @Test fun ticked() {
        val store = Harness.store(sample)
        val row = WidgetViews.list(WidgetKind.TODAY, input())!!.rows.filterIsInstance<com.lifora.app.widget.WRow.Line>().first { it.lead is com.lifora.app.widget.Lead.Tick }
        val act: Act = (row.lead as com.lifora.app.widget.Lead.Tick).act
        assertTrue(WidgetTicks.tap(store, act))
        draw("home-widgets/today-ticked", WidgetKind.TODAY, 364, 290, WidgetInput(store.state.value, idle))
    }
}
