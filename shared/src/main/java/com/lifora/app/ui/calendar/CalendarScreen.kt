package com.lifora.app.ui.calendar

import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import com.lifora.app.ui.components.move
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import com.lifora.app.ui.components.FixedWords
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.kept
import com.lifora.app.ui.components.PageFade
import com.lifora.app.ui.components.BOX_IN_MS
import com.lifora.app.ui.components.BOX_OUT_MS
import com.lifora.app.ui.together.SOCIAL_KIND
import com.lifora.app.ui.together.SocialSheet
import com.lifora.app.ui.together.socialEvents
import com.lifora.app.ui.together.socialItem
import com.lifora.app.ui.together.socialLink
import com.lifora.app.ui.theme.Inter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.domain.DayTypes
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.model.Task
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.GlassTabs
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalTopRoom
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.OverflowTabs
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.pageLight
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.checkHabit
import com.lifora.app.ui.shell.finishTask
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glassRim
import java.time.LocalTime
import kotlin.math.abs

private val VIEW_TABS = listOf(
    CalendarRules.CalView.DAY to "Day", CalendarRules.CalView.THREE_DAY to "3 days", CalendarRules.CalView.WEEK to "Week",
    CalendarRules.CalView.MONTH to "Month", CalendarRules.CalView.YEAR to "Year", CalendarRules.CalView.AGENDA to "List",
)

/** On a phone a week is the month folded to one line, and the year opens from the month's name; both stand under Month. */
private val PHONE_TABS = VIEW_TABS.filter { it.first != CalendarRules.CalView.WEEK && it.first != CalendarRules.CalView.YEAR }

/** Tests pin the "now" line here (minutes from midnight); null = the real clock. */
internal var nowMinOverride: Int? = null

/** What the task form is open for: an existing task, or a new one with these fields filled in. */
private data class FormTarget(val task: Task? = null, val prefill: Task? = null)

/**
 * The Calendar tab (src/pages/Calendar.tsx). [focus] may be a date (YYYY-MM-DD) to open on; [nowMin] pins the "now" line (minutes from midnight) for screenshots.
 * Views: Day, 3 days, Week, Month, Year, List; on a phone Day, 3 days, Month and List ([PHONE_TABS]). The chosen view, 24h toggle, hidden calendars and "show completed"
 * are remembered under the web app's keys (remember.cal.view, .full, .hidden, .done).
 */
