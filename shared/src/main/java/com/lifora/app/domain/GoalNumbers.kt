package com.lifora.app.domain

import com.lifora.app.model.Goal
import com.lifora.app.model.GoalNumber
import com.lifora.app.model.State

/** The numbers of a goal, such as "Weight 72 kg, to 65" or "Longest run 3 of 5 km", and what was written down for them. */
object GoalNumbers {
    /** The newest number written down, or where it started. */
    fun now(n: GoalNumber): Double = last(n)?.second ?: n.start
    fun last(n: GoalNumber): Pair<String, Double>? = n.log.maxByOrNull { it.key }?.toPair()
    /** Oldest first. */
    fun entries(n: GoalNumber): List<Pair<String, Double>> = n.log.toList().sortedBy { it.first }

    /** From 0 to 1, also when the number has to go down. */
    fun part(n: GoalNumber): Double {
        val way = n.target - n.start
        if (way == 0.0) return if (now(n) == n.target) 1.0 else 0.0
        return ((now(n) - n.start) / way).coerceIn(0.0, 1.0)
    }

    /** At most two decimals: "72.5". */
    fun text(v: Double): String = jsNumToString(Math.round(v * 100) / 100.0)
    fun text(v: Double, n: GoalNumber): String = text(v) + n.unit?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it == "%") it else " $it" }.orEmpty()
    /** "3 of 5 km"; "72 kg, to 65 kg" when it has to go down. */
    fun line(n: GoalNumber): String = if (n.target < n.start) "${text(now(n), n)}, to ${text(n.target, n)}" else "${text(now(n))} of ${text(n.target, n)}"

    /** What somebody typed, or null. A comma is a decimal sign only where it cannot be one between thousands. */
    fun parse(s: String): Double? {
        val t = s.trim().replace(" ", "")
        val plain = if (',' in t && '.' !in t && t.count { it == ',' } == 1 && t.substringAfter(',').length != 3) t.replace(',', '.') else t.replace(",", "")
        return plain.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun change(st: State, goal: String, number: String, f: (GoalNumber) -> GoalNumber) =
        st.copy(goals = st.goals.map { g: Goal -> if (g.id == goal) g.copy(numbers = g.numbers?.map { if (it.id == number) f(it) else it }) else g })
    /** One number for a day; a second one on the same day takes the place of the first. */
    fun log(st: State, goal: String, number: String, date: String, value: Double): State = change(st, goal, number) { it.copy(log = it.log + (date to value)) }
    fun unlog(st: State, goal: String, number: String, date: String): State = change(st, goal, number) { it.copy(log = it.log - date) }
}
