@file:Suppress("unused")

package java.time

import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.resetSystemTimeZone
import platform.Foundation.timeZoneWithName
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * The part of java.time that Lifora uses, with the same names and the same answers (the tests of the rules run on the iPhone simulator too).
 * Time zones come from the iPhone. Times are kept to the nanosecond, "now" to the millisecond.
 */

open class DateTimeException(message: String) : RuntimeException(message)

internal fun two(n: Int) = n.toString().padStart(2, '0')
private const val DAY_S = 86_400L

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    val value: Int get() = ordinal + 1
    /** Always in English, the language of the app. */
    fun getDisplayName(style: TextStyle, @Suppress("UNUSED_PARAMETER") locale: Locale): String =
        name.lowercase().replaceFirstChar { it.uppercase() }.let { if (style == TextStyle.SHORT) it.take(3) else it }
}

private fun leap(y: Int) = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
private fun monthLength(y: Int, m: Int) = when (m) { 2 -> if (leap(y)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }

class YearMonth private constructor(val year: Int, val monthValue: Int) {
    fun lengthOfMonth() = monthLength(year, monthValue)
    companion object {
        fun of(y: Int, m: Int): YearMonth { if (m !in 1..12) throw DateTimeException("Invalid value for MonthOfYear: $m"); return YearMonth(y, m) }
    }
}

enum class Month {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER;
    /** Always in English, the only language that is asked for. */
    fun getDisplayName(style: TextStyle, @Suppress("UNUSED_PARAMETER") locale: Locale): String =
        name.lowercase().replaceFirstChar { it.uppercase() }.let { if (style == TextStyle.SHORT) it.take(3) else it }
}

data class LocalDate private constructor(val year: Int, val monthValue: Int, val dayOfMonth: Int) : Comparable<LocalDate> {
    val month get() = Month.entries[monthValue - 1]
    val dayOfWeek: DayOfWeek get() = DayOfWeek.entries[(toEpochDay() + 3).mod(7)]
    val dayOfYear: Int get() = (toEpochDay() - of(year, 1, 1).toEpochDay()).toInt() + 1

    /** Days since 1 January 1970. Years count from March here, so the odd day of a leap year comes last. */
    fun toEpochDay(): Long {
        val y = (if (monthValue <= 2) year - 1 else year).toLong()
        val era = y.floorDiv(400L); val yoe = y - era * 400
        val doy = (153 * (monthValue + (if (monthValue > 2) -3 else 9)) + 2) / 5 + dayOfMonth - 1
        return era * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468
    }
    fun lengthOfMonth() = monthLength(year, monthValue)
    fun plusDays(n: Long): LocalDate = if (n == 0L) this else ofEpochDay(toEpochDay() + n)
    fun minusDays(n: Long) = plusDays(-n)
    fun plusWeeks(n: Long) = plusDays(7 * n)
    fun plusMonths(n: Long): LocalDate {
        val t = year * 12L + (monthValue - 1) + n
        val y = t.floorDiv(12L).toInt(); val m = t.mod(12L).toInt() + 1
        return LocalDate(y, m, minOf(dayOfMonth, monthLength(y, m)))
    }
    fun minusMonths(n: Long) = plusMonths(-n)
    fun plusYears(n: Long) = plusMonths(12 * n)
    fun withDayOfMonth(d: Int) = of(year, monthValue, d)
    fun isBefore(o: LocalDate) = this < o
    fun isAfter(o: LocalDate) = this > o
    fun atStartOfDay(): LocalDateTime = LocalDateTime.of(this, LocalTime.MIDNIGHT)
    fun atStartOfDay(zone: ZoneId): ZonedDateTime = atStartOfDay().atZone(zone)
    fun atTime(h: Int, m: Int): LocalDateTime = LocalDateTime.of(this, LocalTime.of(h, m))
    override fun compareTo(other: LocalDate) = compareValuesBy(this, other, { it.year }, { it.monthValue }, { it.dayOfMonth })
    override fun toString() = (if (year < 0) "-" else "") + kotlin.math.abs(year).toString().padStart(4, '0') + "-" + two(monthValue) + "-" + two(dayOfMonth)

    companion object {
        private val ISO = Regex("(-?\\d{4,})-(\\d\\d)-(\\d\\d)")
        fun of(y: Int, m: Int, d: Int): LocalDate {
            if (m !in 1..12) throw DateTimeException("Invalid value for MonthOfYear: $m")
            if (d !in 1..monthLength(y, m)) throw DateTimeException("Invalid date $y-$m-$d")
            return LocalDate(y, m, d)
        }
        fun ofEpochDay(n: Long): LocalDate {
            val z = n + 719_468
            val era = z.floorDiv(146_097L); val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
            return LocalDate((yoe + era * 400 + (if (m <= 2) 1 else 0)).toInt(), m, (doy - (153 * mp + 2) / 5 + 1).toInt())
        }
        fun now(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDateTime.now(zone).toLocalDate()
        fun parse(s: String): LocalDate {
            val (y, m, d) = (ISO.matchEntire(s) ?: throw DateTimeParseException("Text '$s' could not be parsed")).destructured
            return try { of(y.toInt(), m.toInt(), d.toInt()) } catch (e: DateTimeException) { throw DateTimeParseException("Text '$s' could not be parsed: ${e.message}") }
        }
    }
}

data class LocalTime private constructor(val hour: Int, val minute: Int, val second: Int, val nano: Int) : Comparable<LocalTime> {
    fun toSecondOfDay() = hour * 3600 + minute * 60 + second
    fun isBefore(o: LocalTime) = this < o
    fun isAfter(o: LocalTime) = this > o
    override fun compareTo(other: LocalTime) = compareValuesBy(this, other, { it.toSecondOfDay() }, { it.nano })
    override fun toString() = two(hour) + ":" + two(minute) + (if (second == 0 && nano == 0) "" else ":" + two(second) + fraction(nano))

    companion object {
        private val ISO = Regex("(\\d\\d):(\\d\\d)(?::(\\d\\d)(?:\\.(\\d{1,9}))?)?")
        val MIDNIGHT = LocalTime(0, 0, 0, 0)
        /** as Java prints it: nothing, or 3, 6 or 9 figures */
        internal fun fraction(nano: Int): String {
            if (nano == 0) return ""
            val s = nano.toString().padStart(9, '0')
            return "." + if (s.endsWith("000000")) s.take(3) else if (s.endsWith("000")) s.take(6) else s
        }
        fun of(h: Int, m: Int, s: Int = 0, nano: Int = 0): LocalTime {
            if (h !in 0..23 || m !in 0..59 || s !in 0..59) throw DateTimeException("Invalid time $h:$m:$s")
            return LocalTime(h, m, s, nano)
        }
        fun ofSecondOfDay(n: Long) = of((n / 3600).toInt(), (n / 60 % 60).toInt(), (n % 60).toInt())
        fun now(zone: ZoneId = ZoneId.systemDefault()): LocalTime = LocalDateTime.now(zone).toLocalTime()
        fun parse(s: String): LocalTime {
            val (h, m, sec, f) = (ISO.matchEntire(s) ?: throw DateTimeParseException("Text '$s' could not be parsed")).destructured
            return try { of(h.toInt(), m.toInt(), sec.ifEmpty { "0" }.toInt(), f.padEnd(9, '0').toInt()) } catch (e: DateTimeException) { throw DateTimeParseException("Text '$s' could not be parsed: ${e.message}") }
        }
    }
}

data class LocalDateTime private constructor(private val date: LocalDate, private val time: LocalTime) : Comparable<LocalDateTime> {
    val year get() = date.year
    val monthValue get() = date.monthValue
    val dayOfMonth get() = date.dayOfMonth
    val dayOfWeek get() = date.dayOfWeek
    val hour get() = time.hour
    val minute get() = time.minute
    val second get() = time.second
    val nano get() = time.nano
    fun toLocalDate() = date
    fun toLocalTime() = time
    /** Seconds since 1970 as if this were the time in Greenwich. */
    internal fun utc(): Long = date.toEpochDay() * DAY_S + time.toSecondOfDay()
    fun plusSeconds(n: Long): LocalDateTime = ofUtc(utc() + n, nano)
    fun plusMinutes(n: Long) = plusSeconds(60 * n)
    fun plusHours(n: Long) = plusSeconds(3600 * n)
    fun plusDays(n: Long) = LocalDateTime(date.plusDays(n), time)
    fun minusMinutes(n: Long) = plusMinutes(-n)
    fun minusHours(n: Long) = plusHours(-n)
    fun minusDays(n: Long) = plusDays(-n)
    fun isBefore(o: LocalDateTime) = this < o
    fun isAfter(o: LocalDateTime) = this > o
    fun atOffset(o: ZoneOffset) = OffsetDateTime(this, o)
    fun toInstant(o: ZoneOffset) = Instant.ofEpochSecond(utc() - o.totalSeconds, nano.toLong())

    /** A time the clocks jump over moves on by the jump; one they show twice is the first of the two. */
    fun atZone(zone: ZoneId): ZonedDateTime {
        val before = zone.offsetAt(utc() - DAY_S); val after = zone.offsetAt(utc() + DAY_S)
        for (o in if (before == after) listOf(before) else listOf(before, after)) if (zone.offsetAt(utc() - o) == o) return ZonedDateTime(this, ZoneOffset.ofTotalSeconds(o), zone)
        val at = utc() - before
        val o = zone.offsetAt(at)
        return ZonedDateTime(ofUtc(at + o, nano), ZoneOffset.ofTotalSeconds(o), zone)
    }
    override fun compareTo(other: LocalDateTime) = compareValuesBy(this, other, { it.date }, { it.time })
    override fun toString() = "${date}T$time"

    companion object {
        internal fun ofUtc(s: Long, nano: Int): LocalDateTime {
            val t = s.mod(DAY_S).toInt()
            return LocalDateTime(LocalDate.ofEpochDay(s.floorDiv(DAY_S)), LocalTime.of(t / 3600, t / 60 % 60, t % 60, nano))
        }
        fun of(d: LocalDate, t: LocalTime) = LocalDateTime(d, t)
        fun of(y: Int, mo: Int, d: Int, h: Int, m: Int, s: Int = 0, nano: Int = 0) = LocalDateTime(LocalDate.of(y, mo, d), LocalTime.of(h, m, s, nano))
        fun ofInstant(i: Instant, zone: ZoneId): LocalDateTime = ofUtc(i.epochSecond + zone.offsetAt(i.epochSecond), i.nano)
        fun ofEpochSecond(s: Long, nano: Int, o: ZoneOffset) = ofUtc(s + o.totalSeconds, nano)
        fun now(zone: ZoneId = ZoneId.systemDefault()) = ofInstant(Instant.now(), zone)
        fun parse(s: String): LocalDateTime {
            val t = s.indexOfFirst { it == 'T' || it == 't' }
            if (t < 0) throw DateTimeParseException("Text '$s' could not be parsed")
            return LocalDateTime(LocalDate.parse(s.substring(0, t)), LocalTime.parse(s.substring(t + 1)))
        }
    }
}

/** A moment, the same everywhere on earth. */
data class Instant private constructor(val epochSecond: Long, val nano: Int) : Comparable<Instant> {
    fun toEpochMilli() = epochSecond * 1000 + nano / 1_000_000
    fun plusSeconds(n: Long) = Instant(epochSecond + n, nano)
    fun minusSeconds(n: Long) = plusSeconds(-n)
    fun plusMillis(n: Long): Instant { val t = nano + n.mod(1000L) * 1_000_000; return ofEpochSecond(epochSecond + n.floorDiv(1000L), t) }
    fun minusMillis(n: Long) = plusMillis(-n)
    fun plus(n: Long, unit: ChronoUnit) = plusSeconds(n * unit.seconds)
    fun minus(n: Long, unit: ChronoUnit) = plusSeconds(-n * unit.seconds)
    fun isBefore(o: Instant) = this < o
    fun isAfter(o: Instant) = this > o
    fun atZone(zone: ZoneId): ZonedDateTime { val o = zone.offsetAt(epochSecond); return ZonedDateTime(LocalDateTime.ofUtc(epochSecond + o, nano), ZoneOffset.ofTotalSeconds(o), zone) }
    fun atOffset(o: ZoneOffset) = OffsetDateTime(LocalDateTime.ofUtc(epochSecond + o.totalSeconds, nano), o)
    override fun compareTo(other: Instant) = compareValuesBy(this, other, { it.epochSecond }, { it.nano })
    override fun toString(): String { val t = LocalDateTime.ofUtc(epochSecond, nano); return "${t.toLocalDate()}T${two(t.hour)}:${two(t.minute)}:${two(t.second)}${LocalTime.fraction(nano)}Z" }

    companion object {
        val EPOCH = Instant(0, 0)
        fun ofEpochMilli(ms: Long) = Instant(ms.floorDiv(1000L), ms.mod(1000L).toInt() * 1_000_000)
        fun ofEpochSecond(s: Long, nano: Long = 0) = Instant(s + nano.floorDiv(1_000_000_000L), nano.mod(1_000_000_000L).toInt())
        fun now() = ofEpochMilli(System.currentTimeMillis())
        fun parse(s: String): Instant = OffsetDateTime.parse(s, needSeconds = true).toInstant()
    }
}

/** A place's clock: a name like "Asia/Kolkata", or a fixed distance from Greenwich ([ZoneOffset]). */
open class ZoneId internal constructor(val id: String, private val zone: NSTimeZone?) {
    /** Seconds ahead of Greenwich at that moment (seconds since 1970). */
    internal open fun offsetAt(second: Long): Int = zone!!.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(second.toDouble())).toInt()
    override fun equals(other: Any?) = other is ZoneId && other.id == id
    override fun hashCode() = id.hashCode()
    override fun toString() = id

    companion object {
        private val known = HashMap<String, ZoneId>()
        fun systemDefault(): ZoneId {
            // travelling changes the iPhone's zone while the app is open
            NSTimeZone.resetSystemTimeZone()
            return NSTimeZone.localTimeZone.let { ZoneId(it.name, it) }
        }
        fun of(id: String): ZoneId = known[id] ?: make(id).also { known[id] = it }
        private fun make(id: String): ZoneId = when {
            id == "Z" -> ZoneOffset.UTC
            id.startsWith("+") || id.startsWith("-") -> ZoneOffset.of(id)
            else -> ZoneId(id, id.takeIf { it.isNotBlank() }?.let { NSTimeZone.timeZoneWithName(it) } ?: throw DateTimeException("Unknown time-zone ID: $id"))
        }
    }
}

class ZoneOffset private constructor(val totalSeconds: Int, name: String) : ZoneId(name, null) {
    override fun offsetAt(second: Long) = totalSeconds

    companion object {
        val UTC = ZoneOffset(0, "Z")
        private val ISO = Regex("([+-])(\\d\\d)(?::?(\\d\\d)(?::?(\\d\\d))?)?")
        fun ofTotalSeconds(n: Int): ZoneOffset {
            if (n == 0) return UTC
            val a = kotlin.math.abs(n)
            return ZoneOffset(n, (if (n < 0) "-" else "+") + two(a / 3600) + ":" + two(a / 60 % 60) + (if (a % 60 != 0) ":" + two(a % 60) else ""))
        }
        fun ofHours(h: Int) = ofTotalSeconds(h * 3600)
        fun ofHoursMinutes(h: Int, m: Int) = ofTotalSeconds(h * 3600 + m * 60)
        fun of(s: String): ZoneOffset {
            if (s == "Z" || s == "z") return UTC
            val (sign, h, m, sec) = (ISO.matchEntire(s) ?: throw DateTimeParseException("Invalid ID for ZoneOffset: $s")).destructured
            val n = h.toInt() * 3600 + (m.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0)
            if (n > 18 * 3600 || (m.toIntOrNull() ?: 0) > 59) throw DateTimeParseException("Zone offset not in valid range: $s")
            return ofTotalSeconds(if (sign == "-") -n else n)
        }
    }
}

data class ZonedDateTime internal constructor(private val local: LocalDateTime, val offset: ZoneOffset, val zone: ZoneId) {
    val hour get() = local.hour
    val minute get() = local.minute
    fun toInstant() = local.toInstant(offset)
    fun toLocalDate() = local.toLocalDate()
    fun toLocalTime() = local.toLocalTime()
    fun toLocalDateTime() = local
    fun format(f: DateTimeFormatter) = f.format(this)
}

data class OffsetDateTime internal constructor(private val local: LocalDateTime, val offset: ZoneOffset) {
    fun toInstant() = local.toInstant(offset)
    fun toLocalDate() = local.toLocalDate()
    fun toLocalTime() = local.toLocalTime()
    fun toLocalDateTime() = local
    fun atZoneSameInstant(zone: ZoneId) = toInstant().atZone(zone)
    override fun toString() = "$local$offset"

    companion object {
        fun parse(s: String): OffsetDateTime = parse(s, needSeconds = false)
        internal fun parse(s: String, needSeconds: Boolean): OffsetDateTime {
            val t = s.indexOfFirst { it == 'T' || it == 't' }
            val z = if (t < 0) -1 else s.indexOfAny(charArrayOf('Z', 'z', '+', '-'), t)
            if (z < 0 || needSeconds && z - t < 9) throw DateTimeParseException("Text '$s' could not be parsed")
            return OffsetDateTime(LocalDateTime.parse(s.substring(0, z)), ZoneOffset.of(s.substring(z)))
        }
    }
}
