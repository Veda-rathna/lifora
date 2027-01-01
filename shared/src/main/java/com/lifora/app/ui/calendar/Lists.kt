package com.lifora.app.ui.calendar

import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import com.lifora.app.ui.components.goTo
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.components.FixedWords
import com.lifora.app.ui.theme.cardFace
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Inter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** "Overdue", "Due today", "Due soon", "On track" in the colours the web pills use. Nothing for status "none". */
@Composable
internal fun StatusPill(status: String, modifier: Modifier = Modifier) {
    when (status) {
        "overdue" -> Pill("Overdue", modifier, Lc.bad, Lc.badBg)
        "due" -> Pill("Due today", modifier, Lc.warn, Lc.warnBg)
        "soon" -> Pill("Due soon", modifier, Lc.warn, Lc.warnBg)
        "ok" -> Pill("On track", modifier, Lc.ok, Lc.okBg)
    }
}

/** Up to three small dots ([max]): grey, red when overdue. */
@Composable
internal fun Dots(list: List<CalEvent>, size: Int = 5, max: Int = 3) {
    Row(Modifier.heightIn(min = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        for (ev in list.sortedByDescending { it.status == "overdue" && !it.done }.take(max)) {
            val c = if (ev.status == "overdue" && !ev.done) Lc.bad else Lc.ink.copy(alpha = .4f)
            Box(Modifier.size(size.dp).clip(CircleShape).background(c).alpha(if (ev.done) .4f else 1f))
        }
    }
}

/** One row of the day list / List view (shaped like ListRow): category dot, title with the repeat mark, one line of time and detail. */
@Composable
internal fun AgendaRow(ev: CalEvent, onOpen: (CalEvent) -> Unit, modifier: Modifier = Modifier) {
    val timed = CalendarRules.isTimed(ev)
    val late = ev.status == "overdue" && !ev.done
    val time = if (timed) CalendarRules.labelTime(ev.start!!) else "All day"
    val second = ev.detail ?: if (timed && ev.end!! > ev.start!!) CalLayout.lengthLabel(ev.end - ev.start) else null
    val meta = if (late) "Overdue · $time" else listOfNotNull(time, second).joinToString(" · ")
    Row(
        modifier.fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box)
            .clickable(role = Role.Button, onClickLabel = "Open ${ev.title}") { onOpen(ev) }.heightIn(min = 60.dp).padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(hex(ev.color).copy(alpha = if (ev.done) .5f else 1f)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ev.title, style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (ev.done) TextDecoration.LineThrough else null), color = if (ev.done) Lc.muted else Lc.ink, maxLines = if (tight()) 6 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ev.recurring) { Spacer(Modifier.width(6.dp)); RepeatMark(12) }
            }
            Text(meta, style = MaterialTheme.typography.bodySmall, color = if (late) Lc.bad else Lc.muted, maxLines = if (tight()) 3 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The chosen day's heading under a month or week strip: the date itself opens Day view. */
@Composable
internal fun DayHead(date: String, onPickDay: (String) -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(Corners.Box).clickable(role = Role.Button) { onPickDay(date) }
            .semantics { contentDescription = "${Dates.nice(date, true)}, open Day view" }.padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardTitle(Dates.nice(date, true))
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Lc.muted)
    }
}

@Composable
internal fun EmptyDay(date: String, onNew: (String) -> Unit, body: String = "This day is free.") =
    EmptyState("Nothing planned", body, actionLabel = "Plan something", onAction = { onNew(date) }, icon = Icons.Outlined.EventAvailable)

/** The list of events for one day (used under Month and Phone week). */
@Composable
internal fun DayList(date: String, list: List<CalEvent>, onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onNew: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        DayHead(date, onPickDay)
        if (list.isEmpty()) EmptyDay(date, onNew) else for (ev in list) AgendaRow(ev, onOpen)
    }
}

/** One day's list fades into the next. */
@Composable
private fun DayFade(day: String, content: @Composable (String) -> Unit) =
    AnimatedContent(day, Modifier.fillMaxWidth(), transitionSpec = { (fadeIn(tween(DAY_FADE)) togetherWith fadeOut(tween(DAY_FADE))).using(SizeTransform(clip = false) { _, _ -> snap() }) }, label = "day") { content(it) }
private const val DAY_FADE = 220

/** How a page moves up or down to today. */
internal val SEEK: AnimationSpec<Float> get() = move(spring(Spring.DampingRatioNoBouncy, 90f))

/** Runs [go] each time Today is pressed, not when the page opens. */
@Composable
internal fun OnSeek(seek: Int, go: suspend () -> Unit) {
    val first = remember { intArrayOf(seek) }
    LaunchedEffect(seek) { if (seek != first[0]) { first[0] = seek; go() } }
}

