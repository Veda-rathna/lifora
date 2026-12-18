package com.lifora.app.domain

import com.lifora.app.domain.JsRegex.re
import com.lifora.app.model.Recurrence
import com.lifora.app.model.State

/** Result of [Quick.parseEntry] (web `Parsed`). [kind] is the web `kind` string. */
sealed class Parsed {
    abstract val kind: String
    abstract val confidence: String
    abstract val alternatives: List<String>?

    data class Bill(
        val title: String, val amount: Double, val dueDate: String, val recurrence: Recurrence? = null, val categoryId: String? = null,
        val times: Int? = null, val goalId: String? = null,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "bill" }

    data class Habit(
        val name: String, val time: String? = null, val days: List<Int>? = null, val durationMin: Int? = null, val target: Int = 1,
        val goalId: String? = null, val areaId: String? = null,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "habit" }

    data class Expense(
        val amount: Double, val date: String, val categoryId: String? = null, val note: String,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "expense" }

    data class Income(
        val amount: Double, val date: String, val name: String,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "income" }

    /** money that came in but is not income: "Dad sent me 5000" */
    data class Received(
        val amount: Double, val date: String, val type: String, val from: String? = null, val note: String,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "received" }

    data class TaskItem(
        val title: String, val dueDate: String? = null, val dueTime: String? = null, val recurrence: Recurrence? = null, val priority: String,
        val categoryId: String? = null, val amount: Double? = null, val goalId: String? = null, val steps: List<String>? = null, val areaId: String? = null,
        override val confidence: String = "high", override val alternatives: List<String>? = null,
    ) : Parsed() { override val kind get() = "task" }
}

/**
 * Plain-words entry, ported from src/lib/quick.ts: turns one sentence ("Pay rent 15k on 5th every month") into a bill,
 * habit, expense, income, received money or task. Local and rule-based.
 * Patterns are written exactly as in the web source and built with [JsRegex] so \s, \b, ., $ and the i flag behave like JS.
 */
/** Result of [Quick.findAmount] (web `{ amount, rest }`). */
data class FoundAmount(val amount: Double, val rest: String)

object Quick {
    val KIND_LABEL: Map<String, String> = mapOf("bill" to "Bill", "habit" to "Habit", "expense" to "Expense", "income" to "Income", "received" to "Received money", "task" to "Task")

    private val BILL_WORDS = listOf("rent", "emi", "bill", "premium", "fees", "fee", "recharge", "insurance", "subscription", "tuition")
    private val HABIT_WORDS = listOf("gym", "walk", "run", "jog", "yoga", "read", "reading", "meditate", "water", "workout", "exercise", "study", "practice")
    private val SPEND_WORDS = listOf("spent", "paid", "bought", "gave")
    private val INCOME_WORDS = listOf("got", "received", "salary", "credited", "income")
    private val FAMILY_WORDS = listOf(
        "dad", "daddy", "father", "appa", "amma", "mom", "mum", "mummy", "mother", "brother", "sister", "anna", "akka", "thambi", "thangachi", "thangai",
        "uncle", "aunty", "aunt", "mama", "mami", "chithi", "chithappa", "periyappa", "periyamma", "thatha", "paati", "grandpa", "grandma", "grandfather", "grandmother",
        "son", "daughter", "wife", "husband", "family", "parents",
    )
    private val LONG_HABITS = listOf("gym", "workout", "exercise", "yoga", "study")
    private val UNIT_WORDS = setOf(
        "day", "days", "week", "weeks", "month", "months", "year", "years", "hour", "hours", "hr", "hrs", "min", "mins", "minute", "minutes",
        "page", "pages", "time", "times", "people", "glass", "glasses", "km", "kms", "kg", "rounds", "reps", "sets", "items", "am", "pm", "cups", "steps",
    )

    /** First matching keyword wins, so more specific groups come first. */
    private val CATEGORY_WORDS: List<Pair<String, List<String>>> = listOf(
        "insurance" to listOf("insurance", "premium"),
        "home" to listOf("rent"),
        "bills" to listOf("electricity", "water bill", "gas", "broadband", "wifi", "mobile", "recharge"),
        "transport" to listOf("petrol", "diesel", "fuel", "uber", "ola", "auto", "bus", "train"),
        "food" to listOf("swiggy", "zomato", "groceries", "vegetables", "milk", "restaurant", "dinner", "lunch"),
        "health" to listOf("medicine", "doctor", "hospital", "pharmacy"),
        "education" to listOf("school", "tuition", "books", "course"),
        "entertainment" to listOf("movie", "netflix"),
        "shopping" to listOf("clothes", "shoes", "amazon", "flipkart"),
    )

