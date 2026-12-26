package com.lifora.app.platform

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Lifora opens in about half the time with ready-made classes (lifora.jsa). Java takes them only when the jars lie where they lay when it was made, with
 * the same size and date. Linux and the Mac get the file with the installer (desktop/build.gradle.kts). On Windows Lifora lies in a folder of the
 * person, so the first start after an installation or an update makes it there, and every later one is quick.
 */
object QuickStart {
    /** Lifora was only started to make the file: if Java comes as far as the program, that did not work. */
    const val ONLY = "--ready-classes"
    /** The first start itself, and whoever only looks in for a moment, should not feel it. */
    private const val WAIT_MS = 20_000L

    fun prepare(program: String? = Startup.program, wait: Long = WAIT_MS) {
        val dir = File(System.getProperty("java.class.path").split(File.pathSeparator).first()).absoluteFile.parentFile ?: return
        runCatching { if (IS_WINDOWS) make(dir, program ?: return, wait) else setDates(dir) }
    }

    /** Copying a Mac app about can change the dates. In a folder that is not the person's own (Linux) nothing happens; there the package has them right. */
    private fun setDates(dir: File) {
        val time = System.getProperty("lifora.jars")?.toLongOrNull() ?: return
        if (!File(dir, "lifora.jsa").exists()) return
        for (f in jars(dir)) if (f.lastModified() != time) f.setLastModified(time)
    }

    private fun jars(dir: File) = dir.listFiles { f -> f.name.endsWith(".jar") }.orEmpty().sortedBy { it.name }

    /** What the file depends on. It is noted beside it, also when making it failed: then it is not tried at every start. */
    internal fun mark(dir: File) = (listOf(dir.path, System.getProperty("java.vm.version")) + jars(dir).map { "${it.name} ${it.length()} ${it.lastModified()}" }).joinToString("\n")

    internal fun make(dir: File, program: String, wait: Long) {
        val classes = File(dir, "startup-classes.txt"); val noted = File(dir, "lifora.jsa.txt")
        val mark = mark(dir)
        if (!classes.exists() || noted.exists() && noted.readText() == mark) return
        Thread.sleep(wait)
        val made = File(dir, "lifora.new").apply { delete() }
        // Lifora's own program and not a second one, so that a setup, which ends every Lifora.exe, ends this too. Names without a folder: it may have letters that do not survive the way
        val p = ProcessBuilder(program, ONLY).directory(dir).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .apply { environment()["_JAVA_OPTIONS"] = "-Xshare:dump -XX:SharedClassListFile=${classes.name} -XX:SharedArchiveFile=${made.name}" }.start()
        if (!p.waitFor(3, TimeUnit.MINUTES)) p.destroyForcibly().waitFor()
        // Java makes it read-only, and Windows would never replace or remove such a file
        made.setWritable(true)
        if (p.exitValue() == 0 && made.length() > 0) moveOver(made, File(dir, "lifora.jsa"))
        made.delete()
        noted.writeText(mark)
    }
}
