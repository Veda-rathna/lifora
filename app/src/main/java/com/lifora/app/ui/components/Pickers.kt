package com.lifora.app.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lifora.app.domain.Dates
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// ---------- small helpers (TODO(merge): use InputsParse once domain/InputsParse.kt lands) ----------

// TODO(merge): use InputsParse
private fun hmToMin(hm: String): Int { val p = hm.split(':'); return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0) }
// TODO(merge): use InputsParse
private fun minToHm(n: Int): String { val m = ((n % 1440) + 1440) % 1440; return "%02d:%02d".format(m / 60, m % 60) }
// TODO(merge): use InputsParse
internal fun formatTime12(hm: String?): String {
    if (hm.isNullOrEmpty()) return ""
    val n = hmToMin(hm); val h = n / 60; val m = n % 60
    return "${(h + 11) % 12 + 1}:${"%02d".format(m)} ${if (h < 12) "AM" else "PM"}"
}
// TODO(merge): use InputsParse
internal fun formatDuration(min: Int?): String {
    if (min == null) return ""
    val h = min / 60; val m = min % 60
    return if (h == 0) "$m min" else if (m == 0) "$h h" else "$h h $m min"
}
// TODO(merge): use InputsParse
internal fun shortDuration(min: Int): String { val h = min / 60; val m = min % 60; return if (h == 0) "${m}m" else if (m == 0) "${h}h" else "${h}h ${m}m" }
// TODO(merge): use InputsParse
internal fun parseDurationText(text: String): Int? {
    val s = text.trim().lowercase()
    if (s.isEmpty()) return null
    if (Regex("^half( an)? ?h(ou)?r$").matches(s)) return 30
    Regex("^(\\d+(?:\\.\\d+)?)$").matchEntire(s)?.let { return Math.round(it.groupValues[1].toDouble()).toInt() }
    Regex("^(\\d+):(\\d{1,2})$").matchEntire(s)?.let { return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    val m = Regex("^(?:(\\d+(?:\\.\\d+)?)\\s*(?:h|hr|hrs|hour|hours))?\\s*(?:(\\d+)\\s*(?:m|min|mins|minute|minutes)?)?$").matchEntire(s) ?: return null
    if (m.groupValues[1].isEmpty() && m.groupValues[2].isEmpty()) return null
    val h = m.groupValues[1].takeIf { it.isNotEmpty() }?.toDouble()?.times(60) ?: 0.0
    val mm = m.groupValues[2].takeIf { it.isNotEmpty() }?.toInt() ?: 0
    return Math.round(h + mm).toInt()
}
// TODO(merge): use InputsParse
fun currencySymbol(code: String = "INR"): String = when (code) {
    "INR" -> "₹"; "USD" -> "$"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; "AUD" -> "A$"; "CAD" -> "C$"; else -> code
}
/** 4500000 -> "45,00,000" for INR (Indian grouping), "4,500,000" for others; up to 2 decimals. */
// TODO(merge): use InputsParse
fun groupAmount(n: Double?, currency: String = "INR"): String {
    if (n == null || n.isNaN() || n.isInfinite()) return ""
    val neg = n < 0
    val rounded = Math.round(Math.abs(n) * 100) / 100.0
    val whole = rounded.toLong()
    val frac = Math.round((rounded - whole) * 100).toInt()
    val d = whole.toString()
    val grouped = if (currency == "INR" && d.length > 3) {
        val head = d.dropLast(3); val tail = d.takeLast(3)
        head.reversed().chunked(2).joinToString(",").reversed() + "," + tail
    } else d.reversed().chunked(3).joinToString(",").reversed()
    val f = if (frac == 0) "" else "." + "%02d".format(frac).trimEnd('0')
    return (if (neg) "-" else "") + grouped + f
}

// ---------- shared look ----------

/** A tappable box showing a value with an icon and an optional clear button. */
@Composable
private fun PickBox(text: String, placeholder: String, icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, clearLabel: String?, onClear: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.tap).clip(RoundedCornerShape(12.dp)).background(Lc.panel2)
            .border(1.dp, Lc.line, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = Space.tap).clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = "$description: ${text.ifEmpty { placeholder }}" }
                .padding(start = Space.md, end = Space.sm, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Icon(icon, null, tint = Lc.muted, modifier = Modifier.size(20.dp))
            Text(text.ifEmpty { placeholder }, style = MaterialTheme.typography.bodyLarge, color = if (text.isEmpty()) Lc.faint else Lc.ink)
        }
        if (clearLabel != null && onClear != null && text.isNotEmpty()) {
            IconButton(onClick = onClear, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = clearLabel, tint = Lc.muted, modifier = Modifier.size(18.dp)) }
        }
    }
}

