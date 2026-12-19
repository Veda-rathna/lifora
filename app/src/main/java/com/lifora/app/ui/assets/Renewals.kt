package com.lifora.app.ui.assets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.withStyle
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Renewals
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.Renewal
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.AttachmentsField
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.OffsetsField
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

internal val UNIT_OPTIONS = listOf("day" to "days", "week" to "weeks", "month" to "months", "year" to "years")

/** The "Every [n] [unit]" box (the web's .repeat-box). */
@Composable
internal fun RepeatBox(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel2).padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) { content() }
}

/** "New renewal" / "Edit renewal" (Renewals.tsx RenewalForm). */
@Composable
fun RenewalForm(renewal: Renewal?, onClose: () -> Unit, presetAssetId: String? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.currency
    var r by remember {
        mutableStateOf(renewal ?: Renewal(id = Ids.uid(), title = "", kind = "insurance", assetId = presetAssetId, expires = Dates.today(), reminders = listOf(30, 7, 1), every = 1, unit = "year", history = emptyList(), createdAt = Dates.today()))
    }
    var titled by remember { mutableStateOf(renewal != null) }
    fun assetName(id: String?) = state.assets.find { it.id == id }?.name
    fun pickKind(kind: String) {
        val k = Renewals.RENEWAL_KINDS.getValue(kind)
        val retitle = !titled || r.title.trim().isEmpty()
        r = r.copy(kind = kind, every = k.every, unit = k.unit, title = if (retitle) Renewals.suggestTitle(kind, assetName(r.assetId)) else r.title)
        if (r.title.trim().isEmpty()) titled = false
    }
    fun pickAsset(id: String) {
        val aid = id.ifEmpty { null }
        val retitle = !titled || r.title.trim().isEmpty()
        r = r.copy(assetId = aid, title = if (retitle) Renewals.suggestTitle(r.kind, assetName(aid)) else r.title)
    }
    fun save() {
        if (r.title.trim().isEmpty() || r.expires.isEmpty()) return
        val out = r.copy(title = r.title.trim(), provider = r.provider?.trim()?.ifEmpty { null }, number = r.number?.trim()?.ifEmpty { null })
        app.update { st ->
            val i = st.renewals.indexOfFirst { it.id == out.id }
            var d = st.copy(renewals = if (i >= 0) st.renewals.toMutableList().also { it[i] = out } else listOf(out) + st.renewals)
            // keep the asset's own warranty date in step for older app versions
            if (out.id == "warranty-${out.assetId}") d = d.copy(assets = d.assets.map { if (it.id == out.assetId) it.copy(warrantyUntil = out.expires) else it })
            d
        }
        app.toast(if (renewal != null) "Renewal saved" else "Renewal added")
        onClose()
    }
    AddSheet(title = if (renewal != null) "Edit renewal" else "New renewal", onClose = onClose, onSave = { save() }, saveEnabled = r.title.trim().isNotEmpty() && r.expires.isNotEmpty()) {
        Grid2(
            { SelectField(Renewals.RENEWAL_KIND_LIST.map { it to Renewals.RENEWAL_KINDS.getValue(it).label }, r.kind, { pickKind(it) }, label = "Kind") },
            { SelectField(listOf("" to "None") + state.assets.map { it.id to it.name }, r.assetId ?: "", { pickAsset(it) }, label = "Linked asset", placeholder = "None") },
        )
        LTextField(r.title, { titled = true; r = r.copy(title = it) }, label = "Title", placeholder = "e.g. Activa insurance")
        Grid2(
            { LTextField(r.provider ?: "", { r = r.copy(provider = it.ifEmpty { null }) }, label = "Provider", placeholder = "Company or office") },
            { LTextField(r.number ?: "", { r = r.copy(number = it.ifEmpty { null }) }, label = "Policy or document number") },
            { DateField(r.expires.ifEmpty { null }, { v -> if (v != null) r = r.copy(expires = v) }, label = "Expires on") },
            { AmountField(r.cost, { r = r.copy(cost = it) }, label = "Cost", currency = cur) },
        )
        Field("Renews every", hint = "Used to suggest the next expiry. Leave empty to choose it each time.") {
            RepeatBox {
                NumberField(r.every, { v -> r = r.copy(every = v?.takeIf { it != 0 }, unit = if (v != null && v != 0) r.unit ?: "year" else r.unit) }, label = "Every how many", min = 1, max = 99, optional = true, placeholder = "\u2014")
                SelectField(UNIT_OPTIONS, r.unit ?: "year", { r = r.copy(unit = it) }, sheetTitle = "Unit")
            }
        }
        OffsetsField(r.reminders, { r = r.copy(reminders = it) }, label = "Remind me (days before)", hint = "0 = on the day. Several allowed, e.g. 30, 7, 1")
        LTextField(r.notes ?: "", { r = r.copy(notes = it.ifEmpty { null }) }, label = "Notes", singleLine = false, minLines = 2)
        AttachmentsField(r.attachments.orEmpty(), { r = r.copy(attachments = it?.ifEmpty { null }) })
    }
}

