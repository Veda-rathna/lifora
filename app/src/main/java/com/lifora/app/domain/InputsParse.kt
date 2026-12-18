package com.lifora.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.floor

/** Result of [InputsParse.parseAmountText]: the web returns undefined (empty box), null (unreadable) or a number. */
sealed class ParsedAmount {
    /** An empty box (web: undefined). */
    object Empty : ParsedAmount()
    /** Text that cannot be read (web: null). */
    object Invalid : ParsedAmount()
    data class Value(val value: Double) : ParsedAmount()

    /** The number, or null for both empty and unreadable text. */
    val valueOrNull: Double? get() = (this as? Value)?.value
}

/**
 * Parsing and formatting for the app's own time, duration, date and amount inputs, ported from src/lib/inputs.ts.
 * Pure Kotlin. Month numbers passed to [monthGrid] are 0-based, exactly like the web (JS Date months).
 */
object InputsParse {
    private fun pad(n: Int): String = n.toString().padStart(2, '0')

    private fun jsRound(x: Double): Double = floor(x + 0.5)

    /** "HH:mm" -> minutes after midnight. */
    fun hmToMin(hhmm: String): Int {
        val p = hhmm.split(':')
        val h = p.getOrNull(0)?.trim()?.toDoubleOrNull()?.toInt() ?: 0
        val m = p.getOrNull(1)?.trim()?.toDoubleOrNull()?.toInt() ?: 0
        return h * 60 + m
    }

    /** minutes after midnight -> "HH:mm" (wraps past midnight). */
    fun minToHm(n: Double): String {
        val v = (((jsRound(n) % 1440) + 1440) % 1440).toInt()
        return "${pad(v / 60)}:${pad(v % 60)}"
    }
    fun minToHm(n: Int): String = minToHm(n.toDouble())

    /** "19:30" -> "7:30 PM", "07:00" -> "7:00 AM". */
    fun formatTime(hhmm: String?): String {
        if (hhmm.isNullOrEmpty()) return ""
        val n = hmToMin(hhmm)
        val h = n / 60
        val m = n % 60
        return "${((h + 11) % 12) + 1}:${pad(m)} ${if (h < 12) "AM" else "PM"}"
    }

    private val TIME_RE = Regex("^(\\d{1,4})(?:[: ](\\d{1,2}))?\\s*(am|pm|a|p|a m|p m)?$")

    /**
     * Reads what people type for a time: "7", "7pm", "7:30", "730pm", "1930", "19.30",
     * "7 30 p", "noon", "midnight". A bare hour from 1 to 6 with no AM/PM is read as PM
     * (people rarely mean 3 at night). Returns "HH:mm" or null.
     */
    fun parseTimeText(input: String): String? {
        val s = input.trim().lowercase().replace('.', ':').replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        if (s == "noon" || s == "midday") return "12:00"
        if (s == "midnight") return "00:00"
        val m = TIME_RE.find(s) ?: return null
        var hs = m.groupValues[1]
        var ms: String? = m.groups[2]?.value
        if (ms == null && hs.length >= 3) { ms = hs.takeLast(2); hs = hs.dropLast(2) }
        var h = hs.toInt()
        val min = ms?.toInt() ?: 0
        if (ms != null && ms.length == 1) return null
        if (min > 59) return null
        val ap = m.groups[3]?.value?.replaceFirst(" ", "")
        if (ap != null) {
            if (h < 1 || h > 12) return null
            if (ap.startsWith("p") && h != 12) h += 12
            if (ap.startsWith("a") && h == 12) h = 0
        } else {
            if (h == 24 && min == 0) h = 0
            if (h > 23) return null
            if (h in 1..6 && hs.length == 1) h += 12
        }
        return "${pad(h)}:${pad(min)}"
    }

    /** 90 -> "1 h 30 min", 45 -> "45 min", 120 -> "2 h". */
    fun formatDuration(min: Number?): String {
        if (min == null) return ""
        val v = min.toDouble()
        if (!v.isFinite()) return ""
        val h = floor(v / 60).toLong()
        val m = jsRound(v % 60).toLong()
        if (h == 0L) return "$m min"
        return if (m != 0L) "$h h $m min" else "$h h"
    }

