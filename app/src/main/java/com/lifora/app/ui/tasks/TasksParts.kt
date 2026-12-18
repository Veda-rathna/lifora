package com.lifora.app.ui.tasks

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.ui.Tips
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.isWide
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Widest the Tasks pages grow (the web page is "narrow"); on tablets the list stays in a readable column. */
internal val PageMaxWidth = 760.dp

/**
 * A sheet like the web Modal, with a footer you fill yourself (or none). Phones: tall bottom sheet; from 600dp a centred dialog.
 * Screenshots draw it inline (see [LocalInlineSheets]) because a real sheet is a separate window.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TSheet(title: String, onDismiss: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val wide = isWide()
    when {
        LocalInlineSheets.current -> Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
            Surface((if (wide) Modifier.widthIn(max = 560.dp) else Modifier).fillMaxWidth(), color = Lc.panel, contentColor = Lc.ink, shape = MaterialTheme.shapes.extraLarge) {
                TSheetBody(title, onDismiss, footer, fill = !wide, content = content)
            }
        }
        wide -> Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val maxH = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
            Surface(
                Modifier.widthIn(max = 560.dp).fillMaxWidth(0.92f).heightIn(max = maxH).imePadding(),
                shape = RoundedCornerShape(24.dp), color = Lc.panel, contentColor = Lc.ink,
            ) { TSheetBody(title, onDismiss, footer, fill = false, content = content) }
        }
        else -> ModalBottomSheet(
            onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Lc.panel, contentColor = Lc.ink, dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) { TSheetBody(title, onDismiss, footer, fill = true, content = content) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TSheetBody(title: String, onDismiss: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)?, fill: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column((if (fill) Modifier.fillMaxHeight(0.96f) else Modifier).fillMaxWidth().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = Space.sm).semantics { heading() })
            IconButton(onClick = onDismiss, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Column(
            Modifier.weight(1f, fill = fill).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg, vertical = Space.md)
                .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier),
            verticalArrangement = Arrangement.spacedBy(Space.lg), content = content,
        )
        if (footer != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            FlowRow(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.sm),
                horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs),
                itemVerticalAlignment = Alignment.CenterVertically, content = footer,
            )
        }
    }
}

/** A selectable pill (48dp touch area, 40dp look) with an optional colour dot in front, like the web filter chips. */
@Composable
internal fun TChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dot: Color? = null, description: String? = null) {
    Box(
        modifier.heightIn(min = Space.tap).clickable(role = Role.Button, onClick = onClick, interactionSource = androidx.compose.runtime.remember { MutableInteractionSource() }, indication = null)
            .semantics { this.selected = selected; if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (selected) Lc.accent else Lc.panel2)
                .border(1.dp, if (selected) Color.Transparent else Lc.line2, CircleShape).padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Lc.onAccent else Lc.ink)
        }
    }
}

/** A chosen filter shown as a pill with a cross; tapping removes it. */
@Composable
internal fun RemovableChip(text: String, description: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = Space.tap).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description }, contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(CircleShape).background(Lc.accent).padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = Lc.onAccent)
            Icon(Icons.Outlined.Close, null, Modifier.size(14.dp), tint = Lc.onAccent)
        }
    }
}

/** Tip icon names (tips.ts) to the Material outlined icons used here. */
internal fun tipIcon(name: String): ImageVector = when (name) {
    "check" -> Icons.Outlined.Check
    "box" -> Icons.Outlined.Inventory2
    "scroll" -> Icons.Outlined.Description
    else -> Icons.Outlined.CheckBox
}

/** The empty place for [key] (a key of [Tips.TIPS]); the button shows only when the tip has a label. */
@Composable
internal fun TipEmpty(key: String, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val tip = Tips.TIPS.getValue(key)
    EmptyState(tip.title, tip.text, tip.example, tip.actionLabel, if (tip.actionLabel != null) onAction else null, tipIcon(tip.icon), modifier)
}

/** An outlined pill button whose label may wrap onto two lines (long labels on 320dp phones). */
@Composable
internal fun WrapButton(text: String, onClick: () -> Unit, icon: ImageVector, modifier: Modifier = Modifier) {
    androidx.compose.material3.OutlinedButton(
        onClick, modifier.heightIn(min = Space.tap), shape = CircleShape,
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Lc.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, Lc.line2),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
        Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
