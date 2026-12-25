package com.lifora.app.domain

/** The days before a date on which Lifora reminds: 0 is the day itself. Saved as whole numbers, the biggest first. */
object DaysBefore {
    const val MOST = 365

    /** Offered with one tap; any other number is set with minus and plus. */
    val READY = listOf(0, 1, 2, 3, 7, 14, 30, 60, 90)

    /** Without repeats and without what cannot be a day before, the biggest first. */
    fun clean(days: List<Int>): List<Int> = days.filter { it in 0..MOST }.distinct().sortedDescending()

    fun word(day: Int): String = when (day) { 0 -> "On the day"; 1 -> "1 day"; else -> "$day days" }

    /** "7 days, 1 day, on the day"; "No reminder" when there is none. */
    fun words(days: List<Int>): String =
        clean(days).joinToString(", ") { if (it == 0) "on the day" else word(it) }.replaceFirstChar { it.uppercase() }.ifEmpty { "No reminder" }
}