// ---------- date ----------

/**
 * A date ('YYYY-MM-DD' or null). Shows "18 Dec"; tap opens the Material 3 date picker.
 * [optional] adds a clear button (the web's "Clear date"). [min]/[max] limit the choice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    value: String?, onChange: (String?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    optional: Boolean = false, placeholder: String = if (optional) "No date" else "Pick a date", min: String? = null, max: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val box: @Composable () -> Unit = {
        PickBox(if (value.isNullOrEmpty()) "" else Dates.nice(value), placeholder, Icons.Outlined.CalendarToday, label ?: "Date", { open = true }, if (optional) "Clear date" else null, { onChange(null) })
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) {
        fun ms(s: String) = Dates.toLocal(s).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = ms(value?.takeIf { it.isNotEmpty() } ?: Dates.today()),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Dates.of(Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate())
                    return (min == null || d >= min) && (max == null || d <= max)
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { GhostButton("OK", { state.selectedDateMillis?.let { onChange(Dates.of(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }; open = false }) },
            dismissButton = {
                Row {
                    if (optional) GhostButton("No date", { onChange(null); open = false })
                    GhostButton("Cancel", { open = false })
                }
            },
            colors = DatePickerDefaults.colors(containerColor = Lc.panel),
        ) {
            DatePicker(state, colors = DatePickerDefaults.colors(
                containerColor = Lc.panel, titleContentColor = Lc.muted, headlineContentColor = Lc.ink, weekdayContentColor = Lc.muted,
                subheadContentColor = Lc.muted, navigationContentColor = Lc.ink, yearContentColor = Lc.ink, currentYearContentColor = Lc.ink,
                selectedYearContainerColor = Lc.accent, selectedYearContentColor = Lc.onAccent, dayContentColor = Lc.ink,
                selectedDayContainerColor = Lc.accent, selectedDayContentColor = Lc.onAccent, todayContentColor = Lc.ink, todayDateBorderColor = Lc.muted,
                disabledDayContentColor = Lc.faint.copy(alpha = .5f),
            ))
        }
    }
}

// ---------- time ----------

/** A time of day ('HH:mm' or null). Tap opens the Material 3 time picker; 12 or 24 hour follows the device. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(
    value: String?, onChange: (String?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    optional: Boolean = false, placeholder: String = if (optional) "Any time" else "Pick a time", is24Hour: Boolean? = null,
) {
    var open by remember { mutableStateOf(false) }
    val h24 = is24Hour ?: DateFormat.is24HourFormat(LocalContext.current)
    val shown = if (value.isNullOrEmpty()) "" else if (h24) value else formatTime12(value)
    val box: @Composable () -> Unit = {
        PickBox(shown, placeholder, Icons.Outlined.Schedule, label ?: "Time", { open = true }, if (optional) "Clear time" else null, { onChange(null) })
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) {
        val start = value?.takeIf { it.isNotEmpty() } ?: "09:00"
        val state = rememberTimePickerState(hmToMin(start) / 60, hmToMin(start) % 60, h24)
        Dialog(onDismissRequest = { open = false }) {
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Lc.panel).padding(Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(label ?: "Choose time", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                TimePicker(state, colors = TimePickerDefaults.colors(
                    clockDialColor = Lc.panel2, clockDialSelectedContentColor = Lc.onAccent, clockDialUnselectedContentColor = Lc.ink, selectorColor = Lc.accent,
                    containerColor = Lc.panel, periodSelectorBorderColor = Lc.line2, periodSelectorSelectedContainerColor = Lc.panel3, periodSelectorUnselectedContainerColor = Color.Transparent,
                    periodSelectorSelectedContentColor = Lc.ink, periodSelectorUnselectedContentColor = Lc.muted,
                    timeSelectorSelectedContainerColor = Lc.panel3, timeSelectorUnselectedContainerColor = Lc.panel2, timeSelectorSelectedContentColor = Lc.ink, timeSelectorUnselectedContentColor = Lc.ink,
                ))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (optional) GhostButton("No time", { onChange(null); open = false })
                    GhostButton("Cancel", { open = false })
                    PrimaryButton("OK", { onChange(minToHm(state.hour * 60 + state.minute)); open = false })
                }
            }
        }
    }
}

// ---------- duration ----------

val DurationPresets = listOf(15, 30, 45, 60, 90, 120)

/**
 * A length of time in minutes. Quick choices 15/30/45/60/90/120 min plus "Custom" (type "45", "1h30", "1.5h").
 * Min 5, max 1440 like the web. With [start] ('HH:mm') shows "Ends 7:30 PM".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationField(
    value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    start: String? = null, min: Int = 5, max: Int = 1440, presets: List<Int> = DurationPresets, optional: Boolean = true,
) {
    var custom by remember { mutableStateOf(value != null && value !in presets) }
    var text by remember { mutableStateOf(if (value != null && value !in presets) formatDuration(value) else "") }
    var bad by remember { mutableStateOf(false) }
    val box: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlowRow(Modifier.fillMaxWidth().semantics { contentDescription = "${label ?: "Length"}, ${if (value == null) "not set" else formatDuration(value)}" }, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (p in presets.filter { it in min..max }) LChip(shortDuration(p), value == p && !custom, {
                    custom = false; onChange(if (value == p && optional) null else p)
                })
                LChip("Custom", custom, { custom = true; if (text.isEmpty() && value != null) text = formatDuration(value) })
            }
            if (custom) {
                LTextField(text, { t ->
                    text = t
                    val v = parseDurationText(t)
                    if (t.isBlank()) { bad = false; onChange(null) }
                    else if (v != null && v > 0) { bad = false; onChange(v.coerceIn(min, max)) } else bad = true
                }, placeholder = "Length, like 1h 30m or 90", description = "Custom length", error = if (bad) "Try 45, 1h30 or 1.5h" else null)
            }
            if (start != null && value != null) Text("Ends ${formatTime12(minToHm(hmToMin(start) + value))}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
}

// ---------- amount ----------

/**
 * Money. Currency symbol prefix (pass `appState().settings.currency`, default INR), decimal keyboard,
 * Indian digit grouping when not focused and as a live "= 45,000" line while typing.
 */