@Composable
fun CalendarScreen(focus: String?, nowMin: Int? = nowMinOverride) {
    val app = LocalApp.current
    val state = appState()
    val ctx = platformContext
    val cfg = screen()
    val prefs = remember { CalPrefs(ctx) }
    val ref = Dates.today()
    val phone = cfg.screenWidthDp < if (IS_COMPUTER) 560 else 700
    val short = cfg.screenHeightDp < 500
    val fewTabs = phone && !IS_COMPUTER
    val foldSearch = !phone && cfg.screenWidthDp < 900

    var view by remember { mutableStateOf(prefs.view() ?: if (phone) CalendarRules.CalView.DAY else CalendarRules.CalView.WEEK) }
    val focusDate = focus?.takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }
    var cursor by rememberSaveable { mutableStateOf(focusDate ?: ref) }
    var selDay by rememberSaveable { mutableStateOf(focusDate ?: ref) }
    val showsDay = phone || monthHasList(false)
    val slide = rememberSlide(
        onStep = { dir ->
            cursor = CalendarRules.stepView(view, cursor, dir)
            // the list under the month is about a day of that month
            if (view == CalendarRules.CalView.MONTH && selDay.take(7) != cursor.take(7)) selDay = firstPick(cursor, ref)
        },
        onLand = { cursor = it; selDay = it },
    )
    // grows with each press on Today: pages move up or down to it
    var seek by remember { mutableIntStateOf(0) }
    // List and Year: whether today can be seen on the page named here
    var seen by remember { mutableStateOf("" to true) }
    OnFocus(focusDate) { slide.stop(); cursor = it; selDay = it }
    var full by remember { mutableStateOf(prefs.full()) }
    var hidden by remember(app.choices.arrived) { mutableStateOf(prefs.hidden()) }
    var showDone by remember(app.choices.arrived) { mutableStateOf(prefs.done()) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var popOpen by remember { mutableStateOf(false) }
    var drawer by remember { mutableStateOf(false) }
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    var form by remember { mutableStateOf<FormTarget?>(null) }
    var detail by remember { mutableStateOf<CalEvent?>(null) }
    var many by remember { mutableStateOf<List<CalEvent>?>(null) }
    val setView = { v: String -> slide.stop(); view = v; prefs.setView(v) }
    val setFull = { v: Boolean -> full = v; prefs.setFull(v) }
    val setHidden = { v: List<String> -> hidden = v; prefs.setHidden(v) }
    val setShowDone = { v: Boolean -> showDone = v; prefs.setDone(v) }

    // the minute of the day, refreshed every 30 seconds
    var clockMin by remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(nowMin) { if (nowMin == null) while (true) { kotlinx.coroutines.delay(30_000); clockMin = LocalTime.now().let { it.hour * 60 + it.minute } } }
    val now = nowMin ?: clockMin

    val areaOf = remember(state.tasks, state.habits) {
        HashMap<String, String>().also { m ->
            for (t in state.tasks) if (!t.areaId.isNullOrEmpty()) m["task:${t.id}"] = t.areaId
            for (h in state.habits) if (!h.areaId.isNullOrEmpty()) m["habit:${h.id}"] = h.areaId
        }
    }
    val visible = remember(hidden, areaOf) {
        { e: CalEvent ->
            val a = areaOf["${e.kind}:${e.refId}"]
            if (a != null && "area:$a" in hidden) false
            else !(if (!e.categoryId.isNullOrEmpty()) "cat:${e.categoryId}" in hidden else "kind:${e.kind}" in hidden)
        }
    }
    // what each page shows, kept while the same data is shown, so a page that comes back or becomes the current one is not worked out again
    val social = socialLink()
    val drawn = remember(state, ref, showDone, visible, view, social) { HashMap<String, Pair<List<String>, Map<String, List<CalEvent>>>>() }
    fun pageAt(at: String, rel: Float): CalPage {
        val key = pageKey(view, at)
        val (days, byDay) = drawn.getOrPut(key) {
            val r = CalendarRules.viewRange(view, at)
            if (view == CalendarRules.CalView.YEAR) r.days to emptyMap()
            else r.days to (CalendarRules.buildEvents(state, r.from, r.to, ref, showDone) + socialEvents(social, r.from, r.to, ref, showDone)).filter(visible).groupBy { it.date }
                .let { if (view == CalendarRules.CalView.WEEK || view == CalendarRules.CalView.MONTH) CalLayout.collapseHabits(it) else CalLayout.dropTwinHabits(it) }
                // the kind of day stands first
                .let { m -> DayTypes.events(state, r.from, r.to).filter(visible).fold(m) { all, e -> all + (e.date to listOf(e) + all[e.date].orEmpty()) } }
        }
        return CalPage(key, at, rel, days, byDay)
    }
    val far = slide.far
    val pages = buildList {
        add(pageAt(cursor, 0f))
        if (far != null) add(pageAt(far.cursor, far.gap))
        val side = slide.side
        if (side != 0 && (far == null || side * far.gap < 0)) add(pageAt(CalendarRules.stepView(view, cursor, side), side.toFloat()))
    }.distinctBy { it.key }
    // the page the header speaks of
    val front = if (far != null && slide.arriving) pages.first { it.cursor == far.cursor } else pages[0]
    val searching = query.isNotBlank()

    fun openNew(t: Task) { form = FormTarget(prefill = t) }
    fun reminders() = state.settings.taskReminders
    fun pickDay(d: String) { cursor = d; selDay = d; setView(CalendarRules.CalView.DAY) }
    fun openEv(e: CalEvent) { if (CalLayout.isHabitGroup(e)) pickDay(e.date) else if (e.kind == "day") app.modal = ShellModal.DayTypes(e.refId) else detail = e }
    fun dayTypes() { app.modal = ShellModal.DayTypes(if (view == CalendarRules.CalView.DAY) cursor else selDay) }
    fun goToday() {
        seek++
        if (pageKey(view, cursor) == pageKey(view, ref) || view == CalendarRules.CalView.AGENDA && ref in pages[0].days) { slide.stop(); selDay = ref; return }
        // two pages of 3 days may share some: laid over each other, so the shared days stay in line
        val gap = if (view == CalendarRules.CalView.THREE_DAY) minOf(1f, abs(Dates.diffDays(cursor, ref)) / 3f) else 1f
        slide.travel(ref, if (ref < cursor) -gap else gap)
    }
    fun step(dir: Int) = slide.step(dir)
    fun complete(e: CalEvent) = app.finishTask(e.refId, now = true)
    fun tapHabit(e: CalEvent, stepBy: Int) = app.checkHabit(e.refId, e.date, stepBy)

    val closeSearch = { query = ""; searchOpen = false }
    val titleText = if (searching) "Search" else CalLayout.title(view, front.cursor, front.days, phone)

    Column(Modifier.fillMaxSize()) {
    if (IS_COMPUTER) PageHeader("Calendar")
    Column(Modifier.fillMaxSize().pageLight().statusBarsPadding().padding(top = LocalTopRoom.current).padding(horizontal = if (phone && !IS_COMPUTER) Space.lg else Space.pageX).padding(bottom = LocalBottomBar.current)) {
        if (!IS_COMPUTER && !phone && !short) Box(Modifier.padding(horizontal = 0.dp)) { PageHeader("Calendar") }
        if (!IS_COMPUTER && (phone || short)) Spacer(Modifier.size(Space.sm))

        // ---------- toolbar ----------
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fs = LocalDensity.current.fontScale
            val barW = maxWidth
            val tabsInline = !phone && barW >= if (IS_COMPUTER) 840.dp else 980.dp
            val foldToday = phone && (barW < 320.dp || fs > 1.15f)
            val dayPicked = far != null || selDay == ref
            val todayShown = when (view) {
                CalendarRules.CalView.MONTH -> front.cursor.take(7) == ref.take(7) && (!showsDay || dayPicked)
                CalendarRules.CalView.YEAR -> front.cursor.take(4) == ref.take(4) && (seen.first != front.key || seen.second)
                CalendarRules.CalView.AGENDA -> ref in front.days && (seen.first != front.key || seen.second)
                CalendarRules.CalView.WEEK -> ref in front.days && (!phone || dayPicked || selDay !in front.days)
                else -> ref in front.days
            }
            val offerToday = !todayShown && !searching
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val nav: @Composable RowScope.() -> Unit = {
                    GlassIconButton(Icons.Outlined.ChevronLeft, "Previous", { step(-1) })
                    GlassIconButton(Icons.Outlined.ChevronRight, "Next", { step(1) })
                    // after the arrows, so they stay under the mouse when it comes and goes
                    if (!phone) Appear(offerToday) { GhostButton("Today", ::goToday, Modifier.padding(start = 4.dp)) }
                    val toYear = fewTabs && !searching && (view == CalendarRules.CalView.MONTH || view == CalendarRules.CalView.WEEK)
                    val fromYear = fewTabs && !searching && view == CalendarRules.CalView.YEAR
                    Row(Modifier.weight(1f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (phone) 0.dp else 8.dp)) {
                        Text(
                            titleText, style = TextStyle(fontFamily = Inter, fontSize = if (phone) (if (barW < 400.dp) 16.sp else 17.sp) else 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = if (phone) (if (barW < 400.dp) 16.sp else 17.sp) else 20.sp),
                            modifier = Modifier.semantics { heading() }.then(if (phone) Modifier.clip(Corners.Box).clickable(role = Role.Button, onClickLabel = if (toYear) "Show the year" else if (fromYear) "Show the month" else "Go to today") { if (toYear) setView(CalendarRules.CalView.YEAR) else if (fromYear) setView(CalendarRules.CalView.MONTH) else goToday() }.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).wrapCenter() else Modifier).weight(1f, fill = false),
                        )
                        if (toYear || fromYear) Icon(if (toYear) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp, null, Modifier.size(20.dp), tint = Lc.muted)
                        if (view == CalendarRules.CalView.WEEK && !searching && !phone) Text("W${CalendarRules.isoWeek(front.days.first())}", style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 24.sp), color = Lc.muted, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (phone) 0.dp else 4.dp)) {
                    if (!phone) nav() else AnimatedContent(searchOpen, Modifier.weight(1f), transitionSpec = { (fadeIn(tween(BOX_IN_MS)) togetherWith fadeOut(tween(BOX_OUT_MS))).using(null) }, label = "search") { open ->
                        if (open) CalField(query, { query = it }, "Search events", "Search events", Modifier.fillMaxWidth(), leading = Icons.Outlined.Search,
                            trailing = { IconTap(Icons.Outlined.Close, "Close search", closeSearch, width = 44.dp) })
                        else Row(verticalAlignment = Alignment.CenterVertically) {
                            nav()
                            com.lifora.app.ui.shell.OfflineCloud()
                            if (!foldToday) Appear(offerToday) { GlassIconButton(Icons.Outlined.Today, "Today", ::goToday) }
                            MoreMenu("More calendar options", listOf(
                                MoreItem("Today", Icons.Outlined.Today, ::goToday, hidden = !foldToday || !offerToday),
                                MoreItem("Search events", Icons.Outlined.Search, { searchOpen = true }),
                                MoreItem("Day types", Icons.Outlined.EventNote, ::dayTypes),
                                MoreItem("Show or hide", Icons.Outlined.FilterList, { drawer = true }),
                                MoreItem(if (full) "Show my day only" else "Show all 24 hours", Icons.Outlined.Schedule, { setFull(!full) }, hidden = view != CalendarRules.CalView.DAY && view != CalendarRules.CalView.THREE_DAY),
                            ), glass = true)
                        }
                    }
                    if (tabsInline) ViewTabs(VIEW_TABS, view, { setView(it); query = "" }, Modifier.widthIn(max = if (IS_COMPUTER && barW < 980.dp) 400.dp else 460.dp))
                    if (!phone && !foldSearch) {
                        AnimatedContent(searchOpen || query.isNotEmpty(), transitionSpec = { (fadeIn(tween(BOX_IN_MS)) togetherWith fadeOut(tween(BOX_OUT_MS))).using(SizeTransform { _, _ -> move(tween(BOX_OUT_MS)) }) }, contentAlignment = Alignment.CenterEnd, label = "search") { open ->
                        if (open) CalField(query, { query = it }, "Search events", "Search events", Modifier.width(220.dp), leading = Icons.Outlined.Search,
                            trailing = { IconTap(Icons.Outlined.Close, "Close search", closeSearch, width = 44.dp) })
                        else GlassIconButton(Icons.Outlined.Search, "Search events", { searchOpen = true })
                        }
                    }
                    if (!phone) GlassIconButton(Icons.Outlined.EventNote, "Day types", ::dayTypes)
                    if (!phone) Box {
                        val badge = hidden.size + (if (showDone) 1 else 0) + (if (foldSearch && searching) 1 else 0)
                        Box {
                            GlassIconButton(Icons.Outlined.FilterList, if (foldSearch) "Search, show or hide" else "Show or hide", { popOpen = !popOpen })
                            if (badge > 0) Text(
                                "$badge", style = TextStyle(fontFamily = Inter, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), color = Lc.onAccent, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp).heightIn(min = 16.dp).widthIn(min = 16.dp).clip(CircleShape).background(Lc.accent).padding(horizontal = 4.dp),
                            )
                        }
                        DropdownMenu(popOpen, { popOpen = false }, containerColor = Lc.sheet, shape = Corners.Box, border = androidx.compose.foundation.BorderStroke(1.dp, glassRim(Lc)), modifier = Modifier.widthIn(max = 340.dp)) {
                            com.lifora.app.ui.theme.SameSize { Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(312.dp)) {
                                if (foldSearch) CalField(query, { query = it }, "Search events", "Search events", Modifier.fillMaxWidth().padding(bottom = 8.dp), leading = Icons.Outlined.Search,
                                    trailing = { if (query.isNotEmpty()) IconTap(Icons.Outlined.Close, "Clear search", { query = "" }, width = 44.dp) else Spacer(Modifier.width(8.dp)) })
                                Text("Show or hide", style = MaterialTheme.typography.labelMedium, color = Lc.muted, modifier = Modifier.padding(bottom = 4.dp))
                                CalFilters(hidden, setHidden, showDone, setShowDone, columns = 2)
                                ToggleRow("Show all 24 hours", full, setFull)
                            } }
                        }
                    }
                    GlassIconButton(Icons.Outlined.Add, "New task", { quickOpen = true }, primary = true)
                }
                if (!tabsInline) AnimatedVisibility(!(phone && searchOpen), enter = fadeIn(tween(BOX_IN_MS)) + expandVertically(move(tween(BOX_OUT_MS))), exit = fadeOut(tween(BOX_OUT_MS)) + shrinkVertically(move(tween(BOX_OUT_MS)))) { ViewTabs(if (fewTabs) PHONE_TABS else VIEW_TABS, if (fewTabs && (view == CalendarRules.CalView.WEEK || view == CalendarRules.CalView.YEAR)) CalendarRules.CalView.MONTH else view, { setView(it); query = "" }, Modifier.fillMaxWidth()) }
            }
        }
        Spacer(Modifier.size(Space.md))

        // ---------- body ----------
        val edge = if (phone && !IS_COMPUTER) Space.lg else Space.pageX
        Box(Modifier.weight(1f).fillMaxWidth().slides(slide, !searching)) {
            val nowM = now
            // the view that fades out keeps the days it showed
            PageFade(if (searching) null else view) { at ->
            val live = at == if (searching) null else view
            val query = kept(live, query)
            val pages = kept(live, pages)
            val new = { d: String -> openNew(presetTask(reminders(), date = d)) }
            when {
                at == null -> SearchResults(remember(state, query, ref, visible, social) { searchEvents(state, query, ref, visible, social) }, ref, ::openEv)
                at == CalendarRules.CalView.DAY || at == CalendarRules.CalView.THREE_DAY || at == CalendarRules.CalView.WEEK && !phone ->
                    FixedWords { TimeGrid(phone, slide, pages, seek, ref, nowM, full, ::pickDay, ::openEv, onCreate = { d, start, len -> openNew(presetTask(reminders(), date = d, time = CalendarRules.fmtMin(start), durationMin = len)) }, onMany = { many = it }) }
                else -> SlidePages(slide, pages, edge) { p ->
                    val current = p.rel == 0f
                    when (at) {
                        CalendarRules.CalView.MONTH -> MonthView(p.days, p.cursor, ref, p.byDay, phone, if (current) selDay else firstPick(p.cursor, ref), { selDay = it }, ::pickDay, ::openEv, onNew = new, seek = seek, onFold = if (fewTabs) ({ cursor = selDay; setView(CalendarRules.CalView.WEEK) }) else null)
                        CalendarRules.CalView.YEAR -> {
                            val year = p.cursor.take(4)
                            val counts = remember(state, year, ref, visible, social) {
                                HashMap<String, Int>().also { m -> for (e in CalendarRules.buildEvents(state, "$year-01-01", "$year-12-31", ref, habits = false) + socialEvents(social, "$year-01-01", "$year-12-31", ref)) if (visible(e)) m[e.date] = (m[e.date] ?: 0) + 1 }
                            }
                            FixedWords { YearView(year, ref, counts, ::pickDay, seek, onSeen = { seen = p.key to it }) }
                        }
                        CalendarRules.CalView.AGENDA -> Agenda(p.days, p.byDay, ref, ::openEv, onMore = { step(1) }, onNew = new, seek = seek, onSeen = { seen = p.key to it })
                        else -> PhoneWeek(p.days, p.byDay, ref, if (far != null && !current) ref else selDay, { selDay = it }, ::pickDay, ::openEv, onNew = new, seek = seek, onUnfold = if (fewTabs) ({ cursor = selDay; setView(CalendarRules.CalView.MONTH) }) else null)
                    }
                }
            }
            }
        }
        if (phone || short) Spacer(Modifier.size(4.dp))
    }
    }

    // ---------- sheets ----------
    if (drawer) ShowOrHideSheet(hidden, setHidden, showDone, setShowDone, onClose = { drawer = false }, onOpenTask = { form = FormTarget(task = it) })
    if (quickOpen) NewEventSheet(
        onClose = { quickOpen = false },
        onMore = { t -> quickOpen = false; openNew(t) },
        onFullForm = { quickOpen = false; openNew(presetTask(reminders(), date = if (view == CalendarRules.CalView.DAY) cursor else ref)) },
    )
    many?.let { SameTimeSheet(it, onClose = { many = null }, onOpen = { ev -> many = null; openEv(ev) }) }
    detail?.let { ev ->
        if (ev.kind == SOCIAL_KIND) {
            val item = social?.let { socialItem(it, ev.refId) }
            if (social != null && item != null) SocialSheet(social, item, ref) { detail = null }
        } else EventDetail(ev, ref, onClose = { detail = null }, onEdit = { t -> detail = null; form = FormTarget(task = t) }, onDone = { complete(ev); detail = null }, onHabit = { tapHabit(ev, it) },
            onGo = {
                val k = ev.kind
                detail = null
                if (k == "habit") app.go(Tab.TRACK, ev.refId) else if (k == "subscription" || k == "income") app.go(Tab.MONEY, ev.refId)
                else app.go(Tab.ASSETS, if (k == "maintenance") state.schedules.find { it.id == ev.refId }?.assetId else ev.refId)
            })
    }
    form?.let { f -> TaskForm(f.task, onClose = { form = null }, prefill = f.prefill) }
}

