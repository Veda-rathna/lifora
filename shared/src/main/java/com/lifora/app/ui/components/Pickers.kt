package com.lifora.app.ui.components

import androidx.compose.runtime.ReadOnlyComposable
import com.lifora.app.ui.theme.seen
import com.lifora.app.ui.theme.LocalLiforaColors
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.uses24Hours
import com.lifora.app.platform.colorNumber
import com.lifora.app.platform.screen
import com.lifora.app.domain.money
import com.lifora.app.domain.MoneyStyle
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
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
import androidx.compose.material3.TimePickerLayoutType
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.domain.Dates
import com.lifora.app.domain.InputsParse
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.SameSize
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass
import java.time.Instant
import java.time.ZoneOffset

// ---------- shared look ----------

/** A tappable box showing a value with an icon and an optional clear button. */
@Composable
private fun PickBox(text: String, placeholder: String, icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, clearLabel: String?, onClear: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.tap).glass(Lc, Corners.Box, Lc.field),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = Space.tap).clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = "$description: ${text.ifEmpty { placeholder }}" }
                .padding(start = if (IS_COMPUTER) 14.dp else 16.dp, end = Space.sm, top = if (IS_COMPUTER) 6.dp else 10.dp, bottom = if (IS_COMPUTER) 6.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Icon(icon, null, tint = Lc.muted, modifier = Modifier.size(20.dp))
            Text(text.ifEmpty { placeholder }, style = MaterialTheme.typography.bodyLarge, color = if (text.isEmpty()) Lc.quiet else Lc.ink)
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
    val tell = tellsForm(value)
    val given = onChange
    @Suppress("NAME_SHADOWING") val onChange = { v: String? -> tell(v); given(v) }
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
            confirmButton = { SameSize { GhostButton("OK", { state.selectedDateMillis?.let { onChange(Dates.of(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }; open = false }) } },
            dismissButton = {
                SameSize { Row {
                    if (optional) GhostButton("No date", { onChange(null); open = false })
                    GhostButton("Cancel", { open = false })
                } }
            },
            colors = DatePickerDefaults.colors(containerColor = Lc.panel),
        ) {
            // Material's box keeps its own width, so the calendar stands in the middle of it
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SameSize { DatePicker(state, colors = DatePickerDefaults.colors(
                containerColor = Lc.panel, titleContentColor = Lc.muted, headlineContentColor = Lc.ink, weekdayContentColor = Lc.muted,
                subheadContentColor = Lc.muted, navigationContentColor = Lc.ink, yearContentColor = Lc.ink, currentYearContentColor = Lc.ink,
                selectedYearContainerColor = Lc.accent, selectedYearContentColor = Lc.onAccent, dayContentColor = Lc.ink,
                selectedDayContainerColor = Lc.accent, selectedDayContentColor = Lc.onAccent, todayContentColor = Lc.ink, todayDateBorderColor = Lc.muted,
                disabledDayContentColor = Lc.faint.copy(alpha = .5f),
            )) } }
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
    val tell = tellsForm(value)
    val given = onChange
    @Suppress("NAME_SHADOWING") val onChange = { v: String? -> tell(v); given(v) }
    val h24 = is24Hour ?: uses24Hours()
    val shown = if (value.isNullOrEmpty()) "" else if (h24) value else InputsParse.formatTime(value)
    val box: @Composable () -> Unit = {
        PickBox(shown, placeholder, Icons.Outlined.Schedule, label ?: "Time", { open = true }, if (optional) "Clear time" else null, { onChange(null) })
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) TimeDialog(label ?: "Choose time", value?.takeIf { it.isNotEmpty() } ?: "09:00", h24, { open = false }, if (optional) ({ onChange(null) }) else null) { onChange(it) }
}

/** The app's clock face for a time of day. [fine] adds buttons for one minute less and more. */
@Composable
fun TimeDialog(title: String, start: String, h24: Boolean, onClose: () -> Unit, onNone: (() -> Unit)? = null, fine: Boolean = false, onPick: (String) -> Unit) {
    GlassDialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) { TimePanel(title, start, h24, onClose, onNone, fine, onPick) }
}

