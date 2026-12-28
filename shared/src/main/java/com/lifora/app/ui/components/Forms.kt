package com.lifora.app.ui.components

import androidx.compose.foundation.layout.size
import com.lifora.app.platform.IS_COMPUTER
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
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.pressRow
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass

/** Width in dp from which forms open as a centred dialog instead of a bottom sheet. */
const val WIDE_DP = 600

@Composable
internal fun isWide(): Boolean = screen().screenWidthDp >= WIDE_DP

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
    missing: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) = GlassForm(title, onDismiss, footer = { FormFooter(onDismiss, primaryLabel, onPrimary, primaryEnabled, secondaryLabel, onSecondary, secondaryDanger, cancelLabel, missing) }, asks = true, content = content)

/** The inside of [FormSheet] (header, scrolling body, footer). Public so galleries and previews can show it inline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormSheetBody(
    title: String, onDismiss: () -> Unit, primaryLabel: String, onPrimary: () -> Unit, primaryEnabled: Boolean,
    secondaryLabel: String?, onSecondary: (() -> Unit)?, secondaryDanger: Boolean, cancelLabel: String, fill: Boolean,
    modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit,
) = GlassFormBody(title, null, onDismiss, { FormFooter(onDismiss, primaryLabel, onPrimary, primaryEnabled, secondaryLabel, onSecondary, secondaryDanger, cancelLabel) }, modifier, content = content)

/**
 * Always one line: Delete on the left, Cancel and the main action on the right. With Delete on a tiny phone or with large
 * text Cancel is left out (the X in the header does the same). While the main action is off, [missing] says above it what is still needed ("Add a name").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlowRowScope.FormFooter(
    onDismiss: () -> Unit, primaryLabel: String, onPrimary: () -> Unit, primaryEnabled: Boolean,
    secondaryLabel: String?, onSecondary: (() -> Unit)?, secondaryDanger: Boolean, cancelLabel: String, missing: String? = null,
) {
    val enter = LocalFormEnter.current
    SideEffect { enter?.save = onPrimary.takeIf { primaryEnabled } }
    val second = secondaryLabel != null && onSecondary != null
    val tight = screen().screenWidthDp < 340 || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    if (!primaryEnabled && missing != null) MissingLine(missing)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (second) GhostButton(secondaryLabel!!, onSecondary!!, danger = secondaryDanger)
        Spacer(Modifier.weight(1f))
        if (!(second && tight)) GhostButton(cancelLabel, enter?.leave ?: onDismiss)
        PrimaryButton(primaryLabel, onPrimary, enabled = primaryEnabled)
    }
}

/** What is still needed before the main button works, above the buttons of a form. */
@Composable
internal fun MissingLine(text: String) =
    Text(text, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.End)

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

/** The glass box every input sits in (48dp tall at least). */
@Composable
internal fun InputBox(modifier: Modifier = Modifier, bad: Boolean = false, pill: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = Space.tap)
            .glass(Lc, Corners.Box, Lc.field).then(if (bad) Modifier.border(1.dp, Lc.bad, Corners.Box) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

/** Text input, one line or several. Pass [label] to get the label-above layout; [description] is the TalkBack name (default: the label). */
@Composable
fun LTextField(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, hint: String? = null, error: String? = null, placeholder: String = "",
    singleLine: Boolean = true, minLines: Int = 1, enabled: Boolean = true, description: String? = null,
    prefix: String? = null, suffix: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None, pill: Boolean = false, wraps: Boolean = false,
    onSign: (() -> Unit)? = null, signSays: String? = null,
) {
    val tell = tellsForm(value)
    // a name on a phone goes on in the next line instead of out of sight; Enter still ends it
    val name = wraps && !IS_COMPUTER
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val typed: (String) -> Unit = if (name) ({ v -> if ('\n' in v) focus.clearFocus(); v.replace('\n', ' ').let { tell(it); onChange(it) } }) else ({ tell(it); onChange(it) })
    val box: @Composable () -> Unit = {
        InputBox(bad = error != null, pill = pill) {
            BasicTextField(
                value, typed, enabled = enabled, singleLine = singleLine && !name, minLines = if (singleLine) 1 else minLines,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Lc.ink), cursorBrush = SolidColor(Lc.ink),
                keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, visualTransformation = visualTransformation,
                modifier = Modifier.fillMaxWidth().then((description ?: label)?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier),
                decorationBox = { inner ->
                    val side = if (IS_COMPUTER) 14.dp else 18.dp
                    val above = if (IS_COMPUTER) 8.dp else 12.dp
                    // a sign that can be pressed reaches to the edges of the box, so that a finger finds it
                    if (onSign != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        if (prefix != null) SignButton(prefix, signSays, onSign, Modifier.padding(start = side, end = 6.dp))
                        Box(Modifier.weight(1f).padding(start = if (prefix == null) side else 0.dp, end = if (suffix == null) side else 0.dp, top = above, bottom = above)) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Lc.quiet)
                            inner()
                        }
                        if (suffix != null) SignButton(suffix, signSays, onSign, Modifier.padding(start = 6.dp, end = side))
                    } else Row(Modifier.padding(horizontal = side, vertical = above), verticalAlignment = Alignment.CenterVertically) {
                        if (prefix != null) Text(prefix, style = MaterialTheme.typography.bodyLarge, color = Lc.quiet, modifier = Modifier.padding(end = 6.dp))
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Lc.quiet)
                            inner()
                        }
                        if (suffix != null) Text(suffix, style = MaterialTheme.typography.bodyLarge, color = Lc.quiet, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip, modifier = Modifier.padding(start = 6.dp).widthIn(max = 80.dp))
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

/** The sign in an amount box that opens the list of currencies. */
@Composable
private fun SignButton(sign: String, says: String?, onClick: () -> Unit, room: Modifier) {
    Row(
        Modifier.heightIn(min = if (IS_COMPUTER) 36.dp else 48.dp).clickable(role = Role.Button, onClickLabel = "Change", onClick = onClick)
            .semantics(mergeDescendants = true) { if (says != null) contentDescription = says }.then(room),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(sign, style = MaterialTheme.typography.bodyLarge, color = Lc.ink, maxLines = 1, softWrap = false)
        androidx.compose.material3.Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Lc.ink)
    }
}

/** A row with a title (and small line under it) and a switch on the right. The whole row toggles. */
@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, sub: String? = null, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.row).pressRow(Modifier
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .semantics(mergeDescendants = true) { stateDescription = if (checked) "On" else "Off" })
            .padding(vertical = if (IS_COMPUTER) Space.xs else Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        GlassSwitch(checked, enabled = enabled)
    }
}

