package com.lifora.app.ui.calendar

import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.CalendarRules.CalEvent
import com.lifora.app.domain.Dates

/**
 * The layout maths of the calendar screens (pure Kotlin, unit-tested): which blocks get a column, how a block's text fits,
 * how habits fold in Week and Month, titles. Ported from the helpers at the top of src/pages/Calendar.tsx.
 */
internal object CalLayout {
    val WD_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val WD_LONG = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** JS getDay(): 0 = Sunday. */
    fun dow(d: String): Int = Dates.weekday(d)
    fun wdName(d: String): String = WD_SHORT[(dow(d) + 6) % 7]
    fun isWeekend(d: String): Boolean = dow(d) % 6 == 0
    fun dayNum(d: String): Int = d.substring(8, 10).toInt()
    const val SNAP = 15

    fun snap(n: Double): Int = (Math.round(n / SNAP) * SNAP).toInt()
    fun clamp(n: Int, a: Int, b: Int): Int = maxOf(a, minOf(b, n))

    fun isHabitGroup(e: CalEvent): Boolean = e.key.startsWith("habits:")

    /** Open tasks and habits not yet done can be moved. */
    fun movable(e: CalEvent): Boolean = (e.kind == "task" || e.kind == "habit") && !e.done && !isHabitGroup(e)

    /** Week and Month: habits once. A habit with the same title as a task that day is dropped, the rest become one all-day chip. */
    fun collapseHabits(src: Map<String, List<CalEvent>>): Map<String, List<CalEvent>> {
        val out = LinkedHashMap<String, List<CalEvent>>()
        for ((d, list) in src) {
            val titles = list.filter { it.kind == "task" }.map { it.title.trim().lowercase() }.toSet()
            val habits = list.filter { it.kind == "habit" && it.title.trim().lowercase() !in titles }
            val rest = list.filter { it.kind != "habit" }.toMutableList()
            if (habits.isNotEmpty()) rest.add(CalEvent(
                key = "habits:$d", kind = "habit", refId = "", date = d, title = "${habits.size} ${if (habits.size == 1) "habit" else "habits"}",
                color = CalendarRules.KIND_COLOR.getValue("habit"), status = "ok", recurring = false, done = habits.all { it.done }, detail = habits.joinToString(", ") { it.title },
            ))
            if (rest.isNotEmpty()) out[d] = rest
        }
        return out
    }

    /** Day, 3 days and List: a habit with the same title as a task that day shows once (the task). */
    fun dropTwinHabits(src: Map<String, List<CalEvent>>): Map<String, List<CalEvent>> {
        val out = LinkedHashMap<String, List<CalEvent>>()
        for ((d, list) in src) {
            val titles = list.filter { it.kind == "task" }.map { it.title.trim().lowercase() }.toSet()
            out[d] = if (titles.isNotEmpty()) list.filter { it.kind != "habit" || it.title.trim().lowercase() !in titles } else list
        }
        return out
    }

    /** "7a", "6:30p": the short time in front of a month chip. */
    fun shortTime(n: Int): String = CalendarRules.labelTime(n).replace(":00", "").replace(Regex("""\s?([AP])M$""", RegexOption.IGNORE_CASE)) { it.groupValues[1].lowercase() }

    /** "30 min", "1 h", "1 h 30" */
    fun lengthLabel(min: Int): String = if (min < 60) "$min min" else "${min / 60} h${if (min % 60 != 0) " ${min % 60}" else ""}"

    /** The "h:mm" start for a task's "HH:mm" string, as minutes. */
    fun minutesOf(time: String): Int = time.substring(0, 2).toInt() * 60 + time.substring(3, 5).toInt()

    fun timeLabel(time: String): String = CalendarRules.labelTime(minutesOf(time))

