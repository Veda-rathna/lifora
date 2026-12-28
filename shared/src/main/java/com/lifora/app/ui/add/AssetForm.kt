package com.lifora.app.ui.add

import com.lifora.app.domain.money
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.lifora.app.domain.Ids
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.Asset
import com.lifora.app.model.AssetType
import com.lifora.app.model.Reading
import com.lifora.app.model.Renewal
import com.lifora.app.model.Schedule
import com.lifora.app.model.TimeUnit
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

/** One maintenance item of an asset template (store.ts TemplateItem). */
internal data class AssetTemplateItem(val title: String, val timeEvery: Int? = null, val timeUnit: String? = null, val meterEvery: Double? = null)

/** Asset template (store.ts TEMPLATES): adds the usual service schedules. */
internal data class AssetTemplate(val id: String, val label: String, val assetType: String, val meterUnit: String? = null, val items: List<AssetTemplateItem>)

internal val ASSET_TEMPLATES = listOf(
    AssetTemplate("two-wheeler", "Two-wheeler", "vehicle", "km", listOf(
        AssetTemplateItem("Engine oil change", 6, TimeUnit.MONTH, 3000.0), AssetTemplateItem("General service", 4, TimeUnit.MONTH, 3000.0),
        AssetTemplateItem("Air filter clean / replace", 12, TimeUnit.MONTH, 6000.0), AssetTemplateItem("Chain clean and lube", meterEvery = 600.0))),
    AssetTemplate("car", "Car", "vehicle", "km", listOf(
        AssetTemplateItem("Periodic service (oil + filter)", 12, TimeUnit.MONTH, 10000.0), AssetTemplateItem("Tyre rotation", meterEvery = 10000.0),
        AssetTemplateItem("AC service", 12, TimeUnit.MONTH), AssetTemplateItem("Wheel alignment", 6, TimeUnit.MONTH, 5000.0))),
    AssetTemplate("ro", "RO water purifier", "appliance", null, listOf(AssetTemplateItem("Filter change", 6, TimeUnit.MONTH), AssetTemplateItem("Membrane check", 12, TimeUnit.MONTH))),
    AssetTemplate("ac", "Air conditioner", "appliance", null, listOf(AssetTemplateItem("Filter clean", 1, TimeUnit.MONTH), AssetTemplateItem("AC service", 6, TimeUnit.MONTH))),
    AssetTemplate("inverter", "Inverter battery", "appliance", null, listOf(AssetTemplateItem("Distilled water top-up", 2, TimeUnit.MONTH))),
    AssetTemplate("generator", "Generator", "machine", "hours", listOf(AssetTemplateItem("Engine oil change", 6, TimeUnit.MONTH, 250.0), AssetTemplateItem("Air filter", meterEvery = 500.0))),
)

private val METERS = listOf("" to "No meter", "km" to "Kilometres", "mi" to "Miles", "hours" to "Engine hours", "litres" to "Litres", "cycles" to "Cycles")