    private val DAY_IDX = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")
    private fun dow(d: String): Int = Dates.weekday(d)
    private fun dayIndex(w: String): Int = DAY_IDX.indexOfFirst { w.lowercase().startsWith(it) }
    private fun cap(t: String): String = if (t.isEmpty()) t else t.substring(0, 1).uppercase() + t.substring(1)

    /** The next date on or after `ref` whose day of the month is `d` (the month's last day when it is shorter). */
    fun nextDayOfMonth(ref: String, d: Int): String {
        val (y, m, _) = Dates.parse(ref)
        val here = Dates.fmt(y, m, minOf(d, Dates.daysInMonth(y, m)))
        return if (here >= ref) here else Dates.addMonths(Dates.fmt(y, m, 1), 1, d)
    }
    private fun nextWeekday(ref: String, w: Int): String = Dates.addDays(ref, Math.floorMod(w - dow(ref) + 7, 7))

    private class Rep(val every: Int, val unit: String, val kind: String, val weekdays: List<Int>? = null, val part: String? = null)

    private val TIDY_HEAD = re("""^(on|at|by|in|of|the|every|and|for)\s+""", "i")
    private val TIDY_TAIL = re("""\s+(on|at|by|in|of|the|every|and|for|to|from)$""", "i")
    private val TIDY_EDGES = re("""^[\s,.;:-]+|[\s,.;:-]+$""")
    private val WS_RUN = re("""\s+""")

    /** Clean up what is left of the sentence into a short title. */
    private fun tidy(t: String): String {
        var s = JsRegex.trim(WS_RUN.replace(t, " "))
        for (i in 0 until 3) s = TIDY_TAIL.replaceFirst(TIDY_HEAD.replaceFirst(s, ""), "")
        return cap(TIDY_EDGES.replace(s, ""))
    }

    private val AMOUNT_WORD = re("""^₹?\d[\d,]*(?:\.\d+)?(?:k|thousand|l|lacs?|lakhs?|cr|crores?)?$""", "i")
    private val MONTH_PREFIX = re("""^(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)""")
    private val BEFORE_NUMBER = re("""^(at|room|no|number|flat|#)$""")
    private val TRAIL_PUNCT = re("""[.,;:!?]+$""")
    private val NON_LETTER = Regex("[^a-z]")

    /** Finds the first amount in the words. Currency marks and k / lakh / crore count at once; a bare number must not be a count of something. */
    fun findAmount(text: String): FoundAmount? {
        val s = text
            .replace(re("""(₹|\brs\.?|\binr\b)\s*(?=\d)""", "i"), "₹")
            .replace(re("""(\d)\s*(rupees|rupee|rs|inr)\b\.?""", "i"), "$1")
            .replace(re("""(\d)\s+(k|thousand|lakhs?|lacs?|crores?|cr)(?=\s|$)""", "i"), "$1$2")
        val words = WS_RUN.split(s).filter { it.isNotEmpty() }
        var pick = -1
        var bare = -1
        val credit = re("""^₹|[a-z]$|,""", "i")
        words.forEachIndexed { i, w ->
            val t = TRAIL_PUNCT.replace(w, "")
            if (!AMOUNT_WORD.containsMatchIn(t)) return@forEachIndexed
            val v = (InputsParse.parseAmountText(t) as? ParsedAmount.Value)?.value ?: return@forEachIndexed
            if (v <= 0) return@forEachIndexed
            if (credit.containsMatchIn(t)) { if (pick < 0) pick = i; return@forEachIndexed }
            val next = NON_LETTER.replace((words.getOrNull(i + 1) ?: "").lowercase(), "")
            val prev = (words.getOrNull(i - 1) ?: "").lowercase()
            if (next in UNIT_WORDS || MONTH_PREFIX.containsMatchIn(next) || MONTH_PREFIX.containsMatchIn(prev) || BEFORE_NUMBER.containsMatchIn(prev)) return@forEachIndexed
            if (bare < 0) bare = i
        }
        val i = if (pick >= 0) pick else bare
        if (i < 0) return null
        val amount = (InputsParse.parseAmountText(TRAIL_PUNCT.replace(words[i], "")) as ParsedAmount.Value).value
        return FoundAmount(amount, words.filterIndexed { j, _ -> j != i }.joinToString(" "))
    }

    private val LETTERS = Regex("[a-z]+")
    private fun wordsOf(t: String): List<String> = LETTERS.findAll(t.lowercase()).map { it.value }.toList()

