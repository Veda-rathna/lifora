package com.lifora.app

import com.lifora.app.data.StateStore
import com.lifora.app.model.Task
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.moveOver
import com.lifora.app.platform.prefs
import com.lifora.app.ui.shell.UiPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** What was changed is still there at the next start. GitHub also runs this on Windows, where a file does not simply take the place of another one. */
class KeptTest {
    private val dir = Files.createTempDirectory("kept").toFile()
    private val still = CoroutineScope(Job().apply { cancel() })

    @Test fun everyEditIsInTheFileNotOnlyTheFirst() {
        val file = File(dir, "phone-u.json")
        val s = StateStore(file, still).apply { startEmpty() }
        for (n in 1..5) s.update { it.copy(tasks = it.tasks + Task(id = "t$n", title = "Task $n")) }
        assertFalse("nothing is left waiting beside it", File(file.path + ".tmp").exists())
        assertEquals(5, StateStore(file, still).state.value.tasks.size)
    }

    @Test fun aFileTakesThePlaceOfAnother() {
        val a = File(dir, "a").apply { writeText("new") }; val b = File(dir, "b").apply { writeText("old") }
        assertTrue(moveOver(a, b)); assertEquals("new", b.readText()); assertFalse(a.exists()); assertFalse(moveOver(a, b))
    }

    @Test fun settingsStay() {
        UiPrefs(PlatformContext(dir)).apply { set("look", "ocean"); set("look", "paper"); set("look.shade", "light"); set("look.shade", null) }
        val again = PlatformContext(dir)
        assertEquals("paper", UiPrefs(again).get("look")); assertFalse(again.prefs("lifora.ui").contains("look.shade"))
    }
}
