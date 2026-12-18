package com.lifora.app.ui.tasks

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Dates
import com.lifora.app.domain.PlanImport
import com.lifora.app.model.Plan
import com.lifora.app.model.State
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** Asks where to save, then writes [bytes]. Call the returned function with a suggested file name and the content. */
@Composable
internal fun rememberFileSaver(mime: String): (String, ByteArray) -> Unit {
    val ctx = LocalContext.current
    val app = LocalApp.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val b = pending
        pending = null
        if (uri != null && b != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(b) } != null }.getOrDefault(false)
            if (!ok) app.toast("Could not save the file")
        }
    }
    return { name, bytes -> pending = bytes; launcher.launch(name) }
}

/** The Plans sub-tab: intro line, then the plan cards (or the empty tip). */
internal fun LazyListScope.plansItems(state: State, onImport: () -> Unit) {
    item("plans-intro") {
        Text(
            "Plans are schedules you import from CSV or Excel. Their items show up in Tasks and Home, and missed ones stay overdue until you do them.",
            style = MaterialTheme.typography.bodySmall, color = Lc.muted,
        )
    }
    if (state.plans.isEmpty()) item("plans-empty") { TipEmpty("tasks-plans", onImport) }
    else items(state.plans, key = { it.id }) { PlanCard(it, state) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanCard(plan: Plan, state: State) {
    val app = LocalApp.current
    val ref = Dates.today()
    val tasks = state.tasks.filter { it.planId == plan.id }
    val p = PlanImport.planProgress(plan.id, state.tasks, ref)
    val dates = tasks.mapNotNull { it.dueDate?.takeIf { d -> d.isNotEmpty() } }.sorted()
    var shift by remember { mutableStateOf(1) }
    val save = rememberFileSaver("text/csv")
    fun setPlan(patch: (Plan) -> Plan) = app.update { st ->
        val x = patch(st.plans.first { it.id == plan.id })
        st.copy(plans = st.plans.map { if (it.id == plan.id) x else it }, tasks = PlanImport.applyPlanSwitches(x, st.tasks, ref))
    }
    LCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(plan.name, style = MaterialTheme.typography.titleMedium)
                    if (plan.paused) Pill("Paused")
                }
                Text(
                    (if (dates.isNotEmpty()) "${Dates.nice(dates.first())} \u2013 ${Dates.nice(dates.last())}" else "No dated items") + " \u00b7 ${tasks.size} items" +
                        (if (plan.loop) " \u00b7 loops every ${plan.cycleDays} days" else ""),
                    style = MaterialTheme.typography.bodySmall, color = Lc.muted,
                )
            }
            Text("${if (p.total > 0) Math.round(p.done.toDouble() / p.total * 100) else 0}%", style = MaterialTheme.typography.titleMedium)
        }
        ProgressBar(if (p.total > 0) p.done.toFloat() / p.total else 0f, color = if (p.overdue > 0) Lc.warn else Lc.ok, modifier = Modifier.padding(top = Space.md), description = "${p.done} of ${p.total} done")
        Row(Modifier.padding(top = Space.sm)) {
            Text("${p.done} of ${p.total} done", style = MaterialTheme.typography.bodySmall)
            if (p.overdue > 0) Text(" \u00b7 ${p.overdue} overdue", style = MaterialTheme.typography.bodySmall, color = Lc.bad, fontWeight = FontWeight.Bold)
        }
        CheckRow("Row repeats", plan.repeatsOn, { v -> setPlan { it.copy(repeatsOn = v) }; app.toast(if (v) "Row repeats on" else "Row repeats off") })
        CheckRow("Loop plan", plan.loop, { v -> setPlan { it.copy(loop = v) }; app.toast(if (v) "Plan will loop" else "Loop off") })
        if (plan.loop) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text("every", style = MaterialTheme.typography.bodyMedium)
            NumberField(plan.cycleDays, { v -> setPlan { it.copy(cycleDays = v ?: 7) } }, Modifier.weight(1f), label = "Loop every how many days", min = 1, max = 366, unit = "days")
        }
        FlowRow(Modifier.padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            SecondaryButton(
                if (plan.paused) "Resume" else "Pause",
                { setPlan { it.copy(paused = !it.paused) }; app.toast(if (plan.paused) "Plan resumed" else "Plan paused. Its reminders are hidden.") },
                icon = if (plan.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
            )
            SecondaryButton("Export CSV", {
                save(plan.name.replace(Regex("[^\\w-]+"), "_") + ".csv", PlanImport.exportPlanCSV(plan, state.tasks, state.categories).toByteArray())
            }, icon = Icons.Outlined.Download)
        }
        FlowRow(Modifier.padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.Bottom) {
            NumberField(shift, { shift = it ?: 0 }, Modifier.width(210.dp), label = "Days to shift", min = -365, max = 365, unit = "days")
            GhostButton("Shift days", {
                val n = shift
                if (n != 0) {
                    app.update { st -> st.copy(tasks = PlanImport.shiftPlan(plan.id, st.tasks, n)) }
                    app.toast("Open items moved ${if (n > 0) "later" else "earlier"} by ${Math.abs(n)} day${if (Math.abs(n) > 1) "s" else ""}")
                }
            })
            GhostButton("Delete plan", {
                app.scope.launch {
                    if (!app.ask("Delete the plan \u201c${plan.name}\u201d?", "Its ${tasks.size} items are deleted too. You can undo this right after.", ok = "Delete plan", danger = true)) return@launch
                    val snap = app.state
                    app.update { st ->
                        val gone = st.tasks.filter { it.planId == plan.id }.map { it.id }
                        var left = st.tasks.filter { it.planId != plan.id }
                        for (id in gone) left = Blocking.dropBlocker(left, id)
                        st.copy(plans = st.plans.filter { it.id != plan.id }, tasks = left)
                    }
                    app.toast("Plan deleted") { app.update { st -> st.copy(plans = snap.plans, tasks = snap.tasks) } }
                }
            }, danger = true)
        }
    }
}
