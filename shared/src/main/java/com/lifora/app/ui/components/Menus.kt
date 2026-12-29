package com.lifora.app.ui.components

import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.onRightClick
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One action in a [MoreMenu]. [hidden] items are skipped (the web's `hidden`). */
/** One action of a [MoreMenu]. [rest]: seldom needed, so it only comes after a tap on "More actions". */
data class MoreItem(val label: String, val icon: ImageVector? = null, val onClick: () -> Unit, val danger: Boolean = false, val hidden: Boolean = false, val rest: Boolean = false)

/** Lets a right click anywhere on a row open the menu of its three dots, at the mouse. [at] is in the window. */
class RowMenu {
    internal var show: ((at: Offset) -> Unit)? = null
    internal var place: LayoutCoordinates? = null
}
val LocalRowMenu = compositionLocalOf<RowMenu?> { null }

fun Modifier.rowMenu(m: RowMenu): Modifier = if (!IS_COMPUTER) this else onGloballyPositioned { m.place = it }.onRightClick { p -> m.place?.takeIf { it.isAttached }?.let { m.show?.invoke(it.localToWindow(p)) } }

/**
 * The row button with three dots. [label] is its TalkBack name (e.g. "More actions for Rent").
 * [glass]: a round glass button, for toolbars and headers (rows keep the bare dots).
 * Phones open a bottom sheet list; width >= 600dp a dropdown menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreMenu(label: String, items: List<MoreItem>, modifier: Modifier = Modifier, glass: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    val offered = items.filterNot { it.hidden }
    if (offered.isEmpty()) return
    val (seldom, first) = offered.partition { it.rest }
    // the seldom ones come below the others, so nothing moves away under the finger; a single one needs no row that leads to it
    val shown = if (all || seldom.size < 2) first + seldom else first + MoreItem("More actions", Icons.Outlined.KeyboardArrowDown, { all = true })
    LaunchedEffect(open) { if (!open) all = false }
    fun press(it: MoreItem) { if (it !== shown.last() || all || seldom.size < 2) open = false; it.onClick() }
    val row = LocalRowMenu.current
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // where the mouse was, seen from the button's lower left corner; null when the button itself was pressed
    var mouse by remember { mutableStateOf<Offset?>(null) }
    if (IS_COMPUTER && row != null && !glass) DisposableEffect(row) {
        val show = { at: Offset -> place?.takeIf { it.isAttached }?.let { p -> mouse = at - p.localToWindow(Offset(0f, p.size.height.toFloat())); open = true }; Unit }
        row.show = show
        onDispose { if (row.show === show) row.show = null }
    }
    Box(if (IS_COMPUTER) modifier.onGloballyPositioned { place = it } else modifier) {
        if (glass) GlassIconButton(Icons.Outlined.MoreHoriz, label, { mouse = null; open = true })
        else IconButton(onClick = { mouse = null; open = true }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.MoreHoriz, contentDescription = label, tint = Lc.muted) }
        if (open && isWide()) {
            DropdownMenu(expanded = true, onDismissRequest = { open = false }, offset = mouse?.let { with(LocalDensity.current) { DpOffset(it.x.toDp(), it.y.toDp()) } } ?: DpOffset.Zero, containerColor = Lc.sheet, shape = Corners.Box, border = androidx.compose.foundation.BorderStroke(1.dp, com.lifora.app.ui.theme.glassRim(Lc))) {
                com.lifora.app.ui.theme.SameSize { for (it in shown) DropdownMenuItem(
                    text = { Text(it.label, color = if (it.danger) Lc.bad else Lc.ink) },
                    leadingIcon = it.icon?.let { ic -> { Icon(ic, null, tint = if (it.danger) Lc.bad else Lc.muted) } },
                    onClick = { press(it) },
                    modifier = (if (IS_COMPUTER) Modifier.height(Space.tap).padding(horizontal = 6.dp).clip(Corners.Pill) else Modifier.heightIn(min = Space.tap)).semantics { role = Role.Button },
                ) }
            }
        }
    }
    if (open && !isWide()) {
        GlassSheet({ open = false }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())) {
                for (it in shown) {
                    val c = if (it.danger) Lc.bad else Lc.ink
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Space.row).clickable(role = Role.Button) { press(it) }.padding(horizontal = Space.lg, vertical = Space.sm),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        if (it.icon != null) Icon(it.icon, null, tint = if (it.danger) Lc.bad else Lc.muted)
                        Text(it.label, style = MaterialTheme.typography.bodyLarge, color = c)
                    }
                }
            }
        }
    }
}
