package com.lifora.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.widget.RemoteViewsCompat
import com.lifora.app.R
import com.lifora.app.ui.home.minuteNow
import com.lifora.app.ui.theme.LiforaColors

internal object WidgetColors {
    private val c = LiforaColors()
    val INK = c.ink.toArgb()
    val MUTED = c.muted.toArgb()
    val FAINT = c.faint.toArgb()
    val BAD = c.bad.toArgb()
    val OK = c.ok.toArgb()
    val DARK = c.onAccent.toArgb()
    val TRACK = c.line2.toArgb()
    /** A day without a check-in. Solid: a see-through colour filter would let the white dot under it show. */
    val OFF = 0xFF46464D.toInt()
}

/**
 * Hands the widgets to Android. A launcher shows them, not the app, so they are RemoteViews (plain Android layouts, `res/layout/w_*.xml`)
 * and cannot use Compose, the Inter font or real blur; the look is the app's painted glass in the same Charcoal colours.
 * [WidgetDraw] fills the layouts, [WidgetCharts] paints the pictures in them.
 */
object WidgetViews {
    /** Space the launcher gives a widget now, in dp. */
    data class Box(val w: Int, val h: Int)

    /** From this width a widget with two halves shows both. */
    const val TWO = 300

    fun update(ctx: Context, mgr: AppWidgetManager, kind: WidgetKind, id: Int, input: WidgetInput?, o: WidgetOptions = WidgetOptions()) {
        val lists = input?.let { lists(kind, it, o) }.orEmpty()
        val box = box(ctx, mgr, id)
        val views = build(ctx, kind, id, input, box, o, lists)
        // on Android 8 to 11 this keeps the rows on disk for the list's own service, from Android 12 they travel with the widget
        for ((v, m) in lists) RemoteViewsCompat.setRemoteAdapter(ctx, views, id, v, items(ctx, kind, m, box, o))
        mgr.updateAppWidget(id, views)
        if (Build.VERSION.SDK_INT < 31) for (v in lists.keys) @Suppress("DEPRECATION") mgr.notifyAppWidgetViewDataChanged(id, v)
    }

    fun box(ctx: Context, mgr: AppWidgetManager, id: Int): Box {
        val o = mgr.getAppWidgetOptions(id)
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return Box(if (w > 0) w else 320, if (h > 0) h else 200)
    }

    /** What the lists of a widget hold, by the view they are shown in. */
    fun lists(kind: WidgetKind, i: WidgetInput, o: WidgetOptions = WidgetOptions()): Map<Int, ListModel> {
        val st = i.state
        val hide = o.hideMoney
        fun tasks() = WidgetData.tasks(st, o.tasks, WidgetTicks.shown(st), WidgetTicks.keys, hide = hide)
        fun bills(days: Int) = WidgetData.bills(WidgetTicks.shown(st), WidgetTicks.keys, days = days, hide = hide)
        val main = when (kind) {
            WidgetKind.TODAY, WidgetKind.BOARD -> tasks()
            WidgetKind.HABITS -> WidgetData.habits(st, hideDone = o.hideDone)
            WidgetKind.BILLS -> bills(o.daysFor(kind))
            WidgetKind.AGENDA, WidgetKind.PLANNER -> WidgetData.comingUp(st, minuteNow(), days = o.daysFor(kind), habits = o.calHabits)
            WidgetKind.DAYS -> WidgetData.week(st, minuteNow(), o.start, habits = o.calHabits).list
            WidgetKind.BUDGETS -> WidgetData.budgets(st, hide = hide)
            WidgetKind.GOALS -> WidgetData.goals(st, o.show, hide = hide)
            WidgetKind.RENEWALS -> WidgetData.renewals(st, o.show, o.daysFor(kind), hide = hide)
            WidgetKind.OWED -> WidgetData.owed(st, o.show, hide = hide)
            else -> return emptyMap()
        }
        if (kind != WidgetKind.BOARD) return mapOf(R.id.w_list to main)
        val side = when (o.side) { "agenda" -> WidgetData.comingUp(st, minuteNow(), days = 7); "bills" -> bills(30); else -> WidgetData.habits(st) }
        return mapOf(R.id.w_list to main, R.id.w_list2 to side)
    }

    /** Everything but the rows of the lists. */
    fun build(ctx: Context, kind: WidgetKind, id: Int, input: WidgetInput?, box: Box, o: WidgetOptions = WidgetOptions(), lists: Map<Int, ListModel> = input?.let { lists(kind, it, o) }.orEmpty()): RemoteViews =
        WidgetDraw(ctx, kind, id, o, box).run { if (input == null) message() else draw(input, lists) }

    /** Width of a list's rows. */
    private fun rowWidth(kind: WidgetKind, box: Box) = if (box.w >= TWO && (kind == WidgetKind.BOARD || kind == WidgetKind.PLANNER)) (box.w - 36) / 2 else box.w

    fun items(ctx: Context, kind: WidgetKind, m: ListModel, box: Box, o: WidgetOptions = WidgetOptions()): RemoteViewsCompat.RemoteCollectionItems {
        val b = RemoteViewsCompat.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(5)
        val d = WidgetDraw(ctx, kind, 0, o, box)
        m.rows.forEachIndexed { n, r -> b.addItem(n.toLong(), d.row(r, rowWidth(kind, box))) }
        return b.build()
    }

    /** The widget as an ordinary view, for the options page: its lists are plain columns of their first rows, and nothing in it can be tapped. */
    fun preview(ctx: Context, kind: WidgetKind, input: WidgetInput?, box: Box, o: WidgetOptions): View {
        val lists = input?.let { lists(kind, it, o) }.orEmpty()
        val frame = object : FrameLayout(ctx) { override fun onInterceptTouchEvent(e: android.view.MotionEvent) = true }
        val root = build(ctx, kind, 0, input, box, o, lists).apply(ctx, frame)
        for ((v, m) in lists) {
            if (m.rows.isEmpty()) continue
            val list = root.findViewById<View>(v) ?: continue
            val parent = list.parent as ViewGroup
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val d = WidgetDraw(ctx, kind, 0, o, box)
            for (r in m.rows.take(8)) col.addView(d.row(r, rowWidth(kind, box)).apply(ctx, col))
            parent.removeAllViews()
            parent.addView(android.widget.ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(col) })
        }
        frame.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        return frame
    }
}
