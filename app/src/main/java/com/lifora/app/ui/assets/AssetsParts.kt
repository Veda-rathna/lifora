package com.lifora.app.ui.assets

import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.TwoWheeler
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.JsCompat
import com.lifora.app.ui.Tips
import com.lifora.app.ui.components.EmptyState
import com.lifora.app.ui.components.LTextField

private val TWO_WHEELER = Regex("bike|scooter|cycle|activa", RegexOption.IGNORE_CASE)

/** Asset type to icon (Assets.tsx TYPE_ICON). */
internal fun typeIcon(type: String, name: String = ""): ImageVector = when (type) {
    "vehicle" -> if (TWO_WHEELER.containsMatchIn(name)) Icons.Outlined.TwoWheeler else Icons.Outlined.DirectionsCar; "appliance" -> Icons.Outlined.Power; "electronics" -> Icons.Outlined.Laptop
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

