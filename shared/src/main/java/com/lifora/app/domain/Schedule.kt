package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.Habit
import com.lifora.app.model.Plan
import com.lifora.app.model.Recurrence
import com.lifora.app.model.RepeatKind
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TimeUnit
import kotlin.math.ceil
import kotlin.math.floor

/** One time block on a day (minutes after midnight). */
data class Block(val taskId: String, val title: String, val date: String, val start: Int, val end: Int)

data class Clash(val date: String, val a: Block, val b: Block)

data class Slot(val date: String, val time: String)

/** kind: 'overlap' | 'packed' | 'nobreak' | 'deadlines' | 'overdue' */
data class HealthCause(val date: String, val text: String, val points: Int, val kind: String)

/** score: 0 = calm, 100 = chaos. level: 'good' | 'ok' | 'busy' | 'bad'. */
data class Health(val score: Int, val level: String, val label: String, val causes: List<HealthCause>, val overlaps: Int)

data class HealthLevel(val level: String, val label: String)

/**
 * Time blocks, clash checks and the schedule health meter, ported from src/lib/schedule.ts.
 * (Named ScheduleRules so it does not clash with model.Schedule.)
 */
object ScheduleRules {
    const val DEFAULT_DURATION = 60
    const val HABIT_DURATION = 30

    /** Prefix for block ids that come from habits, so they never collide with task ids. */
    const val HABIT_BLOCK = "habit:"

    /** How far ahead to look for clashes of a repeating task. */
    const val HORIZON_DAYS = 28

    /** Dates between from and to (inclusive) on which a habit is planned. */
    fun habitDates(h: Habit, from: String, to: String): List<String> {
        if (h.archived == true) return emptyList()
        val out = mutableListOf<String>()
        var d = if (from < h.createdAt) h.createdAt else from
        var g = 0
        while (d <= to && g < 800) {
            if (h.days.isNullOrEmpty() || h.days.contains(weekday(d))) out += d
            g++
            d = Dates.addDays(d, 1)
        }
        return out
    }

    /** Time blocks of a timed habit; untimed habits take no time on the calendar. */
    fun habitBlocks(h: Habit, from: String, to: String): List<Block> {
        if (h.time.isNullOrEmpty()) return emptyList()
        val start = toMin(h.time)
        val end = minOf(24 * 60, start + maxOf(5, h.durationMin ?: HABIT_DURATION))
        return habitDates(h, from, to).map { date -> Block(HABIT_BLOCK + h.id, h.name, date, start, end) }
    }

    /** 0 = Sunday ... 6 = Saturday. */
    fun weekday(date: String): Int = Dates.weekday(date)

    /** Next date of a recurrence after [date]. Handles weekday-only repeats (weekdays / weekends). */
    fun stepRecurrence(date: String, r: Recurrence): String {
        var next = Dates.addInterval(date, r.every, r.unit, r.anchorDay)
        if (!r.weekdays.isNullOrEmpty()) {
            var guard = 0
            while (!r.weekdays.contains(weekday(next)) && guard++ < 8) next = Dates.addDays(next, 1)
        }
        return next
    }

    /** As [stepRecurrence], without the dates the person took out ([Task.skips]). */
    fun stepRecurrence(date: String, r: Recurrence, skips: Map<String, Int>?): String {
        var next = stepRecurrence(date, r)
        if (skips.isNullOrEmpty()) return next
        var guard = 0
        while (next in skips && guard++ < skips.size) next = stepRecurrence(next, r)
        return next
    }

    fun repeatToRecurrence(k: String?): Recurrence? = when (k) {
        RepeatKind.DAILY -> Recurrence(1, TimeUnit.DAY, Anchor.SCHEDULE)
        RepeatKind.WEEKLY -> Recurrence(1, TimeUnit.WEEK, Anchor.SCHEDULE)
        RepeatKind.WEEKDAYS -> Recurrence(1, TimeUnit.DAY, Anchor.SCHEDULE, weekdays = listOf(1, 2, 3, 4, 5))
        RepeatKind.WEEKENDS -> Recurrence(1, TimeUnit.DAY, Anchor.SCHEDULE, weekdays = listOf(0, 6))
        else -> null
    }

