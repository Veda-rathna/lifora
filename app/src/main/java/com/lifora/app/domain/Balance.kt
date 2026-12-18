package com.lifora.app.domain

import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import kotlin.math.max
import kotlin.math.min

/** L2/L3: life balance. How much attention each life area got lately, and which one is being neglected. Ported from src/lib/balance.ts. */
object Balance {
    data class TaskPart(val due: Int, val onTime: Int)
    data class HabitPart(val planned: Int, val done: Int)
    data class GoalPart(val avgPct: Double, val count: Int)
    data class BalanceParts(val tasks: TaskPart, val habits: HabitPart, val goals: GoalPart)
    data class AreaBalance(
        val id: String,
        val name: String,
        val color: String,
        val score: Int?,
        val parts: BalanceParts,
        val lastActivity: String? = null,
        val daysSince: Int? = null,
        val neglected: Boolean,
    )
    data class NudgeArea(val areaId: String, val name: String, val days: Int)
    data class MonthScore(val month: String, val score: Int?)
    data class AreaHistory(val id: String, val name: String, val color: String, val points: List<MonthScore>)

    const val NEGLECT_DAYS = 14
    private const val W_TASKS = 0.5
    private const val W_HABITS = 0.25
    private const val W_GOALS = 0.25

    private fun partsFor(st: State, areaId: String, from: String, to: String, ref: String): BalanceParts {
        var due = 0
        var onTime = 0
        for (t in st.tasks) {
            if (t.areaId != areaId || t.status == TaskStatus.ARCHIVED) continue
            for (c in t.history) {
                if (c.skipped == true || c.dueDate < from || c.dueDate > to) continue
                due += 1 + (c.missed ?: 0)
                if (c.doneDate <= c.dueDate) onTime++
            }
            val dd = t.dueDate
            if (t.status == TaskStatus.ACTIVE && t.someday != true && !dd.isNullOrEmpty() && dd >= from && dd <= to && dd < ref) due++
        }
        var planned = 0
        var done = 0
        for (h in st.habits) {
            if (h.areaId != areaId || h.archived == true) continue
            var d = from
            while (d <= to) {
                if (!(d < h.createdAt || !plannedOn(h, d))) {
                    planned++
                    if (doneOn(h, d)) done++
                }
                d = Dates.addDays(d, 1)
            }
        }
        val goals = st.goals.filter { it.areaId == areaId && it.done != true && it.createdAt <= to }
        val avgPct = if (goals.isNotEmpty()) goals.fold(0.0) { n, g -> n + Goals.goalProgress(st, g, to).overall } / goals.size else 0.0
        return BalanceParts(TaskPart(due, onTime), HabitPart(planned, done), GoalPart(avgPct, goals.size))
    }

    /** 0-100, or null when nothing to measure. Weights renormalised over the parts that have data. */
    fun scoreOf(p: BalanceParts): Int? {
        var sum = 0.0
        var w = 0.0
        if (p.tasks.due > 0) { sum += W_TASKS * (p.tasks.onTime.toDouble() / p.tasks.due); w += W_TASKS }
        if (p.habits.planned > 0) { sum += W_HABITS * (p.habits.done.toDouble() / p.habits.planned); w += W_HABITS }
        if (p.goals.count > 0) { sum += W_GOALS * min(1.0, p.goals.avgPct); w += W_GOALS }
        return if (w != 0.0) JsCompat.round((sum / w) * 100).toInt() else null
    }

    private fun lastActivityOf(st: State, areaId: String): String? {
        var last = ""
        fun bump(d: String?) { if (!d.isNullOrEmpty() && d > last) last = d }
        for (t in st.tasks) if (t.areaId == areaId) for (c in t.history) if (c.skipped != true) bump(c.doneDate)
        for (h in st.habits) if (h.areaId == areaId) for ((d, n) in h.log) if (n > 0) bump(d)
        for (f in st.focusSessions) if (f.areaId == areaId) bump(LocalDay.of(f.start))
        return last.ifEmpty { null }
    }

    private fun hasOpenItems(st: State, areaId: String, before: String? = null): Boolean {
        fun old(c: String?): Boolean = before == null || (!c.isNullOrEmpty() && c.take(10) <= before)
        return st.tasks.any { it.areaId == areaId && it.status == TaskStatus.ACTIVE && old(it.createdAt) } ||
            st.habits.any { it.areaId == areaId && it.archived != true && old(it.createdAt) } ||
            st.goals.any { it.areaId == areaId && it.done != true && old(it.createdAt) }
    }

    fun areaBalance(st: State, ref: String = Dates.today(), days: Int = 30): List<AreaBalance> {
        val from = Dates.addDays(ref, -(days - 1))
        return Areas.visibleAreas(st).map { a ->
            val parts = partsFor(st, a.id, from, ref, ref)
            val lastActivity = lastActivityOf(st, a.id)
            val daysSince = lastActivity?.let { max(0, Dates.diffDays(it, ref)) }
            val neglected = if (daysSince != null) daysSince >= NEGLECT_DAYS else hasOpenItems(st, a.id, Dates.addDays(ref, -NEGLECT_DAYS))
            AreaBalance(a.id, a.name, a.color, scoreOf(parts), parts, lastActivity, daysSince, neglected)
        }
    }

    /** Monthly scores per area for the last `months` calendar months (oldest first). */
    fun balanceHistory(st: State, ref: String = Dates.today(), months: Int = 6): List<AreaHistory> {
        class Span(val month: String, val first: String, val last: String)
        val spans = (0 until months).map { i ->
            val first = Dates.addMonths(ref.take(8) + "01", -(months - 1 - i))
            val last = if (i == months - 1) ref else Dates.addDays(Dates.addMonths(first, 1), -1)
            Span(Dates.monthKey(first), first, last)
        }
        return Areas.visibleAreas(st).map { a ->
            AreaHistory(a.id, a.name, a.color, spans.map { s -> MonthScore(s.month, scoreOf(partsFor(st, a.id, s.first, s.last, ref))) })
        }
    }

    /** L3: the one most neglected area that still has open items. */
    fun nudgeArea(st: State, ref: String = Dates.today()): NudgeArea? {
        if (st.settings.areaNudge == false) return null
        val cands = areaBalance(st, ref).filter { it.neglected && hasOpenItems(st, it.id) }
        if (cands.isEmpty()) return null
        // longest quiet first; areas never touched rank above all
        fun key(b: AreaBalance): Int = b.daysSince ?: 100000
        val b = cands.sortedWith { x, y ->
            val c = key(y) - key(x)
            if (c != 0) c else (x.score ?: 101) - (y.score ?: 101)
        }[0]
        return NudgeArea(b.id, b.name, b.daysSince ?: 0)
    }

    // TODO(merge): use Habits
    private fun plannedOn(h: Habit, d: String): Boolean = h.days.isNullOrEmpty() || h.days.contains(Dates.weekday(d))

    // TODO(merge): use Habits
    private fun countOn(h: Habit, d: String): Int = h.log[d] ?: 0

    // TODO(merge): use Habits
    private fun doneOn(h: Habit, d: String): Boolean = countOn(h, d) >= max(1, h.target)
}
