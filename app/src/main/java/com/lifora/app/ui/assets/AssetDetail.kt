package com.lifora.app.ui.assets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.Asset
import com.lifora.app.model.TaskStatus
import com.lifora.app.ui.add.AssetForm
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.PageMaxWidth
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** What is open over an asset's page. */
internal sealed interface DetailModal {
    data object Edit : DetailModal
    data object Reading : DetailModal
    data object NewSchedule : DetailModal
    data object NewTask : DetailModal
    data class EditSchedule(val id: String) : DetailModal
    data class Record(val id: String) : DetailModal
}

/** The page of one asset (Assets.tsx AssetDetail): facts, maintenance, tasks, renewals, service history and readings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssetDetail(asset: Asset, onBack: () -> Unit, initialModal: DetailModal? = null) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val cur = state.settings.currency
    var modal by remember { mutableStateOf(initialModal) }
    BackHandler(onBack = onBack)

    val schedules = state.schedules.filter { it.assetId == asset.id }
    val tasks = state.tasks.filter { it.assetId == asset.id && it.status == TaskStatus.ACTIVE }
    val records = schedules.flatMap { s -> s.records.map { it to s.title } }.sortedByDescending { it.first.date }
    val serviceCost = records.sumOf { it.first.cost ?: 0.0 }
    val taskCost = state.tasks.filter { it.assetId == asset.id }.flatMap { it.history }.sumOf { it.cost ?: 0.0 }
    val rate = Engine.dailyUsage(asset, ref)?.takeIf { it != 0.0 }
    val lr = Engine.latestReading(asset)
    val unit = asset.meterUnit?.takeIf { it.isNotEmpty() }

    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        PageHeader("Assets", "New schedule", { modal = DetailModal.NewSchedule })
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.widthIn(max = PageMaxWidth).weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = Space.xs, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            item("back") {
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onBack, colors = ButtonDefaults.textButtonColors(contentColor = Lc.ink), modifier = Modifier.heightIn(min = Space.tap)) {
                        Icon(Icons.Outlined.ArrowBack, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("All assets")
                    }
                }
            }
            item("head") {
                LCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Icon(typeIcon(asset.type), null, Modifier.size(24.dp), tint = Lc.muted)
                        Text(asset.name, style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        listOfNotNull(asset.make, asset.model, asset.identifier).filter { it.isNotEmpty() }.joinToString(" \u00b7 ").ifEmpty { asset.type },
                        style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
                    )
                    Column(Modifier.padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (unit != null) Fact("Meter", if (lr != null) "${fmtNum(lr.value)} $unit (${Dates.relative(lr.date, ref)})" else "No reading yet")
                        if (rate != null) Fact("Average use", "${String.format(java.util.Locale.ROOT, "%.1f", rate)} ${asset.meterUnit ?: ""}/day")
                        if (!asset.purchaseDate.isNullOrEmpty()) Fact("Bought", Dates.nice(asset.purchaseDate, true) + if ((asset.purchasePrice ?: 0.0) != 0.0) " \u00b7 ${fmtMoney(asset.purchasePrice, cur)}" else "")
                        if (!asset.warrantyUntil.isNullOrEmpty()) Fact("Warranty", "${if (asset.warrantyUntil < ref) "Ended" else "Until"} ${Dates.nice(asset.warrantyUntil, true)}")
                        Fact("Spent on upkeep", fmtMoney(serviceCost + taskCost, cur))
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (unit != null) PrimaryButton("Log reading", { modal = DetailModal.Reading })
                        PlusButton("Task", { modal = DetailModal.NewTask }, outlined = true)
                        MoreMenu("More for ${asset.name}", listOf(
                            MoreItem("Edit", Icons.Outlined.Edit, { modal = DetailModal.Edit }),
                            MoreItem("Delete", Icons.Outlined.Close, {
                                app.scope.launch {
                                    if (!app.ask("Delete ${asset.name}?", "Its schedules and service history are deleted too. Linked tasks are kept.", ok = "Delete", danger = true)) return@launch
                                    app.update { st ->
                                        st.copy(
                                            assets = st.assets.filter { it.id != asset.id }, schedules = st.schedules.filter { it.assetId != asset.id },
                                            tasks = st.tasks.map { if (it.assetId == asset.id) it.copy(assetId = null) else it },
                                        )
                                    }
                                    app.toast("Asset deleted")
                                    onBack()
                                }
                            }, danger = true),
                        ))
                    }
                }
            }

            item("maint-h") { SectionHeader("Maintenance") }
            if (schedules.isEmpty()) item("maint-empty") { AssetTip("asset-schedules", Icons.Outlined.Build) { modal = DetailModal.NewSchedule } }
            else items(schedules.size, key = { schedules[it].id }) { k ->
                val s = schedules[k]
                val m = Engine.maintInfo(s, asset, ref)
                val rule = listOfNotNull(
                    if ((s.meterEvery ?: 0.0) != 0.0 && unit != null) "${fmtNum(s.meterEvery!!)} $unit" else null,
                    if ((s.timeEvery ?: 0) != 0 && !s.timeUnit.isNullOrEmpty()) Dates.unitLabel(s.timeEvery!!, s.timeUnit) else null,
                ).joinToString(" or ")
                val next = listOfNotNull(
                    m.dueReading?.let { "${fmtNum(it)} ${asset.meterUnit ?: ""}" }, m.dueDate?.let { Dates.nice(it, true) },
                ).joinToString(" or ")
                val left = m.remainingUnits?.let {
                    " \u00b7 " + if (it >= 0) "${fmtNum(JsCompat.round(it).toDouble())} ${asset.meterUnit ?: ""} left" else "${Math.abs(JsCompat.round(it))} ${asset.meterUnit ?: ""} over"
                } ?: ""
                val est = if (m.estDate != null) " \u00b7 est. ${Dates.nice(m.estDate)}" else if (m.dueReading != null && rate == null) " \u00b7 log readings to estimate a date" else ""
                ARow(
                    Icons.Outlined.Build, iconTint = if (m.status == "overdue") Lc.bad else Lc.muted,
                    accent = when (m.status) { "overdue" -> Lc.bad; "due" -> Lc.warn; else -> null }, onClick = { modal = DetailModal.EditSchedule(s.id) },
                    pill = { StatusPill(m.status) },
                    actions = { SecondaryButton("Record service", { modal = DetailModal.Record(s.id) }) },
                ) {
                    RowTitle(s.title)
                    RowSub("Every $rule \u00b7 last ${Dates.nice(m.lastDate)}${if (m.lastReading != null && unit != null) " at ${fmtNum(m.lastReading)}" else ""}")
                    RowSub("Next: $next$left$est", Lc.ink, strong = true)
                }
            }

            if (tasks.isNotEmpty()) {
                item("tasks-h") { SectionHeader("Tasks") }
                items(tasks.size, key = { "t" + tasks[it].id }) { k ->
                    ARow(Icons.Outlined.Check) { RowTitle(tasks[k].title); RowSub("Due ${Dates.nice(tasks[k].dueDate)}") }
                }
            }

            item("renewals") { AssetRenewals(asset.id) }

            item("hist-h") { SectionHeader("Service history") }
            if (records.isEmpty()) item("hist-empty") { Text("No services recorded yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted) }
            else items(records.size, key = { "r" + records[it].first.id }) { k ->
                val (r, title) = records[k]
                ARow(
                    Icons.Outlined.Build, pill = if (r.cost != null) ({ Text(fmtMoney(r.cost, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }) else null,
                ) {
                    RowTitle(title)
                    RowSub(listOf(
                        Dates.nice(r.date, true), r.reading?.let { "${fmtNum(it)}${if (unit != null) " $unit" else ""}" } ?: "", r.provider ?: "", r.notes ?: "",
                    ).filter { it.isNotEmpty() }.joinToString(" \u00b7 "))
                }
            }

            if (unit != null && asset.readings.isNotEmpty()) {
                item("read-h") { SectionHeader("Readings") }
                val rs = asset.readings.sortedByDescending { it.date }
                items(rs.size, key = { "rd" + rs[it].id }) { k ->
                    val r = rs[k]
                    ARow(
                        Icons.Outlined.TrendingUp,
                        pill = {
                            MoreMenu("More actions for reading of ${Dates.nice(r.date, true)}", listOf(
                                MoreItem("Remove", Icons.Outlined.Close, {
                                    app.update { st -> st.copy(assets = st.assets.map { a -> if (a.id == asset.id) a.copy(readings = a.readings.filter { it.id != r.id }) else a }) }
                                }),
                            ))
                        },
                    ) {
                        RowTitle("${fmtNum(r.value)} $unit${if (r.reset == true) " (meter reset)" else ""}")
                        RowSub(Dates.nice(r.date, true))
                    }
                }
            }
        }
    }

    when (val m = modal) {
        null -> {}
        DetailModal.Edit -> AssetForm(asset, { modal = null })
        DetailModal.Reading -> ReadingModal(asset) { modal = null }
        DetailModal.NewSchedule -> ScheduleForm(asset.id, null) { modal = null }
        DetailModal.NewTask -> TaskForm(null, { modal = null }, presetAssetId = asset.id)
        is DetailModal.EditSchedule -> state.schedules.find { it.id == m.id }?.let { ScheduleForm(asset.id, it) { modal = null } }
        is DetailModal.Record -> RecordServiceModal(m.id) { modal = null }
    }
}

/** One line of the facts list: a muted label and a bold value. */
@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        Text(label, Modifier.width(112.dp), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
