package com.lifora.app.domain

/** How a sum splits into parts, for the donut charts: what gets a slice of its own, what goes together, and percentages that add up. */
object Shares {
    /** How many categories a person can choose for the spending charts; everything else is the sixth slice. */
    const val CHOSEN = 5

    /** One part of a sum. [color] is what the person gave it ("#8c564b"), or null for a colour of the chart's own. [id]: of a category. */
    data class Share(val name: String, val amount: Double, val color: String? = null, val id: String? = null)

    /** [parts] have a slice each, the largest first; [rest] share the last slice. */
    data class Split(val parts: List<Share>, val rest: List<Share>) {
        val restAmount = roundMoney(rest.sumOf { it.amount })
        val total = roundMoney(parts.sumOf { it.amount } + restAmount)
        /** The slices round the ring, the rest as the last one. */
        val amounts: List<Double> = parts.map { it.amount } + if (rest.isEmpty()) emptyList() else listOf(restAmount)
        val percents: List<Int> = percents(amounts)
    }

    /** At most [most] slices, or nobody could tell them apart. Parts of nothing or less have no place in a ring. */
    fun split(rows: List<Share>, most: Int = 6): Split {
        val all = rows.filter { it.amount > 0 }.sortedByDescending { it.amount }
        return if (all.size <= most) Split(all, emptyList()) else Split(all.take(most - 1), all.drop(most - 1))
    }

    /** The parts the person chose, by their ids, and all others together. Nothing chosen: as [split]. */
    fun splitChosen(rows: List<Share>, chosen: List<String>?): Split {
        if (chosen.isNullOrEmpty()) return split(rows)
        val ids = chosen.take(CHOSEN)
        val (own, rest) = rows.filter { it.amount > 0 }.sortedByDescending { it.amount }.partition { it.id in ids }
        return Split(own, rest)
    }

    /** Whole percentages that add up to 100: the ones that lost the most by rounding down get the points that are left. */
    fun percents(amounts: List<Double>): List<Int> {
        val total = amounts.sum()
        if (total <= 0) return amounts.map { 0 }
        val exact = amounts.map { it / total * 100 }
        val out = exact.map { it.toInt() }.toMutableList()
        exact.indices.sortedByDescending { exact[it] - out[it] }.take(100 - out.sum()).forEach { out[it]++ }
        return out
    }

    /** "34%", and "<1%" for a part too small to count. */
    fun percentText(percent: Int, amount: Double): String = if (percent == 0 && amount > 0) "<1%" else "$percent%"
}
