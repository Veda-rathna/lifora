package com.lifora.app.domain

import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import kotlin.math.max

/** A1: Insights. Looks back over a week, month or year: what got done, where the time went, how steady habits were. Ported from src/lib/insights.ts. */
object Insights {
    /** PeriodKind: 'week' | 'month' | 'year'. */
    data class Range(val from: String, val to: String, val label: String)

    private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private fun short(m: Int) = MONTHS[m - 1].take(3)
    private val DAY_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    private fun weekLabel(from: String, to: String): String {
        val (fy, fm, fd) = Dates.parse(from)
        val (ty, tm, td) = Dates.parse(to)
        if (fy != ty) return "$fd ${short(fm)} $fy \u2013 $td ${short(tm)} $ty"
        if (fm != tm) return "$fd ${short(fm)} \u2013 $td ${short(tm)}"
        return "$fd\u2013$td ${short(tm)}"
    }

    /** The week (Monday to Sunday), month or year that is `offset` periods away from the one holding `ref`. */
    fun periodRange(kind: String, ref: String, offset: Int = 0): Range {
        if (kind == "week") {
            val from = Dates.addDays(CalendarRules.weekStart(ref), offset * 7)
            val to = Dates.addDays(from, 6)
            return Range(from, to, weekLabel(from, to))
        }
        if (kind == "month") {
            val from = Dates.addMonths(ref.take(8) + "01", offset)
            val to = Dates.addDays(Dates.addMonths(from, 1), -1)
            val (y, m, _) = Dates.parse(from)
            return Range(from, to, "${MONTHS[m - 1]} $y")
        }
        val y = Dates.parse(ref).first + offset
        return Range(Dates.fmt(y, 1, 1), Dates.fmt(y, 12, 31), y.toString())
    }

    /** The period just before the one given. */
    fun prevRange(kind: String, ref: String, offset: Int = 0): Range = periodRange(kind, ref, offset - 1)

    data class TimeRow(val areaId: String?, val name: String, val color: String, val minutes: Int)
    data class GoalTime(val goalId: String, val name: String, val minutes: Int)
    data class PlanTime(val planId: String, val name: String, val minutes: Int)
    /** One point of the trend line. [ahead]: this day, week or month has not begun yet. */
    data class TrendPoint(val label: String, val done: Int, val habitRate: Double, val ahead: Boolean = false)
    data class TaskCounts(val done: Int, val onTime: Int, val postponed: Int, val missed: Int, val skipped: Int)
    data class HabitStats(val planned: Int, val done: Int, val rate: Double)
    data class GoalStats(val reached: Int, val stepsDone: Int)
    data class Postponed(val taskId: String, val title: String, val count: Int)
    data class Report(
        val tasks: TaskCounts,
        val focusMin: Int,
        val timeByArea: List<TimeRow>,
        val timeByGoal: List<GoalTime>,
        val timeByPlan: List<PlanTime>,
        val habits: HabitStats,
        val routines: HabitStats,
        val goals: GoalStats,
        val estimates: Estimates.EstimateStats,
        val mostPostponed: List<Postponed>,
        val trend: List<TrendPoint>,
    )

    private fun rate(done: Int, planned: Int): Double = if (planned != 0) minOf(1.0, done.toDouble() / planned) else 0.0
    private fun inRange(d: String, from: String, to: String) = d >= from && d <= to

    private fun doneIn(st: State, from: String, to: String): Int {
        var n = 0
        for (t in st.tasks) for (c in t.history) if (c.skipped != true && inRange(c.doneDate, from, to)) n++
        return n
    }

    private class Sub(val label: String, val from: String, val to: String)

