package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.Category
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TimeUnit
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Calendar model: turns tasks, subscriptions, income, maintenance and warranties and timed habits into dated events,
 * lays timed events out side by side, and parses quick-add text. Ported from src/lib/calendar.ts
 * (named CalendarRules so it does not clash with java.util.Calendar and the calendar UI package).
 */
object CalendarRules {
    /** view: 'day' | '3day' | 'week' | 'month' | 'year' | 'agenda' */
    object CalView { const val DAY = "day"; const val THREE_DAY = "3day"; const val WEEK = "week"; const val MONTH = "month"; const val YEAR = "year"; const val AGENDA = "agenda" }

    /** kind: an ItemKind string or 'habit'. status: 'overdue' | 'due' | 'soon' | 'ok' | 'none'. Minutes are from midnight; start null = all day. */
    data class CalEvent(
        val key: String,
        val kind: String,
        val refId: String,
        val title: String,
        val date: String,
        val start: Int? = null,
        val end: Int? = null,
        val color: String,
        val categoryId: String? = null,
        val status: String,
        val recurring: Boolean,
        val done: Boolean = false,
        val detail: String? = null,
        val priority: String? = null,
    )

    val KIND_COLOR: Map<String, String> = mapOf(
        "task" to "#6fd6ff", "habit" to "#8c9bff", "maintenance" to "#ffc15e", "subscription" to "#b69cff", "income" to "#6be3b0",
        "warranty" to "#9aa8b4", "budget" to "#ff6b6b", "renewal" to "#9aa8b4", "goal" to "#8c9bff", "account" to "#6be3b0", "backup" to "#9aa8b4", "day" to "#8fbcff", "social-link" to "#ff9ecb",
    )

    fun isTimed(e: CalEvent): Boolean = e.start != null

    private fun pad(n: Int): String = n.toString().padStart(2, '0')

    /** Monday of the week containing d. */
    fun weekStart(d: String): String = Dates.addDays(d, -((Dates.weekday(d) + 6) % 7))

    fun monthStart(d: String): String = d.take(8) + "01"

    /** ISO week number. */
    fun isoWeek(d: String): Int {
        val day = (Dates.weekday(d) + 6) % 7
        val thu = Dates.toLocal(d).minusDays(day.toLong()).plusDays(3)
        val firstThu = LocalDate.of(thu.year, 1, 4)
        val days = ChronoUnit.DAYS.between(firstThu, thu).toDouble()
        return 1 + JsCompat.round((days - 3 + ((firstThu.dayOfWeek.value % 7 + 6) % 7)) / 7).toInt()
    }

    data class ViewRange(val from: String, val to: String, val days: List<String>)

    /** The dates a view shows around the cursor date. */
    fun viewRange(view: String, cursor: String): ViewRange {
        fun span(from: String, n: Int): ViewRange {
            val days = List(n) { Dates.addDays(from, it) }
            return ViewRange(from, days.last(), days)
        }
        return when (view) {
            CalView.DAY -> span(cursor, 1)
            CalView.THREE_DAY -> span(cursor, 3)
            CalView.WEEK -> span(weekStart(cursor), 7)
            CalView.MONTH -> span(weekStart(monthStart(cursor)), 42)
            CalView.YEAR -> { val y = cursor.take(4); ViewRange("$y-01-01", "$y-12-31", emptyList()) }
            else -> span(cursor, 30)
        }
    }

    fun stepView(view: String, cursor: String, dir: Int): String = when (view) {
        CalView.DAY -> Dates.addDays(cursor, dir)
        CalView.THREE_DAY -> Dates.addDays(cursor, 3 * dir)
        CalView.WEEK -> Dates.addDays(cursor, 7 * dir)
        CalView.MONTH -> { val (y, m, _) = Dates.parse(cursor); val t = LocalDate.of(y, m, 1).plusMonths(dir.toLong()); Dates.fmt(t.year, t.monthValue, 1) }
        CalView.YEAR -> "${(cursor.take(4).toDoubleOrNull()?.toInt() ?: 0) + dir}-01-01"
        else -> Dates.addDays(cursor, 30 * dir)
    }

