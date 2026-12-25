package com.lifora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.DaysBefore
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** On which days before a date to remind ([DaysBefore]). Shows them in words; a tap opens [DaysBeforePanel]. Without a [label] pass a [description]. */
@Composable
fun DaysBeforeField(value: List<Int>, onChange: (List<Int>) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, description: String = label ?: "Remind me before") {
    var open by remember { mutableStateOf(false) }
    val words = DaysBefore.words(value)
    val box: @Composable () -> Unit = {
        InputBox(Modifier.semantics(mergeDescendants = true) { contentDescription = "$description: $words" }, onClick = { open = true }) {
            Row(Modifier.padding(start = if (IS_COMPUTER) 14.dp else 18.dp, end = if (IS_COMPUTER) 10.dp else 14.dp, top = if (IS_COMPUTER) 6.dp else 10.dp, bottom = if (IS_COMPUTER) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(words, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
            }
        }
    }
    if (label != null) Field(label, modifier, hint, null, box) else Column(modifier) { box() }
    if (open) GlassDialog({ open = false }) { DaysBeforePanel(description, value, { open = false }, onChange) }
}

/** The inside of [DaysBeforeField]: the usual days to switch on and off, and "Other" for any number up to a year. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaysBeforePanel(title: String, value: List<Int>, onClose: () -> Unit, onPick: (List<Int>) -> Unit) {
    val start = remember { DaysBefore.clean(value) }
    var chosen by rememberSaveable { mutableStateOf(start) }
    var other by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableIntStateOf(5) }
    // a day of one's own from before stands between the usual ones
    val offered = remember { (DaysBefore.READY + start).distinct().sorted() }
    val all = DaysBefore.clean(if (other) chosen + days else chosen)
    Column(Modifier.widthIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        CardTitle(title)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (d in offered) LChip(DaysBefore.word(d), d in chosen, { chosen = if (d in chosen) chosen - d else chosen + d }, role = Role.Checkbox)
            LChip("Other", other, { other = !other }, role = Role.Checkbox)
        }
        if (other) NumberField(days, { days = it ?: 1 }, label = "Other days before", min = 1, max = DaysBefore.MOST, unit = if (days == 1) "day" else "days")
        if (all.isEmpty()) Text(DaysBefore.words(all), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            GhostButton("Cancel", onClose)
            PrimaryButton("OK", { onPick(all); onClose() })
        }
    }
}
