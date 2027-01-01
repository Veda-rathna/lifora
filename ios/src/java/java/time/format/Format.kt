package java.time.format

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.two
import java.util.Locale

class DateTimeParseException(message: String) : DateTimeException(message)
enum class TextStyle { FULL, SHORT }

/** Writes times by a pattern of the letters y M d E H h m s S a and text between quotes. */
class DateTimeFormatter private constructor(private val parts: List<Pair<String, Boolean>>, private val zone: ZoneId?) {
    fun withZone(z: ZoneId) = DateTimeFormatter(parts, z)
    fun format(i: Instant): String = write(LocalDateTime.ofInstant(i, zone ?: throw DateTimeException("a zone is needed")))
    fun format(z: ZonedDateTime): String = write(if (zone != null) LocalDateTime.ofInstant(z.toInstant(), zone) else z.toLocalDateTime())
    fun format(t: LocalDateTime): String = write(t)

    private fun write(t: LocalDateTime) = parts.joinToString("") { (p, plain) ->
        if (plain) p else when (p) {
            "yyyy" -> t.year.toString().padStart(4, '0')
            "EEEE" -> t.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            "EEE" -> t.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            "MMMM" -> Month.entries[t.monthValue - 1].getDisplayName(TextStyle.FULL, Locale.getDefault())
            "MMM" -> Month.entries[t.monthValue - 1].getDisplayName(TextStyle.SHORT, Locale.getDefault())
            "MM" -> two(t.monthValue)
            "dd" -> two(t.dayOfMonth)
            "d" -> t.dayOfMonth.toString()
            "HH" -> two(t.hour)
            "H" -> t.hour.toString()
            "h" -> ((t.hour + 11) % 12 + 1).toString()
            "mm" -> two(t.minute)
            "ss" -> two(t.second)
            "SSS" -> (t.nano / 1_000_000).toString().padStart(3, '0')
            "a" -> if (t.hour < 12) "AM" else "PM"
            else -> error("pattern not known here: $p")
        }
    }

    companion object {
        fun ofPattern(p: String, @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault()): DateTimeFormatter {
            val out = mutableListOf<Pair<String, Boolean>>()
            var i = 0
            while (i < p.length) {
                val c = p[i]
                if (c == '\'') { val e = p.indexOf('\'', i + 1); out += p.substring(i + 1, e) to true; i = e + 1; continue }
                var e = i + 1
                if (c.isLetter()) while (e < p.length && p[e] == c) e++
                out += p.substring(i, e) to !c.isLetter()
                i = e
            }
            return DateTimeFormatter(out, null)
        }
    }
}
