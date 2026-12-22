package com.lifora.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lifora.app.data.Session
import com.lifora.app.domain.Areas
import com.lifora.app.model.State
import com.lifora.app.session
import com.lifora.app.ui.components.LChip
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.SheetHeader
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The options of one placed widget. The home screen opens it (touch and hold the widget, then its settings), and Settings does.
 * Some older home screens open it when a widget is placed and take the widget back unless it answers OK, so Save says so.
 */
class WidgetOptionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bg = LiforaColors().bg.toArgb()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(bg), navigationBarStyle = SystemBarStyle.dark(bg))
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val mgr = AppWidgetManager.getInstance(this)
        val kind = WidgetKind.of(mgr.getAppWidgetInfo(id)?.provider?.className) ?: return finish()
        val box = WidgetViews.box(this, mgr, id)
        setContent {
            LiforaTheme {
                WidgetOptionsPage(kind, box, liveInput(), WidgetOptionStore.load(this, id), onClose = { finish() }) { o -> save(id, o) }
            }
        }
    }

    internal fun save(id: Int, o: WidgetOptions) {
        WidgetOptionStore.save(this, id, o)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        Widgets.keepFresh(this)
        Widgets.refreshSoon(this)
        finish()
    }

    /** The signed-in person's data, or null; it can still be on its way when the app was not running. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Composable
    private fun liveInput(): WidgetInput? {
        val flow = remember {
            session.auth.flatMapLatest { a -> if (a is Session.Auth.SignedIn) combine(a.store.ready, a.store.state) { _, _ -> Widgets.input(this) } else flowOf(null) }
        }
        return flow.collectAsState(remember { Widgets.input(this) }).value
    }

    companion object {
        fun open(ctx: Context, id: Int): Intent = Intent(ctx, WidgetOptionsActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}

private val KEEP = Saver<WidgetOptions, String>({ Json.encodeToString(it) }, { Json.decodeFromString(it) })

/** The widget as it will look on top, its settings under it, Save at the bottom. */
@Composable
internal fun WidgetOptionsPage(kind: WidgetKind, box: WidgetViews.Box, input: WidgetInput?, start: WidgetOptions, onClose: () -> Unit, onSave: (WidgetOptions) -> Unit) {
    var o by rememberSaveable(stateSaver = KEEP) { mutableStateOf(start) }
    // on a low screen the picture scrolls away with the rest, so the settings have room
    val low = LocalConfiguration.current.screenHeightDp < 560
    Box(Modifier.fillMaxSize().background(Lc.bg).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            SheetHeader(kind.label, onClose, "Widget options")
            if (!low) Preview(kind, box, input, o, 250)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                if (low) Preview(kind, box, input, o, 170)
                for (opt in kind.opts) Setting(opt, kind, o, input?.state) { o = it }
                Field("Look") { Segmented(WidgetOptions.LOOKS, o.look, { o = o.copy(look = it) }) }
                Field("Text size") { Segmented(WidgetOptions.SIZES, o.text, { o = o.copy(text = it) }) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            PrimaryButton("Save", { onSave(o) }, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp))
        }
    }
}

private val WALL = Brush.linearGradient(listOf(Color(0xFF3A4862), Color(0xFF786882), Color(0xFF2E3648)))

