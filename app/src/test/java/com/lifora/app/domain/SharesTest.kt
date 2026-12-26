package com.lifora.app.domain

import com.lifora.app.domain.Shares.Share
import org.junit.Assert.assertEquals
import org.junit.Test

class SharesTest {
    private fun rows(vararg n: Double) = n.mapIndexed { i, a -> Share("p$i", a) }

    @Test fun theChosenOnesHaveASliceAndTheRestGoesTogether() {
        val rows = (1..8).map { Shares.Share("c$it", it * 10.0, id = "c$it") }
        val s = Shares.splitChosen(rows, listOf("c1", "c3", "gone"))
        assertEquals(listOf("c3", "c1"), s.parts.map { it.name }); assertEquals(6, s.rest.size); assertEquals(320.0, s.restAmount, 0.0); assertEquals(100, s.percents.sum())
        assertEquals(Shares.CHOSEN, Shares.splitChosen(rows, rows.map { it.id!! }).parts.size)
        assertEquals(Shares.split(rows), Shares.splitChosen(rows, null)); assertEquals(Shares.split(rows), Shares.splitChosen(rows, emptyList()))
    }

    @Test fun largestFirstAndNothingWithoutAnAmount() {
        val s = Shares.split(rows(10.0, 0.0, 30.0, -5.0))
        assertEquals(listOf(30.0, 10.0), s.parts.map { it.amount })
        assertEquals(40.0, s.total, 0.0)
        assertEquals(listOf(75, 25), s.percents)
    }

    @Test fun sixPartsStaySixMoreShareTheLastSlice() {
        assertEquals(6 to 0, Shares.split(rows(6.0, 5.0, 4.0, 3.0, 2.0, 1.0)).let { it.parts.size to it.rest.size })
        val s = Shares.split(rows(7.0, 6.0, 5.0, 4.0, 3.0, 2.0, 1.0))
        assertEquals(5 to 2, s.parts.size to s.rest.size)
        assertEquals(3.0, s.amounts.last(), 0.0)
        assertEquals(28.0, s.total, 0.0)
    }

    @Test fun percentagesAddUpToAHundred() {
        assertEquals(listOf(34, 33, 33), Shares.percents(listOf(1.0, 1.0, 1.0)))
        assertEquals(100, Shares.percents(listOf(12.7, 3.1, 88.0, 0.2, 41.9, 7.7)).sum())
        assertEquals(listOf(0, 0), Shares.percents(listOf(0.0, 0.0)))
    }

    @Test fun aVerySmallPartIsNotNothing() {
        assertEquals("<1%", Shares.percentText(0, 3.0))
        assertEquals("34%", Shares.percentText(34, 3.0))
    }
}
