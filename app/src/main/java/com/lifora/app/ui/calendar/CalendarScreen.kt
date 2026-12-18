package com.lifora.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.model.Task
import com.lifora.app.ui.Tips
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.LocalTime

private val VIEW_TABS = listOf(
    CalendarRules.CalView.DAY to "Day", CalendarRules.CalView.THREE_DAY to "3 days", CalendarRules.CalView.WEEK to "Week",
    CalendarRules.CalView.MONTH to "Month", CalendarRules.CalView.YEAR to "Year", CalendarRules.CalView.AGENDA to "List",
)

/** Tests pin the "now" line here (minutes from midnight); null = the real clock. */
internal var nowMinOverride: Int? = null

/** What the task form is open for: an existing task, or a new one with these fields filled in. */
private data class FormTarget(val task: Task? = null, val prefill: Task? = null)

/**
 * The Calendar tab (src/pages/Calendar.tsx). [focus] may be a date (YYYY-MM-DD) to open on; [nowMin] pins the "now" line (minutes from midnight) for screenshots.
 * Views: Day, 3 days, Week (a day strip with a list on phones), Month, Year, List. The chosen view, 24h toggle, hidden calendars and "show completed"
 * are remembered under the web app's keys (remember.cal.view, .full, .hidden, .done).
 */