@Composable
private fun Preview(kind: WidgetKind, box: WidgetViews.Box, input: WidgetInput?, o: WidgetOptions, maxHeight: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs).clip(RoundedCornerShape(20.dp)).background(WALL).padding(Space.md), contentAlignment = Alignment.Center) {
        // drawn at its real width and made smaller as a whole, so it shows exactly what the home screen will
        val fit = minOf(1f, maxWidth.value / box.w)
        val b = WidgetViews.Box(box.w, minOf(box.h, (maxHeight / fit).toInt()))
        Box(Modifier.size((b.w * fit).dp, (b.h * fit).dp).semantics { contentDescription = "How the widget will look" }, contentAlignment = Alignment.Center) {
            key(o, input, b) { AndroidView({ WidgetViews.preview(it, kind, input, b, o) }, Modifier.requiredSize(b.w.dp, b.h.dp).scale(fit)) }
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
private fun Setting(opt: Opt, kind: WidgetKind, o: WidgetOptions, st: State?, set: (WidgetOptions) -> Unit) {
    when (opt) {
        Opt.TASKS -> {
            val areas = st?.let { Areas.visibleAreas(it) }.orEmpty().map { "area:${it.id}" to it.name }
            val all = WidgetOptions.TASK_LISTS + areas
            Field("Tasks") { SelectField(all, if (all.any { it.first == o.tasks }) o.tasks else "today", { set(o.copy(tasks = it)) }, sheetTitle = "Tasks") }
        }
        Opt.SIDE -> Field("Second list") { Segmented(WidgetOptions.SIDES, o.side, { set(o.copy(side = it)) }) }
        Opt.DAYS -> Field("How far ahead") { Segmented(kind.days.map { it to if (it == 365) "1 year" else "$it days" }, o.daysFor(kind), { set(o.copy(days = it)) }) }
        Opt.SHOW -> Field("Show") { Segmented(kind.shows, kind.shows.find { it.first == o.show }?.first ?: "all", { set(o.copy(show = it)) }) }
        Opt.PERIOD -> Field("Period") { Segmented(WidgetOptions.PERIODS, o.period, { set(o.copy(period = it)) }) }
        Opt.CHART -> Field("Chart") { Segmented(WidgetOptions.CHARTS, o.chart, { set(o.copy(chart = it)) }) }
        Opt.START -> Field("Days") { Segmented(WidgetOptions.STARTS, o.start, { set(o.copy(start = it)) }) }
        Opt.MONTHS -> Field("Chart") { Segmented(listOf(6 to "6 months", 12 to "1 year", 24 to "2 years"), o.months, { set(o.copy(months = it)) }) }
        Opt.HABIT -> {
            val all = listOf("" to "All habits") + st?.habits.orEmpty().filter { it.archived != true }.map { it.id to it.name }
            Field("Habit") { SelectField(all, o.habit?.takeIf { h -> all.any { it.first == h } }.orEmpty(), { set(o.copy(habit = it.ifEmpty { null })) }, sheetTitle = "Habit") }
        }
        Opt.WEEK_DOTS -> ToggleRow("Show the last 7 days", o.weekDots, { set(o.copy(weekDots = it)) })
        Opt.HIDE_DONE -> ToggleRow("Hide habits that are done", o.hideDone, { set(o.copy(hideDone = it)) })
        Opt.CAL_HABITS -> ToggleRow("Show habits", o.calHabits, { set(o.copy(calHabits = it)) })
        Opt.HIDE_MONEY -> ToggleRow("Hide amounts", o.hideMoney, { set(o.copy(hideMoney = it)) }, sub = "Anyone who sees your phone can read a widget")
        Opt.TILES -> Field("Numbers") {
            Choices(WidgetOptions.TILES, o.tiles.toSet(), WidgetOptions.TILES.size, 1) { on -> set(o.copy(tiles = WidgetOptions.TILES.map { it.first }.filter { it in on })) }
        }
        Opt.BUTTONS -> Field("Buttons, up to ${kind.maxButtons}") {
            // Quick add has its own Add box already
            val all = Shortcut.entries.filter { kind == WidgetKind.SHORTCUTS || it != Shortcut.ADD }.map { it.key to it.label }
            Choices(all, o.buttonsFor(kind).map { it.key }.toSet(), kind.maxButtons, if (kind == WidgetKind.SHORTCUTS) 1 else 0) { set(o.copy(buttons = it.toList())) }
        }
    }
}

/** Chips of which between [least] and [most] can be on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(all: List<Pair<String, String>>, on: Set<String>, most: Int, least: Int, set: (Set<String>) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        for ((k, label) in all) {
            val sel = k in on
            LChip(label, sel, { set(if (sel) on - k else on + k) }, enabled = if (sel) on.size > least else on.size < most, role = Role.Checkbox)
        }
    }
}
