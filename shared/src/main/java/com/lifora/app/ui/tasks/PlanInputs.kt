package com.lifora.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Col
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ImportOptions
import com.lifora.app.domain.PlanImport
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.theme.Space

private val REPEATS = listOf("" to "none", "daily" to "daily", "weekly" to "weekly", "weekdays" to "weekdays", "weekends" to "weekends")
private val WEEKDAYS = listOf("Mon" to "Monday", "Tue" to "Tuesday", "Wed" to "Wednesday", "Thu" to "Thursday", "Fri" to "Friday", "Sat" to "Saturday", "Sun" to "Sunday")
private const val NUMBER = "number"

/**
 * One value of a row of a schedule, with the input that fits its column. The row keeps the text as it stands in a file ("Day 3", "+1 18:00"); this reads it,
 * and writes it back in the same way, so nobody has to know how it is written. What cannot be read shows as [error] until something is picked.
 */
@Composable
internal fun PlanInput(col: Col, value: String, onChange: (String) -> Unit, o: ImportOptions, modifier: Modifier = Modifier, label: String? = null, error: String? = null, date: String? = null) {
    val name = PlanImport.COLS.first { it.key == col }.label
    when (col) {
        Col.DAY -> DayInput(value, onChange, modifier, label, name, error)
        Col.DATE -> DateField(
            PlanImport.parseDate(value, o.startDate), { onChange(it.orEmpty()) }, modifier, label, hint = if (label != null) "Used instead of the day" else null, error = error, optional = true,
            placeholder = if (value.isBlank() && date != null) Dates.nice(date) else "No date",
        )
        Col.TIME -> TimeField(
            PlanImport.parseTime(value), { onChange(it.orEmpty()) }, modifier, label, error = error, optional = true,
            placeholder = if (value.isBlank() && o.defaultTime.isNotEmpty()) o.defaultTime else "Any time",
        )
        Col.DURATION -> DurationField(PlanImport.parseDuration(value), { onChange(it?.toString().orEmpty()) }, modifier, label, error = error)
        Col.DEADLINE -> DeadlineInput(value, onChange, o, modifier, label, name, error)
        Col.REPEAT -> {
            val read = PlanImport.parseRepeat(value)
            val now = if (value.isBlank() || read == "none") "" else read ?: value
            SelectField(if (REPEATS.none { it.first == now }) listOf(now to now) + REPEATS else REPEATS, now, onChange, modifier, label, error = error, placeholder = "none", sheetTitle = name)
        }
        else -> LTextField(value, onChange, modifier, label, error = error, description = name)
    }
}

/** The day of the plan by its number, or the first Monday, Tuesday... from its start. */
@Composable
private fun DayInput(value: String, onChange: (String) -> Unit, modifier: Modifier, label: String?, name: String, error: String?) {
    val number = PlanImport.dayNumber(value)
    val weekday = if (number == null) PlanImport.dayWeekday(value) else null
    val now = if (number != null) NUMBER else weekday?.let { WEEKDAYS[(it + 6) % 7].first } ?: value.trim()
    val options = listOf("" to "No day", NUMBER to "Day number") + WEEKDAYS
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SelectField(if (options.none { it.first == now }) listOf(now to now) + options else options, now, { onChange(if (it == NUMBER) "${number ?: 1}" else it) }, sheetTitle = name)
            if (number != null) NumberField(number, { onChange("${it ?: 1}") }, min = 1, max = 9999)
        }
    }
    if (label != null) Field(label, modifier, null, error, content) else Column(modifier) { content() }
}

/** None, some days after the task, or a date; each with a time if wanted. */
@Composable
private fun DeadlineInput(value: String, onChange: (String) -> Unit, o: ImportOptions, modifier: Modifier, label: String?, name: String, error: String?) {
    val d = PlanImport.readDeadline(value, o.startDate)
    val now = when { value.isBlank() -> ""; d == null -> value; d.date != null -> "date"; else -> "after" }
    val options = listOf("" to if (o.deadlineMode == "default") "The default" else "No deadline", "after" to "Days after the task", "date" to "On a date")
    fun put(x: PlanImport.RowDeadline) = onChange(PlanImport.writeDeadline(x))
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SelectField(if (options.none { it.first == now }) listOf(now to value) + options else options, now, { k ->
                when (k) {
                    "" -> onChange("")
                    "after" -> put(PlanImport.RowDeadline(days = d?.days ?: 0, time = d?.time))
                    "date" -> put(PlanImport.RowDeadline(date = d?.date ?: o.startDate, time = d?.time))
                }
            }, sheetTitle = name)
            if (d != null) {
                if (d.date != null) DateField(d.date, { if (it != null) put(d.copy(date = it)) })
                else NumberField(d.days, { put(d.copy(days = it ?: 0)) }, min = 0, max = 365, unit = if (d.days == 1) "day" else "days")
                TimeField(d.time, { put(d.copy(time = it)) }, optional = true, placeholder = "End of the day")
            }
        }
    }
    if (label != null) Field(label, modifier, null, error, content) else Column(modifier) { content() }
}
