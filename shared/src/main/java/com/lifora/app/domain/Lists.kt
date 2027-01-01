package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.TopItem
import com.lifora.app.model.TopList
import com.lifora.app.model.Wish

/** The bucket list: what the person wants to do one day. A wish can become a goal; the two are then ticked together. */
object Wishes {
    fun open(st: State): List<Wish> = st.bucket.filter { it.doneAt.isNullOrEmpty() }
    /** What is not done, this year's first. One that was meant for an earlier year is still waiting, so it comes along. Empty groups are left out. */
    fun groups(st: State): List<Pair<String, List<Wish>>> = open(st).partition { thisYear(it) }.let { (now, later) -> listOf(THIS_YEAR to now, SOMEDAY to later) }.filter { it.second.isNotEmpty() }
    fun thisYear(w: Wish): Boolean = w.year != null && w.year <= Dates.clock().year
    fun plan(w: Wish, now: Boolean): Wish = if (now == thisYear(w)) w else w.copy(year = if (now) Dates.clock().year else null)
    const val THIS_YEAR = "This year"
    const val SOMEDAY = "Someday"

    /** The last one done first. */
    fun done(st: State): List<Wish> = st.bucket.filter { !it.doneAt.isNullOrEmpty() }.sortedByDescending { it.doneAt }

    /** One wish for each line that says something, so a whole list can be written or pasted at once. */
    fun names(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun tick(w: Wish, on: Boolean, ref: String = Dates.today()): Wish = w.copy(doneAt = if (on) ref else null)

    /** Goal [goalId] was reached, or opened again: so was the wish it came from. A day that is already written down stays. */
    fun withGoal(st: State, goalId: String, done: Boolean, ref: String = Dates.today()): State =
        if (st.bucket.none { it.goalId == goalId }) st
        else st.copy(bucket = st.bucket.map { if (it.goalId != goalId) it else if (!done) it.copy(doneAt = null) else if (it.doneAt.isNullOrEmpty()) tick(it, true, ref) else it })

    /** The goal is gone; the wish stays. */
    fun withoutGoal(st: State, goalId: String): State =
        if (st.bucket.none { it.goalId == goalId }) st else st.copy(bucket = st.bucket.map { if (it.goalId == goalId) it.copy(goalId = null) else it })
}

/** Short lists in an order: the top 5 books, places, or what matters most this year. */
object TopLists {
    val SIZES = listOf(3, 5, 10)
    /** Ready names for a new list. */
    val IDEAS = listOf("Priorities this year", "Books", "Films", "Places to visit")

    /** In their order. It is a number on each item and not the order they are saved in, which two devices that changed the list would not keep. */
    fun ranked(l: TopList): List<TopItem> = l.items.sortedWith(compareBy({ it.rank }, { it.id }))

    /** How many lines the form shows: room for all that is there, also when the list was made shorter. */
    fun lines(l: TopList): Int = maxOf(l.size, l.items.size)

    /** What the form saves: empty lines go, the others move up. */
    fun fromForm(l: TopList, lines: List<TopItem>): TopList =
        l.copy(name = l.name.trim(), items = lines.map { it.copy(name = it.name.trim()) }.filter { it.name.isNotEmpty() }.mapIndexed { i, x -> x.copy(rank = i + 1) })
}
