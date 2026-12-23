package com.lifora.app.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.ui.components.*
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val DEVICES = listOf(Device.GALAXY_360, Device.SMALL_320, Device.FONT_LARGE_360, Device.TABLET_800)

/** Gallery of the shared widgets; also used to eyeball sizes at 320dp and font scale 1.3. */
@Composable
private fun FormFieldsA() {
    var name by remember { mutableStateOf("Electricity bill, Bengaluru flat") }
    var notes by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("bill") }
    var cat by remember { mutableStateOf("food") }
    var due by remember { mutableStateOf<String?>("2026-12-18") }
    var time by remember { mutableStateOf<String?>("19:30") }
    var amount by remember { mutableStateOf<Double?>(4500000.5) }
    var dur by remember { mutableStateOf<Int?>(90) }
    LTextField(name, { name = it }, label = "Name", hint = "What is it called?")
    LTextField(notes, { notes = it }, label = "Notes", placeholder = "Anything to remember", singleLine = false, minLines = 3)
    LTextField("", {}, label = "Phone", error = "Enter a valid number", placeholder = "10 digits")
    ChoiceChips(listOf("bill" to "Bill", "sub" to "Subscription", "income" to "Income", "other" to "Something else entirely"), kind, { kind = it })
    SelectField(listOf("food" to "Food and groceries", "rent" to "Rent", "fun" to "Entertainment"), cat, { cat = it }, label = "Category")
    DateField(due, { due = it }, label = "Due date", optional = true)
    TimeField(time, { time = it }, label = "Time", optional = true, is24Hour = false)
    AmountField(amount, { amount = it }, currency = com.lifora.app.domain.MoneyStyle.INR, label = "Amount")
    DurationField(dur, { dur = it }, label = "Length", start = "19:30")
}

@Composable
private fun FormFieldsB() {
    var n by remember { mutableStateOf<Int?>(3) }
    var color by remember { mutableStateOf<String?>("#6fd6ff") }
    var days by remember { mutableStateOf(listOf(1, 3, 5)) }
    var on by remember { mutableStateOf(true) }
    var chk by remember { mutableStateOf(false) }
    NumberField(n, { n = it }, label = "Remind me before", unit = "days")
    ColorField(color, { color = it }, label = "Colour")
    WeekdaysField(days, { days = it }, label = "Repeat on")
    ToggleRow("Repeat every week", on, { on = it }, sub = "A new copy is added when you finish this one")
    CheckRow("Add to calendar and keep a very long label that wraps to two lines", chk, { chk = it })
    Row(verticalAlignment = Alignment.CenterVertically) { Text("More actions", Modifier.weight(1f)); MoreMenu("More actions for Rent", listOf(MoreItem("Edit", Icons.Outlined.Edit, {}), MoreItem("Delete", Icons.Outlined.Delete, {}, danger = true))) }
}

@Composable
private fun FormInline(title: String, content: @Composable () -> Unit) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
        androidx.compose.material3.Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(), color = Lc.panel, shape = MaterialTheme.shapes.extraLarge) {
            FormSheetBody(title, {}, "Save", {}, true, "Delete", {}, true, "Cancel", fill = !wide, modifier = Modifier) { content() }
        }
    }
}

@Composable
private fun Charts() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(Space.pageX), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Text("Progress", style = MaterialTheme.typography.titleMedium)
        ProgressBar(0.62f, Lc.ok)
        ProgressBar(1f, Lc.bad)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            RingProgress(0.34f, "34%", color = rateColor(0.34f)); RingProgress(0.1f, "10%", size = 56.dp, stroke = 6.dp, color = rateColor(0.1f)); RingProgress(0.8f, "Over", color = Lc.bad)
        }
        Text("Cash flow, last 6 months", style = MaterialTheme.typography.titleSmall)
        BarChart(listOf(40f, 60f, 20f, 90f, 70f, 50f), labels = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec"), second = listOf(30f, 55f, 45f, 60f, 80f, 20f))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) { LegendDot(Lc.ok, "Income"); LegendDot(Lc.bad, "Spending") }
        Text("Spending by day", style = MaterialTheme.typography.titleSmall)
        val daily = List(31) { if (it % 5 == 0) 0f else ((it * 37) % 90 + 10).toFloat() }
        BarChart(daily, labels = List(31) { "${it + 1}" }, color = Lc.ink)
        Text("Trend", style = MaterialTheme.typography.titleSmall)
        Sparkline(listOf(3f, 5f, 4f, 8f, 7f, 10f, 9f))
        Text("Habits", style = MaterialTheme.typography.titleSmall)
        val cols = List(18) { w -> List(7) { d -> val dt = Dates.addDays("2026-08-17", w * 7 + d); HeatCell(dt, (w * 3 + d * 5) % 5, planned = d != 6, future = w == 17 && d > 4, today = w == 16 && d == 4) } }
        HeatmapGrid(cols)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetShots {
    @Test fun formA() { for (d in DEVICES) Harness.shoot(d, "widgets_form_a") { FormInline("New bill") { FormFieldsA() } } }
    @Test fun formB() { for (d in DEVICES) Harness.shoot(d, "widgets_form_b") { FormInline("Edit habit") { FormFieldsB() } } }
    @Test fun charts() { for (d in DEVICES) Harness.shoot(d, "widgets_charts") { Charts() } }
    @Test fun realFormSheet() { for (d in listOf(Device.GALAXY_360, Device.TABLET_800)) Harness.shoot(d, "widgets_real_formsheet") { FormSheet("New bill", {}, onPrimary = {}) { FormFieldsA() } } }
}