/** The inside of [TimeDialog]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePanel(title: String, start: String, h24: Boolean, onClose: () -> Unit, onNone: (() -> Unit)? = null, fine: Boolean = false, onPick: (String) -> Unit) {
    val state = rememberTimePickerState(InputsParse.hmToMin(start) / 60, InputsParse.hmToMin(start) % 60, h24)
    // on a phone held sideways the numbers stand beside the clock, and what still does not fit scrolls
    val cfg = screen()
    val beside = cfg.screenHeightDp < cfg.screenWidthDp && cfg.screenHeightDp < 560
    Column(Modifier.widthIn(max = if (beside) 600.dp else 360.dp).verticalScroll(rememberScrollState()).padding(Space.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().semantics { heading() })
        TimePicker(state, layoutType = if (beside) TimePickerLayoutType.Horizontal else TimePickerLayoutType.Vertical, colors = TimePickerDefaults.colors(
            clockDialColor = Lc.panel2, clockDialSelectedContentColor = Lc.onAccent, clockDialUnselectedContentColor = Lc.ink, selectorColor = Lc.accent,
            containerColor = Color.Transparent, periodSelectorBorderColor = Lc.line2, periodSelectorSelectedContainerColor = Lc.panel3, periodSelectorUnselectedContainerColor = Color.Transparent,
            periodSelectorSelectedContentColor = Lc.ink, periodSelectorUnselectedContentColor = Lc.muted,
            timeSelectorSelectedContainerColor = Lc.panel3, timeSelectorUnselectedContainerColor = Lc.panel2, timeSelectorSelectedContentColor = Lc.ink, timeSelectorUnselectedContentColor = Lc.ink,
        ))
        if (fine) {
            val step = { d: Int -> val v = (state.hour * 60 + state.minute + d + 1440) % 1440; state.hour = v / 60; state.minute = v % 60 }
            MinuteSteps(InputsParse.minToHm(state.hour * 60 + state.minute).let { if (h24) it else InputsParse.formatTime(it) }, { step(-1) }, { step(1) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (onNone != null) GhostButton("No time", { onNone(); onClose() })
            GhostButton("Cancel", onClose)
            PrimaryButton("OK", { onPick(InputsParse.minToHm(state.hour * 60 + state.minute)); onClose() })
        }
    }
}

/** Minus, [text], plus: moves a clock face by exactly one minute, or one [unit]. */
@Composable
internal fun MinuteSteps(text: String, onLess: () -> Unit, onMore: () -> Unit, canLess: Boolean = true, canMore: Boolean = true, unit: String = "minute") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        StepButton(Icons.Outlined.Remove, "1 $unit less", canLess, onLess)
        Text(text, Modifier.widthIn(min = 96.dp), style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepButton(Icons.Outlined.Add, "1 $unit more", canMore, onMore)
    }
}

// ---------- duration ----------

val DurationPresets = listOf(15, 30, 60, 120)
private const val CUSTOM = -1

/** Lengths offered in the clock behind "Custom", next to the ones already in the track. */
private val MoreLengths = listOf(45, 90, 180)

/**
 * A length of time in minutes: 15m, 30m, 1h, 2h or "Custom" in one track. Custom opens the clock face ([LengthDialog]) for any
 * minute from [min] to [max]; the length picked there stands in a box below, and a tap on it opens the clock again. Nothing is
 * typed. Tapping the chosen ready length again clears it when [optional]. With [start] ('HH:mm') shows "Ends 7:30 PM".
 */
@Composable
fun DurationField(
    value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    start: String? = null, min: Int = 5, max: Int = 1440, presets: List<Int> = DurationPresets, optional: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val custom = value != null && value !in presets
    fun ends(v: Int) = start?.takeIf { it.isNotEmpty() }?.let { "Ends ${InputsParse.formatTime(InputsParse.minToHm(InputsParse.hmToMin(it) + v))}" }
    val box: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            GlassTabs<Int?>(
                presets.filter { it in min..max }.map { it to InputsParse.shortDuration(it) } + (CUSTOM to "Custom"), if (custom) CUSTOM else value,
                { p -> if (p == CUSTOM) open = true else onChange(if (value == p && optional) null else p) },
                Modifier.fillMaxWidth().semantics { contentDescription = "${label ?: "Length"}, ${if (value == null) "not set" else InputsParse.formatDuration(value)}" },
                stretch = true, radio = true,
            )
            if (custom) PickBox(InputsParse.formatDuration(value), "", Icons.Outlined.Schedule, "Custom length", { open = true }, if (optional) "Clear length" else null, { onChange(null) })
            if (value != null) ends(value)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
        }
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) LengthDialog(
        "Choose length", value ?: 60, { open = false }, if (start.isNullOrEmpty()) null else ({ ends(it) }),
        least = min, most = max, quick = MoreLengths.filter { it in min..max }, hoursFirst = true,
    ) { onChange(it) }
}

