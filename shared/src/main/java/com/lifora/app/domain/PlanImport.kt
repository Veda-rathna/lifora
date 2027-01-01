package com.lifora.app.domain

import com.lifora.app.domain.JsRegex.re
import com.lifora.app.model.Category
import com.lifora.app.model.Plan
import com.lifora.app.model.RepeatKind
import com.lifora.app.model.Task
import java.time.LocalDateTime

/** The columns of the import table (web `Col`). [key] is the web string. */
enum class Col(val key: String) {
    TITLE("title"), DAY("day"), DATE("date"), TIME("time"), DURATION("duration"), DEADLINE("deadline"), REPEAT("repeat"), CATEGORY("category"), NOTES("notes");
}

/** One editable row of an imported schedule (web `EditRow`). All cells are text, as typed. */
data class EditRow(
    val id: String,
    val title: String = "",
    val day: String = "",
    val date: String = "",
    val time: String = "",
    val duration: String = "",
    val deadline: String = "",
    val repeat: String = "",
    val category: String = "",
    val notes: String = "",
    val skip: Boolean = false,
) {
    operator fun get(c: Col): String = when (c) {
        Col.TITLE -> title; Col.DAY -> day; Col.DATE -> date; Col.TIME -> time; Col.DURATION -> duration
        Col.DEADLINE -> deadline; Col.REPEAT -> repeat; Col.CATEGORY -> category; Col.NOTES -> notes
    }

    fun with(c: Col, v: String): EditRow = when (c) {
        Col.TITLE -> copy(title = v); Col.DAY -> copy(day = v); Col.DATE -> copy(date = v); Col.TIME -> copy(time = v)
        Col.DURATION -> copy(duration = v); Col.DEADLINE -> copy(deadline = v); Col.REPEAT -> copy(repeat = v)
        Col.CATEGORY -> copy(category = v); Col.NOTES -> copy(notes = v)
    }
}

/** A column heading in the editor (web `COLS` entry). */
data class ColSpec(val key: Col, val label: String, val width: String? = null)

/** What tableToRows gives back (web `{ rows, mapped, headers }`). */
data class TableRows(val rows: List<EditRow>, val mapped: List<Col?>, val headers: List<String>)

/** The importer's settings (web `ImportOptions`). [deadlineMode] is 'off', 'column' or 'default'. */
data class ImportOptions(
    val startDate: String,
    /** used when a row has no time; '' = leave untimed */
    val defaultTime: String,
    val defaultDuration: Int,
    /** off: no deadlines; column: only rows that give one; default: rows without one get the default */
    val deadlineMode: String,
    /** default deadline: N days after the task's day, at this time */
    val deadlineDays: Int,
    val deadlineTime: String,
)

/** A row after reading its text (web `Resolved`). */
data class Resolved(
    val id: String,
    val ok: Boolean,
    val errors: Map<Col, String>,
    val title: String,
    val date: String? = null,
    val time: String? = null,
    val durationMin: Int? = null,
    val deadline: String? = null,
    val repeat: String,
    val category: String,
    val notes: String? = null,
)

/** Plan switches for [PlanImport.buildPlan] (web `opts`). */
data class PlanSwitches(val loop: Boolean, val repeatsOn: Boolean, val cycleDays: Int? = null)

/** Result of [PlanImport.buildPlan]. */
data class BuiltPlan(val plan: Plan, val tasks: List<Task>, val newCats: List<Category>)

data class PlanProgress(val done: Int, val total: Int, val overdue: Int)

data class FindReplaceResult(val rows: List<EditRow>, val count: Int)

/**
 * Reading CSV / Excel schedules into editable rows, and turning rows into plan tasks. Ported from src/lib/planImport.ts.
 * Excel cells are `null`, `String`, `Number`, `Boolean` or `LocalDateTime` (UTC fields of a date), as [Xlsx.readSheet] gives them.
 */
object PlanImport {
    val COLS: List<ColSpec> = listOf(
        ColSpec(Col.TITLE, "Title", "280px"),
        ColSpec(Col.DAY, "Day", "80px"),
        ColSpec(Col.DATE, "Date", "140px"),
        ColSpec(Col.TIME, "Time", "100px"),
        ColSpec(Col.DURATION, "Length", "80px"),
        ColSpec(Col.DEADLINE, "Deadline", "150px"),
        ColSpec(Col.REPEAT, "Repeat", "110px"),
        ColSpec(Col.CATEGORY, "Category", "130px"),
        ColSpec(Col.NOTES, "Notes", "240px"),
    )

