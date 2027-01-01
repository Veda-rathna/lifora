package com.lifora.app.domain

import com.lifora.app.model.Habit

/** Habits: what counts as done, streaks and the heatmap grid. Ported from src/lib/habits.ts. */
object Habits {
    fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || h.days.contains(ScheduleRules.weekday(d))
    fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0
    fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= maxOf(1, h.target)

    /** Add (or remove, with a negative step) one check-in for a day. Single-count habits toggle. */
    fun checkIn(h: Habit, d: String, step: Int = 1): Habit {
        val target = maxOf(1, h.target)
        val cur = countOn(h, d)
        val next = if (target == 1) (if (cur >= 1) 0 else 1) else maxOf(0, minOf(target, cur + step))
        val log = LinkedHashMap(h.log)
        if (next != 0) log[d] = next else log.remove(d)
        return h.copy(log = log)
    }

    /* ---------- habit stacking: a habit that comes after another one, or after a cue ---------- */

    /** The habit [h] comes after, when it is among [all] and not archived. */
    fun before(h: Habit, all: List<Habit>): Habit? = h.after?.let { id -> all.find { it.id == id && it.id != h.id && it.archived != true } }

    /** "After Meditate", or the cue in the person's own words; null when it comes after nothing. */
    fun stackText(h: Habit, all: List<Habit>): String? = before(h, all)?.let { "After ${it.name}" } ?: h.cue?.takeIf { it.isNotBlank() }

    /** [all] with every habit right behind the one it comes after; the others keep their places. Two devices can make a circle together: none is lost then. */
    fun stacked(all: List<Habit>): List<Habit> {
        if (all.none { it.after != null }) return all
        val out = LinkedHashMap<String, Habit>()
        fun put(h: Habit) {
            if (h.id in out) return
            out[h.id] = h
            for (x in all) if (before(x, all)?.id == h.id) put(x)
        }
        for (h in all) if (before(h, all) == null) put(h)
        for (h in all) put(h)
        return out.values.toList()
    }

    /** Everything that comes after the habit [id], the nearest first. */
    private fun following(id: String, all: List<Habit>): List<Habit> {
        val out = LinkedHashMap<String, Habit>()
        fun add(of: String) { for (x in all) if (x.after == of && x.id != id && x.id !in out) { out[x.id] = x; add(x.id) } }
        add(id)
        return out.values.toList()
    }

    /** The habits the one with this [id] can come after: not itself, and none that already comes after it. */
    fun canFollow(id: String, all: List<Habit>): List<Habit> {
        val behind = following(id, all).mapTo(HashSet()) { it.id }
        return all.filter { it.id != id && it.id !in behind && it.archived != true }
    }

    /** What to do on day [d] once the habit [id] is done: the next of its stack that is planned and still open. */
    fun next(id: String, all: List<Habit>, d: String): Habit? = following(id, all).firstOrNull { it.archived != true && plannedOn(it, d) && !doneOn(it, d) }

    data class Streak(val current: Int, val best: Int)

    /**
     * Current streak: planned days in a row that were done, ending today (or yesterday while
     * today is still open). Days the habit is not planned on neither add nor break the streak.
     */
    fun streak(h: Habit, ref: String = Dates.today()): Streak {
        val first = (listOf(h.createdAt) + h.log.keys).sorted().firstOrNull() ?: ref
        var current = 0
        var d = if (plannedOn(h, ref) && !doneOn(h, ref)) Dates.addDays(ref, -1) else ref
        var g = 0
        while (g < 3700 && d >= first) {
            if (plannedOn(h, d)) {
                if (doneOn(h, d)) current++ else break
            }
            g++
            d = Dates.addDays(d, -1)
        }
        var best = 0
        var run = 0
        var x = first
        g = 0
        while (x <= ref && g < 3700) {
            if (plannedOn(h, x)) {
                if (doneOn(h, x)) { run++; best = maxOf(best, run) } else if (x < ref) run = 0
            }
            x = Dates.addDays(x, 1)
            g++
        }
        return Streak(current, maxOf(best, current))
    }

    /** level: 0..4 */
    data class HeatCell(val date: String, val ratio: Double, val level: Int, val planned: Boolean, val future: Boolean)

    /** Monday-first week columns ending with the week of `ref`. One habit, or all habits combined. */
    fun heatmap(habits: List<Habit>, ref: String = Dates.today(), weeks: Int = 18): List<List<HeatCell>> {
        val end = Dates.addDays(ref, (7 - ((ScheduleRules.weekday(ref) + 6) % 7)) - 1) // Sunday of this week
        val start = Dates.addDays(end, -(weeks * 7) + 1)
        val cols = ArrayList<List<HeatCell>>()
        for (w in 0 until weeks) {
            val col = ArrayList<HeatCell>()
            for (i in 0 until 7) {
                col.add(heatDay(habits, Dates.addDays(start, w * 7 + i), ref))
            }
            cols.add(col)
        }
        return cols
    }

    private fun heatDay(habits: List<Habit>, date: String, ref: String): HeatCell {
        val live = habits.filter { it.archived != true && it.createdAt <= date && plannedOn(it, date) }
        val ratio = if (live.isNotEmpty()) live.fold(0.0) { t, h -> t + minOf(1.0, countOn(h, date).toDouble() / maxOf(1, h.target)) } / live.size else 0.0
        val level = if (ratio <= 0) 0 else if (ratio < 0.34) 1 else if (ratio < 0.67) 2 else if (ratio < 1) 3 else 4
        return HeatCell(date, ratio, level, live.isNotEmpty(), date > ref)
    }

    /**
     * A calendar year as [rows] equal groups of months (1, 2, 3 or 4), each a list of Monday-first week columns.
     * Days of the first and last week that belong to other months are null.
     */
    fun yearMap(habits: List<Habit>, year: Int, rows: Int = 1, ref: String = Dates.today()): List<List<List<HeatCell?>>> {
        val months = 12 / rows
        fun two(n: Int) = n.toString().padStart(2, '0')
        return (0 until rows).map { r ->
            val last = (r + 1) * months
            val from = "$year-${two(r * months + 1)}-01"
            val to = "$year-${two(last)}-${two(Dates.daysInMonth(year, last))}"
            val before = (ScheduleRules.weekday(from) + 6) % 7
            val days = generateSequence(from) { Dates.addDays(it, 1) }.takeWhile { it <= to }.map { heatDay(habits, it, ref) }.toList()
            (List<HeatCell?>(before) { null } + days).chunked(7) { it + List<HeatCell?>(7 - it.size) { null } }
        }
    }

    data class Rate(val planned: Int, val done: Int)

    /** Planned vs done check-ins between two dates (inclusive), for reviews. */
    fun habitRate(habits: List<Habit>, from: String, to: String, ref: String = Dates.today()): Rate {
        var planned = 0
        var done = 0
        for (h in habits) {
            if (h.archived == true) continue
            var d = from
            while (d <= to && d <= ref) {
                if (!(d < h.createdAt || !plannedOn(h, d))) {
                    planned++
                    if (doneOn(h, d)) done++
                }
                d = Dates.addDays(d, 1)
            }
        }
        return Rate(planned, done)
    }
}
