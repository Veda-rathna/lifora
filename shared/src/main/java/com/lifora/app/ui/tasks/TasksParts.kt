package com.lifora.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Inbox
import com.lifora.app.platform.pageWidth
import com.lifora.app.ui.Tips
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Widest the Tasks pages grow (the web page is "narrow"); on tablets the list stays in a readable column. */
internal val PageMaxWidth = pageWidth(760.dp)

/**
 * A sheet like the web Modal, with a footer you fill yourself (or none). Phones: tall bottom sheet; from 600dp a centred dialog.
 * Screenshots draw it inline (see [LocalInlineSheets]) because a real sheet is a separate window.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TSheet(title: String, onDismiss: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    com.lifora.app.ui.components.GlassForm(title, onDismiss, inline = LocalInlineSheets.current, footer = footer, asks = footer != null, content = content)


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
    "assets" -> Icons.Outlined.TwoWheeler; "bank" -> Icons.Outlined.AccountBalance; "bell" -> Icons.Outlined.Notifications; "box" -> Icons.Outlined.Inventory2
    "calendar" -> Icons.Outlined.CalendarMonth; "chart" -> Icons.Outlined.BarChart; "check" -> Icons.Outlined.TaskAlt; "clock" -> Icons.Outlined.Timer
    "gift" -> Icons.Outlined.CardGiftcard; "income" -> Icons.Outlined.Payments; "money" -> Icons.Outlined.AccountBalanceWallet; "receipt" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "repeat" -> Icons.Outlined.Repeat; "scroll" -> Icons.Outlined.Description; "search" -> Icons.Outlined.Search; "shield" -> Icons.Outlined.Shield
    "target" -> Icons.Outlined.Flag; "users" -> Icons.Outlined.Group; "wrench" -> Icons.Outlined.Build
    else -> Icons.Outlined.CheckBox
}

/** The empty place for [key] (a key of [Tips.TIPS]); the button shows only when the tip has a label. */
@Composable
internal fun TipEmpty(key: String, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val tip = Tips.TIPS.getValue(key)
    EmptyState(tip.title, tip.text, tip.example, tip.actionLabel, if (tip.actionLabel != null) onAction else null, tipIcon(tip.icon), modifier)
}

/** The empty place of a task list tab. Only Active offers a new task. */
@Composable
internal fun TabEmpty(tab: String, onAdd: () -> Unit) = when (tab) {
    Inbox.TAB_DONE -> EmptyState("Nothing done yet", "Tasks you finish are kept here.", icon = Icons.Outlined.TaskAlt)
    Inbox.TAB_WAITING -> EmptyState("Not waiting for anyone", "Tasks that need someone else first show here.", icon = Icons.Outlined.HourglassEmpty)
    Inbox.TAB_SOMEDAY -> EmptyState("Nothing for someday", "Ideas without a date wait here until you are ready.", icon = Icons.Outlined.Bedtime)
    Inbox.TAB_INBOX -> TipEmpty("tasks-inbox")
    Inbox.TAB_ARCHIVED -> TipEmpty("tasks-archived")
    else -> TipEmpty("tasks-active", onAdd)
}
