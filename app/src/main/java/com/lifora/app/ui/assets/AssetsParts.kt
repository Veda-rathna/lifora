package com.lifora.app.ui.assets

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.JsCompat
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.theme.Lc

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

