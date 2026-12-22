package com.lifora.app.ui.home

import com.lifora.app.domain.Dates
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.ScheduleRules
import java.math.BigDecimal
import java.math.RoundingMode

/** The web's `money(n, currency)`: Indian grouping, no decimals unless the amount has some; a dash for nothing. */
fun fmtMoney(n: Double?, currency: String = "INR"): String {
    if (n == null || n.isNaN()) return "\u2014"
    val frac = n % 1.0 != 0.0
    val bd = BigDecimal(n.toString()).abs().setScale(if (frac) 2 else 0, RoundingMode.HALF_UP)
    val plain = bd.toPlainString()
    val whole = plain.substringBefore('.')
    val fr = if ('.' in plain) "." + plain.substringAfter('.') else ""
    val grouped = if (currency == "INR") {
        if (whole.length > 3) whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3) else whole
    } else whole.reversed().chunked(3).joinToString(",").reversed()
    val sym = InputsParse.currencySymbol(currency)
    val sign = if (n < 0 && bd.signum() != 0) "-" else ""
    return sign + (if (sym == currency.uppercase() && sym.length > 1) "$sym\u00a0" else sym) + grouped + fr
}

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
