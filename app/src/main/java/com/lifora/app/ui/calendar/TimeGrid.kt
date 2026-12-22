package com.lifora.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.theme.Lc
import kotlin.math.abs
import kotlin.math.roundToInt

/** Day, 3 days and Week (tablet and up): day headers, an all-day row, and hours with overlapping events side by side. */
@Composable
internal fun TimeGrid(
    phone: Boolean, days: List<String>, byDay: Map<String, List<CalEvent>>, refDate: String, nowMin: Int, full: Boolean, onFull: (Boolean) -> Unit,
    onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onCreate: (date: String, startMin: Int) -> Unit, modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val fs = density.fontScale
    // the hour labels ("10 AM", "10:40") grow with the font size, so the gutter does too
    val gut = (if (phone) 48.dp else 52.dp) * fs.coerceAtLeast(1f)
    val week = days.size > 3
    val single = days.size == 1
    BoxWithConstraints(modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Lc.panel)) {
        val colW = (maxWidth - gut) / days.size
        val tight = colW < 140.dp
        val slim = colW < 90.dp
        val narrow = maxWidth / days.size < 70.dp
        val dayEvents = days.flatMap { byDay[it].orEmpty() }
        val (lo, hi) = CalendarRules.hourRange(dayEvents, full)
        val allDay = { d: String -> byDay[d].orEmpty().filter { !CalendarRules.isTimed(it) } }
        val maxAD = days.maxOf { allDay(it).size }
        val adRows = if (tight && week) 1 else minOf(maxAD, if (phone || tight || week) 2 else 3)
        val showNowDay = refDate in days

        Column(Modifier.fillMaxSize()) {
            // day headers
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).drawBehind { drawLine(Color(0x12FFFFFF), Offset(0f, size.height), Offset(size.width, size.height)) }) {
                Box(Modifier.width(gut).fillMaxHeight().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (full) "Fit the day to the screen" else "Show all 24 hours") { onFull(!full) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(40.dp).liquidGlass(), contentAlignment = Alignment.Center) {
                            Text(if (full) "Fit" else "24h", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = Lc.ink, maxLines = 1)
                        }
                    }
                }
                for (d in days) DayHeader(d, d == refDate, single, narrow, onPickDay, Modifier.weight(1f))
            }
            // all-day row
            if (maxAD > 0) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).drawBehind { drawLine(Color(0x12FFFFFF), Offset(0f, size.height), Offset(size.width, size.height)) }) {
                Box(Modifier.width(gut).fillMaxHeight().heightIn(min = 30.dp), contentAlignment = Alignment.Center) {
                    Text("All day", style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp), color = Lc.muted, textAlign = TextAlign.Center)
                }
                for (d in days) {
                    val list = allDay(d)
                    val extra = list.size - adRows
                    val nShow = if (tight && week) 1 else if (extra > 0) adRows - 1 else adRows
                    val nMore = list.size - nShow
                    Column(Modifier.weight(1f).heightIn(min = 30.dp).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (ev in list.take(nShow)) EventChip(ev, onOpen, modifier = Modifier.fillMaxWidth())
                        if (nMore > 0) Text(
                            "+$nMore${if (colW < 80.dp) "" else " more"}", style = TextStyle(fontSize = 12.sp), color = Lc.muted, maxLines = 1,
                            modifier = Modifier.heightIn(min = 24.dp).clickable(onClickLabel = "Open the day") { onPickDay(d) }.semantics { contentDescription = "$nMore more all-day, open the day" }.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            // hours
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val ppm = CalLayout.pixelsPerMinute(maxHeight.value, lo, hi, full)
                val totalH = ((hi - lo) * 60 * ppm).dp
                val scroll = rememberScrollState()
                val minH = minOf(40f, maxOf(12f, 60 * ppm - 2))
                val sparse = 60 * ppm < 26
                val showNow = showNowDay && nowMin >= lo * 60 && nowMin <= hi * 60
                // on open and when the days change: the first event (or now, if earlier) sits near the top
                val starts = dayEvents.filter { CalendarRules.isTimed(it) }.map { it.start!! }
                val first = if (starts.isEmpty()) 8 * 60 else starts.min()
                val at = if (showNowDay) minOf(first, nowMin) else first
                val target = (maxOf(lo * 60, at - 30) - lo * 60) * ppm
                LaunchedEffect(days.joinToString(","), full, (ppm * 1000).roundToInt(), maxHeight) {
                    androidx.compose.runtime.withFrameNanos { }
                    scroll.scrollTo(with(density) { target.dp.roundToPx() })
                }
                val lineColor = Color(0x12FFFFFF)
                val halfColor = Color(0x0FFFFFFF)
                val ph = 60 * ppm
                Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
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
                                val hide = h == lo || (sparse && (h - lo) % 2 == 1) || (showNow && abs(h * 60 - nowMin) * ppm < 20)
                                if (!hide) Text(
                                    CalendarRules.labelHour(h), style = TextStyle(fontSize = 12.sp, lineHeight = 14.sp), color = Lc.muted, maxLines = 1, softWrap = false,
                                    modifier = Modifier.align(Alignment.TopEnd).offset(y = ((h - lo) * 60 * ppm).dp - 8.dp).padding(end = if (phone) 4.dp else 8.dp),
                                )
                            }
                            if (showNow) Text(
                                CalendarRules.labelTime(nowMin).replace(Regex("""\s?[AP]M$""", RegexOption.IGNORE_CASE), ""), style = TextStyle(fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), color = Lc.ink, maxLines = 1, softWrap = false,
                                modifier = Modifier.align(Alignment.TopEnd).offset(y = ((nowMin - lo * 60) * ppm).dp - 8.dp).padding(end = if (phone) 4.dp else 8.dp).background(Lc.panel2).padding(horizontal = 2.dp),
                            )
                        }
                        for (d in days) DayColumn(
                            d, d == refDate, byDay[d].orEmpty(), lo, ppm, minH.dp, colW, tight, week, days.size > 1, fs, showNow && d == refDate, nowMin,
                            { y -> onCreate(d, CalLayout.slotStart(y, lo, ppm)) }, onPickDay, onOpen, Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(d: String, today: Boolean, single: Boolean, narrow: Boolean, onPick: (String) -> Unit, modifier: Modifier) {
    val wk = CalLayout.isWeekend(d)
    Column(
        modifier.fillMaxHeight().heightIn(min = 48.dp).then(if (wk) Modifier.background(Color(0x04FFFFFF)) else Modifier)
            .drawBehind { drawLine(Color(0x12FFFFFF), Offset(0f, 0f), Offset(0f, size.height)) }
            .clickable(role = Role.Button, onClickLabel = "Open day") { onPick(d) }
            .semantics { contentDescription = "Open ${CalLayout.wdName(d)} ${Dates.nice(d)}" }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(if (single) CalLayout.WD_LONG[(CalLayout.dow(d) + 6) % 7] else CalLayout.wdName(d), style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp), color = if (today) Lc.ink else Lc.muted, maxLines = 1)
        Text(
            CalLayout.dayNum(d).toString(), style = TextStyle(fontSize = if (narrow) 16.sp else 19.sp, lineHeight = 24.sp, fontWeight = if (today) FontWeight.SemiBold else FontWeight.Medium),
            color = if (today) Lc.onAccent else Lc.ink, maxLines = 1,
            modifier = if (today) Modifier.clip(RoundedCornerShape(8.dp)).background(Lc.accent).padding(horizontal = 7.dp) else Modifier,
        )
    }
}

@Composable
private fun DayColumn(
    d: String, today: Boolean, events: List<CalEvent>, lo: Int, ppm: Float, minH: Dp, colW: Dp, tight: Boolean, week: Boolean, multi: Boolean, fontScale: Float,
    showNow: Boolean, nowMin: Int, onTapSlot: (yDp: Float) -> Unit, onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, modifier: Modifier,
) {
    val density = LocalDensity.current
    val cap = CalLayout.cap(colW.value)
    val shown = CalLayout.placeDay(events, cap, kotlin.math.ceil(minH.value / ppm).toInt())
    val wk = CalLayout.isWeekend(d)
    val tint = if (today) Color(0x0AF2F2F3) else if (wk) Color(0x04FFFFFF) else Color.Transparent
    BoxWithConstraints(
        modifier.background(tint).drawBehind { drawLine(Color(0x12FFFFFF), Offset(0f, 0f), Offset(0f, size.height)) }
            .pointerInput(ppm) { detectTapGestures { off -> onTapSlot(with(density) { off.y.toDp().value }) } }
            .semantics { contentDescription = "Add an event on ${Dates.nice(d)}" },
    ) {
        val lw = maxWidth - 4.dp
        val nowY = ((nowMin - lo * 60) * ppm).dp
        if (showNow) Box(Modifier.offset(y = nowY).fillMaxWidth().height(2.dp).background(Lc.ink)) // behind the blocks
        for (s in shown) {
            val ev = s.ev
            val bt = CalLayout.blockText(ev, ppm, minH.value, colW.value, s.cols, tight, fontScale)
            Box(
                Modifier.offset(x = 2.dp + lw * s.col / s.cols, y = ((ev.start!! - lo * 60) * ppm).dp)
                    .width(lw / s.cols - 2.dp).height(bt.h.dp),
            ) {
                EventBlock(ev, bt, s.extra, week, tight, onClick = { if (s.extra > 0 && multi) onPickDay(d) else onOpen(ev) })
            }
        }
        if (showNow) Box(Modifier.offset(x = (-4).dp, y = nowY - 4.dp).size(10.dp).clip(CircleShape).background(Lc.ink))
    }
}

/** One timed block on a tint of its colour: title, time, and "+n" when more events share its time. */
@Composable
private fun EventBlock(ev: CalEvent, bt: CalLayout.BlockText, extra: Int, week: Boolean, tight: Boolean, onClick: () -> Unit) {
    val c = hex(ev.color)
    val shape = RoundedCornerShape(8.dp)
    val timeText = if (bt.rangeTime) "${CalendarRules.labelTime(ev.start!!)} – ${CalendarRules.labelTime(ev.end!!)}" else CalendarRules.labelTime(ev.start!!)
    val label = "${ev.title}, ${CalendarRules.labelTime(ev.start!!)}${if (extra > 0) ", and $extra more at this time" else ""}"
    Box(
        Modifier.fillMaxSize().clip(shape).background(androidx.compose.ui.graphics.lerp(Lc.panel2, c, .16f)).alpha(if (ev.done) .5f else 1f)
            .clickable(role = Role.Button, onClickLabel = "Open") { onClick() }.semantics { contentDescription = label },
    ) {
        val titleStyle = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, textDecoration = if (ev.done) TextDecoration.LineThrough else null)
        val timeStyle = TextStyle(fontSize = 12.sp, lineHeight = 15.sp)
        val endPad = if (extra > 0) 26.dp else 6.dp
        if (bt.short) {
            Row(Modifier.fillMaxSize().padding(start = 8.dp, end = endPad), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                    if (ev.status == "overdue" && !ev.done) OverdueDot()
                    if (ev.recurring && !week) { RepeatMark(11); Box(Modifier.width(4.dp)) }
                    Text(ev.title, style = titleStyle, color = Lc.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(CalendarRules.labelTime(ev.start!!), style = timeStyle, color = Lc.muted, maxLines = 1, softWrap = false)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = 8.dp, end = endPad, top = 3.dp, bottom = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    if (ev.status == "overdue" && !ev.done) Box(Modifier.padding(top = 5.dp)) { OverdueDot() }
                    if (ev.recurring && !week) Box(Modifier.padding(top = 3.dp, end = 4.dp)) { RepeatMark(11) }
                    Text(ev.title, style = titleStyle, color = Lc.ink, maxLines = bt.lines, overflow = TextOverflow.Ellipsis)
                }
                if (bt.showTime) Text(timeText, style = timeStyle, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (extra > 0) Text(
            "+$extra", style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), color = Lc.ink,
            modifier = Modifier.align(if (bt.short) Alignment.CenterEnd else Alignment.TopEnd).padding(horizontal = 3.dp, vertical = 3.dp).clip(CircleShape).background(Color(0x40000000)).padding(horizontal = 5.dp),
        )
    }
}