    private fun project(start: String?, every: Int?, unit: String?, from: String, to: String, anchorDay: Int? = null): List<String> {
        if (start.isNullOrEmpty()) return emptyList()
        if (every == null || every == 0 || unit.isNullOrEmpty()) return if (start >= from && start <= to) listOf(start) else emptyList()
        val out = ArrayList<String>()
        var d: String = start
        var g = 0
        while (d <= to && g < 500) {
            if (d >= from) out.add(d)
            d = Dates.addInterval(d, every, unit, anchorDay)
            g++
        }
        return out
    }

    /** Every event between from and to (inclusive). */
    fun buildEvents(st: State, from: String, to: String, ref: String = Dates.today(), showDone: Boolean = false, habits: Boolean = true): List<CalEvent> {
        val out = ArrayList<CalEvent>()
        val cat = HashMap<String, String>().also { m -> st.categories.forEach { m[it.id] = it.color } }
        fun catColor(id: String?, fallback: String): String = (if (!id.isNullOrEmpty()) cat[id] else null)?.takeIf { it.isNotEmpty() } ?: fallback
        val paused = ScheduleRules.pausedPlanIds(st)
        val dflt = st.settings.defaultDurationMin ?: ScheduleRules.DEFAULT_DURATION
        for (t in st.tasks) {
            if (!t.planId.isNullOrEmpty() && t.planId in paused) continue
            val color = catColor(t.categoryId, KIND_COLOR.getValue("task"))
            if (showDone) {
                for (h in t.history) {
                    if (h.skipped == true || h.dueDate < from || h.dueDate > to) continue
                    out.add(taskEvent(t, h.dueDate, color, dflt, "ok", "done:${h.id}", true))
                }
            }
            if (t.status != TaskStatus.ACTIVE || t.someday == true) continue // Someday ideas have no date to show
            val dates = ScheduleRules.occurrences(t, from, to)
            val first = Engine.taskStatus(t, ref)
            for (d in dates) {
                val s = if (d == t.dueDate) first else if (d == ref) "due" else if (d < ref) "overdue" else "ok"
                out.add(taskEvent(t, d, color, dflt, s, d))
            }
        }
        for (s in st.subscriptions) {
            if (s.status == "cancelled" || s.status == "paused") continue
            if (s.isExpense && s.cycleUnit == "day" && s.cycleEvery < 7) continue // milk every morning would fill every day
            val color = catColor(s.categoryId, KIND_COLOR.getValue("subscription"))
            val first = Engine.subDue(s)
            val dates = if (s.status == "trial") (if (first != null && first >= from && first <= to) listOf(first) else emptyList())
            else project(s.nextRenewal, s.cycleEvery, s.cycleUnit, from, to, s.anchorDay)
            for (d in dates) if (Engine.runsOn(s, d)) out.add(CalEvent(
                key = "subscription:${s.id}:$d", kind = "subscription", refId = s.id, title = if (s.status == "trial") "${s.name} trial ends" else if (s.isExpense) "${s.name} due" else "${s.name} renews",
                date = d, color = color, categoryId = s.categoryId, status = if (d < ref) "overdue" else if (d == ref) "due" else "ok",
                recurring = s.status != "trial", detail = if (s.isExpense) "Repeating expense" else "Subscription"))
        }
        for (i in st.incomes) {
            if (!i.active) continue
            for (d in project(i.nextDate, i.every, i.unit, from, to, i.anchorDay)) out.add(CalEvent(
                key = "income:${i.id}:$d", kind = "income", refId = i.id, title = "${i.name} expected", date = d, color = KIND_COLOR.getValue("income"),
                status = if (d < ref) "overdue" else if (d == ref) "due" else "ok", recurring = i.every != null && i.every != 0, detail = "Income"))
        }
        val assetById = HashMap<String, com.lifora.app.model.Asset>().also { m -> st.assets.forEach { m[it.id] = it } }
        for (s in st.schedules) {
            val a = assetById[s.assetId]
            val m = Engine.maintInfo(s, a, ref)
            val eff = m.effectiveDate
            if (eff.isNullOrEmpty() || eff < from || eff > to) continue
            out.add(CalEvent(
                key = "maintenance:${s.id}", kind = "maintenance", refId = s.id, title = s.title, date = eff,
                color = catColor(a?.categoryId, KIND_COLOR.getValue("maintenance")), status = m.status, recurring = true, detail = a?.name ?: "Service"))
        }
        for (a in st.assets) {
            val w = a.warrantyUntil
            if (w.isNullOrEmpty() || w < from || w > to || st.settings.dismissedWarranty.contains(a.id)) continue
            out.add(CalEvent(
                key = "warranty:${a.id}", kind = "warranty", refId = a.id, title = "${a.name} warranty ends", date = w, color = KIND_COLOR.getValue("warranty"),
                status = if (w < ref) "overdue" else "ok", recurring = false, detail = "Warranty"))
        }
        for (r in st.renewals) {
            if (r.notRenewing == true || r.id.startsWith("warranty-") || r.expires < from || r.expires > to) continue
            out.add(CalEvent(
                key = "renewal:${r.id}", kind = "renewal", refId = r.id, title = "${r.title} expires", date = r.expires, color = KIND_COLOR.getValue("renewal"),
                status = if (r.expires < ref) "overdue" else if (r.expires == ref) "due" else "ok", recurring = false, detail = "Renewal"))
        }
        // habits with a set time: today and ahead, plus past days that were done (with "show completed")
        if (habits) {
            for (h in st.habits) {
                if (h.time.isNullOrEmpty()) continue
                val start = ScheduleRules.toMin(h.time)
                val end = minOf(24 * 60, start + maxOf(15, h.durationMin ?: ScheduleRules.HABIT_DURATION))
                for (d in ScheduleRules.habitDates(h, from, to)) {
                    val done = Habits.doneOn(h, d)
                    if (if (done) !showDone else d < ref) continue
                    out.add(CalEvent(
                        key = "habit:${h.id}:$d", kind = "habit", refId = h.id, title = h.name, date = d, start = start, end = end, color = h.color,
                        status = if (done || d > ref) "ok" else "due", recurring = true, done = done, detail = "Habit"))
                }
            }
        }
        return out.sortedWith { x, y ->
            val c1 = x.date.compareTo(y.date)
            if (c1 != 0) return@sortedWith c1
            val c2 = (x.start ?: -1) - (y.start ?: -1)
            if (c2 != 0) return@sortedWith c2
            JsCompat.localeCompare(x.title, y.title)
        }
    }