@Composable
fun CalendarScreen(focus: String?, nowMin: Int? = nowMinOverride) {
    val app = LocalApp.current
    val state = appState()
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val prefs = remember { CalPrefs(ctx) }
    val ref = Dates.today()
    val phone = cfg.screenWidthDp < 700
    val short = cfg.screenHeightDp < 500
    val foldSearch = !phone && cfg.screenWidthDp < 900

    var view by remember { mutableStateOf(prefs.view() ?: if (phone) CalendarRules.CalView.DAY else CalendarRules.CalView.WEEK) }
    val focusDate = focus?.takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }
    var cursor by rememberSaveable { mutableStateOf(focusDate ?: ref) }
    var selDay by rememberSaveable { mutableStateOf(focusDate ?: ref) }
    var full by remember { mutableStateOf(prefs.full()) }
    var hidden by remember { mutableStateOf(prefs.hidden()) }
    var showDone by remember { mutableStateOf(prefs.done()) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var popOpen by remember { mutableStateOf(false) }
    var drawer by remember { mutableStateOf(false) }
    var filtersOpen by remember { mutableStateOf(false) }
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    var form by remember { mutableStateOf<FormTarget?>(null) }
    var detail by remember { mutableStateOf<CalEvent?>(null) }
    val setView = { v: String -> view = v; prefs.setView(v) }
    val setFull = { v: Boolean -> full = v; prefs.setFull(v) }
    val setHidden = { v: List<String> -> hidden = v; prefs.setHidden(v) }
    val setShowDone = { v: Boolean -> showDone = v; prefs.setDone(v) }

    // the minute of the day, refreshed every 30 seconds
    var clockMin by remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(nowMin) { if (nowMin == null) while (true) { kotlinx.coroutines.delay(30_000); clockMin = LocalTime.now().let { it.hour * 60 + it.minute } } }
    val now = nowMin ?: clockMin

    val range = remember(view, cursor) { CalendarRules.viewRange(view, cursor) }
    val allEvents = remember(state, range, ref, showDone) { CalendarRules.buildEvents(state, range.from, range.to, ref, showDone) }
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
    val events = remember(allEvents, visible) { allEvents.filter(visible) }
    val byDayAll = remember(events) { events.groupBy { it.date } }
    val byDay = remember(byDayAll, view) { if (view == CalendarRules.CalView.WEEK || view == CalendarRules.CalView.MONTH) CalLayout.collapseHabits(byDayAll) else CalLayout.dropTwinHabits(byDayAll) }
    val searching = query.isNotBlank()

    fun openNew(t: Task) { form = FormTarget(prefill = t) }
    fun reminders() = state.settings.taskReminders
    fun pickDay(d: String) { cursor = d; selDay = d; setView(CalendarRules.CalView.DAY) }
    fun openEv(e: CalEvent) { if (CalLayout.isHabitGroup(e)) pickDay(e.date) else detail = e }
    fun goToday() { cursor = ref; selDay = ref }
    fun step(dir: Int) { cursor = CalendarRules.stepView(view, cursor, dir) }
    fun complete(e: CalEvent) {
        val before = state.tasks.find { it.id == e.refId } ?: return
        app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == e.refId) Engine.completeTask(it, ref) else it }) }
        app.toast("Marked done") { app.update { st -> st.copy(tasks = st.tasks.map { if (it.id == before.id) before else it }) } }
    }
    fun tapHabit(e: CalEvent, stepBy: Int) = app.update { st -> st.copy(habits = st.habits.map { if (it.id == e.refId) Habits.checkIn(it, e.date, stepBy) else it }) }

    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen) { if (searchOpen) runCatching { searchFocus.requestFocus() } }
    val closeSearch = { query = ""; searchOpen = false }
    val titleText = if (searching) "Search" else CalLayout.title(view, cursor, range.days, phone)

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = if (phone) 8.dp else Space.pageX)) {
        if (!phone && !short) Box(Modifier.padding(horizontal = 0.dp)) { PageHeader("Calendar") }
        if (phone || short) Spacer(Modifier.size(Space.sm))

        // ---------- toolbar ----------
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fs = LocalDensity.current.fontScale
            val barW = maxWidth
            val tabsInline = !phone && barW >= 980.dp
            val foldToday = phone && (barW < 380.dp || fs > 1.15f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (phone) 0.dp else 4.dp)) {
                    if (!(phone && searchOpen)) {
                        IconTap(Icons.Outlined.ChevronLeft, "Previous", { step(-1) }, width = if (phone) 40.dp else 48.dp)
                        if (!phone) GhostButton("Today", ::goToday)
                        IconTap(Icons.Outlined.ChevronRight, "Next", { step(1) }, width = if (phone) 40.dp else 48.dp)
                        Row(Modifier.weight(1f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                titleText, style = TextStyle(fontSize = if (phone) (if (barW < 400.dp) 16.sp else 17.sp) else 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = (if (phone) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Go to today") { goToday() }.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).wrapCenter() else Modifier.weight(1f, fill = false)),
                            )
                            if (view == CalendarRules.CalView.WEEK && !searching && !phone) Text("W${CalendarRules.isoWeek(range.from)}", style = TextStyle(fontSize = 12.sp, lineHeight = 24.sp), color = Lc.muted, maxLines = 1)
                        }
                    }
                    if (tabsInline) ViewTabs(view, { setView(it); query = "" }, Modifier.widthIn(max = 460.dp))
                    if (phone && searchOpen) CalField(query, { query = it }, "Search events", "Search events", Modifier.weight(1f), leading = Icons.Outlined.Search, focus = searchFocus,
                        trailing = { IconTap(Icons.Outlined.Close, "Close search", closeSearch, width = 44.dp) })
                    if (!phone && !foldSearch) {
                        if (searchOpen || query.isNotEmpty()) CalField(query, { query = it }, "Search events", "Search events", Modifier.width(220.dp), leading = Icons.Outlined.Search, focus = searchFocus,
                            trailing = { IconTap(Icons.Outlined.Close, "Close search", closeSearch, width = 44.dp) })
                        else IconTap(Icons.Outlined.Search, "Search events", { searchOpen = true })
                    }
                    if (!phone) Box {
                        val badge = hidden.size + (if (showDone) 1 else 0) + (if (foldSearch && searching) 1 else 0)
                        Box {
                            IconTap(Icons.Outlined.FilterList, if (foldSearch) "Search and show or hide calendars" else "Show or hide calendars", { popOpen = !popOpen }, background = if (popOpen) Lc.panel3 else Color0)
                            if (badge > 0) Text(
                                "$badge", style = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), color = Lc.onAccent, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp).heightIn(min = 16.dp).widthIn(min = 16.dp).clip(CircleShape).background(Lc.accent).padding(horizontal = 4.dp),
                            )
                        }
                        DropdownMenu(popOpen, { popOpen = false }, containerColor = Lc.panel2, modifier = Modifier.widthIn(max = 340.dp)) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(min = 280.dp)) {
                                if (foldSearch) CalField(query, { query = it }, "Search events", "Search events", Modifier.fillMaxWidth().padding(bottom = 8.dp), leading = Icons.Outlined.Search,
                                    trailing = { if (query.isNotEmpty()) IconTap(Icons.Outlined.Close, "Clear search", { query = "" }, width = 44.dp) else Spacer(Modifier.width(8.dp)) })
                                Text("Calendars", style = MaterialTheme.typography.labelMedium, color = Lc.muted, modifier = Modifier.padding(bottom = 4.dp))
                                CalFilters(hidden, setHidden, showDone, setShowDone)
                            }
                        }
                    }
                    if (phone && !searchOpen) {
                        if (!foldToday) GhostButton("Today", ::goToday, Modifier.widthIn(min = 48.dp))
                        MoreMenu("More calendar options", listOfNotNull(
                            if (foldToday) MoreItem("Today", null, ::goToday) else null,
                            MoreItem("Search events", Icons.Outlined.Search, { searchOpen = true }),
                            MoreItem("Tasks and calendars", Icons.Outlined.ViewSidebar, { drawer = true }),
                            MoreItem("Show or hide calendars", Icons.Outlined.FilterList, { drawer = true; filtersOpen = true }),
                        ))
                    }
                    NewButton(phone, { quickOpen = true })
                }
                if (!tabsInline && !(phone && searchOpen)) ViewTabs(view, { setView(it); query = "" }, Modifier.fillMaxWidth())
            }
        }
        if (!phone && !short || true) Spacer(Modifier.size(4.dp))

        // ---------- notice when nothing is planned ----------
        if (events.isEmpty() && !searching) {
            val tip = Tips.TIPS.getValue("calendar")
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Lc.panel).padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)) { append("${tip.title}.") }
                        append(" ${tip.text} ")
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Lc.muted)) { append("For example: ${tip.example}.") }
                    },
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                )
                GhostButton(tip.actionLabel ?: "New task", { quickOpen = true })
            }
        }

        // ---------- body ----------
        val swipe = Modifier.pointerInput(view, cursor) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -90.dp.toPx()) step(1) else if (dx > 90.dp.toPx()) step(-1) }, onDragCancel = { dx = 0f }) { _, d -> dx += d }
        }
        Box(Modifier.weight(1f).fillMaxWidth().then(if (searching) Modifier else swipe)) {
            val nowM = now
            when {
                searching -> SearchResults(remember(state, query, ref, visible) { searchEvents(state, query, ref, visible) }, ref, ::openEv)
                view == CalendarRules.CalView.MONTH -> MonthView(range.days, cursor, ref, byDay, phone, selDay, { selDay = it }, ::pickDay, ::openEv, onNew = { openNew(presetTask(reminders(), date = it)) })
                view == CalendarRules.CalView.YEAR -> {
                    val year = cursor.take(4)
                    val counts = remember(state, year, ref, visible) {
                        HashMap<String, Int>().also { m -> for (e in CalendarRules.buildEvents(state, "$year-01-01", "$year-12-31", ref, habits = false)) if (visible(e)) m[e.date] = (m[e.date] ?: 0) + 1 }
                    }
                    YearView(year, ref, counts, ::pickDay)
                }
                view == CalendarRules.CalView.AGENDA -> Agenda(range.days, byDay, ref, ::openEv, onMore = { cursor = Dates.addDays(cursor, 30) })
                phone && view == CalendarRules.CalView.WEEK -> PhoneWeek(range.days, byDay, ref, selDay, { selDay = it }, ::pickDay, ::openEv, onNew = { openNew(presetTask(reminders(), date = it)) })
                else -> TimeGrid(phone, range.days, byDay, ref, nowM, full, setFull, ::pickDay, ::openEv, onCreate = { d, start -> openNew(presetTask(reminders(), date = d, time = CalendarRules.fmtMin(start), durationMin = 60)) })
            }
        }
        if (phone || short) Spacer(Modifier.size(4.dp))
    }

    // ---------- sheets ----------
    if (drawer) TasksAndCalendarsSheet(hidden, setHidden, showDone, setShowDone, filtersOpen, onClose = { drawer = false; filtersOpen = false }, onOpenTask = { form = FormTarget(task = it) })
    if (quickOpen) NewEventSheet(
        onClose = { quickOpen = false },
        onMore = { t -> quickOpen = false; openNew(t) },
        onFullForm = { quickOpen = false; openNew(presetTask(reminders(), date = if (view == CalendarRules.CalView.DAY) cursor else ref)) },
        onMenu = { quickOpen = false; app.add = AddKind.MENU },
    )
    detail?.let { ev ->
        EventDetail(ev, ref, onClose = { detail = null }, onEdit = { t -> detail = null; form = FormTarget(task = t) }, onDone = { complete(ev); detail = null }, onHabit = { tapHabit(ev, it) },
            onGo = {
                val k = ev.kind
                detail = null
                if (k == "habit") app.go(Tab.TRACK, ev.refId) else if (k == "subscription" || k == "income") app.go(Tab.MONEY) else app.go(Tab.ASSETS, if (k == "renewal") ev.refId else null)
            })
    }
    form?.let { f -> TaskForm(f.task, onClose = { form = null }, prefill = f.prefill) }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent

