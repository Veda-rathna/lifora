package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ArrangeTest {
    private fun s(t: String) = t.map { it.toString() }

    @Test fun theUsualOrderUntilSomethingIsMoved() = assertEquals(s("abc"), Arrange.order(emptyList(), s("abc")))
    @Test fun theSavedOrderWins() = assertEquals(s("cab"), Arrange.order(s("cab"), s("abc")))
    @Test fun goneTilesAreLeftOut() = assertEquals(s("ca"), Arrange.order(s("cxa"), s("ac")))
    @Test fun aNewOneAtTheEndStaysThere() = assertEquals(s("cabn"), Arrange.order(s("cab"), s("abcn")))
    @Test fun aNewOneInTheMiddleStandsBeforeTheSameTile() = assertEquals(s("cnmab"), Arrange.order(s("cab"), s("nmabc")))
    @Test fun hiddenTilesKeepTheirPlace() = assertEquals(s("bxa"), Arrange.merged(s("axb"), s("ba")))
    @Test fun newTilesAreSaved() = assertEquals(s("anb"), Arrange.merged(s("ab"), s("anb")))

    private fun at(heights: List<Int>, columns: Int, lines: Boolean) = Arrange.spots(heights, 100, columns, 10, 10, lines).let { (l, h) -> l.map { it.x to it.y } to h }

    @Test fun oneBelowTheOther() = assertEquals(listOf(0 to 0, 0 to 60, 0 to 60) to 90, at(listOf(50, 0, 30), 1, false))
    @Test fun aWallHasNoHoles() = assertEquals(listOf(0 to 0, 110 to 0, 110 to 40) to 100, at(listOf(100, 30, 20), 2, false))
    @Test fun linesStartTogether() = assertEquals(listOf(0 to 0, 110 to 0, 0 to 110) to 130, at(listOf(100, 30, 20), 2, true))

    @Test fun theNearestPlaceWithoutJumpingBack() {
        val heights = mapOf("a" to 40, "b" to 200, "c" to 40)
        fun near(o: List<String>, y: Float) = Arrange.nearest(o, "a", 0f, y, 6f) { n -> Arrange.spots(n.map { heights.getValue(it) }, 100, 1, 10, 10, false).first[n.indexOf("a")] }
        assertEquals(s("abc"), near(s("abc"), 100f))
        assertEquals(s("bac"), near(s("abc"), 120f))
        assertEquals("resting on the line changes nothing", s("bac"), near(s("bac"), 104f))
        assertEquals(s("bca"), near(s("bac"), 250f))
    }
}