    /** Sub-periods for the trend line: 7 days, the weeks of a month, or 12 months. */
    private fun subPeriods(from: String, to: String, days: Int): List<Sub> {
        if (days <= 8) return (0 until 7).map { i -> val d = Dates.addDays(from, i); Sub(DAY_SHORT[Dates.weekday(d)], d, d) }
        if (days <= 32) {
            val out = mutableListOf<Sub>()
            var s = from
            while (s <= to) {
                val end = Dates.addDays(CalendarRules.weekStart(s), 6)
                val (_, sm, sd) = Dates.parse(s)
                out += Sub("$sd ${short(sm)}", s, if (end < to) end else to)
                s = Dates.addDays(CalendarRules.weekStart(s), 7)
            }
            return out
        }
        return (0 until 12).map { i ->
            val f = Dates.addMonths(from, i)
            Sub(short(Dates.parse(f).second), f, Dates.addDays(Dates.addMonths(f, 1), -1))
        }
    }

    fun insights(st: State, from: String, to: String, ref: String = Dates.today()): Report {
        val paused = ScheduleRules.pausedPlanIds(st)
        val dflt = st.settings.defaultDurationMin ?: 60
        val taskById = st.tasks.associateBy { it.id }

        var done = 0; var onTime = 0; var missed = 0; var skipped = 0
        var routPlanned = 0; var routDone = 0; var stepsDone = 0
        val areaMin = LinkedHashMap<String, Int>()
        val goalMin = LinkedHashMap<String, Int>()
        val planMin = LinkedHashMap<String, Int>()
        fun add(m: MutableMap<String, Int>, k: String, n: Int) { m[k] = (m[k] ?: 0) + n }
        var focusMin = 0
        fun credit(min: Int, areaId: String?, goalId: String?, planId: String?) {
            add(areaMin, areaId ?: "", min)
            if (!goalId.isNullOrEmpty()) add(goalMin, goalId, min)
            if (!planId.isNullOrEmpty()) add(planMin, planId, min)
        }

        for (t in st.tasks) {
            for (c in t.history) {
                if (inRange(c.dueDate, from, to)) {
                    if (c.skipped == true) skipped++
                    else if (t.recurrence != null) routDone++
                    if (t.recurrence != null) routPlanned++
                    missed += c.missed ?: 0
                }
                if (c.skipped != true && inRange(c.doneDate, from, to)) {
                    done++
                    if (c.doneDate <= c.dueDate) onTime++
                    if (!t.goalId.isNullOrEmpty()) stepsDone++
                    if (!t.dueTime.isNullOrEmpty()) credit(t.durationMin ?: dflt, t.areaId, t.goalId, t.planId)
                }
            }
            if (t.status != TaskStatus.ACTIVE || (!t.planId.isNullOrEmpty() && t.planId in paused)) continue
            if (t.recurrence != null) routPlanned += ScheduleRules.occurrences(t, from, if (to < ref) to else ref).size
            else if (!t.dueDate.isNullOrEmpty() && t.someday != true && inRange(t.dueDate, from, to) && t.dueDate < ref) missed++
        }

        for (s in st.focusSessions) {
            if (!inRange(LocalDay.of(s.start), from, to)) continue
            focusMin += s.minutes
            val t = if (!s.taskId.isNullOrEmpty()) taskById[s.taskId] else null
            credit(s.minutes, s.areaId ?: t?.areaId, t?.goalId, t?.planId)
        }

        val areaName = st.lifeAreas.associateBy { it.id }
        val timeByArea = areaMin.entries.map { (k, minutes) ->
            val a = if (k.isNotEmpty()) areaName[k] else null
            TimeRow(a?.id, a?.name ?: "No area", a?.color ?: "#7f7f7f", minutes)
        }.filter { it.minutes > 0 }.sortedByDescending { it.minutes }
        // unknown area ids fold into "No area"
        val merged = mutableListOf<TimeRow>()
        for (r in timeByArea) {
            val idx = if (r.areaId == null) merged.indexOfFirst { it.areaId == null } else -1
            if (idx >= 0) merged[idx] = merged[idx].copy(minutes = merged[idx].minutes + r.minutes) else merged += r
        }
        val mergedSorted = merged.sortedByDescending { it.minutes }

        val goalName = st.goals.associate { it.id to it.name }
        val planName = st.plans.associate { it.id to it.name }
        val timeByGoal = goalMin.entries.filter { it.key in goalName }.map { GoalTime(it.key, goalName[it.key]!!, it.value) }
            .filter { it.minutes > 0 }.sortedByDescending { it.minutes }
        val timeByPlan = planMin.entries.filter { it.key in planName }.map { PlanTime(it.key, planName[it.key]!!, it.value) }
            .filter { it.minutes > 0 }.sortedByDescending { it.minutes }

        val hr = Habits.habitRate(st.habits, from, to, ref)
        val counts = LinkedHashMap<String, Int>()
        for (t in st.tasks) for (p in t.pushes ?: emptyList()) if (inRange(p.at.take(10), from, to)) add(counts, t.id, 1)
        val mostPostponed = counts.entries.map { Postponed(it.key, taskById[it.key]?.title ?: "", it.value) }
            .sortedWith { a, b -> if (a.count != b.count) b.count - a.count else JsCompat.localeCompare(a.title, b.title) }.take(5)

        val days = Dates.diffDays(from, to) + 1
        val trend = subPeriods(from, to, days).map { p ->
            val h = Habits.habitRate(st.habits, p.from, p.to, ref)
            TrendPoint(p.label, doneIn(st, p.from, p.to), rate(h.done, h.planned), ahead = p.from > ref)
        }

        return Report(
            tasks = TaskCounts(done, onTime, Pushes.pushesIn(st.tasks, from, to), missed, skipped),
            focusMin = focusMin,
            timeByArea = mergedSorted, timeByGoal = timeByGoal, timeByPlan = timeByPlan,
            habits = HabitStats(hr.planned, hr.done, rate(hr.done, hr.planned)),
            routines = HabitStats(routPlanned, routDone, rate(routDone, routPlanned)),
            goals = GoalStats(st.goals.count { it.done == true && !it.doneAt.isNullOrEmpty() && inRange(it.doneAt, from, to) }, stepsDone),
            estimates = Estimates.estimateStats(st, from, to),
            mostPostponed = mostPostponed, trend = trend,
        )
    }

