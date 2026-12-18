package com.lifora.app.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.FormSheet
import com.lifora.app.ui.components.FormSheetBody
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.components.currencySymbol
import com.lifora.app.ui.components.groupAmount
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Screenshots draw the sheets inline (a real sheet is a separate window). Set true there. */
internal val LocalInlineSheets = compositionLocalOf { false }

/** The web Modal for every add/edit form: a sheet with title, scrolling body and Cancel / Save footer (optional Delete). */
@Composable
internal fun AddSheet(
    title: String, onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true,
    deleteLabel: String? = null, onDelete: (() -> Unit)? = null, saveLabel: String = "Save",
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalInlineSheets.current) {
        val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
        Box(
            Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
        ) {
            Surface((if (wide) Modifier.widthIn(max = 560.dp) else Modifier).fillMaxWidth(), color = Lc.panel, contentColor = Lc.ink, shape = MaterialTheme.shapes.extraLarge) {
                FormSheetBody(title, onClose, saveLabel, onSave, saveEnabled, deleteLabel, onDelete, true, "Cancel", fill = !wide, content = content)
            }
        }
    } else {
        FormSheet(title, onClose, primaryLabel = saveLabel, onPrimary = onSave, primaryEnabled = saveEnabled, secondaryLabel = deleteLabel, onSecondary = onDelete, content = content)
    }
}

/** Two fields side by side from 600dp, stacked below it (the web's .grid2). */
@Composable
internal fun Grid2(a: (@Composable () -> Unit)?, b: (@Composable () -> Unit)? = null, c: (@Composable () -> Unit)? = null, d: (@Composable () -> Unit)? = null) {
    Grid2List(listOfNotNull(a, b, c, d))
}

/** [Grid2] for any number of fields. */
@Composable
internal fun Grid2List(items: List<@Composable () -> Unit>) {
    if (LocalConfiguration.current.screenWidthDp >= WIDE_DP) {
        for (pair in items.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for (it in pair) Column(Modifier.weight(1f)) { it() }
            if (pair.size == 1) Column(Modifier.weight(1f)) {}
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) { for (it in items) it() }
    }
}

/** The web's `<details class="form-more">`: a row that opens and closes a group of fields. */
@Composable
internal fun MoreDetails(open: Boolean, onToggle: (Boolean) -> Unit, label: String = "More details", content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).clip(RoundedCornerShape(12.dp)).background(Lc.panel2)
                .clickable(role = Role.Button) { onToggle(!open) }
                .semantics { stateDescription = if (open) "Open" else "Closed" }
                .padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
        }
        if (open) Column(verticalArrangement = Arrangement.spacedBy(Space.lg), content = content)
    }
}

/** A little muted paragraph (the web's .muted.small / .hint). */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, bad: Boolean = false) {
    Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = if (bad) Lc.bad else Lc.muted)
}

/** Comma separated day offsets, e.g. "30, 7, 1" (OffsetsInput): 0-365, no repeats, biggest first. */
@Composable
internal fun OffsetsField(value: List<Int>, onChange: (List<Int>) -> Unit, label: String, hint: String? = null) {
    var text by remember { mutableStateOf(value.joinToString(", ")) }
    LTextField(
        text, { t ->
            text = t
            onChange(parseOffsets(t))
        },
        label = label, hint = hint, placeholder = "e.g. 7, 1, 0",
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
    )
}

internal fun parseOffsets(t: String): List<Int> =
    t.split(Regex("[,\\s]+")).mapNotNull { it.toDoubleOrNull() }.filter { it.isFinite() && it >= 0 && it <= 365 }.map { it.toInt() }
        .distinct().sortedDescending()

/** Category select: "No category" (or [emptyLabel]) plus every category. Value "" means none. */
@Composable
internal fun CategoryField(state: State, value: String?, onChange: (String?) -> Unit, label: String = "Category", emptyLabel: String = "No category") {
    SelectField(
        listOf("" to emptyLabel) + state.categories.map { it.id to it.name }, value ?: "", { onChange(it.ifEmpty { null }) },
        label = label, placeholder = emptyLabel,
    )
}

/** "12,000" style money: symbol + Indian grouping, no decimals unless fractional; a dash for nothing. */
internal fun money(n: Double?, currency: String): String =
    if (n == null) "\u2014" else (if (n < 0) "-" else "") + currencySymbol(currency) + groupAmount(Math.abs(n), currency)

internal fun today(): String = Dates.today()

internal fun <T> List<T>.replaceOrAddFirst(match: (T) -> Boolean, item: T): List<T> {
    val i = indexOfFirst(match)
    return if (i >= 0) toMutableList().also { it[i] = item } else listOf(item) + this
}
