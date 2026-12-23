package com.lifora.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.R
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.home.dayName
import com.lifora.app.ui.home.minuteNow
import com.lifora.app.widget.WidgetReceiver.Companion.putAct

/** Fills the layouts of one widget: [o] are its options, [box] the room it has. */
internal class WidgetDraw(private val ctx: Context, private val kind: WidgetKind, private val id: Int, private val o: WidgetOptions, private val box: WidgetViews.Box) {
    private val INK = WidgetColors.INK
    private val MUTED = WidgetColors.MUTED
    private val FAINT = WidgetColors.FAINT
    private val BAD = WidgetColors.BAD
    private val OK = WidgetColors.OK
    private val DARK = WidgetColors.DARK
    private val OFF = WidgetColors.OFF

    private val charts = WidgetCharts(ctx, o.scale)
    /** Side by side needs this much; below it the first half has the widget to itself. */
    private val two get() = box.w >= WidgetViews.TWO

    private fun rv(layout: Int) = RemoteViews(ctx.packageName, layout).apply {
        if (o.scale != 1f) SIZES[layout]?.forEach { (v, sp) -> setTextViewTextSize(v, TypedValue.COMPLEX_UNIT_SP, sp * o.scale) }
        when (o.look) {
            WidgetOptions.SOLID -> setInt(android.R.id.background, "setBackgroundResource", R.drawable.w_bg_solid)
            WidgetOptions.CLEAR -> setInt(android.R.id.background, "setBackgroundResource", R.drawable.w_bg_clear)
        }
    }

