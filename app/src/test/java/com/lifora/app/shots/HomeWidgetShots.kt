package com.lifora.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import com.lifora.app.widget.WidgetOptions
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
        WidgetKind.OVERVIEW to (384 to 172), WidgetKind.BOARD to (384 to 290), WidgetKind.SHORTCUTS to (384 to 82), WidgetKind.DAYS to (384 to 290), WidgetKind.PLANNER to (384 to 290), WidgetKind.HEAT to (384 to 172),
        WidgetKind.GOALS to (364 to 230), WidgetKind.FOCUSBAR to (384 to 72), WidgetKind.SPENDING to (384 to 172), WidgetKind.BUDGETS to (364 to 230), WidgetKind.OWED to (364 to 200), WidgetKind.NETWORTH to (364 to 172), WidgetKind.RENEWALS to (364 to 230),
        WidgetKind.MONEY to (364 to 172), WidgetKind.BILLS to (364 to 290), WidgetKind.AGENDA to (364 to 290), WidgetKind.MONTH to (364 to 380),
    )

    private fun draw(name: String, kind: WidgetKind, w: Int, h: Int, input: WidgetInput?, wallpaper: Boolean = true, o: WidgetOptions = WidgetOptions()) {
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        val d = act.resources.displayMetrics.density
        val box = WidgetViews.Box(w, h)
        val lists = input?.let { WidgetViews.lists(kind, it, o) }.orEmpty()
        val rv: RemoteViews = WidgetViews.build(act, kind, 7, input, box, o, lists)
        for ((v, m) in lists) RemoteViewsCompat.setRemoteAdapter(act, rv, 7, v, WidgetViews.items(act, kind, m, box, o))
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
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        for (k in listOf(WidgetKind.TODAY, WidgetKind.OVERVIEW)) {
            val id = shadowOf(android.appwidget.AppWidgetManager.getInstance(ctx)).createWidget(k.provider, R.layout.w_loading)
            if (k == WidgetKind.TODAY) com.lifora.app.widget.WidgetOptionStore.save(ctx, id, WidgetOptions(tasks = "inbox"))
        }
        for (d in listOf(Device.GALAXY_360, Device.FONT_LARGE_360)) Harness.shoot(d, "widget-settings") {
            val st = Harness.store(sample)
            val nav = androidx.navigation.compose.rememberNavController()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val app = androidx.compose.runtime.remember { com.lifora.app.ui.shell.AppController(Harness.session(), Harness.user, st, nav, androidx.compose.material3.SnackbarHostState(), scope) }
            androidx.compose.runtime.CompositionLocalProvider(com.lifora.app.ui.shell.LocalApp provides app, com.lifora.app.ui.add.LocalInlineSheets provides true) { com.lifora.app.ui.settings.WidgetsSheet {} }
        }
    }

    /** Settings > Quick Settings buttons. */
    @Test fun tilesList() {
        for (d in listOf(Device.GALAXY_360, Device.FONT_LARGE_360)) Harness.shoot(d, "tile-settings") {
            val nav = androidx.navigation.compose.rememberNavController()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val app = androidx.compose.runtime.remember { com.lifora.app.ui.shell.AppController(Harness.session(), Harness.user, Harness.store(sample), nav, androidx.compose.material3.SnackbarHostState(), scope) }
            androidx.compose.runtime.CompositionLocalProvider(com.lifora.app.ui.shell.LocalApp provides app, com.lifora.app.ui.add.LocalInlineSheets provides true) { com.lifora.app.ui.settings.TilesSheet {} }
        }
    }

    /** Five columns on a wide phone or tablet, and the full width of a five column home screen next to a taller size. */
    @Config(qualifiers = "w800dp-h1280dp-port-320dpi")
    @Test fun wide() { for (k in WidgetKind.entries) { val h = sizes.getValue(k).second; draw("home-widgets/wide-${k.name.lowercase()}", k, 480, if (h < 100) 88 else h + 60, input()) } }

    /** Four of five columns. */
    @Test fun four() { for (k in WidgetKind.entries) if (sizes.getValue(k).first > 200) draw("home-widgets/four-${k.name.lowercase()}", k, 304, sizes.getValue(k).second, input()) }

    /** An add button of a widget: the form over the home screen (WidgetAddActivity). The layer behind it is drawn here; a phone blurs the home screen too. */
    @Test fun addBox() {
        Harness.shoot(Device.GALAXY_360, "widget-add-box") {
            val app = androidx.compose.runtime.remember { com.lifora.app.ui.shell.AppController(Harness.session(), Harness.user, Harness.store(sample), null, androidx.compose.material3.SnackbarHostState(), kotlinx.coroutines.MainScope()) }
            val day = androidx.compose.ui.graphics.Brush.linearGradient(listOf(0xFF7FB2C9, 0xFFE9C9A3, 0xFF6B5B8C).map { androidx.compose.ui.graphics.Color(it) })
            Box(Modifier.fillMaxSize().background(day)) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (k in listOf(WidgetKind.MONEY, WidgetKind.QUICK)) AndroidView({ WidgetViews.preview(it, k, input(), WidgetViews.Box(336, sizes.getValue(k).second), WidgetOptions()) }, Modifier.size(336.dp, sizes.getValue(k).second.dp))
                }
                Box(Modifier.fillMaxSize().background(com.lifora.app.ui.components.ScrimColor))
                androidx.compose.runtime.CompositionLocalProvider(com.lifora.app.ui.shell.LocalApp provides app, com.lifora.app.ui.add.LocalInlineSheets provides true) {
                    com.lifora.app.ui.add.ExpenseForm(null, {}, initial = com.lifora.app.model.ManualExpense("", "2026-12-18", 250.0, "food", "Vegetables"))
                }
            }
        }
    }

    /** Every option away from its usual choice, in each look and text size. */
    @Test fun options() {
        val area = sample.tasks.first { it.areaId != null && it.dueDate != null }.areaId
        val a = WidgetOptions(look = "solid", text = "large", tasks = "area:$area", side = "bills", days = 7, show = "habits", period = "year", chart = "month", start = "today", habit = sample.habits.first().id, months = 6,
            weekDots = false, hideDone = true, calHabits = false, tiles = WidgetOptions.TILES.map { it.first }, buttons = listOf("income", "bill", "asset", "today", "habits", "goals", "money"))
        val b = WidgetOptions(look = "clear", text = "small", tasks = "week", side = "agenda", days = 30, show = "savings", period = "week", chart = "day", hideMoney = true, tiles = listOf("spent", "overdue", "inbox", "focus", "networth"), buttons = listOf("inbox", "focus"))
        for (k in WidgetKind.entries) for ((n, o) in listOf("a" to a, "b" to b)) draw("home-widgets/option-$n-${k.name.lowercase()}", k, sizes.getValue(k).first, sizes.getValue(k).second, input(), o = o)
        for (t in listOf("inbox", "waiting", "overdue", "all")) draw("home-widgets/option-tasks-$t", WidgetKind.TODAY, 364, 230, input(), o = WidgetOptions(tasks = t))
        for (s in listOf("me", "them")) draw("home-widgets/option-owed-$s", WidgetKind.OWED, 364, 172, input(), o = WidgetOptions(show = s))
        draw("home-widgets/option-upkeep", WidgetKind.RENEWALS, 364, 200, input(), o = WidgetOptions(show = "upkeep", days = 365))
    }

    /** The options page. */
    @Test fun optionsPage() {
        for ((d, kinds) in listOf(Device.GALAXY_360 to listOf(WidgetKind.OVERVIEW, WidgetKind.TODAY, WidgetKind.SHORTCUTS, WidgetKind.BOARD, WidgetKind.SPENDING), Device.FONT_LARGE_360 to listOf(WidgetKind.RENEWALS, WidgetKind.SHORTCUTS)))
            for (k in kinds) Harness.shoot(d, "widget-options-${k.name.lowercase()}") {
                com.lifora.app.widget.WidgetOptionsPage(k, WidgetViews.Box(sizes.getValue(k).first, sizes.getValue(k).second), input(), WidgetOptions(), {}) {}
            }
    }

    private fun input(timer: Focus.Timer = idle) = WidgetInput(sample, timer)

    @Test fun usual() { for ((k, s) in sizes) draw("home-widgets/${k.name.lowercase()}", k, s.first, s.second, input()) }
    @Test fun previews() { for ((k, s) in sizes) draw("home-widgets/preview/${k.name.lowercase()}", k, s.first, s.second, input(), wallpaper = false) }

    /** The smallest size each can be made, on a narrow phone. */
    @Test fun small() {
        val small = mapOf(WidgetKind.QUICK to (130 to 56), WidgetKind.DAY to (130 to 130), WidgetKind.FOCUS to (130 to 130), WidgetKind.MONEY to (150 to 130), WidgetKind.MONTH to (220 to 230), WidgetKind.SHORTCUTS to (130 to 56), WidgetKind.FOCUSBAR to (190 to 56), WidgetKind.OVERVIEW to (190 to 110), WidgetKind.SPENDING to (220 to 110), WidgetKind.NETWORTH to (180 to 110), WidgetKind.HEAT to (180 to 110), WidgetKind.DAYS to (220 to 190), WidgetKind.PLANNER to (250 to 190))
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
        val row = WidgetViews.lists(WidgetKind.TODAY, input()).getValue(R.id.w_list).rows.filterIsInstance<com.lifora.app.widget.WRow.Line>().first { it.lead is com.lifora.app.widget.Lead.Tick }
        val act: Act = (row.lead as com.lifora.app.widget.Lead.Tick).act
        assertTrue(WidgetTicks.tap(store, act))
        draw("home-widgets/today-ticked", WidgetKind.TODAY, 364, 290, WidgetInput(store.state.value, idle))
    }
}
