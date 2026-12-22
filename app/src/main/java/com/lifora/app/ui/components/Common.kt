package com.lifora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass
import androidx.compose.ui.semantics.contentDescription

/** A grey rounded card (the web app's .card). */
@Composable
fun LCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: PaddingValues = PaddingValues(Space.lg), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Lc.panel)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Section title with an optional count and actions on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = Space.lg, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (count != null) Text("  $count", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** A small number card (Money overview, Bills...). */
@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, valueColor: Color = Color.Unspecified) {
    LCard(modifier, padding = PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleLarge, color = if (valueColor == Color.Unspecified) Lc.ink else valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 2)
    }
}

/** Empty list: what goes here, an example, and the page's add action (tips.ts + Empty in ui.tsx). */
@Composable
fun EmptyState(title: String, body: String? = null, example: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    LCard(modifier.fillMaxWidth(), padding = PaddingValues(Space.xl)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (icon != null) Icon(icon, null, tint = Lc.muted, modifier = Modifier.size(28.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = Lc.muted, textAlign = TextAlign.Center)
            if (example != null) Text("For example: $example", style = MaterialTheme.typography.bodySmall, color = Lc.faint, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) { Spacer(Modifier.size(Space.xs)); PrimaryButton(actionLabel, onAction) }
        }
    }
}

/**
 * The web's .btn: a 48dp pill, Inter 15 medium, 18dp side padding. Primary is solid white; the others are glass.
 * The whole pill is the touch target, with a ripple clipped to its shape.
 */
@Composable
private fun LButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, icon: ImageVector?, primary: Boolean, fg: Color, flat: Boolean = false) {
    val c = Lc
    Row(
        modifier.heightIn(min = Space.tap)
            .then(when {
                primary -> Modifier.clip(CircleShape).background(c.accent.copy(alpha = if (enabled) 1f else .38f))
                flat -> Modifier.clip(CircleShape)
                else -> Modifier.glass(c)
            })
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val col = if (primary) c.onAccent else fg.copy(alpha = if (enabled) 1f else .4f)
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = col); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    LButton(text, onClick, modifier, enabled, icon, primary = true, fg = Lc.onAccent)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, danger: Boolean = false) =
    LButton(text, onClick, modifier, enabled, icon, primary = false, fg = if (danger) Lc.bad else Lc.ink)

/** A quiet text button (dialog and row actions): no fill, so a row of them does not look busy. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) =
    LButton(text, onClick, modifier, enabled, null, primary = false, fg = if (danger) Lc.bad else Lc.ink, flat = true)

/** A round 40dp glass icon button in a 48dp touch area (the web's .icon-btn in the header). */
@Composable
fun GlassIconButton(icon: ImageVector, description: String?, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, badge: (@Composable () -> Unit)? = null) {
    val c = Lc
    Box(modifier.size(Space.tap).clickable(role = Role.Button, onClick = onClick, interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null)
        .semantics { if (description != null) this.contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).then(if (primary) Modifier.clip(CircleShape).background(c.accent) else Modifier.glass(c)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (primary) c.onAccent else c.ink)
        }
        if (badge != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)) { badge() }
    }
}

/** A small rounded label (status, kind, tag). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, background: Color = Color.Unspecified) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, maxLines = 1,
        color = if (color == Color.Unspecified) Lc.muted else color,
        modifier = modifier.clip(CircleShape).background(if (background == Color.Unspecified) Lc.panel2 else background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * Section tabs (the web app's SubNav). Scrolls sideways when they do not fit; labels are never cut.
 * The phone's back button returns to the section the page opened on before leaving the page.
 */
@Composable
fun <T> SubNav(items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap()) {
    val start = androidx.compose.runtime.saveable.rememberSaveable { mutableListOf<Any?>(value) }
    androidx.activity.compose.BackHandler(enabled = value != start[0] && items.any { it.first == start[0] }) {
        @Suppress("UNCHECKED_CAST") onChange(start[0] as T)
    }
    val scroll = rememberScrollState()
    // where each tab sits in the row (left, width), so the chosen one can be scrolled into view (e.g. opened on "Plans")
    val spots = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<Any?, Pair<Int, Int>>() }
    val spot = spots[value]
    androidx.compose.runtime.LaunchedEffect(value, spot, scroll.viewportSize) {
        val p = spot ?: return@LaunchedEffect
        val vp = scroll.viewportSize
        if (vp <= 0) return@LaunchedEffect
        val target = when {
            p.first < scroll.value -> p.first
            p.first + p.second > scroll.value + vp -> p.first + p.second - vp
            else -> return@LaunchedEffect
        }
        scroll.scrollTo(target.coerceIn(0, scroll.maxValue))
    }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll).padding(vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((v, label) in items) {
            val on = v == value
            Row(
                Modifier.onPlaced { spots[v] = it.positionInParent().x.toInt() to it.size.width }
                    .then(if (on) Modifier.glass(Lc) else Modifier.clip(CircleShape))
                    .clickable { onChange(v) }
                    .semantics { role = Role.Tab; selected = on }
                    .heightIn(min = Space.tap).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Lc.ink else Lc.muted, maxLines = 1)
                val c = counts[v]
                if (c != null && c > 0) Text("  $c", style = MaterialTheme.typography.labelSmall, color = Lc.faint)
            }
        }
    }
}

/** A list row: optional leading, title, meta line, trailing. 56dp minimum height. */
@Composable
fun ListRow(title: String, modifier: Modifier = Modifier, meta: String? = null, metaColor: Color = Color.Unspecified, onClick: (() -> Unit)? = null,
            leading: (@Composable () -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null, accent: Color? = null) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lc.panel)
            .then(if (accent != null) Modifier.border(width = 0.dp, color = Color.Transparent, shape = RoundedCornerShape(14.dp)) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = Space.row).padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (accent != null) Box(Modifier.width(3.dp).heightIn(min = 32.dp).clip(CircleShape).background(accent))
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta != null) Text(meta, style = MaterialTheme.typography.bodySmall, color = if (metaColor == Color.Unspecified) Lc.muted else metaColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke(this)
    }
}