    fun recurrenceToRepeat(r: Recurrence?): String {
        if (r == null) return RepeatKind.NONE
        if (r.weekdays?.size == 5) return RepeatKind.WEEKDAYS
        if (r.weekdays?.size == 2) return RepeatKind.WEEKENDS
        if (r.every == 1 && r.unit == TimeUnit.DAY) return RepeatKind.DAILY
        if (r.every == 1 && r.unit == TimeUnit.WEEK) return RepeatKind.WEEKLY
        return RepeatKind.NONE
    }

    /** The recurrence a plan task should have right now, from the plan's toggles. */
    fun planRecurrence(plan: Plan, t: Task): Recurrence? {
        if (plan.repeatsOn && !t.planRepeat.isNullOrEmpty() && t.planRepeat != RepeatKind.NONE) return repeatToRecurrence(t.planRepeat)
        if (plan.loop) return Recurrence(maxOf(1, plan.cycleDays), TimeUnit.DAY, Anchor.SCHEDULE)
        return null
    }

    fun toMin(hhmm: String): Int {
        val p = hhmm.split(':')
        val h = p.getOrNull(0)?.trim()?.toDoubleOrNull()?.toInt() ?: 0
        val m = p.getOrNull(1)?.trim()?.toDoubleOrNull()?.toInt() ?: 0
        return h * 60 + m
    }
    fun fromMin(n: Int): String = "${(n / 60).toString().padStart(2, '0')}:${(n % 60).toString().padStart(2, '0')}"

    /** "19:30" -> "7:30 PM", "07:00" -> "7 AM". */
    fun niceTime(hhmm: String?): String {
        if (hhmm.isNullOrEmpty()) return ""
        val n = toMin(hhmm)
        val h = n / 60
        val m = n % 60
        return "${((h + 11) % 12) + 1}${if (m != 0) ":" + m.toString().padStart(2, '0') else ""} ${if (h < 12) "AM" else "PM"}"
    }

    fun pausedPlanIds(st: State): Set<String> = st.plans.filter { it.paused }.map { it.id }.toSet()

    /** Dates on which a task happens between from and to (inclusive). */
    fun occurrences(dueDate: String?, recurrence: Recurrence?, from: String, to: String, max: Int = 400, skips: Map<String, Int>? = null): List<String> {
        if (dueDate.isNullOrEmpty()) return emptyList()
        if (recurrence == null) return if (dueDate >= from && dueDate <= to) listOf(dueDate) else emptyList()
        val out = mutableListOf<String>()
        var d: String = dueDate
        var guard = 0
        while (d <= to && guard++ < max) {
            if (d >= from) out += d
            d = stepRecurrence(d, recurrence, skips)
        }
        return out
    }
    fun occurrences(t: Task, from: String, to: String, max: Int = 400): List<String> = occurrences(t.dueDate, t.recurrence, from, to, max, t.skips)

    fun taskBlocks(t: Task, from: String, to: String, dflt: Int = DEFAULT_DURATION): List<Block> {
        if (t.dueTime.isNullOrEmpty()) return emptyList()
        val start = toMin(t.dueTime)
        val end = minOf(24 * 60, start + maxOf(5, t.durationMin ?: dflt))
        return occurrences(t, from, to).map { date -> Block(t.id, t.title, date, start, end) }
    }

    fun stateBlocks(st: State, from: String, to: String, exclude: Set<String>? = null): List<Block> {
        val paused = pausedPlanIds(st)
        val dflt = st.settings.defaultDurationMin ?: DEFAULT_DURATION
        val tasks = st.tasks
            .filter { t -> t.status == TaskStatus.ACTIVE && !(!t.planId.isNullOrEmpty() && t.planId in paused) && exclude?.contains(t.id) != true }
            .flatMap { taskBlocks(it, from, to, dflt) }
        // timed habits are busy time too, so clash checks and auto-plan keep clear of them
        val habits = st.habits.filter { exclude?.contains(HABIT_BLOCK + it.id) != true }.flatMap { habitBlocks(it, from, to) }
        return tasks + habits + DayTypes.blocks(st, from, to)
    }