    fun blankRow(
        id: String = Ids.uid(), title: String = "", day: String = "", date: String = "", time: String = "", duration: String = "",
        deadline: String = "", repeat: String = "", category: String = "", notes: String = "", skip: Boolean = false,
    ): EditRow = EditRow(id, title, day, date, time, duration, deadline, repeat, category, notes, skip)

    // ---------- CSV ----------

    private val CSV_NEEDS_QUOTES = re("""[",\n\r]""")
    private val NEWLINE = re("""\r?\n""")

    fun parseCSV(text0: String): List<List<String>> {
        var text = text0
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        val firstLine = NEWLINE.find(text)?.let { text.substring(0, it.range.first) } ?: text
        val delim = listOf(',', ';', '\t').map { d -> d to (firstLine.count { it == d } + 1) }.sortedByDescending { it.second }[0].first
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        var cell = StringBuilder()
        var q = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (q) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else q = false
                } else cell.append(ch)
            } else if (ch == '"' && cell.isEmpty()) q = true
            else if (ch == delim) { row.add(cell.toString()); cell = StringBuilder() }
            else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                row.add(cell.toString()); rows.add(row); row = ArrayList(); cell = StringBuilder()
            } else cell.append(ch)
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows.filter { r -> r.any { JsRegex.trim(it) != "" } }
    }

    private fun csvCell(v: String): String = if (CSV_NEEDS_QUOTES.containsMatchIn(v)) "\"" + v.replace("\"", "\"\"") + "\"" else v
    fun toCSV(rows: List<List<String>>): String = rows.joinToString("\r\n") { r -> r.joinToString(",") { csvCell(it) } } + "\r\n"

    // ---------- Header matching ----------

    private val ALIASES: List<Pair<Col, List<String>>> = listOf(
        Col.TITLE to listOf("title", "task", "topic", "topics", "name", "subject", "activity", "item", "what", "todo", "event", "work", "goal"),
        Col.DAY to listOf("day", "dayno", "daynumber", "dayno.", "dayofplan", "dayindex", "weekday", "dayofweek"),
        Col.DATE to listOf("date", "on", "scheduleddate", "startdate", "when"),
        Col.TIME to listOf("time", "start", "starttime", "at", "from", "slot"),
        Col.DURATION to listOf("duration", "durationmin", "durationmins", "durationminutes", "minutes", "mins", "min", "length", "hours", "durationhours", "timeneeded"),
        Col.DEADLINE to listOf("deadline", "due", "dueby", "duedate", "duetime", "endby", "finishby", "by"),
        Col.REPEAT to listOf("repeat", "repeats", "recurrence", "recurring", "frequency", "every"),
        Col.CATEGORY to listOf("category", "type", "tag", "tags", "area", "group", "section"),
        Col.NOTES to listOf("notes", "note", "description", "details", "resources", "link", "links", "comment", "comments", "remarks", "subtopics"),
    )
    private val PAREN_GROUP = re("""\(.*?\)""")
    private val NOT_ALNUM = re("""[^a-z0-9]""")
    private fun norm(h: String): String = NOT_ALNUM.replace(PAREN_GROUP.replace(h.lowercase()) { m -> m.value.replace("(", "").replace(")", "") }, "")

    fun mapHeaders(headers: List<String>): List<Col?> {
        val used = HashSet<Col>()
        return headers.map { h ->
            val n = norm(h)
            if (n.isEmpty()) return@map null
            var hit = ALIASES.firstOrNull { (c, al) -> c !in used && n in al }?.first
            if (hit == null) hit = ALIASES.firstOrNull { (c, al) -> c !in used && al.any { it.length > 3 && n.startsWith(it) } }?.first
            if (hit != null) used.add(hit)
            hit
        }
    }

    private val HOURS_HEADER = re("""hour|hrs""", "i")

    /** A table (first row = headers) to editable rows. Columns we don't know are added to notes. */
    fun tableToRows(table: List<List<String?>>): TableRows {
        if (table.isEmpty()) return TableRows(emptyList(), emptyList(), emptyList())
        val headers = table[0].map { JsRegex.trim(it ?: "") }
        var mapped: MutableList<Col?> = mapHeaders(headers).toMutableList()
        var body = table.drop(1)
        // No recognisable header: treat the first column as the title.
        if (Col.TITLE !in mapped) {
            if (mapped.all { it == null }) { body = table; mapped = headers.mapIndexed { i, _ -> if (i == 0) Col.TITLE else null }.toMutableList() }
            else { val i = mapped.indexOf(null); if (i >= 0) mapped[i] = Col.TITLE }
        }
        val hoursCol = headers.indices.firstOrNull { mapped[it] == Col.DURATION && HOURS_HEADER.containsMatchIn(headers[it]) } ?: -1
        val rows = body.map { r ->
            var row = blankRow()
            val extra = ArrayList<String>()
            r.forEachIndexed { i, v ->
                val value = JsRegex.trim(v ?: "")
                if (value.isEmpty()) return@forEachIndexed
                val c = mapped.getOrNull(i)
                if (c != null) {
                    val n = JsNumber.toNumber(value)
                    row = row.with(c, if (c == Col.DURATION && i == hoursCol && !n.isNaN()) JsNumber.roundToString(n * 60) else value)
                } else if (headers.getOrNull(i).orEmpty().isNotEmpty()) extra.add("${headers[i]}: $value")
            }
            if (extra.isNotEmpty()) row = row.copy(notes = (listOf(row.notes) + extra).filter { it.isNotEmpty() }.joinToString(" \u00b7 "))
            row
        }.filter { it.title.isNotEmpty() || it.day.isNotEmpty() || it.date.isNotEmpty() }
        return TableRows(rows, mapped, headers)
    }

    // ---------- Excel ----------

    private fun excelDate(d: LocalDateTime): String = Dates.fmt(d.year, d.monthValue, d.dayOfMonth)
    private fun excelTime(d: LocalDateTime): String = "${d.hour.toString().padStart(2, '0')}:${d.minute.toString().padStart(2, '0')}"

    /** Excel cells to strings: dates become YYYY-MM-DD, times HH:mm. */
    fun sheetToTable(data: List<List<Any?>?>): List<List<String>> {
        if (data.isEmpty()) return emptyList()
        val headers = (data[0] ?: emptyList()).map { v -> cellString(v) }
        val mapped = mapHeaders(headers)
        return data.mapIndexed { ri, r ->
            (r ?: emptyList()).mapIndexed { i, v ->
                if (ri == 0) return@mapIndexed cellString(v)
                val c = mapped.getOrNull(i)
                if (v is LocalDateTime) {
                    val hasTime = v.hour != 0 || v.minute != 0
                    if (c == Col.TIME) return@mapIndexed excelTime(v)
                    if (v.year < 1901) return@mapIndexed excelTime(v) // a time-only cell
                    return@mapIndexed if (hasTime && (c == Col.DEADLINE || c == Col.DATE)) "${excelDate(v)} ${excelTime(v)}" else excelDate(v)
                }
                if (v is Number && c == Col.TIME && v.toDouble() > 0 && v.toDouble() < 1) {
                    val m = JsCompat.round(v.toDouble() * 24 * 60)
                    return@mapIndexed "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
                }
                cellString(v)
            }
        }
    }

    /** String(v) for a cell, with null as ''. */
    private fun cellString(v: Any?): String = when (v) {
        null -> ""
        is Double -> JsNumber.toString(v)
        is Number -> JsNumber.toString(v.toDouble())
        else -> v.toString()
    }

    /**
     * Reads a picked file into rows. [name] decides the format: .xlsx / .xlsm go through [Xlsx], .xls is refused, anything else is CSV text.
     * (Web: `readFileToRows(file)`.)
     */
    fun readFileToRows(name: String, bytes: ByteArray): TableRows {
        val n = name.lowercase()
        if (n.endsWith(".xlsx") || n.endsWith(".xlsm")) return tableToRows(sheetToTable(Xlsx.readSheet(bytes)))
        if (n.endsWith(".xls")) throw Exception("Old .xls files are not supported. Save it as .xlsx or .csv and try again.")
        return tableToRows(parseCSV(String(bytes, Charsets.UTF_8)))
    }

    // ---------- Parsing cell values ----------

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

    private fun valid(y: Int, m: Int, d: Int): String? {
        if (m < 1 || m > 12 || d < 1 || d > 31 || y < 1900 || y > 2200) return null
        return if (d <= java.time.YearMonth.of(y, m).lengthOfMonth()) Dates.fmt(y, m, d) else null
    }

    private val D_ISO = re("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""")
    private val D_DMY = re("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})$""")
    private val D_DAY_MON = re("""^(\d{1,2})(?:st|nd|rd|th)?[\s-]+([a-z]{3})[a-z]*,?[\s-]*(\d{4})?$""")
    private val D_MON_DAY = re("""^([a-z]{3})[a-z]*[\s-]+(\d{1,2})(?:st|nd|rd|th)?,?[\s-]*(\d{4})?$""")

    /** YYYY-MM-DD, DD-MM-YYYY, DD/MM/YYYY (Indian order), "15 Dec 2026", "Dec 15". */
    fun parseDate(s0: String, ref: String = Dates.today()): String? {
        val s = JsRegex.trim(s0).lowercase()
        if (s.isEmpty()) return null
        if (s == "today") return ref
        if (s == "tomorrow") return Dates.addDays(ref, 1)
        fun refYear(): Int = ref.take(4).toIntOrNull() ?: 0
        var m = D_ISO.find(s)
        if (m != null) return valid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        m = D_DMY.find(s)
        if (m != null) return valid(if (m.groupValues[3].length == 2) 2000 + m.groupValues[3].toInt() else m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        m = D_DAY_MON.find(s)
        if (m != null && m.groupValues[2] in MONTHS) {
            val y = m.groupValues[3]
            return valid(if (y.isNotEmpty()) y.toInt() else refYear(), MONTHS.indexOf(m.groupValues[2]) + 1, m.groupValues[1].toInt())
        }
        m = D_MON_DAY.find(s)
        if (m != null && m.groupValues[1] in MONTHS) {
            val y = m.groupValues[3]
            return valid(if (y.isNotEmpty()) y.toInt() else refYear(), MONTHS.indexOf(m.groupValues[1]) + 1, m.groupValues[2].toInt())
        }
        return null
    }

    private val WS_RUN = re("""\s+""")
    private val T_RE = re("""^(\d{1,2})(?:[:.](\d{2}))?(am|pm|a|p)?$""")

    /** "7", "7:30", "07:30", "7 am", "7:30 PM", "19.30" -> "HH:mm". */
    fun parseTime(s0: String): String? {
        val s = WS_RUN.replace(JsRegex.trim(s0).lowercase(), "")
        if (s.isEmpty()) return null
        val m = T_RE.find(s) ?: return null
        var h = m.groupValues[1].toInt()
        val hasMin = m.groups[2] != null
        val min = if (hasMin) m.groupValues[2].toInt() else 0
        val ap = m.groups[3]?.value
        if (ap != null) {
            if (h < 1 || h > 12) return null
            if (ap.startsWith("p") && h != 12) h += 12
            if (ap.startsWith("a") && h == 12) h = 0
        } else if (!hasMin && h > 24) return null
        if (h > 23 || min > 59) return null
        return "${h.toString().padStart(2, '0')}:${min.toString().padStart(2, '0')}"
    }

    private val DUR_PLAIN = re("""^\d+(\.\d+)?$""")
    private val DUR_H = re("""(\d+(?:\.\d+)?)\s*(h|hr|hrs|hour|hours)\b""")
    private val DUR_M = re("""(\d+)\s*(m|min|mins|minute|minutes)\b""")

    /** "90", "90 min", "1.5h", "1h 30m", "2 hours" -> minutes. */
    fun parseDuration(s0: String): Int? {
        val s = JsRegex.trim(s0).lowercase()
        if (s.isEmpty()) return null
        if (DUR_PLAIN.containsMatchIn(s)) return JsNumber.roundInt(JsNumber.toNumber(s))
        val h = DUR_H.find(s)
        val mm = DUR_M.find(s)
        if (h == null && mm == null) return null
        return JsNumber.roundInt((if (h != null) JsNumber.toNumber(h.groupValues[1]) * 60 else 0.0) + (if (mm != null) JsNumber.toNumber(mm.groupValues[1]) else 0.0))
    }

    private val NOT_LETTER = re("""[^a-z]""")

    fun parseRepeat(s: String): String? {
        val n = NOT_LETTER.replace(JsRegex.trim(s).lowercase(), "")
        if (n.isEmpty() || n in listOf("none", "no", "once", "never", "onetime", "false", "off")) return RepeatKind.NONE
        if (n in listOf("daily", "everyday", "eachday", "day", "yes", "true", "on")) return RepeatKind.DAILY
        if (n in listOf("weekly", "everyweek", "week", "eachweek")) return RepeatKind.WEEKLY
        if (n in listOf("weekdays", "weekday", "monfri", "mondaytofriday", "workdays")) return RepeatKind.WEEKDAYS
        if (n in listOf("weekends", "weekend", "satsun", "saturdaysunday")) return RepeatKind.WEEKENDS
        return null
    }

    private val DAY_NUM = re("""^(?:day\s*)?(\d{1,4})$""")

    /** Day column: "1", "Day 3", "Mon", "Saturday", "weekend". Returns a date from the start. */
    fun dayToDate(s: String, start: String): String? {
        val n = JsRegex.trim(s).lowercase()
        if (n.isEmpty()) return null
        val num = DAY_NUM.find(n)
        if (num != null) { val k = num.groupValues[1].toInt(); return if (k >= 1) Dates.addDays(start, k - 1) else null }
        val key = if (n == "weekend") "sat" else n.take(3)
        val wd = DAYS.indexOf(key)
        if (wd < 0) return null
        var d = start
        while (ScheduleRules.weekday(d) != wd) d = Dates.addDays(d, 1)
        return d
    }

    // ---------- Resolving rows ----------

    fun defaultOptions(ref: String = Dates.today()): ImportOptions = ImportOptions(
        startDate = ref, defaultTime = "", defaultDuration = ScheduleRules.DEFAULT_DURATION, deadlineMode = "column", deadlineDays = 0, deadlineTime = "23:59",
    )

    private val DL_PLUS = re("""^\+\s*(\d{1,3})\s*d?(?:ays?)?\s*(.*)$""", "i")
    private val DL_DAY = re("""^day\s*(\d{1,4})\s*(.*)$""", "i")
    private val DL_DATE = re("""^(.+?)(?:[ T]+(\d{1,2}(?:[:.]\d{2})?\s*(?:am|pm)?))?$""", "i")

    fun parseDeadline(s: String, taskDate: String, start: String): String? {
        val v = JsRegex.trim(s)
        if (v.isEmpty()) return null
        val t = parseTime(v)
        if (t != null) return "${taskDate}T$t"
        var m = DL_PLUS.find(v)
        if (m != null) {
            val d = Dates.addDays(taskDate, m.groupValues[1].toInt())
            if (m.groupValues[2].isEmpty()) return d
            val tt = parseTime(m.groupValues[2])
            return if (tt != null) "${d}T$tt" else null
        }
        m = DL_DAY.find(v)
        if (m != null) {
            val d = Dates.addDays(start, m.groupValues[1].toInt() - 1)
            if (m.groupValues[2].isEmpty()) return d
            val tt = parseTime(m.groupValues[2])
            return if (tt != null) "${d}T$tt" else null
        }
        m = DL_DATE.find(v)
        if (m != null) {
            val d = parseDate(m.groupValues[1]) ?: return null
            if (m.groups[2] == null) return d
            val tt = parseTime(m.groupValues[2])
            return if (tt != null) "${d}T$tt" else null
        }
        return null
    }

    /** What a row says about its deadline: [days] after the task's day or on a [date], at [time] or, without one, at the end of that day. */
    data class RowDeadline(val days: Int = 0, val date: String? = null, val time: String? = null)

    /** The text of a Deadline cell in its parts; null when empty or unreadable. The same texts as [parseDeadline]. */
    fun readDeadline(s: String, start: String): RowDeadline? {
        val v = JsRegex.trim(s)
        parseTime(v)?.let { return RowDeadline(time = it) }
        val plus = DL_PLUS.find(v)
        val stamp = parseDeadline(v, start, start) ?: return null
        val time = stamp.drop(11).ifEmpty { null }
        return if (plus != null) RowDeadline(days = plus.groupValues[1].toInt(), time = time) else RowDeadline(date = stamp.take(10), time = time)
    }

    fun writeDeadline(d: RowDeadline): String =
        if (d.date == null && d.days == 0 && d.time != null) d.time else listOfNotNull(d.date ?: "+${d.days}", d.time).joinToString(" ")

    /** "3" and "Day 3" are 3; null for anything else. */
    fun dayNumber(s: String): Int? = DAY_NUM.find(JsRegex.trim(s).lowercase())?.groupValues?.get(1)?.toInt()?.takeIf { it >= 1 }

    /** The weekday a Day cell names (0 = Sunday), read like [dayToDate]. */
    fun dayWeekday(s: String): Int? = if (dayNumber(s) != null) null else dayToDate(s, "2026-01-04")?.let { ScheduleRules.weekday(it) }

    private fun unread(text: String, what: String) = "\u201c${JsRegex.trim(text)}\u201d is not $what. Pick one."

    fun resolveRow(r: EditRow, o: ImportOptions): Resolved {
        val errors = LinkedHashMap<Col, String>()
        val title = JsRegex.trim(r.title)
        if (title.isEmpty()) errors[Col.TITLE] = "Title is needed"
        var date: String? = null
        if (JsRegex.trim(r.date).isNotEmpty()) {
            date = parseDate(r.date, o.startDate)
            if (date == null) errors[Col.DATE] = unread(r.date, "a date")
        } else if (JsRegex.trim(r.day).isNotEmpty()) {
            date = dayToDate(r.day, o.startDate)
            if (date == null) errors[Col.DAY] = unread(r.day, "a day")
        } else errors[Col.DAY] = "Pick a day or a date"
        var time: String? = null
        if (JsRegex.trim(r.time).isNotEmpty()) {
            time = parseTime(r.time)
            if (time == null) errors[Col.TIME] = unread(r.time, "a time")
        } else if (o.defaultTime.isNotEmpty()) time = o.defaultTime
        var durationMin: Int? = null
        if (JsRegex.trim(r.duration).isNotEmpty()) {
            val d = parseDuration(r.duration)
            if (d == null || d <= 0 || d > 24 * 60) errors[Col.DURATION] = unread(r.duration, "a length")
            else durationMin = d
        } else if (time != null) durationMin = o.defaultDuration
        val repeat = parseRepeat(r.repeat)
        if (repeat == null) errors[Col.REPEAT] = unread(r.repeat, "a repeat")
        var deadline: String? = null
        if (o.deadlineMode != "off" && date != null) {
            if (JsRegex.trim(r.deadline).isNotEmpty()) {
                deadline = parseDeadline(r.deadline, date, o.startDate)
                if (deadline == null) errors[Col.DEADLINE] = unread(r.deadline, "a deadline")
                else if (deadline.take(10) < date) errors[Col.DEADLINE] = "Deadline is before the task day"
            } else if (o.deadlineMode == "default") {
                deadline = Dates.addDays(date, o.deadlineDays) + (if (o.deadlineTime.isNotEmpty()) "T" + o.deadlineTime else "")
            }
        }
        return Resolved(
            id = r.id, ok = errors.isEmpty(), errors = errors, title = title, date = date, time = time, durationMin = durationMin, deadline = deadline,
            repeat = repeat ?: RepeatKind.NONE, category = JsRegex.trim(r.category), notes = JsRegex.trim(r.notes).ifEmpty { null },
        )
    }

    // ---------- Bulk edits ----------

    private val ONLY_DIGITS = re("""^\d+$""")
    private val STAMP = re("""^(\d{4}-\d{2}-\d{2})(.*)$""")

    fun shiftRows(rows: List<EditRow>, ids: Set<String>, days: Int, hours: Double, o: ImportOptions): List<EditRow> = rows.map { r ->
        if (r.id !in ids) return@map r
        var x = r
        if (days != 0) {
            if (JsRegex.trim(x.date).isNotEmpty()) {
                val d = parseDate(x.date, o.startDate)
                if (d != null) x = x.copy(date = Dates.addDays(d, days))
            } else if (ONLY_DIGITS.containsMatchIn(JsRegex.trim(x.day))) {
                x = x.copy(day = JsNumber.toString(Math.max(1.0, JsNumber.toNumber(x.day) + days)))
            } else {
                val d = if (JsRegex.trim(x.day).isNotEmpty()) dayToDate(x.day, o.startDate) else null
                if (d != null) x = x.copy(date = Dates.addDays(d, days), day = "")
            }
            if (JsRegex.trim(x.deadline).isNotEmpty()) {
                val m = STAMP.find(JsRegex.trim(x.deadline))
                if (m != null) x = x.copy(deadline = Dates.addDays(m.groupValues[1], days) + m.groupValues[2])
            }
        }
        if (hours != 0.0 && !hours.isNaN()) {
            val t = parseTime(x.time) ?: o.defaultTime.ifEmpty { null }
            if (t != null) {
                val p = t.split(':').map { JsNumber.toNumber(it) }
                val n = Math.max(0.0, Math.min((23 * 60 + 59).toDouble(), p[0] * 60 + p[1] + JsCompat.round(hours * 60)))
                val ni = n.toInt()
                x = x.copy(time = "${(ni / 60).toString().padStart(2, '0')}:${(ni % 60).toString().padStart(2, '0')}")
            }
        }
        x
    }

    /** JS non-unicode `i` flag: compare characters by their upper-case form (only when it stays one character and does not fold non-ASCII to ASCII). */
    private fun canon(ch: Char): Char {
        val u = ch.uppercase()
        if (u.length != 1) return ch
        val cu = u[0]
        if (ch.code >= 128 && cu.code < 128) return ch
        return cu
    }

    /** String.prototype.replace replacement patterns for a regex without groups: $$, $&, $`, $'. */
    private fun expand(repl: String, matched: String, before: String, after: String): String {
        if ('$' !in repl) return repl
        val sb = StringBuilder()
        var i = 0
        while (i < repl.length) {
            val c = repl[i]
            if (c == '$' && i + 1 < repl.length) {
                when (repl[i + 1]) {
                    '$' -> { sb.append('$'); i += 2; continue }
                    '&' -> { sb.append(matched); i += 2; continue }
                    '`' -> { sb.append(before); i += 2; continue }
                    '\'' -> { sb.append(after); i += 2; continue }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    /** Case-insensitive literal find/replace of [find] in one cell: (new text, number of matches). */
    private fun replaceAllCI(text: String, find: String, repl: String): Pair<String, Int> {
        val nf = find.map { canon(it) }
        var count = 0
        val out = StringBuilder()
        var i = 0
        var last = 0
        while (i + find.length <= text.length) {
            var ok = true
            for (k in find.indices) if (canon(text[i + k]) != nf[k]) { ok = false; break }
            if (ok) {
                count++
                out.append(text, last, i)
                out.append(expand(repl, text.substring(i, i + find.length), text.substring(0, i), text.substring(i + find.length)))
                i += find.length
                last = i
            } else i++
        }
        if (count == 0) return text to 0
        out.append(text, last, text.length)
        return out.toString() to count
    }

    /** [col] null means all columns (web 'all'). */
    fun findReplace(rows: List<EditRow>, col: Col?, find: String, repl: String, ids: Set<String>? = null): FindReplaceResult {
        if (find.isEmpty()) return FindReplaceResult(rows, 0)
        var count = 0
        val cols = if (col == null) COLS.map { it.key } else listOf(col)
        val out = rows.map { r ->
            if (ids != null && ids.isNotEmpty() && r.id !in ids) return@map r
            var x = r
            for (c in cols) {
                val (t, n) = replaceAllCI(x[c], find, repl)
                if (n > 0) { count += n; x = x.with(c, t) }
            }
            x
        }
        return FindReplaceResult(out, count)
    }

    // ---------- Building the plan ----------

    private val PALETTE = listOf("#5b5bf0", "#16a34a", "#e5484d", "#c27a00", "#0ea5e9", "#d946ef", "#14b8a6", "#f97316")

    fun matchCategory(name: String, cats: List<Category>): Category? {
        val n = JsRegex.trim(name).lowercase()
        if (n.isEmpty()) return null
        return cats.firstOrNull { it.id == n || it.name.lowercase() == n } ?: cats.firstOrNull { it.name.lowercase().startsWith(n) }
    }

    fun planCycleDays(dates: List<String>): Int {
        if (dates.isEmpty()) return 7
        val s = dates.sorted()
        val span = Dates.diffDays(s[0], s.last()) + 1
        return Math.max(7, Math.ceil(span / 7.0).toInt() * 7)
    }

    fun buildPlan(name: String, rows: List<Resolved>, o: ImportOptions, cats: List<Category>, opts: PlanSwitches, ref: String = Dates.today()): BuiltPlan {
        val good = rows.filter { it.ok && !it.date.isNullOrEmpty() }
        val plan = Plan(
            id = Engine.uid(), name = JsRegex.trim(name).ifEmpty { "My plan" }, startDate = o.startDate, loop = opts.loop, repeatsOn = opts.repeatsOn,
            cycleDays = opts.cycleDays ?: planCycleDays(good.map { it.date!! }), paused = false, createdAt = ref,
        )
        val newCats = ArrayList<Category>()
        val all = ArrayList(cats)
        fun catId(n: String): String? {
            if (n.isEmpty()) return null
            val hit = matchCategory(n, all)
            if (hit != null) return hit.id
            val c = Category(id = Engine.uid(), name = n, color = PALETTE[(all.size + newCats.size) % PALETTE.size])
            newCats.add(c)
            all.add(c)
            return c.id
        }
        val tasks = good.mapIndexed { i, r ->
            val t = Task(
                id = Engine.uid(), title = r.title, notes = r.notes, categoryId = catId(r.category), priority = "medium", status = "active",
                dueDate = r.date, dueTime = r.time, durationMin = r.durationMin, deadline = r.deadline, reminders = listOf(0), history = emptyList(), createdAt = ref,
                planId = plan.id, planRepeat = r.repeat, planOrder = i,
            )
            t.copy(recurrence = ScheduleRules.planRecurrence(plan, t))
        }
        return BuiltPlan(plan, tasks, newCats)
    }

    fun exportPlanCSV(plan: Plan, tasks: List<Task>, cats: List<Category>): String {
        val rows = tasks.filter { it.planId == plan.id }.sortedBy { it.planOrder ?: 0 }
        fun name(id: String?) = cats.firstOrNull { it.id == id }?.name ?: ""
        return toCSV(
            listOf(listOf("title", "date", "time", "duration_min", "deadline", "repeat", "category", "notes", "status")) +
                rows.map { t ->
                    listOf(t.title, t.dueDate ?: "", t.dueTime ?: "", if ((t.durationMin ?: 0) != 0) t.durationMin.toString() else "", (t.deadline ?: "").replaceFirst("T", " "),
                        t.planRepeat ?: "none", name(t.categoryId), t.notes ?: "", t.status)
                },
        )
    }

    /** Only the names of the columns, to fill in. */
    val EMPTY_CSV: String get() = TEMPLATE_CSV.lineSequence().first() + "\n"

    val TEMPLATE_CSV: String = toCSV(listOf(
        listOf("title", "day", "time", "duration_min", "deadline", "repeat", "category", "notes"),
        listOf("Arrays: two pointers and sliding window", "1", "07:00", "90", "23:00", "none", "DSA", "Solve 5 easy + 2 medium"),
        listOf("Strings: hashing and anagrams", "2", "07:00", "90", "23:00", "none", "DSA", ""),
        listOf("Dynamic programming basics", "3", "07:00", "120", "+1 12:00", "none", "DSA", "Fibonacci, climbing stairs, knapsack"),
        listOf("Revise and revisit the week", "Sat", "10:00", "120", "", "weekly", "Revision", "Redo the problems you got wrong"),
        listOf("Mock interview", "Sun", "18:00", "60", "", "weekly", "Interview", ""),
    ))

    val AI_PROMPT: String = """Make me a study / work schedule as a CSV file I can import into my planner app.

Goal: <describe your goal, e.g. "placement prep for DSA in 4 weeks, 2 hours a day before college">

Use exactly these columns, in this order, with this header row:
title,day,time,duration_min,deadline,repeat,category,notes

Rules for each column:
- title: what to do (required), short and clear.
- day: 1 for the first day, 2 for the next day, and so on. You may use a weekday name (Mon, Sat) instead.
- time: start time in 24-hour HH:MM, e.g. 07:00. Leave empty if any time is fine.
- duration_min: how many minutes it takes, e.g. 90.
- deadline: optional. HH:MM means the same day (e.g. 23:00), "+1 12:00" means the next day at 12:00. Leave empty for no deadline.
- repeat: one of none, daily, weekly, weekdays, weekends.
- category: a short group name, e.g. DSA, Revision, Aptitude.
- notes: resources, links or sub-topics. Wrap the value in double quotes if it contains a comma.

Do not put two items at overlapping times on the same day, and leave short breaks between long sessions.
Reply with only the CSV inside one code block, no other text."""

    // ---------- Plan actions ----------

    /** Re-apply the plan's loop / repeat switches to its tasks. Finished items come back when a repeat applies. */
    fun applyPlanSwitches(plan: Plan, tasks: List<Task>, ref: String = Dates.today()): List<Task> = tasks.map { t ->
        if (t.planId != plan.id || t.status == "archived") return@map t
        val recurrence = ScheduleRules.planRecurrence(plan, t)
        var x = t.copy(recurrence = recurrence)
        if (recurrence != null && x.status == "done" && !x.dueDate.isNullOrEmpty()) {
            val old = x.dueDate!!
            var d = old
            var guard = 0
            while (d < ref && guard++ < 1000) d = ScheduleRules.stepRecurrence(d, recurrence, t.skips)
            if (d == old) d = ScheduleRules.stepRecurrence(d, recurrence, t.skips)
            x = x.copy(
                deadline = if (!x.deadline.isNullOrEmpty()) Engine.shiftStamp(x.deadline!!, Dates.diffDays(old, d)) else null,
                dueDate = d, status = "active",
            )
        }
        x
    }

    fun shiftPlan(planId: String, tasks: List<Task>, days: Int): List<Task> = tasks.map { t ->
        if (t.planId == planId && t.status == "active" && !t.dueDate.isNullOrEmpty())
            t.copy(dueDate = Dates.addDays(t.dueDate, days), deadline = if (!t.deadline.isNullOrEmpty()) Engine.shiftStamp(t.deadline, days) else null,
                skips = t.skips?.mapKeys { Dates.addDays(it.key, days) })
        else t
    }

    fun planProgress(planId: String, tasks: List<Task>, ref: String = Dates.today()): PlanProgress {
        val mine = tasks.filter { it.planId == planId && it.status != "archived" }
        val done = mine.count { it.status == "done" || it.history.any { h -> h.skipped != true } }
        val overdue = mine.count { it.status == "active" && Engine.taskStatus(it, ref) == "overdue" }
        return PlanProgress(done, mine.size, overdue)
    }
}
