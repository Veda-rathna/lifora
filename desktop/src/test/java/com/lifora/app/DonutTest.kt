package com.lifora.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Sample
import com.lifora.app.ui.shell.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The donut charts of the Money pages, in a wide and in a small window. Pictures: build/shots/donut-*. */
class DonutTest {
    @get:org.junit.Rule val money = InMoney()
    // a day late in a month: on the 1st the sample has no expense in "this month", and there is nothing to draw
    init { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun back() { Dates.clock = { LocalDate.now() } }

    private val sample = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
    private val charts = mapOf(
        "expenses" to "By category", "report" to "By type", "bills" to "What costs most", "income" to "Where it came from",
        "received" to "By kind", "accounts" to "Where your money is", "networth" to "What you own", "goals" to "Saved by goal", "trading" to "What you hold",
    )

    private fun shows(w: Int) = Shot(w, 2000, 1f, sample).use { s ->
        val look = Look(s)
        for ((view, title) in charts) {
            s.onUi { s.app.go(Tab.MONEY, view) }; s.quick(16); s.save("donut-$w-$view")
            val words = look.words()
            assertTrue("$view in a window of $w: $words", words.any { title in it })
        }
    }

    private fun said(s: Shot): String { val all = StringBuilder(); Look(s).pieces { n -> n.config.getOrNull(SemanticsProperties.Text)?.forEach { all.append(it.text).append('|') } }; return all.toString() }

    /** The ring says the whole; with the mouse on a slice it says how much of the whole that slice is, and the whole again when the mouse is gone. */
    @Test fun theMouseAsksASlice() = Shot(1600, 1200, 1f, sample).use { s ->
        s.onUi { s.app.go(Tab.MONEY, "expenses") }; s.quick(16)
        val spent = Look(s).find("Spent")!!
        assertTrue("|Spent|" in said(s))
        // a point on the ring just right of its top: the largest slice begins there
        s.move(spent.center.x.toInt() + 20, spent.center.y.toInt() - 58); s.save("donut-mouse")
        assertFalse(said(s), "|Spent|" in said(s))
        s.move(spent.center.x.toInt() + 600, spent.center.y.toInt() + 500)
        assertTrue("|Spent|" in said(s))
    }

    /** What has no slice of its own is still there, one press away. */
    @Test fun theOthersUnfold() = Shot(1600, 1200, 1f, sample).use { s ->
        s.onUi { s.app.go(Tab.MONEY, "expenses") }; s.quick(16)
        val before = said(s).split('|').count { it == "Shopping" }
        val others = Look(s).buttons().first { " others" in it.name }
        s.click(others.box.center.x.toInt(), others.box.center.y.toInt()); s.save("donut-others")
        assertEquals(before + 1, said(s).split('|').count { it == "Shopping" })
    }

    @Test fun wide() = shows(1600)
    @Test fun small() = shows(700)
}
