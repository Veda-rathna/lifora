package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InputsParseTest {
    // describe('parseTimeText')
    @Test fun parseTimeText() {
        val cases = listOf(
            "7" to "07:00", "7am" to "07:00", "7 pm" to "19:00", "7:30" to "07:30", "730pm" to "19:30", "1930" to "19:30",
            "19.30" to "19:30", "7 30 p" to "19:30", "12am" to "00:00", "12 pm" to "12:00", "noon" to "12:00", "midnight" to "00:00",
            "3" to "15:00", "03" to "03:00", "0" to "00:00", "24:00" to "00:00", "9:05 AM" to "09:05",
        )
        for ((a, b) in cases) assertEquals("$a -> $b", b, InputsParse.parseTimeText(a))
    }
    @Test fun parseTimeTextRejects() {
        for (a in listOf("", "abc", "25", "7:60", "13pm", "7:3")) assertNull("rejects $a", InputsParse.parseTimeText(a))
    }
    @Test fun formatsTime() {
        assertEquals("7:30 PM", InputsParse.formatTime("19:30"))
        assertEquals("12:05 AM", InputsParse.formatTime("00:05"))
        assertEquals("12:00 PM", InputsParse.formatTime("12:00"))
    }

    // describe('parseDurationText')
    @Test fun parseDurationText() {
        val cases = listOf(
            "45" to 45, "45m" to 45, "1h" to 60, "1.5h" to 90, "1h30" to 90, "1h 30m" to 90, "1:30" to 90, "2 hours 15 mins" to 135,
            "half hour" to 30, "90 min" to 90,
        )
        for ((a, b) in cases) assertEquals("$a -> $b", b, InputsParse.parseDurationText(a))
    }
    @Test fun parseDurationTextRejects() {
        for (a in listOf("", "abc", "h")) assertNull("rejects $a", InputsParse.parseDurationText(a))
    }
    @Test fun formatsDuration() {
        assertEquals("1 h 30 min", InputsParse.formatDuration(90))
        assertEquals("45 min", InputsParse.formatDuration(45))
        assertEquals("2 h", InputsParse.formatDuration(120))
    }

    // describe('parseDateText')
    private val ref = "2026-12-15" // a Tuesday
    @Test fun parseDateText() {
        val cases = listOf(
            "today" to ref, "tomorrow" to "2026-12-16", "yesterday" to "2026-12-14", "16/12" to "2026-12-16", "16-12-2026" to "2026-12-16",
            "16 dec" to "2026-12-16", "Dec 16" to "2026-12-16", "2027-01-05" to "2027-01-05", "5/1" to "2027-01-05", "1 jan 27" to "2027-01-01",
            "fri" to "2026-12-18", "next friday" to "2026-12-18", "tue" to ref, "next tue" to "2026-12-22", "in 3 days" to "2026-12-18",
            "+2w" to "2026-12-29", "in 1 month" to "2027-01-15", "20" to "2026-12-20", "10" to "2027-01-10",
        )
        for ((a, b) in cases) assertEquals("$a -> $b", b, InputsParse.parseDateText(a, ref))
    }
    @Test fun looksBackForPastFields() {
        assertEquals("2025-12-16", InputsParse.parseDateText("16/12", ref, true))
        assertEquals("2026-12-11", InputsParse.parseDateText("fri", ref, true))
        assertEquals("2026-12-10", InputsParse.parseDateText("10", ref, true))
    }
    @Test fun parseDateTextRejects() {
        for (a in listOf("", "31/2", "32/1", "blah", "2026-13-01")) assertNull("rejects $a", InputsParse.parseDateText(a, ref))
    }
    @Test fun formatsDates() {
        assertEquals("Wed, 16 Dec", InputsParse.formatDate("2026-12-16", 2026))
        assertEquals("Fri, 1 Jan 2027", InputsParse.formatDate("2027-01-01", 2026))
    }
    @Test fun monthGridStartsOnMonday() {
        val g = InputsParse.monthGrid(2026, 11)
        assertEquals("2026-11-30", g[0])
        assertEquals(42, g.size)
    }

    // describe('parseAmountText')
    @Test fun parseAmountText() {
        val cases = listOf(
            "45000" to 45000.0, "45,000" to 45000.0, "45k" to 45000.0, "1.2 lakh" to 120000.0, "1.5L" to 150000.0, "2 cr" to 20000000.0,
            "\u20B9 1,200.50" to 1200.5, "Rs. 500" to 500.0,
        )
        for ((a, b) in cases) assertEquals("$a -> $b", ParsedAmount.Value(b), InputsParse.parseAmountText(a))
    }
    @Test fun emptyAndBad() {
        assertEquals(ParsedAmount.Empty, InputsParse.parseAmountText(""))
        assertEquals(ParsedAmount.Invalid, InputsParse.parseAmountText("abc"))
    }
    @Test fun groupsTheIndianWay() {
        assertEquals("45,00,000", InputsParse.groupAmount(4500000.0))
    }

    // no web test: pin the Intl output the UI relies on
    @Test fun groupAmountMatchesIntl() {
        assertEquals("1,23,456", InputsParse.groupAmount(123456.0))
        assertEquals("999", InputsParse.groupAmount(999.0))
        assertEquals("1,000", InputsParse.groupAmount(1000.0))
        assertEquals("1,200.5", InputsParse.groupAmount(1200.5))
        assertEquals("1,200.57", InputsParse.groupAmount(1200.565))
        assertEquals("-1,23,456", InputsParse.groupAmount(-123456.0))
        assertEquals("4,500,000", InputsParse.groupAmount(4500000.0, "USD"))
        assertEquals("", InputsParse.groupAmount(null))
        assertEquals("\u20B9", InputsParse.currencySymbol())
    }
}