/** A new vehicle or home item, or "Edit item". [onSaved] gets the id after saving (the Add menu opens the asset's page). */
@Composable
fun AssetForm(asset: Asset?, onClose: () -> Unit, onSaved: ((String) -> Unit)? = null) {
    val app = LocalApp.current
    val state = appState()
    val cur = state.settings.money
    var a by remember { mutableStateOf(asset ?: Asset(id = Ids.uid(), name = "", type = "vehicle", categoryId = "vehicle", readings = emptyList(), createdAt = today(), meterUnit = "km")) }
    var tpl by remember { mutableStateOf("") }
    var start by remember { mutableStateOf<Double?>(null) }
    var lastService by remember { mutableStateOf(today()) }
    // optional fields sit under "More details"; it starts open when editing an asset that has any of them filled in
    var more by remember {
        mutableStateOf(asset != null && (!asset.meterUnit.isNullOrEmpty() || !asset.make.isNullOrEmpty() || !asset.model.isNullOrEmpty() || !asset.identifier.isNullOrEmpty() ||
            !asset.purchaseDate.isNullOrEmpty() || asset.purchasePrice != null || asset.currentValue != null || !asset.warrantyUntil.isNullOrEmpty() || asset.noDepreciation == true || !asset.notes.isNullOrEmpty()))
    }

    fun save() {
        if (a.name.trim().isEmpty()) return
        val startReading = start
        var out = a.copy(name = a.name.trim())
        if (asset == null && !out.meterUnit.isNullOrEmpty() && startReading != null) out = out.copy(readings = listOf(Reading(Ids.uid(), today(), startReading)))
        val t = ASSET_TEMPLATES.find { it.id == tpl }
        app.update { st ->
            var d = st.copy(assets = st.assets.replaceOrAddFirst({ it.id == a.id }, formEdit(asset, out, st.assets.find { it.id == a.id })))
            val wid = "warranty-${a.id}"
            val wu = out.warrantyUntil
            if (!wu.isNullOrEmpty()) {
                val wi = d.renewals.indexOfFirst { it.id == wid }
                d = if (wi >= 0) d.copy(renewals = d.renewals.toMutableList().also { it[wi] = it[wi].copy(expires = wu) })
                else d.copy(renewals = d.renewals + Renewal(id = wid, title = "${out.name} warranty", kind = "warranty", assetId = a.id, expires = wu, reminders = listOf(30, 7, 1), history = emptyList(), createdAt = today()))
            }
            if (asset == null && t != null) {
                val metered = !out.meterUnit.isNullOrEmpty()
                d = d.copy(schedules = d.schedules + t.items.map {
                    Schedule(
                        id = Ids.uid(), assetId = a.id, title = it.title, timeEvery = it.timeEvery, timeUnit = it.timeUnit, meterEvery = if (metered) it.meterEvery else null,
                        baselineDate = lastService, baselineReading = if (metered) startReading else null, reminderDays = 7,
                        reminderUnits = it.meterEvery?.let { m -> JsCompat.round(m * 0.1).toDouble() }, records = emptyList(),
                    )
                })
            }
            d
        }
        app.toast(if (asset != null) "Item saved" else "Item added")
        onSaved?.invoke(a.id)
        onClose()
    }

    AddSheet(title = if (asset != null) "Edit item" else "New vehicle or home item", onClose = onClose, onSave = { save() }, saveEnabled = a.name.trim().isNotEmpty(), missing = "Add a name") {
        if (asset == null) SelectField(
            listOf("" to "No template") + ASSET_TEMPLATES.map { it.id to "${it.label}: ${it.items.joinToString(", ") { i -> i.title }}" }, tpl,
            { v ->
                val t = ASSET_TEMPLATES.find { it.id == v }
                tpl = v
                if (t != null) {
                    more = true
                    a = a.copy(type = t.assetType, meterUnit = t.meterUnit, categoryId = if (t.assetType == "vehicle") "vehicle" else "home", name = a.name.ifEmpty { t.label })
                }
            },
            label = "Template (optional)", hint = "Adds maintenance schedules", placeholder = "No template",
        )
        LTextField(a.name, { a = a.copy(name = it) }, label = "Name", placeholder = "e.g. My Splendor bike")
        Grid2(
            { SelectField(AssetType.ALL.map { it to it.replaceFirstChar { c -> c.uppercase() } }, a.type, { a = a.copy(type = it) }, label = "Type") },
            { CategoryField(state, a.categoryId, { a = a.copy(categoryId = it) }) },
        )
        MoreDetails(more, { more = it }) {
            Grid2List(listOfNotNull(
                { SelectField(METERS, a.meterUnit ?: "", { a = a.copy(meterUnit = it.ifEmpty { null }) }, label = "Meter (for usage-based service)", placeholder = "No meter") },
                if (asset == null && !a.meterUnit.isNullOrEmpty()) ({
                    run {
                        var txt by remember(a.meterUnit) { mutableStateOf(start?.let { v -> JsCompat.num(v) } ?: "") }
                        LTextField(txt, { v -> txt = v; start = v.replace(",", "").trim().toDoubleOrNull() }, label = "Current reading", suffix = a.meterUnit, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                }) else null,
                if (asset == null && tpl.isNotEmpty()) ({ DateField(lastService, { v -> if (v != null) lastService = v }, label = "Last serviced on", hint = "Schedules count from this date", max = today()) }) else null,
                { LTextField(a.make ?: "", { a = a.copy(make = it.ifEmpty { null }) }, label = "Make") },
                { LTextField(a.model ?: "", { a = a.copy(model = it.ifEmpty { null }) }, label = "Model") },
                { LTextField(a.identifier ?: "", { a = a.copy(identifier = it.ifEmpty { null }) }, label = "Registration / serial no.") },
                { DateField(a.purchaseDate, { a = a.copy(purchaseDate = it) }, label = "Purchase date", optional = true) },
                { AmountField(a.purchasePrice, { a = a.copy(purchasePrice = it) }, label = "Purchase price", currency = cur) },
                { AmountField(a.currentValue, { v -> a = a.copy(currentValue = v, valueAsOf = if (v == null) null else today()) }, label = "Current value", hint = "Leave empty to estimate from the price you paid", currency = cur) },
                { DateField(a.warrantyUntil, { a = a.copy(warrantyUntil = it) }, label = "Warranty ends", optional = true) },
            ))
            ToggleRow("Don't reduce value over time", a.noDepreciation == true, { a = a.copy(noDepreciation = if (it) true else null) })
            LTextField(a.notes ?: "", { a = a.copy(notes = it.ifEmpty { null }) }, label = "Notes", singleLine = false, minLines = 2)
        }
    }
}
