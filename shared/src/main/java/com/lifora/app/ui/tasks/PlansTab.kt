package com.lifora.app.ui.tasks

import com.lifora.app.ui.home.WorkloadMeter
import com.lifora.app.ui.home.HealthCard
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.components.MoveWall
import com.lifora.app.platform.rememberFileSave
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Dates
import com.lifora.app.domain.PlanImport
import com.lifora.app.model.Plan
import com.lifora.app.model.State
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.ProgressBar
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.launch

/** Asks where to save, then writes [bytes] and says so ([saved]). Call the returned function with a suggested file name and the content. */
@Composable
internal fun rememberFileSaver(mime: String, saved: () -> Unit = {}): (String, ByteArray) -> Unit {
    val app = LocalApp.current
    val ask = rememberFileSave(mime)
    return { name, bytes ->
        ask(name) { write ->
            if (write != null) {
                val ok = runCatching { write(bytes) }.isSuccess
                app.toast(if (ok) "File saved" else "Could not save the file")
                if (ok) saved()
            }
        }
    }
}

/** The Plans sub-tab: the plan cards (or the empty tip). */
internal fun LazyListScope.plansItems(state: State, onImport: () -> Unit) {
    if (state.plans.isEmpty()) item("plans-empty") { TipEmpty("tasks-plans", onImport) }
    else item("plans-wall") { MoveWall("plans", state.plans.map { p -> p.id to { PlanCard(p, state) } }, 1, gap = Space.sm) }
    // how full the days ahead are: the plans fill them, and only a week that is too full is said on Home as well
    if (state.plans.isNotEmpty() || state.tasks.any { !it.dueTime.isNullOrEmpty() && it.status == TaskStatus.ACTIVE }) {
        item("schedule") { SectionHeader("Your week") }
        item("workload") { WorkloadMeter() }
        item("health") { HealthCard() }
    }
}

/** "11 to 24 Dec", or "28 Dec to 3 Jan". */
private fun rangeText(from: String, to: String): String =
    if (from == to) Dates.nice(from) else if (from.take(7) == to.take(7)) "${from.substring(8).toInt()} to ${Dates.nice(to)}" else "${Dates.nice(from)} to ${Dates.nice(to)}"

/** One plan: name, percent, one line of facts and its bar. Everything else is in the menu. */
@Composable
internal fun PlanCard(plan: Plan, state: State) {
    val app = LocalApp.current
    val ref = Dates.today()
    val tasks = state.tasks.filter { it.planId == plan.id }
    val p = PlanImport.planProgress(plan.id, state.tasks, ref)
    val dates = tasks.mapNotNull { it.dueDate?.takeIf { d -> d.isNotEmpty() } }.sorted()
    var shifting by remember { mutableStateOf(false) }
    var looping by remember { mutableStateOf(false) }
    val save = rememberFileSaver("text/csv")
    fun setPlan(patch: (Plan) -> Plan) = app.update { st ->
        val x = patch(st.plans.find { it.id == plan.id } ?: return@update st) // deleted on another phone meanwhile
        st.copy(plans = st.plans.map { if (it.id == plan.id) x else it }, tasks = PlanImport.applyPlanSwitches(x, st.tasks, ref))
    }
    val count = "${p.done} of ${p.total} done" + if (p.overdue > 0) ", ${p.overdue} overdue" else ""
    ListRow(
        plan.name, amount = "${if (p.total > 0) Math.round(p.done.toDouble() / p.total * 100) else 0}%",
        meta = listOf(
            if (plan.paused) "Paused" else if (p.overdue > 0) "${p.overdue} overdue" else "${p.done} of ${p.total} done",
            if (dates.isNotEmpty()) rangeText(dates.first(), dates.last()) else "No dated items",
        ).joinToString(" \u00b7 "),
        metaColor = if (p.overdue > 0 && !plan.paused) Lc.bad else Color.Unspecified,
        trailing = {
            MoreMenu("More actions for ${plan.name}", listOf(
                MoreItem(if (plan.paused) "Resume" else "Pause", if (plan.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, {
                    setPlan { it.copy(paused = !it.paused) }
                    app.toast(if (plan.paused) "Plan resumed" else "Plan paused. Its reminders are hidden.")
                }),
                MoreItem("Shift days", Icons.Outlined.DateRange, { shifting = true }),
                MoreItem("Row repeats: ${if (plan.repeatsOn) "on" else "off"}", Icons.Outlined.Repeat, {
                    val v = !plan.repeatsOn
                    setPlan { it.copy(repeatsOn = v) }; app.toast(if (v) "Row repeats on" else "Row repeats off")
                }),
                MoreItem("Loop plan: ${if (plan.loop) "every ${plan.cycleDays} days" else "off"}", Icons.Outlined.Loop, { looping = true }),
                MoreItem("Export CSV", Icons.Outlined.Download, {
                    save(plan.name.replace(Regex("[^\\w-]+"), "_") + ".csv", PlanImport.exportPlanCSV(plan, state.tasks, state.categories).toByteArray())
                }),
                MoreItem("Delete plan", Icons.Outlined.Delete, {
                    app.scope.launch {
                        if (!app.ask("Delete the plan \u201c${plan.name}\u201d?", "Its ${tasks.size} items are deleted too. You can undo this right after.", ok = "Delete plan", danger = true)) return@launch
                        app.delete("Plan deleted") { st ->
                            val gone = st.tasks.filter { it.planId == plan.id }.map { it.id }
                            var left = st.tasks.filter { it.planId != plan.id }
                            for (id in gone) left = Blocking.dropBlocker(left, id)
                            st.copy(plans = st.plans.filter { it.id != plan.id }, tasks = left)
                        }
                    }
                }, danger = true),
            ))
        },
    ) { ProgressBar(if (p.total > 0) p.done.toFloat() / p.total else 0f, color = if (p.overdue > 0) Lc.warn else Lc.accent, height = 6.dp, description = count) }
    if (shifting) ShiftSheet(plan) { shifting = false }
    if (looping) TSheet("Loop plan", { looping = false }) {
        ToggleRow("Loop plan", plan.loop, { v -> setPlan { it.copy(loop = v) }; app.toast(if (v) "Plan will loop" else "Loop off") })
        if (plan.loop) NumberField(plan.cycleDays, { v -> setPlan { it.copy(cycleDays = v ?: 7) } }, label = "Loop every how many days", min = 1, max = 366, unit = "days")
    }
}

/** Moves a plan's open items by a number of days. */
@Composable
private fun ShiftSheet(plan: Plan, onClose: () -> Unit) {
    val app = LocalApp.current
    var n by remember { mutableStateOf(1) }
    TSheet("Shift days", onClose, footer = {
        PrimaryButton("Shift days", {
            app.update { st -> st.copy(tasks = PlanImport.shiftPlan(plan.id, st.tasks, n)) }
            app.toast("Open items moved ${if (n > 0) "later" else "earlier"} by ${Math.abs(n)} day${if (Math.abs(n) > 1) "s" else ""}")
            onClose()
        }, enabled = n != 0)
    }) { NumberField(n, { n = it ?: 0 }, label = "Days to shift", hint = "Below zero moves open items earlier.", min = -365, max = 365, unit = "days") }
}
