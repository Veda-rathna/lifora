package com.lifora.app.domain

import java.time.LocalDate
import java.time.ZoneId

/**
 * Date helpers, ported from src/lib/dates.ts. Dates are local calendar dates stored as 'YYYY-MM-DD'
 * strings, so a due date never shifts with time zones. Function names match the web app.
 */
object Dates {
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** Tests can pin "now" here. */
    @Volatile var clock: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) }

    fun fmt(y: Int, m: Int, d: Int): String = "%04d-%02d-%02d".format(y, m, d)
    fun parse(s: String): Triple<Int, Int, Int> { val p = s.take(10).split('-').map { it.toIntOrNull() ?: 0 }; return Triple(p.getOrElse(0) { 0 }, p.getOrElse(1) { 1 }, p.getOrElse(2) { 1 }) }
    fun toLocal(s: String): LocalDate = parse(s).let { (y, m, d) -> LocalDate.of(y, m, 1).plusDays((d - 1).toLong()) }
    fun of(d: LocalDate): String = fmt(d.year, d.monthValue, d.dayOfMonth)
    fun today(): String = of(clock())

    fun daysInMonth(y: Int, m: Int): Int = java.time.YearMonth.of(y, m).lengthOfMonth()
    fun addDays(s: String, n: Int): String = of(toLocal(s).plusDays(n.toLong()))

    /** Add months, clamping to the month's last day. anchorDay keeps "31st" stable across short months. */
    fun addMonths(s: String, n: Int, anchorDay: Int? = null): String {
        val (y, m, d) = parse(s)
        val total = y * 12 + (m - 1) + n
        val ny = Math.floorDiv(total, 12)
        val nm = Math.floorMod(total, 12) + 1
        val day = minOf(anchorDay ?: d, daysInMonth(ny, nm))
        return fmt(ny, nm, day)
    }

    fun addInterval(s: String, every: Int, unit: String, anchorDay: Int? = null): String = when (unit) {
        "day" -> addDays(s, every)
        "week" -> addDays(s, every * 7)
        "month" -> addMonths(s, every, anchorDay)
        "year" -> addMonths(s, every * 12, anchorDay)
        else -> addDays(s, every)
    }

    /** Whole days from a to b (positive when b is later). */
    fun diffDays(a: String, b: String): Int = java.time.temporal.ChronoUnit.DAYS.between(toLocal(a), toLocal(b)).toInt()

    fun minDate(vararg ds: String?): String? = ds.filterNotNull().filter { it.isNotEmpty() }.minOrNull()

    fun nice(s: String?, withYear: Boolean = false): String {
        if (s.isNullOrEmpty()) return "—"
        val (y, m, d) = parse(s)
        return "$d ${MONTHS[m - 1]}" + if (withYear || y != clock().year) " $y" else ""
    }

    /** "5 Jan", never with the year: for narrow date columns whose title already says which days they cover. */
    fun short(s: String): String { val (_, m, d) = parse(s); return "$d ${MONTHS[m - 1]}" }

    fun relative(s: String, ref: String = today()): String {
        val n = diffDays(ref, s)
        return when {
            n == 0 -> "today"; n == 1 -> "tomorrow"; n == -1 -> "yesterday"
            n < 0 -> "${-n} days ago"; n < 14 -> "in $n days"; else -> nice(s)
        }
    }

    fun monthKey(s: String): String = s.take(7)
    fun unitLabel(every: Int, unit: String): String = "$every $unit${if (every == 1) "" else "s"}"

    /** JS Date#getDay(): 0 = Sunday … 6 = Saturday. */
    fun weekday(s: String): Int = toLocal(s).dayOfWeek.value % 7
}
