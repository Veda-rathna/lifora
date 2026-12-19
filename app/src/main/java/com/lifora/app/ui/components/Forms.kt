package com.lifora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass

/** Width in dp from which forms open as a centred dialog instead of a bottom sheet. */
const val WIDE_DP = 600

@Composable
internal fun isWide(): Boolean = LocalConfiguration.current.screenWidthDp >= WIDE_DP

/**
 * The native version of the web Modal used by every add/edit form.
 * Phones: full-height bottom sheet. Width >= 600dp: centred dialog, at most 560dp wide.
 * Sticky header (title + close) and sticky footer (Cancel + primary, optional secondary action
 * such as Delete on the left). The content scrolls and keeps clear of the keyboard. Back closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(
    title: String,
    onDismiss: () -> Unit,
    primaryLabel: String = "Save",
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    secondaryDanger: Boolean = true,
    cancelLabel: String = "Cancel",
    content: @Composable ColumnScope.() -> Unit,
) {
    if (isWide()) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val maxH = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
            Surface(
                Modifier.widthIn(max = 560.dp).fillMaxWidth(0.92f).heightIn(max = maxH).imePadding(),
                shape = RoundedCornerShape(24.dp), color = Lc.panel, contentColor = Lc.ink,
            ) {
                FormSheetBody(title, onDismiss, primaryLabel, onPrimary, primaryEnabled, secondaryLabel, onSecondary, secondaryDanger, cancelLabel, fill = false, content = content)
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Lc.panel, contentColor = Lc.ink, dragHandle = null,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            FormSheetBody(title, onDismiss, primaryLabel, onPrimary, primaryEnabled, secondaryLabel, onSecondary, secondaryDanger, cancelLabel, fill = true, content = content)
        }
    }
}

/** The inside of [FormSheet] (header, scrolling body, footer). Public so galleries and previews can show it inline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormSheetBody(
    title: String, onDismiss: () -> Unit, primaryLabel: String, onPrimary: () -> Unit, primaryEnabled: Boolean,
    secondaryLabel: String?, onSecondary: (() -> Unit)?, secondaryDanger: Boolean, cancelLabel: String, fill: Boolean,
    modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit,
) {
    Column((if (fill) modifier.fillMaxHeight(0.96f) else modifier).fillMaxWidth().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = Space.sm).semantics { heading() })
            IconButton(onClick = onDismiss, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Column(
            Modifier.weight(1f, fill = fill).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg, vertical = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.lg), content = content,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        FlowRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (secondaryLabel != null && onSecondary != null) {
                GhostButton(secondaryLabel, onSecondary, danger = secondaryDanger)
                Spacer(Modifier.weight(1f))
            }
            GhostButton(cancelLabel, onDismiss)
            PrimaryButton(primaryLabel, onPrimary, enabled = primaryEnabled)
        }
    }
}

/** Label above, control, then a hint (muted) or an error (red) below. Like the web Field. */
@Composable
fun Field(label: String, modifier: Modifier = Modifier, hint: String? = null, error: String? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Lc.muted)
        content()
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = Lc.bad, modifier = Modifier.semantics { this.error(error) })
        else if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = Lc.faint)
    }
}

/** The grey rounded box every input sits in (48dp tall at least). */
@Composable
internal fun InputBox(modifier: Modifier = Modifier, bad: Boolean = false, pill: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = Space.tap)
            .then(if (pill && !bad) Modifier.glass(Lc) else Modifier.clip(RoundedCornerShape(12.dp)).background(Lc.panel2).border(1.dp, if (bad) Lc.bad else Lc.line, RoundedCornerShape(12.dp)))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

