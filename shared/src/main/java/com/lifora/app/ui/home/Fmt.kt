package com.lifora.app.ui.home

import com.lifora.app.domain.MoneyStyle
import com.lifora.app.domain.Dates
import com.lifora.app.domain.ScheduleRules

/** An amount the way the person chose in Settings > Money and currency; a dash for nothing. */
fun fmtMoney(n: Double?, currency: MoneyStyle): String = currency.format(n)

/** "Mon" for a date (the web's toLocaleDateString weekday short). */
fun dayName(d: String): String = java.time.format.TextStyle.SHORT.let { Dates.toLocal(d).dayOfWeek.getDisplayName(it, java.util.Locale.ENGLISH) }

fun dayNum(d: String): Int = d.substring(8, 10).toInt()

fun greeting(hour: Int): String = if (hour < 12) "Good morning" else if (hour < 17) "Good afternoon" else "Good evening"

fun hourNow(): Int = java.time.LocalTime.now().hour

fun minuteNow(): Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }

/** A date said once: "Today 6:30 AM", "Tomorrow", else "22 Dec 3 PM" ([weekday]: "Tue 22 Dec"). */
fun whenText(date: String, time: String? = null, ref: String = Dates.today(), weekday: Boolean = false): String {
    val day = when (Dates.diffDays(ref, date)) { 0 -> "Today"; 1 -> "Tomorrow"; else -> (if (weekday) dayName(date) + " " else "") + Dates.nice(date) }
    return if (time.isNullOrEmpty()) day else "$day ${ScheduleRules.niceTime(time)}"
}

/** "Overdue 2 days". */
fun overdueText(date: String, ref: String = Dates.today()): String = Dates.diffDays(date, ref).let { if (it > 0) "Overdue $it day${if (it == 1) "" else "s"}" else "Overdue" }

/** A category or area name for a row's meta line; long names are left out, they would be cut there. */
internal fun shortCategory(name: String?): String? = name?.takeIf { it.isNotEmpty() && it.length <= 14 }