    /** Toolbar title (Calendar.tsx title()). [short] is the phone form that reads in full at 320dp. */
    fun title(view: String, cursor: String, days: List<String>, short: Boolean = false, thisYear: Int = Dates.clock().year): String {
        val (y, m, _) = Dates.parse(cursor)
        fun mon(d: String) = MONTHS[Dates.parse(d).second - 1].take(3)
        if (view == CalendarRules.CalView.YEAR) return y.toString()
        if (view == CalendarRules.CalView.MONTH) return if (short) "${MONTHS[m - 1].take(3)} $y" else "${MONTHS[m - 1]} $y"
        if (view == CalendarRules.CalView.DAY) return if (short) "${wdName(cursor)} ${dayNum(cursor)} ${mon(cursor)}" else "${wdName(cursor)}, ${Dates.nice(cursor, true)}"
        if (view == CalendarRules.CalView.AGENDA) return if (short) "${dayNum(cursor)} ${mon(cursor)}" else "From ${Dates.nice(cursor)}"
        val a = days.firstOrNull() ?: return ""
        val b = days.last()
        val same = a.take(7) == b.take(7)
        if (short) return if (same) "${dayNum(a)}–${dayNum(b)} ${mon(b)}" else "${dayNum(a)} ${mon(a)}–${dayNum(b)} ${mon(b)}"
        return if (same) "${dayNum(a)}–${Dates.nice(b, true)}" else "${Dates.nice(a)} – ${Dates.nice(b, true)}"
    }

    /** One block of a day column. [more] are the events that have no block of their own and are counted on this one. */
    data class Shown(val ev: CalEvent, val col: Int, val cols: Int, val more: List<CalEvent> = emptyList()) { val extra get() = more.size }

    private fun overlaps(a: CalEvent, b: CalEvent) = a.start!! < b.end!! && b.start!! < a.end!!

    /**
     * Which timed events get a block in one day column. With cap 1 (narrow columns) the longest event of each overlap
     * takes the full width; with cap 2 or 3 at most that many sit side by side. Events without a block are counted on
     * the block they overlap as "+n".
     */
    fun placeDay(list: List<CalEvent>, cap: Int, minMin: Int = 0): List<Shown> {
        // a block is never shorter than [minMin] on screen, so short events that would cover each other are placed as overlapping
        val original = java.util.IdentityHashMap<CalEvent, CalEvent>()
        val padded = list.map { e -> (if (CalendarRules.isTimed(e) && e.end!! - e.start!! < minMin) e.copy(end = e.start + minMin) else e).also { original[it] = e } }
        return place(padded, cap).map { it.copy(ev = original.getValue(it.ev), more = it.more.map(original::getValue)) }
    }

    private fun place(list: List<CalEvent>, cap: Int): List<Shown> {
        class Slot(val ev: CalEvent, val col: Int, val cols: Int, val more: MutableList<CalEvent> = ArrayList())
        val shown = ArrayList<Slot>()
        if (cap == 1) {
            val timed = list.filter { CalendarRules.isTimed(it) }
                .sortedWith { a, b -> val c = (b.end!! - b.start!!) - (a.end!! - a.start!!); if (c != 0) c else a.start!! - b.start!! }
            for (ev in timed) {
                val host = shown.firstOrNull { overlaps(it.ev, ev) }
                if (host != null) host.more += ev else shown.add(Slot(ev, 0, 1))
            }
            return shown.map { Shown(it.ev, it.col, it.cols, it.more) }
        }
        val placed = CalendarRules.layoutDay(list)
        for (p in placed) if (p.col < cap) shown.add(Slot(p.ev, p.col, minOf(p.cols, cap)))
        for (p in placed.filter { it.col >= cap }) {
            // the right-most block it overlaps carries the count
            val host = shown.filter { overlaps(it.ev, p.ev) }.sortedWith { a, b -> if (a.col != b.col) b.col - a.col else a.ev.start!! - b.ev.start!! }.firstOrNull()
            if (host != null) host.more += p.ev
        }
        return shown.map { Shown(it.ev, it.col, it.cols, it.more) }
    }

    /** How many overlapping blocks fit side by side: about 90dp each, at most three. */
    fun cap(colW: Float): Int = clamp(Math.floor(colW / 90.0).toInt(), 1, 3)