    fun overlaps(a: Block, b: Block): Boolean = a.date == b.date && a.start < b.end && b.start < a.end

    fun findClashes(mine: List<Block>, others: List<Block>): List<Clash> {
        val byDate = others.groupBy { it.date }
        val out = mutableListOf<Clash>()
        for (a in mine) for (b in byDate[a.date].orEmpty()) if (b.taskId != a.taskId && overlaps(a, b) && !DayTypes.belongs(a, b)) out += Clash(a.date, a, b)
        return out
    }

    fun clashesForTask(st: State, t: Task, ref: String = Dates.today(), extra: List<Block> = emptyList()): List<Clash> {
        if (t.dueTime.isNullOrEmpty() || t.dueDate.isNullOrEmpty()) return emptyList()
        val from = if (t.dueDate < ref && t.recurrence != null) ref else t.dueDate
        val to = Dates.addDays(from, if (t.recurrence != null) HORIZON_DAYS else 0)
        val dflt = st.settings.defaultDurationMin ?: DEFAULT_DURATION
        val mine = taskBlocks(t, from, to, dflt)
        val others = stateBlocks(st, from, to, setOf(t.id)) + extra
        return findClashes(mine, others)
    }

    fun describeClash(c: Clash): String =
        "\u201C${c.b.title}\u201D ${niceTime(fromMin(c.b.start))}\u2013${niceTime(fromMin(c.b.end))} on ${Dates.nice(c.date)}"

    /**
     * The first time (15-minute steps, 6 AM-10 PM) on or after the task's slot where
     * none of its occurrences clash. Moves to later days if the day is full.
     */
    fun nextFreeSlot(st: State, t: Task, ref: String = Dates.today(), extra: List<Block> = emptyList()): Slot? {
        if (t.dueDate.isNullOrEmpty() || t.dueTime.isNullOrEmpty()) return null
        val dur = maxOf(5, t.durationMin ?: st.settings.defaultDurationMin ?: DEFAULT_DURATION)
        for (day in 0 until 14) {
            val date = Dates.addDays(t.dueDate, day)
            val first = if (day == 0) ceil(toMin(t.dueTime) / 15.0).toInt() * 15 else 6 * 60
            var m = first
            while (m + dur <= 22 * 60) {
                val cand = t.copy(dueDate = date, dueTime = fromMin(m))
                if (clashesForTask(st, cand, ref, extra).isEmpty()) return Slot(date, fromMin(m))
                m += 15
            }
        }
        return null
    }

    /* ---------- Schedule health meter ---------- */

    fun healthLevel(score: Int): HealthLevel = when {
        score < 15 -> HealthLevel("good", "Well organised")
        score < 40 -> HealthLevel("ok", "A little tight")
        score < 70 -> HealthLevel("busy", "Crowded")
        else -> HealthLevel("bad", "Overloaded")
    }

    private fun jsRound(x: Double): Double = floor(x + 0.5)