    private fun guessCategory(text: String, title: String, st: State): String? {
        val lower = " ${text.lowercase()} "
        val words = wordsOf(text).toSet()
        fun have(id: String) = st.categories.any { it.id == id }
        for ((id, keys) in CATEGORY_WORDS) {
            if (!have(id)) continue
            if (keys.any { k -> if (' ' in k) lower.contains(" $k ") else k in words }) return id
        }
        // otherwise the category most used with a similar first word
        val first = wordsOf(title).firstOrNull()
        if (first == null || first.length < 3) return null
        val count = LinkedHashMap<String, Int>()
        fun bump(id: String?, t: String?) {
            if (id != null && id.isNotEmpty() && have(id) && wordsOf(t ?: "").firstOrNull() == first) count[id] = (count[id] ?: 0) + 1
        }
        for (t in st.tasks) bump(t.categoryId, t.title)
        for (e in st.manualExpenses) bump(e.categoryId, e.note)
        var best: String? = null
        var n = 0
        for ((id, c) in count) if (c > n) { best = id; n = c }
        return best
    }

    // ---- TODO(merge): use CalendarRules.parseQuickAdd / QuickAdd / DAY_WORD (private copies of calendar.ts so this file stands alone) ----
    private const val DAY_WORD = "sun(?:day)?|mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:r|rs|rsday)?|fri(?:day)?|sat(?:urday)?"
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private fun pad(n: Int) = n.toString().padStart(2, '0')
    private fun wdIndex(w: String) = DAY_IDX.indexOfFirst { w.startsWith(it) }
    private fun monIndex(w: String) = MONTHS.indexOfFirst { w.startsWith(it) }
    private fun to24(h0: Int, min: Int, ap: String?): String? {
        var h = h0
        if (ap != null) { val p = ap.lowercase().startsWith("p"); if (h == 12) h = if (p) 12 else 0 else if (p) h += 12 }
        return if (h < 24 && min < 60) "${pad(h)}:${pad(min)}" else null
    }
    private fun num(s: String?): Int = s?.toDouble()?.toInt() ?: 0

    private class QA(var title: String = "", var date: String? = null, var time: String? = null, var durationMin: Int? = null,
                     var recurrence: Recurrence? = null, var category: String? = null, var priority: String? = null)

