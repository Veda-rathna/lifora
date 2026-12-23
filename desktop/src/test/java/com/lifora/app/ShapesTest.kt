package com.lifora.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Corners come from ui/theme/Shapes.kt. A number written in a page is how two shapes for the same thing begin. */
class ShapesTest {
    /** Not corners of a control: bars, heat map cells, the rail around its pills, a widget's preview. */
    private val fine = setOf("Shapes.kt", "Progress.kt", "HabitsTab.kt", "PageTabs.kt", "Mouse.kt", "WidgetOptionsActivity.kt")

    @Test fun noPageHasCornersOfItsOwn() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val files = listOf("app/src/main/java", "shared/src/main/java", "phone/src/main/java", "ios/src/main/kotlin", "desktop/src/main/java").flatMap { File(root, it).walkTopDown().filter { f -> f.extension == "kt" } }
        assertTrue("looked in the wrong folder", files.size > 100)
        val own = files.filter { it.name !in fine }.flatMap { f -> f.readLines().filter { "RoundedCornerShape(" in it && "34.dp" !in it }.map { "${f.name}: ${it.trim()}" } }
        assertEquals(emptyList<String>(), own)
    }
}