/** Tells whether what stands from [top] to [bottom] of a scrolling page can be seen; null when it is not there. */
@Composable
private fun TellSeen(scroll: ScrollState, top: Int?, bottom: Int?, onSeen: (Boolean) -> Unit) {
    val tell by rememberUpdatedState(onSeen)
    LaunchedEffect(scroll, top, bottom) {
        if (top == null || bottom == null) tell(true)
        else snapshotFlow { scroll.viewportSize == 0 || minOf(bottom, scroll.value + scroll.viewportSize) - maxOf(top, scroll.value) > minOf(bottom - top, scroll.viewportSize) / 3 }.collect { tell(it) }
    }
}

/* =====================================================================
   Month
   ===================================================================== */

@Composable
private fun monthCompact(phone: Boolean) = phone || screen().screenWidthDp < 1200

/** Tablets: the day list sits below the grid only on tall screens, otherwise tapping a day opens Day view. */
@Composable
internal fun monthHasList(phone: Boolean) = monthCompact(phone) && (phone || screen().screenWidthDp >= 1100 || screen().screenHeightDp >= 900)

@Composable
internal fun MonthView(
    days: List<String>, cursor: String, refDate: String, byDay: Map<String, List<CalEvent>>, phone: Boolean, selDay: String, setSelDay: (String) -> Unit,
    onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onNew: (String) -> Unit, seek: Int = 0, onFold: (() -> Unit)? = null, modifier: Modifier = Modifier,
) {
    val cfg = screen()
    val month = cursor.take(7)
    val compact = monthCompact(phone)
    val showList = monthHasList(phone)
    val short = cfg.screenHeightDp < 500
    val rowH = if (short) 40.dp else if (phone) 44.dp else 56.dp
    val scroll = rememberScrollState()
    OnSeek(seek) { scroll.animateScrollTo(0, SEEK) }
    Column(modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FixedWords { Column(Modifier.fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box).padding(Space.xs)) {
            Row(Modifier.fillMaxWidth().height(28.dp)) {
                for (w in CalLayout.WD_SHORT) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(if (phone) w.take(1) else w, style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp), color = Lc.muted, maxLines = 1)
                }
            }
            for (r in 0 until 6) if (!compact || days[r * 7].take(7) == month || days[r * 7 + 6].take(7) == month) Row(Modifier.fillMaxWidth()) {
                for (d in days.subList(r * 7, r * 7 + 7)) {
                    val list = byDay[d].orEmpty()
                    if (compact) CompactCell(d, list, month, refDate, d == selDay, phone, rowH, showList, { if (!showList || d == selDay) onPickDay(d) else setSelDay(d) }, Modifier.weight(1f))
                    else WideCell(d, list, month, refDate, rowH * 2, onPickDay, onOpen, Modifier.weight(1f))
                }
            }
            if (onFold != null) FoldLine(false, onFold)
        } }
        if (showList) DayFade(selDay) { d -> DayList(d, byDay[d].orEmpty(), onPickDay, onOpen, onNew, Modifier.padding(bottom = 16.dp)) }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CompactCell(d: String, list: List<CalEvent>, month: String, refDate: String, sel: Boolean, phone: Boolean, h: androidx.compose.ui.unit.Dp, showList: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val out = d.take(7) != month
    val today = d == refDate
    val back by animateColorAsState(if (sel) Lc.panel2 else Lc.panel2.copy(alpha = 0f), tween(DAY_FADE))
    val desc = "${Dates.nice(d, true)}, ${if (list.isEmpty()) "nothing planned" else "${list.size} ${if (list.size == 1) "event" else "events"}"}"
    Column(
        modifier.height(h).padding(1.dp).clip(Corners.Box).background(back)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc; selected = sel },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(
            CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal), maxLines = 1,
            color = if (today) Lc.onAccent else if (out) Lc.faint else Lc.ink,
            modifier = (if (today) Modifier.clip(CircleShape).background(Lc.accent) else Modifier).widthIn(min = 26.dp).padding(horizontal = 4.dp, vertical = 2.dp), textAlign = TextAlign.Center,
        )
        Box(Modifier.height(8.dp), contentAlignment = Alignment.Center) { Dots(list, size = if (out) 4 else 5, max = 1) }
    }
}

