package com.lifora.app.ui.tasks

import com.lifora.app.ui.components.scrollToKey
import androidx.compose.runtime.LaunchedEffect
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.domain.Todo
import com.lifora.app.ui.add.MoreDetails
import androidx.compose.material.icons.outlined.UploadFile
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.Columns
import com.lifora.app.ui.components.pageColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Critical
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.Search
import com.lifora.app.model.Task
import com.lifora.app.platform.ScrollBar
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.OverflowTabs
import com.lifora.app.ui.components.PageFade
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.kept
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.HiddenAt
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.finishAsking
import com.lifora.app.ui.shell.whenFree
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** The tabs of Tasks: what is to do, the plans, and what is finished. [lists] are the web's seven lists; those that share a page are headings on it ([Todo], [ARCHIVED]). */
private class TaskTab(val label: String, val icon: ImageVector, val lists: List<String>)

private val TABS = listOf(
    TaskTab("To do", Icons.Outlined.CheckBox, listOf(Inbox.TAB_ACTIVE, Inbox.TAB_INBOX, Inbox.TAB_WAITING, Inbox.TAB_SOMEDAY)),
    TaskTab("Plans", Icons.Outlined.Map, listOf(Inbox.TAB_PLANS)),
    TaskTab("Done", Icons.Outlined.TaskAlt, listOf(Inbox.TAB_DONE, Inbox.TAB_ARCHIVED)),
)
private const val ARCHIVED = "Archived"
/** Tasks under one heading; the finished ones have none. [list] is what the rows behave like. */
private class TaskGroup(val title: String?, val list: String, val tasks: List<Task>)
/** Stands for the page of the hidden tasks where an open area has its id. */
private const val HIDDEN = "/hidden"
private val SORTS = listOf("date" to "Date", "importance" to "Importance")

