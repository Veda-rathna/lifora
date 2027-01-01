package com.lifora.app.domain

import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.Goal
import com.lifora.app.model.State
import com.lifora.app.model.TopItem
import com.lifora.app.model.TopList
import com.lifora.app.model.Wish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bucket list and the top lists. */
class ListsTest {
    private val books = TopList("l", "Books", 5, listOf(TopItem("a", "A", 1), TopItem("b", "B", 2), TopItem("c", "C", 3)))

    @Test fun eachLineIsAWish() = assertEquals(listOf("Learn to swim", "See snow"), Wishes.names("  Learn to swim\n\n See snow \n"))

    @Test fun aWishFollowsTheGoalItBecame() {
        val st = State(goals = listOf(Goal("g", "Japan", "")), bucket = listOf(Wish("w", "Japan", goalId = "g"), Wish("x", "Swim"), Wish("y", "Old", goalId = "g", doneAt = "2020-01-01")))
        val done = Wishes.withGoal(st, "g", true, "2026-12-18")
        assertEquals(listOf("2026-12-18", null, "2020-01-01"), done.bucket.map { it.doneAt })
        assertEquals(listOf("y", "w").toSet(), Wishes.done(done).map { it.id }.toSet()); assertEquals("w", Wishes.done(done)[0].id)
        assertNull(Wishes.withGoal(done, "g", false).bucket[0].doneAt)
        assertEquals(listOf(null, null, null), Wishes.withoutGoal(st, "g").bucket.map { it.goalId })
        assertSame(st, Wishes.withGoal(st, "other", true))
    }

    @Test fun emptyLinesGoAndTheOthersMoveUp() {
        val l = TopLists.fromForm(books.copy(name = " Books "), listOf(books.items[2], TopItem("n", "  "), books.items[0]))
        assertEquals("Books", l.name); assertEquals(listOf("c" to 1, "a" to 2), l.items.map { it.id to it.rank })
        assertEquals("nothing is lost in a shorter list", 3, TopLists.lines(books.copy(size = 3).let { it.copy(size = 2) }))
    }

    /** One device changed the order, the other added a book: both are kept. */
    @Test fun twoDevicesKeepTheOrder() {
        fun st(l: TopList) = State(topLists = listOf(l)).toJson()
        val moved = TopLists.fromForm(books, listOf(books.items[2], books.items[0], books.items[1]))
        val merged = StateMerge.copies(st(books), st(moved), st(books.copy(items = books.items + TopItem("d", "D", 4)))).toState().topLists.single()
        assertEquals(listOf("C", "A", "B", "D"), TopLists.ranked(merged).map { it.name })
    }

    /** What was planned for this year and not done comes along into the next one. */
    @Test fun thisYearOrSomeday() {
        try {
            Dates.clock = { java.time.LocalDate.of(2026, 12, 18) }
            val w = Wishes.plan(Wish("w", "Swim"), true); val x = Wish("x", "Snow")
            assertEquals(2026, w.year); assertEquals(listOf("This year" to listOf(w), "Someday" to listOf(x)), Wishes.groups(State(bucket = listOf(x, w))))
            Dates.clock = { java.time.LocalDate.of(2027, 1, 1) }
            assertEquals(listOf("This year" to listOf(w)), Wishes.groups(State(bucket = listOf(w)))); assertSame(w, Wishes.plan(w, true)); assertNull(Wishes.plan(w, false).year)
        } finally { Dates.clock = { java.time.LocalDate.now() } }
    }

    /** A photo of a wish is sent to Drive and kept; its cost follows the main currency. */
    @Test fun photosAndCost() {
        val st = State(bucket = listOf(Wish("w", "Trek", cost = 1000.0, attachments = listOf(com.lifora.app.model.Attachment("p", "peak.jpg", "image/jpeg", 9, "2026-12-18")))))
        assertEquals(setOf("p"), com.lifora.app.data.DriveFiles.ids(st))
        assertEquals(10.0, Foreigns.convert(st, if (st.settings.currency == "USD") "EUR" else "USD", .01).bucket[0].cost!!, 0.0)
    }

    @Test fun theyAreFoundExportedAndCounted() {
        val st = State(bucket = listOf(Wish("w", "See the northern lights")), topLists = listOf(books))
        assertEquals("w", Search.searchAll(st, "northern").single().focus); assertEquals("l", Search.searchAll(st, "books").single().focus)
        assertEquals(listOf("Bucket list", "Top lists"), ExportData.sheets(st).map { it.name }); assertEquals(2, Guide.entries(st))
    }

    @Test fun theSampleGoesAway() {
        val s = Sample.sampleState()
        assertTrue(s.bucket.isNotEmpty() && s.topLists.isNotEmpty())
        val mine = Wish("mine", "Mine", goalId = s.goals[0].id)
        val left = Sample.remove(s.copy(bucket = s.bucket + mine))
        assertEquals(listOf(mine.copy(goalId = null)), left.bucket); assertEquals(emptyList<TopList>(), left.topLists)
    }
}
