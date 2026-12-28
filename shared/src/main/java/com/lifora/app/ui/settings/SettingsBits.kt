package com.lifora.app.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.lifora.app.ui.components.move
import kotlinx.coroutines.delay
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.MoreItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.glass
import com.lifora.app.ui.components.ColorField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// Building blocks of the Settings page (More.tsx / SettingsMore.tsx): SHead, SRow, SwitchRow.
// They are internal to the app module so the notification section can use the same rows.

/** Above and below the words of a settings row: a finger needs more room than a mouse. */
private val ROW_PAD = if (IS_COMPUTER) Space.sm else Space.md

/** Section heading (the web's `SHead`). */
@Composable
internal fun SHead(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.xl, bottom = Space.md).found(text).semantics { heading() })
}

/** The grey card a section sits in. Rows draw a thin line above themselves; the card hides the first one. */
@Composable
internal fun SCard(content: @Composable ColumnScope.() -> Unit) {
    LCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().clip(Corners.Box).padding(horizontal = Space.lg)) {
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

/** The option the person looked for in the search of Settings, by the words on its row or above its card. */
internal val LocalFound = compositionLocalOf<String?> { null }

/** On the option that was looked for: the page scrolls to it and it is marked for a moment. */
@Composable
internal fun Modifier.found(label: String): Modifier {
    if (LocalFound.current != label) return this
    val place = remember { BringIntoViewRequester() }
    val glow = remember { Animatable(1f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val room = with(LocalDensity.current) { 140.dp.toPx() } // clear of the title and of the bar at the bottom, which lie over the page
    val fade = move<Float>(tween(900))
    LaunchedEffect(Unit) {
        delay(300)
        place.bringIntoView(Rect(0f, -room, size.width.toFloat(), size.height + room))
        delay(1200)
        glow.animateTo(0f, fade)
    }
    val c = Lc.accent
    return bringIntoViewRequester(place).onSizeChanged { size = it }.drawBehind {
        val out = 8.dp.toPx()
        drawRoundRect(c.copy(alpha = .14f * glow.value), Offset(-out, 0f), Size(this.size.width + 2 * out, this.size.height), CornerRadius(12.dp.toPx()))
    }
}

/** A named thing in a settings list (category, life area): tap to rename, the rest in [menu]. */
@Composable
internal fun SItem(name: String, color: String, menu: List<MoreItem>, onClick: () -> Unit, meta: String? = null) {
    Row(
        Modifier.fillMaxWidth().topLine().clickable(role = Role.Button, onClick = onClick).heightIn(min = Space.row).padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        NameDot(color)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (meta != null) Text(meta, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        MoreMenu("More for ${name.ifEmpty { "this area" }}", menu)
    }
}

/** The little paragraph under a card. */
@Composable
internal fun SNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Lc.muted, modifier = Modifier.padding(top = Space.sm))
}

/**
 * One settings row: label and an optional description on the left, the control on the right. [controlWidth] fixes the control's
 * width; on tiny phones (below 340dp) or with large text (above 1.2x) the control
 * drops under the text and takes the whole line, so its words stay whole.
 */
@Composable
internal fun SRow(
    label: String, modifier: Modifier = Modifier, desc: String? = null, controlWidth: Dp? = null, line: Boolean = true,
    control: (@Composable () -> Unit)? = null,
) {
    val stacked = control != null && (screen().screenWidthDp < 340 || LocalDensity.current.fontScale > 1.2f)
    val base = modifier.fillMaxWidth().then(if (line) Modifier.topLine() else Modifier).found(label).heightIn(min = Space.row).padding(vertical = ROW_PAD)
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
    if (stacked) Column(base, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        text(Modifier.fillMaxWidth())
        Box(if (controlWidth != null) Modifier.widthIn(max = 420.dp).fillMaxWidth() else Modifier) { control!!() }
    } else Row(base, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        text(Modifier.weight(1f))
        if (control != null) Box(if (controlWidth != null) Modifier.width(controlWidth) else Modifier) { control() }
    }
}

/** A row that does something when tapped: label, optional small line, chevron. */
@Composable
internal fun ActionRow(label: String, onClick: () -> Unit, desc: String? = null, danger: Boolean = false, line: Boolean = true, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (line) Modifier.topLine() else Modifier).found(label).clickable(role = Role.Button, onClick = onClick).heightIn(min = Space.row).padding(vertical = ROW_PAD),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(22.dp), tint = Lc.muted)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (danger) Lc.bad else Lc.ink)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = if (danger) Lc.bad else Lc.muted)
    }
}