/**
 * The Tasks tab (Tasks.tsx): list tabs, search / filters / sort, task rows, Plans, and the area page.
 * [focus] is one of [Inbox.TASK_TABS], "area:<id>" (filters by that area) or a task id (opens the task).
 * [initialTab] and [openArea] only set where the screen starts (previews and screenshots).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(focus: String?, initialTab: String? = null, openArea: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    var tab by rememberSaveable { mutableStateOf(pageOf(initialTab ?: focus?.takeIf { it in Inbox.TASK_TABS } ?: Inbox.TAB_ACTIVE)) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var plan by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf(openArea ?: if (focus?.startsWith("area:") == true) focus.substring(5) else null) }
    var areaOpen by rememberSaveable { mutableStateOf(openArea != null) }
    var sort by rememberSaveable { mutableStateOf("date") }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val stepsOpen = remember { mutableStateListOf<String>() }
    // the headings that are folded, and the one a link or the search asked for
    var folded by rememberSaveable { mutableStateOf(Todo.entries.filter { it.closed }.map { it.title } + ARCHIVED) }
    var jump by remember { mutableStateOf<String?>(null) }
    fun openList(list: String) {
        tab = pageOf(list); areaOpen = false
        headingOf(list)?.let { folded = folded - it; jump = it }
    }
    LaunchedEffect(Unit) { if (initialTab != null) openList(initialTab) }

    OnFocus(focus) { f ->
        AppLock.hiddenAt = null
        when {
            f in Inbox.TASK_TABS -> openList(f)
            f.startsWith("area:") -> { area = f.substring(5); areaOpen = false }
            else -> app.seen.tasks.find { it.id == f }?.let { editId = it.id }
        }
    }

    val tags = Search.allTags(state)
    val paused = state.plans.filter { it.paused }.map { it.id }.toSet()
    val areaChips = Areas.visibleAreas(state).filter { a -> state.tasks.any { it.areaId == a.id } }
    val groups = remember(state.tasks, state.goals, tab, plan, cat, area, tag, q, sort, ref) {
        val needle = q.lowercase()
        val base = TABS.first { tab in it.lists }.lists.flatMap { Inbox.listFor(it, state.tasks) }.distinctBy { it.id }
            .filter { plan.isEmpty() || it.planId == plan }
            .filter { cat == null || it.categoryId == cat }
            .filter { area == null || it.areaId == area }
            .filter { tag == null || it.tags?.contains(tag) == true }
            .filter { needle.isEmpty() || "${it.title} ${it.notes ?: ""} ${(it.tags ?: emptyList()).joinToString(" ")}".lowercase().contains(needle) }
        val byImportance = tab == Inbox.TAB_ACTIVE && sort == "importance"
        val scores = if (byImportance) base.associate { it.id to Critical.scoreTask(it, state, ref).score } else emptyMap()
        val sorted = base.sortedWith { a, b ->
            val d = if (byImportance) (scores[b.id] ?: 0) - (scores[a.id] ?: 0) else 0
            if (d != 0) d else JsCompat.localeCompare(a.dueDate ?: "9999", b.dueDate ?: "9999")
        }
        if (tab == Inbox.TAB_ACTIVE) Inbox.todo(sorted, ref).map { (h, tasks) -> TaskGroup(h.title, h.list, tasks) }
        else listOf(TaskGroup(null, Inbox.TAB_DONE, Inbox.listFor(Inbox.TAB_DONE, sorted)), TaskGroup(ARCHIVED, Inbox.TAB_ARCHIVED, Inbox.listFor(Inbox.TAB_ARCHIVED, sorted))).filter { it.tasks.isNotEmpty() }
    }
    val offers = calendarOffers()
    val nFilters = listOf(cat != null, plan.isNotEmpty(), area != null, tag != null).count { it }
    val narrowed = nFilters > 0 || q.isNotEmpty()
    val hideTools = groups.isEmpty() && !narrowed
    val crit = if (tab == Inbox.TAB_ACTIVE) Critical.criticalTasks(state, ref).associate { it.task.id to it.reasons.firstOrNull() } else emptyMap()
    fun areaLabel(t: Task): String =
        (if (!t.areaId.isNullOrEmpty()) areaChips.find { it.id == t.areaId }?.name else null) ?: state.categories.find { it.id == t.categoryId }?.name ?: ""


    PageFade(if (AppLock.hiddenAt == HiddenAt.TASKS) HIDDEN else area.takeIf { areaOpen }) { atArea ->
    if (atArea == HIDDEN) { HiddenPage(HiddenAt.TASKS, PageMaxWidth); return@PageFade }
    val inArea = atArea != null
    GlassPage(tab, header = {
        PageHeader(
            if (inArea) state.lifeAreas.find { it.id == atArea }?.name ?: "Tasks" else "Tasks",
            if (tab == Inbox.TAB_PLANS && !inArea) "Import schedule" else "New task",
            { app.add = if (tab == Inbox.TAB_PLANS && !inArea) AddKind.IMPORT else AddKind.TASK },
            onBack = if (inArea) ({ areaOpen = false }) else null, width = PageMaxWidth, extra = if (inArea) null else ({ HiddenButton(HiddenAt.TASKS) }),
        )
        if (!inArea) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            OverflowTabs(
                TABS.map { it.lists.first() to it.label }, tab, { tab = it }, Modifier.widthIn(max = PageMaxWidth).padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs),
                icons = TABS.associate { it.lists.first() to it.icon }, tight = true,
            )
        }
    }) { at, pad ->
        if (atArea != null) {
            Box(Modifier.widthIn(max = PageMaxWidth).align(Alignment.TopCenter)) { AreaPage(atArea, onBack = { areaOpen = false }, pad = pad) }
        } else {
            // the list that fades out keeps its own rows
            val groups = kept(at == tab, groups)
            val narrowed = kept(at == tab, narrowed)
            val hideTools = kept(at == tab, hideTools)
            val rows = rememberLazyListState()
            // a line of text across a very wide window is hard to follow
            val columns = pageColumns().coerceAtMost(2)
            ScrollBar(rows)
            // looking for a word looks under the closed headings as well
            fun open(g: TaskGroup) = g.title == null || narrowed || g.title !in folded
            LaunchedEffect(jump) { if (at == tab) jump?.let { rows.scrollToKey("head-$it"); jump = null } }
            LazyColumn(
                Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter), rows,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                if (at != Inbox.TAB_PLANS && !hideTools) {
                    item("tools") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            // on a computer the buttons stay beside a field of a usual length
                            Box(Modifier.weight(1f)) { LTextField(q, { q = it }, Modifier.widthIn(min = 96.dp, max = if (IS_COMPUTER) 420.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth(), placeholder = "Search tasks", description = "Search tasks") }
                            FiltersButton(nFilters) { filtering = true }
                            if (at == Inbox.TAB_ACTIVE) MoreMenu("More task actions", listOf(
                                MoreItem("From template", Icons.Outlined.ContentCopy, { app.add = AddKind.TEMPLATE }),
                                MoreItem("Import schedule", Icons.Outlined.UploadFile, { app.add = AddKind.IMPORT }),
                                MoreItem("Auto-plan", Icons.Outlined.AutoAwesome, { app.modal = ShellModal.AutoPlan() }),
                                MoreItem("Export", Icons.Outlined.Download, { exporting = true }),
                            ), glass = true)
                        }
                    }
                    if (nFilters > 0) item("chips") {
                        FlowRow(Modifier.fillMaxWidth().semantics { contentDescription = "Active filters" }, horizontalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                            Text("Only", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
                            if (cat != null) { val n = state.categories.find { it.id == cat }?.name ?: "Category"; RemovableChip(n, "Remove category filter $n") { cat = null } }
                            if (plan.isNotEmpty()) RemovableChip(state.plans.find { it.id == plan }?.name ?: "Plan", "Remove plan filter") { plan = "" }
                            if (area != null) RemovableChip(areaChips.find { it.id == area }?.name ?: "Area", "Remove area filter") { area = null; areaOpen = false }
                            if (tag != null) RemovableChip("#$tag", "Remove tag filter $tag") { tag = null }
                            GhostButton("Clear", { cat = null; plan = ""; area = null; areaOpen = false; tag = null })
                        }
                    }
                }
                if (at == Inbox.TAB_ACTIVE && !narrowed) offerItems(offers, app, OFFERS !in folded) { folded = if (OFFERS in folded) folded - OFFERS else folded + OFFERS }
                if (at == Inbox.TAB_PLANS) plansItems(state, { app.add = AddKind.IMPORT })
                else if (groups.isEmpty()) item("empty") {
                    if (narrowed) EmptyState("Nothing matches", "Try another word or fewer filters.", actionLabel = "Clear", onAction = { q = ""; cat = null; plan = ""; area = null; tag = null }, icon = Icons.Outlined.Search)
                    else TabEmpty(at) { app.add = AddKind.TASK }
                } else for (g in groups) {
                    if (g.title != null) item("head-${g.title}", contentType = "head") { FoldHeader(g.title, g.tasks.size, open(g), Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) { folded = if (g.title in folded) folded - g.title else folded + g.title } }
                    if (open(g)) items(g.tasks.chunked(columns), key = { it[0].id }, contentType = { "task" }) { line -> Columns(line, columns) { t -> androidx.compose.runtime.key(t.id) {
                    // rows below one that left slide up; nothing fades, the row does that itself
                    Box(if (columns == 1) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null) else Modifier) { TaskRow(
                        t, g.list, state, ref, paused = !t.planId.isNullOrEmpty() && t.planId in paused, critReason = crit[t.id]?.takeIf { it != "High" }, isCrit = crit.containsKey(t.id),
                        areaLabel = areaLabel(t), stepsOpen = t.id in stepsOpen, onToggleSteps = { if (t.id in stepsOpen) stepsOpen.remove(t.id) else stepsOpen.add(t.id) },
                        onOpen = { editId = t.id }, underHeading = true,
                        onDone = { app.finishAsking(t) },
                    ) }
                } } }
                }
            }
        }
    }
    }

    state.tasks.find { it.id == editId }?.let { TaskForm(it, { editId = null }) }
    if (exporting) TaskListPdfDialog { exporting = false }
    if (filtering) FilterSheet(
        tab, cat, { cat = it }, plan, { plan = it }, sort, { sort = it }, tag, { tag = it }, area, { area = it },
        onOpenArea = { filtering = false; areaOpen = true },
        onClear = { cat = null; plan = ""; area = null; areaOpen = false; tag = null }, onClose = { filtering = false },
    )
}

/** The page of Tasks a list stands on, called after its first list. */
private fun pageOf(list: String) = TABS.first { list in it.lists }.lists.first()

