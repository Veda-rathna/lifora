package com.lifora.app.ui.tasks

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lifora.app.domain.Block
import com.lifora.app.domain.Clash
import com.lifora.app.domain.Col
import com.lifora.app.domain.Dates
import com.lifora.app.domain.EditRow
import com.lifora.app.domain.Ids
import com.lifora.app.domain.ImportOptions
import com.lifora.app.domain.JsRegex
import com.lifora.app.domain.PlanImport
import com.lifora.app.domain.PlanSwitches
import com.lifora.app.domain.Resolved
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.domain.TableRows
import com.lifora.app.model.Plan
import com.lifora.app.model.Task
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.add.Grid2List
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FENCES = JsRegex.re("^```[a-z]*\\n?|```\\s*$", "im")
private val FILE_EXT = Regex("\\.(csv|xlsx|xlsm|txt)$", RegexOption.IGNORE_CASE)
private val REPEATS = listOf("" to "none", "daily" to "daily", "weekly" to "weekly", "weekdays" to "weekdays", "weekends" to "weekends")

private data class Switches(val loop: Boolean, val repeatsOn: Boolean, val cycleDays: Int)

/** A plan-shaped stand-in for a row, so clash checks see the same repeats the import will create. */
private fun rowTask(r: Resolved, sw: Switches): Task {
    val t = Task(id = r.id, title = r.title.ifEmpty { "Untitled" }, dueDate = r.date, dueTime = r.time, durationMin = r.durationMin, createdAt = "", planRepeat = r.repeat, reminders = emptyList())
    val plan = Plan(id = "", name = "", startDate = "", loop = sw.loop, cycleDays = sw.cycleDays, repeatsOn = sw.repeatsOn, paused = false, createdAt = "")
    return t.copy(recurrence = ScheduleRules.planRecurrence(plan, t))
}

