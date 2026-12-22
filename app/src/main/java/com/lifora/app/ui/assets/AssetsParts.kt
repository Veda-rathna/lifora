package com.lifora.app.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.JsCompat
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Asset type to icon (Assets.tsx TYPE_ICON). */
internal fun typeIcon(type: String): ImageVector = when (type) {
    "vehicle" -> Icons.Outlined.DirectionsBike; "appliance" -> Icons.Outlined.Power; "electronics" -> Icons.Outlined.Laptop
    "property" -> Icons.Outlined.Home; "machine" -> Icons.Outlined.PrecisionManufacturing; else -> Icons.Outlined.Inventory2
}

/** Renewal kind icon name (renewals.ts) to icon. */
internal fun renewalIcon(name: String): ImageVector = when (name) {
    "shield" -> Icons.Outlined.Shield; "file" -> Icons.Outlined.Description; "wrench" -> Icons.Outlined.Build; "bike" -> Icons.Outlined.DirectionsBike
    "card" -> Icons.Outlined.Badge; "building" -> Icons.Outlined.Apartment; "person" -> Icons.Outlined.Person; "plug" -> Icons.Outlined.Power
    "phone" -> Icons.Outlined.PhoneAndroid; "clock" -> Icons.Outlined.Schedule; else -> Icons.Outlined.Inventory2
}

/** A number the way the web prints it with toLocaleString('en-IN'). */
internal fun fmtNum(n: Double): String = InputsParse.groupAmount(n, "INR")

/** The web's status pill: Overdue, Due today, Due soon, On track; nothing for 'none'. */
@Composable
internal fun StatusPill(status: String, modifier: Modifier = Modifier) {
    when (status) {
        "overdue" -> Pill("Overdue", modifier, Lc.bad, Lc.badBg)
        "due" -> Pill("Due today", modifier, Lc.warn, Lc.warnBg)
        "soon" -> Pill("Due soon", modifier, Lc.muted, Color(0x0FFFFFFF))
        "ok" -> Pill("On track", modifier, Lc.ok, Lc.okBg)
    }
}

/** The empty place for a tip key, with the page's add button. */
@Composable
internal fun AssetTip(key: String, icon: ImageVector, onAction: () -> Unit) {
    val tip = Tips.TIPS.getValue(key)
    EmptyState(tip.title, tip.text, tip.example, tip.actionLabel, onAction, icon)
}

/** A number with a unit after it (km, hours...); empty means no value. Decimal keyboard. */
@Composable
internal fun MeterField(value: Double?, onChange: (Double?) -> Unit, unit: String?, label: String, hint: String? = null) {
    var text by remember { mutableStateOf(value?.let { JsCompat.num(it) } ?: "") }
    LTextField(
        text, { t ->
            val clean = t.filter { it.isDigit() || it == '.' }
            text = clean
            onChange(clean.toDoubleOrNull())
        },
        label = label, hint = hint, suffix = unit?.takeIf { it.isNotEmpty() }, placeholder = "0",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/**
 * One list row (the web's .row): icon tile, text, optional pill, and a line of actions underneath.
 * [accent] draws a thin bar on the left (overdue / due), [highlight] is the row a link pointed at.
 */
@Composable
internal fun ARow(
    icon: ImageVector, modifier: Modifier = Modifier, iconTint: Color = Lc.muted, accent: Color? = null, highlight: Boolean = false,
    onClick: (() -> Unit)? = null, pill: (@Composable () -> Unit)? = null, actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bar = if (highlight) Lc.accent else accent
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (highlight) Lc.panel2 else Lc.panel)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(bar ?: Color.Transparent))
            Row(
                Modifier.weight(1f).heightIn(min = Space.row)
                    .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                    .padding(start = Space.sm, end = Space.md, top = Space.sm, bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Lc.panel2), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(20.dp), tint = iconTint)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
                if (pill != null) pill()
            }
        }
        if (actions != null) Row(
            Modifier.fillMaxWidth().padding(start = Space.md, end = Space.sm, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.End), content = actions,
        )
    }
}

@Composable
internal fun RowTitle(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)

@Composable
internal fun RowSub(text: String, color: Color = Lc.muted, strong: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = if (strong) androidx.compose.ui.text.font.FontWeight.Medium else null,
        maxLines = if (strong) 2 else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** A quiet button with a plus in front ("+ Task", "Add renewal"). */
@Composable
internal fun PlusButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
        Text(text, maxLines = 1)
    }
    if (outlined) androidx.compose.material3.OutlinedButton(
        onClick, modifier.heightIn(min = Space.tap), shape = androidx.compose.foundation.shape.CircleShape,
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Lc.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, Lc.line2), content = content,
    ) else androidx.compose.material3.TextButton(
        onClick, modifier.heightIn(min = Space.tap),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = Lc.ink), content = content,
    )
}
