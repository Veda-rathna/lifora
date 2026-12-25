package com.lifora.app.ui.assets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.money
import com.lifora.app.model.Asset
import com.lifora.app.model.TaskStatus
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.ScrollBar
import com.lifora.app.ui.add.AssetForm
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageHeader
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
    data class EditTask(val id: String) : DetailModal
    data class EditSchedule(val id: String) : DetailModal
    data class Record(val id: String) : DetailModal
}

/** The page of one asset (Assets.tsx AssetDetail): facts, maintenance, tasks, renewals, service history and readings. */
@Composable
internal fun AssetDetail(asset: Asset, onBack: () -> Unit, initialModal: DetailModal? = null) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val cur = state.settings.money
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

    GlassPage(header = { PageHeader(asset.name, "New schedule", { modal = DetailModal.NewSchedule }, onBack = onBack, width = PageMaxWidth) }) { pad ->
        val list = rememberLazyListState()
        ScrollBar(list)
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter), list,
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            item("head") {
                LCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Icon(typeIcon(asset.type, asset.name), null, Modifier.size(24.dp), tint = Lc.muted)
                        Text(
                            listOfNotNull(asset.make, asset.model, asset.identifier).filter { it.isNotEmpty() }.joinToString(" \u00b7 ").ifEmpty { asset.type.replaceFirstChar(Char::uppercase) },
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
                        )
                        MoreMenu("More for ${asset.name}", listOf(
                            MoreItem("Add task", Icons.Outlined.Add, { modal = DetailModal.NewTask }),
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
                        ), glass = true)
                    }
                    Column(Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (unit != null) Fact(if (lr != null) "Meter, ${Dates.relative(lr.date, ref).lowercase()}" else "Meter", if (lr != null) "${fmtNum(lr.value)} $unit" else "No reading yet")
                        if (rate != null) Fact("Average use", "${String.format(java.util.Locale.ROOT, "%.1f", rate)} ${asset.meterUnit ?: ""}/day")
                        if (!asset.purchaseDate.isNullOrEmpty()) {
                            Fact("Bought", Dates.nice(asset.purchaseDate, true))
                            if ((asset.purchasePrice ?: 0.0) != 0.0) Fact("Price", fmtMoney(asset.purchasePrice, cur))
                        }
                        if (!asset.warrantyUntil.isNullOrEmpty()) Fact("Warranty", "${if (asset.warrantyUntil < ref) "Ended" else "Until"} ${Dates.nice(asset.warrantyUntil, true)}")
                        Fact("Spent on upkeep", fmtMoney(serviceCost + taskCost, cur))
                    }
                    if (unit != null) SecondaryButton("Log reading", { modal = DetailModal.Reading }, Modifier.padding(top = Space.md))
                }
            }

            item("maint-h") { SectionHeader("Maintenance") }
            if (schedules.isEmpty()) item("maint-empty") { AssetTip("asset-schedules", Icons.Outlined.Build) { modal = DetailModal.NewSchedule } }
            else items(schedules.size, key = { schedules[it].id }) { k ->
                val s = schedules[k]
                val m = Engine.maintInfo(s, asset, ref)
                val late = m.dueDate?.let { Dates.diffDays(it, ref) } ?: 0
                val left = m.remainingUnits?.let {
                    if (it >= 0) "${fmtNum(JsCompat.round(it).toDouble())} ${asset.meterUnit ?: ""} left" else "${Math.abs(JsCompat.round(it))} ${asset.meterUnit ?: ""} over"
                }
                val at = m.dueReading?.let { if (left == null) "Due at ${fmtNum(it)} ${asset.meterUnit ?: ""}" else "due ${fmtNum(it)}" }
                val meta = when {
                    late > 0 -> "Overdue $late day${if (late == 1) "" else "s"}"
                    at != null -> listOfNotNull(left, at).joinToString(" \u00b7 ")
                    else -> "Due ${m.dueDate?.let { Dates.nice(it, true) } ?: ""}"
                }
                ListRow(
                    s.title, meta = meta, metaColor = when (m.status) { "overdue" -> Lc.bad; "due" -> Lc.warn; else -> Color.Unspecified },
                    onClick = { modal = DetailModal.EditSchedule(s.id) },
                    leading = { RowIcon(Icons.Outlined.Build) },
                    trailing = { GlassCheck(false, Modifier.semantics { contentDescription = "Record service" }, onChange = { modal = DetailModal.Record(s.id) }) },
                )
            }

            if (tasks.isNotEmpty()) {
                item("tasks-h") { SectionHeader("Tasks") }
                items(tasks.size, key = { "t" + tasks[it].id }) { k ->
                    ListRow(tasks[k].title, meta = "Due ${Dates.nice(tasks[k].dueDate)}", leading = { RowIcon(Icons.Outlined.Check) }, onClick = { modal = DetailModal.EditTask(tasks[k].id) })
                }
            }

            // no renewals and no services: one short section instead of two empty ones
            val bare = records.isEmpty() && state.renewals.none { it.assetId == asset.id }
            item("renewals") { AssetRenewals(asset.id, bare, quiet = bare && schedules.isEmpty()) }

            if (records.isNotEmpty()) item("hist-h") { SectionHeader("Service history") }
            items(records.size, key = { "r" + records[it].first.id }) { k ->
                val (r, title) = records[k]
                val more = listOfNotNull(r.provider, r.notes).filter { it.isNotEmpty() }.joinToString(" \u00b7 ")
                ListRow(
                    title, meta = listOfNotNull(Dates.nice(r.date, true), r.reading?.let { "${fmtNum(it)}${if (unit != null) " $unit" else ""}" }).joinToString(" \u00b7 "),
                    leading = { RowIcon(Icons.Outlined.Build) }, amount = r.cost?.let { fmtMoney(it, cur) },
                    below = if (more.isEmpty()) null else ({ Text(more, style = MaterialTheme.typography.bodySmall, color = Lc.muted) }),
                )
            }

            if (unit != null && asset.readings.isNotEmpty()) {
                item("read-h") { SectionHeader("Readings") }
                val rs = asset.readings.sortedByDescending { it.date }
                items(rs.size, key = { "rd" + rs[it].id }) { k ->
                    val r = rs[k]
                    ListRow(
                        "${fmtNum(r.value)} $unit${if (r.reset == true) " (meter reset)" else ""}", meta = Dates.nice(r.date, true),
                        leading = { RowIcon(Icons.Outlined.TrendingUp) },
                        trailing = {
                            MoreMenu("More actions for reading of ${Dates.nice(r.date, true)}", listOf(
                                MoreItem("Remove", Icons.Outlined.Close, {
                                    fun put(f: (List<com.lifora.app.model.Reading>) -> List<com.lifora.app.model.Reading>) = app.update { st -> st.copy(assets = st.assets.map { a -> if (a.id == asset.id) a.copy(readings = f(a.readings)) else a }) }
                                    put { l -> l.filter { it.id != r.id } }
                                    app.toast("Reading removed") { put { it + r } }
                                }, danger = true),
                            ))
                        },
                    )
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
        is DetailModal.EditTask -> state.tasks.find { it.id == m.id }?.let { TaskForm(it, { modal = null }) }
        is DetailModal.EditSchedule -> state.schedules.find { it.id == m.id }?.let { ScheduleForm(asset.id, it) { modal = null } }
        is DetailModal.Record -> RecordServiceModal(m.id) { modal = null }
    }
}

/** One line of the facts list: a muted label and a bold value. */
@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** The leading icon of an asset page row. */
@Composable
private fun RowIcon(icon: ImageVector) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = Lc.muted) }
}