    /** Adding opens a box over the home screen; everything else opens the app. */
    private fun opens(link: String): PendingIntent =
        PendingIntent.getActivity(ctx, 0, if (link.startsWith("action=")) WidgetAddActivity.open(ctx, link) else WidgetClickActivity.open(ctx, link), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun message() = rv(R.layout.w_message).apply {
        setTextViewText(R.id.w_title, "Open Lifora to start")
        setViewVisibility(R.id.w_logo, if (box.h < 90) View.GONE else View.VISIBLE)
        setOnClickPendingIntent(android.R.id.background, opens("tab=home"))
    }

    fun draw(i: WidgetInput, lists: Map<Int, ListModel>): RemoteViews = when (kind) {
        WidgetKind.QUICK -> quick()
        WidgetKind.SHORTCUTS -> shortcuts()
        WidgetKind.DAY -> if (o.show == "habits") day(WidgetData.habitDay(i.state), "tab=track") else day(WidgetData.day(i.state, minuteNow()), "view=today")
        WidgetKind.OVERVIEW -> overview(i)
        WidgetKind.FOCUS -> focus(i)
        WidgetKind.FOCUSBAR -> focusBar(i)
        WidgetKind.MONEY -> money(WidgetData.money(i.state, period = o.period, hide = o.hideMoney))
        WidgetKind.SPENDING -> spending(WidgetData.spending(i.state, o.chart, hide = o.hideMoney))
        WidgetKind.NETWORTH -> netWorth(WidgetData.netWorth(i.state, o.months, hide = o.hideMoney))
        WidgetKind.HEAT -> heat(i)
        WidgetKind.MONTH -> month(WidgetData.month(i.state, habits = o.calHabits))
        WidgetKind.DAYS -> week(WidgetData.week(i.state, minuteNow(), o.start, habits = o.calHabits), lists.getValue(R.id.w_list))
        WidgetKind.PLANNER -> planner(WidgetData.month(i.state, habits = o.calHabits), lists.getValue(R.id.w_list))
        WidgetKind.BOARD -> board(lists.getValue(R.id.w_list), lists.getValue(R.id.w_list2))
        else -> listFrame(lists.getValue(R.id.w_list))
    }

    /* ---------- lists ---------- */

    private fun listFrame(m: ListModel) = rv(R.layout.w_list).apply {
        val page = when (kind) {
            WidgetKind.TODAY -> WidgetData.tasksLink(o.tasks)
            WidgetKind.BILLS -> "tab=money&focus=bills"
            WidgetKind.AGENDA -> "tab=calendar"
            WidgetKind.BUDGETS -> "tab=money&focus=budgets"
            WidgetKind.GOALS -> if (o.show == "savings") "tab=money&focus=goals" else "tab=track&focus=goals"
            WidgetKind.OWED -> "tab=money&focus=owed"
            WidgetKind.RENEWALS -> "tab=assets"
            else -> "tab=track"
        }
        list(m, page)
        add(when (kind) { WidgetKind.TODAY, WidgetKind.AGENDA -> "task"; WidgetKind.BILLS -> "sub"; WidgetKind.BUDGETS -> "expense"; else -> null })
    }

    /** The round button in the corner; null leaves it out. */
    private fun RemoteViews.add(action: String?) {
        setViewVisibility(R.id.w_add, if (action != null) View.VISIBLE else View.GONE)
        if (action == null) return
        setOnClickPendingIntent(R.id.w_add, opens("action=$action"))
        setContentDescription(R.id.w_add, when (action) { "sub" -> "Add a bill"; "expense" -> "Add expense"; else -> "Add a task" })
    }

    /** Heading, list and the words for an empty list; [second] is the right half of a widget with two lists. */
    private fun RemoteViews.list(m: ListModel, page: String, second: Boolean = false) {
        val list = if (second) R.id.w_list2 else R.id.w_list
        val empty = if (second) R.id.w_empty2 else R.id.w_empty
        heading(m.title, m.sub, page, second)
        setTextViewText(empty, m.empty)
        setEmptyView(list, empty)
        setOnClickPendingIntent(empty, opens(page))
        // each row fills in what its tap means, so this one must stay open to change; it can only ever reach our own activity
        val open = Intent(ctx, WidgetClickActivity::class.java).setData(Uri.parse("lifora://widget/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        val flag = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        setPendingIntentTemplate(list, PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or flag))
    }

    private fun RemoteViews.heading(title: String, sub: String, page: String, second: Boolean = false) {
        setTextViewText(if (second) R.id.w_title2 else R.id.w_title, title)
        setTextViewText(if (second) R.id.w_sub2 else R.id.w_sub, sub)
        setOnClickPendingIntent(if (second) R.id.w_head2 else R.id.w_head, opens(page))
    }

    /** Two lists side by side. */
    private fun board(left: ListModel, right: ListModel) = rv(R.layout.w_board).apply {
        list(left, WidgetData.tasksLink(o.tasks))
        list(right, when (o.side) { "agenda" -> "tab=calendar"; "bills" -> "tab=money&focus=bills"; else -> "tab=track" }, second = true)
        add("task")
        setViewVisibility(R.id.w_side, if (two) View.VISIBLE else View.GONE)
    }

    /** Width of a list's rows in dp: from 280 there is room for a habit's last 7 days, below 200 an event's time goes under it. */
    fun row(r: WRow, w: Int): RemoteViews = when (r) {
        is WRow.Head -> rv(R.layout.w_row_head).apply { setTextViewText(R.id.w_title, r.text) }
        is WRow.Event -> rv(if (w < 200) R.layout.w_row_event_tall else R.layout.w_row_event).apply {
            setTextViewText(R.id.w_time, r.time)
            setTextViewText(R.id.w_title, r.title)
            setInt(R.id.w_bar, "setColorFilter", parseHexColor(r.color).toArgb())
            setOnClickFillInIntent(R.id.w_row, Intent().putExtra(WidgetClickActivity.LINK, r.link))
        }
        is WRow.Bar -> rv(R.layout.w_row_bar).apply {
            setTextViewText(R.id.w_title, r.title)
            setTextViewText(R.id.w_amount, r.right)
            setTextColor(R.id.w_amount, if (r.bad) BAD else INK)
            setTextViewText(R.id.w_meta, r.meta.orEmpty())
            setViewVisibility(R.id.w_meta, if (r.meta.isNullOrEmpty()) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.w_dot, if (r.color != null) View.VISIBLE else View.GONE)
            r.color?.let { setInt(R.id.w_dot, "setColorFilter", parseHexColor(it).toArgb()) }
            bar((r.part * 100).toInt(), r.bad)
            setOnClickFillInIntent(R.id.w_row, Intent().putExtra(WidgetClickActivity.LINK, r.link))
        }
        is WRow.Line -> line(r.copy(week = r.week?.takeIf { w >= 280 && o.weekDots }, amount = r.amount?.takeIf { w >= 200 })).apply {
            if (w < 200) { // half a widget: let the words wrap instead of cutting them
                setInt(R.id.w_title, "setMaxLines", 3)
                setInt(R.id.w_meta, "setMaxLines", 2)
                setViewPadding(R.id.w_row, 0, 0, (6 * ctx.resources.displayMetrics.density).toInt(), 0)
            }
        }
    }

    /** The white bar, or the full red one when a limit is passed: a bar cannot change colour before Android 12. */
    private fun RemoteViews.bar(pct: Int, bad: Boolean) {
        setViewVisibility(R.id.w_bar, if (bad) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.w_barbad, if (bad) View.VISIBLE else View.GONE)
        setProgressBar(R.id.w_bar, 100, pct.coerceIn(0, 100), false)
        setProgressBar(R.id.w_barbad, 100, 100, false)
    }

    private fun line(r: WRow.Line) = rv(R.layout.w_row).apply {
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
        "person" -> R.drawable.w_ic_person
        "calendar" -> R.drawable.w_ic_calendar
        "receipt" -> R.drawable.w_ic_receipt
        "wallet" -> R.drawable.w_ic_wallet
        "alert" -> R.drawable.w_ic_alert
        "inbox" -> R.drawable.w_ic_inbox
        "timer" -> R.drawable.w_ic_timer
        "trend" -> R.drawable.w_ic_trend
        else -> R.drawable.w_ic_renew
    }

    /* ---------- the others ---------- */

    private fun quick() = rv(R.layout.w_quick).apply {
        // the box keeps at least 90dp for its word; buttons that no longer fit go, the last ones first
        setTextViewText(R.id.w_title, if (box.w >= 330) "Add anything" else "Add")
        setViewVisibility(R.id.w_title, if (box.w >= 162) View.VISIBLE else View.GONE)
        setContentDescription(R.id.w_field, "Add anything")
        setOnClickPendingIntent(R.id.w_field, opens("action=quick"))
        val on = o.buttonsFor(kind)
        intArrayOf(R.id.w_mic, R.id.w_expense, R.id.w_task).forEachIndexed { n, v ->
            val b = on.getOrNull(n)
            setViewVisibility(v, if (b != null && box.w >= 112 + n * 50) View.VISIBLE else View.GONE)
            if (b != null) { setImageViewResource(v, b.icon); setContentDescription(v, b.label); setOnClickPendingIntent(v, opens(b.link)) }
        }
    }

    private fun shortcuts() = rv(R.layout.w_shortcuts).apply {
        removeAllViews(android.R.id.background)
        val on = o.buttonsFor(kind).take((box.w - 16) / 50)
        val letter = 6.6f * o.scale * ctx.resources.configuration.fontScale
        val named = box.h >= 78 && on.isNotEmpty() && on.maxOf { it.label.length } * letter <= (box.w - 16) / on.size
        for (b in on) addView(android.R.id.background, rv(R.layout.w_shortcut).apply {
            setImageViewResource(R.id.w_icon, b.icon)
            setTextViewText(R.id.w_small, b.label)
            setViewVisibility(R.id.w_small, if (named) View.VISIBLE else View.GONE)
            setContentDescription(R.id.w_go, b.label)
            setOnClickPendingIntent(R.id.w_go, opens(b.link))
        })
    }

    private fun overview(i: WidgetInput) = rv(R.layout.w_overview).apply {
        val st = i.state
        val d = WidgetData.day(st, minuteNow())
        val sub = if (d.total == 0) "Nothing planned" else if (d.done == d.total) "All ${d.total} done" else "${d.total - d.done} left" + if (d.overdue > 0) ", ${d.overdue} overdue" else ""
        heading(WidgetData.longDate(Dates.today()), sub, "tab=home")
        add("task")
        val tall = box.h >= 130
        setViewVisibility(R.id.w_head, if (tall) View.VISIBLE else View.GONE)
        if (!tall) setViewVisibility(R.id.w_add, View.GONE)
        val per = ((box.w - 24) / 66).coerceAtLeast(2)
        val rows = ((box.h - if (tall) 68 else 16) / 80).coerceAtLeast(1)
        val tiles = WidgetData.overview(st, minuteNow(), o.tiles, hide = o.hideMoney).take(per * rows)
        removeAllViews(R.id.w_tiles)
        val lines = (tiles.size + per - 1) / per
        if (lines > 0) for (line in tiles.chunked((tiles.size + lines - 1) / lines)) {
            val r = rv(R.layout.w_tilerow)
            for (t in line) r.addView(R.id.w_tilerow, tile(t))
            addView(R.id.w_tiles, r)
        }
    }

    private fun tile(t: Tile) = rv(R.layout.w_tile).apply {
        setViewVisibility(R.id.w_ringimg, if (t.part != null) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_icon, if (t.part == null) View.VISIBLE else View.GONE)
        if (t.part != null) setImageViewBitmap(R.id.w_ringimg, charts.ring(24, t.part, .13f))
        else { setImageViewResource(R.id.w_icon, icon(t.icon)); setInt(R.id.w_icon, "setColorFilter", MUTED) }
        setTextViewText(R.id.w_big, t.big)
        setTextColor(R.id.w_big, if (t.bad) BAD else INK)
        setTextViewText(R.id.w_small, t.label)
        setContentDescription(R.id.w_tile, "${t.label}: ${t.big}")
        setOnClickPendingIntent(R.id.w_tile, opens(t.link))
    }

    private fun day(m: DayModel, link: String) = rv(R.layout.w_day).apply {
        // the ring takes what the line under it leaves
        val ring = (minOf(box.w - 28, box.h - 28 - 38)).coerceIn(56, 140)
        setImageViewBitmap(R.id.w_ringimg, charts.ring(ring, if (m.total > 0) m.done.toFloat() / m.total else 0f))
        setTextViewText(R.id.w_big, if (m.total > 0) "${m.done}/${m.total}" else "0")
        setTextViewText(R.id.w_small, if (m.total > 0) "done" else "today")
        val all = m.total > 0 && m.done == m.total
        setTextViewText(R.id.w_title, m.next ?: if (all) "All done" else if (m.total == 0) "Nothing planned" else "${m.total - m.done} left today")
        setTextViewText(R.id.w_sub, m.nextAt ?: if (m.overdue > 0) "${m.overdue} overdue" else WidgetData.longDate(Dates.today()))
        setTextColor(R.id.w_sub, if (m.nextAt == null && m.overdue > 0) BAD else MUTED)
        setOnClickPendingIntent(android.R.id.background, opens(link))
    }

    private fun focus(i: WidgetInput) = rv(R.layout.w_focus).apply {
        clock(i) { mode, task, how ->
            setTextViewText(R.id.w_title, mode)
            setViewVisibility(R.id.w_title, if (box.h >= 150) View.VISIBLE else View.GONE)
            setTextViewText(R.id.w_sub, task ?: how)
        }
    }

    private fun focusBar(i: WidgetInput) = rv(R.layout.w_focus_bar).apply {
        clock(i) { mode, task, how ->
            setTextViewText(R.id.w_title, task ?: mode)
            setViewVisibility(R.id.w_title, if (box.w >= 220) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.w_sub, if (box.w >= 220) View.VISIBLE else View.GONE)
            setTextViewText(R.id.w_sub, if (task != null) "$mode, ${how.lowercase()}" else how)
            setTextViewText(R.id.w_income, WidgetData.minutes(Focus.focusToday(i.state.focusSessions)))
            setViewVisibility(R.id.w_stats, if (box.w >= 290) View.VISIBLE else View.GONE)
        }
    }

    /** The clock and its button; [say] gets the mode, the task and whether it runs. */
    private fun RemoteViews.clock(i: WidgetInput, say: (String, String?, String) -> Unit) {
        val t = i.timer
        val now = System.currentTimeMillis()
        // a period whose time is up shows as ended, never as a clock running below zero
        val running = t.running && Focus.remaining(t, now) > 0
        val left = if (t.active) Focus.remaining(t, now) else Focus.lengthMs(t, i.state.settings)
        val shown = if (t.countsUp) Focus.lengthMs(t, i.state.settings) - left else left
        val mode = if (t.mode == Focus.FOCUS) "Focus" else if (t.mode == Focus.SHORT) "Short break" else "Long break"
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
        say(mode, i.state.tasks.find { it.id == t.taskId }?.title, if (running) "Running" else if (t.active) "Paused" else "Ready")
        setImageViewResource(R.id.w_go, if (running) R.drawable.w_ic_pause else R.drawable.w_ic_play)
        setInt(R.id.w_go, "setColorFilter", DARK)
        setContentDescription(R.id.w_go, if (running) "Pause" else "Start $mode")
        val toggle = Intent(ctx, WidgetReceiver::class.java).setAction(WidgetReceiver.FOCUS).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        setOnClickPendingIntent(R.id.w_go, PendingIntent.getBroadcast(ctx, 1, toggle, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        setOnClickPendingIntent(android.R.id.background, opens("tab=track&focus=timer"))
    }

    private fun money(m: MoneyModel) = rv(R.layout.w_money).apply {
        setTextViewText(R.id.w_big, m.spent)
        setTextViewText(R.id.w_income, m.income)
        setTextViewText(R.id.w_left, m.left)
        setTextViewText(R.id.w_leftlabel, if (m.over) "Over" else "Left")
        setTextColor(R.id.w_left, if (m.over) BAD else INK)
        val wide = box.w >= 260
        setTextViewText(R.id.w_title, if (box.w >= 200) "This ${o.period}" else "Money")
        setViewVisibility(R.id.w_stats, if (wide) View.VISIBLE else View.GONE)
        val pct = m.budgetPct
        val room = box.h >= 120
        setViewVisibility(R.id.w_meta, if (box.h >= 150) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_budget, if (pct != null && room) View.VISIBLE else View.GONE)
        if (pct != null) {
            val over = pct > 100
            bar(pct, over)
            setTextViewText(R.id.w_meta, "$pct% of budget" + if (wide) " · ${m.budgetText}" else "")
            setTextColor(R.id.w_meta, if (over) BAD else MUTED)
        }
        setOnClickPendingIntent(android.R.id.background, opens("tab=money"))
        setOnClickPendingIntent(R.id.w_add, opens("action=expense"))
        setContentDescription(R.id.w_add, "Add expense")
    }

    private fun spending(m: SpendingModel) = rv(R.layout.w_spending).apply {
        heading("${m.total} spent", m.sub, "tab=money&focus=report")
        add("expense")
        val none = m.slices.isEmpty() && m.bars.all { it.amount == 0.0 }
        val cats = o.chart == "category"
        val room = box.h - 8 - 48 - 8 - 12
        setTextViewText(R.id.w_empty, "Nothing spent this month")
        setViewVisibility(R.id.w_empty, if (none) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_stack, if (!none && cats) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_legend, if (!none && cats) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.w_chart, if (!none && !cats && room >= 30) View.VISIBLE else View.GONE)
        if (none) return@apply
        if (!cats) {
            setImageViewBitmap(R.id.w_chart, charts.bars(box.w - 36, room, m.bars, m.now, o.chart == "month"))
            setContentDescription(R.id.w_chart, if (o.chart == "month") m.bars.joinToString(", ") { "${it.name} ${it.text}" } else "Spending day by day, ${m.total} so far")
            return@apply
        }
        setImageViewBitmap(R.id.w_stack, charts.stack(box.w - 36, 10, m.slices))
        val cols = if (box.w >= 280) 2 else 1
        val lines = ((room - 18) / (22 * o.scale).toInt()).coerceIn(0, 6 / cols)
        removeAllViews(R.id.w_legend)
        for (line in m.slices.take(lines * cols).chunked(cols)) {
            val r = rv(R.layout.w_tilerow)
            for (s in line) r.addView(R.id.w_tilerow, rv(R.layout.w_legend).apply {
                setInt(R.id.w_icon, "setColorFilter", parseHexColor(s.color).toArgb())
                setTextViewText(R.id.w_title, s.name)
                setTextViewText(R.id.w_amount, s.text)
            })
            if (line.size < cols) r.addView(R.id.w_tilerow, rv(R.layout.w_legend).apply { setViewVisibility(R.id.w_icon, View.INVISIBLE) })
            addView(R.id.w_legend, r)
        }
    }

    private fun netWorth(m: NetWorthModel) = rv(R.layout.w_networth).apply {
        setTextViewText(R.id.w_big, m.total)
        setTextColor(R.id.w_big, if (m.negative) BAD else INK)
        setTextViewText(R.id.w_sub, m.sub)
        setTextViewText(R.id.w_income, m.own)
        setTextViewText(R.id.w_left, m.owe)
        setViewVisibility(R.id.w_stats, if (box.w >= 290) View.VISIBLE else View.GONE)
        val room = box.h - (14 + 12 + 8 + 72 * o.scale).toInt()
        val chart = m.line.size > 1 && room >= 28
        setViewVisibility(R.id.w_chart, if (chart) View.VISIBLE else View.GONE)
        if (chart) { setImageViewBitmap(R.id.w_chart, charts.line(box.w - 36, room, m.line)); setContentDescription(R.id.w_chart, "The last ${m.line.size} months") }
        setOnClickPendingIntent(android.R.id.background, opens("tab=money&focus=networth"))
    }

    private fun heat(i: WidgetInput) = rv(R.layout.w_heat).apply {
        val w = box.w - 36
        val h = (box.h - 8 - 48 - 4 - 12).coerceAtLeast(28)
        val pitch = (h / 7f).coerceAtMost(22f)
        val m = WidgetData.heat(i.state, o.habit, (w / pitch).toInt().coerceIn(4, 53))
        heading(m.title, m.sub, m.link)
        setImageViewBitmap(R.id.w_chart, charts.heat(pitch, m))
        setContentDescription(R.id.w_chart, "${m.weeks.flatten().count { it.level > 0 }} days with a check-in in ${m.weeks.size} weeks")
        setOnClickPendingIntent(R.id.w_chart, opens(m.link))
    }

    private fun month(m: MonthModel) = rv(R.layout.w_month).apply { month(m); add("task") }

    private fun RemoteViews.month(m: MonthModel) {
        heading(m.month, m.year, "tab=calendar")
        removeAllViews(R.id.w_weeks)
        val dots = (box.h - 84) / m.weeks.size >= 28 // else they would be cut in half
        for (w in m.weeks) {
            val week = rv(R.layout.w_week)
            for (d in w) week.addView(R.id.w_weekrow, if (dots) cell(d) else cell(d.copy(dots = emptyList()), low = true))
            addView(R.id.w_weeks, week)
        }
    }

    private fun planner(m: MonthModel, list: ListModel) = rv(R.layout.w_planner).apply {
        list(list, "tab=calendar")
        month(m)
        heading(list.title, list.sub, "tab=calendar", second = true)
        add("task")
        setViewVisibility(R.id.w_side, if (two) View.VISIBLE else View.GONE)
    }

    private fun week(m: WeekModel, list: ListModel) = rv(R.layout.w_days).apply {
        list(list, "tab=calendar")
        heading(m.title, m.sub, "tab=calendar")
        add("task")
        removeAllViews(R.id.w_strip)
        for (d in m.days) addView(R.id.w_strip, rv(R.layout.w_dayname).apply {
            setTextViewText(R.id.w_small, dayName(d.date))
            setTextColor(R.id.w_small, if (d.today) INK else MUTED)
            addView(R.id.w_weekrow, cell(d))
        })
    }

    private val DOTS3 = intArrayOf(R.id.w_d0, R.id.w_d1, R.id.w_d2)

    private fun cell(d: MonthCell, low: Boolean = false) = rv(if (low || (kind == WidgetKind.PLANNER && two && box.w < 350)) R.layout.w_cell_small else R.layout.w_cell).apply {
        setTextViewText(R.id.w_num, d.day.toString())
        setTextColor(R.id.w_num, if (d.today) DARK else if (d.inMonth) INK else FAINT)
        setInt(R.id.w_num, "setBackgroundResource", if (d.today) R.drawable.w_today else 0)
        DOTS3.forEachIndexed { n, v ->
            val col = d.dots.getOrNull(n)
            setViewVisibility(v, if (col != null) View.VISIBLE else View.GONE)
            if (col != null) { setInt(v, "setColorFilter", parseHexColor(col).toArgb()); setInt(v, "setImageAlpha", if (d.inMonth) 255 else 100) }
        }
        setContentDescription(R.id.w_cell, WidgetData.cellText(d) + if (d.today) ", today" else "")
        setOnClickPendingIntent(R.id.w_cell, opens("tab=calendar&focus=${d.date}"))
    }

    companion object {
        /** Text sizes as the layouts have them, to make them larger or smaller. Sizes of drawn things and of the calendar's numbers stay. */
        private val ROW = listOf(R.id.w_title to 14f, R.id.w_meta to 12f, R.id.w_amount to 14f, R.id.w_time to 12f)
        private val HEAD = listOf(R.id.w_title to 16f, R.id.w_sub to 12f, R.id.w_title2 to 16f, R.id.w_sub2 to 12f, R.id.w_empty to 14f, R.id.w_empty2 to 14f)
        private val SIZES: Map<Int, List<Pair<Int, Float>>> = mapOf(
            R.layout.w_list to HEAD, R.layout.w_board to HEAD, R.layout.w_planner to HEAD, R.layout.w_days to HEAD, R.layout.w_month to HEAD, R.layout.w_overview to HEAD, R.layout.w_heat to HEAD, R.layout.w_spending to HEAD,
            R.layout.w_row to ROW, R.layout.w_row_bar to ROW, R.layout.w_row_event to ROW, R.layout.w_row_event_tall to ROW, R.layout.w_row_head to listOf(R.id.w_title to 12f),
            R.layout.w_message to listOf(R.id.w_title to 14f), R.layout.w_quick to listOf(R.id.w_title to 14f), R.layout.w_shortcut to listOf(R.id.w_small to 12f), R.layout.w_tile to listOf(R.id.w_small to 11f),
            R.layout.w_day to listOf(R.id.w_title to 14f, R.id.w_sub to 12f), R.layout.w_legend to listOf(R.id.w_title to 12f, R.id.w_amount to 12f),
            R.layout.w_focus to listOf(R.id.w_title to 14f, R.id.w_sub to 12f), R.layout.w_focus_bar to listOf(R.id.w_title to 14f, R.id.w_sub to 12f, R.id.w_income to 14f, R.id.w_leftlabel to 12f),
            R.layout.w_money to listOf(R.id.w_title to 16f, R.id.w_big to 24f, R.id.w_income to 14f, R.id.w_left to 14f, R.id.w_leftlabel to 12f, R.id.w_l1 to 12f, R.id.w_l2 to 12f, R.id.w_meta to 12f),
            R.layout.w_networth to listOf(R.id.w_title to 16f, R.id.w_big to 24f, R.id.w_income to 14f, R.id.w_left to 14f, R.id.w_l1 to 12f, R.id.w_l2 to 12f, R.id.w_sub to 12f),
        )
    }
}
