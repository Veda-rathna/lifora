package com.lifora.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.ui.components.ColorField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// Building blocks of the Settings page (More.tsx / SettingsMore.tsx): SHead, SRow, SwitchRow.
// They are internal to the app module so the notification and Google Calendar sections can use the same rows.

/** Section heading (the web's `SHead`). */
@Composable
internal fun SHead(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.xl, bottom = Space.md).semantics { heading() })
}

/** The grey card a section sits in. Rows draw a thin line above themselves; the card hides the first one. */
@Composable
internal fun SCard(content: @Composable ColumnScope.() -> Unit) {
    LCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).padding(horizontal = Space.lg)) {
            Column(Modifier.fillMaxWidth().offset(y = (-1).dp), content = content)
        }
    }
}

/** A free block inside a card (chips, buttons, a paragraph). */
@Composable
internal fun SBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().topLine().padding(vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md), content = content)
}

@Composable
internal fun Modifier.topLine(): Modifier { val c = Lc.line; return drawBehind { drawLine(c, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) } }

/** The little paragraph under a card. */
@Composable
internal fun SNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.sm))
}

/**
 * One settings row: label and an optional description on the left, the control on the right.
 * [controlWidth] fixes the control's width; when the row is narrower than [stackBelow] the control drops under the text.
 */
@Composable
internal fun SRow(
    label: String, modifier: Modifier = Modifier, desc: String? = null, controlWidth: Dp? = null, stackBelow: Dp = 368.dp,
    control: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth().topLine()) {
        val stacked = control != null && maxWidth < stackBelow
        val text: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
        }
        if (stacked) Column(Modifier.fillMaxWidth().heightIn(min = Space.row).padding(vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            text(Modifier.fillMaxWidth())
            Box(if (controlWidth != null) Modifier.widthIn(max = controlWidth).fillMaxWidth() else Modifier) { control!!() }
        } else Row(Modifier.fillMaxWidth().heightIn(min = Space.row).padding(vertical = Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            text(Modifier.weight(1f))
            if (control != null) Box(if (controlWidth != null) Modifier.width(controlWidth) else Modifier) { control() }
        }
    }
}

/** An on/off setting: the whole row is one tap target (the web's `SwitchRow`). */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, desc: String? = null) {
    Box(Modifier.fillMaxWidth().topLine()) { ToggleRow(label, checked, onChange, sub = desc, modifier = Modifier.padding(vertical = Space.xs)) }
}

/** Buttons in a row; they wrap onto more lines when the row is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BtnRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) { content() }
}

/** A colour button: a 20dp dot in a 48dp target; tap opens the 18-colour palette (the web's ColorInput). */
@Composable
internal fun ColorDot(color: String, label: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.size(Space.tap).clip(CircleShape).clickable(role = Role.Button) { open = true }.semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(parseHexColor(color))) }
    if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(Space.lg).widthIn(max = 360.dp), shape = MaterialTheme.shapes.extraLarge, color = Lc.panel, contentColor = Lc.ink) {
            Column(Modifier.padding(Space.lg).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                ColorField(color, { onPick(it); open = false })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { GhostButton("Close", { open = false }) }
            }
        }
    }
}

/** A pill button whose label wraps instead of being cut (320dp phones, large text). */
@Composable
internal fun WrapBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false, enabled: Boolean = true) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    val pad = PaddingValues(horizontal = Space.lg, vertical = Space.sm)
    if (primary) androidx.compose.material3.Button(
        onClick, modifier.heightIn(min = Space.tap), enabled = enabled, shape = shape, contentPadding = pad,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Lc.accent, contentColor = Lc.onAccent),
    ) { Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    else androidx.compose.material3.OutlinedButton(
        onClick, modifier.heightIn(min = Space.tap), enabled = enabled, shape = shape, contentPadding = pad,
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = if (danger) Lc.bad else Lc.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, Lc.line2),
    ) { Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}
