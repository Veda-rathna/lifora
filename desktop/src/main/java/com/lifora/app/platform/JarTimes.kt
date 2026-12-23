package com.lifora.app.platform

import java.io.File

/**
 * Java opens Lifora with ready-made classes (lifora.jsa) only while the jars beside them have the date they had when it was made. The Windows installer
 * gives files a date moved by the time zone, so the first start sets it right and every later one is quick.
 */
object JarTimes {
    fun setRight() {
        val time = System.getProperty("lifora.jars")?.toLongOrNull() ?: return
        val dir = File(System.getProperty("java.class.path").split(File.pathSeparator).first()).parentFile ?: return
        if (!File(dir, "lifora.jsa").exists()) return
        for (f in dir.listFiles { f -> f.name.endsWith(".jar") } ?: return) if (f.lastModified() != time) runCatching { f.setLastModified(time) }
    }
}