@Composable
fun AmountField(
    value: Double?, onChange: (Double?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    currency: String = "INR", placeholder: String = "0",
) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(rawAmount(value)) }
    // follow outside changes while the box is not being edited
    val shown = if (focused) text else if (value == null) "" else groupAmount(value, currency)
    val field: @Composable () -> Unit = {
        Box(Modifier.onFocusChanged { st -> val f = st.hasFocus; if (f && !focused) text = rawAmount(value); focused = f }) {
            LTextField(
                shown, { t ->
                    val clean = t.filter { it.isDigit() || it == '.' || it == '-' }
                    text = clean
                    onChange(clean.toDoubleOrNull()?.let { Math.round(it * 100) / 100.0 })
                },
                placeholder = placeholder, prefix = currencySymbol(currency), description = label ?: "Amount", error = null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            field()
            val v = text.toDoubleOrNull()
            if (focused && v != null && Math.abs(v) >= 1000) Text("= ${currencySymbol(currency)}${groupAmount(v, currency)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
    if (label != null) Field(label, modifier, hint, error, content) else Column(modifier) { content() }
}

private fun rawAmount(v: Double?): String = if (v == null) "" else if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()

// ---------- number ----------

/** A whole number with - and + buttons (48dp), optional unit after it and limits. */
@Composable
fun NumberField(
    value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    min: Int = 0, max: Int = 9999, step: Int = 1, unit: String? = null, optional: Boolean = false, placeholder: String = "0",
) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "") }
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            StepButton(Icons.Outlined.Remove, "Decrease ${label ?: "number"}", enabled = (value ?: min) > min) { onChange(((value ?: (min + step)) - step).coerceIn(min, max)) }
            Box(Modifier.weight(1f)) {
                LTextField(text, { t ->
                    text = t.filter { it.isDigit() }
                    val n = text.toIntOrNull()
                    if (n != null) onChange(n.coerceIn(min, max)) else if (optional) onChange(null)
                }, placeholder = placeholder, suffix = unit, description = label ?: "Number", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            StepButton(Icons.Outlined.Add, "Increase ${label ?: "number"}", enabled = (value ?: min) < max) { onChange(((value ?: (min - step)) + step).coerceIn(min, max)) }
        }
    }
    if (label != null) Field(label, modifier, hint, error, content) else Column(modifier) { content() }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(Space.tap).clip(CircleShape).background(Lc.panel2), enabled = enabled) {
        Icon(icon, contentDescription = description, tint = if (enabled) Lc.ink else Lc.faint.copy(alpha = .5f))
    }
}