    /** Penalty points for one day of blocks plus that day's deadlines (titles). */
    fun dayPenalty(date: String, blocks: List<Block>, deadlines: List<String>): List<HealthCause> {
        val causes = mutableListOf<HealthCause>()
        val bs = blocks.sortedBy { it.start }
        for (i in bs.indices) for (j in i + 1 until bs.size) {
            if (overlaps(bs[i], bs[j]))
                causes += HealthCause(date, "${Dates.nice(date)}: \u201C${bs[i].title}\u201D overlaps \u201C${bs[j].title}\u201D (${niceTime(fromMin(bs[j].start))})", 30, "overlap")
        }
        // busy minutes (merge overlapping time so clashes aren't double-counted)
        var busy = 0
        var chainStart = -1
        var chainEnd = -1
        var longest = 0
        for (b in bs) {
            if (chainStart < 0 || b.start > chainEnd + 10) {
                if (chainStart >= 0) { busy += chainEnd - chainStart; longest = maxOf(longest, chainEnd - chainStart) }
                chainStart = b.start
                chainEnd = b.end
            } else chainEnd = maxOf(chainEnd, b.end)
        }
        if (chainStart >= 0) { busy += chainEnd - chainStart; longest = maxOf(longest, chainEnd - chainStart) }
        if (busy > 10 * 60) causes += HealthCause(date, "${Dates.nice(date)}: ${jsRound(busy / 60.0).toLong()} hours planned, very packed", 35, "packed")
        else if (busy > 8 * 60) causes += HealthCause(date, "${Dates.nice(date)}: ${jsRound(busy / 60.0).toLong()} hours planned", 20, "packed")
        if (longest >= 180) causes += HealthCause(date, "${Dates.nice(date)}: ${jsNumToString(jsRound(longest / 6.0) / 10)} hours back to back with no break", 15, "nobreak")
        if (deadlines.size >= 3) causes += HealthCause(date, "${Dates.nice(date)}: ${deadlines.size} deadlines on the same day", 10 * (deadlines.size - 2), "deadlines")
        return causes
    }

    fun scheduleHealth(st: State, from: String, to: String, ref: String = Dates.today()): Health {
        // a day at college is long, not badly planned
        val blocks = stateBlocks(st, from, to).filter { !it.taskId.startsWith(DayTypes.BUSY_BLOCK) }
        val paused = pausedPlanIds(st)
        val deadlinesByDay = LinkedHashMap<String, List<String>>()
        for (t in st.tasks) {
            if (t.status != TaskStatus.ACTIVE || t.deadline.isNullOrEmpty() || (!t.planId.isNullOrEmpty() && t.planId in paused)) continue
            val d = t.deadline.take(10)
            if (d >= from && d <= to) deadlinesByDay[d] = (deadlinesByDay[d] ?: emptyList()) + t.title
        }
        val days = Dates.diffDays(from, to) + 1
        val causes = mutableListOf<HealthCause>()
        val perDay = mutableListOf<Int>()
        for (i in 0 until days) {
            val date = Dates.addDays(from, i)
            val c = dayPenalty(date, blocks.filter { it.date == date }, deadlinesByDay[date].orEmpty())
            causes += c
            perDay += c.sumOf { it.points }
        }
        val overdue = st.tasks.count { t ->
            t.status == TaskStatus.ACTIVE && !(!t.planId.isNullOrEmpty() && t.planId in paused) && !effectiveDue(t).isNullOrEmpty() && effectiveDue(t)!! < ref
        }
        var overduePts = 0
        if (overdue > 0) {
            overduePts = minOf(20, overdue * 5)
            causes += HealthCause(ref, "$overdue overdue task${if (overdue > 1) "s" else ""} still open", overduePts, "overdue")
        }
        val max = (perDay.maxOrNull() ?: 0).coerceAtLeast(0)
        val avg = perDay.sum().toDouble() / maxOf(1, days)
        val base = if (days == 1) max.toDouble() else 0.6 * max + 0.4 * avg * minOf(days, 7) / 2
        val score = minOf(100.0, jsRound(base + overduePts)).toInt()
        val lvl = healthLevel(score)
        return Health(score, lvl.level, lvl.label, causes.sortedByDescending { it.points }, causes.count { it.kind == "overlap" })
    }

    /** The date a task is really due: its deadline when it has one, else its due date. */
    fun effectiveDue(dueDate: String?, deadline: String?): String? = if (!deadline.isNullOrEmpty()) deadline.take(10) else dueDate
    fun effectiveDue(t: Task): String? = effectiveDue(t.dueDate, t.deadline)

    /** '2026-12-14T23:00' -> '14 Dec, 11 PM' */
    fun niceStamp(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return if (s.length > 10) "${Dates.nice(s.take(10))}, ${niceTime(s.substring(11, minOf(16, s.length)))}" else Dates.nice(s)
    }
}
