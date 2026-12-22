package com.lifora.app.ui.components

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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One action in a [MoreMenu]. [hidden] items are skipped (the web's `hidden`). */
data class MoreItem(val label: String, val icon: ImageVector? = null, val onClick: () -> Unit, val danger: Boolean = false, val hidden: Boolean = false)

/**
 * The row button with three dots. [label] is its TalkBack name (e.g. "More actions for Rent").
 * Phones open a bottom sheet list; width >= 600dp a dropdown menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreMenu(label: String, items: List<MoreItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val shown = items.filterNot { it.hidden }
    if (shown.isEmpty()) return
    Box(modifier) {
        IconButton(onClick = { open = true }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.MoreHoriz, contentDescription = label, tint = Lc.muted) }
        if (open && isWide()) {
            DropdownMenu(expanded = true, onDismissRequest = { open = false }, containerColor = Lc.sheet, shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, com.lifora.app.ui.theme.glassRim(Lc))) {
                for (it in shown) DropdownMenuItem(
                    text = { Text(it.label, color = if (it.danger) Lc.bad else Lc.ink) },
                    leadingIcon = it.icon?.let { ic -> { Icon(ic, null, tint = if (it.danger) Lc.bad else Lc.muted) } },
                    onClick = { open = false; it.onClick() },
                    modifier = Modifier.heightIn(min = Space.tap),
                )
            }
        }
    }
    if (open && !isWide()) {
        GlassSheet({ open = false }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())) {
                for (it in shown) {
                    val c = if (it.danger) Lc.bad else Lc.ink
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Space.row).clickable(role = Role.Button) { open = false; it.onClick() }.padding(horizontal = Space.lg, vertical = Space.sm),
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