/** Large screens (1200dp and up): chips inside the day cell, "+n more" opens the day. */
@Composable
private fun WideCell(d: String, list: List<CalEvent>, month: String, refDate: String, h: androidx.compose.ui.unit.Dp, onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, modifier: Modifier) {
    val out = d.take(7) != month
    val today = d == refDate
    val cap = 3
    val show = if (list.size <= cap) list.size else cap - 1
    Column(modifier.height(h).padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal), maxLines = 1,
            color = if (today) Lc.onAccent else if (out) Lc.faint else Lc.ink,
            modifier = (if (today) Modifier.clip(CircleShape).background(Lc.accent) else Modifier).clip(CircleShape).clickable(role = Role.Button) { onPickDay(d) }
                .semantics { contentDescription = "Open ${Dates.nice(d, true)}" }.widthIn(min = 26.dp).padding(horizontal = 6.dp, vertical = 3.dp),
        )
        for (ev in CalLayout.orderedMonth(list).take(show)) EventChip(ev, onOpen, compact = true, modifier = Modifier.fillMaxWidth())
        if (list.size > show) Text("+${list.size - show} more", style = TextStyle(fontFamily = Inter, fontSize = 13.sp), color = Lc.muted, maxLines = 1, modifier = Modifier.clickable(role = Role.Button) { onPickDay(d) }.padding(start = 18.dp))
    }
}

/** The edge under a phone's month: folds it to the week of the picked day, and opens it again. */
@Composable
private fun FoldLine(folded: Boolean, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(Corners.Box).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = if (folded) "Show the whole month" else "Show one week" },
    contentAlignment = Alignment.Center,
) { Icon(if (folded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp, null, Modifier.size(22.dp), tint = Lc.muted) }

/* =====================================================================
   Week on phones: a 7-day strip on top, the chosen day's list below
   ===================================================================== */

@Composable
internal fun PhoneWeek(
    days: List<String>, byDay: Map<String, List<CalEvent>>, refDate: String, selDay: String, setSelDay: (String) -> Unit,
    onPickDay: (String) -> Unit, onOpen: (CalEvent) -> Unit, onNew: (String) -> Unit, seek: Int = 0, onUnfold: (() -> Unit)? = null, modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    OnSeek(seek) { scroll.animateScrollTo(0, SEEK) }
    val sel = if (selDay in days) selDay else if (refDate in days) refDate else days[0]
    Column(modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FixedWords { Column(Modifier.fillMaxWidth().clip(Corners.Box).cardFace(Lc, Corners.Box).padding(Space.xs)) { Row(Modifier.fillMaxWidth()) {
            for (d in days) {
                val n = byDay[d].orEmpty()
                val today = d == refDate
                val isSel = d == sel
                val back by animateColorAsState(if (isSel) Lc.panel2 else Lc.panel2.copy(alpha = 0f), tween(DAY_FADE))
                Column(
                    Modifier.weight(1f).heightIn(min = 60.dp).padding(1.dp).clip(Corners.Box).background(back)
                        .clickable(role = Role.Button) { if (isSel) onPickDay(d) else setSelDay(d) }
                        .semantics { selected = isSel; contentDescription = "${CalLayout.wdName(d)} ${Dates.nice(d, true)}, ${if (n.isEmpty()) "nothing planned" else "${n.size} ${if (n.size == 1) "event" else "events"}"}" }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Text(CalLayout.wdName(d), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp), color = if (today) Lc.ink else Lc.muted, maxLines = 1)
                    Box(Modifier.size(28.dp).clip(CircleShape).background(if (today) Lc.accent else Color.Transparent), contentAlignment = Alignment.Center) {
                        Text(CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Medium), color = if (today) Lc.onAccent else Lc.ink, maxLines = 1)
                    }
                    Box(Modifier.height(6.dp), contentAlignment = Alignment.Center) { Dots(n) }
                }
            }
        }
            if (onUnfold != null) FoldLine(true, onUnfold)
        } }
        DayFade(sel) { d -> DayList(d, byDay[d].orEmpty(), onPickDay, onOpen, onNew, Modifier.padding(bottom = 16.dp)) }
    }
}

/* =====================================================================
   Year
   ===================================================================== */