    private fun taskEvent(t: Task, d: String, color: String, dflt: Int, status: String, key: String, done: Boolean = false): CalEvent {
        val start = if (!t.dueTime.isNullOrEmpty()) ScheduleRules.toMin(t.dueTime) else null
        return CalEvent(
            key = "task:${t.id}:$key", kind = "task", refId = t.id, title = t.title, date = d, start = start,
            end = if (start == null) null else minOf(24 * 60, start + maxOf(15, t.durationMin ?: dflt)),
            color = color, categoryId = t.categoryId, status = status, recurring = t.recurrence != null, done = done, priority = t.priority)
    }

    data class Placed(val ev: CalEvent, val col: Int, val cols: Int)

    private class Slot(val ev: CalEvent, val col: Int, var cols: Int = 1)

    /** Side-by-side layout for overlapping timed events of one day. */
    fun layoutDay(evs: List<CalEvent>): List<Placed> {
        val timed = evs.filter { isTimed(it) }.sortedWith { a, b -> if (a.start != b.start) a.start!! - b.start!! else b.end!! - a.end!! }
        val out = ArrayList<Placed>()
        var cluster = ArrayList<Slot>()
        var colEnds = ArrayList<Int>()
        var clusterEnd = -1
        fun flush() {
            val n = colEnds.size
            for (p in cluster) p.cols = n
            cluster.forEach { out.add(Placed(it.ev, it.col, it.cols)) }
            cluster = ArrayList(); colEnds = ArrayList()
        }
        for (ev in timed) {
            if (ev.start!! >= clusterEnd && cluster.isNotEmpty()) flush()
            var col = colEnds.indexOfFirst { it <= ev.start }
            if (col < 0) { col = colEnds.size; colEnds.add(ev.end!!) } else colEnds[col] = ev.end!!
            cluster.add(Slot(ev, col))
            clusterEnd = maxOf(clusterEnd, ev.end)
        }
        if (cluster.isNotEmpty()) flush()
        return out
    }