    private fun parseQuickAdd(text: String, ref: String, categories: List<com.lifora.app.model.Category>): QA {
        var s = " ${JsRegex.trim(text)} "
        val q = QA()
        fun take(re: Regex, fn: (MatchResult) -> Boolean = { true }) {
            val m = re.find(s)
            if (m != null && fn(m)) s = s.replaceFirst(m.value, " ")
        }
        fun g(m: MatchResult, i: Int): String? = m.groups[i]?.value
        // category: #word (matched to an existing category by name)
        take(re("""\s#([\p{L}\d&-]+)""", "u")) { m ->
            val k = g(m, 1)!!.lowercase()
            val c = categories.find { it.name.lowercase() == k || it.name.lowercase().startsWith(k) || it.id == k }
            if (c != null) q.category = c.id
            true
        }
        take(re("""\s!(urgent|high|low)?(?=\s)""", "i")) { m -> q.priority = g(m, 1)?.lowercase() ?: "high"; true }
        // recurrence
        take(re("""\s(?:every\s+(?:(\d+)\s+)?(day|week|month|year)s?|(daily|weekly|monthly|yearly))(?=\s)""", "i")) { m ->
            val word = g(m, 2) ?: mapOf("daily" to "day", "weekly" to "week", "monthly" to "month", "yearly" to "year")[g(m, 3)!!.lowercase()]!!
            q.recurrence = Recurrence(every = if (g(m, 1) != null) num(g(m, 1)) else 1, unit = word.lowercase(), anchor = "schedule")
            true
        }
        take(re("""\s(?:every\s+)?weekdays(?=\s)""", "i")) { q.recurrence = Recurrence(every = 1, unit = "day", anchor = "schedule", weekdays = listOf(1, 2, 3, 4, 5)); true }
        take(re("""\severy\s+($DAY_WORD)(?=\s)""", "i")) { m ->
            q.recurrence = Recurrence(every = 1, unit = "week", anchor = "schedule")
            val w = wdIndex(g(m, 1)!!.lowercase())
            q.date = Dates.addDays(ref, Math.floorMod(w - dow(ref) + 7, 7))
            true
        }
        // time range: 7-9pm, 10:00-11:30, 7pm-8:30pm
        take(re("""\s(?:at\s+|from\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s*(?:-|–|to)\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?=\s)""", "i")) { m ->
            val ap2 = g(m, 6)
            val ap1 = g(m, 3) ?: ap2
            val a = to24(num(g(m, 1)), num(g(m, 2)), ap1)
            val b = to24(num(g(m, 4)), num(g(m, 5)), ap2)
            if (a == null || b == null || (g(m, 2) == null && g(m, 3) == null && g(m, 6) == null && g(m, 5) == null)) return@take false
            q.time = a
            val d = ((InputsParse.hmToMin(b) - InputsParse.hmToMin(a)) + 1440) % 1440
            q.durationMin = if (d == 0) 60 else d
            true
        }
        // single time: 7pm, 7:30 am, 19:00, at 7, noon
        if (q.time == null) {
            take(re("""\s(noon|midnight)(?=\s)""", "i")) { m -> q.time = if (g(m, 1)!!.lowercase() == "noon") "12:00" else "00:00"; true }
            take(re("""\s(?:at\s+)?(\d{1,2}):(\d{2})\s*(am|pm)?(?=\s)""", "i")) { m ->
                val t = to24(num(g(m, 1)), num(g(m, 2)), g(m, 3)) ?: return@take false
                q.time = t; true
            }
            take(re("""\s(?:at\s+)?(\d{1,2})\s*(am|pm)(?=\s)""", "i")) { m ->
                val t = to24(num(g(m, 1)), 0, g(m, 2)) ?: return@take false
                q.time = t; true
            }
            take(re("""\sat\s+(\d{1,2})(?=\s)""", "i")) { m ->
                val h = num(g(m, 1))
                val t = to24(if (h < 7) h + 12 else h, 0, null) ?: return@take false
                q.time = t; true
            }
        }
        // duration: for 1h, 90m, 1.5 hours, 30 min
        take(re("""\s(?:for\s+)?(\d+(?:\.\d+)?)\s*(h|hr|hrs|hour|hours)(?:\s*(\d+)\s*(?:m|min|mins))?(?=\s)""", "i")) { m ->
            q.durationMin = JsCompat.round(g(m, 1)!!.toDouble() * 60 + num(g(m, 3))).toInt(); true
        }
        take(re("""\s(?:for\s+)?(\d+)\s*(m|min|mins|minutes)(?=\s)""", "i")) { m -> q.durationMin = num(g(m, 1)); true }
        // dates
        take(re("""\s(today|tonight)(?=\s)""", "i")) { m ->
            q.date = ref
            if (g(m, 1)!!.lowercase() == "tonight" && q.time == null) q.time = "20:00"
            true
        }
        take(re("""\s(tomorrow|tmrw|tmr)(?=\s)""", "i")) { q.date = Dates.addDays(ref, 1); true }
        take(re("""\sin\s+(\d+)\s+(day|week)s?(?=\s)""", "i")) { m ->
            q.date = Dates.addDays(ref, num(g(m, 1)) * (if (g(m, 2)!!.lowercase() == "week") 7 else 1)); true
        }
        take(re("""\s(\d{4})-(\d{2})-(\d{2})(?=\s)""")) { m -> q.date = "${g(m, 1)}-${g(m, 2)}-${g(m, 3)}"; true }
        take(re("""\s(\d{1,2})[/.](\d{1,2})(?:[/.](\d{2,4}))?(?=\s)""")) { m ->
            val d = num(g(m, 1))
            val mo = num(g(m, 2))
            if (mo < 1 || mo > 12 || d < 1 || d > 31) return@take false
            val ys = g(m, 3)
            var y = if (ys != null) num(if (ys.length == 2) "20$ys" else ys) else num(ref.substring(0, 4))
            var out = Dates.fmt(y, mo, d)
            if (ys == null && out < ref) { y += 1; out = Dates.fmt(y, mo, d) }
            q.date = out; true
        }
        take(re("""\s(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*(?=\s)|\s(?:on\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+(\d{1,2})(?:st|nd|rd|th)?(?=\s)""", "i")) { m ->
            val d = num(g(m, 1) ?: g(m, 4))
            val mo = monIndex((g(m, 2) ?: g(m, 3))!!.lowercase()) + 1
            var y = num(ref.substring(0, 4))
            var out = Dates.fmt(y, mo, d)
            if (out < ref) { y += 1; out = Dates.fmt(y, mo, d) }
            q.date = out; true
        }
        take(re("""\s(?:on\s+)?(next\s+)?($DAY_WORD)(?=\s)""", "i")) { m ->
            val w = wdIndex(g(m, 2)!!.lowercase())
            val n = Math.floorMod(w - dow(ref) + 7, 7)
            q.date = Dates.addDays(ref, if (g(m, 1) != null && n == 0) 7 else n); true
        }
        if (q.time != null && q.date == null) q.date = ref
        if (q.recurrence != null && q.date == null) q.date = ref
        var title = JsRegex.trim(re("""\s(on|at)\s*$""", "i").replaceFirst(WS_RUN.replace(s, " "), ""))
        title = cap(title)
        q.title = title
        return q
    }
    // ---- end TODO(merge) ----