/** What tells two pages of a view apart; days of the same week or month share a page. */
private fun pageKey(view: String, cursor: String): String = when (view) {
    CalendarRules.CalView.MONTH -> cursor.take(7)
    CalendarRules.CalView.YEAR -> cursor.take(4)
    else -> CalendarRules.viewRange(view, cursor).from
}

/** The day picked in a month that is opened: today, or its first. */
private fun firstPick(cursor: String, ref: String) = if (ref.take(7) == cursor.take(7)) ref else cursor.take(8) + "01"

/** Comes in and goes with a soft growth, making room for itself. */
@Composable
private fun RowScope.Appear(on: Boolean, content: @Composable () -> Unit) {
    val grow = move(spring<androidx.compose.ui.unit.IntSize>(Spring.DampingRatioNoBouncy, 500f))
    AnimatedVisibility(
        on, enter = expandHorizontally(grow, Alignment.Start, clip = false) + fadeIn(tween(220, 60)) + scaleIn(move(spring(.62f, 420f)), .5f),
        exit = shrinkHorizontally(grow, Alignment.Start, clip = false) + fadeOut(tween(120)) + scaleOut(move(tween(160)), .6f), label = "today",
    ) { content() }
}

private fun Modifier.wrapCenter(): Modifier = this.then(Modifier.padding(horizontal = 4.dp))

/** The view tabs. They share the width evenly; when the labels do not fit (small screens, large text) the last ones move under "More". */
@Composable
private fun ViewTabs(tabs: List<Pair<String, String>>, view: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val m = Modifier.fillMaxWidth().semantics { contentDescription = "Calendar view" }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val need = remember(density, style, tabs) { with(density) { tabs.sumOf { measurer.measure(it.second, style).size.width }.toDp() } } + 24.dp * tabs.size + 8.dp
    if (need <= maxWidth) GlassTabs(tabs, view, onChange, m, stretch = true)
    // keyed: the calendar's back button leaves the page, it does not go back through the views
    else key(view) { OverflowTabs(tabs, view, onChange, m, tabletCap = tabs.size) }
}