/** A card that is one line until it is opened: [sub] says how things stand, so most people never need to. Open at once when the search led here ([found]). */
@Composable
internal fun SFold(label: String, sub: String, content: @Composable ColumnScope.() -> Unit) {
    val led = LocalFound.current == label
    var open by rememberSaveable(led) { mutableStateOf(led) }
    SCard {
        Row(
            Modifier.fillMaxWidth().found(label).clickable(role = Role.Button) { open = !open }.semantics { stateDescription = if (open) "Open" else "Closed" }.heightIn(min = Space.row).padding(vertical = ROW_PAD),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), tint = Lc.muted)
        }
        if (open) content()
    }
}

/** A compact number with - and + in one field-shaped box, narrow enough to sit beside its label. */
@Composable
internal fun SStepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, unit: String, step: Int = 1) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val suffix = VisualTransformation { t ->
        TransformedText(AnnotatedString("${t.text} $unit"), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset
            override fun transformedToOriginal(offset: Int) = minOf(offset, t.text.length)
        })
    }
    Row(Modifier.fillMaxWidth().glass(Lc, Corners.Box, Lc.field).heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onChange((value - step).coerceIn(min, max)) }, Modifier.size(Space.tap), enabled = value > min) {
            Icon(Icons.Outlined.Remove, "Decrease number", tint = if (value > min) Lc.ink else Lc.faint.copy(alpha = .5f))
        }
        BasicTextField(
            text, { t -> text = t.filter { it.isDigit() }.take(4); text.toIntOrNull()?.let { onChange(it.coerceIn(min, max)) } },
            Modifier.weight(1f).semantics { contentDescription = "Number" }, singleLine = true, visualTransformation = suffix,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Lc.ink, textAlign = TextAlign.Center), cursorBrush = SolidColor(Lc.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            // as tall as the box, so a tap anywhere between the two buttons starts typing
            decorationBox = { inner -> Box(Modifier.fillMaxWidth().heightIn(min = Space.tap), contentAlignment = Alignment.Center) { inner() } },
        )
        IconButton({ onChange((value + step).coerceIn(min, max)) }, Modifier.size(Space.tap), enabled = value < max) {
            Icon(Icons.Outlined.Add, "Increase number", tint = if (value < max) Lc.ink else Lc.faint.copy(alpha = .5f))
        }
    }
}

/** An on/off setting: the whole row is one tap target (the web's `SwitchRow`). */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, desc: String? = null) {
    Box(Modifier.fillMaxWidth().topLine().found(label)) { ToggleRow(label, checked, onChange, sub = desc, modifier = Modifier.padding(vertical = Space.xs)) }
}

/** A few choices as the control of a [SRow]: on the right, where every control ends. */
@Composable
internal fun <T> SettingChoice(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) =
    if (IS_COMPUTER) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { com.lifora.app.ui.components.Segmented(options, value, onChange) }
    else com.lifora.app.ui.components.Segmented(options, value, onChange)

/** Buttons in a row; they wrap onto more lines when the row is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BtnRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs), itemVerticalAlignment = Alignment.CenterVertically) { content() }
}

/** The 18-colour palette in a pop-up (the web's ColorInput). */
@Composable
internal fun ColorDialog(color: String, label: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    com.lifora.app.ui.components.GlassDialog(onClose, Modifier.padding(Space.lg).widthIn(max = 360.dp)) {
        Box {
            Column(Modifier.padding(Space.lg).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                CardTitle(label)
                ColorField(color, { onPick(it); onClose() }, inline = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { GhostButton("Close", onClose) }
            }
        }
    }
}

/** Type or change a name (life areas, categories). Save needs some text. */
@Composable
internal fun NameDialog(title: String, initial: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    fun save() { if (name.isNotBlank()) { onSave(name.trim()); onClose() } }
    com.lifora.app.ui.components.GlassDialog(onClose, Modifier.padding(Space.lg).widthIn(max = 360.dp)) {
        Column(Modifier.padding(Space.lg).imePadding(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            CardTitle(title)
            LTextField(name, { name = it }, description = title, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End)) {
                GhostButton("Cancel", onClose)
                PrimaryButton("Save", ::save, enabled = name.isNotBlank())
            }
        }
    }
}

/** The colour of a life area or category in front of its name. */
@Composable
internal fun NameDot(color: String) = Box(Modifier.size(8.dp).clip(CircleShape).background(parseHexColor(color)))