    private val TITLE_COLON = re("""^([^:]+?)\s*:\s+(.+)$""")
    private val TRAIL_BANG = re("""[.!]+$""")
    private val AREA_TOKEN = re("""\s@([a-z][a-z-]*)(?=\s)""", "i")
    private val FOR_GOAL = re("""\sfor\s+(.+?)\s*$""", "i")
    private val MONTH_WORD = "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)"

    /** Reads one sentence. `as` forces a kind (used by the "Bill or task?" choice). `ref` is today, YYYY-MM-DD. */
    fun parseEntry(text: String, ref: String, st: State, `as`: String? = null): Parsed {
        // "Title: a, b, c" is a task with steps
        val sm = TITLE_COLON.find(JsRegex.trim(text))
        if (sm != null) {
            val items = TRAIL_BANG.replace(sm.groupValues[2], "").split(",").map { JsRegex.trim(it) }.filter { it.isNotEmpty() }
            if (items.size >= 2) {
                val r = parseEntry(sm.groupValues[1], ref, st, `as`)
                if (r is Parsed.TaskItem) return r.copy(steps = items)
            }
        }
        var s = " ${TRAIL_BANG.replace(JsRegex.trim(WS_RUN.replace(text, " ")), "")} "
        fun cut(re: Regex): MatchResult? {
            val m = re.find(s)
            if (m != null) s = s.replaceFirst(m.value, " ")
            return m
        }
        // "@health" sets the life area and is removed from the words
        var areaId: String? = null
        val am = AREA_TOKEN.find(s)
        if (am != null) {
            val a = Areas.matchArea(st.lifeAreas, am.groupValues[1])
            if (a != null) { areaId = a.id; s = s.replaceFirst(am.value, " ") }
        }
        val original = s

        // trailing "for <goal name>"
        var goalId: String? = null
        val gm = FOR_GOAL.find(s)
        if (gm != null) {
            val want = JsRegex.trim(gm.groupValues[1]).lowercase()
            val gl = st.goals.find { JsRegex.trim(it.name).lowercase() == want }
            if (gl != null) { goalId = gl.id; s = s.substring(0, gm.range.first) + " " }
        }
        // "for 24 months"
        var times: Int? = null
        val tm = cut(re("""\sfor\s+(\d+)\s*(months?|years?|yrs?)(?=\s)""", "i"))
        if (tm != null) times = num(tm.groupValues[1]) * (if (re("""^y""", "i").containsMatchIn(tm.groupValues[2])) 12 else 1)
        var priority = "medium"
        if (cut(re("""\s(urgent|important|asap)[:,!]?(?=\s)""", "i")) != null) priority = "high"

        // repeats
        var rep: Rep? = null
        var dom: Int? = null
        if (cut(re("""\s+of\s+(?:every|each)\s+month(?=\s)""", "i")) != null) rep = Rep(1, "month", "monthly")
        var m: MatchResult?
        val dayWords = re(DAY_WORD, "i")
        m = cut(re("""\severy\s+(\d+)\s+(day|week|month|year)s?(?=\s)""", "i"))
        if (m != null) {
            val u = m.groupValues[2].lowercase()
            rep = Rep(num(m.groupValues[1]), u, mapOf("day" to "daily", "week" to "weekly", "month" to "monthly", "year" to "yearly")[u]!!)
        } else {
            m = cut(re("""\severy\s+(?:the\s+)?(\d{1,2})(?:st|nd|rd|th)(?=\s)""", "i"))
            if (m != null) { dom = num(m.groupValues[1]); rep = Rep(1, "month", "monthly") }
            else {
                m = cut(re("""\severy\s+(morning|evening|night|afternoon)(?=\s)""", "i"))
                if (m != null) rep = Rep(1, "day", "daily", part = m.groupValues[1].lowercase())
                else if (cut(re("""\s(?:daily|every\s*day|everyday)(?=\s)""", "i")) != null) rep = Rep(1, "day", "daily")
                else if (cut(re("""\s(?:(?:every\s+)?weekdays?)(?=\s)""", "i")) != null) rep = Rep(1, "day", "weekdays", listOf(1, 2, 3, 4, 5))
                else if (cut(re("""\s(?:(?:every\s+|on\s+)?weekends?)(?=\s)""", "i")) != null) rep = Rep(1, "day", "weekend", listOf(0, 6))
                else {
                    m = cut(re("""\s((?:$DAY_WORD)(?:(?:\s*,\s*|\s+and\s+|\s+)(?:$DAY_WORD))+)(?=\s)""", "i"))
                    if (m != null) {
                        val days = dayWords.findAll(m.groupValues[1]).map { dayIndex(it.value) }.distinct().sorted().toList()
                        rep = Rep(1, "day", "days", days)
                    } else {
                        m = cut(re("""\severy\s+($DAY_WORD)(?=\s)""", "i"))
                        if (m != null) rep = Rep(1, "week", "weekly", listOf(dayIndex(m.groupValues[1])))
                        else if (cut(re("""\s(?:every\s+week|weekly)(?=\s)""", "i")) != null) rep = Rep(1, "week", "weekly")
                        else if (cut(re("""\s(?:every\s+month|monthly)(?=\s)""", "i")) != null) rep = Rep(1, "month", "monthly")
                        else if (cut(re("""\s(?:quarterly)(?=\s)""", "i")) != null) rep = Rep(3, "month", "monthly")
                        else if (cut(re("""\s(?:every\s+year|yearly|annually|annual)(?=\s)""", "i")) != null) rep = Rep(1, "year", "yearly")
                    }
                }
            }
        }

        // "on 5th", "the 20th" (not "14th March", which the calendar reader takes)
        m = cut(re("""\s(?:on\s+)?(?:the\s+)?(\d{1,2})(?:st|nd|rd|th)(?=\s)(?!\s+(?:of\s+)?$MONTH_WORD)""", "i"))
        if (m != null) dom = num(m.groupValues[1])
        val yesterday = cut(re("""\s(yesterday)(?=\s)""", "i")) != null

        val found = findAmount(s)
        val amount: Double? = found?.amount
        if (found != null) s = " ${found.rest} "

        val q = parseQuickAdd(JsRegex.trim(s), ref, st.categories)
        var date = q.date
        if (dom != null && dom != 0) date = nextDayOfMonth(ref, minOf(dom, 31))
        else if (rep?.kind == "weekly" && rep.weekdays?.size == 1) date = nextWeekday(ref, rep.weekdays!![0])
        if (yesterday) date = Dates.addDays(ref, -1)
        var time = q.time
        if (rep?.part != null && time == null) time = mapOf("morning" to "07:00", "afternoon" to "15:00", "evening" to "18:00", "night" to "21:00")[rep.part]
        val rest = tidy(q.title)
        if (q.priority != null) priority = q.priority!!

        val lower = wordsOf(original)
        fun has(list: List<String>) = list.any { it in lower }
        val billWord = has(BILL_WORDS); val habitWord = has(HABIT_WORDS); val spend = has(SPEND_WORDS); val incomeWord = has(INCOME_WORDS)
        val emi = "emi" in lower
        val repeats = rep != null || dom != null
        val habitRep = rep != null && rep.kind in listOf("daily", "weekdays", "weekend", "days", "weekly")
        val futureDate = !date.isNullOrEmpty() && date > ref
        val categoryId = q.category ?: guessCategory(original, rest, st)

        // received money, not income: "Dad sent me 5000", "got 2000 from Amma", "refund 1999 from Amazon"
        val family = lower.find { it in FAMILY_WORDS }
        val recType: String? = when {
            re("""\brefund""", "i").containsMatchIn(original) -> "refund"
            re("""\bcash\s*back""", "i").containsMatchIn(original) -> "cashback"
            re("""\breimburs""", "i").containsMatchIn(original) -> "reimbursed"
            re("""\bgift""", "i").containsMatchIn(original) -> "gift"
            family != null && (incomeWord || re("""\b(sent|gave|given|transferred|gpay|gpayed)\b""", "i").containsMatchIn(original)) -> "onetime"
            re("""\b(sent|gave|transferred)\s+me\b|\bone[\s-]?time\b""", "i").containsMatchIn(original) -> "onetime"
            else -> null
        }
        val kind: String
        var confidence = "high"
        var alternatives: List<String>? = null
        val hasTimes = (times ?: 0) != 0
        when {
            `as` != null && `as`.isNotEmpty() -> kind = `as`
            amount != null && recType != null && !repeats -> kind = "received"
            amount != null && !spend && (repeats || hasTimes) -> kind = "bill"
            amount != null && !spend && billWord -> { kind = "bill"; confidence = "low"; alternatives = listOf("task", "expense") }
            amount == null && habitRep && rep != null -> kind = "habit"
            amount == null && habitWord && habitRep -> kind = "habit"
            amount != null && spend -> kind = "expense"
            amount != null && incomeWord -> kind = "income"
            amount != null && !repeats && !futureDate && time == null -> {
                kind = "expense"
                if (categoryId == null) { confidence = "low"; alternatives = listOf("task") }
            }
            else -> kind = "task"
        }
        if (`as` != null && `as`.isNotEmpty()) confidence = "high"

        val title = rest
        fun recurrence(anchorDay: Int?): Recurrence? {
            val r = rep ?: return null
            var out = Recurrence(every = r.every, unit = r.unit, anchor = "schedule")
            if (r.unit == "day" && r.weekdays != null) out = out.copy(weekdays = r.weekdays)
            if ((r.unit == "month" || r.unit == "year") && anchorDay != null && anchorDay != 0) out = out.copy(anchorDay = anchorDay)
            return out
        }
        fun dayOf(d: String) = num(d.substring(8))

        return when (kind) {
            "bill" -> {
                var rec = recurrence(dom ?: date?.let { dayOf(it) })
                if (rec == null && (dom != null || hasTimes || emi)) { rep = Rep(1, "month", "monthly"); rec = recurrence(dom) }
                val dueDate = date ?: ref
                if (rec != null && (rec.unit == "month" || rec.unit == "year") && (rec.anchorDay ?: 0) == 0) rec = rec.copy(anchorDay = dayOf(dueDate))
                Parsed.Bill(title = title.ifEmpty { "Bill" }, amount = amount ?: 0.0, dueDate = dueDate, recurrence = rec, categoryId = categoryId,
                    times = if (hasTimes) times else null, goalId = goalId, confidence = confidence, alternatives = alternatives)
            }
            "habit" -> {
                val r = rep
                val days = if (r?.kind == "weekly" && r.weekdays == null) listOf(dow(date ?: ref))
                else if (r != null && r.kind in listOf("weekdays", "weekend", "days", "weekly")) r.weekdays else null
                val d0 = if (time != null) (q.durationMin ?: if (has(LONG_HABITS)) 60 else 30) else null
                Parsed.Habit(name = title.ifEmpty { "Habit" }, time = time, days = days, durationMin = if (d0 != null && d0 != 0) d0 else null, target = 1,
                    goalId = goalId, areaId = areaId, confidence = confidence, alternatives = alternatives)
            }
            "expense" -> {
                var note = rest
                if (!re("""^(paid|gave)\s+to\b""", "i").containsMatchIn(note)) note = tidy(re("""^(spent|paid|bought|gave|purchased)\b\s*(?:on|for|at)?\s*""", "i").replaceFirst(note, ""))
                Parsed.Expense(amount = amount ?: 0.0, date = if (!date.isNullOrEmpty() && date <= ref) date else ref, categoryId = categoryId, note = note,
                    confidence = confidence, alternatives = alternatives)
            }
            "income" -> {
                var name = tidy(re("""\bfrom\b""", "i").replace(re("""\b(got|received|credited|income|in my account)\b""", "i").replace(rest, " "), " "))
                if (name.isEmpty()) name = "Income"
                Parsed.Income(amount = amount ?: 0.0, date = if (!date.isNullOrEmpty() && date <= ref) date else ref, name = name, confidence = confidence, alternatives = alternatives)
            }
            "received" -> {
                val type = recType ?: "onetime"
                var from: String? = null
                val fm = re("""\bfrom\s+([A-Za-z][\w.&'-]*(?:\s+[A-Z][\w.&'-]*)?)""").find(rest)
                if (fm != null && fm.groupValues[1].lowercase() !in FAMILY_WORDS && !re("""^(my|the|a)$""", "i").containsMatchIn(fm.groupValues[1])) from = fm.groupValues[1]
                if (family != null) {
                    from = if (family == "dad" || family == "mom" || family == "mum") cap(family)
                    else cap(re("""\b$family\b""", "i").find(original)?.value ?: family)
                } else if (from == null) {
                    val sm2 = re("""^([A-Za-z][\w.'-]*)\s+(?:sent|gave|transferred)\b""", "i").find(rest)
                    if (sm2 != null) from = cap(sm2.groupValues[1])
                }
                var note = " $rest "
                if (from != null) note = re("""\s(?:from\s+)?(?:my\s+)?${JsRegex.escape(from)}\b""", "i").replaceFirst(note, " ")
                note = re("""\b(sent|gave|given|transferred|got|received|credited|me|my|from|money|rs|rupees|cash\s*back|cashback|refunded|refund|one[\s-]?time|reimbursed|reimbursement|gifted|gift)\b""", "i").replace(note, " ")
                Parsed.Received(amount = amount ?: 0.0, date = if (!date.isNullOrEmpty() && date <= ref) date else ref, type = type, from = from, note = tidy(note),
                    confidence = confidence, alternatives = alternatives)
            }
            else -> {
                val rec0 = recurrence(dom ?: date?.let { dayOf(it) })
                var rec = rec0
                val dueDate = date ?: if (rec != null) ref else null
                if (rec != null && !dueDate.isNullOrEmpty() && (rec.unit == "month" || rec.unit == "year") && (rec.anchorDay ?: 0) == 0) rec = rec.copy(anchorDay = dayOf(dueDate))
                Parsed.TaskItem(title = title.ifEmpty { "" }, dueDate = dueDate, dueTime = time, recurrence = rec, priority = priority, categoryId = categoryId,
                    amount = amount, goalId = goalId, areaId = areaId, confidence = confidence, alternatives = alternatives)
            }
        }
    }