    /** Hours to show in a time grid: a comfortable day, widened to fit any event in view. */
    fun hourRange(evs: List<CalEvent>, full: Boolean): Pair<Int, Int> {
        if (full) return 0 to 24
        var lo = 6
        var hi = 23
        for (e in evs) if (isTimed(e)) { lo = minOf(lo, Math.floorDiv(e.start!!, 60)); hi = maxOf(hi, Math.floorDiv(e.end!! + 59, 60)) }
        return maxOf(0, lo) to minOf(24, hi)
    }

    /* ---------- Quick add: "Gym tomorrow 7pm 1h every week #Health" ---------- */

    data class QuickAdd(
        val title: String = "",
        val date: String? = null,
        val time: String? = null,
        val durationMin: Int? = null,
        val recurrence: Recurrence? = null,
        val category: String? = null,
        val priority: String? = null,
    )

    private val WD = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private fun dow(d: String): Int = Dates.weekday(d)
    private fun wdIndex(w: String): Int = WD.indexOfFirst { w.startsWith(it) }
    private fun monIndex(w: String): Int = MONTHS.indexOfFirst { w.startsWith(it) }

    /** Weekday names and short forms (not words that merely start like one, such as "friend"). */
    const val DAY_WORD = "sun(?:day)?|mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:r|rs|rsday)?|fri(?:day)?|sat(?:urday)?"

    private fun to24(h0: Int, min: Int, ap: String?): String? {
        var h = h0
        if (!ap.isNullOrEmpty()) {
            val p = ap.lowercase().startsWith("p")
            if (h == 12) h = if (p) 12 else 0 else if (p) h += 12
        }
        return if (h < 24 && min < 60) "${pad(h)}:${pad(min)}" else null
    }

    private fun num(s: String?): Int = s?.toDoubleOrNull()?.toInt() ?: 0
    /** Case-insensitive pattern with JS semantics (JS whitespace, ASCII case folding, `$` = end of input). */
    private fun rx(p: String) = JsRegex.re(p, "i")

    private val RE_CATEGORY = JsRegex.re("""\s#([\p{L}\d&-]+)""", "u")
    private val RE_PRIORITY = rx("""\s!(urgent|high|low)?(?=\s)""")
    private val RE_REPEAT = rx("""\s(?:every\s+(?:(\d+)\s+)?(day|week|month|year)s?|(daily|weekly|monthly|yearly))(?=\s)""")
    private val RE_WEEKDAYS = rx("""\s(?:every\s+)?weekdays(?=\s)""")
    private val RE_EVERY_DAY = rx("""\severy\s+($DAY_WORD)(?=\s)""")
    private val RE_RANGE = rx("""\s(?:at\s+|from\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s*(?:-|–|to)\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?=\s)""")
    private val RE_NOON = rx("""\s(noon|midnight)(?=\s)""")
    private val RE_HM = rx("""\s(?:at\s+)?(\d{1,2}):(\d{2})\s*(am|pm)?(?=\s)""")
    private val RE_H_AMPM = rx("""\s(?:at\s+)?(\d{1,2})\s*(am|pm)(?=\s)""")
    private val RE_AT_H = rx("""\sat\s+(\d{1,2})(?=\s)""")
    private val RE_HOURS = rx("""\s(?:for\s+)?(\d+(?:\.\d+)?)\s*(h|hr|hrs|hour|hours)(?:\s*(\d+)\s*(?:m|min|mins))?(?=\s)""")
    private val RE_MINS = rx("""\s(?:for\s+)?(\d+)\s*(m|min|mins|minutes)(?=\s)""")
    private val RE_TODAY = rx("""\s(today|tonight)(?=\s)""")
    private val RE_TOMORROW = rx("""\s(tomorrow|tmrw|tmr)(?=\s)""")
    private val RE_IN_N = rx("""\sin\s+(\d+)\s+(day|week)s?(?=\s)""")
    private val RE_ISO = JsRegex.re("""\s(\d{4})-(\d{2})-(\d{2})(?=\s)""")
    private val RE_DMY = JsRegex.re("""\s(\d{1,2})[/.](\d{1,2})(?:[/.](\d{2,4}))?(?=\s)""")
    private val RE_MONTH_NAME = rx("""\s(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*(?=\s)|\s(?:on\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+(\d{1,2})(?:st|nd|rd|th)?(?=\s)""")
    private val RE_WEEKDAY = rx("""\s(?:on\s+)?(next\s+)?($DAY_WORD)(?=\s)""")
    private val RE_TRAIL = rx("""\s(on|at)\s*${'$'}""")
    private val RE_SPACES = JsRegex.re("""\s+""")