/** The heading a link to a list opens; null when the list is the page itself. */
private fun headingOf(list: String): String? = when (list) {
    Inbox.TAB_INBOX -> Todo.SORT.title; Inbox.TAB_WAITING -> Todo.WAITING.title; Inbox.TAB_SOMEDAY -> Todo.SOMEDAY.title; Inbox.TAB_ARCHIVED -> ARCHIVED
    else -> null
}

/** The round Filters button with a count badge. */
@Composable
private fun FiltersButton(n: Int, onClick: () -> Unit) = GlassIconButton(Icons.Outlined.FilterList, if (n > 0) "Filters, $n set" else "Filters", onClick, badge = if (n > 0) ({
    Box(Modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(Lc.accent), contentAlignment = Alignment.Center) {
        Text("$n", style = MaterialTheme.typography.labelSmall, color = Lc.onAccent, modifier = Modifier.padding(horizontal = 5.dp))
    }
}) else null)

/** "Filter and sort": what is used often, and the rest under "More filters". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    tab: String, cat: String?, setCat: (String?) -> Unit, plan: String, setPlan: (String) -> Unit, sort: String, setSort: (String) -> Unit,
    tag: String?, setTag: (String?) -> Unit, area: String?, setArea: (String?) -> Unit, onOpenArea: () -> Unit, onClear: () -> Unit, onClose: () -> Unit,
) {
    val state = appState()
    val tags = Search.allTags(state)
    val areaChips = Areas.visibleAreas(state).filter { a -> state.tasks.any { it.areaId == a.id } }
    val n = listOf(cat != null, plan.isNotEmpty(), area != null, tag != null).count { it }
    var more by remember { mutableStateOf(plan.isNotEmpty() || tag != null) }
    TSheet("Filter and sort", onClose, footer = {
        if (n > 0) GhostButton("Clear filters", onClear)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        PrimaryButton("Done", onClose)
    }) {
        if (tab == Inbox.TAB_ACTIVE) Field("Sort") { Segmented(SORTS, sort, setSort) }
        if (areaChips.isNotEmpty()) Field("Area") {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    TChip("All", area == null, { setArea(null) })
                    for (a in areaChips) TChip(a.name, area == a.id, { setArea(if (area == a.id) null else a.id) }, dot = parseHexColor(a.color))
                }
                if (area != null) GhostButton("Open area", onOpenArea)
            }
        }
        if (cat != null || state.tasks.any { !it.categoryId.isNullOrEmpty() }) SelectField(listOf("" to "All categories") + state.categories.map { it.id to it.name }, cat ?: "", { setCat(it.ifEmpty { null }) }, label = "Category", placeholder = "All categories", sheetTitle = "Filter by category")
        if (state.plans.isNotEmpty() || tags.isNotEmpty()) MoreDetails(more, { more = it }, "More filters", sub = listOfNotNull("Plan".takeIf { state.plans.isNotEmpty() }, "Tag".takeIf { tags.isNotEmpty() }).joinToString(", ")) {
            if (state.plans.isNotEmpty()) SelectField(listOf("" to "All plans") + state.plans.map { it.id to it.name }, plan, setPlan, label = "Plan", placeholder = "All plans")
            if (tags.isNotEmpty()) Field("Tag") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    for (g in tags.take(14)) TChip("#${g.tag}", tag == g.tag, { setTag(if (tag == g.tag) null else g.tag) })
                }
            }
        }
    }
}
