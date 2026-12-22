package com.lifora.app.ui.assets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.Asset
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SubNav
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.PageMaxWidth
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private val SECTIONS = listOf("assets" to "Assets", "renewals" to "Renewals")
private val ORDER = listOf("overdue", "due", "soon", "ok", "none")

/**
 * The Assets tab (Assets.tsx): sections Assets | Renewals. [focus] is a renewal id (opens Renewals with that row marked)
 * or an asset id (opens its page). [initialTab] and [initialOpen] only set where the screen starts (previews and screenshots).
 */
@Composable
fun AssetsScreen(focus: String?, initialTab: String? = null, initialOpen: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val isRenewal = focus != null && state.renewals.any { it.id == focus }
    var tab by rememberSaveable { mutableStateOf(initialTab ?: if (isRenewal) "renewals" else "assets") }
    var sel by rememberSaveable { mutableStateOf<String?>(initialOpen ?: focus?.takeIf { f -> state.assets.any { it.id == f } }) }
    var hl by rememberSaveable { mutableStateOf(if (isRenewal) focus else null) }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    val ui = remember { RenewalUi() }

    LaunchedEffect(focus) {
        if (focus != null && app.state.renewals.any { it.id == focus }) { sel = null; tab = "renewals"; hl = focus }
        else if (focus != null && app.state.assets.any { it.id == focus }) sel = focus
    }

    val selected = state.assets.find { it.id == sel }
    if (selected != null) { AssetDetail(selected, onBack = { sel = null }); return }

    val renewalsTab = tab == "renewals"
    GlassPage(header = {
        PageHeader("Assets", if (renewalsTab) "New renewal" else "New asset", { if (renewalsTab) ui.creating = true else app.add = AddKind.ASSET })
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, bottom = Space.xs)) { SubNav(SECTIONS, tab, { tab = it }) }
    }) { pad ->
        if (renewalsTab) {
            LazyColumn(
                Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                item("list") { RenewalsTab(ui, hl) }
            }
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(300.dp), Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.md), horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                if (state.assets.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) { AssetTip("assets", Icons.Outlined.Inventory2) { app.add = AddKind.ASSET } }
                else items(state.assets, key = { it.id }) { a -> AssetCard(a, onOpen = { sel = a.id }, onReading = { reading = a.id }) }
            }
        }
    }
    RenewalDialogs(ui)
    state.assets.find { it.id == reading }?.let { ReadingModal(it) { reading = null } }
}

/** One asset on the grid: icon and name, latest reading, the schedule that needs attention first, and its status. */
@Composable
private fun AssetCard(a: Asset, onOpen: () -> Unit, onReading: () -> Unit) {
    val state = appState()
    val ref = Dates.today()
    val infos = state.schedules.filter { it.assetId == a.id }.map { it to Engine.maintInfo(it, a, ref) }
    val worst = infos.sortedWith { x, y ->
        val d = ORDER.indexOf(x.second.status) - ORDER.indexOf(y.second.status)
        if (d != 0) d else JsCompat.localeCompare(x.second.effectiveDate ?: "9", y.second.effectiveDate ?: "9")
    }.firstOrNull()
    val lr = Engine.latestReading(a)
    LCard(Modifier.fillMaxWidth().fillMaxHeight(), padding = PaddingValues(start = Space.lg, end = Space.sm, top = Space.xs, bottom = Space.xs)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onOpen).padding(top = Space.sm, end = Space.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Icon(typeIcon(a.type), null, Modifier.size(20.dp), tint = Lc.muted)
                Text(a.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (lr != null) Text("${fmtNum(lr.value)} ${a.meterUnit ?: ""}", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            if (worst != null) {
                val m = worst.second
                val rest = if (m.effectiveDate != null) Dates.relative(m.effectiveDate, ref) else if (m.remainingUnits != null) "${JsCompat.round(m.remainingUnits)} ${a.meterUnit ?: ""} left" else ""
                Text("${worst.first.title}: $rest", style = MaterialTheme.typography.bodyMedium)
            } else Text("No schedules", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            if (worst != null) StatusPill(worst.second.status)
            Spacer(Modifier.weight(1f))
            if (!a.meterUnit.isNullOrEmpty()) MoreMenu("More for ${a.name}", listOf(MoreItem("Log reading", Icons.Outlined.Schedule, onReading)))
        }
    }
}