    fun parseQuickAdd(text: String, ref: String = Dates.today(), categories: List<Category> = emptyList()): QuickAdd {
        var s = " ${JsRegex.trim(text)} "
        var date: String? = null
        var time: String? = null
        var durationMin: Int? = null
        var recurrence: Recurrence? = null
        var category: String? = null
        var priority: String? = null
        // JS: s.match(re) then s.replace(m[0], ' ') unless the callback returned false
        fun take(re: Regex, fn: (MatchResult) -> Boolean) {
            val m = re.find(s) ?: return
            if (fn(m)) {
                val lit = m.value
                val i = s.indexOf(lit)
                s = s.substring(0, i) + " " + s.substring(i + lit.length)
            }
        }
        fun g(m: MatchResult, i: Int): String? = m.groups[i]?.value

        // category: #word (matched to an existing category by name)
        take(RE_CATEGORY) { m ->
            val k = g(m, 1)!!.lowercase()
            val c = categories.find { it.name.lowercase() == k || it.name.lowercase().startsWith(k) || it.id == k }
            if (c != null) category = c.id
            true
        }
        take(RE_PRIORITY) { m -> priority = g(m, 1)?.lowercase() ?: "high"; true }
        // recurrence
        take(RE_REPEAT) { m ->
            val word = g(m, 2) ?: mapOf("daily" to "day", "weekly" to "week", "monthly" to "month", "yearly" to "year")[g(m, 3)!!.lowercase()]!!
            recurrence = Recurrence(every = if (g(m, 1) != null) num(g(m, 1)) else 1, unit = word.lowercase(), anchor = Anchor.SCHEDULE)
            true
        }
        take(RE_WEEKDAYS) { recurrence = Recurrence(every = 1, unit = TimeUnit.DAY, anchor = Anchor.SCHEDULE, weekdays = listOf(1, 2, 3, 4, 5)); true }
        take(RE_EVERY_DAY) { m ->
            recurrence = Recurrence(every = 1, unit = TimeUnit.WEEK, anchor = Anchor.SCHEDULE)
            val w = wdIndex(g(m, 1)!!.lowercase())
            date = Dates.addDays(ref, (w - dow(ref) + 7) % 7)
            true
        }
        // time range: 7-9pm, 10:00-11:30, 7pm-8:30pm
        take(RE_RANGE) { m ->
            val ap2 = g(m, 6)
            val ap1 = g(m, 3) ?: ap2
            val a = to24(num(g(m, 1)), num(g(m, 2) ?: "0"), ap1)
            val b = to24(num(g(m, 4)), num(g(m, 5) ?: "0"), ap2)
            if (a == null || b == null || (g(m, 2).isNullOrEmpty() && g(m, 3).isNullOrEmpty() && g(m, 6).isNullOrEmpty() && g(m, 5).isNullOrEmpty())) return@take false
            time = a
            val diff = Math.floorMod((ScheduleRules.toMin(b) - ScheduleRules.toMin(a)) + 1440, 1440)
            durationMin = if (diff != 0) diff else 60
            true
        }
        // single time: 7pm, 7:30 am, 19:00, at 7, noon
        if (time == null) {
            take(RE_NOON) { m -> time = if (g(m, 1)!!.lowercase() == "noon") "12:00" else "00:00"; true }
            take(RE_HM) { m -> val t = to24(num(g(m, 1)), num(g(m, 2)), g(m, 3)); if (t == null) false else { time = t; true } }
            take(RE_H_AMPM) { m -> val t = to24(num(g(m, 1)), 0, g(m, 2)); if (t == null) false else { time = t; true } }
            take(RE_AT_H) { m -> val h = num(g(m, 1)); val t = to24(if (h < 7) h + 12 else h, 0, null); if (t == null) false else { time = t; true } }
        }
        // duration: for 1h, 90m, 1.5 hours, 30 min
        take(RE_HOURS) { m -> durationMin = JsCompat.round(g(m, 1)!!.toDouble() * 60 + num(g(m, 3) ?: "0")).toInt(); true }
        take(RE_MINS) { m -> durationMin = num(g(m, 1)); true }
        // dates
        take(RE_TODAY) { m -> date = ref; if (g(m, 1)!!.lowercase() == "tonight" && time == null) time = "20:00"; true }
        take(RE_TOMORROW) { date = Dates.addDays(ref, 1); true }
        take(RE_IN_N) { m -> date = Dates.addDays(ref, num(g(m, 1)) * (if (g(m, 2)!!.lowercase() == "week") 7 else 1)); true }
        take(RE_ISO) { m -> date = "${g(m, 1)}-${g(m, 2)}-${g(m, 3)}"; true }
        take(RE_DMY) { m ->
            val d = num(g(m, 1))
            val mo = num(g(m, 2))
            if (mo < 1 || mo > 12 || d < 1 || d > 31) return@take false
            val ys = g(m, 3)
            var y = if (ys != null) num(if (ys.length == 2) "20$ys" else ys) else num(ref.take(4))
            var out = Dates.fmt(y, mo, d)
            if (ys == null && out < ref) { y += 1; out = Dates.fmt(y, mo, d) }
            date = out
            true
        }
        take(RE_MONTH_NAME) { m ->
            val d = num(g(m, 1) ?: g(m, 4))
            val mo = monIndex((g(m, 2) ?: g(m, 3))!!.lowercase()) + 1
            var y = num(ref.take(4))
            var out = Dates.fmt(y, mo, d)
            if (out < ref) { y += 1; out = Dates.fmt(y, mo, d) }
            date = out
            true
        }
        take(RE_WEEKDAY) { m ->
            val w = wdIndex(g(m, 2)!!.lowercase())
            val n = (w - dow(ref) + 7) % 7
            date = Dates.addDays(ref, if (!g(m, 1).isNullOrEmpty() && n == 0) 7 else n)
            true
        }
        if (time != null && date == null) date = ref
        if (recurrence != null && date == null) date = ref
        var title = JsRegex.trim(RE_TRAIL.replaceFirst(RE_SPACES.replace(s, " "), ""))
        title = title.take(1).uppercase() + title.drop(1)
        return QuickAdd(title, date, time, durationMin, recurrence, category, priority)
    }