    /** Short form for chips: 90 -> "1h 30m". */
    fun shortDuration(min: Int): String {
        val h = Math.floorDiv(min, 60)
        val m = min - h * 60
        if (h == 0) return "${m}m"
        return if (m != 0) "${h}h ${m}m" else "${h}h"
    }

    private val HALF_RE = Regex("^half( an)? ?h(ou)?r$")
    private val NUM_RE = Regex("^(\\d+(?:\\.\\d+)?)$")
    private val HM_RE = Regex("^(\\d+):(\\d{1,2})$")
    private val DUR_RE = Regex("^(?:(\\d+(?:\\.\\d+)?)\\s*(?:h|hr|hrs|hour|hours))?\\s*(?:(\\d+)\\s*(?:m|min|mins|minute|minutes)?)?$")

    /** "45", "45m", "1h", "1.5h", "1h30", "1h 30m", "1:30", "2 hours 15 mins", "half hour" -> minutes. */
    fun parseDurationText(input: String): Int? {
        val s = input.trim().lowercase()
        if (s.isEmpty()) return null
        if (HALF_RE.matches(s)) return 30
        NUM_RE.find(s)?.let { return jsRound(it.groupValues[1].toDouble()).toInt() }
        HM_RE.find(s)?.let { return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        val m = DUR_RE.find(s)
        if (m != null) {
            val a = m.groups[1]?.value
            val b = m.groups[2]?.value
            if (a != null || b != null) {
                return jsRound((if (a != null) a.toDouble() * 60 else 0.0) + (b?.toDouble() ?: 0.0)).toInt()
            }
        }
        return null
    }

    // ---------- dates ----------

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

    /** LocalDate -> 'YYYY-MM-DD'. */
    fun isoOf(d: LocalDate): String = "${d.year}-${pad(d.monthValue)}-${pad(d.dayOfMonth)}"

    /** 'YYYY-MM-DD' -> LocalDate; out-of-range months and days roll over like a JS Date. */
    fun dateOf(iso: String): LocalDate {
        val p = iso.split('-').map { it.trim().toIntOrNull() ?: 0 }
        val y = p.getOrElse(0) { 0 }; val m = p.getOrElse(1) { 0 }; val d = p.getOrElse(2) { 0 }
        return LocalDate.of(y, 1, 1).plusMonths((m - 1).toLong()).plusDays((d - 1).toLong())
    }
    fun addDaysIso(iso: String, n: Int): String = isoOf(dateOf(iso).plusDays(n.toLong()))

    private fun cap(x: String) = x.replaceFirstChar { it.uppercaseChar() }

    /** "2026-12-16" -> "Wed, 16 Dec 2026" (the year is left out when it is [thisYear]). */
    fun formatDate(iso: String?, thisYear: Int? = null): String {
        if (iso.isNullOrEmpty()) return ""
        val parts = iso.split('-')
        if (parts.size < 3 || parts.any { it.trim().toIntOrNull() == null }) return ""
        val d = dateOf(iso)
        val day = DAYS[d.dayOfWeek.value % 7]
        val mon = MONTHS[d.monthValue - 1]
        return "${cap(day)}, ${d.dayOfMonth} ${cap(mon)}${if (d.year == thisYear) "" else " " + d.year}"
    }

    /** The ISO string when y-m-d is a real calendar date, else null. */
    private fun valid(y: Int, m: Int, d: Int): String? {
        val x = LocalDate.of(y, 1, 1).plusMonths((m - 1).toLong()).plusDays((d - 1).toLong())
        return if (x.year == y && x.monthValue == m && x.dayOfMonth == d) isoOf(x) else null
    }

    private val REL_RE = Regex("^(?:in )?\\+?(\\d+) ?(d|day|days|w|wk|week|weeks|m|mo|month|months)$")
    private val WD_RE = Regex("^(next |this )?([a-z]{3})[a-z]*$")
    private val ISO_RE = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$")
    private val DM_RE = Regex("^(\\d{1,2})[/\\-. ](\\d{1,2})(?:[/\\-. ](\\d{2}|\\d{4}))?$")
    private val D_MON_RE = Regex("^(\\d{1,2})(?:st|nd|rd|th)? ([a-z]{3})[a-z]*(?: (\\d{2}|\\d{4}))?$")
    private val MON_D_RE = Regex("^([a-z]{3})[a-z]* (\\d{1,2})(?:st|nd|rd|th)?(?: (\\d{2}|\\d{4}))?$")
    private val DAY_RE = Regex("^(\\d{1,2})$")

    /**
     * Reads what people type for a date. Day comes before month, as in India:
     * "16/12", "16-12-2026", "16 dec", "dec 16", "2026-12-16", "today", "tomorrow",
     * "yesterday", "mon", "next friday", "in 3 days", "+2w".
     * A day and month with no year means the next time that date comes round,
     * unless [past] is set (for "done on" style fields), then the last time.
     */
    fun parseDateText(input: String, ref: String, past: Boolean = false): String? {
        val s = input.trim().lowercase().replace(',', ' ').replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        if (s == "today" || s == "tod" || s == "now") return ref
        if (s == "tomorrow" || s == "tmrw" || s == "tom") return addDaysIso(ref, 1)
        if (s == "yesterday") return addDaysIso(ref, -1)
        var m = REL_RE.find(s)
        if (m != null) {
            val n = m.groupValues[1].toInt()
            val u = m.groupValues[2][0]
            if (u == 'd') return addDaysIso(ref, n)
            if (u == 'w') return addDaysIso(ref, n * 7)
            val d = dateOf(ref)
            val first = d.withDayOfMonth(1).plusMonths(n.toLong())
            return isoOf(first.withDayOfMonth(minOf(d.dayOfMonth, first.lengthOfMonth())))
        }
        m = WD_RE.find(s)
        if (m != null && m.groupValues[2] in DAYS) {
            val want = DAYS.indexOf(m.groupValues[2])
            val now = dateOf(ref).dayOfWeek.value % 7
            var diff = Math.floorMod(want - now + 7, 7)
            if (diff == 0 && m.groups[1]?.value == "next ") diff = 7
            if (past && diff > 0) diff -= 7
            return addDaysIso(ref, diff)
        }
        m = ISO_RE.find(s)
        if (m != null) return valid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        val ry = dateOf(ref).year
        fun fill(d: Int, mo: Int, y: Int?): String? {
            if (y != null) return valid(if (y < 100) 2000 + y else y, mo, d)
            val a = valid(ry, mo, d) ?: return valid(ry + (if (past) -1 else 1), mo, d)
            if (!past && a < ref) return valid(ry + 1, mo, d)
            if (past && a > ref) return valid(ry - 1, mo, d)
            return a
        }
        m = DM_RE.find(s)
        if (m != null) return fill(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groups[3]?.value?.toInt())
        m = D_MON_RE.find(s)
        if (m != null && m.groupValues[2] in MONTHS) return fill(m.groupValues[1].toInt(), MONTHS.indexOf(m.groupValues[2]) + 1, m.groups[3]?.value?.toInt())
        m = MON_D_RE.find(s)
        if (m != null && m.groupValues[1] in MONTHS) return fill(m.groupValues[2].toInt(), MONTHS.indexOf(m.groupValues[1]) + 1, m.groups[3]?.value?.toInt())
        m = DAY_RE.find(s)
        if (m != null) {
            // just a day of the month: the next (or last) time that day comes round
            val day = m.groupValues[1].toInt()
            val d = dateOf(ref)
            for (i in 0 until 3) {
                val x = LocalDate.of(d.year, 1, 1).plusMonths((d.monthValue - 1 + (if (past) -i else i)).toLong()).plusDays((day - 1).toLong())
                if (x.dayOfMonth != day) continue
                val iso = isoOf(x)
                if (if (past) iso <= ref else iso >= ref) return iso
            }
            return null
        }
        return null
    }

    /** The 6 x 7 grid of days shown for a month, starting on Monday. [month] is 0-based (0 = January) as on the web. */
    fun monthGrid(year: Int, month: Int): List<String> {
        val first = LocalDate.of(year, 1, 1).plusMonths(month.toLong())
        val lead = (first.dayOfWeek.value + 6) % 7 // Monday = 0
        val start = first.minusDays(lead.toLong())
        return List(42) { isoOf(start.plusDays(it.toLong())) }
    }

    // ---------- amounts ----------

    private val STRIP_RE = Regex("[₹$€£,\\s]|\\brs\\.?|\\binr\\b")
    private val AMOUNT_RE = Regex("^(-?\\d*\\.?\\d+)(k|thousand|l|lac|lakh|lakhs|cr|crore|crores|m|mn)?$")
    private val MULT = mapOf(
        "k" to 1e3, "thousand" to 1e3, "l" to 1e5, "lac" to 1e5, "lakh" to 1e5, "lakhs" to 1e5,
        "cr" to 1e7, "crore" to 1e7, "crores" to 1e7, "m" to 1e6, "mn" to 1e6,
    )

    /**
     * Reads an amount: "45000", "45,000", "45k", "1.2 lakh", "1.5L", "2 cr", "₹ 1,200.50".
     * Empty box -> [ParsedAmount.Empty]; text it cannot read -> [ParsedAmount.Invalid].
     */
    fun parseAmountText(input: String): ParsedAmount {
        val s = input.trim().lowercase().replace(STRIP_RE, "")
        if (s.isEmpty()) return ParsedAmount.Empty
        val m = AMOUNT_RE.find(s) ?: return ParsedAmount.Invalid
        val v = m.groupValues[1].toDouble() * (m.groups[2]?.value?.let { MULT[it] } ?: 1.0)
        return ParsedAmount.Value(jsRound(v * 100) / 100)
    }

    /** 4500000 -> "45,00,000" for INR (Indian grouping), "4,500,000" for others; up to 2 decimals. */
    fun groupAmount(n: Double?, currency: String = "INR"): String {
        if (n == null || !n.isFinite()) return ""
        val bd = BigDecimal(n.toString()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        val neg = bd.signum() < 0
        val plain = bd.abs().toPlainString()
        val whole = plain.substringBefore('.')
        val frac = if ('.' in plain) "." + plain.substringAfter('.') else ""
        val grouped = if (currency == "INR" && whole.length > 3) {
            val head = whole.dropLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
        } else {
            whole.reversed().chunked(3).joinToString(",").reversed()
        }
        return (if (neg) "-" else "") + grouped + frac
    }
    fun groupAmount(n: Int, currency: String = "INR"): String = groupAmount(n.toDouble(), currency)

    /** Narrow currency symbols, as `Intl.NumberFormat(..., { currencyDisplay: 'narrowSymbol' })` gives them. */
    private val SYMBOLS = mapOf(
        "INR" to "₹", "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥", "CNY" to "¥", "KRW" to "₩",
        "AUD" to "$", "CAD" to "$", "NZD" to "$", "SGD" to "$", "HKD" to "$", "MXN" to "$", "BRL" to "R$",
        "RUB" to "₽", "ZAR" to "R", "THB" to "฿", "PHP" to "₱", "VND" to "₫", "ILS" to "₪", "TRY" to "₺",
        "UAH" to "₴", "NGN" to "₦", "BDT" to "৳", "PLN" to "zł", "CZK" to "Kč", "SEK" to "kr", "NOK" to "kr",
        "DKK" to "kr", "IDR" to "Rp", "TWD" to "$", "EGP" to "E£", "PKR" to "Rs", "LKR" to "Rs", "NPR" to "Rs",
    )

    /** The symbol for a currency code, e.g. INR -> "₹". Unknown codes come back as the code. */
    fun currencySymbol(code: String = "INR"): String = SYMBOLS[code.uppercase()] ?: code
}