    private val EMPTY_TAGS = re("""\s#""")

    /** Does this text look like an entry (amount, date or time word, or repeat word) rather than a search? */
    fun looksLikeEntry(text: String): Boolean {
        val t = " ${JsRegex.trim(text).lowercase()} "
        if (JsRegex.trim(t).length < 3) return false
        if (EMPTY_TAGS.containsMatchIn(t)) return false
        if (findAmount(t) != null) return true
        if (re("""\s(today|tonight|tomorrow|tmrw|yesterday|daily|weekly|monthly|yearly|weekdays?|weekends?|noon|midnight)\s""").containsMatchIn(t)) return true
        if (re("""\severy\s|\snext\s|\sin\s+\d+\s+(day|week)|\d\s*(am|pm)\s|\d:\d\d|\s\d{1,2}(st|nd|rd|th)\s""").containsMatchIn(t)) return true
        return re("""\s($DAY_WORD)\s""").containsMatchIn(t)
    }

    private fun rupees(n: Double): String = "₹" + InputsParse.groupAmount(n, "INR")
    private val WD_NAME = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private fun ord(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else mapOf(1 to "st", 2 to "nd", 3 to "rd")[n % 10] ?: "th"
        return "$n$suffix"
    }
    private fun wd(d: Int) = WD_NAME.getOrNull(d) ?: ""  // JS join() turns undefined into an empty string