    /** The headline numbers of the period, each with its change from the period before; blank when there is nothing to compare. */
    data class Changes(val done: String, val onTime: String, val postponed: String, val habits: String, val goals: String, val focus: String)

    /** "80%" */
    fun percent(rate: Double): String = "${JsCompat.round(rate * 100)}%"

    fun onTimeRate(r: Report): Double = if (r.tasks.done > 0) r.tasks.onTime.toDouble() / r.tasks.done else 0.0

    /** The difference in percent of the number before, and that number: "+33%, was 60%". From zero there is no percentage: "Was 0". */
    fun change(now: Int, before: Int, was: String): String {
        if (now == before) return "Same as before"
        val p = if (before == 0) 0 else JsCompat.round((now - before) * 100.0 / before).toInt()
        return if (p == 0) "Was $was" else "${if (p > 0) "+" else "\u2212"}${Math.abs(p)}%, was $was"
    }

    /** [length] writes minutes the way the page does. */
    fun changes(cur: Report, prev: Report, length: (Int) -> String): Changes {
        val any = prev.tasks.done > 0 || prev.focusMin > 0 || prev.habits.planned > 0
        fun count(now: Int, before: Int) = if (any) change(now, before, "$before") else ""
        fun rate(now: Double, before: Double, both: Boolean) = if (both) change(JsCompat.round(now * 100).toInt(), JsCompat.round(before * 100).toInt(), percent(before)) else ""
        return Changes(
            done = count(cur.tasks.done, prev.tasks.done),
            onTime = rate(onTimeRate(cur), onTimeRate(prev), cur.tasks.done > 0 && prev.tasks.done > 0),
            postponed = count(cur.tasks.postponed, prev.tasks.postponed),
            habits = rate(cur.habits.rate, prev.habits.rate, cur.habits.planned > 0 && prev.habits.planned > 0),
            goals = count(cur.goals.reached, prev.goals.reached),
            focus = if (any && (cur.focusMin > 0 || prev.focusMin > 0)) change(cur.focusMin, prev.focusMin, length(prev.focusMin)) else "",
        )
    }
}