/** Text input, one line or several. Pass [label] to get the label-above layout; [description] is the TalkBack name when no label. */
@Composable
fun LTextField(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, hint: String? = null, error: String? = null, placeholder: String = "",
    singleLine: Boolean = true, minLines: Int = 1, enabled: Boolean = true, description: String? = null,
    prefix: String? = null, suffix: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None, pill: Boolean = false,
) {
    val box: @Composable () -> Unit = {
        InputBox(bad = error != null, pill = pill) {
            BasicTextField(
                value, onChange, enabled = enabled, singleLine = singleLine, minLines = if (singleLine) 1 else minLines,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Lc.ink), cursorBrush = SolidColor(Lc.ink),
                keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, visualTransformation = visualTransformation,
                modifier = Modifier.fillMaxWidth().then(if (label == null && description != null) Modifier.semantics { contentDescription = description } else Modifier),
                decorationBox = { inner ->
                    Row(Modifier.padding(horizontal = if (pill) Space.lg + 2.dp else Space.md, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (prefix != null) Text(prefix, style = MaterialTheme.typography.bodyLarge, color = Lc.muted, modifier = Modifier.padding(end = 6.dp))
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Lc.faint)
                            inner()
                        }
                        if (suffix != null) Text(suffix, style = MaterialTheme.typography.bodyLarge, color = Lc.muted, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip, modifier = Modifier.padding(start = 6.dp).widthIn(max = 48.dp))
                    }
                },
            )
        }
    }
    if (label != null) Field(label, modifier, hint, error, box)
    else Column(modifier) {
        box()
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = Lc.bad, modifier = Modifier.padding(top = 6.dp))
        else if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = Lc.faint, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A row with a title (and small line under it) and a switch on the right. The whole row toggles. */
@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, sub: String? = null, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.row).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .semantics(mergeDescendants = true) { stateDescription = if (checked) "On" else "Off" }
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        Switch(
            checked, null, enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Lc.onAccent, checkedTrackColor = Lc.accent, uncheckedThumbColor = Lc.muted, uncheckedTrackColor = Lc.panel3, uncheckedBorderColor = Lc.line2),
        )
    }
}

/** A row with a checkbox on the left and the label wrapping on the right. */
@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, sub: String? = null, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.tap).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Checkbox) { onChange(!checked) }
            .semantics(mergeDescendants = true) { toggleableState = if (checked) ToggleableState.On else ToggleableState.Off },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, null, enabled = enabled, modifier = Modifier.padding(horizontal = Space.sm),
            colors = CheckboxDefaults.colors(checkedColor = Lc.accent, checkmarkColor = Lc.onAccent, uncheckedColor = Lc.muted))
        Column(Modifier.weight(1f).padding(vertical = Space.xs)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}

/** One selectable chip (48dp tall touch area, 40dp look). */
@Composable
internal fun LChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(modifier.heightIn(min = Space.tap).clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick, interactionSource = remember { MutableInteractionSource() }, indication = null)
        .semantics { this.selected = selected }, contentAlignment = Alignment.Center) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (selected) Lc.onAccent else Lc.ink,
            modifier = Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (selected) Lc.accent else Lc.panel2)
                .border(1.dp, if (selected) Color.Transparent else Lc.line2, CircleShape)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

/** Wrapping row of choices, one selected (the web's segmented choices). Labels wrap onto the next line, never cut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        for ((v, label) in options) LChip(label, v == value, { onChange(v) })
    }
}

/**
 * A field that shows the chosen option and opens a bottom sheet list on tap (never a native dropdown).
 * [options] are (value, label) pairs. With [label] it gets the label-above layout.
 */
@Composable
fun SelectField(
    options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, hint: String? = null, error: String? = null, placeholder: String = "Choose", sheetTitle: String? = label,
) {
    var open by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == value }?.second
    val box: @Composable () -> Unit = {
        InputBox(bad = error != null, onClick = { open = true }, modifier = Modifier.semantics {
            contentDescription = "${label ?: sheetTitle ?: "Choose"}: ${shown ?: placeholder}"
        }) {
            Row(Modifier.padding(start = Space.md, end = Space.sm, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shown ?: placeholder, style = MaterialTheme.typography.bodyLarge, color = if (shown == null) Lc.faint else Lc.ink, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
            }
        }
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) OptionSheet(sheetTitle, options, value, { open = false }) { onChange(it); open = false }
}

/** Same as [SelectField] (the web's Select / Chooser). */
@Composable
fun Chooser(options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, placeholder: String = "Choose") =
    SelectField(options, value, onChange, modifier, label = label, placeholder = placeholder)

/** Bottom sheet list with a tick on the chosen row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionSheet(title: String?, options: List<Pair<String, String>>, value: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Lc.panel, contentColor = Lc.ink,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.sm).semantics { heading() })
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                for ((v, label) in options) {
                    val on = v == value
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Space.row).clickable(role = Role.RadioButton) { onPick(v) }
                            .semantics { selected = on }.padding(horizontal = Space.lg, vertical = Space.sm),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (on) Lc.ink else Lc.muted, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Lc.ink)
                    }
                }
            }
        }
    }
}
