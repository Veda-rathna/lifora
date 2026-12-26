package com.lifora.app.domain

/** Tiles in the person's own order: which one stands where, and where one that is being moved wants to go. No drawing here (ui/components/MoveWall.kt). */
object Arrange {
    /**
     * [usual] in the order [saved] by the person. What was never moved keeps its place in front of the tile it usually stands before; a new one at the end stays at the end.
     */
    fun order(saved: List<String>, usual: List<String>): List<String> {
        if (saved.isEmpty()) return usual
        val here = usual.toSet()
        val out = saved.filter { it in here }.distinct().toMutableList()
        val known = out.toSet()
        for (i in usual.indices.reversed()) if (usual[i] !in known) out.add(usual.getOrNull(i + 1)?.let { out.indexOf(it) } ?: out.size, usual[i])
        return out
    }

    /** What to save when [shown] is the new order on the page: tiles that are not shown just now keep their places. */
    fun merged(saved: List<String>, shown: List<String>): List<String> {
        val now = shown.toSet()
        val next = shown.iterator()
        return saved.distinct().map { if (it in now) next.next() else it } + next.asSequence()
    }

    class Spot(val x: Int, val y: Int)

    /**
     * Where tiles of these [heights] stand, all [width] wide. In [lines] each line starts below the tallest one before it; otherwise every tile goes where the wall is lowest,
     * so no holes are left, and the first ones still stand on top. Returns the spots and the height of the whole.
     */
    fun spots(heights: List<Int>, width: Int, columns: Int, across: Int, down: Int, lines: Boolean): Pair<List<Spot>, Int> {
        val low = IntArray(columns.coerceAtLeast(1))
        var n = 0
        val at = heights.map { h ->
            val col = if (lines) {
                if (n % low.size == 0) low.fill(low.max())
                n % low.size
            } else low.indices.first { low[it] <= low.min() + across } // a few pixels lower is not worth a jump to another column
            Spot(col * (width + across), low[col]).also { if (h > 0) { low[col] += h + down; n++ } }
        }
        return at to (low.max() - down).coerceAtLeast(0)
    }

    /**
     * The order in which [held] stands nearest to ([x], [y]), when [spotOf] tells where it would stand in an order. A new place must be nearer by [slack], so that
     * nothing jumps back and forth while the finger rests between two places. Of places as near as each other it takes the one with the fewest tiles moving.
     */
    fun nearest(order: List<String>, held: String, x: Float, y: Float, slack: Float, spotOf: (List<String>) -> Spot): List<String> {
        fun far(o: List<String>) = spotOf(o).let { kotlin.math.hypot(it.x - x, it.y - y) }
        val rest = order - held
        var best = order
        var least = far(order) - slack
        val was = order.indexOf(held)
        for (i in (0..rest.size).sortedBy { kotlin.math.abs(it - was) }) {
            val o = rest.take(i) + held + rest.drop(i)
            val d = far(o)
            if (o != order && d < least) { best = o; least = d }
        }
        return best
    }
}