@Composable
internal fun YearView(year: String, refDate: String, counts: Map<String, Int>, onPickDay: (String) -> Unit, seek: Int = 0, onSeen: (Boolean) -> Unit = {}, modifier: Modifier = Modifier) {
    val cfg = screen()
    // phones: one full-width month per row
    val cols = if (cfg.screenWidthDp >= 1000) 4 else if (cfg.screenWidthDp >= 600) 3 else 1
    val perMonth = IntArray(12).also { t -> for ((d, n) in counts) t[d.substring(5, 7).toInt() - 1] += n }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val curIndex = if (refDate.take(4) == year) refDate.substring(5, 7).toInt() - 1 else -1
    // bring the current month into view on open: scroll to the top of its row once the rows are laid out
    // (row heights change with screen width and font size, so they are measured, not guessed)
    var curTop by remember(year, cols) { mutableStateOf<Int?>(null) }
    var curEnd by remember(year, cols) { mutableStateOf<Int?>(null) }
    OnSeek(seek) { curTop?.let { scroll.animateScrollTo(it, SEEK) } }
    TellSeen(scroll, curTop, curEnd, onSeen)
    LaunchedEffect(year, curTop) {
        if (curIndex < 0) scroll.scrollTo(0) else curTop?.let { scroll.scrollTo(it) }
    }
    val gap = if (cfg.screenWidthDp >= 600) 12.dp else 10.dp
    BoxWithConstraints(modifier.fillMaxSize()) {
        // wide screens show whole months only: the rows share the height, so no month is cut at the top or the bottom
        val least = (yearCell(cfg.screenWidthDp) + 10.dp) * 6 + 72.dp * density.fontScale.coerceAtLeast(1f)
        val n = ((maxHeight + gap) / (least + gap)).toInt().coerceIn(1, 12 / cols)
        val rowH = if (cols == 1) least + 12.dp else maxOf(least, (maxHeight - gap * (n - 1)) / n)
        Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (rowStart in 0 until 12 step cols) Row(
                Modifier.fillMaxWidth().height(rowH).then(if (curIndex in rowStart until rowStart + cols) Modifier.onPlaced { curTop = it.positionInParent().y.toInt(); curEnd = curTop!! + it.size.height } else Modifier),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                for (i in rowStart until minOf(12, rowStart + cols)) {
                    val first = "$year-${(i + 1).toString().padStart(2, '0')}-01"
                    MonthCard(CalLayout.MONTHS[i], year, first, perMonth[i], i == curIndex, refDate, counts, onPickDay, Modifier.weight(1f).fillMaxHeight())
                }
                for (k in 0 until rowStart + cols - minOf(12, rowStart + cols)) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** The circle a day number of the year view sits in. */
private fun yearCell(width: Int) = if (width >= 600) 28.dp else 30.dp

@Composable
private fun MonthCard(name: String, year: String, first: String, n: Int, cur: Boolean, refDate: String, counts: Map<String, Int>, onPickDay: (String) -> Unit, modifier: Modifier) {
    val days = CalendarRules.viewRange("month", first).days
    val wide = screen().screenWidthDp >= 600
    val cell = yearCell(screen().screenWidthDp)
    val shape = Corners.Box
    Column(
        modifier.clip(shape).cardFace(Lc, shape).then(if (cur) Modifier.border(1.dp, Lc.line2, shape) else Modifier)
            .clickable(role = Role.Button) { onPickDay(first) }
            .semantics { contentDescription = "$name $year, $n events" }
            .padding(horizontal = 12.dp, vertical = if (wide) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = if (wide) 4.dp else 8.dp, end = 8.dp, bottom = if (wide) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name.take(3), Modifier.weight(1f), style = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
            if (!wide && n > 0) Text("$n event${if (n == 1) "" else "s"}", style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 18.sp), color = Lc.muted, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth()) {
            for (h in listOf("M", "T", "W", "T", "F", "S", "S")) Box(Modifier.weight(1f).height(18.dp), contentAlignment = Alignment.Center) {
                Text(h, style = TextStyle(fontFamily = Inter, fontSize = if (wide) 11.sp else 13.sp, lineHeight = 16.sp), color = Lc.faint)
            }
        }
        for (r in 0 until 6) Row(Modifier.fillMaxWidth().weight(1f)) {
            for (d in days.subList(r * 7, r * 7 + 7)) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                if (d.take(7) == first.take(7)) {
                    val busy = (counts[d] ?: 0) > 0
                    val today = d == refDate
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(cell).clip(CircleShape).background(if (today) Lc.accent else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text(
                                CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = if (wide) 13.sp else 15.sp, fontWeight = if (today || (busy && !wide)) FontWeight.Bold else FontWeight.Medium, lineHeight = 18.sp),
                                color = if (today) Lc.onAccent else if (busy) Lc.ink else Lc.muted, maxLines = 1, softWrap = false,
                            )
                        }
                        if (busy) Box(Modifier.padding(top = 1.dp).size(4.dp).clip(CircleShape).background(Lc.ink.copy(alpha = .55f)))
                    }
                }
            }
        }
    }
}

/* =====================================================================
   List (agenda) and search results
   ===================================================================== */