/** "Renew: <title>" (Renewals.tsx RenewDialog). */
@Composable
fun RenewDialog(renewal: Renewal, onClose: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.currency
    var expires by remember { mutableStateOf(Renewals.nextExpiry(renewal) ?: "") }
    var date by remember { mutableStateOf(Dates.today()) }
    var cost by remember { mutableStateOf(renewal.cost) }
    fun save() {
        if (expires.isEmpty()) return
        val next = Renewals.renew(renewal, date, cost, expires)
        app.update { st ->
            var d = st.copy(renewals = st.renewals.map { if (it.id == renewal.id) next else it })
            val c = cost
            if (c != null && c != 0.0) {
                d = d.copy(manualExpenses = d.manualExpenses + ManualExpense(
                    Ids.uid(), date, c, if (renewal.kind == "insurance" || renewal.kind == "health") "insurance" else "bills", "Renewed: ${renewal.title}",
                ))
            }
            if (renewal.id.startsWith("warranty-")) d = d.copy(assets = d.assets.map { if (it.id == renewal.assetId) it.copy(warrantyUntil = expires) else it })
            d
        }
        app.toast("Renewed till ${Dates.nice(expires, true)}")
        onClose()
    }
    AddSheet(title = "Renew: ${renewal.title}", onClose = onClose, onSave = { save() }, saveEnabled = expires.isNotEmpty(), saveLabel = "Renew") {
        Text("Current expiry: ${Dates.nice(renewal.expires, true)}", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Grid2(
            { DateField(expires.ifEmpty { null }, { v -> if (v != null) expires = v }, label = "New expiry") },
            { DateField(date, { v -> if (v != null) date = v }, label = "Renewed on", max = Dates.today()) },
            { AmountField(cost, { cost = it }, label = "Cost", hint = "Added to your expenses", currency = cur) },
        )
    }
}

/** What is open on a renewals list: the form (new or an existing renewal) and the renew dialog. */
@Stable
internal class RenewalUi {
    var creating by mutableStateOf(false)
    var editing by mutableStateOf<String?>(null)
    var renewing by mutableStateOf<String?>(null)
}

/** The form and dialog [ui] says are open. */
@Composable
internal fun RenewalDialogs(ui: RenewalUi, presetAssetId: String? = null) {
    val state = appState()
    if (ui.creating) RenewalForm(null, { ui.creating = false }, presetAssetId)
    state.renewals.find { it.id == ui.editing }?.let { RenewalForm(it, { ui.editing = null }, presetAssetId) }
    state.renewals.find { it.id == ui.renewing }?.let { RenewDialog(it) { ui.renewing = null } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RenewalRow(r: Renewal, hl: Boolean, onRenew: () -> Unit, onEdit: () -> Unit) {
    val app = LocalApp.current
    val cur = appState().settings.currency
    val ref = Dates.today()
    val rs = Engine.renewalStatus(r, ref)
    val kind = Renewals.RENEWAL_KINDS.getValue(r.kind)
    val cls = if (r.notRenewing == true) "none" else if (rs.state == "expired") "overdue" else if (rs.state == "soon") "soon" else "ok"
    val sub = run {
        val n = Dates.diffDays(ref, r.expires)
        val rel = if (n in 14..59) "in $n days" else if (n < 14) Dates.relative(r.expires, ref) else ""
        // short and first: "Expires in 6 days" / "Expired 9 days ago"; the full date is in the form
        val exp = "${if (n < 0) "Expired" else "Expires"} ${rel.ifEmpty { Dates.nice(r.expires, true) }}"
        listOfNotNull(exp, kind.label, r.provider?.takeIf { it.isNotEmpty() }).joinToString(" \u00b7 ")
    }
    val req = remember { BringIntoViewRequester() }
    if (hl) LaunchedEffect(Unit) { req.bringIntoView() }
    ARow(
        icon = renewalIcon(kind.icon), modifier = Modifier.bringIntoViewRequester(req), highlight = hl, onClick = onEdit,
        actions = {
            SecondaryButton("Renew", onRenew)
            MoreMenu("More for ${r.title}", listOf(
                MoreItem("Edit", Icons.Outlined.Edit, onEdit),
                MoreItem(if (r.notRenewing == true) "Renewing again" else "Not renewing", Icons.Outlined.Autorenew, {
                    app.update { st -> st.copy(renewals = st.renewals.map { if (it.id == r.id) it.copy(notRenewing = if (it.notRenewing == true) null else true) else it }) }
                }),
                MoreItem("Delete", Icons.Outlined.Close, {
                    app.scope.launch {
                        if (app.ask("Delete ${r.title}?", "Its renewal history is deleted too.", ok = "Delete", danger = true))
                            app.update { st -> st.copy(renewals = st.renewals.filter { it.id != r.id }) }
                    }
                }, danger = true),
            ))
        },
    ) {
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append(r.title)
                if ((r.cost ?: 0.0) != 0.0) withStyle(androidx.compose.ui.text.SpanStyle(color = Lc.muted)) { append(" ${fmtMoney(r.cost, cur)}") }
            },
            style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        )
        RowSub(sub, if (cls == "overdue") Lc.bad else Lc.muted)
    }
}

/** Renewals grouped as Expired / Next 30 days / Later, with the "not renewing" ones behind a button (RenewalList). */
@Composable
internal fun RenewalList(list: List<Renewal>, ui: RenewalUi, hlId: String? = null) {
    val g = Renewals.groupRenewals(list, Dates.today())
    var showOff by remember { mutableStateOf(false) }
    @Composable
    fun section(title: String, items: List<Renewal>) {
        if (items.isEmpty()) return
        SectionHeader(title)
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (r in items) RenewalRow(r, r.id == hlId, { ui.renewing = r.id }, { ui.editing = r.id })
        }
    }
    Column(Modifier.fillMaxWidth()) {
        section("Expired", g.expired)
        section("Next 30 days", g.soon)
        section("Later", g.later)
        if (g.notRenewing.isNotEmpty()) {
            Row(Modifier.padding(top = Space.sm).semantics { stateDescription = if (showOff) "Open" else "Closed" }) {
                GhostButton("${if (showOff) "Hide" else "Show"} not renewing (${g.notRenewing.size})", { showOff = !showOff })
            }
            if (showOff) section("Not renewing", g.notRenewing)
        }
    }
}

/** The Renewals tab body: the empty tip or the grouped list. Dialogs are drawn by [RenewalDialogs]. */
@Composable
internal fun RenewalsTab(ui: RenewalUi, hlId: String?) {
    val state = appState()
    if (state.renewals.isEmpty()) AssetTip("renewals", renewalIcon("shield")) { ui.creating = true }
    else RenewalList(state.renewals, ui, hlId)
}

/** Renewals of one asset, shown on its detail page (AssetRenewals). */
@Composable
internal fun AssetRenewals(assetId: String) {
    val state = appState()
    val ui = remember { RenewalUi() }
    val list = state.renewals.filter { it.assetId == assetId }
    SectionHeader("Renewals") {
        PlusButton("Add renewal", { ui.creating = true })
    }
    if (list.isEmpty()) Text("No insurance, PUC or warranty added yet.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
    else RenewalList(list, ui)
    RenewalDialogs(ui, assetId)
}
