package com.lifora.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.widget.RemoteViewsCompat
import com.lifora.app.R
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.minuteNow
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.widget.WidgetReceiver.Companion.putAct

/**
 * Draws the widgets. A launcher shows them, not the app, so they are RemoteViews (plain Android layouts, `res/layout/w_*.xml`)
 * and cannot use Compose, the Inter font or real blur; the look is the app's painted glass in the same Charcoal colours.
 */
object WidgetViews {
    private val c = LiforaColors()
    private val INK = c.ink.toArgb()
    private val MUTED = c.muted.toArgb()
    private val FAINT = c.faint.toArgb()
    private val BAD = c.bad.toArgb()
    private val OK = c.ok.toArgb()
    private val DARK = c.onAccent.toArgb()
    private val TRACK = c.line2.toArgb()
    /** A day without a check-in. Solid: a see-through colour filter would let the white dot under it show. */
    private val OFF = 0xFF46464D.toInt()

    /** Space the launcher gives a widget now, in dp. */
    data class Box(val w: Int, val h: Int)

    fun update(ctx: Context, mgr: AppWidgetManager, kind: WidgetKind, id: Int, input: WidgetInput?) {
        val rows = input?.let { list(kind, it) }
        val box = box(ctx, mgr, id)
        val views = build(ctx, kind, id, input, box, rows)
        // on Android 8 to 11 this keeps the rows on disk for the list's own service, from Android 12 they travel with the widget
        if (rows != null) RemoteViewsCompat.setRemoteAdapter(ctx, views, id, R.id.w_list, items(ctx, rows, box))
        mgr.updateAppWidget(id, views)
        if (rows != null && android.os.Build.VERSION.SDK_INT < 31) @Suppress("DEPRECATION") mgr.notifyAppWidgetViewDataChanged(id, R.id.w_list)
    }

    private fun box(ctx: Context, mgr: AppWidgetManager, id: Int): Box {
        val o = mgr.getAppWidgetOptions(id)
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return Box(if (w > 0) w else 320, if (h > 0) h else 200)
    }

    /** The rows of a list widget; null for the others. */
    fun list(kind: WidgetKind, i: WidgetInput): ListModel? = when (kind) {
        WidgetKind.TODAY -> WidgetData.today(i.state, WidgetTicks.shown(i.state), WidgetTicks.keys)
        WidgetKind.HABITS -> WidgetData.habits(i.state)
        WidgetKind.BILLS -> WidgetData.bills(WidgetTicks.shown(i.state), WidgetTicks.keys)
        WidgetKind.AGENDA -> WidgetData.comingUp(i.state, minuteNow())
        else -> null
    }

    /** Everything but the rows of a list. */
    fun build(ctx: Context, kind: WidgetKind, id: Int, input: WidgetInput?, box: Box, rows: ListModel? = null): RemoteViews = when {
        input == null -> message(ctx, kind)
        rows != null -> listFrame(ctx, kind, id, rows)
        else -> when (kind) {
            WidgetKind.QUICK -> quick(ctx, box)
            WidgetKind.DAY -> day(ctx, WidgetData.day(input.state, minuteNow()), box)
            WidgetKind.FOCUS -> focus(ctx, input, box)
            WidgetKind.MONEY -> money(ctx, WidgetData.money(input.state), box)
            else -> month(ctx, WidgetData.month(input.state))
        }
    }

    private fun rv(ctx: Context, layout: Int) = RemoteViews(ctx.packageName, layout)