/** A row with a checkbox on the left and the label wrapping on the right. */
@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, sub: String? = null, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.tap).clip(Corners.Box)
            .clickable(enabled = enabled, role = Role.Checkbox) { onChange(!checked) }
            .semantics(mergeDescendants = true) { toggleableState = if (checked) ToggleableState.On else ToggleableState.Off },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCheck(checked, Modifier.padding(horizontal = Space.sm), enabled)
        Column(Modifier.weight(1f).padding(vertical = Space.xs)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}

/** One selectable chip (48dp tall touch area, 40dp look). */
@Composable
internal fun LChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, role: Role = Role.RadioButton) {
    Box(modifier.heightIn(min = Space.tap).clickable(enabled = enabled, role = role, onClick = onClick, interactionSource = remember { MutableInteractionSource() }, indication = null)
        .semantics { this.selected = selected }, contentAlignment = Alignment.Center) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (selected) Lc.onAccent else Lc.ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.alpha(if (enabled) 1f else .45f).heightIn(min = 40.dp).widthIn(min = 60.dp).then(if (selected) Modifier.clip(CircleShape).background(Lc.accent) else Modifier.glass(Lc))
                .padding(horizontal = 16.dp, vertical = 9.dp).wrapContentHeight(),
        )
    }
}

/** Wrapping row of choices, one selected (the web's segmented choices). Labels wrap onto the next line, never cut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        for ((v, label) in options) LChip(label, v == value, { onChange(v) })
    }
}

/**
 * A field that shows the chosen option and opens a bottom sheet list on tap (never a native dropdown).
 * [options] are (value, label) pairs. With [label] it gets the label-above layout; [dots] gives choices a colour.
 */
@Composable
fun SelectField(
    options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, hint: String? = null, error: String? = null, placeholder: String = "Choose", sheetTitle: String? = label,
    dots: Map<String, Color> = emptyMap(),
) {
    var open by remember { mutableStateOf(false) }
    val tell = tellsForm(value)
    val shown = options.firstOrNull { it.first == value }?.second
    val box: @Composable () -> Unit = {
        InputBox(bad = error != null, onClick = { open = true }, modifier = Modifier.semantics {
            contentDescription = "${label ?: sheetTitle ?: "Choose"}: ${shown ?: placeholder}"
        }) {
            Row(if (IS_COMPUTER) Modifier.padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp) else Modifier.padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                dots[value]?.let { ChoiceDot(it, Modifier.padding(end = Space.sm)) }
                Text(shown ?: placeholder, style = MaterialTheme.typography.bodyLarge, color = if (shown == null) Lc.quiet else Lc.ink, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
            }
        }
    }
    if (label != null) Field(label, modifier, hint, error, box) else Column(modifier) { box() }
    if (open) OptionSheet(sheetTitle, options, value, { open = false }, dots) { tell(it); onChange(it); open = false }
}

/** The colour of a choice, before its name. */
@Composable
private fun ChoiceDot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(10.dp).clip(CircleShape).background(color))

/** Bottom sheet list with a tick on the chosen row, on a computer a [ChoiceBox]; [dots] gives choices a colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionSheet(title: String?, options: List<Pair<String, String>>, value: String?, onDismiss: () -> Unit, dots: Map<String, Color> = emptyMap(), onPick: (String) -> Unit) {
    if (IS_COMPUTER) return ChoiceBox(title, options.map { (v, label) -> Choice(v, label, dot = dots[v] ?: if (dots.isEmpty()) null else Lc.line2) }, value, onDismiss, onPick)
    GlassSheet(onDismiss) {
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
                        if (dots.isNotEmpty()) ChoiceDot(dots[v] ?: Lc.line2)
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (on) Lc.ink else Lc.muted, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Lc.ink)
                    }
                }
            }
        }
    }
}