// ---------- colour ----------

/** The web app's 18 colours (inputs.tsx ColorInput). */
val ColorPalette = listOf(
    "#1f77b4", "#4c78a8", "#8fbcff", "#6fd6ff", "#17becf", "#2ca02c", "#6be3b0", "#bcbd22", "#ffc15e",
    "#ff7f0e", "#d62728", "#ff8fa3", "#e377c2", "#f2a0c0", "#9467bd", "#b69cff", "#8c564b", "#7f7f7f",
)

/** '#rrggbb' to Color, grey when it cannot be read. */
fun parseHexColor(hex: String?): Color = try { Color(android.graphics.Color.parseColor(hex ?: "#7f7f7f")) } catch (_: Exception) { Color(0xFF7F7F7F) }

private fun onColor(c: Color): Color = if (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.6f) Color(0xFF111113) else Color.White

/** Palette of swatches; the chosen one shows a tick. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorField(
    value: String?, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null,
    colors: List<String> = ColorPalette,
) {
    val content: @Composable () -> Unit = {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (hex in colors) {
                val on = hex.equals(value, ignoreCase = true)
                val c = parseHexColor(hex)
                Box(
                    Modifier.size(Space.tap).clickable(role = Role.RadioButton, onClickLabel = null) { onChange(hex) }
                        .semantics { selected = on; contentDescription = "Colour $hex" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(c).border(if (on) 2.dp else 1.dp, if (on) Lc.ink else Lc.line2, CircleShape), contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Outlined.Check, null, tint = onColor(c), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    if (label != null) Field(label, modifier, hint, null, content) else Column(modifier) { content() }
}

// ---------- weekdays ----------

private val DAY_LETTERS = listOf("S", "M", "T", "W", "T", "F", "S")
private val DAY_NAMES = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

/** S M T W T F S toggles; 0 = Sunday (like the web's `days`). */
@Composable
fun WeekdaysField(value: List<Int>, onChange: (List<Int>) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null) {
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (d in 0..6) {
                val on = d in value
                Box(
                    Modifier.weight(1f).heightIn(min = Space.tap).clickable(role = Role.Checkbox) { onChange(if (on) value - d else (value + d).sorted()) }
                        .semantics { selected = on; contentDescription = DAY_NAMES[d] },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) Lc.accent else Lc.panel2).border(1.dp, if (on) Color.Transparent else Lc.line2, CircleShape), contentAlignment = Alignment.Center) {
                        Text(DAY_LETTERS[d], style = MaterialTheme.typography.labelLarge, color = if (on) Lc.onAccent else Lc.ink)
                    }
                }
            }
        }
    }
    if (label != null) Field(label, modifier, hint, null, content) else Column(modifier) { content() }
}
