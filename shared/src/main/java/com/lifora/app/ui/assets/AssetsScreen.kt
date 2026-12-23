package com.lifora.app.ui.assets

import com.lifora.app.ui.components.pageColumns
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.Asset
import com.lifora.app.platform.ScrollBar
import com.lifora.app.ui.add.AssetForm
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PageFade
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.kept
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.OnFocus
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Showing
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.PageMaxWidth
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private val ORDER = listOf("overdue", "due", "soon", "ok", "none")

/**
 * What the web has in its Assets tab (Assets.tsx), as two pages: Assets and Renewals. [focus] is "assets", "renewals", a renewal id (opens Renewals with that row marked)
 * or an asset id (opens its page). [initialTab] and [initialOpen] only set where the screen starts (previews and screenshots).
 */
@Composable
fun AssetsScreen(focus: String?, initialTab: String? = null, initialOpen: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val isRenewal = focus != null && state.renewals.any { it.id == focus }
    var tab by rememberSaveable { mutableStateOf(initialTab ?: if (isRenewal || focus == "renewals") "renewals" else "assets") }
    var sel by rememberSaveable { mutableStateOf<String?>(initialOpen ?: focus?.takeIf { f -> state.assets.any { it.id == f } }) }
    var hl by rememberSaveable { mutableStateOf(if (isRenewal) focus else null) }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val ui = remember { RenewalUi() }

    OnFocus(focus) { f ->
        if (app.state.renewals.any { it.id == f }) { sel = null; tab = "renewals"; hl = f }
        else if (app.state.assets.any { it.id == f }) sel = f
        else if (f == "assets" || f == "renewals") tab = f
    }

    val selected = state.assets.find { it.id == sel }
    Showing(if (selected != null) null else if (tab == "renewals") Place.RENEWALS else Place.ASSETS)

    // an asset by its id, or one of the two lists
    PageFade(selected?.id to tab) { (id, list) ->
    val asset = kept(id == selected?.id, selected)
    if (asset != null) { AssetDetail(asset, onBack = { sel = null }); return@PageFade }
    val renewalsTab = list == "renewals"
    GlassPage(header = {
        PageHeader(if (renewalsTab) "Renewals" else "Assets", if (renewalsTab) "New renewal" else "New asset", { if (renewalsTab) ui.creating = true else app.add = AddKind.ASSET })
    }) { pad ->
        if (renewalsTab) {
            val list = rememberLazyListState()
            ScrollBar(list)
            LazyColumn(
                Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter), list,
                contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                item("list") { RenewalsTab(ui, hl) }
            }
        } else {
            val grid = rememberLazyGridState()
            ScrollBar(grid)
            LazyVerticalGrid(
                if (IS_COMPUTER) GridCells.Fixed(pageColumns()) else GridCells.Adaptive(300.dp), Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter), grid,
                contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm), horizontalArrangement = Arrangement.spacedBy(if (IS_COMPUTER) Space.sm else Space.md),
            ) {
                if (state.assets.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) { AssetTip("assets", Icons.Outlined.Inventory2) { app.add = AddKind.ASSET } }
                else items(state.assets, key = { it.id }) { a -> AssetCard(a, onOpen = { sel = a.id }, onReading = { reading = a.id }, onEdit = { editing = a.id }) }
            }
        }
    }
    }
    RenewalDialogs(ui)
    state.assets.find { it.id == reading }?.let { ReadingModal(it) { reading = null } }
    state.assets.find { it.id == editing }?.let { AssetForm(it, { editing = null }) }
}

/** One asset: icon, name and the schedule that needs attention first. The latest reading is on its page. */
@Composable
private fun AssetCard(a: Asset, onOpen: () -> Unit, onReading: () -> Unit, onEdit: () -> Unit) {
    val state = appState()
    val ref = Dates.today()
    val infos = state.schedules.filter { it.assetId == a.id }.map { it to Engine.maintInfo(it, a, ref) }
    val worst = infos.sortedWith { x, y ->
        val d = ORDER.indexOf(x.second.status) - ORDER.indexOf(y.second.status)
        if (d != 0) d else JsCompat.localeCompare(x.second.effectiveDate ?: "9", y.second.effectiveDate ?: "9")
    }.firstOrNull()
    // the time fact first, so a long service name is what gets cut
    val meta = worst?.let { (s, m) ->
        val date = m.effectiveDate
        val left = m.remainingUnits?.let { JsCompat.round(it) }
        val whenText = when {
            date != null -> Dates.relative(date, ref).let { if (date < ref) Dates.diffDays(date, ref).let { n -> "$n day${if (n == 1) "" else "s"} late" } else if (Dates.diffDays(ref, date) >= 14) "Due $it" else it.replaceFirstChar(Char::uppercase) }
            left != null -> if (left >= 0) "In $left ${a.meterUnit ?: ""}" else "${-left} ${a.meterUnit ?: ""} over"
            else -> null
        }
        // the service name only where both fit on the one line
        listOfNotNull(whenText, s.title.takeIf { whenText == null || whenText.length + it.length <= 30 }).joinToString(" \u00b7 ")
    } ?: "No schedules"
    ListRow(
        a.name, meta = meta, metaColor = if (worst?.second?.status == "overdue") Lc.bad else Color.Unspecified, onClick = onOpen,
        leading = { Box(Modifier.size(if (IS_COMPUTER) 30.dp else 40.dp), contentAlignment = Alignment.Center) { Icon(typeIcon(a.type, a.name), null, Modifier.size(22.dp), tint = Lc.muted) } },
        trailing = {
            MoreMenu("More for ${a.name}", listOf(
                MoreItem("Log reading", Icons.Outlined.Schedule, onReading, hidden = a.meterUnit.isNullOrEmpty()),
                MoreItem("Edit", Icons.Outlined.Edit, onEdit),
            ))
        },
    )
}
