package com.lifora.app.ui.assets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Ids
import com.lifora.app.domain.JsCompat
import com.lifora.app.model.Asset
import com.lifora.app.model.Reading
import com.lifora.app.model.Schedule
import com.lifora.app.model.ServiceRecord
import com.lifora.app.ui.add.AddSheet
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.Note
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import kotlinx.coroutines.launch

/** "Log reading: <asset name>" (Assets.tsx ReadingModal). A reading that looks wrong is held back with a warning until confirmed. */
@Composable
fun ReadingModal(asset: Asset, onClose: () -> Unit) {
    val app = LocalApp.current
    var date by remember { mutableStateOf(Dates.today()) }
    var v by remember { mutableStateOf<Double?>(null) }
    var warn by remember { mutableStateOf<String?>(null) }
    val last = Engine.latestReading(asset)
    fun save(force: Boolean) {
        val value = v ?: return
        val chk = Engine.checkReading(asset, date, value)
        if (!chk.ok && !force) { warn = chk.message; return }
        val reset = !chk.ok && chk.reason == "lower"
        app.update { st -> st.copy(assets = st.assets.map { if (it.id == asset.id) it.copy(readings = it.readings + Reading(Ids.uid(), date, value, if (reset) true else null)) else it }) }
        app.toast("Reading saved")
        onClose()
    }
    AddSheet(title = "Log reading: ${asset.name}", onClose = onClose, onSave = { save(warn != null) }, saveLabel = if (warn != null) "Yes, save it" else "Save") {
        Grid2(
            { MeterField(v, { v = it; warn = null }, asset.meterUnit, "Reading", hint = last?.let { "Last: ${JsCompat.num(it.value)} on ${Dates.nice(it.date)}" }) },
            { DateField(date, { x -> if (x != null) { date = x; warn = null } }, label = "Date", max = Dates.today()) },
        )
        warn?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lc.warn) }
    }
}

/** "New maintenance schedule" / "Edit maintenance schedule" (Assets.tsx ScheduleForm). */
@Composable
fun ScheduleForm(assetId: String, schedule: Schedule?, onClose: () -> Unit) {
    val app = LocalApp.current
    val asset = appState().assets.find { it.id == assetId }
    val unit = asset?.meterUnit?.takeIf { it.isNotEmpty() }
    var s by remember {
        mutableStateOf(schedule ?: Schedule(
            id = Ids.uid(), assetId = assetId, title = "", baselineDate = Dates.today(), baselineReading = Engine.latestReading(asset)?.value, reminderDays = 7, records = emptyList(),
            timeEvery = 6, timeUnit = "month", meterEvery = if (unit != null) 3000.0 else null,
        ))
    }
    val ok = s.title.trim().isNotEmpty() && ((s.timeEvery ?: 0) != 0 || (s.meterEvery ?: 0.0) != 0.0)
    AddSheet(
        title = if (schedule != null) "Edit maintenance schedule" else "New maintenance schedule", onClose = onClose, saveEnabled = ok,
        deleteLabel = if (schedule != null) "Delete" else null,
        onDelete = if (schedule != null) ({
            app.scope.launch {
                if (app.ask("Delete this schedule?", "Its service history is deleted too.", ok = "Delete", danger = true)) {
                    app.update { st -> st.copy(schedules = st.schedules.filter { it.id != s.id }) }
                    onClose()
                }
            }
        }) else null,
        onSave = {
            app.update { st ->
                val i = st.schedules.indexOfFirst { it.id == s.id }
                st.copy(schedules = if (i >= 0) st.schedules.toMutableList().also { it[i] = s } else st.schedules + s)
            }
            app.toast("Schedule saved")
            onClose()
        },
    ) {
        LTextField(s.title, { s = s.copy(title = it) }, label = "Service name", placeholder = "e.g. Engine oil change")
        Note("Set one or both. The service is due at whichever comes first.")
        RepeatBox {
            Text("Every", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            NumberField(s.timeEvery, { v -> s = s.copy(timeEvery = v?.takeIf { it != 0 }) }, label = "Every how many", min = 1, max = 999, optional = true, placeholder = "\u2014")
            SelectField(UNIT_OPTIONS, s.timeUnit ?: "month", { s = s.copy(timeUnit = it) }, sheetTitle = "Unit")
        }
        if (unit != null) RepeatBox {
            Text("or every", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            NumberField(s.meterEvery?.toInt(), { v -> s = s.copy(meterEvery = v?.takeIf { it != 0 }?.toDouble()) }, label = "Every how many $unit", min = 1, max = 9999999, step = 500, optional = true, placeholder = "\u2014", unit = unit)
        }
        Grid2(
            { DateField(s.baselineDate, { v -> if (v != null) s = s.copy(baselineDate = v) }, label = "Last done on") },
            if (unit != null) ({ MeterField(s.baselineReading, { s = s.copy(baselineReading = it) }, unit, "Reading then") }) else null,
            { NumberField(s.reminderDays, { v -> s = s.copy(reminderDays = v ?: 0) }, label = "Remind before", min = 0, max = 365, unit = "days") },
            if (unit != null) ({ MeterField(s.reminderUnits, { s = s.copy(reminderUnits = it) }, unit, "Remind when this much is left") }) else null,
        )
    }
}

/** "Record service: <schedule title>" (Assets.tsx RecordServiceModal). Also opened from Home. */
@Composable
fun RecordServiceModal(scheduleId: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val s = state.schedules.find { it.id == scheduleId }
    if (s == null) { androidx.compose.runtime.LaunchedEffect(Unit) { onClose() }; return }
    val asset = state.assets.find { it.id == s.assetId }
    val unit = asset?.meterUnit?.takeIf { it.isNotEmpty() }
    var date by remember { mutableStateOf(Dates.today()) }
    var reading by remember { mutableStateOf(Engine.latestReading(asset)?.value) }
    var cost by remember { mutableStateOf<Double?>(null) }
    var provider by remember { mutableStateOf(s.records.firstOrNull()?.provider ?: "") }
    var notes by remember { mutableStateOf("") }
    fun save() {
        val r = reading
        app.update { st ->
            val rec = ServiceRecord(Ids.uid(), date, r, cost, provider.ifEmpty { null }, notes.ifEmpty { null })
            st.copy(
                schedules = st.schedules.map { if (it.id == s.id) it.copy(records = listOf(rec) + it.records, snoozedUntil = null) else it },
                assets = st.assets.map { a ->
                    if (a.id == s.assetId && !a.meterUnit.isNullOrEmpty() && r != null && (Engine.latestReading(a)?.value ?: -1.0) < r) a.copy(readings = a.readings + Reading(Ids.uid(), date, r))
                    else a
                },
            )
        }
        app.toast("Service recorded. Next due recalculated.")
        onClose()
    }
    AddSheet(title = "Record service: ${s.title}", onClose = onClose, onSave = { save() }) {
        Grid2(
            { DateField(date, { v -> if (v != null) date = v }, label = "Date", max = Dates.today()) },
            if (unit != null) ({ MeterField(reading, { reading = it }, unit, "Reading") }) else null,
            { AmountField(cost, { cost = it }, label = "Cost", currency = state.settings.currency) },
            { LTextField(provider, { provider = it }, label = "Service provider", placeholder = "Garage or technician") },
        )
        LTextField(notes, { notes = it }, label = "Notes")
    }
}
