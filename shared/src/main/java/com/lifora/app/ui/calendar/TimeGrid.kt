package com.lifora.app.ui.calendar

import com.lifora.app.ui.theme.cardFace
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.theme.Inter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import kotlin.math.abs

/**
 * Day, 3 days and Week (tablet and up): day headers, an all-day row, and hours with overlapping events side by side. The hours at the left stand still
 * while the days move past them; the hour at the top stays the same from day to day. [seek] grows when Today is pressed.
 */
@Composable
internal fun TimeGrid(
    phone: Boolean, slide: Slide, pages: List<CalPage>, seek: Int, refDate: String, nowMin: Int, full: Boolean,
    onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onCreate: (date: String, startMin: Int, minutes: Int) -> Unit, onMany: (List<CalEvent>) -> Unit, modifier: Modifier = Modifier,
) {
    // the page of the cursor; the others are only there while something moves
    val page = pages[0]
    val days = page.days
    val edge = Lc.line
    val density = LocalDensity.current
    val fs = density.fontScale
    // the hour labels ("10 AM", "10:40") grow with the font size, so the gutter does too
    val gut = (if (phone) 54.dp else 58.dp) * fs.coerceAtLeast(1f)
    val week = days.size > 3
    val single = days.size == 1
    BoxWithConstraints(modifier.fillMaxSize().clip(Corners.Box).cardFace(Lc, Corners.Box, Lc.panel)) {
        val colW = (maxWidth - gut) / days.size
        val tight = colW < 140.dp
        val slim = colW < 90.dp
        val narrow = maxWidth / days.size < 70.dp
        val (lo, hi) = CalendarRules.hourRange(pages.flatMap { p -> p.days.flatMap { p.byDay[it].orEmpty() } }, full)
        val roomy = maxHeight >= 420.dp
        fun CalPage.allDay(d: String) = byDay[d].orEmpty().filter { !CalendarRules.isTimed(it) }
        val showNowDay = refDate in days

        Column(Modifier.fillMaxSize()) {
            // day headers
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).drawBehind { drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height)) }) {
                Box(Modifier.width(gut))
                SlideColumns(slide, pages, Modifier.weight(1f).fillMaxHeight()) { p -> Row(Modifier.fillMaxWidth()) { for (d in p.days) DayHeader(d, d == refDate, single, narrow, onPickDay, Modifier.weight(1f)) } }
            }
            // all-day row
            SlideRow(
                slide, pages, gut, has = { p -> p.days.any { p.allDay(it).isNotEmpty() } },
                Modifier.fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight * .45f).drawBehind { if (size.height > 1f) drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height)) }.verticalScroll(rememberScrollState()),
                label = {
                    Box(Modifier.fillMaxSize().padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                        Text("All day", style = TextStyle(fontFamily = Inter, fontSize = 11.sp, lineHeight = 13.sp), color = Lc.muted, maxLines = 1, softWrap = false)
                    }
                },
            ) { p ->
                val maxAD = p.days.maxOf { p.allDay(it).size }
                // "+2 more" opens the whole row in place, "Show less" folds it again
                var allOpen by remember { mutableStateOf(false) }
                val adRows = if (allOpen) maxAD else if (tight && week) 1 else minOf(maxAD, if (!roomy || !single && phone || tight || week) 2 else 3)
                Row(Modifier.fillMaxWidth()) {
                    for (d in p.days) {
                        val list = p.allDay(d)
                        val extra = list.size - adRows
                        val nShow = if (allOpen || list.size <= 2) list.size else if (tight && week) 1 else if (extra > 0) adRows - 1 else adRows
                        val nMore = list.size - nShow
                        Column(Modifier.weight(1f).heightIn(min = 30.dp).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (ev in list.take(nShow)) EventChip(ev, onOpen, modifier = Modifier.fillMaxWidth(), lines = if (tight && !week) 2 else 1)
                            val folds = allOpen && list.size > 2
                            if (nMore > 0 || folds) Text(
                                if (folds) (if (colW < 80.dp) "Less" else "Show less") else "+$nMore${if (colW < 80.dp) "" else " more"}", style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = Lc.muted, maxLines = 1,
                                modifier = Modifier.fillMaxWidth().heightIn(min = if (!IS_COMPUTER) 32.dp else 24.dp).clip(Corners.Event).clickable(role = Role.Button) { allOpen = !allOpen }
                                    .semantics { contentDescription = if (folds) "Show fewer all-day items" else "Show $nMore more all-day" }.wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 6.dp),
                            )
                        }
                    }
                }
            }
            if (single) SlideRow(slide, pages, gut, has = { p -> p.byDay[p.days[0]].isNullOrEmpty() }, Modifier.fillMaxWidth(), label = {}) {
                Text(if (!IS_COMPUTER) "Tap a time to plan something, or hold and drag" else "Click a time to plan something, or drag over the hours", style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 18.sp), color = Lc.muted, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
            }
            // hours
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val ppm = CalLayout.pixelsPerMinute(maxHeight.value, lo, hi, full)
                val totalH = ((hi - lo) * 60 * ppm).dp
                val scroll = rememberScrollState()
                val minH = minOf(40f, maxOf(12f, 60 * ppm - 2))
                val sparse = 60 * ppm < 26
                val showNow = showNowDay && nowMin >= lo * 60 && nowMin <= hi * 60
                // on open: the first event (or now, if earlier) sits near the top
                val top = { p: CalPage ->
                    val first = p.days.flatMap { p.byDay[it].orEmpty() }.filter { CalendarRules.isTimed(it) }.minOfOrNull { it.start!! } ?: (8 * 60)
                    val at = if (refDate in p.days) minOf(first, nowMin) else first
                    with(density) { ((maxOf(lo * 60, at - 30) - lo * 60) * ppm).dp.roundToPx() }
                }
                LaunchedEffect(days.size, full) {
                    androidx.compose.runtime.withFrameNanos { }
                    scroll.scrollTo(top(page))
                }
                OnSeek(seek) { scroll.animateScrollTo(top(pages.firstOrNull { refDate in it.days } ?: page), SEEK) }
                // the same hour stays at the top when an early event of another day makes the hours start sooner, or the window changes its height
                val pxPerMin = with(density) { ppm.dp.toPx() }
                val drawn = remember { floatArrayOf(lo * 60f, pxPerMin) }
                SideEffect {
                    if (drawn[0] != lo * 60f || drawn[1] != pxPerMin) {
                        val minute = drawn[0] + scroll.value / drawn[1]
                        drawn[0] = lo * 60f; drawn[1] = pxPerMin
                        scroll.dispatchRawDelta((minute - lo * 60) * pxPerMin - scroll.value)
                    }
                }
                val planner = rememberPlanner(scroll, days)
                planner.from = lo * 60; planner.to = hi * 60
                with(density) { planner.pxPerMin = pxPerMin; planner.viewport = maxHeight.toPx(); planner.edgeZone = 48.dp.toPx() }
                val plan = planner.plan
                val picked = plan != null && !planner.dragging
                val leave = { planner.clear() }
                val go = { planner.plan?.let { planner.clear(); onCreate(it.date, it.start, it.length) }; Unit }
                BackHandler(enabled = picked, onBack = leave)
                LaunchedEffect(planner.edge) { planner.rollAlong(with(density) { 420.dp.toPx() }) }
                LaunchedEffect(picked) { if (picked) { androidx.compose.runtime.withFrameNanos { }; with(density) { planner.show(PLAN_BAR.toPx(), 12.dp.toPx()) } } }
                val lineColor = Lc.line
                val halfColor = Lc.line.copy(alpha = Lc.line.alpha * .83f)
                val ph = 60 * ppm
                ScrollBar(scroll)
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    Row(
                        Modifier.fillMaxWidth().height(totalH).drawBehind {
                            val hpx = ph.dp.toPx()
                            val gutPx = gut.toPx()
                            var i = 0
                            while (i * hpx < size.height) {
                                drawLine(lineColor, Offset(gutPx, i * hpx), Offset(size.width, i * hpx))
                                drawLine(halfColor, Offset(gutPx, i * hpx + hpx / 2), Offset(size.width, i * hpx + hpx / 2))
                                i++
                            }
                        },
                    ) {
                        // hour labels
                        Box(Modifier.width(gut).fillMaxHeight()) {
                            for (h in lo until hi) {
                                val hide = h == lo || (sparse && (h - lo) % 2 == 1) || (showNow && abs(h * 60 - nowMin) * ppm < 20) || (plan != null && minOf(abs(h * 60 - plan.start), abs(h * 60 - plan.end)) * ppm < 16)
                                if (!hide) Text(
                                    CalendarRules.labelHour(h), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 14.sp), color = Lc.muted, maxLines = 1, softWrap = false,
                                    modifier = Modifier.align(Alignment.TopEnd).offset(y = ((h - lo) * 60 * ppm).dp - 8.dp).padding(end = 8.dp),
                                )
                            }
                            // the two ends of the time being picked, never covered by the finger
                            if (plan != null) for (m in listOf(plan.start, plan.end)) if (m == plan.start || plan.length * ppm >= 14) Text(
                                CalendarRules.labelTime(m).replace(Regex("""(:\d+)\s?[AP]M$"""), "$1"), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), color = Lc.ink, maxLines = 1, softWrap = false,
                                modifier = Modifier.align(Alignment.TopEnd).offset(y = ((m - lo * 60) * ppm).dp - 8.dp).padding(end = 8.dp),
                            )
                            if (showNow && (plan == null || minOf(abs(nowMin - plan.start), abs(nowMin - plan.end)) * ppm >= 16)) Text(
                                CalendarRules.labelTime(nowMin).replace(Regex("""\s?[AP]M$""", RegexOption.IGNORE_CASE), ""), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), color = Lc.onAccent, maxLines = 1, softWrap = false,
                                modifier = Modifier.align(Alignment.TopEnd).offset(y = ((nowMin - lo * 60) * ppm).dp - 8.dp).padding(end = 3.dp).clip(CircleShape).background(Lc.accent).padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        SlideColumns(slide, pages, Modifier.weight(1f).fillMaxHeight()) { p ->
                            Row(Modifier.fillMaxSize()) {
                                for (d in p.days) DayColumn(
                                    d, d == refDate, p.byDay[d].orEmpty(), lo, ppm, minH.dp, colW, tight, week, p.days.size > 1, fs, d == refDate && nowMin >= lo * 60 && nowMin <= hi * 60, nowMin,
                                    { y -> onCreate(d, CalLayout.slotStart(y, lo, ppm), 60) }, onPickDay, onOpen, onMany, planner, go, Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                    // room to bring the last hours above the bar
                    if (picked) Spacer(Modifier.height(PLAN_BAR))
                }
                if (plan != null && picked) PlanBar(plan, leave, go, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun DayHeader(d: String, today: Boolean, single: Boolean, narrow: Boolean, onPick: (String) -> Unit, modifier: Modifier) {
    val edge = Lc.line
    val wk = CalLayout.isWeekend(d)
    Column(
        modifier.fillMaxHeight().heightIn(min = 48.dp).then(if (wk) Modifier.background(Lc.wash(.016f)) else Modifier)
            .drawBehind { drawLine(edge, Offset(0f, 0f), Offset(0f, size.height)) }
            .clickable(role = Role.Button, onClickLabel = "Open day") { onPick(d) }
            .semantics { contentDescription = "Open ${CalLayout.wdName(d)} ${Dates.nice(d)}" }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(if (single) CalLayout.WD_LONG[(CalLayout.dow(d) + 6) % 7] else CalLayout.wdName(d), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp), color = if (today) Lc.ink else Lc.muted, maxLines = 1)
        Text(
            CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = if (narrow) 16.sp else 19.sp, lineHeight = 24.sp, fontWeight = if (today) FontWeight.SemiBold else FontWeight.Medium),
            color = if (today) Lc.onAccent else Lc.ink, maxLines = 1,
            modifier = if (today) Modifier.clip(Corners.Pill).background(Lc.accent).padding(horizontal = 7.dp) else Modifier,
        )
    }
}

@Composable
private fun DayColumn(
    d: String, today: Boolean, events: List<CalEvent>, lo: Int, ppm: Float, minH: Dp, colW: Dp, tight: Boolean, week: Boolean, multi: Boolean, fontScale: Float,
    showNow: Boolean, nowMin: Int, onTapSlot: (yDp: Float) -> Unit, onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onMany: (List<CalEvent>) -> Unit, planner: Planner, onAdd: () -> Unit, modifier: Modifier,
) {
    val edge = Lc.line
    val density = LocalDensity.current
    // the gesture below outlives a step to other days, so it must ask for the latest one
    val tapSlot by rememberUpdatedState(onTapSlot)
    val add by rememberUpdatedState(onAdd)
    val touch = LocalHapticFeedback.current
    val cap = CalLayout.cap(colW.value)
    val shown = CalLayout.placeDay(events, cap, kotlin.math.ceil(minH.value / ppm).toInt())
    val wk = CalLayout.isWeekend(d)
    val tint = if (today) Lc.wash(.038f) else if (wk) Lc.wash(.016f) else Color.Transparent
    BoxWithConstraints(
        modifier.background(tint).drawBehind { drawLine(edge, Offset(0f, 0f), Offset(0f, size.height)) }
            .pointerInput(d, planner) {
                planGestures(d, planner, { y -> tapSlot(with(density) { y.toDp().value }) }, { add() }) { began -> touch.performHapticFeedback(if (began) HapticFeedbackType.LongPress else HapticFeedbackType.SegmentFrequentTick) }
            }
            .semantics { contentDescription = "Add an event on ${Dates.nice(d)}" },
    ) {
        val lw = maxWidth - 4.dp
        val nowY = ((nowMin - lo * 60) * ppm).dp
        var nowW = maxWidth
        for (s in shown) {
            val ev = s.ev
            val bt = CalLayout.blockText(ev, ppm, minH.value, colW.value, s.cols, tight, fontScale)
            // the "now" line runs over the blocks but stops short of one whose text it would strike through
            val below = nowY - ((ev.start!! - lo * 60) * ppm).dp
            if (below >= 0.dp && below < minOf(bt.h, maxOf(34f, bt.lines * 15f + 6f) * fontScale).dp) nowW = minOf(nowW, 2.dp + lw * s.col / s.cols)
            Box(
                Modifier.offset(x = 2.dp + lw * s.col / s.cols, y = ((ev.start!! - lo * 60) * ppm).dp)
                    .width(lw / s.cols - 2.dp).height(bt.h.dp),
            ) {
                EventBlock(ev, bt, s.extra, week, tight, tight && colW / s.cols < 110.dp, onClick = { if (s.extra == 0) onOpen(ev) else if (multi) onPickDay(d) else onMany(events.filter { it in s.more || CalendarRules.isTimed(it) && it.start!! < ev.end!! && ev.start < it.end!! }) })
            }
        }
        if (showNow) Box(Modifier.offset(x = (-3).dp, y = nowY - .5.dp).width(maxOf(nowW, 6.dp)).height(1.5.dp).background(Lc.accent))
        planner.plan?.takeIf { it.date == d }?.let { PlanBlock(it, planner, ppm, colW < 170.dp) }
    }
}

/** One timed block on a tint of its colour: title, time, and "+n" when more events share its time. */
@Composable
private fun EventBlock(ev: CalEvent, bt: CalLayout.BlockText, extra: Int, week: Boolean, tight: Boolean, narrow: Boolean, onClick: () -> Unit) {
    val c = hex(ev.color)
    val shape = Corners.Event
    val timeText = if (bt.rangeTime) "${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}" else CalendarRules.labelTime(ev.start!!)
    val label = "${ev.title}, ${CalendarRules.labelTime(ev.start!!)}${if (extra > 0) ", and $extra more at this time" else ""}"
    Box(
        Modifier.fillMaxSize().clip(shape).background(androidx.compose.ui.graphics.lerp(Lc.panel2, c, .16f)).alpha(if (ev.done) .5f else 1f)
            .clickable(role = Role.Button, onClickLabel = "Open") { onClick() }.semantics { contentDescription = label },
    ) {
        val titleStyle = TextStyle(fontFamily = Inter, fontSize = if (tight) 12.sp else 13.sp, lineHeight = if (tight) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold, textDecoration = if (ev.done) TextDecoration.LineThrough else null)
        val timeStyle = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp)
        val endPad = if (extra > 0) 26.dp else 6.dp
        if (bt.short) {
            Row(Modifier.fillMaxSize().padding(start = if (narrow) 6.dp else 8.dp, end = if (narrow && extra == 0) 3.dp else endPad), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                    if (ev.status == "overdue" && !ev.done) OverdueDot()
                    if (ev.recurring && !week && !narrow) { RepeatMark(11); Box(Modifier.width(4.dp)) }
                    Text(ev.title, style = titleStyle, color = if (ev.done) Lc.muted else Lc.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!narrow) Text(CalendarRules.labelTime(ev.start!!), style = timeStyle, color = Lc.quiet, maxLines = 1, softWrap = false)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = if (narrow) 6.dp else 8.dp, end = if (narrow && extra == 0) 3.dp else endPad, top = if (narrow && bt.h < 44f) 1.dp else 3.dp, bottom = if (narrow) 0.dp else 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    if (ev.status == "overdue" && !ev.done) Box(Modifier.padding(top = 5.dp)) { OverdueDot() }
                    if (ev.recurring && !week && !narrow) Box(Modifier.padding(top = 3.dp, end = 4.dp)) { RepeatMark(11) }
                    Text(ev.title, style = titleStyle, color = if (ev.done) Lc.muted else Lc.ink, maxLines = bt.lines, overflow = TextOverflow.Ellipsis)
                }
                if (bt.showTime) Text(timeText, style = timeStyle, color = Lc.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (extra > 0) Text(
            "+$extra", style = TextStyle(fontFamily = Inter, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), color = Lc.ink,
            modifier = Modifier.align(if (bt.short) Alignment.CenterEnd else Alignment.TopEnd).padding(horizontal = 3.dp, vertical = 3.dp).clip(CircleShape).background(if (Lc.light) Lc.wash(.1f) else Color(0x40000000)).padding(horizontal = 5.dp),
        )
    }
}