/**
 * "Import a schedule" then "Check and edit before importing" (Plans.tsx ImportPlan).
 * Step 1 reads a CSV / Excel file or pasted text; step 2 lets you edit every row, bulk edit, and import.
 * [startWithSample] opens step 2 with the sample plan already read (previews and screenshots).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPlan(onClose: () -> Unit, startWithSample: Boolean = false) {
    val app = LocalApp.current
    val state = appState()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ref = Dates.today()
    val saveCsv = rememberFileSaver("text/csv")
    var rows by remember { mutableStateOf<List<EditRow>>(emptyList()) }
    var past by remember { mutableStateOf<List<List<EditRow>>>(emptyList()) }
    var future by remember { mutableStateOf<List<List<EditRow>>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var o by remember { mutableStateOf(PlanImport.defaultOptions(ref).copy(defaultDuration = state.settings.defaultDurationMin ?: 60)) }
    var loop by remember { mutableStateOf(false) }
    var repeatsOn by remember { mutableStateOf(true) }
    var cycle by remember { mutableStateOf<Int?>(null) }
    var sel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var open by remember { mutableStateOf<Set<String>>(emptySet()) }
    var paste by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var promptOpen by remember { mutableStateOf(false) }
    val widePhone = LocalConfiguration.current.screenWidthDp >= 700
    var bulkOpen by remember { mutableStateOf(widePhone) }
    var bulkCol by remember { mutableStateOf(Col.TIME) }
    var bulkVal by remember { mutableStateOf("") }
    var shiftD by remember { mutableStateOf(1) }
    var shiftH by remember { mutableStateOf("0") }
    var frCol by remember { mutableStateOf<Col?>(null) }
    var find by remember { mutableStateOf("") }
    var repl by remember { mutableStateOf("") }
    var askClash by remember { mutableStateOf(false) }

    fun setRows(next: List<EditRow>, record: Boolean = true) {
        if (record && next != rows) { past = past.takeLast(80) + listOf(rows); future = emptyList() }
        rows = next
    }
    fun undo() { if (past.isEmpty()) return; future = listOf(rows) + future; rows = past.last(); past = past.dropLast(1) }
    fun redo() { if (future.isEmpty()) return; past = past + listOf(rows); rows = future.first(); future = future.drop(1) }

    fun accept(t: TableRows, fname: String? = null) {
        if (t.rows.isEmpty()) { err = "No rows found. The first row should be the column names, e.g. title, day, time."; return }
        err = ""
        rows = t.rows; past = emptyList(); future = emptyList(); sel = emptySet(); loaded = true
        open = t.rows.take(1).map { it.id }.toSet()
        if (fname != null && name.isEmpty()) name = fname.replace(FILE_EXT, "").replace(Regex("[_-]+"), " ")
        val unknown = t.headers.filterIndexed { i, h -> h.isNotEmpty() && t.mapped.getOrNull(i) == null }
        note = "Read ${t.rows.size} rows${if (fname != null) " from $fname" else ""}.${if (unknown.isNotEmpty()) " Columns added to notes: ${unknown.joinToString(", ")}." else ""}"
        o = o.copy(deadlineMode = if (Col.DEADLINE in t.mapped) "column" else "off")
    }
    fun load(table: List<List<String>>) = accept(PlanImport.tableToRows(table))

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.scope.launch {
            try {
                val (fname, bytes) = withContext(Dispatchers.IO) {
                    var n = "file"
                    ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) n = c.getString(i) ?: n }
                    }
                    n to (ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0))
                }
                accept(PlanImport.readFileToRows(fname, bytes), fname)
            } catch (e: Exception) { err = e.message?.takeIf { it.isNotEmpty() } ?: "Could not read that file." }
        }
    }
    if (startWithSample && !loaded && rows.isEmpty()) androidx.compose.runtime.LaunchedEffect(Unit) { load(PlanImport.parseCSV(PlanImport.TEMPLATE_CSV)) }

    if (!loaded) {
        TSheet("Import a schedule", onClose) {
            Text("Bring a plan from a CSV or Excel file, for example a DSA prep schedule from ChatGPT or Claude. You can check and change everything before anything is saved.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Lc.panel2).border(BorderStroke(1.dp, Lc.line2), RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { picker.launch("*/*") }.heightIn(min = 96.dp).padding(Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.Description, null, Modifier.size(28.dp), tint = Lc.muted)
                Text("Choose a CSV or Excel (.xlsx) file", style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (err.isNotEmpty()) Text(err, style = MaterialTheme.typography.bodyMedium, color = Lc.bad)
            Grid2List(listOf(
                { WrapButton("Copy prompt for ChatGPT / Claude", { clipboard.setText(AnnotatedString(PlanImport.AI_PROMPT)); app.toast("Prompt copied. Paste it into ChatGPT or Claude.") }, Icons.Outlined.ContentCopy, Modifier.fillMaxWidth()) },
                { WrapButton("Download template CSV", { saveCsv("lifora-plan-template.csv", PlanImport.TEMPLATE_CSV.toByteArray()) }, Icons.Outlined.Download, Modifier.fillMaxWidth()) },
            ))
            MoreDetails(promptOpen, { promptOpen = it }, label = "See the prompt") {
                Text(PlanImport.AI_PROMPT, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lc.panel2).padding(Space.md), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            LTextField(
                paste, { paste = it }, label = "Or paste CSV text", hint = "Paste what the AI replied, including the header row.", singleLine = false, minLines = 5,
                placeholder = "title,day,time,duration_min,deadline,repeat,category,notes\nArrays,1,07:00,90,23:00,none,DSA,",
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                PrimaryButton("Preview pasted rows", { load(PlanImport.parseCSV(FENCES.replace(paste, ""))) }, enabled = paste.isNotBlank())
                GhostButton("Try the sample DSA plan", { load(PlanImport.parseCSV(PlanImport.TEMPLATE_CSV)) })
                GhostButton("Start blank", { val r = PlanImport.blankRow(day = "1"); rows = listOf(r); open = setOf(r.id); loaded = true })
            }
        }
        return
    }

    // ---------- step 2 ----------
    val resolved = remember(rows, o) { rows.map { PlanImport.resolveRow(it, o) } }
    val byId = remember(resolved) { resolved.associateBy { it.id } }
    val skipped = rows.filter { it.skip }.map { it.id }.toSet()
    val live = resolved.filter { it.id !in skipped }
    val cycleDays = cycle ?: PlanImport.planCycleDays(live.filter { it.date != null }.map { it.date!! })
    val sw = Switches(loop, repeatsOn, cycleDays)
    val dflt = state.settings.defaultDurationMin ?: 60
    val liveKey = live.joinToString("|") { "${it.id}${it.date}${it.time}${it.durationMin}${it.repeat}${it.ok}" }
    val clashes: Map<String, List<Clash>> = remember(liveKey, loop, repeatsOn, cycleDays, state.tasks, state.habits) {
        val dates = live.filter { it.date != null }.map { it.date!! }.sorted()
        val out = LinkedHashMap<String, List<Clash>>()
        if (dates.isNotEmpty()) {
            val from = if (dates.first() < ref) dates.first() else ref
            val to = Dates.addDays(dates.last(), ScheduleRules.HORIZON_DAYS)
            val existing = ScheduleRules.stateBlocks(state, from, to)
            val mine = LinkedHashMap<String, List<Block>>()
            for (r in live) if (r.ok && r.date != null && r.time != null) mine[r.id] = ScheduleRules.taskBlocks(rowTask(r, sw), from, to, dflt)
            val all = mine.values.flatten()
            for ((id, bs) in mine) {
                val c = ScheduleRules.findClashes(bs, existing + all.filter { it.taskId != id })
                if (c.isNotEmpty()) out[id] = c
            }
        }
        out
    }
    val bad = live.filter { !it.ok }
    val good = live.filter { it.ok }
    val cats = rows.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct()
    val allSel = rows.isNotEmpty() && rows.all { it.id in sel }
    val target: Set<String> = if (sel.isNotEmpty()) sel else rows.map { it.id }.toSet()
    val clashCount = clashes.keys.count { byId[it]?.ok == true }

    fun move(dir: Int) {
        val out = rows.toMutableList()
        val idx = out.indices.filter { out[it].id in sel }.let { if (dir == 1) it.reversed() else it }
        for (i in idx) { val j = i + dir; if (j < 0 || j >= out.size || out[j].id in sel) continue; val x = out[i]; out[i] = out[j]; out[j] = x }
        setRows(out)
    }

    fun doImport(moveClashing: Boolean) {
        val built = PlanImport.buildPlan(name, good, o, state.categories, PlanSwitches(loop, repeatsOn, cycleDays), ref)
        var tasks = built.tasks
        if (moveClashing) {
            val to = Dates.addDays(tasks.mapNotNull { it.dueDate }.sorted().lastOrNull() ?: ref, ScheduleRules.HORIZON_DAYS)
            val placed = ArrayList<Block>()
            val ids = clashes.keys
            val order = good.map { it.id }
            tasks = tasks.mapIndexed { i, t0 ->
                var t = t0
                if (!t.dueTime.isNullOrEmpty() && order.getOrNull(i) in ids) {
                    val slot = ScheduleRules.nextFreeSlot(state, t, ref, placed)
                    if (slot != null) t = t.copy(dueDate = slot.date, dueTime = slot.time)
                }
                placed += ScheduleRules.taskBlocks(t, ref, to, dflt)
                t
            }
        }
        app.update { st -> st.copy(plans = st.plans + built.plan, categories = st.categories + built.newCats, tasks = tasks + st.tasks) }
        app.toast("Plan \u201c${built.plan.name}\u201d added with ${tasks.size} items")
        onClose()
        app.go(Tab.TASKS, "plans")
    }

    TSheet("Check and edit before importing", onClose, footer = {
        GhostButton("Back", { loaded = false; rows = emptyList() })
        Spacer(Modifier.weight(1f))
        Text(
            buildAnnotatedString {
                append("${good.size} ready")
                if (bad.isNotEmpty()) withStyle(SpanStyle(color = Lc.bad, fontWeight = FontWeight.Bold)) { append(" \u00b7 ${bad.size} need fixing") }
                if (clashCount > 0) withStyle(SpanStyle(color = Lc.warn, fontWeight = FontWeight.Bold)) { append(" \u00b7 $clashCount clash") }
            },
            style = MaterialTheme.typography.bodySmall,
        )
        PrimaryButton("Import ${good.size} items", { if (bad.isEmpty() && good.isNotEmpty()) { if (good.any { it.id in clashes }) askClash = true else doImport(false) } }, enabled = bad.isEmpty() && good.isNotEmpty())
    }) {
        if (note.isNotEmpty()) Note(note)
        Grid2List(listOf(
            { LTextField(name, { name = it }, label = "Plan name", placeholder = "e.g. DSA placement prep") },
            { DateField(o.startDate, { v -> if (v != null) o = o.copy(startDate = v) }, label = "Start date", hint = "Day 1 falls on this date") },
            { TimeField(o.defaultTime.ifEmpty { null }, { v -> o = o.copy(defaultTime = v ?: "") }, label = "Default time", hint = "For rows with no time. Empty = any time", optional = true) },
            { DurationField(o.defaultDuration, { v -> o = o.copy(defaultDuration = v ?: 60) }, label = "Default length", start = o.defaultTime.ifEmpty { null }) },
            {
                SelectField(
                    listOf("off" to "Off, no deadlines", "column" to "Only rows that give one", "default" to "Every row (default below if empty)"),
                    o.deadlineMode, { o = o.copy(deadlineMode = it) }, label = "Deadlines",
                )
            },
        ))
        if (o.deadlineMode == "default") Field("Default deadline", hint = "Days after the task day, and time") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                NumberField(o.deadlineDays, { v -> o = o.copy(deadlineDays = v ?: 0) }, label = "Days after", min = 0, max = 60, unit = "days")
                TimeField(o.deadlineTime.ifEmpty { null }, { v -> if (v != null) o = o.copy(deadlineTime = v) }, label = null)
            }
        }
        Column {
            CheckRow("Use row repeats (daily, weekly\u2026)", repeatsOn, { repeatsOn = it })
            CheckRow("Loop the whole plan when it ends", loop, { loop = it })
            if (loop) Row(Modifier.padding(start = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("restart every", style = MaterialTheme.typography.bodyMedium)
                NumberField(cycleDays, { v -> cycle = v ?: 7 }, Modifier.weight(1f), label = "Restart every how many days", min = 1, max = 366, unit = "days")
            }
        }

        MoreDetails(bulkOpen, { bulkOpen = it }, label = "Bulk edit tools") {
            Text("select, set, shift, find, rows, undo", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            BulkGroup("Select") {
                GhostButton(if (allSel) "None" else "All", { sel = if (allSel) emptySet() else rows.map { it.id }.toSet() })
                if (cats.isNotEmpty()) SelectField(
                    listOf("" to "By category\u2026") + cats.map { it to it }, "", { v -> if (v.isNotEmpty()) sel = rows.filter { it.category.trim() == v }.map { it.id }.toSet() },
                    Modifier.width(190.dp), placeholder = "By category\u2026", sheetTitle = "Select by category",
                )
                Text(if (sel.isNotEmpty()) "${sel.size} selected" else "Actions apply to all rows", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            BulkGroup("Set") {
                SelectField(PlanImport.COLS.map { it.key.key to it.label }, bulkCol.key, { k -> bulkCol = Col.entries.first { it.key == k } }, Modifier.width(140.dp), sheetTitle = "Column")
                LTextField(bulkVal, { bulkVal = it }, Modifier.width(180.dp), placeholder = PlanImport.COLS.first { it.key == bulkCol }.hint ?: "value", description = "Value")
                GhostButton("Apply", { setRows(rows.map { if (it.id in target) it.with(bulkCol, bulkVal) else it }) })
            }
            BulkGroup("Shift") {
                NumberField(shiftD, { shiftD = it ?: 0 }, Modifier.width(210.dp), label = "Days", min = -365, max = 365, unit = "days")
                LTextField(shiftH, { shiftH = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, Modifier.width(120.dp), suffix = "hours", description = "Hours",
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                GhostButton("Shift", { setRows(PlanImport.shiftRows(rows, target, shiftD, shiftH.toDoubleOrNull() ?: 0.0, o)) })
            }
            BulkGroup("Find") {
                SelectField(listOf("all" to "All columns") + PlanImport.COLS.map { it.key.key to it.label }, frCol?.key ?: "all", { k -> frCol = Col.entries.firstOrNull { it.key == k } }, Modifier.width(160.dp), sheetTitle = "Column")
                LTextField(find, { find = it }, Modifier.width(150.dp), placeholder = "find", description = "Find")
                LTextField(repl, { repl = it }, Modifier.width(150.dp), placeholder = "replace with", description = "Replace with")
                GhostButton("Replace", {
                    val r = PlanImport.findReplace(rows, frCol, find, repl, sel)
                    setRows(r.rows); app.toast("${r.count} replaced")
                }, enabled = find.isNotEmpty())
            }
            BulkGroup(null) {
                GhostButton("+ Row", { val r = PlanImport.blankRow(day = (rows.size + 1).toString()); setRows(rows + r); open = open + r.id })
                GhostButton("Duplicate", { setRows(rows.flatMap { if (it.id in sel) listOf(it, it.copy(id = Ids.uid())) else listOf(it) }) }, enabled = sel.isNotEmpty())
                GhostButton("Move up", { move(-1) }, enabled = sel.isNotEmpty())
                GhostButton("Move down", { move(1) }, enabled = sel.isNotEmpty())
                GhostButton("Skip / unskip", { setRows(rows.map { if (it.id in sel) it.copy(skip = !it.skip) else it }) }, enabled = sel.isNotEmpty())
                GhostButton("Delete", { setRows(rows.filter { it.id !in sel }); sel = emptySet() }, enabled = sel.isNotEmpty(), danger = true)
                if (bad.isNotEmpty()) GhostButton("Skip ${bad.size} invalid", { setRows(rows.map { if (byId[it.id]?.ok == true) it else it.copy(skip = true) }) })
                GhostButton("Undo", { undo() }, enabled = past.isNotEmpty())
                GhostButton("Redo", { redo() }, enabled = future.isNotEmpty())
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            rows.forEachIndexed { i, r ->
                val res = byId.getValue(r.id)
                val cl = if (!r.skip && res.ok) clashes[r.id] else null
                val isOpen = r.id in open
                ImportRowCard(
                    i, r, res, cl, o, isOpen, r.id in sel,
                    onSel = { sel = if (r.id in sel) sel - r.id else sel + r.id },
                    onToggle = { open = if (r.id in open) open - r.id else open + r.id },
                    onEdit = { c, v -> setRows(rows.map { if (it.id == r.id) it.with(c, v) else it }) },
                )
            }
            if (rows.isEmpty()) Text("No rows. Use + Row to add one.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
    }
    if (askClash && clashes.values.any { it.isNotEmpty() }) {
        val n = good.count { it.id in clashes }
        MultiClashDialog(n, ScheduleRules.describeClash(clashes.values.first { it.isNotEmpty() }.first()),
            onKeep = { askClash = false; doImport(false) }, onMove = { askClash = false; doImport(true) }, onCancel = { askClash = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkGroup(label: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = Lc.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) { content() }
    }
}

/** One row of the schedule being checked: summary line, Check status, and its fields when open. */
@Composable
private fun ImportRowCard(
    i: Int, r: EditRow, res: Resolved, clash: List<Clash>?, o: ImportOptions, open: Boolean, selected: Boolean,
    onSel: () -> Unit, onToggle: () -> Unit, onEdit: (Col, String) -> Unit,
) {
    val state = if (r.skip) "skip" else if (!res.ok) "bad" else if (clash != null) "clash" else "ok"
    val border = when (state) { "bad" -> Lc.bad; "clash" -> Lc.warn; else -> Lc.line }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel2).border(1.dp, border, RoundedCornerShape(14.dp)),
    ) {
        Row(Modifier.fillMaxWidth().padding(end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(selected, { onSel() }, modifier = Modifier.semantics { contentDescription = "Select row ${i + 1}" },
                colors = CheckboxDefaults.colors(checkedColor = Lc.accent, checkmarkColor = Lc.onAccent, uncheckedColor = Lc.muted))
            Column(Modifier.weight(1f).heightIn(min = Space.tap).clickable(role = Role.Button, onClick = onToggle).padding(vertical = Space.xs), verticalArrangement = Arrangement.Center) {
                Text("${i + 1}. ${r.title.ifEmpty { "Untitled" }}", style = MaterialTheme.typography.bodyLarge, maxLines = 2, color = if (r.skip) Lc.muted else Lc.ink)
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val (icon, color) = when (state) { "bad" -> Icons.Outlined.Close to Lc.bad; "clash" -> Icons.Outlined.WarningAmber to Lc.warn; "ok" -> Icons.Outlined.Check to Lc.ok; else -> null to Lc.muted }
                    if (icon != null) Icon(icon, null, Modifier.padding(top = 3.dp).size(14.dp), tint = color)
                    Text(
                        when (state) {
                            "skip" -> "Skipped"
                            "bad" -> res.errors.values.first()
                            "clash" -> "Clashes with ${ScheduleRules.describeClash(clash!![0])}${if (clash.size > 1) " +${clash.size - 1} more" else ""}"
                            else -> "${Dates.nice(res.date)}${if (res.time != null) " " + res.time else ""}${if (res.deadline != null) " \u00b7 by ${ScheduleRules.niceStamp(res.deadline)}" else ""}"
                        },
                        style = MaterialTheme.typography.bodySmall, color = color,
                    )
                }
            }
            androidx.compose.material3.IconButton(onToggle, Modifier.size(Space.tap)) {
                Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, contentDescription = if (open) "Hide row ${i + 1} fields" else "Edit row ${i + 1}", tint = Lc.muted)
            }
        }
        if (open) Column(Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, bottom = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            val cols = PlanImport.COLS
            fun field(c: Col): @Composable () -> Unit = {
                val spec = cols.first { it.key == c }
                if (c == Col.REPEAT) {
                    val opts = if (r.repeat !in REPEATS.map { it.first }) listOf(r.repeat to r.repeat) + REPEATS else REPEATS
                    SelectField(opts, r.repeat, { onEdit(c, it) }, label = spec.label, error = if (!r.skip) res.errors[c] else null, placeholder = "none")
                } else LTextField(
                    r[c], { onEdit(c, it) }, label = spec.label, hint = spec.hint, error = if (!r.skip) res.errors[c] else null,
                    placeholder = if (c == Col.DATE && res.date != null && r.date.isEmpty()) res.date else if (c == Col.TIME && o.defaultTime.isNotEmpty()) o.defaultTime else "",
                )
            }
            field(Col.TITLE)()
            Grid2List(listOf(Col.DAY, Col.DATE, Col.TIME, Col.DURATION, Col.DEADLINE, Col.REPEAT, Col.CATEGORY, Col.NOTES).map { field(it) })
        }
    }
}

/** "N items clash with your schedule": keep both, move to the next free slot, or cancel. */
@Composable
private fun MultiClashDialog(count: Int, sample: String, onKeep: () -> Unit, onMove: () -> Unit, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = RoundedCornerShape(24.dp), color = Lc.panel2, contentColor = Lc.ink) {
            Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(22.dp), tint = Lc.warn)
                    Text("$count item${if (count > 1) "s" else ""} clash with your schedule", style = MaterialTheme.typography.titleMedium)
                }
                Text("Overlaps $sample.", style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    PrimaryButton("Move to next free slot", onMove)
                    GhostButton("Keep both", onKeep)
                    GhostButton("Cancel", onCancel)
                }
            }
        }
    }
}
