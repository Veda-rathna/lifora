package com.lifora.app.ui.calendar

import androidx.compose.runtime.ReadOnlyComposable
import com.lifora.app.ui.theme.seen
import com.lifora.app.ui.theme.LocalLiforaColors
import com.lifora.app.platform.colorNumber
import com.lifora.app.ui.theme.Inter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass

/** "#6fd6ff" as a colour; anything unreadable falls back to grey. */
@Composable
@ReadOnlyComposable
internal fun hex(s: String?): Color = LocalLiforaColors.current.seen(try { Color(colorNumber(s)) } catch (_: Exception) { Color(0xFF9AA8B4) })

/** The small red dot in front of an overdue title. */
@Composable
internal fun OverdueDot(size: Int = 6) {
    Box(Modifier.padding(end = 5.dp).size(size.dp).clip(CircleShape).background(Lc.bad))
}

@Composable
internal fun RepeatMark(size: Int = 11, modifier: Modifier = Modifier) {
    Icon(Icons.Outlined.Repeat, null, Modifier.size(size.dp).then(modifier), tint = Lc.muted)
}

/** An event as one line: optional time, title, on a tint of its colour. Used in the all-day row and in month cells. */
@Composable
internal fun EventChip(ev: CalEvent, onOpen: (CalEvent) -> Unit, compact: Boolean = false, modifier: Modifier = Modifier, lines: Int = 1) {
    val c = hex(ev.color)
    val timed = CalendarRules.isTimed(ev)
    val small = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp)
    Row(
        modifier.clip(RoundedCornerShape(8.dp))
            .then(if (compact) Modifier else Modifier.background(androidx.compose.ui.graphics.lerp(Lc.panel2, c, .16f)))
            .clickable(role = Role.Button, onClickLabel = "Open ${ev.title}") { onOpen(ev) }
            .heightIn(min = if (compact) 22.dp else 24.dp).padding(vertical = if (lines > 1) 3.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 4.dp),
    ) {
        if (compact) Box(Modifier.padding(start = 4.dp).size(6.dp).clip(CircleShape).background(c))
        Row(Modifier.weight(1f, fill = false).padding(start = if (compact) 0.dp else 6.dp, end = 6.dp).alpha(if (ev.done) .5f else 1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (timed) Text(if (compact) CalLayout.shortTime(ev.start!!) else CalendarRules.labelTime(ev.start!!).replace(":00", ""), style = small, color = Lc.muted, maxLines = 1)
            if (ev.status == "overdue" && !ev.done) OverdueDot(5)
            Text(ev.title, style = small.copy(textDecoration = if (ev.done) TextDecoration.LineThrough else null), color = if (ev.done) Lc.muted else Lc.ink, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
internal fun smallText(): TextStyle = MaterialTheme.typography.bodySmall

/** Screenshots draw sheets inline (a real sheet is its own window). */
internal val LocalCalInline = androidx.compose.runtime.compositionLocalOf { false }

/** A rounded one-line input with an icon in front and an optional button behind (search, quick add, add a task). */
@Composable
internal fun CalField(
    value: String, onChange: (String) -> Unit, placeholder: String, description: String, modifier: Modifier = Modifier,
    leading: androidx.compose.ui.graphics.vector.ImageVector? = null, trailing: (@Composable () -> Unit)? = null,
    onDone: () -> Unit = {},
) {
    Row(
        modifier.glass(Lc, com.lifora.app.ui.components.FieldShape, Lc.field).heightIn(min = 48.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading != null) Icon(leading, null, Modifier.size(18.dp), tint = Lc.muted)
        androidx.compose.foundation.text.BasicTextField(
            value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Lc.ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Lc.ink),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = description },
            decorationBox = { inner ->
                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Lc.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
        trailing?.invoke() ?: Spacer(Modifier.width(8.dp))
    }
}

/** An icon button with a 48dp touch area (the visible control can be smaller). */
@Composable
internal fun IconTap(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, width: androidx.compose.ui.unit.Dp = 48.dp, tint: Color = Lc.ink, enabled: Boolean = true, background: Color = Color.Transparent) {
    Box(modifier.width(width).heightIn(min = 48.dp).clip(CircleShape).background(background).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (enabled) tint else tint.copy(alpha = .38f))
    }
}
