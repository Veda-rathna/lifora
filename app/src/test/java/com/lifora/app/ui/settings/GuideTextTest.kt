package com.lifora.app.ui.settings

import com.lifora.app.domain.Quick
import com.lifora.app.domain.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The guide in Settings tells the truth: the names it speaks of are on the screen, and its examples become what it says. */
class GuideTextTest {
    /** Everything between quotes in the code of the shared pages and of [apps], without the guide itself. */
    private fun words(vararg apps: String): Set<String> = (listOf("shared") + apps).flatMap { File("../$it/src/main").walk() }
        .filter { it.extension == "kt" && it.name != "GuidePage.kt" }.toList().also { assertTrue("no code found", it.size > 50) }
        .flatMap { f -> Regex("\"([^\"\\n]+)\"").findAll(f.readText()).map { it.groupValues[1] } }.toSet()

    private fun check(computer: Boolean, said: Set<String>, all: List<Lesson> = listOf(START) + lessons(computer)) {
        val missing = all.flatMap { l -> (l.steps + listOfNotNull(l.tip)).flatMap { t ->
            val parts = t.split("**")
            assertEquals("a ** is missing in: $t", 1, parts.size % 2)
            parts.filterIndexed { i, _ -> i % 2 == 1 }.filter { it !in said }.map { "${l.title}: $it" }
        } }
        assertEquals("not in the app under this name", emptyList<String>(), missing)
    }

    @Test fun everyNameIsInThePhoneApp() = check(false, words("phone", "app"))
    @Test fun everyNameIsInTheAppMoney() = check(false, words("phone", "app"), listOf(MONEY_START) + moneyLessons())
    @Test fun everyNameIsInTheComputerApp() = check(true, words("desktop"))

    @Test fun theExamplesBecomeWhatTheGuideSays() {
        fun kind(e: Example) = Quick.parseEntry(e.typed, "2026-12-26", Sample.sampleState()).kind
        val (life, money) = EXAMPLES.partition { it.kind in Quick.LIFE }
        assertTrue(life.isNotEmpty() && money.isNotEmpty())
        for (e in life) assertEquals(e.typed, e.kind, kind(e))
        com.lifora.app.inMoney { for (e in money) assertEquals(e.typed, e.kind, kind(e)) }
    }
}