// ---------- amount ----------

/**
 * Money. Pass `appState().settings.money`: the sign stands before or after the number, digits are grouped when the box is not
 * being edited, and a "= 45,000" line shows them while typing. With [onSign] the sign can be pressed, to pick another currency.
 */
@Composable
fun AmountField(
    value: Double?, onChange: (Double?) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, error: String? = null,
    currency: MoneyStyle, placeholder: String = "0", onDone: (() -> Unit)? = null, onSign: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(currency.raw(value)) }
    // a value that did not come from these keys (spoken, picked) replaces the text, also while the box is being edited
    val seen = remember { arrayOf(value) }
    val typing = remember { booleanArrayOf(false) }
    if (value != seen[0]) { if (!typing[0]) text = currency.raw(value); seen[0] = value }
    typing[0] = false
    val shown = if (focused) text else if (value == null) "" else currency.plain(value)
    val field: @Composable () -> Unit = {
        Box(Modifier.onFocusChanged { st -> val f = st.hasFocus; if (f && !focused) text = currency.raw(value); focused = f }) {
            LTextField(
                shown, { t ->
                    val clean = t.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }
                    text = clean
                    typing[0] = true
                    onChange(currency.read(clean))
                },
                placeholder = placeholder, prefix = currency.sign.takeIf { it.isNotEmpty() && !currency.after }, suffix = currency.sign.takeIf { it.isNotEmpty() && currency.after }, description = label ?: "Amount", error = null, onSign = onSign, signSays = "Currency: ${currency.currency.name}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (onDone != null) ImeAction.Done else ImeAction.Unspecified),
                keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
            )
        }
    }
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            field()
            val v = currency.read(text)
            if (focused && v != null && Math.abs(v) >= 1000) Text("= ${currency.format(v)}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
    if (label != null) Field(label, modifier, hint, error, content) else Column(modifier) { content() }
}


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
            Box(Modifier.weight(1f).then(Modifier.widthIn(min = 112.dp))) {
                LTextField(text, { t ->
                    // a minus may be typed anywhere: the number 0 is often still in the box
                val digits = t.filter { it.isDigit() }
                text = if (min < 0 && '-' in t) "-" + digits.trimStart('0') else digits
                    val n = text.toIntOrNull()
                    if (n != null) onChange(n.coerceIn(min, max)) else if (optional) onChange(null)
                }, placeholder = placeholder, suffix = unit, description = label ?: "Number", keyboardOptions = KeyboardOptions(keyboardType = if (min < 0) KeyboardType.Text else KeyboardType.Number)) // number keys have no minus on some phones
            }
            StepButton(Icons.Outlined.Add, "Increase ${label ?: "number"}", enabled = (value ?: min) < max) { onChange(((value ?: (min - step)) + step).coerceIn(min, max)) }
        }
    }
    if (label != null) Field(label, modifier, hint, error, content) else Column(modifier) { content() }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(Space.tap).glass(Lc), enabled = enabled) {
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
@Composable
@ReadOnlyComposable
fun parseHexColor(hex: String?): Color = LocalLiforaColors.current.seen(hexColor(hex))

/** The same exactly as given, for what is always dark (widgets). */
fun hexColor(hex: String?): Color = try { Color(colorNumber(hex ?: "#7f7f7f")) } catch (_: Exception) { Color(0xFF7F7F7F) }

internal fun onColor(c: Color): Color = if (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.6f) Color(0xFF111113) else Color.White

/** The colour as a field with its name above, like the fields beside it; tap opens the palette. [inline] shows the palette directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorField(
    value: String?, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null,
    colors: List<String> = ColorPalette, inline: Boolean = false,
) {
    if (inline) {
        if (label != null) Field(label, modifier, hint) { Swatches(value, colors, onChange) } else Column(modifier) { Swatches(value, colors, onChange) }
        return
    }
    var open by remember { mutableStateOf(false) }
    val name = label ?: "Colour"
    Field(name, modifier, hint) {
        InputBox(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = name }) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = if (IS_COMPUTER) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(parseHexColor(value)))
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
            }
        }
    }
    if (open) GlassSheet({ open = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Space.lg, end = Space.lg, bottom = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Swatches(value, colors) { onChange(it); open = false }
        }
    }
}

/** Palette of swatches; the chosen one shows a tick. */
/** What TalkBack says for a colour of the palette. */
internal fun colourName(hex: String): String = when (hex.lowercase()) {
    "#1f77b4" -> "Dark blue"; "#4c78a8" -> "Steel blue"; "#8fbcff" -> "Light blue"; "#6fd6ff" -> "Sky blue"; "#17becf" -> "Turquoise"; "#2ca02c" -> "Green"
    "#6be3b0" -> "Mint"; "#bcbd22" -> "Olive"; "#ffc15e" -> "Yellow"; "#ff7f0e" -> "Orange"; "#d62728" -> "Red"; "#ff8fa3" -> "Coral"
    "#e377c2" -> "Pink"; "#f2a0c0" -> "Light pink"; "#9467bd" -> "Dark purple"; "#b69cff" -> "Purple"; "#8c564b" -> "Brown"; "#7f7f7f" -> "Grey"
    else -> "Another colour"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(value: String?, colors: List<String>, onChange: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (hex in colors) {
            val on = hex.equals(value, ignoreCase = true)
            val c = parseHexColor(hex)
            Box(
                Modifier.size(Space.tap).clickable(role = Role.RadioButton, onClickLabel = null) { onChange(hex) }
                    .semantics { selected = on; contentDescription = colourName(hex) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(c).border(if (on) 2.dp else 1.dp, if (on) Lc.ink else Lc.line2, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Outlined.Check, null, tint = onColor(c), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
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
                    (if (IS_COMPUTER) Modifier.width(44.dp) else Modifier.weight(1f)).heightIn(min = Space.tap).clickable(role = Role.Checkbox) { onChange(if (on) value - d else (value + d).sorted()) }
                        .semantics { selected = on; contentDescription = DAY_NAMES[d] },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(if (IS_COMPUTER) 32.dp else 38.dp).clip(CircleShape).background(if (on) Lc.accent else Lc.panel2).border(1.dp, if (on) Color.Transparent else Lc.line2, CircleShape), contentAlignment = Alignment.Center) {
                        Text(DAY_LETTERS[d], style = MaterialTheme.typography.labelLarge, color = if (on) Lc.onAccent else Lc.ink)
                    }
                }
            }
        }
    }
    if (label != null) Field(label, modifier, hint, null, content) else Column(modifier) { content() }
}

/** "Every 3 months" on one line: minus, number, plus and the unit. The unit drops to a second line on tiny phones and with large text. */
@Composable
fun IntervalField(
    every: Int, onEvery: (Int) -> Unit, unit: String, onUnit: (String) -> Unit, units: List<Pair<String, String>>, label: String,
    modifier: Modifier = Modifier, hint: String? = null, max: Int = 9999,
) {
    val tight = screen().screenWidthDp < 340 || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Field(label, modifier, hint) {
        val number: @Composable (Modifier) -> Unit = { m ->
            Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                StepButton(Icons.Outlined.Remove, "Decrease $label", enabled = every > 1) { onEvery(every - 1) }
                var text by remember(every) { mutableStateOf("$every") }
                LTextField(text, { t -> text = t.filter { it.isDigit() }.take(max.toString().length); text.toIntOrNull()?.let { if (it >= 1) onEvery(it.coerceAtMost(max)) } }, Modifier.weight(1f), description = label,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                StepButton(Icons.Outlined.Add, "Increase $label", enabled = every < max) { onEvery(every + 1) }
            }
        }
        val pick: @Composable (Modifier) -> Unit = { m -> SelectField(units, unit, onUnit, m, sheetTitle = label) }
        if (tight) Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { number(Modifier.fillMaxWidth()); pick(Modifier.fillMaxWidth()) }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) { number(Modifier.weight(1.25f)); pick(Modifier.weight(1f)) }
    }
}
