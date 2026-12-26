package com.lifora.app

import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.QuickStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Making the classes ready after the first start: once for each version, and never again at every start when it does not work. */
class QuickStartTest {
    private val dir: File = Files.createTempDirectory("quick start").toFile()
    private fun lifora(does: String): String {
        assumeFalse("a shell script plays Lifora", IS_WINDOWS)
        File(dir, "startup-classes.txt").writeText("java/lang/Object\n"); File(dir, "a.jar").writeText("1"); File(dir, "lifora.jsa").writeText("")
        return File(dir, "Lifora").apply { writeText("#!/bin/sh\necho once >> tries\n$does\n"); setExecutable(true) }.path
    }
    private val tries get() = File(dir, "tries").readLines().size
    private val ready get() = File(dir, "lifora.jsa").readText().trim()

    @Test fun `once for each version`() {
        val p = lifora("[ \"\$1\" = ${QuickStart.ONLY} ] && echo \"\$_JAVA_OPTIONS\" > lifora.new && chmod 444 lifora.new")
        QuickStart.make(dir, p, 0); QuickStart.make(dir, p, 0)
        assertEquals("-Xshare:dump -XX:SharedClassListFile=startup-classes.txt -XX:SharedArchiveFile=lifora.new", ready); assertEquals(1, tries)
        File(dir, "a.jar").writeText("another version")
        QuickStart.make(dir, p, 0)
        assertEquals(2, tries); assertTrue(File(dir, "lifora.jsa").canWrite()); assertFalse(File(dir, "lifora.new").exists())
    }

    @Test fun `when it does not work, the old file stays and it is not tried at every start`() {
        val p = lifora("echo half > lifora.new; exit 1")
        QuickStart.make(dir, p, 0); QuickStart.make(dir, p, 0)
        assertEquals("", ready); assertEquals(1, tries); assertFalse(File(dir, "lifora.new").exists())
    }
}