/** A lazy list on purpose: a month of events is some hundred rows, and building them all at once held the phone up until the fade of the page was over. */
@Composable
internal fun Agenda(days: List<String>, byDay: Map<String, List<CalEvent>>, refDate: String, onOpen: (CalEvent) -> Unit, onMore: () -> Unit, onNew: (String) -> Unit, seek: Int = 0, onSeen: (Boolean) -> Unit = {}, modifier: Modifier = Modifier) {
    val rows = rememberLazyListState()
    val withEv = days.filter { byDay[it]?.isNotEmpty() == true }
    val narrow = screen().screenWidthDp < 360
    // today, or the next day that has something
    val near = if (refDate in days) withEv.indexOfFirst { it >= refDate } else -1
    OnSeek(seek) { rows.goTo(near.coerceAtLeast(0)) }
    val tell by rememberUpdatedState(onSeen)
    LaunchedEffect(rows, near) {
        if (near < 0) tell(true)
        else snapshotFlow {
            val at = rows.layoutInfo
            val room = at.viewportEndOffset - at.viewportStartOffset
            val day = at.visibleItemsInfo.find { it.index == near }
            at.visibleItemsInfo.isEmpty() || day != null && minOf(day.offset + day.size, at.viewportEndOffset) - maxOf(day.offset, at.viewportStartOffset) > minOf(day.size, room) / 3
        }.collect { tell(it) }
    }
    LazyColumn(modifier.fillMaxSize(), rows, contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (withEv.isEmpty()) item("empty") { Box(Modifier.widthIn(max = 920.dp)) { EmptyDay(days.first(), onNew, if (days.first() == refDate) "The next 30 days are free." else "Nothing from ${Dates.nice(days.first())} to ${Dates.nice(days.last())}.") } }
        items(withEv, key = { it }) { d ->
            Row(Modifier.widthIn(max = 920.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val today = d == refDate
                Column(Modifier.width(if (narrow) 44.dp else 58.dp).padding(top = 12.dp)) {
                    Text(CalLayout.dayNum(d).toString(), style = TextStyle(fontFamily = Inter, fontSize = if (narrow) 18.sp else 24.sp, lineHeight = if (narrow) 22.sp else 28.sp, fontWeight = FontWeight.Medium), color = if (today) Lc.onAccent else Lc.ink, maxLines = 1,
                        modifier = if (today) Modifier.padding(bottom = Space.xs).clip(Corners.Pill).background(Lc.accent).padding(horizontal = 7.dp) else Modifier)
                    Text(CalLayout.wdName(d), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal), color = if (today) Lc.ink else Lc.muted, maxLines = 1)
                    if (!narrow) Text(Dates.nice(d, true).replace(Regex("^\\d+ "), "").replace(Regex(" \\d{4}$"), ""), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp), color = Lc.muted, maxLines = 1)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) { for (ev in byDay[d].orEmpty()) AgendaRow(ev, onOpen) }
            }
        }
        if (withEv.isNotEmpty()) item("more") { GhostButton("Next 30 days", onMore) }
    }
}

/** Events from 60 days ago to 365 days ahead that match [query] in title or detail (habits: their next day only), at most 80. */
internal fun searchEvents(state: State, query: String, refDate: String, visible: (CalEvent) -> Boolean, social: com.lifora.app.domain.SocialLink? = null): List<CalEvent> {
    val q = query.trim().lowercase()
    val all = CalendarRules.buildEvents(state, Dates.addDays(refDate, -60), Dates.addDays(refDate, 365), refDate, showDone = true) + com.lifora.app.ui.together.socialEvents(social, Dates.addDays(refDate, -60), Dates.addDays(refDate, 365), refDate, showDone = true)
    return all.filter { visible(it) && (it.title.lowercase().contains(q) || it.detail?.lowercase()?.contains(q) == true) }
        .filterIndexed { _, e -> true }
        .let { hits ->
            val seen = HashSet<String>()
            hits.filter { e -> if (e.kind != "habit") true else e.date >= refDate && seen.add(e.refId) }
        }.take(80)
}

@Composable
internal fun SearchResults(results: List<CalEvent>, refDate: String, onOpen: (CalEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (results.isEmpty()) EmptyState("No matches", "Try another word.", icon = Icons.Outlined.Search)
        else Text("${results.size}${if (results.size == 80) "+" else ""} matches from 2 months ago to a year ahead", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        for (ev in results) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Dates.nice(ev.date, ev.date.take(4) != refDate.take(4)), style = TextStyle(fontFamily = Inter, fontSize = 13.sp), color = Lc.muted, maxLines = 1)
            AgendaRow(ev, onOpen)
        }
    }
}