private fun Modifier.wrapCenter(): Modifier = this.then(Modifier.padding(horizontal = 4.dp)).then(Modifier)

@Composable
private fun NewButton(phone: Boolean, onClick: () -> Unit) {
    if (phone) {
        Box(
            Modifier.padding(start = 4.dp).size(48.dp).clip(CircleShape).background(Lc.accent).clickable(role = Role.Button, onClickLabel = "New event", onClick = onClick).semantics { contentDescription = "New event" },
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(Icons.Outlined.Add, null, tint = Lc.onAccent) }
    } else {
        Row(
            Modifier.padding(start = 4.dp).heightIn(min = 48.dp).clip(CircleShape).background(Lc.accent).clickable(role = Role.Button, onClickLabel = "New event", onClick = onClick)
                .semantics { contentDescription = "New event" }.padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            androidx.compose.material3.Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = Lc.onAccent)
            Text("New", style = MaterialTheme.typography.labelLarge, color = Lc.onAccent, maxLines = 1)
        }
    }
}

/** The six view tabs. They share the width evenly and scroll sideways only when the labels do not fit (large text). */
@Composable
private fun ViewTabs(view: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val each = maxWidth / VIEW_TABS.size
        val scroll = rememberScrollState()
        // with large text the row scrolls; keep the chosen view in sight (e.g. "List" at the far end)
        val spots = remember { androidx.compose.runtime.mutableStateMapOf<String, Pair<Int, Int>>() }
        val spot = spots[view]
        LaunchedEffect(view, spot, scroll.viewportSize) {
            val p = spot ?: return@LaunchedEffect
            val vp = scroll.viewportSize
            if (vp <= 0) return@LaunchedEffect
            val target = when {
                p.first < scroll.value -> p.first
                p.first + p.second > scroll.value + vp -> p.first + p.second - vp
                else -> return@LaunchedEffect
            }
            scroll.scrollTo(target.coerceIn(0, scroll.maxValue))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll).semantics { contentDescription = "Calendar view" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((v, label) in VIEW_TABS) {
                val on = v == view
                Box(
                    Modifier.onPlaced { spots[v] = it.positionInParent().x.toInt() to it.size.width }.widthIn(min = each - 2.dp).heightIn(min = 48.dp).clip(CircleShape).background(if (on) Lc.panel3 else Color0)
                        .clickable(role = Role.Tab) { onChange(v) }.semantics { selected = on }.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium), color = if (on) Lc.ink else Lc.muted, maxLines = 1, softWrap = false) }
            }
        }
    }
}