    /** What a block shows (the sizing rules of the web's time-grid block). */
    data class BlockText(val h: Float, val short: Boolean, val showTime: Boolean, val lines: Int, val snug: Boolean, val rangeTime: Boolean)

    fun blockText(ev: CalEvent, ppm: Float, minH: Float, colW: Float, cols: Int, tight: Boolean, fontScale: Float = 1f): BlockText {
        val lineH = (if (tight) 14f else 16f) * fontScale
        val h = maxOf(minH, (ev.end!! - ev.start!!) * ppm - 2f)
        val textW = maxOf(20f, ((colW - 4f) / cols - 2f - (if (tight) 13f else 18f)) * 0.92f)
        val needLines = minOf(3, Math.ceil(((ev.title.length * (if (tight) 6.6 else 7.2)) / textW)).toInt())
        // narrow blocks (3 days on a phone, or side by side) keep all their lines for the title
        if (tight && colW / cols < 110f) return BlockText(h, h < 30, false, clamp(Math.floor(((h - 2) / lineH).toDouble()).toInt(), 1, 3), false, false)
        val showTime = h >= 36 && !(tight && h < 56) && Math.floor(((h - 7 - lineH) / lineH).toDouble()).toInt() >= needLines
        val short = h < 36 && (needLines <= 1 || h < 30)
        val maxL = if (colW < 110) 2 else 3
        val snug = !short && !showTime && h >= 33 && h < 44 && needLines > 1
        val lines = when {
            snug -> 2
            h < 44 -> 1
            showTime -> clamp(Math.floor(((h - 7 - lineH) / lineH).toDouble()).toInt(), 1, maxL)
            else -> clamp(Math.floor(((h - 4) / lineH).toDouble()).toInt(), 1, maxL)
        }
        return BlockText(h, short, showTime, lines, snug, rangeTime = !(tight || h < 48))
    }

    /** Minutes from midnight at [y] dp down a column of a grid that starts at hour [lo], rounded down to the 15-minute step, kept inside the day. */
    fun minuteAt(y: Float, lo: Int, ppm: Float): Int = clamp((Math.floor(((lo * 60 + y / ppm) / SNAP).toDouble()) * SNAP).toInt(), 0, 24 * 60 - SNAP)

    /** A tap on an empty slot starts at the half hour at or before the tap. */
    fun slotStart(y: Float, lo: Int, ppm: Float): Int = Math.floorDiv(minuteAt(y, lo, ppm), 30) * 30

    /** The time a drag covers, in 15-minute steps: from [anchor], the end that stays, to the pointer at minute [at]. Never shorter than a step, never outside [from]..[to]. */
    fun dragRange(anchor: Int, at: Float, from: Int, to: Int): IntRange {
        val a = clamp(anchor, from, to)
        val b = clamp(snap(at.toDouble()), from, to)
        return if (b < a) b..a else minOf(a, to - SNAP).let { it..maxOf(b, it + SNAP) }
    }

    /** A time of [length] minutes moved so that it starts near minute [at], kept whole inside [from]..[to]. */
    fun moveRange(at: Float, length: Int, from: Int, to: Int): IntRange = clamp(snap(at.toDouble()), from, maxOf(from, to - length)).let { it..it + length }

    /** Pixels per minute: fill the height, but never less than the touch minimum (82dp an hour, 40dp when all 24 hours show). */
    fun pixelsPerMinute(heightDp: Float, lo: Int, hi: Int, full: Boolean): Float {
        val min = if (full) 40f / 60f else 82f / 60f
        return maxOf(min, if (heightDp > 0) (heightDp - 2f) / ((hi - lo) * 60f) else min)
    }

    /** Month cell chips: one-off first, then all-day, then by time. */
    fun orderedMonth(list: List<CalEvent>): List<CalEvent> = list.sortedWith(
        compareBy<CalEvent> { if (it.recurring) 1 else 0 }.thenBy { if (CalendarRules.isTimed(it)) 1 else 0 }.thenBy { it.start ?: -1 },
    )
}