    /** "every month on the 5th", "every day", "Mon, Wed, Fri". */
    fun describeRepeat(r: Recurrence?, days: List<Int>? = null): String {
        if (r == null && days.isNullOrEmpty()) return "Does not repeat"
        if (r?.weekdays?.isNotEmpty() == true) {
            val w = r.weekdays
            if (w.size == 5 && 0 !in w && 6 !in w) return "Weekdays"
            if (w.size == 2 && 0 in w && 6 in w) return "Weekends"
            return w.joinToString(", ") { wd(it) }
        }
        if (r == null) return if (days!!.size == 7) "Every day" else days.joinToString(", ") { wd(it) }
        val one = mapOf("day" to "day", "week" to "week", "month" to "month", "year" to "year")[r.unit] ?: "undefined"
        val head = if (r.every == 1) "Every $one" else "Every ${r.every} ${one}s"
        return if (r.unit == "month" && (r.anchorDay ?: 0) != 0) "$head on the ${ord(r.anchorDay!!)}" else head
    }

    /** One line for a result row, e.g. "Pay rent · ₹15,000 · Every month on the 5th". */
    fun summarize(p: Parsed): String {
        val parts: List<String> = when (p) {
            is Parsed.Bill -> listOf(p.title, rupees(p.amount), describeRepeat(p.recurrence))
            is Parsed.Habit -> listOf(p.name, p.time ?: "", describeRepeat(null, p.days ?: listOf(0, 1, 2, 3, 4, 5, 6)))
            is Parsed.Expense -> listOf(p.note.ifEmpty { "Expense" }, rupees(p.amount), p.date)
            is Parsed.Income -> listOf(p.name, rupees(p.amount), p.date)
            is Parsed.Received -> listOf(receivedName(p.type, p.from), rupees(p.amount), p.date)
            is Parsed.TaskItem -> listOf(p.title, listOfNotNull(p.dueDate, p.dueTime).filter { it.isNotEmpty() }.joinToString(" "), if (p.recurrence != null) describeRepeat(p.recurrence) else "")
        }
        return parts.filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private val RECEIVED_NAME = mapOf("onetime" to "One-time money", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")

    /** "From Dad", "Refund from Amazon", "Gift". */
    fun receivedName(type: String, from: String? = null): String {
        if (from.isNullOrEmpty()) return RECEIVED_NAME[type] ?: "undefined"
        return if (type == "onetime") "From $from" else "${RECEIVED_NAME[type]} from $from"
    }
}