    private fun opens(ctx: Context, link: String): PendingIntent =
        PendingIntent.getActivity(ctx, 0, WidgetClickActivity.open(ctx, link), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun message(ctx: Context, kind: WidgetKind) = rv(ctx, R.layout.w_message).apply {
        setTextViewText(R.id.w_title, "Open Lifora to sign in")
        setViewVisibility(R.id.w_logo, if (kind == WidgetKind.QUICK) View.GONE else View.VISIBLE)
        setOnClickPendingIntent(android.R.id.background, opens(ctx, "tab=home"))
    }

    /* ---------- lists ---------- */

    private fun listFrame(ctx: Context, kind: WidgetKind, id: Int, m: ListModel) = rv(ctx, R.layout.w_list).apply {
        setTextViewText(R.id.w_title, m.title)
        setTextViewText(R.id.w_sub, m.sub)
        setTextViewText(R.id.w_empty, m.empty)
        setEmptyView(R.id.w_list, R.id.w_empty)
        val (page, add) = when (kind) {
            WidgetKind.TODAY -> "tab=home" to ("action=task" to "Add a task")
            WidgetKind.BILLS -> "tab=money&focus=bills" to ("action=sub" to "Add a bill")
            WidgetKind.AGENDA -> "tab=calendar" to ("action=task" to "Add a task")
            else -> "tab=track" to null
        }
        setOnClickPendingIntent(R.id.w_head, opens(ctx, page))
        setOnClickPendingIntent(R.id.w_empty, opens(ctx, page))
        setViewVisibility(R.id.w_add, if (add != null) View.VISIBLE else View.GONE)
        if (add != null) { setOnClickPendingIntent(R.id.w_add, opens(ctx, add.first)); setContentDescription(R.id.w_add, add.second) }
        // each row fills in what its tap means, so this one must stay open to change; it can only ever reach our own activity
        val open = Intent(ctx, WidgetClickActivity::class.java).setData(Uri.parse("lifora://widget/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        val flag = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        setPendingIntentTemplate(R.id.w_list, PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or flag))
    }

    fun items(ctx: Context, m: ListModel, box: Box): RemoteViewsCompat.RemoteCollectionItems {
        val b = RemoteViewsCompat.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(3)
        m.rows.forEachIndexed { n, r -> b.addItem(n.toLong(), row(ctx, r, box.w >= 280)) }
        return b.build()
    }

    /** [wide]: there is room for a habit's last 7 days beside its name. */
    private fun row(ctx: Context, r: WRow, wide: Boolean): RemoteViews = when (r) {
        is WRow.Head -> rv(ctx, R.layout.w_row_head).apply { setTextViewText(R.id.w_title, r.text) }
        is WRow.Event -> rv(ctx, R.layout.w_row_event).apply {
            setTextViewText(R.id.w_time, r.time)
            setTextViewText(R.id.w_title, r.title)
            setInt(R.id.w_bar, "setColorFilter", parseHexColor(r.color).toArgb())
            setOnClickFillInIntent(R.id.w_row, Intent().putExtra(WidgetClickActivity.LINK, r.link))
        }
        is WRow.Line -> line(ctx, if (wide) r else r.copy(week = null))
    }

    private fun line(ctx: Context, r: WRow.Line) = rv(ctx, R.layout.w_row).apply {
        val lead = r.lead
        val struck = r.leaving
        setTextViewText(R.id.w_title, r.title)
        setTextColor(R.id.w_title, if (struck) FAINT else INK)
        setInt(R.id.w_title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG or if (struck) Paint.STRIKE_THRU_TEXT_FLAG else 0)
        setTextViewText(R.id.w_meta, r.meta.orEmpty())
        setTextColor(R.id.w_meta, if (r.bad) BAD else MUTED)
        setViewVisibility(R.id.w_meta, if (r.meta.isNullOrEmpty()) View.GONE else View.VISIBLE)
        setTextViewText(R.id.w_amount, if (struck) "Undo" else r.amount.orEmpty())
        setTextColor(R.id.w_amount, if (r.income) OK else INK)
        setViewVisibility(R.id.w_amount, if (struck || r.amount != null) View.VISIBLE else View.GONE)
        val open = Intent().putExtra(WidgetClickActivity.LINK, r.link)
        when (lead) {
            is Lead.Icon -> {
                setViewVisibility(R.id.w_ring, View.GONE)
                setViewVisibility(R.id.w_count, View.GONE)
                setImageViewResource(R.id.w_icon, icon(lead.kind))
                setInt(R.id.w_icon, "setColorFilter", MUTED)
                setOnClickFillInIntent(R.id.w_lead, open)
                setOnClickFillInIntent(R.id.w_row, open)
            }
            is Lead.Tick -> {
                val ink = lead.color?.let { parseHexColor(it).toArgb() }
                setImageViewResource(R.id.w_ring, if (lead.done) R.drawable.w_disc else R.drawable.w_ring)
                setInt(R.id.w_ring, "setColorFilter", ink ?: if (lead.done) INK else FAINT)
                setViewVisibility(R.id.w_ring, View.VISIBLE)
                setImageViewResource(R.id.w_icon, R.drawable.w_ic_check)
                setInt(R.id.w_icon, "setColorFilter", DARK)
                setViewVisibility(R.id.w_icon, if (lead.done) View.VISIBLE else View.GONE)
                setTextViewText(R.id.w_count, lead.count.orEmpty())
                setViewVisibility(R.id.w_count, if (lead.count != null) View.VISIBLE else View.GONE)
                val verb = when { lead.act.undo -> "Undo ${r.title}"; lead.act.kind == Act.HABIT -> if (lead.done) "Undo ${r.title} today" else "Check in ${r.title}"; lead.act.kind == Act.SUB -> "Mark ${r.title} paid"; else -> "Mark ${r.title} done" }
                setContentDescription(R.id.w_lead, verb)
                val tick = Intent().putAct(lead.act)
                setOnClickFillInIntent(R.id.w_lead, tick)
                setOnClickFillInIntent(R.id.w_row, if (struck) tick else open)
            }
        }
        setViewVisibility(R.id.w_week, if (r.week != null) View.VISIBLE else View.GONE)
        r.week?.let { w ->
            setContentDescription(R.id.w_week, "${w.count { it }} of the last 7 days done")
            val on = (lead as? Lead.Tick)?.color?.let { parseHexColor(it).toArgb() } ?: INK
            DOTS7.forEachIndexed { n, d -> setInt(d, "setColorFilter", if (w[n]) on else OFF) }
        }
    }

    private val DOTS7 = intArrayOf(R.id.w_d0, R.id.w_d1, R.id.w_d2, R.id.w_d3, R.id.w_d4, R.id.w_d5, R.id.w_d6)

    private fun icon(kind: String) = when (kind) {
        "task" -> R.drawable.w_ic_task
        "waiting" -> R.drawable.w_ic_hourglass
        "maintenance" -> R.drawable.w_ic_build
        "subscription" -> R.drawable.w_ic_repeat
        "warranty" -> R.drawable.w_ic_shield
        "income" -> R.drawable.w_ic_payments
        else -> R.drawable.w_ic_renew
    }

    /* ---------- the others ---------- */

    private fun quick(ctx: Context, box: Box) = rv(ctx, R.layout.w_quick).apply {
        // the box keeps at least 90dp for its word; buttons that no longer fit go, the least used first
        setTextViewText(R.id.w_title, if (box.w >= 330) "Add anything" else "Add")
        setViewVisibility(R.id.w_title, if (box.w >= 162) View.VISIBLE else View.GONE)
        setContentDescription(R.id.w_field, "Add anything")
        setOnClickPendingIntent(R.id.w_field, opens(ctx, "action=quick"))
        setOnClickPendingIntent(R.id.w_mic, opens(ctx, "action=quick&voice=1"))
        setOnClickPendingIntent(R.id.w_expense, opens(ctx, "action=expense"))
        setOnClickPendingIntent(R.id.w_task, opens(ctx, "action=task"))
        setViewVisibility(R.id.w_task, if (box.w >= 262) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_expense, if (box.w >= 212) View.VISIBLE else View.GONE)
    }

    private fun day(ctx: Context, m: DayModel, box: Box) = rv(ctx, R.layout.w_day).apply {
        // the ring takes what the line under it leaves
        val ring = (minOf(box.w - 28, box.h - 28 - 38)).coerceIn(56, 140)
        setImageViewBitmap(R.id.w_ringimg, ring(ctx, ring, if (m.total > 0) m.done.toFloat() / m.total else 0f))
        setTextViewText(R.id.w_big, if (m.total > 0) "${m.done}/${m.total}" else "0")
        setTextViewText(R.id.w_small, if (m.total > 0) "done" else "today")
        val all = m.total > 0 && m.done == m.total
        setTextViewText(R.id.w_title, m.next ?: if (all) "All done" else if (m.total == 0) "Nothing planned" else "${m.total - m.done} left today")
        setTextViewText(R.id.w_sub, m.nextAt ?: if (m.overdue > 0) "${m.overdue} overdue" else WidgetData.longDate(Dates.today()))
        setTextColor(R.id.w_sub, if (m.nextAt == null && m.overdue > 0) BAD else MUTED)
        setOnClickPendingIntent(android.R.id.background, opens(ctx, "view=today"))
    }

    /** The app's progress ring: a faint track and a white arc from the top. */
    private fun ring(ctx: Context, dp: Int, part: Float): Bitmap {
        val px = (dp * ctx.resources.displayMetrics.density).toInt().coerceIn(1, 480)
        val stroke = px * .07f
        val r = RectF(stroke / 2, stroke / 2, px - stroke / 2, px - stroke / 2)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = TRACK; strokeCap = Paint.Cap.ROUND }
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val cv = Canvas(b)
            cv.drawOval(r, p)
            p.color = INK
            if (part > 0f) cv.drawArc(r, -90f, 360f * part.coerceAtMost(1f), false, p)
        }
    }

    private fun focus(ctx: Context, i: WidgetInput, box: Box) = rv(ctx, R.layout.w_focus).apply {
        val t = i.timer
        val now = System.currentTimeMillis()
        // a period whose time is up shows as ended, never as a clock running below zero
        val running = t.running && Focus.remaining(t, now) > 0
        val left = if (t.active) Focus.remaining(t, now) else Focus.lengthMs(t, i.state.settings)
        val shown = if (t.countsUp) Focus.lengthMs(t, i.state.settings) - left else left
        val mode = if (t.mode == Focus.FOCUS) "Focus" else if (t.mode == Focus.SHORT) "Short break" else "Long break"
        setTextViewText(R.id.w_title, mode)
        setViewVisibility(R.id.w_title, if (box.h >= 150) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_chrono, if (running) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_clock, if (running) View.GONE else View.VISIBLE)
        if (running) {
            val at = SystemClock.elapsedRealtime()
            setChronometerCountDown(R.id.w_chrono, !t.countsUp)
            setChronometer(R.id.w_chrono, if (t.countsUp) at - shown else at + shown, null, true)
        } else {
            setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime(), null, false)
            setTextViewText(R.id.w_clock, Focus.fmtClock(shown))
        }
        val task = i.state.tasks.find { it.id == t.taskId }?.title
        setTextViewText(R.id.w_sub, task ?: if (running) "Running" else if (t.active) "Paused" else "Ready")
        setImageViewResource(R.id.w_go, if (running) R.drawable.w_ic_pause else R.drawable.w_ic_play)
        setInt(R.id.w_go, "setColorFilter", DARK)
        setContentDescription(R.id.w_go, if (running) "Pause" else "Start $mode")
        val toggle = Intent(ctx, WidgetReceiver::class.java).setAction(WidgetReceiver.FOCUS).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        setOnClickPendingIntent(R.id.w_go, PendingIntent.getBroadcast(ctx, 1, toggle, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        setOnClickPendingIntent(android.R.id.background, opens(ctx, "tab=track&focus=timer"))
    }

    private fun money(ctx: Context, m: MoneyModel, box: Box) = rv(ctx, R.layout.w_money).apply {
        setTextViewText(R.id.w_big, m.spent)
        setTextViewText(R.id.w_income, m.income)
        setTextViewText(R.id.w_left, m.left)
        setTextViewText(R.id.w_leftlabel, if (m.over) "Over" else "Left")
        setTextColor(R.id.w_left, if (m.over) BAD else INK)
        val wide = box.w >= 260
        setTextViewText(R.id.w_title, if (box.w >= 200) "This month" else "Money")
        setViewVisibility(R.id.w_stats, if (wide) View.VISIBLE else View.GONE)
        val pct = m.budgetPct
        val room = box.h >= 120
        setViewVisibility(R.id.w_meta, if (box.h >= 150) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_budget, if (pct != null && room) View.VISIBLE else View.GONE)
        if (pct != null) {
            val over = pct > 100
            setViewVisibility(R.id.w_bar, if (over) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.w_barbad, if (over) View.VISIBLE else View.GONE)
            setProgressBar(R.id.w_bar, 100, pct.coerceIn(0, 100), false)
            setProgressBar(R.id.w_barbad, 100, 100, false)
            setTextViewText(R.id.w_meta, "$pct% of budget" + if (wide) " · ${m.budgetText}" else "")
            setTextColor(R.id.w_meta, if (over) BAD else MUTED)
        }
        setOnClickPendingIntent(android.R.id.background, opens(ctx, "tab=money"))
        setOnClickPendingIntent(R.id.w_add, opens(ctx, "action=expense"))
        setContentDescription(R.id.w_add, "Add expense")
    }

    private fun month(ctx: Context, m: MonthModel) = rv(ctx, R.layout.w_month).apply {
        setTextViewText(R.id.w_title, m.month)
        setTextViewText(R.id.w_sub, m.year)
        setOnClickPendingIntent(R.id.w_head, opens(ctx, "tab=calendar"))
        setOnClickPendingIntent(R.id.w_add, opens(ctx, "action=task"))
        setContentDescription(R.id.w_add, "Add a task")
        removeAllViews(R.id.w_weeks)
        for (w in m.weeks) {
            val week = rv(ctx, R.layout.w_week)
            for (d in w) week.addView(R.id.w_weekrow, cell(ctx, d))
            addView(R.id.w_weeks, week)
        }
    }

    private val DOTS3 = intArrayOf(R.id.w_d0, R.id.w_d1, R.id.w_d2)

    private fun cell(ctx: Context, d: MonthCell) = rv(ctx, R.layout.w_cell).apply {
        setTextViewText(R.id.w_num, d.day.toString())
        setTextColor(R.id.w_num, if (d.today) DARK else if (d.inMonth) INK else FAINT)
        setInt(R.id.w_num, "setBackgroundResource", if (d.today) R.drawable.w_today else 0)
        DOTS3.forEachIndexed { n, v ->
            val col = d.dots.getOrNull(n)
            setViewVisibility(v, if (col != null) View.VISIBLE else View.GONE)
            if (col != null) { setInt(v, "setColorFilter", parseHexColor(col).toArgb()); setInt(v, "setImageAlpha", if (d.inMonth) 255 else 100) }
        }
        setContentDescription(R.id.w_cell, WidgetData.cellText(d) + if (d.today) ", today" else "")
        setOnClickPendingIntent(R.id.w_cell, opens(ctx, "tab=calendar&focus=${d.date}"))
    }
}