    /** Move a task so the occurrence on `fromDate` lands on `toDate` (shifts the whole series), optionally at a new time. */
    fun moveTask(t: Task, fromDate: String, toDate: String, startMin: Int? = null): Task {
        val delta = Dates.diffDays(fromDate, toDate)
        var out = t.copy(dueDate = if (!t.dueDate.isNullOrEmpty()) Dates.addDays(t.dueDate, delta) else toDate)
        if (startMin != null) out = out.copy(dueTime = "${pad(Math.floorDiv(startMin, 60))}:${pad(Math.floorMod(startMin, 60))}")
        val r = out.recurrence
        if (r != null && r.anchorDay != null && r.anchorDay != 0) out = out.copy(recurrence = r.copy(anchorDay = num(out.dueDate!!.drop(8))))
        return out
    }

    fun fmtMin(n: Int): String = "${pad(Math.floorDiv(n, 60) % 24)}:${pad(n % 60)}"

    fun labelHour(h: Int): String = when {
        h == 0 || h == 24 -> "12 AM"
        h == 12 -> "Noon"
        h < 12 -> "$h AM"
        else -> "${h - 12} PM"
    }

    fun labelTime(n: Int): String {
        val h = Math.floorDiv(n, 60) % 24
        val m = n % 60
        val ap = if (h < 12) "AM" else "PM"
        val hh = if (h % 12 == 0) 12 else h % 12
        return if (m != 0) "$hh:${pad(m)} $ap" else "$hh $ap"
    }
}
