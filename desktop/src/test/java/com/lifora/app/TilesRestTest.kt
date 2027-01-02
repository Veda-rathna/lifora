package com.lifora.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** While the mouse holds a tile and rests, the page rests too: no tile may jump back and forth. */
class TilesRestTest {
    /** Where every text on the page is now. */
    private fun Shot.places(): String {
        val out = StringBuilder()
        Look(this).pieces { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.let { out.append(it.text).append('@').append(n.positionInRoot).append(' ') } }
        return out.toString()
    }

    private fun rests(width: Int, height: Int, tab: Tab, focus: String?, scrolled: Float, titles: List<String>) { var tried = 0; Shot(width, height).use { s ->
        s.onUi { s.app.go(tab, focus) }; s.settle()
        val restless = ArrayList<String>()
        for (title in titles) for ((toX, toY) in listOf(300 to height / 2, width * 2 / 3 to height * 2 / 3, 300 to height - 30)) {
            s.wheel(width / 2, height / 2, -300f)
            if (scrolled != 0f) s.wheel(width / 2, height / 2, scrolled)
            val a = Look(s).find(title)?.takeIf { it.center.y > 90 && it.center.y < height - 20 } ?: continue
            tried++
            s.drag(a.left.toInt() + 4, a.center.y.toInt(), toX, toY, hold = true)
            // the page may first scroll to its end, and the tiles need a moment to make room
            s.quick(50)
            val seen = (1..8).map { s.quick(1); s.places() }.toSet()
            if (seen.size > 1) restless += "$title to $toX,$toY"
            s.drag(toX, toY, a.left.toInt() + 4, a.center.y.toInt()); s.quick()
        }
        assertEquals("these never came to rest", emptyList<String>(), restless)
        assertTrue("too few tiles were found: $tried", tried >= 3)
    } }

    private val INSIGHTS = listOf("Time by area", "Trend", "Routines", "Estimates", "Most postponed")
    @Test fun insights() = rests(1000, 700, Tab.TRACK, "insights", 12f, INSIGHTS)
    // a page that ends with its tiles, however far one notch of the wheel goes (further on a Mac)
    @Test fun atTheEndOfThePage() = inMoney { rests(1000, 700, Tab.MONEY, "report", 3000f, listOf("Cash flow, last 6 months", "By category", "By type", "Biggest expenses")) }
}
